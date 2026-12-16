package com.bruno.controletv.data;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Segredos em repouso (v3.3, auditoria): token de pareamento
 * Samsung e chave TMDB ficam cifrados com AES-GCM cuja chave
 * mora no Android Keystore (não sai do aparelho), em vez de
 * texto puro no SharedPreferences. Defesa em profundidade —
 * não protege contra app assinado com a mesma chave nem
 * aparelho rooteado, mas tira o segredo de qualquer cópia
 * crua das preferências. Valores antigos em texto puro são
 * lidos e regravados cifrados na primeira leitura.
 */
public final class SecretStore {
    private SecretStore() {}

    static final String PREFIX = "enc1:";
    private static final String ALIAS = "controle_tv_secrets";

    static boolean isWrapped(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) {
            return (SecretKey) ks.getKey(ALIAS, null);
        }
        KeyGenerator gen = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT
                        | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                        KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    private static String wrap(String plain) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            byte[] data = cipher.doFinal(
                    plain.getBytes(StandardCharsets.UTF_8));
            return PREFIX + Base64.encodeToString(iv, Base64.NO_WRAP)
                    + ":" + Base64.encodeToString(data,
                            Base64.NO_WRAP);
        } catch (Throwable e) {
            Diag.logError("segredo", "cifrar falhou; guardando "
                    + "sem cifra (fallback)", e);
            return plain;
        }
    }

    private static String unwrap(String stored) {
        if (!isWrapped(stored)) return stored;
        try {
            String[] parts = stored.substring(PREFIX.length())
                    .split(":", 2);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(),
                    new GCMParameterSpec(128,
                            Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(cipher.doFinal(
                    Base64.decode(parts[1], Base64.NO_WRAP)),
                    StandardCharsets.UTF_8);
        } catch (Throwable e) {
            Diag.logError("segredo", "decifrar falhou (chave do "
                    + "Keystore trocou?); segredo descartado", e);
            return null;
        }
    }

    /** Lê segredo; regrava cifrado se estava em texto puro. */
    public static String get(SharedPreferences prefs, String key) {
        String stored = prefs.getString(key, null);
        if (stored == null) return null;
        String value = unwrap(stored);
        if (value != null && !isWrapped(stored)) {
            put(prefs, key, value);
        }
        return value;
    }

    public static void put(SharedPreferences prefs, String key,
                           String value) {
        if (value == null) {
            prefs.edit().remove(key).apply();
            return;
        }
        prefs.edit().putString(key, wrap(value)).apply();
    }

    /** Há segredo guardado (mesmo se não der p/ decifrar)? */
    public static boolean has(SharedPreferences prefs, String key) {
        String stored = prefs.getString(key, null);
        return stored != null && !stored.isEmpty();
    }

    public static void remove(SharedPreferences prefs, String key) {
        prefs.edit().remove(key).apply();
    }
}
