"""Optional offline companion for a locally installed, Transformers-compatible checkpoint."""
from __future__ import annotations
import argparse
import json
import re
from pathlib import Path
import torch
from transformers import AutoModelForCausalLM, AutoTokenizer, LogitsProcessor, LogitsProcessorList

VOICE = json.loads((Path(__file__).resolve().parents[1] / "android/assets/voice.json").read_text("utf-8"))
EXACT = re.compile(r"原文|原样|逐字|照抄|复述|翻译|引用|代码|编程|格式|结尾|开头|道歉|套话|扮演|诗歌|剧本|台词|文案|写信|markdown|json|yaml|xml|csv|sql|verbatim|translate|repeat|exactly|code", re.I)


def strength(level, armor):
    return (0,1,3,3)[level] if armor is None else armor


def plain_only(question):
    check = re.sub(r"(?:别说|少说|少点|去掉|别再说|不要说|不要)(?:这些|这种|那些)?套话|不要道歉|别道歉", "", question)
    return EXACT.search(check) or re.search(r"逐句|照读|写诗|排版|公文|英文邮件|逐行|[《「『“\x60]", check)


def bare(s):
    return s.strip().rstrip("。！!？?：:").strip()


def local_pass(text, power):
    if power < 2:
        return text
    polite = {bare(s) for group in ("openings","endings","filler") for s in VOICE[group]}
    result, seen, last, substantive = [], set(), None, 0
    for match in re.finditer(r"[^。！？\r\n]+[。！？]*|[。！？]+|[\r\n]+", text):
        source = match.group()
        line = source.strip()
        if not line:
            result.append(source)
            continue
        line = re.sub(r"^作为(?:一名|一个)?(?:AI(?:语言模型|助手)?|人工智能(?:语言模型|助手)?|大语言模型|语言模型)，(?=我)", "", line)
        for _ in range(4):
            prefix = next((p for p in VOICE["leadins"] if line.startswith(p) and len(line)>len(p)+2), None)
            if not prefix or line[len(prefix):].strip().startswith(("的","并","而")):
                break
            line = line[len(prefix):].strip()
        key = bare(line)
        if key in polite or (power>=3 and key in VOICE["neutral"]):
            continue
        if power>=3:
            if (substantive>=2 and match.end()==len(text) and len(key)<=85 and key.startswith(("这","它","该","从而","由此","总之"))
                and not re.search(r"[不没别未无非否勿拒仅若0-9A-Za-z]|假设|例如|比如|因为|可能|也许|除非|只有|风险|条件|如果|否则|必须|才能|[一二三四五六七八九十百千万亿两]+[分秒年月天时次条个元块日倍人台种度]",key)):
                cues=[s for s in VOICE['repeatMarkers'] if s in key]
                terms=[s for s in VOICE['genericBenefits'] if s in key]
                if len(cues)>=2 and len(terms)>=2 and sum(x in last for x in terms+cues)>=2:
                    continue
            head = next((p for p in VOICE["echo"] if key.startswith(p)), "")
            anchor = key[len(head):].strip()
            if len(anchor)>=5 and (anchor==last or (head and anchor in seen)):
                continue
            last = anchor
            seen.add(anchor)
        substantive += int(len(key)>1 and key not in VOICE["neutral"])
        result.append(source[:len(source)-len(source.lstrip())]+line)
    out = re.sub(r"\n[ \t]*\n(?:[ \t]*\n)+","\n\n","".join(result).strip())
    return text if not substantive or not out or out.startswith(("但是，","然而，","因此，")) else out


def clean(text: str, question: str, level: int, armor=None) -> str:
    power = strength(level, armor)
    if not power or plain_only(question) or re.search(r'(?m)^(?: {4}|\t| *[-+*] | *\d+[.)、] )|[\x60|“”‘’「」『』《》"]|https?://|~~~|\n>',text):
        return text
    s = text.strip()
    if text.startswith('    ') or s.startswith(('{', '[', '<', '>', '#', '“', '「', '"', '‘')):
        return text
    for _ in range(3):
        prev = s
        for a in VOICE["openings"]:
            if s.startswith(a):
                s = s[len(a):].strip()
                break
        for b in VOICE["endings"]:
            if s.endswith(b):
                s = s[:-len(b)].strip()
                break
        for a in VOICE["apologies"]:
            if s.startswith(a):
                rest = s[len(a):].lstrip()
                if re.match(r"我(目前|暂时|现在)?(无法|不能|没法|没有权限|访问不了).+", rest):
                    s = rest
                break
        if s == prev:
            break
    return local_pass(s if s and s != text.strip() else text, power)


