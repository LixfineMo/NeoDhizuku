English | [简体中文](README_zh_rCN.md) | [繁体中文](README_zh_Hant.md) | [日本語](README_ja.md) | [Русский](README_ru.md)
|-|-|-|-|-|

# NeoDhizuku

Share DeviceOwner privileges with other apps. A third-party app obtains a binder through the Dhizuku API and calls device-policy methods; every call is checked against the authorization record and the API policy.

## Requirements

Android 8.0 (API 26) or later. This app has to be set as device owner first.

## Quick start

### Activate

Open the app and follow the wizard on the home page: device admin, Shizuku / ADB. On Android 13+, Shizuku activation works without removing accounts; on some systems this mode can break system functions, so read the warning shown in the app.

### Sharing configuration

Shared service holds the global switch, the default per-API rules, the app config templates and the notification options. Templates (full, normal, basic, none) can be edited there and custom ones added; changes sync to apps using them. In Application Management, open an app to choose where its rules come from, or use the switch on its card to allow or deny it quickly.

### Authorize

When a third-party app requests access, allow it in Application Management. If it must bypass per-API limits, grant full access on its configuration page (limited only by the "Deny service" master switch). Sensitive actions can require biometric verification under Settings → Services. It then calls through the Dhizuku API; call history is available inside the app.

Clients built for upstream Dhizuku work without changes. Explore the rest inside the app.

## Documents

[GitHub](https://github.com/LixfineMo/NeoDhizuku) · [Issues](https://github.com/LixfineMo/NeoDhizuku/issues) · [Terms of Use](TERMS.md) · [Privacy Policy](PRIVACY.md) · [Donate](DONATE.md)

GPL-3.0, see [LICENSE](../LICENSE).
