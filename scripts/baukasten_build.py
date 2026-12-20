#!/usr/bin/env python3
"""Musik-Baukasten: verteilt die Seite web/baukasten/baukasten.html an Android und iOS.

Die Seite ist eine einzige Quelle. Dieses Skript
  * schreibt die App-Fassung (ohne Webfonts, Symbol als Datei) nach
      app/src/main/assets/baukasten/index.html  (+ icon.png, strings.json; Samples liegen dort in samples/)
      ios/KIGenC/Resources/Baukasten/baukasten.html (+ baukasten_icon.png, baukasten_strings.json, bk_*.mp3)
    (iOS legt alle Dateien flach ins Bundle, deshalb dort eindeutige Namen.)
  * sammelt alle Oberflächen-Texte der Seite (deutsch) in strings.json – die Apps übersetzen sie mit
    ihren i18n-Dateien und geben sie der Seite beim Öffnen mit.

Aufruf: python3 scripts/baukasten_build.py                → App-Dateien schreiben
        python3 scripts/baukasten_build.py --preview X.html → Browser-Vorschau (mit Webfonts, Symbol eingebettet)
        python3 scripts/baukasten_build.py --strings       → Texte ausgeben
"""
from __future__ import annotations

import base64
import json
import os
import re
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "web", "baukasten", "baukasten.html")
ICON = os.path.join(ROOT, "web", "baukasten", "icon.png")
ANDROID = os.path.join(ROOT, "app", "src", "main", "assets", "baukasten")
IOS = os.path.join(ROOT, "ios", "KIGenC", "Resources", "Baukasten")
FONTS = ('<link rel="preconnect" href="https://fonts.googleapis.com">\n'
         '<link href="https://fonts.googleapis.com/css2?family=Poppins:wght@600;700&family=Inter:wght@400;500;600&display=swap" rel="stylesheet">')


def strings(html: str) -> list[str]:
    out: list[str] = []

    def add(s: str):
        s = s.strip()
        if s and s not in out:
            out.append(s)

    for m in re.finditer(r"<(\w+)[^>]*\sdata-t(?=[\s>])[^>]*>([^<]*)</\1>", html):
        add(m.group(2))
    for m in re.finditer(r'data-t[atp]="([^"]+)"', html):
        add(m.group(1))
    for m in re.finditer(r"\btx\('((?:[^'\\]|\\.)*)'", html):
        add(m.group(1))
    # Daten: Spuren, Bausteine, Stile, Tonarten, Suchbegriffe
    for m in re.finditer(r"\{id:'\w+',n:'([^']+)',c:'[^']+',loops:\[([^\]]*)\]", html):
        add(m.group(1))
        for l in re.findall(r"'([^']+)'", m.group(2)):
            add(l)
    for m in re.finditer(r"\{n:'([^']+)',d:'([^']+)',bpm:", html):
        add(m.group(1)); add(m.group(2))
    for m in re.finditer(r"\{n:'([^']+)',r:\d+,m:\d\}", html):
        add(m.group(1))
    for m in re.finditer(r"\['([^']+)','[a-z ]+'\]", html):
        add(m.group(1))
    for s in ("Stumm", "Ton", "Probehören", "Probehören beenden", "Gemeinfrei", "Nennung nötig"):
        add(s)
    return out


def app_html(html: str) -> str:
    return html.replace("<!--FONTS-->", "").replace("__ICON__", "icon.png")


def main():
    html = open(SRC, encoding="utf-8").read()
    if "--strings" in sys.argv:
        print(json.dumps(strings(html), ensure_ascii=False, indent=1))
        return
    if "--preview" in sys.argv:
        out = sys.argv[sys.argv.index("--preview") + 1]
        icon = "data:image/png;base64," + base64.b64encode(open(ICON, "rb").read()).decode()
        open(out, "w", encoding="utf-8").write(html.replace("<!--FONTS-->", FONTS).replace("__ICON__", icon))
        print("Vorschau:", out)
        return
    st = json.dumps(strings(html), ensure_ascii=False, indent=0)
    os.makedirs(ANDROID, exist_ok=True)
    open(os.path.join(ANDROID, "index.html"), "w", encoding="utf-8").write(app_html(html))
    open(os.path.join(ANDROID, "strings.json"), "w", encoding="utf-8").write(st)
    shutil.copy(ICON, os.path.join(ANDROID, "icon.png"))
    os.makedirs(IOS, exist_ok=True)
    for f in os.listdir(IOS):
        os.remove(os.path.join(IOS, f))
    open(os.path.join(IOS, "baukasten.html"), "w", encoding="utf-8").write(app_html(html))
    open(os.path.join(IOS, "baukasten_strings.json"), "w", encoding="utf-8").write(st)
    shutil.copy(ICON, os.path.join(IOS, "baukasten_icon.png"))
    samples = sorted(f for f in os.listdir(os.path.join(ANDROID, "samples")) if f.endswith(".mp3"))
    for f in samples:
        shutil.copy(os.path.join(ANDROID, "samples", f), os.path.join(IOS, "bk_" + f))
    print(f"Android + iOS geschrieben: {len(samples)} Samples, {len(json.loads(st))} Texte")


if __name__ == "__main__":
    main()
