package com.bruno.controletv.profile;

import com.bruno.controletv.catalog.YouTubePlay;
import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.List;

/**
 * Histórico de vídeos e buscas (v1.9): últimos vídeos tocados e
 * últimas buscas, guardados no celular para tocar de novo com um
 * toque na seção Assistir. Lógica pura (serialização simples com
 * escape, sem JSON) — testável na JVM; quem persiste é a tela
 * (SharedPreferences).
 */
public final class VideoHistory {
    private VideoHistory() {}

    public static final int MAX_ENTRIES = 10;
    public static final int MAX_SEARCHES = 10;
    /** v2.6: "Minhas buscas no YouTube" guarda mais (todas visíveis). */
    public static final int MAX_SEARCH_RECORDS = 30;

    public static final class Entry {
        public final String videoId;
        public final String title;
        public final String channel;
        public final String duration;
        public final String thumbnailUrl;
        public final String query;
        public final long whenMs;

        public Entry(String videoId, String title, String channel,
                     String duration, String thumbnailUrl, String query,
                     long whenMs) {
            this.videoId = videoId == null ? "" : videoId;
            this.title = title == null || title.isEmpty() ? videoId : title;
            this.channel = channel == null ? "" : channel;
            this.duration = duration == null ? "" : duration;
            this.thumbnailUrl = thumbnailUrl == null ? "" : thumbnailUrl;
            this.query = query == null ? "" : query;
            this.whenMs = whenMs;
        }

        public YouTubePlay.VideoResult toVideo() {
            return new YouTubePlay.VideoResult(videoId, title, channel,
                    duration, thumbnailUrl);
        }
    }

    /** Coloca no topo, sem duplicar o mesmo vídeo, cortando no máximo. */
    public static List<Entry> add(List<Entry> history, Entry entry,
                                  int max) {
        List<Entry> out = new ArrayList<>();
        if (entry == null || entry.videoId.isEmpty()) {
            if (history != null) out.addAll(history);
            return out;
        }
        out.add(entry);
        if (history != null) {
            for (Entry e : history) {
                if (out.size() >= max) break;
                if (!e.videoId.equals(entry.videoId)) out.add(e);
            }
        }
        return out;
    }

    /** Busca recente no topo, sem duplicar (sem caixa/acento). */
    public static List<String> addSearch(List<String> searches,
                                         String query, int max) {
        List<String> out = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        if (!q.isEmpty()) out.add(q);
        if (searches != null) {
            for (String s : searches) {
                if (out.size() >= max) break;
                if (!TvApps.normalize(s).equals(TvApps.normalize(q))) {
                    out.add(s);
                }
            }
        }
        return out;
    }

