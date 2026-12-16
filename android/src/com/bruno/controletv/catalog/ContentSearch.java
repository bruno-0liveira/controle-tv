package com.bruno.controletv.catalog;

import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.domain.PhoneApps;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * "Buscar filme/série" (v2.1): o Bruno escolhe o título e o serviço
 * ("assistir Duna no HBO Max", "procurar Matrix na Netflix") e o app
 * abre a BUSCA daquele serviço já preenchida.
 *
 * Verdade técnica (pesquisada; ver README): Netflix, Prime Video e
 * Max não oferecem API pública para um app de terceiros navegar no
 * catálogo, escolher o filme e mandar tocar no Chromecast — o
 * conteúdo é protegido (DRM) e quem transmite é o aplicativo
 * oficial, com a conta dele, pelo botão Cast de dentro dele. O
 * caminho legítimo mais perto do pedido é o deep link de busca:
 * abrir o serviço (no celular, contexto Chromecast; na TV Samsung,
 * contexto televisão) já na tela de busca do título, para ele só
 * tocar no filme — e, no celular, tocar no Cast para o
 * Chromecast. Nada de contornar DRM, raspar credencial ou usar API
 * privada não oficial.
 *
 * Lógica pura, testável na JVM: catálogo de serviços, montagem do
 * endereço de busca e histórico de buscas de conteúdo.
 */
public final class ContentSearch {
    private ContentSearch() {}

    public static final class Service {
        public final String name;
        /** Modelo do endereço de busca; {q} = título codificado. */
        public final String searchUrlTemplate;
        /** appId equivalente na Samsung, ou null. */
        public final String tvAppId;

        Service(String name, String searchUrlTemplate, String tvAppId) {
            this.name = name;
            this.searchUrlTemplate = searchUrlTemplate;
            this.tvAppId = tvAppId;
        }

        /** App do celular correspondente (para abrir/guiar Cast). */
        public PhoneApps.PhoneApp phoneApp() {
            return PhoneApps.byName(name);
        }
    }

    private static final List<Service> SERVICES = new ArrayList<>();
    static {
        SERVICES.add(new Service("Netflix",
                "https://www.netflix.com/search?q={q}",
                TvApps.NETFLIX_ID));
        SERVICES.add(new Service("HBO Max",
                "https://play.max.com/search?q={q}",
                TvApps.HBO_MAX_ID));
        SERVICES.add(new Service("Prime Video",
                "https://www.primevideo.com/search?phrase={q}",
                TvApps.PRIME_VIDEO_ID));
        SERVICES.add(new Service("Disney+",
                "https://www.disneyplus.com/search?q={q}",
                "3201901017640"));
        SERVICES.add(new Service("Globoplay",
                "https://globoplay.globo.com/busca/?q={q}",
                "3201908019022"));
        SERVICES.add(new Service("Paramount+",
                "https://www.paramountplus.com/search/?q={q}",
                "3201710014981"));
        SERVICES.add(new Service("Apple TV",
                "https://tv.apple.com/br/search?term={q}",
                "3201807016597"));
        SERVICES.add(new Service("Spotify",
                "https://open.spotify.com/search/{q}",
                "3201606009684"));
    }

    public static List<Service> services() {
        return Collections.unmodifiableList(SERVICES);
    }

    /** Serviço pelo nome (sem acento/caixa, apelidos), ou null. */
    public static Service byName(String name) {
        if (name == null) return null;
        String n = TvApps.normalize(name).trim();
        for (Service s : SERVICES) {
            if (TvApps.normalize(s.name).equals(n)) return s;
        }
        if (n.equals("max") || n.equals("hbo")) return byName("HBO Max");
        if (n.equals("prime") || n.equals("amazon")) {
            return byName("Prime Video");
        }
        if (n.equals("disney")) return byName("Disney+");
        if (n.equals("paramount")) return byName("Paramount+");
        if (n.equals("globo")) return byName("Globoplay");
        if (n.equals("apple")) return byName("Apple TV");
        return null;
    }

    /** Título utilizável? (não vazio, não genérico "filme"/"série") */
    public static boolean isUsableTitle(String title) {
        if (title == null) return false;
        String t = TvApps.normalize(title).trim()
                .replaceAll(" +", " ");
        if (t.isEmpty()) return false;
        return !t.equals("filme") && !t.equals("filmes")
                && !t.equals("serie") && !t.equals("series")
                && !t.equals("video") && !t.equals("videos")
                && !t.equals("musica") && !t.equals("desenho");
    }

