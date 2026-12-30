"""Test de bout en bout du nouveau projet « version cachère » sur émulateur.

Déroulé vérifié :
  1. On installe l'appli et on la rend propriétaire de l'appareil (ce que fait le PC).
  2. On lance l'écran de configuration avec un catalogue de test (une appli servie
     localement).
  3. On coche l'appli, on appuie sur « Terminer ».
  4. On vérifie : l'appli est installée en silence, le téléphone se verrouille,
     la configuration est marquée finie, et l'écran de configuration a disparu.

Variables : APP_APK (debug), TESTAPP_APK, TESTAPP_URL, CATALOG_URL.
"""

import base64
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

import pytest

sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "pc"))

APP_APK = os.environ.get("APP_APK")
TESTAPP_URL = os.environ.get("TESTAPP_URL")
CATALOG_URL = os.environ.get("CATALOG_URL")
PKG = "com.qin.gardien"
ADMIN = f"{PKG}/.AdminReceiver"
TESTAPP = "com.qin.testapp"

pytestmark = pytest.mark.skipif(not (APP_APK and TESTAPP_URL and CATALOG_URL),
                                reason="pas d'émulateur")


def adb(*args, timeout=120):
    r = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    return (r.stdout + r.stderr).strip()


def sh(*args, timeout=120):
    return adb("shell", *args, timeout=timeout)


def broadcast(cmd, arg=None):
    a = ["shell", "am", "broadcast", "-n", f"{PKG}/.CommandReceiver", "-a", f"{PKG}.CMD", "--es", "cmd", cmd]
    if arg is not None:
        a += ["--es", "arg", arg]
    out = adb(*a)
    m = re.search(r'result=(-?\d+)(?:, data="(.*)")?', out, re.S)
    return (int(m.group(1)), m.group(2) or "") if m else (None, out)


def status():
    code, data = broadcast("STATUS")
    if code != 1:
        return None
    return json.loads(base64.b64decode(data).decode())


def wait_for(cond, timeout=40, every=1.5, what="condition"):
    end = time.time() + timeout
    last = None
    while time.time() < end:
        try:
            last = cond()
            if last:
                return last
        except Exception as e:  # noqa: BLE001
            last = e
        time.sleep(every)
    raise AssertionError(f"{what} : délai dépassé (dernier : {last!r})")


def ui_nodes():
    for _ in range(5):
        sh("uiautomator", "dump", "/sdcard/ui.xml")
        xml = sh("cat", "/sdcard/ui.xml")
        if "<hierarchy" in xml:
            start = xml.index("<?xml") if "<?xml" in xml else xml.index("<hierarchy")
            return list(ET.fromstring(xml[start:]).iter("node"))
        time.sleep(1)
    raise AssertionError("écran illisible")


