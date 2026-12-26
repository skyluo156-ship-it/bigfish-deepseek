"""Replay recorded model bytes from a packaged app with a mock phone bridge."""
import json, os, sys, zipfile, hashlib
from pathlib import Path
from playwright.sync_api import sync_playwright
here=Path(__file__).resolve().parent
data=json.loads((here/'local-results.json').read_text(encoding='utf-8'))
smart=json.loads((here/'smart-results.json').read_text(encoding='utf-8'))
for old,new in zip(data['rows'],smart['rows']):
    assert old['q']==new['q']
    old['tuned']=new['reply']
with zipfile.ZipFile(sys.argv[1]) as pkg:
    assert hashlib.sha256(pkg.read('assets/compact.gguf')).hexdigest()==smart['compact_sha256']
    def get(n):
        b=pkg.read('assets/'+n)
        assert b==(here.parent/'assets'/n).read_bytes()
        return b.decode()
    assert hashlib.sha256(pkg.read('assets/direct.gguf')).hexdigest()==data['patch_sha256']
    get('lexicon.json');get('references.json')
    html=get('index.html').replace('/*__CSS__*/',get('ui.css')).replace('/*__JS__*/',get('ui.js'))
with sync_playwright() as api:
    browser=api.chromium.launch(executable_path=os.environ.get('CHROME_BIN'),headless=True,args=['--no-sandbox','--disable-dev-shm-usage','--disable-gpu'])
    page=browser.new_page(viewport={'width':393,'height':803},is_mobile=True,has_touch=True,locale='zh-CN')
    page.set_default_timeout(6000)
    errors=[]
    page.on('pageerror',lambda e:errors.append(str(e)))
    page.evaluate("""window.Phone={
        init(){receive('modelFile','ready','');receive('boot','0','')},
        persist(s){window.saved=s},copy(t){window.copied=t},
        start(id,req){window.req=JSON.parse(req);window.id=id}
    }""")
    page.set_content(html)
    for idx,test in enumerate(data['rows']):
        if idx:page.click('#new')
        page.fill('#text',test['q'])
        for kind in ('tuned','base'):
            arr=test[kind]
            if kind=='tuned':page.click('#send')
            else:page.get_by_text("用原版对照",exact=True).click()
            assert page.evaluate("()=>window.req")==dict(text=test['q'],model=arr['model'],turns=[],note='')
            page.evaluate("""obj=>{
               receive('progress',window.id,'本机回放');
               for(let i=0;i<obj.a.length;i+=4) receive('delta',window.id,obj.a.slice(i,i+4));
               receive('done',window.id,JSON.stringify(obj));
            }""",arr)
            if kind=='tuned':
                page.locator('.tools button').first.click()
                assert page.evaluate('window.copied')==arr['a']
                assert arr['label'] in page.inner_text('.tagline')
                if arr.get('references'):
                    page.locator('details.origin summary').first.click()
                    assert arr['references'][0]['note'] in page.inner_text('details.origin')
                if arr.get('sourceText'):
                    page.locator('details.origin summary').first.click()
                    assert arr['sourceText'] in page.inner_text('details.origin')
                if os.getenv('SHOT_DIR'):
                    page.screenshot(path=str(Path(os.environ['SHOT_DIR'])/f'auto-{idx}.png'))
                if arr.get('calculation'):assert arr['calculation'] in page.inner_text('.arith')
            else:
                page.locator('details.alt[open] button').first.click()
                assert page.evaluate('window.copied')==arr['a']
                assert page.evaluate('chat().turns[0].a')==test['tuned']['a']
                assert page.evaluate('chat().turns[0].pair.a')==test['base']['a']
                if os.getenv('SHOT_DIR'):
                    page.screenshot(path=str(Path(os.environ['SHOT_DIR'])/f'ab-{idx}.png'))
    page.evaluate("receive('boot','0',window.saved)")
    assert page.evaluate('db.chats.length')==len(data['rows'])
    assert page.evaluate('db.chats.every(c=>c.turns[0].pair.model==="r1-base")')
    assert not errors,errors
    print("PASS packaged A/B, raw copy, calculator and persistence",len(data['rows']),"pairs")
    browser.close()
