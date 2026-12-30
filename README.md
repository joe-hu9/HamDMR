# HamDMR

**把 DMR 装进口袋。**

HamDMR 是一款面向业余无线电爱好者的 Android 数字通联终端，支持通过 **ODTP / Rewind** 连接 BrandMeister Master，也可通过 **Homebrew / MMDVM DMRD** 接入自定义服务器。应用集成了 AMBE+2 语音收发、通话组管理、通联记录、GPS / APRS 定位地图及 BrandMeister 实时动态等功能。

> 当前文档对应 **HamDMR v1.2.0（versionCode 233）**。  
> 作者：**BH6BGF（微信同号）** · 项目地址：[github.com/joe-hu9/HamDMR](https://github.com/joe-hu9/HamDMR)

## 下载与运行环境

- **系统要求**：Android 6.0（API 23）及以上。
- **处理器架构**：`arm64-v8a`、`armeabi-v7a`、`x86_64`。
- **网络要求**：需要访问所选 DMR 服务器；资料更新、地图、天气和 APRS-IS 等功能还需要访问相应网络服务。
- **安装包**：请前往 [GitHub Releases](https://github.com/joe-hu9/HamDMR/releases/) 查看发布版本，或从可信渠道获取 APK。

首次安装 APK 时，Android 可能要求允许当前浏览器或文件管理器“安装未知应用”。安装后请按系统提示授予麦克风权限；使用 GPS 定位时还需授予位置信息权限。

## 主要功能

### DMR 语音通联

- 支持 **ODTP / Rewind** 与自定义 **Homebrew** 两种连接方式。
- 内置 **AMBE+2 3600×2450** 编解码，支持实时收听与 PTT 发射。
- PTT 支持按住发言、点按切换及物理按键映射，也可隐藏屏幕 PTT 面板。
- 显示 RX / TX 状态、通联时长、通话组和 PCM 语音电平。

### 服务器与通话组

- 从 BrandMeister 官方数据获取主服务器和通话组列表，支持搜索与本地缓存。
- 支持常用通话组收藏、扫描标记、自动轮询及扫描保持时间设置。
- 自定义 Homebrew 服务器支持地址、端口、密码、时隙和静态组配置。
- 支持自动连接、断线重连，以及扫描物理按键。

### 通联信息与记录

- 实时显示呼号、DMR ID、国家或地区、通话组及 Talker Alias 信息。
- 可显示双方距离、方位角、通联地点天气和通联计时。
- 通联记录保存在本机，最多保留 **10,000 条**，重启应用后仍可查看。
- 支持自定义记录字段、查看 DMR ID 资料及清理本地记录缓存。

### GPS、APRS 与地图

- 语音发射时可发送本机 GPS 数据。
- 支持 GPS 或梅登黑德网格生成 APRS 位置信标。
- 支持 APRS-IS 登录、手动或定时发送信标，以及接收 APRS 位置。
- 地图定位综合使用 **GPS、APRS 与 DMR ID 城市资料**，优先采用更精确的位置来源。
- 提供地图缓存管理；使用在线地图时需要网络连接。

### BrandMeister 与音频

- BM 面板可查看实时动态通话组、活跃状态及服务器连接信息。
- 支持麦克风增益、接收增益、自动平衡与 ±6dB 手动调节、降噪和静音。
- 支持发射尾音：港警哨音、公鸡、母鸡、布谷鸟、牛、青蛙，时长 1~5 秒可调。
- 通联中可显示对方中文城市与省份，收到对方 GPS 时按实际坐标反向解析，通联结束后自动隐藏。
- 支持后台运行优化、屏幕常亮和 DMR 数据缓存管理。

### 尾音音效来源

尾音全部使用真实录音，取自 Wikimedia Commons 自由许可音频：公鸡、母鸡录音为公有领域；布谷鸟 CC BY 4.0；牛、青蛙 CC BY-SA 4.0；哨音 CC BY-SA 3.0。播放时按设定的 1~5 秒自动截取能量最强的片段，设备解码失败时回退为内置合成音。

## 快速开始

### 1. 配置账号

进入 **设置 → 账号**，填写：

- **呼号**：你的业余无线电台呼号。
- **DMR ID**：在 RadioID 登记的个人 DMR ID。
- **密码**：使用 BrandMeister 时填写终端密码，不是 BrandMeister 网站登录密码；自定义 Homebrew 服务器则填写该服务器要求的密码。

保存后，身份信息仅用于所配置服务器的连接与鉴权。

### 2. 选择并连接服务器

**使用 BrandMeister Master：**

1. 进入 **设置 → 连接服务器**。
2. 搜索并选择主服务器。
3. 点击连接，等待握手、鉴权和订阅完成。

**使用自定义 Homebrew 服务器：**

1. 在主服务器列表中添加或选择自定义服务器。
2. 填写服务器地址、端口、密码和静态组；多个静态组使用英文逗号分隔。
3. 按服务器要求选择时隙 1、时隙 2 或全部。
4. 保存并连接。Homebrew 默认端口为 `62031`，实际以服务器配置为准。

### 3. 选择通话组

使用官方 Master 时，可在首页点击通话组进入列表，搜索并选择 TG。收藏和扫描标记可用于快速切换与轮询。使用自定义服务器时，首页显示已配置的静态组。

### 4. 开始通联

- **接收**：连接成功后即可收听所选通话组。
- **发射**：按住 PTT 讲话，松开发送结束帧；如已启用点按模式，则按界面提示操作。
- **GPS / APRS**：根据需要开启位置权限，并在 **设置 → APRS** 中配置位置来源、APRS-IS 呼号、服务器和信标选项。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| 麦克风 | 采集 PTT 发射语音 |
| 精确 / 大致位置 | 获取 GPS 位置、计算距离与方位、生成位置数据或 APRS 信标 |
| 网络与网络状态 | 连接 DMR 服务器、更新资料、加载地图和天气、访问 APRS-IS |
| 前台服务与唤醒 | 支持 DMR ID 数据更新等后台任务 |
| 忽略电池优化 | 减少系统后台限制造成的断连，需由用户手动授权 |

## 数据来源

| 数据 | 来源 |
| --- | --- |
| DMR ID、呼号与资料 | [RadioID](https://radioid.net/) 用户数据库 |
| 主服务器与通话组 | [BrandMeister API](https://api.brandmeister.network/) |
| 地图显示 | OpenStreetMap / osmdroid |
| APRS 位置 | 本机 GPS、梅登黑德网格及用户配置的 APRS-IS 服务 |
| 天气 | 根据通联位置在线查询 |

官方数据会在本地缓存。DMR ID 数据支持手动更新和可选的 24 小时自动更新；更新任务通过前台服务执行。地图、通联记录等缓存可在 **设置 → 数据 → 缓存** 中查看和清理。

## 技术概览

- **界面**：Kotlin、Jetpack Compose、Material 3。
- **协议**：ODTP / Rewind（默认 UDP `54006`）、Homebrew / MMDVM DMRD（默认 UDP `62031`）。
- **语音**：AMBE+2 3600×2450，DMR 72-bit 语音帧；每包 3 帧、60 ms。
- **原生组件**：CMake + NDK，`mbelib-neo`、`pffft-neo`，通过 JNI 调用。
- **信号强度**：界面中的 dBFS 与信号格来自解码或采集 PCM 的 RMS 电平，**不是射频 RSSI，也不代表网络信号质量**。

## 从源码构建

### 环境要求

- JDK 17
- Android SDK Platform 35、Build-Tools 35
- Android NDK `27.0.12077973`
- CMake `3.22.1`
- Gradle 8.9
- Android Gradle Plugin 8.7.3、Kotlin 2.0.21

在 `local.properties` 中配置本机 Android SDK 路径，或设置 `ANDROID_HOME`，然后在项目根目录执行：

```bash
gradle :app:testDebugUnitTest :app:assembleDebug
```

调试 APK 输出位置：

```text
app/build/outputs/apk/debug/app-debug.apk
```

单独运行单元测试：

```bash
gradle :app:testDebugUnitTest
```

正式发布时请配置自己的 release 签名，并妥善保管密钥。

## 工程结构

```text
HamDMR/
├─ app/src/main/java/com/hamdmr/app/
│  ├─ audio/                 AMBE 编解码、采集播放与电平计算
│  ├─ data/                  设置、官方数据、APRS 与本地缓存
│  ├─ protocol/              ODTP、Homebrew、DMR FEC 与 APRS-IS
│  └─ ui/                    首页、设置、地图与状态管理
├─ app/src/main/cpp/         JNI、mbelib-neo 与 pffft-neo
├─ app/src/main/assets/      内置服务器与通话组数据
├─ app/src/test/             协议、FEC、音频与数据解析测试
└─ README.md
```

## 已知限制与合规提示

- HamDMR 是**网络 DMR 终端**，需要连接兼容服务器，不能直接替代离线电台或保证兼容所有第三方 Homebrew 实现。
- 加密或启用隐私功能的语音码流无法解码。
- 语音质量会受网络延迟、丢包、服务器实现、设备音频路由及系统后台策略影响。
- 在线资料、地图、天气和 APRS-IS 依赖第三方服务，服务可用性由其运营方决定。
- 请仅在取得相应业余无线电资质、遵守当地法规及服务器使用规则的前提下发射；遵守通联礼仪，避免长时间占用通话组。
- 位置数据可能随 GPS / APRS 功能对外发送。启用前请确认你理解并同意公开相应位置。
- `mbelib-neo`、`pffft-neo` 等第三方组件遵循其各自许可证；使用、修改或再分发前，请查阅 `app/src/main/cpp/` 下的许可文件并评估 AMBE 相关专利及当地合规要求。本仓库根目录未单独提供应用整体许可证。

## 联系作者

- **呼号**：BH6BGF（微信同号）
- **邮箱**：huzuwei@msn.com
- **项目与发布**：[github.com/joe-hu9/HamDMR](https://github.com/joe-hu9/HamDMR)

73，期待在空中与你相遇！
