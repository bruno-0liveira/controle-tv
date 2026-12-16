package com.bruno.controletv.catalog;

import java.util.ArrayList;
import java.util.List;

/**
 * Fila de reprodução do YouTube (v3.1, Assistir = listas do
 * que foi buscado ou está aguardando seguir a fila). Lógica
 * pura: adicionar (sem duplicar o mesmo vídeo), remover,
 * reordenar, limpar e avançar para o próximo quando o atual
 * termina (detecção do fim fica na tela, via Chromecast).
 * Guardada no celular (encode/decode p/ SharedPreferences).
 */
public final class PlaybackQueue {
    private PlaybackQueue() {}

    public static final int MAX_ITEMS = 50;
    public static final String KEY = "yt_queue";

    /** Adiciona no fim; mesmo vídeo já na fila não duplica. */
    public static List<YouTubePlay.VideoResult> add(
            List<YouTubePlay.VideoResult> queue,
            YouTubePlay.VideoResult video) {
        List<YouTubePlay.VideoResult> out = copy(queue);
        if (video == null || video.videoId == null
                || video.videoId.isEmpty()) {
            return out;
        }
        for (YouTubePlay.VideoResult v : out) {
            if (video.videoId.equals(v.videoId)) return out;
        }
        if (out.size() >= MAX_ITEMS) out.remove(0);
        out.add(video);
        return out;
    }

    public static List<YouTubePlay.VideoResult> remove(
            List<YouTubePlay.VideoResult> queue, int index) {
        List<YouTubePlay.VideoResult> out = copy(queue);
        if (index >= 0 && index < out.size()) out.remove(index);
        return out;
    }

    /** Move um item (delta -1 sobe, +1 desce), com limites. */
    public static List<YouTubePlay.VideoResult> move(
            List<YouTubePlay.VideoResult> queue,
            int index, int delta) {
        List<YouTubePlay.VideoResult> out = copy(queue);
        int target = index + delta;
        if (index < 0 || index >= out.size()
                || target < 0 || target >= out.size()) {
            return out;
        }
        YouTubePlay.VideoResult item = out.remove(index);
        out.add(target, item);
        return out;
    }

    /** Próximo da fila (sem remover), ou null se vazia. */
    public static YouTubePlay.VideoResult peek(
            List<YouTubePlay.VideoResult> queue) {
        return queue == null || queue.isEmpty()
                ? null : queue.get(0);
    }

    /** Tira e devolve o próximo (avanço automático). */
    public static YouTubePlay.VideoResult poll(
            List<YouTubePlay.VideoResult> queue) {
        if (queue == null || queue.isEmpty()) return null;
        return queue.remove(0);
    }

    /**
     * O vídeo atual terminou? Só com sinal explícito do
     * receptor: idleReason FINISHED, ou sessão sumiu depois de
     * tocar até perto do fim (&gt;=95%). Pausa/manual não avança.
     */
    public static boolean currentFinished(String playerState,
                                          String idleReason,
                                          boolean hasSession,
                                          double positionSec,
                                          double durationSec,
                                          boolean wasPlaying) {
        if ("FINISHED".equalsIgnoreCase(
                idleReason == null ? "" : idleReason)) {
            return wasPlaying;
        }
        if (!hasSession && wasPlaying && durationSec > 0
                && positionSec / durationSec >= 0.95) {
            return true;
        }
        return "IDLE".equalsIgnoreCase(
                playerState == null ? "" : playerState)
                && wasPlaying && durationSec > 0
                && positionSec / durationSec >= 0.98;
    }

    // --- persistência simples (tab-separado, escapado) ---

    public static String encode(
            List<YouTubePlay.VideoResult> queue) {
        StringBuilder sb = new StringBuilder();
        if (queue != null) {
            for (YouTubePlay.VideoResult v : queue) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(esc(v.videoId)).append('\t')
                        .append(esc(v.title)).append('\t')
                        .append(esc(v.channel)).append('\t')
                        .append(esc(v.duration)).append('\t')
                        .append(esc(v.thumbnailUrl));
            }
        }
        return sb.toString();
    }

    public static List<YouTubePlay.VideoResult> decode(
            String stored) {
        List<YouTubePlay.VideoResult> out = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return out;
        for (String line : stored.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 2 || unesc(f[0]).isEmpty()) continue;
            out.add(new YouTubePlay.VideoResult(
                    unesc(f[0]), unesc(f[1]),
                    f.length > 2 ? unesc(f[2]) : "",
                    f.length > 3 ? unesc(f[3]) : "",
                    f.length > 4 ? unesc(f[4]) : ""));
            if (out.size() >= MAX_ITEMS) break;
        }
        return out;
    }

    private static List<YouTubePlay.VideoResult> copy(
            List<YouTubePlay.VideoResult> queue) {
        return queue == null ? new ArrayList<>()
                : new ArrayList<>(queue);
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\")
                .replace("\t", " ").replace("\n", " ");
    }

    private static String unesc(String s) {
        return s == null ? "" : s.replace("\\\\", "\\");
    }
}
