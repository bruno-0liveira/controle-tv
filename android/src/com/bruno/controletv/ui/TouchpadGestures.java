package com.bruno.controletv.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Touchpad do Controle Samsung (v3.10.0): gestos viram
 * teclas direcionais do controle remoto existente
 * (KEY_UP/DOWN/LEFT/RIGHT/ENTER/RETURN/TOOLS via
 * WebSocket). v3.11.0: modo Mouse experimental usa o canal
 * ProcessMouseDevice que a TV anunciou (touchEnable);
 * modo Setas continua como reserva. Deslizar navega com
 * aceleração e limite de ritmo para não inundar a TV.
 *
 * Lógica pura, testável na JVM: distância acumulada,
 * direção dominante, aceleração por velocidade, debounce
 * (intervalo mínimo entre teclas), toque, toque com dois
 * dedos e pressionar e segurar.
 */
public final class TouchpadGestures {
    private TouchpadGestures() {}

    public static final String KEY_UP = "KEY_UP";
    public static final String KEY_DOWN = "KEY_DOWN";
    public static final String KEY_LEFT = "KEY_LEFT";
    public static final String KEY_RIGHT = "KEY_RIGHT";
    public static final String KEY_ENTER = "KEY_ENTER";
    public static final String KEY_RETURN = "KEY_RETURN";
    /** Pressionar e segurar = Opções/Ferramentas da TV. */
    public static final String KEY_TOOLS = "KEY_TOOLS";

    /** Sensibilidade persistida (Configurações avançadas). */
    public enum Sensitivity {
        LOW(72), NORMAL(48), HIGH(32);

        /** Distância (dp) por passo de seta. */
        public final int stepDp;

        Sensitivity(int stepDp) { this.stepDp = stepDp; }

        public String label() {
            switch (this) {
                case LOW: return "Baixa";
                case HIGH: return "Alta";
                default: return "Normal";
            }
        }

        public Sensitivity next() {
            switch (this) {
                case LOW: return NORMAL;
                case NORMAL: return HIGH;
                default: return LOW;
            }
        }

        public static Sensitivity parse(String stored) {
            if (stored != null) {
                for (Sensitivity s : values()) {
                    if (s.name().equalsIgnoreCase(stored.trim())) {
                        return s;
                    }
                }
            }
            return NORMAL;
        }
    }

    /** Modo do touchpad (v3.11.0): mouse ou setas. */
    public enum Mode {
        MOUSE, ARROWS;
        public static Mode parse(String stored) {
            return "ARROWS".equalsIgnoreCase(
                    stored == null ? "" : stored.trim())
                    ? ARROWS : MOUSE;
        }
        public String label() {
            return this == MOUSE ? "Mouse" : "Setas";
        }
    }
    public static final String KEY_MODE = "touchpad_mode";

    /** Teto de deslocamento por evento de mouse (px da TV). */
    public static final int MOUSE_MAX_DELTA = 240;
    /** Intervalo mínimo entre Move enviados (não inundar). */
    public static final long MOUSE_MIN_INTERVAL_MS = 40;

    /**
     * Delta do dedo (px do celular) -> delta do ponteiro:
     * escala pela sensibilidade, arredonda e limita. Delta
     * pequeno demais volta {0,0} (quem chama acumula).
     */
    public static int[] mouseDelta(double dxPx, double dyPx,
                                   Sensitivity sensitivity) {
        double scale = sensitivity == Sensitivity.HIGH ? 2.2
                : sensitivity == Sensitivity.LOW ? 1.0 : 1.6;
        int dx = clampDelta((int) Math.round(dxPx * scale));
        int dy = clampDelta((int) Math.round(dyPx * scale));
        return new int[]{dx, dy};
    }

    private static int clampDelta(int v) {
        return Math.max(-MOUSE_MAX_DELTA,
                Math.min(MOUSE_MAX_DELTA, v));
    }

    public static boolean mouseMoveDue(long lastSentMs,
                                       long nowMs) {
        return nowMs - lastSentMs >= MOUSE_MIN_INTERVAL_MS;
    }

    public static final String KEY_SENSITIVITY =
            "touchpad_sensitivity";
    /** Intervalo mínimo entre teclas (não inundar a TV). */
    public static final long MIN_KEY_INTERVAL_MS = 90;
    public static final long TAP_MAX_MS = 300;
    public static final long LONG_PRESS_MS = 500;

