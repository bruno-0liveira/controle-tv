package com.bruno.controletv.profile;

import com.bruno.controletv.catalog.Catalog;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Características declaradas no Perfil (v3.1, pedido do Bruno:
 * "perfil para que o usuário coloque as suas características
 * de tipo de filmes e vídeos no YouTube etc"). Alimenta na
 * hora o ranking heurístico, o "Para você" e as sugestões de
 * busca. Lógica pura/testável; guardado só no celular.
 */
public final class DeclaredPrefs {
    public static final String KEY = "declared_prefs";

    public static final String[] YOUTUBE_TYPES = {
            "desenho/animação", "música", "esporte", "notícias",
            "gameplay", "culinária", "tecnologia", "humor",
            "filmes e séries", "educação", "natureza",
            "ao vivo"};
    public static final String[] SERVICES = {
            "Netflix", "Prime Video", "HBO Max", "YouTube",
            "Disney+", "Globoplay", "Spotify", "Plex"};
    public static final String[] LANGUAGES = {
            "dublado", "legendado", "tanto faz"};
    public static final String[] AUDIENCES = {
            "família/crianças", "livre", "adulto"};
    public static final String[] DURATIONS = {
            "curtos", "médios", "longos", "tanto faz"};

    public final Set<String> genres = new LinkedHashSet<>();
    public final Set<String> youtubeTypes = new LinkedHashSet<>();
    public final Set<String> services = new LinkedHashSet<>();
    public String language = "";
    public String audience = "";
    public String duration = "";
    public final List<String> tags = new ArrayList<>();

    public boolean isEmpty() {
        return genres.isEmpty() && youtubeTypes.isEmpty()
                && services.isEmpty() && language.isEmpty()
                && audience.isEmpty() && duration.isEmpty()
                && tags.isEmpty();
    }

    /** Alterna num conjunto; devolve se ficou marcado. */
    public static boolean toggle(Set<String> set, String value) {
        if (set.contains(value)) {
            set.remove(value);
            return false;
        }
        set.add(value);
        return true;
    }

    public void setTags(String raw) {
        tags.clear();
        if (raw == null) return;
        for (String part : raw.split("[,;]")) {
            String tag = part.trim().toLowerCase(Locale.ROOT);
            if (!tag.isEmpty() && !tags.contains(tag)
                    && tags.size() < 20) {
                tags.add(tag);
            }
        }
    }

    public String tagsText() {
        return String.join(", ", tags);
    }

    /**
     * Peso declarado de um título do catálogo: gênero e
     * serviço preferidos, temas livres, família e idioma.
     */
    public double score(Catalog.Title title) {
        if (title == null) return 0;
        double score = 0;
        for (String genre : title.genres) {
            if (genres.contains(genre.toLowerCase(Locale.ROOT))) {
                score += 3.0;
            }
        }
        for (String service : title.services) {
            if (services.contains(service)) score += 2.0;
        }
        String haystack = (title.name + " " + title.overview)
                .toLowerCase(Locale.ROOT);
        for (String tag : tags) {
            if (haystack.contains(tag)) score += 2.5;
        }
        if ("família/crianças".equals(audience)) {
            for (String genre : title.genres) {
                String g = genre.toLowerCase(Locale.ROOT);
                if (g.contains("família") || g.contains("animação")) {
                    score += 2.0;
                }
                if (g.contains("terror") || g.contains("crime")) {
                    score -= 3.0;
                }
            }
        }
        return score;
    }

    /** Peso declarado de um vídeo (tipo + temas no título). */
    public double videoScore(String videoTitle) {
        if (videoTitle == null) return 0;
        String haystack = videoTitle.toLowerCase(Locale.ROOT);
        double score = 0;
        for (String type : youtubeTypes) {
            for (String word : type.split("[/ ]")) {
                if (word.length() > 3 && haystack.contains(word)) {
                    score += 2.0;
                    break;
                }
            }
        }
        for (String tag : tags) {
            if (haystack.contains(tag)) score += 2.5;
        }
        if ("dublado".equals(language)
                && (haystack.contains("dublado")
                        || haystack.contains("em português"))) {
            score += 1.5;
        }
        return score;
    }

    /** Sugestões de busca a partir do perfil declarado. */
    public List<String> searchSuggestions() {
        List<String> out = new ArrayList<>();
        out.addAll(tags);
        for (String type : youtubeTypes) {
            String suggestion = type.replace("/", " ");
            if ("dublado".equals(language)) {
                suggestion += " dublado";
            }
            out.add(suggestion);
        }
        for (String genre : genres) {
            out.add("filme de " + genre);
        }
        return out.size() > 8 ? out.subList(0, 8) : out;
    }

    // ---- Persistência (linhas chave=valor, listas por |) ----

    public String encode() {
        StringBuilder sb = new StringBuilder();
        line(sb, "genres", join(genres));
        line(sb, "youtube", join(youtubeTypes));
        line(sb, "services", join(services));
        line(sb, "language", language);
        line(sb, "audience", audience);
        line(sb, "duration", duration);
        line(sb, "tags", join(tags));
        return sb.toString();
    }

    public static DeclaredPrefs decode(String raw) {
        DeclaredPrefs prefs = new DeclaredPrefs();
        if (raw == null || raw.isEmpty()) return prefs;
        for (String row : raw.split("\n")) {
            int eq = row.indexOf('=');
            if (eq < 0) continue;
            String key = row.substring(0, eq);
            String value = row.substring(eq + 1);
            switch (key) {
                case "genres": splitInto(value, prefs.genres); break;
                case "youtube":
                    splitInto(value, prefs.youtubeTypes); break;
                case "services":
                    splitInto(value, prefs.services); break;
                case "language": prefs.language = value; break;
                case "audience": prefs.audience = value; break;
                case "duration": prefs.duration = value; break;
                case "tags":
                    for (String tag : value.split("\\|")) {
                        if (!tag.isEmpty()) prefs.tags.add(tag);
                    }
                    break;
                default: break;
            }
        }
        return prefs;
    }

    private static void line(StringBuilder sb, String key,
                             String value) {
        if (sb.length() > 0) sb.append('\n');
        sb.append(key).append('=').append(value);
    }

    private static String join(Iterable<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (sb.length() > 0) sb.append('|');
            sb.append(value.replace("|", " ").replace("\n", " "));
        }
        return sb.toString();
    }

    private static void splitInto(String value, Set<String> set) {
        for (String part : value.split("\\|")) {
            if (!part.isEmpty()) set.add(part);
        }
    }
}
