"""Replay actual, pre-recorded Flash content with a synthetic SSE transport. No account or network needed."""
import json, os, sys, subprocess, zipfile
from pathlib import Path
from playwright.sync_api import sync_playwright

here=Path(__file__).resolve().parent
assets=here.parent/'assets'
samples=json.loads((here/'flash-sample.json').read_text(encoding='utf-8'))
def get(n):
    data=(assets/n).read_bytes()
    if len(sys.argv)>1:
        with zipfile.ZipFile(sys.argv[1]) as z:
            packaged=z.read('assets/'+n)
            assert data==packaged
            data=packaged
    return data.decode()
get('voice.json')
html=get('index.html').replace('/*__CSS__*/',get('ui.css')).replace('/*__JS__*/',get('ui.js'))
java=subprocess.Popen(['java','-cp',os.environ['REPLAY_CP'],'net.sky.fish.Replay',str(assets/'voice.json'),str(here/'flash-sample.json')],
                    stdin=subprocess.PIPE, stdout=subprocess.PIPE, encoding='utf-8')
def process(data):
    q=json.loads(data)
    assert q['armor']==3 and q['style']==2 and q['model']=='flash' and not q['turns']
    java.stdin.write(data+'\n')
    java.stdin.flush()
    response=json.loads(java.stdout.readline())
    assert response["calls"]==1
    assert ''.join(response["deltas"])==response["reply"]["a"]
    return response
try:
    with sync_playwright() as api:
        browser=api.chromium.launch(executable_path=os.environ.get("CHROME_BIN"),headless=True,args=["--no-sandbox","--disable-dev-shm-usage","--disable-gpu"])
        page=browser.new_page(viewport={'width':393,'height':803},is_mobile=True,has_touch=True,locale="zh-CN",device_scale_factor=1)
        page.set_default_timeout(5000)
        page.expose_function("localJava",process)
        page.evaluate("""window.Phone={init(){receive('boot','1','')},persist(s){window.saved=s},copy(t){window.copied=t},
           async start(id,req){const res=await localJava(req);
              receive('progress',id,'回放中');
              for(const part of res.deltas)receive('delta',id,part);
              receive('done',id,JSON.stringify(res.reply));}
        }""")
        page.set_content(html)
        page.click("#chooseModel")
        page.locator('#panel button',has_text='V4.1 Flash').first.click()
        for index,test in enumerate(samples['rows']):
            if index:
                page.click('#new')
            page.fill('#text',test['q'])
            page.click('#send')
            page.wait_for_selector('.tools')
            assert page.text_content('.answer')==test['a']
            page.click('.tools button:first-child')
            assert page.evaluate('window.copied')==test['a']
            if os.getenv('SHOT_DIR'):
                page.screenshot(path=str(Path(os.environ['SHOT_DIR'])/('flash-'+str(index+1)+'.png')))
            print('PASS',index+1,'rendered and copied verbatim',len(test['a']))
        page.evaluate("receive('boot','1',window.saved)")
        assert page.text_content('.answer')==samples['rows'][-1]['a']
        assert page.evaluate('JSON.parse(window.saved).chats.length')==4
        print('PASS reload, four isolated conversations')
        browser.close()
finally:
    java.stdin.close()
    java.wait(timeout=10)
