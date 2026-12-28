"""What the bot says, in Russian, Ukrainian, Spanish and English. Picked by the Telegram language of the person."""

from __future__ import annotations

import html

RU_LANGS = {"ru", "be", "kk"}
CYRILLIC_LANGS = {"ru", "uk"}


def lang_of(user: dict | None) -> str:
    code = ((user or {}).get("language_code") or "").split("-")[0].lower()
    if code in ("uk", "es"):
        return code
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
    return f"{mb:.1f} {'МБ' if cyr else 'MB'}".replace(".", "," if cyr or lang == "es" else ".")


WORDS_PER_MINUTE = 130


def stats(lang: str, words: int) -> str:
    minutes = max(1, round(words / WORDS_PER_MINUTE))
    if lang == "ru":
        return (f"{number(words)} {plural_ru(words, 'слово', 'слова', 'слов')}, "
                f"около {minutes} {plural_ru(minutes, 'минуты', 'минут', 'минут')} чтения")
    if lang == "uk":
        return (f"{number(words)} {plural_ru(words, 'слово', 'слова', 'слів')}, "
                f"близько {minutes} {plural_ru(minutes, 'хвилини', 'хвилин', 'хвилин')} читання")
    if lang == "es":
        return f"{number(words)} {'palabra' if words == 1 else 'palabras'}, alrededor de {minutes} min de lectura"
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
    "es": {
        "welcome": ("Este bot envía guiones a la app de teleprompter Suflyor en tu teléfono.\n\n"
                    "Para conectar el teléfono, abre Suflyor: Ajustes, Telegram, Conectar. Suflyor Offline no tiene esta sección, la versión normal sí. "
                    "Después reenvía aquí mensajes o archivos y aparecerán en Suflyor."),
        "help": ("Envía o reenvía un guion como mensaje o como archivo: docx, odt, rtf, txt, md, html, pdf, srt, vtt. "
                 "Un texto largo que Telegram dividió en varios mensajes se convierte en un solo guion.\n\n"
                 "El guion aparece en Suflyor al abrir la app. Si editas un mensaje aquí, el guion del teléfono "
                 "también se actualiza. Los cambios en Mensajes guardados no llegan al bot.\n\n"
                 "El bot guarda el guion hasta que lo recogen todos los teléfonos conectados, 7 días como máximo.\n\n"
                 "/inbox qué espera al teléfono\n/devices teléfonos conectados\n\n"
                 "Código fuente: github.com/olerast67/voice-teleprompter-android"),
        "not_linked": ("Primero conecta el teléfono: abre Suflyor, Ajustes, Telegram, Conectar. "
                       "Si no tienes Telegram en ese teléfono, verás un código de 6 caracteres; envíalo aquí así: /link CÓDIGO."),
        "linked": "El teléfono «{model}» está conectado. Reenvía aquí tus guiones.",
        "confirm_link": "¿Conectar el teléfono «{model}»? Recibirá todos los guiones que envíes aquí.",
        "confirm_link_more": "Ya conectados: {names}. Conecta solo tu propio teléfono.",
        "btn_link": "Conectar",
        "btn_no": "No",
        "link_declined": "No se ha conectado.",
        "not_opened": "Suflyor no pudo abrir este archivo: {names}",
        "why_too_long": "Tiene más de 300 000 caracteres, demasiado para un guion. Envía la parte que necesitas.",
        "why_no_text": "No contiene texto. Si es un documento escaneado, Suflyor no puede leerlo.",
        "why_pdf_unsupported": "Este teléfono no puede leer el texto de un PDF. Envía un docx o el texto como mensaje.",
        "why_password": "El archivo está protegido con contraseña.",
        "why_unsupported": "Suflyor no puede leer este formato. Envía docx, odt, rtf, txt, md, html, pdf, srt, vtt o un mensaje de texto.",
        "bad_code": "El código no es correcto o ha caducado. Vuelve a tocar Conectar en Suflyor.",
        "link_usage": "Envía el código de Suflyor así: /link 4F7K2Q",
        "too_many_tries": "Demasiados intentos. Espera 10 minutos.",
        "waiting": "Esperando al teléfono",
        "on_phone": "En el teléfono: {names}",
        "still_waiting": "En espera: {names}",
        "cancelled": "Cancelado, no llegará al teléfono.",
        "expired": "El teléfono no recogió este guion en 7 días, así que se ha borrado.",
        "btn_rename": "Cambiar título",
        "btn_cancel": "Cancelar",
        "btn_split": "Dividir",
        "rename_prompt": "Nuevo título para «{title}»:",
        "renamed": "Título: «{title}»",
        "already_taken": "El guion ya está en el teléfono. Cámbialo allí.",
        "file_kind": "archivo {ext}, {size}",
        "unsupported_file": ("Suflyor no puede abrir este archivo. Acepta docx, odt, rtf, txt, md, html, pdf, srt y vtt, "
                             "o envía el texto como mensaje."),
        "file_too_big": "El archivo ocupa más de 20 MB, así que el bot no puede descargarlo.",
        "not_text": "Solo acepto texto y archivos.",
        "queue_full": "Ya hay {n} guiones esperando al teléfono. Abre Suflyor para que los recoja.",
        "server_full": "El servidor del bot no tiene espacio ahora mismo. Inténtalo de nuevo en unas horas.",
        "download_failed": "No se pudo descargar el archivo de Telegram. Prueba a enviarlo otra vez.",
        "empty_text": "Este mensaje no contiene texto.",
        "edit_multi": ("Este guion ya está en el teléfono y se formó con varios mensajes. "
                       "Para actualizarlo, envía de nuevo el texto completo."),
        "edit_sent": "«{title}» actualizado, la nueva versión espera al teléfono.",
        "inbox_empty": "El teléfono lo ha recogido todo, no hay nada en espera.",
        "inbox_head": "Esperando al teléfono:",
        "devices_none": "No hay teléfonos conectados.",
        "devices_head": "Teléfonos conectados:",
        "device_line": "{model}, desde el {date}",
        "btn_unlink": "Desconectar {model}",
        "unlinked": "{model} se ha desconectado.",
        "split_done": "Dividido en {n} {word}.",
        "split_word": ("guion", "guiones", "guiones"),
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
    "es": ("Envía o reenvía un guion como mensaje o como archivo (docx, odt, rtf, txt, md, html, pdf, srt, vtt) "
           "y aparecerá en la app de teleprompter Suflyor en tu teléfono.\n\n"
           "Para conectar el teléfono, abre Suflyor: Ajustes, Telegram, Conectar.\n\n"
           "El bot guarda el guion hasta que lo recogen todos los teléfonos conectados, 7 días como máximo. "
           "Código fuente: github.com/olerast67/voice-teleprompter-android"),
    "en": ("Send or forward a script as a message or a file (docx, odt, rtf, txt, md, html, pdf, srt, vtt), "
           "and it appears in the Suflyor teleprompter app on your phone.\n\n"
           "To connect your phone, open Suflyor: Settings, Telegram, Connect.\n\n"
           "The bot keeps a script until every connected phone takes it, 7 days at most. "
           "Source code: github.com/olerast67/voice-teleprompter-android"),
}
SHORT_DESCRIPTIONS = {
    "ru": "Перешли сюда сценарий, и он откроется в Суфлёре на телефоне.",
    "uk": "Перешли сюди сценарій, і він відкриється в Suflyor на телефоні.",
    "es": "Reenvía aquí un guion y se abrirá en el teleprompter Suflyor de tu teléfono.",
    "en": "Forward a script here and it opens in the Suflyor teleprompter on your phone.",
}

