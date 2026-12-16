package com.bruno.controletv.domain;

/**
 * Interface por contexto estrito (v3.11.0, pedido do Bruno):
 * TV Samsung selecionada exibe SOMENTE funções da televisão;
 * Chromecast selecionado, SOMENTE funções do Chromecast.
 * Nada misturado: trocar de aparelho troca a interface
 * inteira. Lógica pura, testável na JVM — a Activity só
 * pergunta aqui o que mostrar.
 *
 * Exceção única e explícita: no Catálogo com Chromecast
 * selecionado, o Samsung TV Plus aparece como atalho claro
 * "abrir na TV Samsung" (troca o contexto ao tocar), sem
 * funções Samsung misturadas — ele sumia na v3.10.0 e o
 * Bruno não localizou a programação.
 */
public final class ContextUi {
    private ContextUi() {}

    public enum Context { SAMSUNG, CHROMECAST, NONE }

    public static Context of(boolean castSelected,
                             boolean hasTv, boolean hasCast) {
        if (castSelected && hasCast) return Context.CHROMECAST;
        if (!castSelected && hasTv) return Context.SAMSUNG;
        if (hasTv) return Context.SAMSUNG;
        if (hasCast) return Context.CHROMECAST;
        return Context.NONE;
    }

    // Controle remoto essencial (aba Início)
    public static boolean showSamsungRemote(Context c) {
        return c == Context.SAMSUNG;
    }
    public static boolean showCastRemote(Context c) {
        return c == Context.CHROMECAST;
    }

    // Aba Touch/Controle
    public static boolean showTouchpadMouse(Context c) {
        return c == Context.SAMSUNG;
    }
    public static boolean showTvNowPlaying(Context c) {
        return c == Context.SAMSUNG;
    }
    public static boolean showCastProgress(Context c) {
        return c == Context.CHROMECAST;
    }
    public static boolean showAdGuard(Context c) {
        return c == Context.CHROMECAST;
    }

    // Catálogo
    /** Canais do TV Plus navegáveis: só contexto Samsung. */
    public static boolean showTvPlusChannels(Context c) {
        return c == Context.SAMSUNG;
    }
    /** Atalho "abrir na TV Samsung": contexto Chromecast. */
    public static boolean showTvPlusShortcut(Context c,
                                             boolean hasTv) {
        return c == Context.CHROMECAST && hasTv;
    }
    /** Seção TV Plus sempre visível no Catálogo (c/ TV salva). */
    public static boolean showTvPlusSection(Context c,
                                            boolean hasTv) {
        return hasTv && c != Context.NONE;
    }

    // Configurações
    public static boolean showOrganizeTv(Context c) {
        return c == Context.SAMSUNG;
    }
    public static boolean showTouchpadSettings(Context c) {
        return c == Context.SAMSUNG;
    }
    public static boolean showAdSettings(Context c) {
        return c == Context.CHROMECAST;
    }
    /** Gerais: tema/perfil/atualizações/sobre, sempre. */
    public static boolean showGeneralSettings(Context c) {
        return true;
    }

    /** Rótulo discreto do aparelho no topo de cada aba. */
    public static String deviceLabel(Context c, String tvName,
                                     String castName) {
        switch (c) {
            case SAMSUNG:
                return "📺 " + (tvName == null || tvName.isEmpty()
                        ? "TV Samsung" : tvName)
                        + " · tocar p/ trocar";
            case CHROMECAST:
                return "📡 " + (castName == null
                        || castName.isEmpty()
                        ? "Chromecast" : castName)
                        + " · tocar p/ trocar";
            default:
                return "Nenhum aparelho selecionado · tocar p/ "
                        + "procurar";
        }
    }
}
