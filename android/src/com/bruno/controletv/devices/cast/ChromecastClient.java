package com.bruno.controletv.devices.cast;

import com.bruno.controletv.ads.AdGuard;
import com.bruno.controletv.catalog.YouTubePlay;
import com.bruno.controletv.data.Diag;
import com.bruno.controletv.devices.CertPin;

import java.io.DataInputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.security.cert.X509Certificate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Cliente Cast v2 para o Chromecast clássico (v1.7): TLS na porta
 * 8009 com certificado autoassinado aceito (como o pychromecast faz),
 * heartbeat PING/PONG, estado do aparelho e da mídia, volume,
 * abrir/fechar app, play/pause/seek e YouTube via canal MDX +
 * Lounge. Toda a rede roda fora da thread da UI; callbacks chegam
 * na thread de leitura (quem usa posta para a UI).
 *
 * v1.9: TODO envio (connection/heartbeat/receiver/media/MDX, de
 * qualquer tela ou callback) passa por uma fila de escrita única
 * ("cast-writer"). No teste da v1.8, reabrir a tela do Chromecast
 * chamava refreshStatus() direto na thread da UI e o Android
 * recusava a escrita com NetworkOnMainThreadException; agora o
 * send() só enfileira e quem escreve no socket é sempre a fila,
 * na ordem em que os comandos foram pedidos.
 */
public final class ChromecastClient {

    public interface Listener {
        void onConnected();
        void onStatus(CastProtocol.ReceiverStatus receiver,
                      CastProtocol.MediaStatus media);
        void onDisconnected(String reason);
    }

    private final String host;
    private final String name;
    private final Listener listener;
    private final AtomicInteger requestIds = new AtomicInteger(1);

    private volatile boolean closed;
    private volatile boolean connected;
    private final AtomicBoolean connecting = new AtomicBoolean(false);
    private SSLSocket socket;
    private volatile OutputStream out;
    private final Object writeLock = new Object();
    private volatile Thread writerThread;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(
            runnable -> {
                Thread t = new Thread(runnable, "cast-writer");
                t.setDaemon(true);
                writerThread = t;
                return t;
            });

    private volatile CastProtocol.ReceiverStatus receiverStatus;
    private volatile CastProtocol.MediaStatus mediaStatus;
    private volatile String connectedTransportId;
    private volatile String connectedSessionId;
    private volatile String lastMediaDiagKey = "";
    private volatile String lastReceiverDiagKey = "";
    private volatile String mdxScreenId;
    private volatile CountDownLatch mdxLatch;
    // v2.4.1: duração do YouTube. O receiver MDX não manda
    // media.duration (teste real: posição 16:44 / --:--, "Meio"
    // falhava), então guardamos a duração do vídeo que NÓS mandamos
    // tocar (lengthText da busca) e, para sessão começada fora do
    // app, buscamos no Innertube player pelo videoId do
    // contentId/customData. Cache por videoId, sem repetir pedido.
    private final java.util.Map<String, Double> ytDurationCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Set<String> ytDurationTried =
            java.util.concurrent.ConcurrentHashMap.newKeySet();
    // v3.3: comandos durante uma queda (socket abort/broken
    // pipe no teste real) entram numa fila curta e são
    // reenviados UMA vez ao reconectar, sem crash.
    static final class Pending {
        final byte[] packet;
        final String namespace;
        final long expiresAtMs;
        Pending(byte[] packet, String namespace, long expiresAtMs) {
            this.packet = packet;
            this.namespace = namespace;
            this.expiresAtMs = expiresAtMs;
        }
    }
    private final java.util.Deque<Pending> pending =
            new java.util.ArrayDeque<>();
    static final int MAX_PENDING = 20;
    static final long PENDING_TTL_MS = 30_000;

    static boolean queueable(String namespace) {
        return CastProtocol.NS_RECEIVER.equals(namespace)
                || CastProtocol.NS_MEDIA.equals(namespace);
    }

    synchronized int pendingCount() {
        return pending.size();
    }

    private synchronized boolean enqueuePending(byte[] packet,
                                                String namespace) {
        if (closed || !queueable(namespace)) return false;
        long now = System.currentTimeMillis();
        pending.removeIf(p -> p.expiresAtMs < now);
        if (pending.size() >= MAX_PENDING) pending.pollFirst();
        pending.addLast(new Pending(packet, namespace,
                now + PENDING_TTL_MS));
        Diag.log("cast", "comando " + namespace
                + " enfileirado p/ reenviar ao reconectar (fila="
                + pending.size() + ")");
        return true;
    }

    private void flushPending() {
        java.util.List<Pending> toSend = new java.util.ArrayList<>();
        synchronized (this) {
            long now = System.currentTimeMillis();
            while (!pending.isEmpty()) {
                Pending p = pending.pollFirst();
                if (p.expiresAtMs >= now) toSend.add(p);
            }
        }
        for (Pending p : toSend) {
            try {
                writer.execute(() -> {
                    if (writeNow(p.packet, p.namespace, true)) {
                        Diag.log("cast", "comando " + p.namespace
                                + " reenviado após reconectar ✓");
                    }
                });
            } catch (RejectedExecutionException ignored) {}
        }
    }

