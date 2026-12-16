package com.bruno.controletv.domain;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Formatação de textos curtos da interface (datas, IP mascarado,
 * rótulos de lembrete). Extraído da MainActivity na v3.6.0 sem
 * mudar nenhum texto: a Activity só passa os valores e desenha.
 *
 * Lógica pura, testável na JVM (o "agora" entra por parâmetro).
 */
public final class Format {
    private Format() {}

    private static final Locale PT_BR = new Locale("pt", "BR");

    /**
     * Data/hora curta da busca no YouTube: "hoje 22:41" se foi
     * hoje, "15/12 22:41" se foi outro dia, "busca antiga" sem
     * data conhecida.
     */
    public static String searchWhen(long whenMs, long nowMs) {
        if (whenMs <= 0) return "busca antiga";
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(whenMs);
        Calendar now = Calendar.getInstance();
        now.setTimeInMillis(nowMs);
        boolean today = cal.get(Calendar.YEAR)
                        == now.get(Calendar.YEAR)
                && cal.get(Calendar.DAY_OF_YEAR)
                        == now.get(Calendar.DAY_OF_YEAR);
        return new SimpleDateFormat(
                today ? "'hoje' HH:mm" : "dd/MM HH:mm", PT_BR)
                .format(new Date(whenMs));
    }

    /** Data/hora completa do lembrete: "15/12/2026 22:41". */
    public static String reminderWhen(long ms) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", PT_BR)
                .format(new Date(ms));
    }

    /** Data/hora curta genérica: "15/12 22:41". */
    public static String dayTime(long ms) {
        return new SimpleDateFormat("dd/MM HH:mm", PT_BR)
                .format(new Date(ms));
    }

    /**
     * 192.168.0.50 -> 192.168.*.* (diagnóstico compartilhável
     * não expõe o endereço exato dos aparelhos).
     */
    public static String maskIp(String ip) {
        if (ip == null) return null;
        String[] parts = ip.split("\\.");
        return parts.length == 4
                ? parts[0] + "." + parts[1] + ".*.*" : "***";
    }

    /** Rótulo do botão de antecedência do lembrete. */
    public static String advanceLabel(int advanceMin) {
        return advanceMin == 0 ? "🔔 Avisar na hora"
                : "🔔 Avisar " + advanceMin + " min antes";
    }

    /** Rótulo do aparelho do lembrete ("tv"/"chromecast"/auto). */
    public static String reminderDeviceLabel(String device) {
        return "tv".equals(device) ? "TV Samsung"
                : "chromecast".equals(device) ? "Chromecast"
                : "Automático (selecionado)";
    }
}
