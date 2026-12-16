package com.bruno.controletv.domain;

/**
 * Identidade do aplicativo (v3.6.0: renomeado para CastControl).
 *
 * Fonte única do nome visível: tela Sobre, diagnóstico,
 * notificações, perfil compartilhado e o nome que os aparelhos
 * veem (TV Samsung/YouTube) leem daqui — renomear de novo é
 * trocar {@link #NAME} e o {@code app_name} em strings.xml.
 *
 * O que NÃO muda na renomeação (compatibilidade): o pacote
 * {@code com.bruno.controletv}, as preferências
 * {@code controle_tv} e o nome do arquivo do APK
 * ({@link #APK_FILE_NAME}), para a atualização continuar
 * instalando por cima sem perder pareamento nem dados.
 *
 * Lógica pura, testável na JVM.
 */
public final class AppInfo {
    private AppInfo() {}

    /** Nome visível do aplicativo. */
    public static final String NAME = "CastControl";

    /**
     * Nome do arquivo do APK publicado/baixado. Mantido como
     * estava antes da renomeação: é o nome que o manifesto de
     * atualização e os releases já usam.
     */
    public static final String APK_FILE_NAME =
            "controle-tv-bruno.apk";

    /** Exemplo de repositório mostrado na configuração. */
    public static final String REPOSITORY_HINT = "controle-tv";
}
