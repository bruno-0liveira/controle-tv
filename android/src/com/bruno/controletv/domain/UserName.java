package com.bruno.controletv.domain;

/**
 * Nome de quem usa o aplicativo (v3.1, pedido do Bruno:
 * "quando o usuário usar o aplicativo pela primeira vez,
 * armazenar o nome dele para fazer apresentação correta...
 * quando for um outro usuário eu quero que ele diga o nome
 * dele"). Lógica pura: primeira vez pergunta; instalação
 * existente (pareamento/dados) migra sem interromper;
 * pular/editar depois em Configurações → Meu perfil.
 */
public final class UserName {
    private UserName() {}

    public static final String KEY_NAME = "user_name";
    public static final String KEY_ONBOARDING_DONE =
            "onboarding_done";
    public static final int MAX_LENGTH = 40;
    /** Nome migrado das instalações que já existiam. */
    public static final String LEGACY_NAME = "Bruno";

    /**
     * Deve mostrar a boas-vindas? Só na primeira vez de
     * verdade: sem nome guardado, sem onboarding feito e sem
     * nenhum dado anterior (aparelho pareado, histórico...).
     */
    public static boolean shouldOnboard(String savedName,
                                        boolean onboardingDone,
                                        boolean hasPriorData) {
        return normalize(savedName).isEmpty()
                && !onboardingDone && !hasPriorData;
    }

    /**
     * Nome efetivo ao abrir: guardado manda; instalação
     * existente sem nome migra para o nome histórico; primeira
     * vez (ou pulou) fica vazio = apresentação genérica.
     */
    public static String effectiveName(String savedName,
                                       boolean onboardingDone,
                                       boolean hasPriorData) {
        String name = normalize(savedName);
        if (!name.isEmpty()) return name;
        if (hasPriorData && !onboardingDone) return LEGACY_NAME;
        return "";
    }

    /** Limpa o nome digitado: espaços, quebras, tamanho. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String name = raw.replaceAll("\\s+", " ").trim();
        if (name.length() > MAX_LENGTH) {
            name = name.substring(0, MAX_LENGTH).trim();
        }
        return name;
    }

    /** Nome válido para salvar (não vazio depois de limpar). */
    public static boolean isValid(String raw) {
        return !normalize(raw).isEmpty();
    }

    /** "Olá, Maria" ou só "Olá!" sem nome. */
    public static String greeting(String name) {
        String n = normalize(name);
        return n.isEmpty() ? "Olá!" : "Olá, " + n;
    }

    /** Título do perfil/relatório com o nome, se houver. */
    public static String profileTitle(String name) {
        String n = normalize(name);
        return n.isEmpty() ? "Meu perfil"
                : "Meu perfil — " + n;
    }
}
