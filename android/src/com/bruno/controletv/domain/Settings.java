package com.bruno.controletv.domain;

/**
 * Regras de organização da interface (v3.0, pedido do Bruno:
 * "exibir somente o que é necessário... configurações mais
 * avançadas" atrás de um botão em Configurações).
 *
 * Lógica pura e testável na JVM: a Activity só lê/grava a
 * preferência e pergunta aqui o que mostrar. O modo simples é
 * o padrão; nada some de verdade — o avançado revela scanner,
 * pareamento, gerenciar apps, teclado da TV, rotas de busca,
 * TMDB, atualização, diagnóstico e dados do perfil.
 */
public final class Settings {
    private Settings() {}

    /** Chave da preferência do modo avançado (desligado = simples). */
    public static final String KEY_ADVANCED = "advanced_settings";

    /** Abas (v3.11.0): Início (controle remoto essencial) ·
     * Catálogo · Touch (controle/touchpad) · Configurações. */
    public static final String[] SECTIONS = {
            "inicio", "catalogo", "controle", "configuracoes"};

    public static final String[] SECTION_LABELS = {
            "Início", "Catálogo", "Touch", "Configurações"};

    /** Normaliza seção antiga/desconhecida para a nova organização. */
    public static String normalizeSection(String section) {
        if (section == null) return "inicio";
        switch (section) {
            case "inicio":
            case "catalogo":
            case "controle":
            case "configuracoes":
                return section;
            case "assistir":
            case "apps":
                // v3.11.0: listas/catálogo/apps moram no Catálogo.
                return "catalogo";
            case "mais":
                return "configuracoes";
            default:
                return "inicio";
        }
    }

    /**
     * Scanner/manual de IP: só no avançado — ou quando ainda não
     * há aparelho salvo (primeiro uso precisa procurar no Wi-Fi).
     */
    public static boolean showScanner(boolean advanced,
                                      boolean hasSavedDevice) {
        return advanced || !hasSavedDevice;
    }

    /**
     * Cartão de propagandas no Controle: sempre visível com o
     * Chromecast selecionado (v3.2 — escondido, o Bruno não
     * localizou o vigia). O estado muda, o cartão não some.
     */
    public static boolean showAdStatusInControl(
            boolean castSelected) {
        return castSelected;
    }

    /** Fila de instalação: só aparece quando há algo pendente. */
    public static boolean showInstallQueue(boolean hasPending) {
        return hasPending;
    }

    /** Controles Samsung: TV salva e (selecionada ou automática). */
    public static boolean showSamsungControls(boolean hasTv,
                                              boolean castFixed) {
        return hasTv && !castFixed;
    }

    /** Controles Chromecast: aparelho salvo e sessão/seleção ativa. */
    public static boolean showCastControls(boolean hasCast,
                                           boolean castActive) {
        return hasCast && castActive;
    }

    /** Rótulo pt-BR do interruptor do modo avançado. */
    public static String advancedLabel(boolean advanced) {
        return advanced
                ? "Configurações avançadas: ligadas"
                : "Configurações avançadas: desligadas";
    }
}
