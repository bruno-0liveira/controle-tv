package com.bruno.controletv.data;

import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.voice.VoiceCommands;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Lembretes (v1.5): "me lembra do jogo amanhã às 21h no Prime Video"
 * vira notificação no celular na hora certa, com botão "▶ Abrir na
 * TV" que abre o app/canal/vídeo. O app do celular NÃO manda
 * mensagem de WhatsApp sozinho — quem avisa é a notificação do
 * Android (o Muse no WhatsApp também pode lembrar, se pedir lá).
 * Lógica pura aqui (modelo, serialização, horário do disparo e
 * leitura do pedido falado); agendamento/notificação ficam em
 * ReminderScheduler/ReminderReceiver.
 */
public final class Reminders {
    private Reminders() {}

    public enum ActionType { APP, CHANNEL, YOUTUBE }

    public static final class Reminder {
        public long id;
        public String title;
        public long whenMs;          // hora do programa
        public int advanceMin;       // avisar X min antes (0/10/30)
        public ActionType actionType;
        public String actionValue;   // appId | canal | busca YouTube
        public String actionLabel;   // "Prime Video" | "Canal 12" | busca
        public boolean done;
        // v3.3 lembrete de jogo: aparelho de destino
        // (automatico | tv | chromecast).
        public String device = "automatico";

        public Reminder(long id, String title, long whenMs, int advanceMin,
                        ActionType actionType, String actionValue,
                        String actionLabel, boolean done) {
            this.id = id;
            this.title = title;
            this.whenMs = whenMs;
            this.advanceMin = advanceMin;
            this.actionType = actionType;
            this.actionValue = actionValue;
            this.actionLabel = actionLabel;
            this.done = done;
        }

        public Reminder(long id, String title, long whenMs,
                        int advanceMin, ActionType actionType,
                        String actionValue, String actionLabel,
                        boolean done, String device) {
            this(id, title, whenMs, advanceMin, actionType,
                    actionValue, actionLabel, done);
            this.device = parseDevice(device);
        }

        public static String parseDevice(String raw) {
            return "tv".equals(raw) || "chromecast".equals(raw)
                    ? raw : "automatico";
        }

        public String deviceLabel() {
            switch (device) {
                case "tv": return "TV Samsung";
                case "chromecast": return "Chromecast";
                default: return "automático";
            }
        }

        /** Hora em que a notificação dispara. */
        public long triggerMs() {
            return whenMs - advanceMin * 60_000L;
        }

        public String describe() {
            java.text.SimpleDateFormat fmt =
                    new java.text.SimpleDateFormat("dd/MM HH:mm",
                            new java.util.Locale("pt", "BR"));
            return title + " — " + fmt.format(new java.util.Date(whenMs))
                    + (advanceMin > 0 ? " (avisar " + advanceMin
                            + " min antes)" : " (avisar na hora)")
                    + " · abrir: " + actionLabel
                    + " no " + deviceLabel()
                    + (done ? " · já avisado" : "");
        }
    }

