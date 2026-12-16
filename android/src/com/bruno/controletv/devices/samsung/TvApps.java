package com.bruno.controletv.devices.samsung;

import com.bruno.controletv.data.Diag;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mapeamento dos aplicativos instalados na TV Samsung (v1.2).
 * Lógica pura (sem Android, sem rede) para poder testar na JVM:
 * parsing da resposta do evento ed.installedApp.get, catálogo reserva
 * de appIds conhecidos, leitura do status REST de um app, filtro,
 * deduplicação e texto de exportação/compartilhamento.
 *
 * Caminho principal: pedir a lista completa à TV pelo WebSocket já
 * pareado (ms.channel.emit / ed.installedApp.get). TVs/firmwares mais
 * novos às vezes bloqueiam ou simplesmente ignoram esse pedido para
 * controles de terceiros; nesse caso o app cai para o catálogo abaixo,
 * sondando app por app via GET /api/v2/applications/<appId>. O
 * catálogo é parcial por natureza: appId varia por modelo, ano e
 * região, então ele é rotulado como parcial na tela.
 */
public final class TvApps {
    private TvApps() {}

    /** Um aplicativo da TV. running/visible/locked: null = TV não informou. */
    public static final class TvApp {
        public String appId;
        public String name;
        public String icon;
        public Boolean running;
        public Boolean visible;
        public Boolean locked;
        public Integer appType;
        /** true quando veio do catálogo reserva (sondagem), não da lista da TV. */
        public boolean fromCatalog;

        public TvApp(String appId, String name) {
            this.appId = appId;
            this.name = name;
        }

        public String displayName() {
            return name != null && !name.trim().isEmpty() ? name.trim() : appId;
        }
    }

    /** Pedido da lista completa, no canal de controle já pareado. */
    public static String installedAppsRequest() {
        return "{\"method\":\"ms.channel.emit\",\"params\":"
             + "{\"event\":\"ed.installedApp.get\",\"to\":\"host\"}}";
    }

    // ---------------------------------------------------------------- parsing

    /**
     * Extrai os apps de uma resposta ed.installedApp.get, tolerando os
     * formatos conhecidos:
     *   {"event":"ed.installedApp.get","data":{"data":[{...},{...}]}}
     *   {"event":"ed.installedApp.get","data":[{...}]}
     *   {"data":{"applications":[{...}]}}
     * Cada item: appId (string ou número), name, icon, is_lock, app_type
     * e, em alguns firmwares, running/visible. Itens sem appId são
     * ignorados; duplicados pelo appId são fundidos. Nunca lança.
     */
    public static List<TvApp> parseInstalledApps(String json) {
        Map<String, TvApp> byId = new LinkedHashMap<>();
        if (json == null) return new ArrayList<>();
        try {
            for (String obj : leafObjects(json)) {
                String appId = SamsungProtocol.jsonString(obj, "appId");
                if (appId == null) appId = jsonNumberAsString(obj, "appId");
                if (appId == null || appId.trim().isEmpty()) continue;
                appId = appId.trim();
                TvApp app = byId.get(appId);
                if (app == null) {
                    app = new TvApp(appId, null);
                    byId.put(appId, app);
                }
                String name = SamsungProtocol.jsonString(obj, "name");
                if (name == null) name = SamsungProtocol.jsonString(obj, "title");
                if (name != null && !name.trim().isEmpty()
                        && (app.name == null || app.name.trim().isEmpty())) {
                    app.name = name.trim();
                }
                String icon = SamsungProtocol.jsonString(obj, "icon");
                if (icon != null && app.icon == null) app.icon = icon;
                Boolean lock = jsonBoolOrInt(obj, "is_lock");
                if (lock == null) lock = jsonBoolOrInt(obj, "isLock");
                if (lock != null) app.locked = lock;
                Integer type = jsonInt(obj, "app_type");
                if (type == null) type = jsonInt(obj, "appType");
                if (type != null) app.appType = type;
                Boolean running = jsonBoolOrInt(obj, "running");
                if (running == null) running = jsonBoolOrInt(obj, "is_running");
                if (running != null) app.running = running;
                Boolean visible = jsonBoolOrInt(obj, "visible");
                if (visible != null) app.visible = visible;
            }
        } catch (Throwable e) {
            Diag.logError("apps", "parsing da lista da TV falhou", e);
        }
        List<TvApp> apps = new ArrayList<>(byId.values());
        sortByName(apps);
        return apps;
    }

