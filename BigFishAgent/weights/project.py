"""Recompress a trained GGUF low-rank update using thin QR and an 8x8 SVD."""
import sys
from pathlib import Path
import numpy as np, gguf
def project(path,dst,rank=4):
    reader=gguf.GGUFReader(str(path))
    assert reader.fields['general.architecture'].contents()=='qwen2'
    mats={t.name:t.data for t in reader.tensors}
    writer=gguf.GGUFWriter(str(dst),'qwen2')
    writer.add_type('adapter')
    writer.add_name('BigFish R1 local 1.5B Compact')
    writer.add_string('adapter.type','lora')
    old_alpha=float(reader.fields['adapter.lora.alpha'].contents())
    old_rank=next(v for k,v in mats.items() if k.endswith('.lora_a')).shape[0]
    assert 0<rank<=old_rank
    writer.add_float32('adapter.lora.alpha',old_alpha*rank/old_rank)
    keep=total=n=0
    for base in sorted(k[:-7] for k in mats if k.endswith('.lora_a')):
        a=mats[base+'.lora_a'].astype('float64')
        b=mats[base+'.lora_b'].astype('float64')
        qa,ra=np.linalg.qr(a.T, mode='reduced')
        qb,rb=np.linalg.qr(b, mode='reduced')
        u,d,vt=np.linalg.svd(rb@ra.T,full_matrices=False)
        keep+=(d[:rank]**2).sum()
        total+=(d**2).sum()
        root=np.sqrt(d[:rank])
        newa=(root[:,None]*vt[:rank,:])@qa.T
        newb=(qb@u[:,:rank])*root
        n+=newa.size+newb.size
        writer.add_tensor(base+'.lora_a',np.ascontiguousarray(newa,dtype=np.float16))
        writer.add_tensor(base+'.lora_b',np.ascontiguousarray(newb,dtype=np.float16))
    writer.write_header_to_file();writer.write_kv_data_to_file();writer.write_tensors_to_file();writer.close()
    print(f'{rank=} parameters={n} Frobenius energy retained={keep/total:.5%}')
if __name__=='__main__':project(Path(sys.argv[1]),Path(sys.argv[2]),int(sys.argv[3]) if len(sys.argv)>3 else 4)
