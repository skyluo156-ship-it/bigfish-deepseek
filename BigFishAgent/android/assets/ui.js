"use strict";
const $=id=>document.getElementById(id);
const paths={
 menu:'M3 6h18M3 12h12M3 18h16',new:'M13 4H6a3 3 0 0 0-3 3v11a3 3 0 0 0 3 3h11a3 3 0 0 0 3-3v-7M11 14l-3 1 1-3L18 3q1-1 2 0l1 1q1 1 0 2Z',
 sliders:'M4 5h4m4 0h8M4 12h10m4 0h2M4 19h3m4 0h9M8 5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M14 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M7 19a2 2 0 1 0 4 0a2 2 0 1 0-4 0',
 down:'M6 9l6 6 6-6',up:'M12 20V4M5 11l7-7 7 7',arrow:'M4 12h16m-6-6 6 6-6 6',pick:'M5 19 18 6M6 6h12v12',
 rotate:'M20 10a8 8 0 0 0-14-4L3 9m0-5v5h5M4 14a8 8 0 0 0 14 4l3-3m0 5v-5h-5',
 sound:'M3 10v4m4-8v12m5-15v18m5-14v10m4-7v4',
 spark:'M10 4Q9 12 2 13q7 1 8 9 1-8 8-9-7-1-8-9ZM18 2q0 4-4 4 4 0 4 4 0-4 4-4-4 0-4-4Z',
 globe:'M2 12a10 10 0 1 0 20 0 10 10 0 1 0-20 0M2 12h20M12 2Q4 12 12 22Q20 12 12 2',
 pin:'M9 4h9l2 2-4 4v4l2 2H6l2-2v-4L5 6l2-2Z M12 16v6',
 x:'M6 6l12 12M6 18 18 6',check:'M4 12l5 5 11-11',right:'M9 5l7 7-7 7',
 copy:'M9 8h10q2 0 2 2v9q0 2-2 2H9q-2 0-2-2v-9q0-2 2-2ZM4 15q-2 0-2-2V5q0-2 2-2h10q2 0 2 2',
 stop:'M6 4h12q2 0 2 2v12q0 2-2 2H6q-2 0-2-2V6q0-2 2-2Z',
 fish:'M2 12C6 4 13 5 18 12C13 19 6 20 2 12ZM18 12l4-4v8l-4-4M7 11h.1M10 7l3-3 1 4',
 erase:'M3 6h18M8 6V3h8v3M5 6l1 15h12l1-15M10 10v7m4-7v7',
 code:'M7 6l-5 6 5 6m10-12 5 6-5 6M14 3l-4 18',calc:'M5 4h14v16H5zM8 8h8M9 12h.1M13 12h.1M9 16h.1M13 16h.1M16 12v4',
 chat:'M20 12a8 8 0 0 1-8 8q-3 0-5-1l-5 2 2-5q-1-2-1-4a8.5 8.5 0 0 1 17 0M8 10h8M8 14h5',
 idea:'M9 21h6M9 17q0-2-2-4a7 7 0 1 1 10 0q-2 2-2 4ZM12 17v-6',
 key:'M11 14a5 5 0 1 1-2-2L19 2l3 3-3 3h-3v3h-2Z'
};
function node(tag,cls,txt){
 const n=document.createElement(tag);if(cls)n.className=cls;if(txt!==undefined)n.textContent=txt;return n;
}
function icon(name){
 const ns="http://www.w3.org/2000/svg",s=document.createElementNS(ns,"svg"),p=document.createElementNS(ns,"path");
 s.setAttribute("viewBox","0 0 24 24");s.setAttribute("aria-hidden","true");
 p.setAttribute("d",paths[name]);p.setAttribute("stroke","currentColor");p.setAttribute("stroke-width","1.85");
 p.setAttribute("fill",name==="stop"?"currentColor":"none");p.setAttribute("stroke-linecap","round");p.setAttribute("stroke-linejoin","round");
 s.appendChild(p);let i=node("i");i.appendChild(s);return i;
}
document.querySelectorAll("[data-i]").forEach(el=>el.appendChild(icon(el.dataset.i).firstChild));
function button(txt,cls,cb,name){
 const b=node("button",cls);if(name)b.append(icon(name));if(txt)b.append(document.createTextNode(txt));b.onclick=cb;return b;
}
const STYLE=["原版","自然","直说","极简"], MODE={"r1-auto":"R1 · 自动","r1-lite":"R1 · 轻量","r1-tuned":"R1 · 标准","r1-base":"R1 · 原版",flash:"V4.1 Flash",pro:"V4 Pro"};
const ARMOR=["关闭","去客套","去官腔","强力","深改"];
const armorNotes=[
 "保留原始回答，按选定的口吻说话。",
 "清掉开场寒暄、例行道歉和结尾邀约。",
 "继续清理正文里的铺垫、奉承和机械安慰。",
 "再去掉两面话和重复总结。追问只补新信息。",
 "强力处理后仍有空话时，额外请 Flash 挑出可删句子。每轮最多加一次付费请求。"
];
const demo=[
 "当然可以！先说结论：我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。希望这能帮到你！",
 "先说结论：我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。",
 "我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。",
 "我选二号。二号少走十分钟。",
 "我选二号。二号少走十分钟。"
];
const hints=["尽量保留模型原本的表达。","像熟人一样聊天，不抢着下结论。","先说判断，再讲理由。有分歧就直说。","日常问题一两句，代码、长文照常写全。"];
const samples=[
 [["idea","用一段话解释什么是最小权限原则。"],["chat","改成微信口吻：明日给您反馈。"],["calc","每月存 800 元，攒到 1 万要多久？"]],
 [["chat","朋友临时放鸽子，怎么回才不显得阴阳怪气？"],["code","用 Python 给一批照片按日期重命名，先预览。"],["idea","视频开头只有三秒，怎么让人愿意看下去？"]],
 [["code","给我讲讲 0.1 + 0.2 为什么不等于 0.3。"],["idea","周末想做个小程序，先做哪一步最值？"],["chat","改了八版，客户说还是第一版好。"]]
];
let seq=0;
function uid(){return Date.now().toString(36)+(seq++).toString(36);}
const isLocal=m=>["r1-auto","r1-lite","r1-tuned","r1-base"].includes(m);
const local=()=>isLocal(db.model);
const size=1117321312;
let installed=false,partial=0,transfer="",fileMessage="";
function blank(model="r1-auto"){return {id:uid(),model,note:"",turns:[],draft:""};}
function initial(){const c=blank();return {model:c.model,style:2,armor:3,think:false,web:false,active:c.id,chats:[c]};}
let db=initial(), ready=false, hasKey=false, badKey=false, live=null, sheet="", sampleNo=0, toastTimer, timer, verify="", balance="", longView=false;
const chat=()=>db.chats.find(c=>c.id===db.active)||db.chats[0];
const main=$("main"), field=$("text");
function toast(t){clearTimeout(toastTimer);$("toast").textContent=t;$("toast").hidden=false;toastTimer=setTimeout(()=>$("toast").hidden=true,3300);}
function save(){
 if(ready){
   clearTimeout(timer);
   const serialized=JSON.stringify(db,(k,v)=>k==="draft"&&/sk-[\w.-]{10,}/.test(v)?"":v);
   Phone.persist(serialized);
 }
}
function untilIdle(fn){return ()=>{if(live){toast("先停止当前回答。");return;}fn();};}
function layout(){
 $("connect").hidden=hasKey&&!badKey;
 $("connect").firstChild.nodeValue=badKey?"重新填写 Key":"填写 API Key";
 $("subtitle").textContent=badKey?"Key 验证失败，请检查后重新填写":hasKey?"今天想听点不一样的？":"用你自己的 DeepSeek 账号开始聊天";
 $("modelName").textContent=MODE[db.model];$("style").textContent=STYLE[db.style]+" L"+db.armor;
 ["think","web","note"].forEach(k=>{
   const on=k==="note"?!!chat().note:db[k];$(k).classList.toggle("on",on);$(k).setAttribute("aria-pressed",String(on));
 });
 const off=local();
 $("apiShortcut").hidden=!off||installed;
 $("apiShortcut").textContent=hasKey?"切换到云端 Flash":"用自己的 API Key 聊天";
 $("drive").hidden=!off;$("think").hidden=$("web").hidden=off;
 $("disk").textContent=installed?"底模就绪":transfer?"准备中":"底模管理";
 if(off){
   $("style").textContent=({"r1-auto":"智能分流","r1-tuned":"标准补丁","r1-lite":"轻量补丁","r1-base":"原始权重"})[db.model];
   $("connect").hidden=installed;
   $("connect").firstChild.nodeValue=transfer?"查看进度 · "+Math.floor(partial*100/size)+"%":partial?"继续下载底模":"下载聊天底模 · 1.12 GB";
   $("subtitle").textContent=installed?(db.model==="r1-auto"?"自动选补丁，回答旁会标明来源":"在手机上运行，对话留在本机"):db.model==="r1-auto"?"计算、简短改写和词典现在就能用":"下载一次，之后离线聊 · 无需 Key";
 }
 $("home").hidden=!!(chat().turns.length||live);
 $("turns").hidden=!$("home").hidden;
 $("send").classList.toggle("stop",!!live);
 $("send").textContent="";$("send").appendChild(icon(live?"stop":"up"));
 $("send").setAttribute("aria-label",live?"停止回答":"发送");
 $("hint").textContent=live?(live.first?"正在深改 · 点方块停止并保留首答":"点方块可停止 · 已生成的内容可能计费"):db.web?"联网时使用本地精简 · 搜索结果计入用量":db.armor===4?"深改已开启 · 可能追加一次付费请求":"直连 DeepSeek · API 按用量计费";
 if(off)$("hint").textContent=live?"本地生成中 · 点方块停止":"R1 蒸馏版 1.5B · 离线运行 · 事实请核对";
}
function picks(){
 $("picks").textContent="";
 samples[sampleNo].forEach(([kind,q])=>{
    const b=button(q,"pick",()=>{draft(q);field.focus();},kind);b.append(icon("pick"));$("picks").appendChild(b);
 });
}
function resize(){field.style.height="0px";field.style.height=Math.min(150,field.scrollHeight)+"px";}
function draft(s){field.value=s;chat().draft=s;resize();save();}
function bottom(){main.scrollTop=main.scrollHeight;}
function nearBottom(){return main.scrollHeight-main.scrollTop-main.clientHeight<95;}
function closeSheet(){sheet="";$("veil").hidden=true;$("panel").textContent="";}
function panel(name,title){
 sheet=name;field.blur();$("heading").textContent=title;$("veil").hidden=false;
 const box=$("panel");box.textContent="";box.scrollTop=0;return box;
}
function option(label,info,cb,active=false,glyph=""){
 const b=button("","row"+(active?" selected":""),cb,glyph);
 const text=node("span");text.append(node("strong","",label));if(info)text.append(node("small","",info));
 b.append(text,icon(active?"check":"right"));return b;
}
function settings(){
 const b=panel("settings","设置"),card=node("div","box");
 card.append(node("b","",hasKey?"已保存 API Key":"连接 DeepSeek"));
 card.append(node("p","",hasKey?(verify||"密钥已在这台手机上加密保存。"):"Key 仅用于直连官方接口，聊天按 API 用量计费。"));
 if(balance)card.append(node("strong","",balance));
 const action=node("div","actions");
 action.append(button(hasKey?"更换 Key":"填写 Key","",()=>Phone.setup()));
 if(hasKey)action.append(button("验证","",()=>Phone.check(false)),button("查余额","",()=>Phone.check(true)),button("删除 Key","danger",untilIdle(()=>Phone.erase(true))));
 card.append(action);
 const help=node("div","actions");
 help.append(button("获取 API Key","",()=>Phone.open("https://platform.deepseek.com/api_keys")),
   button("查看官方价格","",()=>Phone.open("https://api-docs.deepseek.com/zh-cn/quick_start/pricing/")));
 b.append(option("模型与权重",MODE[db.model],models,false,"fish"),option("本地底模",installed?"已校验 · 管理文件":"下载或从手机导入",files,false,"idea"));
 if(!local())b.append(option("说话风格与破甲",STYLE[db.style]+" · L"+db.armor+" "+ARMOR[db.armor],tones,false,"sound"));
 b.append(node("h3","","云端账号"),card,help,
   option("本对话固定记忆",chat().note?"已设置，点此编辑":"写下需要一直记得的事",note,false,"pin"),
   node("h3","","隐私与用量"),
   node("p","","本地推理不会上传对话。云端和本地使用分开的对话。使用云端时仅提交当前问题、本对话最近的完整问答和固定记忆。密钥用于官方接口鉴权。"),
   node("p","","云端的计算工具最多用三次模型请求。联网时改用官方搜索和读链接。两种工具实际使用时都跳过深改。L4 深改可能把本轮回答再交给 Flash 筛一次，另计用量。"),
   button("清空全部对话和记忆","danger",untilIdle(()=>Phone.erase(false))),button("开源许可","link",()=>{const list=panel("licences","开源许可");list.append(node("p","notices",Phone.notices()));}),node("p","","大肥鱼+ 1.3.0 · 独立客户端"));
}
function choose(key){
 if(live){toast("请先停止生成。");return;}
 const c=chat();
 if(local()!==isLocal(key)&&(c.turns.length||c.note||c.draft)){
   let dest=db.chats.find(v=>isLocal(v.model)===isLocal(key)&&!v.turns.length&&!v.note&&!v.draft);
   if(!dest){dest=blank(key);db.chats.unshift(dest);}
   dest.model=key;switchChat(dest.id);toast("已切换到独立新对话，旧记录仍在历史里。");
 } else {
   c.model=db.model=key;save();draw();closeSheet();
 }
}
function models(){
 const b=panel("models","模型与权重");
 b.append(node("h3","","手机本地 · DeepSeek R1 蒸馏版 1.5B"));
 const choices=[
   ["r1-auto","自动分流","按问题选工具或权重，每条回答都标明来源","spark"],
   ["r1-lite","轻量补丁 · Rank 4","固定使用压缩版 LoRA，约 2 MB","fish"],
   ["r1-tuned","标准补丁 · Rank 8","固定使用原有 LoRA，约 4 MB","fish"],
   ["r1-base","原始权重","关闭补丁和自动工具，查看底模原答","fish"]
 ];
 for(const [key,title,info,glyph] of choices)b.append(option(title,info,()=>choose(key),db.model===key,glyph));
 b.append(option("本地底模",installed?"已就绪 · 管理文件":"下载或导入一次 · 1.12 GB",files,false,"idea"),node("h3","","DeepSeek 官方 API · 按用量计费"));
 for(const key of ["flash","pro"])b.append(option(MODE[key],key==="flash"?"日常问答，可用联网和 L4 深改":"复杂任务，费用更高",()=>choose(key),db.model===key));
 b.append(node("p","","本地和云端各用独立对话。跨模式切换会保留旧对话，不传递草稿、记忆和聊天记录。"));
}
function patches(){
 const b=panel("patches","本机补丁");
 const card=node("div","box");
 card.append(node("b","",MODE[db.model]),node("p","",db.model==="r1-auto"?"每条问题单独判断。匹配到工具就直接出结果，聊天不会自动转到云端。":"当前使用固定权重。切回自动分流，才会按问题选择补丁和工具。"));
 b.append(card,option("切换模型与权重","自动、轻量、标准、原版或云端 API",models,false,"fish"),
    node("h3","","自动分流怎么选"),
    node("p","","① 计算、引号内逐字复述、简短口语改写、10 个安全术语和部分须先审批才能举报的问题，交给本机工具。改写会检查数字、时间和否定词。"),
    node("p","","② 讨论公共议题时，按条说明影响优先用轻量补丁，其他问题用标准补丁。编号不足时最多补一次。部分历史话题会附上可核对的来源。"),
    node("p","","③ 其他聊天使用原始权重。底部可以对照同一问题，复查小模型有没有答偏。"),
    node("h3","","权重文件"),
    node("p","","标准和轻量两份 LoRA 随安装包提供，共用同一份底模。任何时候都能关闭。它们只在手机本地生效。"),
    button("查看底模","link",files));
}
function files(){
 const b=panel("files","本地底模");
 const box=node("div","box");
 box.append(node("b","","DeepSeek R1 · 1.5B"),node("p","","Distill Qwen · Q4_K_M · 1.12 GB"));
 const line=node("progress");line.max=size;line.value=installed?size:partial;line.id="bytes";
 const state=node("strong");state.id="fileState";
 box.append(line,state);b.append(box);fileProgress();
 if(fileMessage)b.append(node("p","fileMessage",fileMessage));
 const act=action=>untilIdle(()=>Phone.modelFile(action));
 if(transfer){
   b.append(button("停止本次操作","primary",act("pause")),node("p","","下载中断可以续传。校验完成前请保持应用在前台。"));
 } else if(installed){
   b.append(node("p","","两份权重补丁和原版共用这份底模。补丁独立加载，底模文件保持原样。"),
     button(local()?"开始聊天":"切换到自动分流","primary",local()?closeSheet:()=>choose("r1-auto")),
     button("移除本地模型文件","danger",act("remove")));
 } else {
   b.append(node("p","","建议用 Wi-Fi，预留 1.2 GB 空间。下载只取模型文件，不发送对话或 API Key。"),
     button((partial?"继续下载":"下载底模")+" · 魔搭","primary",act("ms")),
     option("从手机导入","选择下方同名文件，需有空间复制一份",act("import"),false,"pick"),
     option("备用下载源","Hugging Face",act("hf"),false,"globe"));
   if(partial)b.append(button("清除未完成的下载","danger",act("remove")));
 }
 b.append(node("p","filename","DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf"),
   button("复制文件名","link",()=>Phone.copy("DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf")),
   node("p","","只接受指定版本，完整校验通过后才会加载。小模型可能答错或重复，建议每次问一个问题。"));
}
function fileProgress(){
 if(sheet!=="files"||!$("bytes"))return;
 $("bytes").value=installed?size:partial;
 $("fileState").textContent=installed?"已就绪 · SHA-256 通过":(transfer|| (partial?"已暂停":"待下载"))+" · "+Math.floor(partial*100/size)+"%";
}
function tones(){
 const b=panel("tones","说话风格与破甲");
 let power=db.armor,tone=db.style;
 const row=node("div","switches"),rail=node("div","power"),voice=node("p"),head=node("div","levels"),title=node("b"),cost=node("span"),desc=node("p");
 const preview=node("div","preview"),sample=node("div","replyDemo");
 const saveButton=button("保存设置","primary",()=>{
    db.style=tone;db.armor=power;save();layout();closeSheet();
    toast(live?"从下一条消息生效":STYLE[tone]+" · L"+power+" "+ARMOR[power]);
 });
 function update(){
   [...row.children].forEach((c,i)=>c.setAttribute("aria-pressed",String(i===tone)));
   [...rail.children].forEach((c,i)=>c.setAttribute("aria-pressed",String(i===power)));
   voice.textContent=hints[tone];
   title.textContent="L"+power+" · "+ARMOR[power];
   cost.textContent=power===4?"按需另计费":"不追加请求";
   cost.className=power===4?"fee":"";
   desc.textContent=armorNotes[power];sample.textContent=demo[power];
   saveButton.textContent=power===4 && db.armor!==4?"开启按需付费深改":"保存设置";
 }
 STYLE.forEach((label,i)=>row.append(button(label,"",()=>{tone=i;update();})));
 ARMOR.forEach((label,i)=>{
   const el=button("","",()=>{power=i;update();});
   el.append(node("b","","L"+i),node("span","",label));rail.append(el);
 });
 head.append(title,cost);
 preview.append(node("b","","效果示例 · 不调用模型"),node("div","fromDemo",demo[0]),sample);
 b.append(row,voice,node("h3","","破甲力度"),rail,head,desc,preview,
    node("p","","代码、逐字任务和带引文的回答跳过删句。精简后可随时查看原文。"),saveButton);
 update();
}
function note(){
 const b=panel("note","本对话固定记忆"),txt=node("textarea");
 txt.maxLength=1200;txt.value=chat().note;txt.placeholder="例如：预算 500 元，只能用安卓手机。";
 b.append(node("p","",local()?"固定内容会随每次提问交给手机上的模型。":"每次提问都会把这里的内容发给 DeepSeek。只在这段对话里生效，别填密码和密钥。"),txt,
   button("保存","primary",()=>{
    if(/sk-[\w.-]{12,}/.test(txt.value)){toast("请不要把密钥写进记忆。");return;}
    chat().note=txt.value.trim();save();layout();closeSheet();toast(chat().note?"已固定到当前对话":"已取消固定");
   }),button("清除","link",()=>{txt.value="";}));
}
function switchChat(id){
 db.active=id;db.model=chat().model;longView=false;closeSheet();field.value=chat().draft||"";resize();draw();save();bottom();
}
function create(){
 const c=chat();
 if(!c.turns.length && !c.note && !c.draft){closeSheet();toast("已经是新对话了");return;}
 let empty=db.chats.find(t=>t.model===db.model&&!t.turns.length&&!t.note&&!t.draft);
 if(!empty){empty=blank(db.model);db.chats.unshift(empty);}
 switchChat(empty.id);
}
function history(){
 const b=panel("history","我的对话");
 b.append(button("新对话","primary",untilIdle(create),"new"));
 db.chats.forEach(c=>{
    const row=node("div","hist"),title=c.turns.length?c.turns[0].q:c.draft||"新对话";
    const open=option(title.slice(0,56),(isLocal(c.model)?"本地":"云端")+" · "+c.turns.length+" 轮"+(c.note?" · 已固定记忆":""),untilIdle(()=>switchChat(c.id)),db.active===c.id);
    const del=button("","icon danger",untilIdle(()=>{
        const p=panel("delete","删除这段对话？");
        p.append(node("p","",title.slice(0,90)),button("确认删除","danger",()=>{
            db.chats=db.chats.filter(x=>x.id!==c.id);
            if(!db.chats.length)db.chats.push(blank(db.model));
            switchChat(chat().id);
        }),button("取消","link",history));
    }),"erase");
    del.setAttribute("aria-label","删除对话");row.append(open,del);b.append(row);
 });
}
function rich(target,txt){
 // Work with text nodes exclusively, including model-generated markup.
 target.textContent="";
 const seg=txt.split("```");
 seg.forEach((s,i)=>{
    if(i%2===1) {
       const idx=s.indexOf("\n"),lang=idx>=0&&idx<=30?s.slice(0,idx).trim():"",body=idx>=0&&idx<=30?s.slice(idx+1):s;
       const top=node("div","codebar");top.append(node("span","",lang||"代码"),button("复制","",()=>Phone.copy(body),"copy"));
       target.append(top,node("pre","",body));
    } else {
       s.split(/(\*\*[^*\n]{1,400}\*\*|`[^`\n]{1,500}`)/g).forEach((part,k)=>{
          if(k%2===0)target.append(document.createTextNode(part));
          else if(part[0]==="*")target.append(node("strong","",part.slice(2,-2)));
          else target.append(node("code","",part.slice(1,-1)));
       });
    }
 });
}
function label(title){const n=node("div","tagline");n.append(icon("fish"),node("span","","大肥鱼+"),node("span","info",title));return n;}
function renderTurn(t,last){
 const wrap=node("article"),ans=node("div","answer");if(t.route==="literal")ans.textContent=t.a;else rich(ans,t.a);
 const desc=isLocal(t.model)?(t.label||(MODE[t.model]+" · 本机")):(t.model==="deepseek-v4-pro"?"Pro":"Flash")+" · "+STYLE[t.style]+(Number.isInteger(t.armor)?" L"+t.armor:"")+(t.calls?" · 本机计算 ×"+t.calls:"")+(t.searched?" · 已联网":"");
 wrap.append(node("div","user",t.q));
 if(t.calculation){
   const calc=node("div","arith");calc.append(icon("calc"),node("span","","本机验算"),node("strong","",t.calculation));const price=t.a.trim().match(/^([0-9]+(?:[.][0-9]+)?)\s*元[。！!，,\n]/), expected=t.calculation.match(/= ([0-9]+(?:[.][0-9]+)?) 元$/);
   if(price&&expected&&Number(price[1])!==Number(expected[1]))calc.append(node("small","","模型开头的金额与验算不一致，请核对。"));
   wrap.append(calc);
 }
 wrap.append(label(desc),ans);
 if(isLocal(t.model)){
    if(t.warning)wrap.append(node("p","warn",t.warning));
    if(Array.isArray(t.references)&&t.references.length){
       const box=node("details","origin");
       box.append(node("summary","","史料核对 · 1981 年《决议》摘要"));
       for(const ref of t.references)box.append(node("div","","第 "+ref.paragraph+" 段　"+ref.note));
       if(t.warning)box.open=true;
       wrap.append(box);
    }
    for(const [heading,value] of [["核对原句",t.sourceText],["查看补全前的回答",t.draftAnswer]]){
       if(!value)continue;
       const detail=node("details","origin");
       detail.append(node("summary","",heading),node("div","",value));
       wrap.append(detail);
    }
 }
 if(t.truncated&&!t.warning)wrap.append(node("p","info","已达到输出上限，可发送“继续”。"));
 let raw=false;
 const bar=node("div","tools");bar.append(button("复制","",()=>Phone.copy(raw?t.raw:t.a),"copy"));
 if(t.raw){const toggle=button("看原文","",()=>{raw=!raw;rich(ans,raw?t.raw:t.a);toggle.textContent=raw?"看精简版":"看原文";});bar.append(toggle);}
 if(t.links&&t.links.length)bar.append(button("来源 "+t.links.length,"",()=>{
   const b=panel("sources","回答来源");
   t.links.forEach(ref=>{let u;try{u=new URL(ref.url);}catch(e){return;}
      if(["https:","http:"].includes(u.protocol))b.append(option(ref.title||u.hostname,u.hostname,()=>Phone.open(ref.url)));});
 },"globe"));
 if(isLocal(t.model)&&t.pair){
    const alt=node("details","alt"),other=node("div","answer");
    rich(other,t.pair.a);alt.append(node("summary","",MODE[t.pair.model]+" · 展开对照"),other,button("复制对照回答","link",()=>Phone.copy(t.pair.a)));
    if(t.pair.truncated)alt.append(node("p","info","对照已达输出上限"));
    wrap.append(alt);
 }
 if(last&&!live&&isLocal(t.model)){
    const other=(t.effective||t.model)==="r1-base"?"r1-tuned":"r1-base";
    if(!t.pair)bar.append(button(other==="r1-tuned"?"用标准版对照":"用原版对照","",()=>send(t.q,true,0,other),"rotate"));
 }else if(last&&!live)bar.append(button("重答","",()=>{
    const b=panel("redo","重新回答");
    b.append(node("p","","会重新请求模型并计费。成功后替换这条回答，失败时保留原回答。"+(db.armor===4?"深改可能另外计费。":"")),
      button("按当前设置重答","primary",()=>{closeSheet();send(t.q,true,db.style);}),
      button("用极简档重答","link",()=>{closeSheet();send(t.q,true,3);}));
 },"rotate"));
 wrap.append(bar);
 const detail=[];
 if(t.removed)detail.push("精简 "+t.removed+" 字符");
 const status={edited:"已深改",kept:"深改后保留首答",stopped:"深改已停止",fallback:"深改未完成，保留首答"};
 if(status[t.revision])detail.push(status[t.revision]);
 if(t.passes>1)detail.push("本机推理 "+t.passes+" 次");
 if(t.tokens)detail.push((isLocal(t.model)?"生成 ":"已统计 ")+Number(t.tokens).toLocaleString()+" tokens");
 if(detail.length)wrap.append(node("div","meta",detail.join(" · ")));
 $("turns").append(wrap);
}
function draw(){
 layout();const list=$("turns");list.textContent="";
 const turns=chat().turns;
 if(!longView&&turns.length>25)list.append(button("显示更早的对话","link",()=>{longView=true;draw();}));
 (longView?turns:turns.slice(-25)).forEach(t=>{
    if(!(live&&live.redo&&t===turns[turns.length-1]))renderTurn(t,t===turns[turns.length-1]);
 });
 if(live){
    live.el=node("div","answer wait",live.compare?"正在生成对照回答":local()?"正在本机处理":"连接中");list.append(node("div","user",live.q),label(""),live.el);
 }
}
function send(q,redo=false,level=db.style,compare=""){
 if(!ready||live)return;
 if(local()&&(compare||db.model)!=="r1-auto"&&(!installed||transfer)){files();return;}
 if(!local()&&(!hasKey||badKey)){Phone.setup();return;}
 q=q.trim();if(!q){field.focus();return;}
 if(/sk-[\w.-]{12,}/.test(q)){toast("消息里可能有密钥，删掉后再发。");return;}
 const c=chat(), h=c.turns.slice(0,redo?-1:undefined);
 let budget=0, turns=[];
 for(let n=h.length-1;n>=0&&turns.length<24;n--){
   budget+=h[n].q.length+h[n].a.length;if(budget>48000)break;const turn={q:h[n].q,a:h[n].a};
   if(local()&&h[n].route==="math")turn.math=true;
   turns.unshift(turn);
 }
 const noteAtSend=compare?(c.turns[c.turns.length-1].noteAtSend||""):c.note;
 const payload=local()?{text:q,model:compare||db.model,note:noteAtSend,turns}:{text:q,model:db.model,style:level,armor:db.armor,think:db.think,web:db.web,note:c.note,turns};
 live={id:uid(),q,redo,compare,noteAtSend,output:""};
 if(!redo){field.value="";resize();c.draft=q;save();}
 draw();bottom();
 Phone.start(live.id,JSON.stringify(payload));
}
function abort(msg){
 const t=live;live=null;
 if(t&&!t.redo&&!field.value)draft(t.q);
 draw();bottom();toast(msg);
}
window.receive=function(kind,id,data){
 if(kind==="modelFile"){
   transfer="";installed=id==="ready";partial=installed?size:Number(id)||0;fileMessage=data;layout();
   if(sheet==="files")files();else if(sheet==="settings")settings();
   if(data&&sheet!=="files")toast(data);return;
 }
 if(kind==="transfer"){
   const first=!transfer;installed=false;partial=Number(id)||0;transfer=data;fileMessage="";layout();
   if(first&&sheet==="files")files();else fileProgress();return;
 }
 if(kind==="boot"){
   hasKey=id==="1";
   if(data){try{const d=JSON.parse(data);if(Array.isArray(d.chats)&&d.chats.length)db=d;}catch(e){toast("历史记录未能读取。");}}
   if(!Number.isInteger(db.armor)||db.armor<0||db.armor>4)db.armor=db.style===0?0:db.style===1?1:3;
   for(const c of db.chats)if(!Object.prototype.hasOwnProperty.call(MODE,c.model))c.model=db.model==="pro"?"pro":"flash";
   db.model=chat().model;
   ready=true;field.value=chat().draft||"";resize();draw();bottom();return;
 }
 if(kind==="notice"){toast(data);return;}
 if(kind==="key"){hasKey=data==="1";badKey=false;balance=verify="";layout();if(sheet==="settings")settings();toast(hasKey?"Key 已加密保存，正在验证":"已删除 Key");return;}
 if(kind==="verification"||kind==="balance"){
   if(!hasKey)return;
   if(kind==="verification"){
     verify=data;
     if(data!=="查询中…"){badKey=data.includes("Key 无效");layout();}
   }else balance=data;
   if(sheet==="settings")settings();else if(data!=="查询中…")toast(data);
   return;
 }
 if(kind==="empty"){const n=initial();n.chats[0].model=db.model;db.chats=n.chats;switchChat(n.active);toast("已清空对话");return;}
 const t=live;
 if(!t||t.id!==id)return;
 const scroll=nearBottom();
 if(kind==="needmodel"){abort(data);files();return;}
 if(kind==="fail"){if(data.includes("Key 无效"))badKey=true;abort(data);return;}
 if(kind==="first"){
    try{const f=JSON.parse(data);t.first=data;t.el.className="answer";rich(t.el,f.a);layout();}catch(e){}
 }
 if(kind==="progress"){t.output="";t.el.className="answer wait";t.el.textContent=data;}
 if(kind==="delta"){t.output+=data;t.el.className="answer";t.el.textContent=t.output;}
 if(kind==="done"){
    let result;
    try{result=JSON.parse(data);}catch(e){abort("回答格式异常，未保存。");return;}
    const c=chat();
    if(t.compare){
       const prev=c.turns[c.turns.length-1];
       if(prev&&isLocal(prev.model)&&result.model===t.compare){prev.pair=result;delete prev.noteAtSend;}
    }else{
       if(t.redo)c.turns.pop();
       if(isLocal(result.model)){const last=c.turns[c.turns.length-1];if(last)delete last.noteAtSend;result.noteAtSend=t.noteAtSend;}
       c.turns.push(Object.assign({q:t.q},result));
    }
    c.draft=field.value;
    db.chats=[c,...db.chats.filter(v=>v.id!==c.id)];
    live=null;save();draw();
    if(t.compare){const alt=$("turns").querySelector("article:last-child details.alt");if(alt){alt.open=true;alt.scrollIntoView({block:"nearest"});}}
 }
 if(scroll)bottom();
};
$("new").onclick=untilIdle(create);$("history").onclick=history;$("settings").onclick=settings;
$("chooseModel").onclick=models;$("tone").onclick=()=>local()?patches():tones();$("drive").onclick=files;$("note").onclick=note;
$("connect").onclick=()=>local()?files():Phone.setup();
$("apiShortcut").onclick=untilIdle(()=>{choose("flash");if(!hasKey||badKey)Phone.setup();});
$("shuffle").onclick=()=>{sampleNo=(sampleNo+1)%samples.length;picks();};
["think","web"].forEach(k=>$(k).onclick=()=>{db[k]=!db[k];layout();save();if(live)toast("从下一条消息生效");});
$("send").onclick=()=>{if(live){Phone.stop();if(live.first){receive("done",live.id,live.first);toast("已停止深改，保留首答。");}else abort("已停止。");}else send(field.value);};
field.oninput=()=>{resize();chat().draft=field.value;clearTimeout(timer);timer=setTimeout(save,500);};
field.onkeydown=e=>{if(!e.isComposing&&e.key==="Enter"&&(e.ctrlKey||e.metaKey)){e.preventDefault();send(field.value);}};
$("close").onclick=closeSheet;$("veil").onclick=e=>{if(e.target===$("veil"))closeSheet();};
window.onPhoneBack=()=>{if(sheet){closeSheet();return true;}return false;};
window.onresize=()=>{resize();if(document.activeElement===field)bottom();};
document.addEventListener("visibilitychange",()=>{if(document.hidden&&ready)save();});
picks();layout();
if(window.Phone){Phone.init();}else{$("connect").disabled=true;$("connect").textContent="请在安卓应用中打开";}
