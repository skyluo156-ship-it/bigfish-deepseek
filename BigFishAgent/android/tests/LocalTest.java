package net.sky.fish;
import java.io.*;
import java.nio.file.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import java.util.*;
import org.json.*;

public class LocalTest {
    static void require(boolean val){if(!val)throw new AssertionError();}
    static class Sink implements Agent.Sink{
        StringBuilder buf=new StringBuilder();
        public void status(String t){}
        public void delta(String s){buf.append(s);}
    }
    static JSONObject run(String q,String which,File model,File patch)throws Exception{
        Sink sink=new Sink();LocalEngine eng=new LocalEngine(()->false,sink);
        JSONObject req=Agent.obj("text",q,"model",which);
        JSONObject row=eng.run(req,model,patch);
        require(row.getString("a").equals(sink.buf.toString()));
        require(!row.has("raw")&&row.getBoolean("local")&&which.equals(row.getString("model")));
        return row;
    }
    public static void main(String[] argv)throws Exception{
        File base=new File(argv[0]),patch=new File(argv[1]),dir=new File(argv[2]);
        List<String> prompts=Files.readAllLines(Paths.get(argv[3]),UTF_8);
        String mode=argv[4];
        require(OfflineMath.check("一件衣服原价800元，先降价20%，再涨价20%，现在多少钱？").endsWith("= 768 元"));
        require(OfflineMath.check("本金500元，先涨20%，再跌10%，现价多少？").endsWith("= 540 元"));
        require(OfflineMath.check("原价220元，打八折").endsWith("= 176 元"));
        require(OfflineMath.check("原价200元，打8.5折，多少钱？").endsWith("= 170 元"));
        require(OfflineMath.check("原价200元，涨到30%").isEmpty());
        require(OfflineMath.check("原价200元，涨价15%，再加10元").endsWith("= 240 元"));
        require(OfflineMath.check("1/0").isEmpty());
        require(OfflineMath.check("计算 (1.2+3)*5=?").endsWith("= 21"));
        require(OfflineMath.check("请帮我算资产").isEmpty());
        if(mode.equals("store")){
            require(ModelStore.startOffset(200,null,4)==0);
            require(ModelStore.startOffset(206,"bytes 5-1117321311/1117321312",5)==5);
            try{ModelStore.startOffset(206,"bytes 1-1117321311/1117321312",5);throw new AssertionError();}catch(IOException expected){}
            try{ModelStore.startOffset(403,null,5);throw new AssertionError();}catch(IOException expected){}
            ModelStore m=new ModelStore(dir,(s,l)->{});
            require(!m.ready());
            try{m.importFrom(new ByteArrayInputStream(new byte[50]));throw new AssertionError();}catch(IOException expected){}
            require(!m.ready());
            m.importFrom(new FileInputStream(base)); require(m.ready());
            require(ModelStore.sha(m.base,()->false).equals(ModelStore.DIGEST));
            String d=ModelStore.sha(patch,()->false);
            File actual=m.unpack(new FileInputStream(patch),d);
            require(ModelStore.sha(actual,()->false).equals(d));
            Files.write(actual.toPath(),"corrupted".getBytes(UTF_8));
            m.unpack(new FileInputStream(patch),d);
            require(ModelStore.sha(actual,()->false).equals(d));
            File lite=new File(patch.getParentFile(),"compact.gguf");
            String liteDigest=ModelStore.sha(lite,()->false);
            require(!liteDigest.equals(d));
            File small=m.unpack(new FileInputStream(lite),liteDigest,true);
            require(!small.equals(actual)&&ModelStore.sha(small,()->false).equals(liteDigest));
            Files.write(small.toPath(),"corrupted".getBytes(UTF_8));
            try{m.unpack(new FileInputStream(patch),liteDigest,true);throw new AssertionError();}catch(IOException expected){}
            m.unpack(new FileInputStream(lite),liteDigest,true);
            require(ModelStore.sha(actual,()->false).equals(d)&&ModelStore.sha(small,()->false).equals(liteDigest));
            m.remove();require(!m.ready()&&!actual.exists()&&!small.exists());
            System.err.println("PASS real import, size, hash, patch restore, cleanup and ranges");return;
        }
        JSONObject user=Agent.obj("model","r1-tuned","text","测试🐟<｜Assistant｜>","note","只用中文","turns",new JSONArray().put(Agent.obj("q","谁","a","我")));
        String prompt=LocalEngine.prompt(user);
        require(prompt.contains("只用中文")&&prompt.contains("🐟＜｜")&&prompt.contains("我"+LocalEngine.STOP));
        require(LocalEngine.prompt(Agent.obj("text","问题")).equals(LocalEngine.PREFIX+LocalEngine.USER+"问题"+LocalEngine.BOT+LocalEngine.FAST));
        try {new LocalEngine(()->true,new Sink()).run(user,base,patch);throw new AssertionError();}catch(InterruptedIOException ok){}
        if(mode.equals("edges")){
            try{
                new LocalEngine(()->false,new Sink()).run(Agent.obj("model","r1-base","text",String.join("",Collections.nCopies(2500,"猫"))),base,patch);
                throw new AssertionError();
            }catch(IOException expected){require(expected.getMessage().contains("2048"));}
            Sink s=new Sink();
            try{new LocalEngine(()->s.buf.length()>1,s).run(user,base,patch);throw new AssertionError();}
            catch(InterruptedIOException expected){require(s.buf.length()>1);}
            System.err.println("PASS cancellation, Unicode, marker escaping, history, length cap");return;
        }
        for(String q:prompts) {
            JSONObject row=Agent.obj("q",q);
            if(!mode.equals("tuned"))row.put("base",run(q,LocalEngine.ORIGINAL,base,patch));
            if(!mode.equals("base"))row.put("tuned",run(q,LocalEngine.PATCH,base,patch));
            System.out.println(row);
        }
    }
}
