"""What the bot says, in Russian, Ukrainian and English. Picked by the Telegram language of the person."""

from __future__ import annotations

import html

RU_LANGS = {"ru", "be", "kk"}
CYRILLIC_LANGS = {"ru", "uk"}


def lang_of(user: dict | None) -> str:
    code = ((user or {}).get("language_code") or "").split("-")[0].lower()
    if code == "uk":
        return "uk"
    return "ru" if code in RU_LANGS else "en"


def plural_ru(n: int, one: str, few: str, many: str) -> str:
    if n % 10 == 1 and n % 100 != 11:
        return one
    if 2 <= n % 10 <= 4 and not 12 <= n % 100 <= 14:
        return few
    return many


def number(n: int) -> str:
    return f"{n:,}".replace(",", " ")


def size(lang: str, n: int) -> str:
    kb = max(1, round(n / 1024))
    cyr = lang in CYRILLIC_LANGS
    if kb < 1024:
        return f"{number(kb)} {'КБ' if cyr else 'KB'}"
    mb = n / 1024 / 1024
    return f"{mb:.1f} {'МБ' if cyr else 'MB'}".replace(".", "," if cyr else ".")


WORDS_PER_MINUTE = 130


def stats(lang: str, words: int) -> str:
    minutes = max(1, round(words / WORDS_PER_MINUTE))
    if lang == "ru":
        return (f"{number(words)} {plural_ru(words, 'слово', 'слова', 'слов')}, "
                f"около {minutes} {plural_ru(minutes, 'минуты', 'минут', 'минут')} чтения")
    if lang == "uk":
        return (f"{number(words)} {plural_ru(words, 'слово', 'слова', 'слів')}, "
                f"близько {minutes} {plural_ru(minutes, 'хвилини', 'хвилин', 'хвилин')} читання")
    return f"{number(words)} {'word' if words == 1 else 'words'}, about {minutes} min to read"


def esc(s: str) -> str:
    return html.escape(s, quote=False)


