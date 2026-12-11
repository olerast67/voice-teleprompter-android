"""Writes the demo library for the store and README screenshots (used by tools/capture-screenshots.ps1).

    python tools/demo_scripts.py <en|ru> <output folder>

One JSON file per script, in the format of data/ScriptRepository. Word counts are left out: the app counts them
itself when it loads the library, so the numbers on the screenshot are the real ones for these texts.
"""
import json
import os
import sys
import time

DEMOS = {
    "en": [
        ("Desk setup on a budget", "Markdown", """
This whole desk cost less than one new monitor, and I will show every part of it.

The top is a kitchen counter from a hardware store. I sanded the edges, put on two coats of oil and left it to dry for a day.

The legs came with an old table. The monitor is second-hand, and the arm that holds it was the most expensive thing here.

The light strip behind the desk is stuck to the wall, so the screen never reflects it. Cables go into a plastic box screwed under the top.

If I did it again, I would drill the cable hole before the oil. Write in the comments what you would change."""),
        ("Pasta in 10 minutes", "DOCX", """
Put the water on first, because everything else is faster than the water.

Slice two cloves of garlic, warm them in olive oil on low heat and take the pan off as soon as they turn golden.

Drain the pasta, but keep half a cup of the water. Pour it into the pan, add the pasta and stir until the sauce gets thick.

Cheese goes in last, with the heat off. That's dinner."""),
        ("Three camera mistakes", "PDF", """
I made all three of these in my first videos.

First, the window behind me. The camera sees the light and turns my face into a shadow. Turn around and let the window light you.

Second, the zoom. Pinching the screen only crops the picture. Take a step closer.

Third, the lens. A phone lives in a pocket, so the glass is always greasy. Wipe it with a shirt before every take, and the haze is gone."""),
        ("Channel intro", "TEXT", """
Hi! On this channel I fix old things and show what went wrong on the way. New video every Friday."""),
        ("Weekend in the mountains", "Markdown", """
We left at six in the morning and still met the first traffic jam before the city ended.

The trail starts behind the last house in the village. The first hour goes through the forest, and it's the steepest part of the day.

Above the trees the wind picks up, so put the jacket on before you feel cold.

At the top there is a small hut with a stove. We made tea, waited for the clouds to pass and got ten minutes of clear view.

The way down took longer than the way up. Take poles, your knees will thank you.

I put the map and the packing list in the description."""),
        ("Answers to your questions", "TEXT", """
You asked what I record with. It's my phone, a cheap clip-on microphone and a lamp.

You asked how long one video takes. Filming is an hour, editing is an evening.

And yes, I read from a prompter. Now you know."""),
    ],
    "ru": [
        ("Рабочий стол из остатков", "Markdown", """
Весь этот стол обошёлся дешевле одного нового монитора, сейчас покажу каждую деталь.

Столешница кухонная, из строительного магазина. Я зашкурил края, покрыл маслом в два слоя и оставил сохнуть на сутки.

Ножки остались от старого стола. Монитор с рук, а кронштейн для него оказался самой дорогой вещью в этом кадре.

Лента подсветки приклеена к стене за столом, поэтому в экране она не отражается. Провода лежат в пластиковом коробе, он прикручен снизу.

Если бы делал заново, просверлил бы отверстие под провода до масла. Напиши в комментариях, что бы поменял ты."""),
        ("Паста за 10 минут", "DOCX", """
Сначала ставим воду, потому что всё остальное готовится быстрее, чем она закипает.

Режем два зубчика чеснока, греем в оливковом масле на слабом огне и снимаем, как только он станет золотистым.

Пасту сливаем, но полстакана воды оставляем. Выливаем её в сковороду, добавляем пасту и мешаем, пока соус не загустеет.

Сыр в самом конце, огонь уже выключен. Ужин готов."""),
        ("Три ошибки при съёмке", "PDF", """
Все три я сделал в своих первых роликах.

Первая: окно за спиной. Камера видит свет, и лицо превращается в тень. Развернись, пусть окно светит на тебя.

Вторая: зум. Когда растягиваешь картинку пальцами, телефон просто обрезает кадр. Подойди на шаг ближе.

Третья: объектив. Телефон живёт в кармане, и стекло всегда жирное. Протри его футболкой перед дублем, и дымка пропадёт."""),
        ("Приветствие для канала", "TEXT", """
Привет! На этом канале я чиню старые вещи и показываю, что пошло не так по дороге. Новое видео каждую пятницу."""),
        ("Выходные в горах", "Markdown", """
Мы выехали в шесть утра и всё равно попали в первую пробку ещё в городе.

Тропа начинается за последним домом в деревне. Первый час идёшь по лесу, и это самый крутой участок за день.

Выше деревьев поднимается ветер, поэтому куртку надевай до того, как замёрзнешь.

Наверху стоит маленький домик с печкой. Мы заварили чай, подождали, пока уйдут облака, и получили десять минут чистого вида.

Вниз шли дольше, чем вверх. Возьми палки, колени скажут спасибо.

Карту и список вещей оставил в описании."""),
        ("Ответы на вопросы", "TEXT", """
Спрашивали, на что я снимаю. Это телефон, дешёвая петличка и лампа.

Спрашивали, сколько уходит на ролик. Съёмка час, монтаж вечер.

И да, я читаю с суфлёра. Теперь ты знаешь."""),
    ],
}

locale, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)
now = int(time.time() * 1000)
for i, (title, fmt, text) in enumerate(DEMOS[locale]):
    script = {
        "id": f"demo000{i}",
        "title": title,
        "format": fmt,
        # Newest first in the library. Older than the built-in sample, so the sample with the "current" dot is on top
        # and the dot doesn't end up under the + button.
        "createdAt": now - (i + 1) * 86_400_000,
        "updatedAt": now - (i + 1) * 86_400_000,
        "warningCodes": [],
        "paragraphs": [{"text": p.strip(), "kind": "BODY", "em": []} for p in text.strip().split("\n\n")],
    }
    with open(os.path.join(out, script["id"] + ".json"), "w", encoding="utf-8") as f:
        json.dump(script, f, ensure_ascii=False)
print(len(DEMOS[locale]), "demo scripts in", out)