def tap_text(substr):
    for n in ui_nodes():
        if substr.lower() in (n.get("text", "") + n.get("content-desc", "")).lower():
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            sh("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            return True
    return False


def current_focus():
    for line in sh("dumpsys", "window").splitlines():
        if "mCurrentFocus" in line:
            return line
    return ""


def open_tasks():
    """Écrans ouverts sur le téléphone, sans l'accueil."""
    return [x.strip() for x in sh("dumpsys", "activity", "recents").splitlines()
            if "Recent #" in x and "type=home" not in x]


# ================================================================== scénario

def test_01_provision_with_pc_installer():
    assert adb("get-state").strip() == "device"
    sh("svc", "power", "stayon", "true")
    import provision
    # des écrans restés ouverts, comme sur le vrai téléphone (Paramètres, contacts…)
    sh("am", "start", "-W", "-a", "android.settings.SETTINGS")
    sh("am", "start", "-W", "-a", "android.intent.action.VIEW", "-t", "vnd.android.cursor.dir/contact")
    assert len(open_tasks()) >= 2, open_tasks()
    provision.provision(APP_APK, "1234", launch_setup=False)
    # à la fin, l'installeur a tout fermé : il ne reste que l'écran d'accueil
    wait_for(lambda: not open_tasks(), timeout=15, what="tout est fermé")
    # sans « arrêt forcé » : une appli arrêtée de force ne recevrait plus ses messages
    assert "stopped=true" not in sh("dumpsys", "package", "com.android.settings")
    st = status()
    assert st["owner"] is True and st["pin"] is True and st["setup_done"] is False
    # l'installeur a activé les services
    acc = sh("settings", "get", "secure", "enabled_accessibility_services")
    assert "ContentGuardService" in acc and "CallKeysService" in acc
    assert "NotifHider" in sh("settings", "get", "secure", "enabled_notification_listeners")
    # écran toujours vertical : rotation automatique coupée
    assert sh("settings", "get", "system", "accelerometer_rotation").strip() == "0"


def test_03_launch_setup_screen():
    sh("input", "keyevent", "224")  # réveil
    sh("am", "start", "-n", f"{PKG}/.SetupActivity", "--es", "catalog_url", CATALOG_URL)
    # l'écran de configuration doit apparaître avec notre appli de test
    wait_for(lambda: tap_text("Appli de test") or any("Appli de test" in n.get("text", "")
             for n in ui_nodes()), what="catalogue affiché")
    # Wi-Fi et données mobiles sont proposés
    texts = " ".join(n.get("text", "") for n in ui_nodes())
    assert "Wi-Fi" in texts


def test_04_choose_and_finish_installs_app():
    # coche l'appli de test si elle ne l'est pas déjà
    nodes = ui_nodes()
    box = next((n for n in nodes if "Appli de test" in n.get("content-desc", "")
                and n.get("checkable") == "true"), None)
    assert box is not None
    if box.get("checked") == "false":
        tap_text("Appli de test")
    assert tap_text("Installer et terminer") or tap_text("Install and finish"), "bouton Terminer introuvable"
    # l'appli de test doit s'installer en silence
    wait_for(lambda: TESTAPP in sh("pm", "list", "packages"), timeout=90, what="appli installée")


def test_05_phone_locked_and_setup_hidden():
    st = wait_for(lambda: (s := status()) and s["setup_done"] and s, timeout=30, what="configuration finie")
    assert st["locked"] is True       # le téléphone s'est verrouillé
    assert st["setup_done"] is True
    # l'écran de configuration n'est plus au premier plan
    time.sleep(2)
    assert "SetupActivity" not in current_focus()


def test_06_setup_does_not_come_back():
    sh("am", "start", "-n", f"{PKG}/.MainActivity")
    time.sleep(2)
    assert "SetupActivity" not in current_focus()


def test_07_locked_phone_refuses_changes():
    # Une fois verrouillé, toute modification (y compris réseau) est refusée sans le PIN.
    code, data = broadcast("NETWORK", "0,1")
    assert code == 0 and "verrouille" in data.lower(), data
    code, data = broadcast("ALLOW", "com.android.settings")
    assert code == 0
    assert status() is not None  # STATUS reste toujours possible


def always_on_vpn():
    return sh("settings", "get", "secure", "always_on_vpn_app")


def test_08_filter_blocks_ads_allows_sites():
    # Le filtre est actif par défaut après la configuration.
    assert status()["filter"] is True
    wait_for(lambda: PKG in always_on_vpn(), timeout=30, what="VPN always-on réglé")
    time.sleep(8)  # laisser le service VPN démarrer
    # Mode « Internet fermé » (par défaut) : pubs ET sites ordinaires bloqués,
    # seuls les domaines des applis autorisées (Gmail, WhatsApp…) répondent.
    def is_blocked(out):
        return ("unknown host" in out or "bad address" in out or "100% packet loss" in out
                or "0.0.0.0" in out)
    blocked = sh("ping", "-c", "1", "-W", "3", "doubleclick.net").lower()
    site = sh("ping", "-c", "1", "-W", "3", "en.wikipedia.org").lower()
    allowed = sh("ping", "-c", "1", "-W", "3", "mail.google.com").lower()
    assert is_blocked(blocked), f"domaine de pub non bloqué : {blocked}"
    assert "unknown host" in site or "bad address" in site, f"site ordinaire non bloqué : {site}"
    assert "unknown host" not in allowed and "bad address" not in allowed, f"domaine autorisé bloqué : {allowed}"


def test_08b_many_sites_blocked_instantly():
    # Le site ne doit même pas commencer à charger : la réponse « inconnu » arrive tout de suite.
    for host in ["www.google.com", "google.com", "youtube.com", "m.youtube.com", "facebook.com",
                 "instagram.com", "tiktok.com", "ynet.co.il", "walla.co.il", "x.com", "netflix.com",
                 "ads-resources.waze.com", "googleads.g.doubleclick.net", "pagead2.googlesyndication.com"]:
        t0 = time.time()
        out = sh("ping", "-c", "1", "-W", "3", host).lower()
        dt = time.time() - t0
        assert "unknown host" in out or "bad address" in out, f"{host} non bloqué : {out}"
        assert dt < 3, f"{host} : blocage trop lent ({dt:.1f} s)"
    # Waze garde sa carte et son trafic.
    out = sh("ping", "-c", "1", "-W", "3", "rtproxy-row.waze.com").lower()
    assert "unknown host" not in out and "bad address" not in out, f"Waze bloqué : {out}"


def test_08c_private_dns_cannot_bypass_filter():
    # Un « DNS privé » personnalisé contournerait le filtre : le propriétaire l'interdit.
    mode = sh("settings", "get", "global", "private_dns_mode").strip()
    assert mode != "hostname", f"DNS privé personnalisé actif : {mode}"


def test_08d_network_icons_hidden():
    sh("pm", "grant", PKG, "android.permission.WRITE_SECURE_SETTINGS")
    sh("am", "broadcast", "-a", "android.intent.action.CLOSE_SYSTEM_DIALOGS")
    sh("am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    wait_for(lambda: "wifi" in sh("settings", "get", "secure", "icon_blacklist"),
             timeout=20, what="icônes réseau cachées")
    cur = sh("settings", "get", "secure", "icon_blacklist")
    for slot in ("wifi", "vpn"):
        assert slot in cur, f"{slot} visible : {cur}"


def test_08e_quick_settings_only_torch_bluetooth_advanced():
    sh("am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    wait_for(lambda: "flashlight" in sh("settings", "get", "secure", "sysui_qs_tiles"),
             timeout=20, what="boutons du volet")
    tiles = sh("settings", "get", "secure", "sysui_qs_tiles").strip()
    assert tiles.startswith("flashlight,bt"), tiles       # מתקדם caché : pas de tuile non plus
    assert "wifi" not in tiles and "internet" not in tiles, f"Wi-Fi dans le volet : {tiles}"
    # Quelqu'un rajoute le Wi-Fi avec le crayon : il repart.
    sh("settings", "put", "secure", "sysui_qs_tiles", "wifi,internet,flashlight,bt")
    sh("am", "start", "-W", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
    wait_for(lambda: "wifi" not in sh("settings", "get", "secure", "sysui_qs_tiles"),
             timeout=20, what="Wi-Fi retiré du volet")


def test_08f_our_phone_app_is_the_dialer():
    for perm in ("CALL_PHONE", "READ_CALL_LOG", "WRITE_CALL_LOG", "READ_CONTACTS", "READ_PHONE_STATE"):
        sh("pm", "grant", PKG, "android.permission." + perm)
    sh("cmd", "role", "add-role-holder", "android.app.role.DIALER", PKG)

    def role_holders():
        import re
        m = re.search(r"name=android\.app\.role\.DIALER\s+holders=([^\n]*)", sh("dumpsys", "role"))
        return m.group(1) if m else ""
    try:
        wait_for(lambda: PKG in role_holders(), timeout=20, what="rôle Téléphone attribué")
    except AssertionError:
        print(sh("dumpsys", "role")[:4000])
        raise
    assert PKG in sh("telecom", "get-default-dialer"), sh("telecom", "get-default-dialer")
    # Le journal d'appels et le clavier s'ouvrent.
    sh("am", "start", "-W", "-n", f"{PKG}/.CallLogActivity")
    wait_for(lambda: "CallLogActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="journal d'appels affiché")
    sh("am", "start", "-W", "-a", "android.intent.action.DIAL", "-d", "tel:1234")
    wait_for(lambda: "DialerActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="clavier affiché")
    sh("am", "start", "-W", "-n", f"{PKG}/.LuachActivity")
    wait_for(lambda: "LuachActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="לוח עברי affiché")
    sh("am", "start", "-W", "-n", f"{PKG}/.HebrewCalendarActivity")
    wait_for(lambda: "HebrewCalendarActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="לוח שנה affiché")
    sh("input", "keyevent", "DPAD_LEFT")
    sh("input", "keyevent", "STAR")
    sh("am", "start", "-W", "-n", f"{PKG}/.SeferActivity", "--es", "mode", "tehillim")
    wait_for(lambda: "SeferActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="תהילים affiché")
    # Tehillim du jour : le texte est dans l'appli (aucun accès à Internet)
    time.sleep(1)
    sh("input", "keyevent", "ENTER")
    time.sleep(1)
    sh("input", "keyevent", "ENTER")

    def reader_text():
        sh("uiautomator", "dump", "/sdcard/ui.xml")
        return sh("cat", "/sdcard/ui.xml")
    wait_for(lambda: "Masorah" in reader_text(), timeout=20, what="Tehillim affichés sans Internet")
    sh("input", "keyevent", "HOME")


def hide_keyboard():
    if "mInputShown=true" in sh("dumpsys", "input_method"):
        sh("input", "keyevent", "BACK")
        time.sleep(1)
    sh("input", "swipe", "500", "1500", "500", "300")   # le bouton Save peut être plus bas
    time.sleep(1)


def test_08g_contacts_and_calendar_events():
    for perm in ("READ_CONTACTS", "WRITE_CONTACTS"):
        sh("pm", "grant", PKG, "android.permission." + perm)
    # Nos « אנשי קשר » s'ouvrent
    sh("am", "start", "-W", "-n", f"{PKG}/.ContactsActivity")
    wait_for(lambda: "ContactsActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="אנשי קשר affiché")
    # « Ajouter aux contacts » venant d'une autre appli : prérempli, on enregistre
    sh("am", "start", "-W", "-n", f"{PKG}/.ContactEditActivity", "-a", "android.intent.action.INSERT",
       "-t", "vnd.android.cursor.dir/contact", "--es", "name", "KosherTest", "--es", "phone", "0501234567")
    wait_for(lambda: "ContactEditActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="fiche contact affichée")
    time.sleep(1)
    hide_keyboard()
    assert wait_for(lambda: tap_text("Save"), timeout=15, what="bouton Save")

    def saved_contact():
        if "KosherTest" in sh("content", "query", "--uri", "content://com.android.contacts/contacts",
                               "--projection", "display_name"):
            return True
        return any("KosherTest" in n.get("text", "") for n in ui_nodes())   # visible dans notre liste
    try:
        wait_for(saved_contact, timeout=20, what="contact enregistré")
    except AssertionError:
        print(sh("logcat", "-d", "-t", "300", "*:W")[-6000:])
        print([n.get("text") for n in ui_nodes() if n.get("text")])
        raise
    # לוח עברי : touche « menu » = nouveau rendez-vous ce jour-là
    sh("am", "start", "-W", "-n", f"{PKG}/.HebrewCalendarActivity")
    wait_for(lambda: "HebrewCalendarActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="לוח עברי affiché")
    sh("input", "keyevent", "MENU")
    wait_for(lambda: "EventEditActivity" in sh("dumpsys", "activity", "activities"), timeout=15,
             what="nouvel événement")
    time.sleep(1)
    # on tape avec les touches : le clavier à l'écran ne doit jamais s'ouvrir tout seul
    sh("input", "tap", "540", "500")
    sh("input", "text", "Dentiste")
    time.sleep(1.5)
    assert "EventEditActivity" in current_focus(), current_focus()
    assert "mInputShown=true" not in sh("dumpsys", "input_method"), "le clavier à l'écran s'est ouvert"

    def tap_save():
        if tap_text("Save"):
            return True
        sh("input", "swipe", "500", "1500", "500", "300")
        return False
    try:
        wait_for(tap_save, timeout=20, what="bouton Save")
    except AssertionError:
        print("ECRAN:", [n.get("text") for n in ui_nodes() if n.get("text")], current_focus())
        print(sh("logcat", "-d", "-t", "400", "AndroidRuntime:E", "*:S"))
        raise
    wait_for(lambda: "Dentiste" in sh("run-as", PKG, "cat", "files/events.txt"), timeout=15,
             what="événement enregistré")
    sh("input", "keyevent", "HOME")


CONTENT_SVC = f"{PKG}/{PKG}.ContentGuardService"


def test_08h_speed_dial():
    """Touche 2 : court = composer « 2 » ; long et vide = choisir un contact ; long ensuite = appeler."""
    def top():
        return sh("dumpsys", "activity", "activities")

    def resumed(name):
        return any(name in ln for ln in top().splitlines() if "ResumedActivity" in ln)

    sh("input", "keyevent", "HOME")
    wait_for(lambda: resumed("Launcher"), timeout=15, what="accueil")
    sh("input", "keyevent", "KEYCODE_2")      # « 2 » tout seul serait le code 2 = SOFT_RIGHT
    wait_for(lambda: resumed("DialerActivity"), timeout=15, what="appui court = composeur")
    sh("input", "keyevent", "HOME")
    wait_for(lambda: resumed("Launcher"), timeout=15, what="accueil")
    sh("input", "keyevent", "--longpress", "KEYCODE_2")
    wait_for(lambda: resumed("ContactsActivity"), timeout=15, what="touche vide = choisir un contact")
    wait_for(lambda: tap_text("KosherTest"), timeout=15, what="contact choisi")
    wait_for(lambda: resumed("Launcher"), timeout=15, what="retour à l'accueil")
    sh("input", "keyevent", "--longpress", "KEYCODE_2")
    wait_for(lambda: "InCallActivity" in top() or "501234567" in sh("dumpsys", "telecom"), timeout=20,
             what="appui long = appel")
    sh("input", "keyevent", "ENDCALL")
    time.sleep(2)
    sh("input", "keyevent", "224")
    sh("input", "keyevent", "HOME")


def enable_accessibility(service):
    cur = sh("settings", "get", "secure", "enabled_accessibility_services").strip()
    svcs = [x for x in cur.split(":") if x and x != "null"]
    if service not in svcs:
        svcs.append(service)
        sh("settings", "put", "secure", "enabled_accessibility_services", ":".join(svcs))
    sh("settings", "put", "secure", "accessibility_enabled", "1")


def test_09_content_guard_blocks_forbidden_text():
    enable_accessibility(CONTENT_SVC)
    wait_for(lambda: CONTENT_SVC in sh("dumpsys", "accessibility"), timeout=20, what="service d'écran actif")
    code, _ = broadcast("TEST_WORD", "interditxyz")
    assert code == 1
    time.sleep(1)
    # Texte interdit → le téléphone doit quitter l'appli (retour à l'accueil).
    sh("input", "keyevent", "224")
    sh("am", "start", "-n", f"{TESTAPP}/.MainActivity", "--es", "showtext",
       "ce texte contient interditxyz au milieu")
    wait_for(lambda: TESTAPP not in current_focus(), timeout=15, what="retour à l'accueil sur contenu interdit")


def test_10_content_guard_leaves_normal_text():
    sh("input", "keyevent", "224")
    sh("am", "start", "-n", f"{TESTAPP}/.MainActivity", "--es", "showtext", "texte tout a fait normal et permis")
    time.sleep(4)
    assert TESTAPP in current_focus(), "une appli au contenu normal a été bloquée à tort"
    sh("input", "keyevent", "3")


CLAUDE_HTML = ("<meta name=viewport content='width=device-width'><body style='margin:0;background:white'>"
               "<form onsubmit=\"document.getElementById('o').textContent='recu:'+t.value;return false\">"
               "<textarea id=t style='width:98%;height:85vh'></textarea><button aria-label=Send>GO</button>"
               "<p id=o>vide</p></form>")


def _claude(html, page="ClaudeActivity"):
    sh("am", "start", "-W", "-n", f"{PKG}/.{page}", "--es", "html", "'" + html.replace("'", "'\\''") + "'")
    time.sleep(5)


def _screen_text():
    return " ".join(n.get("text", "") for n in ui_nodes())


def test_10a_claude_is_behind_the_code():
    """Jamais ouvert : un lien claude.ai demande le code, puis Claude est dans מתקדם."""
    sh("input", "keyevent", "224")
    sh("am", "start", "-a", "android.intent.action.VIEW", "-c", "android.intent.category.BROWSABLE",
       "-d", "https://claude.ai/login")
    wait_for(lambda: "PinActivity" in current_focus(), timeout=15, what="code demandé pour le lien Claude")
    for d in "1234":
        sh("input", "keyevent", "KEYCODE_" + d)
    time.sleep(1)
    if "PinActivity" in current_focus():
        sh("input", "keyevent", "ENTER")
    wait_for(lambda: "VaultActivity" in current_focus(), timeout=15, what="מתקדם ouvert")
    time.sleep(2)
    if SHOTS:
        os.makedirs(SHOTS, exist_ok=True)
        _shot("00_vault_claude")
    assert "ChatGPT" in _screen_text(), _screen_text()
    assert tap_text("Claude"), _screen_text()
    wait_for(lambda: "ClaudeActivity" in current_focus(), timeout=15, what="Claude ouvert depuis מתקדם")
    sh("input", "keyevent", "3")


def test_10b_claude_page_with_keys_only():
    """Pointeur, saisie aux touches puis envoi, sans toucher l'écran."""
    sh("input", "keyevent", "224")
    _claude(CLAUDE_HTML)
    assert "ClaudeActivity" in current_focus()
    sh("input", "keyevent", "ENTER")                 # le pointeur est au milieu : le champ
    time.sleep(3)
    for k in ("KEYCODE_2", "KEYCODE_5"):             # hébreu par défaut
        sh("input", "keyevent", k)
        time.sleep(1.2)
    sh("input", "keyevent", "ENTER")                 # enregistrer
    time.sleep(3)
    if "ClaudeActivity" not in current_focus() or "recu:" not in _screen_text():
        sh("input", "keyevent", "ENTER")             # le pointeur est déjà sur le bouton d'envoi
    wait_for(lambda: "recu:די" in _screen_text(), timeout=20, what="texte écrit et envoyé aux touches")
    sh("input", "keyevent", "3")


def test_10c_claude_page_is_guarded():
    """La page Claude est dans notre appli, mais son texte est surveillé quand même."""
    _claude("<p>texte normal</p>")
    assert "ClaudeActivity" in current_focus()
    _claude("<p>ce texte contient interditxyz au milieu</p>")
    wait_for(lambda: "ClaudeActivity" not in current_focus(), timeout=15, what="retour à l'accueil depuis Claude")
    _claude("<p>page suivante</p>")                  # pas remplacée par l'accueil de Claude
    wait_for(lambda: "page suivante" in _screen_text(), timeout=15, what="page ouverte après un blocage")
    sh("input", "keyevent", "3")


def test_10d_claude_login_link_opens_our_page(capfd):
    for host in ("js.hcaptcha.com", "newassets.hcaptcha.com"):      # vérification à la connexion
        out = sh("ping", "-c", "1", "-W", "3", host).lower()
        assert "unknown host" not in out and "bad address" not in out, f"{host} bloqué : {out}"
    sh("am", "start", "-a", "android.intent.action.VIEW", "-c", "android.intent.category.BROWSABLE",
       "-d", "https://claude.ai/login")
    wait_for(lambda: "ClaudeActivity" in current_focus(), timeout=15, what="lien Claude dans notre page")
    if SHOTS:
        time.sleep(20)
        os.makedirs(SHOTS, exist_ok=True)
        _shot("00_claude_login")
        with capfd.disabled():                       # ce que claude.ai affiche vraiment (pour le journal)
            print("\nPAGE CLAUDE :", _screen_text()[:1500])
    sh("input", "keyevent", "3")


def test_10e_chatgpt_page(capfd):
    """ChatGPT est dans מתקדם ; saisie aux touches (chiffres pour le code), texte surveillé, site affiché."""
    sh("input", "keyevent", "224")
    _claude("<body style='margin:0'><input inputmode=numeric style='width:98%;height:95vh' "
            "oninput=\"o.textContent='recu:'+this.value\"><p id=o>vide</p>", "ChatGptActivity")
    assert "ChatGptActivity" in current_focus()
    sh("input", "keyevent", "ENTER")
    time.sleep(3)
    for k in ("KEYCODE_2", "KEYCODE_5"):             # code reçu par e-mail : des chiffres, pas des lettres
        sh("input", "keyevent", k)
        time.sleep(1.2)
    sh("input", "keyevent", "ENTER")
    wait_for(lambda: "recu:25" in _screen_text(), timeout=20, what="code écrit aux touches")
    _claude("<p>ce texte contient interditxyz au milieu</p>", "ChatGptActivity")
    wait_for(lambda: "ChatGptActivity" not in current_focus(), timeout=15, what="retour à l'accueil depuis ChatGPT")
    # l'accueil remplace la page bloquée : c'est le vrai site
    sh("am", "start", "-W", "-n", f"{PKG}/.ChatGptActivity")
    wait_for(lambda: "ChatGptActivity" in current_focus(), timeout=15, what="ChatGPT rouvert")
    time.sleep(25)
    with capfd.disabled():
        print("\nPAGE CHATGPT :", _screen_text()[:1500])
    if SHOTS:
        os.makedirs(SHOTS, exist_ok=True)
        _shot("00_chatgpt")
    sh("am", "start", "-W", "-n", f"{PKG}/.ChatGptActivity", "-d", "https://auth.openai.com/log-in")
    time.sleep(20)
    with capfd.disabled():
        print("\nCONNEXION CHATGPT :", _screen_text()[:1500])
    if SHOTS:
        _shot("00_chatgpt_login")
    sh("input", "keyevent", "3")


def _resolves(host):
    out = sh("ping", "-c", "1", "-W", "3", host).lower()
    return "unknown host" not in out and "bad address" not in out


def test_10f_play_store_opens_then_closes(capfd):
    """Ouvert après le code : installation et téléchargement permis, puis tout se referme."""
    host = "redirector.gvt1.com"
    sh("input", "keyevent", "224")
    assert "no_install_apps" in sh("dumpsys", "user") and not _resolves(host)
    sh("am", "start", "-W", "-n", f"{PKG}/.PlayStoreActivity")
    time.sleep(2)
    if SHOTS:
        os.makedirs(SHOTS, exist_ok=True)
        _shot("00_play")
    assert tap_text("ChatGPT"), _screen_text()
    time.sleep(6)
    with capfd.disabled():
        print("\nPLAY STORE :", sh("pm", "path", "com.android.vending"), current_focus())
    assert "no_install_unknown_sources" in sh("dumpsys", "user")
    if "package:" in sh("pm", "path", "com.android.vending"):       # sur l'émulateur, un faux Play Store
        assert "hidden=true" not in sh("dumpsys", "package", "com.android.vending"), "Play Store encore caché"
    wait_for(lambda: _resolves(host), timeout=30, what="téléchargements du Play Store ouverts")
    sh("am", "start", "-W", "-n", f"{PKG}/.PlayStoreActivity")
    time.sleep(2)
    if SHOTS:
        _shot("00_play_open")
    assert tap_text("Close the Play Store") or tap_text("סגירת Play Store"), _screen_text()
    time.sleep(3)
    assert "no_install_apps" in sh("dumpsys", "user"), "installation encore permise"
    if "package:" in sh("pm", "path", "com.android.vending"):
        assert "hidden=true" in sh("dumpsys", "package", "com.android.vending"), "Play Store encore visible"
    # un autre nom de la liste, jamais demandé jusque-là : Android garde le premier en mémoire quelques minutes
    out = sh("ping", "-c", "1", "-W", "3", "dl-ssl.google.com").lower()
    assert "unknown host" in out or "bad address" in out, f"téléchargements encore permis : {out}"
    sh("input", "keyevent", "3")


# ---------------------------------------------------------------------------------------------
# Captures d'écran à la taille du Qin J36 (480 x 640, hébreu, texte 115 %) pour vérifier le
# design. Ne fait jamais échouer les tests ; seulement sur Android 13 (langue par appli).
SHOTS = os.environ.get("SHOTS_DIR")


def _shot(name):
    time.sleep(2.5)
    sh("screencap", "-p", "/sdcard/shot.png")
    adb("pull", "/sdcard/shot.png", os.path.join(SHOTS, name + ".png"))


def _add_contact(name, phone):
    sh("content", "insert", "--uri", "content://com.android.contacts/raw_contacts",
       "--bind", "account_type:n:", "--bind", "account_name:n:")
    ids = [int(x) for x in re.findall(r"_id=(\d+)", sh("content", "query", "--uri",
                                                         "content://com.android.contacts/raw_contacts",
                                                         "--projection", "_id"))]
    if not ids:
        return
    rid = str(max(ids))
    sh("content", "insert", "--uri", "content://com.android.contacts/data", "--bind", "raw_contact_id:i:" + rid,
       "--bind", "mimetype:s:vnd.android.cursor.item/name", "--bind", "data1:s:" + name)
    sh("content", "insert", "--uri", "content://com.android.contacts/data", "--bind", "raw_contact_id:i:" + rid,
       "--bind", "mimetype:s:vnd.android.cursor.item/phone_v2", "--bind", "data1:s:" + phone,
       "--bind", "data2:i:2")


def _add_call(number, kind, minutes_ago, duration, new=0):
    when = int(time.time() * 1000) - minutes_ago * 60_000
    sh("content", "insert", "--uri", "content://call_log/calls", "--bind", "number:s:" + number,
       "--bind", "type:i:%d" % kind, "--bind", "date:l:%d" % when, "--bind", "duration:l:%d" % duration,
       "--bind", "new:i:%d" % new)


def _shots_text_sizes():
    """Accueil (appel manqué, tactile bloqué) et pages principales, en moyen puis en grand."""
    for size, tag in (("בינוני", "moyen"), ("גדול", "grand")):
        # Par les réglages : l'appli propriétaire du téléphone ne peut pas être arrêtée pour relire un fichier.
        _open_look_settings("הגדרות כשר", "מראה ותפריט")
        _shot(f"33_{tag}_settings")
        assert tap_text("גודל הטקסט")
        _shot(f"34_{tag}_choose")
        assert tap_text(size)
        time.sleep(2)
        _shot(f"35_{tag}_settings_after")
        _add_call("0501234567", 3, 5, 0, new=1)
        sh("input", "keyevent", "HOME")
        time.sleep(3)
        _shot(f"20_{tag}_home_missed")
        sh("am", "start", "-n", f"{PKG}/.TouchLockActivity")
        time.sleep(4)
        _shot(f"21_{tag}_home_locked")
        sh("am", "start", "-n", f"{PKG}/.TouchLockActivity")
        time.sleep(3.5)
        sh("input", "keyevent", "HOME")
        sh("input", "keyevent", "ENTER")
        _shot(f"22_{tag}_menu")
        for n, page in (("23", "DialerActivity"), ("24", "ContactsActivity"), ("25", "HebrewCalendarActivity"),
                        ("26", "LuachActivity"), ("27", "CallLogActivity")):
            sh("am", "start", "-W", "-n", f"{PKG}/.{page}")
            _shot(f"{n}_{tag}_{page}")
        sh("input", "keyevent", "ENTER")
        _shot(f"28_{tag}_call_details")
        sh("am", "start", "-W", "-n", f"{PKG}/.DialerActivity")
        for d in "0771234567":
            sh("input", "keyevent", "KEYCODE_" + d)
        _shot(f"29_{tag}_dialer_number")
        for mode in ("siddur", "tehillim"):
            sh("am", "start", "-S", "-W", "-n", f"{PKG}/.SeferActivity", "--es", "mode", mode)
            _shot(f"30_{tag}_{mode}")
        sh("input", "keyevent", "ENTER")             # la 1re touche quitte seulement le mode tactile
        time.sleep(1)
        sh("input", "keyevent", "ENTER")
        _shot(f"31_{tag}_reader")
        adb("emu", "gsm", "call", "0501234567")
        time.sleep(4)
        sh("am", "start", "-n", f"{PKG}/.InCallActivity")
        sh("input", "keyevent", "CALL")
        time.sleep(2)
        _shot(f"32_{tag}_in_call")
        adb("emu", "gsm", "cancel", "0501234567")
        time.sleep(3)


def _open_look_settings(settings, look):
    """Le vrai chemin : composer *#code#, puis « הגדרות כשר », puis « מראה ותפריט »."""
    sh("am", "start", "-W", "-n", f"{PKG}/.DialerActivity")
    time.sleep(1)
    sh("input", "keyevent", *["DEL"] * 20)           # un numéro déjà tapé
    for k in ("STAR", "POUND", "KEYCODE_1", "KEYCODE_2", "KEYCODE_3", "KEYCODE_4", "POUND"):
        sh("input", "keyevent", k)
    wait_for(lambda: tap_text(settings), timeout=15, what="הגדרות כשר")
    wait_for(lambda: tap_text(look), timeout=15, what="page Apparence")
    time.sleep(1.5)


def test_98_text_size_setting():
    """Réglages → Apparence → taille du texte : le texte grandit tout de suite, et partout."""
    def height(text):
        for n in ui_nodes():
            if n.get("text", "") == text:
                y = list(map(int, re.findall(r"\d+", n.get("bounds"))))
                return y[3] - y[1]
        return 0

    def choose(size):
        assert wait_for(lambda: tap_text("Text size"), timeout=15, what="ligne « Text size »")
        time.sleep(1)
        assert wait_for(lambda: tap_text(size), timeout=15, what=size)
        time.sleep(2)

    def contact_height():
        sh("am", "start", "-W", "-n", f"{PKG}/.ContactsActivity")
        return wait_for(lambda: height("KosherTest"), timeout=15, what="contact affiché")

    _open_look_settings("Kosher settings", "Look and menu")
    choose("Small")
    small = height("Text size")
    choose("Large")
    large = height("Text size")
    assert small > 0 and large > small * 1.2, f"le texte n'a pas grandi : {small} -> {large}"
    big = contact_height()
    _open_look_settings("Kosher settings", "Look and menu")
    choose("Medium")
    assert contact_height() < big, "les autres pages ne suivent pas la taille choisie"
    sh("input", "keyevent", "HOME")


def test_98b_missed_call_in_the_middle_and_no_lock_label():
    """Accueil : l'appel manqué au milieu ; tactile bloqué, rien n'est écrit."""
    sh("pm", "grant", PKG, "android.permission.WRITE_CALL_LOG")
    _add_call("0501234567", 3, 5, 0, new=1)
    sh("input", "keyevent", "HOME")

    def missed():
        nodes = ui_nodes()
        bottom = max(int(re.findall(r"\d+", n.get("bounds"))[3]) for n in nodes)
        for n in nodes:
            if "issed call" in n.get("text", ""):
                y = list(map(int, re.findall(r"\d+", n.get("bounds"))))
                return (y[1] + y[3]) / 2 / bottom
        return None
    where = wait_for(missed, timeout=20, what="appel manqué sur l'accueil")
    assert 0.2 < where < 0.65, f"appel manqué trop bas : {where:.2f}"
    sh("am", "start", "-n", f"{PKG}/.TouchLockActivity")
    try:
        time.sleep(5)
        sh("input", "keyevent", "HOME")
        time.sleep(2)
        texts = " ".join(n.get("text", "") for n in ui_nodes())
        assert "locked" not in texts.lower() and "issed call" not in texts, texts
    finally:
        sh("am", "start", "-n", f"{PKG}/.TouchLockActivity")
        time.sleep(3.5)
        sh("content", "delete", "--uri", "content://call_log/calls", "--where", "new=1")
    sh("input", "keyevent", "HOME")


def test_99_screenshots_qin_size():
    if not SHOTS:
        return
    try:
        if int(sh("getprop", "ro.build.version.sdk").strip() or 0) < 33:
            return
    except ValueError:
        return
    os.makedirs(SHOTS, exist_ok=True)
    try:
        for perm in ("READ_CONTACTS", "WRITE_CONTACTS", "READ_CALL_LOG", "WRITE_CALL_LOG"):
            sh("pm", "grant", PKG, "android.permission." + perm)
        for name, phone in (("חנה", "0501234567"), ("דוד", "0527654321"), ("אבא", "0549876543"),
                            ("משה", "0533334444"), ("רבקה", "0581112222"), ("Avi", "0505556666")):
            _add_contact(name, phone)
        _add_call("0501234567", 3, 25, 0)            # חנה : manqué
        _add_call("0501234567", 1, 70, 125)          # חנה : reçu
        _add_call("0501234567", 2, 190, 42)          # חנה : composé
        _add_call("0778889999", 1, 240, 61)          # inconnu
        _add_call("0527654321", 2, 60 * 26, 300)     # דוד hier
        sh("cmd", "locale", "set-app-locales", PKG, "--user", "0", "--locales", "he-IL")
        sh("wm", "size", "480x640")
        sh("wm", "density", "240")
        sh("settings", "put", "system", "font_scale", "1.15")
        sh("am", "force-stop", PKG)
        time.sleep(2)

        sh("am", "start", "-W", "-n", f"{PKG}/.HebrewCalendarActivity")
        _shot("01_calendar")
        sh("input", "keyevent", "DPAD_LEFT")
        sh("input", "keyevent", "DPAD_LEFT")
        _shot("02_calendar_moved")
        sh("input", "keyevent", "ENTER")
        _shot("03_day")
        sh("input", "keyevent", "BACK")
        sh("am", "start", "-W", "-n", f"{PKG}/.ContactsActivity")
        _shot("04_contacts")
        sh("input", "keyevent", "KEYCODE_3")
        _shot("04b_contacts_search")
        sh("input", "keyevent", "BACK")
        sh("am", "start", "-W", "-n", f"{PKG}/.ContactsActivity")
        sh("input", "keyevent", "ENTER")
        time.sleep(1)
        sh("input", "keyevent", "ENTER")
        _shot("05_contact")
        sh("input", "keyevent", "BACK")
        sh("am", "start", "-W", "-n", f"{PKG}/.ContactEditActivity", "-a", "android.intent.action.INSERT",
           "-t", "vnd.android.cursor.dir/contact", "--es", "phone", "0501230000")
        time.sleep(1)
        hide_keyboard()
        _shot("06_contact_new")
        sh("input", "keyevent", "BACK")
        sh("am", "start", "-W", "-n", f"{PKG}/.CallLogActivity")
        _shot("07_calls")
        sh("input", "keyevent", "ENTER")
        time.sleep(1)
        sh("input", "keyevent", "ENTER")
        _shot("08_call_details")
        sh("input", "keyevent", "BACK")
        sh("am", "start", "-W", "-n", f"{PKG}/.DialerActivity")
        _shot("09_dialer")
        for d in "0771234567":
            sh("input", "keyevent", "KEYCODE_" + d)
        _shot("09b_dialer_number")
        sh("input", "keyevent", "CALL")              # on appelle un numéro inconnu
        time.sleep(3)
        _shot("09c_calling_unknown")
        sh("input", "keyevent", "ENDCALL")
        time.sleep(3)
        sh("input", "keyevent", "224")
        sh("am", "start", "-W", "-n", f"{PKG}/.DialerActivity", "-a", "android.intent.action.DIAL", "-d", "tel:050")
        _shot("09d_dialer_results")
        sh("am", "start", "-W", "-n", f"{PKG}/.CameraActivity")
        _shot("10_camera")
        sh("input", "keyevent", "ENTER")             # une photo
        time.sleep(2)
        sh("input", "keyevent", "POUND")
        _shot("11_gallery")
        sh("input", "keyevent", "DPAD_DOWN")
        sh("input", "keyevent", "ENTER")
        _shot("12_photo")
        sh("input", "keyevent", "BACK")
        # Un vrai appel (simulé par l'émulateur) : ça sonne, en conversation, clavier ouvert
        adb("emu", "gsm", "call", "0501234567")
        time.sleep(4)
        sh("am", "start", "-n", f"{PKG}/.InCallActivity")
        _shot("13_ringing")
        sh("input", "keyevent", "CALL")
        time.sleep(2)
        _shot("14_in_call")
        for k in ("DPAD_RIGHT", "DPAD_RIGHT", "DPAD_LEFT", "DPAD_LEFT", "ENTER", "KEYCODE_1", "KEYCODE_2"):
            sh("input", "keyevent", k)
        _shot("15_in_call_keypad")
        adb("emu", "gsm", "cancel", "0501234567")
        time.sleep(3)
        _shots_text_sizes()
    except Exception as e:                              # jamais bloquant
        import warnings
        warnings.warn(f"captures : {e}")
    finally:
        sh("wm", "size", "reset")
        sh("wm", "density", "reset")
        sh("settings", "put", "system", "font_scale", "1.0")
        sh("input", "keyevent", "HOME")


def test_99b_touch_lock_hides_notifications():
    """Tactile bloqué (appui long sur la touche du côté → « נעילת מגע ») : notifications cachées
    (mode « Ne pas déranger », sauf appels) ; débloqué : tout revient comme avant."""
    before = sh("settings", "get", "global", "zen_mode").strip()
    sh("am", "start", "-n", f"{PKG}/.TouchLockActivity")
    try:
        wait_for(lambda: sh("settings", "get", "global", "zen_mode").strip() == "1", timeout=15,
                 what="notifications cachées (zen_mode=1)")
    finally:
        time.sleep(3.5)                                   # une 2e pression trop rapide est ignorée
        sh("am", "start", "-n", f"{PKG}/.TouchLockActivity")
    wait_for(lambda: sh("settings", "get", "global", "zen_mode").strip() == (before or "0"), timeout=15,
             what="notifications revenues")
    sh("input", "keyevent", "HOME")


def side_key():
    """Ce que fait le Qin quand on tient la touche du côté (launchDQShortcut) : l'entrée « appli » du
    Gardien, avec NEW_TASK | CLEAR_TASK."""
    out = sh("cmd", "package", "resolve-activity", "--brief", "-a", "android.intent.action.MAIN",
             "-c", "android.intent.category.LAUNCHER", PKG)
    entry = out.splitlines()[-1].strip()
    assert "TouchLockActivity" in entry, out
    sh("am", "start", "-f", "0x10008000", "-a", "android.intent.action.MAIN",
       "-c", "android.intent.category.LAUNCHER", "-n", entry)


def touch_works():
    """Un vrai doigt sur « Contacts », en bas de l'accueil : la page s'ouvre ?"""
    sh("input", "keyevent", "HOME")
    time.sleep(2)
    # en hébreu quand les captures (test_99) sont passées avant
    assert tap_text("Contacts") or tap_text("אנשי קשר"), "« Contacts » introuvable sur l'accueil"
    time.sleep(3)
    opened = "ContactsActivity" in current_focus()
    sh("input", "keyevent", "HOME")
    return opened


def test_99b2_side_key_really_blocks_touch():
    """La touche du côté bloque et rend vraiment le tactile : normalement et juste après une
    mise à jour."""
    assert touch_works()
    side_key()
    time.sleep(2)
    assert not touch_works(), "tactile encore actif"
    side_key()
    time.sleep(1.5)                                  # moins de 3 s : la 2e pression compte aussi
    side_key()
    time.sleep(2)
    assert not touch_works(), "deux pressions rapprochées : une s'est perdue"
    side_key()
    time.sleep(2)
    assert touch_works(), "tactile pas rendu"

    adb("install", "-r", "-t", APP_APK, timeout=300)  # mise à jour, comme provision.bat
    time.sleep(10)
    side_key()
    time.sleep(3)
    assert not touch_works(), "tactile actif après une mise à jour"
    side_key()
    time.sleep(2)
    assert touch_works(), "tactile pas rendu après une mise à jour"


def test_99c_simple_camera_and_gallery():
    """« מצלמה » et « גלריה » à nous ; l'appareil photo d'origine (qui permet de partager) est caché."""
    for perm in ("CAMERA", "READ_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES"):   # comme provision.bat
        sh("pm", "grant", PKG, "android.permission." + perm)
    sh("am", "start", "-W", "-n", f"{PKG}/.CameraActivity")
    wait_for(lambda: "CameraActivity" in current_focus(), timeout=15, what="caméra simple ouverte")
    time.sleep(1)
    sh("input", "keyevent", "POUND")                 # # dans la caméra = notre galerie
    wait_for(lambda: "GalleryActivity" in current_focus(), timeout=15, what="galerie simple ouverte")
    sh("input", "keyevent", "HOME")
    if "package:com.android.camera2" in sh("pm", "list", "packages", "-s", "-u"):
        wait_for(lambda: "hidden=true" in sh("dumpsys", "package", "com.android.camera2"), timeout=40,
                 what="appareil photo d'origine caché")


def test_99d_claude_page_can_use_the_microphone():
    """Le micro est donné à la page, la caméra est refusée, et le micro se ferme quand on quitte."""
    def page(media):
        return ("<p id=o>attente</p><script>navigator.mediaDevices.getUserMedia({" + media + ":true}).then("
                "function(s){window.s=s;o.textContent='media ouvert';var t=setInterval(function(){"
                "if(s.getTracks()[0].readyState=='ended'){clearInterval(t);o.textContent='media ferme';}},300);},"
                "function(e){o.textContent='refus '+e.name;})</script>")
    # en dernier : l'émulateur Android 13 s'arrête parfois ici, sans gêner les autres tests
    _claude(page("audio"))
    wait_for(lambda: "media ouvert" in _screen_text() or "refus" in _screen_text(), timeout=20, what="réponse du micro")
    assert "media ouvert" in _screen_text(), _screen_text()
    sh("input", "keyevent", "3")
    time.sleep(3)
    sh("am", "start", "-W", "-n", f"{PKG}/.ClaudeActivity")
    time.sleep(3)
    wait_for(lambda: "ClaudeActivity" in current_focus() and "media ouvert" not in _screen_text(),
             timeout=15, what="micro fermé en quittant la page")
    _claude(page("video"))
    # l'émulateur n'a pas de caméra : le refus peut venir de là (NotFoundError) ou de notre page
    wait_for(lambda: "refus" in _screen_text(), timeout=20, what="caméra refusée")
    print("CAMERA :", _screen_text()[:200])
    sh("input", "keyevent", "3")
