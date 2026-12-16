package com.bruno.controletv.devices.samsung;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Tocando na TV" Samsung (v3.9.0): o que dá para saber — e o
 * que NÃO dá — sobre a reprodução dentro dos aplicativos da
 * televisão (Netflix, Prime Video, HBO Max, YouTube, player da
 * própria Samsung).
 *
 * Fatos da API local Tizen (código existente + documentação da
 * comunidade samsungtvws/samsungctl):
 * - {@code GET http://<tv>:8001/api/v2/applications/<appId>}
 *   informa {@code visible}/{@code running} do aplicativo.
 *   É só isso: nenhum endpoint local informa título, posição
 *   ou duração do filme dentro de Netflix/Prime/HBO/YouTube.
 * - As teclas do controle (KEY_PLAY, KEY_PAUSE, KEY_FF,
 *   KEY_REWIND, KEY_STOP) funcionam nesses aplicativos.
 * - Posição/duração reais só aparecem se a TV expuser o
 *   renderizador DLNA/UPnP (AVTransport GetPositionInfo) E
 *   estiver renderizando mídia DLNA; aplicativo de streaming
 *   normalmente não passa por ele. Quando responde com
 *   duração válida, a barra é real e arrastável (Seek
 *   REL_TIME); quando não, a barra é indeterminada e o app
 *   diz isso com honestidade — posição nunca é inventada.
 *
 * Lógica pura, testável na JVM: detecção do aplicativo a
 * partir das sondagens, decisão barra real/indeterminada,
 * mapeamento de comandos, parsing/building do DLNA.
 */
public final class TvNowPlaying {
    private TvNowPlaying() {}

    // Teclas Samsung de reprodução (as mesmas do projeto).
    public static final String KEY_PLAY = "KEY_PLAY";
    public static final String KEY_PAUSE = "KEY_PAUSE";
    public static final String KEY_FF = "KEY_FF";
    public static final String KEY_REWIND = "KEY_REWIND";
    public static final String KEY_STOP = "KEY_STOP";

    /** De onde veio a posição mostrada na barra. */
    public enum PositionSource { NONE, DLNA }

    /** Como a barra deve ser desenhada. */
    public enum BarMode {
        /** Nenhum aplicativo detectado: sem barra. */
        NONE,
        /** Aplicativo aberto, mas a TV não informa a posição. */
        INDETERMINATE,
        /** Posição e duração reais (DLNA): barra arrastável. */
        REAL
    }

    public enum PlayState { UNKNOWN, PLAYING, PAUSED, STOPPED }

    /** Um aplicativo conhecido e seus appIds candidatos. */
    public static final class KnownApp {
        public final String name;
        public final String[] appIds;

        KnownApp(String name, String... appIds) {
            this.name = name;
            this.appIds = appIds;
        }
    }

    /**
     * Aplicativos sondados no cartão "Tocando na TV", em ordem
     * de prioridade. IDs confirmados na BU8000 primeiro; o
     * candidato antigo só é sondado se o primeiro não estiver
     * visível/rodando. Lista curta de propósito: sondagem leve
     * (não é o catálogo inteiro de instalação).
     */
    public static List<KnownApp> knownApps() {
        List<KnownApp> apps = new ArrayList<>();
        apps.add(new KnownApp("Netflix",
                TvApps.NETFLIX_ID, "11101200001"));
        apps.add(new KnownApp("Prime Video",
                TvApps.PRIME_VIDEO_ID, "3201512006785"));
        apps.add(new KnownApp("HBO Max",
                TvApps.HBO_MAX_ID, "3201601007230"));
        apps.add(new KnownApp("YouTube", TvApps.YOUTUBE_ID));
        apps.add(new KnownApp("Disney+", "3201901017640"));
        apps.add(new KnownApp("Globoplay", "3201908019022"));
        apps.add(new KnownApp("Plex", "3201512006963"));
        return apps;
    }

    /** Resultado de uma sondagem REST de um appId. */
    public static final class Probe {
        public final String appName;
        public final String appId;
        /** HTTP da resposta; -1 = TV não respondeu. */
        public final int httpCode;
        public final Boolean visible;
        public final Boolean running;

        public Probe(String appName, String appId, int httpCode,
                     Boolean visible, Boolean running) {
            this.appName = appName;
            this.appId = appId;
            this.httpCode = httpCode;
            this.visible = visible;
            this.running = running;
        }

        boolean answered() { return httpCode > 0; }
        boolean isVisible() { return Boolean.TRUE.equals(visible); }
        boolean isRunning() { return Boolean.TRUE.equals(running); }
    }

    /** O que está aberto na TV, segundo as sondagens. */
    public static final class Detection {
        /** Nome do aplicativo, ou null se nenhum detectado. */
        public final String appName;
        public final String appId;
        /** true = visível na tela; false = só rodando. */
        public final boolean visible;
        /** true = a TV respondeu a pelo menos uma sondagem. */
        public final boolean tvAnswered;

        Detection(String appName, String appId, boolean visible,
                  boolean tvAnswered) {
            this.appName = appName;
            this.appId = appId;
            this.visible = visible;
            this.tvAnswered = tvAnswered;
        }

        public boolean hasApp() { return appName != null; }
    }

    /**
     * Decide o aplicativo em execução: visível ganha de só
     * rodando; entre iguais, a ordem de prioridade da lista.
     * Sem nenhum visível/rodando: nenhum detectado (pode ser
     * TV aberta, outro aplicativo ou player da Samsung — a
     * API não diz qual).
     */
    public static Detection detect(List<Probe> probes) {
        boolean answered = false;
        Probe firstRunning = null;
        if (probes != null) {
            for (Probe p : probes) {
                if (p == null) continue;
                if (p.answered()) answered = true;
                if (p.isVisible()) {
                    return new Detection(p.appName, p.appId,
                            true, true);
                }
                if (p.isRunning() && firstRunning == null) {
                    firstRunning = p;
                }
            }
        }
        if (firstRunning != null) {
            return new Detection(firstRunning.appName,
                    firstRunning.appId, false, true);
        }
        return new Detection(null, null, false, answered);
    }

    /**
     * Barra real só com posição E duração reais e coerentes
     * vindas de uma fonte de posição (DLNA). Qualquer outra
     * combinação com aplicativo aberto é indeterminada.
     */
    public static BarMode barMode(Detection detection,
                                  PositionSource source,
                                  double positionSec,
                                  double durationSec,
                                  PlayState state) {
        if (detection == null || !detection.hasApp()) {
            // Sem aplicativo conhecido, posição DLNA válida
            // ainda vale (player/DLNA da própria Samsung).
            if (hasRealPosition(source, positionSec,
                    durationSec, state)) {
                return BarMode.REAL;
            }
            return BarMode.NONE;
        }
        return hasRealPosition(source, positionSec,
                durationSec, state)
                ? BarMode.REAL : BarMode.INDETERMINATE;
    }

    public static boolean hasRealPosition(PositionSource source,
                                          double positionSec,
                                          double durationSec,
                                          PlayState state) {
        return source == PositionSource.DLNA
                && durationSec > 0
                && positionSec >= 0
                && positionSec <= durationSec * 1.05 + 2
                && (state == PlayState.PLAYING
                        || state == PlayState.PAUSED);
    }

    /** Fração 0..1 da barra real (clampada). */
    public static double fraction(double positionSec,
                                  double durationSec) {
        if (durationSec <= 0 || positionSec <= 0) return 0;
        return Math.min(1.0, positionSec / durationSec);
    }

    /**
     * Tecla do botão Pausar/Continuar conforme o estado
     * conhecido: pausado conhecido → Play; tocando ou
     * desconhecido → Pause (o estado conhecido vem do DLNA
     * ou do último comando enviado por este app).
     */
    public static String toggleKey(PlayState state) {
        return state == PlayState.PAUSED ? KEY_PLAY : KEY_PAUSE;
    }

    public static String toggleLabel(PlayState state) {
        return state == PlayState.PAUSED
                ? "▶ Continuar" : "⏸ Pausar";
    }

    /** Estado depois de um comando enviado por este app. */
    public static PlayState stateAfterKey(String key,
                                          PlayState before) {
        if (KEY_PAUSE.equals(key)) return PlayState.PAUSED;
        if (KEY_PLAY.equals(key)) return PlayState.PLAYING;
        if (KEY_STOP.equals(key)) return PlayState.STOPPED;
        return before == null ? PlayState.UNKNOWN : before;
    }

    /** Texto do cartão quando a TV não informa a posição. */
    public static String indeterminateNote(String appName) {
        return "A TV não informa a posição neste aplicativo"
                + (appName == null ? "" : " (" + appName + ")")
                + " — por isso a barra não mostra o ponto do"
                + " filme. Pausar, avançar e voltar funcionam"
                + " pelos botões, como no controle físico.";
    }

    /** Linha de diagnóstico: sem IP, MAC ou token. */
    public static String diagLine(Detection detection,
                                  PositionSource source,
                                  String lastCommand) {
        String app = detection == null || !detection.hasApp()
                ? (detection != null && detection.tvAnswered
                        ? "nenhum conhecido" : "TV não respondeu")
                : detection.appName
                        + (detection.visible
                                ? " (visível)" : " (rodando)");
        return "tocando na TV: aplicativo=" + app
                + " fontePosição="
                + (source == null ? "nenhuma"
                        : source.name().toLowerCase(Locale.ROOT))
                + " últimoComando="
                + (lastCommand == null ? "nenhum" : lastCommand);
    }

    // ------------------------------------------------- DLNA/UPnP

    /**
     * Descrição do renderizador DLNA nas Samsung que o
     * expõem (documentado na comunidade: porta 9197, /dmr).
     * Sondagem segura: timeout curto, falha = sem posição.
     */
    public static String dlnaDescriptionUrl(String ip) {
        return "http://" + ip + ":9197/dmr";
    }

    private static final Pattern SERVICE_BLOCK =
            Pattern.compile("(?is)<service>(.*?)</service>");
    private static final Pattern CONTROL_URL =
            Pattern.compile("(?is)<controlURL>\\s*([^<]+?)\\s*"
                    + "</controlURL>");

    /**
     * URL de controle do AVTransport a partir da descrição
     * UPnP (relativa vira absoluta na base da descrição).
     * Null se a TV não expuser AVTransport.
     */
    public static String parseAvTransportControlUrl(
            String descriptionXml, String descriptionUrl) {
        if (descriptionXml == null) return null;
        Matcher services = SERVICE_BLOCK.matcher(descriptionXml);
        while (services.find()) {
            String block = services.group(1);
            if (!block.contains("AVTransport")) continue;
            Matcher control = CONTROL_URL.matcher(block);
            if (!control.find()) continue;
            String url = control.group(1).trim();
            if (url.startsWith("http://")
                    || url.startsWith("https://")) {
                return url;
            }
            // Base: esquema + host:porta da descrição.
            String base = descriptionUrl;
            int pathStart = base.indexOf('/', base.indexOf("://") + 3);
            if (pathStart > 0) base = base.substring(0, pathStart);
            return base + (url.startsWith("/") ? url : "/" + url);
        }
        return null;
    }

    /** Corpo SOAP de uma ação AVTransport (InstanceID 0). */
    public static String soapBody(String action, String extraArgs) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org"
                + "/soap/envelope/\" s:encodingStyle=\"http://"
                + "schemas.xmlsoap.org/soap/encoding/\">"
                + "<s:Body><u:" + action
                + " xmlns:u=\"urn:schemas-upnp-org:service:"
                + "AVTransport:1\"><InstanceID>0</InstanceID>"
                + (extraArgs == null ? "" : extraArgs)
                + "</u:" + action + "></s:Body></s:Envelope>";
    }

    public static String soapActionHeader(String action) {
        return "\"urn:schemas-upnp-org:service:AVTransport:1#"
                + action + "\"";
    }

    /** Argumentos do Seek REL_TIME para a fração pedida. */
    public static String seekArgs(double fraction,
                                  double durationSec) {
        double target = Math.max(0,
                Math.min(1.0, fraction)) * Math.max(0, durationSec);
        return "<Unit>REL_TIME</Unit><Target>"
                + formatHms(target) + "</Target>";
    }

    /** Posição/duração do GetPositionInfo (segundos; -1 = ?). */
    public static final class Position {
        public final double positionSec;
        public final double durationSec;

        Position(double positionSec, double durationSec) {
            this.positionSec = positionSec;
            this.durationSec = durationSec;
        }
    }

    public static Position parsePositionInfo(String xml) {
        if (xml == null) return new Position(-1, -1);
        return new Position(
                parseHms(tagValue(xml, "RelTime")),
                parseHms(tagValue(xml, "TrackDuration")));
    }

    /** CurrentTransportState do GetTransportInfo. */
    public static PlayState parseTransportState(String xml) {
        String state = xml == null ? null
                : tagValue(xml, "CurrentTransportState");
        if (state == null) return PlayState.UNKNOWN;
        switch (state.trim().toUpperCase(Locale.ROOT)) {
            case "PLAYING":
                return PlayState.PLAYING;
            case "PAUSED_PLAYBACK":
            case "PAUSED_RECORDING":
                return PlayState.PAUSED;
            case "STOPPED":
            case "NO_MEDIA_PRESENT":
                return PlayState.STOPPED;
            default:
                return PlayState.UNKNOWN;
        }
    }

    static String tagValue(String xml, String tag) {
        Matcher m = Pattern.compile("(?is)<" + tag
                + ">([^<]*)</" + tag + ">").matcher(xml);
        return m.find() ? m.group(1).trim() : null;
    }

    /**
     * "H:MM:SS" (formato UPnP) → segundos. "NOT_IMPLEMENTED",
     * vazio ou lixo → -1 (posição desconhecida, nunca chute).
     */
    public static double parseHms(String value) {
        if (value == null) return -1;
        String v = value.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("NOT_IMPLEMENTED")) {
            return -1;
        }
        String[] parts = v.split(":");
        try {
            if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600.0
                        + Integer.parseInt(parts[1]) * 60.0
                        + Double.parseDouble(parts[2]);
            }
            if (parts.length == 2) {
                return Integer.parseInt(parts[0]) * 60.0
                        + Double.parseDouble(parts[1]);
            }
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Segundos → "H:MM:SS" (alvo do Seek REL_TIME). */
    public static String formatHms(double seconds) {
        long total = Math.max(0, Math.round(seconds));
        return String.format(Locale.ROOT, "%d:%02d:%02d",
                total / 3600, (total % 3600) / 60, total % 60);
    }

    /** Segundos → "MM:SS" ou "H:MM:SS" para a tela. */
    public static String formatClock(double seconds) {
        if (seconds < 0) return "--:--";
        long total = Math.round(seconds);
        if (total >= 3600) return formatHms(seconds);
        return String.format(Locale.ROOT, "%d:%02d",
                total / 60, total % 60);
    }
}
