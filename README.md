<p align="center"><img src="assets/logo.png" width="92" alt="CivicLens logo"></p>

# CivicLens for Android

Report a broken streetlight, support a neighbour’s report, or check repair progress from your phone. Sign in with the same account you use on [CivicLens](https://civic-lens-beige.vercel.app/).

**[Download CivicLens.apk](https://github.com/Ritabrata777/Civic-Lens-apk/raw/refs/heads/main/apk/CivicLens.apk)** · [View the APK in GitHub](apk/CivicLens.apk) · [Web application source](https://github.com/Ritabrata777/Civic-Lens-Dakshh)

| Version | Android | Architecture | Package |
| --- | --- | --- | --- |
| 1.0.0 | 8.0 or newer (API 26+) | ARM64 (`arm64-v8a`) | `in.civiclens.app` |

> This is a debug-signed test build. The app connects to the live service. Reports and SOS alerts submitted through it are real. Device testing is still pending.

## Install on a phone

1. Download the APK above on a compatible phone. If GitHub shows the file page, tap **Download raw file**.
2. Open **Downloads**, select **CivicLens.apk** and follow the Android installer prompts. Only allow installation from a source you trust.
3. Open CivicLens and sign in. The app keeps its own session, so signing in through your browser does not sign you in automatically.

An internet connection and an up-to-date Android System WebView are required. The APK does not support x86 emulators or 32-bit phones.

To check the downloaded file on Windows, run `Get-FileHash .\CivicLens.apk -Algorithm SHA256` and compare the result with the checksum for the bundled APK.

```text
4AAFA2AB0900117CC4494AAD1384C31D55617BBFB842FEFED28F4ADC189BD1A3
```

## What you can do

| Tab | Purpose |
| --- | --- |
| Home | Find reporting tools and community information |
| Square | Browse issues and support existing reports |
| Report | Add a location and attach a photo or video |
| Score | Look up neighbourhood activity by PIN code |
| Profile | Track your reports, repairs and rewards |

## How it works

This is a hybrid Android client. Android System WebView displays the live CivicLens website. Its Next.js server handles authentication, uploads and MongoDB access. The app shares the website’s accounts and data without storing a database password on the device. Website updates can change the screens without an APK update.

| Component | Responsibility |
| --- | --- |
| [Rust core](src/lib.rs) | Tab routes, trusted origin checks, external link handling policy and retry targets |
| [Android activity](java/MainActivity.java) | JNI calls, WebView, native navigation, permissions and file selection |
| [Photo provider](java/PhotoProvider.java) | Temporary camera file and scoped access for the camera app |
| [Manifest](AndroidManifest.xml) | App identity, supported Android versions and permissions |
| [Build script](build.ps1) | Tests, cross-compilation, packaging, signing and verification |

The app requests foreground location when the site asks for it. Android’s picker lets you choose media without granting broad storage access. The camera app can write to a temporary photo file. There is no background location service, native push service or offline submission queue.

## Build from source on Windows

Install Git, PowerShell, JDK 21, stable Rust with a working host linker, Android SDK Platform 36, Build Tools 36.0.0 and NDK 28.2.13676358. Set `JAVA_HOME` and `ANDROID_HOME` to the JDK and SDK roots. The logo is included in this repository.

```powershell
git clone https://github.com/Ritabrata777/Civic-Lens-apk.git
Set-Location Civic-Lens-apk
rustup target add aarch64-linux-android
./build.ps1
```

The script writes **out/CivicLens.apk**. It leaves the downloadable copy under **apk/** unchanged. Use `./build.ps1 -Offline` when all Cargo dependencies are cached. Run `cargo test --locked` to check routing and URL handling separately.

### Signing and updates

The default build creates a local test key in `out/debug.keystore`. Keep the key private. Android requires the same signing identity for in-place updates. A fresh clone generates a different test key, so its APK cannot update the bundled build in place.

For a release, increment the version code in the manifest and use a private signing key outside the repository.

```powershell
./build.ps1 -Keystore "C:\keys\civiclens.jks" -Alias civiclens
```

Before replacing the downloadable APK, verify its signature, update the checksum and test on a device. Check sign-in and logout, report history, file selection and cancellation, location denial, Back navigation, rotation and network recovery. Use a staging service for test submissions and SOS flows.
