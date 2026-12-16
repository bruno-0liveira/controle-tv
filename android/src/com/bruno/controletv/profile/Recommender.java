package com.bruno.controletv.profile;

import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Inteligência heurística de recomendações (v2.5, pedido do
 * Bruno: "algo inteligente que tenha um estilo inteligência
 * artificial heurística, que vai acompanhando um estilo, um tipo
 * de filme que o usuário gosta de assistir, e vai indicando ou
 * sugerindo filmes por meio dos aplicativos ou seus catálogos").
 *
 * Honesto: não é ML nem IA na nuvem — é um motor de regras com
 * pesos, 100% neste aparelho, que aprende do uso registrado
 * localmente (Profile) e explica cada sugestão em pt-BR.
 * Sinais: gênero, palavras/temas, serviço, década, nota, filme
 * vs série, animação/família, "em português/dublado", horário.
 * Tocar/abrir pesa mais que buscar; sinal antigo perde força
 * (meia-vida ~30 dias); "não é pra mim"/"já assisti" ensinam
 * ao contrário. Lógica pura, testável na JVM.
 */
public final class Recommender {
    private Recommender() {}

    public static final double HALF_LIFE_DAYS = 30.0;
    public static final String[] TASTE_GENRES = {
            "ação e aventura", "animação", "comédia", "crime",
            "drama", "família", "ficção científica",
            "ficção e fantasia", "mistério", "romance",
            "suspense", "terror"};

    /** Vetor de gosto aprendido dos eventos + escolhas rápidas. */
    public static final class Taste {
        public final Map<String, Double> genres = new HashMap<>();
        public final Map<String, Double> keywords = new HashMap<>();
        public final Map<String, Double> services = new HashMap<>();
        public final Map<String, Double> decades = new HashMap<>();
        public final Map<String, Double> types = new HashMap<>();
        public final Set<String> dismissed = new HashSet<>();
        public final Set<String> watched = new HashSet<>();
        public double portuguese;   // sinal "em português/dublado"
        public double ratingSum;
        public double ratingWeight;
        public int peakHour = -1;
        public boolean hasSignals;

        public double avgRating() {
            return ratingWeight > 0 ? ratingSum / ratingWeight : -1;
        }

        public String topService() {
            String best = null;
            double bestW = 0;
            for (Map.Entry<String, Double> e : services.entrySet()) {
                if (e.getValue() > bestW) {
                    bestW = e.getValue();
                    best = e.getKey();
                }
            }
            return best;
        }

        /** "Seu estilo: ficção científica, animação, ..." */
        public List<String> styleLabels(int limit) {
            List<Map.Entry<String, Double>> sorted =
                    new ArrayList<>(genres.entrySet());
            sorted.removeIf(e -> e.getValue() <= 0);
            sorted.sort((a, b) -> Double.compare(
                    b.getValue(), a.getValue()));
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, Double> e : sorted) {
                if (out.size() >= limit) break;
                out.add(e.getKey());
            }
            return out;
        }
    }

    /** Peso do sinal pelo tipo de uso (tocar > abrir > buscar). */
    public static double signalWeight(String type) {
        if (type == null) return 1;
        switch (type) {
            case "gostei": return 6;
            case "tocar": return 5;
            case "abrir": return 4;
            case "youtube": return 3;
            case "catalogo": return 3;
            case "busca": return 2;
            case "ja_assisti": return -3;
            case "nao_interesse": return -6;
            default: return 1;
        }
    }

    /** Decaimento por recência: meia-vida de ~30 dias. */
    public static double decay(long atMs, long nowMs) {
        double days = Math.max(0, nowMs - atMs) / (double) Profile.DAY_MS;
        return Math.pow(0.5, days / HALF_LIFE_DAYS);
    }

    private static void bump(Map<String, Double> map, String key,
                             double weight) {
        if (key == null || key.trim().isEmpty()) return;
        map.merge(key.trim(), weight, Double::sum);
    }

    private static List<String> wordsOf(String text) {
        List<String> out = new ArrayList<>();
        for (String w : TvApps.normalize(text == null ? "" : text)
                .split(" ")) {
            if (w.length() >= 4) out.add(w);
        }
        return out;
    }

    /**
     * Aprende o gosto: eventos locais + gêneros escolhidos no
     * seletor rápido ("do que você gosta?"). Histórico existente
     * (buscas/vídeos) entra como evento — nada é assumido além do
     * que está registrado no aparelho.
     */
    public static Taste learn(List<Profile.Event> events,
                              List<String> tastePicks, long nowMs) {
        Taste taste = new Taste();
        int[] hours = new int[24];
        Calendar cal = Calendar.getInstance();
        if (tastePicks != null) {
            for (String g : tastePicks) {
                bump(taste.genres, g, 4);
                taste.hasSignals = true;
            }
        }
        if (events != null) {
            for (Profile.Event e : events) {
                double w = signalWeight(e.type) * decay(e.atMs, nowMs);
                if (w != 0) taste.hasSignals = true;
                bump(taste.services, e.service, w);
                for (String g : e.genre.split(",")) {
                    bump(taste.genres, g, w);
                }
                for (String word : wordsOf(e.title)) {
                    bump(taste.keywords, word, w * 0.6);
                }
                String title = TvApps.normalize(e.title);
                if (title.contains("portugues")
                        || title.contains("dublado")) {
                    taste.portuguese += w;
                }
                if (w > 0) {
                    cal.setTimeInMillis(e.atMs);
                    hours[cal.get(Calendar.HOUR_OF_DAY)]++;
                }
                String key = TvApps.normalize(e.title);
                if ("nao_interesse".equals(e.type)) {
                    taste.dismissed.add(key);
                }
                if ("ja_assisti".equals(e.type)) {
                    taste.watched.add(key);
                }
            }
        }
        int best = 0;
        for (int h = 0; h < 24; h++) {
            if (hours[h] > best) {
                best = hours[h];
                taste.peakHour = h;
            }
        }
        return taste;
    }

    /** Características declaradas pesam forte e na hora. */
    public static Taste withDeclared(Taste taste,
                                     DeclaredPrefs declared) {
        if (declared == null) return taste;
        for (String genre : declared.genres) {
            taste.genres.merge(genre, 4.0, Double::sum);
        }
        for (String service : declared.services) {
            taste.services.merge(service, 3.0, Double::sum);
        }
        for (String tag : declared.tags) {
            taste.keywords.merge(tag, 3.0, Double::sum);
        }
        if ("dublado".equals(declared.language)) {
            taste.portuguese += 3.0;
        }
        if (!declared.isEmpty()) taste.hasSignals = true;
        return taste;
    }

    /** Pontuação de um título para este gosto (maior = melhor). */
    public static double score(Catalog.Title t, Taste taste,
                               int currentYear) {
        double s = 0;
        for (String g : t.genres) {
            s += taste.genres.getOrDefault(g, 0.0) * 2.0;
        }
        for (String k : t.keywords) {
            s += taste.keywords.getOrDefault(
                    TvApps.normalize(k), 0.0) * 1.5;
        }
        for (String word : wordsOf(t.name)) {
            s += taste.keywords.getOrDefault(word, 0.0);
        }
        for (String svc : t.services) {
            s += taste.services.getOrDefault(svc, 0.0) * 0.8;
        }
        if (!t.mediaType.isEmpty()) {
            s += taste.types.getOrDefault(t.mediaType, 0.0);
        }
        if (t.year.length() >= 3) {
            String decade = t.year.substring(0, 3) + "0";
            s += taste.decades.getOrDefault(decade, 0.0) * 0.5;
            try {
                int year = Integer.parseInt(t.year);
                if (year >= currentYear - 1) s += 1.5; // novidade
            } catch (NumberFormatException ignored) {}
        }
        if (t.rating > 0) {
            s += t.rating * 0.6;
            double avg = taste.avgRating();
            if (avg > 0) s -= Math.abs(t.rating - avg) * 0.3;
        }
        return s;
    }

    private static String franchiseKey(Catalog.Title t) {
        String n = TvApps.normalize(t.name);
        int cut = n.indexOf(':');
        if (cut > 0) n = n.substring(0, cut);
        String[] parts = n.split(" ");
        return parts.length == 0 ? n : parts[0];
    }

    /**
     * Ranking "Para você" com diversidade: não inunda a fileira
     * com a mesma franquia/gênero/serviço; fora o que ele marcou
     * "não é pra mim" ou "já assisti".
     */
    public static List<Catalog.Title> rank(
            List<Catalog.Title> candidates, Taste taste, int limit,
            int currentYear) {
        List<Catalog.Title> pool = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Catalog.Title t : candidates) {
            String key = TvApps.normalize(t.name);
            if (taste.dismissed.contains(key)
                    || taste.watched.contains(key)) {
                continue;
            }
            if (seen.add(key)) pool.add(t);
        }
        List<Catalog.Title> out = new ArrayList<>();
        Map<String, Integer> genreCount = new HashMap<>();
        Map<String, Integer> serviceCount = new HashMap<>();
        Set<String> franchises = new HashSet<>();
        while (!pool.isEmpty() && out.size() < limit) {
            Catalog.Title best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            for (Catalog.Title t : pool) {
                double s = score(t, taste, currentYear);
                if (franchises.contains(franchiseKey(t))) s -= 8;
                for (String g : t.genres) {
                    s -= genreCount.getOrDefault(g, 0) * 2.5;
                }
                for (String svc : t.services) {
                    s -= serviceCount.getOrDefault(svc, 0) * 0.8;
                }
                if (s > bestScore) {
                    bestScore = s;
                    best = t;
                }
            }
            pool.remove(best);
            out.add(best);
            franchises.add(franchiseKey(best));
            for (String g : best.genres) {
                genreCount.merge(g, 1, Integer::sum);
            }
            for (String svc : best.services) {
                serviceCount.merge(svc, 1, Integer::sum);
            }
        }
        return out;
    }

    /**
     * Por que sugerimos: selos em pt-BR ("Porque você procura
     * ficção científica", "Parecido com Matrix", "Novidade no
     * HBO Max, seu serviço mais usado").
     */
    public static List<String> explain(Catalog.Title t, Taste taste,
                                       List<Profile.Event> events,
                                       int currentYear) {
        List<String> reasons = new ArrayList<>();
        // Gênero mais forte em comum.
        String bestGenre = null;
        double bestW = 1.5;
        for (String g : t.genres) {
            double w = taste.genres.getOrDefault(g, 0.0);
            if (w > bestW) {
                bestW = w;
                bestGenre = g;
            }
        }
        if (bestGenre != null) {
            reasons.add("Porque você procura " + bestGenre);
        }
        // Parecido com algo que ele buscou/viu (gênero/palavra).
        if (events != null) {
            for (int i = events.size() - 1; i >= 0; i--) {
                Profile.Event e = events.get(i);
                if (signalWeight(e.type) <= 0
                        || e.title.trim().isEmpty()
                        || TvApps.normalize(e.title)
                                .equals(TvApps.normalize(t.name))) {
                    continue;
                }
                boolean similar = false;
                for (String g : e.genre.split(",")) {
                    if (t.genres.contains(g.trim())) similar = true;
                }
                if (!similar) {
                    for (String w : wordsOf(e.title)) {
                        if (TvApps.normalize(t.name).contains(w)) {
                            similar = true;
                        }
                    }
                }
                if (similar) {
                    reasons.add("Parecido com " + e.title.trim());
                    break;
                }
            }
        }
        // Novidade no serviço mais usado.
        boolean novelty = false;
        try {
            novelty = Integer.parseInt(t.year) >= currentYear - 1;
        } catch (Exception ignored) {}
        String top = taste.topService();
        for (String svc : t.services) {
            if (svc.equals(top)) {
                reasons.add((novelty ? "Novidade no " : "No ")
                        + svc + ", seu serviço mais usado");
                break;
            }
        }
        if (reasons.isEmpty()) {
            reasons.add(novelty ? "Novidade para conhecer"
                    : "Popular para conhecer");
        }
        return reasons.size() > 2 ? reasons.subList(0, 2) : reasons;
    }
}
