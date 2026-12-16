package com.bruno.controletv.update;

import com.bruno.controletv.domain.Format;

/**
 * Textos do cartão de atualização (selo de nova versão e última
 * verificação). Extraído da MainActivity na v3.6.0 sem mudar
 * nenhum texto: a Activity lê as preferências e passa os
 * valores; aqui só se decide o que mostrar.
 *
 * Lógica pura, testável na JVM.
 */
public final class UpdateText {
    private UpdateText() {}

    /**
     * Selo "nova versão disponível" quando a última verificação
     * viu um código maior que o instalado; vazio caso contrário.
     */
    public static String badge(int knownCode, String knownName,
                               int currentCode) {
        if (knownCode > currentCode) {
            return "🔔 Nova versão " + knownName
                    + " disponível — toque em Verificar agora.";
        }
        return "";
    }

    /** "Última verificação: 15/12 22:41." ou "…: nunca." */
    public static String lastCheck(long lastCheckMs) {
        if (lastCheckMs <= 0) return "Última verificação: nunca.";
        return "Última verificação: "
                + Format.dayTime(lastCheckMs) + ".";
    }
}
