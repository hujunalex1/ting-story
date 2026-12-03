<div align="center">
  <img src="docs/assets/logo.png" alt="TingStory Logo" width="116" />
  <h1>TingStory · 听听故事</h1>
  <p><strong>把抽屉里的闲置安卓旧手机，变成一台无广告、支持本地与主流网盘的专属儿童故事机。</strong></p>

  <p>
    <strong>简体中文</strong> · <a href="README.en.md">English</a> · <a href="CHANGELOG.md">更新日志</a>
  </p>

  <p>
    <a href="https://github.com/hujunalex1/ting-story/releases/latest"><img src="https://img.shields.io/badge/Download-APK%20Release-E6AD42?logo=android&logoColor=white&labelColor=233656" alt="Download APK" /></a>
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-233656?logo=android&logoColor=white" alt="Android 8.0+" /></a>
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-1.9-4A73A8?logo=kotlin&logoColor=white" alt="Kotlin 1.9" /></a>
    <a href="https://developer.android.com/media/media3"><img src="https://img.shields.io/badge/Media3-ExoPlayer%201.2-E6AD42?labelColor=233656" alt="Media3 ExoPlayer" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-7A6A53.svg" alt="MIT License" /></a>
  </p>
</div>

---

## 📖 项目简介

很多家庭的抽屉里都有一台退役的旧安卓手机——屏幕完好、扬声器清晰、续航尚可，只是跑不动如今臃肿的日常应用。

**TingStory（听听故事）** 把「儿童专属桌面」与「故事音频播放器」合二为一：没有广告弹窗、没有无关 App，同时完整保留电源键息屏与锁屏控播体验。孩子可以自由点听本地或家庭网盘里的有声故事，家长也能通过家长中心掌控每日收听时长、作息时段与听力安全音量。