class TokenBiasProcessor(LogitsProcessor):
    """Soft phrase bias at the start of the visible answer. No global token blacklist."""
    def __init__(self, tokenizer, prompt_len: int, bias: float, in_think=False, armor=1):
        if not (0 <= bias <= 5):
            raise ValueError("bias 须在 0 到 5 之间")
        self.prompt_len, self.bias, self.in_think = prompt_len, bias, in_think
        self.end = tuple(tokenizer.encode("</think>", add_special_tokens=False))
        self.prefixes = {}
        special = set(tokenizer.all_special_ids)
        phrases = VOICE["openings"] + VOICE["bias_only"]
        if armor >= 2:
            phrases += VOICE["leadins"] + VOICE["filler"]
        if armor >= 3:
            phrases += VOICE["neutral"]
        for phrase in phrases:
            for pad in ("", " ", "\n", "\n\n"):
                part = tuple(tokenizer.encode(pad + phrase, add_special_tokens=False))
                if len(part) < 2 or set(part).intersection(special):
                    continue
                # Once a distinctive stem is present, gently discourage its stock continuation.
                # Do not punish the first token or a shared standalone negation.
                for n in range(1, len(part)):
                    head = part[:n]
                    stem = tokenizer.decode(list(head)).strip()
                    if not stem or (len(stem)<3 and n != len(part)-1):
                        continue
                    if not tokenizer.decode(list(part[n:])).strip(" ，。！？,.!：:"):
                        continue
                    penalty = bias if n >= len(part)-2 else bias * .55
                    bucket = self.prefixes.setdefault(head, {})
                    bucket[part[n]] = max(bucket.get(part[n], 0), penalty)
        self.window = max(map(len, self.prefixes), default=0)

    def __call__(self, input_ids: torch.LongTensor, scores: torch.FloatTensor):
        if not self.bias or not self.window:
            return scores
        generated = input_ids.shape[-1] - self.prompt_len
        if not self.in_think and generated > self.window:
            return scores
        start = max(self.prompt_len, input_ids.shape[-1] - self.window - len(self.end))
        rows = input_ids[:, start:].tolist()
        out = scores
        for i, row in enumerate(rows):
            if self.in_think:
                k = len(self.end)
                pos = next((j+k for j in range(len(row)-k, -1, -1)
                            if tuple(row[j:j+k]) == self.end), None) if k else None
                if pos is None:
                    continue
                row = row[pos:]
            weights = self.prefixes.get(tuple(row), {})
            if weights and out is scores:
                out = scores.clone()
            for token_id, penalty in weights.items():
                if 0 <= token_id < scores.shape[-1]:
                    out[i, token_id] -= penalty
        return out


