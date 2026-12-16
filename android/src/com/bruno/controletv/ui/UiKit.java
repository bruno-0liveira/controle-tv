package com.bruno.controletv.ui;

import android.content.Context;
import android.text.TextUtils;
import android.widget.TextView;

/**
 * Utilidades visuais compartilhadas pelas Views do pacote ui:
 * conversão dp→px, tokens de espaçamento do grid (v3.4, ver
 * {@link LayoutGrid}) e acabamento de texto (ellipsis e
 * números tabulares) aplicado igual em toda tela.
 */
public final class UiKit {
    private UiKit() {}

    // Tokens do grid (espelham LayoutGrid p/ quem desenha).
    public static final int SPACE_XS = LayoutGrid.SPACE_XS;
    public static final int SPACE_SM = LayoutGrid.SPACE_SM;
    public static final int SPACE_MD = LayoutGrid.SPACE_MD;
    public static final int SPACE_LG = LayoutGrid.SPACE_LG;
    public static final int SPACE_XL = LayoutGrid.SPACE_XL;
    public static final int PAGE_PADDING =
            LayoutGrid.PAGE_PADDING_DP;
    public static final int CARD_PADDING =
            LayoutGrid.CARD_PADDING_DP;
    public static final int SECTION_GAP =
            LayoutGrid.SECTION_GAP_DP;
    public static final int GRID_GAP = LayoutGrid.GRID_GAP_DP;
    public static final int TOUCH_MIN = LayoutGrid.TOUCH_MIN_DP;

    /** Converte dp para pixels na densidade da tela atual. */
    public static int dp(Context context, int value) {
        return Math.round(value
                * context.getResources().getDisplayMetrics().density);
    }

    /**
     * Título/rótulo enquadrado: no máximo {@code lines} linhas
     * e reticências no fim — nunca empurra o vizinho nem corta
     * no meio da palavra sem avisar.
     */
    public static TextView ellipsize(TextView view, int lines) {
        view.setMaxLines(Math.max(1, lines));
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    /**
     * Números tabulares (tempo, volume, contagem): cada dígito
     * com a mesma largura, a coluna não dança a cada segundo.
     */
    public static TextView tabular(TextView view) {
        view.setFontFeatureSettings("tnum");
        return view;
    }
}
