#include "llama.h"
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <functional>
#include <iostream>
#include <memory>
#include <numeric>
#include <stdexcept>
#include <string>
#include <vector>
#include <mutex>
using namespace std;
using Tokens = vector<llama_token>;
static const string BOS="<｜begin▁of▁sentence｜>", USER="<｜User｜>", BOT="<｜Assistant｜>", FAST="<think>\n\n</think>\n\n";
static string single(const string& q){ return BOS+USER+q+BOT+FAST; }
static void logs(enum ggml_log_level level,const char* message,void*) {
#if !defined(__ANDROID__) && !defined(FISH_JNI)
    if(level==GGML_LOG_LEVEL_ERROR) fputs(message,stderr);
#endif
}
struct Engine {
    unique_ptr<llama_model,decltype(&llama_model_free)> model{nullptr,llama_model_free};
    const llama_vocab* vocab=nullptr;
    unique_ptr<llama_context,decltype(&llama_free)> ctx{nullptr,llama_free};
    llama_adapter_lora* delta=nullptr; // owned by model
    int dim=0,nv=0;
    Engine(string base,string patch,int nThreads,bool train=false) {
        static once_flag once;
        call_once(once,[]{ llama_log_set(logs,nullptr);llama_backend_init(); });
        auto mp=llama_model_default_params(); mp.n_gpu_layers=0; mp.use_mmap=true;
        model.reset(llama_model_load_from_file(base.c_str(),mp));
        if(!model) throw runtime_error("底模加载失败，请检查文件或可用内存。");
        vocab=llama_model_get_vocab(model.get());
        dim=llama_model_n_embd(model.get()); nv=llama_vocab_n_tokens(vocab);
        if(dim!=1536 || nv!=151936) throw runtime_error("底模尺寸与适配器不匹配。");
        if(patch!="-"&&!patch.empty()){
            delta=llama_adapter_lora_init(model.get(),patch.c_str());
            if(!delta) throw runtime_error("本地权重加载失败。");
        }
        auto cp=llama_context_default_params();
        cp.n_ctx=train?512:2048; cp.n_batch=cp.n_ubatch=train?512:192;
        cp.n_threads=cp.n_threads_batch=nThreads;
        cp.embeddings=train; cp.pooling_type=LLAMA_POOLING_TYPE_NONE;
        ctx.reset(llama_init_from_model(model.get(),cp));
        if(!ctx) throw runtime_error("可用内存不足，请关闭其他应用后重试。");
    }
    Tokens tokenize(const string &s, bool special=true) {
        Tokens t(s.size()+16);
        int n=llama_tokenize(vocab,s.data(),(int)s.size(),t.data(),(int)t.size(),false,special);
        if(n<=0) throw runtime_error("无法处理这段输入。");
        t.resize(n); return t;
    }
    void set(float scale) {
        llama_memory_clear(llama_get_memory(ctx.get()),true);
        if((scale&&!delta)||llama_set_adapters_lora(ctx.get(),scale?&delta:nullptr,scale?1:0,&scale))
            throw runtime_error("权重未启用，请重试。");
    }
    int generate(const string &s,float scale,int limit,const function<bool(const string&)>& push) {
        set(scale); Tokens t=tokenize(s);
        if(t.size()+limit>2048)throw runtime_error("本地上下文上限 2048 个词元，请缩短问题或新建对话。");
        for(size_t i=0;i<t.size();i+=192){
            if(!push(""))return -1;
            if(llama_decode(ctx.get(),llama_batch_get_one(t.data()+i,min<size_t>(192,t.size()-i)))!=0)
                throw runtime_error("本地输入处理失败。");
        }
        unique_ptr<llama_sampler,decltype(&llama_sampler_free)> sampler(llama_sampler_chain_init(llama_sampler_chain_default_params()),llama_sampler_free);
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_penalties(72,1.025f,0.04f,0));
        llama_sampler_chain_add(sampler.get(),llama_sampler_init_greedy());
        for(int i=0;i<limit;i++) {
            llama_token id=llama_sampler_sample(sampler.get(),ctx.get(),-1);
            if(llama_vocab_is_eog(vocab,id)||id==llama_vocab_bos(vocab))return i;
            char buf[4096];int n=llama_token_to_piece(vocab,id,buf,sizeof(buf),0,true);
            if(n<0)throw runtime_error("词元转换失败。");
            string piece(buf,n);
            if(piece==USER||piece==BOT)return i;
            if(!push(piece))return -1;
            if(i+1<limit && llama_decode(ctx.get(),llama_batch_get_one(&id,1))!=0)throw runtime_error("本地生成中断。");
        }
        return limit;
    }