    /**
     * Motor de gestos: alimente down/move/up com posição
     * (px), tempo (ms) e nº de dedos; receba as teclas a
     * enviar agora. Passos acumulados além do ritmo ficam
     * pendentes e saem em {@link #drain(long)}.
     */
    public static final class Engine {
        private final double stepPx;
        private final double slopPx;
        private boolean down;
        private long downAtMs;
        private int maxFingers;
        private double startX;
        private double startY;
        private double lastX;
        private double lastY;
        private long lastMoveMs;
        private double accX;
        private double accY;
        private double totalMove;
        private int pendingSteps;
        private String pendingKey;
        private long lastKeyAtMs = Long.MIN_VALUE / 2;

        public Engine(double stepPx) {
            this.stepPx = Math.max(8, stepPx);
            this.slopPx = Math.max(6, stepPx * 0.35);
        }

        public void onDown(double x, double y, long nowMs,
                           int fingers) {
            down = true;
            downAtMs = nowMs;
            maxFingers = Math.max(1, fingers);
            startX = lastX = x;
            startY = lastY = y;
            lastMoveMs = nowMs;
            accX = accY = 0;
            totalMove = 0;
        }

        public void onPointerDown(int fingers) {
            if (down) maxFingers = Math.max(maxFingers,
                    fingers);
        }

        /**
         * Deslizar/rolar: acumula no eixo dominante e emite
         * passos proporcionais à distância, com aceleração
         * (deslize rápido = passos mais curtos, até 3x).
         */
        public List<String> onMove(double x, double y,
                                   long nowMs) {
            List<String> out = new ArrayList<>();
            if (!down) return out;
            double dx = x - lastX;
            double dy = y - lastY;
            lastX = x;
            lastY = y;
            long dt = Math.max(1, nowMs - lastMoveMs);
            lastMoveMs = nowMs;
            totalMove += Math.hypot(dx, dy);
            accX += dx;
            accY += dy;
            double speed = Math.hypot(dx, dy) / dt; // px/ms
            double accel = Math.min(3.0, 1.0 + speed * 1.2);
            double threshold = stepPx / accel;
            // Direção dominante: o eixo maior manda; o outro
            // zera para não andar em diagonal por acidente.
            if (Math.abs(accX) >= Math.abs(accY)) {
                while (Math.abs(accX) >= threshold) {
                    queue(accX > 0 ? KEY_RIGHT : KEY_LEFT);
                    accX -= Math.signum(accX) * threshold;
                    accY = 0;
                }
            } else {
                while (Math.abs(accY) >= threshold) {
                    queue(accY > 0 ? KEY_DOWN : KEY_UP);
                    accY -= Math.signum(accY) * threshold;
                    accX = 0;
                }
            }
            out.addAll(drain(nowMs));
            return out;
        }

        /**
         * Soltar: toque curto = OK; dois dedos = Voltar;
         * segurar sem deslizar = Opções (KEY_TOOLS).
         * Deslize não vira toque.
         */
        public List<String> onUp(long nowMs) {
            List<String> out = new ArrayList<>();
            if (!down) return out;
            down = false;
            long duration = nowMs - downAtMs;
            double displacement = Math.hypot(lastX - startX,
                    lastY - startY);
            boolean still = displacement <= slopPx
                    && totalMove <= slopPx * 2;
            if (still && maxFingers >= 2
                    && duration < LONG_PRESS_MS) {
                out.add(KEY_RETURN);
            } else if (still && duration >= LONG_PRESS_MS) {
                out.add(KEY_TOOLS);
            } else if (still && duration <= TAP_MAX_MS) {
                out.add(KEY_ENTER);
            }
            pendingSteps = 0;
            pendingKey = null;
            return out;
        }

        /** Cancelar gesto (saiu da área/tela): nada envia. */
        public void onCancel() {
            down = false;
            pendingSteps = 0;
            pendingKey = null;
            accX = accY = 0;
        }

        private void queue(String key) {
            if (key.equals(pendingKey)) {
                pendingSteps++;
            } else {
                pendingKey = key;
                pendingSteps = 1;
            }
            // Teto de passos pendentes: deslize longo não
            // vira fila infinita de teclas na TV.
            pendingSteps = Math.min(pendingSteps, 12);
        }

        /** Teclas liberadas pelo ritmo (debounce). */
        public List<String> drain(long nowMs) {
            List<String> out = new ArrayList<>();
            while (pendingSteps > 0
                    && nowMs - lastKeyAtMs
                            >= MIN_KEY_INTERVAL_MS) {
                out.add(pendingKey);
                pendingSteps--;
                lastKeyAtMs = nowMs;
                // Um por chamada no ritmo normal; o próximo
                // sai no próximo move/tick após o intervalo.
                break;
            }
            if (pendingSteps == 0) pendingKey = null;
            return out;
        }

        public int pendingSteps() { return pendingSteps; }
    }
}