    /**
     * Uma rota de busca (v2.2 deep link; v2.3 também intent de
     * busca do Android). No teste real, os endereços https/nflx/
     * app.primevideo abriram Netflix/Prime mas NÃO buscaram
     * (tela inicial). Por isso as rotas agora incluem os intents
     * de busca que o Android define para isso — o Netflix do
     * celular registra android.intent.action.SEARCH (atividades
     * SearchActivity/PortraitSearchActivity no manifesto dele,
     * relatado na comunidade Home Assistant) — e o Bruno pode
     * ciclar as rotas com "Tentar outro caminho" e marcar a que
     * funcionou; a marcada vira a primeira nas próximas buscas
     * daquele serviço. O título vai copiado como reserva.
     */
    public static final class DeepLink {
        /** Rótulo curto para o diagnóstico. */
        public final String label;
        /** Endereço (rotas VIEW); null nas rotas de intent. */
        public final String url;
        /** Fixar no pacote do app oficial (se instalado). */
        public final boolean pinPackage;
        /**
         * Ação do intent: VIEW (endereço), SEARCH
         * (android.intent.action.SEARCH + SearchManager.QUERY),
         * WEB_SEARCH, VIDEO_PLAY_FROM_SEARCH
         * (android.media.action.VIDEO_PLAY_FROM_SEARCH) ou
         * GMS_SEARCH (com.google.android.gms.actions.SEARCH_ACTION
         * + extra "query").
         */
        public final String action;
        /** Título a buscar (rotas de intent); null nas VIEW. */
        public final String query;

        DeepLink(String label, String url, boolean pinPackage) {
            this(label, url, pinPackage, "VIEW", null);
        }

        DeepLink(String label, String url, boolean pinPackage,
                 String action, String query) {
            this.label = label;
            this.url = url;
            this.pinPackage = pinPackage;
            this.action = action;
            this.query = query;
        }

        public boolean isIntentSearch() {
            return !"VIEW".equals(action);
        }
    }

    /**
     * Rotas de busca por serviço, melhor evidência primeiro:
     * - Netflix: intent ACTION_SEARCH fixado no pacote primeiro
     *   (o app registra essa ação para a tela de busca dele);
     *   depois nflx://www.netflix.com/search, https fixado,
     *   VIDEO_PLAY_FROM_SEARCH, busca do Google (GMS) e https
     *   livre.
     * - Prime Video: ACTION_SEARCH e VIDEO_PLAY_FROM_SEARCH
     *   fixados (a Amazon não documenta busca de terceiros e há
     *   relatos de bloqueio a deep link — fórum Plex; se nenhum
     *   intent resolver, cai para os endereços), depois
     *   app.primevideo.com, primevideo.com, amazon.com.br e
     *   amazon.com (busca de vídeo), aiv:// e https livre.
     * - HBO Max: ACTION_SEARCH fixado, hbomax://deeplink/search
     *   (esquema confirmado pela comunidade; caminho de busca
     *   não documentado), play.max.com, play.hbomax.com, GMS e
     *   https livre.
     * - Demais: ACTION_SEARCH fixado, https fixado, https livre.
     * Rota que não resolve (exceção) cai para a próxima; rota que
     * abre na tela inicial sem buscar só o Bruno vê — por isso o
     * ciclo "Tentar outro caminho" + "Esse funcionou".
     */
    public static List<DeepLink> searchVariants(Service service,
                                                String title) {
        List<DeepLink> out = new ArrayList<>();
        if (service == null || !isUsableTitle(title)) return out;
        String t = title.trim();
        String q = urlEncode(t);
        String web = searchUrl(service, title);
        // v3.3 (pesquisa + teste real do Bruno): nenhum dos
        // três documenta deep link de BUSCA; os app links
        // reivindicam o caminho /search (Netflix), play.max.com
        // (Max) e app.primevideo.com (Prime). No aparelho dele
        // a rota https fixada no pacote abre o campo de busca
        // mas não preenche/executa, e as rotas de intent dão
        // ActivityNotFound. Ordem nova: https-pacote primeiro
        // (a que abre), hosts/parâmetros alternativos depois,
        // intents por último (e o que falhar é podado por
        // serviço/versão — ver failedVariants).
        if (service.name.equals("Netflix")) {
            out.add(new DeepLink("https-busca-pacote", web, true));
            out.add(new DeepLink("https-busca-query-pacote",
                    "https://www.netflix.com/search?query=" + q,
                    true));
            out.add(new DeepLink("nflx-busca",
                    "nflx://www.netflix.com/search?q=" + q, true));
            out.add(new DeepLink("intent-busca", null, true,
                    "SEARCH", t));
            out.add(new DeepLink("intent-video-busca", null, true,
                    "VIDEO_PLAY_FROM_SEARCH", t));
            out.add(new DeepLink("intent-google-busca", null, true,
                    "GMS_SEARCH", t));
            out.add(new DeepLink("https-busca-livre", web, false));
        } else if (service.name.equals("HBO Max")) {
            out.add(new DeepLink("https-busca-pacote", web, true));
            out.add(new DeepLink("https-hbomax-busca-pacote",
                    "https://play.hbomax.com/search?q=" + q, true));
            out.add(new DeepLink("https-max-busca-pacote",
                    "https://www.max.com/search?q=" + q, true));
            out.add(new DeepLink("hbomax-deeplink-busca",
                    "hbomax://deeplink/search?q=" + q, true));
            out.add(new DeepLink("intent-busca", null, true,
                    "SEARCH", t));
            out.add(new DeepLink("intent-google-busca", null, true,
                    "GMS_SEARCH", t));
            out.add(new DeepLink("https-busca-livre", web, false));
        } else if (service.name.equals("Prime Video")) {
            out.add(new DeepLink("app-primevideo-busca-pacote",
                    "https://app.primevideo.com/search?phrase=" + q,
                    true));
            out.add(new DeepLink("https-busca-pacote", web, true));
            out.add(new DeepLink("amazon-br-video-busca-pacote",
                    "https://www.amazon.com.br/gp/video/search"
                            + "?phrase=" + q, true));
            out.add(new DeepLink("amazon-video-busca-pacote",
                    "https://www.amazon.com/gp/video/search?phrase="
                            + q, true));
            out.add(new DeepLink("aiv-busca",
                    "aiv://search?phrase=" + q, true));
            out.add(new DeepLink("intent-busca", null, true,
                    "SEARCH", t));
            out.add(new DeepLink("intent-video-busca", null, true,
                    "VIDEO_PLAY_FROM_SEARCH", t));
            out.add(new DeepLink("intent-google-busca", null, true,
                    "GMS_SEARCH", t));
            out.add(new DeepLink("https-busca-livre", web, false));
        } else {
            out.add(new DeepLink("https-busca-pacote", web, true));
            out.add(new DeepLink("intent-busca", null, true,
                    "SEARCH", t));
            out.add(new DeepLink("https-busca-livre", web, false));
        }
        return out;
    }

