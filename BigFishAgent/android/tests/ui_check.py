"""Render the packaged interface against a mock native bridge, no API calls."""
import json
import os

from pathlib import Path
from playwright.sync_api import sync_playwright
assets = Path(__file__).resolve().parents[1]/"assets"
def asset(file):
    return (assets/file).read_text(encoding='utf-8')
html=asset("index.html").replace("/*__CSS__*/",asset("ui.css")).replace("/*__JS__*/",asset("ui.js"))
mock = """
window.Phone={
 init(){receive('boot','0','')},persist(data){window.saved=data},
 modelFile(a){window.fileAction=a},setup(){receive('key','','1')},check(){},open(link){window.opened=link},stop(){window.stopped=true},
 copy(s){window.copied=s},start(id,req){window.req=JSON.parse(req);window.reqId=id},
 erase(k){receive(k?'key':'empty','','0')}
}
"""
def run():
    with sync_playwright() as tool:
        b=tool.chromium.launch(executable_path=os.environ.get("CHROME_BIN"),
              headless=True,args=["--no-sandbox","--disable-dev-shm-usage","--disable-gpu"])
        p=b.new_page(viewport={'width':393,'height':803},is_mobile=True,has_touch=True,locale="zh-CN",device_scale_factor=1)
        errors=[]; p.on('pageerror',lambda err:errors.append(str(err)))
        p.set_default_timeout(4500)
        p.evaluate(mock)
        p.set_content(html)
        p.wait_for_timeout(200)
        assert not errors,errors
        def shot(name):
            if os.environ.get("SHOT_DIR"):
                p.screenshot(path=str(Path(os.environ["SHOT_DIR"])/(name+".png")))
        def click(x):
            p.locator(x).first.click()
        def send(q):
            p.fill('#text',q);click('#send')
        def event(typ,body):
            p.evaluate("([k,v])=>receive(k,reqId,v)",[typ,body])
        def done(text,**kw):
            event("done",json.dumps(dict(a=text,style=2,model="deepseek-flash",tokens=164,**kw),ensure_ascii=False))
        shot("home")
        for w,h in [(320,586),(360,715),(393,803),(412,858),(393,440),(760,359)]:
            p.set_viewport_size({"width":w,"height":h})
            p.wait_for_timeout(70)
            assert p.evaluate("document.body.scrollWidth<=innerWidth && document.querySelector('#send').getBoundingClientRect().bottom<=innerHeight")
            assert p.evaluate("document.querySelector('#controls').scrollWidth<=innerWidth"),(w,h)
            if w==360 or w==320:shot(str(w))
        p.set_viewport_size({"width":393,"height":803})
        assert '自动' in p.inner_text('#modelName') and p.is_hidden('#web') and p.is_hidden('#think')
        click('#tone');shot('patch-info')
        assert '轻量补丁' in p.inner_text('#panel')
        click('#panel .row')
        for key,label in [('r1-lite','轻量补丁'),('r1-tuned','标准补丁'),('r1-base','原始权重'),('r1-auto','自动分流')]:
            p.locator('#panel .row',has_text=label).first.click()
            assert p.evaluate('db.model')==key
            if key!='r1-auto':click('#chooseModel')
        send('原价100元，打九折')
        assert p.evaluate('req.model')=='r1-auto'
        event("done",json.dumps(dict(model='r1-auto',route='math',label='本机计算器',a='100×(9÷10) = 90 元',local=True)))
        assert '本机计算器' in p.inner_text('#turns')
        send('再涨10%呢？')
        assert p.evaluate("req.turns[0].math===true")
        event("done",json.dumps(dict(model='r1-auto',route='math',label='本机计算器',a='90×(1+10%) = 99 元',local=True)))
        shot("offline")
        send('把“**不要变粗**”原样复述')
        event('done',json.dumps(dict(model='r1-auto',route='literal',label='本机逐字复述',a='**不要变粗**',local=True)))
        assert p.locator('article:last-child .answer').inner_text()=='**不要变粗**'
        click('article:last-child .tools button:first-child')
        assert p.evaluate('window.copied')=='**不要变粗**'
        send('一句话解释这个问题。')
        event('done',json.dumps(dict(model='r1-auto',effective='r1-tuned',label='R1 · 标准补丁',a='第一句。第二句。',local=True,warning='请核对句数。',references=[dict(paragraph=17,note='资料摘要。')])))
        assert '核对句数' in p.inner_text('article:last-child .warn')
        assert '资料摘要' in p.inner_text('article:last-child .origin[open]')
        send('给我讲个故事')
        event('needmodel','需要底模')
        assert p.input_value('#text')=='给我讲个故事' and p.is_visible('#fileState')
        click('#close')
        p.evaluate("receive('empty','','0');document.querySelector('#toast').hidden=true")
        print("PASS auto / lite / full / base, tools before download, math follow-up and draft recovery")
        click('#connect');shot('files')
        click('#panel .primary');assert p.evaluate('window.fileAction')=='ms'
        p.evaluate("receive('transfer','450000000','正在下载')")
        assert '40%' in p.inner_text('#fileState')
        click('#panel .primary');assert p.evaluate('window.fileAction')=='pause'
        p.evaluate("receive('modelFile','450000000','已停止。')")
        p.locator('#panel .row',has_text='从手机导入').first.click()
        assert p.evaluate('window.fileAction')=='import'
        p.evaluate("receive('transfer','0','正在导入');receive('modelFile','ready','校验通过')")
        click('#panel .primary');assert p.is_hidden('#connect')
        click('#note');p.fill('#panel textarea','仅限本地');click('#panel .primary')
        send('用一句话回答。')
        assert p.evaluate('req.model')=='r1-auto' and p.evaluate('req.note')=='仅限本地'
        assert p.evaluate("!('web' in req) && !('armor' in req)")
        event('delta','第一条');event('done',json.dumps(dict(model='r1-auto',a='第一条',local=True,tokens=6)))
        click('#note');p.fill('#panel textarea','更新后的记忆');click('#panel .primary')
        click('text=用原版对照')
        assert p.evaluate("req.model==='r1-base' && req.turns.length===0 && req.note==='仅限本地'")
        event('done',json.dumps(dict(model='r1-base',a='原权重对照',local=True,tokens=7)))
        assert p.is_visible('details[open]') and '原权重对照' in p.inner_text('details')
        send('追问');assert p.evaluate("req.turns.length===1 && req.turns[0].a==='第一条' && !('pair' in req.turns[0])")
        click('#send');p.fill('#text','私人草稿')
        p.evaluate("document.querySelector('#toast').hidden=true");click('#chooseModel');shot('models')
        p.locator('#panel button',has_text='V4.1 Flash').first.click()
        assert p.input_value('#text')=='' and p.is_visible('#web')
        assert p.evaluate("chat().note==='' && chat().turns.length===0 && db.chats.length===2")
        click('#history');p.locator('#panel .hist .row',has_text='本地').first.click()
        assert p.input_value('#text')=='私人草稿' and p.is_hidden('#web')
        click('#chooseModel');p.locator('#panel button',has_text='V4.1 Flash').first.click()
        p.evaluate("receive('empty','','0')")
        assert p.evaluate("db.model==='flash' && db.chats.length===1")
        click('#connect')
        print("PASS offline startup, transfer, pause, import, A/B prompts, local history, cloud isolation")
        p.evaluate("document.querySelector('#toast').hidden=true")
        p.evaluate("receive('verification','','Key 无效或没有访问权限，请在设置里重新填写。')")
        assert p.is_visible('#connect')
        p.evaluate("receive('verification','','验证通过 · Flash 可用')")
        assert p.is_hidden('#connect')
        p.evaluate("document.querySelector('#toast').hidden=true")
        click('#settings'); shot('settings');click('#close')
        assert p.inner_text('#style')=='直说 L3'
        click('#tone');shot('tone')
        click('#panel .switches button:nth-child(4)')
        click('#panel .power button:nth-child(5)')
        assert "付费" in p.inner_text('#panel .primary')
        shot('l4')
        click('#panel .primary')
        assert p.inner_text('#style')=='极简 L4'
        send('你更推荐哪个？')
        assert p.evaluate('window.req.armor')==4
        event('first',json.dumps(dict(a='先用现有的。',armor=4,style=3,revision='stopped',tokens=60)))
        assert '先用现有的' in p.inner_text('#turns')
        click('#send')
        assert '深改已停止' in p.inner_text('#turns')
        event('done',json.dumps(dict(a='过期',style=2)))
        assert '过期' not in p.inner_text('#turns')
        click('#settings');click('#panel > .danger')
        click('#tone');click('#panel .power button:nth-child(4)');click('#panel .primary')
        assert p.inner_text('#style')=='极简 L3'
        p.evaluate("document.querySelector('#toast').hidden=true")
        click('#think');click('#web')
        click('#note');p.fill('#panel textarea','预算 500 元');click('#panel .primary')
        click('.pick'); assert '最小权限' in p.input_value('#text')
        click('#send')
        req=p.evaluate('window.req')
        assert req['armor']==3
        assert (req['style'],req['think'],req['web'],req['note'],req['turns'])==(3,True,True,'预算 500 元',[])
        event('progress','正在查资料');event('delta','只给')
        done('只给完成任务**必需的权限**。比如相册应用只需读取你选的照片，就不用让它访问整个相册。',raw='当然可以！只给完成任务必需的权限。',links=[dict(title='网页标题',url='https://example.org/')],searched=True)
        p.evaluate("document.querySelector('#toast').hidden=true")
        shot('chat')
        click('text=看原文');assert '当然可以' in p.inner_text('.answer')
        click('text=看精简版');click('text=来源 1');click('#panel .row')
        assert p.evaluate('window.opened')=='https://example.org/'
        click('#close');click('text=重答');click('#panel .primary')
        assert p.evaluate('window.req.turns.length')==0
        event('fail','验证错误');assert '必需的权限' in p.inner_text('.answer')
        send('举个例子')
        assert len(p.evaluate('window.req.turns'))==1
        click('#send');event('delta','晚到的旧消息');assert p.evaluate("window.stopped") and p.input_value('#text')=='举个例子'
        assert '晚到的旧消息' not in p.inner_text('#turns')
        click('#send');done('<img onerror=alert(1)>\n```py\nprint("abc")\n```')
        assert not p.locator('#turns img').count() and p.locator('pre').count()==1
        click('.codebar button');assert 'print("abc")' in p.evaluate('window.copied')
        click('#new');send('新对话');assert p.evaluate('window.req.note')=='' and p.evaluate('window.req.turns.length')==0
        done('开始吧。')
        click('#history');click('#panel .hist:last-child .row')
        assert '例子' in p.inner_text('#turns')
        p.evaluate("receive('boot','1',window.saved)");assert '例子' in p.inner_text('#turns')
        click('#history');click('.hist .danger');click('#panel .danger')
        assert p.evaluate('JSON.parse(window.saved).chats.length')==1
        click('#settings');click('#panel > .danger')
        assert p.is_visible('#home') and p.is_hidden('#connect')
        p.evaluate('''() => {const old=JSON.parse(window.saved);delete old.armor;old.style=2;
          old.chats[0].turns=[{q:"升级测试",a:"还在",style:2}];old.chats[0].note="记住这一条";
          receive("boot","1",JSON.stringify(old));}''')
        assert '还在' in p.inner_text('#turns') and p.inner_text('#style')=='直说 L3'
        send('刚才那条呢？')
        assert p.evaluate('window.req.note')=='记住这一条'
        assert p.evaluate('window.req.armor')==3 and len(p.evaluate('window.req.turns'))==1
        done('仍在。',armor=3,removed=13)
        click('#tone');click('#panel .power button:first-child');click('#panel .primary')
        assert p.inner_text('#style')=='直说 L0'
        p.evaluate("receive('boot','1',saved)")
        assert p.inner_text('#style')=='直说 L0'
        p.evaluate("receive('boot','0','');receive('modelFile','0','');receive('empty','','0')")
        click('#chooseModel');p.locator('#panel .row',has_text='自动分流').first.click()
        assert p.is_visible('#apiShortcut')
        click('#apiShortcut')
        assert p.evaluate("db.model==='flash' && hasKey===true")
        assert not errors,errors
        print('PASS 1.0 migration, L4 opt-in, checkpoint cancellation, persistence, late results')
        print('PASS 6 viewports, key state, modes, memory, chat history, retries, cancel, citations, text-only markup, delete')
        b.close()
if __name__=="__main__":
    run()
