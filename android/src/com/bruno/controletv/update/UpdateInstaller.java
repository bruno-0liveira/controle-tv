package com.bruno.controletv.update;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.File;

/**
 * Instalação da atualização (v3.1): abre o instalador oficial
 * do Android com o APK já verificado (SHA-256). Como a
 * assinatura é a mesma de todas as versões, instala por cima
 * e preserva pareamento, aparelhos, lembretes e históricos —
 * o Bruno só confirma no instalador.
 *
 * Android 8+: cada app precisa da permissão "instalar apps
 * desconhecidos" para si; sem ela, guiamos até a tela certa
 * das Configurações e retomamos ao voltar (onResume).
 */
public final class UpdateInstaller {
    private UpdateInstaller() {}

    /** Este app já pode pedir instalação? (Android 8+) */
    public static boolean canInstall(Activity activity) {
        if (Build.VERSION.SDK_INT < 26) return true;
        try {
            return activity.getPackageManager()
                    .canRequestPackageInstalls();
        } catch (Throwable e) {
            return false;
        }
    }

    /** Tela do Android para permitir instalar por este app. */
    public static void openInstallPermissionSettings(
            Activity activity) {
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + activity.getPackageName()));
        activity.startActivity(intent);
    }

    /**
     * Identidade do APK baixado (v3.3, auditoria): pacote,
     * versionCode esperado e assinatura iguais aos do app
     * instalado — manifesto comprometido não instala outro
     * aplicativo disfarçado de atualização.
     */
    public static String verifyArchive(Activity activity, File apk,
                                       int expectedCode) {
        try {
            android.content.pm.PackageManager pm =
                    activity.getPackageManager();
            int flags = android.content.pm.PackageManager
                    .GET_SIGNING_CERTIFICATES;
            android.content.pm.PackageInfo archive =
                    pm.getPackageArchiveInfo(
                            apk.getAbsolutePath(), flags);
            if (archive == null) return "APK ilegível";
            if (!activity.getPackageName().equals(
                    archive.packageName)) {
                return "pacote diferente ("
                        + archive.packageName + ")";
            }
            long code = archive.getLongVersionCode();
            if (expectedCode > 0 && code != expectedCode) {
                return "versão do APK (" + code
                        + ") diferente do manifesto ("
                        + expectedCode + ")";
            }
            android.content.pm.PackageInfo own =
                    pm.getPackageInfo(activity.getPackageName(),
                            flags);
            String ownSigner = signerDigest(own);
            String archiveSigner = signerDigest(archive);
            if (ownSigner == null
                    || !ownSigner.equals(archiveSigner)) {
                return "assinatura diferente da do app instalado";
            }
            return null;
        } catch (Throwable e) {
            return "não consegui conferir o APK ("
                    + e.getClass().getSimpleName() + ")";
        }
    }

    private static String signerDigest(
            android.content.pm.PackageInfo info) {
        try {
            if (info.signingInfo == null) return null;
            android.content.pm.Signature[] sigs =
                    info.signingInfo.getApkContentsSigners();
            if (sigs == null || sigs.length == 0) return null;
            byte[] digest = java.security.MessageDigest
                    .getInstance("SHA-256")
                    .digest(sigs[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Abre o instalador oficial com o APK verificado.
     * Retorna false se não conseguiu abrir (quem chama avisa).
     */
    public static boolean install(Activity activity, File apk) {
        try {
            if (apk == null || !apk.isFile()) return false;
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(UpdateFileProvider.uriFor(apk),
                    "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // Fixa no instalador do sistema quando dá (v3.3).
            try {
                android.content.pm.ResolveInfo resolved =
                        activity.getPackageManager()
                                .resolveActivity(intent, 0);
                if (resolved != null
                        && resolved.activityInfo != null) {
                    intent.setPackage(
                            resolved.activityInfo.packageName);
                }
            } catch (Throwable ignored) {}
            activity.startActivity(intent);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }
}
