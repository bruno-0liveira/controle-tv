package com.bruno.controletv.ads;

/**
 * Propagandas no Chromecast (v2.6, pedido do Bruno:
 * "implemente também para pular automaticamente quando houver
 * alguma propaganda no Chromecast") — só pelo caminho oficial.
 *
 * O que a pesquisa na documentação do Cast mostrou:
 * - O MEDIA_STATUS traz {@code breakStatus} (breakId,
 *   breakClipId, currentBreakTime, currentBreakClipTime,
 *   whenSkippable em segundos) SOMENTE enquanto uma propaganda
 *   está tocando, e apenas se o aplicativo receptor anunciar.
 *   whenSkippable ausente = propaganda não pulável.
 * - Pular é o comando oficial {@code SKIP_AD} no namespace de
 *   mídia, e o receptor anuncia suporte no bit
 *   COMMAND_SKIP_AD (512) de supportedMediaCommands.
 * - O receptor do YouTube (MDX/Lounge) NÃO expõe breakStatus nos
 *   testes reais: sem campo explícito, não dá para saber que é
 *   propaganda — e a gente não chuta pelo título nem força seek
 *   por cima do anúncio (isso seria contornar o serviço).
 *
 * Então o legítimo aqui: detectar pelo campo explícito,
 * silenciar o Chromecast durante a propaganda e restaurar o som
 * depois, e mandar o SKIP_AD oficial (automático ou pelo botão)
 * só quando o receptor disser que já pode pular. Sem anúncio
 * detectável: botão de mudo rápido manual e a explicação honesta
 * (YouTube Premium é o caminho oficial sem propagandas).
 *
 * v3.5.0 (pedido do Bruno depois do diagnóstico real): o
 * receptor do YouTube dele NÃO anuncia breakStatus, mas a
 * propaganda de 6s deixou assinatura no MEDIA_STATUS — o vídeo
 * principal tinha 12:38 com seek, e o segmento caiu para 0:06
 * sem seek e com a posição zerada, voltando depois para
 * 9:46/12:38. O {@link HeuristicDetector} reconhece esse
 * colapso de duração (com confirmações repetidas e botão
 * "Não é propaganda" para corrigir) e alimenta as MESMAS ações
 * oficiais de silenciar/pular/acelerar. Nada de seek por cima
 * do anúncio nem de recarregar o vídeo.
 *
 * Lógica pura, testável na JVM; quem manda comando é a tela.
 */
public final class AdGuard {
    private AdGuard() {}

    /** Bit COMMAND_SKIP_AD em supportedMediaCommands. */
    public static final int CMD_SKIP_AD = 512;

    /** O que a tela deve fazer depois de um estado novo. */
    public enum Action { NONE, MUTE, UNMUTE, SKIP, MUTE_AND_SKIP }

    /**
     * Pode pular AGORA? Só com tudo explícito: propaganda tocando,
     * receptor anunciando SKIP_AD e whenSkippable já atingido.
     * supportedMediaCommands ausente = não sabemos = não pula.
     */
    public static boolean skipAllowed(boolean adPlaying,
            Integer supportedMediaCommands, double whenSkippable,
            double currentBreakClipTime) {
        return adPlaying
                && supportedMediaCommands != null
                && (supportedMediaCommands & CMD_SKIP_AD) != 0
                && whenSkippable >= 0
                && currentBreakClipTime >= whenSkippable;
    }

    /**
     * Pode MANDAR o SKIP_AD oficial agora? (v3.5.1) Dois
     * caminhos: anúncio anunciado pelo receptor e já pulável
     * ({@link #skipAllowed}), OU propaganda detectada pela
     * heurística da duração curta — nesse caso o receptor não
     * anunciou nada (diagnóstico real da v3.5.0: o gate antigo
     * bloqueou 14 tentativas), mas o comando continua sendo o
     * oficial, rate-limited pelo vigia, sem seek por cima.
     * Sem sessão de mídia, nunca manda.
     */
    public static boolean skipSendAllowed(boolean hasSession,
            boolean announcedSkippable, boolean heuristicDetected) {
        return hasSession
                && (announcedSkippable || heuristicDetected);
    }

