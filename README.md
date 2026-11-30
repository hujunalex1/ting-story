# ☁️ 小云朵故事机 (StoryBoxLauncher)

> **让闲置旧安卓手机，一秒变身「高颜值、无广告、支持本地与主流网盘」的专属儿童故事机桌面。**

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-1.9-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Media3](https://img.shields.io/badge/Media3-ExoPlayer%201.2-FF8A4C)](https://developer.android.com/media/media3)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

---

## ✨ 为什么做这个项目？

很多家庭抽屉里都有闲置的旧安卓手机（如华为 P9 等老机型），同时家长网盘里存着大量优质的儿童绘本、故事与早教音频。但直接把手机给孩子用容易误点其他应用和广告，而市面上现成的 Kiosk 锁机 + 通用播放器组合往往界面简陋、操作繁琐，甚至开启强锁屏后无法正常按电源键熄屏。

**小云朵故事机（StoryBoxLauncher）** 采用 **「桌面即故事机」** 的一体化设计：开机即进入柔和护眼的暖色绘本风故事分类首页，支持正常按电源键锁屏、熄屏后台连续播放、内置儿童使用时长与听力音量保护，同时支持加载本地 MP3 与夸克网盘、百度网盘、WebDAV（AList / OpenList / NAS / 坚果云）资源，边听边自动缓存到本地。

---

## 📱 真机实拍预览

| 儿童故事机首页 | 故事剧集列表 | 绘本风沉浸播放器 |
| :---: | :---: | :---: |
| ![儿童首页](docs/screenshots/01_home.png) | ![剧集列表](docs/screenshots/02_album.png) | ![播放器](docs/screenshots/03_player.png) |

| 家长控制中心 | 网盘故事源管理 |
| :---: | :---: |
| ![家长控制中心](docs/screenshots/04_parent_control.png) | ![网盘管理](docs/screenshots/05_cloud_sources.png) |

---

## 🌟 核心功能亮点

### 1. 暖色绘本风儿童桌面（Home Launcher）
- **零干扰设计**：奶油暖白护眼底色 + 马卡龙彩色大卡片，大圆角、清晰图标与大号汉字，小朋友一眼看懂。
- **自动扫描本地故事**：自动读取手机 `/sdcard/Music/Stories/` 下各子文件夹，自然数字排序（001 → 146），自动清洗文件名重复编号，新增文件夹即自动生成新卡片。
- **继续收听横幅**：首页顶部自动展示上次收听的故事与进度，点一下无缝续播。
- **防误退出**：作为默认桌面（Launcher）运行，首页拦截返回键；支持**正常按电源键息屏锁屏**。

### 2. Media3 (ExoPlayer) 专业音频与边播边缓存引擎
- **熄屏后台自动连播**：基于前台服务 + MediaSession + WakeLock，锁屏熄屏后稳定自动连播下一集，锁屏界面可直接控制上一集/暂停/下一集。
- **断点进度记忆**：每 3 秒自动保存播放进度并统计已听集数。
- **睡眠定时关闭**：支持「不定时 / 播完本集 / 15 / 30 / 45 / 60 分钟」，实时显示倒计时。
- **512MB 本地磁盘缓存（`SimpleCache`）**：云端网盘故事边听边自动缓存，已听过的故事即使之后断网也能离线播放。
- **支持倍速与循环**：0.8x / 1.0x / 1.2x / 1.5x 倍速调节，支持自动连播与单集循环。

### 3. 内置家长控制中心（长按小锁 + PIN 进入）
- **防误触入口**：首页右上角小锁图标需**长按**并输入家长 PIN 码（初始默认 `1234`，可在后台随时修改）。
- **每日使用时长控制**：支持自定义每日上限（30 / 60 / 90 / 120 分钟），支持一键临时加时（+15 / +30 分钟）与今日清零；到时自动停播并弹出「小耳朵要休息啦 🌙」全屏温柔休息页。
- **夜间禁听时段**：自定义起止时间（如 `21:30 - 07:00`），夜间自动禁止播放。
- **儿童听力音量上限保护**：实时监控并限制最大媒体音量（30%–100%），防止孩子误调最大音量损伤听力。
- **安全退路**：支持一键打开系统设置或切回手机原生桌面，绝不锁死设备。

### 4. 主流网盘与私有云挂载
- **夸克网盘**：内置网页登录自动提取 Cookie（也支持手动粘贴 Cookie），浏览网盘目录一键挂载到儿童桌面。
- **百度网盘**：支持内置登录 Cookie 直连与官方开放平台 `AccessToken` 双模式。
- **标准 WebDAV**：直连坚果云、群晖/威联通/飞牛/极空间 NAS，或配合 **AList / OpenList** 挂载阿里云盘、115、天翼云盘、OneDrive 等 30+ 网盘。
- **阿里云盘（API）**：已预留官方开放平台凭据配置入口。

---

## 🚀 快速开始

### 1. 环境要求
- Android 8.0+ (API 26 及以上) 手机或平板
- 编译环境：JDK 17 / 21、Android SDK (Compile SDK 34)

### 2. 编译 APK
```bash
git clone <your-repo-url>
cd StoryBoxLauncher

# 配置你的 Android SDK 路径（或设置环境变量 ANDROID_HOME）
echo "sdk.dir=/path/to/your/android-sdk" > local.properties

# 一键编译 Debug APK
./gradlew assembleDebug
```
生成的安装包位于：`app/build/outputs/apk/debug/app-debug.apk`

### 3. 安装并设为儿童桌面
通过 USB 连接手机（开启 USB 调试）：
```bash
# 安装并授予存储权限
adb install -r -g app/build/outputs/apk/debug/app-debug.apk

# 设为默认主屏幕桌面
adb shell cmd package set-home-activity com.storybox.launcher/.MainActivity

# （推荐）加入电池优化白名单，防止系统后台杀掉音频服务
adb shell dumpsys deviceidle whitelist +com.storybox.launcher
```

### 4. 导入本地故事
在手机内部存储中按如下目录结构存放 MP3 / M4A / FLAC / WAV 音频即可：
```text
/sdcard/Music/Stories/
├── 西游记/
│   ├── 001 大闹天宫1.mp3
│   └── 002 大闹天宫2.mp3
├── 睡前故事/
├── 童话故事/
└── 儿歌/
```

### 5. 挂载网盘故事
1. 在首页右上角 **长按小锁 🔒**，输入默认密码 **`1234`** 进入家长控制中心（建议首次进入后修改 PIN）。
2. 点击 **「管理网盘与挂载云端故事」**。
3. 选择 **夸克网盘 / 百度网盘 / WebDAV** 登录或填入地址。
4. 进入网盘目录，点进具体故事文件夹，点击顶部 **「✓ 将当前文件夹挂载为儿童故事卡片」** 即可。

### 6. 恢复普通手机
- **手机端操作**：长按右上角小锁 → 输入家长 PIN → 滑到底部点击 **「退出儿童桌面（打开原生桌面）」**，在系统默认应用中切回原厂桌面即可。
- **ADB 一键恢复**（以华为手机为例）：
  ```bash
  adb shell cmd package set-home-activity com.huawei.android.launcher/.unihome.UniHomeLauncher
  ```

---

## 🗺️ Roadmap

- [ ] 阿里云盘官方开放平台 OAuth2 扫码直连
- [ ] 云端整套专辑「一键离线预缓存」与缓存空间管理
- [ ] 夜间护眼暗色主题（跟随日落/手动一键切换）
- [ ] 自定义专辑封面图支持（读取文件夹内 `cover.jpg` / 内嵌 ID3 封面）

---

## ⚖️ 免责声明

本项目是一个**纯本地及个人私有云/网盘音频播放器工具**，不内置、不提供、不分发任何音频或第三方版权资源。用户导入的本地文件及挂载的个人网盘内容均由用户自行管理并承担相应合规责任。

---

## 📄 开源协议

本项目基于 [MIT License](LICENSE) 开源。
