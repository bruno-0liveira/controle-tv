package com.bruno.controletv.profile;

import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Novidades do perfil (v3.3): da lista fresca do catálogo, só
 * o que é NOVO (nunca visto numa checagem anterior) e combina
 * com o gosto declarado/aprendido acima do limiar vira aviso.
 * Primeira checagem só semeia os vistos (sem spam do catálogo
 * inteiro). Sem chave TMDB não há novidade de verdade — quem
 * chama não avisa a partir do catálogo inicial fixo.
 * Lógica pura, testável na JVM.
 */
public final class ProfileNews {
    private ProfileNews() {}

    public static final String KEY_ENABLED = "profile_news_enabled";
    public static final String KEY_SEEN = "profile_news_seen";
    public static final String KEY_LAST_CHECK = "profile_news_last";
    /** Pontuação mínima (Recommender + declarado) p/ avisar. */
    public static final double THRESHOLD = 8.0;
    public static final int MAX_NOTIFY = 3;
    public static final int MAX_SEEN = 600;
    public static final long CHECK_INTERVAL_MS =
            24L * 60 * 60 * 1000;

    /** Identidade estável do título entre checagens. */
    public static String keyOf(Catalog.Title title) {
        if (title == null) return "";
        if (title.tmdbId > 0) {
            return "tmdb:" + title.mediaType + ":" + title.tmdbId;
        }
        return "nome:" + TvApps.normalize(title.name)
                + ":" + title.year;
    }

    public static Set<String> decodeSeen(String raw) {
        Set<String> out = new HashSet<>();
        if (raw != null) {
            for (String k : raw.split("\n")) {
                if (!k.trim().isEmpty()) out.add(k.trim());
            }
        }
        return out;
    }

    public static String encodeSeen(Set<String> seen) {
        List<String> keys = new ArrayList<>(seen);
        keys.sort(String::compareTo);
        while (keys.size() > MAX_SEEN) keys.remove(0);
        return String.join("\n", keys);
    }

    /**
     * Seleciona novidades p/ avisar e já marca TODOS os títulos
     * da checagem como vistos (mesmo os abaixo do limiar: se
     * não avisou agora, não avisa depois só porque o gosto
     * mudou um pouco). firstCheck=true só semeia, sem avisar.
     */
    public static List<Catalog.Title> selectNew(
            List<Catalog.Title> fresh, Set<String> seen,
            ToDoubleFunction<Catalog.Title> score,
            boolean firstCheck) {
        List<Catalog.Title> out = new ArrayList<>();
        if (fresh == null) return out;
        List<Catalog.Title> candidates = new ArrayList<>();
        Set<String> inBatch = new HashSet<>();
        for (Catalog.Title title : fresh) {
            String key = keyOf(title);
            if (key.isEmpty() || !inBatch.add(key)) continue;
            boolean isNew = !seen.contains(key);
            seen.add(key);
            if (isNew && !firstCheck
                    && score.applyAsDouble(title) >= THRESHOLD) {
                candidates.add(title);
            }
        }
        candidates.sort((a, b) -> Double.compare(
                score.applyAsDouble(b), score.applyAsDouble(a)));
        for (Catalog.Title title : candidates) {
            if (out.size() >= MAX_NOTIFY) break;
            out.add(title);
        }
        return out;
    }

    /** Já passou o intervalo desde a última checagem? */
    public static boolean due(long lastCheckMs, long nowMs) {
        return lastCheckMs <= 0
                || nowMs - lastCheckMs >= CHECK_INTERVAL_MS;
    }
}
