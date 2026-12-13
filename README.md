# Iconomorph

> **Educational project / 仅供学习与技术研究参考。** Independent, unofficial project. No third-party theme assets or APK downloads are provided. See [DISCLAIMER.md](DISCLAIMER.md) for rights and distribution boundaries.

A local Android utility for creating icon-pack APKs from user-provided PNG themes for Samsung Theme Park.

一款面向三星 One UI / Theme Park 的本地图标包生成与管理工具。无需内置商业主题素材；用户自行导入有权使用的图片。

## Features / 功能

- Import, select and manage ZIP themes locally.
- Scan launcher components, match icons and compose missing icons.
- Preview, customize and configure individual application icons.
- Build, sign, verify, install, update, export and remove icon-pack APKs.
- Clear generated data independently from imported themes.
- Use explicit component mappings rather than global iconback to preserve native folder appearance on tested devices.

## Usage / 使用

1. Import a ZIP containing `icon_pattern.png` and `icon_mask.png` (required), `icon_border.png` (optional), and optional application PNGs named by package or component.
2. Select the theme, adjust application mappings, and generate the APK.
3. Grant Android's install-unknown-apps permission if needed, confirm installation, then select the pack in Samsung Theme Park.
4. Export generated APKs only when permitted by the rights holders of the source assets.

Compatibility depends on the device and Theme Park version. Root is not required for the tested workflow.

## Build / 构建

Open the repository in Android Studio with the SDK and JDK required by the checked-in Gradle configuration (currently compile/target SDK 37, Java source level 11, min SDK 26).

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug
```

On Linux/macOS use `./gradlew assembleDebug`. Preserve the Gradle Wrapper and the required `pack_classes.dex` template. Do not uninstall the manager casually: its Android Keystore signing key and imported data may be lost.

## Layout / 目录

```
app/src/main/java/com/aston/alitheme/
    ui/                  Activities, workspace and editors
    data/                Theme projects, icon sources, settings and archives
    icon/                App discovery, matching, composition and render cache
    pack/                APK binary encoding, build, signing and installation
app/src/main/res/        Manager resources
app/src/main/assets/     Required pack DEX and license notices
app/src/test/            Unit tests
app/src/androidTest/     Instrumentation tests
pack-src/                Source of generated pack entry Activity
gradle/                  Gradle Wrapper and version catalog
LICENSES/                Third-party license texts
```

## License and distribution / 许可证与分发

Project-owned code is licensed under [MIT](LICENSE). Use, modification, commercial use and redistribution are permitted provided the copyright and license notices are retained. The software is provided without warranty.

Third-party components retain their own licenses; see [NOTICE](NOTICE) and [LICENSES](LICENSES/). Distributing a built manager APK also requires compliance with the applicable bundled dependency licenses.

The MIT license **does not grant rights to user-imported themes, third-party app icons, trademarks or generated APKs containing third-party assets**. Users must independently obtain any permission needed for distribution, including commercial distribution. No affiliation with Samsung or Xiaomi is claimed.

## Contributors / 贡献

| Name | Role / 角色 |
| --- | --- |
| [PyAston](https://github.com/PyAston) | Project owner and maintainer / 项目维护 |
| ChatGPT (OpenAI) | AI-assisted development / AI 辅助开发 |
| [chan1108 / Mtz2ThemePark](https://github.com/chan1108/Mtz2ThemePark) | Upstream attribution / 上游项目致谢 |

See [CONTRIBUTORS.md](CONTRIBUTORS.md) and [CONTRIBUTING.md](CONTRIBUTING.md). This table is separate from GitHub's automatically calculated contributor graph.

For copyright and rights-holder concerns, see [DISCLAIMER.md](DISCLAIMER.md).

## Upgrade compatibility / 升级兼容性

The product name is Iconomorph. The legacy Android application ID, generated-pack ID, DEX entry class, private APK filename and signing-key alias are intentionally retained as internal compatibility identifiers so that existing installations, imported themes and signing keys remain usable. They are not the product name.

Iconomorph is the current project name (formerly SamsungIconCreater). Historical copyright notices are retained.

## Current development features / 当前新增功能

- Independent manager vector icon and explicit pattern PNG as the generated APK cover. The cover is not an iconback or selectable application icon.
- Local launcher-component change detection against the last successful build, refreshed while the manager is open and on return; no persistent background service.
- Per-theme default composition scale (10–200%) with live sample preview. Explicit per-app scales take precedence; reset an app to inherit the theme default.
- Individual component names are not logged during normal pack generation.