#if !defined(__ANDROID__) && !defined(FISH_JNI)
    void extract(string q,string a,ostream& out) {
        set(0); Tokens t=tokenize(single(q)), label=tokenize(a,false);size_t first=t.size()-1;
        t.insert(t.end(),label.begin(),label.end());label.push_back(llama_vocab_eos(vocab));
        if(t.size()>512)throw runtime_error("training input too long");
        auto batch=llama_batch_get_one(t.data(),t.size());
        vector<int8_t> flags(t.size(),1);batch.logits=flags.data();
        if(llama_decode(ctx.get(),batch))throw runtime_error("could not compute features");
        vector<int>ids(nv);iota(ids.begin(),ids.end(),0);
        for(size_t j=0;j<label.size();j++) {
            float* h=llama_get_embeddings_ith(ctx.get(),first+j);
            float* z=llama_get_logits_ith(ctx.get(),first+j);
            if(!h||!z)throw runtime_error("no token outputs");
            int pos=j;out.write((char*)&pos,4);out.write((char*)h,dim*4);
            auto cmp=[&](int i,int k){return z[i]>z[k];};
            partial_sort(ids.begin(),ids.begin()+65,ids.end(),cmp);
            int n=0;auto save=[&](int id){out.write((char*)&id,4);out.write((char*)&z[id],4);n++;};
            save(label[j]);for(auto id:ids){if(n==65)break;if(id!=label[j])save(id);}
        }
    }
#endif
};
#if !defined(__ANDROID__) && !defined(FISH_JNI)
int main(int argc,char**argv) {
 try {
    if(argc<4){cerr<<"fish base.gguf adapter.gguf|- scale [limit] [threads] | fish base.gguf extract features.dat\n";return 1;}
    bool train=string(argv[2])=="extract";
    Engine engine(argv[1],train?"-":argv[2],argc>5?atoi(argv[5]):4,train);
    string q; ofstream out; if(train)out.open(argv[3],ios::binary);
    while(getline(cin,q)){
        if(q.empty())continue;
        if(train){auto p=q.find('\t');if(p==string::npos)throw runtime_error("expected tsv");
            string a=q.substr(p+1); for(auto& c:a)if(c=='|')c='\n';
            engine.extract(q.substr(0,p),a,out);cerr<<'.'<<flush;
        }else{
            int n=engine.generate(single(q),stof(argv[3]),argc>4?atoi(argv[4]):256,[](const string& s){ cout<<s<<flush;return true; });
            cout<<"\x1e"<<n<<endl;
        }
    }
    if(train&&!out)throw runtime_error("write failed");
 }catch(const exception&e){cerr<<e.what()<<endl;return 1;}
}
#endif
#ifdef FISH_JNI
#include <jni.h>
struct Path {
    JNIEnv* e; jstring s; const char* ptr;
    Path(JNIEnv* e,jstring s):e(e),s(s),ptr(e->GetStringUTFChars(s,nullptr)){}
    ~Path(){ if(ptr)e->ReleaseStringUTFChars(s,ptr); }
};
// One mmap at a time, including while a stopped generation winds down.
extern "C" JNIEXPORT jint JNICALL Java_net_sky_fish_LocalEngine_answer(
        JNIEnv* e,jobject sink,jstring base,jstring patch,jbyteArray input,jfloat scale,jint limit) {
    static mutex gate;
    lock_guard<mutex> lock(gate);
    try {
        auto method=e->GetMethodID(e->GetObjectClass(sink),"chunk","([B)Z");
        if(!method||e->ExceptionCheck())return -1;
        auto callback=[&](const string&s){
            jbyteArray bytes=e->NewByteArray(s.size());
            if(!bytes)return false;
            if(s.size())e->SetByteArrayRegion(bytes,0,s.size(),(const jbyte*)s.data());
            jboolean ok=e->CallBooleanMethod(sink,method,bytes);
            e->DeleteLocalRef(bytes);
            return !e->ExceptionCheck()&&ok;
        };
        if(!callback(""))return -1;
        Path b(e,base),p(e,patch);
        if(!b.ptr||!p.ptr)return -1;
        string prompt(e->GetArrayLength(input),'\0');
        e->GetByteArrayRegion(input,0,prompt.size(),(jbyte*)&prompt[0]);
        if(e->ExceptionCheck())return -1;
        Engine model(b.ptr,p.ptr,4);
        return model.generate(prompt,scale,limit,callback);
    }catch(const exception& ex){
        if(!e->ExceptionCheck())e->ThrowNew(e->FindClass("java/io/IOException"),ex.what());
        return -1;
    }catch(...){
        if(!e->ExceptionCheck())e->ThrowNew(e->FindClass("java/io/IOException"),"本地模型运行失败。");
        return -1;
    }
}
#endif
