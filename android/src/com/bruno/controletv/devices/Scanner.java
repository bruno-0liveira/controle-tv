package com.bruno.controletv.devices;

import com.bruno.controletv.data.Diag;
import com.bruno.controletv.data.NetUtil;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.domain.Format;
import com.bruno.controletv.devices.samsung.SamsungProtocol;
import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.devices.samsung.WsClient;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.DhcpInfo;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Varredura da rede local (LAN) do próprio usuário para achar a TV.
 * Só sonda endereços da sub-rede do Wi-Fi em que o celular está.
 *
 * Endurecimentos v1.1:
 * - uma varredura por vez (guard atômico) e cancelável;
 * - o callback final é garantido: ou onFinished ou onError, uma vez só,
 *   mesmo se algo explodir no meio (antes um erro podia deixar o botão
 *   preso em "Procurando…" para sempre);
 * - sem isReachable(): no Android ele responde "vivo" para endereços que
 *   não existem em várias redes (roteador responde por todos), o que
 *   enchia a lista de aparelhos fantasma;
 * - sem DNS reverso (getCanonicalHostName): lento, mutava a lista depois
 *   de exibida e podia travar threads;
 * - tabela ARP só completa MAC de quem já respondeu (Android novo nem
 *   sempre deixa ler; entradas velhas não viram aparelho "encontrado");
 * - segunda passada de identificação Samsung em quem respondeu algo,
 *   para a TV não passar despercebida se a porta 8001 demorou >220 ms.
 */
public final class Scanner {
    private Scanner() {}

    // Portas comuns; 8001/8002 são as da API Samsung e vão primeiro.
    private static final int[] PORTS = {8001, 8002, 80, 443, 8080, 554, 22};
    private static final int CONNECT_TIMEOUT_MS = 220;
    private static final AtomicBoolean SCANNING = new AtomicBoolean(false);
    private static volatile ExecutorService activePool;
    // v3.7.0: busca automática do Início (só Samsung, leve).
    private static final AtomicBoolean AUTO_SEARCHING =
            new AtomicBoolean(false);
    private static volatile ExecutorService autoPool;

    public static final class Device {
        public String ip;
        public String hostname;
        public String mac;
        public final List<Integer> openPorts = Collections.synchronizedList(new ArrayList<>());
        public SamsungProtocol.TvInfo tv; // != null se for TV Samsung

        public boolean isTv() { return tv != null && tv.isSamsungTv; }
    }

    public interface Callback {
        void onProgress(int done, int total);
        void onDevice(Device device);
        void onFinished(List<Device> devices, String ownIp, int prefix);
        void onError(String message);
    }

    public static final class NetworkInfo {
        public String ip;
        public int prefix = 24;
        public String source = "?";
    }

