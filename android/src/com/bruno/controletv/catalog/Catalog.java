package com.bruno.controletv.catalog;

import com.bruno.controletv.devices.samsung.TvApps;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Catálogo dos streamings (v2.5) — a ideia do projeto nas palavras
 * do Bruno: "implementar o catálogo de cada streaming para
 * acompanhar as novidades e caso me interesse eu clico e já abro o
 * Chromecast ou a televisão automaticamente, o que identificar
 * primeiro na rede e simplesmente começa o vídeo."
 *
 * Fonte legítima: TMDB (The Movie Database) com a chave gratuita
 * do próprio Bruno (guardada nas preferências, nunca registrada
 * em diagnóstico). Sem chave, um catálogo inicial curado, rotulado
 * como tal, com blocos coloridos de inicial — sem pôster falso.
 * O TMDB entrega metadados/pôsteres/novidades por provedor no
 * Brasil; a reprodução continua no aplicativo oficial do serviço
 * (DRM/conta): no Chromecast resta o toque no Cast de dentro dele,
 * na Samsung abre o serviço e tenta a busca. YouTube toca direto.
 *
 * Lógica pura (parse, consultas, cache, decisão do aparelho
 * automático), testável na JVM.
 */
public final class Catalog {
    private Catalog() {}

    public static final String ATTRIBUTION =
            "Dados e pôsteres: TMDB (The Movie Database). Este app "
            + "usa a API do TMDB, mas não é endossado nem "
            + "certificado pelo TMDB.";
    public static final long CACHE_TTL_MS = 12L * 60 * 60 * 1000;
    public static final long FLAP_GUARD_MS = 10L * 60 * 1000;

    /** Serviço do catálogo + provedor TMDB no Brasil. */
    public static final class ServiceInfo {
        public final String name;
        /** ID do provedor TMDB (watch provider). */
        public final int providerId;
        public final int color;
        ServiceInfo(String name, int providerId, int color) {
            this.name = name;
            this.providerId = providerId;
            this.color = color;
        }
    }

    // IDs de provedor do TMDB: Netflix=8, Amazon Prime Video=9
    // (119 é a variante "with Ads"), Max=1899 (384 era HBO Max).
    public static final ServiceInfo[] SERVICES = {
            new ServiceInfo("Netflix", 8, 0xFFD93025),
            new ServiceInfo("Prime Video", 9, 0xFF1A73E8),
            new ServiceInfo("HBO Max", 1899, 0xFF7B1FA2),
    };

    public static ServiceInfo serviceByName(String name) {
        if (name == null) return null;
        String n = TvApps.normalize(name);
        for (ServiceInfo s : SERVICES) {
            if (TvApps.normalize(s.name).equals(n)) return s;
        }
        if (n.contains("netflix")) return SERVICES[0];
        if (n.contains("prime") || n.contains("amazon")) return SERVICES[1];
        if (n.contains("hbo") || n.equals("max")) return SERVICES[2];
        return null;
    }

    /** Um título do catálogo (TMDB ou catálogo inicial). */
    public static final class Title {
        public String name = "";
        public String year = "";
        public String overview = "";
        public String posterUrl;      // null no catálogo inicial
        public String mediaType = ""; // movie | tv | ""
        public long tmdbId = -1;
        public double rating = -1;
        public final List<String> services = new ArrayList<>();
        // v2.5: metadados p/ recomendação heurística no aparelho
        public final List<String> genres = new ArrayList<>();
        public final List<String> keywords = new ArrayList<>();

        public String initial() {
            String t = name.trim();
            return t.isEmpty() ? "?" : t.substring(0, 1).toUpperCase();
        }

