package com.bruno.controletv.data;

import android.content.SharedPreferences;

import com.bruno.controletv.devices.samsung.Pairing;

/**
 * Leitura/gravação do token de pareamento Samsung (v3.9.0)
 * para quem conecta fora da tela principal (lembretes,
 * sleep timer): mesma regra da conexão principal — MAC
 * normalizado manda, espelho por IP, grafia antiga do MAC,
 * regravando nas chaves que faltarem. Antes esses caminhos
 * liam só token_&lt;ip&gt;: se o IP mudasse, conectavam sem
 * token e a TV pedia autorização de novo.
 */
public final class PairingStore {
    private PairingStore() {}

    public static Pairing.Choice read(SharedPreferences prefs,
                                      String mac, String ip) {
        String macKey = Pairing.macKey(mac);
        String legacyKey = Pairing.legacyMacKey(mac);
        String ipKey = Pairing.ipKey(ip);
        Pairing.Choice choice = Pairing.choose(
                macKey == null ? null
                        : SecretStore.get(prefs, macKey),
                ipKey == null ? null
                        : SecretStore.get(prefs, ipKey),
                legacyKey == null ? null
                        : SecretStore.get(prefs, legacyKey));
        if (choice.hasToken()) {
            for (String key : Pairing.writeKeys(mac, ip)) {
                if (!SecretStore.has(prefs, key)) {
                    SecretStore.put(prefs, key, choice.token);
                }
            }
        }
        return choice;
    }

    /** Token da TV ativa (tv_mac/tv_ip das preferências). */
    public static Pairing.Choice readActive(
            SharedPreferences prefs, String ip) {
        return read(prefs, prefs.getString("tv_mac", null), ip);
    }

    public static void save(SharedPreferences prefs, String mac,
                            String ip, String token) {
        if (token == null || token.isEmpty()) return;
        for (String key : Pairing.writeKeys(mac, ip)) {
            SecretStore.put(prefs, key, token);
        }
    }

    public static void saveActive(SharedPreferences prefs,
                                  String ip, String token) {
        save(prefs, prefs.getString("tv_mac", null), ip, token);
    }
}
