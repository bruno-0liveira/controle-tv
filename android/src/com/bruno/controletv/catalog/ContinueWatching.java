package com.bruno.controletv.catalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Continuar assistindo (v3.3): posição guardada por vídeo do
 * YouTube (vem do polling da sessão Chromecast; na Samsung,
 * que não informa posição, entra como "começado") e títulos do
 * catálogo abertos (começado, sem posição — quem guarda a
 * posição dentro do filme é o app oficial do serviço).
 *
 * Regras: passou de 95% = terminou, sai da lista; retomar
 * volta 5s para relembrar a cena; mais recente primeiro;
 * teto de itens. Lógica pura, testável na JVM.
 */
public final class ContinueWatching {
    private ContinueWatching() {}

    public static final String KEY = "continue_watching";
    public static final int MAX_ITEMS = 20;
    public static final double FINISHED_FRACTION = 0.95;
    public static final double REWIND_SECONDS = 5;

    public static final class Item {
        public String kind = "youtube"; // youtube | catalogo
        public String id = "";          // videoId | nome normalizado
        public String title = "";
        public String subtitle = "";    // canal | serviço
        public String thumbUrl = "";
        public double durationSec = -1;
        public double positionSec = 0;
        public long updatedMs;
        public String device = "";      // chromecast | tv

        public Item() {}

        public Item(String kind, String id, String title,
                    String subtitle, String thumbUrl,
                    double durationSec, double positionSec,
                    long updatedMs, String device) {
            this.kind = kind == null ? "youtube" : kind;
            this.id = id == null ? "" : id;
            this.title = title == null ? "" : title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.thumbUrl = thumbUrl == null ? "" : thumbUrl;
            this.durationSec = durationSec;
            this.positionSec = Math.max(0, positionSec);
            this.updatedMs = updatedMs;
            this.device = device == null ? "" : device;
        }

        public boolean isYouTube() {
            return "youtube".equals(kind);
        }

        /** Fração assistida 0..1; -1 sem duração conhecida. */
        public double fraction() {
            if (durationSec <= 0) return -1;
            return Math.max(0, Math.min(1,
                    positionSec / durationSec));
        }

        public int percent() {
            double f = fraction();
            return f < 0 ? -1 : (int) Math.round(f * 100);
        }

        public boolean finished() {
            double f = fraction();
            return f >= FINISHED_FRACTION;
        }

        /** Onde retomar: posição menos a voltinha de memória. */
        public double resumeSeconds() {
            return Math.max(0, positionSec - REWIND_SECONDS);
        }

        String key() {
            return kind + ":" + id;
        }
    }

    public static Item youtube(YouTubePlay.VideoResult video,
                               double positionSec, String device,
                               long nowMs) {
        return new Item("youtube", video.videoId, video.title,
                video.channel, video.thumbnailUrl,
                video.durationSeconds(), positionSec, nowMs,
                device);
    }

    public static Item catalog(Catalog.Title title, String service,
                               long nowMs) {
        return new Item("catalogo",
                com.bruno.controletv.devices.samsung.TvApps
                        .normalize(title.name),
                title.name, service == null ? "" : service,
                title.posterUrl == null ? "" : title.posterUrl,
                -1, 0, nowMs, "");
    }

    /**
     * Insere/atualiza no topo. Terminado (>95%) remove e não
     * entra. Posição menor que a guardada (ex.: recomeçou do
     * zero num outro aparelho) só vale se for atualização nova
     * de verdade — quem chama manda a posição atual da sessão.
     * Devolve true se a lista mudou de forma visível.
     */
    public static boolean upsert(List<Item> list, Item item) {
        if (list == null || item == null || item.id.isEmpty()) {
            return false;
        }
        Item existing = null;
        for (Item it : list) {
            if (it.key().equals(item.key())) existing = it;
        }
        if (item.finished()) {
            if (existing != null) list.remove(existing);
            return existing != null;
        }
        if (existing != null) {
            // Catálogo "começado" não apaga posição do YouTube
            // nem o contrário: chaves já são distintas por kind.
            if (item.durationSec <= 0
                    && existing.durationSec > 0) {
                item.durationSec = existing.durationSec;
            }
            if (item.thumbUrl.isEmpty()) {
                item.thumbUrl = existing.thumbUrl;
            }
            list.remove(existing);
        }
        list.add(0, item);
        while (list.size() > MAX_ITEMS) {
            list.remove(list.size() - 1);
        }
        return true;
    }

    public static boolean remove(List<Item> list, Item item) {
        if (list == null || item == null) return false;
        return list.removeIf(it -> it.key().equals(item.key()));
    }

    public static Item find(List<Item> list, String kind,
                            String id) {
        if (list == null) return null;
        for (Item it : list) {
            if (it.kind.equals(kind) && it.id.equals(id)) {
                return it;
            }
        }
        return null;
    }

    // ---- Persistência TSV (mesmo estilo de Favorites) ----

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\")
                .replace("\t", " ").replace("\n", " ");
    }

    public static String encode(List<Item> list) {
        StringBuilder sb = new StringBuilder();
        if (list != null) {
            for (Item it : list) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(esc(it.kind)).append('\t')
                        .append(esc(it.id)).append('\t')
                        .append(esc(it.title)).append('\t')
                        .append(esc(it.subtitle)).append('\t')
                        .append(esc(it.thumbUrl)).append('\t')
                        .append(it.durationSec).append('\t')
                        .append(it.positionSec).append('\t')
                        .append(it.updatedMs).append('\t')
                        .append(esc(it.device));
            }
        }
        return sb.toString();
    }

    public static List<Item> decode(String raw) {
        List<Item> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 9) continue;
            try {
                Item it = new Item(p[0], p[1], p[2], p[3], p[4],
                        Double.parseDouble(p[5]),
                        Double.parseDouble(p[6]),
                        Long.parseLong(p[7]), p[8]);
                if (!it.id.isEmpty() && !it.finished()) {
                    out.add(it);
                }
            } catch (Throwable ignored) {
                // linha ruim não derruba os outros
            }
            if (out.size() >= MAX_ITEMS) break;
        }
        return out;
    }
}
