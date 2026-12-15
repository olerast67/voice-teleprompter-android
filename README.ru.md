<p align="center">
  <img src="docs/images/banner-ru.png" alt="Суфлёр: телесуфлёр для Android, который слышит голос" width="100%">
</p>

<h1 align="center">Суфлёр: телесуфлёр для Android, который слышит голос</h1>

<p align="center">
  <a href="https://github.com/olerast67/voice-teleprompter-android/releases/latest"><img alt="Последняя версия" src="https://img.shields.io/github/v/release/olerast67/voice-teleprompter-android?style=flat-square&color=FFB020&label=версия"></a>
  <a href="https://github.com/olerast67/voice-teleprompter-android/releases"><img alt="Скачивания" src="https://img.shields.io/github/downloads/olerast67/voice-teleprompter-android/total?style=flat-square&color=46D778&label=скачивания"></a>
  <a href="LICENSE"><img alt="Лицензия GPL-3.0" src="https://img.shields.io/badge/лицензия-GPL--3.0-blue?style=flat-square"></a>
</p>

<p align="center"><a href="README.md">English</a>, <b>Русский</b>, <a href="https://olerast67.github.io/voice-teleprompter-android/ru/">Сайт</a></p>

**Суфлёр**: бесплатный телесуфлёр для Android с открытым кодом, который следит за голосом. Он висит поверх Instagram, TikTok или камеры и прокручивает сценарий, пока ты говоришь. Запнулся и начал фразу заново, текст вернётся за тобой; пропустил абзац, догонит. Речь распознаётся на телефоне, интернет для этого не нужен.

<p align="center">
  <img src="docs/images/screens-ru.png" alt="Библиотека, сценарий, редактор и настройки слежения за голосом" width="100%">
</p>

## Скачать

