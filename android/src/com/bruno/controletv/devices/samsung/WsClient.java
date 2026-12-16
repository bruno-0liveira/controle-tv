package com.bruno.controletv.devices.samsung;

import com.bruno.controletv.data.Diag;
import com.bruno.controletv.devices.CertPin;
import com.bruno.controletv.domain.AppInfo;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * Cliente WebSocket mínimo para falar com a TV Samsung:
 * wss://<ip>:8002 (normal) ou ws://<ip>:8001 (reserva p/ firmware antigo).
 *
 * CORREÇÃO v1.1 (o crash da v1.0): nenhum I/O de rede acontece na thread
 * que chama sendText(). Na v1.0 o botão do controle escrevia direto no
 * socket a partir da thread da UI; o Android lança
 * NetworkOnMainThreadException (RuntimeException, não IOException), que
 * escapava do catch e fechava o app a cada comando. Agora sendText() só
 * enfileira; uma thread escritora dedicada faz o write. sendText() também
 * nunca lança exceção: falha vira status na tela, não crash.
 *
 * A TV usa certificado autoassinado no wss; aceitamos o certificado APENAS
 * nesta conexão direta para o IP da TV na rede de casa (documentado no
 * README), como fazem as bibliotecas conhecidas de controle Samsung.
 */
public final class WsClient {
    public interface Listener {
        /** Handshake HTTP 101 feito; pareamento ainda pode estar pendente. */
        void onOpen();
        void onMessage(String text);
        void onClosed(String reason);
        void onError(String message);
    }

    private static final int CONNECT_TIMEOUT_MS = 6000;
    private static final int HANDSHAKE_TIMEOUT_MS = 15000;
    private static final long PING_EVERY_MS = 25000;

    private final String host;
    private final int port;
    private final boolean tls;
    private final String path;
    private final Listener listener;
    private final SecureRandom random = new SecureRandom();
    private final BlockingQueue<byte[]> sendQueue = new LinkedBlockingQueue<>(64);
    private final AtomicBoolean terminalNotified = new AtomicBoolean(false);

    private volatile Socket socket;
    private volatile OutputStream out;
    private volatile boolean open;
    private volatile boolean closedByUs;
    private volatile long lastPingAt;

    private final CertPin.PinningTrustManager pinning;

    public WsClient(String host, int port, boolean tls, String path, Listener listener) {
        this(host, port, tls, path, listener, null);
    }

    /** v3.3: expectedPin = pin TOFU guardado (null no 1º pareamento). */
    public WsClient(String host, int port, boolean tls, String path,
                    Listener listener, String expectedPin) {
        this.host = host;
        this.port = port;
        this.tls = tls;
        this.path = path;
        this.listener = listener;
        this.pinning = new CertPin.PinningTrustManager(expectedPin);
    }

    /** Pin visto no handshake TLS (gravar ao parear). */
    public String seenPin() { return pinning.seenPin(); }

    public boolean isOpen() { return open; }
    public boolean isTls() { return tls; }

    public void connectAsync() {
        Thread t = new Thread(this::run, "tv-ws-reader");
        t.setDaemon(true);
        t.start();
    }

    private void run() {
        try {
            if (closedByUs) return;
            Socket s = tls ? createTlsSocket() : new Socket();
            socket = s;
            Diag.log("ws", "conectando " + (tls ? "wss" : "ws") + "://" + host + ":" + port);
            s.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            if (closedByUs) { closeSocket(); return; }
            s.setTcpNoDelay(true);
            // Timeout durante handshake: TV que aceita TCP mas não responde
            // não pode deixar a tela em "Conectando…" para sempre.
            s.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
            if (s instanceof SSLSocket) ((SSLSocket) s).startHandshake();
            InputStream in = new BufferedInputStream(s.getInputStream());
            out = s.getOutputStream();
            handshake(in);
            if (closedByUs) { closeSocket(); return; }
            s.setSoTimeout(0);
            open = true;
            lastPingAt = System.currentTimeMillis();
            Diag.log("ws", "handshake ok (101), aguardando pareamento da TV");
            Thread writer = new Thread(this::writerLoop, "tv-ws-writer");
            writer.setDaemon(true);
            writer.start();
            notifyOpen();
            readLoop(in);
            if (!closedByUs) notifyClosed("A TV encerrou a conexão.");
        } catch (Throwable e) {
            Diag.logError("ws", "falha de conexão", e);
            if (!closedByUs) notifyError(describe(e));
        } finally {
            open = false;
            closeSocket();
        }
    }