    /**
     * Rotas com a preferida (a que o Bruno marcou "esse
     * funcionou") primeiro, mantendo a ordem das demais.
     */
    public static List<DeepLink> orderedVariants(Service service,
            String title, String preferredLabel) {
        List<DeepLink> variants = searchVariants(service, title);
        if (preferredLabel == null || preferredLabel.isEmpty()) {
            return variants;
        }
        List<DeepLink> out = new ArrayList<>();
        for (DeepLink v : variants) {
            if (preferredLabel.equals(v.label)) out.add(v);
        }
        for (DeepLink v : variants) {
            if (!preferredLabel.equals(v.label)) out.add(v);
        }
        return out;
    }

    /**
     * Rotas ordenadas pulando as que já falharam de forma
     * permanente (ActivityNotFound) neste serviço/pacote/
     * versão do app (v3.3, diagnóstico real: as 2 primeiras
     * rotas de Netflix/Prime/HBO não resolvem; a https com
     * pacote abre). App atualizou = versão muda = tenta de
     * novo. Se tudo falhou, devolve a lista cheia.
     */
    public static List<DeepLink> orderedVariants(Service service,
            String title, String preferredLabel,
            java.util.Set<String> failedLabels) {
        List<DeepLink> ordered = orderedVariants(service, title,
                preferredLabel);
        if (failedLabels == null || failedLabels.isEmpty()) {
            return ordered;
        }
        List<DeepLink> out = new ArrayList<>();
        for (DeepLink v : ordered) {
            if (!failedLabels.contains(v.label)) out.add(v);
        }
        return out.isEmpty() ? ordered : out;
    }

    // Falhas permanentes: "Netflix|com.netflix...|123=intent-busca,nflx-busca;..."
    private static String failedKey(String serviceName,
                                    String pkg, long appVersion) {
        return serviceName + "|" + (pkg == null ? "" : pkg)
                + "|" + appVersion;
    }

