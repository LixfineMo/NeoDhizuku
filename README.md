English | [简体中文](docs/README_zh_rCN.md) | [繁体中文](docs/README_zh_Hant.md) | [日本語](docs/README_ja.md) | [Русский](docs/README_ru.md)
|-|-|-|-|-|

# NeoDhizuku

Share DeviceOwner privileges with other apps. A third-party app obtains a binder through the Dhizuku API and calls device-policy methods; every call is checked against the authorization record and the API policy.

## Requirements

Android 8.0 (API 26) or later. This app has to be set as device owner first.

## Quick start

### Activate

Open the app and follow the wizard on the home page: device admin, Shizuku / ADB, or the no-account-removal mode on Android 13+. Traditional methods need a device without accounts; that mode does not.

### Sharing configuration

Shared service holds the global switch and the default per-API rules. In Application Management, open an app to allow or block it and choose where its rules come from: follow global, per-app API rules, or an app config template. Four templates are built in (full, normal, basic, none), and custom ones can be added.

### Authorize

When a third-party app requests access, open it in Application Management and allow it to use NeoDhizuku. If it must bypass per-API limits, grant full access on its configuration page. It then calls through the Dhizuku API; call history is available inside the app.

Clients built for upstream Dhizuku work without changes. Explore the rest inside the app.

## Documents

[Terms of Use](TERMS.md) · [Privacy Policy](PRIVACY.md) · [Donate](DONATE.md)

GPL-3.0, see [LICENSE](../LICENSE).
