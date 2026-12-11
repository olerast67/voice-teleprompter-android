"""Renders docs/images/banner.png (English) and docs/images/banner-ru.png (Russian), 1280x640: the README headers and
the site's link previews. The English one is also the GitHub social preview.

    python docs/tools/render_banner.py

Drawn at 2x and downscaled for smooth edges. Fonts: Segoe UI (Windows); pass other TTFs via env vars if needed.
"""
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

S = 2
W, H = 1280 * S, 640 * S
BG = (14, 14, 17)
SURFACE = (23, 23, 27)
TEXT = (242, 242, 244)
MUTED = (161, 161, 170)
DIM = (95, 95, 102)
AMBER = (255, 176, 32)
ON_AMBER = (36, 24, 0)
GREEN = (70, 215, 120)

FONTS = os.environ.get("BANNER_FONTS", r"C:\Windows\Fonts")


def font(name, size):
    return ImageFont.truetype(os.path.join(FONTS, name), size * S)


def rr(draw, box, r, fill):
    draw.rounded_rectangle([v * S for v in box], radius=r * S, fill=fill)


TEXTS = {
    "banner.png": {
        "name": "Suflyor",
        "title": "The teleprompter that listens.",
        "sub": "Floats over Instagram, TikTok and the camera,\nfollows your voice, works fully offline.",
        "fact": "14 speech languages, free and open source",
        "script": ["Hi! Today I'll show you", "how to pick your first", "drone for travel videos", "without overpaying."],
        "status": "listening",
    },
    "banner-ru.png": {
        "name": "Суфлёр",
        "title": "Телесуфлёр, который слышит голос.",
        "sub": "Висит поверх Instagram, TikTok и камеры,\nследит за голосом и работает без интернета.",
        "fact": "14 языков речи, бесплатно, открытый код",
        "script": ["Всем привет! Сегодня", "как выбрать первый дрон", "для съёмки путешествий", "и не переплатить."],
        "status": "слушаю",
    },
}


def render(file, t):
    img = Image.new("RGB", (W, H), BG)

    # Soft amber glow behind the phone.
    glow = Image.new("RGB", (W, H), BG)
    g = ImageDraw.Draw(glow)
    g.ellipse([820 * S, 40 * S, 1260 * S, 600 * S], fill=(90, 60, 10))
    glow = glow.filter(ImageFilter.GaussianBlur(120 * S))
    img = Image.blend(img, glow, 0.55)
    d = ImageDraw.Draw(img)

    # ---- left: icon, name, tagline, one fact ----
    rr(d, (96, 150, 176, 230), 22, AMBER)
    d.ellipse([130 * S, 162 * S, 142 * S, 174 * S], fill=ON_AMBER)
    rr(d, (114, 184, 158, 192), 4, ON_AMBER)
    rr(d, (114, 198, 150, 206), 4, ON_AMBER)
    rr(d, (114, 212, 138, 220), 4, (110, 85, 30))

    d.text((196 * S, 138 * S), t["name"], font=font("seguisb.ttf", 76), fill=TEXT)
    d.text((98 * S, 258 * S), t["title"], font=font("seguisb.ttf", 34), fill=TEXT)
    d.text(
        (98 * S, 310 * S),
        t["sub"],
        font=font("segoeui.ttf", 24), fill=MUTED, spacing=8 * S,
    )

    # One fact the tagline doesn't already say, as a plain line: no row of feature chips.
    d.text((98 * S, 420 * S), t["fact"], font=font("seguisb.ttf", 21), fill=AMBER)

    # ---- right: phone with the prompter hanging from the top edge ----
    px, py, pw, ph = 890, 40, 290, 580
    rr(d, (px - 10, py - 10, px + pw + 10, py + ph + 10), 50, (42, 42, 48))
    rr(d, (px, py, px + pw, py + ph), 42, (48, 56, 64))
    # camera scene
    rr(d, (px, py + 250, px + pw, py + ph), 42, (58, 66, 74))
    d.ellipse([(px + 95) * S, (py + 250) * S, (px + 195) * S, (py + 360) * S], fill=(88, 97, 106))
    rr(d, (px + 70, py + 350, px + 220, py + ph), 60, (88, 97, 106))
    # overlay panel
    panel_bottom = py + 250
    d.rounded_rectangle([px * S, py * S, (px + pw) * S, panel_bottom * S], radius=42 * S, fill=(10, 10, 12))
    d.ellipse([(px + pw / 2 - 7) * S, (py + 12) * S, (px + pw / 2 + 7) * S, (py + 26) * S], fill=(0, 0, 0))
    tf = font("segoeui.ttf", 21)
    lines = [(line, DIM if i == 0 else TEXT) for i, line in enumerate(t["script"])]
    ly = py + 44
    for i, (line, col) in enumerate(lines):
        if i == 1:
            rr(d, (px + 14, ly + 6, px + 18, ly + 28), 2, AMBER)
        d.text(((px + 26) * S, ly * S), line, font=tf, fill=col)
        ly += 34
    # controls row
    cy = panel_bottom - 40
    d.ellipse([(px + 22) * S, (cy + 8) * S, (px + 30) * S, (cy + 16) * S], fill=GREEN)
    d.text(((px + 38) * S, (cy + 1) * S), t["status"], font=font("segoeui.ttf", 14), fill=MUTED)
    def icon(kind, cx, cy_):
        c = [v * S for v in (cx, cy_)]
        if kind == "up":
            d.polygon([(c[0] - 7 * S, c[1] + 5 * S), (c[0] + 7 * S, c[1] + 5 * S), (c[0], c[1] - 6 * S)], fill=TEXT)
        elif kind == "down":
            d.polygon([(c[0] - 7 * S, c[1] - 5 * S), (c[0] + 7 * S, c[1] - 5 * S), (c[0], c[1] + 6 * S)], fill=TEXT)
        elif kind == "pause":
            d.rectangle([c[0] - 6 * S, c[1] - 7 * S, c[0] - 2 * S, c[1] + 7 * S], fill=TEXT)
            d.rectangle([c[0] + 2 * S, c[1] - 7 * S, c[0] + 6 * S, c[1] + 7 * S], fill=TEXT)
        elif kind == "close":
            d.line([c[0] - 6 * S, c[1] - 6 * S, c[0] + 6 * S, c[1] + 6 * S], fill=TEXT, width=3 * S)
            d.line([c[0] - 6 * S, c[1] + 6 * S, c[0] + 6 * S, c[1] - 6 * S], fill=TEXT, width=3 * S)


    for k, kind in enumerate(["up", "pause", "down", "close"]):
        icon(kind, px + 160 + k * 34, cy + 12)
    rr(d, (px + pw / 2 - 18, panel_bottom - 12, px + pw / 2 + 18, panel_bottom - 8), 2, (120, 120, 126))
    # record button
    d.ellipse([(px + pw / 2 - 30) * S, (py + ph - 86) * S, (px + pw / 2 + 30) * S, (py + ph - 26) * S], outline=(255, 255, 255), width=5 * S)
    d.ellipse([(px + pw / 2 - 20) * S, (py + ph - 76) * S, (px + pw / 2 + 20) * S, (py + ph - 36) * S], fill=(229, 72, 77))

    out = os.path.join(os.path.dirname(__file__), "..", "images", file)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.resize((1280, 640), Image.LANCZOS).save(out, optimize=True)
    print("saved", os.path.abspath(out))


for file, t in TEXTS.items():
    render(file, t)