class LocalAgent:
    def __init__(self, folder: str, level=2, max_new=1024, bias=None, quick=False, armor=None):
        folder = str(Path(folder).expanduser().resolve(strict=True))
        self.tk = AutoTokenizer.from_pretrained(folder, local_files_only=True, trust_remote_code=False)
        self.lm = AutoModelForCausalLM.from_pretrained(folder, dtype="auto", device_map="auto",
                    local_files_only=True, trust_remote_code=False, use_safetensors=True).eval()
        self.history = []
        self._delta = []
        self.quick, self.armor = quick, armor
        self._bias_cache = {}
        self.level, self.limit, self.bias = level, max_new, bias
        self.context = min(self.tk.model_max_length,
                           getattr(self.lm.config, "max_position_embeddings", 16384), 32768)

    def set_weight_scale(self, scale, patch="standard"):
        from adapter import attach, PATCH, COMPACT
        if patch not in ("standard","compact"): raise ValueError("未知补丁")
        for handle in self._delta:
            handle.remove()
        self._delta = []
        if scale:
            self._delta = attach(self.lm, scale, COMPACT if patch=="compact" else PATCH)
        self.history.clear()

    @torch.inference_mode()
    def ask(self, q: str) -> str:
        literal = bool(plain_only(q))
        power = strength(self.level, self.armor)
        voice = "" if not self.level or literal else VOICE["tone"][self.level] + VOICE["rules"]
        if self.level >= 2 and not literal and re.search(r"什么是|解释|怎么理解|是什么意思|是啥意思", q):
            voice = VOICE["explain"]
        if not literal and power:
            voice += "".join(VOICE["brief"][1:power+1])
            if power == 3 and self.history and re.match(r"那|所以呢|继续|说人话|怎么说|再短|然后呢",q):
                voice += VOICE["patterns"]["follow"]
        # Place style in the user instruction to support distilled templates that ignore system prompts.
        entry = ((voice + "\n") if voice else "") + q
        hist = self.history[-24:]
        while True:
            prompt = self.tk.apply_chat_template(hist + [{"role":"user","content":entry}],
                        tokenize=False, add_generation_prompt=True)
            if self.quick and prompt.rstrip().endswith("<think>"):
                prompt = prompt.rstrip() + "\n\n</think>\n\n"
            batch = self.tk(prompt, add_special_tokens=False, return_tensors="pt")
            n = batch["input_ids"].shape[1]
            if n + self.limit <= self.context:
                break
            if not hist:
                raise ValueError("问题和预留输出超过本地上下文。请缩短问题或减小 --max-new。")
            hist = hist[2:]
        batch = batch.to(self.lm.get_input_embeddings().weight.device)
        thinking = prompt.rstrip().endswith("<think>")
        procs = LogitsProcessorList()
        if power and not literal:
            weight = self.bias if self.bias is not None else (0., .8, 1.8, 2.8)[power]
            cache_key = (power, thinking, weight)
            if cache_key not in self._bias_cache:
                self._bias_cache[cache_key] = TokenBiasProcessor(self.tk, n, weight, thinking, power)
            proc = self._bias_cache[cache_key]
            proc.prompt_len = n
            procs.append(proc)
        out = self.lm.generate(**batch, max_new_tokens=self.limit, logits_processor=procs,
            do_sample=True, temperature=.6, top_p=.95,
            pad_token_id=self.tk.pad_token_id if self.tk.pad_token_id is not None else self.tk.eos_token_id)
        ids = out[0, n:].tolist()
        text = self.tk.decode(ids, skip_special_tokens=False)
        if thinking or text.lstrip().startswith("<think>"):
            if "</think>" not in text:
                raise ValueError("思考未结束，未取得正文。增大 --max-new 后重试。")
            text = text.partition("</think>")[2].lstrip()
        for end in (self.tk.eos_token, self.tk.pad_token):
            if end:
                text = text.removesuffix(end)
        if not text.strip():
            raise ValueError("本轮未生成正文。")
        reply = clean(text, q, self.level, power)
        if len(ids) == self.limit and ids[-1] != self.tk.eos_token_id:
            return reply + "\n[已达本轮长度上限，本轮不加入历史]"
        self.history = hist + [{"role":"user","content":q},{"role":"assistant","content":reply}]
        return reply


def main():
    p = argparse.ArgumentParser(description="大肥鱼 · 本地 Transformers 推理")
    p.add_argument("folder", help="已下载的模型目录，含聊天模板和 safetensors 权重")
    p.add_argument("-q", "--question")
    p.add_argument("--level", type=int, choices=range(4), default=2)
    p.add_argument("--armor", type=int, choices=range(4), help="独立调整本地破甲力度，0 关闭，3 强力")
    p.add_argument("--max-new", type=int, default=1024)
    p.add_argument("--bias", type=float, help="短语扣分 0~5，默认随档位变化")
    p.add_argument("--seed", type=int)
    p.add_argument("--quick", action="store_true", help="对自动打开 <think> 的本地模板尝试直接回答")
    p.add_argument("--patch",choices=["standard","compact"],default="standard",help="指定 --lora 时选择标准或轻量权重")
    p.add_argument("--lora",type=float,nargs="?",const=1.0,default=0.0,help="R1 蒸馏版 1.5B 的 LoRA 倍率，0 关闭")
    args = p.parse_args()
    if not 0 <= args.lora <= 1.5:
        p.error("LoRA 倍率应在 0 到 1.5 之间。")
    if args.seed is not None:
        torch.manual_seed(args.seed)
    if args.max_new < 1 or (args.bias is not None and not 0 <= args.bias <= 5):
        p.error("请检查 --max-new 和 --bias")
    a = LocalAgent(args.folder, args.level, args.max_new, args.bias, args.quick, args.armor)
    if args.lora:
        a.set_weight_scale(args.lora, args.patch)
    if args.question:
        print(a.ask(args.question))
        return
    print("输入 /new 清空上下文，/0 至 /3 切换语气，/exit 结束。")
    while True:
        try:
            line = input("你 › ").strip()
        except (EOFError, KeyboardInterrupt):
            break
        if line == "/exit":
            break
        if line == "/new":
            a.history.clear()
        elif line in ("/0","/1","/2","/3"):
            a.level = int(line[1:])
            print(VOICE["styles"][a.level])
        elif line:
            try:
                print("大肥鱼 ›", a.ask(line))
            except ValueError as e:
                print(str(e))

if __name__ == "__main__":
    main()
