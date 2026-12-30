# KIMIA App Store

A native Android 13+ app marketplace for KIMIA applications distributed through public GitHub Releases. The app is written in Kotlin with Jetpack Compose, Material 3, MVVM-style repositories/ViewModels, and no mandatory backend or account system.

## Implemented functionality

- Configurable multi-repository catalog with search, categories, sorting, featured apps, recent releases, release notes, and release history.
- GitHub REST integration using public, unauthenticated requests, HTTPS-only URLs, ETag/304 caching, stale-cache fallback, and rate-limit handling.
- Stable and beta release-channel selection and ABI-aware standalone APK asset selection.
- Offline catalog/response caching and persistent download/settings state.
- Foreground background downloads with progress, speed, byte counts, pause/resume using HTTP Range requests, retry, cancellation, multiple downloads, and notifications.
- APK ZIP integrity checks, package/version checks, Android/ABI compatibility checks, signing-certificate extraction, optional trusted SHA-256/certificate pins, and installed-signer checks for updates.
- Standard Android package-installer flow with unknown-source permission handling and package-broadcast/result verification. Success is never reported merely because an intent was launched.
- Optional, isolated Root installation module. Automatic mode never requests Root silently. Root uses `pm install -r` without signature-bypass flags, verifies the installed result, and falls back to the standard flow when permission is denied.
- Installed KIMIA app list, version/update comparison, launch, Android app settings, uninstall confirmation, and accessible storage information.
- Manual and periodic update checks with notifications and update history. Updates are never installed automatically.
- Light/dark themes, selectable accents, responsive navigation, English LTR, and Persian RTL.

## Project requirements

- Android Studio with Android Gradle Plugin support
- JDK 17
- Android SDK Platform 35 and Build Tools 35
- Android 13 (API 33) or newer on the device

## Build and test

From the repository root:

```bash
./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Outputs:

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release-unsigned.apk   # when no signing key is configured
```

The debug APK is signed with the normal Android debug key. The release build is unsigned unless release signing is configured; an unsigned release APK must be signed before distribution or installation.

### Release signing

Set these environment variables before building; do not put passwords or keystores in source control:

```bash
export KIMIA_RELEASE_KEYSTORE_PATH="/secure/path/kimia-release.jks"
export KIMIA_RELEASE_KEYSTORE_PASSWORD="..."
export KIMIA_RELEASE_KEY_ALIAS="kimia"
export KIMIA_RELEASE_KEY_PASSWORD="..."
./gradlew --no-daemon assembleRelease
```

When `KIMIA_RELEASE_KEYSTORE_PATH` is absent, Gradle deliberately produces an unsigned release APK instead of silently using a debug or embedded production key.

### GitHub Actions signing secrets

To sign the release APK in CI, add these repository secrets under **Settings → Secrets and variables → Actions**:

```text
KIMIA_RELEASE_KEYSTORE_BASE64   # base64-encoded JKS; not the raw binary
KIMIA_RELEASE_KEYSTORE_PASSWORD
KIMIA_RELEASE_KEY_ALIAS
KIMIA_RELEASE_KEY_PASSWORD
```

The workflow decodes the keystore to a temporary file on the runner, uses it only for `assembleRelease`, and deletes it afterward. If `KIMIA_RELEASE_KEYSTORE_BASE64` is absent, CI deliberately produces an unsigned release. If it is present, all four secrets are required. Do not commit these values or paste them into chat; after adding them, rerun **Android CI**.

### Install on a device

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For a signed release, use its signed APK path. On Android 13+, approve unknown-source installation when Android's package installer asks for it. Root is not required to launch or use the store.

## GitHub application registry

The bundled registry is `app/src/main/assets/registry.json`. It can also be replaced at runtime by entering an HTTPS JSON URL in **Settings → Application registry URL**. A failed remote registry falls back to cached/bundled data and reports the error.

Example entry:

```json
{
  "id": "kimia-screen-recorder",
  "name": "KIMIA Screen Recorder",
  "packageName": "com.kimia.recorder",
  "repository": "owner/public-repository",
  "category": "Tools",
  "description": "Application description",
  "features": ["Feature one", "Feature two"],
  "iconUrl": "https://github.com/owner.png",
  "screenshots": ["https://example.com/screenshot.png"],
  "featured": true,
  "minAndroid": "13",
  "supportedAbis": ["arm64-v8a", "x86_64"],
  "channel": "STABLE",
  "assetName": "app-release-signed.apk",
  "versionName": "1.0.0",
  "trustedSha256": "64 hexadecimal characters or omit",
  "trustedCertificateSha256": "64 hexadecimal characters or omit"
}
```

