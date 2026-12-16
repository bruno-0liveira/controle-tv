package com.bruno.controletv.voice;

/**
 * Estado visual da escuta de voz (v2.3, pedido do Bruno: "quando
 * tocar no botão de falar, mostrar um sinal claro de que o app
 * está ouvindo"; v2.5: visual inspirado no Google — quatro pontos
 * coloridos animados, implementação original). Lógica pura,
 * testável na JVM: a tela só desenha o que este estado diz
 * (título, detalhe, altura dos pontos).
 */
public final class VoiceUiState {
    private VoiceUiState() {}

    public enum Phase { IDLE, LISTENING, PROCESSING, HEARD, ERROR }

    /** Cores dos quatro pontos (azul, vermelho, amarelo, verde). */
    public static final int[] DOT_COLORS = {
            0xFF4285F4, 0xFFEA4335, 0xFFFBBC04, 0xFF34A853};

    public static final class State {
        public final Phase phase;
        /** Transcrição parcial/final, ou mensagem de erro. */
        public final String text;
        /** Nível de volume 0..5 para as barrinhas. */
        public final int level;

        State(Phase phase, String text, int level) {
            this.phase = phase;
            this.text = text == null ? "" : text;
            this.level = Math.max(0, Math.min(5, level));
        }

        public boolean visible() {
            return phase != Phase.IDLE;
        }

        public String title() {
            switch (phase) {
                case LISTENING:
                    return "Ouvindo...";
                case PROCESSING:
                    return "Entendendo...";
                case HEARD:
                    return "Entendi ✓";
                case ERROR:
                    return "Não consegui ouvir";
                default:
                    return "";
            }
        }

        public String detail() {
            switch (phase) {
                case LISTENING:
                    return text.isEmpty()
                            ? "Ex.: \"Verifica se tem Matrix no "
                              + "Netflix\" · \"quero ver My Little "
                              + "Pony\" · \"abrir HBO Max\""
                            : "\"" + text + "\"";
                case PROCESSING:
                case HEARD:
                    return text.isEmpty() ? "" : "\"" + text + "\"";
                case ERROR:
                    return text;
                default:
                    return "";
            }
        }

        /**
         * Altura relativa (0..1) de cada um dos 4 pontos no instante
         * tick (a tela avança ~20x/s): ouvindo, onda em sequência com
         * amplitude pelo volume da voz; entendendo, pulso junto e
         * menor; entendeu, todos altos; erro, todos baixos/parados.
         */
        public float[] dotHeights(long tick) {
            float[] out = new float[4];
            for (int i = 0; i < 4; i++) {
                switch (phase) {
                    case LISTENING: {
                        double wave = 0.5 + 0.5 * Math.sin(
                                tick * 0.55 - i * 1.1);
                        double amp = 0.35 + level * 0.13; // 0.48..1.0
                        out[i] = (float) Math.max(0.18,
                                Math.min(1.0, wave * amp + 0.15));
                        break;
                    }
                    case PROCESSING: {
                        double pulse = 0.5 + 0.5 * Math.sin(tick * 0.7);
                        out[i] = (float) (0.35 + pulse * 0.3);
                        break;
                    }
                    case HEARD:
                        out[i] = 0.9f;
                        break;
                    default:
                        out[i] = 0.22f;
                }
            }
            return out;
        }

        /** Quanto os pontos convergem p/ o centro (0=espalhados). */
        public float dotConvergence(long tick) {
            if (phase != Phase.PROCESSING) return 0f;
            return (float) (0.45 + 0.2 * Math.sin(tick * 0.7));
        }


        /** Fração do volume 0..1 (nível 0..5 do RMS). */
        public float levelFraction() {
            return level / 5f;
        }

        /**
         * Escala do núcleo do orb gigante (v3.1, estilo Ok
         * Google): ouvindo, respira e cresce com o volume da
         * voz; entendendo, pulsa contido; entendi, abre;
         * erro, encolhe. tick avança ~60x/s na tela.
         */
        public float orbScale(long tick) {
            double wave = 0.5 + 0.5 * Math.sin(tick * 0.11);
            switch (phase) {
                case LISTENING:
                    return (float) (0.92 + wave * 0.05
                            + levelFraction() * 0.16);
                case PROCESSING:
                    return (float) (0.96 + wave * 0.04);
                case HEARD:
                    return 1.08f;
                case ERROR:
                    return 0.88f;
                default:
                    return 1.0f;
            }
        }

