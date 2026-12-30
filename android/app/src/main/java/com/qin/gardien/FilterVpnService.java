package com.qin.gardien;

import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Locale;
import java.util.Set;

/**
 * Filtre réseau local, couche 1 : un petit VPN sur le téléphone qui ne regarde
 * que les requêtes DNS (« quelle est l'adresse de tel domaine ? »).
 *
 * - Un domaine de pub ou interdit → on répond « inconnu » (NXDOMAIN) : rien ne
 *   se charge.
 * - Un domaine autorisé → on transmet la question au vrai DNS et on renvoie la
 *   réponse.
 *
 * Tout le reste du trafic n'est pas intercepté (il passe normalement). On ne lit
 * aucun contenu, on n'enregistre rien, on n'envoie rien ailleurs : on regarde un
 * nom de domaine et on dit oui ou non. Démarré tout seul par le propriétaire de
 * l'appareil (always-on VPN), sans action de l'utilisateur.
 */
public class FilterVpnService extends VpnService {

    private static final String TAG = "QinFilter";
    static final String ACTION_STOP = "com.qin.gardien.FILTER_STOP";
    /** Relit les réglages (mode fermé / listes) sans couper le tunnel. */
    static final String ACTION_RELOAD = "com.qin.gardien.FILTER_RELOAD";

    // Adresses internes du tunnel (ne servent qu'à capter le DNS).
    private static final String TUN_ADDR = "10.111.0.1";
    private static final String TUN_DNS = "10.111.0.2";
    private static final String UPSTREAM = "8.8.8.8";
    /** Sites ouverts à la main : DNS « famille » de Cloudflare, qui refuse les sites pour adultes et les virus. */
    private static final String UPSTREAM_FAMILY = "1.1.1.3";

    static volatile boolean running = false;

    /** Questions DNS traitées en même temps (au-delà, la file attend ; pleine, l'appli réessaiera). */
    private final java.util.concurrent.ThreadPoolExecutor queries = queryPool();

    private static java.util.concurrent.ThreadPoolExecutor queryPool() {
        java.util.concurrent.ThreadPoolExecutor p = new java.util.concurrent.ThreadPoolExecutor(8, 8,
                30, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(256),
                new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy());
        p.allowCoreThreadTimeOut(true);
        return p;
    }

    private ParcelFileDescriptor iface;
    private Thread worker;

    /** Derniers domaines bloqués (pour les autoriser d'un appui dans les réglages). */
    private static final java.util.LinkedHashMap<String, Long> RECENT_BLOCKED = new java.util.LinkedHashMap<>();

    static void noteBlocked(String domain) {
        if (domain == null || domain.isEmpty()) return;
        synchronized (RECENT_BLOCKED) {
            RECENT_BLOCKED.remove(domain);
            RECENT_BLOCKED.put(domain, System.currentTimeMillis());
            while (RECENT_BLOCKED.size() > 40) {
                RECENT_BLOCKED.remove(RECENT_BLOCKED.keySet().iterator().next());
            }
        }
    }

    /** Les domaines bloqués, le plus récent d'abord. */
    static java.util.List<String> recentBlocked() {
        synchronized (RECENT_BLOCKED) {
            java.util.List<String> out = new java.util.ArrayList<>(RECENT_BLOCKED.keySet());
            java.util.Collections.reverse(out);
            return out;
        }
    }

    static void forgetBlocked(String domain) {
        synchronized (RECENT_BLOCKED) {
            RECENT_BLOCKED.remove(domain);
        }
    }

    /** Applis avec Internet ouvert (hors filtre), telles qu'appliquées à l'interface actuelle. */
    private Set<String> openAppsApplied = new java.util.HashSet<>();

    private volatile boolean whitelistMode;
    private volatile Set<String> blocklist;
    private volatile Set<String> userDomains;
    private volatile Set<String> words;

    private void loadRules() {
        whitelistMode = Policy.filterWhitelist(this);
        blocklist = Policy.filterBlocklist(this);
        userDomains = Policy.userDomains(this);
        words = Policy.contentWords(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stop();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_RELOAD.equals(intent.getAction()) && running) {
            loadRules();
            if (!openAppsApplied.equals(Policy.openInternetApps(this))) {
                // La liste des applis hors filtre ne se change qu'en recréant l'interface.
                restart();
                return START_STICKY;
            }
            Log.i(TAG, "règles rechargées (whitelist=" + whitelistMode + ")");
            return START_STICKY;
        }
        start();
        return START_STICKY;
    }

