package com.bruno.controletv.update;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Manifesto de atualização hospedado (v3.1, atualização
 * automática pedida pelo Bruno). JSON simples, sem biblioteca:
 *
 * <pre>
 * {
 *   "versionCode": 20,
 *   "versionName": "3.2.0",
 *   "apkUrl": "https://github.com/USUARIO/REPO/releases/download/v3.2.0/controle-tv-bruno.apk",
 *   "sha256": "64 caracteres hexadecimais do APK",
 *   "sizeBytes": 250000,
 *   "notes": "O que mudou nesta versão",
 *   "minVersionCode": 19
 * }
 * </pre>
 *
 * Regras de segurança (lógica pura, testável na JVM):
 * - {@code apkUrl} só {@code https://} (nunca http);
 * - {@code sha256} obrigatório, 64 hex — o APK baixado só é
 *   instalado se o resumo conferir;
 * - {@code sizeBytes} opcional; se presente, entre 1 e
 *   {@link #MAX_APK_BYTES} (sanidade contra manifesto quebrado);
 * - nunca rebaixa: código menor/igual ao atual não é
 *   atualização (downgrade recusado);
 * - {@code minVersionCode} opcional: menor código que pode
 *   pular direto para esta versão; abaixo dele o app avisa que
 *   precisa atualizar em etapas (não instala direto).
 */
public final class UpdateManifest {
    /** Teto de sanidade do APK (o nosso tem ~240 KB). */
    public static final long MAX_APK_BYTES = 20L * 1024 * 1024;

    public final int versionCode;
    public final String versionName;
    public final String apkUrl;
    public final String sha256;
    public final long sizeBytes;      // 0 = não informado
    public final String notes;
    public final int minVersionCode;  // 0 = sem mínimo

    public UpdateManifest(int versionCode, String versionName,
                          String apkUrl, String sha256,
                          long sizeBytes, String notes,
                          int minVersionCode) {
        this.versionCode = versionCode;
        this.versionName = versionName == null ? "" : versionName;
        this.apkUrl = apkUrl == null ? "" : apkUrl;
        this.sha256 = sha256 == null ? ""
                : sha256.trim().toLowerCase(java.util.Locale.ROOT);
        this.sizeBytes = sizeBytes;
        this.notes = notes == null ? ""
                : notes.length() > 500
                        ? notes.substring(0, 500) : notes;
        this.minVersionCode = minVersionCode;
    }

    /** Rótulo curto pt-BR: "v3.2.0 (código 20)". */
    public String label() {
        return "v" + (versionName.isEmpty()
                ? String.valueOf(versionCode) : versionName)
                + " (código " + versionCode + ")";
    }

    /**
     * Lê o manifesto. Retorna null se faltar/invalidar qualquer
     * campo obrigatório (versionCode &gt; 0, apkUrl https,
     * sha256 de 64 hex, tamanho são).
     */
    public static UpdateManifest parse(String json) {
        if (json == null) return null;
        int code = jsonInt(json, "versionCode");
        String apkUrl = jsonString(json, "apkUrl");
        String sha = jsonString(json, "sha256");
        long size = jsonLong(json, "sizeBytes");
        int min = jsonInt(json, "minVersionCode");
        if (code <= 0) return null;
        if (!UpdatePolicy.isHttpsUrl(apkUrl)) return null;
        if (!isSha256Hex(sha)) return null;
        if (size < 0 || size > MAX_APK_BYTES) return null;
        if (min < 0 || min > code) return null;
        return new UpdateManifest(code,
                jsonString(json, "versionName"), apkUrl, sha,
                size, jsonString(json, "notes"), min);
    }

    /** sha256 válido: exatamente 64 dígitos hexadecimais. */
    public static boolean isSha256Hex(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (t.length() != 64) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            boolean hex = (c >= '0' && c <= '9')
                    || (c >= 'a' && c <= 'f')
                    || (c >= 'A' && c <= 'F');
            if (!hex) return false;
        }
        return true;
    }

    /** Resultado da comparação com a versão instalada. */
    public enum Decision {
        /** Já está na mais nova (ou manifesto é downgrade). */
        UP_TO_DATE,
        /** Nova versão, pode baixar e instalar direto. */
        UPDATE_AVAILABLE,
        /** Nova versão, mas exige atualizar em etapas antes. */
        NEEDS_INTERMEDIATE
    }

    /**
     * Decide pelo versionCode (é ele que o Android usa para
     * aceitar instalar por cima). Código menor/igual nunca é
     * atualização — sem downgrade, mesmo com nome "maior".
     */
    public Decision decide(int currentVersionCode) {
        if (versionCode <= currentVersionCode) {
            return Decision.UP_TO_DATE;
        }
        if (minVersionCode > 0
                && currentVersionCode < minVersionCode) {
            return Decision.NEEDS_INTERMEDIATE;
        }
        return Decision.UPDATE_AVAILABLE;
    }

    public boolean isUpdateFor(int currentVersionCode) {
        return decide(currentVersionCode)
                == Decision.UPDATE_AVAILABLE;
    }

    // --- leitura mínima de JSON (campos simples, sem lib) ---

    private static String jsonString(String json, String field) {
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(field)
                        + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .matcher(json);
        if (!m.find()) return null;
        return unescape(m.group(1));
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n': out.append('\n'); break;
                    case 't': out.append('\t'); break;
                    case 'r': out.append('\r'); break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            try {
                                out.append((char) Integer.parseInt(
                                        s.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (NumberFormatException e) {
                                out.append('u');
                            }
                        } else {
                            out.append('u');
                        }
                        break;
                    default: out.append(n); break;
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static long jsonLong(String json, String field) {
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(field)
                        + "\"\\s*:\\s*\"?(-?\\d+)\"?")
                .matcher(json);
        if (!m.find()) return 0;
        try { return Long.parseLong(m.group(1)); }
        catch (NumberFormatException e) { return -1; }
    }

    private static int jsonInt(String json, String field) {
        long v = jsonLong(json, field);
        if (v > Integer.MAX_VALUE) return -1;
        return (int) v;
    }
}
