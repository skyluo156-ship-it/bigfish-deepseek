package net.sky.fish;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static net.sky.fish.Agent.obj;
import static java.nio.charset.StandardCharsets.UTF_8;
public class AgentTest {
    static int tests;
    static void ok(boolean result) {
        tests++;
        if(!result) throw new AssertionError("check "+tests);
    }
    static String packet(JSONObject data,String end,int usage) throws Exception{
        JSONObject j=obj("choices",new JSONArray().put(obj("delta",data,"finish_reason",end==null?JSONObject.NULL:end)));
        if(usage>0) j.put("usage",obj("total_tokens",usage));
        return "data: "+j+"\n\n";
    }
    static BufferedReader feed(String raw){return new BufferedReader(new StringReader(": keep-alive\n\n"+raw+"data: [DONE]\n\n"));}
    static JSONArray calls(String... args) throws Exception {
        JSONArray r=new JSONArray();
        for(int i=0;i<args.length;i++){
            JSONObject x=obj("name","calculate","arguments",args[i]);
            r.put(obj("index",i,"id","c"+i,"type","function","function",x));
        }
        return r;
    }
    static class Ui implements Agent.Sink{
        StringBuilder shown=new StringBuilder();
        public void delta(String s){shown.append(s);}
        public void status(String s){}
    }
    public static void main(String[] args)throws Exception{
        Agent a=new Agent(new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),UTF_8)));
        String stock="当然可以！权限不足，无法写入。希望这能帮到你！";
        ok(a.polish(stock,2,"为什么").equals("权限不足，无法写入。"));
        ok(a.polish(stock,0,"为什么").equals(stock));
        ok(a.polish(stock,1,"为什么").equals(stock));
        ok(a.polish(stock,3,"逐字复述").equals(stock));
        ok(a.polish("当然可以！```print(5)```",2,"演示").startsWith("当然可以"));
        ok(a.polish("当然可以！",2,"可以吗").equals("当然可以！"));
        ok(a.polish("我不能提供缺失的凭据。",3,"能吗").equals("我不能提供缺失的凭据。"));
        ok(a.polish("原话是“希望这能帮到你！”",3,"说呢").contains("希望"));
        ok(a.polish("很抱歉，我无法访问你的相册。",2,"能看到吗").equals("我无法访问你的相册。"));
        ok(a.polish("很抱歉，我无法访问你的相册。",3,"照抄这句话").equals("很抱歉，我无法访问你的相册。"));
        ok(a.polish("很抱歉，我昨天来晚了。",3,"帮我写").equals("很抱歉，我昨天来晚了。"));
        ok(Calculator.run("0.1+0.2").equals("0.3"));
        ok(Calculator.run("(-2.5+5)*4/2").equals("5"));
        ok(Calculator.run("800×(1-15%)").equals("680"));
        for(String s:Arrays.asList("1/0","(1+2","1;test","2^10","1 2","System.exit(0)","1e99999999")){
            try{Calculator.run(s);ok(false);}catch(RuntimeException good){ok(true);}
        }
        ok(Agent.execute(obj("function",obj("name","delete","arguments","{}"))).contains("未开放"));
        ArrayList<JSONObject> sent=new ArrayList<>();
        JSONObject base=obj("text","那要多少钱？","style",2,"think",true,"note","预算五百",
             "turns",new JSONArray().put(obj("q","每份10元","a","记下了。")));
        Ui ui=new Ui();
        JSONObject out=a.run(base,req->{
            sent.add(new JSONObject(req.toString()));
            if(sent.size()==1){
                JSONArray fn=calls("{\"expression\":\"2+","{\"expression\":\"8*5\"}");
                JSONArray tail=new JSONArray().put(obj("index",0,"function",obj("arguments","3\"}")));
                return feed(packet(obj("reasoning_content","INTERNAL","tool_calls",fn),null,0)+packet(obj("tool_calls",tail),"tool_calls",31));
            }
            return feed(packet(obj("content","当然可以！"),null,0)+packet(obj("content","就是四十元。"),"stop",22));
        },ui);
        ok(sent.size()==2);
        ok(sent.get(0).getString("model").equals(Agent.FLASH));
        ok(sent.get(0).getJSONArray("messages").length()==4);
        ok(sent.get(0).getJSONArray("messages").getJSONObject(0).getString("content").contains("预算五百"));
        ok(!sent.get(0).toString().contains("deepseek_web_search"));
        ok(sent.get(1).getJSONArray("messages").getJSONObject(4).getString("reasoning_content").equals("INTERNAL"));
        ok(sent.get(1).getJSONArray("messages").getJSONObject(5).getString("content").contains("5"));
        ok(sent.get(1).getJSONArray("messages").getJSONObject(6).getString("content").contains("40"));
        ok(!ui.shown.toString().contains("INTERNAL")&&!out.toString().contains("INTERNAL"));
        ok(out.getInt("tokens")==53&&out.getInt("calls")==2);
        ok(out.getString("a").equals("就是四十元。")&&out.has("raw"));
        JSONObject web=a.run(obj("text","今天呢","web",true,"model","pro"),req->{
            ok(req.getString("model").equals("deepseek-v4-pro"));
            ok(req.getJSONArray("tools").getJSONObject(0).getString("type").equals("deepseek_web_search"));
            ok(!req.toString().contains("calculate"));
            JSONArray ann=new JSONArray();
            for(String url:Arrays.asList("javascript:do()","https://example.org","https://example.org"))
                ann.put(obj("url_citation",obj("url",url,"title","来源")));
            return feed(packet(obj("content","查到了。","annotations",ann),"stop",15));
        },new Ui());
        ok(web.getBoolean("searched") && web.getJSONArray("links").length()==1);
        for(String reason:Arrays.asList("content_filter","insufficient_system_resource","")){
            try{a.run(base,req->feed(packet(obj("content","部分文本"),reason,0)),new Ui());ok(false);}
            catch(Agent.Problem good){ok(true);}
        }
        try{a.run(base,req->feed(packet(obj("content","尚未完成"),null,0)),new Ui());ok(false);}
        catch(Agent.Problem good){ok(good.getMessage().contains("连接中断"));}
        a.run(obj("text","用一段话解释什么是最小权限原则。"),req->{
            ok(req.getJSONArray("messages").getJSONObject(0).getString("content").contains("不列优点"));
            return feed(packet(obj("content","例子"),"stop",7));
        },new Ui());
        int[] rounds={0};
        try{a.run(base,req->{rounds[0]++;return feed(packet(obj("tool_calls",calls("{}")),"tool_calls",0));},new Ui());ok(false);}
        catch(Agent.Problem good){ok(rounds[0]==3);}
        JSONArray history=new JSONArray();
        for(int i=0;i<35;i++) history.put(obj("q","old"+i,"a","Answer"+i));
        a.run(obj("text","hi","turns",history),req->{
            JSONArray msgs=req.getJSONArray("messages");
            ok(msgs.length()==50&&msgs.getJSONObject(1).getString("content").equals("old11"));
            ok(msgs.getJSONObject(49).getString("content").equals("hi"));
            return feed(packet(obj("content","hi"),"stop",10));
        },new Ui());
        ok(Client.error(401).contains("Key")&&Client.error(402).contains("余额")&&Client.error(429).contains("频繁"));
        JSONObject config=new JSONObject(new String(Files.readAllBytes(Paths.get(args[0])),UTF_8));
        Direct d=new Direct(config);
        String sample="当然可以！先说结论：我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。希望这能帮到你！";
        String[] expected={sample,
            "先说结论：我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。",
            "我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。",
            "我选二号。二号少走十分钟。","我选二号。二号少走十分钟。"};
        for(int n=0;n<=4;n++){
            int[] times={0};
            JSONObject r=a.run(obj("text","路线怎么选？","style",2,"armor",n),req->{
                times[0]++;return feed(packet(obj("content",sample),"stop",10));
            },new Ui());
            ok(times[0]==1);
            ok(r.getString("a").equals(expected[n]));
            ok(n==0?!r.has("raw"):r.getString("raw").equals(sample));
            System.out.println("L"+n+"  "+r.getString("a"));
        }
        ok(d.local("两者各有利弊。",3).equals("两者各有利弊。"));
        ok(d.local("先看剩余空间。值得注意的是，无法写入时不要反复重装。",3).equals("先看剩余空间。无法写入时不要反复重装。"));
        ok(d.local("作为一个AI助手，我无法访问你手机的相册。",3).equals("我无法访问你手机的相册。"));
        ok(d.local("选甲要多花20元。总之，选甲要多花21元。",3).contains("21元"));
        ok(d.local("如果雨停就走。总之，如果雨停也不能走。",3).contains("不能走"));
        ok(d.local("这要看预算。预算少就选二号。",3).contains("预算少"));
        ok(d.local("先说结论：我选甲。两者各有优劣。乙贵三千。",2).contains("各有优劣"));
        ok(d.local("这个问题比较复杂。你无法登录是因为 Key 已过期。",3).startsWith("你无法"));
        ok(d.local("我说的是“先说结论：”。总之，你得留着。",3).contains("先说结论"));
        ok(d.local("这是代码。\n```\n当然可以！\n```",3).contains("当然可以"));
        ok(d.local("这需要根据具体情况具体分析。",3).length()>0);
        ok(d.local("你说得太对了！具体情况需要具体分析。除非你解锁，否则不会启动。",3).equals("除非你解锁，否则不会启动。"));
        ok(d.local("先说结论：我反对。总之，我反对。",3).contains("反对"));
        ok(Direct.route("那你呢",true).equals("follow"));
        ok(Direct.route("太离谱了哈哈",true).equals("chat"));
        ok(Direct.route("你选哪个？",false).equals("choose"));
        ok(Direct.route("为什么一直登录失败",true).equals("fix"));
        ok(d.guidance(3,"继续",new JSONArray().put(obj("a","这是一个好问题，行。")).put(obj("a","这是一个好问题，好。"))).contains("前两次开头"));
        ok(d.guidance(0,"继续",null).isEmpty());
        String plain="我会先把购物车做完，让两台手机能接到同一份订单。对这个问题可以从多个角度进行全面综合考虑。是否上线取决于验收，不能超过500元。";
        ok(d.canEdit("怎么排期",plain));
        ok(!d.canEdit("逐项解释每一个环节",plain));
        ok(!d.canEdit("解释一下","文字太短。"));
        ok(d.editor("预算不能超过200元。两者各有优劣但不能盲选。")==null);
        ok(d.apply(plain,"{\"drop\":[1]}").equals("我会先把购物车做完，让两台手机能接到同一份订单。是否上线取决于验收，不能超过500元。"));
        for(String item:Arrays.asList("[0]","[2]","[-1]","[88]","[1,1]","[1.1]","[\"1\"]","[]"))
            ok(d.apply(plain,"{\"drop\":"+item+"}").equals(plain));
        for(String marker:Arrays.asList("可能","不行","500元","除非","有风险","无法","仅限","必须","只有","若","没法","仍需 2 天")){
            String original="我会先把购物车做完，让两台手机能接到同一份订单。综合考虑"+marker+"。";
            ok(d.apply(original,"{\"drop\":[1]}").equals(original));
        }
        for(String code:Arrays.asList("edited","fallback","kept","offline")){
            int[] times={0},first={0};
            Ui consumer=new Ui(){
                @Override public void firstAnswer(JSONObject ans){first[0]++;if(!ans.optString("a").equals(plain))throw new AssertionError();}
            };
            JSONObject o=a.run(obj("model","pro","text","怎么排期","note","不应带入精简请求","armor",4,"think",true),req->{
                if(++times[0]==1)return feed(packet(obj("content",plain),"stop",44));
                ok(req.getString("model").equals(Agent.FLASH)&&req.getJSONArray("messages").length()==2);
                ok(!req.toString().contains("不应带入精简请求")&&!req.has("tools")&&req.getJSONObject("thinking").getString("type").equals("disabled"));
                if(code.equals("offline"))throw new IOException();
                return feed(packet(obj("content",code.equals("edited")?"{\"drop\":[1]}":code.equals("kept")?"{\"drop\":[2]}":"bad"),"stop",11));
            },consumer);
            ok(times[0]==2&&first[0]==1);
            ok(o.getInt("tokens")== (code.equals("offline")?44:55));
            ok(o.getString("revision").equals(code.equals("offline")?"fallback":code));
            ok(code.equals("edited")?o.has("raw")&&!o.getString("a").contains("综合考虑"):o.getString("a").equals(plain));
            ok(!consumer.shown.toString().contains("drop"));
        }
        for(JSONObject job:Arrays.asList(obj("text","怎么排期","armor",3), obj("text","怎么排期","armor",4,"web",true), obj("text","逐字复述","armor",4),obj("text","写代码","armor",4))){
            int[] times={0};
            a.run(job,req->{times[0]++;return feed(packet(obj("content",plain),"stop",12));},new Ui());
            ok(times[0]==1);
        }
        JSONObject noFluff=a.run(obj("text","别说套话，怎么选？","armor",3),req->feed(packet(obj("content",sample),"stop",12)),new Ui());
        ok(noFluff.getString("a").equals(expected[3]));
        String lead="先限制程序的权限。这样确保了系统的安全性和稳定性。";
        String tail="它在日常维护中至关重要，确保了系统的正常运行和数据的安全性。";
        ok(d.local(lead+tail,3).equals(lead));
        ok(d.local(lead+tail,2).equals(lead+tail));
        ok(d.local(lead+tail.replace("系统","3台系统"),3).contains("3台"));
        ok(d.local(lead+tail.replace("日常","某些条件下的"),3).contains("某些条件下"));
        ok(d.local(lead+tail.replace("日常","非日常"),3).contains("非日常"));
        System.out.println("PASS "+tests+" assertions");
    }
}