    private void start() {
        if (running) return;
        loadRules();
        try {
            Builder b = new Builder()
                    .setSession("Filtre")
                    .addAddress(TUN_ADDR, 32)
                    .addDnsServer(TUN_DNS)
                    .addRoute(TUN_DNS, 32)   // on ne capte QUE le DNS ; le reste passe normalement
                    .setBlocking(true)
                    .setMtu(1500);
            Set<String> open = Policy.openInternetApps(this);
            Set<String> applied = new java.util.HashSet<>();
            for (String pkg : open) {
                try {
                    b.addDisallowedApplication(pkg);    // cette appli n'utilise pas le filtre
                    applied.add(pkg);
                } catch (Exception ignored) {
                    // pas installée : on l'ajoutera au prochain redémarrage du filtre
                }
            }
            openAppsApplied = open;
            iface = b.establish();
            if (iface == null) {
                Log.w(TAG, "interface VPN non établie");
                return;
            }
            running = true;
            worker = new Thread(this::loop, "filter-dns");
            worker.start();
            Log.i(TAG, "filtre actif (whitelist=" + whitelistMode + ")");
        } catch (Exception e) {
            Log.e(TAG, "démarrage filtre", e);
            stop();
        }
    }

    private void stop() {
        running = false;
        if (worker != null) worker.interrupt();
        closeIface();
        stopSelf();
    }

    private void restart() {
        running = false;
        if (worker != null) {
            worker.interrupt();
        }
        closeIface();
        if (worker != null) {
            try {
                worker.join(2000);
            } catch (InterruptedException ignored) {
            }
        }
        start();
    }

    private void closeIface() {
        try {
            if (iface != null) iface.close();
        } catch (Exception ignored) {
        }
        iface = null;
    }

