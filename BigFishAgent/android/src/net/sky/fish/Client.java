package net.sky.fish;

import java.net.*;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Client implements Agent.Transport {
    private final String credential;
    private volatile boolean stopped;
    private volatile HttpsURLConnection active;
    Client(String k) {credential=k;}
    private void check() throws InterruptedIOException {
        if(stopped||Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }
    void close() {
        HttpsURLConnection c=active;
        if(c!=null) c.disconnect();
    }
    void cancel() {
        stopped=true;
        new Thread(this::close,"Disconnect").start();
    }
    static String error(int code) {
        switch(code) {
        case 400: case 422: return "请求格式或参数有误，请检查模型和输入长度。";
        case 401: case 403: return "Key 无效或没有访问权限，请在设置里重新填写。";
        case 402: return "DeepSeek 账户余额不足。";
        case 429: return "请求过于频繁，稍后再试。";
        case 500: case 502: case 503: case 504: return "DeepSeek 服务繁忙，稍后再试。";
        default: return "DeepSeek 返回 HTTP "+code+"。";
        }
    }
    private BufferedReader request(String path,JSONObject payload) throws Exception {
        check();
        close();
        if(credential.isEmpty()) throw new Agent.Problem("请先在设置中填写 API Key。");
        URL url=new URL("https://api.deepseek.com"+path);
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        active=c;
        check();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(20000);
        c.setReadTimeout(payload==null?25000:150000);
        c.setRequestProperty("Authorization","Bearer "+credential);
        c.setRequestProperty("Accept",payload==null?"application/json":"text/event-stream");
        if(payload!=null) {
            c.setRequestMethod("POST"); c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            byte[] data=payload.toString().getBytes(UTF_8);
            c.setFixedLengthStreamingMode(data.length);
            check();
            try(OutputStream s=c.getOutputStream()){s.write(data);}
        }
        check();
        int status=c.getResponseCode();
        if(status!=200) throw new Agent.Problem(error(status));
        return new BufferedReader(new InputStreamReader(c.getInputStream(),UTF_8));
    }
    public BufferedReader send(JSONObject payload) throws Exception {return request("/chat/completions",payload);}
    private JSONObject get(String endpoint) throws Exception {
        try(BufferedReader r=request(endpoint,null)){
            String line; StringBuilder buf=new StringBuilder();
            while((line=r.readLine())!=null) {
                buf.append(line);
                if(buf.length()>524288) throw new IOException();
            }
            return new JSONObject(buf.toString());
        } finally {close();}
    }
    String verify() throws Exception {
        JSONArray data=get("/models").getJSONArray("data");
        for(int i=0;i<data.length();i++)
            if(Agent.FLASH.equals(data.getJSONObject(i).optString("id"))) return "验证通过 · Flash 可用";
        return "Key 已验证，模型列表里暂未找到 Flash";
    }
    String balance() throws Exception {
        JSONArray data=get("/user/balance").getJSONArray("balance_infos");
        StringBuilder s=new StringBuilder();
        for(int i=0;i<data.length();i++) {
            JSONObject item=data.getJSONObject(i);
            if(i>0) s.append("  /  ");
            s.append(item.getString("currency")).append(" ").append(item.getString("total_balance"));
        }
        return s.length()>0?s.toString():"账户暂无余额信息";
    }
}