COMMANDS = {
    "ru": [("inbox", "Что ждёт телефона"), ("devices", "Подключённые телефоны"), ("help", "Как пользоваться")],
    "uk": [("inbox", "Що чекає на телефон"), ("devices", "Підключені телефони"), ("help", "Як користуватися")],
    "es": [("inbox", "Qué espera al teléfono"), ("devices", "Teléfonos conectados"), ("help", "Cómo funciona")],
    "en": [("inbox", "What waits for the phone"), ("devices", "Connected phones"), ("help", "How it works")],
}
COMMANDS["ru"].append(("last", "Повторить последний сценарий"))
COMMANDS["en"].append(("last", "Resend the last script"))
COMMANDS["uk"].append(("last", "Повторити останній сценарій"))
COMMANDS["es"].append(("last", "Reenviar el último guion"))
T["ru"].update(remove="Удалить с телефона", missing="Исходное сообщение недоступно", queued="Удаление в очереди")
T["en"].update(remove="Delete from phone", missing="Original message unavailable", queued="Removal queued")
T["uk"].update(remove="Видалити з телефона", missing="Вихідне повідомлення недоступне",
               queued="Видалення в черзі")
T["es"].update(remove="Borrar del teléfono", missing="El mensaje original no está disponible",
               queued="Borrado en cola")


def t(lang: str, key: str, **kw) -> str:
    s = T[lang][key]
    return s.format(**kw) if kw else s
