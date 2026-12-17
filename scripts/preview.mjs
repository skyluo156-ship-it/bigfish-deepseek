// UI preview for the Sites daemon. No outbound API, no credentials or persistent data.
import {createServer} from 'node:http';
import {readFile} from 'node:fs/promises';
const port=Number(process.env.PORT || process.argv[process.argv.indexOf('--port')+1]) || 5173;
createServer(async(req,res)=>{
  try {
    const src=await readFile(new URL('../worker/index.js',import.meta.url),'utf-8');
    const {default:worker}=await import('data:text/javascript;base64,'+Buffer.from(src).toString('base64'));
    const url=new URL(req.url,'http://localhost');
    if(url.pathname==='/api/connection'){
      res.setHeader('content-type','application/json');
      if (req.method==='GET')return res.end('{"connected":false}');
      res.writeHead(403);return res.end(JSON.stringify({error:'预览环境已禁用密钥绑定。请使用已发布的私人页面。'}));
    }
    if(url.pathname!=='/') {res.writeHead(404);res.end();return;}
    const r=await worker.fetch(new Request(url),{});
    res.writeHead(r.status,Object.fromEntries(r.headers));res.end(await r.text());
  }catch{res.writeHead(500);res.end('Preview error');}
}).listen(port,'0.0.0.0',()=>console.log('Local: http://localhost:'+port+'/'));