        public String metaLine() {
            StringBuilder sb = new StringBuilder();
            if (!year.isEmpty()) sb.append(year);
            if ("tv".equals(mediaType)) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("série");
            } else if ("movie".equals(mediaType)) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("filme");
            }
            if (rating > 0) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("★ ").append(String.format(
                        java.util.Locale.US, "%.1f", rating));
            }
            return sb.toString();
        }
    }

    private static Title curated(String name, String year,
                                 String type, String service,
                                 String... genres) {
        Title t = new Title();
        t.name = name;
        t.year = year;
        t.mediaType = type;
        t.services.add(service);
        for (String g : genres) t.genres.add(g);
        return t;
    }

    /** Gêneros TMDB (filme/série) em pt-BR, p/ perfil de gosto. */
    public static String genreName(int id) {
        switch (id) {
            case 28: case 10759: return "ação e aventura";
            case 12: return "aventura";
            case 16: return "animação";
            case 35: return "comédia";
            case 80: return "crime";
            case 99: return "documentário";
            case 18: return "drama";
            case 10751: return "família";
            case 14: case 10765: return "ficção e fantasia";
            case 878: return "ficção científica";
            case 27: return "terror";
            case 9648: return "mistério";
            case 10749: return "romance";
            case 53: return "suspense";
            case 10752: case 10768: return "guerra";
            case 37: return "faroeste";
            case 10762: return "infantil";
            case 10763: return "notícias";
            case 10764: return "reality";
            case 10766: return "novela";
            case 10767: return "talk show";
            default: return "";
        }
    }

    /**
     * Catálogo inicial (sem chave TMDB): títulos populares de cada
     * serviço para começar a usar na hora. Rotulado na tela como
     * inicial — a disponibilidade pode mudar; com a chave gratuita
     * do TMDB vêm novidades, pôsteres e busca completa.
     */
    public static List<Title> curated(String serviceName) {
        List<Title> out = new ArrayList<>();
        ServiceInfo svc = serviceByName(serviceName);
        if (svc == null) return out;
        switch (svc.name) {
            case "Netflix":
                out.add(curated("Stranger Things", "2016", "tv", svc.name, "ficção e fantasia", "drama", "mistério"));
                out.add(curated("Wandinha", "2022", "tv", svc.name, "comédia", "ficção e fantasia", "mistério"));
                out.add(curated("Round 6", "2021", "tv", svc.name, "drama", "suspense", "ação e aventura"));
                out.add(curated("La Casa de Papel", "2017", "tv", svc.name, "crime", "drama", "suspense"));
                out.add(curated("The Witcher", "2019", "tv", svc.name, "ficção e fantasia", "drama", "ação e aventura"));
                out.add(curated("Bridgerton", "2020", "tv", svc.name, "drama", "romance"));
                break;
            case "Prime Video":
                out.add(curated("Fallout", "2024", "tv", svc.name, "ficção e fantasia", "drama", "ação e aventura"));
                out.add(curated("The Boys", "2019", "tv", svc.name, "ficção e fantasia", "ação e aventura", "drama"));
                out.add(curated("Reacher", "2022", "tv", svc.name, "ação e aventura", "crime", "drama"));
                out.add(curated("Invencível", "2021", "tv", svc.name, "animação", "ação e aventura", "drama"));
                out.add(curated("O Senhor dos Anéis: Os Anéis de Poder",
                        "2022", "tv", svc.name, "ficção e fantasia", "drama", "aventura"));
                out.add(curated("A Maravilhosa Sra. Maisel",
                        "2017", "tv", svc.name, "comédia", "drama"));
                break;
            default: // HBO Max
                out.add(curated("A Casa do Dragão", "2022", "tv", svc.name, "ficção e fantasia", "drama", "ação e aventura"));
                out.add(curated("The Last of Us", "2023", "tv", svc.name, "drama", "ficção e fantasia", "ação e aventura"));
                out.add(curated("Euphoria", "2019", "tv", svc.name, "drama"));
                out.add(curated("Succession", "2018", "tv", svc.name, "drama", "comédia"));
                out.add(curated("The White Lotus", "2021", "tv", svc.name, "drama", "comédia", "mistério"));
                out.add(curated("True Detective", "2014", "tv", svc.name, "crime", "mistério", "drama"));
        }
        return out;
    }

    public static List<Title> curatedAll() {
        List<Title> out = new ArrayList<>();
        for (ServiceInfo s : SERVICES) out.addAll(curated(s.name));
        return out;
    }

    // ---------------- Consultas TMDB (chave nunca vai p/ log) ----

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8")
                    .replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return "";
        }
    }

    private static String base(String path, String apiKey) {
        return "https://api.themoviedb.org/3" + path
                + "?api_key=" + enc(apiKey) + "&language=pt-BR";
    }

    /**
     * Novidades de um serviço no Brasil: discover por provedor,
     * ordenado por estreia mais recente (filme e série).
     */
    public static String novidadesUrl(String serviceName,
                                      boolean tv, String apiKey) {
        ServiceInfo svc = serviceByName(serviceName);
        int provider = svc == null ? 8 : svc.providerId;
        return base(tv ? "/discover/tv" : "/discover/movie", apiKey)
                + "&watch_region=BR&with_watch_providers=" + provider
                + "&with_watch_monetization_types=flatrate"
                + "&sort_by=" + (tv ? "first_air_date.desc"
                                    : "primary_release_date.desc")
                + "&vote_count.gte=20&page=1";
    }

    public static String trendingUrl(String apiKey) {
        return base("/trending/all/day", apiKey);
    }

    public static String searchUrl(String query, String apiKey) {
        return base("/search/multi", apiKey)
                + "&query=" + enc(query) + "&include_adult=false";
    }

    public static String providersUrl(Title title, String apiKey) {
        String kind = "tv".equals(title.mediaType) ? "tv" : "movie";
        return base("/" + kind + "/" + title.tmdbId
                + "/watch/providers", apiKey);
    }

    public static String posterUrl(String posterPath) {
        if (posterPath == null || posterPath.isEmpty()
                || "null".equals(posterPath)) {
            return null;
        }
        return "https://image.tmdb.org/t/p/w342"
                + (posterPath.startsWith("/") ? posterPath
                                              : "/" + posterPath);
    }

    // ---------------- Parse TMDB ---------------------------------

    private static String strField(String obj, String field) {
        Matcher m = Pattern.compile("\"" + field
                + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(obj);
        if (!m.find()) return null;
        return unescape(m.group(1));
    }

    private static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\/", "/")
                .replace("\\n", " ").replace("\\\\", "\\");
    }

    private static double numField(String obj, String field) {
        Matcher m = Pattern.compile("\"" + field
                + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)").matcher(obj);
        if (!m.find()) return -1;
        try { return Double.parseDouble(m.group(1)); }
        catch (NumberFormatException e) { return -1; }
    }

    /** Objetos de primeiro nível dentro de "results":[...]. */
    static List<String> resultObjects(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        int start = json.indexOf("\"results\"");
        if (start < 0) return out;
        int i = json.indexOf('[', start);
        if (i < 0) return out;
        int depth = 0;
        boolean inString = false, escaped = false;
        int objStart = -1;
        for (int p = i; p < json.length(); p++) {
            char c = json.charAt(p);
            if (inString) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') inString = false;
                continue;
            }
            if (c == '"') inString = true;
            else if (c == '{') {
                if (depth == 0) objStart = p;
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0 && objStart >= 0) {
                    out.add(json.substring(objStart, p + 1));
                    objStart = -1;
                }
            } else if (c == ']' && depth == 0) {
                break;
            }
        }
        return out;
    }

    /**
     * Títulos de uma resposta TMDB (discover/trending/search).
     * serviceName: serviço dono da fileira (novidades); null na
     * busca/em alta (serviços vêm dos provedores no detalhe).
     */
    public static List<Title> parseTitles(String json,
                                          String serviceName) {
        List<Title> out = new ArrayList<>();
        for (String obj : resultObjects(json)) {
            String name = strField(obj, "title");
            if (name == null || name.isEmpty()) {
                name = strField(obj, "name");
            }
            if (name == null || name.isEmpty()) continue;
            String media = strField(obj, "media_type");
            if ("person".equals(media)) continue;
            Title t = new Title();
            t.name = name;
            t.mediaType = media == null ? "" : media;
            String date = strField(obj, "release_date");
            if (date == null || date.isEmpty()) {
                date = strField(obj, "first_air_date");
            }
            if (date != null && date.length() >= 4) {
                t.year = date.substring(0, 4);
            }
            String overview = strField(obj, "overview");
            t.overview = overview == null ? "" : overview;
            t.posterUrl = posterUrl(strField(obj, "poster_path"));
            double id = numField(obj, "id");
            t.tmdbId = id < 0 ? -1 : (long) id;
            t.rating = numField(obj, "vote_average");
            if (serviceName != null) t.services.add(serviceName);
            Matcher gm = Pattern.compile(
                    "\"genre_ids\"\\s*:\\s*\\[([^\\]]*)\\]")
                    .matcher(obj);
            if (gm.find()) {
                for (String idText : gm.group(1).split(",")) {
                    try {
                        String g = genreName(Integer.parseInt(
                                idText.trim()));
                        if (!g.isEmpty() && !t.genres.contains(g)) {
                            t.genres.add(g);
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
            out.add(t);
        }
        return out;
    }

    /**
     * Serviços (dos nossos três) com assinatura no Brasil para o
     * título, de /watch/providers: results.BR.flatrate[].
     */
    public static List<String> parseBrProviders(String json) {
        List<String> out = new ArrayList<>();
        if (json == null) return out;
        int br = json.indexOf("\"BR\"");
        if (br < 0) return out;
        int flat = json.indexOf("\"flatrate\"", br);
        if (flat < 0) return out;
        int end = json.indexOf(']', flat);
        String slice = json.substring(flat,
                end < 0 ? json.length() : end);
        Matcher m = Pattern.compile(
                "\"provider_name\"\\s*:\\s*\"([^\"]+)\"").matcher(slice);
        while (m.find()) {
            ServiceInfo svc = serviceByName(m.group(1));
            if (svc != null && !out.contains(svc.name)) {
                out.add(svc.name);
            }
        }
        return out;
    }

    // ---------------- Cache (abre rápido / offline) --------------

    public static boolean cacheFresh(long savedAtMs, long nowMs) {
        return savedAtMs > 0 && nowMs >= savedAtMs
                && nowMs - savedAtMs < CACHE_TTL_MS;
    }

    private static String esc(String s) {
        return (s == null ? "" : s).replace("\\", "\\\\")
                .replace("\t", " ").replace("\n", " ");
    }

    private static String unesc(String s) {
        return s.replace("\\\\", "\\");
    }

    /** Uma linha por título, campos separados por tab. */
    public static String encodeTitles(List<Title> titles) {
        StringBuilder sb = new StringBuilder();
        for (Title t : titles) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(esc(t.name)).append('\t')
                    .append(esc(t.year)).append('\t')
                    .append(esc(t.mediaType)).append('\t')
                    .append(t.tmdbId).append('\t')
                    .append(t.rating).append('\t')
                    .append(esc(t.posterUrl)).append('\t')
                    .append(esc(String.join(",", t.services)))
                    .append('\t').append(esc(t.overview))
                    .append('\t').append(esc(String.join(",", t.genres)))
                    .append('\t').append(esc(String.join(",", t.keywords)));
        }
        return sb.toString();
    }

    public static List<Title> decodeTitles(String stored) {
        List<Title> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 7 || f[0].isEmpty()) continue;
            Title t = new Title();
            t.name = unesc(f[0]);
            t.year = f[1];
            t.mediaType = f[2];
            try { t.tmdbId = Long.parseLong(f[3]); }
            catch (NumberFormatException ignored) {}
            try { t.rating = Double.parseDouble(f[4]); }
            catch (NumberFormatException ignored) {}
            t.posterUrl = f[5].isEmpty() ? null : unesc(f[5]);
            if (!f[6].isEmpty()) {
                for (String s : f[6].split(",")) t.services.add(s);
            }
            if (f.length > 7) t.overview = unesc(f[7]);
            if (f.length > 8 && !f[8].isEmpty()) {
                for (String g : f[8].split(",")) t.genres.add(g);
            }
            if (f.length > 9 && !f[9].isEmpty()) {
                for (String k : f[9].split(",")) t.keywords.add(k);
            }
            out.add(t);
        }
        return out;
    }

    // ---------------- Aparelho automático ------------------------
    // "o que identificar primeiro na rede": sonda Samsung e
    // Chromecast em paralelo; quem estiver ativo (tocando/ligada
    // com app) ganha; senão o primeiro a responder; a última
    // escolha automática vale por um tempo p/ não ficar trocando.

    public enum Device { SAMSUNG, CHROMECAST, NONE }

    public static final class Probe {
        public final Device device;
        public final boolean available;
        /** Tocando algo / ligada com aplicativo aberto. */
        public final boolean active;
        public final long respondedAtMs;
        public Probe(Device device, boolean available, boolean active,
                     long respondedAtMs) {
            this.device = device;
            this.available = available;
            this.active = active;
            this.respondedAtMs = respondedAtMs;
        }
        public static Probe unavailable(Device device) {
            return new Probe(device, false, false, Long.MAX_VALUE);
        }
    }

    public static Device decideAuto(Probe samsung, Probe cast,
                                    Device lastChoice, long lastAtMs,
                                    long nowMs) {
        boolean tvOk = samsung != null && samsung.available;
        boolean castOk = cast != null && cast.available;
        if (!tvOk && !castOk) return Device.NONE;
        if (tvOk && !castOk) return Device.SAMSUNG;
        if (castOk && !tvOk) return Device.CHROMECAST;
        // Os dois respondem: ativo ganha do ocioso.
        if (samsung.active && !cast.active) return Device.SAMSUNG;
        if (cast.active && !samsung.active) return Device.CHROMECAST;
        if (samsung.active && cast.active) {
            return samsung.respondedAtMs <= cast.respondedAtMs
                    ? Device.SAMSUNG : Device.CHROMECAST;
        }
        // Anti-troca-troca: última escolha recente continua.
        if (lastChoice != null && lastChoice != Device.NONE
                && nowMs - lastAtMs < FLAP_GUARD_MS) {
            return lastChoice;
        }
        // Primeiro que identificou na rede.
        return samsung.respondedAtMs <= cast.respondedAtMs
                ? Device.SAMSUNG : Device.CHROMECAST;
    }

    /** Selo do modo automático p/ tela/diagnóstico. */
    public static String autoBadge(Device device, String tvName,
                                   String castName) {
        switch (device) {
            case SAMSUNG:
                return "Automático: Samsung"
                        + (tvName == null ? "" : " " + tvName);
            case CHROMECAST:
                return "Automático: Chromecast"
                        + (castName == null ? "" : " " + castName);
            default:
                return "Automático: procurando na rede…";
        }
    }
}
