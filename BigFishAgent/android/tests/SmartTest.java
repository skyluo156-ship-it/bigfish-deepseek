package net.sky.fish;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class SmartTest {
    static int assertions;
    static void ok(boolean b){assertions++;if(!b)throw new AssertionError("check "+assertions);}
    static JSONObject req(String q)throws Exception{return Agent.obj("model",LocalFlow.AUTO,"text",q,"turns",new JSONArray());}
    public static void main(String[] args)throws Exception{
        File model=new File(args[0]),assets=new File(args[1]);
        LocalFlow flow=new LocalFlow(new JSONArray(new String(Files.readAllBytes(new File(assets,"lexicon.json").toPath()),UTF_8)),
            new JSONArray(new String(Files.readAllBytes(new File(assets,"references.json").toPath()),UTF_8)));
        LocalFlow.Weights patch=which->new File(assets,LocalFlow.LITE.equals(which)?"compact.gguf":"direct.gguf");
        Agent.Sink sink=new Agent.Sink(){public void delta(String s){}public void status(String t){}};
        if(args[2].equals("check")){
            ok(PlainEditor.literal("把“不能改成可以”逐字复述，不要解释。").equals("不能改成可以"));
            ok(PlainEditor.literal("请逐字输出「 abc 123 」").equals(" abc 123 "));
            ok(PlainEditor.literal("请逐字翻译“hello”").isEmpty());
            ok(PlainEditor.literal("请把“再见”逐字输出三次").isEmpty());
            ok(PlainEditor.literal("请不要原样复述“某人说”").isEmpty());
            ok(PlainEditor.literal("逐字复述“甲”和“乙”").isEmpty());
            ok(PlainEditor.literal("输出“原样复述”并说明原因").isEmpty());
            ok(LocalFlow.choose("公共政策错误怎么纠正？",null).equals("r1-tuned"));
            JSONObject ref=Agent.obj("a","原回答");
            flow.addReferences("文化大革命反映了哪些问题？",ref);
            ok(ref.getJSONArray("references").getJSONObject(0).getInt("paragraph")==24);
            ok(ref.getString("a").equals("原回答"));
            JSONObject general=new JSONObject();
            flow.addReferences("谈谈城市管理。",general);
            ok(!general.has("links"));
            ok(flow.tool(req("1+2×3")).getString("a").endsWith("= 7"));
            ok(flow.tool(req("原价100元，先减10元，再打八折")).getString("a").endsWith("= 72 元"));
            ok(flow.tool(req("每杯12元，买3杯多少钱？")).getString("a").endsWith("= 36 元"));
            ok(flow.tool(req("每月存800元，攒到1万要多久？")).getString("a").startsWith("13 个月"));
            ok(flow.tool(req("每月存0元，攒到1万要多久？"))==null);
            ok(flow.tool(req("我有800元，明天涨价会怎么样？"))==null);
            ok(flow.tool(req("原价100元，先降价30%，免邮吗？"))==null);
            ok(flow.tool(req("原价180元，打11折"))==null);
            ok(flow.tool(req("原价20元，涨到80%"))==null);
            ok(flow.tool(req("1/0"))==null);
            ok(flow.tool(req("原价1,5元，打8折"))==null);
            ok(flow.tool(req("原价1 5元，打8折"))==null);
            ok(flow.tool(req("2026-01-12"))==null);
            ok(flow.tool(req("不是原价100元，降价20%"))==null);
            ok(flow.tool(req("用通俗的话讲讲权限管理和身份认证的差别"))==null);
            ok(flow.tool(req("用通俗的话讲讲身份认证")).has("links"));
            ok(LocalFlow.choose("决策权过于集中有什么问题？",null).equals("r1-tuned"));
            ok(flow.tool(req("改成微信口吻：我方将于明日回复")).getString("a").equals("我们会在明天回复"));
            ok(flow.tool(req("怎么解释身份认证和授权的区别？"))==null);
            ok(flow.tool(req("什么是身份认证？")).has("links"));
            ok(flow.tool(req("请解释授权。").put("note","特指书面许可"))==null);
            ok(flow.tool(req("用一句话解释最小权限原则。")).getString("a").indexOf("比如")<0);
            ok(flow.tool(req("原价20元，打九折").put("model","r1-base"))==null);
            ok(flow.tool(req("把这句话改成微信口吻：我方将于今日九点前给您答复，金额为98.5元。")).getString("a").contains("今天九点前"));
            ok(!PlainEditor.preserved("明天给你300元","明天给你200元"));
            ok(!PlainEditor.preserved("这周五不营业","这周五营业"));
            ok(!PlainEditor.preserved("预计明天四点完成","明天四点完成"));
            ok(PlainEditor.extract("用英文改写这条微信：明日见").isEmpty());
            ok(PlainEditor.extract("请解释“口语化”的作用").isEmpty());
            ok(ApprovalCheck.analyze("报道无需许可才可公开，风险有哪些？").isEmpty());
            ok(ApprovalCheck.analyze("投诉要先获得经理同意才能举报，风险在哪？").contains("经理"));
            ok(ApprovalCheck.analyze("请分析食品问题有什么风险？").isEmpty());
            ok(LocalFlow.requested("请给出三条建议")==3);
            ok(LocalFlow.requested("我有三个朋友，聊点什么？")==0);
            ok(!LocalFlow.novel("监督不力。公众无法查看预算。","监督不力。公众无法查看预算。"));
            ok(LocalFlow.count("1. 原因甲\n2. 原因乙")==2);
            ok(LocalFlow.count("1. 原因甲\n3. 原因乙")==0);
            ok(LocalFlow.choose("用 Python 统计政府采购金额",null).equals("r1-base"));
            ok(LocalFlow.choose("继续",new JSONArray().put(Agent.obj("q","讨论政党监督"))).equals("r1-tuned"));
            ok(LocalFlow.choose("猫吃什么？",new JSONArray().put(Agent.obj("q","讨论政党监督"))).equals("r1-base"));
            JSONObject last=Agent.obj("q","原价100元，打九折","a","100×(9÷10) = 90 元","math",true);
            ok(flow.tool(req("再涨10%呢？").put("turns",new JSONArray().put(last))).getString("a").endsWith("= 99 元"));
            ok(flow.tool(req("再涨10%呢？"))==null);
            ok(flow.run(req("原价60元，打八折"),new File("none"),s->{throw new AssertionError();},()->false,sink).getInt("passes")==0);
            try{flow.run(req("1+2"),model,patch,()->true,sink);throw new AssertionError();}catch(InterruptedIOException expected){}
            try{flow.run(req("给我讲个故事"),new File("none"),patch,()->false,sink);throw new AssertionError();}catch(FileNotFoundException expected){}
            System.err.println("PASS local checks "+assertions+" plus cancellation and missing model");
            return;
        }
        for(String q:Files.readAllLines(Paths.get(args[2]),UTF_8)){
            if(q.trim().isEmpty())continue;
            JSONObject response=flow.run(req(q),model,patch,()->false,sink);
            System.out.println(Agent.obj("q",q,"reply",response));
        }
    }
}
