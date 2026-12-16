package com.bruno.controletv.data;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.List;

/**
 * Agendamento dos lembretes (v1.5) com AlarmManager. Android 13:
 * alarme exato exige permissão SCHEDULE_EXACT_ALARM concedida pelo
 * usuário; sem ela, cai para alarme inexato (pode atrasar alguns
 * minutos) e a tela explica em pt-BR. Persistência em
 * SharedPreferences ("reminders"), sobrevive a fechar o app.
 */
public final class ReminderScheduler {
    private ReminderScheduler() {}

    static final String PREFS = "controle_tv";
    static final String KEY = "reminders";
    static final String ACTION_FIRE = "com.bruno.controletv.REMINDER_FIRE";
    static final String ACTION_EXECUTE = "com.bruno.controletv.REMINDER_EXECUTE";

    public static List<Reminders.Reminder> load(Context ctx) {
        SharedPreferences prefs =
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return Reminders.deserialize(prefs.getString(KEY, ""));
    }

    public static void save(Context ctx, List<Reminders.Reminder> list) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, Reminders.serialize(list)).apply();
    }

    public static Reminders.Reminder find(Context ctx, long id) {
        for (Reminders.Reminder r : load(ctx)) {
            if (r.id == id) return r;
        }
        return null;
    }

    private static PendingIntent fireIntent(Context ctx, long id) {
        Intent intent = new Intent(ctx, ReminderReceiver.class);
        intent.setAction(ACTION_FIRE);
        intent.putExtra("reminder_id", id);
        return PendingIntent.getBroadcast(ctx, (int) (id & 0x7fffffff),
                intent, PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Agenda o disparo. Retorna true se foi alarme exato, false se
     * caiu para inexato (sem permissão de alarme exato no Android 13+).
     */
    public static boolean schedule(Context ctx, Reminders.Reminder r) {
        AlarmManager am = (AlarmManager)
                ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        long trigger = Math.max(r.triggerMs(),
                System.currentTimeMillis() + 1000);
        PendingIntent pi = fireIntent(ctx, r.id);
        boolean exact = Build.VERSION.SDK_INT < 31
                || am.canScheduleExactAlarms();
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, trigger, pi);
            } else {
                am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, trigger, pi);
            }
        } catch (Throwable e) {
            Diag.logError("lembrete", "agendar falhou", e);
            try {
                am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, trigger, pi);
            } catch (Throwable ignored) {}
            return false;
        }
        Diag.log("lembrete", "agendado: " + r.describe()
                + " (exato=" + exact + ")");
        return exact;
    }

    public static void cancel(Context ctx, long id) {
        AlarmManager am = (AlarmManager)
                ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            try { am.cancel(fireIntent(ctx, id)); }
            catch (Throwable ignored) {}
        }
    }

    /** Reagenda todos os pendentes (ex.: depois de reiniciar o celular). */
    public static void rescheduleAll(Context ctx) {
        long now = System.currentTimeMillis();
        for (Reminders.Reminder r : load(ctx)) {
            if (!r.done && r.triggerMs() > now - 60_000) schedule(ctx, r);
        }
    }
}
