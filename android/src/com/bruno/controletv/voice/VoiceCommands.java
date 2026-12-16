package com.bruno.controletv.voice;

import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.domain.Cinema;
import com.bruno.controletv.catalog.ContentSearch;
import com.bruno.controletv.devices.cast.CastProtocol;
import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.List;

/**
 * Comandos de voz em pt-BR (v1.5): lógica pura, testável na JVM.
 * O Bruno toca no microfone, fala ("abrir Netflix", "fechar tudo
 * menos Netflix", "aumentar o volume"…) e o parser transforma o
 * texto reconhecido num comando. Comparação sem acento/caixa e com
 * apelidos do jeito que o reconhecimento costuma transcrever
 * ("iu tiubi", "êitch bi ou", "disney plus"…).
 *
 * Push-to-talk apenas: nada de escuta contínua/palavra de ativação
 * nesta versão.
 */
public final class VoiceCommands {
    private VoiceCommands() {}

    public enum Type {
        LAUNCH, CLOSE_APP, CLOSE_OTHERS, INSTALL, UNINSTALL,
        VOLUME_UP, VOLUME_DOWN, MUTE,
        CHANNEL_UP, CHANNEL_DOWN, CHANNEL_NUMBER,
        KEY, POWER_OFF, POWER_ON, SEARCH_TEXT, PLAY_YOUTUBE,
        REMINDER, UNKNOWN,
        // v1.7: Chromecast clássico (sem controle)
        CAST_PLAY_YOUTUBE, CAST_LAUNCH_YOUTUBE, CAST_PLAY, CAST_PAUSE,
        CAST_STOP, CAST_VOLUME_UP, CAST_VOLUME_DOWN, CAST_MUTE,
        // v1.9: aplicativo de streaming do celular (abre + orienta Cast)
        PHONE_APP,
        // v2.1: buscar título num serviço ("assistir Duna no HBO Max")
        CONTENT_SEARCH,
        // v2.2: "tem algum lugar para assistir X?" — sem serviço
        // citado: abre Buscar filme/série com o título preenchido
        // para o Bruno escolher o serviço (não vai pro YouTube).
        WHERE_TO_WATCH,
        // v2.4: barra de progresso do Chromecast ("voltar do
        // início", "avançar 30 segundos", "ir para o meio/fim");
        // text = start|middle|end|+N|-N (segundos).
        CAST_SEEK,
        // v2.5: catálogo dos streamings ("abrir catálogo da
        // Netflix", "mostrar filmes do HBO Max"); appName = serviço
        // filtrado ou null (todos).
        OPEN_CATALOG,
        // v3.3: modo cinema + sleep timer (number = minutos,
        // 0 = cancelar o timer)
        CINEMA, SLEEP_TIMER,
        // v3.4.1: "acelera a propaganda" (tenta 10x no Chromecast)
        CAST_AD_SPEED
    }

    public static final class Command {
        public final Type type;
        public final String appName;   // nome bonito, ou null
        public final String appId;     // appId conhecido, ou null
        public final String key;       // tecla Samsung (Type.KEY)
        public final int count;        // repetições (volume/canal)
        public final int number;       // número do canal
        public final String text;      // texto da busca
        public final String description;

        Command(Type type, String appName, String appId, String key,
                int count, int number, String text, String description) {
            this.type = type;
            this.appName = appName;
            this.appId = appId;
            this.key = key;
            this.count = count;
            this.number = number;
            this.text = text;
            this.description = description;
        }
    }

    public static final class AppAlias {
        public final String name;
        public final String appId;
        final String[] aliases;
        AppAlias(String name, String appId, String... aliases) {
            this.name = name;
            this.appId = appId;
            this.aliases = aliases;
        }
    }

    // IDs confirmados na BU8000 (4 primeiros) + catálogo conhecido.
    private static final List<AppAlias> APPS = new ArrayList<>();
    static {
        APPS.add(new AppAlias("Netflix", TvApps.NETFLIX_ID, "netflix", "net flix"));
        APPS.add(new AppAlias("YouTube", TvApps.YOUTUBE_ID,
                "youtube", "you tube", "iu tiubi", "iu tubi", "iutubi"));
        APPS.add(new AppAlias("Prime Video", TvApps.PRIME_VIDEO_ID,
                "prime video", "prime", "amazon prime", "amazon"));
        APPS.add(new AppAlias("HBO Max", TvApps.HBO_MAX_ID,
                "hbo max", "hbo", "max", "eitch bi ou", "h b o"));
        APPS.add(new AppAlias("Disney+", "3201901017640",
                "disney plus", "disney+", "disney", "disnei"));
        APPS.add(new AppAlias("Spotify", "3201606009684", "spotify", "spotifai"));
        APPS.add(new AppAlias("Globoplay", "3201908019022",
                "globoplay", "globo play", "globo"));
        APPS.add(new AppAlias("Paramount+", "3201710014981",
                "paramount plus", "paramount+", "paramount"));
        APPS.add(new AppAlias("Apple TV", "3201807016597",
                "apple tv", "apple", "eipou"));
        APPS.add(new AppAlias("DAZN", "3201806016390", "dazn", "dazon"));
        APPS.add(new AppAlias("Plex", "3201512006963", "plex"));
        APPS.add(new AppAlias("Jellyfin", TvApps.JELLYFIN_ID,
                "jellyfin", "jeli fin", "jelifin"));
        APPS.add(new AppAlias("Samsung TV Plus", "TVPLUS",
                "samsung tv plus", "tv plus", "tv pulse",
                "pulse"));
        APPS.add(new AppAlias("Deezer", "121299000101", "deezer", "dizer"));
        APPS.add(new AppAlias("Telecine", "3201604009182", "telecine"));
        APPS.add(new AppAlias("Discovery+", "3201803015944",
                "discovery plus", "discovery"));
    }

