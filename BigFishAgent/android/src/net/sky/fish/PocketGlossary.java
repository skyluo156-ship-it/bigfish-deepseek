package net.sky.fish;

import org.json.*;
import java.util.*;
import java.util.regex.*;

/** Definition-only lookup. Compound questions deliberately pass through. */
final class PocketGlossary {
    final Map<String,JSONArray> dictionary=new HashMap<>();
    PocketGlossary(JSONArray data) throws JSONException {
        for(int i=0;i<data.length();i++){
            JSONArray entry=data.getJSONArray(i),keys=entry.getJSONArray(1);
            for(int j=0;j<keys.length();j++)dictionary.put(normalize(keys.getString(j)),entry);
        }
    }
    private static String normalize(String text){return text.toLowerCase(Locale.ROOT).replaceAll("[\\s“”‘’「」\\\"]","");}
    JSONObject lookup(String question) throws JSONException {
        if(question.length()>100||question.contains("\n"))return null;
        String key=normalize(question);
        boolean one=key.contains("一句");
        boolean explicit=key.matches(".*(什么|解释|意思|定义|是啥|介绍|含义|怎么理解|举例|说说|讲讲|科普|简单说|用人话).*");
        if(!explicit)return null;
        key=key.replaceAll("[，,？?。！!：:]","")
               .replaceFirst("^(?:(?:请问|请|帮我|给我|用|通俗的话|通俗易懂的话|简单的话|简短的话|通俗的|简短的|简单的|简短|简单|通俗|人话|大白话|一句话|一段话|一段|简要|解释|说明|介绍|讲讲|说说|说清楚|科普|一下|什么叫|什么是|怎么理解|举例)){1,12}","")
               .replaceFirst("(?:是什么意思|是什么|的定义|的含义|是啥意思|是啥|指什么|怎么理解|什么意思|举个例子|是什么东西|呢){1,3}$","");
        JSONArray card=dictionary.get(key);
        if(card==null)return null;
        String name=card.getJSONArray(1).getString(0);
        String answer=name+"指的是"+card.getString(2)+(one?"":"比如，"+card.getString(3));
        JSONArray refs=new JSONArray().put(Agent.obj("title","NIST CSRC · "+name,"url","https://csrc.nist.gov/glossary/term/"+card.getString(0)));
        return LocalFlow.result("glossary","本机词典",answer).put("links",refs);
    }
}
