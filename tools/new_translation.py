"""Starts a translation of the interface: python tools/new_translation.py es

Copies the English strings to app/src/main/res/values-<code>/ (without the strings marked translatable="false")
and registers the language in res/xml/locales_config.xml and in localeFilters in app/build.gradle.kts. After that,
translate the text between the tags in the new folder. The language code is a BCP 47 tag: es, de, uk, pl, zh-CN.
Running it again for the same language changes nothing.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
LOCALES = RES / "xml/locales_config.xml"
GRADLE = ROOT / "app/build.gradle.kts"

# Android resource folders still use the old ISO codes for these languages.
OLD_CODES = {"he": "iw", "id": "in", "yi": "ji"}


def resource_code(tag: str) -> str:
    """zh-CN -> zh-rCN, he -> iw: the suffix of the values-... folder."""
    lang, _, region = tag.partition("-")
    lang = OLD_CODES.get(lang, lang)
    return f"{lang}-r{region.upper()}" if region else lang


def copy_strings(code: str) -> Path:
    target = RES / f"values-{code}"
    if target.exists():
        print(f"{target.relative_to(ROOT)} already exists; nothing copied.")
        return target
    target.mkdir()
    for src in sorted((RES / "values").glob("strings*.xml")):
        text = src.read_text(encoding="utf-8")
        # Brand names stay in values/ only: a copy in another language is a lint error.
        text = re.sub(r'\n[ \t]*<string [^>]*translatable="false"[^>]*>.*?</string>', "", text, flags=re.S)
        (target / src.name).write_text(text, encoding="utf-8", newline="\n")
    print(f"Copied the English strings to {target.relative_to(ROOT)}: translate the text between the tags.")
    return target


def register_locale(tag: str) -> None:
    text = LOCALES.read_text(encoding="utf-8")
    if f'android:name="{tag}"' in text:
        return
    text = text.replace("</locale-config>", f'    <locale android:name="{tag}" />\n</locale-config>')
    LOCALES.write_text(text, encoding="utf-8", newline="\n")
    print(f"Added {tag} to {LOCALES.relative_to(ROOT)}.")


def add_locale_filter(code: str) -> None:
    text = GRADLE.read_text(encoding="utf-8")
    m = re.search(r"localeFilters \+= listOf\(([^)]*)\)", text)
    if not m:
        sys.exit("localeFilters not found in app/build.gradle.kts; add the language there by hand.")
    items = re.findall(r'"([^"]+)"', m.group(1))
    if code in items:
        return
    items.append(code)
    new = "localeFilters += listOf(" + ", ".join(f'"{i}"' for i in items) + ")"
    GRADLE.write_text(text[: m.start()] + new + text[m.end():], encoding="utf-8", newline="\n")
    print(f'Added "{code}" to localeFilters in {GRADLE.relative_to(ROOT)}.')


def main() -> None:
    if len(sys.argv) != 2 or not re.fullmatch(r"[a-z]{2,3}(-[A-Za-z]{2})?", sys.argv[1]):
        sys.exit("Usage: python tools/new_translation.py <language code>, for example es, uk or zh-CN")
    tag = sys.argv[1]
    lang, _, region = tag.partition("-")
    tag = f"{lang}-{region.upper()}" if region else lang
    code = resource_code(tag)
    copy_strings(code)
    register_locale(tag)
    add_locale_filter(code)


if __name__ == "__main__":
    main()
