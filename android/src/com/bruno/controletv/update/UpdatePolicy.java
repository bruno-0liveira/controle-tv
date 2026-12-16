package com.bruno.controletv.update;

import com.bruno.controletv.domain.AppInfo;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/**
 * Regras puras da atualização automática (v3.1): quando
 * verificar sozinho, quando não insistir (adiar), endereços do
 * GitHub, conferência do SHA-256 e endereço seguro para o
 * diagnóstico. Sem Android, testável na JVM.
 */
public final class UpdatePolicy {
    private UpdatePolicy() {}

    /** Verificação automática no máximo 1x a cada 12 horas. */
    public static final long AUTO_CHECK_INTERVAL_MS =
            12L * 60 * 60 * 1000;
    /** "Depois" adia o aviso daquela versão por 24 horas. */
    public static final long SNOOZE_MS = 24L * 60 * 60 * 1000;

    // Chaves de preferência (SharedPreferences "controle_tv").
    public static final String KEY_MANIFEST_URL =
            "update_manifest_url";
    public static final String KEY_GITHUB_USER = "update_github_user";
    public static final String KEY_GITHUB_REPO = "update_github_repo";
    public static final String KEY_AUTO_CHECK = "update_auto_check";
    public static final String KEY_LAST_CHECK_MS =
            "update_last_check_ms";
    public static final String KEY_SNOOZE_CODE =
            "update_snooze_code";
    public static final String KEY_SNOOZE_UNTIL_MS =
            "update_snooze_until_ms";
    public static final String KEY_KNOWN_CODE = "update_known_code";
    public static final String KEY_KNOWN_NAME = "update_known_name";
    public static final String KEY_PENDING_APK = "update_pending_apk";

    /**
     * Deve verificar sozinho ao abrir? Só com o interruptor
     * ligado, endereço configurado e fora da janela de 12 h.
     * Relógio andando para trás não trava nem libera em loop:
     * última verificação no futuro conta como "agora".
     */
    public static boolean shouldAutoCheck(boolean autoEnabled,
                                          String manifestUrl,
                                          long lastCheckMs,
                                          long nowMs) {
        if (!autoEnabled) return false;
        if (!isHttpsUrl(manifestUrl)) return false;
        if (lastCheckMs <= 0) return true;
        long elapsed = nowMs - lastCheckMs;
        if (elapsed < 0) return false;
        return elapsed >= AUTO_CHECK_INTERVAL_MS;
    }

    /**
     * O aviso automático desta versão está adiado? "Depois"
     * vale só para o código adiado e por 24 h; versão ainda
     * mais nova avisa de novo. Verificação manual ignora isto.
     */
    public static boolean isSnoozed(int versionCode,
                                    int snoozeCode,
                                    long snoozeUntilMs,
                                    long nowMs) {
        return versionCode == snoozeCode
                && snoozeUntilMs > nowMs;
    }

    /** Endereço https utilizável (sem espaços, com host). */
    public static boolean isHttpsUrl(String url) {
        if (url == null) return false;
        String u = url.trim();
        if (!u.startsWith("https://")) return false;
        String rest = u.substring("https://".length());
        if (rest.isEmpty() || rest.startsWith("/")
                || rest.contains(" ") || rest.contains("\n")) {
            return false;
        }
        String host = rest.split("[/?#]")[0];
        // Sem credencial embutida (usuario:senha@host).
        return host.contains(".") && !host.contains("@");
    }

    /**
     * Endereço seguro para diagnóstico: só esquema + host +
     * caminho, sem consulta/fragmento/credencial (token nunca
     * vai para o log). Inválido vira "(endereço oculto)".
     */
    public static String redactUrl(String url) {
        if (!isHttpsUrl(url)) return "(endereço oculto)";
        String u = url.trim();
        int cut = u.length();
        int q = u.indexOf('?');
        if (q >= 0) cut = Math.min(cut, q);
        int f = u.indexOf('#');
        if (f >= 0) cut = Math.min(cut, f);
        return u.substring(0, cut);
    }

    // ---------------- GitHub (preset) ----------------

    private static final Pattern GITHUB_USER = Pattern.compile(
            "[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?");
    private static final Pattern GITHUB_REPO = Pattern.compile(
            "[A-Za-z0-9._-]{1,100}");

    /** Usuário/organização do GitHub válido? */
    public static boolean isValidGithubUser(String user) {
        return user != null
                && GITHUB_USER.matcher(user.trim()).matches()
                && !user.trim().contains("--");
    }

    /** Nome de repositório do GitHub válido? */
    public static boolean isValidGithubRepo(String repo) {
        if (repo == null) return false;
        String r = repo.trim();
        return GITHUB_REPO.matcher(r).matches()
                && !r.equals(".") && !r.equals("..")
                && !r.endsWith(".git");
    }

    /**
     * Manifesto no repositório (branch main, arquivo
     * update.json na raiz): endereço raw estável.
     * Null se usuário/repositório inválidos.
     */
    public static String githubManifestUrl(String user, String repo) {
        if (!isValidGithubUser(user) || !isValidGithubRepo(repo)) {
            return null;
        }
        return "https://raw.githubusercontent.com/"
                + user.trim() + "/" + repo.trim()
                + "/main/update.json";
    }

    /**
     * APK como arquivo da Release (tag vX.Y.Z). É o padrão que
     * o tools/publish-update.sh gera no manifesto.
     */
    public static String githubReleaseApkUrl(String user,
                                             String repo,
                                             String versionName) {
        if (!isValidGithubUser(user) || !isValidGithubRepo(repo)
                || versionName == null
                || !versionName.trim().matches(
                        "\\d+\\.\\d+\\.\\d+")) {
            return null;
        }
        return "https://github.com/" + user.trim() + "/"
                + repo.trim() + "/releases/download/v"
                + versionName.trim() + "/" + AppInfo.APK_FILE_NAME;
    }

    // ---------------- SHA-256 ----------------

    /** Resumo SHA-256 de bytes, em hex minúsculo. */
    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return toHex(md.digest(data == null
                    ? new byte[0] : data));
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Confere o resumo de um fluxo (arquivo baixado) sem
     * carregar tudo na memória. Fecha nada: quem abriu, fecha.
     */
    public static boolean verifySha256(InputStream in,
                                       String expectedHex)
            throws java.io.IOException {
        if (in == null
                || !UpdateManifest.isSha256Hex(expectedHex)) {
            return false;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int read;
            while ((read = in.read(buf)) > 0) {
                md.update(buf, 0, read);
            }
            return toHex(md.digest()).equalsIgnoreCase(
                    expectedHex.trim());
        } catch (java.security.NoSuchAlgorithmException e) {
            return false;
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
