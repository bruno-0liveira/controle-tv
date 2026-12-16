package com.bruno.controletv.devices.cast;

import com.bruno.controletv.ads.AdGuard;
import com.bruno.controletv.catalog.YouTubePlay;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Protocolo Google Cast v2 (Chromecast clássico, o redondo sem
 * controle) — lógica pura, testável na JVM, sem dependências.
 *
 * Transporte: TLS na porta 8009 (certificado autoassinado do
 * aparelho), mensagens CastMessage em Protocol Buffers com prefixo
 * de tamanho de 4 bytes big-endian. Campos do cast_channel.proto:
 * 1 protocol_version (enum, 0), 2 source_id, 3 destination_id,
 * 4 namespace, 5 payload_type (0=STRING), 6 payload_utf8 (JSON).
 *
 * Namespaces (pychromecast / node-castv2):
 * - tp.connection: CONNECT/CLOSE (conexão virtual por destino)
 * - tp.heartbeat: PING/PONG a cada ~5s
 * - receiver: LAUNCH/STOP/GET_STATUS/SET_VOLUME no "receiver-0"
 * - media: LOAD/PLAY/PAUSE/SEEK/STOP/GET_STATUS no transportId do app
 * - youtube.mdx: getMdxSessionStatus -> screenId do YouTube, para
 *   tocar vídeo via Lounge (mesmo caminho do casttube/pychromecast)
 *
 * O Chromecast clássico é só "cast": não tem telas para navegar nem
 * loja para instalar/desinstalar. Quem manda conteúdo é o celular.
 */
public final class CastProtocol {
    private CastProtocol() {}

    public static final int CAST_PORT = 8009;
    public static final String SERVICE_TYPE = "_googlecast._tcp";
    public static final String SENDER_ID = "sender-0";
    public static final String RECEIVER_ID = "receiver-0";

    public static final String NS_CONNECTION =
            "urn:x-cast:com.google.cast.tp.connection";
    public static final String NS_HEARTBEAT =
            "urn:x-cast:com.google.cast.tp.heartbeat";
    public static final String NS_RECEIVER =
            "urn:x-cast:com.google.cast.receiver";
    public static final String NS_MEDIA =
            "urn:x-cast:com.google.cast.media";
    public static final String NS_YOUTUBE_MDX =
            "urn:x-cast:com.google.youtube.mdx";

    /** App YouTube do Chromecast (pychromecast APP_YOUTUBE). */
    public static final String APP_YOUTUBE = "233637DE";
    /** Default Media Receiver: só toca URL de mídia direta. */
    public static final String APP_DEFAULT_MEDIA = "CC1AD845";
    /** Tela inicial/ambiente do Chromecast (backdrop). */
    public static final String APP_BACKDROP = "E8C28D3C";

    // ------------------------------------------------------- CastMessage

    public static final class CastMessage {
        public final String sourceId;
        public final String destinationId;
        public final String namespace;
        public final String payload;

        public CastMessage(String sourceId, String destinationId,
                           String namespace, String payload) {
            this.sourceId = sourceId == null ? SENDER_ID : sourceId;
            this.destinationId = destinationId == null
                    ? RECEIVER_ID : destinationId;
            this.namespace = namespace == null ? "" : namespace;
            this.payload = payload == null ? "" : payload;
        }
    }

    private static void writeVarint(ByteArrayOutputStream out, long value) {
        long v = value;
        while (true) {
            int b = (int) (v & 0x7f);
            v >>>= 7;
            if (v == 0) {
                out.write(b);
                return;
            }
            out.write(b | 0x80);
        }
    }

    private static void writeTag(ByteArrayOutputStream out, int field,
                                 int wireType) {
        writeVarint(out, ((long) field << 3) | wireType);
    }

    private static void writeString(ByteArrayOutputStream out, int field,
                                    String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeTag(out, field, 2);
        writeVarint(out, bytes.length);
        out.write(bytes, 0, bytes.length);
    }

