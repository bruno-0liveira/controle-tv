package com.bruno.controletv.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Posição de rolagem por tela (v3.2.1, pedido do Bruno: "toda
 * vez que o usuário clica em qualquer outra função ou botão,
 * ele sobe lá pro começo e o correto é ele ficar travado na
 * função que o usuário tá mexendo").
 *
 * Cada redesenho monta uma ScrollView nova; sem isto ela nasce
 * no topo. Aqui guardamos, por chave de tela (ex.: "inicio",
 * "configuracoes:perfil"), o scrollY, uma âncora (índice do
 * primeiro cartão visível + deslocamento dentro dele — aguenta
 * cartão acima mudar de altura) e a posição das fileiras
 * horizontais. Regras:
 * - redesenho da mesma tela / atualização assíncrona: restaura;
 * - troca de seção pela navegação inferior: {@link #resetSection}
 *   apaga a seção e a tela abre no topo;
 * - rolagem explícita (resultados do YouTube, atalhos):
 *   {@link #markExplicit} vence a restauração uma vez.
 *
 * Lógica pura, testável na JVM (sem Android).
 */
public final class ScrollState {

    /** Âncora: cartão visível no topo + quanto já rolou nele. */
    public static final class Anchor {
        public final int childIndex;
        public final int offsetPx;

        public Anchor(int childIndex, int offsetPx) {
            this.childIndex = childIndex;
            this.offsetPx = Math.max(0, offsetPx);
        }
    }

    private final Map<String, Integer> positions = new HashMap<>();
    private final Map<String, Anchor> anchors = new HashMap<>();
    private final Map<String, List<Integer>> horizontals =
            new HashMap<>();
    private final java.util.Set<String> explicit =
            new java.util.HashSet<>();

    private static String key(String screenKey) {
        return screenKey == null ? "" : screenKey;
    }

    /** Guarda a posição ao sair/redesenhar a tela. */
    public void capture(String screenKey, int scrollY,
                        Anchor anchor,
                        List<Integer> horizontalXs) {
        String k = key(screenKey);
        positions.put(k, Math.max(0, scrollY));
        if (anchor != null && anchor.childIndex >= 0) {
            anchors.put(k, anchor);
        } else {
            anchors.remove(k);
        }
        if (horizontalXs != null && !horizontalXs.isEmpty()) {
            List<Integer> copy = new ArrayList<>();
            for (Integer x : horizontalXs) {
                copy.add(x == null ? 0 : Math.max(0, x));
            }
            horizontals.put(k, copy);
        } else {
            horizontals.remove(k);
        }
    }

    /**
     * ScrollY a restaurar ao montar a tela, ou -1 quando uma
     * rolagem explícita pendente manda (quem chamou rola até o
     * alvo). Sem posição guardada, 0 (topo).
     */
    public int targetFor(String screenKey) {
        String k = key(screenKey);
        if (explicit.remove(k)) return -1;
        Integer y = positions.get(k);
        return y == null ? 0 : y;
    }

    /** Âncora guardada da tela, ou null. */
    public Anchor anchorFor(String screenKey) {
        return anchors.get(key(screenKey));
    }

    /** Posições horizontais guardadas (cópia; vazia se nada). */
    public List<Integer> horizontalsFor(String screenKey) {
        List<Integer> xs = horizontals.get(key(screenKey));
        return xs == null ? new ArrayList<>()
                : new ArrayList<>(xs);
    }

    /**
     * Troca de seção pela navegação inferior: a seção (e suas
     * sub-telas "secao:...") abre no topo da próxima vez.
     */
    public void resetSection(String section) {
        String prefix = key(section);
        positions.keySet().removeIf(
                k -> k.equals(prefix) || k.startsWith(prefix + ":"));
        anchors.keySet().removeIf(
                k -> k.equals(prefix) || k.startsWith(prefix + ":"));
        horizontals.keySet().removeIf(
                k -> k.equals(prefix) || k.startsWith(prefix + ":"));
    }

    /**
     * Rolagem explícita a caminho (resultados/atalho): a
     * próxima montagem desta tela não restaura por cima.
     */
    public void markExplicit(String screenKey) {
        explicit.add(key(screenKey));
    }

    /** Há rolagem explícita pendente para a tela? */
    public boolean hasExplicit(String screenKey) {
        return explicit.contains(key(screenKey));
    }

    /**
     * Y final da restauração: âncora (topo do cartão +
     * deslocamento) quando o cartão ainda existe, senão o
     * scrollY guardado; sempre dentro de [0, maxY].
     */
    public static int resolveY(int savedY, Anchor anchor,
                               int anchorChildTop, int maxY) {
        int y = savedY;
        if (anchor != null && anchorChildTop >= 0) {
            y = anchorChildTop + anchor.offsetPx;
        }
        return clamp(y, maxY);
    }

    /** Limita y a [0, maxY] (maxY negativo vira 0). */
    public static int clamp(int y, int maxY) {
        if (y < 0) return 0;
        return Math.min(y, Math.max(0, maxY));
    }
}
