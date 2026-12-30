#!/usr/bin/env python3
"""Installeur du téléphone cachère (le PC le fait une fois, puis le téléphone prend le relais).

En une passe : installe l'appli, la rend propriétaire de l'appareil, pose le code PIN,
active les services (filtre de contenu, touches pendant les appels, notifications),
puis lance l'écran de configuration sur le téléphone.

Usage :
  python provision.py --pin 1234
  python provision.py --pin 1234 --apk chemin/vers/kosher.apk --no-launch

Le dossier platform-tools (adb) doit être à côté de ce fichier, ou adb dans le PATH.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import time

PKG = "com.qin.gardien"
ADMIN = f"{PKG}/.AdminReceiver"
CONTENT = f"{PKG}/{PKG}.ContentGuardService"
CALLKEYS = f"{PKG}/{PKG}.CallKeysService"
NOTIF = f"{PKG}/{PKG}.NotifHider"
SIDE_KEY = f'["Verrou","{PKG}","{PKG}.TouchLockActivity"]'
# Tâches ouvertes (sauf l'accueil) retirées une par une, comme en les balayant : les applis ne sont pas
# « arrêtées de force » (WhatsApp, Gmail… reçoivent toujours leurs messages). Même commande que provision.bat.
CLOSE_ALL = ("cmd statusbar collapse; input keyevent HOME; sleep 1; "
             "for t in $(dumpsys activity recents | grep 'Recent #' | grep -v type=home "
             "| sed -n 's/.*Task{[^#]*#\\([0-9]*\\) .*/\\1/p'); do am stack remove $t; done; input keyevent HOME")
NO_WINDOW = 0x08000000 if os.name == "nt" else 0


def base_dir() -> str:
    return os.path.dirname(os.path.abspath(__file__))


def find_adb() -> str:
    for folder in (base_dir(), os.path.join(base_dir(), "platform-tools")):
        for name in ("adb.exe", "adb"):
            p = os.path.join(folder, name)
            if os.path.isfile(p):
                return p
    return "adb"


ADB = find_adb()


def adb(*args, timeout=300) -> str:
    r = subprocess.run([ADB, *args], capture_output=True, text=True, timeout=timeout,
                       creationflags=NO_WINDOW, encoding="utf-8", errors="replace")
    return ((r.stdout or "") + (r.stderr or "")).strip()


def sh(*args, timeout=120) -> str:
    return adb("shell", *args, timeout=timeout)


def step(msg: str) -> None:
    print(f"  → {msg}", flush=True)


def fail(msg: str) -> "NoReturn":
    print(f"\n❌ {msg}", flush=True)
    sys.exit(1)


def enable_accessibility(*services: str) -> None:
    cur = sh("settings", "get", "secure", "enabled_accessibility_services").strip()
    have = [x for x in cur.split(":") if x and x != "null"]
    for s in services:
        if s not in have:
            have.append(s)
    sh("settings", "put", "secure", "enabled_accessibility_services", ":".join(have))
    sh("settings", "put", "secure", "accessibility_enabled", "1")


def enable_notifications() -> None:
    cur = sh("settings", "get", "secure", "enabled_notification_listeners").strip()
    have = [x for x in cur.split(":") if x and x != "null"]
    if NOTIF not in have:
        have.append(NOTIF)
    sh("settings", "put", "secure", "enabled_notification_listeners", ":".join(have))
    sh("cmd", "notification", "allow_listener", NOTIF)
    sh("pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")


def broadcast(cmd: str, arg: str | None = None) -> bool:
    a = ["am", "broadcast", "-n", f"{PKG}/.CommandReceiver", "-a", f"{PKG}.CMD", "--es", "cmd", cmd]
    if arg is not None:
        a += ["--es", "arg", f"'{arg}'"]
    out = sh(*a)
    m = re.search(r"result=(-?\d+)", out)
    return bool(m) and m.group(1) == "1"


def install_extra_apps(folder: str) -> None:
    """Applis posées dans le dossier « apps » (ex. Waze téléchargé sur le PC) : .apk, ou .apkm / .xapk / .apks."""
    if not os.path.isdir(folder):
        return
    import tempfile
    import zipfile
    done = False
    for name in sorted(os.listdir(folder)):
        path = os.path.join(folder, name)
        low = name.lower()
        if low.endswith(".apk"):
            step(f"Installation de {name}…")
            done |= "Success" in adb("install", "-r", path)
        elif low.endswith((".apkm", ".xapk", ".apks")):
            step(f"Installation de {name}…")
            with tempfile.TemporaryDirectory() as tmp:
                try:
                    with zipfile.ZipFile(path) as z:
                        z.extractall(tmp)
                except zipfile.BadZipFile:
                    print("   fichier illisible, ignoré", flush=True)
                    continue
                splits = [os.path.join(r, f) for r, _, fs in os.walk(tmp) for f in fs if f.lower().endswith(".apk")]
                if splits:
                    done |= "Success" in adb("install-multiple", "-r", *splits)
    if done:
        broadcast("ALLOW_RECENT")


def provision(apk: str, pin: str, launch_setup: bool = True) -> None:
    if not re.fullmatch(r"[0-9]{4,12}", pin or ""):
        fail("Le code PIN doit contenir de 4 à 12 chiffres.")
    if not os.path.isfile(apk):
        fail(f"Fichier introuvable : {apk}")

    step("Attente du téléphone (branché, débogage USB autorisé)…")
    adb("wait-for-device", timeout=120)
    state = adb("get-state").strip()
    if state != "device":
        fail("Téléphone non prêt. Autorise le débogage USB sur l'écran du téléphone.")

    step("Installation de l'application…")
    out = adb("install", "-r", "-t", apk)
    if "Success" not in out:
        fail(f"Installation échouée : {out.splitlines()[-1] if out else '?'}")

    step("Le téléphone devient propriétaire de l'appareil…")
    out = sh("dpm", "set-device-owner", ADMIN)
    if "Success" not in out and "already" not in out.lower():
        if "account" in out.lower():
            fail("Des comptes existent sur le téléphone. Réinitialise-le (sans compte Google) et recommence.")
        fail(f"Impossible : {out.strip() or 'pas de réponse'}")

    step("Enregistrement du code PIN…")
    if not broadcast("SET_PIN", pin):
        fail("Le code PIN n'a pas pu être enregistré.")

    step("Activation du filtre de contenu et des touches pendant les appels…")
    enable_accessibility(CONTENT, CALLKEYS)

    step("Activation des notifications discrètes…")
    enable_notifications()

    step("Écran toujours vertical (pas de rotation automatique)…")
    # Le Gardien a le droit de modifier ce réglage, pour le garder bloqué ensuite.
    sh("appops", "set", PKG, "WRITE_SETTINGS", "allow")
    # touches pendant un appel (serveur vocal) : tonalités envoyées directement
    sh("appops", "set", PKG, "MANAGE_ONGOING_CALLS", "allow")
    # touche # = silencieux (accès « Ne pas déranger »)
    sh("cmd", "notification", "allow_dnd", PKG)
    # notre « טלפון » devient l'appli Téléphone (écran d'appel avec clavier, journal d'appels)
    for perm in ("CALL_PHONE", "READ_CALL_LOG", "WRITE_CALL_LOG", "READ_CONTACTS", "WRITE_CONTACTS",
                 "READ_PHONE_STATE", "READ_EXTERNAL_STORAGE", "RECORD_AUDIO", "CAMERA"):
        sh("pm", "grant", PKG, "android.permission." + perm)
    sh("cmd", "role", "add-role-holder", "android.app.role.DIALER", PKG)
    sh("telecom", "set-default-dialer", PKG)
    # touche rouge (= marche/arrêt sur le Qin) : elle coupe l'appel au lieu d'éteindre l'écran
    sh("settings", "put", "secure", "incall_power_button_behavior", "2")
    # touche du côté, appui long : bloque / débloque le tactile (raccourci du Qin : [nom, appli, page])
    sh("settings", "put", "system", "duoqin_qs_app", f"'{SIDE_KEY}'")
    # lien de connexion de Claude (reçu par e-mail) : il s'ouvre dans notre page « Claude »
    sh("pm", "set-app-links-user-selection", "--user", "0", "--package", PKG, "true", "claude.ai")
    # barre du haut : cacher les icônes réseau / Wi-Fi
    sh("pm", "grant", PKG, "android.permission.WRITE_SECURE_SETTINGS")
    sh("settings", "put", "secure", "icon_blacklist", "rotate,headset,wifi,vpn,airplane,ethernet,data_saver,hotspot,zen")
    sh("settings", "put", "system", "accelerometer_rotation", "0")
    sh("settings", "put", "system", "user_rotation", "0")

    install_extra_apps(os.path.join(base_dir(), "apps"))

    step("Fermeture de tout ce qui est resté ouvert sur le téléphone…")
    sh(CLOSE_ALL)

    if launch_setup:
        step("Ouverture de l'écran de configuration sur le téléphone…")
        sh("am", "start", "-n", f"{PKG}/.SetupActivity")

    print("\n✅ Prêt. Sur le téléphone : choisis les applis et le Wi-Fi / 4G, puis « Terminer ».", flush=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="Installeur du téléphone cachère")
    ap.add_argument("--pin", help="code PIN (4 à 12 chiffres)")
    ap.add_argument("--apk", default=os.path.join(base_dir(), "kosher.apk"))
    ap.add_argument("--no-launch", action="store_true", help="ne pas ouvrir l'écran de configuration")
    args = ap.parse_args(argv)

    pin = args.pin
    while not pin or not re.fullmatch(r"[0-9]{4,12}", pin):
        try:
            pin = input("Choisis un code PIN (4 à 12 chiffres) : ").strip()
        except EOFError:
            fail("Aucun code PIN fourni.")
    provision(args.apk, pin, launch_setup=not args.no_launch)
    return 0


if __name__ == "__main__":
    sys.exit(main())
