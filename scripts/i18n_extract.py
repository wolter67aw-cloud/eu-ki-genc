#!/usr/bin/env python3
"""Sammelt alle deutschen Oberflächen-Texte aus der Android- (Kotlin) und iOS-App (Swift).

Ausgabe: i18n/source.json – Liste der Schlüssel (deutscher Text). Platzhalter für eingefügte Werte heißen {0}, {1} …
Die Apps übersetzen zur Laufzeit: exakter Treffer, sonst Muster mit Platzhaltern (siehe I18n.kt / I18n.swift).

Aufruf: python3 scripts/i18n_extract.py            → schreibt i18n/source.json
        python3 scripts/i18n_extract.py --check    → zeigt Schlüssel ohne Übersetzung je Sprache
"""
from __future__ import annotations

import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LANGS = ["en", "fr", "it", "es", "nl", "pl", "pt", "cs", "sv",
         "tr", "uk", "el", "da", "nb", "fi", "hu", "ro", "hr", "bg", "sk", "sl", "et", "lv", "lt", "ru", "ar", "zh", "ja", "ko", "hi"]

# Texte für die KI (Anweisungen/Prompts) werden nie angezeigt → nicht übersetzen
PROMPT_HINTS = re.compile(
    r"(Antworte |Antworte\b|Du bist |Gib nur|NUR als JSON|JSON-Objekt|Keine Einleitung|Nur die Beschreibung|"
    r"Beschreibe dieses Bild präzise|als Bild-Prompt|Bild-Prompts|Describe |Keep the |You are |Respond |Return only|"
    r"Nutze für Berechnungen|Formuliere|Fasse den folgenden|Schreibe ausschließlich|Liefere|Erstelle Texte für ein kurzes Werbevideo)"
)


class Lit:
    def __init__(self):
        self.parts: list[str] = []      # Text-Stücke; None-Einträge = Platzhalter
        self.nested: list[str] = []     # Literale in Ausdrücken (z. B. ${if (a) "x" else "y"})

    def add_text(self, t):
        if self.parts and isinstance(self.parts[-1], str):
            self.parts[-1] += t
        else:
            self.parts.append(t)

    def add_ph(self):
        self.parts.append(None)

    def key(self) -> str:
        out, n = [], 0
        for p in self.parts:
            if p is None:
                out.append("{%d}" % n)
                n += 1
            else:
                out.append(p.replace("{", "{{").replace("}", "}}") if False else p)
        return "".join(out)


def unescape(ch: str) -> str:
    return {"n": "\n", "t": "\t", '"': '"', "\\": "\\", "$": "$", "'": "'", "0": "\0", "r": "\r"}.get(ch, ch)


def parse_kotlin(src: str):
    """Liefert Liste von (Lit, start, end) – Kotlin-Strings mit ${…}/$name als Platzhalter."""
    res = []
    i, n = 0, len(src)

    def read_string(i):
        # src[i] == '"' (kein """)
        lit = Lit()
        i += 1
        while i < n:
            c = src[i]
            if c == "\\":
                if src[i + 1] == "u":
                    lit.add_text(chr(int(src[i + 2:i + 6], 16)))
                    i += 6
                else:
                    lit.add_text(unescape(src[i + 1]))
                    i += 2
            elif c == '"':
                return lit, i + 1
            elif c == "$" and i + 1 < n and src[i + 1] == "{":
                j, depth = i + 2, 1
                while j < n and depth:
                    if src[j] == '"':
                        inner, j = read_string(j)
                        lit.nested.append(inner)
                        continue
                    if src[j] == "{":
                        depth += 1
                    elif src[j] == "}":
                        depth -= 1
                    j += 1
                lit.add_ph()
                i = j
            elif c == "$" and i + 1 < n and (src[i + 1].isalpha() or src[i + 1] == "_"):
                j = i + 1
                while j < n and (src[j].isalnum() or src[j] == "_"):
                    j += 1
                lit.add_ph()
                i = j
            elif c == "\n":
                return lit, i  # kaputt – abbrechen
            else:
                lit.add_text(c)
                i += 1
        return lit, i

    while i < n:
        c = src[i]
        if src.startswith("//", i):
            i = src.find("\n", i)
            if i < 0:
                break
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2)
            i = n if j < 0 else j + 2
        elif src.startswith('"""', i):
            j = src.find('"""', i + 3)
            i = n if j < 0 else j + 3
        elif c == "'":
            # Zeichen-Literal
            j = i + 1
            if j < n and src[j] == "\\":
                j += 2
            else:
                j += 1
            i = j + 1 if j < n and src[j] == "'" else i + 1
        elif c == '"':
            lit, j = read_string(i)
            res.append((lit, i, j))
            for inner in lit.nested:
                res.append((inner, i, j))
            i = j
        else:
            i += 1
    return res


