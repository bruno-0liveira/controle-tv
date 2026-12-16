package com.bruno.controletv.catalog;

import com.bruno.controletv.data.Diag;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.devices.samsung.TvApps;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Assistir X no YouTube" (v1.5): resolve a busca falada para um
 * vídeo e manda a TV tocar esse vídeo.
 *
 * Busca sem chave de API: endpoint interno Innertube
 * (POST youtube.com/youtubei/v1/search, contexto WEB) — não
 * documentado, pode mudar/quebrar; reserva: HTML de
 * youtube.com/results, lido pelo mesmo parser defensivo de
 * videoRenderer. Sem YouTube Data API (exigiria chave).
 *
 * Tocar na TV Samsung, em ordem (v1.6):
 * 1. Lounge API (o caminho do "transmitir" do app do celular),
 *    seguindo as implementações abertas que funcionam (ytcast,
 *    pyytlounge): loungeToken via POST screen_ids, sessão via
 *    POST bc/bind com TODOS os parâmetros na query (RID=1, app,
 *    device, id=remote, loungeIdToken, name) e setPlaylist em
 *    RID=2 TAMBÉM com loungeIdToken na query. A v1.5 montava o
 *    bind diferente (parâmetros no corpo, RID 0/1, sem
 *    loungeIdToken no comando) e o setPlaylist dava HTTP 401
 *    sempre no teste real — essa era a causa.
 * 2. Deep link Samsung via WebSocket (ed.apps.launch DEEP_LINK +
 *    metaTag) — experimental, sem confirmação de formato p/ YouTube.
 * 3. REST launch com metaTag no corpo — experimental.
 * 4. DIAL direto: POST http://<tv>:8080/ws/apps/YouTube v=<id> —
 *    deu 403 sempre na BU8000; fica por último.
 * 5. Automação da busca dentro do YouTube (teclas + texto) e,
 *    reserva honesta, abrir o YouTube e enviar o texto da busca.
 * Tudo experimental e registrado no Diagnóstico (método + HTTP).
 */
public final class YouTubePlay {
    private YouTubePlay() {}

    public static final class VideoResult {
        public final String videoId;
        public final String title;
        /** Canal, duração ("12:34") e miniatura — v1.9, podem vir vazios. */
        public final String channel;
        public final String duration;
        public final String thumbnailUrl;

        public VideoResult(String videoId, String title) {
            this(videoId, title, "", "", "");
        }

        public VideoResult(String videoId, String title, String channel,
                           String duration, String thumbnailUrl) {
            this.videoId = videoId;
            this.title = title == null || title.isEmpty() ? videoId : title;
            this.channel = channel == null ? "" : channel;
            this.duration = duration == null ? "" : duration;
            this.thumbnailUrl = thumbnailUrl == null || thumbnailUrl.isEmpty()
                    ? defaultThumbnail(videoId) : thumbnailUrl;
        }

        /** Duração em segundos do lengthText da busca, ou -1. */
        public double durationSeconds() {
            return parseDurationText(duration);
        }

        /** "Canal · 12:34" (só o que existir). */
        public String subtitle() {
            if (!channel.isEmpty() && !duration.isEmpty()) {
                return channel + " · " + duration;
            }
            return channel.isEmpty() ? duration : channel;
        }
    }

    /** Miniatura padrão do YouTube para o vídeo (mqdefault 320x180). */
    public static String defaultThumbnail(String videoId) {
        return videoId == null ? ""
                : "https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg";
    }

    /** Link do vídeo (abrir no app do celular / compartilhar). */
    public static String watchUrl(String videoId) {
        return "https://www.youtube.com/watch?v=" + videoId;
    }

    public static String shareText(VideoResult video) {
        return video.title + "\n" + watchUrl(video.videoId);
    }

    // ------------------------------------------------------------ busca

