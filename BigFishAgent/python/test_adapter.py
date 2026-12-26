"""Test all installed hooks on the real model's projections without materializing a full model."""
import sys,torch
import torch.nn.functional as F
from pathlib import Path
from types import SimpleNamespace
from safetensors import safe_open
from adapter import attach, TARGETS, PATCH
torch.set_num_threads(3)
class Mini:
    config=SimpleNamespace(model_type='qwen2',hidden_size=1536,num_hidden_layers=28,intermediate_size=8960,vocab_size=151936)
    def __init__(self):self.mods={}
    def get_submodule(self,key):
        return self.mods[key]

with safe_open(str(Path(sys.argv[1])/'model.safetensors'),framework="pt") as src:
    m=Mini()
    for n in range(21,28):
        for name in TARGETS.values():
            key=f'model.layers.{n}.{name}'
            shape=src.get_slice(key+'.weight').get_shape()
            layer=torch.nn.Linear(shape[1],shape[0],bias=False,device='meta',dtype=torch.bfloat16)
            layer.weight=torch.nn.Parameter(src.get_tensor(key+'.weight'),requires_grad=False)
            m.mods[key]=layer
    handles=attach(m,path=Path(sys.argv[2]) if len(sys.argv)>2 else PATCH)
    assert len(handles)==35
    layer=m.mods['model.layers.21.self_attn.v_proj']
    x=torch.randn(1,3,1536).bfloat16()
    base=F.linear(x,layer.weight)
    changed=layer(x)
    hook=next(iter(layer._forward_hooks.values()))
    assert torch.equal(changed,base+2*((x@hook.a.T)@hook.b.T))
    assert not torch.equal(changed,base)
    for h in handles:h.remove()
    assert torch.equal(layer(x),base)
    print('PASS 35 hooks on real checkpoint, weight residual and exact removal')
