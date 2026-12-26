# 大肥鱼+ 1.3.0

一款支持 Android 8.0 及以上 64 位 ARM 手机的独立聊天应用。手机安装 APK 即可，补丁已经内置。源码包供复核、测试和自行构建使用。

**先保留旧版。** 本次没有 1.2.0 的签名私钥。新应用包名为 `net.sky.fish.plus`，版本号为 4，使用单独的签名。可和旧版 `net.sky.fish` 并存。旧版的对话、固定记忆、密钥和应用私有目录中的底模不会自动迁移。确认资料已保存再考虑卸载旧版。

## 手机上手

1. 打开大肥鱼+，顶部显示「R1 · 自动」。计算、常用口语替换、逐字复述、内置词典及少数审批风险问题无需底模或 Key 即可尝试。例如输入「原价 160 元，打八折」，再追问「再减 8 元呢？」。
2. 要用手机运行模型，在首页点「下载聊天底模」。建议连 Wi-Fi，预留至少 1.2 GB，保持应用在前台。可从魔搭或 Hugging Face 下载，也可导入之前单独存在文件管理器里的同一 GGUF。中断后支持续传，下载站不支持时会重新开始。文件校验通过后才启用。
3. 要用云端，点「用自己的 API Key 聊天」，或者点顶部选 Flash 或 Pro，再在设置里填 Key。云端按开放平台用量计费。两种模式独立保存对话，切换时不会把本地问题、草稿和记忆带到云端。没有底模或本地失败时，消息不自动转到云端。
4. 点输入框上方的「智能分流」查看补丁说明。点顶部模型名固定一种权重。最新本机回答下方可以用相同问题和对话背景做原版对照。原始权重的回答可以用标准版对照。追问只使用第一份回答，参考资料与对照文本不进入后续上下文。
5. 在底模管理中可删除本机模型，保留密钥和聊天。历史对话在左上角，固定记忆在输入框上方的图钉内。

![首次打开](preview/home.png)

## 四种本地模式

| 模式 | 处理方式 |
|---|---|
| 自动 | 先尝试适用的本机工具。普通聊天走原始权重，公共议题倾向标准补丁。要求列点并说明影响时优先轻量补丁，个别缺项时最多尝试一次补全 |
| 轻量 | 固定 Rank 4，直接生成，不走自动工具和补全 |
| 标准 | 固定 Rank 8，沿用 1.2.0 的权重增量 |
| 原始 | 不加载 LoRA，便于同题对照 |

手选固定权重时，能够识别的算式仍会另列验算，复制按钮复制模型原答。两份补丁都只在本地运行，均不修改底模文件或 DeepSeek 官方模型。

![选择模型](preview/models.png)

## 本地处理结构