    private SSLSocket createTlsSocket() throws Exception {
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[]{pinning}, random);
        return (SSLSocket) ctx.getSocketFactory().createSocket();
    }

    private void handshake(InputStream in) throws IOException {
        byte[] keyBytes = new byte[16];
        random.nextBytes(keyBytes);
        String key = Base64.getEncoder().encodeToString(keyBytes);
        String req = "GET " + path + " HTTP/1.1\r\n"
                + "Host: " + host + ":" + port + "\r\n"
                + "Upgrade: websocket\r\n"
                + "Connection: Upgrade\r\n"
                + "Sec-WebSocket-Key: " + key + "\r\n"
                + "Sec-WebSocket-Version: 13\r\n"
                + "User-Agent: " + AppInfo.NAME + "/1.3\r\n"
                + "\r\n";
        out.write(req.getBytes(StandardCharsets.US_ASCII));
        out.flush();

        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int matched = 0;
        byte[] end = {'\r', '\n', '\r', '\n'};
        while (matched < 4) {
            int b = in.read();
            if (b < 0) throw new IOException("A TV fechou a conexão durante o pareamento.");
            head.write(b);
            matched = (b == end[matched]) ? matched + 1 : (b == '\r' ? 1 : 0);
            if (head.size() > 16384)
                throw new IOException("Resposta estranha da TV no pareamento.");
        }
        String status = head.toString(StandardCharsets.US_ASCII.name());
        String firstLine = status.split("\r\n")[0];
        Diag.log("ws", "resposta do handshake: " + firstLine);
        if (!firstLine.contains(" 101")) {
            throw new IOException("A TV recusou a conexão (" + firstLine + ").");
        }
    }

    private void readLoop(InputStream in) throws IOException {
        ByteArrayOutputStream fragments = null;
        while (!closedByUs) {
            WsFrames.Frame f = WsFrames.readFrame(in);
            switch (f.opcode) {
                case WsFrames.OP_PING:
                    enqueueFrame(WsFrames.OP_PONG, f.payload);
                    break;
                case WsFrames.OP_PONG:
                    break;
                case WsFrames.OP_CLOSE:
                    enqueueFrame(WsFrames.OP_CLOSE, new byte[0]);
                    return;
                case WsFrames.OP_TEXT:
                case WsFrames.OP_BINARY:
                    if (f.fin) {
                        notifyMessage(new String(f.payload, StandardCharsets.UTF_8));
                    } else {
                        fragments = new ByteArrayOutputStream();
                        fragments.write(f.payload);
                    }
                    break;
                case WsFrames.OP_CONTINUATION:
                    if (fragments != null) {
                        fragments.write(f.payload);
                        if (fragments.size() > 1_000_000)
                            throw new IOException("mensagem da TV grande demais");
                        if (f.fin) {
                            notifyMessage(fragments.toString(StandardCharsets.UTF_8.name()));
                            fragments = null;
                        }
                    }
                    break;
                default:
                    break;
            }
        }
    }

    /** Thread escritora: único lugar que escreve no socket depois do handshake. */
    private void writerLoop() {
        try {
            while (!closedByUs && open) {
                byte[] frame = sendQueue.poll(5, TimeUnit.SECONDS);
                if (frame != null) {
                    OutputStream o = out;
                    if (o == null) throw new IOException("sem conexão");
                    o.write(frame);
                    o.flush();
                }
                long now = System.currentTimeMillis();
                if (now - lastPingAt >= PING_EVERY_MS) {
                    lastPingAt = now;
                    writeFrameNow(WsFrames.OP_PING, new byte[0]);
                }
            }
        } catch (Throwable e) {
            if (!closedByUs) {
                Diag.logError("ws", "falha ao enviar comando", e);
                open = false;
                closeSocket(); // acorda o leitor, que encerra o ciclo
                notifyError("a conexão com a TV caiu ao enviar o comando ("
                        + describe(e) + ")");
            }
        }
    }

    private void writeFrameNow(int opcode, byte[] payload) throws IOException {
        OutputStream o = out;
        if (o == null) throw new IOException("sem conexão");
        byte[] mask = new byte[4];
        random.nextBytes(mask);
        o.write(WsFrames.encodeClientFrame(opcode, payload, mask));
        o.flush();
    }

    private boolean enqueueFrame(int opcode, byte[] payload) {
        try {
            byte[] mask = new byte[4];
            random.nextBytes(mask);
            return sendQueue.offer(WsFrames.encodeClientFrame(opcode, payload, mask));
        } catch (Throwable e) {
            Diag.logError("ws", "falha ao enfileirar frame", e);
            return false;
        }
    }

    /**
     * Enfileira um comando. Seguro chamar da thread da UI: não faz I/O,
     * não lança exceção. Retorna false se não há conexão utilizável.
     */
    public boolean sendText(String text) {
        try {
            if (!open || closedByUs) return false;
            return enqueueFrame(WsFrames.OP_TEXT, text.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable e) {
            Diag.logError("ws", "sendText falhou", e);
            return false;
        }
    }

    public void close() {
        closedByUs = true;
        open = false;
        closeSocket();
    }

    private void closeSocket() {
        Socket s = socket;
        if (s != null) {
            try { s.close(); } catch (Throwable ignored) {}
        }
    }

    // Callbacks do listener nunca podem derrubar as threads do WebSocket,
    // e o aviso terminal (closed/error) é entregue no máximo uma vez.
    private void notifyOpen() {
        try { listener.onOpen(); }
        catch (Throwable e) { Diag.logError("ws", "listener.onOpen lançou", e); }
    }

    private void notifyMessage(String text) {
        try { listener.onMessage(text); }
        catch (Throwable e) { Diag.logError("ws", "listener.onMessage lançou", e); }
    }

    private void notifyClosed(String reason) {
        if (!terminalNotified.compareAndSet(false, true)) return;
        try { listener.onClosed(reason); }
        catch (Throwable e) { Diag.logError("ws", "listener.onClosed lançou", e); }
    }

    private void notifyError(String message) {
        if (!terminalNotified.compareAndSet(false, true)) return;
        try { listener.onError(message); }
        catch (Throwable e) { Diag.logError("ws", "listener.onError lançou", e); }
    }

    public static String describe(Throwable e) {
        if (e == null) return "erro desconhecido";
        String msg = e.getMessage();
        return e.getClass().getSimpleName() + (msg != null ? ": " + msg : "");
    }

}
