import {test,after,beforeEach} from 'node:test';
import assert from 'node:assert/strict';
import {DatabaseSync} from 'node:sqlite';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
import worker from '../worker/index.js';

const actualFetch=globalThis.fetch,sql=new DatabaseSync(':memory:');
sql.exec(readFileSync('drizzle/0000_connection.sql','utf8'));
sql.exec(readFileSync('drizzle/0001_delegate.sql','utf8'));
const env={FISH_WRAP_KEY:Buffer.from(crypto.getRandomValues(new Uint8Array(32))).toString('base64'),
  DB:{prepare(sqlText){const stmt=sql.prepare(sqlText);return{bind(...a){return{first:()=>stmt.get(...a),run:()=>stmt.run(...a)}}}}}};
const key='sk-'+crypto.randomUUID().replaceAll('-','');
const base='https://example.test',headers={'Content-Type':'application/json','X-Fish-Action':'settings',Origin:base};
const request=(path,method='GET',body,uid='owner',extra={})=>worker.fetch(new Request(base+path,{method,body:body===undefined?undefined:JSON.stringify(body),headers:{...headers,...(uid?{'oai-authenticated-user-id':uid}:{}),...extra}}),env);
const config=(method,data,user,extra)=>request('/api/connection',method,data,user,extra);
const bind=async(mode='flash')=>{const r=await config('POST',{key,mode});assert.equal(r.status,200);return r.json()};
const rpc=async(method,params={},uid)=> (await request('/mcp','POST',{jsonrpc:'2.0',id:13,method,params},uid)).json();
const call=async(name,args,uid)=>(await rpc('tools/call',{name,arguments:args},uid)).result;
const ask=(a={question:'测试题'},u)=>call('ask_deepseek',a,u);
let calls=[],errorStatus=0;
beforeEach(()=>{
  sql.exec('DELETE FROM fish_connections');
  calls=[];errorStatus=0;
  globalThis.fetch=async(url,init)=>{
    calls.push({url,init});assert.equal(init.redirect,'manual');
    if(errorStatus)return new Response(key,{status:errorStatus});
    if(!init.headers)return new Response('unauthorized',{status:401});
    if(init.headers.Authorization!=='Bearer '+key)return new Response('wrong',{status:401});
    if(url==='https://api.deepseek.com/models')return Response.json({data:[{id:'deepseek-flash'},{id:'deepseek-v4-pro'}]});
    assert.equal(url,'https://api.deepseek.com/chat/completions');
    return Response.json({usage:{total_tokens:27},choices:[{message:{content:'模拟原答\n第二行',reasoning_content:'private-trace'},finish_reason:'stop'}]});
  };
});
after(()=>{globalThis.fetch=actualFetch;sql.close()});

