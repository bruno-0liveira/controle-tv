package com.bruno.controletv.domain;

import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.voice.VoiceCommands;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Contexto do aparelho selecionado (v2.0, pedido explícito do Bruno):
 * "quando estiver usando televisão e eu selecionar HBO, Netflix ou
 * qualquer outro aplicativo, que ele execute na televisão. Quando eu
 * estiver utilizando Chromecast, que ele use o aplicativo do aparelho
 * celular."
 *
 * Lógica pura (testável na JVM): uma grade única de serviços — união
 * dos apps mapeados na TV Samsung, do catálogo de instalar na TV e
 * dos aplicativos de streaming do celular — e o roteamento de cada
 * toque/comando de voz conforme o contexto:
 *
 *   Samsung selecionada  -> abre o app NA TV (se não estiver
 *                           instalado e houver código de instalar,
 *                           oferece o instalar guiado).
 *   Chromecast selecionado -> abre o app DO CELULAR e orienta o
 *                           Cast para o Chromecast (DRM: quem
 *                           transmite é o botão Cast do próprio
 *                           app). Exceção: YouTube toca direto no
 *                           Chromecast, como já funcionava.
 *
 * Citar o aparelho na frase ("na TV", "no Chromecast", "no celular")
 * vence o contexto selecionado.
 */
public final class DeviceContext {
    private DeviceContext() {}

    public enum Context { SAMSUNG, CHROMECAST }

    public enum Action {
        /** Abrir o aplicativo na TV Samsung. */
        OPEN_ON_TV,
        /** Não confirmado na TV: oferecer instalar guiado na TV. */
        INSTALL_ON_TV,
        /** Abrir o aplicativo do celular + passo a passo do Cast. */
        OPEN_PHONE_CAST,
        /** YouTube direto no Chromecast (sem passar pelo celular). */
        OPEN_YOUTUBE_CAST,
        /** Sem app no celular: Play Store ou abrir na Samsung. */
        PLAY_STORE_OR_TV,
        /** Sem caminho conhecido para este serviço neste contexto. */
        UNAVAILABLE
    }

    /** Um serviço na grade única (Netflix, HBO Max, ...). */
    public static final class Service {
        public final String name;
        /** appId na Samsung, ou null se não conhecemos. */
        public String tvAppId;
        /** Confirmado instalado na TV (mapeado/sondado). */
        public boolean onTv;
        /** TV informou que está aberto agora. */
        public boolean running;
        /** App equivalente no catálogo do celular, ou null. */
        public PhoneApps.PhoneApp phoneApp;
        /** O app do celular está instalado neste aparelho. */
        public boolean phoneInstalled;
        /** Entrada do catálogo "instalar na TV", ou null. */
        public TvApps.InstallApp installApp;

        Service(String name) { this.name = name; }

        public boolean isYouTube() {
            return TvApps.YOUTUBE_ID.equals(tvAppId)
                    || "youtube".equals(key(name));
        }
    }

    /** Ordem de exibição: o que o Bruno mais usa primeiro. */
    private static final String[] PREFERRED = {
            "Netflix", "HBO Max", "Prime Video", "YouTube", "Disney+",
            "Globoplay", "Plex", "Spotify", "Paramount+", "Apple TV",
            "DAZN", "Telecine", "Discovery+", "Deezer"
    };

    /** Chave de comparação: sem acento/caixa/pontuação. */
    static String key(String name) {
        return TvApps.normalize(name == null ? "" : name)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll(" +", " ").trim();
    }

    /** Nome canônico: "Max"/"HBO" = HBO Max, "Amazon" = Prime Video... */
    static String canonical(String name) {
        String k = key(name);
        switch (k) {
            case "max": case "hbo": case "hbo max": return "HBO Max";
            case "amazon": case "amazon prime": case "prime":
            case "prime video": return "Prime Video";
            case "disney": case "disney plus": return "Disney+";
            case "globo play": case "globoplay": return "Globoplay";
            case "paramount": case "paramount plus": return "Paramount+";
            case "discovery": case "discovery plus": return "Discovery+";
            case "you tube": case "youtube": return "YouTube";
            case "apple tv": case "apple": return "Apple TV";
            default:
                return name == null ? "" : name.trim();
        }
    }

    /**
     * Funde as três fontes numa grade só, sem duplicar serviço:
     * apps confirmados na TV, catálogo do celular (com quais estão
     * instalados) e catálogo de instalar na TV.
     */
    public static List<Service> merge(List<TvApps.TvApp> tvApps,
                                      Set<String> installedPhoneNames) {
        Map<String, Service> byKey = new LinkedHashMap<>();
        // 1) Catálogo do celular: garante os serviços principais na
        //    grade mesmo antes de mapear a TV.
        for (PhoneApps.PhoneApp app : PhoneApps.catalog()) {
            Service s = get(byKey, app.name);
            s.phoneApp = app;
            s.phoneInstalled = installedPhoneNames != null
                    && installedPhoneNames.contains(app.name);
            if (s.tvAppId == null) s.tvAppId = app.tvAppId;
        }
        // 2) Catálogo de instalar na TV.
        for (TvApps.InstallApp app : TvApps.installCatalog()) {
            Service s = get(byKey, app.name);
            s.installApp = app;
            if (s.tvAppId == null) s.tvAppId = app.appId;
        }
        // 3) Apps confirmados na TV (mapeados/sondados): marcam
        //    onTv/running e trazem serviços fora dos catálogos.
        if (tvApps != null) {
            for (TvApps.TvApp app : tvApps) {
                if (app == null) continue;
                Service s = null;
                // Casa primeiro pelo appId (nome da TV pode variar).
                if (app.appId != null) {
                    for (Service cand : byKey.values()) {
                        if (app.appId.equals(cand.tvAppId)) {
                            s = cand;
                            break;
                        }
                    }
                }
                if (s == null) s = get(byKey, app.displayName());
                s.onTv = true;
                if (app.appId != null) s.tvAppId = app.appId;
                if (Boolean.TRUE.equals(app.running)
                        || Boolean.TRUE.equals(app.visible)) {
                    s.running = true;
                }
            }
        }
        List<Service> out = new ArrayList<>(byKey.values());
        out.sort((a, b) -> {
            int ia = preferredIndex(a.name);
            int ib = preferredIndex(b.name);
            if (ia != ib) return Integer.compare(ia, ib);
            return key(a.name).compareTo(key(b.name));
        });
        return out;
    }