    /**
     * Seek de correção da retomada (Continuar assistindo) pode
     * ir agora? (v3.5.1) No diagnóstico real ele disparou
     * durante o primeiro segmento de propaganda de 6s
     * ("SEEK retomada -> 0:06 de 0:06", alvo 588s clampado).
     * Suprime enquanto houver segmento de propaganda —
     * anunciado, heurístico ou pela assinatura crua (duração
     * colapsada vs. o vídeo esperado, alvo além da duração
     * atual, seek explicitamente não suportado) — e só libera
     * quando a duração/seek do vídeo principal voltarem.
     */
    public static boolean resumeSeekAllowed(boolean announcedAd,
            boolean heuristicAd, double duration,
            double expectedDuration, boolean seekUnsupported,
            double startSeconds) {
        if (announcedAd || heuristicAd) return false;
        if (seekUnsupported) return false;
        if (duration > 0 && startSeconds > duration) return false;
        if (expectedDuration >= HeuristicDetector.MAIN_MIN_SECONDS
                && duration > 0
                && duration <= HeuristicDetector.AD_STRONG_MAX_SECONDS
                && duration < expectedDuration * 0.5) {
            return false;
        }
        return true;
    }

    /** Segundos até poder pular; -1 = não pulável/desconhecido. */
    public static double secondsUntilSkippable(double whenSkippable,
            double currentBreakClipTime) {
        if (whenSkippable < 0) return -1;
        return Math.max(0, whenSkippable
                - Math.max(0, currentBreakClipTime));
    }

    /**
     * Máquina de estados do silenciar/pular automático.
     * Regras de respeito ao Bruno: se já estava mudo antes, não
     * desmuta depois; se ele desmutar no meio da propaganda, não
     * silencia de novo naquele anúncio; desligar o automático no
     * meio restaura o som na hora.
     */
    public static final class Machine {
        private boolean mutedByUs;
        // v3.3 (auditoria lógica): mute ainda não confirmado
        // pelo receiver NÃO é desmudo do Bruno — sem isto o
        // ticker de 500ms cancelava a restauração e o
        // Chromecast ficava mudo para sempre.
        private boolean sawMuted;
        private boolean userUnmutedThisAd;
        private String skipSentForClip; // null = ainda não pulou
        private String currentClip = "";
        private boolean adWasPlaying;

        public boolean mutedByUs() { return mutedByUs; }
        public boolean adPlaying() { return adWasPlaying; }

        /**
         * Um MEDIA_STATUS novo. clipId identifica o anúncio atual
         * ("" se o receptor não mandar); receiverMuted é o mudo
         * atual do aparelho.
         */
        public Action onStatus(boolean autoMute, boolean autoSkip,
                boolean adPlaying, String clipId,
                boolean receiverMuted, boolean skipAllowedNow) {
            String clip = clipId == null ? "" : clipId;
            if (adPlaying && !clip.equals(currentClip)) {
                // Anúncio novo: rearma pular e o respeito ao desmudo.
                currentClip = clip;
                userUnmutedThisAd = false;
            }
            if (!adPlaying) {
                currentClip = "";
                userUnmutedThisAd = false;
                skipSentForClip = null;
            }
            boolean wasPlaying = adWasPlaying;
            adWasPlaying = adPlaying;

            if (!adPlaying) {
                if (mutedByUs) {
                    mutedByUs = false;
                    sawMuted = false;
                    // Só restaura se continua mudo (se o Bruno já
                    // desmutou, não mexe em nada).
                    return receiverMuted ? Action.UNMUTE : Action.NONE;
                }
                return Action.NONE;
            }
            // Propaganda tocando.
            if (mutedByUs && receiverMuted) sawMuted = true;
            if (mutedByUs && sawMuted && !receiverMuted) {
                // Bruno desmutou na mão: respeita neste anúncio.
                mutedByUs = false;
                userUnmutedThisAd = true;
            }
            boolean wantMute = autoMute && !receiverMuted
                    && !userUnmutedThisAd && !mutedByUs;
            String clipKey = clip.isEmpty() ? "\0sem-id" : clip;
            boolean wantSkip = autoSkip && skipAllowedNow
                    && !clipKey.equals(skipSentForClip);
            if (wantSkip) skipSentForClip = clipKey;
            if (wantMute) { mutedByUs = true; sawMuted = false; }
            if (wantMute && wantSkip) return Action.MUTE_AND_SKIP;
            if (wantSkip) return Action.SKIP;
            if (wantMute) return Action.MUTE;
            // Desligou o silenciar automático no meio: restaura.
            if (!autoMute && mutedByUs && wasPlaying) {
                mutedByUs = false;
                return receiverMuted ? Action.UNMUTE : Action.NONE;
            }
            return Action.NONE;
        }

