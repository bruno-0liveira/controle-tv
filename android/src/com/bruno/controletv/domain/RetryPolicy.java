package com.bruno.controletv.domain;

/**
 * Reconexão automática limitada, com espera crescente (backoff).
 * Lógica pura: no máximo {@link #MAX_AUTO_RETRIES} tentativas automáticas
 * depois que uma conexão que já estava pareada cai. Falha na primeira
 * conexão (TV desligada, IP errado) NÃO entra em loop: quem decide tentar
 * de novo é o Bruno, no botão Reconectar.
 */
public final class RetryPolicy {
    private RetryPolicy() {}

    public static final int MAX_AUTO_RETRIES = 3;
    private static final long[] DELAYS_MS = {2000L, 5000L, 10000L};

    /** Espera antes da tentativa automática nº {@code attempt} (0-based), ou -1 se acabou. */
    public static long delayForAttempt(int attempt) {
        if (attempt < 0 || attempt >= MAX_AUTO_RETRIES) return -1L;
        return DELAYS_MS[Math.min(attempt, DELAYS_MS.length - 1)];
    }

    public static boolean shouldAutoRetry(boolean wasPaired, int attempt) {
        return wasPaired && delayForAttempt(attempt) >= 0;
    }
}
