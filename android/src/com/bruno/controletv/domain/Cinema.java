package com.bruno.controletv.domain;

/**
 * Modo cinema + sleep timer (v3.3). Lógica pura: presets de
 * volume, opções do timer, contagem regressiva e leitura da
 * frase falada ("modo cinema", "desliga em 30 minutos",
 * "sleep timer de 1 hora", "cancela o timer").
 */
public final class Cinema {
    private Cinema() {}

    public static final String KEY_VOLUME = "cinema_volume";
    public static final String KEY_APP = "cinema_app";
    public static final String KEY_SLEEP_ACTION = "sleep_action";
    public static final int DEFAULT_VOLUME = 35;
    public static final int[] SLEEP_MINUTES = {15, 30, 60, 90};

    /** Ação ao fim do sleep: pausar | parar | desligar TV. */
    public static String parseSleepAction(String raw) {
        if ("parar".equals(raw) || "desligar".equals(raw)) {
            return raw;
        }
        return "pausar";
    }

    public static String sleepActionLabel(String action) {
        switch (parseSleepAction(action)) {
            case "parar": return "Parar o vídeo";
            case "desligar": return "Desligar a TV";
            default: return "Pausar";
        }
    }

    /** Próxima opção do ciclo de minutos (botão da tela). */
    public static int nextSleepMinutes(int current) {
        for (int m : SLEEP_MINUTES) {
            if (m > current) return m;
        }
        return SLEEP_MINUTES[0];
    }

    /** "29:41" / "1:02:03" para a contagem regressiva. */
    public static String countdownLabel(long remainingMs) {
        long s = Math.max(0, (remainingMs + 999) / 1000);
        if (s >= 3600) {
            return String.format(java.util.Locale.US,
                    "%d:%02d:%02d", s / 3600, (s % 3600) / 60,
                    s % 60);
        }
        return String.format(java.util.Locale.US, "%d:%02d",
                s / 60, s % 60);
    }

    /** Minutos falados: dígitos, "meia hora", "uma hora"... */
    public static int spokenMinutes(String normalized) {
        if (normalized == null) return -1;
        String n = " " + normalized + " ";
        if (n.contains(" meia hora ")) return 30;
        if (n.contains(" uma hora ") || n.contains(" 1 hora ")) {
            return 60;
        }
        if (n.contains(" duas horas ") || n.contains(" 2 horas ")) {
            return 120;
        }
        String[][] words = {
                {"quinze", "15"}, {"trinta", "30"},
                {"quarenta e cinco", "45"}, {"sessenta", "60"},
                {"noventa", "90"}};
        for (String[] w : words) {
            if (n.contains(" " + w[0] + " ")) {
                return Integer.parseInt(w[1]);
            }
        }
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\b(\\d{1,3})\\s*(min|minutos?|h|horas?)\\b")
                .matcher(normalized);
        if (m.find()) {
            int value = Integer.parseInt(m.group(1));
            boolean hours = m.group(2).startsWith("h");
            int minutes = hours ? value * 60 : value;
            return minutes > 0 && minutes <= 600 ? minutes : -1;
        }
        return -1;
    }

    /** "modo cinema" / "cinema em casa" na frase normalizada. */
    public static boolean isCinemaPhrase(String normalized) {
        return normalized != null
                && (normalized.contains("modo cinema")
                || normalized.contains("cinema em casa"));
    }

    /**
     * Pedido de sleep na frase normalizada: minutos (>0),
     * 0 = cancelar, -1 = não é pedido de sleep.
     */
    public static int sleepRequestMinutes(String normalized) {
        if (normalized == null) return -1;
        String n = normalized;
        boolean timerWord = n.contains("sleep")
                || n.contains("timer")
                || n.contains("desliga em")
                || n.contains("desligar em")
                || n.contains("pausa em")
                || n.contains("pausar em")
                || n.contains("para em")
                || n.contains("dormir");
        if (!timerWord) return -1;
        if (n.contains("cancela") || n.contains("cancelar")
                || n.contains("desliga o timer")
                || n.contains("tira o timer")) {
            return 0;
        }
        int minutes = spokenMinutes(n);
        return minutes > 0 ? minutes : 30;
    }
}
