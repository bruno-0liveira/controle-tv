package com.bruno.controletv.data;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import com.bruno.controletv.domain.Routines;
import com.bruno.controletv.ui.MainActivity;

import java.util.List;

/**
 * Agendamento das rotinas (v3.12.0): AlarmManager como nos
 * lembretes. No disparo, notifica com botão Executar (abre o
 * app e roda a rotina) — executar em segundo plano sem o
 * app aberto não é garantido pelo Android, então o aviso
 * honesto é o caminho; reagenda o próximo dia/semana.
 */
public final class RoutineScheduler {
    private RoutineScheduler() {}

    static final String PREFS = "controle_tv";
    static final String ACTION_FIRE =
            "com.bruno.controletv.ROUTINE_FIRE";
    public static final String EXTRA_ROUTINE_ID = "routine_id";

    public static List<Routines.Routine> load(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(
                PREFS, Context.MODE_PRIVATE);
        return Routines.decode(
                prefs.getString(Routines.KEY_ROUTINES, ""));
    }

    public static void save(Context ctx,
                            List<Routines.Routine> routines) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(Routines.KEY_ROUTINES,
                        Routines.encode(routines)).apply();
    }

    private static PendingIntent fireIntent(Context ctx,
                                            long id) {
        Intent intent = new Intent(ctx, Receiver.class);
        intent.setAction(ACTION_FIRE);
        intent.putExtra(EXTRA_ROUTINE_ID, id);
        return PendingIntent.getBroadcast(ctx,
                (int) (id & 0x7fffffff) + 7000, intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Agenda o próximo disparo; false = sem agendamento. */
    public static boolean schedule(Context ctx,
                                   Routines.Routine routine) {
        if (routine == null || !routine.enabled) return false;
        long trigger = Routines.nextTriggerMs(
                System.currentTimeMillis(),
                routine.scheduleMinutes, routine.daysMask);
        if (trigger < 0) return false;
        AlarmManager am = (AlarmManager) ctx.getSystemService(
                Context.ALARM_SERVICE);
        if (am == null) return false;
        PendingIntent pi = fireIntent(ctx, routine.id);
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
            Diag.logError("rotina", "agendar falhou", e);
            return false;
        }
        Diag.log("rotina", "agendada: " + routine.describe()
                + " próximo=" + trigger);
        return true;
    }

    public static void cancel(Context ctx, long id) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(
                Context.ALARM_SERVICE);
        if (am != null) {
            try { am.cancel(fireIntent(ctx, id)); }
            catch (Throwable ignored) {}
        }
    }

    public static void rescheduleAll(Context ctx) {
        for (Routines.Routine routine : load(ctx)) {
            schedule(ctx, routine);
        }
    }

    /** Disparo do alarme / boot: notifica e reagenda. */
    public static final class Receiver
            extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            try {
                if (Intent.ACTION_BOOT_COMPLETED.equals(
                        intent.getAction())) {
                    rescheduleAll(ctx);
                    return;
                }
                long id = intent.getLongExtra(
                        EXTRA_ROUTINE_ID, -1);
                Routines.Routine found = null;
                for (Routines.Routine routine : load(ctx)) {
                    if (routine.id == id) found = routine;
                }
                if (found == null) return;
                schedule(ctx, found); // próximo dia/semana
                notifyRoutine(ctx, found);
            } catch (Throwable e) {
                Diag.logError("rotina", "disparo falhou", e);
            }
        }

        private void notifyRoutine(Context ctx,
                                   Routines.Routine routine) {
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(
                            Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            String channelId = "rotinas";
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                        new NotificationChannel(channelId,
                                "Rotinas",
                                NotificationManager
                                        .IMPORTANCE_DEFAULT));
            }
            Intent open = new Intent(ctx, MainActivity.class);
            open.putExtra(EXTRA_ROUTINE_ID, routine.id);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx,
                    (int) (routine.id & 0x7fffffff) + 7000, open,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder =
                    Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(ctx,
                                    channelId)
                            : new Notification.Builder(ctx);
            Notification notification = builder
                    .setSmallIcon(android.R.drawable
                            .ic_lock_idle_alarm)
                    .setContentTitle("Rotina: " + routine.name)
                    .setContentText("Toque em Executar para "
                            + "rodar agora.")
                    .setContentIntent(pi)
                    .addAction(new Notification.Action.Builder(
                            null, "Executar", pi).build())
                    .setAutoCancel(true)
                    .build();
            nm.notify((int) (routine.id & 0x7fffffff) + 7000,
                    notification);
            Diag.log("rotina", "hora da rotina "
                    + routine.name + " (notificado)");
        }
    }
}
