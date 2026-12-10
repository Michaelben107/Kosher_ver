#!/usr/bin/env python3
"""Télécharge une fois le Siddour (עדות המזרח, nossah « תורת אמת ») et les Tehillim depuis Sefaria,
et les range dans les assets de l'appli : ensuite tout s'ouvre sans Internet.

    python tools/fetch_texts.py android/app/src/main/assets/sefer

Fichiers produits :
  siddur_index.json            le sommaire (schéma Sefaria)
  siddur/<sha1(ref)[:16]>.json  {"v": version, "p": [paragraphes]} pour chaque passage
  psalms/<n>.json               idem pour chaque chapitre de Tehillim (1 à 150)
"""
import hashlib
import json
import os
import sys
import time
import urllib.parse
import urllib.request

API = "https://www.sefaria.org/api/"
SIDDUR = "Siddur Edot HaMizrach"
VERSION = "Torat Emet 357"


def get(url, tries=5):
    last = None
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers={"Accept": "application/json",
                                                       "User-Agent": "kosher-ver-offline/1.0"})
            with urllib.request.urlopen(req, timeout=90) as r:
                return json.loads(r.read().decode("utf-8"))
        except Exception as e:  # noqa: BLE001
            last = e
            time.sleep(2 + 4 * i)
    raise RuntimeError(f"{url}: {last}")


def enc(s):
    return urllib.parse.quote(s, safe="")


def flatten(x, out):
    if isinstance(x, list):
        for y in x:
            flatten(y, out)
    elif isinstance(x, str):
        s = x.strip()
        if s:
            out.append(s)


def leaves(node, prefix, out):
    """Même calcul des références que l'appli (Sefaria.addChildren)."""
    for n in node.get("nodes") or []:
        en = n["title"] if "title" in n else n.get("key", "")
        default = bool(n.get("default", False)) or en == ""
        ref = prefix if default else prefix + ", " + en
        if n.get("nodes"):
            leaves(n, ref, out)
        else:
            out.append(ref)


def key(ref):
    return hashlib.sha1(ref.encode("utf-8")).hexdigest()[:16]


def text(ref, version=None):
    url = API + "texts/" + enc(ref)
    if version:
        url += "/he/" + enc(version.replace(" ", "_"))
    o = get(url + "?commentary=0&context=0&pad=0")
    out = []
    flatten(o.get("he"), out)
    return out, o.get("heVersionTitle") or ""


def save(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, separators=(",", ":"))


def main(dest):
    idx = get(API + "v2/index/" + enc(SIDDUR.replace(" ", "_")))
    save(os.path.join(dest, "siddur_index.json"), {"schema": idx["schema"]})
    refs = []
    leaves(idx["schema"], SIDDUR, refs)
    print(len(refs), "passages du Siddour")
    done = 0
    for ref in refs:
        p, v = [], ""
        try:
            p, v = text(ref, VERSION)
        except RuntimeError as e:
            print("  (pas de « תורת אמת »)", ref, e)
        if not p:
            p, v = text(ref)
        if p:
            save(os.path.join(dest, "siddur", key(ref) + ".json"), {"r": ref, "v": v, "p": p})
            done += 1
        else:
            print("  vide :", ref)
        time.sleep(0.1)
    print(done, "passages enregistrés")
    for n in range(1, 151):
        p, v = text("Psalms %d" % n)
        if not p:
            raise RuntimeError("Psaume %d vide" % n)
        save(os.path.join(dest, "psalms", "%d.json" % n), {"v": v, "p": p})
        time.sleep(0.1)
    print("150 psaumes enregistrés")
    if done < len(refs) * 0.8:
        raise SystemExit("trop de passages manquants : %d / %d" % (done, len(refs)))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "android/app/src/main/assets/sefer")