    private volatile String expectedYtVideoId;
    private volatile String expectedYtTitle;
    private volatile double expectedYtDuration = -1;
    // v3.5.1: propaganda detectada pela heuristica na tela;
    // protege o seek de retomada e libera o SKIP_AD oficial.
    private volatile boolean heuristicAdActive;

    /** Tela avisa o segmento heuristico atual (v3.5.1). */
    public void setHeuristicAdActive(boolean active) {
        heuristicAdActive = active;
    }
    public boolean heuristicAdActive() { return heuristicAdActive; }

    /**
     * A tela avisa qual vídeo do YouTube vai tocar (com a duração do
     * resultado da busca, se houver) para a barra já nascer com o
     * total, mesmo sem o receiver informar.
     */
    public void noteYouTubeVideo(String videoId, String title,
                                 double durationSeconds) {
        expectedYtVideoId = videoId;
        expectedYtTitle = title;
        expectedYtDuration = durationSeconds;
        if (videoId != null && durationSeconds > 0) {
            ytDurationCache.put(videoId, durationSeconds);
        }
        CastProtocol.MediaStatus ms = mediaStatus;
        if (ms != null && mergeKnownDuration(ms)) notifyStatus();
    }

    /**
     * Completa ms.duration quando o receiver não informou: cache por
     * videoId, vídeo esperado (o que mandamos tocar, conferindo o
     * título quando o receiver manda um) — true se completou agora.
     */
    private boolean mergeKnownDuration(CastProtocol.MediaStatus ms) {
        if (ms == null || ms.duration > 0) return false;
        Double cached = ms.videoId == null ? null
                : ytDurationCache.get(ms.videoId);
        if (cached != null && cached > 0) {
            ms.duration = cached;
            ms.durationSource = "innertube";
            return true;
        }
        boolean titleMatches = expectedYtTitle == null
                || ms.title == null
                || ms.title.equals(expectedYtTitle);
        boolean idMatches = ms.videoId == null
                || ms.videoId.equals(expectedYtVideoId);
        if (expectedYtDuration > 0 && titleMatches && idMatches) {
            ms.duration = expectedYtDuration;
            ms.durationSource = "busca";
            if (ms.videoId == null) ms.videoId = expectedYtVideoId;
            return true;
        }
        return false;
    }

    /**
     * Sessão do YouTube começada fora do app, sem duração e com
     * videoId conhecido: busca a duração no Innertube player (thread
     * própria, uma vez por vídeo) e atualiza a barra ao chegar.
     */
    private void fetchDurationIfNeeded(CastProtocol.MediaStatus ms) {
        if (ms == null || ms.duration > 0 || ms.videoId == null) return;
        CastProtocol.ReceiverStatus st = receiverStatus;
        if (st == null || !st.isYouTube()) return;
        final String videoId = ms.videoId;
        if (!ytDurationTried.add(videoId)) return;
        new Thread(() -> {
            double seconds = YouTubePlay.fetchDurationSeconds(videoId);
            if (seconds > 0) {
                ytDurationCache.put(videoId, seconds);
                CastProtocol.MediaStatus current = mediaStatus;
                if (current != null && videoId.equals(current.videoId)
                        && current.duration <= 0) {
                    current.duration = seconds;
                    current.durationSource = "innertube";
                    Diag.log("cast", "duração completada via Innertube: "
                            + PlaybackProgress.fmt(seconds)
                            + " (receiver não informou)");
                    notifyStatus();
                }
            }
        }, "cast-duration").start();
    }

    // v3.10.1: diagnóstico resumido — só a 1ª falha seguida
    // vira linha de erro; as demais contam suprimidas e o
    // resumo sai ao conectar (spam EHOSTUNREACH no real).
    private final AtomicInteger consecutiveFailures =
            new AtomicInteger();
    private final AtomicInteger suppressedFailures =
            new AtomicInteger();

    private void logFailure(String what, Throwable e) {
        if (consecutiveFailures.incrementAndGet() == 1) {
            Diag.logError("cast", what, e);
        } else {
            suppressedFailures.incrementAndGet();
        }
    }

    private volatile String expectedPin;
    private volatile String seenPin;

    /** v3.3: pin TOFU guardado; troca de certificado aborta. */
    public void setExpectedPin(String pin) { expectedPin = pin; }
    public String seenPin() { return seenPin; }

    public ChromecastClient(String host, String name, Listener listener) {
        this.host = host;
        this.name = name == null ? "Chromecast" : name;
        this.listener = listener;
    }

    public String host() { return host; }
    public String name() { return name; }
    public boolean isConnected() { return connected; }
    public CastProtocol.ReceiverStatus receiverStatus() {
        return receiverStatus;
    }
    public CastProtocol.MediaStatus mediaStatus() { return mediaStatus; }

    private int nextRequestId() {
        return requestIds.getAndIncrement();
    }

    /** Conecta em thread própria; resultado vem pelo Listener. */
    public void connectAsync() {
        if (closed || connected) return;
        // Reabrir a tela várias vezes não pode abrir vários sockets:
        // só um connect por vez (v1.9).
        if (!connecting.compareAndSet(false, true)) return;
        new Thread(() -> {
            try {
                connectBlocking();
            } catch (Throwable e) {
                logFailure("conectar no Chromecast " + host
                        + " falhou", e);
                connected = false;
                if (!closed && listener != null) {
                    listener.onDisconnected(describe(e));
                }
            } finally {
                connecting.set(false);
            }
        }, "cast-connect").start();
    }

