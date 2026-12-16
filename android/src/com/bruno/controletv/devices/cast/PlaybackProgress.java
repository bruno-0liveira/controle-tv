package com.bruno.controletv.devices.cast;

import java.util.Locale;

/**
 * Barra de progresso do Chromecast (v2.4, pedido do Bruno):
 * "quando tiver abrindo algum vídeo do YouTube, seja do Prime
 * Video, do Netflix ou HBO, a barra de progresso do vídeo para que
 * o usuário consiga arrastar, voltar do início, empurrar por meio,
 * por fim etc."
 *
 * Lógica pura, testável na JVM: formatação de tempo, alvos de seek
 * (início/meio/quase-fim/±segundos/fração da barra) sempre presos
 * dentro do vídeo, interpolação da posição entre um MEDIA_STATUS e
 * outro (o Chromecast só avisa de vez em quando; tocando, a barra
 * anda sozinha) e leitura da capacidade de seek que o receiver
 * anuncia (supportedMediaCommands, bit SEEK=2 no protocolo Cast).
 *
 * Quem decide se o seek vale é o aplicativo receptor (YouTube,
 * Netflix, HBO Max, Prime Video…): alguns restringem (ao vivo,
 * anúncio, conteúdo sem duração). Aqui só calculamos o alvo certo
 * e dizemos honestamente quando não dá.
 */
public final class PlaybackProgress {
    private PlaybackProgress() {}

    /** Bit de SEEK em supportedMediaCommands (protocolo Cast). */
    public static final int CMD_SEEK = 2;
    /** Bit de PAUSE em supportedMediaCommands. */
    public static final int CMD_PAUSE = 1;

    /** "Quase fim": para 10s antes do fim (não pula pros créditos). */
    public static final double END_MARGIN_SECONDS = 10;

    /** Tempo p/ tela: 0:07, 12:34, 1:02:03. Negativo/desconhecido = --:--. */
    public static String fmt(double seconds) {
        if (seconds < 0 || Double.isNaN(seconds)
                || Double.isInfinite(seconds)) {
            return "--:--";
        }
        long s = Math.round(seconds);
        if (s < 3600) {
            return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
        }
        return String.format(Locale.US, "%d:%02d:%02d",
                s / 3600, (s % 3600) / 60, s % 60);
    }

    /** Alvo de seek preso em [0, duração]; sem duração, só >= 0. */
    public static double clampSeek(double target, double duration) {
        if (Double.isNaN(target) || target < 0) return 0;
        if (duration > 0 && target > duration) return duration;
        return target;
    }

    public static double startTarget() {
        return 0;
    }

    /** Meio do vídeo; -1 se a duração é desconhecida. */
    public static double middleTarget(double duration) {
        return duration > 0 ? duration / 2.0 : -1;
    }

    /**
     * "Quase fim": duração-10s (ou 95% em vídeo curto), nunca o fim
     * exato — cair no último segundo costuma encerrar/pular para o
     * próximo episódio antes de o Bruno ver o final. -1 sem duração.
     */
    public static double endTarget(double duration) {
        if (duration <= 0) return -1;
        double byMargin = duration - END_MARGIN_SECONDS;
        double byFraction = duration * 0.95;
        return clampSeek(Math.max(byMargin, Math.min(byFraction,
                duration - 1)), duration);
    }

    /** Alvo ao arrastar a barra: fração 0..1 da duração. */
    public static double fractionTarget(double fraction, double duration) {
        if (duration <= 0) return -1;
        double f = Double.isNaN(fraction) ? 0
                : Math.max(0, Math.min(1, fraction));
        return clampSeek(f * duration, duration);
    }

    /** Alvo de ±N segundos a partir da posição atual. */
    public static double deltaTarget(double current, double delta,
                                     double duration) {
        double base = current < 0 || Double.isNaN(current) ? 0 : current;
        return clampSeek(base + delta, duration);
    }

    /**
     * Posição estimada agora: tocando, soma o tempo desde o último
     * MEDIA_STATUS; pausado/carregando/ocioso, fica onde estava.
     * Nunca passa da duração conhecida.
     */
    public static double positionAt(double currentTime, String playerState,
                                    long receivedAtMs, long nowMs,
                                    double duration) {
        if (currentTime < 0 || Double.isNaN(currentTime)) return -1;
        double pos = currentTime;
        if ("PLAYING".equals(playerState) && receivedAtMs > 0
                && nowMs > receivedAtMs) {
            pos += (nowMs - receivedAtMs) / 1000.0;
        }
        return clampSeek(pos, duration);
    }

    /**
     * O receiver aceita seek? supportedMediaCommands ausente (null)
     * = não sabemos: tenta mesmo assim (YouTube/Netflix/HBO/Prime
     * costumam aceitar em filme/série) e o estado seguinte confirma.
     * Bit SEEK desligado = não aceita; a tela avisa em vez de fingir.
     */
    public static boolean seekSupported(Integer supportedCommands) {
        return supportedCommands == null
                || (supportedCommands & CMD_SEEK) != 0;
    }

    /** true quando o receiver disse explicitamente que NÃO tem seek. */
    public static boolean seekExplicitlyUnsupported(
            Integer supportedCommands) {
        return supportedCommands != null
                && (supportedCommands & CMD_SEEK) == 0;
    }

    /** Ao vivo: streamType LIVE ou sem duração para arrastar. */
    public static boolean isLive(String streamType, double duration) {
        return "LIVE".equalsIgnoreCase(streamType == null ? "" : streamType);
    }

    /** Dá para arrastar a barra? Precisa de duração e de seek. */
    public static boolean canSeek(double duration, String streamType,
                                  Integer supportedCommands) {
        return duration > 0 && !isLive(streamType, duration)
                && seekSupported(supportedCommands);
    }

    /** Fração 0..1 da barra para a posição (0 sem duração). */
    public static double fraction(double position, double duration) {
        if (duration <= 0 || position < 0) return 0;
        return Math.max(0, Math.min(1, position / duration));
    }
}