def parse_swift(src: str):
    res = []
    i, n = 0, len(src)

    def read_string(i, multi=False):
        lit = Lit()
        i += 3 if multi else 1
        if multi:
            i = src.find("\n", i) + 1
        while i < n:
            c = src[i]
            if multi and src.startswith('"""', i):
                # Einrückung der letzten Zeile entfernen
                text = []
                for p in lit.parts:
                    text.append(p)
                return lit, i + 3
            if c == "\\":
                nx = src[i + 1]
                if nx == "(":
                    j, depth = i + 2, 1
                    while j < n and depth:
                        if src[j] == '"':
                            inner, j = read_string(j)
                            lit.nested.append(inner)
                            continue
                        if src[j] == "(":
                            depth += 1
                        elif src[j] == ")":
                            depth -= 1
                        j += 1
                    lit.add_ph()
                    i = j
                elif nx == "\n" and multi:
                    i += 2
                    while i < n and src[i] in " \t":
                        i += 1
                elif nx == "u" and src[i + 2] == "{":
                    j = src.find("}", i)
                    lit.add_text(chr(int(src[i + 3:j], 16)))
                    i = j + 1
                else:
                    lit.add_text(unescape(nx))
                    i += 2
            elif c == '"' and not multi:
                return lit, i + 1
            elif c == "\n" and not multi:
                return lit, i
            elif c == "\n" and multi:
                lit.add_text("\n")
                i += 1
                while i < n and src[i] in " \t":
                    i += 1
            else:
                lit.add_text(c)
                i += 1
        return lit, i

    while i < n:
        c = src[i]
        if src.startswith("//", i):
            i = src.find("\n", i)
            if i < 0:
                break
        elif src.startswith("/*", i):
            j = src.find("*/", i + 2)
            i = n if j < 0 else j + 2
        elif src.startswith('"""', i):
            lit, j = read_string(i, multi=True)
            # Swift entfernt den letzten Zeilenumbruch vor """
            if lit.parts and isinstance(lit.parts[-1], str):
                lit.parts[-1] = lit.parts[-1].rstrip("\n")
            res.append((lit, i, j))
            for inner in lit.nested:
                res.append((inner, i, j))
            i = j
        elif c == '"':
            lit, j = read_string(i)
            res.append((lit, i, j))
            for inner in lit.nested:
                res.append((inner, i, j))
            i = j
        else:
            i += 1
    return res


def joined(src: str, items):
    """Verbindet "a" + "b" (auch über Zeilen) zu einem Text; "a" + x → "a{0}"."""
    out = []
    k = 0
    tops = [it for it in items if it[1] != it[2]]
    # nur Literale der obersten Ebene (nested haben dieselben Positionen wie ihr Elternteil)
    seen = set()
    order = []
    for lit, s, e in items:
        if (s, e) in seen:
            out.append(lit)  # nested
            continue
        seen.add((s, e))
        order.append((lit, s, e))
    i = 0
    while i < len(order):
        lit, s, e = order[i]
        merged = Lit()
        merged.parts = list(lit.parts)
        # davor „x + "…"“?
        before = src[max(0, s - 40):s].rstrip()
        if before.endswith("+") and not before[:-1].rstrip().endswith('"'):
            merged.parts.insert(0, None)
        j = i
        while j + 1 < len(order):
            between = src[order[j][2]:order[j + 1][1]]
            if re.fullmatch(r"\s*\+\s*", between):
                j += 1
                for p in order[j][0].parts:
                    if p is None:
                        merged.add_ph()
                    else:
                        merged.add_text(p)
            else:
                break
        after = src[order[j][2]:order[j][2] + 40].lstrip()
        if after.startswith("+") and not after[1:].lstrip().startswith('"'):
            merged.add_ph()
        out.append(merged)
        i = j + 1
    return out


GERMANISH = re.compile(r"[A-Za-zÄÖÜäöüß]")


def ui_like(t: str) -> bool:
    core = re.sub(r"\{\d+\}", "", t)
    if not GERMANISH.search(core):
        return False
    if len(core.strip()) < 2:
        return False
    if re.fullmatch(r"[a-z0-9_.\-/:%?=&#]+", core.strip()):
        return False
    if re.fullmatch(r"[A-Z0-9_.\-]+", core.strip()):
        return False
    if core.startswith(("http", "android.", "androidx", "eu.kigenc", "image/", "video/", "text/", "application/",
                        "audio/", "data:", "mistral-", "codestral", "magistral", "ministral", "gen4", "flux")):
        return False
    if PROMPT_HINTS.search(t):
        return False
    if t.startswith(("\n", ", ", "\t")) or "des Nutzers" in t or "Nutzer: " in t or "```" in t:
        return False
    if re.search(r"[{}]\s*$|^\s*[{}]|\"|\\b|\[\^", core):
        return False
    return " " in core or re.match(r"[A-ZÄÖÜ][a-zäöüß]", core.strip()) is not None


def collect():
    keys: dict[str, set] = {}
    for plat, pattern, parser in [("android", "app/src/main/java/**/*.kt", parse_kotlin),
                                  ("ios", "ios/KIGenC/**/*.swift", parse_swift)]:
        for path in glob.glob(os.path.join(ROOT, pattern), recursive=True):
            if path.endswith(("BetaHashes.swift", "BetaBflBlobs.swift")):
                continue
            src = open(path, encoding="utf-8").read()
            for lit in joined(src, parser(src)):
                k = lit.key()
                if ui_like(k) and len(k) <= 1200:
                    keys.setdefault(k, set()).add(plat)
                # Einzelteile ohne Platzhalter zusätzlich (für zusammengesetzte Anzeigen)
    return keys


def main():
    keys = collect()
    os.makedirs(os.path.join(ROOT, "i18n"), exist_ok=True)
    if "--check" in sys.argv:
        for lang in LANGS:
            p = os.path.join(ROOT, "app/src/main/assets/i18n", f"{lang}.json")
            have = json.load(open(p, encoding="utf-8")) if os.path.exists(p) else {}
            missing = [k for k in keys if k not in have]
            print(f"{lang}: {len(have)} übersetzt, {len(missing)} fehlen")
        return
    data = sorted(keys)
    json.dump(data, open(os.path.join(ROOT, "i18n", "source.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=0)
    print(f"{len(data)} Texte, {sum(len(k) for k in data)} Zeichen")


if __name__ == "__main__":
    main()
