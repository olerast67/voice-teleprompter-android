# Releasing

How the maintainer publishes Suflyor. Users don't need any of this.

## One-time setup

1. **Back up the signing key.** The key is `suflyor-release.jks` plus `keystore.properties` with its passwords, stored outside the repository, in a separate folder on your computer. Keep two copies away from this computer: a password manager and an offline drive. **If the key is lost, installed apps can never be updated**. Users would have to uninstall and lose their scripts. The same key is needed for Google developer verification.
2. **Hide your email in commits.** In GitHub → Settings → Emails, turn on *Keep my email addresses private* and copy the `…@users.noreply.github.com` address. Then run:
   ```bash
   git config user.email "ID+USERNAME@users.noreply.github.com"
   # Rewrites the author of every local commit. Do this only before the first push.
   git rebase --root --exec "git commit --amend --reset-author --no-edit"
   ```
3. **Take the screenshots** (see [Screenshots](#screenshots)): README.md shows `docs/images/screens.png`, README.ru.md shows `docs/images/screens-ru.png`.
4. **Fill in the donation links** in `DONATE.md` and `.github/FUNDING.yml` (see [Donations](#donations)): links, and wallet addresses if you use crypto, or delete the rows you don't need. Until no placeholder is left, release notes leave out the donate line.
5. **Create the repository** on GitHub as **private** and empty: no README, license or .gitignore, because they are already here. Then push:
   ```bash
   git remote add origin https://github.com/USERNAME/voice-teleprompter-android.git
   git push -u origin main
   ```
6. **Run the setup script.** It fills in the repository links, stores the signing key as Actions secrets and sets the description and topics:
   ```powershell
   .\tools\github-setup.ps1 -Repo USERNAME/voice-teleprompter-android
   git add -A ; git commit -m "Point links at the repository" ; git push
   ```
   In **Settings → Actions → General**, set *Workflow permissions* to read-only; the release workflow asks for write access itself.
7. **Check the README on GitHub, then make the repository public:** **Settings → General → Danger Zone → Change visibility**. Run the script once more, `.\tools\github-setup.ps1 -Repo USERNAME/voice-teleprompter-android -SkipSecrets`: private vulnerability reporting and immutable releases can only be switched on for a public repository. Check in **Settings → General → Releases** that *immutable releases* is on. Push the first release tag only after this: build attestations need a public repository.
8. **Upload the banner as the social preview.** Go to **Settings → General → Social preview** and upload `docs/images/banner.png`.

## Each release

What goes where: the README shows only what it takes to understand the app and download it. Details go to the file made for them: changes to `CHANGELOG.md`, data and network to `PRIVACY.md`, building and code to `CONTRIBUTING.md`, verifying to `SECURITY.md`, speech models to `docs/speech-models.md`. A new feature gets a sentence in the README's "What it does" only if it changes what the app is for.


1. In `app/build.gradle.kts`, raise `versionCode` by one and set `versionName`, for example `0.5`. The version is also in `site/index.html` and `site/ru/index.html`, in the text, the file names and `softwareVersion`.
2. Add a `## 0.5 — YYYY-MM-DD` section at the top of `CHANGELOG.md`: the full list of changes. Write the short version too, `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` and `ru-RU/changelogs/<versionCode>.txt`, at most 500 characters each: the English one opens the release notes, followed by the two APKs and a link to the changelog.
3. Run `.\build.ps1` and check the app on the phone with `.\install.ps1`.
4. Commit everything (the new changelog files too), then tag and push:
   ```bash
   git add -A
   git commit -m "Release 0.5"
   git tag v0.5
   git push origin main v0.5
   ```
5. The [Release workflow](.github/workflows/release.yml) then:
   - checks that the tag matches `versionName`;
   - runs the tests;
   - builds and signs both APKs, `Suflyor-<version>-online.apk` and `Suflyor-<version>-offline.apk`;
   - checks the signing certificate, that the offline APK has no `INTERNET` permission and that the online one asks for nothing beyond the offline one's permissions, `INTERNET` and `REQUEST_INSTALL_PACKAGES`;
   - writes one `SHA256SUMS.txt` and a build provenance attestation for each APK;
   - publishes one GitHub release `v<version>` with both APKs and marks it latest.

   The online app finds the update in Settings → About → Check for updates; Obtainium users of the offline APK get it automatically.

If the workflow fails, fix the problem, delete the tag (`git push --delete origin v0.5`, `git tag -d v0.5`) and tag again. Once a release is published with immutable releases on, its tag can't be reused: bump the version instead.

### Building a signed APK locally

`.\build.ps1 -Release` signs with the key named in `keystore.properties` in the project root, which git ignores. Without that file the release APK comes out unsigned. Check the result:

```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The certificate SHA-256 must be `77:F3:94:32:F5:05:FB:B7:8B:85:E7:37:CD:00:21:0A:44:C0:7A:13:2C:AC:FF:81:FE:9D:9D:79:CD:E9:A9:06`.

## Speech packs

The models for all languages except Russian, English and Turkish are not in the APK; for the online APK, those three aren't either. They are zips attached to pre-releases named `speech-packs-<n>` (each pack in the catalog names its release), and the APK accepts only the files whose SHA-256 is in `SpeechPackCatalog.kt`. `speech-packs-1` holds the seven Kroko packs, `speech-packs-2` the Russian, English and Turkish ones, `speech-packs-3` Hebrew, Korean and Chinese, `speech-packs-4` Arabic, `speech-packs-5` the 28 languages of tinyasr.

1. Build the zips and the catalog: `python tools/speech-packs/build.py F:/telepromter-eval/packs` (downloads the pinned Kroko files, checks their SHA-256, writes the zips and rewrites `SpeechPackCatalog.kt`). The same inputs give the same zip, byte for byte.
2. Create the release once and attach the zips:
   ```bash
   gh release create speech-packs-2 --prerelease --latest=false --title "Speech packs 2" --notes-file notes.md F:/telepromter-eval/packs/suflyor-speech-{ru,en,tr}-1.zip
   ```
   Always `--prerelease --latest=false`: a release marked latest would replace the app on the releases/latest link, and Obtainium would offer a release without an APK.
   ```
3. With immutable releases, files of `speech-packs-1` can't be replaced. A new model is a new pack version: raise `PACK_VERSION` in the build script, put the pack in a new `speech-packs-<n>` release (its tag is in the build script), and ship an app update. Installed packs of the old version keep working; the screen offers the new one.

## Online and offline APKs

The release workflow builds `assembleOnline` next to `assembleRelease`: the same code and key, without the `asr-*` assets, with `BuildConfig.BUNDLED_MODELS = false` (every language is a speech pack) and `BuildConfig.NETWORK = true` (speech packs, updates and scripts from Telegram, `src/online/AndroidManifest.xml`). Locally: `./gradlew assembleOnline`, output `app/build/outputs/apk/online/app-online.apk`.

Neither APK is named plain `Suflyor-<version>.apk`, the name of the offline APK up to 0.24: Obtainium, set up on that name, asks once which file to take, so nobody gets the network without choosing it.

Up to 0.24 the online APK was "lite" in separate pre-releases `lite-v<version>`, and the update check of those versions reads only them. The 0.25 release workflow therefore published 0.25 once more as the pre-release `lite-v0.25` with the online APK named `Suflyor-0.25-lite.apk`: 0.24 lite updates to it, and 0.25 reads the new releases. Keep that pre-release: it is the way up for anyone still on 0.24 lite.

## The Telegram bot server

`server/` holds @suflyorbot and the API the online app calls at `suflyor.olerast.com`. Tests: `cd server && python -m pytest` (CI runs them on every push). Deploy from the repository root with `bash server/deploy/deploy.sh`: it uploads `server/` as one release under `/opt/suflyor/releases`, installs the locked dependencies with `--require-hashes`, checks the Caddy config before reloading it and restarts the sandboxed `suflyor-inbox` service. The bot token is set once on the server with `ssh -t artel-vps set-bot-token BOT_TOKEN /etc/suflyor/bot.env`; it never goes through git or chat. Details in [server/README.md](server/README.md).

## Screenshots

With the phone connected over USB:

```powershell
.\build.ps1
.\tools\capture-screenshots.ps1                          # English: library, script, editor, settings
.\tools\capture-screenshots.ps1 -Locale ru               # the same in Russian
.\tools\capture-screenshots.ps1 -Locale en -Manual 5-overlay   # anything on screen now, e.g. the prompter over the camera
python docs\tools\render_screens.py en                   # docs/images/screens.png for README.md
python docs\tools\render_screens.py ru                   # docs/images/screens-ru.png for README.ru.md
```

The status and navigation bars are cropped, so notifications never end up in the pictures. Allow the microphone and turn on the accessibility service of the debug build ("Suflyor dev") first, so the screens show no setup warnings; the script keeps those permissions when it resets the app's data.

## Donations

Choose the channels that work where your bank account is, then fill them into `DONATE.md` and `.github/FUNDING.yml`. Remove the rows you don't use.

- **Only Russian cards:** Boosty (main), CloudTips (quick tips), optionally crypto addresses in `DONATE.md`.
- **Bank account in a country Stripe supports:** GitHub Sponsors (0% fee), Ko-fi (one-off tips), Liberapay, plus Boosty for the Russian audience.

Mention the donate link in each release note (the workflow adds it) and in videos about the app.

## Distribution beyond GitHub

- **Obtainium:** works out of the box. It reads GitHub Releases, and the README has the badge.
- **Google developer verification:** in 2026 it covers only installs from seven app stores in Brazil, Indonesia, Singapore and Thailand; GitHub and Obtainium installs are not checked. From 2027 it applies worldwide on phones with Google services. To spare users the "advanced flow", register in the [Android Developer Console](https://developer.android.com/developer-verification) with full verification (government ID, proof of address in your country of residence, a one-time $25 card payment), then register the package `com.olerast.suflyor` with this key's SHA-256; Google checks key ownership with a small APK signed by it. Use your real country and address: the fee is not refunded if the data is wrong. Until then the README explains the advanced flow.
- **IzzyOnDroid:** takes the APK from GitHub Releases. Its policy rejects apps whose code is largely AI-generated, and the README states honestly how this app was made. Each file is also limited to 30 MB.
- **F-Droid:** builds from source. The prebuilt sherpa-onnx AAR would have to be replaced by a source build of sherpa-onnx.