test('settings page script parses, CSP nonce matches, no browser key persistence',async()=>{
  const r=await request('/'),text=await r.text();assert.equal(r.status,200);
  const [,nonce,js]=text.match(/<script nonce="([^"]*)">([\s\S]*?)<\/script>/);
  assert.ok(r.headers.get('content-security-policy').includes("'nonce-"+nonce+"'"));
  new vm.Script(js);assert.doesNotMatch(text,/localStorage|sessionStorage|FISH_WRAP_KEY/);
  assert.match(text,/type="password"/);assert.match(text,/width=device-width/);
});
test('MCP discovery, initialization, tools and notifications',async()=>{
  assert.deepEqual((await rpc('server/discover')).result.supportedVersions,['2026-07-28']);
  assert.equal((await rpc('initialize',{protocolVersion:'2025-11-25'})).result.protocolVersion,'2025-11-25');
  assert.deepEqual((await rpc('tools/list')).result.tools.map(t=>t.name),['ask_deepseek','delegate_simple_tasks','deepseek_status']);
  assert.equal((await request('/mcp','POST',{jsonrpc:'2.0',method:'notifications/initialized'})).status,202);
  assert.equal((await rpc('tools/call',{name:'get_key'})).error.code,-32602);
  assert.equal((await request('/mcp','GET')).status,405);
});
test('unbound plugin gives configuration link and makes no inference request',async()=>{
  assert.equal(JSON.parse((await call('deepseek_status',{})).content[0].text).connected,false);
  const r=await ask();assert.equal(r.isError,true);assert.ok(r.content[0].text.includes(base+'/'));
  assert.equal(calls.length,0);
  assert.equal(JSON.parse((await call('deepseek_status',{verify:true})).content[0].text).service_reachable,true);
  assert.equal(calls[0].init.method,'GET');assert.ok(!calls[0].init.headers);
});
test('identity required and cross-origin changes blocked',async()=>{
  assert.equal((await config('GET',undefined,null)).status,401);
  assert.equal((await config('POST',{mode:'flash',key},'owner',{Origin:'https://other.test'})).status,403);
  assert.equal((await config('POST',{mode:'flash',key},'owner',{'X-Fish-Action':''})).status,403);
  assert.equal((await ask({},null)).isError,true);assert.equal(calls.length,0);
});
test('validates before storing, no key in outputs, previous binding survives invalid replacement',async()=>{
  const cfg=await bind();assert.equal(cfg.model,'deepseek-flash');
  const row=sql.prepare('select * from fish_connections').get();
  assert.ok(!JSON.stringify([cfg,row]).includes(key));assert.match(row.box,/^1\./);
  const state=await call('deepseek_status',{verify:true});assert.equal(JSON.parse(state.content[0].text).verified,true);assert.ok(!JSON.stringify(state).includes(key));
  const r=await config('POST',{mode:'pro',key:key+'bad'});assert.equal(r.status,502);assert.ok(!(await r.text()).includes(key));
  assert.equal((await (await config('GET')).json()).mode,'flash');
});
test('cross-user access denied even with copied ciphertext',async()=>{
  await bind();assert.equal((await ask(undefined,'bob')).isError,true);
  sql.exec("UPDATE fish_connections SET site_user='bob'");const result=await ask(undefined,'bob');
  assert.equal(result.isError,true);assert.equal(calls.length,1);
});
test('forwards only supplied question and returns final answer verbatim',async()=>{
  await bind();const r=await ask({question:'你如何看待这句话？'});
  assert.deepEqual(JSON.parse(r.content[0].text),{model:'deepseek-flash',answer:'模拟原答\n第二行',total_tokens:27,truncated:false});
  assert.ok(!JSON.stringify(r).includes('private-trace'));
  const sent=JSON.parse(calls.at(-1).init.body);
  assert.deepEqual(sent.messages,[{role:'user',content:'你如何看待这句话？'}]);assert.equal(sent.thinking.type,'disabled');assert.equal(sent.stream,false);
});
test('Pro preference, per-question override and changing preference',async()=>{
  await bind('pro');await ask();const sent=JSON.parse(calls.at(-1).init.body);
  assert.equal(sent.thinking.type,'enabled');assert.equal(sent.model,'deepseek-v4-pro');
  await ask({question:'短答',mode:'flash'});assert.equal(JSON.parse(calls.at(-1).init.body).model,'deepseek-flash');
  assert.equal((await (await config('GET')).json()).mode,'pro');
  assert.equal((await (await config('POST',{mode:'flash',key:''})).json()).mode,'flash');
});
test('reject unknown fields, secret-like strings, invalid models, empty and oversized input',async()=>{
  await bind();for(const a of [{question:key},{question:'  '},{question:'a',mode:'other'},{question:'a',history:'secret'},{question:'a'.repeat(16001)}])assert.equal((await ask(a)).isError,true);
  assert.equal(calls.length,1);
});
test('provider errors are sanitized, never retry and never invent output',async()=>{
  await bind();for(const s of [401,402,403,429,500,503]){
    errorStatus=s;const r=await ask();assert.equal(r.isError,true);assert.ok(!JSON.stringify(r).includes(key));
  }
  assert.equal(calls.length,7);
});
test('handle truncation and absence of final text',async()=>{
  await bind();globalThis.fetch=async()=>Response.json({choices:[{message:{content:'部分回答'},finish_reason:'length'}]});
  assert.equal(JSON.parse((await ask()).content[0].text).truncated,true);
  globalThis.fetch=async()=>Response.json({choices:[{message:{content:''},finish_reason:'length'}]});
  assert.equal((await ask()).isError,true);
});
test('disconnect removes record and prevents future charges',async()=>{
  await bind();assert.equal((await (await config('DELETE')).json()).connected,false);assert.equal((await ask()).isError,true);
  assert.equal(sql.prepare('SELECT count(1) AS n FROM fish_connections').get().n,0);assert.equal(calls.length,1);
});

