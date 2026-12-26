"""Train on the quantized base, with BF16 matmuls and full precision residuals.
Only the LoRA matrices are updated. Qwen2 has 12 query heads and 2 KV heads."""
import argparse, math, time, pathlib, numpy as np, torch, gguf
from torch.nn import functional as F
from tokenizers import Tokenizer
p=argparse.ArgumentParser()
p.add_argument('model')
p.add_argument('tokenizer')
p.add_argument('cache')
p.add_argument('dest',type=pathlib.Path)
p.add_argument('--layers',type=int,default=7)
p.add_argument('--epochs',type=int,default=6)
p.add_argument('--lr',type=float,default=.00065)
p.add_argument('--rank',type=int,default=8)
opt=p.parse_args()
torch.set_num_threads(5)
torch.manual_seed(27)
start=time.time()
def log(*s):print('%4ds'%(time.time()-start),*s,flush=True)
R=opt.rank
scale=2.0
dt=torch.bfloat16
tok=Tokenizer.from_file(opt.tokenizer)
encode=lambda x:tok.encode(x,add_special_tokens=False).ids
x=np.fromfile(opt.cache,dtype=[('pos','<i4'),('h','<f4',1536),('p',[('id','<i4'),('z','<f4')],65)])
vids,tgt=np.unique(x['p']['id'].reshape(-1),return_inverse=True)
labels=torch.tensor(tgt.reshape(len(x),-1)[:,0]).long()
records=[]
offset=0
for line in pathlib.Path(__file__).with_name('train.tsv').read_text().strip().splitlines():
    q,a=line.split('\t')
    ts=encode('<｜begin▁of▁sentence｜><｜User｜>'+q+'<｜Assistant｜><think>\n\n</think>\n\n')
    ans=encode(a.replace('|','\n'))
    ilen=len(ans)+1
    assert list(x['p']['id'][offset:offset+ilen,0])==ans+[151643]
    records.append((ts+ans, len(ts)-1, offset))
    offset+=ilen
assert offset==len(x)
records.sort(key=lambda r:len(r[0]))
batches=[]
for i in range(0,len(records),5):
    part=records[i:i+5]
    width=max(len(r[0]) for r in part)
    inputs=torch.tensor([t+[0]*(width-len(t)) for t,_,_ in part])
    points=[(j,k,offset+k-startpos,k-startpos) for j,(ids,startpos,offset) in enumerate(part) for k in range(startpos,len(ids))]
    batches.append([inputs,*torch.tensor(points).T])
