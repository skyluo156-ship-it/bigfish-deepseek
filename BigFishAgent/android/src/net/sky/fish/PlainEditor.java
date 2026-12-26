package net.sky.fish;
import java.util.*;
import java.util.regex.*;

/** Conservative colloquial edits with fact anchors. Never transform an entire arbitrary prompt. */
final class PlainEditor {
    private static final Pattern TASK=Pattern.compile("(?:改成|写成|改为|改写|口语化|润色|说得|说人话|换种说法|去掉官腔|别那么官方|简化|改得)");
    private static final Pattern EXCLUDE=Pattern.compile("翻译|英文|英语|扩写|代码|诗|成语|正式|保留敬语|不要改|对仗|朋友圈文案|只改标点|原样|逐字");
    private static final Pattern ANCHOR=Pattern.compile("https?://[^\\s，。]+|[a-zA-Z]+(?:[0-9]+)?|[0-9]+(?:[.:：/\\-][0-9]+)*(?:%|％|元|万|亿|天|点|时|个|分|月|号|日|年)?|[〇零一二三四五六七八九十百千万两]+(?:点半|点|时|分|元|天|月|号|日|年|周|个)|今天|明天|昨天|后天|上午|下午|晚上|中午|凌晨|傍晚|月底|周末|周[一二三四五六日天]|不|没|未|别|至少|最多|以内|之前|以后|预计|可能|大概|最晚");
    private static final String[][] SUBS={
        {"我们将会","我们会"},{"我方将于","我们会在"},{"我方将","我们会"},{"我司","我们公司"},{"我方","我们"},
        {"目前正在","正在"},{"现正在","正在"},{"正在积极推进","在处理"},{"正在着手处理","在处理"},
        {"正在进行处理","在处理"},{"将会","会"},{"该事项","这件事"},{"此事宜","这件事"},{"相关事宜","相关的事"},
        {"预计将于","预计"},{"预计于","预计"},{"将于","会在"},{"现已","已经"},{"已经收到您的","收到了你的"},
        {"进行确认","确认"},{"进行核实","核实"},{"进行沟通","沟通"},{"进行回复","回复"},{"予以回复","回复"},
        {"向您反馈","给你回复"},{"给您反馈","给你回复"},{"向您回复","给你回复"},{"给您答复","给你答复"},
        {"请您知悉","跟你说一声"},{"请您","请你"},{"请于","请在"},{"麻烦您","麻烦你"},
        {"感谢您的耐心等待","谢谢你耐心等我"},{"感谢您的配合","谢谢你配合"},{"如有变动","有变化的话"},
        {"如有问题","有问题的话"},{"第一时间通知您","马上告诉你"},{"稍后与您联系","待会儿联系你"},
        {"尽快与您联系","尽快联系你"},{"届时","到时候"},{"烦请","麻烦"},{"您","你"}
    };
    static String literal(String question){
        if(question.length()>3000||!question.matches("(?s).*(原样|逐字|一字不改|照抄|原封不动).*"))return "";
        for(String pair:new String[]{"“”","「」","‘’","\"\""}){
            int a=question.indexOf(pair.charAt(0)),b=question.lastIndexOf(pair.charAt(1));
            if(a<0||b<=a+1||question.indexOf(pair.charAt(1),a+1)!=b)continue;
            String before=question.substring(0,a),after=question.substring(b+1);
            String task=(before+after).replaceAll("[ ：:，,。！？!？\\s]","");
            if(!task.matches("(?:请|帮我|给我|麻烦|把|将|下面|以下|这段话|这句话|这段|内容|的|只需|只|直接|原样|逐字|一字不改|照抄|原封不动|输出|复述|重复|复制|写出|打印|一遍|一次|不要加解释|无需解释|不要解释|不加解释|别加解释|不要添加任何解释){1,22}"))return "";
            if(!task.matches(".*(?:原样|逐字|一字不改|照抄|原封不动).*")||!task.matches(".*(?:照抄|输出|复述|重复|复制|写出|打印).*"))return "";
            return question.substring(a+1,b);
        }
        return "";
    }
    static String extract(String question){
        String q=question.trim();
        if(q.length()>1200||!TASK.matcher(q).find())return "";
        int first=-1,end=-1;
        for(String pair:new String[]{"“”","「」","‘’","\"\""}){
            int a=q.indexOf(pair.charAt(0)),b=q.lastIndexOf(pair.charAt(1));
            if(a>=0&&b>a&&q.indexOf(pair.charAt(1),a+1)==b){first=a;end=b;break;}
        }
        String prefix,src;
        if(first>=0){
            prefix=q.substring(0,first)+q.substring(end+1);src=q.substring(first+1,end);
        }else{
            Matcher mark=Pattern.compile("[：:\\n]").matcher(q);
            if(!mark.find()||mark.start()>140)return "";
            prefix=q.substring(0,mark.start());src=q.substring(mark.end());
        }
        if(!TASK.matcher(prefix).find()||EXCLUDE.matcher(prefix).find()||!prefix.matches("(?s).*(自然|口语|人话|微信|聊天|随意|随和|官腔|不那么官方|简洁|简化|别那么官方|生活化).*"))return "";
        return src.trim();
    }
    private static String days(String s){return s.replace("明日","明天").replace("今日","今天").replace("昨日","昨天");}
    static List<String> anchors(String s){
        ArrayList<String> keep=new ArrayList<>();
        Matcher m=ANCHOR.matcher(days(s));while(m.find())keep.add(m.group());return keep;
    }
    static boolean preserved(String src,String out){
        return !out.isEmpty()&&anchors(src).equals(anchors(out))&&out.length()>=Math.max(1,src.length()/3)&&out.length()<=src.length()*2+8;
    }
    static String edit(String src){
        if(src.isEmpty()||src.contains("://")||src.contains("`"))return "";
        String s=days(src);
        for(String[] mapping:SUBS)s=s.replace(mapping[0],mapping[1]);
        if(s.equals(src)||!preserved(src,s))return "";
        return s;
    }
}
