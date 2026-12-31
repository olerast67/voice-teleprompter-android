# Changelog

All notable changes to Suflyor. Versions follow `versionName` in `app/build.gradle.kts`; each release's notes are taken from its section here.

## 0.33 — 2026-12-31

- The floating window has larger touch targets. On narrow screens, the controls share a row in two groups or scroll sideways while Close stays in place (#243).
- HTML and subtitles now display more named characters, including accented letters and Greek letters (#242).
- Markdown now handles named and numeric characters, HTML line breaks and combined bold and italic formatting. Literal formatting markers survive editing and backup round trips (#245, #246).
- RTF import skips automatic list labels and hidden, struck or deleted text. ODT import skips footnote numbers and picture descriptions (#244, #247).

## 0.32 — 2026-12-29

- Scroll the script with a mouse wheel in the unlocked floating window. Voice following resumes after three seconds, just as it does after a drag (#231).
- Import Polish and Turkish text files saved in Windows-1250 and Windows-1254 (#234).
- TalkBack announces the selected take during review (#238).
- Secondary text has higher contrast, and round controls have larger touch targets with more room between rehearsal buttons on narrow screens (#239, #240).
- The Telegram bot now replies in Spanish (#237).

## 0.31 — 2026-12-28

- Suflyor now recognises short Italian and French sentences saved in Windows-1252 more reliably. Quoted app names in Russian Windows-1251 scripts no longer count as accented words. Thanks to @FayazNoor (#230).
- When an app fails to open, the Shooting and From clipboard widgets show its name. If the name is unavailable, the widgets and the script screen show the package name without the internal prefix. Thanks to @Vuap12 (#232).
- Fixed the APK download links on the English and Russian websites and added a check that they match the app version (#229).

## 0.30 — 2026-12-24

- **Voice following in 28 more languages:** Hindi, Ukrainian, Belarusian, Bulgarian, Macedonian, Serbian, Croatian, Bosnian, Slovenian, Polish, Czech, Slovak, Romanian, Greek, Danish, Norwegian, Icelandic, Afrikaans, Finnish, Hungarian, Estonian, Indonesian, Malay, Lithuanian, Latvian, Azerbaijani, Georgian and Armenian. Each is a download of 33 to 40 MB. That makes 42 languages. Hindi was asked for in #211.
- These languages run on a second speech engine, tinyasr by Telegram. It takes more processor time than the first one: on a Galaxy S24 FE, 0.42 of one core for Hindi and 0.83 for Romanian. It has not been tested on slower phones yet (#225).
- Settings show the speech languages that are on the phone, and the rest behind "Show all languages".
- The microphone buffer holds three seconds of sound, so nothing is lost when the phone is busy.
- **Interface in two more languages:** Indonesian, thanks to @najwazfrh (#204), and Danish, thanks to @noahboiden (#207). The menus are now in 21 languages.
- Long-press the app icon to open one of the scripts you used last. Thanks to @FayazNoor (#206).
- Text files saved in the Windows-1252 encoding open with the right letters. Thanks to @FayazNoor (#208).
- The store description in Romanian, thanks to @maiaextenda (#205).
- For developers: the PDF text extractor is marked with its Android version, and its entries left the lint baseline. Thanks to @labibrafat (#209).

## 0.29 — 2026-12-20

- **Interface in four more languages:** Romanian, thanks to @maiaextenda (#180); Norwegian Bokmål, Japanese and Traditional Chinese, thanks to @stelle-w (#200, #188, #189). The menus are now in 19 languages.
- Position and style codes in SRT files, such as `{\an8}` and `{\i1}`, no longer get into the script. Thanks to @gezerui888 (#201).
- TalkBack announces the countdown, errors on the rehearsal screen and the status of the window over apps. Thanks to @FayazNoor (#181).
- For developers: six entries left the lint baseline. Thanks to @gunaselvib859 (#179).
- For developers: an APK built on a computer with the Android NDK is now the same as the one from GitHub. Before, `libonnxruntime.so` differed in its section name table.

## 0.28 — 2026-12-18

- **Line spacing** from 100% to 160% for the window over apps and for the full-screen prompter, in Settings. Thanks to @kumarideepika07345-collab (#176).
- **Interface in Thai**, thanks to @Thakonkert (#174), **and in Bengali**, thanks to @XD4RK-W4RR10R (#175). The menus are now in 15 languages.
- TalkBack announces the app's own buttons as buttons, reads which scripts are in the shooting queue and which speech language is chosen, and says which setup steps are done. Thanks to @FayazNoor (#172, #173).

## 0.27 — 2026-12-15

- **Swipe a script left to delete it**, with "Undo" for 8 seconds instead of a confirmation.
- **Select several scripts** with a long press, then copy their text, share them, send them to Telegram or delete them.
- **The copy button copies the script's text.** Duplicating a script moved to the ⋮ menu.
- **Telegram errors say what happened:** no connection, the phone was disconnected from the bot, too many requests, or the server didn't accept the script.

## 0.26 — 2026-12-15

- **Shooting queue.** Pick scripts in the order you film them; when one is filmed, the window moves on to the next without going back to the app. The "Shooting" widget (2x1 and 4x2) shows the next script and starts it over the camera app you used last.
- **From clipboard.** A 1x1 widget makes a script of the copied text and opens it over the camera.
- **Take review.** After a take filmed with voice following, the script screen shows its length, pace, the lines skipped and read twice, and the time of each section; the last five takes are kept.
- **Section time left** in the window, from your pace over the last 25 seconds. Off by default.
- **Setup step by step:** microphone, accessibility service (with the Android 13+ restricted settings), then the speech pack of the phone's language in one tap.
- **Telegram both ways** (Suflyor online): "Send to Telegram" in a script's share menu, `/last` resends the last script, and "Delete from phone" under a delivered script removes the copy if it wasn't changed on the phone. A switch in Settings → Telegram lets the app check for scripts every 20 minutes while closed; it is off until you turn it on, see PRIVACY.md.

## 0.25 — 2026-12-15

- **Scripts from Telegram.** Settings → Telegram → Connect Telegram links the app to [@suflyorbot](https://t.me/suflyorbot); the bot shows the phone's name and links it after you confirm. A message or a file (docx, odt, rtf, txt, md, html, pdf, srt, vtt) sent or forwarded to the bot comes into the library while the app is open. A long text that Telegram cut into several messages becomes one script, and editing the message in the bot chat updates the script on the phone unless it was edited there. If a file doesn't open, the bot says why under it: too long, no text, a password, or a format the app can't read. The bot keeps a script only until every connected phone takes it, 7 days at most; see PRIVACY.md. The bot's server is in `server/`.
- **One release, two APKs.** Every release now has `Suflyor-<version>-online.apk` (about 30 MB, called lite up to 0.24: speech packs, updates and Telegram) and `Suflyor-<version>-offline.apk` (133 MB, models inside, no internet permission, the full APK up to 0.24). Either installs over the other and keeps your scripts. The lite 0.24 update check finds this version as before. Obtainium asks once which of the two files to take.
- **Remote keys one by one.** In Settings → Remote and buttons every key of an action is a chip; a tap removes that key and keeps the others. An action left without keys stays so after a restart. Thanks to @FayazNoor (#150).
- The editor asks before Back or the arrow throws away a changed title or text. Thanks to @FayazNoor (#151).
- Deleting a speech pack and clearing the log ask first; the pack question names the language and its size. Thanks to @FayazNoor (#153).
- Speech pack install errors are in the app's language and say what went wrong: the file didn't open, its contents are wrong, it couldn't be read or written, or it couldn't be moved into place. Thanks to @FayazNoor (#152).
- TalkBack reads the names of the search field and of the editor's title and text fields while they hold text. Thanks to @FayazNoor (#154).
- For developers: five entries left the lint baseline; the floating window takes the status bar height from the window insets. Thanks to @FayazNoor (#155).

## 0.24 — 2026-12-15

- **Subtitles as scripts.** SRT and WebVTT files open like any other script: each subtitle becomes a paragraph, and cue numbers, timings, tags and comments are left out. A number that is part of the dialogue stays. Thanks to @FayazNoor (#147).
- A speech pack install that fails no longer leaves its unpacked files on the phone; an installed pack stays as it was. Thanks to @FayazNoor (#146).
- For developers: `-Psuflyor.abis=x86_64` builds the app for an x86-64 emulator, where the arm64 build crashed when speech recognition started. Thanks to @abxijth (#144).

## 0.23 — 2026-12-12

- **Sections.** Headings (`# Title`, or headings from DOCX, ODT, HTML) split a script into parts. The floating window shows the part you are in; a tap on it opens the list, and a tap on a row goes there. The list is on the script screen and on the full-screen prompter too.
- **"Filmed" marks.** A part read from its start to its end while another app records is marked by itself. The circle next to a part sets or removes the mark by hand.
- **Filmed scripts are marked in the library.** The circle next to a script sets the mark. A script read to its end while another app records, or whose sections are all filmed, gets it by itself.
- **Two new remote actions** in Settings → Remote and buttons: the next section, and the start of this section or the previous one. No key has them until you assign one.
- **Choice of microphone** in Settings → Voice following, and on the script screen while a headset or a USB microphone is connected: the phone, USB, a wired or a Bluetooth headset. It can be changed during a session. If the chosen one is unplugged, Android picks another until it is back.
- New permission `MODIFY_AUDIO_SETTINGS`, granted without a question and needed only for a Bluetooth microphone. See [PRIVACY.md](PRIVACY.md).

## 0.22 — 2026-12-12

- **One tap opens the prompter over an app.** The script screen shows the apps themselves, with their icons: tap one, and it opens with the prompter window on top. Before, you picked an app and then pressed a separate button.
- **Any app, not only Instagram, TikTok and the camera.** **Other** lists every app on the phone. The last four you used stay on the script screen, the latest first. **Window only** is a button of its own.
- The script preview fades out at the top; it used to show the cut-off lower halves of the letters of the line above.
- Settings and hints say "over other apps" where they said "over the camera".

## 0.21 — 2026-12-12

- **The lite version downloads speech packs and updates itself.** After the [poll](https://github.com/olerast67/voice-teleprompter-android/discussions/9) the two APKs differ in network access. The full APK keeps the models inside and still has no internet permission. The lite APK gets `INTERNET` and `REQUEST_INSTALL_PACKAGES`: **Download** next to a speech pack installs it in one tap, and **Settings → About → Check for updates** downloads the new lite APK, checks its SHA-256 against the release's `SHA256SUMS.txt` and opens Android's install screen. It connects only to GitHub over HTTPS and only on a tap. The release workflow fails if the full APK requests either permission or the lite one requests anything else. See [PRIVACY.md](PRIVACY.md).
- The settings no longer link to the internet poll.

## 0.20 — 2026-12-12

- **Editing a script no longer changes its text** (#118). A paragraph that started with "1. " or "- " lost the marker after Edit, then Done, a paragraph starting with "# " became a heading, and text such as `<b>`, `[a](b)` or `%%x%%` was cut. Restoring a backup had the same problem. The editor now shows a backslash before the few characters that would be read as markup.
- **A failed save keeps the editor open** (#120). When a script couldn't be written, for example on full storage, the editor closed and the edits were gone after a restart; now the text stays in the editor.
- **About lists every built-in speech model with its license** (#130), the Turkish model included, and links to the licenses of all components.
- Status lines, setting summaries and script stats use commas instead of " · ".
- Tests measure how fast the tracker catches up after a skip and how often it jumps to a wrong place, with a baseline in `docs/tracker-metrics.md` (#80, contributed by @Wasler).

## 0.19 — 2026-12-10

- **Ukrainian interface** (#32, contributed by @weeartsore). On Android 13 and newer it can be picked for Suflyor alone in Settings → About → App language.
- Code cleanup with the Android KTX helpers `toUri`, `isVisible` and `withSave` (#35, @gitaetherlumine-ai).

## 0.18 — 2026-12-08

- **Interface in Simplified Chinese** (#31, contributed by @bananomonkey). Chinese speech already had a speech pack; now the menus can be in Chinese too. On Android 13 and newer it can be picked for Suflyor alone in Settings → About → App language.
- **TalkBack says which option is selected** (#49, @lttrung2001) in the camera app, speech language, mirrored text, microphone source and sample rate groups. The language and speed buttons on the script screen and Assign key are announced as buttons.

## 0.17 — 2026-12-07

- **Interface in Spanish, German, French, Italian, Swedish and Polish** (#22, #23, #24, #25, #27, #33, contributed by @V4LKYR13101). The app now speaks 11 languages; on Android 13 and newer any of them can be picked for Suflyor alone in Settings → About → App language.
- **Mirrored text in the window over the camera** (#57, @V4LKYR13101): "Aa" → Mirrored text switches between off, horizontal, vertical and both, for teleprompter glass. The setting is shared with the full-screen prompter, so if mirroring was on there, the window over the camera opens mirrored too.
- **Each switch in Settings is one TalkBack stop** (#50, @stasgaldanov-ux) that says its name and whether it is on.
- **Tests for the session engine** (#54, @V4LKYR13101): a scripted recognizer checks following the text, re-reading a sentence, pause and resume. While writing them, a recognition result that arrived just before a remote key press could undo the key's move; it no longer does.
- The store description lists all speech and interface languages.

## 0.16 — 2026-12-06

- **Korean interface** (#30, contributed by @baejungsim591). On Android 13 and newer it can be picked for Suflyor alone in Settings → About → App language.
- **English scripts work on phones set to Turkish** (contributed by @hedigrrr1). In Turkish, "i" becomes "İ" in upper case, so English words with an i were dropped from the recognizer's hint list, upper case HTML tags such as `<DIV>` and `<LI>` and DOCX heading styles were missed, and the script language was guessed worse. Case changes in service strings no longer depend on the phone's language.
- **Stop and Start in a row no longer leave the microphone busy** (#43, #44). The new recording waits for the previous one to release the microphone, and a remote key or a tap on a word no longer waits for the recognizer on the main thread.

## 0.15 — 2026-12-06

- **An error while processing the sound no longer closes the app** (#41, contributed by @gitaetherlumine-ai). If the microphone, the session or the recognizer throws on the audio thread, the error goes to the log with its stack trace, the window shows "Audio processing stopped" and the text keeps moving on the timer, the same as when the microphone stops.
- **The library no longer re-reads every script after a save** (#45, @gitaetherlumine-ai): adding, editing or deleting a script changes one entry of the list.
- **An empty library shows Write and Open file** (#51, @gitaetherlumine-ai) instead of "Nothing found", which now appears only for a search without results.
- **Camera app buttons wrap to a second line** on narrow screens (#52, @gitaetherlumine-ai); before, the last one was cut off.
- Code cleanup after lint (#34, #36, @gitaetherlumine-ai). The Russian README lists Arabic among the speech packs (#37, @iyazici00).

## 0.14 — 2026-12-05

- **Restoring the same backup twice no longer duplicates scripts** (#42, contributed by @d4tam05h-alt). A script whose title and text match one already in the library is skipped; a script with the same title and different text is kept. The message after restoring counts duplicates and scripts that couldn't be saved separately.

## 0.13 — 2026-12-05

- **Help the project** moved from Settings → About to its own item on the main Settings screen, with a heart icon: the poll on internet access, a phone report with the model and Android version filled in, translations, open tasks and donations. The links open in the browser; the app still has no internet permission.

## 0.12 — 2026-12-05

- **Window width sideways.** With the phone turned to landscape the window over the camera took 46% of the screen, so long lines broke after two or three words. Now its width goes from 28% to 100%: "Aa" → Width right over the camera (in landscape it stands where Lines is in portrait), or Settings → Window over the camera. Portrait and the number of lines don't change.
- **Speech pack: Arabic (Egyptian)**, 253 MB, contributed by @emamm1. Follows Egyptian colloquial Arabic and Modern Standard Arabic; Auto recognizes Arabic letters.
- **Back to start on a remote key** (thanks to @rodolfostanic): Settings → Remote controls and buttons can assign "Back to start" to a key or a remote button, next to pause and line back or forward.
- **Landscape on phones** (thanks to @rodolfostanic): the script screen puts the text on the left and the controls on the right, and the bottom sheets (View, Speech, Speed, Add script) scroll, so their lower options are reachable.
- **Help the project** in Settings → About: a phone report that opens a GitHub form with the phone's model and Android version filled in, links to translations and open tasks, and the poll on internet access. The links open in the browser; the app still has no internet permission.

## 0.11 — 2026-11-04

- **Speech packs: Hebrew, Korean and Chinese.** Hebrew (119 MB) is followed word by word, with or without one-letter prefixes ("ו", "ה", "ב"...), and the line marker stands on the right of right-to-left text. Korean (123 MB) and Chinese (27 MB) recognizers print no spaces, so Suflyor follows them character by character and treats characters that sound alike as a match (Chinese by their Mandarin reading, Korean by the letters of the syllable).
- **Auto** recognizes Hangul, Hebrew and Chinese scripts.
- In Chinese and Korean, word counts, reading time and the timed speed are in words, not characters.

## 0.10 — 2026-11-04

- **Lite version:** `Suflyor-<version>-lite.apk`, about 30 MB instead of 133 MB, without speech models inside. Every language is a speech pack you download once, Russian (23 MB), English (60 MB) and Turkish (6 MB) too; Russian and English packs keep the script-word hints. It comes as a separate pre-release next to each version, so Obtainium keeps installing the full APK, and both versions install over each other with your scripts.
- In the lite version, the setup card and Settings → Ready to record over the camera include the speech pack; a script whose language has no pack says so.
- Speech languages list: built-in languages first, and no repeated name ("Русский · русский").

## 0.9 — 2026-11-04

- **Speech packs: Portuguese, Spanish, German, French, Italian, Dutch and Swedish.** Settings → Voice following → Speech languages: Download opens the pack in the browser (55 to 120 MB), then Install downloaded pack, or open the file with Suflyor from the downloads. The app still has no internet permission; a pack installs only if its SHA-256 is in the list inside the APK. The models are Kroko community models (CC BY-SA); they recognize in steps of 1.28 s, so the text follows about a second later than with Russian, English or Turkish.
- **Auto picks these languages** from the script's function words ("de", "que", "não"; "der", "und"; "het", "och"). An English script with a few foreign names stays English.
- A script in a language whose pack is missing says so in the window and in the language list instead of listening with the wrong model.

## 0.8 — 2026-11-04

- **Turkish** (thanks to @Higgstor): voice following with the seda-v0.2-tiny streaming model (about 7 MB), Turkish word rules (dotted and dotless i, suffixes after an apostrophe, numbers said as words, "şey" and "yani") and a Turkish interface. Auto picks Turkish for a script with Turkish letters.
- **Brazilian Portuguese interface** (issue #7). Voice following in Portuguese needs a speech model and is not there yet; scrolling by sound and by timer work in any language.
- **Install help:** what to do when Play Protect says "App blocked to protect your device" (issue #4).

## 0.7 — 2026-10-27

- **Text margins you can change** (thanks to @Alexandrsv): left and right, in the floating window (Aa → Left / Right) and in the full-screen prompter (View). Useful in landscape and on tablets. Changing the margins now re-wraps the text; before, the right margin had no effect. Very wide margins shrink together so the text never disappears.
- **Full-screen prompter in landscape:** all controls share one row under the text instead of taking about half the height. A new button next to View hides the controls, so the whole screen is text; a small button in the corner brings them back. Remote keys keep working, and errors still show.

## 0.6 — 2026-10-21

- **Letter names in Russian scripts.** Abbreviations written with hyphens, like "Би-ту-би" or "Эй-Ай", are now boosted in the recognizer as one word, and the text follows whether the recognizer prints them glued ("битуби") or apart ("би ту би", "би тубе"). Before, a line like "Это мои Би-ту-би Эй-Ай СааС проекты" could leave the highlight several words behind until the next line. Ordinary hyphenated words ("кто-то", "из-за") are not affected.
- **Names heard with reduced vowels.** Unstressed о/а and е/и in long words count as close: a name written "Олераст" and heard as "алираст" now moves the text.
- **Bug reports without a GitHub account:** a form on olerast.com, linked from the README, the website and the issue chooser.

## 0.5 — 2026-09-29

- **Scrolling by sound.** A third scroll mode next to voice and timer: the text moves at the set speed while you talk and waits while you're quiet. It needs no speech model, so it works for a script in any language.
- **Full-screen prompter** (the rehearsal screen): text up to 80 sp, remote keys, and a mirror for teleprompter glass, all under the View button.
- **Scripts:** share a script's text, duplicate it, save every script to a zip of Markdown files and restore such a zip. The editor counts words and the length of the take as you type.
- **Errors are visible.** When the recognizer fails to load or the microphone stops, the window turns red and says why instead of showing "listening". A microphone that stops is reopened (three tries with growing pauses); if that fails, the text keeps moving at the set speed and the chosen mode stays for the next session.
- **Crash report:** a crash or a freeze leaves one report in the app's private folder, without recognized phrases, app names or script titles; the log screen offers to share or delete it. Errors in the log now include a few stack frames.
- **Memory and battery:** the speech model is freed 2.5 minutes after a session and when Android is short of memory; recognition no longer runs while paused, on the timer or when the microphone gives only silence.
- **Fixes:** turning "boost script words" on or off takes effect at once, not after a language change. Scripts are written atomically, so a full storage or a killed app can't leave half a file; an unreadable file is set aside as .broken instead of stopping the library from loading. The floating window uses a cut-out mode that exists on Android 10.
- **About:** links to the website, the source code, bug reports and donations, and the license.
- **Settings in their place.** Settings are now a short list of topics, each on its own page. What you change while filming is where you film: the Aa button in the floating window opens text size, lines, background and speed right over the camera; View on the full-screen prompter holds text size, mirror and speed; the script screen has the speech language and the speed; the ⋮ menu of the script list saves and restores backups.
- **Speech language per script.** Each script can have its own language; the one in Settings is the default for the rest.
- **Mirror** can flip left to right, upside down or both, to match the rig.

## 0.4 — 2026-09-26

First public version. Suflyor now works in English as well as Russian; everything from 0.3 below is included.

- **English interface.** The app follows the phone's language; on Android 13+ it can be set just for Suflyor. Russian stays as it was.
- **English speech**, on the phone like Russian:
  - a streaming Zipformer model trained on LibriSpeech, next to the Russian one;
  - the speech language is picked from the script's letters, or fixed in Settings; opening a script in the other language swaps the model;
  - English-aware following: contractions and curly apostrophes, numbers written as digits but said as words, abbreviations (Mr., Dr., e.g.), acronyms spelled out (A I, C E O), fillers (um, uh), and "the" is no longer taken for the start of "then".
- **Built-in sample script** in the phone's language, with its bold text fixed.
- **Log** lines are English in every language, so they can go straight into bug reports.
- **Accessibility:** the floating window's pause button announces Pause or Resume, and the text size buttons have labels.

## 0.3 — 2026-09-25

Not published; these changes ship in 0.4.

- **Floating prompter over any app** — Instagram, TikTok, the camera:
  - it follows your voice while that app records video;
  - the text starts right under the front camera;
  - lock mode lets touches pass through to the camera buttons;
  - for landscape recording the text turns towards the lens.
- **Voice following**, offline Russian speech recognition (sherpa-onnx):
  - searches the whole script, and rare words count more than common ones;
  - finds a neighbouring line after about two words, a far jump after three or four;
  - stays put in pauses and when you talk off script.
- **Quick Settings tile** starts the prompter over whatever app is open.
- **Remote controls**: volume keys, Bluetooth selfie remotes, rings, clickers and keyboards. Keys can be reassigned.
- **Script library**:
  - import of TXT (UTF-8, UTF-16, Windows-1251, KOI8-R), Markdown and Obsidian, DOCX, ODT, RTF, HTML and PDF;
  - share-to and open-with from other apps;
  - a simple editor with `**emphasis**`, `# headings` and `[notes that are not read]`.
- **Rehearsal** mode and timed scrolling with a 3-2-1 countdown.
- **Private by design**:
  - no `INTERNET` permission, analytics or ads;
  - the accessibility service works only during a session and can't read the screen;
  - scripts are excluded from cloud backup, and release builds don't copy the journal to the system log.
- **Hardened importers**: limits against zip bombs, XML entity tricks and oversized files; DOCX tracked changes and Strict OOXML; RTF font code pages.
- **Signed releases** built by GitHub Actions, with SHA-256 checksums and build provenance attestations.
