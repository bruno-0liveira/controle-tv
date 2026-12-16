package com.bruno.controletv.profile;

import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.data.Diag;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.ui.MainActivity;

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

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Set;

/**
 * Novidades do perfil (v3.3): checagem ~diária do catálogo
 * TMDB (AlarmManager inexato, sem acordar o celular à força).
 * Só avisa título NOVO que combina com o perfil declarado/
 * aprendido acima do limiar; primeira checagem só semeia.
 * Sem chave TMDB não avisa nada — o catálogo inicial é fixo e
 * avisar dele seria spam. Toque abre o título no app.
 */
public class NewsReceiver extends BroadcastReceiver {
    public static final String ACTION_CHECK =
            "com.bruno.controletv.PROFILE_NEWS_CHECK";
    private static final String CHANNEL_ID = "novidades_perfil";
    private static final String PREFS = "controle_tv";

    @Override
    public void onReceive(Context context, Intent intent) {
        final Context ctx = context.getApplicationContext();
        if (Intent.ACTION_BOOT_COMPLETED.equals(
                intent == null ? null : intent.getAction())) {
            schedule(ctx);
            return;
        }
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                check(ctx);
            } catch (Throwable e) {
                Diag.logError("novidades", "checagem falhou", e);
            } finally {
                schedule(ctx);
                pending.finish();
            }
        }, "profile-news").start();
    }

    /** Agenda a próxima checagem (~24h, inexata). */
    public static void schedule(Context ctx) {
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(
                    PREFS, Context.MODE_PRIVATE);
            if (!prefs.getBoolean(ProfileNews.KEY_ENABLED, true)) {
                cancel(ctx);
                return;
            }
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            long last = prefs.getLong(ProfileNews.KEY_LAST_CHECK, 0);
            long when = Math.max(
                    System.currentTimeMillis() + 60_000,
                    last + ProfileNews.CHECK_INTERVAL_MS);
            am.setInexactRepeating(AlarmManager.RTC, when,
                    AlarmManager.INTERVAL_DAY, pendingIntent(ctx));
        } catch (Throwable e) {
            Diag.logError("novidades", "agendar falhou", e);
        }
    }

    public static void cancel(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pendingIntent(ctx));
        } catch (Throwable ignored) {}
    }

    private static PendingIntent pendingIntent(Context ctx) {
        Intent intent = new Intent(ctx, NewsReceiver.class);
        intent.setAction(ACTION_CHECK);
        return PendingIntent.getBroadcast(ctx, 7301, intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Conferir agora (botão do Perfil; thread própria). */
    public static void checkNow(Context ctx) {
        check(ctx.getApplicationContext());
    }

    /** Checagem completa (thread própria). */
    static void check(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences(
                PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(ProfileNews.KEY_ENABLED, true)) {
            return;
        }
        String storedKey = com.bruno.controletv.data.SecretStore
                .get(prefs, "tmdb_key");
        String key = storedKey == null ? "" : storedKey.trim();
        long now = System.currentTimeMillis();
        if (key.isEmpty()) {
            Diag.log("novidades", "sem chave TMDB: sem aviso "
                    + "(catálogo inicial é fixo)");
            prefs.edit().putLong(ProfileNews.KEY_LAST_CHECK, now)
                    .apply();
            return;
        }
        List<Catalog.Title> fresh = new ArrayList<>();
        for (Catalog.ServiceInfo svc : Catalog.SERVICES) {
            fresh.addAll(Catalog.parseTitles(
                    httpGet(Catalog.novidadesUrl(svc.name, false,
                            key)), svc.name));
            fresh.addAll(Catalog.parseTitles(
                    httpGet(Catalog.novidadesUrl(svc.name, true,
                            key)), svc.name));
        }
        if (fresh.isEmpty()) {
            Diag.log("novidades", "catálogo vazio/rede: "
                    + "tenta na próxima");
            return;
        }
        DeclaredPrefs declared = DeclaredPrefs.decode(
                prefs.getString(DeclaredPrefs.KEY, ""));
        List<String> picks = new ArrayList<>();
        String storedPicks = prefs.getString("taste_picks", "");
        for (String g : storedPicks.split(",")) {
            if (!g.trim().isEmpty()) picks.add(g.trim());
        }
        Recommender.Taste taste = Recommender.withDeclared(
                Recommender.learn(
                        Profile.decode(prefs.getString(
                                "profile_events", "")),
                        picks, now),
                declared);
        int year = Calendar.getInstance().get(Calendar.YEAR);
        Set<String> seen = ProfileNews.decodeSeen(
                prefs.getString(ProfileNews.KEY_SEEN, ""));
        boolean firstCheck = seen.isEmpty();
        List<Catalog.Title> news = ProfileNews.selectNew(fresh,
                seen,
                title -> Recommender.score(title, taste, year)
                        + declared.score(title),
                firstCheck);
        prefs.edit()
                .putString(ProfileNews.KEY_SEEN,
                        ProfileNews.encodeSeen(seen))
                .putLong(ProfileNews.KEY_LAST_CHECK, now)
                .apply();
        Diag.log("novidades", "checagem: " + fresh.size()
                + " títulos, " + news.size() + " novidade(s) do "
                + "perfil" + (firstCheck ? " (1ª: só semeou)"
                        : ""));
        for (Catalog.Title title : news) {
            notifyTitle(ctx, title);
        }
    }

    private static void notifyTitle(Context ctx, Catalog.Title title) {
        try {
            ensureChannel(ctx);
            Intent open = new Intent(ctx, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.putExtra("open_catalog_title", title.name);
            open.putExtra("open_catalog_service",
                    title.services.isEmpty() ? ""
                            : title.services.get(0));
            int id = 7400 + Math.abs(
                    ProfileNews.keyOf(title).hashCode() % 400);
            PendingIntent content = PendingIntent.getActivity(
                    ctx, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            String service = title.services.isEmpty() ? ""
                    : " na " + title.services.get(0);
            String text = "Novidade" + service + " com a sua "
                    + "cara"
                    + (title.genres.isEmpty() ? ""
                            : ": " + String.join(" · ",
                                    title.genres))
                    + ". Toque para ver e assistir.";
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            Notification n = b
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("🎬 " + title.name)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle()
                            .bigText(text))
                    .setContentIntent(content)
                    .setAutoCancel(true)
                    .build();
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(
                            Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, n);
        } catch (Throwable e) {
            Diag.logError("novidades", "notificar falhou", e);
        }
    }

    private static void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null
                && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Novidades do seu perfil",
                    NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Títulos novos dos streamings que "
                    + "combinam com o seu gosto");
            nm.createNotificationChannel(ch);
        }
    }

    private static String httpGet(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url)
                    .openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent",
                    AppInfo.NAME + "/3.3");
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out =
                        new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
                return out.toString("UTF-8");
            }
        } catch (Throwable e) {
            Diag.log("novidades", "pedido TMDB falhou");
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
