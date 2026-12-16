package com.bruno.controletv.data;

import android.app.Application;
import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Instala o capturador de falhas logo no nascimento do processo, para
 * qualquer crash (inclusive na abertura) deixar um relatório salvo que a
 * próxima abertura mostra e permite compartilhar. O capturador em si é
 * blindado: se ele falhar, o comportamento original do Android segue.
 */
public class App extends Application {
    public static final String CRASH_FILE = "ultima-falha.txt";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        installCrashHandler(base);
    }

    private void installCrashHandler(final Context ctx) {
        try {
            final Thread.UncaughtExceptionHandler previous =
                    Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
                try {
                    StringWriter sw = new StringWriter();
                    error.printStackTrace(new PrintWriter(sw));
                    String when = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                            .format(new Date());
                    String report = "Falha em " + when + "\nThread: " + thread.getName()
                            + "\n\n" + sw + "\n--- Registro de diagnóstico até a falha ---\n"
                            + Diag.snapshot();
                    File f = new File(ctx.getFilesDir(), CRASH_FILE);
                    try (FileOutputStream out = new FileOutputStream(f)) {
                        out.write(Diag.sanitize(report)
                                    .getBytes(StandardCharsets.UTF_8));
                    }
                } catch (Throwable ignored) {
                    // Nunca piorar um crash tentando registrá-lo.
                }
                if (previous != null) previous.uncaughtException(thread, error);
            });
        } catch (Throwable ignored) {}
    }

    /** Relatório da última falha, ou null se não houver. */
    public static String readCrashReport(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), CRASH_FILE);
            if (!f.exists() || f.length() == 0) return null;
            byte[] data = new byte[(int) Math.min(f.length(), 200_000)];
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                int n = 0, r;
                while (n < data.length && (r = in.read(data, n, data.length - n)) > 0) n += r;
                return new String(data, 0, n, StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void clearCrashReport(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), CRASH_FILE);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {}
    }
}
