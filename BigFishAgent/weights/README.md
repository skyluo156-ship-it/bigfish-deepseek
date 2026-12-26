# 本地权重与复现

安装 APK 自带标准和轻量两份权重补丁。下面的步骤只供想复现训练的人使用。

## 标准权重实际改在哪里

底模为 DeepSeek-R1-Distill-Qwen-1.5B 的 Unsloth Q4_K_M 量化文件。手机端用 llama.cpp 直接加载 GGUF。最后 7 个 Transformer 块，也就是编号 21 至 27 的层，各对注意力的 V、输出投影和前馈网络的 gate、up、down 投影加载低秩增量。共 35 对矩阵、2,035,712 个参数。秩为 8，alpha 为 16。文件保存 FP16 增量。应用切换到原始权重时不加载增量。

训练在 CPU 上进行。先让量化底模对样例进行教师强制推理，记录每一步正确词元、64 个高分候选和隐状态。再从相同 GGUF 读取并反量化冻结矩阵，使用 BF16 矩阵乘法和 FP32 残差。损失对所有样例的正确词元和候选并集计算交叉熵，首词元额外加权。只训练最后 7 层的 LoRA 参数。优化器使用 AdamW，随机种子 27。量化推理与训练时的矩阵乘法存在数值差异。

训练集是 96 条为这次实验编写的中文示例，覆盖公共治理、历史、表达、计算和资料不足时的回答。样本很小，没有经过独立事实审定。开发中先后试了输出层和内部层方案。初版出现过年份混乱、算错、混入英语等问题，随后补充了相关样例。对照题没有逐字加入训练集，部分题材和知识点高度接近。结果只适合做回归检查。不要据此推算通用正确率、拒答率或其他型号的表现。

## 运行环境

以下命令在解压后的工程根目录执行。需要 Linux、C++17、CMake、Ninja、JDK 21、Python 3.12 和支持 BF16 的 CPU 或相应软件实现。Linux 构建与 Android 使用同一份 fish.cpp，OpenMP 和处理器内核可能不同。不同硬件复训的权重及生成文本可能有差异。

可用资源包括 [llama.cpp b8196](https://github.com/ggml-org/llama.cpp/releases/tag/b8196)、[底模的量化文件](https://huggingface.co/unsloth/DeepSeek-R1-Distill-Qwen-1.5B-GGUF/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf)、[原模型分词器](https://huggingface.co/deepseek-ai/DeepSeek-R1-Distill-Qwen-1.5B/resolve/main/tokenizer.json) 和 [Java 测试的 JSON 库](https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/)。用 retrain.sh 时会检查模型和分词器的 SHA-256。

```bash
export JAVA_HOME=/path/to/jdk-21
export PATH="$JAVA_HOME/bin:$PATH"
export LLAMA_SRC=/path/to/llama.cpp-b8196
export BASE=/path/to/DeepSeek-R1-Distill-Qwen-1.5B-Q4_K_M.gguf
export TOKENIZER=/path/to/tokenizer.json
export HOST_BUILD="$PWD/build-linux" HOST_OUT="$PWD/fish" HOST_LIB="$PWD/libfish.so"
export JSON_JAR=/path/to/android-json.jar
bash android/native/build-host.sh
bash android/tests/local.sh "$BASE" android/assets/direct.gguf android/tests/questions.txt both
bash android/tests/local.sh "$BASE" android/assets/direct.gguf android/tests/questions.txt edges
# 可选的文件导入验证需要约 1.2 GB 临时空间
bash android/tests/local.sh "$BASE" android/assets/direct.gguf android/tests/questions.txt store
```

## 重新训练

```bash
python3 -m venv .venv
source .venv/bin/activate
python3 -m pip install -r weights/requirements.txt
bash weights/retrain.sh
```

运行后可在 training/epochs 查看各轮 GGUF。先用 fish 对比不同版本，选定后再用 install.py 校验并替换工程中的补丁和 Java 校验值。重新打包的步骤在上级 README 中。

```bash
echo '为什么公共预算应该公开？' | "$HOST_OUT" "$BASE" android/assets/direct.gguf 1 320
echo '为什么公共预算应该公开？' | "$HOST_OUT" "$BASE" - 0 320
```

命令行会在记录结尾输出 ASCII 30 分隔符和生成的词元数。手机只显示正文。详细对照保存在 android/tests/local-results.json。

## 标准版的校验

选用第 4 轮，推理倍率 1.0。补丁 SHA-256 为 `ad500d1573fb7322340639e8a9a6641bde8432b9e504ee937078f2f058291d80`。安装自行重训的补丁前请保留原文件，使用 `python3 weights/install.py training/epochs/epoch4.gguf` 替换。复现 Python 中的矩阵测试可执行 `python3 python/test_adapter.py /path/to/DeepSeek-R1-Distill-Qwen-1.5B`。


## 轻量版的压缩和验证

`project.py` 对每对低秩因子分别做薄 QR 分解，在中间的 8 × 8 矩阵上做奇异值分解，取前 4 项再还原为 FP16 因子。alpha 从 16 调为 8，保持 alpha 与秩之比为 2。补丁共 1,017,856 个参数。写入 FP16 前，保留的各层增量矩阵 Frobenius 范数平方之和占原来的 98.97051%。这个比例仅衡量矩阵近似，不能推算回答质量或推理速度。

```bash
python weights/project.py android/assets/direct.gguf /tmp/compact.gguf 4
sha256sum /tmp/compact.gguf
python python/test_patches.py
```

随包轻量版 SHA-256 为 `61418c00efc9380db64d913c1b44b1011defa8706816265627ee9d0779d2ee3b`。不同的数值库可能产生符号不同但乘积一致的因子。自训时 `install.py` 只替换标准版。如需同步轻量版，运行压缩脚本并确认目标文件是 Rank 4、alpha 8 的 35 对投影，再复制到 `android/assets/compact.gguf` 并同步更新 MainActivity 中的 COMPACT_HASH。不要复用旧测试数据作为新权重的验证结论。

`test_patches.py` 在与原模型投影形状一致的零输出模块上验证真实增量、缩放和卸载。Android 的自动分流与史料摘要仅在 Java 中实现。手机和 Python 都能单独加载标准或轻量补丁。