    // ------------------------------------------------- serialização

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t")
                .replace("\n", "\\n").replace("\r", "");
    }

    private static String unesc(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char e = s.charAt(++i);
                if (e == 't') out.append('\t');
                else if (e == 'n') out.append('\n');
                else out.append(e);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    public static String encode(List<Entry> history) {
        StringBuilder sb = new StringBuilder();
        if (history != null) {
            for (Entry e : history) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(esc(e.videoId)).append('\t')
                        .append(esc(e.title)).append('\t')
                        .append(esc(e.channel)).append('\t')
                        .append(esc(e.duration)).append('\t')
                        .append(esc(e.thumbnailUrl)).append('\t')
                        .append(esc(e.query)).append('\t')
                        .append(e.whenMs);
            }
        }
        return sb.toString();
    }

    /** Tolerante: linha quebrada é ignorada, nunca lança. */
    public static List<Entry> decode(String encoded) {
        List<Entry> out = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) return out;
        for (String line : encoded.split("\n")) {
            try {
                String[] f = line.split("\t", -1);
                if (f.length < 2 || f[0].isEmpty()) continue;
                long when = 0;
                if (f.length > 6) {
                    try { when = Long.parseLong(f[6]); }
                    catch (NumberFormatException ignored) {}
                }
                out.add(new Entry(unesc(f[0]), unesc(f[1]),
                        f.length > 2 ? unesc(f[2]) : "",
                        f.length > 3 ? unesc(f[3]) : "",
                        f.length > 4 ? unesc(f[4]) : "",
                        f.length > 5 ? unesc(f[5]) : "", when));
            } catch (Throwable ignored) {}
        }
        return out;
    }

    public static String encodeSearches(List<String> searches) {
        StringBuilder sb = new StringBuilder();
        if (searches != null) {
            for (String s : searches) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(esc(s));
            }
        }
        return sb.toString();
    }

    public static List<String> decodeSearches(String encoded) {
        List<String> out = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) return out;
        for (String line : encoded.split("\n")) {
            String s = unesc(line).trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    // --------------------------------- minhas buscas (v2.6)
    // Pedido do Bruno: "deixar visível todas as buscas que foram
    // feitas no YouTube. Quero identificar tudo o que foi buscado
    // e ir selecionando." Cada busca vira um registro com data,
    // aparelho, quantos resultados vieram e qual vídeo foi
    // escolhido — tocar reexecuta e mostra a lista p/ selecionar.

    /** Uma busca feita no YouTube (voz ou digitada). */
    public static final class SearchRecord {
        public final String query;
        public final long whenMs;
        public final String device; // chromecast|tv|automatico|celular
        public final String source; // voz|digitado|historico
        public final int resultCount; // -1 = desconhecido (antiga)
        public final String chosenVideoId;
        public final String chosenTitle;

        public SearchRecord(String query, long whenMs, String device,
                String source, int resultCount,
                String chosenVideoId, String chosenTitle) {
            this.query = query == null ? "" : query.trim();
            this.whenMs = whenMs;
            this.device = device == null ? "" : device;
            this.source = source == null ? "" : source;
            this.resultCount = resultCount;
            this.chosenVideoId = chosenVideoId == null
                    ? "" : chosenVideoId;
            this.chosenTitle = chosenTitle == null ? "" : chosenTitle;
        }

        /** "12 vídeos · Chromecast · voz" p/ a linha da busca. */
        public String detailLabel() {
            StringBuilder sb = new StringBuilder();
            if (resultCount >= 0) {
                sb.append(resultCount).append(resultCount == 1
                        ? " vídeo" : " vídeos");
            }
            String dev = "chromecast".equals(device) ? "Chromecast"
                    : "tv".equals(device) ? "TV Samsung"
                    : "automatico".equals(device) ? "Automático"
                    : "celular".equals(device) ? "Celular" : "";
            if (!dev.isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(dev);
            }
            if (!source.isEmpty()) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append("historico".equals(source)
                        ? "do histórico" : source);
            }
            return sb.toString();
        }
    }

    /**
     * Registra/atualiza a busca no topo (sem duplicar a mesma
     * consulta, sem caixa/acento), cortando no máximo. Repetir a
     * busca atualiza data/aparelho/resultados e preserva o vídeo
     * escolhido antes se o novo registro não trouxer outro.
     */
    public static List<SearchRecord> addSearchRecord(
            List<SearchRecord> records, SearchRecord record, int max) {
        List<SearchRecord> out = new ArrayList<>();
        if (record == null || record.query.isEmpty()) {
            if (records != null) out.addAll(records);
            return out;
        }
        SearchRecord merged = record;
        if (records != null) {
            for (SearchRecord r : records) {
                if (TvApps.normalize(r.query).equals(
                        TvApps.normalize(record.query))) {
                    if (merged.chosenVideoId.isEmpty()
                            && !r.chosenVideoId.isEmpty()) {
                        merged = new SearchRecord(record.query,
                                record.whenMs, record.device,
                                record.source, record.resultCount,
                                r.chosenVideoId, r.chosenTitle);
                    }
                    break;
                }
            }
        }
        out.add(merged);
        if (records != null) {
            for (SearchRecord r : records) {
                if (out.size() >= max) break;
                if (!TvApps.normalize(r.query).equals(
                        TvApps.normalize(record.query))) {
                    out.add(r);
                }
            }
        }
        return out;
    }

    /** Marca qual vídeo foi escolhido numa busca (sem reordenar). */
    public static List<SearchRecord> markChosen(
            List<SearchRecord> records, String query,
            String videoId, String title) {
        List<SearchRecord> out = new ArrayList<>();
        if (records == null) return out;
        for (SearchRecord r : records) {
            if (query != null && TvApps.normalize(r.query).equals(
                    TvApps.normalize(query))) {
                out.add(new SearchRecord(r.query, r.whenMs, r.device,
                        r.source, r.resultCount, videoId, title));
            } else {
                out.add(r);
            }
        }
        return out;
    }

    /** Apaga uma busca do histórico. */
    public static List<SearchRecord> removeSearch(
            List<SearchRecord> records, String query) {
        List<SearchRecord> out = new ArrayList<>();
        if (records == null) return out;
        for (SearchRecord r : records) {
            if (query == null || !TvApps.normalize(r.query).equals(
                    TvApps.normalize(query))) {
                out.add(r);
            }
        }
        return out;
    }

    /**
     * Semeia "Minhas buscas" do que já existia antes da v2.6:
     * vídeos assistidos (consulta + escolhido + data) e buscas
     * recentes simples. Não duplica o que já está registrado.
     */
    public static List<SearchRecord> seedSearchRecords(
            List<SearchRecord> records, List<Entry> watched,
            List<String> legacyQueries, int max) {
        List<SearchRecord> out = new ArrayList<>();
        if (records != null) out.addAll(records);
        if (watched != null) {
            for (Entry e : watched) {
                if (e.query.isEmpty()) continue;
                boolean exists = false;
                for (SearchRecord r : out) {
                    if (TvApps.normalize(r.query).equals(
                            TvApps.normalize(e.query))) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    out.add(new SearchRecord(e.query, e.whenMs, "",
                            "historico", -1, e.videoId, e.title));
                }
            }
        }
        if (legacyQueries != null) {
            for (String q : legacyQueries) {
                boolean exists = false;
                for (SearchRecord r : out) {
                    if (TvApps.normalize(r.query).equals(
                            TvApps.normalize(q))) {
                        exists = true;
                        break;
                    }
                }
                if (!exists && q != null && !q.trim().isEmpty()) {
                    out.add(new SearchRecord(q, 0, "", "historico",
                            -1, "", ""));
                }
            }
        }
        while (out.size() > max) out.remove(out.size() - 1);
        return out;
    }

    public static String encodeSearchRecords(
            List<SearchRecord> records) {
        StringBuilder sb = new StringBuilder();
        if (records != null) {
            for (SearchRecord r : records) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(esc(r.query)).append('\t')
                        .append(r.whenMs).append('\t')
                        .append(esc(r.device)).append('\t')
                        .append(esc(r.source)).append('\t')
                        .append(r.resultCount).append('\t')
                        .append(esc(r.chosenVideoId)).append('\t')
                        .append(esc(r.chosenTitle));
            }
        }
        return sb.toString();
    }

    /** Tolerante: linha quebrada é ignorada, nunca lança. */
    public static List<SearchRecord> decodeSearchRecords(
            String encoded) {
        List<SearchRecord> out = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) return out;
        for (String line : encoded.split("\n")) {
            try {
                String[] f = line.split("\t", -1);
                if (f.length < 1 || unesc(f[0]).trim().isEmpty()) {
                    continue;
                }
                long when = 0;
                int count = -1;
                if (f.length > 1) {
                    try { when = Long.parseLong(f[1]); }
                    catch (NumberFormatException ignored) {}
                }
                if (f.length > 4) {
                    try { count = Integer.parseInt(f[4]); }
                    catch (NumberFormatException ignored) {}
                }
                out.add(new SearchRecord(unesc(f[0]), when,
                        f.length > 2 ? unesc(f[2]) : "",
                        f.length > 3 ? unesc(f[3]) : "", count,
                        f.length > 5 ? unesc(f[5]) : "",
                        f.length > 6 ? unesc(f[6]) : ""));
            } catch (Throwable ignored) {}
        }
        return out;
    }

    // ------------------- última lista de resultados (v2.6)
    // A lista some quando o app fecha/recria era parte do
    // problema ("a lista dos vídeos não está aparecendo"): a
    // última busca + resultados + vídeo tocando ficam guardados
    // e voltam ao abrir o Assistir, sem buscar de novo.

    /** Última busca e seus resultados, p/ restaurar a lista. */
    public static final class ResultsState {
        public final String query;
        public final String playingVideoId;
        public final List<YouTubePlay.VideoResult> results;

        public ResultsState(String query, String playingVideoId,
                List<YouTubePlay.VideoResult> results) {
            this.query = query == null ? "" : query;
            this.playingVideoId = playingVideoId == null
                    ? "" : playingVideoId;
            this.results = results == null
                    ? new ArrayList<>() : results;
        }

        /** Índice do vídeo tocando na lista, ou -1. */
        public int playingIndex() {
            for (int i = 0; i < results.size(); i++) {
                if (results.get(i).videoId.equals(playingVideoId)) {
                    return i;
                }
            }
            return -1;
        }
    }

    public static String encodeResults(String query,
            String playingVideoId,
            List<YouTubePlay.VideoResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append(esc(query == null ? "" : query)).append('\t')
                .append(esc(playingVideoId == null
                        ? "" : playingVideoId));
        if (results != null) {
            for (YouTubePlay.VideoResult v : results) {
                sb.append('\n').append(esc(v.videoId)).append('\t')
                        .append(esc(v.title)).append('\t')
                        .append(esc(v.channel)).append('\t')
                        .append(esc(v.duration)).append('\t')
                        .append(esc(v.thumbnailUrl));
            }
        }
        return sb.toString();
    }

    /** Tolerante: lixo vira estado vazio, nunca lança. */
    public static ResultsState decodeResults(String encoded) {
        List<YouTubePlay.VideoResult> results = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) {
            return new ResultsState("", "", results);
        }
        String[] lines = encoded.split("\n");
        String query = "";
        String playing = "";
        if (lines.length > 0) {
            String[] head = lines[0].split("\t", -1);
            query = unesc(head[0]);
            if (head.length > 1) playing = unesc(head[1]);
        }
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length < 2 || unesc(f[0]).isEmpty()) continue;
            results.add(new YouTubePlay.VideoResult(unesc(f[0]),
                    unesc(f[1]),
                    f.length > 2 ? unesc(f[2]) : "",
                    f.length > 3 ? unesc(f[3]) : "",
                    f.length > 4 ? unesc(f[4]) : ""));
        }
        return new ResultsState(query, playing, results);
    }
}