    /** Exemplos mostrados quando o comando não é reconhecido. */
    public static final String EXAMPLES =
            "Exemplos: \"abrir Netflix\" · \"fechar YouTube\" · "
            + "\"fechar tudo menos Netflix\" · \"aumentar o volume\" · "
            + "\"diminuir o volume\" · \"mudo\" · \"canal mais\" · "
            + "\"instalar Spotify\" · \"desinstalar Disney\" · "
            + "\"início\" · \"voltar\" · \"pausar\" · \"buscar globoplay\" · "
            + "\"assistir <vídeo> no YouTube\" · \"quero ver <vídeo>\" · "
            + "\"toca <música>\" · "
            + "\"assistir <vídeo> no Chromecast\" · "
            + "\"pausar o Chromecast\" · \"parar o Chromecast\" · "
            + "\"abrir HBO Max\" (no aparelho selecionado) · "
            + "\"abrir HBO Max na TV\" · "
            + "\"abrir HBO Max no Chromecast\" · "
            + "\"assistir filme no HBO Max\" · "
            + "\"assistir Duna no HBO Max\" · "
            + "\"procurar Matrix na Netflix\" · "
            + "\"abre o Netflix e coloca Matrix\" · "
            + "\"verifica se tem Matrix no Netflix\" · "
            + "\"tem algum lugar para assistir Matrix?\" · "
            + "\"voltar do início\" · \"avançar 30 segundos\" · "
            + "\"voltar 10 segundos\" · \"ir para o meio\" · "
            + "\"ir para o fim\" · "
            + "\"My Little Pony\" (só o título) · "
            + "\"buscar My Little Pony\" · "
            + "\"abrir vídeos do My Little Pony em português\" · "
            + "\"abrir catálogo da Netflix\" · \"modo cinema\" · "
            + "\"desliga em 30 minutos\" · "
            + "\"mostrar filmes do HBO Max\" · "
            + "\"me lembra do jogo amanhã às 21h\" · "
            + "\"acelera a propaganda\"";

    /** Normaliza para comparar: sem acento/caixa/pontuação, espaços únicos. */
    public static String norm(String s) {
        String n = TvApps.normalize(s == null ? "" : s);
        n = n.replaceAll("[^a-z0-9+ ]", " ").replaceAll(" +", " ").trim();
        return n;
    }

    /** App citado no texto (apelido mais longo ganha), ou null. */
    public static AppAlias findApp(String normalized) {
        String padded = " " + normalized + " ";
        AppAlias best = null;
        int bestLen = -1;
        for (AppAlias app : APPS) {
            for (String alias : app.aliases) {
                String a = norm(alias);
                if (a.length() > bestLen && padded.contains(" " + a + " ")) {
                    best = app;
                    bestLen = a.length();
                }
            }
        }
        return best;
    }

    private static boolean has(String n, String... phrases) {
        String padded = " " + n + " ";
        for (String p : phrases) {
            if (padded.contains(" " + norm(p) + " ")) return true;
        }
        return false;
    }

