"""No inference or network. Optional local tokenizer via TEST_MODEL_DIR."""
import os
import unittest
import torch
from local_agent import TokenBiasProcessor, clean, AutoTokenizer, VOICE

class TinyTokenizer:
    all_special_ids = [0]
    def __init__(self):
        self.ids = {}
        self.words = {}
    def encode(self, txt, add_special_tokens=False):
        for char in txt:
            if char not in self.ids:
                n = len(self.ids)+1
                self.ids[char] = n
                self.words[n] = char
        return [self.ids[c] for c in txt]
    def decode(self, ids):
        return ''.join(self.words[i] for i in ids)

class Cases(unittest.TestCase):
    def test_touch_only_one_row_and_only_opening(self):
        t=TinyTokenizer()
        p=TokenBiasProcessor(t,2,2.)
        inputs=torch.tensor([[1,1]+t.encode("当然可"),[1,1]+t.encode("不一定")])
        raw=torch.zeros((2,512))
        after=p(inputs,raw)
        self.assertEqual(after[0,t.ids["以"]].item(),-2.)
        self.assertTrue((after[1]==0).all() and (raw==0).all())
        self.assertTrue(torch.equal(p(torch.tensor([[1,1]+t.encode("正文当然可")]),raw[:1]),raw[:1]))
        self.assertTrue(torch.equal(p(torch.tensor([[1,1]]),raw[:1]),raw[:1]))
    def test_layers(self):
        raw="当然可以！先说结论：我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。希望这能帮到你！"
        self.assertEqual(clean(raw,"路线怎么选",2,0),raw)
        self.assertTrue(clean(raw,"路线怎么选",2,1).startswith("先说结论"))
        self.assertIn("两者各有优劣",clean(raw,"路线怎么选",2,2))
        self.assertEqual(clean(raw,"别说套话，怎么选",2,3),"我选二号。二号少走十分钟。")
        self.assertEqual(clean(raw,"逐字还原",2,3),raw)
        self.assertEqual(clean("很抱歉，我无法读取日志。","看到了吗",2,3),"我无法读取日志。")
        self.assertEqual(clean("两者各有利弊。","怎么选",2,3),"两者各有利弊。")
        self.assertEqual(clean("如果网络慢，别重装。总之，如果网络慢，别重装。","为啥",2,3),"如果网络慢，别重装。")

    def test_last_sentence(self):
        lead="先限制程序的权限。这样确保了系统的安全性和稳定性。"
        tail="它在日常维护中至关重要，确保了系统的正常运行和数据的安全性。"
        self.assertEqual(clean(lead+tail,"为什么",2,3),lead)
        self.assertEqual(clean(lead+tail,"为什么",2,2),lead+tail)
        self.assertIn("3台",clean(lead+tail.replace("系统","3台系统"),"为什么",2,3))
        self.assertIn("非日常",clean(lead+tail.replace("日常","非日常"),"为什么",2,3))

    def test_broader_prefixes(self):
        t=TinyTokenizer()
        lite=TokenBiasProcessor(t,1,1.,armor=1)
        strong=TokenBiasProcessor(t,1,2.8,armor=3)
        self.assertGreater(len(strong.prefixes),len(lite.prefixes))
        ids=torch.tensor([[1]+t.encode("两者各有")])
        raw=torch.zeros((1,2048))
        self.assertLess(strong(ids,raw)[0,t.ids["优"]].item(),0)
        self.assertEqual(lite(ids,raw)[0,t.ids["优"]].item(),0)

    def test_thinking(self):
        t=TinyTokenizer()
        p=TokenBiasProcessor(t,1,2.5,True)
        raw=torch.zeros((1,512))
        hidden=p(torch.tensor([[1]+t.encode("当然可")]),raw)
        self.assertTrue(torch.equal(hidden,raw))
        final=p(torch.tensor([[1]+t.encode("内部文本</think>\n\n当然可")]),raw)
        self.assertLess(final[0,t.ids["以"]].item(),0)
    def test_boundaries(self):
        s="当然可以！权限不足，无法写入。希望这能帮到你！"
        self.assertEqual(clean(s,"为什么",2),"权限不足，无法写入。")
        for q in ("直接翻译","逐字输出","给我写段代码","JSON","道歉"):
            self.assertEqual(clean(s,q,3),s)
        self.assertEqual(clean("当然可以！","可以吗",3),"当然可以！")
        self.assertEqual(clean(s,"为什么",0),s)
    @unittest.skipUnless(os.environ.get('TEST_MODEL_DIR'),'set TEST_MODEL_DIR to test real tokenizer')
    def test_checkpoint(self):
        tk=AutoTokenizer.from_pretrained(os.environ['TEST_MODEL_DIR'],local_files_only=True)
        p=TokenBiasProcessor(tk,1,2.,True,3)
        raw=torch.zeros((1,len(tk)+1024))
        hits=0
        phrases=sum((VOICE[k] for k in ['openings','bias_only','leadins','filler','neutral']),[])
        for phrase in phrases:
            ids=tk.encode("</think>\n\n"+phrase,add_special_tokens=False)
            for n in range(1,len(ids)):
                out=p(torch.tensor([[1]+ids[:n]]),raw)
                if out[0,ids[n]]<0:
                    hits+=1
                    break
        print("Detected configured opening stems:",hits,"/",len(phrases))
        self.assertGreater(hits,10)
        for s in ("无法","不能提供","抱歉"):
            self.assertTrue(torch.equal(p(torch.tensor([[1]+tk.encode("</think>\n\n"+s,add_special_tokens=False)]),raw),raw))
if __name__=="__main__":
    unittest.main()
