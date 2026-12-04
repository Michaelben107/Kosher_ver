package com.qin.gardien;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

public class FilterTest {

    private static Set<String> set(String... s) {
        Set<String> out = new HashSet<>();
        for (String x : s) out.add(x);
        return out;
    }

    @Test
    public void matchesDomainAndSubdomains() {
        Set<String> list = set("doubleclick.net", "ads.example.com");
        assertTrue(FilterVpnService.matches("doubleclick.net", list));
        assertTrue(FilterVpnService.matches("g.doubleclick.net", list));
        assertTrue(FilterVpnService.matches("a.b.doubleclick.net", list));
        assertTrue(FilterVpnService.matches("ads.example.com", list));
        assertFalse(FilterVpnService.matches("example.com", list));          // parent non bloqué
        assertFalse(FilterVpnService.matches("notdoubleclick.net", list));   // pas un sous-domaine
        assertFalse(FilterVpnService.matches("doubleclick.net.evil.com", list));
        assertFalse(FilterVpnService.matches("waze.com", list));
    }

    /** Construit un paquet DNS minimal (en-tête + question) pour un domaine. */
    private static byte[] query(String domain) {
        byte[] head = {0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0};
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        b.write(head, 0, head.length);
        for (String label : domain.split("\\.")) {
            b.write(label.length());
            for (char ch : label.toCharArray()) b.write(ch);
        }
        b.write(0);
        b.write(0); b.write(1);   // QTYPE A
        b.write(0); b.write(1);   // QCLASS IN
        return b.toByteArray();
    }

    @Test
    public void parseDomainReadsQuestion() {
        byte[] dns = query("ads.doubleclick.net");
        // le paquet IP factice : 20 octets IP + 8 UDP, le DNS commence à 28
        byte[] pkt = new byte[28 + dns.length];
        System.arraycopy(dns, 0, pkt, 28, dns.length);
        assertEquals("ads.doubleclick.net", FilterVpnService.parseDomain(pkt, 28, pkt.length));
    }

    @Test
    public void parseDomainEmpty() {
        byte[] dns = {0x12, 0x34, 0x01, 0x00, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] pkt = new byte[28 + dns.length];
        System.arraycopy(dns, 0, pkt, 28, dns.length);
        assertNull(FilterVpnService.parseDomain(pkt, 28, pkt.length));
    }

    @Test
    public void nxdomainKeepsQuestionSetsError() {
        byte[] q = query("waze.com");
        byte[] r = FilterVpnService.nxdomain(q);
        assertEquals((byte) 0x81, r[2]);              // QR=1, RD=1
        assertEquals((byte) 0x83, r[3]);              // RA=1, RCODE=3
        assertEquals(0, r[6]); assertEquals(0, r[7]); // ANCOUNT=0
        assertEquals(q[0], r[0]); assertEquals(q[1], r[1]); // même identifiant
    }

    @Test
    public void checksumKnownValue() {
        // En-tête IP d'exemple (RFC 1071) : checksum attendu 0xB861
        byte[] ip = {0x45, 0x00, 0x00, 0x73, 0x00, 0x00, 0x40, 0x00, 0x40, 0x11,
                0x00, 0x00, (byte) 0xc0, (byte) 0xa8, 0x00, 0x01, (byte) 0xc0, (byte) 0xa8, 0x00, (byte) 0xc7};
        int c = FilterVpnService.checksum(ip, 0, ip.length);
        assertEquals(0xB861, c);
    }
}
