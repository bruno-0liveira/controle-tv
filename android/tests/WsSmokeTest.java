import com.bruno.controletv.devices.samsung.SamsungProtocol;
import com.bruno.controletv.devices.samsung.WsClient;
import com.bruno.controletv.devices.samsung.WsFrames;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;

/**
 * Teste de fumaça do WsClient contra um servidor TLS local com certificado
 * autoassinado (igual ao da TV): handshake, mensagem, ping->pong.
 * Uso: java WsSmokeTest <keystore.jks> <senha>
 * (precisa de loopback TCP livre; na VM da Muse o TCP direto do Java é
 * interceptado pela política de rede, então lá ele não roda — no aparelho
 * ou num PC comum, roda.)
 */
public class WsSmokeTest {
    public static void main(String[] args) throws Exception {
        KeyStore ks = KeyStore.getInstance("JKS");
        try (InputStream in = new FileInputStream(args[0])) {
            ks.load(in, args[1].toCharArray());
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, args[1].toCharArray());
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(kmf.getKeyManagers(), null, null);
        SSLServerSocket server = (SSLServerSocket) ctx.getServerSocketFactory()
                .createServerSocket(0);
        int port = server.getLocalPort();

        AtomicReference<String> serverGotKey = new AtomicReference<>();
        AtomicReference<String> serverGotPong = new AtomicReference<>();
        AtomicReference<String> serverError = new AtomicReference<>();
        Thread serverThread = new Thread(() -> {
            try (SSLSocket s = (SSLSocket) server.accept()) {
                s.setSoTimeout(10000);
                InputStream in = new BufferedInputStream(s.getInputStream());
                OutputStream out = s.getOutputStream();
                // Lê cabeçalhos do handshake
                ByteArrayOutputStream head = new ByteArrayOutputStream();
                int matched = 0;
                byte[] end = {'\r', '\n', '\r', '\n'};
                while (matched < 4) {
                    int b = in.read();
                    if (b < 0) throw new RuntimeException("EOF no handshake");
                    head.write(b);
                    matched = (b == end[matched]) ? matched + 1 : (b == '\r' ? 1 : 0);
                }
                String req = head.toString(StandardCharsets.US_ASCII.name());
                if (!req.contains("samsung.remote.control") || !req.contains("Upgrade: websocket"))
                    throw new RuntimeException("handshake inesperado: " + req.split("\r\n")[0]);
                out.write(("HTTP/1.1 101 Switching Protocols\r\n"
                        + "Upgrade: websocket\r\nConnection: Upgrade\r\n"
                        + "Sec-WebSocket-Accept: dummy\r\n\r\n")
                        .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                // Manda o evento de conexão (frame de servidor, sem máscara) + ping
                byte[] msg = "{\"event\":\"ms.channel.connect\",\"data\":{\"token\":\"4242\"}}"
                        .getBytes(StandardCharsets.UTF_8);
                out.write(serverFrame(WsFrames.OP_TEXT, msg));
                out.write(serverFrame(WsFrames.OP_PING, "hi".getBytes(StandardCharsets.UTF_8)));
                out.flush();
                // Espera a tecla e o pong do cliente (em qualquer ordem)
                for (int i = 0; i < 2; i++) {
                    WsFrames.Frame f = WsFrames.readFrame(in);
                    String payload = new String(f.payload, StandardCharsets.UTF_8);
                    if (f.opcode == WsFrames.OP_TEXT) serverGotKey.set(payload);
                    else if (f.opcode == WsFrames.OP_PONG) serverGotPong.set(payload);
                }
            } catch (Exception e) {
                serverError.set(String.valueOf(e));
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();

        CountDownLatch opened = new CountDownLatch(1);
        CountDownLatch messaged = new CountDownLatch(1);
        AtomicReference<String> clientMsg = new AtomicReference<>();
        AtomicReference<String> clientError = new AtomicReference<>();
        WsClient client = new WsClient("127.0.0.1", port, true,
                SamsungProtocol.remotePath(null), new WsClient.Listener() {
            @Override public void onOpen() { opened.countDown(); }
            @Override public void onMessage(String text) {
                clientMsg.set(text);
                messaged.countDown();
            }
            @Override public void onClosed(String reason) {}
            @Override public void onError(String message) { clientError.set(message); }
        });
        client.connectAsync();
        if (!opened.await(10, TimeUnit.SECONDS))
            throw new AssertionError("cliente não abriu: " + clientError.get() + " | servidor: " + serverError.get());
        if (!messaged.await(10, TimeUnit.SECONDS))
            throw new AssertionError("cliente não recebeu mensagem: " + clientError.get());
        if (!"4242".equals(SamsungProtocol.channelToken(clientMsg.get())))
            throw new AssertionError("token errado: " + clientMsg.get());
        if (!client.sendText(SamsungProtocol.keyMessage("KEY_VOLUP")))
            throw new AssertionError("sendText falhou");
        serverThread.join(10000);
        client.close();
        server.close();
        if (serverError.get() != null) throw new AssertionError("servidor: " + serverError.get());
        if (serverGotKey.get() == null || !serverGotKey.get().contains("KEY_VOLUP"))
            throw new AssertionError("servidor não recebeu a tecla: " + serverGotKey.get());
        if (!"hi".equals(serverGotPong.get()))
            throw new AssertionError("servidor não recebeu pong: " + serverGotPong.get());
        System.out.println("WS SMOKE TEST PASSOU (handshake TLS autoassinado, token, tecla mascarada, ping->pong)");
    }

    private static byte[] serverFrame(int opcode, byte[] payload) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x80 | opcode);
        if (payload.length < 126) out.write(payload.length);
        else {
            out.write(126);
            out.write((payload.length >> 8) & 0xff);
            out.write(payload.length & 0xff);
        }
        out.write(payload, 0, payload.length);
        return out.toByteArray();
    }
}
