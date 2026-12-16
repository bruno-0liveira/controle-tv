package com.bruno.controletv.data;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Registro de diagnóstico em memória (anel de linhas com horário).
 * Lógica pura e à prova de falhas: diagnosticar nunca pode derrubar o app,
 * então todo método engole qualquer exceção.
 */
public final class Diag {
    private Diag() {}

    private static final int MAX_LINES = 400;
    private static final ArrayDeque<String> LINES = new ArrayDeque<>();
    private static final SimpleDateFormat FMT =
            new SimpleDateFormat("HH:mm:ss", Locale.US);

    /**
     * Remove segredos/identificadores de sessão de qualquer linha (v1.6):
     * o log da v1.5 vazou screenId/SID/gsessionid em URLs da Lounge.
     * Query string de URL some inteira; parâmetros sensíveis soltos
     * (token=, SID=, screen_ids=…) viram ***.
     */
    public static String sanitize(String message) {
        if (message == null) return "";
        String s = message;
        // URLs: corta a query string (?...) até o próximo espaço.
        s = s.replaceAll("(https?://[^\\s?]+)\\?[^\\s]*", "$1?…");
        // Parâmetros sensíveis fora de URL.
        s = s.replaceAll("(?i)\\b(token|sid|gsessionid|screen_?ids?|"
                + "loungeIdToken|pairing_code|api_key|tmdb_key|"
                + "lounge_?token|authorization)=[^\\s&,\"']+",
                "$1=***");
        // Forma JSON: "token":"..." / "loungeToken":"..."
        s = s.replaceAll("(?i)\"(token|loungeToken|api_key|"
                + "screenId|sid)\"\\s*:\\s*\"[^\"]*\"",
                "\"$1\":\"***\"");
        // MAC completo não vai para diagnóstico compartilhável.
        s = s.replaceAll("\\b([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}\\b",
                "**:**:**:**:**:**");
        return s;
    }

    public static void log(String tag, String message) {
        try {
            String line;
            synchronized (FMT) {
                line = FMT.format(new Date()) + " [" + tag + "] "
                        + sanitize(message);
            }
            synchronized (LINES) {
                LINES.addLast(line);
                while (LINES.size() > MAX_LINES) LINES.removeFirst();
            }
        } catch (Throwable ignored) {
            // Diagnóstico jamais quebra o app.
        }
    }

    public static void logError(String tag, String what, Throwable e) {
        try {
            String detail = e == null ? ""
                    : " (" + e.getClass().getSimpleName()
                    + (e.getMessage() != null ? ": " + e.getMessage() : "") + ")";
            log(tag, what + detail);
        } catch (Throwable ignored) {}
    }

    public static String snapshot() {
        try {
            StringBuilder sb = new StringBuilder();
            synchronized (LINES) {
                for (String line : LINES) sb.append(line).append('\n');
            }
            return sb.length() == 0 ? "(sem registros ainda)\n" : sb.toString();
        } catch (Throwable t) {
            return "(falha ao ler o diagnóstico)\n";
        }
    }

    public static void clear() {
        try {
            synchronized (LINES) { LINES.clear(); }
        } catch (Throwable ignored) {}
    }

    public static int size() {
        synchronized (LINES) { return LINES.size(); }
    }
}