        /** Automático desligado de vez: restaura se fomos nós. */
        public Action onDisabled(boolean receiverMuted) {
            adWasPlaying = false;
            currentClip = "";
            skipSentForClip = null;
            userUnmutedThisAd = false;
            if (mutedByUs) {
                mutedByUs = false;
                return receiverMuted ? Action.UNMUTE : Action.NONE;
            }
            return Action.NONE;
        }
    }

    /**
     * Acelerar propaganda (v3.4.1, pedido do Bruno): tenta
     * velocidade 10x pelo comando oficial SET_PLAYBACK_RATE do
     * Cast. Quem decide é o receptor (YouTube pode ignorar em
     * anúncio); a máquina só tenta com limite, observa o
     * playbackRate anunciado e NUNCA deixa o vídeo acelerado:
     * restaura 1.0 ao fim do anúncio, no prazo manual (60s),
     * ao pausar, ao desligar o automático ou ao sair do app.
     * Lógica pura; quem manda comando é a tela.
     */
    public static final class RateMachine {
        public enum Decision { NONE, SEND_FAST, SEND_NORMAL }
        public static final double FAST_RATE = 10.0;
        public static final double NORMAL_RATE = 1.0;
        public static final long MANUAL_WINDOW_MS = 60000;
        public static final long RETRY_MS = 2000;
        public static final int MAX_ATTEMPTS = 30;

        private boolean active;
        private boolean manual;
        private boolean accepted;
        private boolean ignored;
        // v3.5.1: receptor já ignorou nesta sessão (diagnóstico
        // real: IGNORADA e mesmo assim retentou até o fim do
        // anúncio) — automático não tenta de novo na sessão;
        // o botão manual continua podendo tentar.
        private boolean ignoredThisSession;
        private boolean rateKnown;
        private double lastObservedRate = -1;
        private int attempts;
        private long startedAtMs = -1;
        private long lastAttemptMs = -1;
        private long deadlineMs = -1;
        private String clipKey = "";

        public boolean active() { return active; }
        public boolean manual() { return manual; }
        public boolean accepted() { return accepted; }
        public boolean ignored() { return ignored; }
        public boolean ignoredThisSession() {
            return ignoredThisSession;
        }
        public boolean rateKnown() { return rateKnown; }
        /** Última velocidade anunciada; -1 = não informada. */
        public double lastObservedRate() { return lastObservedRate; }
        public int attempts() { return attempts; }

