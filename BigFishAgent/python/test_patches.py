"""Supply shape-only stand-ins for base weights and test both genuine LoRAs."""
from types import SimpleNamespace
import torch
from torch import nn
from adapter import PATCH, COMPACT, TARGETS, attach

class Probe(nn.Module):
    def __init__(self, width, rows):
        super().__init__()
        self.weight=nn.Parameter(torch.zeros(1).expand(rows,width),requires_grad=False)
    def forward(self,x):
        return x.new_zeros((*x.shape[:-1],self.weight.shape[0]))

class Stub(nn.Module):
    def __init__(self):
        super().__init__()
        self.config=SimpleNamespace(model_type="qwen2",hidden_size=1536,num_hidden_layers=28,intermediate_size=8960,vocab_size=151936)
        sizes=[(1536,256),(1536,1536),(8960,1536),(1536,8960),(1536,8960)]
        self.mods={f"model.layers.{i}.{n}":Probe(*shape) for i in range(21,28) for n,shape in zip(TARGETS.values(),sizes)}
    def get_submodule(self,k):return self.mods[k]

if __name__=="__main__":
    torch.set_num_threads(1)
    torch.manual_seed(42)
    m=Stub()
    assert attach(m,0)==[]
    for name,rank in [(PATCH,8),(COMPACT,4)]:
        hooks=attach(m,1.0,name)
        assert len(hooks)==35
        for layer in m.mods.values():
            delta=next(iter(layer._forward_hooks.values()))
            assert delta.a.shape[0]==rank
            x=torch.randn(1,3,layer.weight.shape[1])
            truth=2*((x@delta.a.T)@delta.b.T)
            assert torch.isfinite(truth).all() and torch.count_nonzero(truth)>0
            torch.testing.assert_close(layer(x),truth)
        for hook in hooks:hook.remove()
        assert all(len(layer._forward_hooks)==0 for layer in m.mods.values())
        print("PASS",name.name,"35 pairs / projections / removal")
