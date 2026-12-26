# 大肥鱼+ · Android 1.3.0

在 64 位 ARM 安卓手机上运行 DeepSeek R1 蒸馏版 1.5B，也可以用自己的 DeepSeek API Key 直连云端。支持 Android 8.0 及以上。

**[下载安卓安装包 · 8.7 MiB](https://github.com/skyluo156-ship-it/bigfish-deepseek/raw/refs/heads/android-1.3.0/release/BigFish-1.3.0.apk)**　·　[下载源码和增量补丁](https://github.com/skyluo156-ship-it/bigfish-deepseek/raw/refs/heads/android-1.3.0/release/BigFish-1.3.0-source.zip)　·　[下载离线测试报告](https://github.com/skyluo156-ship-it/bigfish-deepseek/raw/refs/heads/android-1.3.0/release/BigFish-1.3.0-test.html)　·　[校验值](release/SHA256SUMS)

<img src="BigFishAgent/preview/home.png" width="250" alt="大肥鱼加号聊天首页"> <img src="BigFishAgent/preview/models.png" width="250" alt="选择本地权重和云端模型">

## 开始聊天

- **本地模式**　选择「R1 · 自动」。计算、部分口语改写、逐字复述和词典可直接使用。完整本地聊天需一次下载约 1.12 GB 的底模，或者导入同版 GGUF。
- **权重选择**　轻量和标准两份 LoRA 已随 APK 提供。点顶部模型名可固定一种补丁或切回原始权重，最新回答下方可做同题对照。
- **云端模式**　点「用自己的 API Key 聊天」，在应用内填写个人密钥。云端按用量计费，本地补丁仅在手机运行。请勿把密钥写入源码、提交记录或 Issue。

从 1.2.0 迁移时请保留旧版。新版使用独立包名 `net.sky.fish.plus` 和新签名，可与旧版并存。聊天记录、Key 与旧应用私有目录中的底模不会自动迁移。

## 测试和局限

针对性测试共 21 题。13 题由本机工具或规则处理，全部达标。模型生成 8 题，其中 1 题达标、4 题部分达标、3 题未达标。小模型对复杂因果问题仍会答偏。测试覆盖 Linux 本地推理、打包页面回放、签名与文件校验，尚未在实体安卓手机上验证。

[逐题复核](BigFishAgent/android/tests/review.json) · [实际输出](BigFishAgent/android/tests/smart-results.json) · [编译、使用与复测](BigFishAgent/README.md) · [权重说明](BigFishAgent/weights/README.md) · [第三方许可](BigFishAgent/licenses)

当前分支只保存安卓版和配套的 Python 实验代码。ChatGPT 插件服务端见 [main 分支](https://github.com/skyluo156-ship-it/bigfish-deepseek/tree/main)。