The repository must be public and have a non-draft release with an `.apk` asset. The app obtains the download URL from GitHub's `browser_download_url`; it does not contain temporary APK URLs. `STABLE` excludes prereleases, while `BETA` includes them. Split `.apks`, `.xapk`, and split APK assets are intentionally not selected. The catalog selects the newest eligible release that has a compatible APK, skipping newer releases that contain no usable APK. `assetName` optionally pins an exact APK file name when a repository contains multiple applications; `versionName` optionally records the APK's real version when it differs from the GitHub tag.

For package visibility, Android 11+ may hide apps without a launcher intent. Add a `<package android:name="..." />` entry to the manifest `<queries>` section for each such registry package. The app does not request the broad `QUERY_ALL_PACKAGES` permission.

### Trust and verification model

- Every download uses HTTPS, including redirect targets.
- ZIP entries are read to detect corruption; Android's package parser reads manifest, version, SDK, and signing metadata.
- A SHA-256 is trusted only when explicitly pinned by the registry or another trusted release manifest configured by the user. An APK's own metadata or an unverified release note is not treated as a trusted checksum.
- Updates must retain the installed signing certificate. Android's installer still performs its normal signature and package-conflict checks.
- No GitHub token, private key, backend credential, or Root secret is embedded in the APK.

## Downloads and Root

Downloads run in a foreground `dataSync` service so interrupted transfers can resume. App-private storage is the default; public Downloads can be selected in Settings. Notification permission is requested on Android 13+ but is not required for the download itself.

**Installation Method** supports Automatic, Standard Android Installer, and Root Installer. Automatic chooses Root only after Root access was explicitly granted previously; otherwise it uses the standard installer. Root installation is always a separate user action and never bypasses Android package signature verification.

## Tests and CI

The JVM test suite covers release parsing, stable/beta selection, APK asset/ABI selection, version comparison, registry validation, ETag cache behavior, APK verification policy (checksum, certificate, package, SDK, ABI), update detection, download speed calculation, and Root permission/verification policy.

GitHub Actions (`.github/workflows/android.yml`) runs:

```text
testDebugUnitTest
lintDebug
assembleDebug
assembleRelease
```

The workflow uploads `kimia-app-store-debug` and `kimia-app-store-release` artifacts after a successful run. See the repository's Actions tab for the latest actual result and test report.

### Verified delivery

The checked-in APKs were produced by [CI run 52700275396](https://github.com/javadxpro/kimia-app-store/actions/runs/52700275396), which passed **38 JVM tests** (0 failures, 0 errors, 0 skipped), `lintDebug`, `assembleDebug`, and `assembleRelease`. The bundled catalog includes KIMIA Screen Recorder, Bpak VPN, TCP Voice, and the Blender for Android beta probe. Catalog inspection verified Bpak VPN v0.2.3: its SHA-256 matches `SHA256SUMS.txt`, `apksigner` reports `Verifies`, and the APK is package `com.bpak.vpn` version `0.2.3` with minimum API 23. The upstream release notes state that VPN traffic has not been integration-tested on a physical Android device. Binary inspection confirmed minimum API 33, target API 35, and APK Signature Scheme v2 signing for the debug build. The release APK is unsigned because no release key was configured.

```text
app-debug.apk    SHA-256 82db1013f4566d21a14c64cec6a6106fc0ba181eab0c97765b4e68e82ac3885c
app-release.apk  SHA-256 910baa470fd157299b6a40062d0b4897a76f03f9caf6eca210d159600206fd23
```

No Android device or emulator installation test was available in the build environment, so device runtime behavior is not claimed as validated.

## Source layout

```text
app/src/main/java/com/kimia/appstore/
  catalog/       registry loading and GitHub-backed catalog
  github/        REST transport, release parser, ETag cache
  download/      foreground downloader, persistence, notifications
  apk/           asset selection, checksums, APK verification
  install/       standard installer and result monitoring
  install/root/  isolated optional Root module
  installed/     installed apps, updates, WorkManager checks
  ui/            Compose screens, adaptive navigation, ViewModel
app/src/test/    JVM unit tests
```

Split APK installation is deliberately architected as a future extension; this version accepts standalone APKs only.
