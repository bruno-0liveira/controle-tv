package com.bruno.controletv.devices.samsung;

import com.bruno.controletv.data.Diag;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.domain.Format;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Sondagem DLNA/UPnP da TV Samsung (v3.9.0): tenta ler
 * posição/duração reais do renderizador AVTransport, se a
 * TV o expuser na rede local (descrição em
 * {@code http://<tv>:9197/dmr}, documentada na comunidade
 * para Samsung Tizen). Aplicativo de streaming (Netflix,
 * Prime, HBO, YouTube) normalmente NÃO passa por esse
 * renderizador — aí a resposta vem vazia/NO_MEDIA e a
 * barra fica indeterminada, sem inventar posição.
 *
 * Sondagem segura: timeouts curtos, thread de fundo (quem
 * chama decide), sem inundar a rede (a descrição é lida uma
 * vez e a URL de controle fica em cache em quem chama).
 * Nunca lança; falha = sem posição.
 */
public final class DlnaClient {
    private DlnaClient() {}

    private static final int CONNECT_TIMEOUT_MS = 900;
    private static final int READ_TIMEOUT_MS = 1200;
    private static final int MAX_BODY = 65536;

    /** Resultado de uma leitura de posição DLNA. */
    public static final class Reading {
        public final TvNowPlaying.PlayState state;
        public final double positionSec;
        public final double durationSec;

        Reading(TvNowPlaying.PlayState state, double positionSec,
                double durationSec) {
            this.state = state;
            this.positionSec = positionSec;
            this.durationSec = durationSec;
        }

        public boolean hasRealPosition() {
            return TvNowPlaying.hasRealPosition(
                    TvNowPlaying.PositionSource.DLNA,
                    positionSec, durationSec, state);
        }
    }

    /**
     * Descobre a URL de controle AVTransport da TV, ou null
     * se ela não expuser o renderizador DLNA.
     */
    public static String discoverControlUrl(String ip) {
        if (ip == null) return null;
        String descriptionUrl = TvNowPlaying.dlnaDescriptionUrl(ip);
        String xml = http("GET", descriptionUrl, null, null);
        String control = TvNowPlaying.parseAvTransportControlUrl(
                xml, descriptionUrl);
        Diag.log("dlna", "renderizador DLNA em "
                + Format.maskIp(ip) + ": "
                + (control != null ? "AVTransport exposto"
                        : "não exposto/sem resposta"));
        return control;
    }

    /** GetTransportInfo + GetPositionInfo numa leitura só. */
    public static Reading readPosition(String controlUrl) {
        if (controlUrl == null) return null;
        String transport = soap(controlUrl, "GetTransportInfo", "");
        String position = soap(controlUrl, "GetPositionInfo", "");
        if (transport == null && position == null) return null;
        TvNowPlaying.Position pos =
                TvNowPlaying.parsePositionInfo(position);
        return new Reading(
                TvNowPlaying.parseTransportState(transport),
                pos.positionSec, pos.durationSec);
    }

    /** Seek REL_TIME para a fração da barra arrastada. */
    public static boolean seek(String controlUrl, double fraction,
                               double durationSec) {
        if (controlUrl == null || durationSec <= 0) return false;
        String response = soap(controlUrl, "Seek",
                TvNowPlaying.seekArgs(fraction, durationSec));
        boolean ok = response != null
                && !response.contains("UPnPError");
        Diag.log("dlna", "seek DLNA para "
                + Math.round(fraction * 100) + "%: "
                + (ok ? "aceito" : "sem confirmação"));
        return ok;
    }

    private static String soap(String controlUrl, String action,
                               String extraArgs) {
        return http("POST", controlUrl,
                TvNowPlaying.soapBody(action, extraArgs),
                TvNowPlaying.soapActionHeader(action));
    }

    private static String http(String method, String url,
                               String body, String soapAction) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(method);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("User-Agent",
                    AppInfo.NAME + "/3.9");
            if (soapAction != null) {
                conn.setRequestProperty("SOAPAction", soapAction);
                conn.setRequestProperty("Content-Type",
                        "text/xml; charset=\"utf-8\"");
            }
            if (body != null) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300
                    ? conn.getInputStream() : conn.getErrorStream();
            if (in == null) return null;
            try (InputStream stream = in) {
                byte[] buf = new byte[MAX_BODY];
                int n = 0, r;
                while (n < buf.length
                        && (r = stream.read(buf, n,
                                buf.length - n)) > 0) {
                    n += r;
                }
                return new String(buf, 0, n,
                        StandardCharsets.UTF_8);
            }
        } catch (Throwable e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
