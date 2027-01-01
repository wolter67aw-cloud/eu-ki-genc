#!/usr/bin/env python3
"""Erzeugt Clips/Musik über die Runway-API (nur im GitHub-Workflow „Runway-Clips“, Schlüssel aus dem Secret).

Aufruf: python3 generate.py <spec.json> <ausgabe-ordner>
spec.json: {"tasks": [{"name": "...", "endpoint": "/v1/text_to_video", "body": {...}}, ...]}
Schon vorhandene Ausgaben werden übersprungen (kein doppeltes Bezahlen bei einem erneuten Lauf).
"""
import json, os, sys, time, urllib.request, urllib.error

API = "https://api.dev.runwayml.com"
KEY = os.environ.get("RUNWAYML_API_SECRET", "").strip()
if not KEY:
    sys.exit("RUNWAYML_API_SECRET fehlt (GitHub-Secret anlegen)")
HDR = {"Authorization": f"Bearer {KEY}", "X-Runway-Version": "2024-11-06", "Content-Type": "application/json"}


def call(method, path, body=None):
    req = urllib.request.Request(API + path, method=method, headers=HDR,
                                 data=json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        raise SystemExit(f"{method} {path}: HTTP {e.code} {e.read().decode(errors='replace')[:800]}")


spec = json.load(open(sys.argv[1], encoding="utf-8"))
out = sys.argv[2]
os.makedirs(out, exist_ok=True)
failed = []
for t in spec["tasks"]:
    if any(f.startswith(t["name"] + ".") for f in os.listdir(out)):
        print("vorhanden:", t["name"]); continue
    print("starte:", t["name"], t["endpoint"], flush=True)
    tid = call("POST", t["endpoint"], t["body"])["id"]
    delay = 5
    while True:
        time.sleep(delay); delay = min(delay * 1.5, 20)
        s = call("GET", f"/v1/tasks/{tid}")
        if s.get("status") in ("SUCCEEDED", "FAILED", "CANCELLED"):
            break
    if s["status"] != "SUCCEEDED":
        print("FEHLER:", t["name"], s.get("status"), s.get("failure") or s.get("failureCode")); failed.append(t["name"]); continue
    url = s["output"][0]
    ext = url.split("?")[0].rsplit(".", 1)[-1].lower()
    if len(ext) > 4: ext = "mp4" if "video" in t["endpoint"] else "mp3"
    urllib.request.urlretrieve(url, f"{out}/{t['name']}.{ext}")
    print("fertig:", t["name"], flush=True)
if failed:
    sys.exit("fehlgeschlagen: " + ", ".join(failed))
