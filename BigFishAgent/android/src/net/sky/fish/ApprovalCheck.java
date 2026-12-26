package net.sky.fish;
import java.util.regex.*;

/** Narrow reasoning tool for a reporting channel subject to advance permission.
 * Does not decide if the approver is guilty, or infer that a real rule exists. */
final class ApprovalCheck {
    private static final Pattern GATE=Pattern.compile("(?:须|需|要|先|经)(?:先)?(?:征得|得到|取得|获得|拿到|通过|经|由)?([^，。；！？、,?！]{2,16}?)(?:的)?(?:许可|批准|同意|审批|批准通过)[，, ]{0,2}(?:之后|后|方可|才)(?:才|能|可|以|允许|准|方)*(公开|报道|披露|举报|上报|发布|投诉|反馈|曝光|反映|发声|递交|申诉|申报|报送|通报|报案)");
    static String analyze(String q){
        if(q.length()>230||!q.matches("(?s).*(风险|隐患|弊端|坏处|负面影响|问题在哪).*")||
                q.matches("(?s).*(不必|不需要|无需|不用|取消|禁止|免于|拒绝|未获|是否应|合法|翻译|改写|润色|好处|优点|几条|[二三四五两2-9](个|条|项|点)).*"))return "";
        Matcher m=GATE.matcher(q);
        if(!m.find())return "";
        String who=m.group(1).replaceFirst("^(?:先|征得|得到|取得|获得|拿到|通过)+","");
        String action=m.group(2);
        if(who.length()<2||!who.matches("[\\p{IsHan}A-Za-z0-9·]{2,16}")||m.find())return "";
        if(!q.matches("(?s).*(问题|违规|事故|缺陷|质量|污染|举报|申诉|投诉|隐患|安全|差错|隐瞒|监督|曝光).*"))return "";
        String risk=(action.equals("举报")||action.equals("投诉")||action.equals("申诉")||action.equals("报案"))?
            "当事人就可能失去及时求助的机会":"受影响的人就可能错过预警和采取防范措施的时机";
        return "如果"+who+"担心担责，就可能拖延甚至阻止"+action+"，"+risk+"。";
    }
}