| | Размер | |
|---|---|---|
| [**Суфлёр**](https://github.com/olerast67/voice-teleprompter-android/releases/latest) `Suflyor-<версия>-online.apk` | 30 МБ | Скачивает пакет речи твоего языка в одно касание, сам ставит обновления и принимает сценарии из Телеграма. |
| [**Суфлёр Offline**](https://github.com/olerast67/voice-teleprompter-android/releases/latest) `Suflyor-<версия>-offline.apk` | 133 МБ | Русский, английский и турецкий внутри, разрешения на интернет нет. Обновляется вручную или через [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/olerast67/voice-teleprompter-android). |

Это одно приложение с одним ключом подписи, поэтому любое ставится поверх другого, и сценарии сохраняются. Нужен Android 10 или новее на 64-битном ARM-телефоне.

## Что умеет

Суфлёр следит за речью на 14 языках: русском, английском и турецком, а португальский, испанский, немецкий, французский, итальянский, нидерландский, шведский, иврит, корейский, китайский и арабский ставятся [пакетами речи](docs/speech-models.md). Язык выбирается по тексту сценария. В паузах и когда говоришь не по тексту, он стоит на месте.

Окно висит прямо под фронтальной камерой, пока Instagram, TikTok или любое другое приложение пишет видео, и Суфлёр продолжает тебя слышать. В режиме блокировки касания проходят к кнопкам камеры, а в горизонтальной съёмке окно встаёт рядом с объективом.

Кнопки громкости, Bluetooth-пульты для селфи, кольца и клавиатуры ставят текст на паузу и двигают его по строке. Заголовки делят сценарий на части, между ними можно прыгать, а часть, дочитанная до конца под запись камеры, получает отметку «снято». Если голосом не хочется, есть прокрутка с заданной скоростью и отсчётом 3-2-1.

Сценарии открываются из TXT, Markdown, DOCX, ODT, RTF, HTML, PDF, SRT и WebVTT, из буфера обмена, через «Поделиться» в любом приложении и из Телеграма.

## Сценарии из Телеграма

<img src="docs/images/telegram.png" alt="Сценарий, отправленный @suflyorbot, и ответ бота, что он на телефоне" width="270" align="right">

Пришли или перешли текст или файл боту [@suflyorbot](https://t.me/suflyorbot), и он появится в библиотеке Суфлёра, когда откроешь приложение. Подключается один раз в Настройки → Телеграм. Сервер хранит сценарий, только пока его не заберут твои телефоны, и не дольше 7 дней. Что именно он хранит, написано в [PRIVACY.md](PRIVACY.md#сценарии-из-телеграма), его код лежит в [server/](server/).

<br clear="right">

## Установка

Скачай APK и открой его. В Суфлёре разреши микрофон и включи службу спецвозможностей «Суфлёр: окно поверх и голос», карточка настройки в библиотеке проведёт через оба шага. На Android 13 и новее переключатель сначала серый: открой Настройки → Приложения → Суфлёр → ⋮ → Разрешить ограниченные настройки и включи службу снова.

<details>
<summary>Android пишет, что разработчик не проверен</summary>

С 2027 года телефоны с сервисами Google ставят приложения от [непроверенных разработчиков](https://developer.android.com/developer-verification) только после разовой настройки. Включи режим разработчика (семь касаний по «Номеру сборки» в разделе «О телефоне»), там включи «Разрешить приложения от непроверенных разработчиков» и подтверди. Android один раз попросит перезагрузиться и подождать сутки; потом открой настройку снова, выбери «Бессрочно» и нажми «Всё равно установить» у APK. Установка с компьютера через `adb install` ждать не требует.
</details>

<details>
<summary>Play Protect пишет «Приложение заблокировано для защиты устройства»</summary>

В Индии, Бразилии, Вьетнаме и ещё нескольких странах Play Protect блокирует любое приложение со службой спецвозможностей, если его ставят из браузера или файлового менеджера. Суфлёру служба нужна, чтобы микрофон работал, пока камера пишет. На время установки выключи Play Маркет → профиль → Play Защита → шестерёнка → «Проверять приложения», либо поставь через `adb install` или через [Obtainium](https://github.com/ImranR98/Obtainium).
</details>

## Конфиденциальность

Звук превращается в слова на телефоне и никогда не записывается, не хранится и не отправляется. Служба спецвозможностей не может читать экран и работает только во время сессии. Рекламы, аналитики и аккаунтов нет. Суфлёр выходит в сеть, только когда ты скачиваешь пакет речи или обновление, оба с GitHub, и за сценариями из Телеграма, если его подключить. У Суфлёра Offline разрешения на интернет нет. Подробности в [PRIVACY.md](PRIVACY.md).

## Проверенные телефоны

Слышит ли Суфлёр голос, пока камера пишет видео, зависит от прошивки телефона.

| Телефон | Android | Instagram | Samsung Camera | TikTok |
|---|---|---|---|---|
| Samsung Galaxy S24 FE, One UI 6.1.1 | 14 | работает | работает | не проверено |
| Samsung Galaxy S24 Ultra, One UI 9.0 | 17 | работает | работает | работает |

Попробовал на другом телефоне? Пришли [отчёт о телефоне](https://github.com/olerast67/voice-teleprompter-android/issues/new?template=phone_report.yml), «всё работает» тоже полезный ответ.

## Помочь проекту

<p align="center">
  <a href="https://github.com/olerast67/voice-teleprompter-android/issues/new?template=phone_report.yml"><img alt="Проверить на своём телефоне" src="https://img.shields.io/badge/%D0%9F%D1%80%D0%BE%D0%B2%D0%B5%D1%80%D0%B8%D1%82%D1%8C%20%D0%BD%D0%B0%20%D1%81%D0%B2%D0%BE%D1%91%D0%BC%20%D1%82%D0%B5%D0%BB%D0%B5%D1%84%D0%BE%D0%BD%D0%B5-46D778?style=for-the-badge" height="32"></a>
  &nbsp;
  <a href="https://github.com/olerast67/voice-teleprompter-android/labels/translation"><img alt="Перевести приложение" src="https://img.shields.io/badge/%D0%9F%D0%B5%D1%80%D0%B5%D0%B2%D0%B5%D1%81%D1%82%D0%B8%20%D0%BF%D1%80%D0%B8%D0%BB%D0%BE%D0%B6%D0%B5%D0%BD%D0%B8%D0%B5-FFB020?style=for-the-badge" height="32"></a>
  &nbsp;
  <a href="https://github.com/olerast67/voice-teleprompter-android/issues/39"><img alt="Взять задачу" src="https://img.shields.io/badge/%D0%92%D0%B7%D1%8F%D1%82%D1%8C%20%D0%B7%D0%B0%D0%B4%D0%B0%D1%87%D1%83-9F7AEA?style=for-the-badge" height="32"></a>
  &nbsp;
  <a href="https://github.com/olerast67/voice-teleprompter-android/issues/new?template=bug_report.yml"><img alt="Сообщить об ошибке" src="https://img.shields.io/badge/%D0%A1%D0%BE%D0%BE%D0%B1%D1%89%D0%B8%D1%82%D1%8C%20%D0%BE%D0%B1%20%D0%BE%D1%88%D0%B8%D0%B1%D0%BA%D0%B5-FF5A5A?style=for-the-badge" height="32"></a>
</p>

Открытые задачи собраны в [issue #39](https://github.com/olerast67/voice-teleprompter-android/issues/39). Как собрать и перевести приложение и как устроен код, написано в [CONTRIBUTING.md](CONTRIBUTING.md), а об уязвимостях сообщай, как сказано в [SECURITY.md](SECURITY.md). Суфлёр бесплатный, платной версии нет. Если он экономит тебе дубли, можно [задонатить на Boosty](https://boosty.to/olerast/donate) или выбрать способ в [DONATE.md](DONATE.md) ❤️

## Лицензия

[GPL-3.0](LICENSE). Распознавание речи работает на [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), модели и библиотеки перечислены в [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Автор придумал приложение, вёл разработку и проверял его на настоящих телефонах; большую часть кода написал ИИ-ассистент (Claude от Anthropic), и она покрыта юнит-тестами в `app/src/test`.
