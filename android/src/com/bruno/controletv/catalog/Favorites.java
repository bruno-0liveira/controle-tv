package com.bruno.controletv.catalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Favoritos (v3.1): vídeos do YouTube e títulos do catálogo
 * marcados com ★, guardados no celular e listados no
 * Assistir. Lógica pura/testável; a tela só desenha.
 */
public final class Favorites {
    private Favorites() {}

    public static final String KEY = "favorites";
    public static final int MAX_ITEMS = 100;

    public static final class Item {
        /** "youtube" ou "catalogo". */
        public final String kind;
        /** videoId, ou nome normalizado do título. */
        public final String key;
        public final String title;
        public final String subtitle;
        /** Serviço preferido do catálogo (pode ser vazio). */
        public final String service;

        public Item(String kind, String key, String title,
                    String subtitle, String service) {
            this.kind = kind == null ? "" : kind;
            this.key = key == null ? "" : key;
            this.title = title == null ? "" : title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.service = service == null ? "" : service;
        }

        public boolean isVideo() { return "youtube".equals(kind); }
    }

    public static Item video(YouTubePlay.VideoResult video) {
        return new Item("youtube", video.videoId, video.title,
                video.subtitle(), "");
    }

    public static Item catalog(Catalog.Title title) {
        String service = title.services.isEmpty()
                ? "" : title.services.get(0);
        return new Item("catalogo", normalize(title.name),
                title.name, title.metaLine(), service);
    }

    static String normalize(String name) {
        return name == null ? ""
                : name.trim().toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean contains(List<Item> items, Item item) {
        if (items == null || item == null) return false;
        for (Item it : items) {
            if (it.kind.equals(item.kind)
                    && it.key.equals(item.key)) return true;
        }
        return false;
    }

    /** Alterna: devolve true se entrou, false se saiu. */
    public static boolean toggle(List<Item> items, Item item) {
        if (contains(items, item)) {
            items.removeIf(it -> it.kind.equals(item.kind)
                    && it.key.equals(item.key));
            return false;
        }
        items.add(0, item);
        while (items.size() > MAX_ITEMS) {
            items.remove(items.size() - 1);
        }
        return true;
    }

    public static String encode(List<Item> items) {
        StringBuilder sb = new StringBuilder();
        if (items != null) {
            for (Item it : items) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(esc(it.kind)).append('\t')
                        .append(esc(it.key)).append('\t')
                        .append(esc(it.title)).append('\t')
                        .append(esc(it.subtitle)).append('\t')
                        .append(esc(it.service));
            }
        }
        return sb.toString();
    }

    public static List<Item> decode(String raw) {
        List<Item> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 3 || unesc(f[1]).isEmpty()) continue;
            out.add(new Item(unesc(f[0]), unesc(f[1]),
                    unesc(f[2]),
                    f.length > 3 ? unesc(f[3]) : "",
                    f.length > 4 ? unesc(f[4]) : ""));
        }
        return out;
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\t", " ")
                .replace("\n", " ");
    }

    private static String unesc(String s) {
        return s.replace("\\\\", "\\");
    }
}
