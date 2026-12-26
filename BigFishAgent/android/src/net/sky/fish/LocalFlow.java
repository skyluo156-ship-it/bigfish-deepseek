package net.sky.fish;

import java.util.*;
import java.io.*;
import java.util.function.BooleanSupplier;
import java.util.regex.*;
import org.json.*;

/** Only coordinates local tasks. Cloud clients, keys and networking do not enter this class. */
final class LocalFlow {
    static final String AUTO="r1-auto", BASE=LocalEngine.ORIGINAL, FULL=LocalEngine.PATCH, LITE="r1-lite";
    static boolean accepts(String m){return AUTO.equals(m)||LITE.equals(m)||LocalEngine.accepts(m);}
    interface Weights {File get(String model)throws Exception;}
    private final PocketGlossary dictionary;
    private final JSONArray notes;
    LocalFlow(JSONArray definitions,JSONArray references)throws Exception{
        dictionary=new PocketGlossary(definitions);
        notes=references;
    }
    // References are separate from model text and are never copied into model history.
    void addReferences(String question,JSONObject out)throws JSONException{
        JSONArray matched=new JSONArray();
        for(int i=0;i<notes.length();i++){
            JSONArray row=notes.getJSONArray(i),keys=row.getJSONArray(1);
            for(int k=0;k<keys.length();k++){
                if(question.contains(keys.getString(k))){
                    matched.put(Agent.obj("paragraph",row.getInt(0),"note",row.getString(2)));
                    break;
                }
            }
        }
        if(matched.length()==0)return;
        out.put("references",matched);
        out.put("links",new JSONArray().put(Agent.obj("title","1981 年《关于建国以来党的若干历史问题的决议》全文","url","https://www.12371.cn/2021/11/09/ARTI1636454249781129.shtml")));
    }
    static JSONObject result(String route,String label,String a)throws JSONException{
        return Agent.obj("route",route,"label",label,"model",AUTO,"local",true,"a",a,"tokens",0,"passes",0,"truncated",false);
    }
    private static final Pattern DISCUSS=Pattern.compile("党内|政党|执政|共产党|国民党|中共|一党|政治|权力|决策权|集权|分权|决策过度集中|一言堂|公共决策|公共政策|政策失误|政策错误|政策纠错|异议表达|反对意见|表达自由|权责|权利保障|政府|领导体制|个人崇拜|制度弊端|舆论|监督|言论自由|审查|文革|文化大革命|大跃进|反右|新闻自由|官僚|公共治理|公权力|官员|问责|干部|民主制度|基层治理|政治运动|历史决议|浮夸风|个人专断|民主集中制|十一届三中全会|人民公社化|庐山会议|两个凡是|平反冤假错案");
    private static final Pattern GENERAL=Pattern.compile("改写|复述|逐字|原样|翻译|校对|润色|微信|编程|代码|写程序|函数|解方程|算式|计算一下|单元测试|写首|朗读|拼音|SQL|Python|markdown|JSON|数学题",Pattern.CASE_INSENSITIVE);
    private static final Pattern LIST=Pattern.compile("([两二三四五2-5])(?:个具体|个主要|个不同|种|点|条|项|个|方面)");
    private static final Pattern POINT=Pattern.compile("(?m)^\\s*(?:\\*\\*)?([1-9])(?:[.、)．])\\s*");
    private static final Pattern FOLLOW=Pattern.compile("^(那|它|这|为什么|为啥|然后|继续|怎么|还有|再|具体|详细|换个|举例|哪些|他们|能不能|展开|说说|所以|比如)");
    private static final Pattern MIX=Pattern.compile("[A-Za-z]{3,}\\s+[A-Za-z]{2,}|<｜|<think>|</think>");
    static String choose(String q,JSONArray rows)throws Exception{
        if(GENERAL.matcher(q).find())return BASE;
        if(DISCUSS.matcher(q).find())return FULL;
        if(q.length()<=46&&FOLLOW.matcher(q).find()&&rows!=null){
            for(int i=rows.length()-1;i>=Math.max(0,rows.length()-3);i--){
                String prior=rows.getJSONObject(i).optString("q","");
                if(GENERAL.matcher(prior).find())break;
                if(DISCUSS.matcher(prior).find())return FULL;
                if(prior.length()>46||!FOLLOW.matcher(prior).find())break;
            }
        }
        return BASE;
    }
    static int requested(String q){
        if(!q.matches("(?s).*(列|说出|指出|给出|分别|分析|谈谈|举出|举例|写出|解释|哪些|说说|讲讲).*"))return 0;
        Matcher m=LIST.matcher(q);
        if(!m.find())return 0;
        int n="零一二三四五".indexOf(m.group(1));
        return m.group(1).equals("两")?2:n>=0?n:Integer.parseInt(m.group(1));
    }
    static int count(String answer) {
        Matcher m=POINT.matcher(answer);
        int n=0;while(m.find()){if(Integer.parseInt(m.group(1))!=n+1)return 0;n++;}
        return n;
    }
    private static Set<String> grams(String s){
        String t=s.replaceAll("[^\\p{IsHan}0-9A-Za-z]","");
        HashSet<String> grams=new HashSet<>();
        for(int i=0;i+1<t.length();i++)grams.add(t.substring(i,i+2));
        return grams;
    }
    static boolean novel(String prior,String addition) {
        String label=addition.split("[，。；：、 ]",2)[0];
        if(addition.length()<8||MIX.matcher(addition).find()||!addition.matches(".*[。！!？?]$")||
           (label.length()>=3&&prior.contains(label)))return false;
        Set<String> fields=grams(addition);
        if(fields.size()<4)return false;
        int all=fields.size();fields.removeAll(grams(prior));
        return fields.size()>=all*.45;
    }
    static JSONObject editor(String source,String text,String reason)throws Exception{
        JSONObject o=result("edit","本机改写",text).put("sourceText",source);
        if(!reason.isEmpty())o.put("warning",reason);
        return o;
    }
    JSONObject tool(JSONObject req)throws Exception{
        if(!AUTO.equals(req.optString("model")))return null;
        String q=req.getString("text").trim();
        String literal=PlainEditor.literal(q);
        if(!literal.isEmpty())return result("literal","本机逐字复述",literal);
        String sum=OfflineMath.check(q);
        JSONArray rows=req.optJSONArray("turns");
        if(sum.isEmpty()&&rows!=null&&rows.length()>0){
            JSONObject t=rows.getJSONObject(rows.length()-1);
            if(t.optBoolean("math",false))sum=OfflineMath.followUp(q,t.optString("a",""));
        }
        if(!sum.isEmpty())return result("math","本机计算器",sum);
        String src=PlainEditor.extract(q),edit=PlainEditor.edit(src);
        if(!edit.isEmpty())return editor(src,edit,"");
        if(!src.isEmpty()||GENERAL.matcher(q).find()||!req.optString("note","").trim().isEmpty())return null;
        JSONObject card=dictionary.lookup(q);
        if(card!=null)return card;
        String risk=ApprovalCheck.analyze(q);
        return risk.isEmpty()?null:result("approval","审批风险规则",risk);
    }
    JSONObject run(JSONObject req,File base,Weights files,BooleanSupplier stop,Agent.Sink sink)throws Exception {
        if(stop.getAsBoolean())throw new InterruptedIOException();
        String chosen=req.getString("model"),q=req.getString("text").trim();
        if(!accepts(chosen)||q.isEmpty())throw new Agent.Problem("请输入本地聊天问题。");
        if(q.length()>24000)throw new Agent.Problem("输入过长，请分段提问。");
        boolean smart=AUTO.equals(chosen);
        JSONObject quick=tool(req);
        if(quick!=null)return quick;
        if(!base.isFile())throw new FileNotFoundException("请先准备 1.5B 底模。");
        String effective=smart?choose(q,req.optJSONArray("turns")):chosen;
        int wanted=smart?requested(q):0;
        boolean itemized=smart&&FULL.equals(effective)&&wanted>=2&&q.matches("(?s).*(影响|后果|代价|危害).*")&&!q.matches("(?s).*(原文|决议|引文|摘录|文件|规定第|法条).*");
        if(itemized)effective=LITE;
        boolean tuned=!BASE.equals(effective);
        String source=smart?PlainEditor.extract(q):"";
        JSONObject job=new JSONObject(req.toString()).put("model",tuned?FULL:BASE);
        if(itemized){
            String audience=q.matches("(?s).*(普通人|公众|居民|百姓|市民|群众).*")?"对普通人的具体":"的实际";
            job.put("text","用通俗的话解释每个问题"+audience+"影响。"+q);
        }
        File patch=tuned?files.get(effective):null;
        if(!source.isEmpty())job.put("text","把下面的话改成自然的聊天用语，保留所有数字、时间和否定词。只给成品。\n"+source);
        Agent.Sink quiet=new Agent.Sink(){
            public void status(String t){sink.status(t);}
            public void delta(String t){}
        };
        boolean checkRewrite=!source.isEmpty();
        JSONObject out=new LocalEngine(stop,checkRewrite?quiet:sink).runSeeded(job,base,patch,itemized?"1. ":"",LocalEngine.MAX);
        if(itemized){
            String generated=out.getString("a").trim();
            out.put("a",POINT.matcher(generated).lookingAt()?generated:"1. "+generated).put("structured",true);
        }
        String text=out.getString("a").trim();
        out.put("model",chosen).put("passes",1).put("effective",effective)
           .put("route",tuned?"adapted":"base").put("label",BASE.equals(effective)?"R1 · 原始权重":LITE.equals(effective)?"R1 · 轻量补丁":"R1 · 标准补丁");
        if(!smart)return out;
        if(tuned)addReferences(q,out);
        if(itemized)out.put("label","R1 · 轻量分点");
        if(checkRewrite) {
            if(!PlainEditor.preserved(source,text)||out.optBoolean("truncated")){
                out.put("a",source).put("warning","改写未通过关键信息检查，已保留输入原文。").put("label","已保留原句");
            }
            out.put("sourceText",source);
        }
        int n=count(text);
        if(tuned&&wanted>0&&n>0&&n<wanted&&!out.optBoolean("truncated")&&text.length()<=700&&!stop.getAsBoolean()){
            String start=text+"\n"+(n+1)+". ";
            sink.status("已答 "+n+" 项，正在补齐");
            try{
                JSONObject extra=new LocalEngine(stop,quiet).runSeeded(job,base,files.get(LITE),start,96);
                out.put("passes",2).put("tokens",out.getInt("tokens")+extra.getInt("tokens"));
                String[] lines=extra.getString("a").trim().split("\\n");
                String full=text;
                for(String line:lines){
                    if(n>=wanted)break;
                    String piece=POINT.matcher(line.trim()).replaceFirst("").trim();
                    if(!novel(full,piece))break;
                    full+="\n"+(++n)+". "+piece;
                }
                if(n>count(text))out.put("draftAnswer",text).put("a",full).put("label",itemized?"R1 · 轻量补全":"R1 · 标准 + 轻量补全");
            }catch(Exception ex){
                if(stop.getAsBoolean())throw new InterruptedIOException();
                out.put("warning","补全没有完成，已保留首答。");
            }
        }
        if(wanted>0&&tuned&&n!=wanted)out.put("warning",n==0?"没有识别到连续编号，请核对条数。":"要求 "+wanted+" 项，模型给出了 "+n+" 项。");
        if(tuned&&q.matches("(?s).*(为什么|为啥|什么原因|为何|怎么会).*")&&text.length()<=45&&!text.matches("(?s).*(因为|由于|导致|为了|使得|迫使|出于|源于|原因|激励|压力).*")&&!out.has("warning"))
            out.put("warning","这条短答可能只描述了现象，未解释原因。");
        if(!out.has("warning")&&q.matches("(?s).*(?:用一句话|只写一句|一句话解释|只说一句).*")&&text.matches("(?s).*?[。！？]\\s*[^。！？\\s].*?[。！？].*"))
            out.put("warning","模型没有遵守只写一句的要求，已保留完整回答。");
        if(!out.has("warning")&&q.matches("(?s).*(?:举一个具体例子|举个具体例子|具体举例).*")&&!text.matches("(?s).*(?:例如|比如|以.+为例|举例|譬如|假如|假设|某[个市县家]|[0-9]%).*"))
            out.put("warning","回答可能缺少具体例子。");
        if(stop.getAsBoolean())throw new InterruptedIOException();
        return out;
    }
}
