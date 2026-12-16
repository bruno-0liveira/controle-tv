package com.bruno.controletv.theme;


/**
 * Tema claro/escuro/automático + forma dos controles (v2.6,
 * pedido do Bruno: "gostaria de um tema mais escuro ou que desse
 * possibilidade do usuário escolher automaticamente ou
 * manualmente entre light e dark. Melhora um pouco os botões e o
 * visual está muito arredondado e quero um pouco mais quadrado
 * com o efeito 3D").
 *
 * Lógica pura, testável na JVM: modos, resolução pelo modo
 * noturno do sistema, paletas claro/escuro, contraste (WCAG),
 * clarear/escurecer p/ o degradê 3D e os raios "mais quadrados".
 * Quem desenha é o MainActivity (Views puras, sem dependência).
 */
public final class Theme {
    private Theme() {}

    // Modos guardados nas preferências (chave "theme_mode").
    public static final String AUTO = "automatico";
    public static final String LIGHT = "claro";
    public static final String DARK = "escuro";
    /** Padrão: segue o Android; Bruno troca p/ Escuro num toque. */
    public static final String DEFAULT_MODE = AUTO;

    // Raios v2.6: mais quadrado que a v2.5 (cartão 24, pílula 999).
    public static final int CARD_RADIUS_DP = 12;
    public static final int BUTTON_RADIUS_DP = 10;
    public static final int CHIP_RADIUS_DP = 8;
    public static final int TILE_RADIUS_DP = 12;
    public static final int INPUT_RADIUS_DP = 10;
    public static final int SHEET_RADIUS_DP = 16;
    public static final int POSTER_RADIUS_DP = 10;
    public static final int AVATAR_RADIUS_DP = 10;
    public static final int NAV_RADIUS_DP = 10;
    /** Profundidade da borda inferior 3D dos botões/cartões. */
    public static final int EDGE_DP = 3;

    /** Normaliza qualquer valor guardado (lixo/ausente = automático). */
    public static String parseMode(String stored) {
        if (LIGHT.equals(stored) || DARK.equals(stored)
                || AUTO.equals(stored)) {
            return stored;
        }
        return DEFAULT_MODE;
    }

    /** Escuro efetivo: manual manda; automático segue o sistema. */
    public static boolean resolveDark(String mode, boolean systemNight) {
        String m = parseMode(mode);
        if (DARK.equals(m)) return true;
        if (LIGHT.equals(m)) return false;
        return systemNight;
    }

    /** Próximo modo no toque rápido do cabeçalho. */
    public static String nextMode(String mode) {
        switch (parseMode(mode)) {
            case AUTO: return DARK;
            case DARK: return LIGHT;
            default: return AUTO;
        }
    }

    /** Rótulo pt-BR do modo (seletor em Mais). */
    public static String label(String mode) {
        switch (parseMode(mode)) {
            case LIGHT: return "Claro";
            case DARK: return "Escuro";
            default: return "Automático";
        }
    }

    /** Ícone+rótulo do botão rápido (mostra o modo atual). */
    public static String quickLabel(String mode, boolean darkNow) {
        switch (parseMode(mode)) {
            case LIGHT: return "☀️ Claro";
            case DARK: return "🌙 Escuro";
            default: return darkNow ? "🌗 Automático (escuro)"
                    : "🌗 Automático (claro)";
        }
    }

    /** Paleta completa de um tema (cores ARGB). */
    public static final class Palette {
        public final boolean dark;
        public final int bg;        // fundo da tela
        public final int card;      // superfície de cartão
        public final int btn;       // botão tonal
        public final int border;    // contorno
        public final int txt;       // texto principal
        public final int mut;       // texto secundário
        public final int acc;       // azul primário (fundo/texto)
        public final int onAcc;     // texto sobre o azul primário
        public final int ok;        // verde (fundo/texto)
        public final int onOk;      // texto sobre o verde
        public final int warn;      // âmbar de aviso (texto)
        public final int bad;       // vermelho de erro (texto)
        public final int powerBg;   // tonal vermelho (perigo)
        public final int gBlue;
        public final int gRed;
        public final int gYellow;
        public final int gGreen;
        public final int tonalGreen;
        public final int tonalYellow;
        public final int inputBg;   // campo de texto/busca
        public final int trackBg;   // trilha de barra/gráfico

