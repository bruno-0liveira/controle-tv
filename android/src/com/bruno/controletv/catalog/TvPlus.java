package com.bruno.controletv.catalog;

import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Samsung TV Plus (v3.10.0): canais gratuitos da Samsung
 * navegáveis pelo celular e abertos na TV.
 *
 * Abertura: appId conhecido "TVPLUS" (sem inventar código
 * numérico) — GET/POST {@code /api/v2/applications/TVPLUS}
 * e, como reserva, {@code ed.apps.launch} pelo WebSocket.
 * Sintonia: teclas numéricas + OK depois que o TV Plus
 * abre; a TV não confirma o canal sintonizado pela API,
 * então o aplicativo não afirma sintonia sem evidência.
 *
 * Lista de canais: curada inicial do Brasil (nomes/números
 * de levantamentos públicos e do Samsung Newsroom Brasil,
 * dez/2026), claramente rotulada como inicial — canais e
 * numeração variam por região/modelo e mudam com o tempo;
 * sem grade/programação ao vivo (sem fonte oficial
 * estável, não prometemos). Favoritos persistem.
 *
 * Lógica pura, testável na JVM.
 */
public final class TvPlus {
    private TvPlus() {}

    public static final String APP_ID = "TVPLUS";
    public static final String APP_NAME = "Samsung TV Plus";
    public static final String KEY_FAVORITES =
            "tvplus_favorites";
    public static final String KEY_AUTO_TUNE =
            "tvplus_auto_tune";

    public static final class Channel {
        public final String name;
        public final int number;
        public final String category;

        Channel(String name, int number, String category) {
            this.name = name;
            this.number = number;
            this.category = category;
        }

        public String label() {
            return number + " · " + name;
        }
    }

    /** Lista curada inicial (Brasil). */
    public static List<Channel> channels() {
        List<Channel> c = new ArrayList<>();
        add(c, "Record News", 2038, "Notícias");
        add(c, "SBT News", 2039, "Notícias");
        add(c, "Jovem Pan News", 2040, "Notícias");
        add(c, "CNN Brasil", 2042, "Notícias");
        add(c, "BandNews FM", 2043, "Notícias");
        add(c, "Canal UOL", 2061, "Notícias");
        add(c, "Bloomberg TV", 2073, "Notícias");
        add(c, "Cultura FAST", 2075, "Locais");
        add(c, "BR IN TV", 2082, "Locais");
        add(c, "Reis", 2087, "Novelas");
        add(c, "MasterChef Brasil", 2097, "Reality");
        add(c, "Receitas Fast", 2168, "Estilo de vida");
        add(c, "Tastemade", 2170, "Gastronomia");
        add(c, "BABY SHARK TV", 2242, "Infantil");
        add(c, "Omelete TV", 2291, "Cultura pop");
        add(c, "Canal Like!", 2294, "Cultura pop");
        add(c, "DiaTV", 2299, "Cultura pop");
        add(c, "LinkTV", 2300, "Cultura pop");
        add(c, "Caras TV", 2301, "Cultura pop");
        add(c, "Letterman TV", 2304, "Entretenimento");
        add(c, "Podpah", 2305, "Cultura pop");
        add(c, "TV Flow", 2306, "Cultura pop");
        add(c, "Canal GOAT", 2311, "Esportes");
        add(c, "Barça 24H", 2318, "Esportes");
        add(c, "Acelerados", 2336, "Esportes");
        add(c, "Eleven", 2436, "Música");
        add(c, "PortaTV", 2460, "Humor");
        add(c, "Manual do Mundo", 2510, "Documentários");
        add(c, "Mark Rober", 2512, "Documentários");
        add(c, "Canal do Artesanato", 2516, "Criar & Fazer");
        add(c, "Assombrações", 2527, "Documentários");
        add(c, "The Chosen", 2553, "Séries");
        add(c, "Adrenalina Pura TV", 2646, "Filmes");
        add(c, "MovieSphere by Lionsgate", 2733, "Filmes");
        add(c, "Cine Pipoca", 2734, "Filmes");
        return c;
    }

    private static void add(List<Channel> c, String name,
                            int number, String category) {
        c.add(new Channel(name, number, category));
    }

    public static Channel byNumber(int number) {
        for (Channel channel : channels()) {
            if (channel.number == number) return channel;
        }
        return null;
    }

    /** Busca por nome/categoria/número, sem acento. */
    public static List<Channel> filter(String query) {
        List<Channel> out = new ArrayList<>();
        String q = TvApps.normalize(query);
        for (Channel channel : channels()) {
            if (q.isEmpty()
                    || TvApps.normalize(channel.name)
                            .contains(q)
                    || TvApps.normalize(channel.category)
                            .contains(q)
                    || String.valueOf(channel.number)
                            .contains(q)) {
                out.add(channel);
            }
        }
        return out;
    }

    /** Favoritos primeiro, depois o resto na ordem da lista. */
    public static List<Channel> favoritesFirst(
            List<Channel> channels, Set<String> favoriteIds) {
        List<Channel> out = new ArrayList<>();
        if (channels == null) return out;
        if (favoriteIds != null) {
            for (Channel channel : channels) {
                if (favoriteIds.contains(
                        String.valueOf(channel.number))) {
                    out.add(channel);
                }
            }
        }
        for (Channel channel : channels) {
            if (!out.contains(channel)) out.add(channel);
        }
        return out;
    }

    /** Teclas p/ sintonizar: dígitos + OK. */
    public static List<String> tuneKeys(int number) {
        List<String> keys = new ArrayList<>();
        if (number <= 0) return keys;
        for (char digit : String.valueOf(number).toCharArray()) {
            keys.add("KEY_" + digit);
        }
        keys.add("KEY_ENTER");
        return keys;
    }

    public static final String LIMITS_TEXT =
            "Lista inicial curada de canais do Samsung TV"
            + " Plus no Brasil: canais e numeração variam por"
            + " região/modelo e mudam com o tempo, e não há"
            + " grade ao vivo aqui. Tocar num canal abre o"
            + " TV Plus na TV e tenta sintonizar pelo número;"
            + " se não cair no canal, selecione na tela da"
            + " TV (a TV não confirma a sintonia para o"
            + " aplicativo).";
}
