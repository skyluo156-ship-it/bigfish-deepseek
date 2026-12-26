"""Copy a locally trained adapter into the source tree, replacing the packaged patch."""
from pathlib import Path
import hashlib, re, sys, shutil, gguf, numpy as np
asset=Path(__file__).resolve().parents[1]/'android'
source=Path(sys.argv[1])
r=gguf.GGUFReader(str(source))
assert r.fields['adapter.type'].contents()=='lora'
assert r.fields['general.architecture'].contents()=='qwen2'
assert r.fields['adapter.lora.alpha'].contents()==16
widths={'attn_v':(1536,256),'attn_output':(1536,1536),'ffn_gate':(1536,8960),'ffn_down':(8960,1536),'ffn_up':(1536,8960)}
expected={f'blk.{i}.{k}.weight.lora_{ab}':shape for i in range(21,28)
          for k,(a,b) in widths.items() for ab,shape in [('a',(a,8)),('b',(8,b))]}
assert len(r.tensors)==len(expected)==70
for t in r.tensors:
    assert tuple(t.shape)==expected.pop(t.name)
    assert np.isfinite(t.data).all() and np.count_nonzero(t.data)>0
assert not expected
key=hashlib.sha256(source.read_bytes()).hexdigest()
out=asset/'assets/direct.gguf'
if source.resolve()!=out.resolve():shutil.copyfile(source,out)
p=asset/'src/net/sky/fish/MainActivity.java'
data,count=re.subn('ADAPTER_HASH="[^"]+"',f'ADAPTER_HASH="{key}"',p.read_text())
assert count==1
p.write_text(data)
print('Verified 70 matrices, 35 pairs, rank 8, alpha 16, parameters',sum(int(t.data.size) for t in r.tensors))
print(key,out.name)
