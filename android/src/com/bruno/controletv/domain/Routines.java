package com.bruno.controletv.domain;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Rotinas nomeadas do usuário (v3.12.0 Automação): sequência
 * de ações executada por toque, voz (nome da rotina),
 * horário/dia agendado ou ao abrir o app. Lógica pura,
 * testável na JVM: modelo, validação, ordem, persistência
 * em texto e próximo disparo do agendamento.
 *
 * Contexto respeitado: rotina de TV não aparece/executa no
 * contexto Chromecast e vice-versa — trocar de aparelho é
 * uma ação explícita da própria rotina (SELECT_TV/CAST).
 */
public final class Routines {
    private Routines() {}

    public static final String KEY_ROUTINES = "routines_v1";
    public static final int MAX_ROUTINES = 20;
    public static final int MAX_STEPS = 12;

    public enum Context { SAMSUNG, CHROMECAST, ANY }

    public enum StepType {
        WAKE_TV, SELECT_TV, SELECT_CAST, OPEN_APP,
        TVPLUS_CHANNEL, HDMI, VOLUME_UP, VOLUME_DOWN,
        CINEMA, SLEEP, CLOSE_OTHERS, PLAY, PAUSE
    }

    public static final class Step {
        public final StepType type;
        /** App (OPEN_APP) ou número (canal/HDMI/passos/min). */
        public final String param;

        public Step(StepType type, String param) {
            this.type = type;
            this.param = param == null ? "" : param.trim();
        }

        public int number(int fallback) {
            try {
                return Integer.parseInt(param);
            } catch (Throwable e) {
                return fallback;
            }
        }

        public String label() {
            switch (type) {
                case WAKE_TV: return "Ligar TV (Wake-on-LAN)";
                case SELECT_TV: return "Selecionar TV Samsung";
                case SELECT_CAST: return "Selecionar Chromecast";
                case OPEN_APP: return "Abrir " + param;
                case TVPLUS_CHANNEL:
                    return "TV Plus canal " + param;
                case HDMI: return "Fonte HDMI " + param;
                case VOLUME_UP:
                    return "Volume +" + number(1);
                case VOLUME_DOWN:
                    return "Volume −" + number(1);
                case CINEMA: return "Modo cinema";
                case SLEEP:
                    return "Sleep timer " + number(30) + " min";
                case CLOSE_OTHERS: return "Fechar outros apps";
                case PLAY: return "Continuar (play)";
                case PAUSE: return "Pausar";
                default: return type.name();
            }
        }

        /** Passo válido? (parâmetro presente quando exige) */
        public boolean valid() {
            switch (type) {
                case OPEN_APP:
                    return !param.isEmpty();
                case TVPLUS_CHANNEL:
                    return number(0) > 0;
                case HDMI:
                    int hdmi = number(0);
                    return hdmi >= 1 && hdmi <= 4;
                case VOLUME_UP:
                case VOLUME_DOWN:
                    int steps = number(0);
                    return steps >= 1 && steps <= 20;
                case SLEEP:
                    int min = number(0);
                    return min >= 1 && min <= 480;
                default:
                    return true;
            }
        }

        /** Passo só faz sentido na TV Samsung? */
        public boolean samsungOnly() {
            switch (type) {
                case WAKE_TV:
                case TVPLUS_CHANNEL:
                case HDMI:
                case CLOSE_OTHERS:
                    return true;
                default:
                    return false;
            }
        }
    }

    public static final class Routine {
        public long id;
        public String name;
        public Context context = Context.ANY;
        public final List<Step> steps = new ArrayList<>();
        /** Minutos do dia (0-1439) ou -1 sem agendamento. */
        public int scheduleMinutes = -1;
        /** Bits seg=1..dom=64; 0 = todo dia. */
        public int daysMask;
        public boolean onOpen;
        public boolean enabled = true;

        public Routine(long id, String name) {
            this.id = id;
            this.name = name == null ? "" : name.trim();
        }

        public boolean valid() {
            if (name.isEmpty() || steps.isEmpty()
                    || steps.size() > MAX_STEPS) {
                return false;
            }
            for (Step step : steps) {
                if (!step.valid()) return false;
                if (context == Context.CHROMECAST
                        && step.samsungOnly()) {
                    return false;
                }
            }
            return scheduleMinutes == -1
                    || (scheduleMinutes >= 0
                            && scheduleMinutes < 1440);
        }

        /** Aparece/executa neste contexto? */
        public boolean visibleIn(Context current) {
            return context == Context.ANY
                    || context == current
                    || current == Context.ANY;
        }