    /** Só para teste JVM: cliente já "conectado" num stream qualquer. */
    public ChromecastClient(String host, String name, Listener listener,
                     OutputStream out) {
        this(host, name, listener);
        this.out = out;
        this.connected = true;
    }

    private void connectBlocking() throws Exception {
        CertPin.PinningTrustManager pinning =
                new CertPin.PinningTrustManager(expectedPin);
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[]{pinning}, null);
        SSLSocketFactory factory = ctx.getSocketFactory();
        SSLSocket s = (SSLSocket) factory.createSocket();
        s.connect(new InetSocketAddress(host, CastProtocol.CAST_PORT),
                6000);
        s.setSoTimeout(0);
        s.startHandshake();
        if (closed) {
            try { s.close(); } catch (Throwable ignored) {}
            return;
        }
        seenPin = pinning.seenPin();
        socket = s;
        out = s.getOutputStream();
        connected = true;
        int suppressed = suppressedFailures.getAndSet(0);
        consecutiveFailures.set(0);
        if (suppressed > 0) {
            Diag.log("cast", suppressed + " falha(s) de conexão "
                    + "anterior(es) suprimida(s) no diagnóstico");
        }
        Diag.log("cast", "conectado ao Chromecast " + name + " (" + host
                + ":" + CastProtocol.CAST_PORT + ")");
        send(CastProtocol.RECEIVER_ID, CastProtocol.NS_CONNECTION,
                CastProtocol.connectJson());
        refreshStatus();
        flushPending();
        Thread reader = new Thread(this::readLoop, "cast-reader");
        reader.setDaemon(true);
        reader.start();
        final int gen = connGen.incrementAndGet();
        Thread heartbeat = new Thread(
                () -> heartbeatLoop(gen), "cast-heartbeat");
        heartbeat.setDaemon(true);
        heartbeat.start();
        if (listener != null) listener.onConnected();
    }

    private final AtomicInteger connGen = new AtomicInteger();

    private void heartbeatLoop(int gen) {
        while (!closed && connected && gen == connGen.get()) {
            try {
                Thread.sleep(5000);
                if (!closed && connected) {
                    send(CastProtocol.RECEIVER_ID,
                            CastProtocol.NS_HEARTBEAT,
                            CastProtocol.pingJson());
                }
            } catch (InterruptedException e) {
                return;
            } catch (Throwable e) {
                Diag.logError("cast", "heartbeat falhou", e);
                return;
            }
        }
    }

    private void readLoop() {
        String reason = "conexão encerrada";
        try {
            DataInputStream in = new DataInputStream(
                    socket.getInputStream());
            while (!closed) {
                int len = in.readInt();
                if (len <= 0 || len > 1024 * 1024) {
                    reason = "pacote inválido do Chromecast";
                    break;
                }
                byte[] body = new byte[len];
                in.readFully(body);
                CastProtocol.CastMessage msg = CastProtocol.decode(body);
                if (msg != null) dispatch(msg);
            }
        } catch (Throwable e) {
            if (!closed) {
                reason = describe(e);
                logFailure("leitura do Chromecast caiu", e);
            }
        } finally {
            boolean wasConnected = connected;
            connected = false;
            connecting.set(false);
            if (!closed && wasConnected && listener != null) {
                listener.onDisconnected(reason);
            }
        }
    }

    private void dispatch(CastProtocol.CastMessage msg) {
        try {
            String type = CastProtocol.messageType(msg.payload);
            if (CastProtocol.NS_HEARTBEAT.equals(msg.namespace)) {
                if ("PING".equals(type)) {
                    send(CastProtocol.RECEIVER_ID,
                            CastProtocol.NS_HEARTBEAT,
                            CastProtocol.pongJson());
                }
                return;
            }
            if (CastProtocol.NS_RECEIVER.equals(msg.namespace)) {
                CastProtocol.ReceiverStatus st =
                        CastProtocol.parseReceiverStatus(msg.payload);
                if (st != null) {
                    receiverStatus = st;
                    // v2.4: o polling da barra pede estado a cada
                    // ~2s; registrar só quando muda, senão o anel
                    // do Diagnóstico (400 linhas) enche de "estado"
                    // repetido e empurra o que importa.
                    String estadoKey = st.describe() + "|"
                            + (st.volumeLevel < 0 ? "?"
                                    : Math.round(st.volumeLevel * 100))
                            + "|" + st.muted + "|" + st.sessionId;
                    if (!estadoKey.equals(lastReceiverDiagKey)) {
                        lastReceiverDiagKey = estadoKey;
                        Diag.log("cast", "estado: " + st.describe()
                                + " volume=" + (st.volumeLevel < 0 ? "?"
                                        : Math.round(st.volumeLevel * 100)
                                                + "%")
                                + (st.muted ? " mudo" : ""));
                    }
                    // App/sessão nova (v2.4: vale para qualquer
                    // receiver — YouTube nosso ou Netflix/HBO/Prime
                    // transmitidos do celular): conecta no
                    // transportId dele para falar o namespace de
                    // mídia e pede o estado (posição/duração/seek).
                    // Sessão nova no mesmo app também reconecta: é
                    // assim que a barra pega o filme que o Bruno
                    // começou a transmitir pelo aplicativo do celular
                    // sem sair da nossa tela.
                    boolean newTransport = st.transportId != null
                            && !st.transportId.equals(connectedTransportId);
                    boolean newSession = st.sessionId != null
                            && !st.sessionId.equals(connectedSessionId);
                    if (st.hasApp() && st.transportId != null
                            && (newTransport || newSession
                                    || mediaStatus == null)) {
                        connectedTransportId = st.transportId;
                        connectedSessionId = st.sessionId;
                        if (newTransport || newSession) mediaStatus = null;
                        send(st.transportId, CastProtocol.NS_CONNECTION,
                                CastProtocol.connectJson());
                        requestMediaStatus();
                    }
                    if (!st.hasApp()) {
                        mediaStatus = null;
                        connectedTransportId = null;
                        connectedSessionId = null;
                    }
                    notifyStatus();
                } else if ("LAUNCH_ERROR".equals(type)) {
                    Diag.log("cast", "LAUNCH_ERROR: "
                            + CastProtocol.jsonString(msg.payload, "reason"));
                }
                return;
            }
            if (CastProtocol.NS_MEDIA.equals(msg.namespace)) {
                CastProtocol.MediaStatus ms =
                        CastProtocol.parseMediaStatus(msg.payload);
                if (ms != null) {
                    ms.receivedAtMs = System.currentTimeMillis();
                    // v2.4.1: receiver do YouTube não manda duração;
                    // completa da busca/cache e, se preciso, busca
                    // no Innertube player pelo videoId.
                    if (ms.hasSession()) {
                        mergeKnownDuration(ms);
                        fetchDurationIfNeeded(ms);
                    }
                    // MEDIA_STATUS vazio (sem sessão) = nada tocando.
                    mediaStatus = ms.hasSession() ? ms : null;
                    if (ms.hasSession()) {
                        CastProtocol.ReceiverStatus st = receiverStatus;
                        String summary = ms.diagSummary(
                                st == null ? null : st.displayName);
                        // Diagnóstico sem spam: só quando muda o
                        // essencial (app/estado/título/duração/seek),
                        // não a cada posição nova do polling.
                        String key = summary.replaceAll(
                                "posicao=[^ ]+", "posicao=");
                        if (!key.equals(lastMediaDiagKey)) {
                            lastMediaDiagKey = key;
                            Diag.log("cast", "mídia: " + summary);
                        }
                    }
                    notifyStatus();
                }
                return;
            }
            if (CastProtocol.NS_YOUTUBE_MDX.equals(msg.namespace)) {
                String screenId = CastProtocol.parseMdxScreenId(msg.payload);
                if (screenId != null) {
                    mdxScreenId = screenId;
                    Diag.log("cast", "YouTube MDX: screenId recebido");
                    CountDownLatch latch = mdxLatch;
                    if (latch != null) latch.countDown();
                }
            }
        } catch (Throwable e) {
            Diag.logError("cast", "processar mensagem falhou", e);
        }
    }

    private void notifyStatus() {
        if (listener != null) {
            listener.onStatus(receiverStatus, mediaStatus);
        }
    }

    /**
     * Enfileira o pacote na fila de escrita e volta na hora — seguro
     * chamar de qualquer thread, inclusive a da UI (v1.9; era o bug
     * do NetworkOnMainThreadException ao reabrir a tela). true =
     * aceito na fila (conectado); a escrita em si é da cast-writer,
     * sempre na ordem pedida.
     */
    private boolean send(String destinationId, String namespace,
                         String payload) {
        final byte[] packet = CastProtocol.frame(
                new CastProtocol.CastMessage(CastProtocol.SENDER_ID,
                        destinationId, namespace, payload));
        if (closed) return false;
        if (!connected || out == null) {
            // Caiu no meio: enfileira e reconecta (v3.3).
            if (enqueuePending(packet, namespace)) {
                connectAsync();
                return true;
            }
            return false;
        }
        if (Thread.currentThread() == writerThread) {
            return writeNow(packet, namespace);
        }
        try {
            writer.execute(() -> writeNow(packet, namespace));
            return true;
        } catch (RejectedExecutionException e) {
            Diag.logError("cast", "enviar " + namespace
                    + " falhou (fila fechada)", e);
            return false;
        }
    }

    /** Escrita de verdade no socket: só a thread cast-writer chama. */
    private boolean writeNow(byte[] packet, String namespace) {
        return writeNow(packet, namespace, false);
    }

    private boolean writeNow(byte[] packet, String namespace,
                             boolean isRetry) {
        OutputStream stream = out;
        if (stream == null) {
            if (!isRetry && enqueuePending(packet, namespace)) {
                connectAsync();
                return true;
            }
            return false;
        }
        try {
            synchronized (writeLock) {
                stream.write(packet);
                stream.flush();
            }
            return true;
        } catch (Throwable e) {
            Diag.logError("cast", "enviar " + namespace + " falhou", e);
            connected = false;
            if (!isRetry && enqueuePending(packet, namespace)) {
                connectAsync();
                return true;
            }
            return false;
        }
    }

    public void close() {
        if (closed) return;
        closed = true;
        synchronized (this) { pending.clear(); }
        boolean wasConnected = connected;
        connected = false;
        connecting.set(false);
        // CLOSE + fechar o socket também vão para a fila (close() é
        // chamado da UI: Reconectar/onDestroy) — nada de rede aqui.
        try {
            writer.execute(() -> {
                if (wasConnected && out != null) {
                    writeNow(CastProtocol.frame(
                            new CastProtocol.CastMessage(
                                    CastProtocol.SENDER_ID,
                                    CastProtocol.RECEIVER_ID,
                                    CastProtocol.NS_CONNECTION,
                                    CastProtocol.closeJson())),
                            CastProtocol.NS_CONNECTION);
                }
                try {
                    if (socket != null) socket.close();
                } catch (Throwable ignored) {}
            });
        } catch (RejectedExecutionException ignored) {
            try {
                if (socket != null) socket.close();
            } catch (Throwable ignored2) {}
        }
        writer.shutdown();
    }

    // ------------------------------------------------------------ ações

    public boolean refreshStatus() {
        return send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER,
                CastProtocol.getReceiverStatusJson(nextRequestId()));
    }

    public boolean setVolumeLevel(double level) {
        double target = CastProtocol.clampVolume(level);
        CastProtocol.ReceiverStatus st = receiverStatus;
        // v1.8: não repete SET_VOLUME idêntico (ex.: Volume + já no
        // 100% virou seis comandos iguais no teste real). Devolve
        // true porque o volume pedido já é o atual.
        if (st != null && st.volumeLevel >= 0
                && !CastProtocol.volumeWouldChange(st.volumeLevel, target)) {
            Diag.log("cast", "volume já em "
                    + CastProtocol.volumePercent(target)
                    + "%; SET_VOLUME repetido ignorado");
            return true;
        }
        Diag.log("cast", "SET_VOLUME level="
                + CastProtocol.volumePercent(target) + "%");
        boolean sent = send(CastProtocol.RECEIVER_ID,
                CastProtocol.NS_RECEIVER,
                CastProtocol.setVolumeJson(target, null, nextRequestId()));
        if (sent && st != null) {
            // Otimista: o próximo toque já compara com o alvo novo,
            // mesmo antes de o RECEIVER_STATUS confirmar.
            st.volumeLevel = target;
        }
        return sent;
    }

    /** Percentual atual conhecido, ou -1 se ainda não sabemos. */
    public int volumePercent() {
        CastProtocol.ReceiverStatus st = receiverStatus;
        return st == null || st.volumeLevel < 0 ? -1
                : CastProtocol.volumePercent(st.volumeLevel);
    }

    public boolean volumeStep(int steps) {
        CastProtocol.ReceiverStatus st = receiverStatus;
        double current = st != null && st.volumeLevel >= 0
                ? st.volumeLevel : 0.5;
        return setVolumeLevel(
                CastProtocol.volumeAfterStep(current, steps));
    }

    public boolean setMuted(boolean muted) {
        Diag.log("cast", "SET_VOLUME muted=" + muted);
        return send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER,
                CastProtocol.setVolumeJson(null, muted, nextRequestId()));
    }

    public boolean launchApp(String appId) {
        Diag.log("cast", "LAUNCH appId=" + appId);
        return send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER,
                CastProtocol.launchJson(appId, nextRequestId()));
    }

    /** Fecha o app atual (volta para a tela inicial do Chromecast). */
    public boolean stopApp() {
        CastProtocol.ReceiverStatus st = receiverStatus;
        if (st == null || st.sessionId == null) {
            Diag.log("cast", "STOP sem sessão conhecida; pedindo estado");
            refreshStatus();
            return false;
        }
        Diag.log("cast", "STOP app=" + st.describe());
        return send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER,
                CastProtocol.stopAppJson(st.sessionId, nextRequestId()));
    }

    private String transportId() {
        CastProtocol.ReceiverStatus st = receiverStatus;
        return st == null ? null : st.transportId;
    }

    private int mediaSessionId() {
        CastProtocol.MediaStatus ms = mediaStatus;
        return ms == null ? -1 : ms.mediaSessionId;
    }

    public boolean requestMediaStatus() {
        String tid = transportId();
        if (tid == null) return false;
        return send(tid, CastProtocol.NS_MEDIA,
                CastProtocol.mediaGetStatusJson(nextRequestId()));
    }

    private boolean mediaCommand(String json, String what) {
        String tid = transportId();
        if (tid == null) {
            Diag.log("cast", what + " sem app aberto no Chromecast");
            return false;
        }
        // Sem id de sessão no diagnóstico (v3.4.1).
        Diag.log("cast", what);
        boolean sent = send(tid, CastProtocol.NS_MEDIA, json);
        if (sent) {
            // O estado novo costuma vir sozinho; pede mesmo assim.
            new Thread(() -> {
                try { Thread.sleep(600); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                requestMediaStatus();
                refreshStatus();
            }, "cast-refresh").start();
        }
        return sent;
    }

    public boolean play() {
        return mediaCommand(CastProtocol.mediaPlayJson(
                mediaSessionId(), nextRequestId()), "PLAY");
    }

    public boolean pause() {
        return mediaCommand(CastProtocol.mediaPauseJson(
                mediaSessionId(), nextRequestId()), "PAUSE");
    }

    public boolean stopMedia() {
        return mediaCommand(CastProtocol.mediaStopJson(
                mediaSessionId(), nextRequestId()), "STOP mídia");
    }

    /** Avança/volta N segundos a partir da posição estimada agora. */
    public boolean seekBy(double deltaSeconds) {
        CastProtocol.MediaStatus ms = mediaStatus;
        double current = ms == null ? 0
                : ms.positionNow(System.currentTimeMillis());
        if (current < 0) current = 0;
        return seekTo(PlaybackProgress.deltaTarget(
                current, deltaSeconds, ms == null ? -1 : ms.duration),
                "SEEK " + (deltaSeconds >= 0 ? "+" : "")
                        + Math.round(deltaSeconds) + "s");
    }

    /**
     * Vai para um ponto do vídeo (v2.4, barra de progresso):
     * arrastar, início, meio, quase-fim e ±segundos passam por
     * aqui. Preserva play/pausa, prende o alvo dentro do vídeo e
     * registra comando + posição confirmada no Diagnóstico. Se o
     * receiver anunciou que não aceita seek (ao vivo/anúncio/
     * restrição do serviço), não finge: devolve false e registra.
     */
    public boolean seekTo(double seconds) {
        return seekTo(seconds, "SEEK");
    }

    public boolean seekTo(double seconds, String what) {
        CastProtocol.MediaStatus ms = mediaStatus;
        if (ms == null || !ms.hasSession()) {
            // Filme recém-transmitido do celular: pede o estado e
            // espera um pouco a sessão aparecer (quem chama é a
            // thread da ação, nunca a UI).
            Diag.log("cast", what + " sem sessão de mídia conhecida; "
                    + "pedindo estado e aguardando");
            refreshStatus();
            requestMediaStatus();
            long until = System.currentTimeMillis() + 2500;
            while (System.currentTimeMillis() < until) {
                ms = mediaStatus;
                if (ms != null && ms.hasSession()) break;
                try { Thread.sleep(200); }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                requestMediaStatus();
            }
            ms = mediaStatus;
            if (ms == null || !ms.hasSession()) {
                Diag.log("cast", what + ": nenhuma sessão de mídia "
                        + "respondeu (nada tocando, ou o aplicativo "
                        + "não expõe a sessão)");
                return false;
            }
        }
        if (PlaybackProgress.seekExplicitlyUnsupported(
                ms.supportedMediaCommands)) {
            Diag.log("cast", what + " recusado aqui: o aplicativo "
                    + "receptor não anuncia seek (supportedMediaCommands="
                    + ms.supportedMediaCommands + ")");
            return false;
        }
        if (ms.isLive()) {
            Diag.log("cast", what + " em transmissão ao vivo: "
                    + "sem barra para arrastar");
            return false;
        }
        double target = PlaybackProgress.clampSeek(seconds, ms.duration);
        boolean resumePlaying = "PLAYING".equals(ms.playerState)
                || "BUFFERING".equals(ms.playerState);
        boolean sent = mediaCommand(CastProtocol.mediaSeekJson(
                mediaSessionId(), target, nextRequestId(), resumePlaying),
                what + " -> " + PlaybackProgress.fmt(target)
                        + (ms.duration > 0
                                ? " de " + PlaybackProgress.fmt(ms.duration)
                                : "")
                        + (resumePlaying ? " (segue tocando)"
                                         : " (continua pausado)"));
        if (sent) {
            // Otimista p/ barra não voltar: posição nova já vale
            // até o MEDIA_STATUS de confirmação chegar.
            ms.currentTime = target;
            ms.receivedAtMs = System.currentTimeMillis();
            notifyStatus();
        }
        return sent;
    }

    /**
     * Arrastar a barra: fração 0..1 da duração. Sem duração
     * conhecida não há escala para arrastar — não manda SEEK
     * absoluto errado (v2.4.1); Início/±30s continuam valendo e a
     * duração do YouTube é completada da busca/Innertube.
     */
    public boolean seekFraction(double fraction) {
        CastProtocol.MediaStatus ms = mediaStatus;
        if (ms == null || ms.duration <= 0) {
            Diag.log("cast", "SEEK barra sem duração conhecida: "
                    + "arrastar desligado (Início/±30s funcionam)");
            requestMediaStatus();
            if (ms != null) fetchDurationIfNeeded(ms);
            return false;
        }
        return seekTo(PlaybackProgress.fractionTarget(fraction,
                ms.duration), "SEEK barra "
                + Math.round(fraction * 100) + "%");
    }

    public boolean seekToStart() {
        return seekTo(PlaybackProgress.startTarget(), "SEEK início");
    }

    public boolean seekToMiddle() {
        CastProtocol.MediaStatus ms = mediaStatus;
        double target = ms == null ? -1
                : PlaybackProgress.middleTarget(ms.duration);
        if (target < 0) {
            Diag.log("cast", "SEEK meio sem duração conhecida");
            requestMediaStatus();
            return false;
        }
        return seekTo(target, "SEEK meio");
    }

    /** Quase o fim (duração-10s), sem cair nos créditos/próximo. */
    public boolean seekToEnd() {
        CastProtocol.MediaStatus ms = mediaStatus;
        double target = ms == null ? -1
                : PlaybackProgress.endTarget(ms.duration);
        if (target < 0) {
            Diag.log("cast", "SEEK fim sem duração conhecida");
            requestMediaStatus();
            return false;
        }
        return seekTo(target, "SEEK quase-fim");
    }

    /** Pula propaganda anunciada pulável (caminho v2.6). */
    public boolean skipAd() {
        return skipAd(false);
    }

    /**
     * Pula a propaganda pelo comando oficial SKIP_AD.
     * Anunciada: só quando o receptor diz que já pode
     * (breakStatus + whenSkippable + bit COMMAND_SKIP_AD).
     * Heurística (v3.5.1): propaganda detectada pela duração
     * curta também manda o comando oficial — no diagnóstico
     * real da v3.5.0 o gate antigo bloqueou 14 tentativas sem
     * mandar nada. Continua oficial e rate-limited pelo
     * vigia; nada de seek por cima do anúncio. Loga o envio
     * e a resposta (aceito p/ envio x sem sessão).
     */
    public boolean skipAd(boolean heuristicDetected) {
        CastProtocol.MediaStatus ms = mediaStatus;
        boolean announced = ms != null && ms.canSkipAd();
        boolean heuristic = heuristicDetected || heuristicAdActive;
        if (!AdGuard.skipSendAllowed(
                ms != null && ms.hasSession(), announced,
                heuristic)) {
            Diag.log("cast", "SKIP_AD não mandado: sem sessão "
                    + "ou sem propaganda anunciada/heurística "
                    + "(propaganda="
                    + (ms != null && ms.adPlaying)
                    + " heuristica=" + heuristic + ")");
            requestMediaStatus();
            return false;
        }
        Diag.log("cast", "SKIP_AD oficial mandando ("
                + (announced
                        ? "propaganda pulável anunciada pelo receptor"
                        : "propaganda detectada pela duração curta; "
                                + "receptor não anunciou")
                + ")");
        boolean sent = mediaCommand(CastProtocol.mediaSkipAdJson(
                mediaSessionId(), nextRequestId()), "SKIP_AD");
        Diag.log("cast", "SKIP_AD " + (sent
                ? "enviado ao receptor (resposta vem no "
                        + "MEDIA_STATUS)"
                : "não saiu (sem conexão/app aberto)"));
        return sent;
    }

    /**
     * Velocidade da sessão (v3.4.1, acelerar propaganda):
     * SET_PLAYBACK_RATE oficial. Manda mesmo sem o bit
     * COMMAND_PLAYBACK_RATE (8192) anunciado — o YouTube pode
     * não anunciar e ainda assim responder; quem chama observa
     * o playbackRate do MEDIA_STATUS p/ saber se aceitou.
     * Sem sessão, não manda nada.
     */
    public boolean setPlaybackRate(double rate) {
        CastProtocol.MediaStatus ms = mediaStatus;
        if (ms == null || !ms.hasSession()) {
            Diag.log("cast", "SET_PLAYBACK_RATE " + rate
                    + "x não mandado: sem sessão de mídia");
            requestMediaStatus();
            return false;
        }
        boolean announced = ms.supportedMediaCommands != null
                && (ms.supportedMediaCommands & 8192) != 0;
        Diag.log("cast", "SET_PLAYBACK_RATE "
                + String.format(java.util.Locale.US, "%.2f", rate)
                + "x (receptor anuncia velocidade: "
                + (announced ? "sim" : "não/não informado")
                + "; velocidade atual anunciada: "
                + (ms.playbackRate < 0 ? "não informada"
                        : String.format(java.util.Locale.US,
                                "%.2fx", ms.playbackRate)) + ")");
        return mediaCommand(CastProtocol.mediaSetPlaybackRateJson(
                mediaSessionId(), rate, nextRequestId()),
                "SET_PLAYBACK_RATE");
    }

    /** Play se pausado, pausa se tocando (botão ⏯ da barra). */
    public boolean togglePlayPause() {
        CastProtocol.MediaStatus ms = mediaStatus;
        return ms != null && ms.isPlaying() ? pause() : play();
    }

    /**
     * Toca um vídeo do YouTube no Chromecast (bloqueante — chamar
     * fora da UI): garante o app YouTube aberto, pede o screenId pelo
     * canal MDX e manda setPlaylist pela Lounge API, como o
     * pychromecast/casttube. true se a Lounge aceitou.
     */
    public boolean playYouTube(String videoId) {
        return playYouTube(videoId, 0);
    }

    /** Toca retomando de startSeconds (v3.3 Continuar assistindo). */
    public boolean playYouTube(String videoId, double startSeconds) {
        if (videoId != null && !videoId.equals(expectedYtVideoId)) {
            expectedYtVideoId = videoId;
            expectedYtTitle = null;
            Double cached = ytDurationCache.get(videoId);
            expectedYtDuration = cached == null ? -1 : cached;
        }
        try {
            CastProtocol.ReceiverStatus st = receiverStatus;
            if (st == null || !st.isYouTube()) {
                Diag.log("cast", "YouTube: abrindo app no Chromecast");
                if (!launchApp(CastProtocol.APP_YOUTUBE)) return false;
                if (!waitFor(() -> {
                    CastProtocol.ReceiverStatus s = receiverStatus;
                    return s != null && s.isYouTube()
                            && s.transportId != null;
                }, 15000)) {
                    Diag.log("cast", "YouTube: app não abriu a tempo");
                    return false;
                }
                // Dá tempo do app subir e do CONNECT no transportId.
                Thread.sleep(1500);
            }
            String screenId = requestMdxScreenId(10000);
            if (screenId == null) {
                Diag.log("cast", "YouTube: sem screenId pelo MDX");
                return false;
            }
            boolean ok = YouTubePlay.playViaLoungeScreenId(screenId,
                    videoId, startSeconds);
            Diag.log("cast", "YouTube Lounge setPlaylist " + videoId
                    + " aceito=" + ok);
            if (ok) {
                // v2.4.1: garante a duração p/ barra (busca já pode
                // ter avisado via noteYouTubeVideo; senão Innertube
                // player aqui mesmo, fora da UI).
                if (!ytDurationCache.containsKey(videoId)
                        && ytDurationTried.add(videoId)) {
                    double seconds =
                            YouTubePlay.fetchDurationSeconds(videoId);
                    if (seconds > 0) {
                        ytDurationCache.put(videoId, seconds);
                        if (expectedYtDuration <= 0) {
                            expectedYtDuration = seconds;
                        }
                    }
                }
                Thread.sleep(1200);
                requestMediaStatus();
                refreshStatus();
                // Se o receiver ignorou o currentTime do Lounge,
                // seek oficial corrige p/ o ponto de retomada.
                // v3.5.1: nunca durante segmento de propaganda
                // (anunciado/heuristico/assinatura crua) — no
                // diagnostico real o seek caiu no anuncio de 6s
                // e foi clampado p/ 0:06. Espera o video
                // principal voltar (duracao/seek) ou a posicao
                // chegar perto do alvo sozinha.
                if (startSeconds > 10) {
                    Thread.sleep(1800);
                    long deadline = System.currentTimeMillis()
                            + 90000;
                    boolean loggedWait = false;
                    while (System.currentTimeMillis() < deadline) {
                        requestMediaStatus();
                        Thread.sleep(600);
                        CastProtocol.MediaStatus ms = mediaStatus;
                        double pos = ms == null ? -1
                                : ms.positionNow(
                                        System.currentTimeMillis());
                        if (pos >= 0
                                && Math.abs(pos - startSeconds)
                                        <= 20) {
                            break; // ja retomou sozinho
                        }
                        boolean allowed = ms != null
                                && AdGuard.resumeSeekAllowed(
                                        ms.adPlaying,
                                        heuristicAdActive,
                                        ms.duration,
                                        expectedYtDuration,
                                        PlaybackProgress
                                                .seekExplicitlyUnsupported(
                                                        ms.supportedMediaCommands),
                                        startSeconds);
                        if (allowed && pos >= 0) {
                            Diag.log("cast", "retomada: posicao "
                                    + pos + " longe do alvo "
                                    + startSeconds
                                    + "; seek de correcao");
                            seekTo(startSeconds, "SEEK retomada");
                            break;
                        }
                        if (!loggedWait) {
                            loggedWait = true;
                            Diag.log("cast", "retomada: aguardando "
                                    + "propaganda acabar p/ "
                                    + "corrigir a posicao (alvo "
                                    + startSeconds + "s, duracao "
                                    + "atual "
                                    + (ms == null ? -1
                                            : ms.duration)
                                    + "s) — sem seek no anuncio");
                        }
                        Thread.sleep(900);
                    }
                }
            }
            return ok;
        } catch (Throwable e) {
            Diag.logError("cast", "tocar YouTube no Chromecast falhou", e);
            return false;
        }
    }

    private interface Condition { boolean ok(); }

    private boolean waitFor(Condition condition, long timeoutMs)
            throws InterruptedException {
        long until = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < until) {
            if (condition.ok()) return true;
            Thread.sleep(250);
        }
        return condition.ok();
    }

    /** Pede o screenId ao app YouTube (MDX), com uma repetição. */
    private String requestMdxScreenId(long timeoutMs) {
        String tid = transportId();
        if (tid == null) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            mdxScreenId = null;
            CountDownLatch latch = new CountDownLatch(1);
            mdxLatch = latch;
            Diag.log("cast", "YouTube MDX: pedindo screenId (tentativa "
                    + (attempt + 1) + ")");
            send(tid, CastProtocol.NS_CONNECTION,
                    CastProtocol.connectJson());
            if (!send(tid, CastProtocol.NS_YOUTUBE_MDX,
                    CastProtocol.mdxGetSessionStatusJson())) {
                return null;
            }
            try {
                if (latch.await(timeoutMs / 2, TimeUnit.MILLISECONDS)
                        && mdxScreenId != null) {
                    return mdxScreenId;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return mdxScreenId;
    }

    static String describe(Throwable e) {
        if (e == null) return "erro desconhecido";
        String msg = e.getMessage();
        return e.getClass().getSimpleName()
                + (msg != null && !msg.isEmpty() ? ": " + msg : "");
    }
}
