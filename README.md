# Alive 壁纸

Alive 壁纸是一个独立的 Android 动态壁纸项目，提供息屏、锁屏和桌面的连贯过渡动画，并适配一加 ColorOS 与小米 HyperOS。

首页由项目自行渲染：横向卡片轮播（未选中卡片缩小并变暗、松手回弹居中）、当前壁纸大预览、息屏/锁屏/桌面三态切换、锁屏与桌面壁纸自选图片，以及一键应用入口。

内置六套 Alive 风格 —— 启航、留光、星月、轻启、山脉、银河 —— 也可用自己的照片。

## 功能

- **三态连贯过渡**：息屏 → 锁屏 → 桌面共用一套场景，切换时保持构图连续。
- **风格联动**：选中某张风格卡后，息屏、锁屏、桌面三者同步切换，不会出现只变息屏的情况。
- **息屏图案**：壁纸声明 `supportsAmbientMode`，息屏时在 Alive 时钟背后继续渲染图案。
- **状态指示**：首页左上角两个圆点，绿色表示正常、红色表示异常，点击可看具体状态：
  - 第一个：LSPosed 模块是否已激活（读取 `/data/adb/lspd/log` 中最新一次启动的模块日志）
  - 第二个：Root 是否已授权（执行 `su -c id` 检查 uid）
- **一键应用**：小米设备优先通过系统 UID 直设；被系统拒绝时自动回退到系统壁纸选择器，不会清空已有壁纸。

## 使用要求

- Android 设备需要 **Root** 和 **LSPosed**。
- 在 LSPosed 中启用本模块，并按设备勾选作用域（见下表），然后重启系统。

### 作用域

模块在 `AndroidManifest.xml` 的 `array/xposed_scope` 中声明了 4 个作用域：

| 作用域 | LSPosed 显示名 | 用途 | 小米 | 一加 |
|---|---|---|---|---|
| `android` | Android 系统 | system_server 钩子：放行 `AMBIENT_WALLPAPER` 权限、强制 `supportsAmbientMode` | 必须 | 必须 |
| `com.android.systemui` | 系统界面 | 锁屏／息屏动画、通知与 AOD 场景通道 | 必须 | 必须 |
| `com.miui.aod` | 息屏与锁屏编辑 | Alive 息屏时钟与小米 AOD 样式 | 必须 | 无此包 |
| `com.oplus.wallpapers` | 一加壁纸 | 原版轮播与主题编辑器控制 | 无此包 | 必须 |

说明：

- LSPosed 会额外建议 `system`（系统框架），勾选无害。
- `android` 这一项在 LSPosed 列表里不显示“推荐应用”角标，但它是必需项，请按勾选状态判断而不是角标。
- 设备上没有安装的包不会出现在选择列表里，属于正常现象。

> 更新 APK 后请重启一次系统，让 LSPosed 重新扫描模块路径，否则钩子会停留在旧路径上。

## 下载与说明

- [下载 1.3](https://github.com/AaTempSpoof/Alive-Wallpaper/releases/tag/v1.3)
- [编译说明](BUILD.md)
- [发布说明](docs/release-notes.md)

## 致谢

感谢 [Maga-King/OpenAlive](https://github.com/Maga-King/OpenAlive) 提供 ColorOS 代码适配。其余功能、界面、跨平台适配和本项目使用的实现均已重新编写或独立维护。第三方资源的来源与文件边界见 [THIRD_PARTY.md](THIRD_PARTY.md)。

Alive 壁纸是非官方第三方项目，与一加、OPPO、小米、Google 或其他品牌没有隶属关系或官方背书。
