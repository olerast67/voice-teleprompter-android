<p align="center">
  <img src="docs/images/banner.png" alt="Suflyor: voice-following teleprompter app for Android" width="100%">
</p>

<h1 align="center">Suflyor: voice-following teleprompter for Android</h1>

<p align="center">
  <a href="https://github.com/olerast67/voice-teleprompter-android/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/olerast67/voice-teleprompter-android?style=flat-square&color=FFB020&label=release"></a>
  <a href="https://github.com/olerast67/voice-teleprompter-android/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/olerast67/voice-teleprompter-android/total?style=flat-square&color=46D778"></a>
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square"></a>
</p>

<p align="center"><b>English</b>, <a href="README.ru.md">Русский</a>, <a href="https://olerast67.github.io/voice-teleprompter-android/">Website</a></p>

**Suflyor** (Russian *суфлёр*, "prompter") is a free, open-source teleprompter app for Android that follows your voice. It floats over Instagram, TikTok or the camera app and scrolls the script as you speak. Stumble and start a sentence again, and the text goes back with you; skip a paragraph, and it catches up. Speech is recognized on the phone, without the internet.

<p align="center">
  <img src="docs/images/screens.png" alt="Library, script, editor and voice following settings" width="100%">
</p>

## Download

| | Size | |
|---|---|---|
| [**Suflyor**](https://github.com/olerast67/voice-teleprompter-android/releases/latest) `Suflyor-<version>-online.apk` | 30 MB | Downloads the speech pack of your language with one tap, updates itself and takes scripts from Telegram. |
| [**Suflyor Offline**](https://github.com/olerast67/voice-teleprompter-android/releases/latest) `Suflyor-<version>-offline.apk` | 133 MB | Russian, English and Turkish inside, no internet permission. Updates by hand or with [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/olerast67/voice-teleprompter-android). |

Both are one app signed with one key, so either installs over the other and keeps your scripts. Android 10 or newer on a 64-bit ARM phone.

## What it does

Suflyor follows speech in 14 languages: English, Russian and Turkish, plus Portuguese, Spanish, German, French, Italian, Dutch, Swedish, Hebrew, Korean, Chinese and Arabic as [speech packs](docs/speech-models.md). The language is picked from the script. Pauses and off-script talk leave the text where it is.

The window sits right under the front camera while Instagram, TikTok or any other app records, and the app keeps hearing you. Lock mode passes taps through to the camera's buttons; in landscape the window moves next to the lens.

Volume keys, Bluetooth selfie remotes, rings and keyboards pause the text and move it line by line. Headings split a script into sections you can jump between, and a section read to its end while the camera records gets a "filmed" mark. Timed scrolling with a 3-2-1 countdown is there for when you'd rather not use your voice.

Scripts come from TXT, Markdown, DOCX, ODT, RTF, HTML, PDF, SRT and WebVTT files, from the clipboard, from Share in any app, or from Telegram.

## Scripts from Telegram

<img src="docs/images/telegram.png" alt="A script sent to @suflyorbot; the bot replies that it is on the phone" width="270" align="right">

Send or forward a text or a file to [@suflyorbot](https://t.me/suflyorbot), and it appears in Suflyor's library when you open the app. Connect it once in Settings → Telegram. The server keeps a script only until your phones take it, 7 days at most; what it stores is in [PRIVACY.md](PRIVACY.md#scripts-from-telegram), its code in [server/](server/).

<br clear="right">

## Install

Download the APK and open it. In Suflyor allow the microphone and turn on the accessibility service "Suflyor: floating window and voice"; the setup card in the library leads through both. On Android 13 and newer the switch is greyed out at first: open Settings → Apps → Suflyor → ⋮ → Allow restricted settings, then turn the service on.

<details>
<summary>Android says the developer isn't verified</summary>

From 2027 phones with Google services install apps from developers that aren't [verified](https://developer.android.com/developer-verification) only after a one-time setting. Turn on Developer options (tap Build number in About phone seven times), then turn on Allow apps from unverified developers there and confirm. Android asks you to restart and wait 24 hours once; after that open the setting again, choose indefinitely, and tap Install anyway on the APK. Installing from a computer with `adb install` needs no waiting.
</details>

<details>
<summary>Play Protect says "App blocked to protect your device"</summary>

In India, Brazil, Vietnam and some other countries Play Protect blocks any app with an accessibility service that is installed from a browser or a file manager. Suflyor needs the service to keep its microphone on while the camera records. Pause Play Store → profile → Play Protect → the gear → Scan apps with Play Protect for the install, install with `adb install`, or install through [Obtainium](https://github.com/ImranR98/Obtainium).
</details>

## Privacy

Audio is turned into words on the phone and never recorded, stored or sent. The accessibility service can't read the screen and works only during a session. There are no ads, analytics or accounts. Suflyor goes online only when you download a speech pack or an update, both from GitHub, or for scripts from Telegram once you connect it; Suflyor Offline has no internet permission. Details are in [PRIVACY.md](PRIVACY.md).

## Tested phones

Whether the voice is still heard while a camera app records depends on the phone's firmware.

| Phone | Android | Instagram | Samsung Camera | TikTok |
|---|---|---|---|---|
| Samsung Galaxy S24 FE, One UI 6.1.1 | 14 | works | works | not checked |
| Samsung Galaxy S24 Ultra, One UI 9.0 | 17 | works | works | works |

Tried another phone? Send a [phone report](https://github.com/olerast67/voice-teleprompter-android/issues/new?template=phone_report.yml); "everything works" helps too.

## Help the project

<p align="center">
  <a href="https://github.com/olerast67/voice-teleprompter-android/issues/new?template=phone_report.yml"><img alt="Test on your phone" src="https://img.shields.io/badge/Test%20on%20your%20phone-46D778?style=for-the-badge" height="32"></a>
  &nbsp;
  <a href="https://github.com/olerast67/voice-teleprompter-android/labels/translation"><img alt="Translate the app" src="https://img.shields.io/badge/Translate%20the%20app-FFB020?style=for-the-badge" height="32"></a>
  &nbsp;
  <a href="https://github.com/olerast67/voice-teleprompter-android/issues/39"><img alt="Take a task" src="https://img.shields.io/badge/Take%20a%20task-9F7AEA?style=for-the-badge" height="32"></a>
  &nbsp;
  <a href="https://github.com/olerast67/voice-teleprompter-android/issues/new?template=bug_report.yml"><img alt="Report a bug" src="https://img.shields.io/badge/Report%20a%20bug-FF5A5A?style=for-the-badge" height="32"></a>
</p>

Open tasks are in [issue #39](https://github.com/olerast67/voice-teleprompter-android/issues/39); building, translating and the code are in [CONTRIBUTING.md](CONTRIBUTING.md), and security reports go as in [SECURITY.md](SECURITY.md). Suflyor is free, with no paid version. If it saves you retakes, [donate on Boosty](https://boosty.to/olerast/donate) or see [DONATE.md](DONATE.md) ❤️

## License

[GPL-3.0](LICENSE). Speech recognition is [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx); the models and libraries are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The author designed the app, directed it and tested it on real phones; much of the code was written with an AI coding assistant (Claude by Anthropic) and is covered by unit tests in `app/src/test`.