        private void begin(long nowMs, boolean isManual, String clip) {
            active = true;
            manual = isManual;
            accepted = false;
            ignored = false;
            rateKnown = false;
            lastObservedRate = -1;
            attempts = 0;
            startedAtMs = nowMs;
            lastAttemptMs = -1;
            deadlineMs = isManual ? nowMs + MANUAL_WINDOW_MS : -1;
            clipKey = clip == null ? "" : clip;
        }
        private void clear() {
            active = false; manual = false; attempts = 0;
            startedAtMs = -1; lastAttemptMs = -1; deadlineMs = -1;
            clipKey = "";
        }
        /** Botão/voz: tenta 10x agora (janela manual de 60s). */
        public Decision startManual(long nowMs) {
            begin(nowMs, true, "");
            attempts = 1; lastAttemptMs = nowMs;
            return Decision.SEND_FAST;
        }
        /** Voltar ao normal (botão de novo/voz/sair do app). */
        public Decision stop() {
            if (!active) return Decision.NONE;
            clear();
            return Decision.SEND_NORMAL;
        }
        /**
         * Um tique. observedRate &lt; 0 = receptor não informou
         * playbackRate. playerState pode ser null.
         */
        public Decision tick(long nowMs, boolean autoEnabled,
                boolean adPlaying, String clipId,
                String playerState, boolean hasSession,
                double observedRate) {
            String clip = clipId == null ? "" : clipId;
            if (!hasSession || "IDLE".equals(playerState)) {
                // Sessão nova pode responder diferente.
                ignoredThisSession = false;
            }
            if (!active) {
                if (autoEnabled && adPlaying && hasSession
                        && !ignoredThisSession
                        && !"PAUSED".equals(playerState)
                        && !"IDLE".equals(playerState)) {
                    begin(nowMs, false, clip);
                    attempts = 1; lastAttemptMs = nowMs;
                    return Decision.SEND_FAST;
                }
                return Decision.NONE;
            }
            if (observedRate >= 0) {
                rateKnown = true;
                lastObservedRate = observedRate;
                // Aceitou (mesmo capado pelo receptor, ex. 2x
                // quando pedimos 10x): status mostra o real.
                if (observedRate > 1.1) {
                    accepted = true; ignored = false;
                    ignoredThisSession = false;
                } else if (attempts >= 2
                        && nowMs - startedAtMs >= 4000
                        && observedRate <= 1.1) {
                    ignored = true;
                    ignoredThisSession = true;
                }
            }
            // Restaurações têm prioridade sobre tentar de novo.
            if (!hasSession || "IDLE".equals(playerState)) {
                clear(); // sessão acabou: nada p/ restaurar
                return Decision.NONE;
            }
            if ("PAUSED".equals(playerState)) return stop();
            if (manual && deadlineMs >= 0 && nowMs >= deadlineMs) {
                return stop();
            }
            if (!manual && !autoEnabled) return stop();
            if (!manual && !adPlaying) return stop();
            // v3.5.1: veredito IGNORADA encerra as tentativas
            // (restaurações acima continuam valendo).
            if (ignored) return Decision.NONE;
            if (!manual && adPlaying && !clip.isEmpty()
                    && !clipKey.isEmpty() && !clip.equals(clipKey)) {
                // Anúncio novo: rearma tentativas, segue acelerado.
                clipKey = clip; attempts = 0; lastAttemptMs = -1;
                accepted = false; ignored = false;
                startedAtMs = nowMs;
            }
            if (attempts >= MAX_ATTEMPTS) return Decision.NONE;
            if (accepted) return Decision.NONE;
            if (lastAttemptMs >= 0
                    && nowMs - lastAttemptMs < RETRY_MS) {
                return Decision.NONE;
            }
            attempts++; lastAttemptMs = nowMs;
            return Decision.SEND_FAST;
        }
        private static String fmtRate(double rate) {
            if (rate < 0) return "?";
            return rate == Math.round(rate)
                    ? String.valueOf(Math.round(rate))
                    : String.format(java.util.Locale.US, "%.2f", rate)
                            .replaceAll("0+$", "")
                            .replaceAll("\\.$", "");
        }
        /** Texto de estado p/ o cartão (pt-BR). */
        public String statusText() {
            if (!active) return "";
            if (accepted) return "⏩ Propaganda acelerada "
                    + fmtRate(lastObservedRate) + "x ✓ (pedido "
                    + "10x; volto ao normal sozinho)";
            if (ignored) return "⏩ Tentei acelerar, mas o "
                    + "YouTube ignorou (velocidade continua 1x).";
            if (!rateKnown && attempts >= 3) {
                return "⏩ Tentando acelerar… o receptor não "
                        + "informou a velocidade (tentativa "
                        + attempts + ").";
            }
            return "⏩ Tentando acelerar a propaganda… "
                    + "(tentativa " + Math.max(1, attempts) + ")";
        }
    }

    /**
     * Vigia de propaganda (v2.6, pedido do Bruno: "um script
     * dentro do programa para que ele fique tentando pular a
     * propaganda no YouTube quando aparecer").
     *
     * O vigia fica de olho no estado do Chromecast (~1x/s) e,
     * no instante em que o receptor anuncia que a propaganda
     * virou pulável, manda o comando OFICIAL de pular
     * (SKIP_AD). Se o receptor ignorar, tenta de novo com
     * limite (1x/s, teto por anúncio) até a propaganda acabar.
     * Anúncio não-pulável ele NÃO força: sem seek por cima, sem
     * recarregar o vídeo, sem mexer no stream. QUEUE_NEXT não é
     * usado: ele pula para o próximo item da fila (outro vídeo),
     * não é comando de pular propaganda.
     */
    public static final class Watcher {
        public static final long ATTEMPT_INTERVAL_MS = 1000;
        public static final int MAX_ATTEMPTS_PER_CLIP = 30;

