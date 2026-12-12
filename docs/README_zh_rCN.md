[English](README.md) | 简体中文 | [繁体中文](README_zh_Hant.md) | [日本語](README_ja.md) | [Русский](README_ru.md)
|-|-|-|-|-|

# NeoDhizuku

把设备所有者（DeviceOwner）权限共享给其他应用。第三方应用通过 Dhizuku-API 取得 binder 后调用设备策略接口，每次调用都会经过授权记录与接口策略检查。

## 运行环境

Android 8.0（API 26）及以上，需先将本应用设为设备所有者。

## 使用教程

### 激活

打开应用，按首页向导设为设备所有者，可选设备管理员、Shizuku / ADB 等方式。Android 13+ 上 Shizuku 激活可免删账号；该方式在部分系统上可能引发异常，请留意应用内提醒。

### 共享配置

在「共享服务」设置全局开关、默认的单项系统接口规则、APP 配置模板与通知选项。模板内置完全体、正常、基本、无权限四套，可自行添加与编辑，改动会同步给选用它的应用。
在「应用管理」点开某个应用，可设置是否允许使用、是否屏蔽请求，并选择配置来源：跟随全局、独立单项接口配置，或 APP 配置模板；卡片右侧的开关也能快速开启或关闭。

### 授权

第三方应用请求授权后，在「应用管理」允许其使用；需要不受单项接口限制时，可在其配置页授予完全体权限（只受「拒绝服务」总开关约束）。敏感操作可在「设置 → 服务」开启生物识别验证。之后它通过 Dhizuku-API 调用即可，调用记录可在应用内查看。

兼容基于原版 Dhizuku 开发的客户端。其余功能请自行在应用内摸索。

## 相关文档

[GitHub](https://github.com/LixfineMo/NeoDhizuku) · [问题反馈](https://github.com/LixfineMo/NeoDhizuku/issues) · [使用条款](TERMS.md) · [隐私政策](PRIVACY.md) · [捐赠说明](DONATE_zh_Hans.md)

GPL-3.0，详见 [LICENSE](../LICENSE)。
