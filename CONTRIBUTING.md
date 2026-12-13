# Contributing / 贡献指南

1. Fork the repository, create a focused feature branch, and open a pull request.
2. Preserve Java 11 compatibility, existing application ID and signing-key alias unless a migration is explicitly agreed.
3. Build with `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`) and run `testDebugUnitTest` when applicable.
4. Test icon-pack installation, Theme Park recognition, and native folder appearance on a compatible Samsung device.
5. Explain changes and test results. Do not commit APK outputs, third-party themes, personal logs, credentials or private signing keys.
6. By submitting a contribution intended for inclusion, you agree to license your contribution under the project MIT license, and confirm you have the right to submit it. Retain all upstream notices.

Please report reproducible bugs through GitHub Issues; remove personal information from logs.

Contributions must not include unauthorized artwork, proprietary APKs or code, or private device data. See DISCLAIMER.md. Attribute external code accurately; do not fabricate author or co-author identities.