    /**
     * Enchimento no começo da frase falada (v1.8, frases reais do
     * Bruno): "mudei de ideia quero ver My Little Pony" tem que virar
     * "quero ver my little pony". Repetível: "agora, por favor, ...".
     */
    static String stripLeadingFiller(String n) {
        String[] fillers = {"mudei de ideia", "mudando de ideia",
                "por favor", "agora", "entao", "olha", "bom", "ai", "e"};
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String f : fillers) {
                String fn = norm(f);
                if (n.equals(fn)) return "";
                if (n.startsWith(fn + " ")) {
                    n = n.substring(fn.length() + 1).trim();
                    changed = true;
                }
            }
        }
        return n;
    }

    /** Número falado/digitado no texto (um..dez, dígitos), ou -1. */
    static int spokenNumber(String n) {
        String[] words = {"um", "dois", "tres", "quatro", "cinco",
                "seis", "sete", "oito", "nove", "dez"};
        for (String token : n.split(" ")) {
            if (token.matches("\\d{1,4}")) {
                try { return Integer.parseInt(token); }
                catch (NumberFormatException ignored) {}
            }
            for (int i = 0; i < words.length; i++) {
                if (words[i].equals(token)) return i + 1;
            }
        }
        return -1;
    }

    private static int repeatCount(String n) {
        int num = spokenNumber(n);
        if (num <= 0) return 1;
        return Math.min(num, 10);
    }

    private static Command cmd(Type type, AppAlias app, String description) {
        return new Command(type, app == null ? null : app.name,
                app == null ? null : app.appId, null, 1, -1, null, description);
    }

    /**
     * "assistir X", "assistir X no YouTube", "coloca X pra tocar",
     * "toca X", "buscar X no YouTube" -> tocar X no YouTube.
     * v1.8: jeitos naturais de falar — "quero ver X", "mudei de
     * ideia quero ver X", "coloca X pra eu ver", "põe X aí",
     * "quero ouvir X" — também são vídeo (no aparelho selecionado;
     * quem decide o aparelho é a tela, ver MainActivity).
     * "abrir YouTube"/"coloca Netflix" (só o app) NÃO entra aqui.
     *
     * v1.6 (frases reais do Bruno que a v1.5 errou): se a frase cita o
     * YouTube E sobra conteúdo além dos verbos de abrir/buscar, é
     * vídeo — "coloque My Little Pony no YouTube", "abrir YouTube
     * pesquisar My Little Pony", "pesquise no YouTube agora as
     * notícias". Só "abrir YouTube" puro é LAUNCH. Verbos de outro
     * comando (fechar/instalar/...) nunca viram vídeo.
     */
    static Command parseYouTube(String n, AppAlias app) {
        boolean mentionsYt = has(n, "youtube", "you tube", "iu tiubi",
                "iu tubi", "iutubi");
        if (has(n, "fechar", "fecha", "encerra", "instalar", "instala",
                "desinstalar", "remover", "volume", "mudo", "canal",
                "desligar", "lembra", "lembrete")) {
            return null;
        }
        String[] watchVerbs = {"quero assistir", "quero ver",
                "quero ouvir", "quero escutar", "assistir", "assiste",
                "ouvir", "escutar", "toca", "tocar", "ver"};
        String[] placeVerbs = {"coloque", "coloca", "colocar", "poe",
                "bota", "botar"};
        String[] searchVerbs = {"pesquise", "pesquisa", "pesquisar",
                "busque", "busca", "buscar", "procure", "procura",
                "procurar"};
        String[] openVerbs = {"abra", "abrir", "abre", "abri",
                "mostrar", "mostra", "mostre"};

        String verb = null;
        boolean watch = false, place = false, search = false, open = false;
        for (String v : watchVerbs) if (has(n, v)) { verb = v; watch = true; break; }
        if (verb == null) for (String v : placeVerbs) if (has(n, v)) { verb = v; place = true; break; }
        if (verb == null) for (String v : searchVerbs) if (has(n, v)) { verb = v; search = true; break; }
        if (verb == null) for (String v : openVerbs) if (has(n, v)) { verb = v; open = true; break; }
        if (verb == null) return null;
        // v2.4.1 (frase real): "abrir vídeos do My Little Pony em
        // português" era UNKNOWN — "vídeos de/do/da X" é pedido de
        // vídeo do YouTube mesmo sem citar YouTube; o "em português"
        // fica na busca, que é o que o Bruno quer.
        boolean videosOf = has(n, "videos", "video")
                && (open || watch || search || place);
        // "abrir X" sem citar YouTube é abrir app, não vídeo.
        if (open && !mentionsYt && !videosOf) return null;
        // buscar sem mencionar YouTube = busca na loja (outro fluxo)
        if (search && !mentionsYt && !watch && !place) return null;

        // Query = frase sem verbos de comando, sem "youtube", sem
        // enchimento ("agora", "pra tocar", artigos soltos nas pontas).
        String query = " " + n + " ";
        String[] strip = {"mudei de ideia", "mudando de ideia",
                "pra eu ver", "para eu ver", "pra eu assistir",
                "para eu assistir", "pra tocar", "para tocar",
                "quero assistir", "quero ver", "quero ouvir",
                "quero escutar", "youtube", "you tube", "iu tiubi",
                "iu tubi", "iutubi", "assistir", "assiste", "ouvir",
                "escutar", "tocar", "toca", "coloque", "coloca",
                "colocar", "poe", "bota", "botar", "pesquise", "pesquisa",
                "pesquisar", "busque", "busca", "buscar", "procure",
                "procura", "procurar", "abra", "abrir", "abre", "abri",
                "mostrar", "mostra", "mostre", "videos", "video",
                "agora", "por favor", "quero", "ver", "ai",
                "tv", "televisao", "samsung", "chromecast",
                "chrome cast", "cromecast", "celular",
                "no", "na", "pelo", "pela", "pra", "para"};
        for (String w : strip) {
            query = query.replace(" " + norm(w) + " ", " ");
        }
        query = query.replaceAll(" +", " ").trim();
        // Artigos/preposições soltos nas pontas ("as notícias" -> "notícias")
        query = query.replaceAll("^(as|os|a|o|um|uma|de|do|da) ", "")
                     .replaceAll(" (as|os|a|o|um|uma|de|do|da)$", "")
                     .trim();
        if (query.isEmpty()) return null;
        // Só o nome de um app: é abrir o app, não vídeo.
        AppAlias only = findApp(query);
        if (only != null && norm(only.name).equals(query)) return null;
        return new Command(Type.PLAY_YOUTUBE, "YouTube",
                TvApps.YOUTUBE_ID, null, 1, -1, query,
                "assistir \"" + query + "\" no YouTube");
    }

    /**
     * v2.2 (frases reais do Bruno no teste da v2.1.0): molduras de
     * pergunta/enchimento que NÃO fazem parte do título, onde quer
     * que apareçam na frase — "na HBO tem algum filme do Matrix
     * para mim assistir", "quero assistir Matrix, verifique se tem
     * na HBO", "abre o Netflix e coloca Matrix". Remove as molduras
     * (mais longas primeiro, repetindo) e sobra o núcleo do título.
     */
    static String cleanTitle(String n) {
        String t = " " + (n == null ? "" : n) + " ";
        String[] frames = {
                "tem algum lugar para assistir",
                "tem algum lugar pra assistir",
                "algum lugar para assistir",
                "algum lugar pra assistir",
                "lugar para assistir", "lugar pra assistir",
                "onde posso assistir", "onde da para assistir",
                "onde assistir", "tem onde assistir",
                "verifique se tem", "verifica se tem",
                "confira se tem", "confere se tem",
                "cheque se tem", "checa se tem",
                "veja se tem", "ve se tem", "se tem",
                "tem algum filme do", "tem algum filme da",
                "tem algum filme de", "tem alguma serie do",
                "tem alguma serie da", "tem alguma serie de",
                "tem algum desenho do", "tem algum desenho da",
                "algum filme do", "algum filme da",
                "alguma serie do", "alguma serie da",
                "tem algum", "tem alguma",
                "para mim assistir", "pra mim assistir",
                "para eu assistir", "pra eu assistir",
                "para mim ver", "pra mim ver",
                "para assistir", "pra assistir",
                "para mim", "pra mim",
                "abre o e coloca", "abre a e coloca",
                "abrir e colocar", "e coloca", "e poe",
                "quero assistir", "quero ver", "quero ouvir",
                "quero procurar", "quero buscar",
                "assistir", "assiste", "procurar", "procure",
                "procura", "buscar", "busque", "busca",
                "pesquisar", "pesquise", "pesquisa",
                "coloque", "coloca", "colocar", "poe", "bota",
                "botar", "abra", "abrir", "abre", "abri",
                "filme do", "filme da", "serie do", "serie da",
                "desenho do", "desenho da", "tem"};
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String f : frames) {
                String fn = " " + norm(f) + " ";
                if (t.contains(fn)) {
                    t = t.replace(fn, " ");
                    changed = true;
                }
            }
            t = t.replaceAll(" +", " ");
        }
        t = t.trim()
                .replaceAll("^(o|a|os|as|um|uma|e|de|do|da) ", "")
                .replaceAll(" (o|a|os|as|um|uma|e|de|do|da|no|na)$", "")
                .replaceAll("^(filme|serie|desenho) ", "")
                .replaceAll("^(o|a|os|as|um|uma) ", "")
                .trim();
        return t;
    }

    /**
     * v2.2 "onde assistir": "quero assistir Matrix, tem algum lugar
     * para assistir?" — pergunta onde tem, sem citar serviço. NÃO é
     * vídeo do YouTube: abre o cartão Buscar filme/série com o
     * título preenchido para o Bruno escolher Netflix/HBO/Prime.
     * Se citou serviço, quem trata é o parseContent.
     */
    static Command parseWhereToWatch(String n, AppAlias app) {
        if (app != null) return null;
        if (!has(n, "tem algum lugar", "algum lugar para assistir",
                "algum lugar pra assistir", "onde assistir",
                "onde posso assistir", "onde da para assistir",
                "tem onde assistir", "lugar para assistir",
                "lugar pra assistir")) {
            return null;
        }
        String title = cleanTitle(n);
        if (!ContentSearch.isUsableTitle(title)) return null;
        AppAlias only = findApp(title);
        if (only != null && norm(only.name).equals(title)) return null;
        return new Command(Type.WHERE_TO_WATCH, null, null, null, 1,
                -1, title,
                "onde assistir \"" + title
                        + "\" (escolher o serviço)");
    }

    /**
     * v2.1 "Buscar filme/série": título + serviço de streaming.
     * "assistir Duna no HBO Max", "procurar Matrix na Netflix",
     * "quero ver Breaking Bad no Prime Video" -> CONTENT_SEARCH
     * (appName/appId = serviço, text = título). Quem executa é a
     * tela, pelo contexto: Samsung abre o serviço na TV;
     * Chromecast abre a busca no app do celular p/ transmitir.
     * Título genérico ("assistir filme no HBO Max") NÃO entra —
     * continua sendo só abrir o app (PHONE_APP/LAUNCH). YouTube
     * também não: vídeo do YouTube tem fluxo próprio.
     */
    static Command parseContent(String n, AppAlias app) {
        if (app == null || TvApps.YOUTUBE_ID.equals(app.appId)) {
            return null;
        }
        if (ContentSearch.byName(app.name) == null) return null;
        if (has(n, "fechar", "fecha", "instalar", "desinstalar",
                "remover", "volume", "mudo", "canal", "desligar",
                "lembra", "lembrete", "pausar", "parar")) {
            return null;
        }
        String[] verbs = {"quero assistir", "quero ver",
                "quero procurar", "quero buscar", "assistir",
                "assiste", "procurar", "procure", "procura",
                "buscar", "busque", "busca", "pesquisar",
                "pesquise", "pesquisa", "coloque", "coloca",
                "colocar", "poe", "abra", "abrir", "abre", "ver",
                "tem algum lugar", "onde assistir",
                // v2.3 (frase real do Bruno): "Verifica se tem
                // Matrix no Netflix" caía em LAUNCH e perdia o
                // título — a lista só tinha "verifique", não
                // "verifica". Moldura de pergunta + título +
                // serviço, em qualquer ordem, é busca de conteúdo
                // e ganha de só abrir o app.
                "verifique se tem", "verifica se tem",
                "confira se tem", "confere se tem",
                "cheque se tem", "checa se tem",
                "veja se tem", "ve se tem", "se tem",
                "tem algum filme", "tem alguma serie",
                "tem algum desenho", "tem"};
        String verb = null;
        for (String v : verbs) {
            if (has(n, v)) { verb = v; break; }
        }
        if (verb == null) return null;

        String rest = " " + n + " ";
        // Tira o aparelho citado ("... no Chromecast", "... na TV").
        for (String device : new String[]{"no chromecast",
                "pelo chromecast", "chromecast", "chrome cast",
                "cromecast", "na tv", "pela tv", "na televisao",
                "no celular", "pelo celular", "celular"}) {
            rest = rest.replace(" " + norm(device) + " ", " ");
        }
        // Tira a última citação do serviço com preposição
        // ("... no hbo max"), preservando título que contenha a
        // palavra do serviço no começo.
        String bestAlias = null;
        int bestAt = -1;
        for (String alias : app.aliases) {
            String a = norm(alias);
            for (String prep : new String[]{"no", "na", "pelo",
                    "pela", "em", "do", "da"}) {
                String phrase = " " + prep + " " + a + " ";
                int at = rest.lastIndexOf(phrase);
                if (at > bestAt) { bestAt = at; bestAlias = phrase; }
            }
        }
        if (bestAlias != null) {
            rest = rest.substring(0, bestAt) + " "
                    + rest.substring(bestAt + bestAlias.length());
        } else {
            // Sem preposição: tira o apelido mais longo uma vez.
            String longest = null;
            for (String alias : app.aliases) {
                String a = norm(alias);
                if (rest.contains(" " + a + " ")
                        && (longest == null
                                || a.length() > longest.length())) {
                    longest = a;
                }
            }
            if (longest == null) return null;
            int at = rest.lastIndexOf(" " + longest + " ");
            rest = rest.substring(0, at) + " "
                    + rest.substring(at + longest.length() + 2);
        }
        // v2.2: tira verbo + molduras de pergunta de qualquer
        // posição ("tem algum filme do…", "…verifique se tem",
        // "abre o <serviço> e coloca…") e sobra o título.
        String title = cleanTitle(rest.replaceAll(" +", " ").trim());
        if (!ContentSearch.isUsableTitle(title)) return null;
        // Só o nome de outro app não é título.
        AppAlias only = findApp(title);
        if (only != null && norm(only.name).equals(title)) return null;
        return new Command(Type.CONTENT_SEARCH, app.name, app.appId,
                null, 1, -1, title,
                "buscar \"" + title + "\" no " + app.name);
    }


    /** Segundos falados p/ seek: dígitos, "trinta", "um minuto". */
    static int seekSeconds(String n) {
        if (has(n, "um minuto", "1 minuto")) return 60;
        String[][] tens = {{"sessenta", "60"}, {"cinquenta", "50"},
                {"quarenta", "40"}, {"trinta", "30"}, {"vinte", "20"},
                {"quinze", "15"}, {"dez", "10"}};
        for (String[] t : tens) {
            if (has(n, t[0])) return Integer.parseInt(t[1]);
        }
        int num = spokenNumber(n);
        return num > 0 ? Math.min(num, 3600) : -1;
    }

    /**
     * v2.4 barra de progresso: "voltar do início", "recomeçar",
     * "avançar 30 segundos", "voltar 10 segundos", "ir para o
     * meio", "ir para o fim" (text=start|middle|end|+N|-N).
     * "voltar" puro continua sendo tecla Voltar; "avançar" sem
     * segundos vira +30s (passo padrão da barra).
     */
    static Command parseSeek(String n) {
        if (has(n, "voltar do inicio", "volta do inicio",
                "voltar pro inicio", "voltar para o inicio",
                "ir para o inicio", "vai para o inicio",
                "do inicio", "recomecar", "recomeca", "comecar de novo",
                "comeca de novo", "inicio do video", "inicio do filme")) {
            return new Command(Type.CAST_SEEK, null, null, null, 1, -1,
                    "start", "voltar do início no Chromecast");
        }
        if (has(n, "ir para o meio", "vai para o meio", "para o meio",
                "pro meio", "meio do video", "meio do filme",
                "metade do video", "metade do filme", "na metade")) {
            return new Command(Type.CAST_SEEK, null, null, null, 1, -1,
                    "middle", "ir para o meio no Chromecast");
        }
        if (has(n, "ir para o fim", "vai para o fim", "para o fim",
                "pro fim", "fim do video", "fim do filme",
                "quase no fim", "perto do fim")) {
            return new Command(Type.CAST_SEEK, null, null, null, 1, -1,
                    "end", "ir para quase o fim no Chromecast");
        }
        boolean forward = has(n, "avancar", "avanca", "adiantar",
                "adianta", "pular", "pula", "empurrar", "empurra");
        boolean back = has(n, "voltar", "volta", "retroceder",
                "retrocede", "atrasar", "atrasa");
        // v3.9.0: "retrocede"/"volta o vídeo" sozinhos já são
        // seek p/ trás; "volta" puro continua tecla Voltar.
        boolean backAlone = has(n, "retroceder", "retrocede",
                "atrasar", "atrasa", "volta o video",
                "voltar o video", "volta o filme",
                "voltar o filme", "volta a tv", "voltar a tv");
        if ((forward || back) && (has(n, "segundo", "segundos",
                "minuto", "minutos") || seekSeconds(n) > 0
                || forward || backAlone)) {
            int secs = seekSeconds(n);
            if (secs <= 0) secs = 30;
            int signed = forward ? secs : -secs;
            return new Command(Type.CAST_SEEK, null, null, null, 1, -1,
                    (signed >= 0 ? "+" : "") + signed,
                    (forward ? "avançar " : "voltar ") + secs
                            + " segundos no Chromecast");
        }
        return null;
    }

    /**
     * Comandos do Chromecast: "assistir X no Chromecast", "pausar o
     * Chromecast", "parar o Chromecast", "aumentar o volume do
     * Chromecast", "abrir YouTube no Chromecast".
     */
    static Command parseChromecast(String n, AppAlias app) {
        Command seek = parseSeek(n);
        if (seek != null) return seek;
        if (has(n, "mudo", "silencio", "sem som", "mutar")) {
            return cmd(Type.CAST_MUTE, null,
                    "mudo do Chromecast (liga/desliga)");
        }
        if (has(n, "aumentar", "aumenta", "mais alto", "volume mais",
                "sobe", "subir")
                || (has(n, "volume")
                        && !has(n, "diminuir", "diminui", "mais baixo",
                                "volume menos", "abaixa", "abaixar",
                                "desce", "descer"))) {
            int c = repeatCount(n);
            return new Command(Type.CAST_VOLUME_UP, null, null, null, c,
                    -1, null, "aumentar o volume do Chromecast"
                            + (c > 1 ? " " + c + " vezes" : ""));
        }
        if (has(n, "diminuir", "diminui", "mais baixo", "volume menos",
                "abaixa", "abaixar", "desce", "descer")) {
            int c = repeatCount(n);
            return new Command(Type.CAST_VOLUME_DOWN, null, null, null, c,
                    -1, null, "diminuir o volume do Chromecast"
                            + (c > 1 ? " " + c + " vezes" : ""));
        }
        if (has(n, "pausar", "pausa", "pause")) {
            return cmd(Type.CAST_PAUSE, null, "pausar o Chromecast");
        }
        if (has(n, "parar", "para", "fechar", "fecha", "encerrar",
                "encerra", "desligar", "desliga")) {
            return cmd(Type.CAST_STOP, null,
                    "parar o Chromecast (fecha o app dele)");
        }
        // Vídeo: tira o "chromecast" e reaproveita o parser do YouTube.
        String cleaned = (" " + n + " ")
                .replace(" chromecast ", " ")
                .replace(" chrome cast ", " ")
                .replace(" cromecast ", " ")
                .replaceAll(" +", " ").trim();
        Command yt = parseYouTube(cleaned + " youtube", null);
        if (yt != null) {
            return new Command(Type.CAST_PLAY_YOUTUBE, "YouTube",
                    CastProtocol.APP_YOUTUBE, null, 1, -1, yt.text,
                    "assistir \"" + yt.text + "\" no Chromecast");
        }
        // Título solto citando o Chromecast ("My Little Pony no
        // Chromecast"): vídeo nele, não só abrir o YouTube.
        Command bare = parseBareTitle(cleaned, app);
        if (bare != null) {
            return new Command(Type.CAST_PLAY_YOUTUBE, "YouTube",
                    CastProtocol.APP_YOUTUBE, null, 1, -1, bare.text,
                    "assistir \"" + bare.text + "\" no Chromecast");
        }
        if (has(n, "continuar", "continua", "play", "reproduzir",
                "tocar de novo")) {
            return cmd(Type.CAST_PLAY, null, "continuar no Chromecast");
        }
        // "abrir Netflix/HBO Max no Chromecast": quem transmite é o
        // app do celular pelo botão Cast (DRM) — abre ele e orienta.
        if (app != null && !TvApps.YOUTUBE_ID.equals(app.appId)) {
            return cmd(Type.PHONE_APP, app,
                    "abrir " + app.name + " no celular para transmitir "
                            + "ao Chromecast");
        }
        // "abrir YouTube no Chromecast" / "abrir o Chromecast"
        return cmd(Type.CAST_LAUNCH_YOUTUBE, null,
                "abrir o YouTube no Chromecast");
    }

    /** Catálogo dos streamings (v2.5). */
    static Command parseCatalog(String n, AppAlias app) {
        Catalog.ServiceInfo svc = app == null ? null
                : Catalog.serviceByName(app.name);
        boolean catalogWord = has(n, "catalogo", "novidades",
                "lancamentos");
        boolean showTitles = svc != null
                && has(n, "mostrar", "mostra", "mostre", "abrir",
                        "abre", "ver", "quero ver")
                && has(n, "filmes", "series", "titulos");
        if (!catalogWord && !showTitles) return null;
        return new Command(Type.OPEN_CATALOG,
                svc == null ? null : svc.name,
                app == null ? null : app.appId, null, 1, -1,
                svc == null ? "" : svc.name,
                "abrir o catálogo"
                        + (svc == null ? " dos streamings"
                                       : " do " + svc.name));
    }

    /**
     * v2.4.1 (frase real): só o título, sem verbo — "My Little Pony"
     * era UNKNOWN. Título solto vira vídeo do YouTube no aparelho
     * selecionado. Comando conhecido/app citado já ganhou antes
     * (quem chama só chega aqui no fim); palavras de comando que
     * sobraram ("aumentar brilho") NÃO viram busca.
     */
    static Command parseBareTitle(String n, AppAlias app) {
        if (app != null) return null;
        if (has(n, "fechar", "fecha", "abrir", "abre", "instalar",
                "desinstalar", "remover", "aumentar", "aumenta",
                "diminuir", "diminui", "volume", "mudo", "canal",
                "desligar", "desliga", "ligar", "liga", "menu",
                "fonte", "entrada", "hdmi", "brilho", "lembra",
                "lembrete", "pausar", "parar", "continuar", "voltar",
                "avancar", "inicio", "sair", "ok", "chromecast",
                "cinema", "timer", "sleep", "propaganda", "acelera",
                "acelerar",
                "televisao", "samsung", "celular", "catalogo",
                "novidades")) {
            return null;
        }
        String title = n.replaceAll(
                "^(o|a|os|as|um|uma|de|do|da) ", "").trim();
        if (title.length() < 2
                || !ContentSearch.isUsableTitle(title)) {
            return null;
        }
        return new Command(Type.PLAY_YOUTUBE, "YouTube",
                TvApps.YOUTUBE_ID, null, 1, -1, title,
                "assistir \"" + title + "\" no YouTube");
    }

    /** Interpreta o texto reconhecido. Nunca lança; desconhecido = UNKNOWN. */
    public static Command parse(String heard) {
        String n = stripLeadingFiller(norm(heard));
        if (n.isEmpty()) {
            return cmd(Type.UNKNOWN, null, "não ouvi nada");
        }
        AppAlias app = findApp(n);

        // v3.10: "coloca no canal 2042 do TV Plus" antes de
        // vídeo/app genérico.
        if (has(n, "tv plus", "tv pulse", "pulse")
                && n.contains("canal")) {
            int tvPlusNum = spokenNumber(n);
            if (tvPlusNum > 0) {
                return new Command(Type.CHANNEL_NUMBER,
                        "Samsung TV Plus", "TVPLUS", null,
                        1, tvPlusNum, null,
                        "canal " + tvPlusNum
                                + " do Samsung TV Plus");
            }
        }

        // v3.3: modo cinema / sleep timer antes de tudo
        // ("desliga em 30 minutos" não é desligar agora).
        if (Cinema.isCinemaPhrase(n)) {
            return cmd(Type.CINEMA, app,
                    "modo cinema"
                            + (app == null ? ""
                                    : " no " + app.name));
        }
        int sleepMinutes = Cinema.sleepRequestMinutes(n);
        if (sleepMinutes >= 0) {
            return new Command(Type.SLEEP_TIMER, null, null, null,
                    1, sleepMinutes, null,
                    sleepMinutes == 0
                            ? "cancelar o sleep timer"
                            : "sleep timer de " + sleepMinutes
                                    + " minutos");
        }

        // v3.4.1: acelerar propaganda antes de seek/vídeo
        // ("acelera" não é título nem avançar segundos).
        if (has(n, "acelera a propaganda", "acelerar a propaganda",
                "acelera propaganda", "acelerar propaganda",
                "acelera o anuncio", "acelerar o anuncio",
                "propaganda mais rapido", "propaganda em dobro")) {
            return cmd(Type.CAST_AD_SPEED, null,
                    "tentar acelerar a propaganda 10x no Chromecast");
        }

        // v2.4: barra de progresso ("voltar do início", "avançar
        // 30 segundos", "ir para o meio/fim") antes de vídeo/app:
        // quem executa é o contexto Chromecast (MainActivity).
        Command seek = parseSeek(n);
        if (seek != null) return seek;

        // v2.5: catálogo/novidades antes de conteúdo/app: "abrir
        // catálogo da Netflix" não é abrir o Netflix, e "mostrar
        // filmes do HBO Max" não é buscar o título "filmes".
        Command catalog = parseCatalog(n, app);
        if (catalog != null) return catalog;

        // v2.1: título + serviço ("assistir Duna no HBO Max")
        // antes de Chromecast/YouTube/app-do-celular; o contexto
        // (selecionado ou citado) decide onde abre.
        Command content = parseContent(n, app);
        if (content != null) return content;

        // v2.2: "tem algum lugar para assistir X?" sem serviço —
        // escolher o serviço, nunca YouTube automático.
        Command where = parseWhereToWatch(n, app);
        if (where != null) return where;

        // Chromecast (v1.7): qualquer frase citando o Chromecast vai
        // para ele, não para a Samsung. Sem citar, o padrão continua
        // sendo a TV (na tela do Chromecast, a tela decide — ver
        // MainActivity).
        if (has(n, "chromecast", "chrome cast", "cromecast")) {
            Command cast = parseChromecast(n, app);
            if (cast != null) return cast;
        }

        // Lembrete: "me lembra do jogo amanhã às 21h no Prime Video"
        if (has(n, "me lembra", "me lembre", "lembra de", "lembrete",
                "me avisa", "me avise")) {
            return new Command(Type.REMINDER, app == null ? null : app.name,
                    app == null ? null : app.appId, null, 1, -1,
                    heard == null ? "" : heard.trim(),
                    "criar lembrete");
        }

        // App do celular (v1.9): "abrir HBO Max no celular",
        // "assistir filme no HBO Max" — abre o app do aparelho e
        // orienta o Cast; não finge tocar o filme direto (DRM).
        if (app != null && !TvApps.YOUTUBE_ID.equals(app.appId)
                && (has(n, "celular", "telefone", "no aparelho")
                        || (has(n, "filme", "serie", "series")
                                && has(n, "assistir", "ver", "quero")))) {
            return cmd(Type.PHONE_APP, app,
                    "abrir " + app.name + " no celular para assistir "
                            + "na TV pelo Cast");
        }

        // YouTube: assistir/coloca/toca/buscar <X> (no YouTube)
        // "abrir YouTube" continua sendo LAUNCH (sem vídeo citado).
        Command yt = parseYouTube(n, app);
        if (yt != null) return yt;

        // Buscar <texto> (antes de abrir: "buscar globoplay" é busca)
        for (String verb : new String[]{"buscar", "pesquisar", "procura",
                "procurar", "busca"}) {
            if (n.startsWith(verb + " ") && n.length() > verb.length() + 1) {
                String text = n.substring(verb.length() + 1).trim();
                return new Command(Type.SEARCH_TEXT, null, null, null, 1, -1,
                        text, "buscar \"" + text + "\" na TV");
            }
        }

        // Fechar todos os outros / tudo menos <app> / só <app>
        if ((has(n, "fechar", "fecha", "encerra", "encerrar")
                && (has(n, "todos os outros", "tudo menos", "todos menos",
                        "os outros", "tudo", "todos")))
                || has(n, "so", "somente", "apenas") && app != null
                        && !has(n, "abrir", "abre")) {
            // "fechar tudo/todos" sem "menos" e sem app = fechar todos.
            boolean keepNamed = app != null
                    && (has(n, "menos", "so", "somente", "apenas")
                        || has(n, "outros"));
            return cmd(Type.CLOSE_OTHERS, keepNamed ? app : null,
                    keepNamed
                            ? "fechar todos os outros apps, mantendo o "
                              + app.name
                            : "fechar todos os apps abertos");
        }

        // Desinstalar (antes de instalar: a palavra contém "instalar")
        if (has(n, "desinstalar", "desinstala", "remover", "remove",
                "apagar", "excluir")) {
            return cmd(Type.UNINSTALL, app,
                    "desinstalar " + (app == null ? "um app" : app.name)
                            + " (guiado, pelo menu da TV)");
        }

        // Instalar
        if (has(n, "instalar", "instala", "baixar", "baixa") && app != null) {
            return cmd(Type.INSTALL, app, "instalar " + app.name);
        }

        // Fechar um app
        if (has(n, "fechar", "fecha", "encerra", "encerrar") && app != null) {
            return cmd(Type.CLOSE_APP, app, "fechar " + app.name);
        }

        // Ligar/desligar TV
        if (has(n, "desligar", "desliga")) {
            return cmd(Type.POWER_OFF, null, "desligar a TV");
        }
        if (has(n, "ligar a tv", "liga a tv", "ligar tv", "acordar a tv")) {
            return cmd(Type.POWER_ON, null, "ligar a TV (Wake-on-LAN)");
        }

        // Volume e mudo
        if (has(n, "mudo", "silencio", "sem som", "mutar")) {
            return cmd(Type.MUTE, null, "mudo (liga/desliga)");
        }
        if (has(n, "aumentar o volume", "aumenta o volume", "aumentar volume",
                "volume mais", "mais alto", "sobe o volume", "subir o volume",
                "volume pra cima", "volume para cima")) {
            int c = repeatCount(n);
            return new Command(Type.VOLUME_UP, null, null, null, c, -1, null,
                    "aumentar o volume" + (c > 1 ? " " + c + " vezes" : ""));
        }
        if (has(n, "diminuir o volume", "diminui o volume", "diminuir volume",
                "volume menos", "mais baixo", "abaixa o volume",
                "abaixar o volume", "volume pra baixo", "volume para baixo")) {
            int c = repeatCount(n);
            return new Command(Type.VOLUME_DOWN, null, null, null, c, -1, null,
                    "diminuir o volume" + (c > 1 ? " " + c + " vezes" : ""));
        }

        // Canal
        if (has(n, "canal mais", "proximo canal", "canal pra cima",
                "canal para cima", "sobe o canal", "subir o canal")) {
            int c = repeatCount(n);
            return new Command(Type.CHANNEL_UP, null, null, null, c, -1, null,
                    "canal +" + (c > 1 ? " " + c + " vezes" : ""));
        }
        if (has(n, "canal menos", "canal anterior", "canal pra baixo",
                "canal para baixo", "desce o canal", "descer o canal")) {
            int c = repeatCount(n);
            return new Command(Type.CHANNEL_DOWN, null, null, null, c, -1, null,
                    "canal −" + (c > 1 ? " " + c + " vezes" : ""));
        }
        if (n.startsWith("canal ")) {
            int num = spokenNumber(n.substring("canal ".length()));
            if (num > 0) {
                return new Command(Type.CHANNEL_NUMBER, null, null, null,
                        1, num, null, "ir para o canal " + num);
            }
        }

        // Reprodução com alvo explícito (v3.9.0): "pausa a
        // TV", "continua o filme", "para o vídeo" — a tecla
        // pura abaixo só aceita a frase exata.
        if (app == null && has(n, "tv", "video", "filme",
                "televisao")) {
            if (has(n, "pausar", "pausa", "pause")) {
                return new Command(Type.KEY, null, null,
                        "KEY_PAUSE", 1, -1, null,
                        "pausar na TV");
            }
            if (has(n, "continuar", "continua", "play",
                    "reproduzir", "tocar")) {
                return new Command(Type.KEY, null, null,
                        "KEY_PLAY", 1, -1, null,
                        "continuar na TV");
            }
            if (has(n, "parar", "para")) {
                return new Command(Type.KEY, null, null,
                        "KEY_STOP", 1, -1, null,
                        "parar na TV");
            }
        }

        // Fonte/HDMI/menu/início com frase natural (v3.10.0,
        // paridade prática com o microfone do controle).
        if (app == null) {
            for (int hdmi = 1; hdmi <= 4; hdmi++) {
                if (has(n, "hdmi " + hdmi,
                        "hdmi" + hdmi,
                        "entrada " + hdmi)) {
                    return new Command(Type.KEY, null, null,
                            "KEY_HDMI" + hdmi, 1, -1, null,
                            "trocar para HDMI " + hdmi);
                }
            }
            if (has(n, "trocar fonte", "troca fonte",
                    "mudar fonte", "muda fonte", "fonte",
                    "entrada", "trocar entrada")) {
                return new Command(Type.KEY, null, null,
                        "KEY_SOURCE", 1, -1, null,
                        "trocar fonte/entrada");
            }
            if (has(n, "abrir menu", "abre menu", "menu")) {
                return new Command(Type.KEY, null, null,
                        "KEY_MENU", 1, -1, null, "abrir menu");
            }
            if (has(n, "tela inicial", "ir para inicio",
                    "vai para inicio", "home", "inicio")) {
                return new Command(Type.KEY, null, null,
                        "KEY_HOME", 1, -1, null,
                        "ir para a tela inicial");
            }
        }

        // Navegação e reprodução
        String[][] keys = {
                {"KEY_HOME", "inicio", "home", "tela inicial"},
                {"KEY_RETURN", "voltar", "volta"},
                {"KEY_ENTER", "ok", "confirma", "confirmar", "enter"},
                {"KEY_UP", "cima", "pra cima", "para cima"},
                {"KEY_DOWN", "baixo", "pra baixo", "para baixo"},
                {"KEY_LEFT", "esquerda", "pra esquerda", "para esquerda"},
                {"KEY_RIGHT", "direita", "pra direita", "para direita"},
                {"KEY_PAUSE", "pausar", "pausa", "pause"},
                {"KEY_PLAY", "play", "continuar", "continua", "reproduzir"},
                {"KEY_STOP", "parar", "para"},
                {"KEY_MENU", "menu"},
                {"KEY_SOURCE", "fonte", "entrada", "hdmi"},
                {"KEY_EXIT", "sair"},
        };
        // Só tecla pura (sem app citado): "abrir netflix" não é navegação.
        if (app == null) {
            for (String[] k : keys) {
                for (int i = 1; i < k.length; i++) {
                    if (n.equals(norm(k[i]))) {
                        return new Command(Type.KEY, null, null, k[0], 1, -1,
                                null, "tecla " + k[i]);
                    }
                }
            }
        }

        // Abrir app (verbo + app, ou só o nome do app)
        if (app != null) {
            return cmd(Type.LAUNCH, app, "abrir " + app.name);
        }

        // Só o título ("My Little Pony"): vídeo no aparelho
        // selecionado — comando conhecido já ganhou acima.
        Command bare = parseBareTitle(n, app);
        if (bare != null) return bare;

        return cmd(Type.UNKNOWN, null, "comando não reconhecido");
    }
}
