package net.sky.fish;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class MainActivity extends Activity {
    private WebView page;
    private Vault vault;
    private Agent brain;
    private LocalFlow localFlow;
    private static final String COMPACT_HASH="61418c00efc9380db64d913c1b44b1011defa8706816265627ee9d0779d2ee3b";
    private volatile ModelStore transfer;
    private static final int PICK_FILE=92;
    private static final String ADAPTER_HASH="ad500d1573fb7322340639e8a9a6641bde8432b9e504ee937078f2f058291d80";
    private final ExecutorService store=Executors.newSingleThreadExecutor();
    private final ExecutorService work=Executors.newFixedThreadPool(2);
    private volatile boolean dead, badState;
    private volatile Job current;
    private static final String PORTAL="https://platform.deepseek.com/api_keys";
    private static final String HELP="https://api-docs.deepseek.com/zh-cn/quick_start/pricing/";
    private static final class Job {
        volatile Client client;
        volatile boolean cancelled;
        void stop() {cancelled=true; Client c=client; if(c!=null) c.cancel();}
    }
    private String asset(String name) throws IOException {
        try(InputStream in=getAssets().open(name); ByteArrayOutputStream b=new ByteArrayOutputStream()){
            int n; byte[] block=new byte[8192];
            while((n=in.read(block))!=-1) b.write(block,0,n);
            return new String(b.toByteArray(),UTF_8);
        }
    }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        vault=new Vault(this);
        try {brain=new Agent(new JSONObject(asset("voice.json")));localFlow=new LocalFlow(new JSONArray(asset("lexicon.json")),new JSONArray(asset("references.json")));} catch(Exception e){fatal();return;}
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(244,248,254));
        page=new WebView(this);
        root.addView(page,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view,insets)->{
                Insets pad=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                view.setPadding(pad.left,pad.top,pad.right,pad.bottom);
                return WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        }
        WebSettings prefs=page.getSettings();
        prefs.setJavaScriptEnabled(true);
        prefs.setAllowFileAccess(false);
        prefs.setAllowContentAccess(false);
        prefs.setAllowFileAccessFromFileURLs(false);
        prefs.setAllowUniversalAccessFromFileURLs(false);
        prefs.setBlockNetworkLoads(true);
        prefs.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        prefs.setCacheMode(WebSettings.LOAD_NO_CACHE);
        prefs.setDomStorageEnabled(false);
        prefs.setTextZoom(100);
        prefs.setSupportMultipleWindows(false);
        page.setOverScrollMode(View.OVER_SCROLL_NEVER);
        page.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        page.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest req){return true;}
            @Override public boolean shouldOverrideUrlLoading(WebView w,String u){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest req){
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        page.addJavascriptInterface(new Phone(),"Phone");
        try {
            String html=asset("index.html").replace("/*__CSS__*/",asset("ui.css")).replace("/*__JS__*/",asset("ui.js"));
            page.loadDataWithBaseURL("https://appassets.androidplatform.net/",html,"text/html","UTF-8",null);
        } catch (Exception e) {fatal();}
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::back);
    }
    private void fatal(){Toast.makeText(this,"安装包资源缺失，请重新安装。",Toast.LENGTH_LONG).show();finish();}
    private void back(){
        if(page!=null && !dead) page.evaluateJavascript("window.onPhoneBack && onPhoneBack()",r->{
            if(!"true".equals(r) && !dead) moveTaskToBack(true);
        });
    }
    @Override public void onBackPressed(){back();}
    @Override protected void onDestroy(){
        dead=true;
        if(current!=null) current.stop();
        if(transfer!=null)transfer.stop();
        work.shutdownNow();store.shutdown();
        if(page!=null) {page.removeJavascriptInterface("Phone");page.destroy();}
        super.onDestroy();
    }
    private void event(String type,String id,String text){
        String data=new JSONArray().put(type).put(id).put(text).toString()
            .replace("\u2028","\\u2028").replace("\u2029","\\u2029");
        runOnUiThread(()->{if(!dead) page.evaluateJavascript("window.receive.apply(null,"+data+")",null);});
    }
    private void notice(String value){event("notice","",value);}
    private static String failure(Exception e){
        if(e instanceof Agent.Problem) return e.getMessage();
        if(e instanceof SocketTimeoutException) return "连接超时。已停止，没有自动重发。";
        if(e instanceof UnknownHostException) return "无法连接 DeepSeek，请检查网络。";
        if(e instanceof JSONException) return "接口返回格式异常，未保存这轮对话。";
        if(e instanceof java.security.GeneralSecurityException) return "本机密钥读取失败，请重新配置。";
        return "连接未完成，请检查网络或重新验证 API Key。";
    }
    private void browse(String s) {
        try {
            Uri u=Uri.parse(s);
            if(!("https".equals(u.getScheme())||"http".equals(u.getScheme()))||u.getHost()==null||u.getUserInfo()!=null
                ||s.contains("\\")||s.length()>2048) return;
            startActivity(new Intent(Intent.ACTION_VIEW,u).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch(Exception e){notice("未找到可用浏览器。");}
    }
    private void setKey(){
        if(dead) return;
        final EditText edit=new EditText(this);
        edit.setHint("sk-…");
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        edit.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setSaveEnabled(false);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(256)});
        int pad=(int)(getResources().getDisplayMetrics().density*22);
        FrameLayout wrapper=new FrameLayout(this);wrapper.setPadding(pad,0,pad,0);wrapper.addView(edit);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("连接 DeepSeek")
            .setMessage("粘贴你在 DeepSeek 开放平台创建的 API Key。密钥会在本机加密保存，仅用于请求官方接口。")
            .setView(wrapper).setNegativeButton("取消",null).setPositiveButton("保存并验证",null)
            .setNeutralButton("获取 Key",(d,i)->browse(PORTAL)).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(x->edit.setText(""));
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String k=edit.getText().toString().trim();
            if(!k.matches("sk-[A-Za-z0-9_.-]{10,240}")) {edit.setError("请粘贴完整的 sk- 开头的 Key");return;}
            dialog.dismiss();
            store.execute(()->{
                try {
                    vault.write("credential",k);
                    event("key","","1");
                    account(false);
                } catch(Exception e){notice("未能加密保存 Key，请检查手机安全设置。");}
            });
        }));
        dialog.show();edit.requestFocus();
    }
    private void account(boolean balance){
        String type=balance?"balance":"verification";
        event(type,"","查询中…");
        work.execute(()->{
            try {
                String k=vault.read("credential");
                Client client=new Client(k);
                String value=balance?client.balance():client.verify();
                if(vault.read("credential").equals(k)) event(type,"",value);
            } catch(Exception e){event(type,"",failure(e));}
        });
    }
    private ModelStore files(){
        return new ModelStore(getNoBackupFilesDir(),(label,size)->event("transfer",Long.toString(size),label));
    }
    private void fileState(String message){
        ModelStore m=files();
        event("modelFile",m.ready()?"ready":Long.toString(m.partial.length()),message);
    }
    private void transferModel(String action,Uri uri) {
        if(dead)return;
        if(transfer!=null){notice("上次操作尚未结束。");return;}
        if(current!=null){notice("先停止当前回答。");return;}
        ModelStore m=files();transfer=m;
        event("transfer",Long.toString(m.partial.length()),"请稍候");
        work.execute(()->{
            String result;
            try {
                if("remove".equals(action)){m.remove();result="模型文件已清理，聊天记录保留。";}
                else if(uri!=null){m.importFrom(getContentResolver().openInputStream(uri));result="导入完成，可以离线聊天了。";}
                else {m.fetch("hf".equals(action));result="校验通过，可以离线聊天了。";}
            }catch(Exception ex){
                String msg=ex.getMessage();
                result=m.paused?"已停止。下载进度会保留。":
                    msg!=null&&msg.matches("^[\u4e00-\u9fa5].{1,68}$")?msg:
                    uri!=null?"导入失败，请选完整的 GGUF 文件。":"连接中断，可继续下载或换源。";
            }
            final String state=result;
            runOnUiThread(()->{if(transfer==m)transfer=null;if(!dead)fileState(state);});
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_FILE&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri u=data.getData();
            if("content".equals(u.getScheme()))transferModel("import",u);
            else notice("请从系统文件管理器选择文件。");
        }
    }
    private void runTurn(String id,String input) {
        if(dead) return;
        if(current!=null){event("fail",id,"上一条还在回答。");return;}
        Job job=new Job();current=job;
        work.execute(()->{
            try {
                JSONObject request=new JSONObject(input);
                String model=Agent.str(request,"model");
                if(job.cancelled)return;
                if(LocalFlow.accepts(model)){
                    ModelStore m=files();
                    try {
                        if((transfer!=null||!m.ready())&&localFlow.tool(request)==null){
                            finishJob(job,"needmodel",id,"这条问题需要底模，草稿已保留。");return;
                        }
                        JSONObject result=localFlow.run(request,m.base,which->{
                            boolean lite=LocalFlow.LITE.equals(which);
                            return m.unpack(getAssets().open(lite?"compact.gguf":"direct.gguf"),lite?COMPACT_HASH:ADAPTER_HASH,lite);
                        },()->dead||job.cancelled,new Agent.Sink(){
                            public void status(String s){if(!job.cancelled)event("progress",id,s);}
                            public void delta(String text){if(!job.cancelled)event("delta",id,text);}
                        });
                        finishJob(job,"done",id,result.toString());
                    }catch(Exception ex){
                        String msg=ex.getMessage();
                        finishJob(job,"fail",id,msg!=null&&msg.length()<120?msg:"本地推理失败，请检查模型文件和剩余内存。");
                    }
                    return;
                }
                if(!"flash".equals(model)&&!"pro".equals(model))throw new Agent.Problem("模型选择无效。");
                String key=vault.read("credential");
                if(!key.isEmpty() && input.contains(key)) throw new Agent.Problem("输入中含有你的 Key，请先删掉再发送。");
                job.client=new Client(key);
                if(job.cancelled) return;
                JSONObject result=brain.run(request,job.client,new Agent.Sink(){
                    final StringBuilder buffer=new StringBuilder();
                    long last;
                    public void status(String s){
                        buffer.setLength(0);
                        if(!job.cancelled) event("progress",id,s);
                    }
                    public void firstAnswer(JSONObject data){
                        buffer.setLength(0);
                        if(!job.cancelled) event("first",id,data.toString());
                    }
                    public void delta(String text){
                        buffer.append(text);
                        long now=SystemClock.uptimeMillis();
                        if(!job.cancelled && now-last>=50) {
                            event("delta",id,buffer.toString());buffer.setLength(0);last=now;
                        }
                    }
                });
                finishJob(job,"done",id,result.toString());
            } catch(Exception e){finishJob(job,"fail",id,failure(e));}
            finally {if(job.client!=null) job.client.close();}
        });
    }
    private void finishJob(Job job,String type,String id,String body) {
        runOnUiThread(()->{
            if(current==job && !job.cancelled && !dead) {current=null;event(type,id,body);}
        });
    }
    public final class Phone {
        @JavascriptInterface public void init(){
            store.execute(()->{
                try {
                    fileState("");
                    String state=vault.read("dialogs");
                    event("boot",vault.read("credential").isEmpty()?"0":"1",state);
                } catch(Exception e){
                    badState=true;event("boot","0","");notice("本地记录读取异常，暂停保存。清空记录后可重新启用。");
                }
            });
        }
        @JavascriptInterface public void persist(String data){
            if(dead || badState) return;
            if(data.length()>4000000) {notice("记录太多，这次未保存。请清理旧对话。");return;}
            store.execute(()->{try{vault.write("dialogs",data);}catch(Exception e){notice("这次未能保存到手机。");}});
        }
        @JavascriptInterface public void modelFile(String action){
            runOnUiThread(()->{
                if(dead)return;
                if("pause".equals(action)){
                    ModelStore m=transfer;if(m!=null){m.stop();notice("正在停止，请稍候。");}
                    return;
                }
                if("import".equals(action)){
                    try{
                        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                        startActivityForResult(i,PICK_FILE);
                    }catch(Exception e){notice("未找到系统文件选择器。");}
                    return;
                }
                if("remove".equals(action)){
                    new AlertDialog.Builder(MainActivity.this).setTitle("删除本地模型？")
                        .setMessage("将删除底模和未完成的下载。对话和 Key 保留。下次本地聊天要重新下载或导入。")
                        .setNegativeButton("取消",null).setPositiveButton("删除",(d,i)->transferModel("remove",null)).show();
                    return;
                }
                if("ms".equals(action)||"hf".equals(action))transferModel(action,null);
            });
        }
        @JavascriptInterface public String notices(){
            try{return asset("notices.txt");}catch(Exception e){return "请查看源码包中的 licenses 文件夹。";}
        }
        @JavascriptInterface public void setup(){runOnUiThread(MainActivity.this::setKey);}
        @JavascriptInterface public void check(boolean bal){account(bal);}
        @JavascriptInterface public void start(String id,String payload){
            if(id.length()<50 && payload.length()<500000) runOnUiThread(()->runTurn(id,payload));
            else event("fail",id,"请求过长，请新建对话。");
        }
        @JavascriptInterface public void stop(){
            runOnUiThread(()->{if(current!=null){current.stop();current=null;}});
        }
        @JavascriptInterface public void erase(boolean key){
            runOnUiThread(()->new AlertDialog.Builder(MainActivity.this)
                .setTitle(key?"删除这台手机上的 Key？":"清空全部对话和固定记忆？")
                .setMessage(key?"保留本机对话，不会注销开放平台的 Key。":"清空后无法恢复。API Key 会保留。")
                .setNegativeButton("取消",null).setPositiveButton("确认删除",(d,i)->store.execute(()->{
                    try{
                        vault.write(key?"credential":"","");
                        if(!key) badState=false;
                        event(key?"key":"empty","","0");
                    }catch(Exception e){notice("删除失败，请重试。");}
                })).show());
        }
        @JavascriptInterface public void copy(String text){
            runOnUiThread(()->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("大肥鱼",text)); if(Build.VERSION.SDK_INT<33) notice("已复制");});
        }
        @JavascriptInterface public void open(String link){
            runOnUiThread(()->{
                if(PORTAL.equals(link)||HELP.equals(link)){browse(link);return;}
                new AlertDialog.Builder(MainActivity.this).setTitle("在浏览器查看来源？")
                    .setMessage(Agent.cut(link,500)).setPositiveButton("打开",(d,i)->browse(link)).setNegativeButton("取消",null).show();
            });
        }
    }
}
