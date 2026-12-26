package net.sky.fish;

import java.util.regex.*;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Recognize a small set of complete, unambiguous tasks. Fail closed on unconsumed words. */
final class OfflineMath {
    private static final String NUMBER="([0-9]{1,12}(?:\\.[0-9]{1,6})?)";
    private static final String UNIT="(?:元|块钱|块)";
    private static final Pattern START=Pattern.compile("^(?:(?:[^0-9，,。？?不没非负无]{0,24}?(?:原价|初始价格|起价|价格|售价|现价|本金|起始金额|定价)(?:是|为)?)|(?:有|从)?)"+NUMBER+UNIT);
    private static final Pattern STEP=Pattern.compile("(?:然后|接着|随后|再|先|又)?(上涨|上升|提高|增加|涨价|涨|下降|下跌|降低|减少|降价|跌|降|打|减去|加上|减|加)(?:了)?"+NUMBER+"(%|折|元|块钱|块)");
    private static final Pattern END=Pattern.compile("(?:现在|最后|最终|目前|请问|一共|还|总共|变成|价格|现价|售价|实付|是|为|值|卖|有|要|还剩|剩下|多少钱|多少元|多少|几元|怎么算|等于几|[？?。！!])*");
    private static final Pattern DISCOUNT=Pattern.compile("打([一二三四五六七八九])([一二三四五六七八九])?折");
    private static final Pattern SAVINGS=Pattern.compile("^(?:我)?每(?:个)?月(?:能|想|可以|固定)?(?:存下|存|攒下|攒)"+NUMBER+UNIT+"(?:想|要|目标是)?(?:存到|存够|攒到|攒够|凑够|达到)?"+NUMBER+"(万)?(?:元|块钱|块)?(?:大概|总共)?(?:需要|要|得|得等)?(?:多长时间|多久|几个月|多少个月|多少月)[？?。]?$");
    private static final Pattern QUANTITY=Pattern.compile("^(?:每|一)(件|杯|份|个|张|本|瓶|盒|台|包|天|月|小时)"+NUMBER+UNIT+"(?:买|买了|共|连续|一共)?"+NUMBER+"(?:个)?\\1(?:一共|总共|共|合计|实付|需要|要|是)*(?:多少钱|多少元|多少|几元)[？?。]?$");
    private static String discounts(String text){
        String digits="零一二三四五六七八九";
        Matcher m=DISCOUNT.matcher(text);
        StringBuffer out=new StringBuffer();
        while(m.find())m.appendReplacement(out,"打"+digits.indexOf(m.group(1))+(m.group(2)==null?"":"."+digits.indexOf(m.group(2)))+"折");
        m.appendTail(out);
        return out.toString();
    }
    private static String calc(String e){return e+" = "+Calculator.run(e);}
    static String check(String input) {
        if(input.length()>160)return "";
        if(input.matches("(?s).*[0-9](?:[，,、]|\\s)+[0-9].*"))return "";
        String q=discounts(input.replaceAll("\\s+","").replace('％','%'));
        try{
            if(q.matches("[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}[?？。]?"))return "";
            String e=q.replaceFirst("^(?:计算一下|请计算|算一下|计算|帮我算|算算|求值)[：:]?","")
                      .replaceFirst("(?:等于多少|是多少|=)?[?？。]?$","");
            if(e.matches("[()（）0-9+%.*×/÷−-]+")&&e.matches(".*[+*×/÷−-].*"))return calc(e);
            q=q.replaceAll("[，,、]","");
            Matcher m=SAVINGS.matcher(q);
            if(m.matches()){
                BigDecimal each=new BigDecimal(m.group(1)),goal=new BigDecimal(m.group(2)).movePointRight(m.group(3)==null?0:4);
                if(each.signum()<=0||goal.signum()<=0)return "";
                String months=goal.divide(each,0,RoundingMode.CEILING).toPlainString();
                return months+" 个月。按从零开始、每月存一次、不算利息计算。\n"+goal.stripTrailingZeros().toPlainString()+" ÷ "+each.toPlainString()+"，不足一个月按一个月算。";
            }
            m=QUANTITY.matcher(q);
            if(m.matches())return calc(m.group(2)+"×"+m.group(3))+" 元";
            Matcher start=START.matcher(q);
            if(!start.find())return "";
            StringBuilder exp=new StringBuilder(start.group(1));
            String tail=q.substring(start.end());
            int steps=0;
            while(steps<6){
                m=STEP.matcher(tail);
                if(!m.lookingAt())break;
                String word=m.group(1),n=m.group(2),unit=m.group(3);
                boolean up="上涨上升提高增加涨价涨加上".contains(word);
                if(word.equals("打")){
                    if(!unit.equals("折")||new BigDecimal(n).compareTo(BigDecimal.TEN)>0)return "";
                    exp.append("×(").append(n).append("÷10)");
                }else if(unit.equals("%")){
                    if(!up&&new BigDecimal(n).compareTo(new BigDecimal("100"))>0)return "";
                    exp.append(up?"×(1+":"×(1-").append(n).append("%)");
                }else if(!unit.equals("折")){
                    exp.insert(0,"(").append(up?"+":"-").append(n).append(")");
                }else return "";
                tail=tail.substring(m.end());steps++;
            }
            return steps==0||!END.matcher(tail).matches()?"":calc(exp.toString())+" 元";
        }catch(IllegalArgumentException|ArithmeticException ex){return "";}
    }
    static String followUp(String input, String lastAnswer) {
        Matcher r=Pattern.compile(" = ([0-9]{1,12}(?:\\.[0-9]{1,6})?) 元$").matcher(lastAnswer);
        if(!r.find()||!input.matches("^(?:然后|再|接着|随后|又).{1,90}$"))return "";
        return check(r.group(1)+"元"+input.replaceFirst("呢([？?。]?)$","$1"));
    }
}