        private String clipKey = "";
        private int attempts;
        private long lastAttemptMs = -1;
        private boolean trying;
        private boolean skippedLastAd;
        private boolean adWasPlaying;

        public int attempts() { return attempts; }
        public boolean trying() { return trying; }
        public boolean skippedLastAd() { return skippedLastAd; }

        /**
         * Um tique do vigia. Devolve true quando deve mandar o
         * SKIP_AD oficial agora. enabled=false ou sessão sem
         * propaganda param o vigia (e marcam sucesso se a
         * propaganda acabou depois de tentarmos pular).
         */
        public boolean tick(long nowMs, boolean enabled,
                boolean adPlaying, boolean canSkipNow,
                String clipId) {
            if (!enabled) {
                trying = false;
                return false;
            }
            String clip = clipId == null || clipId.isEmpty()
                    ? "\0sem-id" : clipId;
            if (adPlaying && !clip.equals(clipKey)) {
                clipKey = clip;
                attempts = 0;
                lastAttemptMs = -1;
                skippedLastAd = false;
            }
            if (!adPlaying) {
                if (adWasPlaying && attempts > 0) {
                    skippedLastAd = true;
                }
                adWasPlaying = false;
                trying = false;
                clipKey = "";
                attempts = 0;
                lastAttemptMs = -1;
                return false;
            }
            adWasPlaying = true;
            if (!canSkipNow) {
                // Ainda não liberou (ou não é pulável): só vigia.
                trying = false;
                return false;
            }
            trying = true;
            if (attempts >= MAX_ATTEMPTS_PER_CLIP) return false;
            if (lastAttemptMs >= 0
                    && nowMs - lastAttemptMs < ATTEMPT_INTERVAL_MS) {
                return false;
            }
            attempts++;
            lastAttemptMs = nowMs;
            return true;
        }

        /** Sessão acabou/app saiu: para sem marcar sucesso. */
        public void stop() {
            trying = false;
            adWasPlaying = false;
            clipKey = "";
            attempts = 0;
            lastAttemptMs = -1;
        }
    }

    /**
     * Detector heurístico de propaganda pela duração curta
     * (v3.5.0). Assinatura observada no aparelho do Bruno:
     * vídeo principal longo (12:38, seek sim) -> segmento de
     * 0:06 sem seek e posição zerada, mesmo título, sem
     * breakStatus -> volta ao principal (9:46/12:38, seek sim).
     *
     * Regras anti-falso-positivo:
     * - só YouTube, com vídeo principal conhecido >= 120s nesta
     *   sessão (vídeo curto escolhido pelo Bruno, sem principal
     *   anterior, NUNCA dispara; Shorts/live idem);
     * - segmento <= 60s (6/15/30s típicos), ou <= 90s com
     *   evidência forte (sem seek, posição no começo e
     *   principal já avançado);
     * - seek explicitamente NÃO suportado (supportedMediaCommands
     *   sem o bit SEEK) — vídeo normal curto costuma ter seek;
     * - posição perto do começo/resetada e duração colapsada
     *   (<= metade do principal);
     * - 2 confirmações em estados DISTINTOS (o ticker repete o
     *   mesmo MEDIA_STATUS; receivedAtMs igual não conta) —
     *   buffering com duração desconhecida não confirma nem
     *   cancela a candidatura;
     * - botão "Não é propaganda" suprime aquele segmento.
     *
     * Fim: duração longa volta, duração > 90s, ou posição pula
     * para além do segmento (principal retomando). Lógica pura;
     * quem silencia/pula/acelera é a tela, pelos mesmos
     * caminhos oficiais do anúncio anunciado.
     */
    public static final class HeuristicDetector {
        public enum Event { NONE, STARTED, ENDED }

        public static final double MAIN_MIN_SECONDS = 120;
        public static final double AD_MAX_SECONDS = 60;
        public static final double AD_STRONG_MAX_SECONDS = 90;
        public static final int CONFIRMATIONS = 2;