        /**
         * Escala de um anel concêntrico (0=mais interno) que
         * expande e some com a voz; entendendo, anéis giram
         * fechados; erro, parados e fracos.
         */
        public float ringScale(long tick, int ring) {
            double phaseWave = ((tick * 0.012 + ring * 0.33) % 1.0);
            switch (phase) {
                case LISTENING:
                    return (float) (1.08 + phaseWave
                            * (0.35 + levelFraction() * 0.55));
                case PROCESSING:
                    return (float) (1.12 + ring * 0.16
                            + 0.03 * Math.sin(tick * 0.15
                                    + ring));
                case HEARD:
                    return 1.18f + ring * 0.22f;
                default:
                    return 1.10f + ring * 0.14f;
            }
        }

        /** Opacidade do anel (some ao expandir). 0..1. */
        public float ringAlpha(long tick, int ring) {
            if (phase == Phase.ERROR || phase == Phase.IDLE) {
                return 0.25f;
            }
            if (phase == Phase.HEARD) return 0.55f;
            double phaseWave = ((tick * 0.012 + ring * 0.33) % 1.0);
            double base = phase == Phase.LISTENING
                    ? 0.35 + levelFraction() * 0.6 : 0.7;
            return (float) Math.max(0.05,
                    base * (1.0 - phaseWave));
        }

        /**
         * Ângulo (graus) dos arcos/pontos orbitais: ouvindo,
         * gira devagar; entendendo, gira rápido e converge;
         * entendi/erro, para.
         */
        public float orbitAngle(long tick) {
            switch (phase) {
                case LISTENING:
                    return (float) ((tick * 1.2) % 360);
                case PROCESSING:
                    return (float) ((tick * 4.5) % 360);
                default:
                    return 0f;
            }
        }

        /** Raio orbital relativo ao núcleo (converge ao entender). */
        public float orbitRadius(long tick) {
            if (phase == Phase.PROCESSING) {
                return (float) (1.28
                        - 0.18 * (0.5 + 0.5
                                * Math.sin(tick * 0.15)));
            }
            if (phase == Phase.HEARD) return 1.42f;
            return 1.34f + levelFraction() * 0.10f;
        }

        /** Barrinhas de volume: "▁▂▃▄▅" acesas até o nível. */
        public String bars() {
            String glyphs = "▁▂▃▄▅";
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5; i++) {
                sb.append(i < level ? glyphs.charAt(i) : '·');
            }
            return sb.toString();
        }
    }

    public static State idle() {
        return new State(Phase.IDLE, "", 0);
    }

    public static State listening() {
        return new State(Phase.LISTENING, "", 1);
    }

    /** Parcial ao vivo (EXTRA_PARTIAL_RESULTS), sem perder o nível. */
    public static State partial(State current, String heard) {
        int level = current == null ? 1 : Math.max(1, current.level);
        return new State(Phase.LISTENING,
                heard == null ? "" : heard.trim(), level);
    }

    /** Volume do microfone (onRmsChanged, aprox. -2..10 dB). */
    public static State rms(State current, float rmsDb) {
        if (current == null || current.phase != Phase.LISTENING) {
            return current == null ? idle() : current;
        }
        return new State(Phase.LISTENING, current.text,
                levelFromRms(rmsDb));
    }

    static int levelFromRms(float rmsDb) {
        if (Float.isNaN(rmsDb) || rmsDb <= -2f) return 1;
        if (rmsDb < 1f) return 2;
        if (rmsDb < 4f) return 3;
        if (rmsDb < 7f) return 4;
        return 5;
    }

    /** Fim da fala: pontos convergem/pulsam enquanto entende. */
    public static State processing(State current) {
        return new State(Phase.PROCESSING,
                current == null ? "" : current.text, 3);
    }

    public static State heard(String heard) {
        return new State(Phase.HEARD,
                heard == null ? "" : heard.trim(), 5);
    }

    public static State error(String message) {
        return new State(Phase.ERROR,
                message == null ? "" : message, 0);
    }
}
