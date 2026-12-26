package net.sky.fish;
import java.io.*;
import java.nio.file.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static net.sky.fish.Agent.obj;

/** Exercises the app's real request builder, SSE reader, and local policy on prerecorded answers. */
public class Replay {
    public static void main(String[] a) throws Exception {
        Agent core=new Agent(new JSONObject(new String(Files.readAllBytes(Paths.get(a[0])),UTF_8)));
        JSONArray items=new JSONObject(new String(Files.readAllBytes(Paths.get(a[1])),UTF_8)).getJSONArray("rows");
        BufferedReader reader=new BufferedReader(new InputStreamReader(System.in,UTF_8));
        String line;
        while((line=reader.readLine())!=null){
            JSONObject input=new JSONObject(line);
            String q=input.getString("text"),found=null;
            for(int j=0;j<items.length();j++)if(items.getJSONObject(j).getString("q").equals(q))found=items.getJSONObject(j).getString("a");
            if(found==null)throw new AssertionError("unrecorded question");
            final String answer=found;
            final int[] n={0};
            final JSONArray deltas=new JSONArray();
            JSONObject reply=core.run(input,req->{
                if(++n[0]!=1 || !req.getString("model").equals("deepseek-flash"))throw new AssertionError("unexpected backend");
                JSONArray m=req.getJSONArray("messages");
                if(!m.getJSONObject(m.length()-1).getString("content").equals(q))throw new AssertionError("mismatched prompt");
                StringBuilder events=new StringBuilder();
                for(int i=0;i<answer.length();i+=6)
                    events.append(AgentTest.packet(obj("content",answer.substring(i,Math.min(i+6,answer.length()))),null,0));
                events.append(AgentTest.packet(obj(),"stop",0));
                return AgentTest.feed(events.toString());
            },new Agent.Sink(){
                public void delta(String text){deltas.put(text);}
                public void status(String text){}
            });
            if(!answer.equals(reply.getString("a")))throw new AssertionError("unexpected removal");
            System.out.println(obj("reply",reply,"deltas",deltas,"calls",n[0]));
            System.out.flush();
        }
    }
}
