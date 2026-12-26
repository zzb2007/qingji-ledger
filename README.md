# 轻记账（QingJi Ledger）

一款主打**暖纸美学、必要 / 非必要双轨月度限额**与**复古 16×16 像素电子宠物养成**的纯原生 Android 极简记账应用（零第三方依赖、完全本地离线存储、安装包仅 ~120 KB）。

![轻记账功能与界面预览](docs/preview-keyframes.png)

## 下载体验

前往 [Releases · v1.8.1](https://github.com/zzb2007/qingji-ledger/releases/tag/v1.8.1) 直接下载：

- **Android 安装包**：`qingji-ledger-v1.8.1.apk`（`minSdk 26` / Android 8.0+，`targetSdk 35`）
- **30 秒竖屏宣传片**：`qingji-ledger-promo-30s.mp4`（`1080×1920`、`30 fps`、H.264 + AAC）

## 核心特性

- **双轨反记账限额**：拆分「本月必要额度」与「本月非必要额度」，首页实时倒扣展示剩余可用金额与每日必要参考额度。
- **收支可视化图表**：支持按月 / 全部总账单切换，联动双色环形占比图、7 日堆叠柱状趋势图与组合筛选。
- **5 种复古像素电子宠物**：纯原生 `Canvas` 绘制 16×16 点阵伙伴——**橘猫、柴犬、垂耳兔、小仓鼠、小熊猫**，支持摇尾、眨眼、摸头冒爱心与喂小鱼干互动。
- **自律养成与月初重置**：每日必要支出低于每日必要额度且有记账，每日最多奖励 **`+1` 小鱼干**，解锁 **`Lv.1 – Lv.10`** 十级专属装扮；每月月初自动重置等级，开启新挑战。
- **49 套节气与节日限定衣橱**：内置完整 **24 节气 + 25 农历/公历节日** 历法计算与自动换装（如立春、端午、大暑、中秋、圣诞、春节），支持限定衣橱随时试穿。
- **个性化设置与多格式数据掌控**：
  - 电子宠物物种切换与开关；
  - 从相册自选背景图，支持 `0% – 100%` 透明度调节（前景卡片自动柔和半透明）；
  - 支持 **JSON 完整备份**、**CSV Excel 对账表格（UTF-8 BOM）** 导出与 **`.db` / JSON** 导入迁移；
  - 每日 **23:23** 纯本地通知提醒（点击直达记一笔窗口）。

## 技术栈与环境要求

- **语言与平台**：纯原生 Android（Java 11，无 Kotlin/Gradle 第三方库依赖）
- **数据存储**：内置 SQLite（`LedgerStore`）+ `SharedPreferences`
- **绘图引擎**：原生 `Canvas`（`PixelCatView` 16×16 像素引擎、`ChartViews` 矢量图表）
- **SDK 配置**：`minSdk 26`、`compileSdk 35`、`targetSdk 35`
- **当前版本**：`v1.8.1`（`versionCode = 10`）

## 目录结构

```text
qingji-ledger/
├── app/
│   ├── build.gradle
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/cn/qingji/ledger/
│       │   │   ├── MainActivity.java      # 主界面、弹窗与设置面板
│       │   │   ├── LedgerStore.java       # SQLite 账本与宠物状态存储
│       │   │   ├── LedgerEntry.java       # 账单校验与金额格式化
│       │   │   ├── LedgerBackup.java      # JSON / CSV 导出与备份校验
│       │   │   ├── BudgetLogic.java       # 月度双轨限额计算
│       │   │   ├── NecessityLogic.java    # 必要 / 非必要统计逻辑
│       │   │   ├── ChartLogic.java        # 图表聚合计算
│       │   │   ├── ChartViews.java        # 环形图与堆叠柱状图视图
│       │   │   ├── PetLogic.java          # 宠物物种、情绪与等级规则
│       │   │   ├── PixelCatView.java      # 16×16 像素宠物动画视图
│       │   │   ├── FestivalLogic.java     # 24 节气 + 25 节日历法与 49 套衣橱
│       │   │   ├── DailyReminder.java     # 每日 23:23 闹钟与通知广播接收器
│       │   │   └── ReminderTime.java      # 提醒时间计算工具
│       │   └── res/                       # 启动图标、通知图标与主题样式
│       └── test/java/cn/qingji/ledger/
│           └── LedgerLogicTest.java       # 核心业务纯 Java 单元测试（246 条断言）
├── docs/
│   └── preview-keyframes.png              # 宣传片关键帧功能预览
├── build.gradle
├── settings.gradle
├── build-apk.ps1                          # Windows 命令行直编签名脚本
├── LICENSE                                # MIT License
└── README.md
```

## 本地构建与测试

### 方式一：Android Studio
使用 Android Studio 打开本目录，同步 Gradle 后直接运行或打包 APK。

### 方式二：Windows 命令行脚本（`build-apk.ps1`）
依赖本地 JDK 17 与 Android SDK Build-Tools 35（脚本默认定位至上级目录 `.android-toolchain/`）。为避免明文泄露密钥，签名口令需通过参数或环境变量传入：

```powershell
# 通过参数传入
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1 `
  -KeystorePath "D:\path\to\your.jks" `
  -KeyAlias "qingji" `
  -KeystorePass "YOUR_KEYSTORE_PASSWORD"

# 或通过环境变量传入
$env:QINGJI_KS_PASS = "YOUR_KEYSTORE_PASSWORD"
powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
```

> 提示：脚本会自动将源码复制到纯 ASCII 临时目录编译，规避部分 Android 工具链对中文路径的兼容问题。

### 运行纯 Java 单元测试
```powershell
# 编译 app/src/main/java 中的纯逻辑类与 LedgerLogicTest.java（JDK 11+）
javac --release 11 -encoding UTF-8 -d out `
  app/src/main/java/cn/qingji/ledger/BudgetLogic.java `
  app/src/main/java/cn/qingji/ledger/ChartLogic.java `
  app/src/main/java/cn/qingji/ledger/FestivalLogic.java `
  app/src/main/java/cn/qingji/ledger/LedgerBackup.java `
  app/src/main/java/cn/qingji/ledger/LedgerEntry.java `
  app/src/main/java/cn/qingji/ledger/NecessityLogic.java `
  app/src/main/java/cn/qingji/ledger/PetLogic.java `
  app/src/main/java/cn/qingji/ledger/ReminderTime.java `
  app/src/test/java/cn/qingji/ledger/LedgerLogicTest.java
java -cp out cn.qingji.ledger.LedgerLogicTest
```

## v1.8.1 更新日志

- 优化每日 23:23 记账提醒正文文案为：`今天花得还顺利吗？花 10 秒记下今日账单，早点休息吧~`
- 保持原有签名与本地数据结构不变，支持从 v1.8.0 直接覆盖升级安装。

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
