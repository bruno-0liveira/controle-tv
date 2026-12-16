package com.bruno.controletv.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Fila serial de abrir/buscar (v3.10.1, diagnóstico real do
 * Bruno em 2026-12-16): antes, um segundo pedido enquanto um
 * abrir estava em andamento era IGNORADO ("pedido HBO ignorado
 * porque abrir em andamento") e o Bruno tinha de repetir.
 * Agora o segundo pedido entra na fila e executa em ordem,
 * com aviso claro na tela/diagnóstico — nunca silêncio.
 *
 * Lógica pura, testável na JVM. Quem executa garante chamar
 * {@link #finish()} exatamente uma vez por trabalho que
 * começou (START_NOW ou devolvido pelo finish anterior).
 * Pedido repetido (mesma chave já rodando/na fila) não duplica:
 * volta DUPLICATE para a tela avisar. Fila cheia volta FULL,
 * também com aviso — nada é descartado em silêncio.
 */
public final class LaunchQueue<T> {

    /** Máximo de pedidos esperando (fora o que está rodando). */
    public static final int MAX_PENDING = 4;

    public enum Offer {
        /** Nada rodando: execute já. */
        START_NOW,
        /** Entrou na fila; posição em {@link Result#position}. */
        QUEUED,
        /** Mesmo pedido já rodando ou na fila: não duplicou. */
        DUPLICATE,
        /** Fila cheia: não entrou (avisar o usuário). */
        FULL
    }

    public static final class Entry<T> {
        public final String key;
        public final String label;
        public final T item;

        Entry(String key, String label, T item) {
            this.key = key;
            this.label = label;
            this.item = item;
        }
    }

    public static final class Result {
        public final Offer offer;
        /** Posição na fila (1 = próximo), 0 se não entrou. */
        public final int position;

        Result(Offer offer, int position) {
            this.offer = offer;
            this.position = position;
        }
    }

    private Entry<T> running;
    private final Deque<Entry<T>> pending = new ArrayDeque<>();

    public synchronized Result offer(String key, String label,
                                     T item) {
        String k = key == null ? "" : key;
        if (running != null && running.key.equals(k)) {
            return new Result(Offer.DUPLICATE, 0);
        }
        int pos = 1;
        for (Entry<T> e : pending) {
            if (e.key.equals(k)) {
                return new Result(Offer.DUPLICATE, pos);
            }
            pos++;
        }
        Entry<T> entry = new Entry<>(k,
                label == null ? k : label, item);
        if (running == null) {
            running = entry;
            return new Result(Offer.START_NOW, 0);
        }
        if (pending.size() >= MAX_PENDING) {
            return new Result(Offer.FULL, 0);
        }
        pending.addLast(entry);
        return new Result(Offer.QUEUED, pending.size());
    }

    /**
     * O trabalho atual terminou: devolve o próximo da fila
     * (que passa a ser o rodando) ou null se a fila esvaziou.
     */
    public synchronized Entry<T> finish() {
        running = pending.pollFirst();
        return running;
    }

    public synchronized boolean isBusy() { return running != null; }

    public synchronized String runningLabel() {
        return running == null ? null : running.label;
    }

    public synchronized int pendingCount() { return pending.size(); }

    /** Rótulos esperando, em ordem (diagnóstico/tela). */
    public synchronized List<String> pendingLabels() {
        List<String> out = new ArrayList<>();
        for (Entry<T> e : pending) out.add(e.label);
        return out;
    }
}
