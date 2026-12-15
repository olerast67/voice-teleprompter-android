# Privacy

**Suflyor works entirely on your phone.** There are two versions, and they differ only in network access:

- **Suflyor Offline (`Suflyor-<version>-offline.apk`): no network.** It does not request the `INTERNET` permission, so Android does not let it connect anywhere. Speech packs for more languages are downloaded by your browser; the app only reads the file you pick. You can check the permissions in the app's full permission list (Permissions → ⋮ → All permissions), or with `aapt2 dump permissions Suflyor-<version>-offline.apk`. Up to 0.24 this was the full APK, `Suflyor-<version>.apk`.
- **Suflyor (`Suflyor-<version>-online.apk`, called lite up to 0.24): network only for what you turn on.** It adds `INTERNET` and `REQUEST_INSTALL_PACKAGES`. For scheduled inbox checks WorkManager also uses `ACCESS_NETWORK_STATE`, `WAKE_LOCK` and `RECEIVE_BOOT_COMPLETED` to check connectivity, finish work and restore scheduling after restart.
  - **Download** next to a speech pack fetches the pack from this project's GitHub releases;
  - **Settings → About → Check for updates** reads the list of releases from GitHub's API and, when you tap the update, downloads the new online APK and hands it to Android's installer, which asks you to confirm;
  - **Settings → Telegram → Connect** links the app to the Telegram bot [@suflyorbot](https://t.me/suflyorbot), so that scripts you send to the bot come into the library. See [Scripts from Telegram](#scripts-from-telegram) below.

  Background network checks require a linked Telegram account. The app connects only to `github.com`, `api.github.com`, GitHub's two download hosts (`objects.githubusercontent.com`, `release-assets.githubusercontent.com`) and the bot's server `suflyor.olerast.com` over HTTPS and refuses any other address, plain HTTP and certificates added by the user or other apps. It downloads files only from this repository's releases and stops a download that is larger than expected. The requests to GitHub carry no account and no identifiers; GitHub sees your IP address and the app version, as with any download. Voice and logs stay on the phone.
- **Checked downloads, in both versions.** A speech pack is installed only if its SHA-256 is in the list inside the signed APK. An update is installed only if its SHA-256 matches the release's `SHA256SUMS.txt` and the APK is Suflyor itself, newer than the installed version and signed with the same certificate; Android checks the signature once more when it installs.
- **The release workflow checks this on every version:** it fails if the offline APK requests `INTERNET` or `REQUEST_INSTALL_PACKAGES`, or if the online APK requests any permission beyond the offline one's and these five.
- **Microphone.** Audio is used only while the prompter listens: during a session over another app or a rehearsal inside the app. During a session over another app, a notification is shown (on Android 13 and newer only if you allowed notifications; otherwise the session is listed among active apps in Quick Settings). On Android 12 and newer the system also shows its microphone indicator. The speech model built into the app turns the sound into words. Audio is never recorded to a file, stored or sent anywhere.
- **Accessibility service.** It is used only during a prompter session over another app:
  - Android keeps giving the prompter the microphone while another app (Instagram, TikTok, the camera) records video;
  - the floating window is shown;
  - volume and remote-control keys move the text. This is on by default with a preset set of keys, and you can turn it off or reassign the keys in Settings → Remote and buttons.

  It **cannot read screen content** (`canRetrieveWindowContent="false"`). The only thing it notices is the name of the app in front, which goes to the in-app journal. Between sessions it receives no key presses and ignores window events.
- **Display over other apps** (optional). This permission is only a fallback for showing the prompter window when the accessibility service is off. It gives no access to what is on the screen.
- **Change audio settings** (`MODIFY_AUDIO_SETTINGS`, granted without a question). Used only when you choose a Bluetooth microphone: a headset sends its sound over a call link, and the app opens that link for the session.
- **Your scripts** are stored in the app's private storage on the phone and are excluded from cloud backup. They leave the phone only if you share them yourself, or when Android's own phone-to-phone transfer moves your apps to a new device.
- **The log** (Settings → About → Log) keeps technical events in memory, including recognized phrases, so that problems can be diagnosed. It stays there until the app's process ends or you tap Clear, and it leaves the app only if you tap Share or Copy yourself. Release builds don't copy it to the system log. The bundled speech library may still write technical warnings there (for example, about audio resampling), but never your words.
- **Crash report.** If the app crashes or stops responding, it saves one report in its private folder: the error and the last log lines, without recognized phrases, app names or script titles. The log screen shows it; it leaves the phone only if you tap Share, and Delete removes it.
- **No analytics, no ads, no accounts, no tracking.** The app contains no third-party SDKs of this kind.

## Scripts from Telegram

The online APK only, and only after you tap **Connect Telegram** in Settings → Telegram.

- The bot uses message IDs to forward originals into the same chat on `/last`. A removal request stores a command per linked phone for up to seven days. Updated clients remove only copies that still match a local snapshot. Take reviews include script text and remain on the phone until replaced by newer takes or deleted with the script.

- The app asks the server `suflyor.olerast.com` for a token, sending the phone's model name (for example `SM-S721B`). The bot shows that name and asks you to confirm; only then the server links the token to your Telegram chat. It stores the chat id, your @username (or first name, if you have no username), the model name and the SHA-256 of the token. The token itself stays on the phone, in the app's private storage; it isn't moved to a new phone with Android's transfer.
- A script you send to the bot (a message or a file) waits on the server until every connected phone has taken it, 7 days at most, and is deleted then. Telegram delivers messages to bots unencrypted, so the server sees the script while it waits. For 30 days the server keeps which message became which script (message ids and the title), so that an edit of the message can update the script on the phone.
- While linked, the app checks for scripts while open and about every 20 minutes in the background when online. The background check is a switch in Settings → Telegram: on for phones connected from this version, off for phones connected before it. The phone's requests carry its token. The server sees the IP address and keeps it in memory for up to an hour, to limit how many phones one address can connect; it is not written to disk, and the server keeps no access log. Send to Telegram forwards the selected text via the server to your chat. The relay does not archive outgoing scripts.
- **Disconnect** in the bot's /devices deletes the link. **Disconnect** in Settings → Telegram deletes it too when the phone can reach the server; without a connection the phone forgets the token, and the server drops the phone after 90 days without calls. When the last phone of a chat is disconnected, the server deletes the scripts waiting for it and the message ids. Blocking the bot deletes everything the server has about you.
- The server's code is in [server/](server/) of this repository.

Questions: open an issue on GitHub.

---

# Конфиденциальность

**Суфлёр работает целиком на телефоне.** Версий две, и отличаются они только доступом в сеть:

- **Суфлёр Offline (`Suflyor-<версия>-offline.apk`, до 0.24 полная версия): сети нет.** Он не запрашивает разрешение `INTERNET`, поэтому Android не даёт ему никуда подключаться. Пакеты речи для других языков скачивает браузер, а приложение читает только выбранный тобой файл.
- **Суфлёр (`Suflyor-<версия>-online.apk`, до 0.24 назывался лёгкой версией): сеть только для того, что ты включил.** Она добавляет `INTERNET` и `REQUEST_INSTALL_PACKAGES`. Для фоновой проверки Телеграма WorkManager использует ещё три разрешения. `ACCESS_NETWORK_STATE` проверяет доступность сети, `WAKE_LOCK` позволяет закончить проверку, `RECEIVE_BOOT_COMPLETED` восстанавливает расписание после перезапуска телефона.
  - кнопка **«Скачать»** у пакета речи скачивает пакет из релизов проекта на GitHub;
  - **Настройки → О приложении → Проверить обновление** читает список релизов через API GitHub, а когда ты нажимаешь обновление, скачивает новый APK версии online и передаёт его системному установщику, который спрашивает подтверждение;
  - **Настройки → Телеграм → Подключить Телеграм** связывает приложение с ботом [@suflyorbot](https://t.me/suflyorbot), чтобы сценарии, присланные боту, попадали в библиотеку. Подробно в разделе «Сценарии из Телеграма» ниже.

  Фоновая проверка работает только при подключённом Телеграме. Приложение подключается только к `github.com`, `api.github.com`, двум серверам загрузок GitHub (`objects.githubusercontent.com`, `release-assets.githubusercontent.com`) и серверу бота `suflyor.olerast.com` по HTTPS и отказывается от любых других адресов, от обычного HTTP и от сертификатов, добавленных пользователем или другими приложениями. Файлы скачиваются только из релизов этого репозитория, а загрузка больше ожидаемого размера обрывается. В запросах к GitHub нет аккаунта и идентификаторов; GitHub видит IP-адрес и версию приложения, как при любом скачивании. Голос и журнал остаются на телефоне.
- **Проверка скачанного в обеих версиях.** Пакет речи ставится, только если его SHA-256 есть в списке внутри подписанного APK. Обновление ставится, только если его SHA-256 совпадает с `SHA256SUMS.txt` релиза, а сам APK оказался Суфлёром новее установленного и подписан тем же сертификатом; при установке Android проверяет подпись ещё раз.
- **Сборка релиза проверяет это в каждой версии:** она падает, если APK Offline запрашивает `INTERNET` или `REQUEST_INSTALL_PACKAGES` или если APK online запрашивает что-то сверх разрешений Offline и этих пяти.
- **Микрофон** работает только тогда, когда суфлёр слушает: во время сессии поверх другого приложения или репетиции внутри приложения. Во время сессии поверх другого приложения видно уведомление (на Android 13 и новее, если уведомления разрешены; иначе сессия видна в списке активных приложений в шторке). На Android 12 и новее система вдобавок показывает свой индикатор микрофона. Звук превращается в слова встроенной моделью прямо на телефоне. Он не записывается в файлы, не хранится и никуда не отправляется.
- **Служба специальных возможностей** работает только во время сессии поверх другого приложения. Она нужна для трёх вещей:
  - чтобы Android не отнимал микрофон, пока другое приложение снимает видео;
  - чтобы показывать окно поверх других приложений;
  - чтобы кнопки громкости и пульта управляли текстом. Это включено по умолчанию для стандартного набора кнопок; выключить или переназначить их можно в Настройках → «Пульт и кнопки».

  **Содержимое экрана она читать не может.** Она видит только название приложения на экране и пишет его в журнал. Между сессиями она не получает нажатий и не обрабатывает события окон.
- **Показ поверх других окон** (по желанию): запасной способ показать окно суфлёра, если служба специальных возможностей выключена. Доступа к содержимому экрана это разрешение не даёт.
- **Изменение настроек звука** (`MODIFY_AUDIO_SETTINGS`, Android выдаёт без вопроса). Нужно, только если выбран Bluetooth-микрофон: гарнитура передаёт звук по каналу для звонков, и приложение открывает его на время сессии.
- **Сценарии** хранятся в закрытой папке приложения и не попадают в облачную резервную копию. Телефон они покидают, только если ты сам ими поделишься или перенесёшь приложения на новый телефон штатным переносом Android.
- **Журнал** хранится в памяти, в том числе распознанные фразы, пока процесс приложения не завершится или пока ты не нажмёшь «Очистить». Из приложения он уходит, только если ты сам нажмёшь «Поделиться» или «Скопировать». Релизная сборка не копирует журнал в системный лог. Встроенная библиотека распознавания может писать туда технические предупреждения, например о пересчёте частоты звука, но не твои слова.
- **Отчёт о сбое.** Если приложение упало или зависло, оно сохраняет в своей закрытой папке один отчёт: ошибку и последние строки журнала, без распознанных фраз, названий приложений и сценариев. Отчёт виден на экране журнала; с телефона он уходит, только если ты нажмёшь «Отправить отчёт», а «Удалить» его стирает.
- **Аналитики, рекламы, аккаунтов и слежки нет.**

## Сценарии из Телеграма

Только в версии online и только после нажатия **«Подключить Телеграм»** в Настройках → Телеграм.

- По команде `/last` бот пересылает исходные сообщения в тот же чат по их идентификаторам. Команда удаления хранится для каждого подключённого телефона до семи дней. Новая версия удаляет только копии, которые совпадают с сохранённым на телефоне отпечатком. Разборы дублей содержат текст и остаются на телефоне до замены новыми дублями или удаления сценария.

- Приложение получает у сервера `suflyor.olerast.com` токен и отправляет ему модель телефона (например `SM-S721B`). Бот показывает это название и спрашивает подтверждение, и только после него сервер связывает токен с твоим чатом в Телеграме. Сервер хранит id чата, твой @username (или имя, если username нет), модель телефона и SHA-256 токена. Сам токен лежит на телефоне в закрытой папке приложения и при штатном переносе Android на новый телефон не переезжает.
- Сценарий, присланный боту сообщением или файлом, ждёт на сервере, пока его не заберут все подключённые телефоны, но не дольше 7 дней, и после этого удаляется. Телеграм передаёт сообщения ботам без шифрования, поэтому, пока сценарий ждёт, сервер его видит. 30 дней сервер помнит, какое сообщение стало каким сценарием (id сообщений и название), чтобы правка сообщения обновила сценарий на телефоне.
- При подключённом Телеграме приложение проверяет новые сценарии, пока открыто, и примерно раз в 20 минут в фоне при наличии сети. Фоновая проверка включается переключателем в Настройки → Телеграм: у телефонов, подключённых начиная с этой версии, она включена, у подключённых раньше выключена. В запросах телефона есть его токен. Сервер видит IP-адрес и держит его в памяти до часа, чтобы ограничить, сколько телефонов подключается с одного адреса. На диск адрес не пишется, журнала запросов у сервера нет. По команде «Отправить в Телеграм» текст выбранного сценария передаётся через сервер в твой чат. Сервер не хранит копию исходящего текста.
- **«Отключить»** в /devices у бота удаляет связь. **«Отключить»** в Настройках → Телеграм тоже удаляет её, если телефон может достучаться до сервера. Без связи телефон забывает токен, а сервер отключает телефон через 90 дней без обращений. Когда отключается последний телефон чата, сервер удаляет ждущие его сценарии и id сообщений. Блокировка бота удаляет всё, что сервер о тебе знает.
- Код сервера лежит в папке [server/](server/) этого репозитория.
