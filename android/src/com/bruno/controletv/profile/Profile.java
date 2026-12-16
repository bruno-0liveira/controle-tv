package com.bruno.controletv.profile;

import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Meu perfil / relatórios (v2.5, pedido do Bruno: "relatórios
 * para acompanhar os gostos do meu perfil e buscar com visão do
 * meu perfil de utilização do aplicativo").
 *
 * Privacidade primeiro: os eventos ficam SÓ neste celular
 * (preferências do app, lista limitada), nada sai do aparelho,
 * dá para pausar o registro e apagar tudo. Lógica pura
 * (agregação, períodos, ranking "Para você"), testável na JVM.
 */
public final class Profile {
    private Profile() {}

    public static final int MAX_EVENTS = 500;
    public static final long DAY_MS = 24L * 60 * 60 * 1000;

    /** Um uso do app: busca, abertura, reprodução, toque no catálogo. */
    public static final class Event {
        public String type = "";    // busca|abrir|tocar|catalogo|youtube
        public String service = ""; // Netflix|Prime Video|HBO Max|YouTube...
        public String title = "";   // título ou consulta
        public String genre = "";   // quando o TMDB informa
        public String device = "";  // tv|chromecast|automatico|celular
        public String source = "";  // voz|digitado|catalogo|historico
        public long atMs;

        public Event() {}
        public Event(String type, String service, String title,
                     String genre, String device, String source,
                     long atMs) {
            this.type = nz(type);
            this.service = nz(service);
            this.title = nz(title);
            this.genre = nz(genre);
            this.device = nz(device);
            this.source = nz(source);
            this.atMs = atMs;
        }
    }

    private static String nz(String s) { return s == null ? "" : s; }

    private static String esc(String s) {
        return nz(s).replace("\\", "\\\\").replace("\t", " ")
                .replace("\n", " ");
    }

    public static String encode(List<Event> events) {
        StringBuilder sb = new StringBuilder();
        for (Event e : events) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.atMs).append('\t').append(esc(e.type))
                    .append('\t').append(esc(e.service)).append('\t')
                    .append(esc(e.title)).append('\t')
                    .append(esc(e.genre)).append('\t')
                    .append(esc(e.device)).append('\t')
                    .append(esc(e.source));
        }
        return sb.toString();
    }

    public static List<Event> decode(String stored) {
        List<Event> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 7) continue;
            Event e = new Event();
            try { e.atMs = Long.parseLong(f[0]); }
            catch (NumberFormatException ignored) { continue; }
            e.type = f[1];
            e.service = f[2];
            e.title = f[3].replace("\\\\", "\\");
            e.genre = f[4];
            e.device = f[5];
            e.source = f[6];
            out.add(e);
        }
        return out;
    }

    /** Acrescenta respeitando pausa e limite (mais recentes ficam). */
    public static List<Event> add(List<Event> events, Event event,
                                  boolean paused) {
        List<Event> out = new ArrayList<>(events);
        if (paused || event == null) return out;
        out.add(event);
        while (out.size() > MAX_EVENTS) out.remove(0);
        return out;
    }

    /** days<=0 = tudo. */
    public static List<Event> inPeriod(List<Event> events, int days,
                                       long nowMs) {
        List<Event> out = new ArrayList<>();
        long from = days <= 0 ? 0 : nowMs - days * DAY_MS;
        for (Event e : events) {
            if (e.atMs >= from && e.atMs <= nowMs + DAY_MS) out.add(e);
        }
        return out;
    }

    public static final class Count {
        public final String label;
        public final int count;
        public Count(String label, int count) {
            this.label = label;
            this.count = count;
        }
    }

    private static List<Count> topBy(List<Event> events,
                                     java.util.function.Function<Event, String> key,
                                     int limit) {
        Map<String, Integer> counts = new HashMap<>();
        for (Event e : events) {
            String k = nz(key.apply(e)).trim();
            if (k.isEmpty()) continue;
            counts.merge(k, 1, Integer::sum);
        }
        List<Count> out = new ArrayList<>();
        for (Map.Entry<String, Integer> en : counts.entrySet()) {
            out.add(new Count(en.getKey(), en.getValue()));
        }
        out.sort(Comparator.comparingInt((Count c) -> c.count)
                .reversed().thenComparing(c -> c.label));
        return out.size() > limit ? out.subList(0, limit) : out;
    }

    public static List<Count> topServices(List<Event> events, int limit) {
        return topBy(events, e -> e.service, limit);
    }

    public static List<Count> topTitles(List<Event> events, int limit) {
        return topBy(events, e -> e.title, limit);
    }

    public static List<Count> topGenres(List<Event> events, int limit) {
        return topBy(events, e -> e.genre, limit);
    }

    public static List<Count> topDevices(List<Event> events, int limit) {
        return topBy(events, e -> deviceLabel(e.device), limit);
    }

    public static String deviceLabel(String device) {
        if ("tv".equals(device)) return "TV Samsung";
        if ("chromecast".equals(device)) return "Chromecast";
        if ("automatico".equals(device)) return "Automático";
        if ("celular".equals(device)) return "Celular";
        return nz(device);
    }

    /** Usos por hora do dia (0..23), fuso do aparelho. */
    public static int[] byHour(List<Event> events) {
        int[] hours = new int[24];
        Calendar cal = Calendar.getInstance();
        for (Event e : events) {
            cal.setTimeInMillis(e.atMs);
            hours[cal.get(Calendar.HOUR_OF_DAY)]++;
        }
        return hours;
    }

    /** Usos por dia da semana (0=domingo .. 6=sábado). */
    public static int[] byWeekday(List<Event> events) {
        int[] days = new int[7];
        Calendar cal = Calendar.getInstance();
        for (Event e : events) {
            cal.setTimeInMillis(e.atMs);
            days[cal.get(Calendar.DAY_OF_WEEK) - 1]++;
        }
        return days;
    }

    public static final String[] WEEKDAYS =
            {"dom", "seg", "ter", "qua", "qui", "sex", "sáb"};

    /** Termos do perfil p/ sugestões: buscas/títulos recentes. */
    public static List<String> suggestionTerms(List<Event> events,
                                               int limit) {
        List<String> out = new ArrayList<>();
        for (int i = events.size() - 1; i >= 0 && out.size() < limit; i--) {
            String t = nz(events.get(i).title).trim();
            if (t.length() < 2) continue;
            boolean dup = false;
            for (String s : out) {
                if (s.equalsIgnoreCase(t)) dup = true;
            }
            if (!dup) out.add(t);
        }
        return out;
    }

    /**
     * Ranking "Para você": afinidade por serviço favorito, gênero
     * conhecido e palavras em comum com o que ele já buscou/viu.
     * Sem histórico, mantém a ordem original (catálogo inicial).
     */
    public static List<Catalog.Title> rankForYou(
            List<Catalog.Title> titles, List<Event> events) {
        Map<String, Integer> serviceScore = new HashMap<>();
        Map<String, Integer> genreScore = new HashMap<>();
        List<String> words = new ArrayList<>();
        for (Event e : events) {
            if (!e.service.isEmpty()) {
                serviceScore.merge(e.service, 1, Integer::sum);
            }
            if (!e.genre.isEmpty()) {
                genreScore.merge(e.genre, 1, Integer::sum);
            }
            for (String w : TvApps.normalize(e.title).split(" ")) {
                if (w.length() >= 4) words.add(w);
            }
        }
        List<Catalog.Title> out = new ArrayList<>(titles);
        Map<Catalog.Title, Integer> score = new HashMap<>();
        for (Catalog.Title t : out) {
            int s = 0;
            for (String svc : t.services) {
                s += serviceScore.getOrDefault(svc, 0) * 3;
            }
            String name = TvApps.normalize(t.name + " " + t.overview);
            for (String w : words) {
                if (name.contains(w)) s += 2;
            }
            for (Map.Entry<String, Integer> g : genreScore.entrySet()) {
                if (name.contains(TvApps.normalize(g.getKey()))) {
                    s += g.getValue() * 2;
                }
            }
            if (t.rating > 0) s += (int) Math.round(t.rating);
            score.put(t, s);
        }
        // Ordenação estável: empate mantém ordem do catálogo.
        Collections.sort(out, (a, b) ->
                Integer.compare(score.get(b), score.get(a)));
        return out;
    }

    /** Resumo textual p/ compartilhar (relatório). */
    public static String reportText(List<Event> events, int days,
                                   long nowMs) {
        List<Event> period = inPeriod(events, days, nowMs);
        StringBuilder sb = new StringBuilder();
        sb.append("Meu perfil — ").append(AppInfo.NAME).append('\n');
        sb.append("Período: ").append(days <= 0 ? "tudo"
                : "últimos " + days + " dias")
                .append(" · ").append(period.size())
                .append(" uso(s) registrados neste celular\n");
        appendTop(sb, "Serviços mais usados", topServices(period, 5));
        appendTop(sb, "Buscas/títulos mais frequentes",
                topTitles(period, 8));
        appendTop(sb, "Gêneros (quando conhecidos)",
                topGenres(period, 5));
        appendTop(sb, "Aparelhos", topDevices(period, 5));
        int[] hours = byHour(period);
        int peak = -1;
        for (int h = 0; h < 24; h++) {
            if (hours[h] > 0 && (peak < 0 || hours[h] > hours[peak])) {
                peak = h;
            }
        }
        if (peak >= 0) {
            sb.append("Horário de pico: ").append(peak).append("h (")
                    .append(hours[peak]).append(" uso(s))\n");
        }
        sb.append("Dados só neste aparelho; nada foi enviado "
                + "para fora.\n");
        return sb.toString();
    }

    private static void appendTop(StringBuilder sb, String title,
                                  List<Count> counts) {
        if (counts.isEmpty()) return;
        sb.append(title).append(":\n");
        for (Count c : counts) {
            sb.append("  · ").append(c.label).append(" — ")
                    .append(c.count).append("\n");
        }
    }
}