T = {
    "ru": {
        "welcome": ("Этот бот передаёт сценарии в приложение Суфлёр на телефоне.\n\n"
                    "Чтобы подключить телефон, открой Суфлёр: Настройки, Телеграм, Подключить. В версии Offline этого раздела нет, он есть в обычной. "
                    "Потом пересылай сюда сообщения или файлы, и они появятся в Суфлёре."),
        "help": ("Пришли или перешли сюда сценарий сообщением или файлом: docx, odt, rtf, txt, md, html, pdf, srt, vtt. "
                 "Длинный текст, который Телеграм разрезал на несколько сообщений, соберётся в один сценарий.\n\n"
                 "Сценарий появится в Суфлёре, когда откроешь приложение. Если поправить сообщение здесь, "
                 "сценарий на телефоне тоже обновится. Правки в Избранном до бота не доходят.\n\n"
                 "Бот хранит сценарий, пока его не заберут все подключённые телефоны, и не дольше 7 дней.\n\n"
                 "/inbox что ждёт телефона\n/devices подключённые телефоны\n\n"
                 "Исходный код: github.com/olerast67/voice-teleprompter-android"),
        "not_linked": ("Сначала подключи телефон: открой Суфлёр, Настройки, Телеграм, Подключить. "
                       "Если Телеграма на телефоне нет, там будет код из 6 знаков, пришли его сюда командой /link КОД."),
        "linked": "Подключён телефон «{model}». Пересылай сюда сценарии.",
        "confirm_link": "Подключить телефон «{model}»? Он будет получать все сценарии, которые ты пришлёшь сюда.",
        "confirm_link_more": "Уже подключены: {names}. Подключай только свой телефон.",
        "btn_link": "Подключить",
        "btn_no": "Нет",
        "link_declined": "Не подключаю.",
        "not_opened": "Суфлёр не смог открыть этот файл: {names}",
        "why_too_long": "В нём больше 300 тысяч знаков, это слишком длинно для сценария. Пришли нужную часть.",
        "why_no_text": "В нём нет текста. Если это скан, Суфлёр его не прочитает.",
        "why_pdf_unsupported": "Этот телефон не умеет читать текст из PDF. Пришли docx или текст сообщением.",
        "why_password": "Файл защищён паролем.",
        "why_unsupported": "Формат файла не подошёл. Пришли docx, odt, rtf, txt, md, html, pdf, srt, vtt или текст сообщением.",
        "bad_code": "Код не подошёл или устарел. Нажми «Подключить» в Суфлёре ещё раз.",
        "link_usage": "Пришли код из Суфлёра так: /link 4F7K2Q",
        "too_many_tries": "Слишком много попыток. Подожди 10 минут.",
        "waiting": "Ждёт телефон",
        "on_phone": "На телефоне: {names}",
        "still_waiting": "Ждёт: {names}",
        "cancelled": "Отменено, на телефон не попадёт.",
        "expired": "Телефон не забрал сценарий за 7 дней, он удалён.",
        "btn_rename": "Переименовать",
        "btn_cancel": "Отменить",
        "btn_split": "Разделить",
        "rename_prompt": "Новое название для «{title}»:",
        "renamed": "Название: «{title}»",
        "already_taken": "Сценарий уже на телефоне. Поменять его можно там.",
        "file_kind": "файл {ext}, {size}",
        "unsupported_file": ("Такой файл Суфлёр не откроет. Подходят docx, odt, rtf, txt, md, html, pdf, srt и vtt, "
                             "или пришли текст сообщением."),
        "file_too_big": "Файл больше 20 МБ, бот не может его скачать.",
        "not_text": "Я принимаю только текст и файлы.",
        "queue_full": "У телефона уже {n} сценариев в очереди. Открой Суфлёр, чтобы он их забрал.",
        "server_full": "На сервере бота сейчас нет места. Попробуй прислать через несколько часов.",
        "download_failed": "Не получилось скачать файл у Телеграма. Попробуй прислать ещё раз.",
        "empty_text": "В сообщении нет текста.",
        "edit_multi": ("Этот сценарий уже на телефоне и собран из нескольких сообщений. "
                       "Чтобы обновить его, пришли текст заново целиком."),
        "edit_sent": "Обновил «{title}», новая версия ждёт телефон.",
        "inbox_empty": "Телефон всё забрал, в очереди пусто.",
        "inbox_head": "Ждут телефона:",
        "devices_none": "Подключённых телефонов нет.",
        "devices_head": "Подключённые телефоны:",
        "device_line": "{model}, с {date}",
        "btn_unlink": "Отключить {model}",
        "unlinked": "{model} отключён.",
        "split_done": "Разделил на {n} {word}.",
        "split_word": ("сценарий", "сценария", "сценариев"),
    },
    "uk": {
        "welcome": ("Цей бот передає сценарії в застосунок Suflyor на телефоні.\n\n"
                    "Щоб підключити телефон, відкрий Suflyor: Налаштування, Telegram, Підключити. У версії Offline цього розділу немає, він є у звичайній версії. "
                    "Потім пересилай сюди повідомлення або файли, і вони з'являться в Suflyor."),
        "help": ("Надішли або перешли сюди сценарій повідомленням чи файлом: docx, odt, rtf, txt, md, html, pdf, srt, vtt. "
                 "Довгий текст, який Telegram розрізав на кілька повідомлень, збереться в один сценарій.\n\n"
                 "Сценарій з'явиться в Suflyor, коли відкриєш застосунок. Якщо виправити повідомлення тут, "
                 "сценарій на телефоні теж оновиться. Правки в Збереженому до бота не доходять.\n\n"
                 "Бот зберігає сценарій, доки його не заберуть усі підключені телефони, та не довше 7 днів.\n\n"
                 "/inbox що чекає на телефон\n/devices підключені телефони\n\n"
                 "Вихідний код: github.com/olerast67/voice-teleprompter-android"),
        "not_linked": ("Спочатку підключи телефон: відкрий Suflyor, Налаштування, Telegram, Підключити. "
                       "Якщо Telegram на телефоні немає, там буде код із 6 символів, надішли його сюди командою /link КОД."),
        "linked": "Підключено телефон «{model}». Пересилай сюди сценарії.",
        "confirm_link": "Підключити телефон «{model}»? Він отримуватиме всі сценарії, які ти надішлеш сюди.",
        "confirm_link_more": "Уже підключені: {names}. Підключай лише свій телефон.",
        "btn_link": "Підключити",
        "btn_no": "Ні",
        "link_declined": "Не підключаю.",
        "not_opened": "Suflyor не зміг відкрити цей файл: {names}",
        "why_too_long": "У ньому понад 300 тисяч символів, це занадто довго для сценарію. Надішли потрібну частину.",
        "why_no_text": "У ньому немає тексту. Якщо це скан, Suflyor його не прочитає.",
        "why_pdf_unsupported": "Цей телефон не вміє читати текст із PDF. Надішли docx або текст повідомленням.",
        "why_password": "Файл захищено паролем.",
        "why_unsupported": "Формат файлу не підійшов. Надішли docx, odt, rtf, txt, md, html, pdf, srt, vtt або текст повідомленням.",
        "bad_code": "Код не підійшов або застарів. Натисни «Підключити» в Suflyor ще раз.",
        "link_usage": "Надішли код із Suflyor так: /link 4F7K2Q",
        "too_many_tries": "Забагато спроб. Зачекай 10 хвилин.",
        "waiting": "Чекає на телефон",
        "on_phone": "На телефоні: {names}",
        "still_waiting": "Чекає: {names}",
        "cancelled": "Скасовано, на телефон не потрапить.",
        "expired": "Телефон не забрав сценарій за 7 днів, його видалено.",
        "btn_rename": "Перейменувати",
        "btn_cancel": "Скасувати",
        "btn_split": "Розділити",
        "rename_prompt": "Нова назва для «{title}»:",
        "renamed": "Назва: «{title}»",
        "already_taken": "Сценарій уже на телефоні. Змінити його можна там.",
        "file_kind": "файл {ext}, {size}",
        "unsupported_file": ("Такий файл Suflyor не відкриє. Підходять docx, odt, rtf, txt, md, html, pdf, srt і vtt, "
                             "або надішли текст повідомленням."),
        "file_too_big": "Файл більший за 20 МБ, бот не може його завантажити.",
        "not_text": "Я приймаю лише текст і файли.",
        "queue_full": "У телефону вже {n} сценаріїв у черзі. Відкрий Suflyor, щоб він їх забрав.",
        "server_full": "На сервері бота зараз немає місця. Спробуй надіслати за кілька годин.",
        "download_failed": "Не вдалося завантажити файл із Telegram. Спробуй надіслати ще раз.",
        "empty_text": "У повідомленні немає тексту.",
        "edit_multi": ("Цей сценарій уже на телефоні та зібраний із кількох повідомлень. "
                       "Щоб оновити його, надішли текст заново повністю."),
        "edit_sent": "Оновив «{title}», нова версія чекає на телефон.",
        "inbox_empty": "Телефон усе забрав, у черзі порожньо.",
        "inbox_head": "Чекають на телефон:",
        "devices_none": "Підключених телефонів немає.",
        "devices_head": "Підключені телефони:",
        "device_line": "{model}, з {date}",
        "btn_unlink": "Відключити {model}",
        "unlinked": "{model} відключено.",
        "split_done": "Розділив на {n} {word}.",
        "split_word": ("сценарій", "сценарії", "сценаріїв"),
    },
    "en": {
        "welcome": ("This bot sends scripts to the Suflyor teleprompter app on your phone.\n\n"
                    "To connect your phone, open Suflyor: Settings, Telegram, Connect. Suflyor Offline doesn't have this section, the regular version does. "
                    "Then forward messages or files here, and they appear in Suflyor."),
        "help": ("Send or forward a script as a message or a file: docx, odt, rtf, txt, md, html, pdf, srt, vtt. "
                 "A long text that Telegram cut into several messages becomes one script.\n\n"
                 "The script appears in Suflyor when you open the app. If you edit a message here, the script on the "
                 "phone is updated too. Edits in Saved Messages don't reach the bot.\n\n"
                 "The bot keeps a script until every connected phone takes it, 7 days at most.\n\n"
                 "/inbox what waits for the phone\n/devices connected phones\n\n"
                 "Source code: github.com/olerast67/voice-teleprompter-android"),
        "not_linked": ("Connect your phone first: open Suflyor, Settings, Telegram, Connect. "
                       "If Telegram isn't on that phone, it shows a 6-character code; send it here as /link CODE."),
        "linked": "Phone “{model}” is connected. Forward your scripts here.",
        "confirm_link": "Connect the phone “{model}”? It will get every script you send here.",
        "confirm_link_more": "Already connected: {names}. Connect only your own phone.",
        "btn_link": "Connect",
        "btn_no": "No",
        "link_declined": "Not connected.",
        "not_opened": "Suflyor couldn't open this file: {names}",
        "why_too_long": "It has more than 300,000 characters, too long for a script. Send the part you need.",
        "why_no_text": "It has no text. If it's a scan, Suflyor can't read it.",
        "why_pdf_unsupported": "This phone can't read text from PDF. Send a docx or the text as a message.",
        "why_password": "The file is protected with a password.",
        "why_unsupported": "Suflyor can't read this format. Send docx, odt, rtf, txt, md, html, pdf, srt, vtt or a text message.",
        "bad_code": "The code is wrong or expired. Tap Connect in Suflyor again.",
        "link_usage": "Send the code from Suflyor like this: /link 4F7K2Q",
        "too_many_tries": "Too many tries. Wait 10 minutes.",
        "waiting": "Waiting for the phone",
        "on_phone": "On the phone: {names}",
        "still_waiting": "Waiting: {names}",
        "cancelled": "Cancelled, it won't reach the phone.",
        "expired": "The phone didn't take this script in 7 days, so it was deleted.",
        "btn_rename": "Rename",
        "btn_cancel": "Cancel",
        "btn_split": "Split",
        "rename_prompt": "New title for “{title}”:",
        "renamed": "Title: “{title}”",
        "already_taken": "The script is already on the phone. Change it there.",
        "file_kind": "{ext} file, {size}",
        "unsupported_file": ("Suflyor can't open this file. It takes docx, odt, rtf, txt, md, html, pdf, srt and vtt, "
                             "or send the text as a message."),
        "file_too_big": "The file is larger than 20 MB, so the bot can't download it.",
        "not_text": "I take only text and files.",
        "queue_full": "{n} scripts are already waiting for the phone. Open Suflyor so it takes them.",
        "server_full": "The bot's server has no room right now. Try again in a few hours.",
        "download_failed": "Couldn't download the file from Telegram. Try sending it again.",
        "empty_text": "There is no text in this message.",
        "edit_multi": ("This script is already on the phone and was built from several messages. "
                       "To update it, send the whole text again."),
        "edit_sent": "Updated “{title}”, the new version waits for the phone.",
        "inbox_empty": "The phone took everything, nothing is waiting.",
        "inbox_head": "Waiting for the phone:",
        "devices_none": "No phones are connected.",
        "devices_head": "Connected phones:",
        "device_line": "{model}, since {date}",
        "btn_unlink": "Disconnect {model}",
        "unlinked": "{model} is disconnected.",
        "split_done": "Split into {n} {word}.",
        "split_word": ("script", "scripts", "scripts"),
    },
}