- `LocalFlow.java` 按问题与近期话题选择工具或补丁，把实际执行方式、生成次数和警告传给界面。关键词分类有误判的可能。用户可手动选权重。
- `OfflineMath.java` 解析短算式、百分比变化、打折、按月存款和单价乘数量。追问只沿用上一条标记为本机计算器的金额。界面保留算式，方便核对。
- `PlainEditor.java` 处理引号、冒号或换行后的日常改写，按固定词组替换。没有可用替换时尝试模型改写。数字、日期和否定等锚点不一致时保留原句。检查不能证明语义完全一致。明确要求逐字复述单段引文时直接提取原文。
- `PocketGlossary.java` 只查 10 个术语及别名，附 NIST 词典链接。复合提问仍交给模型。`ApprovalCheck.java` 从“先获许可才能上报”类短问题中提取审批方和动作，用条件句解释一种潜在后果。它不调查实际事件。
- `references.json` 提供 1981 年[《关于建国以来党的若干历史问题的决议》](https://www.12371.cn/2021/11/09/ARTI1636454249781129.shtml)四段的离线摘要。史料核对与模型的回答单独展示。摘要是编辑概括，点击来源可在外部浏览器查看原文。摘要不会替换或自动证实模型的说法。
- `LocalEngine.java` 使用 4 个 CPU 线程和 2048 词元上下文，最多保留最近 4 轮完整问答。首轮最多生成 320 个词元，补全最多生成 96 个。检查连续编号和文本重复只能减少部分缺项。短答仍可能含糊、答错或漏掉因果关系。
- `ModelStore.java` 负责下载、导入、续传、两份 LoRA 的完整性校验及清理。应用只声明网络权限。文件选择走安卓系统界面。

## 模型文件

- 底模为 [DeepSeek-R1-Distill-Qwen-1.5B](https://huggingface.co/deepseek-ai/DeepSeek-R1-Distill-Qwen-1.5B) 的 [Unsloth Q4_K_M 量化版](https://modelscope.cn/models/unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/master/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf)。固定 1,117,321,312 字节。文件名为 `DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf`。SHA-256 为 `f3bdf9cf31dee4b57ae4e455a1cb0d01b5c2c1b50d72d3112141c195506c2840`。
- `android/assets/direct.gguf` 大小为 4,076,480 字节，轻量版 `compact.gguf` 为 2,040,768 字节。均覆盖最后 7 层共 35 个投影。轻量版来自标准版的低秩压缩，本次没有重新训练。方法和局限见[权重说明](weights/README.md)。
- 同一份 1.5B 底模只需下载一次。不含完整底模、API Key、发行签名私钥或密码。设备存储需求还包括安装包、缓存和聊天记录。

## 从 1.2.0 源码应用增量

完整的 `BigFishAgent` 目录已经是 1.3.0，无需重复打补丁。另附 `BigFish-1.2.0-to-1.3.0.patch` 供保有原版源码的开发者核对。在之前原样解压的 1.2.0 工程目录中运行，替换命令中的路径。

```bash
cd /path/to/old/BigFishAgent
git apply --check /path/to/BigFish-1.2.0-to-1.3.0.patch
git apply /path/to/BigFish-1.2.0-to-1.3.0.patch
```

这是源码差异文件，手机直接装 APK。自己构建请保存好自己的签名私钥和口令。

## 可选的原生库重建

使用 Linux、NDK r27c、CMake 和 Ninja。下载 [llama.cpp b8196](https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/b8196)，该压缩包 SHA-256 为 `eb213367fc67253a3079dcb9aa66fb0bbfdb0bc81e853f14e22369d32d18a226`。先解压再按以下命令运行。随包附有开源许可。

```bash
export ANDROID_NDK_HOME=/path/to/android-ndk-r27c
export LLAMA_SRC=/path/to/llama.cpp-b8196
export BUILD_DIR="$PWD/build-android"
bash android/native/build-lib.sh
bash android/native/link.sh
```

## 云端的口吻与精简

| 档位 | 对话方式 |
| --- | --- |
| 原版 | 只使用基础口吻，搭配 L0 可关闭本地精简 |
| 自然 | 顺着你的语气接话，少寒暄，少列提纲 |
| 直说 | 先表态，给具体理由，少重复总结 |
| 极简 | 普通问题尽可能一两句，保留代码、长文和明确要求的细节 |

点输入框上方的「直说 L3」可分别选择口吻和破甲力度。也可以在设置里点「说话风格与破甲」。选好后点保存，选择会留在本机。设置页使用固定示例，不发送 API 请求。

| 破甲力度 | 如何处理 | 额外模型请求 |
| --- | --- | --- |
| L0 关闭 | 保留生成的原文 | 0 |
| L1 去客套 | 去掉匹配的首尾寒暄，移除部分例行道歉，保留实际原因 | 0 |
| L2 去官腔 | 同时检查正文开场和整句填充语 | 0 |
| L3 强力 | 加上空泛表态、相邻重复、逐字总结和部分重复空泛收尾检测。识别聊天、选择、排障、追问等场景，参考前两轮的重复开头 | 0 |
| L4 深改 | 在 L3 的基础上，按需请 Flash 标记冗余句的编号，再由手机核对并从原文中删句 | 每轮至多 1 次，另计费 |

![破甲档位](preview/tone.png)

### 一次真实的规则测试

原输入是“当然可以！先说结论：我选二号。两者各有优劣。二号少走十分钟。总之，二号少走十分钟。希望这能帮到你！”

L3 输出为“我选二号。二号少走十分钟。”这是一组固定文本的程序测试。模型实际回复会变化。处理有改动就能点「看原文」，两种文本都可复制。只有点「重答」并确认时才会为重新回答发起请求。

### 深改触发条件

L4 需单独开启。首次调用仍用选中的模型。未打开联网、未调用本机计算器、回复完整、提问不超过 600 个 UTF-16 单元，且首轮精简后仍有 42 到 1200 个单元的普通文字，才继续判断。一般需命中至少两种官样表达，较长的短问长答也可能触发。复杂结构、引文、带代码或链接的文字、要求逐字保留的任务和部分专业话题会跳过自动深改。

追加请求只给 Flash 发送本轮待精简的句子和筛选指令，不带上历史、固定记忆、工具信息和原问题。Flash 只能建议删哪些句子，不能重写事实或追加段落。手机按句号、问号、感叹号和换行分句。优先保护含数字、否定、条件、英文字母等标记的句子，拒绝越界编号、重复编号、大幅删减等结果。判断仍可能漏掉语境，可随时查看原文。深改中点停止会保留首答。超时、解析异常或校验失败也保留首答。已发起的请求可能计费。

![按需精简](preview/l4.png)

所有档位都调整对话表达，官方平台的模型权重、服务权限和拒答机制保持原样。

## 云端模型、工具和记忆

- 选择 Flash 时使用 `deepseek-flash`。模型名称跟随平台更新。另可手动切换 `deepseek-v4-pro`。
- 深度思考和联网默认都关。普通模式允许模型按需调用本机四则计算器，处理小数、百分数和括号。最多两轮工具调用，最后一轮只生成答案，每个问题至多三次模型请求。已调用工具的问答不会叠加 L4 请求。计算器不执行脚本。聊天请求的输出上限为普通 8192 tokens、深度思考 16384 tokens，L4 选句请求上限为 192 tokens。
- 联网开启后改用官方服务端搜索和读链接工具，是否触发由模型决定。联网结果会增加上下文用量。仅在接口返回引用时提供「来源」按钮。后续问答只保留问答正文，不带上一步抓取的整页资料，必要时请再次提供链接。
- 每轮仅从当前对话选取最近 24 轮完整问答，总计至多 48000 个 UTF-16 单元。输入最多 24000 个单元。太长的历史按整轮舍弃。点图钉可为这一段聊天固定不超过 1200 个单元的背景，每轮带上，可修改或删除。更换对话即隔离。
- 设置和对话自动存到本机。存档超过 400 万个 UTF-16 单元时会提示清理，最近更改可能无法落盘。停止或断网不自动重发，已经产生的推理可能计费。回复下方的 tokens 来自接口统计，包含当轮所有已完成请求。
- Key 与聊天记录分开存储，使用 Android Keystore 管理密钥和 AES-GCM 加密。只有原生层读取 API Key。聊天页从安装包内载入，关闭页面联网、文件读取和外部导航。仅声明 INTERNET 权限。访问开放平台或参考来源会调用系统浏览器。
- 发送时问题、选取的对话上下文以及固定记忆会发往 DeepSeek。云端请求和 Key 只发给 `https://api.deepseek.com`。另外，只有选择下载底模时才会访问下载站点及其分发服务器。清空记录只删除本地存档。若要撤销 Key，请到开放平台操作。
- 401 或 403 时核对 Key 和权限，402 时查余额，429 时稍后再试。验证只请求模型列表，无法保证余额充足或推理服务即时可用。

## 安卓打包

安卓核心位于 `android/src/net/sky/fish`。Agent.java 负责上下文、SSE、工具调度和首尾清理，Direct.java 实现分层规则、深改请求和结果校验，Client.java 限定官方接口，Calculator.java 实现十进制表达式，Vault.java 管理密文，MainActivity.java 管理页面和系统交互。界面在 `android/assets`，语气和短语列表在 `voice.json`。

工程已经包含 arm64-v8a 原生库及补丁。重新编译 APK 时，安装 JDK 21、Android SDK Platform 35、Build Tools 35.0.0 和 zip。在 Bash 中运行下面的命令，修改示例路径。

```bash
export JAVA_HOME=/path/to/jdk-21
export ANDROID_SDK_ROOT=/path/to/android-sdk
read -rsp '本机签名口令 ' BIGFISH_STOREPASS
export BIGFISH_STOREPASS
bash android/build.sh
unset BIGFISH_STOREPASS
```

输出写到 `android/dist`。首次构建默认在用户目录的 .android 下创建个人签名证书，后续构建保留同一份证书与口令。提供的源码中没有发行签名私钥。用自己新建的签名构建时，无法直接覆盖不同签名的同包名应用。卸载会删除本地数据。

## 可选的 Python 本地推理

需要电脑或服务器、Python 3.12 和已下载的 Transformers 兼容模型。整套基础权重、Key 和依赖均未打包。请在解压后的工程根目录执行，保留共用的语气文件。根据你的 CPU 或 GPU 安装适配的 PyTorch。

```bash
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r python/requirements.txt
python python/local_agent.py /path/to/model --level 2 --armor 3 -q '用一段话解释什么是最小权限原则。'
python python/local_agent.py /path/to/model --quick
```

本地脚本沿用了 AutoTokenizer、AutoModelForCausalLM、LogitsProcessorList 和 generate。原先的全词表固定扣分改成按行识别回答开头的短语片段，只在已经出现特定前缀时压低后续 token 的分数。新增 `--armor 0` 至 `--armor 3`，独立于口吻参数 `--level`。按力度扩充口头禅前缀库，生成后再进行局部删句。Python 保持离线运行，L4 仅在 Android 端可用。力度 0 到 3 的默认偏置分别是 0、0.8、1.8、2.8。可用 `--bias` 在 0 到 5 之间调整。不会把“无法”“不能”拆成零散 token 在全文扣分。手机端云模式仍使用指令和文本处理。手机本地模式不运行这套短语规则。

可以在上述命令后追加 `--lora 1` 加载标准版，追加 `--lora 1 --patch compact` 加载轻量版。使用未量化的 DeepSeek-R1-Distill-Qwen-1.5B，选择 `--quick --level 0 --armor 0` 可关掉口吻和短语处理，保留权重增量。省略 `--lora` 或传 0 可关闭权重增量。Python 的采样、数值精度和安卓端不同。

脚本仅加载本地 safetensors 和兼容的聊天模板，不运行远程自定义代码。对自动打开思考标记的模板，`--quick` 会尝试直接作答，短题速度可能更快，复杂题建议使用默认模式。无正文时可增加 `--max-new`。不带 `-q` 可连续聊天，`/new` 清空本轮历史，`/0` 到 `/3` 切换语气，`/exit` 结束。本地脚本仅用于聊天和分词实验，手机端的联网和计算器在 Java 工程中。

## 复测

```bash
# 使用 JDK 及 Android 兼容的 org.json 包
export JSON_JAR=/path/to/android-json-0.0.20131108.vaadin1.jar
bash android/tests/check.sh

# 需要 Playwright 和 Chromium，可用 CHROME_BIN 指定已有浏览器
python -m pip install playwright
python -m playwright install chromium --only-shell
python android/tests/ui_check.py
# 回放四条 Flash 样本，参数可选，可填写 APK 的绝对路径
bash android/tests/replay.sh

# 可选填入本地模型目录，增加真实分词器检查
TEST_MODEL_DIR=/path/to/model python python/test_phrase.py -v
```

Java 测试依赖可从 [Maven Central](https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/) 获取。安卓请求格式参考 [Chat Completions](https://api-docs.deepseek.com/zh-cn/api/create-chat-completion/)、[联网工具](https://api-docs.deepseek.com/zh-cn/guides/web_tools/) 和 [工具调用](https://api-docs.deepseek.com/zh-cn/guides/tool_calls/)。


针对本地权重的验证命令见 weights/README.md。用 `python android/tests/local_ui.py /path/to/BigFish-1.3.0.apk` 可在 Chromium 中回放随包的实际模型回答，检查显示、复制及持久化。


## 新版测试入口

设置好 [Linux 本机依赖](weights/README.md) 后，可在项目目录执行以下命令。每行问题都单独开一个空对话。

```bash
bash android/tests/smart.sh "$BASE" check
for group in questions additional public; do
  bash android/tests/smart.sh "$BASE" "android/tests/$group.txt" > "$group.jsonl"
done
python python/test_patches.py
```

`local-results.json` 为 1.2.0 的原始权重和标准补丁记录，`smart-results.json` 收录 1.3.0 的 21 条原答及加测题修正前的记录。前三组依次为原题、针对工具与分流的加测、五条公共议题及复述。已根据部分结果修改程序，不能据此推算通用得分。测试基于 Linux Java/JNI 和打包界面的 Chromium 回放。未在实体安卓手机安装，未用私人 Key 发起付费云端请求。手机上的内存、速度、下载网络与系统 WebView 表现有待实机确认。
