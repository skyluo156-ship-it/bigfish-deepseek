"""Run the exact GGUF LoRA factors on the corresponding Transformers Qwen2 layers."""
from pathlib import Path
import math
import torch
import torch.nn.functional as F

PATCH=Path(__file__).resolve().parents[1]/'android/assets/direct.gguf'
COMPACT=PATCH.with_name('compact.gguf')
TARGETS={'attn_v':'self_attn.v_proj','attn_output':'self_attn.o_proj','ffn_down':'mlp.down_proj',
         'ffn_gate':'mlp.gate_proj','ffn_up':'mlp.up_proj'}

class Residual:
    def __init__(self,a,b,gain):
        self.a,self.b,self.gain=a,b,gain
    def __call__(self,module,inputs,out):
        return out+F.linear(F.linear(inputs[0],self.a),self.b).to(out.dtype)*self.gain

def attach(model, scale=1.0, path=PATCH):
    """Attach reversible inference-only weight deltas. Keep the base files untouched."""
    import gguf
    if not math.isfinite(scale) or not 0<=scale<=1.5:raise ValueError("LoRA 倍率应在 0 到 1.5 之间。")
    if scale==0:return []
    c=model.config
    if (c.model_type,c.hidden_size,c.num_hidden_layers,c.intermediate_size,c.vocab_size)!=('qwen2',1536,28,8960,151936):
        raise ValueError('该补丁仅适用于 DeepSeek-R1-Distill-Qwen-1.5B。')
    r=gguf.GGUFReader(str(path))
    if r.fields['adapter.type'].contents()!='lora' or r.fields['general.architecture'].contents()!='qwen2':
        raise ValueError('LoRA 格式不匹配。')
    alpha=float(r.fields['adapter.lora.alpha'].contents())
    tensors={t.name:t for t in r.tensors}
    plan=[]
    rank={8.0:4,16.0:8}.get(alpha)
    if rank is None:raise ValueError('未知的 LoRA 缩放值。')
    for i in range(21,28):
        for key,name in TARGETS.items():
            layer=model.get_submodule(f'model.layers.{i}.{name}')
            w=layer.weight
            if w.is_meta or not w.is_floating_point():
                raise ValueError('请把目标层载入 CPU 或 GPU，使用浮点权重。')
            def get(ab):
                t=tensors.pop(f'blk.{i}.{key}.weight.lora_{ab}')
                return torch.from_numpy(t.data.copy()).to(device=w.device,dtype=w.dtype)
            a,b=get('a'),get('b')
            if (a.shape!=(rank,w.shape[1]) or b.shape!=(w.shape[0],rank) or
                not torch.isfinite(a).all() or not torch.isfinite(b).all()):
                raise ValueError('补丁矩阵形状或缩放值不匹配。')
            plan.append((layer,Residual(a,b,scale*alpha/a.shape[0])))
    if tensors or len(plan)!=35:raise ValueError('补丁层数有误。')
    return [layer.register_forward_hook(delta) for layer,delta in plan]
