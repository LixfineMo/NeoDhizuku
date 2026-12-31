[English](README.md) | 简体中文 | [繁体中文](README_zh_Hant.md) | [日本語](README_ja.md) | [Русский](README_ru.md)
|-|-|-|-|-|

# NeoDhizuku

把设备所有者（DeviceOwner）权限共享给其他应用。第三方应用通过 Dhizuku-API 取得 binder 后调用设备策略接口，每次调用都会经过授权记录与接口策略检查。

## 运行环境

Android 8.0（API 26）及以上，需先将本应用设为设备所有者。当前版本 0.11.6（versionCode 32）。

## 与原版的差别

以 [iamr0s/Dhizuku](https://github.com/iamr0s/Dhizuku) 为基础二次开发，客户端协议保持兼容：基于原版 Dhizuku-API 开发的应用无需改动即可使用。主要差别：

- **接口级管控**：186 项系统接口可按应用独立配置，也可跟随全局或使用「完全体 / 正常 / 基本 / 无权限」模板；另可按 API 事务码逐项开关，并为每个方法给出可读名称与日志翻译。
- **授权与收回**：完全体授权、白名单/屏蔽、拒绝服务总闸、生物识别与设备认证、单次执行（验证后临时授权、用完即收回）；删除任一授权记录会一并收回该应用的全部权限，三点菜单可一次性清空所有记录。
- **DISH 终端**：内置终端页可直接执行 `dish help` 等指令，也可导出脚本在其他终端应用中使用；脚本以 APK 自身作为 classpath，不导出 dex、不依赖 `/data/local/tmp`。
- **界面**：M3 与 MIUIX 双引擎，主题页参考 KSU 的预览与设置形态；深浅色、取色、悬浮底栏、液态玻璃、按钮边框/主题色、预见式返回等均可分别配置；34 语界面文案。
- **调试与身份**：运行日志与调用记录按应用分组、单日上限；设备身份移除/转移支持设备所有者与资料所有者；调试页可查看和修改运行时参数、导出诊断信息。
- **构建**：Gradle 双 flavor 可一次产出新包名与原版包名两个 APK，部分为兼容性保留的 action、authority、广播与接收器不随包名改变。

功能借鉴与引用项目见应用内「关于 → 引用项目」，包含 [DhizukuF](https://github.com/AmakerGame/DhizukuF)、Shizuku-API、AndroidHiddenApiBypass 等。

## 使用教程

### 激活

打开应用，按首页向导设为设备所有者，可选设备管理员、Shizuku / ADB 等方式。Android 13+ 上 Shizuku 激活可免删账号；该方式在部分系统上可能引发异常，请留意应用内提醒。

### 共享配置

在「共享服务」设置全局开关、默认的单项系统接口规则、APP 配置模板与通知选项。模板内置完全体、正常、基本、无权限四套，可自行添加与编辑，改动会同步给选用它的应用。
在「应用管理」点开某个应用，可设置是否允许使用、是否屏蔽请求，并选择配置来源：跟随全局、独立单项接口配置，或 APP 配置模板；卡片右侧的开关也能快速开启或关闭。

### 授权

第三方应用请求授权后，在「应用管理」允许其使用；需要不受单项接口限制时，可在其配置页授予完全体权限（只受「拒绝服务」总开关约束）。敏感操作可在「设置 → 设备认证」开启生物识别验证或设备认证。之后它通过 Dhizuku-API 调用即可，调用记录可在应用内查看。

兼容基于原版 Dhizuku 开发的客户端。其余功能请自行在应用内摸索。

<details>
<summary>本地编译建议（点击展开）</summary>

**环境**

- Android Studio 较新的稳定版 + JDK 17（与 Gradle wrapper 保持一致），Android SDK Platform 建议装到 compileSdk 对应版本；本机 `local.properties` 写 `sdk.dir`，不要提交。
- 仓库以子模块或目录形式提供 `Dhizuku-API`、`Dhizuku-SERVER_API`、`hidden-api` 桩；克隆时加 `--recurse-submodules`，或执行 `git submodule update --init --recursive`。首次打开先 Sync Gradle，再 Clean → Rebuild。

**构建**

```powershell
.\gradlew.bat :app:assembleDebug       # 两个 flavor 的 debug
.\gradlew.bat :app:assembleRelease     # 两个 flavor 的 release
.\gradlew.bat :app:assembleModernRelease
.\gradlew.bat :app:assembleOriginalRelease
```

输出在 `app/build/outputs/apk/{modern,original}/{debug,release}/`。原版包名可用 `-PneoOfficialPackage=com.xxx.foo` 覆盖，无需改清单。两个 APK 共用 `com.rosan.dhizuku.server.provider`，同一设备只能装一个；装有原版 Dhizuku 时须先卸载。

**注意事项**

- `namespace` 固定 `com.neodhizuku.more`，R 类与 BuildConfig 都在其下；设备管理员组件名从系统实查，不随 applicationId 硬拼。
- 为兼容旧客户端，`com.rosan.dhizuku.action.*` 等 action、`<queries>` 与 provider authority 保持硬编码，不随包名变化；DISH 脚本通过占位符渲染实际包名。
- 液态玻璃依赖 API 33 的 `RuntimeShader` 与 miuix-blur，低版本会自动回退；release 构建注意保留规则（`keep.xml`）不要裁掉通过字符串引用的文案资源。
- 版本号在 `version.properties` 维护；更新日志与 fastlane 元数据在各自目录，改动前先看现有格式。

</details>

## 输入设备与可访问性

对遥控器、键盘与鼠标做了统一处理：交互式行与卡片共用一个焦点目标，焦点时显示主色框、鼠标悬停时显示淡底；输入框的上下键可把焦点移出；无触摸屏设备上授权弹窗改为竖排全宽按钮，初始焦点落在「拒绝」；下拉刷新、抽屉关闭等触摸手势都有按钮或按键等价。若在特定设备上仍有焦点或菜单位置异常，请在 Issues 附设备型号、UI 引擎（M3 / MIUIX）、输入方式（遥控器 / 鼠标 / 触控）与复现步骤。

## 相关文档

[GitHub](https://github.com/LixfineMo/NeoDhizuku) · [问题反馈](https://github.com/LixfineMo/NeoDhizuku/issues) · [使用条款](TERMS.md) · [隐私政策](PRIVACY.md) · [捐赠说明](DONATE_zh_Hans.md)

GPL-3.0，详见 [LICENSE](../LICENSE)。
