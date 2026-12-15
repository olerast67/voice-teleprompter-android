"""What the bot says, in Russian and English. Picked by the Telegram language of the person."""

from __future__ import annotations

import html

RU_LANGS = {"ru", "uk", "be", "kk"}


def lang_of(user: dict | None) -> str:
    code = ((user or {}).get("language_code") or "").split("-")[0].lower()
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
    if kb < 1024:
        return f"{number(kb)} {'КБ' if lang == 'ru' else 'KB'}"
    mb = n / 1024 / 1024
    return f"{mb:.1f} {'МБ' if lang == 'ru' else 'MB'}".replace(".", "," if lang == "ru" else ".")


WORDS_PER_MINUTE = 130


def stats(lang: str, words: int) -> str:
    minutes = max(1, round(words / WORDS_PER_MINUTE))
    if lang == "ru":
        return (f"{number(words)} {plural_ru(words, 'слово', 'слова', 'слов')}, "
                f"около {minutes} {plural_ru(minutes, 'минуты', 'минут', 'минут')} чтения")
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
    "en": ("Send or forward a script as a message or a file (docx, odt, rtf, txt, md, html, pdf, srt, vtt), "
           "and it appears in the Suflyor teleprompter app on your phone.\n\n"
           "To connect your phone, open Suflyor: Settings, Telegram, Connect.\n\n"
           "The bot keeps a script until every connected phone takes it, 7 days at most. "
           "Source code: github.com/olerast67/voice-teleprompter-android"),
}
SHORT_DESCRIPTIONS = {
    "ru": "Перешли сюда сценарий, и он откроется в Суфлёре на телефоне.",
    "en": "Forward a script here and it opens in the Suflyor teleprompter on your phone.",
}

COMMANDS = {
    "ru": [("inbox", "Что ждёт телефона"), ("devices", "Подключённые телефоны"), ("help", "Как пользоваться")],
    "en": [("inbox", "What waits for the phone"), ("devices", "Connected phones"), ("help", "How it works")],
}


def t(lang: str, key: str, **kw) -> str:
    s = T[lang][key]
    return s.format(**kw) if kw else s