    private static Service get(Map<String, Service> byKey, String name) {
        String canon = canonical(name);
        String k = key(canon);
        Service s = byKey.get(k);
        if (s == null) {
            s = new Service(canon);
            byKey.put(k, s);
        }
        return s;
    }

    private static int preferredIndex(String name) {
        String k = key(canonical(name));
        for (int i = 0; i < PREFERRED.length; i++) {
            if (key(PREFERRED[i]).equals(k)) return i;
        }
        return PREFERRED.length;
    }

    /** Serviço pelo nome falado ou appId da TV, ou null. */
    public static Service find(List<Service> services, String name,
                               String tvAppId) {
        if (services == null) return null;
        if (tvAppId != null) {
            for (Service s : services) {
                if (tvAppId.equals(s.tvAppId)) return s;
            }
        }
        if (name != null) {
            String k = key(canonical(name));
            for (Service s : services) {
                if (key(s.name).equals(k)) return s;
            }
        }
        return null;
    }

    /** O que acontece ao tocar/falar este serviço neste contexto. */
    public static Action route(Service s, Context context) {
        if (s == null) return Action.UNAVAILABLE;
        if (context == Context.CHROMECAST) {
            if (s.isYouTube()) return Action.OPEN_YOUTUBE_CAST;
            if (s.phoneApp != null && s.phoneInstalled) {
                return Action.OPEN_PHONE_CAST;
            }
            if (s.phoneApp != null) return Action.PLAY_STORE_OR_TV;
            // Serviço só da TV (ex.: navegador): sem app do celular,
            // o caminho é abrir na Samsung.
            return s.tvAppId != null ? Action.PLAY_STORE_OR_TV
                    : Action.UNAVAILABLE;
        }
        // Samsung: executa na televisão.
        if (s.onTv) return Action.OPEN_ON_TV;
        if (s.installApp != null) return Action.INSTALL_ON_TV;
        if (s.tvAppId != null) return Action.OPEN_ON_TV;
        return Action.UNAVAILABLE;
    }

    /** Selo de disponibilidade do bloco: "na TV · no celular" etc. */
    public static String badge(Service s) {
        StringBuilder sb = new StringBuilder();
        if (s.onTv) sb.append("na TV");
        if (s.phoneInstalled) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("no celular");
        }
        if (sb.length() == 0) {
            sb.append(s.installApp != null
                    ? "para instalar na TV" : "não confirmado");
        }
        if (s.running) sb.append(" · ● aberto agora");
        return sb.toString();
    }

    /** Subtítulo do bloco: o que o toque vai fazer, sem surpresa. */
    public static String subtitle(Service s, Context context) {
        switch (route(s, context)) {
            case OPEN_ON_TV: return "Abre na TV";
            case INSTALL_ON_TV: return "Instalar na TV";
            case OPEN_PHONE_CAST:
                return "Abre no celular p/ transmitir";
            case OPEN_YOUTUBE_CAST: return "Abre no Chromecast";
            case PLAY_STORE_OR_TV:
                return s.phoneApp != null
                        ? "Sem app no celular — opções"
                        : "Só na TV — opções";
            default: return "Indisponível neste aparelho";
        }
    }

    /**
     * Aparelho citado explicitamente na frase, ou null se a frase não
     * cita nenhum (aí vale o contexto selecionado). "no celular" é
     * contexto Chromecast: abre o app do celular para transmitir.
     */
    public static Context explicitContext(String heard) {
        String n = " " + VoiceCommands.norm(heard) + " ";
        if (n.contains(" chromecast ") || n.contains(" chrome cast ")
                || n.contains(" cromecast ") || n.contains(" celular ")
                || n.contains(" telefone ") || n.contains(" aparelho ")) {
            return Context.CHROMECAST;
        }
        if (n.contains(" na tv ") || n.contains(" na televisao ")
                || n.contains(" na samsung ") || n.contains(" pela tv ")
                || n.contains(" na tela da tv ")) {
            return Context.SAMSUNG;
        }
        return null;
    }

    /** Contexto efetivo: o citado na frase vence o selecionado. */
    public static Context effectiveContext(String heard,
                                           Context selected) {
        Context explicit = explicitContext(heard);
        return explicit != null ? explicit : selected;
    }

    public static String label(Context context) {
        return context == Context.CHROMECAST
                ? "Chromecast" : "TV Samsung";
    }
}
