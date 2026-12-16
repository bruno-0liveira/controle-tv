package com.bruno.controletv.data;

import com.bruno.controletv.catalog.YouTubePlay;
import com.bruno.controletv.devices.cast.ChromecastClient;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.domain.PhoneApps;
import com.bruno.controletv.profile.NewsReceiver;
import com.bruno.controletv.devices.Scanner;
import com.bruno.controletv.devices.samsung.SamsungProtocol;
import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.devices.samsung.WsClient;
import com.bruno.controletv.ui.MainActivity;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Lembretes (v1.5): recebe o disparo do AlarmManager, mostra a
 * notificação no celular com botão "▶ Abrir na TV" e, ao tocar,
 * executa a ação na TV (abrir app / canal / YouTube) mesmo com a
 * tela do app fechada. Rede sempre fora da thread principal
 * (goAsync + thread). TV inacessível vira notificação calma.
 */
public class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "lembretes_tv";

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context ctx = context.getApplicationContext();
        String action = intent == null ? null : intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            ReminderScheduler.rescheduleAll(ctx);
            NewsReceiver.schedule(ctx);
            Diag.log("lembrete", "celular reiniciou: lembretes reagendados");
            return;
        }
        long id = intent == null ? -1 : intent.getLongExtra("reminder_id", -1);
        Reminders.Reminder reminder = ReminderScheduler.find(ctx, id);
        if (reminder == null) {
            Diag.log("lembrete", "disparo sem lembrete (id=" + id + ")");
            return;
        }
        if (ReminderScheduler.ACTION_EXECUTE.equals(action)) {
            final PendingResult pending = goAsync();
            new Thread(() -> {
                try {
                    executeOnTv(ctx, reminder);
                } catch (Throwable e) {
                    Diag.logError("lembrete", "executar na TV falhou", e);
                    notify(ctx, reminder, "Não consegui falar com a TV",
                            "Confira se ela está ligada e no mesmo Wi-Fi, "
                                    + "depois abra pelo app " + AppInfo.NAME + ".");
                } finally {
                    pending.finish();
                }
            }, "reminder-execute").start();
            return;
        }
        // Disparo: marca como avisado e notifica com botão de ação.
        markDone(ctx, reminder.id);
        Diag.log("lembrete", "disparou: " + reminder.describe());
        notify(ctx, reminder, "⏰ " + reminder.title,
                "Hora de assistir! Toque em Abrir para abrir "
                        + reminder.actionLabel + " no "
                        + reminder.deviceLabel() + ".");
    }

    private void markDone(Context ctx, long id) {
        List<Reminders.Reminder> list = ReminderScheduler.load(ctx);
        for (Reminders.Reminder r : list) {
            if (r.id == id) r.done = true;
        }
        ReminderScheduler.save(ctx, list);
    }

    private void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                    "Lembretes da TV", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Avisos de programas/jogos para assistir na TV");
            nm.createNotificationChannel(ch);
        }
    }

    private void notify(Context ctx, Reminders.Reminder reminder,
                        String title, String text) {
        try {
            ensureChannel(ctx);
            Intent openApp = new Intent(ctx, MainActivity.class);
            openApp.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            openApp.putExtra("open_reminders", true);
            PendingIntent content = PendingIntent.getActivity(ctx,
                    (int) (reminder.id & 0x7fffffff), openApp,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Intent exec = new Intent(ctx, ReminderReceiver.class);
            exec.setAction(ReminderScheduler.ACTION_EXECUTE);
            exec.putExtra("reminder_id", reminder.id);
            PendingIntent execPi = PendingIntent.getBroadcast(ctx,
                    (int) ((reminder.id + 1_000_000) & 0x7fffffff), exec,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            Notification n = b
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setContentIntent(content)
                    .setAutoCancel(true)
                    .addAction(new Notification.Action.Builder(
                            android.R.drawable.ic_media_play,
                            "▶ Abrir", execPi).build())
                    .build();
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify((int) (reminder.id & 0x7fffffff), n);
        } catch (Throwable e) {
            Diag.logError("lembrete", "notificar falhou", e);
        }
    }

    /**
     * Executa a ação no aparelho do lembrete (v3.3): YouTube
     * toca direto no Chromecast ou na TV; app de streaming no
     * Chromecast abre o app do celular (Cast é dele, DRM);
     * canal é sempre na TV. Automático usa o selecionado.
     * Thread própria.
     */
    private void executeOnTv(Context ctx,
                             Reminders.Reminder reminder) {
        SharedPreferences prefs = ctx.getSharedPreferences(
                ReminderScheduler.PREFS, Context.MODE_PRIVATE);
        String tvIp = prefs.getString("tv_ip", null);
        String castIp = prefs.getString("cast_ip", null);
        boolean castSelected = prefs.getBoolean(
                "cast_selected", false);
        boolean useCast = "chromecast".equals(reminder.device)
                || ("automatico".equals(reminder.device)
                        && castSelected && castIp != null);
        if (reminder.actionType == Reminders.ActionType.CHANNEL) {
            useCast = false;
        }
        Diag.log("lembrete", "executar: " + reminder.describe()
                + " destino=" + (useCast ? "chromecast" : "tv"));
        if (useCast && castIp == null) {
            notify(ctx, reminder, "Chromecast não configurado",
                    "Abra o app " + AppInfo.NAME + " e procure o "
                            + "Chromecast primeiro.");
            return;
        }
        if (!useCast && tvIp == null
                && reminder.actionType
                        != Reminders.ActionType.APP) {
            notify(ctx, reminder, "TV não configurada",
                    "Abra o app " + AppInfo.NAME + " e escolha sua TV "
                            + "primeiro.");
            return;
        }
        boolean ok = false;
        String what = reminder.actionLabel;
        String where = useCast ? "Chromecast" : "TV";
        switch (reminder.actionType) {
            case APP: {
                if (useCast || tvIp == null) {
                    ok = openPhoneApp(ctx, reminder);
                    where = "celular (toque no Cast do app)";
                } else {
                    int code = Scanner.launchApp(tvIp,
                            reminder.actionValue);
                    ok = code >= 200 && code < 300;
                    Diag.log("lembrete", "abrir app " + what
                            + " -> HTTP " + code);
                }
                break;
            }
            case CHANNEL: {
                ok = sendChannelKeys(ctx, prefs, tvIp,
                        reminder.actionValue);
                break;
            }
            case YOUTUBE: {
                List<YouTubePlay.VideoResult> results =
                        YouTubePlay.search(reminder.actionValue, 5);
                if (!results.isEmpty()) {
                    what = results.get(0).title;
                    if (useCast) {
                        ok = playCastYouTube(ctx, prefs,
                                results.get(0));
                    } else {
                        Scanner.launchApp(tvIp, TvApps.YOUTUBE_ID);
                        try { Thread.sleep(4000); }
                        catch (InterruptedException ignored) {}
                        String method = YouTubePlay.playOnTv(
                                tvIp, results.get(0).videoId, 0);
                        ok = method != null;
                        Diag.log("lembrete", "YouTube TV método="
                                + method);
                    }
                }
                break;
            }
        }
        notify(ctx, reminder,
                ok ? "▶ Abrindo: " + reminder.title
                   : "Não consegui abrir",
                ok ? what + " foi enviado para " + where
                        + ". Bom jogo!"
                   : "O aparelho não respondeu (ligado? mesmo "
                        + "Wi-Fi?). Abra pelo app " + AppInfo.NAME + " "
                        + "quando puder.");
    }

    private boolean playCastYouTube(Context ctx,
                                    SharedPreferences prefs,
                                    YouTubePlay.VideoResult video) {
        ChromecastClient client = new ChromecastClient(
                prefs.getString("cast_ip", null),
                prefs.getString("cast_name", null),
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
            long until = System.currentTimeMillis() + 12000;
            while (!client.isConnected()
                    && System.currentTimeMillis() < until) {
                Thread.sleep(250);
            }
            if (!client.isConnected()) return false;
            client.noteYouTubeVideo(video.videoId, video.title,
                    video.durationSeconds());
            return client.playYouTube(video.videoId);
        } catch (Throwable e) {
            Diag.logError("lembrete", "YouTube Cast falhou", e);
            return false;
        } finally {
            try { client.close(); } catch (Throwable ignored) {}
        }
    }

    /** App de streaming no celular (quem transmite é ele). */
    private boolean openPhoneApp(Context ctx,
                                 Reminders.Reminder reminder) {
        PhoneApps.PhoneApp app =
                PhoneApps.byTvAppId(reminder.actionValue);
        if (app == null) {
            app = PhoneApps.byName(reminder.actionLabel);
        }
        if (app == null) return false;
        for (String pkg : app.packages) {
            Intent launch = ctx.getPackageManager()
                    .getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(launch);
                Diag.log("lembrete", "abriu " + app.name
                        + " no celular p/ Cast");
                return true;
            }
        }
        return false;
    }

    /** Canal: conecta no canal de controle com o token salvo e digita. */
    private boolean sendChannelKeys(Context ctx, SharedPreferences prefs,
                                    String ip, String channel) {
        String token = PairingStore.readActive(prefs, ip).token;
        CountDownLatch paired = new CountDownLatch(1);
        WsClient client = new WsClient(ip, 8002, true,
                SamsungProtocol.remotePath(token), new WsClient.Listener() {
                    @Override public void onOpen() {}
                    @Override public void onMessage(String text) {
                        if ("ms.channel.connect".equals(
                                SamsungProtocol.channelEvent(text))) {
                            String newToken =
                                    SamsungProtocol.channelToken(text);
                            if (newToken != null && !newToken.isEmpty()) {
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
            boolean ready = paired.await(10, TimeUnit.SECONDS)
                    && client.isOpen();
            if (!ready) {
                Diag.log("lembrete", "canal: não pareou a tempo");
                return false;
            }
            for (char digit : channel.toCharArray()) {
                if (digit < '0' || digit > '9') continue;
                client.sendText(SamsungProtocol.keyMessage("KEY_" + digit));
                Thread.sleep(350);
            }
            client.sendText(SamsungProtocol.keyMessage("KEY_ENTER"));
            Thread.sleep(500);
            Diag.log("lembrete", "canal " + channel + " enviado");
            return true;
        } catch (Throwable e) {
            Diag.logError("lembrete", "enviar canal falhou", e);
            return false;
        } finally {
            try { client.close(); } catch (Throwable ignored) {}
        }
    }
}
