# 面包狗表情包

[![Android](https://github.com/7980963/Bread-Dog/actions/workflows/android.yml/badge.svg)](https://github.com/7980963/Bread-Dog/actions/workflows/android.yml)

一款基于[酷安表情包](https://github.com/gddhy/coolapk-emotion)改造的离线 Android 表情包应用，支持 Android 8.0 及以上。可作为制作其他表情包应用的模板，项目按 [GPL-3.0](LICENSE) 开源。

「贴纸簿」默认每行四张，显示名称和静态首帧。横滑顶部封面切换表情包，点右侧方格查看全部。点 GIF 切换列表动图，点骰子随机预览。设置中可选择每行 3、4、5 张、隐藏名称或切换浅色、深色、跟随系统。选择会保留。

点按图片打开预览，左右滑动、点箭头或缩略图切换，向下拖动顶部把手关闭。保存和分享使用当前图片的原文件。若指定分享应用不可用，会打开系统分享面板。

长按表情或轻点预览中的爱心即可收藏或取消收藏。「最近」按打开时间倒序保留 32 张不同的表情。两页都支持跨包预览，切换时显示原包名称。返回「表情」继续浏览上次打开的包。

收藏和最近记录保存在本地，按 ZIP 文件名和包内相对路径识别。清理缓存后，打开列表时会从内置包中按需恢复图片。未安装的包或已改名的图片会跳过。清除应用数据会清除这些记录。

## 快速构建

准备 JDK 21、Android SDK Platform 37.0 和 Build-Tools 36.0.0。项目使用 Android Gradle 插件 9.5.3 和 Gradle Wrapper 9.9.4，Java 源码和目标版本为 17。使用 Android Studio 打开项目或在 PowerShell 运行以下命令。

```powershell
git clone https://github.com/7980963/Bread-Dog
cd Bread-Dog
.\gradlew.bat :app:assembleDebug
```

生成的 APK 在 `app/build/outputs/apk/debug/`。仓库只带一个由应用图标制作的示例 `00_Sample.zip`。完整素材和缩略图由制作者在本地提供。

## 制作自己的包

1. 将 ZIP 放入 `app/src/main/assets/`。用两位序号、下划线和名称命名，例如 `01_小二柴.zip`。名称可以含下划线，包内可以包含子目录，推荐使用 UTF-8 文件名。
2. ZIP 请选择存储（Store）或 Deflate 压缩方式，不使用加密或符号链接。支持 PNG、JPEG、GIF、WebP 和 BMP，按文件名自动生成标签。单个包解压后的总大小上限为 384 MiB，最多 10,000 个条目。不要放入空的图片文件。
3. 可在 `app/src/main/res/mipmap/` 放入配套缩略图，例如 `image01.gif` 或 `image01.png`。同一序号使用一张缩略图，缺图时显示应用图标。
4. 构建后从顶部封面栏选择表情包。默认包含全部正式包。有其他有效包时自动排除示例包。没有包时会显示空状态。

只打包部分素材时，在构建命令中传入以逗号分隔的两位序号。下例要求本地已有 01 和 02 两个包。不存在的序号会使构建失败，源文件不会改变。

```powershell
.\gradlew.bat :app:assembleDebug "-PbreadDogPacks=01,02"
```

已解压的图片按包缓存，默认预算为 512 MiB。清理优先淘汰最久未使用的包。浏览、导出或最近一小时分享的图片受保护，实际占用可能暂时超过预算。系统清理部分文件后，重新打开该包会校验并重建缓存。

## 验证和发布

推送到 main 或向 main 提交拉取请求时，GitHub Actions 会用仓库里的示例包运行单测、Lint，编译 Debug、测试 APK 和未签名 Release。也可以在本地执行对应检查。

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug :app:assembleRelease
.\gradlew.bat :app:testDebugUnitTest -PverifyPacks
```

第二条命令遍历 `app/src/main/assets` 下的所有命名合规的 ZIP，包括本地未提交的素材。测试逐包解压、生成索引、重读缓存并逐字节核对输出。每个包检查完后清理临时副本。普通单测不解压这些本地素材。

连接测试设备或启动模拟器后，运行 `.\gradlew.bat :app:connectedDebugAndroidTest`。设备测试覆盖页面重建、导出队列、失败时保留旧列表、网格刷新、动图设置、窄屏弹窗和分享回退。

Release 默认启用 R8 代码压缩和资源精简。发布时请保留该次构建生成的 `app/build/outputs/mapping/release/mapping.txt`，用于还原崩溃堆栈。按序号加载的 `mipmap/image*` 缩略图由资源保留规则保护。

发布前请在设备上验证大包切换、低存储、旋转屏幕、取消保存、后台恢复和导出文件内容，并分别测试微信、QQ、TIM 的预览和接收。旧版本曾观察到微信预览空白，仍需在目标客户端复测。

版本名采用 `VX.X.X`，同步递增 `versionCode`。Git 提交第一行仅写版本号，空一行后写改动说明。正式 APK 请通过 Android Studio 使用与已发布版本兼容的发布签名生成，并验证覆盖安装。