        public String describe() {
            StringBuilder sb = new StringBuilder(name);
            sb.append(" (").append(steps.size())
                    .append(" passo(s)");
            if (scheduleMinutes >= 0) {
                sb.append(", ")
                        .append(String.format("%02d:%02d",
                                scheduleMinutes / 60,
                                scheduleMinutes % 60))
                        .append(" ")
                        .append(daysLabel(daysMask));
            }
            if (onOpen) sb.append(", ao abrir o app");
            sb.append(")");
            return sb.toString();
        }
    }

    public static String daysLabel(int mask) {
        if (mask == 0 || mask == 127) return "todo dia";
        if (mask == 31) return "seg–sex";
        if (mask == 96) return "sáb–dom";
        String[] names = {"seg", "ter", "qua", "qui", "sex",
                "sáb", "dom"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(names[i]);
            }
        }
        return sb.toString();
    }

    /**
     * Próximo disparo (ms) de um agendamento diário/semanal
     * depois de {@code nowMs}, ou -1 sem agendamento.
     */
    public static long nextTriggerMs(long nowMs, int minutes,
                                     int daysMask) {
        if (minutes < 0 || minutes >= 1440) return -1L;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        for (int add = 0; add < 8; add++) {
            Calendar candidate = (Calendar) cal.clone();
            candidate.add(Calendar.DAY_OF_YEAR, add);
            candidate.set(Calendar.HOUR_OF_DAY, minutes / 60);
            candidate.set(Calendar.MINUTE, minutes % 60);
            candidate.set(Calendar.SECOND, 0);
            candidate.set(Calendar.MILLISECOND, 0);
            if (candidate.getTimeInMillis() <= nowMs) continue;
            if (daysMask == 0) {
                return candidate.getTimeInMillis();
            }
            int dow = candidate.get(Calendar.DAY_OF_WEEK);
            int bit = dow == Calendar.SUNDAY ? 64
                    : 1 << (dow - Calendar.MONDAY);
            if ((daysMask & bit) != 0) {
                return candidate.getTimeInMillis();
            }
        }
        return -1L;
    }

    /** Rotina pelo nome falado (sem acento/caixa), ou null. */
    public static Routine bySpokenName(List<Routine> routines,
                                       String spoken) {
        if (routines == null || spoken == null) return null;
        String heard = normalize(spoken);
        for (Routine routine : routines) {
            if (routine.enabled
                    && normalize(routine.name).equals(heard)) {
                return routine;
            }
        }
        return null;
    }

    static String normalize(String s) {
        if (s == null) return "";
        return java.text.Normalizer.normalize(s,
                        java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(java.util.Locale.ROOT).trim()
                .replaceAll(" +", " ");
    }

    // ---- persistência em texto (uma rotina por linha) ----
    // id|nome|contexto|agendamento|dias|aoAbrir|ligada|passos
    // passos: TIPO:param separados por ';' (param sem |;)

    private static String clean(String s) {
        return s == null ? "" : s.replace("|", " ")
                .replace(";", " ").replace("\n", " ").trim();
    }

    public static String encode(List<Routine> routines) {
        StringBuilder sb = new StringBuilder();
        if (routines == null) return "";
        for (Routine r : routines) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(r.id).append("|").append(clean(r.name))
                    .append("|").append(r.context.name())
                    .append("|").append(r.scheduleMinutes)
                    .append("|").append(r.daysMask)
                    .append("|").append(r.onOpen ? 1 : 0)
                    .append("|").append(r.enabled ? 1 : 0)
                    .append("|");
            for (int i = 0; i < r.steps.size(); i++) {
                if (i > 0) sb.append(";");
                Step step = r.steps.get(i);
                sb.append(step.type.name()).append(":")
                        .append(clean(step.param));
            }
        }
        return sb.toString();
    }

    public static List<Routine> decode(String stored) {
        List<Routine> out = new ArrayList<>();
        if (stored == null || stored.trim().isEmpty()) {
            return out;
        }
        for (String line : stored.split("\n")) {
            try {
                String[] parts = line.split("\\|", -1);
                if (parts.length < 8) continue;
                Routine r = new Routine(
                        Long.parseLong(parts[0]), parts[1]);
                r.context = Context.valueOf(parts[2]);
                r.scheduleMinutes = Integer.parseInt(parts[3]);
                r.daysMask = Integer.parseInt(parts[4]);
                r.onOpen = "1".equals(parts[5]);
                r.enabled = !"0".equals(parts[6]);
                if (!parts[7].isEmpty()) {
                    for (String raw : parts[7].split(";")) {
                        int colon = raw.indexOf(':');
                        String type = colon < 0 ? raw
                                : raw.substring(0, colon);
                        String param = colon < 0 ? ""
                                : raw.substring(colon + 1);
                        r.steps.add(new Step(
                                StepType.valueOf(type), param));
                    }
                }
                if (r.valid() && out.size() < MAX_ROUTINES) {
                    out.add(r);
                }
            } catch (Throwable ignored) {
                // linha quebrada não derruba as outras
            }
        }
        return out;
    }
}