        private double mainDuration = -1;
        private double lastMainPosition = -1;
        private String mainTitle;
        private String mainVideoId;
        private boolean heuristicAd;
        private double adDuration = -1;
        private String segmentKey = "";
        private String candidateKey = "";
        private int candidateCount;
        private String suppressedKey = "";
        private long lastStatusAtMs = -1;
        private long adStartedAtMs = -1;
        private String evidence = "";
        private double lastAdElapsedSeconds = -1;

        public boolean heuristicAd() { return heuristicAd; }
        public double adDuration() { return adDuration; }
        public String segmentKey() { return segmentKey; }
        public String evidence() { return evidence; }
        public double mainDuration() { return mainDuration; }
        public int candidateCount() { return candidateCount; }
        /** Duração do último anúncio heurístico (s); -1 = nenhum. */
        public double lastAdElapsedSeconds() {
            return lastAdElapsedSeconds;
        }

        /** Segundos restantes do segmento; -1 = desconhecido. */
        public double remainingSeconds(double position) {
            if (!heuristicAd || adDuration <= 0 || position < 0) {
                return -1;
            }
            return Math.max(0, adDuration - position);
        }

        private static String keyOf(double duration, String title,
                                    String videoId) {
            return Math.round(duration) + "|"
                    + (videoId == null ? "" : videoId) + "|"
                    + (title == null ? "" : title);
        }

        private Event endAd(long nowMs) {
            if (!heuristicAd) return Event.NONE;
            heuristicAd = false;
            if (adStartedAtMs >= 0 && nowMs >= adStartedAtMs) {
                lastAdElapsedSeconds =
                        (nowMs - adStartedAtMs) / 1000.0;
            }
            adStartedAtMs = -1;
            adDuration = -1;
            segmentKey = "";
            candidateKey = "";
            candidateCount = 0;
            return Event.ENDED;
        }

        /** Sessão acabou/app saiu: esquece principal e segmento. */
        public Event reset(long nowMs) {
            Event e = endAd(nowMs);
            mainDuration = -1;
            lastMainPosition = -1;
            mainTitle = null;
            mainVideoId = null;
            candidateKey = "";
            candidateCount = 0;
            suppressedKey = "";
            lastStatusAtMs = -1;
            evidence = "";
            return e;
        }

        /**
         * "Não é propaganda": para neste segmento e não
         * redetecta o mesmo (mesma duração/título/vídeo).
         * Devolve ENDED se estava detectado (restaurar som).
         */
        public Event suppressCurrent(long nowMs) {
            if (heuristicAd) {
                suppressedKey = segmentKey;
                return endAd(nowMs);
            }
            if (!candidateKey.isEmpty()) {
                suppressedKey = candidateKey;
                candidateKey = "";
                candidateCount = 0;
            }
            return Event.NONE;
        }