    public static java.util.Set<String> failedVariants(
            String stored, String serviceName, String pkg,
            long appVersion) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (stored == null) return out;
        String key = failedKey(serviceName, pkg, appVersion);
        for (String part : stored.split(";", -1)) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).trim().equals(key)) {
                for (String label : part.substring(eq + 1)
                        .split(",", -1)) {
                    if (!label.trim().isEmpty()) {
                        out.add(label.trim());
                    }
                }
            }
        }
        return out;
    }

    public static String withFailedVariant(String stored,
            String serviceName, String pkg, long appVersion,
            String label) {
        java.util.Set<String> labels = failedVariants(stored,
                serviceName, pkg, appVersion);
        labels.add(label);
        String key = failedKey(serviceName, pkg, appVersion);
        StringBuilder sb = new StringBuilder();
        if (stored != null) {
            for (String part : stored.split(";", -1)) {
                int eq = part.indexOf('=');
                if (eq > 0 && !part.substring(0, eq).trim()
                        .equals(key) && !part.trim().isEmpty()) {
                    if (sb.length() > 0) sb.append(';');
                    sb.append(part.trim());
                }
            }
        }
        if (sb.length() > 0) sb.append(';');
        sb.append(key).append('=')
                .append(String.join(",", labels));
        return sb.toString();
    }

    /** Próximo índice do ciclo "Tentar outro caminho". */
    public static int nextVariantIndex(int current, int count) {
        if (count <= 0) return -1;
        if (current < 0 || current >= count) return 0;
        return (current + 1) % count;
    }

    // Preferência de rota por serviço, guardada como
    // "Netflix=intent-busca;Prime Video=aiv-busca" nas prefs.
    public static String preferredVariant(String stored,
                                          String serviceName) {
        if (stored == null || serviceName == null) return null;
        for (String part : stored.split(";", -1)) {
            int eq = part.indexOf('=');
            if (eq > 0 && part.substring(0, eq).trim()
                    .equals(serviceName)) {
                String label = part.substring(eq + 1).trim();
                return label.isEmpty() ? null : label;
            }
        }
        return null;
    }

    public static String withPreferredVariant(String stored,
            String serviceName, String label) {
        StringBuilder sb = new StringBuilder();
        if (stored != null) {
            for (String part : stored.split(";", -1)) {
                int eq = part.indexOf('=');
                if (eq > 0 && !part.substring(0, eq).trim()
                        .equals(serviceName)) {
                    if (sb.length() > 0) sb.append(';');
                    sb.append(part.trim());
                }
            }
        }
        if (serviceName != null && label != null
                && !label.isEmpty()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(serviceName).append('=').append(label);
        }
        return sb.toString();
    }

    /** Endereço de busca do serviço para o título, ou null. */
    public static String searchUrl(Service service, String title) {
        if (service == null || !isUsableTitle(title)) return null;
        return service.searchUrlTemplate.replace("{q}",
                urlEncode(title.trim()));
    }

    static String urlEncode(String s) {
        try {
            // URLEncoder usa '+' para espaço (formulário); nos
            // endereços de busca %20 é o mais aceito.
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return s.replace(" ", "%20");
        }
    }

    // ---------------- Histórico de buscas de conteúdo ----------------

    /** Uma busca recente: título + serviço (para repetir com 1 toque). */
    public static final class Recent {
        public final String title;
        public final String serviceName;

        public Recent(String title, String serviceName) {
            this.title = title;
            this.serviceName = serviceName;
        }

        public String label() {
            return "\"" + title + "\""
                    + (serviceName == null || serviceName.isEmpty()
                            ? "" : " · " + serviceName);
        }
    }

    private static final String SEP = "\u0001";
    private static final String FIELD = "\u0002";
    public static final int MAX_RECENT = 10;

    /** Acrescenta no topo, sem duplicar, no máximo MAX_RECENT. */
    public static List<Recent> addRecent(List<Recent> current,
                                         String title,
                                         String serviceName) {
        List<Recent> out = new ArrayList<>();
        if (isUsableTitle(title)) {
            out.add(new Recent(title.trim(),
                    serviceName == null ? "" : serviceName.trim()));
        }
        if (current != null) {
            for (Recent r : current) {
                if (out.size() >= MAX_RECENT) break;
                boolean dup = !out.isEmpty()
                        && TvApps.normalize(r.title).equals(
                                TvApps.normalize(out.get(0).title))
                        && TvApps.normalize(r.serviceName).equals(
                                TvApps.normalize(out.get(0).serviceName));
                if (!dup) out.add(r);
            }
        }
        return out;
    }

    public static String encodeRecent(List<Recent> recents) {
        StringBuilder sb = new StringBuilder();
        if (recents != null) {
            for (Recent r : recents) {
                if (sb.length() > 0) sb.append(SEP);
                sb.append(r.title.replace(SEP, " ").replace(FIELD, " "))
                  .append(FIELD)
                  .append(r.serviceName.replace(SEP, " ")
                          .replace(FIELD, " "));
            }
        }
        return sb.toString();
    }

    public static List<Recent> decodeRecent(String stored) {
        List<Recent> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String part : stored.split(SEP, -1)) {
            if (part.isEmpty()) continue;
            String[] fields = part.split(FIELD, -1);
            String title = fields[0].trim();
            String service = fields.length > 1 ? fields[1].trim() : "";
            if (isUsableTitle(title)) out.add(new Recent(title, service));
            if (out.size() >= MAX_RECENT) break;
        }
        return out;
    }
}
