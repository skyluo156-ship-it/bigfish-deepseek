package net.sky.fish;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.function.*;
import javax.net.ssl.HttpsURLConnection;

/** File transfers only. There is no access to messages or API credentials here. */
final class ModelStore {
    static final String NAME="DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf";
    static final String MIRROR="https://modelscope.cn/models/unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/master/"+NAME;
    static final String UPSTREAM="https://huggingface.co/unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/"+NAME;
    static final String DIGEST="f3bdf9cf31dee4b57ae4e455a1cb0d01b5c2c1b50d72d3112141c195506c2840";
    static final long SIZE=1117321312L;
    static final Object LOCK=new Object();
    final File base,partial,adapter,compact;
    volatile boolean paused;
    private volatile HttpsURLConnection wire;
    private final BiConsumer<String,Long> progress;
    ModelStore(File folder,BiConsumer<String,Long> events) {
        progress=events;
        base=new File(folder,"r1-f3bdf9cf.gguf");partial=new File(folder,"r1-f3bdf9cf.part");
        adapter=new File(folder,"direct-120.gguf");compact=new File(folder,"compact-130.gguf");
    }
    boolean ready(){return base.isFile()&&base.length()==SIZE;}
    void stop(){
        paused=true; final HttpsURLConnection c=wire;
        // A network disconnect may block. Never perform it on the Activity thread.
        if(c!=null)new Thread(()->{try{c.disconnect();}catch(RuntimeException ignored){}},"stop-download").start();
    }
    private void check() throws InterruptedIOException{
        if(paused||Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    }
    private void space(long bytes)throws IOException{
        if(base.getParentFile().getUsableSpace()<bytes+64L*1024*1024)throw new IOException("手机剩余空间不足，请至少留出 1.2 GB。");
    }
    static String sha(File path,BooleanSupplier stop)throws Exception{
        MessageDigest h=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(path)){
            int n;byte[] buffer=new byte[256*1024];
            while((n=in.read(buffer))!=-1){
                if(stop.getAsBoolean())throw new InterruptedIOException();
                h.update(buffer,0,n);
            }
        }
        StringBuilder result=new StringBuilder();
        for(byte b:h.digest())result.append(Integer.toHexString(256+(b&255)).substring(1));
        return result.toString();
    }
    File unpack(InputStream apk,String expected)throws Exception{return unpack(apk,expected,false);}
    File unpack(InputStream apk,String expected,boolean small)throws Exception{
        File adapter=small?compact:this.adapter;
        synchronized(LOCK){
            try(InputStream input=apk){
                if(adapter.isFile()&&sha(adapter,()->paused).equals(expected))return adapter;
                File tmp=new File(adapter.getParentFile(),adapter.getName()+".tmp");
                try {
                    try(FileOutputStream out=new FileOutputStream(tmp)){
                        byte[] block=new byte[65536];int n;
                        while((n=input.read(block))!=-1)out.write(block,0,n);
                        out.getFD().sync();
                    }
                    if(!sha(tmp,()->paused).equals(expected)||!tmp.renameTo(adapter))
                        throw new IOException("内置权重校验失败，请重新安装应用。");
                }finally{tmp.delete();}
                return adapter;
            }
        }
    }
    private void copy(InputStream in,File file,long from,String stage)throws Exception{
        long now=from,last=0;byte[] buf=new byte[128*1024];
        progress.accept(stage,now);
        try(FileOutputStream out=new FileOutputStream(file,from!=0)){
            int n;
            while((n=in.read(buf))!=-1){
                check();
                if(now+n>SIZE)throw new IOException("文件过大，请核对底模版本。");
                out.write(buf,0,n);now+=n;
                if(System.nanoTime()-last>250000000L){progress.accept(stage,now);last=System.nanoTime();}
            }
            out.getFD().sync();
        }
        if(now!=SIZE)throw new IOException("文件不完整。下载中断可继续，导入时请重选完整文件。");
    }
    private void commit(File file)throws Exception{
        check();progress.accept("正在校验 SHA-256",SIZE);
        if(file.length()!=SIZE||!sha(file,()->paused).equals(DIGEST)){
            file.delete();throw new IOException("文件校验不符。请重下或导入指定的 Q4_K_M 版本。");
        }
        check();
        if(!file.renameTo(base))throw new IOException("保存失败，请检查剩余空间。");
    }
    void importFrom(InputStream source)throws Exception{
        synchronized(LOCK){
            File temp=new File(base.getParentFile(),"r1-import.tmp");
            try(InputStream in=source){
                if(in==null)throw new IOException("未能打开所选文件。");
                if(ready())return;
                temp.delete();space(SIZE);check();copy(in,temp,0,"正在导入");commit(temp);
                partial.delete();
            }finally{temp.delete();}
        }
    }
    static long startOffset(int code,String range,long offset)throws IOException{
        if(code==200)return 0;
        if(code==206&&range!=null&&range.startsWith("bytes "+offset+"-")&&range.endsWith("/"+SIZE))return offset;
        throw new IOException("下载源未返回有效文件，请换源或重新下载。");
    }
    void fetch(boolean alternate)throws Exception{
        synchronized(LOCK) {
            if(ready())return;
            if(partial.length()>SIZE)partial.delete();
            long from=partial.length();
            if(from==SIZE){commit(partial);return;}
            check();space(SIZE-from);
            URL u=new URL(alternate?UPSTREAM:MIRROR);
            for(int redirects=0;redirects<8;redirects++){
                check();
                if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null)throw new IOException("模型地址无效。");
                HttpsURLConnection c=(HttpsURLConnection)u.openConnection();
                wire=c;
                try {
                    check();c.setRequestMethod("GET");c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(20000);c.setReadTimeout(30000);
                    c.setRequestProperty("Accept-Encoding","identity");
                    if(from>0)c.setRequestProperty("Range","bytes="+from+"-");
                    int code=c.getResponseCode();
                    if(code==301||code==302||code==303||code==307||code==308){
                        String next=c.getHeaderField("Location");if(next==null)throw new IOException("下载源缺少地址。");
                        u=new URL(u,next);continue;
                    }
                    long start=startOffset(code,c.getHeaderField("Content-Range"),from);
                    long length=c.getContentLengthLong();
                    if(length>=0&&length!=SIZE-start)throw new IOException("返回的底模大小不符，请换源。");
                    try(InputStream in=c.getInputStream()){
                        copy(in,partial,start,start==0&&from>0?"此源从头下载":"正在下载");
                    }
                    commit(partial);return;
                }finally{c.disconnect();wire=null;}
            }
            throw new IOException("下载跳转次数过多。");
        }
    }
    void remove()throws IOException{
        synchronized(LOCK){
            for(File f:new File[]{base,partial,adapter,compact,new File(base.getParentFile(),"r1-import.tmp")})
                if(f.exists()&&!f.delete())throw new IOException("部分模型文件未能移除。");
        }
    }
}