        Palette(boolean dark, int bg, int card, int btn, int border,
                int txt, int mut, int acc, int onAcc, int ok,
                int onOk, int warn, int bad, int powerBg,
                int tonalGreen, int tonalYellow, int inputBg,
                int trackBg) {
            this.dark = dark;
            this.bg = bg;
            this.card = card;
            this.btn = btn;
            this.border = border;
            this.txt = txt;
            this.mut = mut;
            this.acc = acc;
            this.onAcc = onAcc;
            this.ok = ok;
            this.onOk = onOk;
            this.warn = warn;
            this.bad = bad;
            this.powerBg = powerBg;
            // Acentos "Google" da voz/gráficos: vivos nos dois
            // temas (só decorativos/estado, nunca texto corrido).
            this.gBlue = 0xFF4285F4;
            this.gRed = 0xFFEA4335;
            this.gYellow = 0xFFFBBC04;
            this.gGreen = 0xFF34A853;
            this.tonalGreen = tonalGreen;
            this.tonalYellow = tonalYellow;
            this.inputBg = inputBg;
            this.trackBg = trackBg;
        }
    }

    /** Claro v2.5 (Google/Material), sem mudança de cor. */
    public static Palette light() {
        return new Palette(false,
                0xFFF8F9FA, // bg
                0xFFFFFFFF, // card
                0xFFE8F0FE, // btn tonal azul
                0xFFDADCE0, // border
                0xFF202124, // txt
                0xFF5F6368, // mut
                0xFF1A73E8, // acc
                0xFFFFFFFF, // onAcc
                0xFF188038, // ok
                0xFFFFFFFF, // onOk
                0xFFB06000, // warn
                0xFFD93025, // bad
                0xFFFCE8E6, // powerBg
                0xFFE6F4EA, // tonalGreen
                0xFFFEF7E0, // tonalYellow
                0xFFF1F3F4, // inputBg
                0xFFF1F3F4);// trackBg
    }

    /**
     * Escuro v2.6: grafite/azul-marinho profundo, superfícies em
     * camadas e acentos Google clareados p/ contraste AA sobre
     * elas (texto sobre azul/verde preenchido vira azul-marinho
     * escuro, porque branco sobre azul claro não lê).
     */
    public static Palette dark() {
        return new Palette(true,
                0xFF0F141A, // bg
                0xFF1B232E, // card
                0xFF24344A, // btn tonal azul escuro
                0xFF36465C, // border
                0xFFE8EEF5, // txt
                0xFFA7B4C4, // mut
                0xFF8AB4F8, // acc (azul claro Google dark)
                0xFF0B1B33, // onAcc
                0xFF81C995, // ok (verde claro)
                0xFF0C2415, // onOk
                0xFFF9C74F, // warn (âmbar claro)
                0xFFF28B82, // bad (vermelho claro)
                0xFF3A1D1B, // powerBg
                0xFF17301F, // tonalGreen
                0xFF33270E, // tonalYellow
                0xFF141C26, // inputBg (afundado no cartão)
                0xFF2A3646);// trackBg
    }

    public static Palette palette(boolean dark) {
        return dark ? dark() : light();
    }

    /**
     * Clareia (fração &gt; 0, mistura com branco) ou escurece
     * (fração &lt; 0, mistura com preto) mantendo o alfa. É o
     * degradê/borda do efeito 3D: topo claro, base e borda
     * inferior mais escuras.
     */
    public static int shade(int color, double fraction) {
        double f = Math.max(-1.0, Math.min(1.0, fraction));
        int a = (color >>> 24) & 0xFF;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int target = f >= 0 ? 255 : 0;
        double k = Math.abs(f);
        r = (int) Math.round(r + (target - r) * k);
        g = (int) Math.round(g + (target - g) * k);
        b = (int) Math.round(b + (target - b) * k);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Luminância relativa WCAG de uma cor ARGB. */
    public static double luminance(int color) {
        return 0.2126 * channel((color >> 16) & 0xFF)
                + 0.7152 * channel((color >> 8) & 0xFF)
                + 0.0722 * channel(color & 0xFF);
    }

    private static double channel(int v) {
        double s = v / 255.0;
        return s <= 0.03928 ? s / 12.92
                : Math.pow((s + 0.055) / 1.055, 2.4);
    }

    /** Razão de contraste WCAG entre duas cores (1..21). */
    public static double contrast(int fg, int bg) {
        double l1 = luminance(fg);
        double l2 = luminance(bg);
        double hi = Math.max(l1, l2);
        double lo = Math.min(l1, l2);
        return (hi + 0.05) / (lo + 0.05);
    }
}
