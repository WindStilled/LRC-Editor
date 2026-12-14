# LRC Editor Android

这是 v6.0 桌面原版的 Android 原生移植工程。桌面版基于 JavaFX，无法直接运行在 Android 上，因此本工程使用 Android 原生 Java、平台控件和 MediaPlayer 重写界面与音频链路，同时沿用桌面版的 LRC 数据模型和编辑规则。

## 当前功能

- 导入 `.lrc`、`.txt`、`.srt`、`.ass`，自动转换为可编辑的普通 LRC 行；网易云窄空格多语 LRC 会拆成同时间戳多行。
- 通过系统 Storage Access Framework 导入 MP3、WAV、FLAC、AAC/M4A、OGG/Opus、WebM、MKA 音频，无需存储权限。
- 音频播放、暂停、前后 3 秒跳转、进度条拖动。
- 从波形图点击或拖动定位播放时间。
- 歌词行选择、二次点击编辑，以及独立的“编辑行”按钮。
- 输入时间戳并保存歌词文本。
- 使用当前播放时间为选中行批量打时间戳。
- 自定义歌词显示提前量（毫秒），不会修改 LRC 实际时间戳。
- 新增行、批量删除、撤销、重做。
- 选中歌词内容整体上移或下移一格；支持转移、交换、覆盖三种模式。默认转移模式仅在会覆盖内容时依次顶开相邻行并留下 0 ms 空行；目标是空行时直接移入且不新增行。
- 自定义一次插入 1 到 1000 行。
- 从系统剪贴板粘贴多行歌词，自动识别多个时间戳，并支持无时间戳继承与默认 0。
- 自动选择相同时间戳歌词。
- 自动向下扩选 0 到 10 行。
- 两种自动选择功能互斥，并显示冲突确认提示。
- 深色和浅色主题，主题设置持久化。
- 当前播放行颜色可选黑、白、红、绿、蓝。
- 三行歌词预览、当前行加粗放大。
- 专辑封面读取和唱片旋转动画。
- 音频波形分析支持单/多声道及 8/16/24/32 位、浮点 PCM；始终跟随播放位置的黄色播放组高亮，以及仅在新歌词组出现时同步一次的自动选中。
- 导入时自动识别 UTF-8、UTF-16（含/不含 BOM）、GB18030/GBK、Big5、Windows-31J/Shift_JIS、EUC-JP、Windows-949（CP949）和 EUC-KR；导出统一为 UTF-8。
- 顶部“更多 → 查看 / 编辑歌曲元数据”可查看和修改标题、艺术家、专辑、专辑艺术家、年份 / 日期、音轨号、碟号、流派、作曲和注释。支持“保存并替换”与“另存副本”，只更新音频标签，不重新编码音频；已验证 MP3、WAV、FLAC、OGG 和 M4A 的标签往返写入。
- 顶部“更多 → 编码”可手动指定编码。当前已打开歌词时立即重新读取，尚未打开文件时用于下一次导入。中英韩日混排时建议保持自动检测，手动编码只用于自动判断失败时。
- 保存回已打开的 `.lrc` 文件；未关联 LRC 时进入统一导出窗口，不再提供独立的“另存为”。
- 导出支持 LRC、网易云多语 LRC、SRT 和 ASS；文件名沿用当前文件主体名，不添加 `-export`。
- 网易云格式支持窄空格 U+2009、普通空格 U+0020 和斜杠；SRT/ASS 自动使用下一时间戳作为结束时间。
- 导出前显示只读可复制预览，可切换相同歌词内容的时间戳合并/分离。
- 主题切换和 Activity 重建时恢复当前歌词、文件 URI 和播放状态。

## 当前不包含

桌面版的滚动歌词视频生成和音频内嵌歌词读取/写入尚未移植到 Android。视频导出涉及 Android MediaCodec、MediaMuxer、音频重编码、背景视频、ASS 字幕和质感滤镜，建议作为下一阶段的独立模块实现。当前 Android 版不提供伪造的视频导出入口。

## 目录

| 路径 | 作用 |
| --- | --- |
| `app/src/main/java/com/lrceditor/mobile/MainActivity.java` | 主界面、文件操作、播放、编辑和所有交互。 |
| `app/src/main/java/com/lrceditor/mobile/model/` | LRC 模型、解析、序列化、撤销重做和打点逻辑。 |
| `app/src/main/java/com/lrceditor/mobile/audio/` | MediaPlayer 播放封装、媒体波形解码和 Jaudiotagger 元数据读写。 |
| `app/libs/jaudiotagger-3.0.1.jar` | MP3/FLAC/M4A/OGG 等音频标签读写库。 |
| `THIRD-PARTY-NOTICES.md` | Jaudiotagger 的来源、许可证和 SHA-256 校验值。 |
| `app/src/main/java/com/lrceditor/mobile/ui/` | 歌词适配器和主题调色板。 |
| `app/src/main/java/com/lrceditor/mobile/view/` | 唱片绘制和波形控件。 |
| `app/src/main/res/layout/activity_main.xml` | 单 Activity 主界面布局。 |
| `app/src/main/res/values/` | 中文字符串、颜色和明暗主题。 |
| `app/src/test/java/` | LRC 解析、编辑、撤销、分组、编码和音频格式判定测试。 |
| `app/src/androidTest/java/` | 模拟器/真机上的音频播放、波形解码、PCM 兼容性和音频标签读写测试。 |
| `gradlew.bat` | Windows 下无需安装 Gradle 的构建入口。 |

## 构建

要求：

- JDK 17。
- Android SDK Platform 35。
- Android Build Tools 35.0.0。

项目默认从 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT` 查找 SDK。也可以创建不提交到 Git 的 `local.properties`：

```properties
sdk.dir=E:\\path\\to\\android-sdk
```

Windows 构建：

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

Debug APK：

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

安装到已连接设备：

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

当前 APK 使用 Android 调试证书签名，适合本机测试和侧载。正式发布到应用商店前，应创建并妥善保管自己的发布证书，再生成 signed release APK 或 AAB。

## 与桌面版的同步

Android 版不是桌面 Java 源码的直接共享模块。修改以下规则时，应同时检查桌面原版、Win7 版和 Android 版：

- LRC 时间戳解析和序列化。
- 打点、偏移、时间分块和撤销重做。
- 自动选择同组、自动扩选及互斥规则。
- 主题与当前播放行颜色。
- 新增行、删除行后保持列表位置。
- 播放高亮、三行预览和专辑封面。

Android 特有约束：

- 文件访问使用 `content://` URI，不假设歌词或音频具有普通文件路径。
- 音频通过 Android MediaPlayer 播放，波形通过 MediaExtractor/MediaCodec 流式生成，播放不等待波形完成。
- 元数据编辑先把 SAF 音频复制到缓存，修改标签后写回原文件或另存副本；标签修改不重新编码音频。
- 大 FLAC 的波形分析会显示百分比进度；播放不依赖波形分析完成。
- 支持范围取决于 Android 系统解码器；当前明确支持 MP3、WAV、FLAC、AAC/M4A、OGG/Opus、WebM、MKA。桌面版的 WMA、APE 依赖 FFmpeg，APK 未携带对应原生库，因此不在手机版支持清单中。
- `targetSdk 35` 强制 edge-to-edge，所以主界面必须应用系统栏 Insets。
- 活动主题切换会触发 Activity 重建，歌词和 URI 状态必须通过 `onSaveInstanceState` 保存。
