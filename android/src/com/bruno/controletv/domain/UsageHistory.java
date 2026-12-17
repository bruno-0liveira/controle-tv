package com.bruno.controletv.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Histórico local do que foi aberto/assistido pelo app
 * (v3.12.0 Informação): tudo só no celular, com pausar
 * coleta e apagar. Estatísticas simples por aplicativo e
 * aparelho, ligadas ao perfil existente sem duplicar
 * relatórios. Lógica pura, testável na JVM.
 */
public final class UsageHistory {
    private UsageHistory() {}

    public static final String KEY_HISTORY = "usage_history_v1";
    public static final String KEY_PAUSED = "usage_history_paused";
    public static final int MAX_ENTRIES = 200;

    public static final class Entry {
        public final long atMs;
        /** "tv" ou "chromecast". */
        public final String device;
        public final String app;
        public final String title;

        public Entry(long atMs, String device, String app,
                     String title) {
            this.atMs = atMs;
            this.device = device == null ? "" : device;
            this.app = app == null ? "" : app;
            this.title = title == null ? "" : title;
        }

        public String label() {
            String where = "chromecast".equals(device)
                    ? "Chromecast" : "TV Samsung";
            return (title.isEmpty() ? app : title)
                    + (app.isEmpty() || title.isEmpty()
                            ? "" : " · " + app)
                    + " · " + where;
        }
    }

    /** Adiciona no topo (mais novo primeiro), com teto. */
    public static List<Entry> add(List<Entry> current,
                                  Entry entry, boolean paused) {
        List<Entry> out = new ArrayList<>();
        if (current != null) out.addAll(current);
        if (paused || entry == null
                || (entry.app.isEmpty()
                        && entry.title.isEmpty())) {
            return out;
        }
        // Mesmo título/app em seguida não duplica.
        if (!out.isEmpty()) {
            Entry first = out.get(0);
            if (first.app.equals(entry.app)
                    && first.title.equals(entry.title)
                    && first.device.equals(entry.device)
                    && entry.atMs - first.atMs < 60_000) {
                return out;
            }
        }
        out.add(0, entry);
        while (out.size() > MAX_ENTRIES) {
            out.remove(out.size() - 1);
        }
        return out;
    }

    /** Contagem por aplicativo (mais usado primeiro). */
    public static Map<String, Integer> countByApp(
            List<Entry> entries) {
        return countBy(entries, true);
    }

    /** Contagem por aparelho ("tv"/"chromecast"). */
    public static Map<String, Integer> countByDevice(
            List<Entry> entries) {
        return countBy(entries, false);
    }

    private static Map<String, Integer> countBy(
            List<Entry> entries, boolean byApp) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (entries != null) {
            for (Entry e : entries) {
                String key = byApp
                        ? (e.app.isEmpty() ? "Outro" : e.app)
                        : e.device;
                counts.merge(key, 1, Integer::sum);
            }
        }
        List<Map.Entry<String, Integer>> sorted =
                new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> b.getValue() - a.getValue());
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : sorted) {
            out.put(e.getKey(), e.getValue());
        }
        return out;
    }

    public static String statsText(List<Entry> entries) {
        if (entries == null || entries.isEmpty()) {
            return "Ainda nada registrado. Abra um aplicativo "
                    + "ou título pelo CastControl e ele aparece "
                    + "aqui (só neste celular).";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(entries.size()).append(" abertura(s) "
                + "registrada(s) neste celular.\n");
        Map<String, Integer> byDevice = countByDevice(entries);
        sb.append("TV Samsung: ")
                .append(byDevice.getOrDefault("tv", 0))
                .append(" · Chromecast: ")
                .append(byDevice.getOrDefault("chromecast", 0))
                .append("\nMais abertos: ");
        int shown = 0;
        for (Map.Entry<String, Integer> e
                : countByApp(entries).entrySet()) {
            if (shown++ >= 5) break;
            if (shown > 1) sb.append(", ");
            sb.append(e.getKey()).append(" (")
                    .append(e.getValue()).append("x)");
        }
        return sb.toString();
    }

    // ---- persistência em texto: atMs|device|app|title ----

    private static String clean(String s) {
        return s == null ? "" : s.replace("|", " ")
                .replace("\n", " ").trim();
    }

    public static String encode(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        if (entries == null) return "";
        for (Entry e : entries) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(e.atMs).append("|").append(clean(e.device))
                    .append("|").append(clean(e.app))
                    .append("|").append(clean(e.title));
        }
        return sb.toString();
    }

    public static List<Entry> decode(String stored) {
        List<Entry> out = new ArrayList<>();
        if (stored == null || stored.trim().isEmpty()) {
            return out;
        }
        for (String line : stored.split("\n")) {
            try {
                String[] parts = line.split("\\|", -1);
                if (parts.length < 4) continue;
                out.add(new Entry(Long.parseLong(parts[0]),
                        parts[1], parts[2], parts[3]));
                if (out.size() >= MAX_ENTRIES) break;
            } catch (Throwable ignored) {}
        }
        return out;
    }
}
