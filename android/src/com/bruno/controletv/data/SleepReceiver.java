package com.bruno.controletv.data;

import com.bruno.controletv.devices.cast.ChromecastClient;
import com.bruno.controletv.devices.samsung.SamsungProtocol;
import com.bruno.controletv.devices.samsung.WsClient;
import com.bruno.controletv.domain.Cinema;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Sleep timer (v3.3): AlarmManager dispara mesmo com o app
 * fechado e executa pausar/parar no Chromecast ou
 * pausar/parar/desligar na Samsung (token salvo). Estado em
 * prefs (sleep_until/sleep_action/sleep_device) p/ a tela
 * mostrar a contagem e permitir cancelar.
 */
public class SleepReceiver extends BroadcastReceiver {
    public static final String ACTION_FIRE =
            "com.bruno.controletv.SLEEP_FIRE";
    public static final String KEY_UNTIL = "sleep_until";
    public static final String KEY_DEVICE = "sleep_device";
    private static final String PREFS = "controle_tv";

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context ctx = context.getApplicationContext();
        if (Intent.ACTION_BOOT_COMPLETED.equals(
                intent == null ? null : intent.getAction())) {
            reschedule(ctx);
            return;
        }
        SharedPreferences prefs = ctx.getSharedPreferences(
                PREFS, Context.MODE_PRIVATE);
        String action = Cinema.parseSleepAction(
                prefs.getString(Cinema.KEY_SLEEP_ACTION, "pausar"));
        String device = prefs.getString(KEY_DEVICE, "automatico");
        prefs.edit().remove(KEY_UNTIL).apply();
        Diag.log("sleep", "timer disparou: " + action + " em "
                + device);
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                execute(ctx, prefs, action, device);
            } catch (Throwable e) {
                Diag.logError("sleep", "executar falhou", e);
            } finally {
                pending.finish();
            }
        }, "sleep-execute").start();
    }

    /** Agenda (exato se permitido) e guarda o estado. */
    public static boolean schedule(Context ctx, long untilMs,
                                   String action, String device) {
        SharedPreferences prefs = ctx.getSharedPreferences(
                PREFS, Context.MODE_PRIVATE);
        prefs.edit().putLong(KEY_UNTIL, untilMs)
                .putString(Cinema.KEY_SLEEP_ACTION,
                        Cinema.parseSleepAction(action))
                .putString(KEY_DEVICE,
                        device == null ? "automatico" : device)
                .apply();
        AlarmManager am = (AlarmManager)
                ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        boolean exact = Build.VERSION.SDK_INT < 31
                || am.canScheduleExactAlarms();
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP, untilMs,
                        pendingIntent(ctx));
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                        untilMs, pendingIntent(ctx));
            }
        } catch (Throwable e) {
            Diag.logError("sleep", "agendar falhou", e);
            return false;
        }
        Diag.log("sleep", "agendado p/ daqui a "
                + Math.max(0, (untilMs
                        - System.currentTimeMillis()) / 60000)
                + " min (" + action + ", exato=" + exact + ")");
        return exact;
    }

    public static void cancel(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pendingIntent(ctx));
        } catch (Throwable ignored) {}
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(KEY_UNTIL).apply();
        Diag.log("sleep", "timer cancelado");
    }

    public static long untilMs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE).getLong(KEY_UNTIL, 0);
    }

    private static void reschedule(Context ctx) {
        long until = untilMs(ctx);
        if (until > System.currentTimeMillis()) {
            SharedPreferences prefs = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            schedule(ctx, until,
                    prefs.getString(Cinema.KEY_SLEEP_ACTION,
                            "pausar"),
                    prefs.getString(KEY_DEVICE, "automatico"));
        }
    }

    private static PendingIntent pendingIntent(Context ctx) {
        Intent intent = new Intent(ctx, SleepReceiver.class);
        intent.setAction(ACTION_FIRE);
        return PendingIntent.getBroadcast(ctx, 7302, intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    private void execute(Context ctx, SharedPreferences prefs,
                         String action, String device) {
        String castIp = prefs.getString("cast_ip", null);
        String tvIp = prefs.getString("tv_ip", null);
        boolean castSelected = prefs.getBoolean(
                "cast_selected", false);
        boolean useCast = "chromecast".equals(device)
                || ("automatico".equals(device) && castSelected
                        && castIp != null);
        if ("desligar".equals(action)) {
            // Desligar é sempre a TV (Chromecast não desliga a
            // tela); para a mídia do Cast antes, se houver.
            if (castIp != null) castCommand(castIp,
                    prefs.getString("cast_name", null), "parar");
            if (tvIp != null) tvKey(prefs, tvIp, "KEY_POWER");
            return;
        }
        if (useCast && castIp != null) {
            castCommand(castIp,
                    prefs.getString("cast_name", null), action);
        } else if (tvIp != null) {
            tvKey(prefs, tvIp, "parar".equals(action)
                    ? "KEY_STOP" : "KEY_PAUSE");
        } else if (castIp != null) {
            castCommand(castIp,
                    prefs.getString("cast_name", null), action);
        }
    }

    private void castCommand(String ip, String name,
                             String action) {
        ChromecastClient client = new ChromecastClient(ip, name,
                new ChromecastClient.Listener() {
                    @Override public void onConnected() {}
                    @Override public void onStatus(
                            com.bruno.controletv.devices.cast
                                    .CastProtocol.ReceiverStatus r,
                            com.bruno.controletv.devices.cast
                                    .CastProtocol.MediaStatus m) {}
                    @Override public void onDisconnected(
                            String reason) {}
                });
        try {
            client.connectAsync();
            long until = System.currentTimeMillis() + 10000;
            while (!client.isConnected()
                    && System.currentTimeMillis() < until) {
                Thread.sleep(250);
            }
            if (!client.isConnected()) {
                Diag.log("sleep", "Chromecast não conectou");
                return;
            }
            client.refreshStatus();
            Thread.sleep(800);
            boolean ok = "parar".equals(action)
                    ? client.stopMedia() : client.pause();
            Diag.log("sleep", action + " no Chromecast: " + ok);
            Thread.sleep(600);
        } catch (Throwable e) {
            Diag.logError("sleep", "comando Cast falhou", e);
        } finally {
            try { client.close(); } catch (Throwable ignored) {}
        }
    }

    private void tvKey(SharedPreferences prefs, String ip,
                       String key) {
        String token = PairingStore.readActive(prefs, ip).token;
        CountDownLatch paired = new CountDownLatch(1);
        WsClient client = new WsClient(ip, 8002, true,
                SamsungProtocol.remotePath(token),
                new WsClient.Listener() {
                    @Override public void onOpen() {}
                    @Override public void onMessage(String text) {
                        if ("ms.channel.connect".equals(
                                SamsungProtocol.channelEvent(text))) {
                            String newToken =
                                    SamsungProtocol.channelToken(text);
                            if (newToken != null
                                    && !newToken.isEmpty()) {
                                PairingStore.saveActive(prefs, ip, newToken);
                            }
                            paired.countDown();
                        }
                    }
                    @Override public void onClosed(String reason) {
                        paired.countDown();
                    }
                    @Override public void onError(String message) {
                        paired.countDown();
                    }
                });
        try {
            client.connectAsync();
            if (paired.await(10, TimeUnit.SECONDS)
                    && client.isOpen()) {
                client.sendText(SamsungProtocol.keyMessage(key));
                Thread.sleep(500);
                Diag.log("sleep", key + " enviado p/ TV");
            } else {
                Diag.log("sleep", "TV não pareou a tempo");
            }
        } catch (Throwable e) {
            Diag.logError("sleep", "tecla TV falhou", e);
        } finally {
            try { client.close(); } catch (Throwable ignored) {}
        }
    }
}