log('examples, teacher tokens, vocabulary',len(records),offset,len(vids))
reader=gguf.GGUFReader(opt.model)
tensors={t.name:t for t in reader.tensors}
def weight(name,rows=None,dtype=dt):
    t=tensors[name]
    data=t.data if rows is None else t.data[rows]
    if t.tensor_type==gguf.GGMLQuantizationType.F32:return torch.tensor(data.copy()).float()
    return torch.cat([torch.from_numpy(gguf.quants.dequantize(a,t.tensor_type)).to(dtype)
                      for a in np.array_split(data,max(1,len(data)//768))])
active,indices=torch.unique(torch.cat([b[0].flatten() for b in batches]),return_inverse=True)
emb=weight('token_embd.weight',active.numpy()).float()
for b in batches:b[0]=emb[torch.searchsorted(active,b[0])]
cos,sin=None,None
def rms(h,w):
    return (h*torch.rsqrt(torch.mean(h*h,dim=-1,keepdim=True)+1e-6))*w
phi=torch.outer(torch.arange(512),10000.**(-torch.arange(0,128,2).float()/128)).repeat(1,2)
cos,sin=phi.cos(),phi.sin()
def rotate(t):
    a,b=t.chunk(2,dim=-1)
    return (t*cos[:t.size(2)]+torch.cat((-b,a),-1)*sin[:t.size(2)]).to(dt)
patch={}
class Block:
    def __init__(self,i):
        self.prefix=f'blk.{i}.'
        self.w={name[len(self.prefix):]:weight(name) for name in tensors if name.startswith(self.prefix)}
        self.ab={}
        if i>=28-opt.layers:
            for name in ('attn_v','attn_output','ffn_down','ffn_up','ffn_gate'):
                out,dim=self.w[name+'.weight'].shape
                a=torch.nn.Parameter((torch.rand(R,dim)*2-1)/math.sqrt(dim))
                b=torch.nn.Parameter(torch.zeros(out,R))
                self.ab[name]=(a,b)
                patch[self.prefix+name+'.weight']=(a,b)
    def proj(self,name,h):
        z=F.linear(h,self.w[name+'.weight']).float()
        if name in self.ab:
            a,b=self.ab[name]
            z=z+scale*F.linear(F.linear(h,a.to(dt)),b.to(dt)).float()
        if name+'.bias' in self.w:z=z+self.w[name+'.bias']
        return z
    def __call__(self,h):
        bs,seq,_=h.shape
        n=rms(h,self.w['attn_norm.weight']).to(dt)
        q,k,v=[self.proj('attn_'+a,n).view(bs,seq,-1,128).transpose(1,2) for a in 'qkv']
        result=F.scaled_dot_product_attention(rotate(q),rotate(k).repeat_interleave(6,1),
                     v.to(dt).repeat_interleave(6,1),is_causal=True)
        h=h+self.proj('attn_output',result.transpose(1,2).reshape(bs,seq,-1))
        n=rms(h,self.w['ffn_norm.weight']).to(dt)
        gate=F.silu(self.proj('ffn_gate',n))
        return h+self.proj('ffn_down',(gate*self.proj('ffn_up',n)).to(dt))
opt.dest.mkdir(exist_ok=True,parents=True)
def save(path):
    w=gguf.GGUFWriter(str(path),'qwen2')
    w.add_type('adapter');w.add_name('BigFish R1 1.5B Direct')
    w.add_string('adapter.type','lora');w.add_float32('adapter.lora.alpha',float(scale*R))
    for name,(a,b) in patch.items():
        for l,t in [('a',a),('b',b)]:w.add_tensor(name+'.lora_'+l,t.detach().numpy().astype('float16'))
    w.write_header_to_file();w.write_kv_data_to_file();w.write_tensors_to_file();w.close()
for i in range(28-opt.layers):
    block=Block(i)
    with torch.no_grad():
        for b in batches:b[0]=block(b[0])
    del block
    if i%4==0:log('frozen',i,'rms',batches[0][0].square().mean().sqrt().item())
layers=[Block(i) for i in range(28-opt.layers,28)]
head=weight('output.weight',vids)
norm=weight('output_norm.weight')
params=[v for pair in patch.values() for v in pair]
log('trainable',sum(p.numel() for p in params))
optimizer=torch.optim.AdamW(params,lr=opt.lr,weight_decay=.01)
def losses(idx):
    h,j,k,global_indices,pos=batches[idx]
    for layer in layers:h=layer(h)
    last=rms(h[j,k],norm)
    z=F.linear(last.to(dt),head).float()
    l=F.cross_entropy(z,labels[global_indices],reduction='none')
    return l,pos,last,global_indices
with torch.no_grad():
    cosines=[];losses0=[]
    for i in range(len(batches)):
        l,pos,h,g=losses(i)
        cosines.append(F.cosine_similarity(h,torch.tensor(x['h'][g.numpy()].copy())))
        losses0.append(l)
    log('initial cosine with llama.cpp and loss',torch.cat(cosines).mean().item(),torch.cat(losses0).mean().item())
    assert torch.cat(cosines).mean().item()>.75
for epoch in range(1,opt.epochs+1):
    epochloss=[];first=[]
    for idx in torch.randperm(len(batches)).tolist():
        optimizer.zero_grad()
        l,pos,_,_=losses(idx)
        loss=(l*(1.+(pos==0)*1.5)).mean()
        loss.backward();torch.nn.utils.clip_grad_norm_(params,1.0)
        optimizer.step()
        epochloss.append(l.detach());first.append(l[pos==0].detach())
    log('epoch',epoch,'mean',torch.cat(epochloss).mean().item(),'start',torch.cat(first).mean().item())
    save(opt.dest/f'epoch{epoch}.gguf')