# The bot's profile in Telegram: the description shows in an empty chat before /start, the short one on the profile.
DESCRIPTIONS = {
    "ru": ("Пришли или перешли сюда сценарий сообщением или файлом (docx, odt, rtf, txt, md, html, pdf, srt, vtt), "
           "и он появится в приложении Суфлёр на телефоне.\n\n"
           "Чтобы подключить телефон, открой Суфлёр: Настройки, Телеграм, Подключить.\n\n"
           "Бот хранит сценарий, пока его не заберут все подключённые телефоны, и не дольше 7 дней. "
           "Исходный код: github.com/olerast67/voice-teleprompter-android"),
    "uk": ("Надішли або перешли сюди сценарій повідомленням чи файлом (docx, odt, rtf, txt, md, html, pdf, srt, vtt), "
           "і він з'явиться в застосунку Suflyor на телефоні.\n\n"
           "Щоб підключити телефон, відкрий Suflyor: Налаштування, Telegram, Підключити.\n\n"
           "Бот зберігає сценарій, доки його не заберуть усі підключені телефони, та не довше 7 днів. "
           "Вихідний код: github.com/olerast67/voice-teleprompter-android"),
    "en": ("Send or forward a script as a message or a file (docx, odt, rtf, txt, md, html, pdf, srt, vtt), "
           "and it appears in the Suflyor teleprompter app on your phone.\n\n"
           "To connect your phone, open Suflyor: Settings, Telegram, Connect.\n\n"
           "The bot keeps a script until every connected phone takes it, 7 days at most. "
           "Source code: github.com/olerast67/voice-teleprompter-android"),
}
SHORT_DESCRIPTIONS = {
    "ru": "Перешли сюда сценарий, и он откроется в Суфлёре на телефоне.",
    "uk": "Перешли сюди сценарій, і він відкриється в Suflyor на телефоні.",
    "en": "Forward a script here and it opens in the Suflyor teleprompter on your phone.",
}

COMMANDS = {
    "ru": [("inbox", "Что ждёт телефона"), ("devices", "Подключённые телефоны"), ("help", "Как пользоваться")],
    "uk": [("inbox", "Що чекає на телефон"), ("devices", "Підключені телефони"), ("help", "Як користуватися")],
    "en": [("inbox", "What waits for the phone"), ("devices", "Connected phones"), ("help", "How it works")],
}
COMMANDS["ru"].append(("last", "Повторить последний сценарий"))
COMMANDS["en"].append(("last", "Resend the last script"))
COMMANDS["uk"].append(("last", "Повторити останній сценарій"))
T["ru"].update(remove="Удалить с телефона", missing="Исходное сообщение недоступно", queued="Удаление в очереди")
T["en"].update(remove="Delete from phone", missing="Original message unavailable", queued="Removal queued")
T["uk"].update(remove="Видалити з телефона", missing="Вихідне повідомлення недоступне",
               queued="Видалення в черзі")


def t(lang: str, key: str, **kw) -> str:
    s = T[lang][key]
    return s.format(**kw) if kw else s
