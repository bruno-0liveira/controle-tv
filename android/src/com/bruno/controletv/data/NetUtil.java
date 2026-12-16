package com.bruno.controletv.data;

import java.util.ArrayList;
import java.util.List;

/** Matemática de rede pura (sem Android), testável na JVM. */
public final class NetUtil {
    private NetUtil() {}

    public static long ipToLong(String ip) {
        if (ip == null) throw new IllegalArgumentException("IP nulo");
        String[] p = ip.trim().split("\\.");
        if (p.length != 4) throw new IllegalArgumentException("IP inválido: " + ip);
        long v = 0;
        for (String part : p) {
            if (part.isEmpty() || part.length() > 3)
                throw new IllegalArgumentException("IP inválido: " + ip);
            int n;
            try { n = Integer.parseInt(part); }
            catch (NumberFormatException e) { throw new IllegalArgumentException("IP inválido: " + ip); }
            if (n < 0 || n > 255) throw new IllegalArgumentException("IP inválido: " + ip);
            v = (v << 8) | n;
        }
        return v;
    }

    public static boolean isValidIp(String ip) {
        try { ipToLong(ip); return true; } catch (RuntimeException e) { return false; }
    }

    /** IP de rede local (RFC1918/link-local/CGNAT) — v3.3. */
    public static boolean isPrivateIp(String ip) {
        try {
            long v = ipToLong(ip);
            long a = (v >> 24) & 0xff;
            long b = (v >> 16) & 0xff;
            return a == 10
                    || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168)
                    || (a == 169 && b == 254)
                    || (a == 100 && b >= 64 && b <= 127);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static String longToIp(long v) {
        return ((v >> 24) & 0xff) + "." + ((v >> 16) & 0xff) + "."
             + ((v >> 8) & 0xff) + "." + (v & 0xff);
    }

    public static int prefixFromNetmask(long mask) {
        int bits = 0;
        for (int i = 31; i >= 0; i--) {
            if (((mask >> i) & 1) == 1) bits++;
            else break;
        }
        return bits;
    }

    public static long maskFromPrefix(int prefix) {
        if (prefix <= 0) return 0L;
        if (prefix >= 32) return 0xffffffffL;
        return (0xffffffffL << (32 - prefix)) & 0xffffffffL;
    }

    /**
     * Hosts a varrer. Se a rede for maior que /24 (ex.: /16), varremos só o
     * /24 que contém o celular — é onde a TV de casa praticamente sempre está,
     * e evita varrer 65 mil endereços. Redes menores que /24 são varridas
     * inteiras. Exclui rede, broadcast e o próprio celular.
     */
    public static List<String> scanTargets(String ownIp, int prefix) {
        long ip = ipToLong(ownIp);
        int effective = prefix;
        if (effective < 24) effective = 24;
        if (effective > 30) effective = 30;
        long mask = maskFromPrefix(effective);
        long network = ip & mask;
        long broadcast = network | (~mask & 0xffffffffL);
        List<String> out = new ArrayList<>();
        for (long h = network + 1; h < broadcast; h++) {
            if (h != ip) out.add(longToIp(h));
        }
        return out;
    }

    public static String directedBroadcast(String ownIp, int prefix) {
        long ip = ipToLong(ownIp);
        int effective = Math.max(0, Math.min(32, prefix));
        long mask = maskFromPrefix(effective);
        return longToIp((ip & mask) | (~mask & 0xffffffffL));
    }

    /** "AA:BB:CC:DD:EE:FF" (ou com '-') -> 6 bytes. */
    public static byte[] parseMac(String mac) {
        if (mac == null) throw new IllegalArgumentException("MAC nulo");
        String[] p = mac.trim().split("[:\\-]");
        if (p.length != 6) throw new IllegalArgumentException("MAC inválido: " + mac);
        byte[] out = new byte[6];
        for (int i = 0; i < 6; i++) {
            int v = Integer.parseInt(p[i], 16);
            if (v < 0 || v > 255) throw new IllegalArgumentException("MAC inválido: " + mac);
            out[i] = (byte) v;
        }
        return out;
    }

    public static boolean isValidMac(String mac) {
        try { parseMac(mac); return true; } catch (RuntimeException e) { return false; }
    }

    /** Pacote mágico Wake-on-LAN: 6x 0xFF + MAC repetido 16 vezes (102 bytes). */
    public static byte[] wolPacket(String mac) {
        byte[] m = parseMac(mac);
        byte[] pkt = new byte[102];
        for (int i = 0; i < 6; i++) pkt[i] = (byte) 0xff;
        for (int i = 0; i < 16; i++) System.arraycopy(m, 0, pkt, 6 + i * 6, 6);
        return pkt;
    }
}