    // ------------------------------------------------------ persistência

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\")
                .replace("\t", " ").replace("\n", " ");
    }

    public static String serialize(List<Reminder> list) {
        StringBuilder sb = new StringBuilder();
        if (list != null) {
            for (Reminder r : list) {
                if (r == null) continue;
                sb.append(r.id).append('\t')
                  .append(esc(r.title)).append('\t')
                  .append(r.whenMs).append('\t')
                  .append(r.advanceMin).append('\t')
                  .append(r.actionType.name()).append('\t')
                  .append(esc(r.actionValue)).append('\t')
                  .append(esc(r.actionLabel)).append('\t')
                  .append(r.done ? "1" : "0").append('\t')
                  .append(esc(r.device)).append('\n');
            }
        }
        return sb.toString();
    }

    public static List<Reminder> deserialize(String saved) {
        List<Reminder> out = new ArrayList<>();
        if (saved == null) return out;
        for (String line : saved.split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 8) continue;
            try {
                out.add(new Reminder(
                        Long.parseLong(p[0].trim()), p[1],
                        Long.parseLong(p[2].trim()),
                        Integer.parseInt(p[3].trim()),
                        ActionType.valueOf(p[4].trim()),
                        p[5], p[6], "1".equals(p[7].trim()),
                        p.length > 8 ? p[8].trim() : "automatico"));
            } catch (Throwable ignored) {
                // linha ruim não derruba os outros lembretes
            }
        }
        return out;
    }

    // ------------------------------------------------- pedido falado

    /** Rascunho vindo da voz; whenMs=-1 = não entendi a hora. */
    public static final class Draft {
        public String title = "Lembrete";
        public long whenMs = -1;
        public ActionType actionType = ActionType.APP;
        public String actionValue = TvApps.NETFLIX_ID;
        public String actionLabel = "Netflix";
        public int advanceMin = 10;
        public String device = "automatico";
        public boolean complete() { return whenMs > 0; }
    }

    /**
     * Subconjunto razoável de linguagem natural: hoje/amanhã, hora
     * ("21h", "21:30", "9 da noite", "meio-dia"), app citado ou
     * "canal N". Sem hora entendida, o formulário abre preenchido.
     */
    public static Draft parseVoice(String heard, long nowMs) {
        Draft d = new Draft();
        String n = VoiceCommands.norm(heard);
        if (n.isEmpty()) return d;

        // Ação: canal N ganha de app; senão app citado.
        java.util.regex.Matcher ch = java.util.regex.Pattern
                .compile("\\bcanal (\\d{1,4})\\b").matcher(n);
        if (ch.find()) {
            d.actionType = ActionType.CHANNEL;
            d.actionValue = ch.group(1);
            d.actionLabel = "Canal " + ch.group(1);
        } else {
            VoiceCommands.AppAlias app = VoiceCommands.findApp(n);
            if (app != null) {
                d.actionLabel = app.name;
                d.actionValue = app.appId;
                d.actionType = ActionType.APP;
            }
        }

        // Aparelho citado (v3.3): "no chromecast" / "na tv".
        if (n.contains("chromecast") || n.contains("chrome cast")) {
            d.device = "chromecast";
        } else if (n.contains("na tv") || n.contains("na televisao")
                || n.contains("na samsung")) {
            d.device = "tv";
        }
        // Avisar X minutos antes (v3.3): "me avisa 15 minutos
        // antes", "avisar meia hora antes".
        java.util.regex.Matcher adv = java.util.regex.Pattern
                .compile("(\\d{1,3})\\s*minutos? antes")
                .matcher(n);
        if (adv.find()) {
            d.advanceMin = Math.min(180,
                    Integer.parseInt(adv.group(1)));
        } else if (n.contains("meia hora antes")) {
            d.advanceMin = 30;
        } else if (n.contains("na hora do jogo")
                || n.contains("na hora que comecar")) {
            d.advanceMin = 0;
        }

        // Hora
        int hour = -1, minute = 0;
        java.util.regex.Matcher hm = java.util.regex.Pattern
                .compile("\\b(\\d{1,2})[:h](\\d{2})?\\b").matcher(n);
        if (n.contains("meio dia") || n.contains("meio-dia")) {
            hour = 12;
        } else if (hm.find()) {
            hour = Integer.parseInt(hm.group(1));
            if (hm.group(2) != null) minute = Integer.parseInt(hm.group(2));
            if (hour <= 12 && (n.contains("da noite") || n.contains("da tarde")
                    || n.contains("pm"))) {
                if (hour < 12) hour += 12;
            }
        }
        if (hour >= 0 && hour <= 23 && minute <= 59) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(nowMs);
            cal.set(Calendar.HOUR_OF_DAY, hour);
            cal.set(Calendar.MINUTE, minute);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (n.contains("amanha")) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
            } else if (!n.contains("hoje")
                    && cal.getTimeInMillis() <= nowMs) {
                // hora já passou hoje: assume amanhã
                cal.add(Calendar.DAY_OF_YEAR, 1);
            }
            d.whenMs = cal.getTimeInMillis();
        }

        // Título: tira o comando, o dia, a hora e o destino
        String t = " " + n + " ";
        t = t.replaceAll("\\b(me lembra|me lembre|lembra de|lembrete|"
                + "me avisa|me avise)\\b", " ");
        t = t.replaceAll("\\b(hoje|amanha)\\b", " ");
        t = t.replaceAll("\\b(as|a) \\d{1,2}[:h]\\d{0,2}\\b", " ");
        t = t.replaceAll("\\b\\d{1,2}[:h]\\d{0,2}\\b", " ");
        t = t.replaceAll("\\b(da noite|da tarde|da manha)\\b", " ");
        t = t.replaceAll("\\bcanal \\d{1,4}\\b", " ");
        t = t.replaceAll("\\b\\d{1,3} minutos? antes\\b", " ");
        t = t.replaceAll("\\b(meia hora antes|no chromecast|"
                + "na tv|na televisao|na samsung)\\b", " ");
        if (d.actionLabel != null) {
            t = t.replaceAll("\\b(no|na|pelo|pela) "
                    + java.util.regex.Pattern.quote(
                            VoiceCommands.norm(d.actionLabel)) + "\\b", " ");
        }
        t = t.replaceAll("^\\s*(do|da|de|o|a)\\s+", " ")
             .replaceAll(" +", " ").trim();
        if (!t.isEmpty()) {
            d.title = Character.toUpperCase(t.charAt(0)) + t.substring(1);
        }
        return d;
    }
}
