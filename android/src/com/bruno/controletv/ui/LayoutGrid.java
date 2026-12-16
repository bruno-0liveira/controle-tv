package com.bruno.controletv.ui;

/**
 * Sistema de layout responsivo (v3.4, pedido do Bruno:
 * "refatore o layout, deixa ele mais responsível e com as
 * informações enquadradas; deixa tudo alinhado com o grid
 * correto de cada campo").
 *
 * Lógica pura, testável na JVM: escala de espaçamento 4/8dp,
 * largura de conteúdo com teto (tablet não estica a linha),
 * número de colunas por largura disponível e escala de fonte,
 * e tamanhos de tile/pôster/miniatura em proporção fixa.
 * Quem desenha é o MainActivity; aqui só mora a matemática
 * do grid, para toda tela usar a mesma régua.
 */
public final class LayoutGrid {
    private LayoutGrid() {}

    // Escala de espaçamento (múltiplos de 4dp).
    public static final int SPACE_XS = 4;
    public static final int SPACE_SM = 8;
    public static final int SPACE_MD = 12;
    public static final int SPACE_LG = 16;
    public static final int SPACE_XL = 24;
    public static final int SPACE_XXL = 32;

    /** Respiro lateral da página em celular. */
    public static final int PAGE_PADDING_DP = 16;
    /** Respiro lateral em tela muito estreita (&lt; 340dp). */
    public static final int PAGE_PADDING_NARROW_DP = 12;
    /** Padding interno padrão de cartão (todos os lados). */
    public static final int CARD_PADDING_DP = 16;
    /** Distância vertical entre cartões/seções. */
    public static final int SECTION_GAP_DP = 16;
    /** Vão entre colunas/linhas dentro de um grid. */
    public static final int GRID_GAP_DP = 8;
    /** Alvo de toque mínimo (botão, chip clicável, tile). */
    public static final int TOUCH_MIN_DP = 48;
    /**
     * Teto da coluna de conteúdo: em tablet/paisagem larga o
     * conteúdo fica enquadrado e centrado em vez de esticar
     * cartão e linha de texto de ponta a ponta.
     */
    public static final int MAX_CONTENT_DP = 840;

    /**
     * Padding lateral da página para uma largura de tela:
     * 12dp estreita, 16dp celular, e o excedente acima do teto
     * de conteúdo vira margem dos dois lados (centrado).
     */
    public static int pagePaddingDp(int screenWidthDp) {
        if (screenWidthDp <= 0) return PAGE_PADDING_DP;
        if (screenWidthDp < 340) return PAGE_PADDING_NARROW_DP;
        int centered = (screenWidthDp - MAX_CONTENT_DP) / 2;
        return Math.max(PAGE_PADDING_DP, centered);
    }

    /** Largura útil da coluna de conteúdo (sem os paddings). */
    public static int contentWidthDp(int screenWidthDp) {
        if (screenWidthDp <= 0) return MAX_CONTENT_DP;
        return Math.max(0,
                screenWidthDp - 2 * pagePaddingDp(screenWidthDp));
    }

    /** Largura útil dentro de um cartão (conteúdo − padding). */
    public static int innerWidthDp(int screenWidthDp) {
        return Math.max(0,
                contentWidthDp(screenWidthDp) - 2 * CARD_PADDING_DP);
    }

    /**
     * Quantas colunas de pelo menos {@code minTileDp} cabem em
     * {@code availableDp} com {@code gapDp} entre elas, entre
     * 1 e {@code maxColumns}. É a conta de todo grid do app.
     */
    public static int columnsFor(int availableDp, int minTileDp,
                                 int gapDp, int maxColumns) {
        if (availableDp <= 0 || minTileDp <= 0) return 1;
        int cols = (availableDp + gapDp) / (minTileDp + gapDp);
        if (cols < 1) cols = 1;
        if (maxColumns > 0 && cols > maxColumns) cols = maxColumns;
        return cols;
    }

    /** Largura de cada coluna num grid de {@code columns}. */
    public static int tileWidthDp(int availableDp, int columns,
                                  int gapDp) {
        if (columns <= 1) return Math.max(0, availableDp);
        return Math.max(0,
                (availableDp - gapDp * (columns - 1)) / columns);
    }