> 基于开源项目 [CloudEar](https://github.com/tab16360/CloudEar)（MIT）演进而来，支持浅色 / 深色双主题与横竖屏自适应播放。

---

## 📱 界面预览

| 故事书架首页 | 宝贝最爱 | 专辑剧集列表 | 全屏播放器 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_home.png" width="200" alt="故事书架首页" /> | <img src="docs/screenshots/08_favorites.png" width="200" alt="宝贝最爱" /> | <img src="docs/screenshots/03_album.png" width="200" alt="专辑剧集列表" /> | <img src="docs/screenshots/04_player.png" width="200" alt="全屏播放器" /> |

| 二级合集书架 | 自定义封面 | 家长控制中心 | 网盘故事源管理 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/02_collection.png" width="200" alt="二级合集书架" /> | <img src="docs/screenshots/09_cover_picker.png" width="200" alt="自定义封面" /> | <img src="docs/screenshots/05_parent_control.png" width="200" alt="家长控制中心" /> | <img src="docs/screenshots/06_cloud_sources.png" width="200" alt="网盘故事源管理" /> |

<details>
<summary>查看更多截图（启动页 / 晚安休息页）</summary>
<br />

| 启动页 | 晚安 / 到时休息页 |
| :---: | :---: |
| <img src="docs/screenshots/10_splash.png" width="200" alt="启动页" /> | <img src="docs/screenshots/07_rest_mode.png" width="200" alt="晚安休息页" /> |

</details>

---

## ✨ 核心功能

### 🎧 息屏连播与大专辑听书体验
- **后台稳播与锁屏封面**：基于 Media3 ExoPlayer + 前台服务 + `MediaSession`，息屏稳定自动连播；锁屏媒体卡片与下拉通知栏同步显示专辑封面并支持切集控播。
- **完整听书控制**：自动记忆播放断点，支持 `0.8x / 1.0x / 1.2x / 1.5x` 倍速、顺序连播 / 单集循环、睡眠定时（播完本集 / 15 / 30 / 45 / 60 分钟）与剧集抽屉。
- **百集大专辑快捷导航**：支持一键定位当前/上次收听集、按集号或关键词快速搜集，以及正序 / 倒序切换。
- **2GB 离线缓存与一键整本下载**：内置 2GB `SimpleCache` 边播边缓存，支持云端专辑一键离线接下来 20 集或整本（后台顺序下载带进度、按专辑清理、飞行模式 0ms 秒播），播放中同时静默预加载下一集实现无缝连播。

### 🛡️ 家长控制与近 7 天收听小报
- **防误触家长锁**：长按首页右上角锁图标并输入家长 PIN 码（初始 `1234`，可修改）方可进入。
- **近 7 天收听小报**：纯本地记录 7 天累计时长、日均收听、听完集数、常听时段与最爱 Top 3 专辑，配合原生 7 天柱状图与每日上限参考线，清晰掌握孩子作息与兴趣。
- **时长、宵禁与护耳**：支持设定 30 / 60 / 90 / 120 分钟每日上限、临时加时（+15 / +30 分钟）与今日清零；自定义夜间禁听时段；限制最大媒体音量（30%–100%）保护听力。
- **随时切回原厂桌面**：提供「打开系统设置」与「退出儿童桌面」入口，不锁死设备。

### ☁️ 本地存储与主流网盘挂载

| 故事来源 | 接入方式 | 说明 |
| :--- | :--- | :--- |
| **本地存储** | 自动扫描 `/sdcard/Music/Stories/` | 支持一级专辑、二级合集、自定义 `cover.jpg/png/webp` 及 MP3 / M4A / FLAC / WAV |
| **夸克网盘** | 内置网页登录 / 手动 Cookie | 支持原位无损重登、自动刷新保活 `__puus` Cookie 与一键挂载文件夹 |
| **百度网盘** | 内置网页登录 / `AccessToken` | 支持 Cookie 与开放平台双模式，支持原位无损重登 |
| **WebDAV** | 服务器地址 + 账号密码 | 兼容群晖 / 飞牛 / 极空间 NAS、坚果云及 **AList / OpenList** 聚合网盘 |
| **阿里云盘** | 开放平台凭据（预留） | 已预留配置入口，当前建议通过 WebDAV / OpenList 挂载 |

---

## 🚀 快速上手

### 1. 安装应用
- **直接下载（推荐）**：前往 [Releases 页面](https://github.com/hujunalex1/ting-story/releases/latest) 下载最新正式签名 APK，在 Android 8.0+ 手机或平板上安装即可。
- **将旧手机设为专属故事机（可选）**：通过数据线连接电脑（开启 USB 调试）执行：
  ```bash
  # 安装并授予存储权限
  adb install -r -g TingStory-v*.apk

  # 设为默认主屏幕桌面（开机即进入「听听故事」）
  adb shell cmd package set-home-activity com.storybox.launcher/.HomeLauncherActivity

  # （推荐）加入电池优化白名单，避免息屏连播被系统回收
  adb shell dumpsys deviceidle whitelist +com.storybox.launcher
  ```

### 2. 添加故事内容
- **方式 A · 导入本地音频**：将音频按文件夹拷贝到手机 `/sdcard/Music/Stories/`：
  ```text
  /sdcard/Music/Stories/
  ├── 西游记/                      # 一级专辑
  │   ├── cover.jpg                # 可选：自定义封面图
  │   ├── 001 大闹天宫1.mp3
  │   └── 002 大闹天宫2.mp3
  └── 经典绘本合集/                 # 二级合集
      ├── 安徒生童话/
      │   └── 01 丑小鸭.mp3
      └── 格林童话/
          └── 01 小红帽.mp3
  ```
- **方式 B · 挂载个人网盘**：长按首页右上角锁图标 → 输入默认密码 `1234` → 进入「网盘与云端故事源」登录并挂载目标文件夹。

### 3. 恢复普通手机桌面
长按首页锁图标 → 输入家长密码 → 点击底部 **「退出儿童桌面」**，在系统默认桌面设置中切回原厂桌面；或执行 ADB 命令（以小米为例）：
```bash
adb shell cmd package set-home-activity com.miui.home/.launcher.Launcher
```

---

## 🛠️ 开发与构建

- **环境要求**：JDK 17、Android SDK（Compile SDK 34，Min SDK 26）
- **核心技术栈**：Kotlin 1.9、AndroidX ViewBinding、Material 3、Media3 ExoPlayer 1.2.1 (`SimpleCache`)、OkHttp 4.12、Gson、Kotlin Coroutines

```bash
git clone https://github.com/hujunalex1/ting-story.git
cd ting-story
echo "sdk.dir=/path/to/your/android-sdk" > local.properties
./gradlew assembleDebug
```

<details>
<summary>查看源码目录结构</summary>

```text
app/src/main/java/com/storybox/launcher/
├── MainActivity.kt              # 故事书架首页、休息页遮罩与长按锁入口
├── StoriesActivity.kt           # 标准应用入口（正常显示于系统多任务后台）
├── HomeLauncherActivity.kt      # 可选儿童专属桌面入口
├── CollectionActivity.kt        # 二级合集书架与子专辑续播
├── AlbumActivity.kt             # 专辑剧集目录（定位 / 搜集 / 排序）与迷你播放器
├── PlayerActivity.kt            # 全屏播放器（竖屏/横屏、目录抽屉、收藏/定时）
├── ParentControlActivity.kt     # 家长控制中心与近 7 天收听小报
├── StoryBoxApp.kt               # 全局单例与 Media3 SimpleCache 缓存管理
├── cloud/                       # 夸克 / 百度 / WebDAV / 阿里云盘适配与目录浏览器
├── data/                        # 本地扫描、云盘合并、收听统计、自定义封面与进度存储
├── model/                       # 专辑、剧集与网盘挂载数据模型
├── service/                     # 前台播放服务（ExoPlayer + MediaSession + 预加载）
└── ui/                          # 绘本封面引擎、自定义弹窗、7 天柱状图与物理动效
```

</details>

---

## ⚖️ 免责声明与开源协议

- **免责声明**：**TingStory（听听故事）** 是一款纯本地及个人私有云 / 网盘音频播放工具，**不内置、不提供、不分发任何音频或第三方版权资源**。所有音频均由用户自行准备或来自个人网盘，请遵守当地法律法规与版权规定。
- **致谢与协议**：感谢开源项目 [CloudEar](https://github.com/tab16360/CloudEar) 奠定的基础架构；本项目遵循 [MIT License](LICENSE) 开源，欢迎提 Issue 或 PR。
