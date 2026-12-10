<div align="center">

# HTML Offline Compiler 🧩

<img src="发布/带壳截图/组合-四图.png" width="760" />

![Version](https://img.shields.io/badge/version-1.0.0-2f6bff?style=flat-square)
![Platform](https://img.shields.io/badge/Android-5.0%2B-3ddc84?style=flat-square)
![Size](https://img.shields.io/badge/APK-about%20125%20KB-6b6f76?style=flat-square)
![Offline](https://img.shields.io/badge/fully%20offline-no%20upload-17181b?style=flat-square)
![Stack](https://img.shields.io/badge/Java%20%2B%20WebView-native-b07219?style=flat-square)

**Write a web page on your phone, ship it as an installable app.**

[Features](#-features) · [Screenshots](#-screenshots) · [Quick Start](#-quick-start) · [Usage](#-usage) · [Project Layout](#-project-layout) · [中文](README.md)

</div>

---

## 🧩 What is it

A web IDE and an APK packer that both live inside your phone.

Write code, check the result, fill in a package name, get an installable APK — all on the device. No computer, no toolchain setup, no network, and nothing of yours ever leaves the phone.

The generated app is built from a template that ships inside the app itself: your web assets are injected, launcher icons are re-cut for each screen density, the package name, version, label and permission list are rewritten, and the result is signed again. Five steps, and a working APK lands in your Downloads folder.

## ✨ Features

- 🎨 **Multi-colour highlighting** - HTML, CSS, JavaScript, JSON and Markdown, with tags, attributes, strings and keywords each in their own colour; comfortable on a white background
- 💡 **Context suggestions** - candidates pop up while you type: tags and attributes for HTML, properties and values for CSS, keywords and built-in members for JS, literals for JSON. One tap to complete
- 🚨 **Error markers** - unclosed tags, mismatched closing tags, stray text outside any tag, half-written attribute quotes, CSS declarations missing a colon, unbalanced brackets — the offending line gets a marker next to its number
- 🖱️ **Tap a line number to jump** - including on error markers; the editor scrolls the target line into view
- 🧹 **One-tap formatting** - re-indents by tag or brace depth
- ⌨️ **Familiar editing** - two-space tabs, indent inherited on Enter, extra indent after `{[(` , synchronised horizontal scrolling, find and replace
- 📦 **Three ways to import** - single files, a whole folder, or a zip; the directory structure is preserved and non-web files are skipped
- 🗂️ **Project management** - icon, package name, version, build number, developer and permissions at creation time; multi-select delete with a countdown plus a typed confirmation
- 🔐 **Permissions on demand** - only what you tick ends up in the package, and runtime permissions are always asked first
- ✍️ **Stable signing identity** - the same key every time, so a rebuild installs over the previous version and keeps your data
- 🌐 **Fully offline** - editing and packing both work with the network off; no account, no cloud sync

## 📱 Screenshots

<div align="center">

<img src="发布/带壳截图/01-首页.png" width="240" />
<img src="发布/带壳截图/02-编辑器.png" width="240" />
<img src="发布/带壳截图/03-语法提示.png" width="240" />
<img src="发布/带壳截图/04-发布.png" width="240" />

</div>

<details>
<summary>What each screenshot shows</summary>

| Screen | Details |
| --- | --- |
| Project list | Trash icon for multi-select delete and a plus for new projects at the top right; the sign-off line sits at the bottom |
| Code editor | Persistent line numbers, the current line highlighted, Format and Save at the top right, magnifier for find and replace |
| Suggestions | Typing `<` lists every tag in a popup under the caret, one tap inserts it; the red marker on the left shows that the line is not closed yet |
| Publish | Name, package name, version, file count and permission count, with the Generate Package button below |

</details>

## 🚀 Quick Start

### Prerequisites

- Windows (the build script is PowerShell)
- JDK 17
- Android build-tools (`aapt2`, `d8`, `zipalign`, `apksigner`)
- An `android.jar` for API 33

### Build

```powershell
# from the repository root
cd "app"

# produces:
#   app/assets/template.apk        runtime template (unsigned)
#   发布/HTML离线编译-1.0.0.apk     the main APK
pwsh -NoProfile -ExecutionPolicy Bypass -File "app/build.ps1"
```

Three paths inside the script point at your local JDK, build-tools and `android.jar`; adjust them for your machine.

### Install

```bash
# install over the previous build, keeping data
adb install -r "发布/HTML离线编译-1.0.0.apk"

# or just copy the APK to the phone and tap it
```

> The app and the packages it generates share one signing identity, so upgrades install straight over the old version without uninstalling.

## 📖 Usage

1. **Create a project** - plus button on the home screen. The app name is required; package name and version are pre-filled. Leave the icon empty to use the default.
2. **Import pages** - open Files & Code, then the plus button, and pick a file, a folder or a zip. The tree is preserved and non-web files are ignored.
3. **Edit** - tapping any file opens the editor with line numbers, highlighting, suggestions, error markers, formatting and find/replace. Everything is saved when you leave the screen.
4. **Preview** - tap Preview on the project page to render the imported site.
5. **Generate** - open Publish and tap Generate Package. The APK is written to the phone's Downloads folder, with entries to install it, share it, or open the folder.

## 🔐 Permissions

Permissions you can opt into when creating a project, and what they do in the generated app:

| Permission | Purpose |
| --- | --- |
| Network | Lets the page reach the internet |
| Camera | Camera access for scanning or taking photos |
| Microphone | Recording pages |
| Location | Maps and check-in pages |
| Contacts | Reading the address book |
| Phone state | Device identification |
| Read / write storage | Uploading and downloading local files from the page |
| Notifications | Notifications posted by the page |
| Vibration | Haptic feedback |
| Keep screen on | Kiosk-style pages that must not sleep |
| Call / send SMS | One-tap dialing and SMS sharing |
| Bluetooth / NFC | Hardware interaction |

Capabilities the app itself uses (photo picker, file picker) also go through the system permission dialog first; if you decline, the feature degrades instead of crashing.

## 🧱 Tech Stack

- **Client**: native Android in Java, a single Activity hosting a WebView
- **UI**: plain HTML / CSS / JavaScript under `app/assets/web/`, no framework and no build step
- **Packing**: a bundled template APK plus a pure-Java binary XML rewriter and v1 signer (the `apk/` package)
- **Build**: a PowerShell script driving `aapt2` / `d8` / `apksigner` directly, no Gradle

## 📁 Project Layout

```
安卓软件/
├── app/
│   ├── AndroidManifest.xml
│   ├── build.ps1                 # build, pack and sign in one go
│   ├── release.keystore          # fixed signing key (enables in-place upgrades)
│   ├── assets/
│   │   ├── template.apk          # runtime template package
│   │   └── web/                  # UI: app.css / app.js / index.html
│   ├── res/                      # icons and strings
│   └── src/com/wyhtml/js/
│       ├── MainActivity.java     # entry point, hosts WebView and the bridge
│       ├── Bridge.java           # JS to native bridge
│       ├── Store.java            # project storage
│       ├── Importer.java         # file / folder / zip import
│       ├── Icons.java            # icon cropping and compression
│       ├── PreviewActivity.java  # preview
│       ├── FilesProvider.java    # file provider
│       ├── Out.java              # output handling
│       └── apk/
│           ├── Builder.java      # inject assets, rewrite manifest, repack
│           ├── BinXml.java       # binary AndroidManifest reader and writer
│           ├── Signer.java       # signing entry point
│           ├── V1.java           # v1 (JAR) signing
│           └── Der.java          # DER encoding
├── 发布/
│   ├── HTML离线编译-1.0.0.apk
│   ├── 带壳截图/                 # device-framed promo shots
│   └── 公众号/                   # WeChat article images and copy
├── latest.json                   # version and download info
├── AGENTS.md                     # repository rules used by the agents
└── 交接说明.md                    # per-round handover notes (Chinese)
```

## ❓ FAQ

**Q: I imported something and got zero files.**
A: Only web-related types are kept (html, css, js, json, images, fonts, media). Make sure those files sit at the root of the zip, not inside another folder.

**Q: Generating the package fails.**
A: Check the package name first — prefer all lowercase, shaped like `com.name.app`, no spaces or non-ASCII characters. Then confirm the project contains an index.html.

**Q: Can the generated app install over an older build?**
A: Yes. Signing uses a fixed key and serial number, so a rebuild installs in place and the project data survives.

**Q: Does it need root or a network connection?**
A: Neither. Everything happens on the device and the output goes to `/sdcard/Download/`.

**Q: Will the generated app go online by itself?**
A: That depends on whether you enabled the Network permission and on what the page itself does.

## 🤝 Feedback

If something feels off, open an issue here or leave a message on the WeChat account. Useful reports get scheduled into the next release.

- [Issues](../../issues)
- WeChat: 无忧易连
- Website: coming later

## 📄 License

This project ships without an open-source license, so all rights are reserved by default. Personal study and personal use are unrestricted; for commercial use, redistribution, or embedding into your own product, please contact the author first.

## 🙏 Credits

- The Android platform and the `aapt2` / `d8` / `apksigner` toolchain
- Microsoft YaHei, used for the promo artwork
- Everyone who tried the app and sent feedback

---

<div align="center">

If this project helps you, a ⭐ Star is appreciated.

Made with ❤️ by 无忧易连

</div>