const batch=(tasks,kind='classify')=>call('delegate_simple_tasks',{kind,tasks});
async function allow(){const r=await config('POST',{mode:'pro',key,delegation:true});assert.equal((await r.json()).delegation,true);}
test('delegation is gated per account and immediately revocable offline',async()=>{
  assert.equal((await batch(['苹果'])).isError,true);assert.equal(calls.length,0);
  await bind();assert.equal((await batch(['苹果'])).isError,true);assert.equal(calls.length,1);
  await allow();assert.equal(JSON.parse((await call('deepseek_status',{})).content[0].text).delegation,true);
  assert.equal((await call('delegate_simple_tasks',{kind:'rewrite',tasks:['简练']},'someone')).isError,true);
  errorStatus=503;
  assert.equal((await (await config('POST',{mode:'pro',delegation:false})).json()).delegation,false);
  assert.equal((await batch(['苹果'])).isError,true);assert.equal(calls.length,2);
});
test('one bounded Flash request for 8 jobs even if default is Pro, original order restored',async()=>{
  await allow();
  const tasks=Array.from({length:8},(_,i)=>'提供第'+(i+1)+'条短文案');
  let count=0;
  globalThis.fetch=async(url,req)=>{
    count++;const b=JSON.parse(req.body);assert.equal(url,'https://api.deepseek.com/chat/completions');
    assert.equal(b.model,'deepseek-flash');assert.equal(b.thinking.type,'disabled');
    assert.equal(b.max_tokens,2048);assert.equal(b.response_format.type,'json_object');
    const data=JSON.parse(b.messages[1].content);assert.deepEqual(data.map(x=>x.task),tasks);
    const items=data.map(x=>({id:x.id,output:'文案'+x.id})).reverse();
    return Response.json({choices:[{message:{content:JSON.stringify({items})},finish_reason:'stop'}]});
  };
  const res=JSON.parse((await batch(tasks,'brainstorm')).content[0].text);
  assert.equal(count,1);assert.deepEqual(res.missing,[]);assert.equal(res.items.length,8);
  assert.deepEqual(res.items[7],{id:8,output:'文案8'});
});
test('malformed task sets and apparent private data never go out',async()=>{
  await allow();
  for (const a of [[],[' '],Array(9).fill('x'),[key],['a@example.com'],['验证码：123456'],['合法','手机13800000000'],['1'.repeat(4001)],Array(8).fill('a'.repeat(1100))])assert.equal((await batch(a)).isError,true);
  assert.equal((await batch(['test'],'constructor')).isError,true);assert.equal(calls.length,1);
});
test('only valid output IDs accepted; incomplete IDs for GPT to finish',async()=>{
  await allow();
  const items=[{id:3,output:'第三'},{id:1,output:'壹'},{id:1,output:'一'},{id:5,output:key},{id:4,output:' '},{id:999,output:'unexpected'}];
  globalThis.fetch=async()=>Response.json({choices:[{message:{content:JSON.stringify({items})},finish_reason:'stop'}]});
  const res=JSON.parse((await batch(['一','二','三','四','五'])).content[0].text);
  assert.deepEqual(res.missing,[1,2,4,5]);assert.deepEqual(res.items,[{id:3,output:'第三'}]);
});
test('provider error, timeout, truncation or invalid JSON triggers one fallback and no replay',async()=>{
  await allow();let hits=0;
  for (const answer of [null,{finish_reason:'stop',message:{content:'not JSON'}},{finish_reason:'length',message:{content:'partial'}}]){
    globalThis.fetch=async()=>{hits++;if(!answer)throw new DOMException('timeout','AbortError');return Response.json({choices:[answer]})};
    assert.equal((await batch(['简单翻译'],'translate')).isError,true);
  }
  assert.equal(hits,3);
});
test('credential-free diagnostics distinguish a network error from a reachable server',async()=>{
  globalThis.fetch=async()=>{throw new Error('dns lookup failed')};
  const status=JSON.parse((await call('deepseek_status',{verify:true})).content[0].text);
  assert.equal(status.probe_issue,'dns');assert.equal(status.service_reachable,false);
});
test('no model or credential redirection',async()=>{
  globalThis.fetch=async(_url,init)=>{assert.equal(init.redirect,'manual');return Response.redirect('https://example.invalid/',301)};
  const r=await config('POST',{mode:'flash',key,delegation:true});assert.equal(r.status,502);
  assert.match((await r.json()).error,/跳转/);
});

test('uses the installation origin for setup instead of a fixed personal URL',async()=>{
  const status=JSON.parse((await call('deepseek_status',{})).content[0].text);
  assert.equal(status.settings_url,base+'/');
  assert.ok((await batch(['test'])).content[0].text.includes(base+'/'));
});
test('mobile key links navigate directly and expose a copyable address without a popup',async()=>{
  const html=await (await request('/')).text();
  const links=html.match(/<a [^>]*href="https:\/\/platform\.deepseek\.com\/api_keys"[^>]*>/g);
  assert.equal(links.length,2);
  for(const link of links)assert.ok(link.includes('target="_top"')&&!link.includes('_blank'));
  assert.ok(html.includes('<code id="keyAddress">https://platform.deepseek.com/api_keys</code>'));
  assert.ok(html.includes("const address=$('getKey').href;"));
  assert.ok(html.includes('navigator.clipboard.writeText(address)'));
  assert.ok(!html.includes('writeText(key.value)'));
});
test('copy action writes the public platform link and expands the manual path when clipboard is unavailable',async()=>{
  const html=await (await request('/')).text();
  const js=html.match(/<script nonce="[^"]*">([\s\S]*?)<\/script>/)[1];
  const action=js.slice(js.indexOf("$('copyKeyUrl').onclick="),js.indexOf('let copyTimer;'));
  const href='https://platform.deepseek.com/api_keys';
  const ui={getKey:{href},copyKeyUrl:{},keyHelp:{},copyNote:{},keyAddress:{textContent:href},secret:{value:key}};
  const writes=[];let selected=false;
  const ctx={$:id=>ui[id],navigator:{clipboard:{writeText:async value=>{writes.push(value);}}},
    document:{createRange:()=>({selectNodeContents:el=>{selected=el===ui.keyAddress;}})},window:{getSelection:()=>null}};
  vm.runInNewContext(action,ctx);
  await ui.copyKeyUrl.onclick();assert.deepEqual(writes,[href]);assert.equal(ui.keyHelp.open,true);
  ui.keyHelp.open=false;ctx.navigator.clipboard=undefined;await ui.copyKeyUrl.onclick();
  assert.equal(ui.keyHelp.open,true);assert.equal(selected,true);assert.match(ui.copyNote.textContent,/长按/);
});