    /**
     * Objetos JSON "folha" (sem objeto aninhado) do texto. É onde moram
     * os itens da lista; objetos pais (data, etc.) são descartados para
     * não confundir o primeiro appId da lista com um item só.
     */
    static List<String> leafObjects(String json) {
        List<String> out = new ArrayList<>();
        int n = json.length();
        for (int i = 0; i < n; i++) {
            if (json.charAt(i) != '{') continue;
            int end = matchingBrace(json, i);
            if (end < 0) break;
            String obj = json.substring(i, end + 1);
            if (!hasNestedObject(obj)) out.add(obj);
            // Continua a varredura dentro do objeto: os itens da lista
            // estão aninhados dentro de "data".
        }
        return out;
    }

    private static int matchingBrace(String s, int start) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inString) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') inString = false;
                continue;
            }
            if (c == '"') inString = true;
            else if (c == '{') depth++;
            else if (c == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    private static boolean hasNestedObject(String obj) {
        boolean inString = false;
        boolean escaped = false;
        for (int i = 1; i < obj.length(); i++) {
            char c = obj.charAt(i);
            if (inString) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') inString = false;
                continue;
            }
            if (c == '"') inString = true;
            else if (c == '{') return true;
        }
        return false;
    }

    /** Valor numérico de "campo":123 como texto (appId/token sem aspas). */
    static String jsonNumberAsString(String json, String field) {
        int j = valueStart(json, field);
        if (j < 0) return null;
        int k = j;
        while (k < json.length() && (Character.isDigit(json.charAt(k))
                || json.charAt(k) == '-')) k++;
        return k > j ? json.substring(j, k) : null;
    }

    static Integer jsonInt(String json, String field) {
        String v = jsonNumberAsString(json, field);
        if (v == null) return null;
        try { return Integer.valueOf(v); }
        catch (NumberFormatException e) { return null; }
    }

    /** true/false, 1/0 ou "true"/"false" — a TV mistura os três. */
    static Boolean jsonBoolOrInt(String json, String field) {
        String s = SamsungProtocol.jsonString(json, field);
        if (s != null) {
            if ("true".equalsIgnoreCase(s) || "1".equals(s)) return Boolean.TRUE;
            if ("false".equalsIgnoreCase(s) || "0".equals(s)) return Boolean.FALSE;
            return null;
        }
        int j = valueStart(json, field);
        if (j < 0) return null;
        String rest = json.substring(j, Math.min(json.length(), j + 5)).toLowerCase(Locale.US);
        if (rest.startsWith("true")) return Boolean.TRUE;
        if (rest.startsWith("false")) return Boolean.FALSE;
        Integer v = jsonInt(json, field);
        return v == null ? null : v != 0;
    }

    /** Índice do primeiro caractere do valor de "campo": ... ou -1. */
    private static int valueStart(String json, String field) {
        if (json == null) return -1;
        String needle = "\"" + field + "\"";
        int i = json.indexOf(needle);
        while (i >= 0) {
            int colon = json.indexOf(':', i + needle.length());
            if (colon < 0) return -1;
            // Só aceita se entre a chave e o ':' houver só espaços
            // (evita casar com um valor string que contém o nome).
            boolean clean = true;
            for (int k = i + needle.length(); k < colon; k++) {
                if (!Character.isWhitespace(json.charAt(k))) { clean = false; break; }
            }
            if (clean) {
                int j = colon + 1;
                while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
                return j < json.length() ? j : -1;
            }
            i = json.indexOf(needle, i + needle.length());
        }
        return -1;
    }

    // ------------------------------------------------- status REST de um app

    /**
     * Interpreta GET /api/v2/applications/<appId> da sondagem do catálogo.
     * Retorna o app (com nome/estado que a TV informou) se ela confirma
     * que ele existe, ou null se não está instalado / não deu para saber.
     * HTTP 404 = não instalado. HTTP 200 com nome ou id = instalado.
     * Um 200 vazio ou só com visible:false é tratado como não instalado,
     * porque alguns firmwares respondem assim para appId desconhecido.
     */
    public static TvApp parseCatalogProbe(String catalogName, String appId,
                                          int httpCode, String body) {
        if (httpCode != 200 || body == null) return null;
        String name = SamsungProtocol.jsonString(body, "name");
        String id = SamsungProtocol.jsonString(body, "id");
        if (id == null) id = SamsungProtocol.jsonString(body, "appId");
        Boolean visible = jsonBoolOrInt(body, "visible");
        boolean identified = (name != null && !name.trim().isEmpty())
                || (id != null && !id.trim().isEmpty());
        if (!identified && !Boolean.TRUE.equals(visible)) return null;
        TvApp app = new TvApp(appId,
                name != null && !name.trim().isEmpty() ? name.trim() : catalogName);
        app.fromCatalog = true;
        app.visible = visible;
        Boolean running = jsonBoolOrInt(body, "running");
        if (running == null) running = jsonBoolOrInt(body, "is_running");
        app.running = running;
        return app;
    }

    // ---------------------------------------------------------------- catálogo

    // IDs confirmados na BU8000 do Bruno (teste real 2026-12-15):
    public static final String NETFLIX_ID = "3201907018807";
    public static final String YOUTUBE_ID = "111299001912";
    public static final String HBO_MAX_ID = "3202301029760";
    public static final String PRIME_VIDEO_ID = "3201910019365";
    /**
     * Jellyfin (cliente oficial Tizen 6+): appId RELATADO
     * (3202007021208), não confirmado na BU8000 — a
     * disponibilidade varia por região/modelo; 404 na
     * sondagem/loja = indisponível aqui, buscar manualmente
     * "Jellyfin" na loja da TV. Precisa de servidor Jellyfin
     * rodando em outro aparelho da rede (a TV é só cliente).
     */
    public static final String JELLYFIN_ID = "3202007021208";

    /**
     * Catálogo reserva de appIds conhecidos, focado no Brasil. Fontes:
     * lista de apps do openHAB Samsung TV binding (que cita a wiki do
     * homebridge-samsung-tizen), exemplos da samsungtvws e log de apps
     * publicado na comunidade Roomie Remote. appId varia por
     * modelo/ano/região: alguns apps têm mais de um ID candidato (a
     * sondagem funde pelo nome) e itens só entram na lista se a TV
     * confirmar que existem.
     *
     * v1.4: removidos TikTok 3202008021577 (instalar retornou HTTP 404
     * 3× na BU8000 do Bruno; o app de TV do TikTok estreou na Europa e
     * não há confirmação de disponibilidade/código para o Brasil),
     * "Pluto TV / Tubi" (o ID era do Tubi, não do Pluto) e DIRECTV GO
     * (incerto no Brasil). Pluto TV e TikTok devem ser procurados na
     * loja da TV, não por código chutado.
     */
    public static List<TvApp> catalog() {
        List<TvApp> c = new ArrayList<>();
        add(c, "Netflix", NETFLIX_ID);               // CONFIRMADO na BU8000
        add(c, "Netflix", "11101200001");            // geração antiga
        add(c, "YouTube", YOUTUBE_ID);               // CONFIRMADO na BU8000
        add(c, "YouTube Kids", "3201611010983");
        add(c, "Prime Video", PRIME_VIDEO_ID);       // CONFIRMADO na BU8000
        add(c, "Prime Video", "3201512006785");      // outra geração (404 na BU8000)
        add(c, "Disney+", "3201901017640");          // openHAB + log Roomie
        add(c, "HBO Max", HBO_MAX_ID);               // CONFIRMADO na BU8000
        add(c, "HBO Max", "3201601007230");          // ID antigo do HBO Max
        add(c, "Globoplay", "3201908019022");        // openHAB (app brasileiro)
        add(c, "Paramount+", "3201710014981");       // log Roomie
        add(c, "Apple TV", "3201807016597");         // openHAB + log Roomie
        add(c, "Apple Music", "3201908019041");      // abrir deu 404 na BU8000 (não instalado?)
        add(c, "Spotify", "3201606009684");          // exemplo oficial samsungtvws
        add(c, "Deezer", "121299000101");            // openHAB
        add(c, "TIDAL", "3201805016367");
        add(c, "Plex", "3201512006963");             // samsungtvws
        add(c, "Jellyfin", JELLYFIN_ID);             // relatado, Tizen 6+
        add(c, "Samsung TV Plus", "TVPLUS");         // appId conhecido
        add(c, "Discovery+", "3201803015944");       // incerto
        add(c, "DAZN", "3201806016390");             // openHAB
        add(c, "Telecine", "3201604009182");         // incerto
        add(c, "Internet (navegador)", "3201907018784");
        add(c, "SmartThings", "3201910019378");
        add(c, "Gallery", "3201710015037");
        for (TvApp a : c) a.fromCatalog = true;
        return c;
    }

    /** Um app oferecido para instalar direto da loja (PUT pelo appId). */
    public static final class InstallApp {
        public final String name;
        public final String appId;
        /** true = código com fonte mais fraca; a tela avisa. */
        public final boolean experimental;
        /** Nota curta mostrada na tela (ex.: "grátis", "precisa de conta"). */
        public final String note;

        InstallApp(String name, String appId, boolean experimental, String note) {
            this.name = name;
            this.appId = appId;
            this.experimental = experimental;
            this.note = note;
        }
    }

    /**
     * Apps que a tela Gerenciar apps oferece instalar direto. Só entram
     * códigos com fonte pública razoável (openHAB/homebridge, exemplos
     * samsungtvws, log Roomie) de serviços que existem na loja Samsung
     * do Brasil e que o Bruno ainda NÃO tem instalados (os 4 dele —
     * Netflix, YouTube, HBO Max, Prime Video — ficam fora).
     *
     * v1.5, pelo teste real da v1.4 na BU8000: o PUT de instalar NÃO
     * instala sozinho — ele ABRE A PÁGINA do app na TV (o Bruno viu a
     * página do Disney+ na tela, só exibindo); a confirmação
     * (selecionar "Instalar" + OK) é na própria TV, e baixar app novo
     * pode exigir conta Samsung logada na TV (Samsung Brasil: internet
     * + Samsung Account para baixar/instalar pelo Smart Hub). Disney+
     * e Spotify retornaram HTTP 200 no PUT (códigos existem na loja);
     * Globoplay 3201908019022 retornou 404 duas vezes e a única fonte
     * desse código é a lista openHAB/homebridge — sem código
     * alternativo justificado, o Globoplay SAIU da lista de instalar
     * (continua no catálogo de sondagem, caso ele instale pela loja e
     * o código esteja certo) e a tela manda buscar "Globoplay" na
     * loja da TV. Samsung TV Plus não entra: já vem na TV. Pluto
     * TV/TikTok não entram: sem appId justificado para o Brasil.
     */
    public static List<InstallApp> installCatalog() {
        List<InstallApp> c = new ArrayList<>();
        c.add(new InstallApp("Disney+", "3201901017640", false,
                "precisa de assinatura Disney+"));
        c.add(new InstallApp("Spotify", "3201606009684", false,
                "música; grátis com conta Spotify"));
        c.add(new InstallApp("Paramount+", "3201710014981", false,
                "precisa de assinatura Paramount+"));
        c.add(new InstallApp("Apple TV", "3201807016597", false,
                "filmes e séries Apple; precisa de conta Apple"));
        c.add(new InstallApp("DAZN", "3201806016390", false,
                "esportes; precisa de assinatura DAZN"));
        c.add(new InstallApp("Plex", "3201512006963", false,
                "seus filmes do computador na TV; grátis"));
        c.add(new InstallApp("Jellyfin", JELLYFIN_ID, true,
                "seus filmes do servidor Jellyfin (PC/NAS na"
                        + " rede, porta 8096); grátis"));
        c.add(new InstallApp("Deezer", "121299000101", true,
                "música; código de lista pública, pode variar"));
        c.add(new InstallApp("Telecine", "3201604009182", true,
                "filmes; código incerto para este modelo"));
        c.add(new InstallApp("Discovery+", "3201803015944", true,
                "documentários; código incerto para este modelo"));
        return c;
    }

    /** Mensagem pt-BR do resultado de instalar (PUT), sem jargão cru. */
    public static String installResultMessage(String label, int httpCode) {
        if (httpCode >= 200 && httpCode < 300) {
            // v1.5: provado na BU8000 do Bruno — o PUT abre a página do
            // app na TV, não instala sozinho. A confirmação é na TV.
            return "A página do " + label + " abriu na TV ✓ Use as setas "
                    + "aqui embaixo para selecionar Instalar na tela da TV "
                    + "e aperte o OK grande. Se a TV pedir login da conta "
                    + "Samsung, faça o login nela primeiro — baixar app "
                    + "novo pode exigir a conta.";
        }
        if (httpCode == 404) {
            return "A TV não encontrou o " + label + " na loja para este "
                    + "modelo/região (o código dele não existe na loja da "
                    + "sua TV). Não é erro seu: tente buscar \"" + label
                    + "\" na loja da TV, no passo a passo aqui embaixo.";
        }
        if (httpCode == -1) {
            return "A TV não respondeu ao pedido de instalar o " + label
                    + ". Ela pode estar ocupada; espere alguns segundos e "
                    + "tente de novo, ou use a loja na tela da TV.";
        }
        return "A TV recusou instalar o " + label + " (HTTP " + httpCode
                + "). Use a loja na tela da TV, no passo a passo aqui "
                + "embaixo — e me mande o Diagnóstico se quiser que eu "
                + "investigue.";
    }

    // ------------------------------------------- decisões puras (v1.4)

    /** Chave de preferência "lista completa bloqueada" por TV (MAC > IP). */
    public static String blockedListKey(String mac, String ip) {
        String id = mac != null && mac.trim().length() >= 11
                ? mac.trim().toUpperCase(Locale.US).replace(":", "").replace("-", "")
                : (ip == null ? "desconhecida" : ip.trim());
        return "apps_list_blocked_" + id;
    }

    /** Pular o pedido da lista completa e ir direto ao catálogo? */
    public static boolean shouldSkipFullList(boolean blockedKnown, boolean forceFullList) {
        return blockedKnown && !forceFullList;
    }

    // ---- Conferência de fechamento (v3.10.1) ----
    // Diagnóstico real: fechar a Netflix retornou HTTP -1/null
    // na conferência e o app desistia na 1ª checagem (só
    // repetia com verified=false), ainda contando como
    // fechado. Agora null (TV não respondeu) TAMBÉM repete,
    // poucas vezes com espera, e o estado final é honesto:
    // fechado / ainda aberto / não foi possível confirmar
    // (este último nunca conta como fechado).

    /** Estado honesto depois de pedir p/ fechar um app. */
    public enum CloseCheck {
        CLOSED, STILL_OPEN, UNCONFIRMED
    }

    /** Máximo de checagens de estado após o pedido de fechar. */
    public static final int MAX_CLOSE_CHECKS = 4;

    public static CloseCheck closeCheckState(Boolean verified) {
        if (Boolean.TRUE.equals(verified)) return CloseCheck.CLOSED;
        if (Boolean.FALSE.equals(verified)) {
            return CloseCheck.STILL_OPEN;
        }
        return CloseCheck.UNCONFIRMED;
    }

    /** Conferência de fechamento: vale checar de novo? */
    public static boolean shouldRecheckClose(Boolean verified,
                                             int attempt) {
        // attempt 0-based da checagem já feita. Repete se ainda
        // aberto OU se a TV não respondeu (null/HTTP -1).
        return !Boolean.TRUE.equals(verified)
                && attempt < MAX_CLOSE_CHECKS - 1;
    }

    /** Espera antes da checagem nº attempt (0-based). */
    public static long closeCheckDelayMs(int attempt) {
        long[] delays = {800L, 1000L, 1500L, 2000L};
        if (attempt < 0) return delays[0];
        return delays[Math.min(attempt, delays.length - 1)];
    }

    /** Só fechado confirmado conta como fechado. */
    public static boolean countsAsClosed(CloseCheck state) {
        return state == CloseCheck.CLOSED;
    }

    /** Linha honesta do relatório de fechamento de um app. */
    public static String closeReportLine(String appName, int code,
                                         CloseCheck state) {
        String name = appName == null ? "App" : appName;
        if (state == CloseCheck.CLOSED) {
            return name + ": fechado ✓ (confirmado na TV)";
        }
        if (state == CloseCheck.STILL_OPEN) {
            return name + ": ainda aberto (a TV não fechou)";
        }
        if (code >= 200 && code < 300) {
            return name + ": pedido aceito, mas não foi possível "
                    + "confirmar se fechou";
        }
        if (code == -1) {
            return name + ": a TV não respondeu ao pedido nem à "
                    + "conferência — não foi possível confirmar "
                    + "se fechou";
        }
        return name + ": a TV não permitiu (HTTP " + code
                + ") e não foi possível confirmar se fechou";
    }

    /** Abrir app: repetir uma vez só quando a TV não respondeu (-1). */
    public static boolean shouldRetryLaunch(int httpCode, int attempt) {
        return httpCode == -1 && attempt == 0;
    }

    /** Sondagem do catálogo: repetir uma vez se ninguém respondeu. */
    public static boolean shouldRetryProbe(int answered, int attempt) {
        return answered == 0 && attempt == 0;
    }

    /** Trava simples: um abrir/instalar por vez (toques repetidos ignorados). */
    public static final class BusyGate {
        private boolean busy;
        public synchronized boolean tryAcquire() {
            if (busy) return false;
            busy = true;
            return true;
        }
        public synchronized void release() { busy = false; }
        public synchronized boolean isBusy() { return busy; }
    }

    // --------------------------------- fila de instalação (v1.5)

    /** Fases de uma instalação, do jeito que a BU8000 se comporta. */
    public enum InstallPhase {
        /** PUT aceito: a página do app abriu na TV, falta confirmar lá. */
        PAGE_OPEN,
        /** Aguardando confirmação na TV e/ou download. */
        WAITING_CONFIRM,
        /** Conferido: consta instalado. */
        INSTALLED,
        /** Não apareceu na conferência curta: conferir depois. */
        NOT_YET_PENDING,
        /** PUT recusado/sem resposta. */
        FAILED
    }

    /** Segundos de conferência em primeiro plano antes de virar pendente. */
    public static final int INSTALL_FOREGROUND_VERIFY_SEC = 20;

    public static InstallPhase phaseAfterPut(int httpCode) {
        return httpCode >= 200 && httpCode < 300
                ? InstallPhase.PAGE_OPEN : InstallPhase.FAILED;
    }

    public static InstallPhase phaseAfterVerify(boolean installed, int waitedSec) {
        if (installed) return InstallPhase.INSTALLED;
        return waitedSec < INSTALL_FOREGROUND_VERIFY_SEC
                ? InstallPhase.WAITING_CONFIRM
                : InstallPhase.NOT_YET_PENDING;
    }

    /**
     * Fila de instalações (v1.5): o Bruno toca em vários apps e eles
     * entram na fila, processados um por vez (a página de cada um abre
     * na TV para ele confirmar). Na v1.4 os toques extras eram
     * ignorados durante a conferência de 60s — frustrante e inútil.
     */
    public static final class InstallQueue {
        private final List<InstallApp> waiting = new ArrayList<>();
        private InstallApp current;

        /** false = já está na fila ou sendo processado (não duplica). */
        public synchronized boolean enqueue(InstallApp app) {
            if (app == null || app.appId == null) return false;
            if (current != null && app.appId.equals(current.appId)) return false;
            for (InstallApp a : waiting) {
                if (app.appId.equals(a.appId)) return false;
            }
            waiting.add(app);
            return true;
        }

        /** Próximo da fila vira o atual; null = fila vazia. */
        public synchronized InstallApp next() {
            if (current != null) return current;
            if (waiting.isEmpty()) return null;
            current = waiting.remove(0);
            return current;
        }

        public synchronized void finishCurrent() { current = null; }

        /** Cancela só os que aguardam (o atual termina); retorna quantos. */
        public synchronized int cancelWaiting() {
            int n = waiting.size();
            waiting.clear();
            return n;
        }

        public synchronized boolean isActive() {
            return current != null || !waiting.isEmpty();
        }

        public synchronized String currentName() {
            return current == null ? null : current.name;
        }

        public synchronized List<String> waitingNames() {
            List<String> names = new ArrayList<>();
            for (InstallApp a : waiting) names.add(a.name);
            return names;
        }
    }

    /** Texto da fila para a tela: atual + aguardando, ou vazia. */
    public static String queueStatusText(String currentName,
                                         List<String> waitingNames) {
        if (currentName == null
                && (waitingNames == null || waitingNames.isEmpty())) {
            return "Fila de instalação vazia. Você pode tocar em Instalar "
                    + "em vários apps: eles entram na fila, um por vez.";
        }
        StringBuilder sb = new StringBuilder();
        if (currentName != null) sb.append("Agora: ").append(currentName);
        if (waitingNames != null && !waitingNames.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("Na fila: ");
            for (int i = 0; i < waitingNames.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(waitingNames.get(i));
            }
        }
        return sb.toString();
    }

    // ------------------------- instalações pendentes (v1.5)

    /**
     * Instalação pedida cuja página abriu na TV mas que ainda não
     * constava instalada na conferência curta. Persistida para
     * reconferir depois (botão ou ao abrir Apps da TV), sobrevivendo
     * ao fechamento do app do celular.
     */
    public static final class PendingInstall {
        public final String appId;
        public final String name;
        public final long requestedAtMs;

        public PendingInstall(String appId, String name, long requestedAtMs) {
            this.appId = appId;
            this.name = name;
            this.requestedAtMs = requestedAtMs;
        }
    }

    /** Serializa pendentes: uma linha "appId\t nome\t timestamp" por app. */
    public static String serializePending(List<PendingInstall> pending) {
        StringBuilder sb = new StringBuilder();
        if (pending != null) {
            for (PendingInstall p : pending) {
                if (p == null || p.appId == null) continue;
                String name = p.name == null ? p.appId
                        : p.name.replace('\t', ' ').replace('\n', ' ');
                sb.append(p.appId).append('\t').append(name).append('\t')
                  .append(p.requestedAtMs).append('\n');
            }
        }
        return sb.toString();
    }

    /** Lê pendentes serializados; linhas ruins são ignoradas. Nunca lança. */
    public static List<PendingInstall> deserializePending(String saved) {
        List<PendingInstall> out = new ArrayList<>();
        if (saved == null) return out;
        for (String line : saved.split("\n")) {
            String[] parts = line.split("\t", -1);
            if (parts.length < 3 || parts[0].trim().isEmpty()) continue;
            long ts = 0;
            if (parts.length >= 3) {
                try { ts = Long.parseLong(parts[2].trim()); }
                catch (NumberFormatException ignored) {}
            }
            addPending(out, new PendingInstall(parts[0].trim(),
                    parts[1].trim().isEmpty() ? parts[0].trim() : parts[1].trim(),
                    ts));
        }
        return out;
    }

    /** Adiciona sem duplicar pelo appId (atualiza nome/timestamp). */
    public static void addPending(List<PendingInstall> pending,
                                  PendingInstall item) {
        if (pending == null || item == null || item.appId == null) return;
        removePending(pending, item.appId);
        pending.add(item);
    }

    public static boolean removePending(List<PendingInstall> pending,
                                        String appId) {
        if (pending == null || appId == null) return false;
        return pending.removeIf(p -> appId.equals(p.appId));
    }

    /** Nomes dos pendentes que já constam na lista de instalados. */
    public static List<String> pendingNowInstalled(
            List<PendingInstall> pending, List<TvApp> installed) {
        List<String> found = new ArrayList<>();
        if (pending == null || installed == null) return found;
        for (PendingInstall p : pending) {
            for (TvApp a : installed) {
                if (a != null && p.appId.equals(a.appId)) {
                    found.add(p.name);
                    break;
                }
            }
        }
        return found;
    }

    // ------------------------- autorrelato da loja (v1.5)

    /** Linha de diagnóstico do autorrelato de uma rota da loja. */
    public static String storeSelfReport(String routeName, boolean appeared) {
        return "autorrelato: " + (routeName == null || routeName.isEmpty()
                ? "nenhuma tentativa ainda" : routeName)
                + " -> " + (appeared
                        ? "Bruno disse que APARECEU algo na TV"
                        : "Bruno disse que NÃO apareceu nada na TV");
    }

    /** Linha de diagnóstico do autorrelato do texto digitado. */
    public static String keyboardSelfReport(boolean appeared) {
        return "autorrelato: texto digitado -> " + (appeared
                ? "Bruno disse que o texto APARECEU na TV"
                : "Bruno disse que o texto NÃO apareceu na TV");
    }

    private static void add(List<TvApp> c, String name, String appId) {
        c.add(new TvApp(appId, name));
    }

    /**
     * Funde resultados da sondagem: um app por nome (quando dois IDs
     * candidatos do mesmo app respondem, fica o primeiro) e um por appId.
     */
    public static List<TvApp> mergeCatalogResults(List<TvApp> found) {
        Map<String, TvApp> byName = new LinkedHashMap<>();
        Map<String, TvApp> byId = new LinkedHashMap<>();
        if (found != null) {
            for (TvApp a : found) {
                if (a == null || a.appId == null) continue;
                String nameKey = normalize(a.displayName());
                if (byId.containsKey(a.appId) || byName.containsKey(nameKey)) continue;
                byId.put(a.appId, a);
                byName.put(nameKey, a);
            }
        }
        List<TvApp> apps = new ArrayList<>(byId.values());
        sortByName(apps);
        return apps;
    }

    // ------------------------------------------------- fechar apps (v1.3)

    /** Apps que a TV informou como abertos (rodando ou visíveis). */
    public static List<TvApp> runningApps(List<TvApp> apps) {
        List<TvApp> out = new ArrayList<>();
        if (apps != null) {
            for (TvApp a : apps) {
                if (a != null && (Boolean.TRUE.equals(a.running)
                        || Boolean.TRUE.equals(a.visible))) out.add(a);
            }
        }
        return out;
    }

    /** App em primeiro plano (visível), ou null se a TV não informou. */
    public static TvApp foregroundApp(List<TvApp> apps) {
        if (apps != null) {
            for (TvApp a : apps) {
                if (a != null && Boolean.TRUE.equals(a.visible)) return a;
            }
        }
        return null;
    }

    /**
     * Qual app manter ao fechar os outros: o visível; senão a Netflix se
     * estiver aberta (pedido do Bruno); senão null (ele escolhe na tela).
     */
    public static TvApp chooseKeep(List<TvApp> apps) {
        TvApp fg = foregroundApp(apps);
        if (fg != null) return fg;
        for (TvApp a : runningApps(apps)) {
            if ("netflix".equals(normalize(a.displayName()))) return a;
        }
        return null;
    }

    /** Abertos para fechar: todos os rodando, menos o que fica (keepId). */
    public static List<TvApp> appsToClose(List<TvApp> apps, String keepId) {
        List<TvApp> out = new ArrayList<>();
        for (TvApp a : runningApps(apps)) {
            if (keepId == null || !keepId.equals(a.appId)) out.add(a);
        }
        return out;
    }

    /**
     * Estado de GET /api/v2/applications/<id> para conferir se fechou.
     * Retorna app só com running/visible (podem ser null se a TV não
     * informou), ou null sem resposta utilizável. Nunca lança.
     */
    public static TvApp parseAppStatus(String appId, int httpCode, String body) {
        if (httpCode != 200 || body == null) return null;
        TvApp app = new TvApp(appId, SamsungProtocol.jsonString(body, "name"));
        app.visible = jsonBoolOrInt(body, "visible");
        Boolean running = jsonBoolOrInt(body, "running");
        if (running == null) running = jsonBoolOrInt(body, "is_running");
        app.running = running;
        return app;
    }

    /** true = conferido fechado; false = continua aberto; null = não deu pra saber. */
    public static Boolean isClosed(TvApp status) {
        if (status == null) return null;
        if (Boolean.TRUE.equals(status.running)
                || Boolean.TRUE.equals(status.visible)) return Boolean.FALSE;
        if (Boolean.FALSE.equals(status.running)
                || Boolean.FALSE.equals(status.visible)) return Boolean.TRUE;
        return null;
    }

    // ------------------------------------------------------------- utilidades

    public static void sortByName(List<TvApp> apps) {
        Collections.sort(apps, (a, b) ->
                normalize(a.displayName()).compareTo(normalize(b.displayName())));
    }

    /** Minúsculas sem acento, para ordenar/buscar ("Globoplay" ~ "globo"). */
    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).trim();
    }

    public static List<TvApp> filter(List<TvApp> apps, String query) {
        List<TvApp> out = new ArrayList<>();
        if (apps == null) return out;
        String q = normalize(query);
        for (TvApp a : apps) {
            if (q.isEmpty()
                    || normalize(a.displayName()).contains(q)
                    || (a.appId != null && a.appId.contains(q))) {
                out.add(a);
            }
        }
        return out;
    }

    /** Texto compartilhável: um app por linha, "Nome — appId". */
    public static String exportText(List<TvApp> apps, boolean fullList,
                                    String tvLabel) {
        StringBuilder sb = new StringBuilder();
        sb.append("Apps da TV do Bruno");
        if (tvLabel != null && !tvLabel.trim().isEmpty())
            sb.append(" (").append(tvLabel.trim()).append(")");
        sb.append("\n");
        sb.append(fullList
                ? "Lista completa informada pela TV: "
                : "Lista parcial (catálogo de apps conhecidos sondado na TV): ");
        sb.append(apps == null ? 0 : apps.size()).append(" app(s)\n\n");
        if (apps != null) {
            for (TvApp a : apps) {
                sb.append("• ").append(a.displayName())
                  .append(" — ").append(a.appId);
                if (Boolean.TRUE.equals(a.running)) sb.append(" (aberto agora)");
                if (Boolean.TRUE.equals(a.locked)) sb.append(" (bloqueado)");
                sb.append("\n");
            }
        }
        return sb.toString();
    }
}