    /**
     * Colunas da grade de aplicativos/serviços: tile mínimo de
     * 132dp (avatar + nome + selo sem apertar já em 360dp de
     * tela), fonte grande pede tile maior e cai uma coluna em
     * vez de cortar texto. Celular em pé: 2 (3 em tela larga
     * em pé); paisagem: 4; tablet: até 5.
     */
    public static int appColumns(int innerWidthDp,
                                 float fontScale) {
        int minTile = fontScale >= 1.3f ? 156
                : fontScale >= 1.15f ? 144 : 132;
        int max = innerWidthDp >= 760 ? 5
                : innerWidthDp >= 560 ? 4 : 3;
        return columnsFor(innerWidthDp, minTile, GRID_GAP_DP, max);
    }

    /**
     * Colunas de uma grade de botões/chips que pediu
     * {@code requested}: nunca mais colunas do que cabem com
     * botão mínimo de 96dp (112dp com fonte grande), e nunca
     * menos de 2 se foi pedido mais de 1 e há largura p/ isso.
     */
    public static int buttonColumns(int innerWidthDp,
                                    int requested,
                                    float fontScale) {
        if (requested <= 1) return 1;
        int minBtn = fontScale >= 1.3f ? 120
                : fontScale >= 1.15f ? 108 : 96;
        int fits = columnsFor(innerWidthDp, minBtn, GRID_GAP_DP,
                requested);
        return Math.max(1, Math.min(requested, fits));
    }

    /**
     * Botões por linha numa fileira de ações: fileira curta
     * (até 3) fica numa linha só — é controle segmentado/D-pad;
     * fileira longa quebra em linhas iguais de no máximo
     * {@code maxPerRow} em vez de espremer 5–6 botões.
     */
    public static int actionsPerRow(int innerWidthDp, int count,
                                    float fontScale) {
        if (count <= 3) return Math.max(1, count);
        int minBtn = fontScale >= 1.3f ? 104 : 88;
        int fits = columnsFor(innerWidthDp, minBtn, GRID_GAP_DP,
                count);
        return Math.max(2, Math.min(count, fits));
    }

    /**
     * Largura do tile de pôster na fileira do catálogo: mira
     * ~2,6 tiles visíveis no celular (o próximo espiando indica
     * que rola), com piso/teto p/ não deformar em tela larga.
     */
    public static int posterTileWidthDp(int contentWidthDp) {
        int target = Math.round(contentWidthDp / 2.6f);
        return Math.max(112, Math.min(144, target));
    }

    /** Altura do pôster: proporção fixa 2:3, sempre. */
    public static int posterHeightDp(int tileWidthDp) {
        return Math.round(tileWidthDp * 3f / 2f);
    }

    /**
     * Miniatura de vídeo 16:9 proporcional à largura do cartão:
     * ~28% do conteúdo, entre 88 e 128dp de largura.
     */
    public static int thumbWidthDp(int innerWidthDp) {
        int target = Math.round(innerWidthDp * 0.28f);
        return Math.max(88, Math.min(128, target));
    }

    /** Altura da miniatura: proporção fixa 16:9. */
    public static int thumbHeightDp(int thumbWidthDp) {
        return Math.round(thumbWidthDp * 9f / 16f);
    }

    /**
     * Coluna do rótulo nas barras do Perfil: proporcional, com
     * piso p/ ler e teto p/ a barra não sumir em tela larga.
     * O valor fica numa coluna fixa à direita (alinhado).
     */
    public static int barLabelWidthDp(int innerWidthDp) {
        int target = Math.round(innerWidthDp * 0.38f);
        return Math.max(96, Math.min(168, target));
    }

    /** Coluna fixa do número nas barras (tabular, alinhado). */
    public static final int BAR_VALUE_WIDTH_DP = 40;

    /**
     * Diâmetro do orbe de escuta: ~62% da menor dimensão da
     * tela, com piso/teto — em paisagem não estoura a altura.
     */
    public static int orbDiameterDp(int screenWidthDp,
                                    int screenHeightDp) {
        int smaller = Math.min(screenWidthDp, screenHeightDp);
        if (smaller <= 0) return 260;
        int target = Math.round(smaller * 0.62f);
        return Math.max(180, Math.min(340, target));
    }
}
