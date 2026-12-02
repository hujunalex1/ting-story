<div align="center">
  <img src="docs/assets/logo.png" alt="TingStory Logo" width="128" />
  <h1>TingStory · 听听故事</h1>
  <p><strong>把抽屉里的闲置安卓旧手机，变成一台纸本温感、无广告、支持本地与主流网盘的专属儿童故事机。</strong></p>

  <p>
    <strong>简体中文</strong> · <a href="README.en.md">English</a>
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

很多家庭的抽屉里都有一台退役的旧安卓手机——屏幕完好、续航尚可、扬声器清晰，只是跑不动如今臃肿的日常应用。

**TingStory（听听故事）** 把「儿童专属桌面」与「故事音频播放器」合二为一：旧手机开机即进入护眼暖棉纸书架，没有广告弹窗、没有无关 App，同时完整保留电源键正常息屏与锁屏控制体验。孩子可以自由挑选本地或家庭网盘里的有声故事，家长也能通过长按家长锁，放心管控每日收听时长、夜间休息时段与儿童听力音量上限。

> TingStory 基于开源项目 [CloudEar](https://github.com/tab16360/CloudEar)（MIT）演进而来，全面重构了纸本绘本视觉体系、布面精装封面生成规则与物理弹簧动效，并补充了「宝贝最爱」收藏、二级合集书架、深色模式、横屏播放器与缓存清理等完整能力。

---

## 📱 界面预览

### 核心听书与双收藏体验（小米真机实拍）

| 绘本故事书架首页 | 宝贝最爱（整书 + 单集） | 专辑剧集与整书收藏 | 全屏绘本播放器 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_home.png" width="205" alt="绘本故事书架首页" /> | <img src="docs/screenshots/08_favorites.png" width="205" alt="宝贝最爱双收藏" /> | <img src="docs/screenshots/03_album.png" width="205" alt="专辑剧集列表" /> | <img src="docs/screenshots/04_player.png" width="205" alt="全屏绘本播放器" /> |

### 合集防重、自定义换封与绘本冷启动页

| 二级合集防重书架 | 手动换封（15 图 + 相册） | 绘本冷启动品牌页 | 家长控制中心 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/02_collection.png" width="205" alt="二级合集防重书架" /> | <img src="docs/screenshots/09_cover_picker.png" width="205" alt="手动换封抽屉" /> | <img src="docs/screenshots/10_splash.png" width="205" alt="绘本冷启动页" /> | <img src="docs/screenshots/05_parent_control.png" width="205" alt="家长控制中心" /> |

### 网盘故事源与晚安守护

| 网盘故事源管理 | 晚安 / 到时休息页 |
| :---: | :---: |
| <img src="docs/screenshots/06_cloud_sources.png" width="205" alt="网盘故事源管理" /> | <img src="docs/screenshots/07_rest_mode.png" width="205" alt="晚安休息页" /> |

---

## 🌟 核心特性

### 1. 艾瑞·卡尔手绘色纸拼贴封面 × 防重算法 × 手动换封
- **低刺激护眼配色**：以 85% 暖棉纸底色（`#F6F3EC`）为主，搭配 10% 暮夜靛蓝（`#233656`）和 5% 暖月琥珀金（`#E6AD42`），内置完整夜间深色主题（`values-night`）与横屏播放器布局。
- **16 套艾瑞·卡尔手绘色纸拼贴风封面**：参考经典童书手绘色纸拼贴工艺，内置 15 套昼夜冷暖交错的无文字拼贴插画（蓝鲸朝阳、月夜小狐狸、金色狮子、拼贴热气球、月夜猫头鹰、彩翼蝴蝶、红帆小船、星空长颈鹿、星际火箭、彩伞小象、报晓彩羽公鸡、屋顶橘猫、彩色小火车、红围巾企鹅、彩虹城堡）+ 1 套「宝贝最爱」兔熊爱心专属封面。
- **列表级同屏 / 邻近防碰撞分配**：扫描首页书架与各二级合集时自动执行 8 本滑窗防碰撞分配（并自动避开合集顶栏固定封面），彻底消除 53 本大合集相邻撞图；同时通过 `albumPath` 全站同步，首页、合集、专辑、续播条、迷你与全屏播放器始终显示同一张封面。
- **手动更换封面（内置 15 图 + 手机相册裁切）**：长按书架/合集卡片或轻点专辑/合集顶栏大封面，即可呼出暖棉纸「更换故事封面」抽屉——支持 15 套内置拼贴图秒换、从手机相册选真书封自动居中裁切为 `640×640` WebP 存入私有目录（夸克等网盘书也能用真书封），以及一键恢复自动分配；本地目录自带 `cover.jpg/png/webp` 同样自动支持。

### 2. 轻仪式感启动页、定制暖纸弹窗与弹簧微动效（`MotionKit`）
- **零闪屏绘本启动页**：接入 AndroidX `core-splashscreen`，浅/深色冷启动零白屏无缝衔接专属「月下戴耳机晚安小狐狸」拼贴品牌页（约 `0.72s` 柔和淡出），热启动与按 Home 键回桌面完全跳过零等待。
- **全站定制暖纸交互反馈**：告别系统级 Snackbar 与生硬弹窗，全站统一为暮夜靛蓝圆角浮条提示（`StoryNotice`）、内置 0–9 触感数字键盘的暖纸家长 PIN 解锁/改密抽屉与暖纸睡眠定时抽屉（`StoryDialogs`）。
- **解析式阻尼弹簧引擎**：内置 `snap` / `glide` / `flow` / `pop` 四档弹簧曲线，全部走 GPU 合成属性并遵循系统「减少动画」设置；底栏胶囊独立居中展开不拉扯图标，红心收藏与播控均带细腻触感回弹。

### 3. 低龄友好的底部双 Tab、双维度收藏与独立桌面入口
- **全宽底部导航栏（故事架 ｜ 宝贝最爱）**：左右 50% 超大触控热区，支持**整本故事书 / 合集收藏**与**单集收藏**双维度管理；「宝贝最爱」页上部展示喜欢的故事书卡片、下部展示兔熊精选单集与一键「全部播放」，取消收藏带 Undo 撤销。
- **二级合集书架**：支持「大合集 → 子专辑 → 剧集」两层结构，合集页自动记忆上次收听的子专辑，一键接着听。
- **后台正常可见 + 可选儿童桌面**：将标准应用入口（`StoriesActivity`）与儿童桌面入口（`HomeLauncherActivity`）解耦——平时点图标打开正常显示在多任务后台卡片（可自由切换、加锁、划掉杀进程）；若家长在系统设置里设为默认桌面，也能一键变成纯粹儿童故事机，且绝不拦截电源键正常息屏。

### 4. Media3 (ExoPlayer) 息屏连播与离线缓存
- **后台稳播**：基于前台服务 + `MediaSession` + `WakeLock`，息屏后稳定自动连播下一集，锁屏界面可直接切集与暂停。
- **完整听书工具栏**：每 3 秒自动持久化播放断点，支持 `0.8x / 1.0x / 1.2x / 1.5x` 倍速、自动连播 / 单集循环、睡眠定时（播完本集 / 15 / 30 / 45 / 60 分钟）与剧集目录抽屉。
- **512MB 边播边缓存（`SimpleCache`）**：云端网盘故事听过即可离线复播，家长后台可实时查看缓存占用并一键清理。

### 5. 家长控制中心
- **防误触长按入口**：点击首页右上角小锁会弹出贴合锁图标的温柔提示气泡，仅**长按**并输入家长 PIN 码（初始默认 `1234`，可在后台修改）方可进入。
- **每日收听时长**：12 格暖金进度条直观展示已听进度，支持设定 30 / 60 / 90 / 120 分钟每日上限、临时加时（+15 / +30 分钟，支持撤销）与今日清零；到时自动暂停并进入柔和晚安休息页。
- **夜间禁听时段 & 听力保护**：自定义夜间休息起止时间；实时限制最大媒体音量（30%–100%）保护孩子听力。
- **随时切回原厂手机**：家长后台提供「打开系统设置」与「退出儿童桌面」入口，不锁死设备。

### 6. 本地存储与主流网盘挂载
- **本地扫描**：自动读取 `/sdcard/Music/Stories/` 下的一级与二级目录（支持 MP3 / M4A / FLAC / WAV 等格式），自然数字排序并自动清洗冗余编号。
- **夸克网盘**：内置桌面版 WebView 登录自动提取 Cookie（同时支持手动粘贴 Cookie），浏览并一键挂载任意文件夹。
- **百度网盘**：支持内置网页登录 Cookie 直连与官方开放平台 `AccessToken` 双模式。
- **标准 WebDAV**：支持群晖 / 飞牛 / 极空间 NAS、坚果云，以及通过 **AList / OpenList** 聚合挂载 30+ 网盘。
- **阿里云盘（API）**：预留官方开放平台凭据配置入口。

---

## 🚀 快速开始

### 1. 环境要求
- **旧手机 / 平板**：Android 8.0 及以上（API 26+）
- **本地编译**：JDK 17、Android SDK（Compile SDK 34）

### 2. 编译 Debug APK
```bash
git clone https://github.com/hujunalex1/ting-story.git
cd ting-story

# 配置本机 Android SDK 路径（或提前设置 ANDROID_HOME 环境变量）
echo "sdk.dir=/path/to/your/android-sdk" > local.properties

# 编译安装包
./gradlew assembleDebug
```
编译产物路径：`app/build/outputs/apk/debug/app-debug.apk`

### 3. 将旧手机改造成儿童故事机
使用数据线连接旧手机（开启「开发者选项」与「USB 调试」）：
```bash
# 1. 安装并自动授予读写存储权限
adb install -r -g app/build/outputs/apk/debug/app-debug.apk

# 2. 设为默认主屏幕桌面（开机即进入「听听故事」）
adb shell cmd package set-home-activity com.storybox.launcher/.HomeLauncherActivity

# 3. （推荐）加入电池优化白名单，避免息屏连播被系统回收
adb shell dumpsys deviceidle whitelist +com.storybox.launcher
```

### 4. 导入本地故事
将音频按文件夹放进手机 `/sdcard/Music/Stories/` 即可，支持**一级专辑**、**二级合集**以及可选的自定义封面图：
```text
/sdcard/Music/Stories/
├── 西游记/                          # 一级专辑
│   ├── cover.jpg                    # 可选：自定义封面图（jpg/png/webp）
│   ├── 001 大闹天宫1.mp3
│   └── 002 大闹天宫2.mp3
└── 经典绘本合集/                     # 二级合集（首页带叠页书边标识）
    ├── 安徒生童话/
    │   ├── 01 丑小鸭.mp3
    │   └── 02 卖火柴的小女孩.mp3
    └── 格林童话/
        └── 01 小红帽.mp3
```

### 5. 挂载网盘故事
1. 在首页右上角 **长按锁图标**，输入默认家长密码 **`1234`**（建议首次进入后及时修改）。
2. 进入 **「网盘与云端故事源」**，添加夸克网盘 / 百度网盘 / WebDAV 账号。
3. 进入目标故事目录，点击底部 **「挂载当前文件夹到儿童桌面」** 即可出现在首页书架。

### 6. 恢复普通手机
- **手机端**：长按首页锁图标 → 输入 PIN → 点击底部 **「退出儿童桌面」**，在系统默认桌面设置中切回原厂桌面。
- **ADB 命令行**（示例，不同品牌原厂桌面包名不同）：
  ```bash
  adb shell cmd package set-home-activity com.miui.home/.launcher.Launcher
  ```

---

## 🗂️ 目录结构

```text
app/src/main/java/com/storybox/launcher/
├── MainActivity.kt              # 儿童故事书架首页、休息页遮罩与长按锁入口
├── CollectionActivity.kt        # 二级合集书架与子专辑续播
├── AlbumActivity.kt             # 专辑剧集列表与底部迷你播放器
├── PlayerActivity.kt            # 全屏绘本播放器（竖屏/横屏、目录抽屉、收藏/定时）
├── ParentControlActivity.kt     # 家长控制中心（时长、宵禁、音量保护、缓存清理）
├── StoryBoxApp.kt               # 全局 Application 与 Media3 SimpleCache 管理
├── cloud/                       # 夸克 / 百度 / WebDAV / 阿里云盘适配与目录浏览器
├── data/                        # 本地扫描、云盘数据合并、收藏与进度持久化
├── model/                       # 专辑、剧集与网盘挂载数据模型
├── service/                     # 前台播放服务（ExoPlayer + MediaSession + WakeLock）
└── ui/                          # ClothBookStyle / ClothBookBinder、MotionKit 物理弹簧引擎
```

---

## 🛠️ 技术栈

- **语言与界面**：Kotlin 1.9、AndroidX ViewBinding、Material Components 3、ConstraintLayout、RecyclerView
- **音频与离线缓存**：AndroidX Media3 (`media3-exoplayer` / `media3-datasource-okhttp` 1.2.1)、`SimpleCache`（512MB）
- **网络与异步**：OkHttp 4.12、Gson、Kotlin Coroutines

---

## 🗺️ 后续计划（Roadmap）

- [ ] 阿里云盘官方开放平台 OAuth2 扫码直连
- [ ] 云端整套专辑「一键离线预缓存」进度管理
- [ ] 读取音频内嵌 ID3 专辑封面与多孩子档案切换
- [x] GitHub Actions 自动打包正式签名 Release APK

---

## ⚖️ 免责声明

**TingStory（听听故事）** 是一款纯本地及个人私有云 / 网盘音频播放工具，**不内置、不提供、不分发任何音频或第三方版权资源**。所有故事音频均由用户自行准备或来自个人网盘，请遵守当地法律法规与版权规定。

---

## 🙏 致谢与开源协议

- 感谢开源项目 [CloudEar](https://github.com/tab16360/CloudEar) 奠定了扎实的儿童故事机桌面与网盘挂载基础架构。
- 本项目遵循 [MIT License](LICENSE) 开源，欢迎 Fork、提 Issue 或提交 PR。