    static String jsonEscape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", " ").replace("\r", " ");
    }

    /** Corpo Innertube WEB (pt-BR). */
    static String innertubeBody(String query) {
        return "{\"context\":{\"client\":{\"clientName\":\"WEB\","
                + "\"clientVersion\":\"2.20250101.00.00\",\"hl\":\"pt\","
                + "\"gl\":\"BR\"}},\"query\":\"" + jsonEscape(query) + "\"}";
    }

    private static final Pattern VIDEO_ID =
            Pattern.compile("\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\"");
    private static final Pattern TITLE_RUN = Pattern.compile(
            "\"title\"\\s*:\\s*\\{\\s*\"runs\"\\s*:\\s*\\[\\s*\\{\\s*\"text\""
                    + "\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern TITLE_SIMPLE = Pattern.compile(
            "\"title\"\\s*:\\s*\\{\\s*\"simpleText\"\\s*:\\s*\""
                    + "((?:[^\"\\\\]|\\\\.)*)\"");

    public static String unescapeJson(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char e = s.charAt(++i);
                switch (e) {
                    case 'n': out.append('\n'); break;
                    case 't': out.append('\t'); break;
                    case 'r': break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            try {
                                out.append((char) Integer.parseInt(
                                        s.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (NumberFormatException ex) {
                                out.append('u');
                            }
                        }
                        break;
                    default: out.append(e);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static final Pattern THUMB_URL = Pattern.compile(
            "\"url\"\\s*:\\s*\"(https://i\\.ytimg\\.com/[^\"]+)\"");

    /** Primeiro "text" depois da chave (canal: longBylineText/ownerText). */
    private static String textAfterKey(String window, String key) {
        int at = window.indexOf("\"" + key + "\"");
        if (at < 0) return "";
        String tail = window.substring(at,
                Math.min(window.length(), at + 400));
        Matcher m = Pattern.compile(
                "\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .matcher(tail);
        return m.find() ? unescapeJson(m.group(1)).trim() : "";
    }

    /** Duração: lengthText/simpleText ("12:34", "1:02:03"). */
    private static String durationOf(String window) {
        int at = window.indexOf("\"lengthText\"");
        if (at < 0) return "";
        String tail = window.substring(at,
                Math.min(window.length(), at + 500));
        Matcher m = Pattern.compile(
                "\"simpleText\"\\s*:\\s*\"([0-9]+(?::[0-9]{2})+)\"")
                .matcher(tail);
        return m.find() ? m.group(1) : "";
    }

    /** "12:34"/"1:02:03" (lengthText da busca) -> segundos, ou -1. */
    public static double parseDurationText(String text) {
        if (text == null) return -1;
        String t = text.trim();
        if (!t.matches("\\d+(:\\d{2}){1,2}")) return -1;
        double total = 0;
        for (String part : t.split(":")) {
            total = total * 60 + Integer.parseInt(part);
        }
        return total > 0 ? total : -1;
    }

    /** lengthSeconds do Innertube player ("123" ou 123), ou -1. */
    public static double parseLengthSeconds(String body) {
        if (body == null) return -1;
        Matcher m = Pattern.compile(
                "\"lengthSeconds\"\\s*:\\s*\"?(\\d+)\"?").matcher(body);
        if (!m.find()) return -1;
        try {
            double v = Double.parseDouble(m.group(1));
            return v > 0 ? v : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Corpo Innertube player p/ descobrir a duração de um vídeo. */
    static String innertubePlayerBody(String videoId) {
        return "{\"context\":{\"client\":{\"clientName\":\"WEB\","
                + "\"clientVersion\":\"2.20250101.00.00\",\"hl\":\"pt\","
                + "\"gl\":\"BR\"}},\"videoId\":\""
                + jsonEscape(videoId == null ? "" : videoId) + "\"}";
    }

    /**
     * Duração de um vídeo pelo Innertube player (v2.4.1): o receiver
     * do YouTube no Chromecast não informa media.duration, então a
     * barra completa por aqui. Thread própria de quem chama; -1 se
     * não deu (ao vivo, vídeo removido, rede).
     */
    public static double fetchDurationSeconds(String videoId) {
        if (videoId == null || videoId.isEmpty()) return -1;
        String body = http("POST",
                "https://www.youtube.com/youtubei/v1/player"
                        + "?prettyPrint=false",
                innertubePlayerBody(videoId), "application/json", 8000);
        double seconds = parseLengthSeconds(body);
        Diag.log("youtube", "duração do vídeo " + videoId + ": "
                + (seconds > 0 ? Math.round(seconds) + "s (Innertube "
                        + "player)" : "não encontrada"));
        return seconds;
    }

    /**
     * Parser defensivo: varre os blocos "videoRenderer" do JSON/HTML e
     * extrai videoId + título (runs ou simpleText) e, quando o
     * Innertube manda (v1.9), canal, duração e miniatura — sem
     * duplicar. A janela de cada vídeo para no próximo
     * videoRenderer, para não pegar o canal do vizinho. Funciona
     * tanto na resposta Innertube quanto no ytInitialData da página
     * de resultados. Nunca lança.
     */
    public static List<VideoResult> parseSearchResults(String body, int max) {
        List<VideoResult> out = new ArrayList<>();
        if (body == null) return out;
        try {
            int idx = 0;
            while (out.size() < max) {
                int at = body.indexOf("\"videoRenderer\"", idx);
                if (at < 0) break;
                int next = body.indexOf("\"videoRenderer\"", at + 15);
                int end = Math.min(body.length(), at + 6000);
                if (next > at && next < end) end = next;
                String window = body.substring(at, end);
                Matcher idm = VIDEO_ID.matcher(window);
                if (idm.find()) {
                    String id = idm.group(1);
                    // Titulo mais proximo do videoId vence (a janela
                    // pode alcancar o proximo video da lista).
                    String title = null;
                    int titleAt = Integer.MAX_VALUE;
                    Matcher tm = TITLE_RUN.matcher(window);
                    if (tm.find()) {
                        title = unescapeJson(tm.group(1));
                        titleAt = tm.start();
                    }
                    Matcher sm = TITLE_SIMPLE.matcher(window);
                    if (sm.find() && sm.start() < titleAt) {
                        title = unescapeJson(sm.group(1));
                    }
                    boolean dup = false;
                    for (VideoResult r : out) {
                        if (r.videoId.equals(id)) { dup = true; break; }
                    }
                    if (!dup) {
                        String channel = textAfterKey(window,
                                "longBylineText");
                        if (channel.isEmpty()) {
                            channel = textAfterKey(window, "ownerText");
                        }
                        String thumb = "";
                        Matcher thm = THUMB_URL.matcher(window);
                        if (thm.find()) {
                            thumb = unescapeJson(thm.group(1));
                        }
                        out.add(new VideoResult(id, title, channel,
                                durationOf(window), thumb));
                    }
                }
                idx = at + 15;
            }
        } catch (Throwable e) {
            Diag.logError("youtube", "parser da busca falhou", e);
        }
        return out;
    }

    static final class HttpResult {
        final int code;
        final String body;
        HttpResult(int code, String body) { this.code = code; this.body = body; }
        boolean ok() { return code >= 200 && code < 400; }
    }

    private static HttpResult httpFull(String method, String url, String body,
                                       String contentType, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(method);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            // UA de navegador desktop + Origin: é o que as
            // implementações Lounge que funcionam enviam (ytcast).
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/96.0.4664.45 Safari/537.36");
            conn.setRequestProperty("Origin", "https://www.youtube.com");
            conn.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9");
            if (body != null) {
                conn.setDoOutput(true);
                if (contentType != null) {
                    conn.setRequestProperty("Content-Type", contentType);
                }
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 400
                    ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    char[] buf = new char[8192];
                    int n;
                    while ((n = r.read(buf)) > 0 && sb.length() < 2_000_000) {
                        sb.append(buf, 0, n);
                    }
                }
            }
            // Diag.sanitize corta a query string (tokens/sessões fora).
            Diag.log("youtube", method + " " + url + " -> HTTP " + code
                    + " (" + sb.length() + " chars)");
            return new HttpResult(code, sb.toString());
        } catch (Throwable e) {
            Diag.logError("youtube", method + " " + url + " falhou", e);
            return new HttpResult(-1, null);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String http(String method, String url, String body,
                               String contentType, int timeoutMs) {
        HttpResult r = httpFull(method, url, body, contentType, timeoutMs);
        return r.ok() ? r.body : null;
    }

    // ------------------------------------------------- ranking (v1.9)

    private static boolean containsAny(String normalized, String... words) {
        String padded = " " + normalized + " ";
        for (String w : words) {
            if (padded.contains(" " + w + " ")) return true;
        }
        return false;
    }

    /**
     * Pontuação simples para ordenar a lista (v1.9): no teste real,
     * "quero assistir Pokémon" tocou um vídeo de jogo ("ZEREI
     * POKÉMON FIRE RED...") e o Bruno teve que trocar de resultado.
     * Agora título de gameplay/live desce (a menos que a busca peça
     * jogo/live) e episódio/desenho/dublado sobe quando a busca é
     * de desenho. A ordem original do YouTube continua pesando
     * (desempate e penalidade leve por posição) — é heurística
     * para a lista ficar útil, não verdade absoluta: a lista
     * completa continua na tela para ele escolher.
     */
    static int rankScore(String query, VideoResult video, int position) {
        String q = TvApps.normalize(query == null ? "" : query)
                .replaceAll("[^a-z0-9 ]", " ").replaceAll(" +", " ").trim();
        String t = TvApps.normalize(video.title)
                .replaceAll("[^a-z0-9 ]", " ").replaceAll(" +", " ").trim();
        int score = -position * 2;
        boolean wantsGame = containsAny(q, "jogo", "game", "gameplay",
                "detonado", "zerar", "zerei", "speedrun");
        boolean wantsLive = containsAny(q, "ao vivo", "live", "stream");
        boolean wantsCartoon = containsAny(q, "desenho", "episodio",
                "episodios", "dublado", "animacao");
        boolean gamingTitle = containsAny(t, "gameplay", "detonado",
                "zerei", "zerando", "speedrun", "jogando", "game over",
                "fire red", "detonando");
        boolean liveTitle = containsAny(t, "ao vivo", "live", "stream",
                "estreia");
        if (gamingTitle && !wantsGame) score -= 60;
        if (gamingTitle && wantsGame) score += 30;
        if (liveTitle && !wantsLive) score -= 40;
        if (liveTitle && wantsLive) score += 30;
        if (containsAny(t, "episodio", "episodios")) score += 25;
        if (containsAny(t, "desenho", "animacao")) score += 20;
        if (containsAny(t, "dublado", "portugues")) score += 12;
        if (wantsCartoon && containsAny(t, "completo", "compilacao")) {
            score += 8;
        }
        // Termos da busca no título continuam mandando.
        for (String token : q.split(" ")) {
            if (token.length() >= 3 && t.contains(token)) score += 10;
        }
        return score;
    }

    /** Reordena pela pontuação, estável na ordem original. */
    public static List<VideoResult> rankResults(String query,
                                                List<VideoResult> in) {
        List<VideoResult> out = new ArrayList<>(in);
        java.util.Map<VideoResult, Integer> scores =
                new java.util.IdentityHashMap<>();
        for (int i = 0; i < in.size(); i++) {
            scores.put(in.get(i), rankScore(query, in.get(i), i));
        }
        out.sort((a, b) -> Integer.compare(scores.get(b), scores.get(a)));
        return out;
    }

    /** Busca vídeos (Innertube, reserva HTML). Thread própria de quem chama. */
    public static List<VideoResult> search(String query, int max) {
        String body = http("POST",
                "https://www.youtube.com/youtubei/v1/search?prettyPrint=false",
                innertubeBody(query), "application/json", 8000);
        List<VideoResult> results = parseSearchResults(body, max);
        if (!results.isEmpty()) {
            results = rankResults(query, results);
            Diag.log("youtube", "busca Innertube \"" + query + "\": "
                    + results.size() + " resultado(s), 1º: "
                    + results.get(0).title);
            return results;
        }
        try {
            String html = http("GET",
                    "https://www.youtube.com/results?search_query="
                            + URLEncoder.encode(query, "UTF-8") + "&hl=pt",
                    null, null, 8000);
            results = rankResults(query, parseSearchResults(html, max));
            Diag.log("youtube", "busca HTML \"" + query + "\": "
                    + results.size() + " resultado(s)");
        } catch (Throwable e) {
            Diag.logError("youtube", "busca reserva falhou", e);
        }
        return results;
    }

    // ------------------------------------------------- tocar na TV

    private static final Pattern SCREEN_ID =
            Pattern.compile("<screenId>([^<]+)</screenId>");
    private static final Pattern LOUNGE_TOKEN =
            Pattern.compile("\"loungeToken\"\\s*:\\s*\"([^\"]+)\"");

    /** screenId do app YouTube da TV via DIAL (app precisa estar aberto). */
    public static String parseScreenId(String xml) {
        if (xml == null) return null;
        Matcher m = SCREEN_ID.matcher(xml.replace("&lt;", "<")
                .replace("&gt;", ">"));
        return m.find() ? m.group(1).trim() : null;
    }

    static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); }
        catch (Throwable e) { return s; }
    }

    private static String form(String... kv) {
        StringBuilder sb = new StringBuilder();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (sb.length() > 0) sb.append('&');
                sb.append(URLEncoder.encode(kv[i], "UTF-8")).append('=')
                  .append(URLEncoder.encode(kv[i + 1], "UTF-8"));
            }
        } catch (Throwable ignored) {}
        return sb.toString();
    }

    // ---- Lounge (fluxo das implementações abertas: ytcast/pyytlounge)

    /** Query do bind de sessão (RID=1): tudo na query, corpo vazio. */
    public static String loungeSessionQuery(String loungeToken, String name) {
        return "CVER=1&RID=1&VER=8&app=youtube-desktop"
                + "&device=REMOTE_CONTROL&id=remote"
                + "&loungeIdToken=" + enc(loungeToken)
                + "&name=" + enc(name);
    }

    /** Query do comando (RID=2): loungeIdToken TAMBÉM aqui (faltava na v1.5). */
    public static String loungeCommandQuery(String sid, String gsessionid,
                                     String loungeToken) {
        return "CVER=1&RID=2&SID=" + enc(sid) + "&VER=8"
                + "&gsessionid=" + enc(gsessionid)
                + "&loungeIdToken=" + enc(loungeToken);
    }

    /** Corpo do setPlaylist (ytcast): currentIndex 0 + req0_videoIds. */
    public static String loungeSetPlaylistBody(String videoId) {
        return loungeSetPlaylistBody(videoId, 0);
    }

    /**
     * setPlaylist retomando de um ponto (v3.3 Continuar
     * assistindo): req0_currentTime em segundos inteiros.
     */
    public static String loungeSetPlaylistBody(String videoId,
                                               double startSeconds) {
        long start = startSeconds > 0
                ? Math.round(startSeconds) : 0;
        return form("count", "1",
                "req0__sc", "setPlaylist",
                "req0_videoId", videoId,
                "req0_currentTime", String.valueOf(start),
                "req0_currentIndex", "0",
                "req0_videoIds", videoId);
    }

    /** Extrai SID/gsessionid da resposta do bind ([["c",..],["S",..]]). */
    public static String[] parseSessionIds(String bindResp) {
        if (bindResp == null) return null;
        Matcher sidM = Pattern.compile("\\[\"c\",\"([^\"]+)\"")
                .matcher(bindResp);
        Matcher gsM = Pattern.compile("\\[\"S\",\"([^\"]+)\"")
                .matcher(bindResp);
        if (!sidM.find() || !gsM.find()) return null;
        return new String[]{sidM.group(1), gsM.group(1)};
    }

    /** Lounge API: token + sessão + setPlaylist. true se aceitou. */
    static boolean playViaLounge(String tvIp, String videoId) {
        return playViaLounge(tvIp, videoId, 0);
    }

    static boolean playViaLounge(String tvIp, String videoId,
                                 double startSeconds) {
        String screenId = null;
        for (String path : new String[]{"/ws/app/YouTube", "/ws/apps/YouTube"}) {
            String xml = http("GET", "http://" + tvIp + ":8080" + path,
                    null, null, 4000);
            screenId = parseScreenId(xml);
            if (screenId != null) break;
        }
        if (screenId == null) {
            Diag.log("youtube", "Lounge: sem screenId (YouTube fechado na TV?)");
            return false;
        }
        return playViaLoungeScreenId(screenId, videoId,
                startSeconds);
    }

    /**
     * Lounge a partir de um screenId já conhecido — usado também pelo
     * Chromecast (v1.7), onde o screenId vem do canal MDX do app
     * YouTube no aparelho, não do DIAL da TV.
     */
    public static boolean playViaLoungeScreenId(String screenId,
                                                String videoId) {
        return playViaLoungeScreenId(screenId, videoId, 0);
    }

    /** Lounge retomando de um ponto (v3.3). */
    public static boolean playViaLoungeScreenId(String screenId,
                                                String videoId,
                                                double startSeconds) {
        if (screenId == null || screenId.isEmpty()) return false;
        // Token: POST com screen_ids no corpo (ytcast RefreshToken).
        String tokenBody = http("POST",
                "https://www.youtube.com/api/lounge/pairing/"
                        + "get_lounge_token_batch",
                form("screen_ids", screenId),
                "application/x-www-form-urlencoded", 8000);
        Matcher tm = tokenBody == null ? null : LOUNGE_TOKEN.matcher(tokenBody);
        if (tm == null || !tm.find()) {
            Diag.log("youtube", "Lounge: sem loungeToken");
            return false;
        }
        String token = tm.group(1);
        String bindResp = http("POST",
                "https://www.youtube.com/api/lounge/bc/bind?"
                        + loungeSessionQuery(token, AppInfo.NAME),
                "", "application/x-www-form-urlencoded", 8000);
        String[] session = parseSessionIds(bindResp);
        if (session == null) {
            Diag.log("youtube", "Lounge: bind de sessão sem SID/gsessionid");
            return false;
        }
        HttpResult resp = httpFull("POST",
                "https://www.youtube.com/api/lounge/bc/bind?"
                        + loungeCommandQuery(session[0], session[1], token),
                loungeSetPlaylistBody(videoId, startSeconds),
                "application/x-www-form-urlencoded", 8000);
        Diag.log("youtube", "Lounge setPlaylist " + videoId
                + " -> HTTP " + resp.code + " aceito=" + resp.ok());
        return resp.ok();
    }

    /** REST launch com metaTag no corpo (experimental, v1.6). */
    static boolean playViaRestMetaTag(String tvIp, String videoId) {
        String[][] variants = {
                {"v=" + videoId},
                {"https://www.youtube.com/watch?v=" + videoId},
        };
        for (String[] v : variants) {
            String body = "{\"metaTag\":\"" + jsonEscape(v[0]) + "\"}";
            HttpResult r = httpFull("POST",
                    "http://" + tvIp + ":8001/api/v2/applications/"
                            + TvApps.YOUTUBE_ID,
                    body, "application/json", 5000);
            Diag.log("youtube", "REST metaTag (" + v[0] + ") -> HTTP "
                    + r.code);
            if (r.ok()) return true;
        }
        return false;
    }

    /** DIAL direto: POST v=<videoId> no endpoint do YouTube da TV. */
    static boolean playViaDial(String tvIp, String videoId) {
        for (String path : new String[]{"/ws/apps/YouTube", "/ws/app/YouTube"}) {
            HttpResult r = httpFull("POST", "http://" + tvIp + ":8080" + path,
                    "v=" + videoId, "text/plain", 4000);
            Diag.log("youtube", "DIAL POST " + path + " v=" + videoId
                    + " -> HTTP " + r.code + " aceito=" + r.ok());
            if (r.ok()) return true;
        }
        return false;
    }

    // Métodos de tocar, em ordem de probabilidade (v1.6).
    public static final int METHOD_AUTO = 0;
    public static final int METHOD_LOUNGE = 1;
    public static final int METHOD_DEEP_LINK = 2;
    public static final int METHOD_REST_META = 3;
    public static final int METHOD_DIAL = 4;
    public static final int METHOD_UI_SEARCH = 5;

    /** Ordem automática de tentativa (sem o método 5, que é da tela). */
    public static int[] methodOrder(int requested) {
        if (requested == METHOD_AUTO) {
            return new int[]{METHOD_LOUNGE, METHOD_DEEP_LINK,
                    METHOD_REST_META, METHOD_DIAL};
        }
        return new int[]{requested};
    }

    public static String methodName(int method) {
        switch (method) {
            case METHOD_LOUNGE: return "Lounge";
            case METHOD_DEEP_LINK: return "deep link Samsung";
            case METHOD_REST_META: return "REST metaTag";
            case METHOD_DIAL: return "DIAL";
            case METHOD_UI_SEARCH: return "busca dentro do YouTube";
            default: return "automático";
        }
    }

    /** Próximo método no ciclo do botão "tentar outro método". */
    public static int nextMethod(int current) {
        return current >= METHOD_UI_SEARCH ? METHOD_LOUNGE : current + 1;
    }

    /** Quem sabe enviar o deep link pelo WebSocket pareado (tela). */
    public interface DeepLinkSender {
        /** true se a mensagem foi enfileirada para a TV. */
        boolean sendDeepLink(String videoId);
    }

    /**
     * Tenta tocar o vídeo na TV, método a método, relatando cada
     * tentativa. Automático: Lounge -> deep link -> REST metaTag ->
     * DIAL, parando no primeiro aceito/enviado. Retorna o nome do
     * método aceito ou null. Thread própria de quem chama.
     * Deep link não tem confirmação da TV: "aceito" = enviado.
     */
    public static String playOnTv(String tvIp, String videoId, int method,
                                  DeepLinkSender deepLink) {
        return playOnTv(tvIp, videoId, method, deepLink, 0);
    }

    /** Como acima, retomando de startSeconds quando o método deixa. */
    public static String playOnTv(String tvIp, String videoId, int method,
                                  DeepLinkSender deepLink,
                                  double startSeconds) {
        for (int m : methodOrder(method)) {
            try {
                Diag.log("youtube", "tentando método " + methodName(m)
                        + " para " + videoId);
                boolean ok;
                switch (m) {
                    case METHOD_LOUNGE:
                        ok = playViaLounge(tvIp, videoId,
                                startSeconds);
                        break;
                    case METHOD_DEEP_LINK:
                        ok = deepLink != null && deepLink.sendDeepLink(videoId);
                        Diag.log("youtube", "deep link enviado=" + ok
                                + " (sem confirmação da TV)");
                        break;
                    case METHOD_REST_META:
                        ok = playViaRestMetaTag(tvIp, videoId);
                        break;
                    case METHOD_DIAL:
                        ok = playViaDial(tvIp, videoId);
                        break;
                    default:
                        ok = false;
                }
                if (ok) return methodName(m);
            } catch (Throwable e) {
                Diag.logError("youtube",
                        "método " + methodName(m) + " falhou", e);
            }
        }
        return null;
    }

    /** Compatível com lembretes (sem WebSocket): Lounge/REST/DIAL. */
    public static String playOnTv(String tvIp, String videoId, int method) {
        return playOnTv(tvIp, videoId, method, null);
    }
}
