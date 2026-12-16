package com.bruno.controletv.domain;

/**
 * Reconexão do Chromecast sem spam (v3.10.1, diagnóstico real
 * do Bruno em 2026-12-16): dezenas de tentativas a cada ~2s
 * para um Chromecast salvo inalcançável (EHOSTUNREACH), mesmo
 * com a TV selecionada — o relógio da barra/vigia chamava
 * ensureCastClient() a cada 500ms e cada falha imediata
 * liberava a próxima tentativa.
 *
 * Regras (lógica pura, testável na JVM):
 * - Tentativa AUTOMÁTICA (relógio/vigia/sonda leve) só para o
 *   aparelho SELECIONADO; aparelho não selecionado nunca
 *   reconecta em loop.
 * - Backoff exponencial com teto entre falhas seguidas:
 *   2s, 5s, 10s, 20s, 40s, 60s (teto).
 * - Depois de {@link #MAX_AUTO_FAILURES} falhas seguidas, para
 *   de tentar sozinho até nova busca, seleção manual ou toque
 *   do usuário (gatilhos SEARCH/SELECTION/MANUAL, que sempre
 *   podem tentar e zeram o contador).
 * - Diagnóstico resumido: só a primeira falha e a mudança
 *   para "parou de tentar" viram linha; as demais contam como
 *   suprimidas e o resumo sai na próxima mudança de estado
 *   (conectou, busca/seleção/toque).
 */
public final class ReconnectPolicy {
    private ReconnectPolicy() {}

    /** Falhas automáticas seguidas antes de parar de tentar. */
    public static final int MAX_AUTO_FAILURES = 6;

    private static final long[] DELAYS_MS = {
            2_000L, 5_000L, 10_000L, 20_000L, 40_000L, 60_000L};

    /** Quem está pedindo a (re)conexão. */
    public enum Trigger {
        /** Relógio da barra, vigia de propaganda, sonda leve. */
        AUTOMATIC,
        /** Busca de aparelhos (manual ou automática do Início). */
        SEARCH,
        /** Usuário selecionou o aparelho na lista. */
        SELECTION,
        /** Toque/comando direto do usuário (Reconectar, abrir…). */
        MANUAL
    }

    /** Gatilho do usuário/busca: sempre pode tentar e zera o backoff. */
    public static boolean isUserTrigger(Trigger trigger) {
        return trigger != null && trigger != Trigger.AUTOMATIC;
    }

    /**
     * Espera depois da falha seguida nº {@code failures}
     * (1-based: 1ª falha -> 2s), com teto de 60s.
     */
    public static long delayAfterFailures(int failures) {
        if (failures <= 0) return 0L;
        return DELAYS_MS[Math.min(failures - 1,
                DELAYS_MS.length - 1)];
    }

    /** Estado de um aparelho (um Gate por Chromecast salvo). */
    public static final class Gate {
        private int failures;
        private long nextAllowedMs;
        private int suppressedDiag;
        private boolean stopped;

        public synchronized int failures() { return failures; }
        public synchronized boolean stopped() { return stopped; }
        public synchronized long nextAllowedMs() {
            return nextAllowedMs;
        }
        public synchronized int suppressedDiag() {
            return suppressedDiag;
        }

        /**
         * Pode tentar conectar agora? Gatilho do usuário/busca
         * sempre pode (e zera falhas/parada). Automático: só
         * selecionado, fora do backoff e sem ter parado.
         * Retorna também quantas linhas de diagnóstico foram
         * suprimidas desde a última mudança (para o resumo),
         * ou -1 se não pode tentar.
         */
        public synchronized int tryAcquire(long nowMs,
                                           boolean selected,
                                           Trigger trigger) {
            if (isUserTrigger(trigger)) {
                int suppressed = suppressedDiag;
                failures = 0;
                nextAllowedMs = 0L;
                suppressedDiag = 0;
                stopped = false;
                return suppressed;
            }
            if (!selected || stopped || nowMs < nextAllowedMs) {
                return -1;
            }
            return 0;
        }

        /**
         * Registra uma falha de conexão. Retorna true se esta
         * falha deve virar linha de diagnóstico (primeira falha
         * ou a que fez parar); as outras só contam suprimidas.
         */
        public synchronized boolean recordFailure(long nowMs) {
            failures++;
            nextAllowedMs = nowMs + delayAfterFailures(failures);
            boolean wasStopped = stopped;
            if (failures >= MAX_AUTO_FAILURES) stopped = true;
            if (failures == 1 || (stopped && !wasStopped)) {
                return true;
            }
            suppressedDiag++;
            return false;
        }

        /**
         * Conectou: zera tudo e devolve quantas falhas foram
         * suprimidas no diagnóstico (para a linha-resumo).
         */
        public synchronized int recordSuccess() {
            int suppressed = suppressedDiag;
            failures = 0;
            nextAllowedMs = 0L;
            suppressedDiag = 0;
            stopped = false;
            return suppressed;
        }

        /** Troca de aparelho/IP: estado novo, sem herdar backoff. */
        public synchronized void reset() {
            failures = 0;
            nextAllowedMs = 0L;
            suppressedDiag = 0;
            stopped = false;
        }
    }
}
