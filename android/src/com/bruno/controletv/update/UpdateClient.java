package com.bruno.controletv.update;

import com.bruno.controletv.domain.AppInfo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Cliente de rede da atualização (v3.1): busca o manifesto e
 * baixa o APK, sempre HTTPS, fora da thread da tela.
 *
 * Segurança: redirecionamento só para https (o GitHub
 * redireciona o download da Release para um endereço assinado
 * temporário — seguimos no máximo {@link #MAX_REDIRECTS}
 * saltos, todos https); tamanho com teto; SHA-256 conferido
 * antes de entregar o arquivo; cancelável. Nenhum endereço
 * com consulta/token é registrado aqui (quem chama registra
 * {@link UpdatePolicy#redactUrl}).
 */
public final class UpdateClient {
    private UpdateClient() {}

    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_MANIFEST_BYTES = 64 * 1024;
    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int READ_TIMEOUT_MS = 30_000;

    /** Progresso do download (bytes baixados / total ou -1). */
    public interface Progress {
        void onProgress(long downloaded, long total);
    }

    /** Erro de atualização com mensagem pronta pt-BR. */
    public static final class UpdateException extends IOException {
        public UpdateException(String message) {
            super(message);
        }
    }

    /**
     * Busca e lê o manifesto. Lança UpdateException com texto
     * pt-BR em qualquer falha (rede, HTTP, formato).
     */
    public static UpdateManifest fetchManifest(String url)
            throws IOException {
        if (!UpdatePolicy.isHttpsUrl(url)) {
            throw new UpdateException(
                    "O endereço de atualização precisa ser https://.");
        }
        HttpURLConnection conn = openHttps(url.trim());
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new UpdateException(
                        "O endereço de atualização respondeu HTTP "
                                + code + ".");
            }
            byte[] body = readCapped(conn.getInputStream(),
                    MAX_MANIFEST_BYTES);
            UpdateManifest manifest = UpdateManifest.parse(
                    new String(body, "UTF-8"));
            if (manifest == null) {
                throw new UpdateException(
                        "O manifesto de atualização não está no "
                                + "formato esperado (versionCode, "
                                + "apkUrl https e sha256).");
            }
            return manifest;
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Baixa o APK para {@code dest} (arquivo temporário .part
     * ao lado; só vira {@code dest} depois de conferir
     * tamanho e SHA-256). Cancelar apaga o parcial.
     *
     * @return o arquivo verificado ({@code dest})
     */
    public static File downloadApk(UpdateManifest manifest,
                                   File dest,
                                   Progress progress,
                                   AtomicBoolean cancelled)
            throws IOException {
        if (manifest == null
                || !UpdatePolicy.isHttpsUrl(manifest.apkUrl)) {
            throw new UpdateException(
                    "Endereço do APK inválido (precisa ser https).");
        }
        File dir = dest.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            throw new UpdateException(
                    "Não consegui preparar a pasta de download.");
        }
        File part = new File(dest.getPath() + ".part");
        HttpURLConnection conn = openHttps(manifest.apkUrl);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new UpdateException(
                        "O download respondeu HTTP " + code + ".");
            }
            long total = conn.getContentLengthLong();
            if (total > UpdateManifest.MAX_APK_BYTES) {
                throw new UpdateException(
                        "O arquivo é maior que o esperado; "
                                + "download recusado.");
            }
            if (manifest.sizeBytes > 0) total = manifest.sizeBytes;
            long downloaded = 0;
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out =
                         new FileOutputStream(part)) {
                byte[] buf = new byte[16 * 1024];
                int read;
                while ((read = in.read(buf)) > 0) {
                    if (cancelled != null && cancelled.get()) {
                        throw new UpdateException(
                                "Download cancelado.");
                    }
                    downloaded += read;
                    if (downloaded
                            > UpdateManifest.MAX_APK_BYTES) {
                        throw new UpdateException(
                                "O arquivo passou do tamanho "
                                        + "esperado; download "
                                        + "recusado.");
                    }
                    out.write(buf, 0, read);
                    if (progress != null) {
                        progress.onProgress(downloaded, total);
                    }
                }
            }
            if (manifest.sizeBytes > 0
                    && downloaded != manifest.sizeBytes) {
                throw new UpdateException(
                        "O download veio incompleto ("
                                + downloaded + " de "
                                + manifest.sizeBytes
                                + " bytes). Tente de novo.");
            }
            boolean hashOk;
            try (InputStream in = new FileInputStream(part)) {
                hashOk = UpdatePolicy.verifySha256(
                        in, manifest.sha256);
            }
            if (!hashOk) {
                throw new UpdateException(
                        "O arquivo baixado não confere com o "
                                + "resumo de segurança (SHA-256). "
                                + "Nada foi instalado.");
            }
            if (dest.exists() && !dest.delete()) {
                throw new UpdateException(
                        "Não consegui substituir o download "
                                + "anterior.");
            }
            if (!part.renameTo(dest)) {
                throw new UpdateException(
                        "Não consegui guardar o arquivo baixado.");
            }
            return dest;
        } catch (IOException e) {
            // Parcial nunca fica para trás (nem vira instalação).
            try { part.delete(); } catch (Throwable ignored) {}
            throw e;
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Abre conexão https seguindo redirecionamentos à mão,
     * recusando qualquer salto que saia do https.
     */
    private static HttpURLConnection openHttps(String url)
            throws IOException {
        String current = url;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (!UpdatePolicy.isHttpsUrl(current)) {
                throw new UpdateException(
                        "Redirecionamento para endereço não "
                                + "seguro recusado.");
            }
            HttpURLConnection conn = (HttpURLConnection)
                    new URL(current).openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept",
                    "application/json, application/octet-stream");
            conn.setRequestProperty("User-Agent",
                    AppInfo.NAME + "-update");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303
                    || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new UpdateException(
                            "O servidor redirecionou sem endereço.");
                }
                // Relativo resolve contra o endereço atual.
                current = new URL(new URL(current), location)
                        .toString();
                continue;
            }
            return conn;
        }
        throw new UpdateException(
                "Redirecionamentos demais no download.");
    }

    private static byte[] readCapped(InputStream in, int cap)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int read;
        while ((read = in.read(buf)) > 0) {
            out.write(buf, 0, read);
            if (out.size() > cap) {
                throw new UpdateException(
                        "O manifesto é maior que o esperado.");
            }
        }
        return out.toByteArray();
    }
}