        /**
         * Um MEDIA_STATUS novo. statusAtMs = receivedAtMs do
         * estado (repetição do mesmo estado não confirma de
         * novo). seekUnsupported: true só quando o receptor
         * disse explicitamente que NÃO tem seek.
         */
        public Event tick(long nowMs, long statusAtMs,
                boolean enabled, boolean isYouTube,
                boolean hasSession, String playerState,
                double duration, double position,
                boolean seekUnsupported, boolean live,
                String title, String videoId) {
            if (!enabled) {
                candidateKey = "";
                candidateCount = 0;
                return endAd(nowMs);
            }
            if (!isYouTube || !hasSession || live
                    || "IDLE".equals(playerState)
                    || playerState == null) {
                return reset(nowMs);
            }
            if (statusAtMs > 0 && statusAtMs == lastStatusAtMs) {
                return Event.NONE; // mesmo estado repetido
            }
            if (statusAtMs > 0) lastStatusAtMs = statusAtMs;

            boolean playing = "PLAYING".equals(playerState)
                    || "BUFFERING".equals(playerState);
            boolean longDuration = duration >= MAIN_MIN_SECONDS;

            if (heuristicAd) {
                // Fim: principal voltou (duração longa), outro
                // conteúdo > 90s, ou posição além do segmento
                // (transição 9:46/0:06 do diagnóstico real).
                if (longDuration || duration > AD_STRONG_MAX_SECONDS
                        || (adDuration > 0 && position
                                > adDuration + 5)) {
                    Event e = endAd(nowMs);
                    if (longDuration) {
                        rememberMain(duration, position, title,
                                videoId);
                    }
                    return e;
                }
                if (duration > 0 && duration <= AD_STRONG_MAX_SECONDS
                        && playing) {
                    String key = keyOf(duration, title, videoId);
                    if (!key.equals(segmentKey)
                            && Math.abs(duration - adDuration) > 1) {
                        // Outro anúncio em seguida (ex.: 6s -> 15s):
                        // segmento novo, rearma pular/acelerar.
                        segmentKey = key;
                        adDuration = duration;
                        adStartedAtMs = nowMs;
                        evidence = evidenceText(duration, position,
                                title, videoId, CONFIRMATIONS);
                        return Event.STARTED;
                    }
                    adDuration = duration;
                }
                // Duração desconhecida (buffering): mantém.
                return Event.NONE;
            }

            if (longDuration) {
                rememberMain(duration, position, title, videoId);
                candidateKey = "";
                candidateCount = 0;
                return Event.NONE;
            }
            if (!playing || mainDuration < MAIN_MIN_SECONDS) {
                // Sem principal conhecido: vídeo curto escolhido
                // pelo Bruno / Shorts — nunca dispara.
                candidateKey = "";
                candidateCount = 0;
                return Event.NONE;
            }
            if (duration <= 0) {
                // Buffering sem duração: nem confirma nem cancela.
                return Event.NONE;
            }
            boolean strong = duration <= AD_STRONG_MAX_SECONDS
                    && seekUnsupported
                    && position >= 0 && position <= 5
                    && lastMainPosition >= 30;
            boolean shortSegment = duration <= AD_MAX_SECONDS
                    || strong;
            boolean nearStart = position >= 0
                    && position <= Math.max(10,
                            Math.min(20, duration * 0.6));
            boolean collapsed = duration <= mainDuration * 0.5;
            boolean resetPosition = lastMainPosition < 0
                    || position < lastMainPosition - 10
                    || position <= 5;
            String key = keyOf(duration, title, videoId);
            if (!shortSegment || !seekUnsupported || !nearStart
                    || !collapsed || !resetPosition
                    || key.equals(suppressedKey)) {
                candidateKey = "";
                candidateCount = 0;
                return Event.NONE;
            }
            if (key.equals(candidateKey)) {
                candidateCount++;
            } else {
                candidateKey = key;
                candidateCount = 1;
            }
            evidence = evidenceText(duration, position, title,
                    videoId, candidateCount);
            if (candidateCount < CONFIRMATIONS) return Event.NONE;
            heuristicAd = true;
            adDuration = duration;
            segmentKey = key;
            adStartedAtMs = nowMs;
            candidateKey = "";
            candidateCount = 0;
            return Event.STARTED;
        }

        private void rememberMain(double duration, double position,
                                  String title, String videoId) {
            mainDuration = duration;
            if (position >= 0) lastMainPosition = position;
            if (title != null && !title.isEmpty()) {
                mainTitle = title;
            }
            if (videoId != null && !videoId.isEmpty()) {
                mainVideoId = videoId;
            }
            // Principal tocando de novo: supressão antiga expira.
            suppressedKey = "";
        }

        private String evidenceText(double duration, double position,
                                    String title, String videoId,
                                    int confirmations) {
            String identity;
            if (videoId != null && mainVideoId != null) {
                identity = videoId.equals(mainVideoId)
                        ? "mesmo-video" : "video-diferente";
            } else if (title != null && mainTitle != null) {
                identity = title.equals(mainTitle)
                        ? "mesmo-titulo" : "titulo-diferente";
            } else {
                identity = "identidade-desconhecida";
            }
            return "principal=" + fmt(mainDuration)
                    + " segmento=" + fmt(duration)
                    + " seek=nao posicao=" + fmt(position)
                    + " posicaoPrincipal=" + fmt(lastMainPosition)
                    + " " + identity
                    + " confirmacoes=" + confirmations;
        }

        private static String fmt(double seconds) {
            if (seconds < 0) return "--:--";
            long s = Math.round(seconds);
            return (s / 60) + ":" + (s % 60 < 10 ? "0" : "")
                    + (s % 60);
        }
    }
}
