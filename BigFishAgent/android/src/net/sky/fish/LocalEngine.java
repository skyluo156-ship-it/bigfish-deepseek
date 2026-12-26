package net.sky.fish;
import java.io.*;
import java.util.function.BooleanSupplier;
import static java.nio.charset.StandardCharsets.UTF_8;
import org.json.*;

/** A single local request. No API client, credentials, or network fallback. */
final class LocalEngine {
    static final String PATCH="r1-tuned", ORIGINAL="r1-base";
    static final String PREFIX="<｜begin▁of▁sentence｜>", USER="<｜User｜>", BOT="<｜Assistant｜>", STOP="<｜end▁of▁sentence｜>";
    static final String FAST="<think>\n\n</think>\n\n";
    static final int MAX=320;
    static final float SCALE=1.0f;
    static boolean accepts(String model){return PATCH.equals(model)||ORIGINAL.equals(model);}
    private final BooleanSupplier cancelled;
    private final Agent.Sink sink;
    private final ByteArrayOutputStream pending=new ByteArrayOutputStream();
    private final StringBuilder reply=new StringBuilder();
    private int missing=0;
    LocalEngine(BooleanSupplier stop,Agent.Sink sink){cancelled=stop;this.sink=sink;}
    private native int answer(String base,String patch,byte[] prompt,float scale,int limit) throws IOException;
    // A vocabulary token can be just one byte of an emoji or Han character.
    private boolean chunk(byte[] bytes) {
        if(cancelled.getAsBoolean())return false;
        for(byte b:bytes){
            int c=b&255;
            if((c&192)==128)missing=Math.max(0,missing-1);
            else missing=c>=240?3:c>=224?2:c>=192?1:0;
        }
        pending.write(bytes,0,bytes.length);
        if(missing==0)flushText();
        return !cancelled.getAsBoolean();
    }
    private void flushText(){
        if(pending.size()==0)return;
        String s=new String(pending.toByteArray(),UTF_8);
        pending.reset(); reply.append(s);sink.delta(s);
    }
    private static String safe(String text){return text.replace("<｜","＜｜");}
    static String prompt(JSONObject request) throws Exception{
        String q=request.getString("text").trim(),note=request.optString("note","").trim();
        if(q.isEmpty())throw new Agent.Problem("请先输入问题。");
        if(q.length()+note.length()>3000)throw new Agent.Problem("本地输入过长，请缩短问题或固定记忆。");
        String prefix=note.isEmpty()?"":"背景信息："+safe(note)+"\n";
        StringBuilder context=new StringBuilder();
        JSONArray rows=request.optJSONArray("turns");
        int left=1150-q.length()-note.length();
        if(rows!=null)for(int i=rows.length()-1;i>=Math.max(rows.length()-4,0);i--){
            JSONObject t=rows.getJSONObject(i);
            String row=USER+safe(t.getString("q"))+BOT+safe(t.getString("a"))+STOP;
            if(row.length()>left)break;
            left-=row.length();context.insert(0,row);
        }
        return PREFIX+prefix+context+USER+safe(q)+BOT+FAST;
    }
    JSONObject run(JSONObject request,File base,File patch) throws Exception {
        return runSeeded(request,base,patch,"",MAX);
    }
    JSONObject runSeeded(JSONObject request,File base,File patch,String prefix,int limit)throws Exception {
        String model=request.getString("model");
        if(!accepts(model))throw new Agent.Problem("请选择本地模型。");
        boolean tuned=PATCH.equals(model);
        String input=prompt(request)+safe(prefix);
        if(!base.isFile())throw new Agent.Problem("请先下载或导入 1.5B 底模。");
        sink.status(tuned?"正在加载本地模型与 LoRA":"正在加载原版底模");
        int count;
        try {
            System.loadLibrary("fish");
            count=answer(base.getAbsolutePath(),tuned?patch.getAbsolutePath():"-",input.getBytes(UTF_8),tuned?SCALE:0f,limit);
        } catch(LinkageError e){throw new Agent.Problem("本地引擎无法启动，需要 64 位 ARM 安卓系统。");}
        if(count<0||cancelled.getAsBoolean())throw new InterruptedIOException();
        flushText();
        String text=reply.toString();
        if(text.trim().isEmpty())throw new Agent.Problem("本轮没有生成正文。可以换种问法。");
        return Agent.obj("calculation",OfflineMath.check(request.getString("text")),"a",text,"model",model,"tokens",count,"truncated",count>=limit,"local",true);
    }
}
