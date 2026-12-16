package com.bruno.controletv.domain;

/**
 * Identificação de aparelhos no Início (v3.1, pedido do
 * Bruno): "o que o aplicativo identificar primeiro, seja
 * televisão ou Chromecast. Caso apareça os dois conectados,
 * apareça um botão para o usuário selecionar qual ele quer.
 * Caso só tenha apenas um conectado, já identifica
 * automaticamente."
 *
 * Lógica pura, testável na JVM: a tela sonda Samsung e
 * Chromecast em paralelo e esta classe decide o que mostrar
 * — destaque único, seletor "Onde você quer assistir?" ou
 * estado vazio — sem piscar quando um aparelho some/aparece.
 */
public final class DeviceHome {
    private DeviceHome() {}

    public enum Device { SAMSUNG, CHROMECAST, NONE }

    public enum Presence {
        SEARCHING, NONE, TV_ONLY, CAST_ONLY, BOTH
    }

    /** Janela anti-piscada ao trocar o destaque no Início. */
    public static final long DEBOUNCE_MS = 1500;

    /** Chave da escolha lembrada (SharedPreferences). */
    public static final String KEY_CHOICE = "home_device_choice";

    public static final class Decision {
        public final Presence presence;
        /** Primeiro identificado na rede (pré-seleção). */
        public final Device firstIdentified;
        /** Aparelho em destaque/selecionado (NONE se nenhum). */
        public final Device selected;
        /** Mostrar o seletor Samsung x Chromecast? */
        public final boolean showChooser;

        Decision(Presence presence, Device firstIdentified,
                 Device selected, boolean showChooser) {
            this.presence = presence;
            this.firstIdentified = firstIdentified;
            this.selected = selected;
            this.showChooser = showChooser;
        }

        /** Chave estável p/ não redesenhar à toa (debounce). */
        public String renderKey() {
            return presence + "|" + firstIdentified + "|"
                    + selected + "|" + showChooser;
        }
    }

    /**
     * Matriz de decisão do Início.
     *
     * @param searching   sonda ainda rodando sem nenhum achado
     * @param tvAvailable Samsung respondeu na rede
     * @param castAvailable Chromecast respondeu na rede
     * @param firstIdentified quem respondeu primeiro
     * @param rememberedChoice escolha anterior do Bruno
     *        (sessão/preferência), pode ser NONE/null
     */
    public static Decision decide(boolean searching,
                                  boolean tvAvailable,
                                  boolean castAvailable,
                                  Device firstIdentified,
                                  Device rememberedChoice) {
        Device first = firstIdentified == null
                ? Device.NONE : firstIdentified;
        if (tvAvailable && castAvailable) {
            // Os dois: seletor grande; pré-seleciona a escolha
            // lembrada, senão o primeiro identificado.
            Device selected = rememberedChoice == Device.SAMSUNG
                    || rememberedChoice == Device.CHROMECAST
                    ? rememberedChoice
                    : (first != Device.NONE ? first
                            : Device.SAMSUNG);
            return new Decision(Presence.BOTH, first, selected,
                    true);
        }
        if (tvAvailable) {
            return new Decision(Presence.TV_ONLY,
                    first == Device.NONE ? Device.SAMSUNG : first,
                    Device.SAMSUNG, false);
        }
        if (castAvailable) {
            return new Decision(Presence.CAST_ONLY,
                    first == Device.NONE
                            ? Device.CHROMECAST : first,
                    Device.CHROMECAST, false);
        }
        if (searching) {
            return new Decision(Presence.SEARCHING, first,
                    Device.NONE, false);
        }
        return new Decision(Presence.NONE, first, Device.NONE,
                false);
    }

    /**
     * Deve redesenhar o destaque agora? Mudança igual não
     * redesenha; mudança nova dentro da janela de debounce
     * espera (aparelho piscando não troca a tela), exceto sair
     * de "procurando" (resposta que o Bruno está esperando).
     */
    public static boolean shouldRender(String previousKey,
                                       Decision next,
                                       long lastChangeMs,
                                       long nowMs) {
        if (next == null) return false;
        String key = next.renderKey();
        if (key.equals(previousKey)) return false;
        if (previousKey == null
                || previousKey.startsWith("SEARCHING")) {
            return true;
        }
        return nowMs - lastChangeMs >= DEBOUNCE_MS;
    }

    /** Blocos do Início-hub (v3.1: só o aparelho selecionado). */
    public enum HomeSection {
        HERO, CHOOSER, NOW_PLAYING, QUICK_CONTROLS, APPS,
        YOUTUBE, HISTORY, CATALOG, EMPTY_STATE, SCANNER
    }

    /**
     * O que o Início mostra para a decisão atual: aparelho em
     * destaque (+ seletor se os dois), e só as funções/conteúdo
     * dele — controles rápidos, apps, YouTube, minhas buscas e
     * catálogo navegáveis já na Home. Nada do outro aparelho.
     * Sem aparelho: estado vazio (+ scanner no primeiro uso ou
     * avançado). Procurando: só o aviso de procura.
     */
    public static java.util.List<HomeSection> visibleSections(
            Decision decision, boolean nowPlaying,
            boolean showScanner) {
        java.util.List<HomeSection> out =
                new java.util.ArrayList<>();
        if (decision == null
                || decision.presence == Presence.SEARCHING) {
            out.add(HomeSection.HERO);
            return out;
        }
        if (decision.presence == Presence.NONE) {
            out.add(HomeSection.EMPTY_STATE);
            if (showScanner) out.add(HomeSection.SCANNER);
            return out;
        }
        out.add(HomeSection.HERO);
        if (decision.showChooser) out.add(HomeSection.CHOOSER);
        if (nowPlaying) out.add(HomeSection.NOW_PLAYING);
        out.add(HomeSection.QUICK_CONTROLS);
        out.add(HomeSection.APPS);
        out.add(HomeSection.YOUTUBE);
        out.add(HomeSection.HISTORY);
        out.add(HomeSection.CATALOG);
        if (showScanner) out.add(HomeSection.SCANNER);
        return out;
    }

    /** Controles rápidos são da TV (senão, do Chromecast). */
    public static boolean samsungQuickControls(Decision d) {
        return d != null && d.selected == Device.SAMSUNG;
    }

    /** Escolha guardada em texto ("samsung"/"chromecast"). */
    public static Device parseChoice(String stored) {
        if ("samsung".equals(stored)) return Device.SAMSUNG;
        if ("chromecast".equals(stored)) {
            return Device.CHROMECAST;
        }
        return Device.NONE;
    }

    public static String choiceName(Device device) {
        if (device == Device.SAMSUNG) return "samsung";
        if (device == Device.CHROMECAST) return "chromecast";
        return "";
    }
}