    /** Serializa o CastMessage (protobuf, campos 1..6). */
    public static byte[] encode(CastMessage msg) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeTag(out, 1, 0);
        writeVarint(out, 0); // CASTV2_1_0 (required, mesmo sendo 0)
        writeString(out, 2, msg.sourceId);
        writeString(out, 3, msg.destinationId);
        writeString(out, 4, msg.namespace);
        writeTag(out, 5, 0);
        writeVarint(out, 0); // STRING
        writeString(out, 6, msg.payload);
        return out.toByteArray();
    }

    /** Pacote completo: tamanho 4 bytes BE + CastMessage. */
    public static byte[] frame(CastMessage msg) {
        byte[] body = encode(msg);
        byte[] packet = new byte[4 + body.length];
        packet[0] = (byte) (body.length >>> 24);
        packet[1] = (byte) (body.length >>> 16);
        packet[2] = (byte) (body.length >>> 8);
        packet[3] = (byte) body.length;
        System.arraycopy(body, 0, packet, 4, body.length);
        return packet;
    }

    private static final class Reader {
        final byte[] data;
        int pos;
        Reader(byte[] data) { this.data = data; }

        long varint() {
            long result = 0;
            int shift = 0;
            while (pos < data.length && shift < 64) {
                int b = data[pos++] & 0xff;
                result |= (long) (b & 0x7f) << shift;
                if ((b & 0x80) == 0) return result;
                shift += 7;
            }
            throw new IllegalArgumentException("varint truncado");
        }

        byte[] bytes(int len) {
            if (len < 0 || pos + len > data.length) {
                throw new IllegalArgumentException("campo truncado");
            }
            byte[] out = new byte[len];
            System.arraycopy(data, pos, out, 0, len);
            pos += len;
            return out;
        }

        void skip(int wireType) {
            switch (wireType) {
                case 0: varint(); break;
                case 1: bytes(8); break;
                case 2: bytes((int) varint()); break;
                case 5: bytes(4); break;
                default:
                    throw new IllegalArgumentException(
                            "wire type desconhecido: " + wireType);
            }
        }
    }

    /** Decodifica um CastMessage; null se o pacote não fizer sentido. */
    public static CastMessage decode(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            Reader r = new Reader(body);
            String source = null, dest = null, ns = null, payload = "";
            while (r.pos < body.length) {
                long tag = r.varint();
                int field = (int) (tag >>> 3);
                int wire = (int) (tag & 7);
                if (wire == 2 && field >= 2 && field <= 7) {
                    String value = new String(r.bytes((int) r.varint()),
                            StandardCharsets.UTF_8);
                    if (field == 2) source = value;
                    else if (field == 3) dest = value;
                    else if (field == 4) ns = value;
                    else if (field == 6) payload = value;
                    // campo 7 (payload_binary): ignorado de propósito
                } else {
                    r.skip(wire);
                }
            }
            if (ns == null) return null;
            return new CastMessage(source, dest, ns, payload);
        } catch (Throwable e) {
            return null;
        }
    }

    // ------------------------------------------------- mensagens JSON

    static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\")
                .replace("\"", "\\\"").replace("\n", " ")
                .replace("\r", " ");
    }

    public static String connectJson() {
        return "{\"type\":\"CONNECT\"}";
    }

    public static String closeJson() {
        return "{\"type\":\"CLOSE\"}";
    }

    public static String pingJson() {
        return "{\"type\":\"PING\"}";
    }

    public static String pongJson() {
        return "{\"type\":\"PONG\"}";
    }

    public static String getReceiverStatusJson(int requestId) {
        return "{\"type\":\"GET_STATUS\",\"requestId\":" + requestId + "}";
    }

    public static String launchJson(String appId, int requestId) {
        return "{\"type\":\"LAUNCH\",\"appId\":\"" + esc(appId)
                + "\",\"requestId\":" + requestId + "}";
    }

    public static String stopAppJson(String sessionId, int requestId) {
        return "{\"type\":\"STOP\",\"sessionId\":\"" + esc(sessionId)
                + "\",\"requestId\":" + requestId + "}";
    }

    /** Volume do aparelho: level 0..1 e/ou muted. */
    public static String setVolumeJson(Double level, Boolean muted,
                                       int requestId) {
        StringBuilder vol = new StringBuilder("{");
        boolean first = true;
        if (level != null) {
            vol.append("\"level\":").append(String.format(Locale.US,
                    "%.3f", clampVolume(level)));
            first = false;
        }
        if (muted != null) {
            if (!first) vol.append(',');
            vol.append("\"muted\":").append(muted);
        }
        vol.append('}');
        return "{\"type\":\"SET_VOLUME\",\"volume\":" + vol
                + ",\"requestId\":" + requestId + "}";
    }

    public static double clampVolume(double level) {
        if (Double.isNaN(level)) return 0;
        return Math.max(0, Math.min(1, level));
    }

    /** Novo nível ao apertar volume +/- (passo de 5%). */
    public static double volumeAfterStep(double current, int steps) {
        return clampVolume(current + steps * 0.05);
    }

    /** Percentual inteiro do volume (0..100), para a tela e comparações. */
    public static int volumePercent(double level) {
        return (int) Math.round(clampVolume(level) * 100);
    }

    /**
     * O pedido de volume mudaria alguma coisa? (v1.8) No teste real o
     * Bruno apertou Volume + já no 100% e o app mandou SET_VOLUME
     * 100% seis vezes seguidas. Se o alvo é o percentual atual, não
     * há comando para mandar — a tela avisa "já está no máximo".
     */
    public static boolean volumeWouldChange(double current, double target) {
        return volumePercent(current) != volumePercent(target);
    }

    private static String mediaJson(String type, int mediaSessionId,
                                    int requestId, String extra) {
        return "{\"type\":\"" + type + "\",\"mediaSessionId\":"
                + mediaSessionId + ",\"requestId\":" + requestId
                + (extra == null ? "" : extra) + "}";
    }

    public static String mediaPlayJson(int mediaSessionId, int requestId) {
        return mediaJson("PLAY", mediaSessionId, requestId, null);
    }

    public static String mediaPauseJson(int mediaSessionId, int requestId) {
        return mediaJson("PAUSE", mediaSessionId, requestId, null);
    }

    public static String mediaStopJson(int mediaSessionId, int requestId) {
        return mediaJson("STOP", mediaSessionId, requestId, null);
    }

    public static String mediaSeekJson(int mediaSessionId, double seconds,
                                       int requestId) {
        return mediaSeekJson(mediaSessionId, seconds, requestId, true);
    }

    /**
     * SEEK preservando o estado (v2.4): se estava pausado, continua
     * pausado no ponto novo (PLAYBACK_PAUSE); tocando, segue tocando
     * (PLAYBACK_START). Arrastar a barra não pode dar play sozinho
     * num filme que o Bruno tinha pausado.
     */
    public static String mediaSeekJson(int mediaSessionId, double seconds,
                                       int requestId, boolean resumePlaying) {
        return mediaJson("SEEK", mediaSessionId, requestId,
                ",\"currentTime\":" + String.format(Locale.US, "%.1f",
                        Math.max(0, seconds))
                        + ",\"resumeState\":\""
                        + (resumePlaying ? "PLAYBACK_START"
                                         : "PLAYBACK_PAUSE") + "\"");
    }

    /**
     * SKIP_AD oficial (v2.6): pula a propaganda atual quando o
     * receptor anuncia que ela é pulável (breakStatus +
     * whenSkippable atingido + bit COMMAND_SKIP_AD). É o mesmo
     * comando que os senders oficiais mandam — nada de seek por
     * cima do anúncio.
     */
    public static String mediaSkipAdJson(int mediaSessionId,
                                         int requestId) {
        return mediaJson("SKIP_AD", mediaSessionId, requestId, null);
    }

    /**
     * SET_PLAYBACK_RATE oficial (v3.4.1): velocidade da sessão
     * (1.0 = normal; pedido 10x no anúncio, receptor pode capar/ignorar). É o comando que os senders
     * oficiais mandam (SetPlaybackRateRequestData: mediaSessionId
     * + playbackRate); o receptor pode ignorar — em propaganda o
     * YouTube tende a proteger o anúncio. O MEDIA_STATUS devolve
     * playbackRate, então dá p/ saber se aceitou.
     */
    public static String mediaSetPlaybackRateJson(int mediaSessionId,
            double rate, int requestId) {
        double r = Math.max(0.25, Math.min(10.0, rate));
        return mediaJson("SET_PLAYBACK_RATE", mediaSessionId,
                requestId, ",\"playbackRate\":"
                        + String.format(Locale.US, "%.2f", r));
    }

    public static String mediaGetStatusJson(int requestId) {
        return "{\"type\":\"GET_STATUS\",\"requestId\":" + requestId + "}";
    }

    /** LOAD no Default Media Receiver: só URL de mídia direta. */
    public static String mediaLoadJson(String contentUrl, String title,
                                       int requestId) {
        return "{\"type\":\"LOAD\",\"requestId\":" + requestId
                + ",\"media\":{\"contentId\":\"" + esc(contentUrl)
                + "\",\"streamType\":\"BUFFERED\""
                + ",\"metadata\":{\"metadataType\":0,\"title\":\""
                + esc(title) + "\"}},\"autoplay\":true}";
    }

    /** Pede a sessão MDX do YouTube (resposta traz o screenId). */
    public static String mdxGetSessionStatusJson() {
        return "{\"type\":\"getMdxSessionStatus\"}";
    }

    // ------------------------------------------------------ parsers JSON

    static String jsonString(String json, String field) {
        if (json == null) return null;
        Matcher m = Pattern.compile("\"" + Pattern.quote(field)
                + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(json);
        if (!m.find()) return null;
        return YouTubePlay.unescapeJson(m.group(1));
    }

    static Double jsonNumber(String json, String field) {
        if (json == null) return null;
        Matcher m = Pattern.compile("\"" + Pattern.quote(field)
                + "\"\\s*:\\s*(-?[0-9]+(?:\\.[0-9]+)?)").matcher(json);
        if (!m.find()) return null;
        try {
            return Double.parseDouble(m.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static Boolean jsonBool(String json, String field) {
        if (json == null) return null;
        Matcher m = Pattern.compile("\"" + Pattern.quote(field)
                + "\"\\s*:\\s*(true|false)").matcher(json);
        return m.find() ? Boolean.valueOf(m.group(1)) : null;
    }

    public static String messageType(String json) {
        return jsonString(json, "type");
    }

    /** Estado do aparelho (RECEIVER_STATUS). */
    public static final class ReceiverStatus {
        public double volumeLevel = -1;
        public boolean muted;
        public boolean standby;
        public String appId;
        public String displayName;
        public String sessionId;
        public String transportId;
        public String statusText;
        public final List<String> namespaces = new ArrayList<>();

        public boolean hasApp() {
            return appId != null && !appId.isEmpty()
                    && !APP_BACKDROP.equals(appId);
        }

        public boolean isYouTube() {
            return APP_YOUTUBE.equals(appId);
        }

        public String describe() {
            if (!hasApp()) return "Nada tocando (tela inicial do Chromecast)";
            String name = displayName != null ? displayName : appId;
            return statusText != null && !statusText.isEmpty()
                    ? name + " — " + statusText : name;
        }
    }

    public static ReceiverStatus parseReceiverStatus(String json) {
        if (json == null || !"RECEIVER_STATUS".equals(messageType(json))) {
            return null;
        }
        ReceiverStatus st = new ReceiverStatus();
        Double level = jsonNumber(json, "level");
        if (level != null) st.volumeLevel = clampVolume(level);
        Boolean muted = jsonBool(json, "muted");
        st.muted = muted != null && muted;
        Boolean standby = jsonBool(json, "isStandBy");
        st.standby = standby != null && standby;
        int appsAt = json.indexOf("\"applications\"");
        if (appsAt >= 0) {
            String tail = json.substring(appsAt);
            st.appId = jsonString(tail, "appId");
            st.displayName = jsonString(tail, "displayName");
            st.sessionId = jsonString(tail, "sessionId");
            st.transportId = jsonString(tail, "transportId");
            st.statusText = jsonString(tail, "statusText");
            Matcher ns = Pattern.compile("\"name\"\\s*:\\s*\"(urn:x-cast:[^\"]+)\"")
                    .matcher(tail);
            while (ns.find()) st.namespaces.add(ns.group(1));
        }
        return st;
    }

    /**
     * Estado da mídia (MEDIA_STATUS) de QUALQUER aplicativo receptor
     * (v2.4): YouTube aberto pelo nosso app ou Netflix/HBO Max/Prime
     * Video transmitidos do aplicativo do celular — todos falam o
     * mesmo namespace de mídia, então a barra de progresso funciona
     * para todos, desde que o receiver exponha a sessão e aceite
     * seek (supportedMediaCommands).
     */
    public static final class MediaStatus {
        public int mediaSessionId = -1;
        public String playerState;   // PLAYING, PAUSED, BUFFERING, IDLE
        public double currentTime = -1;
        public double duration = -1;
        public String title;
        public String subtitle;
        public String contentId;
        /** videoId do YouTube extraído de contentId/customData, ou null. */
        public String videoId;
        /**
         * De onde veio a duração: "receiver" (media.duration),
         * "receiver:<campo>" (campo alternativo), "busca" (resultado
         * Innertube que mandamos tocar), "innertube" (player) ou
         * "desconhecida" — o receiver do YouTube (MDX) NÃO manda
         * media.duration no teste real da v2.4.0 (posição 16:44 /
         * --:--), então a duração é completada por fora (v2.4.1).
         */
        public String durationSource = "desconhecida";
        /** Campos presentes no MEDIA_STATUS (só nomes, p/ Diagnóstico). */
        public String fieldsPresent = "";
        public String streamType;    // BUFFERED, LIVE, NONE
        public String idleReason;
        /** Bitmask do receiver (SEEK=2); null = não informado. */
        public Integer supportedMediaCommands;
        // Propaganda (v2.6): só campo explícito do receptor
        // (breakStatus presente durante o anúncio, ou
        // isPlayingAd). O YouTube (MDX) não expõe — aí fica
        // false e a tela diz honestamente que não dá p/ saber.
        public boolean adPlaying;
        public String breakClipId;
        public double currentBreakTime = -1;
        public double currentBreakClipTime = -1;
        /** Segundos até poder pular; -1 = não pulável/ausente. */
        public double whenSkippable = -1;
        /** Velocidade anunciada; -1 = receptor não informou. */
        public double playbackRate = -1;

        /** Receptor anuncia o comando oficial de pular anúncio? */
        public boolean skipAdSupported() {
            return supportedMediaCommands != null
                    && (supportedMediaCommands
                            & AdGuard.CMD_SKIP_AD) != 0;
        }

        /** Pode pular a propaganda agora (tudo explícito)? */
        public boolean canSkipAd() {
            return AdGuard.skipAllowed(adPlaying,
                    supportedMediaCommands, whenSkippable,
                    currentBreakClipTime);
        }
        /** Quando este estado chegou (p/ interpolar a posição). */
        public long receivedAtMs;

        public boolean isPlaying() {
            return "PLAYING".equals(playerState)
                    || "BUFFERING".equals(playerState);
        }

        public boolean hasSession() {
            return mediaSessionId >= 0 && playerState != null;
        }

        public boolean isLive() {
            return PlaybackProgress.isLive(streamType, duration);
        }

        public boolean seekSupported() {
            return PlaybackProgress.seekSupported(supportedMediaCommands);
        }

        public boolean canSeek() {
            return hasSession() && PlaybackProgress.canSeek(
                    duration, streamType, supportedMediaCommands);
        }

        /** Posição estimada agora (interpola tocando). */
        public double positionNow(long nowMs) {
            return PlaybackProgress.positionAt(currentTime, playerState,
                    receivedAtMs, nowMs, duration);
        }

        /** Resumo p/ Diagnóstico: estado, posição/duração, seek. */
        public String diagSummary(String appName) {
            return (appName != null ? appName : "app?")
                    + " estado=" + playerState
                    + " posicao=" + PlaybackProgress.fmt(currentTime)
                    + "/" + (isLive() ? "ao vivo"
                            : PlaybackProgress.fmt(duration))
                    + " seek=" + (supportedMediaCommands == null
                            ? "não informado (tentando)"
                            : seekSupported() ? "sim" : "não")
                    + " propaganda=" + (adPlaying
                            ? "sim(pular="
                                + (canSkipAd() ? "agora"
                                    : whenSkippable >= 0
                                        ? "em " + Math.round(
                                            AdGuard.secondsUntilSkippable(
                                                whenSkippable,
                                                currentBreakClipTime))
                                            + "s"
                                        : "não pulável")
                                + ")"
                            : "não anunciada")
                    + " velocidade=" + (playbackRate < 0
                            ? "não informada"
                            : String.format(Locale.US, "%.2fx",
                                    playbackRate))
                    + " duracaoFonte=" + durationSource
                    + (fieldsPresent != null && !fieldsPresent.isEmpty()
                            ? " campos=[" + fieldsPresent + "]" : "")
                    + (title != null && !title.isEmpty()
                            ? " titulo=\"" + title + "\"" : "");
        }

        public String describe() {
            StringBuilder sb = new StringBuilder();
            if (title != null && !title.isEmpty()) sb.append(title);
            if (playerState != null) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("PLAYING".equals(playerState) ? "tocando"
                        : "PAUSED".equals(playerState) ? "pausado"
                        : "BUFFERING".equals(playerState) ? "carregando"
                        : playerState.toLowerCase(Locale.US));
            }
            if (isLive()) {
                sb.append(" · ao vivo");
            } else if (currentTime >= 0 && duration > 0) {
                sb.append(" · ").append(PlaybackProgress.fmt(currentTime))
                        .append(" / ").append(PlaybackProgress.fmt(duration));
            }
            return sb.toString();
        }
    }

    static String fmtTime(double seconds) {
        long s = Math.max(0, Math.round(seconds));
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /**
     * videoId do YouTube (11 caracteres) a partir de um texto qualquer
     * do MEDIA_STATUS: contentId puro, URL watch?v=/youtu.be/, ou
     * campo videoId do customData. null se não parecer YouTube.
     */
    public static String youtubeVideoIdOf(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.matches("[A-Za-z0-9_-]{11}")) return t;
        Matcher m = Pattern.compile(
                "(?:[?&]v=|youtu\\.be/|/embed/|/shorts/)"
                        + "([A-Za-z0-9_-]{11})").matcher(t);
        return m.find() ? m.group(1) : null;
    }

    /** Nomes dos campos relevantes presentes (sem valores, p/ log). */
    static String mediaFieldsPresent(String json) {
        String[] keys = {"mediaSessionId", "playerState", "currentTime",
                "duration", "durationSeconds", "lengthSeconds",
                "videoLength", "contentId", "contentUrl", "streamType",
                "supportedMediaCommands", "metadata", "customData",
                "videoId", "title", "breakStatus", "breakClipId",
                "currentBreakTime", "currentBreakClipTime",
                "whenSkippable", "isPlayingAd", "playbackRate"};
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (json.contains("\"" + k + "\"")) {
                if (sb.length() > 0) sb.append(',');
                sb.append(k);
            }
        }
        return sb.toString();
    }

    public static MediaStatus parseMediaStatus(String json) {
        if (json == null || !"MEDIA_STATUS".equals(messageType(json))) {
            return null;
        }
        MediaStatus ms = new MediaStatus();
        ms.fieldsPresent = mediaFieldsPresent(json);
        Double id = jsonNumber(json, "mediaSessionId");
        if (id != null) ms.mediaSessionId = id.intValue();
        ms.playerState = jsonString(json, "playerState");
        Double cur = jsonNumber(json, "currentTime");
        if (cur != null) ms.currentTime = cur;
        // Duração (v2.4.1): o caminho normal é media.duration, mas o
        // receiver do YouTube não manda nenhum — tenta também os
        // nomes alternativos que alguns receivers usam, inclusive
        // dentro de customData, e registra a fonte p/ o Diagnóstico.
        String[] durationFields = {"duration", "durationSeconds",
                "lengthSeconds", "videoLength", "totalDuration",
                "durationSec"};
        for (String field : durationFields) {
            Double dur = jsonNumber(json, field);
            if (dur == null) {
                String durText = jsonString(json, field);
                if (durText != null) {
                    try { dur = Double.parseDouble(durText.trim()); }
                    catch (NumberFormatException ignored) {}
                }
            }
            if (dur != null && dur > 0) {
                ms.duration = dur;
                ms.durationSource = "duration".equals(field)
                        ? "receiver" : "receiver:" + field;
                break;
            }
        }
        ms.contentId = jsonString(json, "contentId");
        if (ms.contentId == null) {
            ms.contentId = jsonString(json, "contentUrl");
        }
        ms.videoId = youtubeVideoIdOf(ms.contentId);
        if (ms.videoId == null) {
            ms.videoId = youtubeVideoIdOf(jsonString(json, "videoId"));
        }
        ms.streamType = jsonString(json, "streamType");
        ms.idleReason = jsonString(json, "idleReason");
        Double supported = jsonNumber(json, "supportedMediaCommands");
        if (supported != null) {
            ms.supportedMediaCommands = supported.intValue();
        }
        // Título fica em media.metadata.title; procura depois de metadata
        // para não pegar um "title" qualquer de outro bloco.
        int metaAt = json.indexOf("\"metadata\"");
        ms.title = metaAt >= 0
                ? jsonString(json.substring(metaAt), "title")
                : jsonString(json, "title");
        if (metaAt >= 0) {
            ms.subtitle = jsonString(json.substring(metaAt), "subtitle");
        }
        Double rate = jsonNumber(json, "playbackRate");
        if (rate != null && rate >= 0) ms.playbackRate = rate;
        parseAdBreak(json, ms);
        return ms;
    }

    /**
     * Propaganda pelo campo explícito (v2.6): breakStatus só vem
     * enquanto o anúncio toca (documentação do Cast); objeto
     * vazio/ausente = sem propaganda anunciada. isPlayingAd
     * explícito também vale. Título NUNCA é usado p/ adivinhar.
     */
    static void parseAdBreak(String json, MediaStatus ms) {
        Boolean playingAd = jsonBool(json, "isPlayingAd");
        int at = json.indexOf("\"breakStatus\"");
        String block = null;
        if (at >= 0) {
            int open = json.indexOf('{', at);
            int close = open >= 0 ? json.indexOf('}', open) : -1;
            if (open >= 0 && close > open) {
                block = json.substring(open, close + 1);
            }
        }
        if (block != null && block.length() > 2) {
            ms.breakClipId = jsonString(block, "breakClipId");
            Double bt = jsonNumber(block, "currentBreakTime");
            if (bt != null) ms.currentBreakTime = bt;
            Double ct = jsonNumber(block, "currentBreakClipTime");
            if (ct != null) ms.currentBreakClipTime = ct;
            Double ws = jsonNumber(block, "whenSkippable");
            if (ws != null && ws >= 0) ms.whenSkippable = ws;
            // breakStatus com conteúdo = anúncio tocando, mesmo
            // sem breakClipId (alguns receptores mandam só tempos).
            ms.adPlaying = ms.breakClipId != null
                    || ms.currentBreakClipTime >= 0
                    || ms.currentBreakTime >= 0;
        }
        if (playingAd != null) {
            ms.adPlaying = playingAd || ms.adPlaying;
            if (!playingAd && block == null) ms.adPlaying = false;
        }
    }

    /** screenId da resposta mdxSessionStatus do YouTube, ou null. */
    public static String parseMdxScreenId(String json) {
        if (json == null) return null;
        String id = jsonString(json, "screenId");
        if (id == null) id = jsonString(json, "screen_id");
        return id != null && !id.isEmpty() ? id : null;
    }

    // ------------------------------------------------- descoberta (mDNS)

    /**
     * Nome amigável a partir dos TXT do _googlecast._tcp: fn = nome,
     * md = modelo. NsdManager entrega Map<String, byte[]>.
     */
    public static String friendlyNameFromTxt(Map<String, byte[]> attrs,
                                             String fallback) {
        if (attrs != null) {
            String fn = txtValue(attrs, "fn");
            if (fn != null && !fn.trim().isEmpty()) return fn.trim();
            String md = txtValue(attrs, "md");
            if (md != null && !md.trim().isEmpty()) return md.trim();
        }
        return fallback;
    }

    public static String modelFromTxt(Map<String, byte[]> attrs) {
        return attrs == null ? null : txtValue(attrs, "md");
    }

    private static String txtValue(Map<String, byte[]> attrs, String key) {
        byte[] v = attrs.get(key);
        if (v == null || v.length == 0) return null;
        return new String(v, StandardCharsets.UTF_8);
    }
}