    /**
     * IP do celular no Wi-Fi + prefixo. Ordem: (1) rede Wi-Fi ativa via
     * ConnectivityManager/LinkProperties (API moderna, ignora VPN/dados
     * móveis); (2) DhcpInfo; (3) interface wlan* com IP privado.
     * Null se não estiver no Wi-Fi.
     */
    public static NetworkInfo wifiInfo(Context ctx) {
        Context app = ctx.getApplicationContext();
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    app.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                for (Network network : cm.getAllNetworks()) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                    if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                        continue;
                    LinkProperties lp = cm.getLinkProperties(network);
                    if (lp == null) continue;
                    for (LinkAddress la : lp.getLinkAddresses()) {
                        InetAddress addr = la.getAddress();
                        if (addr instanceof Inet4Address && !addr.isLoopbackAddress()
                                && !"0.0.0.0".equals(addr.getHostAddress())) {
                            NetworkInfo info = new NetworkInfo();
                            info.ip = addr.getHostAddress();
                            int p = la.getPrefixLength();
                            if (p >= 8 && p <= 30) info.prefix = p;
                            info.source = "wifi-linkproperties";
                            return info;
                        }
                    }
                }
            }
        } catch (Throwable e) {
            Diag.logError("rede", "ConnectivityManager falhou", e);
        }
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                DhcpInfo dhcp = wm.getDhcpInfo();
                if (dhcp != null && dhcp.ipAddress != 0) {
                    NetworkInfo info = new NetworkInfo();
                    info.ip = intToIp(dhcp.ipAddress);
                    if (dhcp.netmask != 0) {
                        long mask = ((dhcp.netmask & 0xffL))
                                | ((dhcp.netmask >> 8 & 0xffL) << 8)
                                | ((dhcp.netmask >> 16 & 0xffL) << 16)
                                | ((dhcp.netmask >> 24 & 0xffL) << 24);
                        long beMask = Long.reverseBytes(mask) >>> 32;
                        int p = NetUtil.prefixFromNetmask(beMask);
                        if (p >= 8 && p <= 30) info.prefix = p;
                    }
                    info.source = "dhcpinfo";
                    return info;
                }
            }
        } catch (Throwable e) {
            Diag.logError("rede", "DhcpInfo falhou", e);
        }
        // Plano C: interface wlan* (nunca VPN tun*/dados móveis rmnet*).
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName() == null ? "" : ni.getName().toLowerCase();
                if (!name.startsWith("wlan")) continue;
                for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    InetAddress addr = ia.getAddress();
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                        NetworkInfo info = new NetworkInfo();
                        info.ip = addr.getHostAddress();
                        short p = ia.getNetworkPrefixLength();
                        if (p >= 8 && p <= 30) info.prefix = p;
                        info.source = "interface-" + name;
                        return info;
                    }
                }
            }
        } catch (Throwable e) {
            Diag.logError("rede", "interfaces falharam", e);
        }
        return null;
    }

    private static String intToIp(int v) {
        return (v & 0xff) + "." + ((v >> 8) & 0xff) + "."
             + ((v >> 16) & 0xff) + "." + ((v >> 24) & 0xff);
    }

    /** MACs da tabela ARP (Android novo pode bloquear; aí volta vazio). */
    private static Map<String, String> arpTable() {
        Map<String, String> map = new HashMap<>();
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/net/arp"))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (first) { first = false; continue; }
                String[] cols = line.trim().split("\\s+");
                if (cols.length >= 4 && NetUtil.isValidMac(cols[3])
                        && !"00:00:00:00:00:00".equals(cols[3])) {
                    map.put(cols[0], cols[3].toUpperCase());
                }
            }
        } catch (Throwable ignored) {}
        return map;
    }

    public static boolean isScanning() { return SCANNING.get(); }

    public static void cancel() {
        ExecutorService pool = activePool;
        if (pool != null) pool.shutdownNow();
    }

    public static void scan(Context ctx, Callback cb) {
        if (!SCANNING.compareAndSet(false, true)) {
            Diag.log("scan", "já havia uma procura em andamento; ignorando pedido repetido");
            cb.onError("Já estou procurando. Aguarde terminar.");
            return;
        }
        Context app = ctx.getApplicationContext();
        Thread t = new Thread(() -> {
            AtomicBoolean delivered = new AtomicBoolean(false);
            try {
                doScan(app, new Callback() {
                    @Override public void onProgress(int done, int total) {
                        safe(() -> cb.onProgress(done, total));
                    }
                    @Override public void onDevice(Device d) {
                        safe(() -> cb.onDevice(d));
                    }
                    @Override public void onFinished(List<Device> devices,
                                                     String ownIp, int prefix) {
                        if (delivered.compareAndSet(false, true))
                            safe(() -> cb.onFinished(devices, ownIp, prefix));
                    }
                    @Override public void onError(String message) {
                        if (delivered.compareAndSet(false, true))
                            safe(() -> cb.onError(message));
                    }
                });
            } catch (Throwable e) {
                Diag.logError("scan", "erro inesperado na procura", e);
                if (delivered.compareAndSet(false, true)) {
                    safe(() -> cb.onError("A procura falhou (" + WsClient.describe(e)
                            + "). Tente de novo; se repetir, abra Diagnóstico "
                            + "e me envie o registro."));
                }
            } finally {
                SCANNING.set(false);
                activePool = null;
            }
        }, "lan-scan");
        t.setDaemon(true);
        t.start();
    }

    private static void safe(Runnable r) {
        try { r.run(); } catch (Throwable e) {
            Diag.logError("scan", "callback lançou exceção", e);
        }
    }

    private static void doScan(Context ctx, Callback cb) {
        NetworkInfo net = wifiInfo(ctx);
        if (net == null || net.ip == null || !NetUtil.isValidIp(net.ip)) {
            Diag.log("scan", "sem Wi-Fi detectado");
            cb.onError("Não achei o Wi-Fi. Conecte o celular no mesmo Wi-Fi da TV "
                    + "(não nos dados móveis) e tente de novo.");
            return;
        }
        List<String> targets = NetUtil.scanTargets(net.ip, net.prefix);
        int total = targets.size();
        Diag.log("scan", "começando: celular " + net.ip + "/" + net.prefix
                + " via " + net.source + ", " + total + " endereços");
        AtomicInteger done = new AtomicInteger();
        Map<String, Device> found = new ConcurrentHashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(40);
        activePool = pool;
        List<Future<?>> futures = new ArrayList<>();

        for (String ip : targets) {
            futures.add(pool.submit(() -> {
                try {
                    Device d = probe(ip);
                    if (d != null) {
                        found.put(ip, d);
                        cb.onDevice(d);
                    }
                } catch (Throwable ignored) {
                } finally {
                    cb.onProgress(done.incrementAndGet(), total);
                }
            }));
        }
        pool.shutdown();
        boolean finished;
        try {
            finished = pool.awaitTermination(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            finished = false;
        }
        if (!finished) {
            Diag.log("scan", "tempo esgotado; encerrando sondagens pendentes");
            pool.shutdownNow();
            try { pool.awaitTermination(5, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }

        // Segunda passada: quem respondeu algo mas não se identificou pode
        // ser a TV com a porta 8001 lenta. Tenta identificar com folga.
        for (Device d : found.values()) {
            if (d.isTv()) continue;
            SamsungProtocol.TvInfo info = fetchTvInfo(d.ip);
            if (info != null && info.isSamsungTv) {
                d.tv = info;
                if (info.wifiMac != null && NetUtil.isValidMac(info.wifiMac))
                    d.mac = info.wifiMac.toUpperCase();
                Diag.log("scan", "TV Samsung identificada na 2ª passada: " + d.ip
                        + " " + info.displayName());
            }
        }

        // MACs pela tabela ARP, só para quem já respondeu.
        Map<String, String> arp = arpTable();
        for (Device d : found.values()) {
            if (d.mac == null && arp.containsKey(d.ip)) d.mac = arp.get(d.ip);
        }

        List<Device> devices = new ArrayList<>(found.values());
        devices.sort((a, b) -> {
            if (a.isTv() != b.isTv()) return a.isTv() ? -1 : 1;
            return Long.compare(NetUtil.ipToLong(a.ip), NetUtil.ipToLong(b.ip));
        });
        long tvs = devices.stream().filter(Device::isTv).count();
        Diag.log("scan", "terminou: " + devices.size() + " aparelho(s), "
                + tvs + " TV(s) Samsung");
        for (Device d : devices) {
            if (d.isTv()) Diag.log("scan", "TV: " + d.ip + " "
                    + d.tv.displayName() + " modelo=" + d.tv.modelName
                    + " estado=" + d.tv.powerState + " mac=" + d.mac);
        }
        cb.onFinished(devices, net.ip, net.prefix);
    }

    private static Device probe(String ip) {
        Device d = new Device();
        d.ip = ip;
        for (int port : PORTS) {
            try (Socket s = new Socket()) {
                s.connect(new InetSocketAddress(ip, port), CONNECT_TIMEOUT_MS);
                d.openPorts.add(port);
            } catch (Throwable ignored) {
                // Porta fechada/filtrada ou aparelho desligado.
            }
        }
        if (d.openPorts.isEmpty()) return null;
        if (d.openPorts.contains(8001)) {
            SamsungProtocol.TvInfo info = fetchTvInfo(ip);
            if (info != null) {
                d.tv = info;
                if (info.wifiMac != null && NetUtil.isValidMac(info.wifiMac)) {
                    d.mac = info.wifiMac.toUpperCase();
                }
            }
        }
        return d;
    }

    /** GET http://<ip>:8001/api/v2/ — identidade da TV Samsung. */
    public static SamsungProtocol.TvInfo fetchTvInfo(String ip) {
        return fetchTvInfo(ip, 1500, 2000);
    }

    static SamsungProtocol.TvInfo fetchTvInfo(String ip,
                                              int connectMs,
                                              int readMs) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("http://" + ip + ":8001/api/v2/");
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectMs);
            conn.setReadTimeout(readMs);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/1.5");
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[65536];
                int n = 0, r;
                while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) {
                    n += r;
                }
                String json = new String(buf, 0, n, StandardCharsets.UTF_8);
                return SamsungProtocol.parseTvInfo(json);
            }
        } catch (Throwable e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }


    // ---------------------------------- busca automática (v3.7.0)

    /** Callback da busca automática de TVs Samsung do Início. */
    public interface TvSearchCallback {
        /** TV identificada (ao vivo, conforme responde). */
        void onTvFound(Device device);
        void onFinished(List<Device> tvs, String ownIp, int prefix,
                        long elapsedMs);
        void onError(String message, boolean noWifi);
    }

    public static boolean isAutoSearching() {
        return AUTO_SEARCHING.get();
    }

    /** Para a busca automática (sair do Início/segundo plano). */
    public static void cancelAutoSearch() {
        ExecutorService pool = autoPool;
        if (pool != null) pool.shutdownNow();
    }

    /**
     * Varredura leve da sub-rede Wi-Fi só atrás de TV Samsung
     * (v3.7.0): testa a porta 8001 de cada endereço da sub-rede
     * (concorrência e timeouts curtos, sem inundar a rede) e
     * identifica quem responder com GET /api/v2/ (modelo/nome/
     * MAC). Não é o scanner completo das Configurações (que
     * lista todos os aparelhos e portas): aqui só TV Samsung
     * interessa, para rodar sozinho ao abrir o Início.
     * Cancelável; callback final garantido uma vez só.
     * Diagnóstico com IP mascarado e sem token.
     */
    public static void searchSamsungTvs(Context ctx,
                                        TvSearchCallback cb) {
        if (!AUTO_SEARCHING.compareAndSet(false, true)) {
            Diag.log("busca", "já havia busca automática em "
                    + "andamento; ignorando pedido repetido");
            cb.onError("Já estou buscando aparelhos. "
                    + "Aguarde terminar.", false);
            return;
        }
        Context app = ctx.getApplicationContext();
        Thread t = new Thread(() -> {
            AtomicBoolean delivered = new AtomicBoolean(false);
            long start = System.currentTimeMillis();
            try {
                doSearchSamsungTvs(app, new TvSearchCallback() {
                    @Override public void onTvFound(Device d) {
                        safe(() -> cb.onTvFound(d));
                    }
                    @Override public void onFinished(
                            List<Device> tvs, String ownIp,
                            int prefix, long elapsedMs) {
                        if (delivered.compareAndSet(false, true)) {
                            safe(() -> cb.onFinished(tvs, ownIp,
                                    prefix, elapsedMs));
                        }
                    }
                    @Override public void onError(String message,
                                                  boolean noWifi) {
                        if (delivered.compareAndSet(false, true)) {
                            safe(() -> cb.onError(message, noWifi));
                        }
                    }
                }, start);
            } catch (Throwable e) {
                Diag.logError("busca",
                        "erro inesperado na busca automática", e);
                if (delivered.compareAndSet(false, true)) {
                    safe(() -> cb.onError("A busca de aparelhos "
                            + "falhou (" + WsClient.describe(e)
                            + "). Toque em \"Buscar aparelhos\" "
                            + "para tentar de novo.", false));
                }
            } finally {
                AUTO_SEARCHING.set(false);
                autoPool = null;
            }
        }, "home-tv-search");
        t.setDaemon(true);
        t.start();
    }

    private static void doSearchSamsungTvs(Context ctx,
                                           TvSearchCallback cb,
                                           long startMs) {
        NetworkInfo net = wifiInfo(ctx);
        if (net == null || net.ip == null
                || !NetUtil.isValidIp(net.ip)) {
            Diag.log("busca", "sem Wi-Fi detectado; busca "
                    + "automática não varreu a rede");
            cb.onError("Sem Wi-Fi: conecte o celular no mesmo "
                    + "Wi-Fi da TV e do Chromecast e toque em "
                    + "\"Buscar aparelhos\".", true);
            return;
        }
        List<String> targets = NetUtil.scanTargets(net.ip,
                net.prefix);
        Diag.log("busca", "varrendo sub-rede do Wi-Fi ("
                + Format.maskIp(net.ip) + "/" + net.prefix
                + ", " + targets.size() + " endereços) atrás "
                + "de TV Samsung");
        Map<String, Device> found = new ConcurrentHashMap<>();
        // 24 sondagens por vez, 250ms por porta: /24 inteiro
        // em poucos segundos, sem inundar roteador/aparelhos.
        ExecutorService pool = Executors.newFixedThreadPool(24);
        autoPool = pool;
        for (String ip : targets) {
            pool.submit(() -> {
                try {
                    Device d = probeSamsung(ip);
                    if (d != null && found.putIfAbsent(ip, d) == null) {
                        Diag.log("busca", "TV Samsung achada: "
                                + d.tv.displayName() + " modelo="
                                + d.tv.modelName + " em "
                                + Format.maskIp(d.ip));
                        cb.onTvFound(d);
                    }
                } catch (Throwable ignored) {
                    // Endereço mudo/fechado: segue a varredura.
                }
            });
        }
        pool.shutdown();
        boolean finished;
        try {
            finished = pool.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            finished = false;
        }
        if (!finished) {
            Diag.log("busca", "tempo da varredura esgotado ou "
                    + "busca cancelada; usando o que respondeu");
            pool.shutdownNow();
            try { pool.awaitTermination(2, TimeUnit.SECONDS); }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        List<Device> tvs = new ArrayList<>(found.values());
        tvs.sort((a, b) -> Long.compare(NetUtil.ipToLong(a.ip),
                NetUtil.ipToLong(b.ip)));
        long elapsed = System.currentTimeMillis() - startMs;
        Diag.log("busca", "varredura Samsung terminou: "
                + tvs.size() + " TV(s) em " + elapsed + "ms");
        cb.onFinished(tvs, net.ip, net.prefix, elapsed);
    }

    /** Porta 8001 aberta + /api/v2/ Samsung = TV identificada. */
    private static Device probeSamsung(String ip) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, 8001), 250);
        } catch (Throwable e) {
            return null;
        }
        SamsungProtocol.TvInfo info = fetchTvInfo(ip, 800, 1200);
        if (info == null || !info.isSamsungTv) return null;
        Device d = new Device();
        d.ip = ip;
        d.tv = info;
        d.openPorts.add(8001);
        if (info.wifiMac != null
                && NetUtil.isValidMac(info.wifiMac)) {
            d.mac = info.wifiMac.toUpperCase();
        }
        return d;
    }

    /** Wake-on-LAN: broadcast geral + dirigido, UDP 9, saindo pelo Wi-Fi. */
    public static boolean wakeOnLan(String mac, String ownIp, int prefix) {
        if (!NetUtil.isValidMac(mac)) return false;
        byte[] packet = NetUtil.wolPacket(mac);
        boolean sent = false;
        List<String> dests = new ArrayList<>();
        dests.add("255.255.255.255");
        if (ownIp != null && NetUtil.isValidIp(ownIp)) {
            String directed = NetUtil.directedBroadcast(ownIp, prefix);
            if (!dests.contains(directed)) dests.add(directed);
        }
        // DatagramSocket(null) = ainda não amarrado; permite bind no Wi-Fi.
        try (java.net.DatagramSocket socket = new java.net.DatagramSocket(null)) {
            socket.setBroadcast(true);
            // Amarra a saída ao IP do Wi-Fi para o pacote não vazar por
            // dados móveis/VPN quando eles estão ativos junto.
            boolean bound = false;
            if (ownIp != null && NetUtil.isValidIp(ownIp)) {
                try {
                    socket.bind(new InetSocketAddress(InetAddress.getByName(ownIp), 0));
                    bound = true;
                } catch (Throwable e) {
                    Diag.logError("wol", "bind no IP do Wi-Fi falhou", e);
                }
            }
            if (!bound) socket.bind(new InetSocketAddress(0));
            for (String dest : dests) {
                for (int i = 0; i < 3; i++) {
                    socket.send(new java.net.DatagramPacket(
                            packet, packet.length, InetAddress.getByName(dest), 9));
                    sent = true;
                }
            }
            Diag.log("wol", "pacote mágico enviado para " + mac + " via " + dests);
        } catch (Throwable e) {
            Diag.logError("wol", "falha ao enviar Wake-on-LAN", e);
        }
        return sent;
    }

    /**
     * Sondagem reserva do catálogo de apps conhecidos (v1.2): GET em
     * /api/v2/applications/<appId> para cada candidato, em paralelo com
     * timeout curto. Chamar FORA da thread da UI. Nunca lança: falha de
     * rede vira lista menor (ou vazia), com o resumo no diagnóstico.
     */
    /** Resultado da sondagem: apps confirmados + quantos candidatos responderam. */
    public static final class ProbeResult {
        public final List<TvApps.TvApp> found;
        public final int answered;
        public final int total;

        ProbeResult(List<TvApps.TvApp> found, int answered, int total) {
            this.found = found;
            this.answered = answered;
            this.total = total;
        }
    }

    public static ProbeResult probeCatalogResult(String ip) {
        List<TvApps.TvApp> catalog = TvApps.catalog();
        List<TvApps.TvApp> found = Collections.synchronizedList(new ArrayList<>());
        java.util.concurrent.atomic.AtomicInteger answered =
                new java.util.concurrent.atomic.AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(12);
        List<Future<?>> futures = new ArrayList<>();
        Diag.log("apps", "sondando catálogo reserva (" + catalog.size()
                + " candidatos) em " + ip);
        for (TvApps.TvApp candidate : catalog) {
            futures.add(pool.submit(() -> {
                try {
                    AppProbe probe = fetchAppStatus(ip, candidate.appId);
                    if (probe.httpCode > 0) answered.incrementAndGet();
                    TvApps.TvApp app = TvApps.parseCatalogProbe(
                            candidate.name, candidate.appId,
                            probe.httpCode, probe.body);
                    if (app != null) {
                        found.add(app);
                        Diag.log("apps", "catálogo: " + app.displayName()
                                + " (" + app.appId + ") instalado"
                                + (Boolean.TRUE.equals(app.running)
                                        ? ", aberto agora" : ""));
                    }
                } catch (Throwable e) {
                    Diag.logError("apps", "sondar " + candidate.name
                            + " (" + candidate.appId + ") falhou", e);
                }
            }));
        }
        pool.shutdown();
        try {
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
                Diag.log("apps", "sondagem do catálogo estourou o tempo; "
                        + "usando o que já respondeu");
                pool.shutdownNow();
                pool.awaitTermination(3, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pool.shutdownNow();
        }
        List<TvApps.TvApp> merged = TvApps.mergeCatalogResults(
                new ArrayList<>(found));
        Diag.log("apps", "catálogo reserva: " + answered.get() + "/"
                + catalog.size() + " responderam, " + merged.size()
                + " app(s) confirmado(s)");
        return new ProbeResult(merged, answered.get(), catalog.size());
    }

    /**
     * O app já aparece como instalado? (GET + mesma leitura da sondagem.)
     * Usado para conferir a instalação depois do PUT. Null = ainda não.
     */
    public static TvApps.TvApp appInstalled(String ip, String label, String appId) {
        AppProbe probe = fetchAppStatus(ip, appId);
        TvApps.TvApp app = TvApps.parseCatalogProbe(label, appId,
                probe.httpCode, probe.body);
        Diag.log("app", "conferir instalação de " + label + " (" + appId
                + "): HTTP " + probe.httpCode + ", instalado=" + (app != null));
        return app;
    }

    private static final class AppProbe {
        int httpCode = -1;
        String body;
    }

    /** GET http://<ip>:8001/api/v2/applications/<appId> (status do app). */
    private static AppProbe fetchAppStatus(String ip, String appId) {
        AppProbe probe = new AppProbe();
        HttpURLConnection conn = null;
        try {
            URL url = new URL("http://" + ip + ":8001/api/v2/applications/" + appId);
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(1200);
            conn.setReadTimeout(1500);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/1.5");
            probe.httpCode = conn.getResponseCode();
            InputStream in = probe.httpCode >= 200 && probe.httpCode < 300
                    ? conn.getInputStream() : conn.getErrorStream();
            if (in != null) {
                try (InputStream stream = in) {
                    byte[] buf = new byte[16384];
                    int n = 0, r;
                    while (n < buf.length
                            && (r = stream.read(buf, n, buf.length - n)) > 0) {
                        n += r;
                    }
                    probe.body = new String(buf, 0, n, StandardCharsets.UTF_8);
                }
            }
        } catch (Throwable e) {
            probe.httpCode = -1;
            probe.body = null;
        } finally {
            if (conn != null) conn.disconnect();
        }
        return probe;
    }

    /**
     * PUT http://<ip>:8001/api/v2/applications/<appId> (v1.3): pede à TV
     * para instalar o app da loja oficial Samsung pelo appId. É o
     * rest_app_install da biblioteca samsungtvws ("Install from official
     * store"). Nem todo firmware/modelo aceita; o HTTP retornado é
     * mostrado ao Bruno e registrado no diagnóstico. Não existe
     * equivalente para desinstalar. Retorna HTTP ou -1.
     */
    public static int installApp(String ip, String appId) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("http://" + ip + ":8001/api/v2/applications/" + appId);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("PUT");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/1.5");
            int code = conn.getResponseCode();
            Diag.log("app", "instalar app " + appId + " em " + Format.maskIp(ip) + " -> HTTP " + code);
            return code;
        } catch (Throwable e) {
            Diag.logError("app", "falha ao instalar app " + appId + " em " + Format.maskIp(ip), e);
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * DELETE http://<ip>:8001/api/v2/applications/<appId> (v1.3): fecha
     * o app aberto. É o rest_app_close da samsungtvws. Nem todo firmware
     * fecha app em segundo plano; quem chama confere o estado depois.
     * Retorna HTTP ou -1.
     */
    public static int closeApp(String ip, String appId) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("http://" + ip + ":8001/api/v2/applications/" + appId);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("DELETE");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(4000);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/1.5");
            int code = conn.getResponseCode();
            Diag.log("app", "fechar app " + appId + " em " + Format.maskIp(ip) + " -> HTTP " + code);
            return code;
        } catch (Throwable e) {
            Diag.logError("app", "falha ao fechar app " + appId + " em " + Format.maskIp(ip), e);
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /** Estado atual de um app (GET), para conferir se ele fechou. */
    public static TvApps.TvApp appStatus(String ip, String appId) {
        AppProbe probe = fetchAppStatus(ip, appId);
        TvApps.TvApp status = TvApps.parseAppStatus(appId, probe.httpCode, probe.body);
        Diag.log("app", "estado de " + appId + " em "
                + Format.maskIp(ip) + ": HTTP "
                + probe.httpCode + ", rodando="
                + (status == null ? "?" : status.running)
                + ", visível=" + (status == null ? "?" : status.visible));
        return status;
    }

    /**
     * Sondagem silenciosa p/ o cartão "Tocando na TV"
     * (v3.9.0): mesmo GET de status, sem log por aplicativo
     * (o polling é periódico; o diagnóstico registra só o
     * resultado resumido, sem IP completo).
     */
    public static com.bruno.controletv.devices.samsung
            .TvNowPlaying.Probe nowPlayingProbe(
            String ip, String appName, String appId) {
        AppProbe probe = fetchAppStatus(ip, appId);
        TvApps.TvApp status = TvApps.parseAppStatus(
                appId, probe.httpCode, probe.body);
        return new com.bruno.controletv.devices.samsung
                .TvNowPlaying.Probe(appName, appId,
                        probe.httpCode,
                        status == null ? null : status.visible,
                        status == null ? null : status.running);
    }

    /**
     * POST http://<ip>:8001/api/v2/applications/<appId>. Retorna HTTP ou -1.
     * Timeouts folgados (v1.4): depois de fechar vários apps, a TV do
     * Bruno demorou ~30s para voltar a responder a abrir app.
     */
    public static int launchApp(String ip, String appId) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL("http://" + ip + ":8001/api/v2/applications/" + appId);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/1.5");
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(0);
            conn.getOutputStream().write(new byte[0]);
            int code = conn.getResponseCode();
            Diag.log("app", "abrir app " + appId + " em " + Format.maskIp(ip) + " -> HTTP " + code);
            return code;
        } catch (Throwable e) {
            Diag.logError("app", "falha ao abrir app " + appId + " em " + Format.maskIp(ip), e);
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