    @Override
    public void onDestroy() {
        running = false;
        queries.shutdownNow();
        closeIface();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- boucle

    private void loop() {
        try (FileInputStream in = new FileInputStream(iface.getFileDescriptor());
             FileOutputStream out = new FileOutputStream(iface.getFileDescriptor())) {
            byte[] buf = new byte[32767];
            while (running) {
                int n;
                try {
                    n = in.read(buf);
                } catch (Exception e) {
                    if (!running) break;
                    continue;
                }
                if (n <= 0) continue;
                try {
                    // Une question à la fois ferait attendre toute la page derrière un seul nom lent.
                    byte[] pkt = java.util.Arrays.copyOf(buf, n);
                    queries.execute(() -> {
                        try {
                            handlePacket(pkt, pkt.length, out);
                        } catch (Exception e) {
                            // un paquet raté ne doit jamais couper le filtre
                        }
                    });
                } catch (Exception e) {
                    // un paquet raté ne doit jamais couper le filtre
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "boucle filtre", e);
        }
    }

    private void handlePacket(byte[] pkt, int len, FileOutputStream out)
            throws Exception {
        if (len < 28) return;
        int version = (pkt[0] & 0xF0) >> 4;
        if (version != 4) return;                      // IPv4 seulement (pas de DNS IPv6 annoncé)
        int ihl = (pkt[0] & 0x0F) * 4;
        int protocol = pkt[9] & 0xFF;
        if (protocol != 17) return;                    // UDP seulement
        int udp = ihl;
        int dstPort = ((pkt[udp + 2] & 0xFF) << 8) | (pkt[udp + 3] & 0xFF);
        if (dstPort != 53) return;                     // DNS seulement
        int dnsStart = udp + 8;
        if (dnsStart >= len) return;

        String domain = parseDomain(pkt, dnsStart, len);
        boolean allowed = isAllowed(domain);

        byte[] dns = new byte[len - dnsStart];
        System.arraycopy(pkt, dnsStart, dns, 0, dns.length);

        byte[] response;
        if (allowed) {
            boolean known = domain == null
                    || matches(domain.toLowerCase(Locale.ROOT), Policy.KOSHER_DOMAINS);
            response = forward(dns, known ? UPSTREAM : UPSTREAM_FAMILY);
            if (response == null) return;              // pas de réponse : on laisse tomber (l'appli réessaiera)
        } else {
            noteBlocked(domain == null ? null : domain.toLowerCase(Locale.ROOT));
            response = nxdomain(dns);
        }
        writeBack(pkt, ihl, udp, response, out);
    }

    private boolean isAllowed(String domain) {
        if (domain == null) return true;
        domain = domain.toLowerCase(Locale.ROOT);
        if (matches(domain, Policy.AD_DOMAINS)) return false;   // pubs : jamais
        if (Policy.playOpen(this) && matches(domain, Policy.PLAY_DOMAINS)) return true;
        if (whitelistMode) {
            return whitelisted(domain, userDomains, blocklist, words);
        }
        return !matches(domain, blocklist);
    }

    /** Liste livrée, ou ouvert à la main ; un site grave ouvert autrefois est refermé (pur, testable). */
    static boolean whitelisted(String domain, Set<String> user, Set<String> blocked, Set<String> words) {
        if (matches(domain, Policy.KOSHER_DOMAINS)) return true;
        return matches(domain, user) && !Policy.neverOpen(domain, blocked, words);
    }

    /** Vrai si le domaine est dans la liste, ou en est un sous-domaine. */
    static boolean matches(String domain, Set<String> list) {
        if (list == null) return false;
        String d = domain;
        while (true) {
            if (list.contains(d)) return true;
            int dot = d.indexOf('.');
            if (dot < 0) return false;
            d = d.substring(dot + 1);
        }
    }

    /** Une prise par question : une réponse en retard ne peut plus être prise pour la suivante. */
    private byte[] forward(byte[] dns, String server) {
        try (DatagramSocket upstream = new DatagramSocket()) {
            protect(upstream);
            upstream.setSoTimeout(5000);
            InetAddress up = InetAddress.getByName(server);
            upstream.connect(up, 53);
            upstream.send(new DatagramPacket(dns, dns.length, up, 53));
            byte[] in = new byte[32767];
            DatagramPacket resp = new DatagramPacket(in, in.length);
            upstream.receive(resp);
            byte[] out = new byte[resp.getLength()];
            System.arraycopy(in, 0, out, 0, resp.getLength());
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- DNS

    static String parseDomain(byte[] pkt, int dnsStart, int len) {
        int p = dnsStart + 12;                          // en-tête DNS = 12 octets
        StringBuilder sb = new StringBuilder();
        while (p < len) {
            int l = pkt[p] & 0xFF;
            if (l == 0) break;
            if ((l & 0xC0) != 0) break;                 // compression : rare dans une question
            p++;
            if (p + l > len) break;
            if (sb.length() > 0) sb.append('.');
            for (int i = 0; i < l; i++) sb.append((char) (pkt[p + i] & 0xFF));
            p += l;
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** Transforme la requête en réponse « domaine inconnu » (NXDOMAIN). */
    static byte[] nxdomain(byte[] query) {
        byte[] r = query.clone();
        if (r.length < 4) return r;
        r[2] = (byte) 0x81;        // QR=1, Opcode=0, AA=0, TC=0, RD=1
        r[3] = (byte) 0x83;        // RA=1, Z=0, RCODE=3 (NXDOMAIN)
        // ANCOUNT / NSCOUNT / ARCOUNT = 0 (on garde QDCOUNT)
        for (int i = 6; i < 12 && i < r.length; i++) r[i] = 0;
        return r;
    }

    // ---------------------------------------------------------------- écriture IP/UDP

    private void writeBack(byte[] req, int ihl, int udp, byte[] dns, FileOutputStream out)
            throws Exception {
        int total = ihl + 8 + dns.length;
        byte[] pkt = new byte[total];
        // En-tête IP : on recopie celui de la requête et on inverse source/destination.
        System.arraycopy(req, 0, pkt, 0, ihl);
        pkt[2] = (byte) (total >> 8);
        pkt[3] = (byte) total;
        for (int i = 0; i < 4; i++) {           // src <-> dst
            byte t = pkt[12 + i];
            pkt[12 + i] = pkt[16 + i];
            pkt[16 + i] = t;
        }
        pkt[10] = 0; pkt[11] = 0;               // checksum IP à recalculer
        int ipc = checksum(pkt, 0, ihl);
        pkt[10] = (byte) (ipc >> 8);
        pkt[11] = (byte) ipc;
        // En-tête UDP : ports inversés.
        int sp = ((req[udp] & 0xFF) << 8) | (req[udp + 1] & 0xFF);
        int dp = ((req[udp + 2] & 0xFF) << 8) | (req[udp + 3] & 0xFF);
        int ulen = 8 + dns.length;
        pkt[ihl] = (byte) (dp >> 8); pkt[ihl + 1] = (byte) dp;
        pkt[ihl + 2] = (byte) (sp >> 8); pkt[ihl + 3] = (byte) sp;
        pkt[ihl + 4] = (byte) (ulen >> 8); pkt[ihl + 5] = (byte) ulen;
        pkt[ihl + 6] = 0; pkt[ihl + 7] = 0;     // checksum UDP optionnel en IPv4 → 0
        System.arraycopy(dns, 0, pkt, ihl + 8, dns.length);
        synchronized (out) {
            out.write(pkt, 0, total);
        }
    }

    static int checksum(byte[] data, int offset, int length) {
        int sum = 0;
        for (int i = 0; i < length; i += 2) {
            int hi = data[offset + i] & 0xFF;
            int lo = (i + 1 < length) ? (data[offset + i + 1] & 0xFF) : 0;
            sum += (hi << 8) | lo;
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        return ~sum & 0xFFFF;
    }

    // ---------------------------------------------------------------- contrôle

    static void startFilter(Context c) {
        c.startService(new Intent(c, FilterVpnService.class));
    }

    static void stopFilter(Context c) {
        c.startService(new Intent(c, FilterVpnService.class).setAction(ACTION_STOP));
    }
}
