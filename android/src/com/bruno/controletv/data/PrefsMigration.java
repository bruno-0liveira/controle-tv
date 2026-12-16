package com.bruno.controletv.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Migração defensiva de preferências (v3.1.1).
 *
 * Diagnóstico real da v3.1.0 no celular do Bruno: TV salva,
 * Chromecast salvo e pareamento vieram nulos e o onboarding
 * rodou como instalação nova. Verificação nos APKs
 * preservados (v1.0–v3.1.0): o nome das preferências sempre
 * foi "controle_tv" (explícito), mesmo pacote e mesma
 * assinatura — a refatoração de pacotes da v3.0.0 não muda o
 * arquivo. Mesmo assim, para nunca órfã dado nenhum, na
 * abertura varremos shared_prefs/ e fundimos qualquer
 * arquivo legado (nomes antigos conhecidos e qualquer outro
 * .xml presente) nas preferências atuais, sem sobrescrever
 * valor mais novo. Idempotente: rodar de novo não copia
 * nada. Só contagens vão para o diagnóstico — nunca valores
 * (o token de pareamento mora aqui).
 */
public final class PrefsMigration {
    private PrefsMigration() {}

    public static final String CURRENT = "controle_tv";
    public static final String REMINDERS = "reminders";
    public static final String KEY_MIGRATED = "prefs_migrated_v311";

    /** Nomes legados conhecidos (incl. getPreferences por classe). */
    public static final String[] LEGACY_NAMES = {
            "MainActivity",
            "com.bruno.controletv.MainActivity",
            "ui.MainActivity",
            "com.bruno.controletv.ui.MainActivity",
            "controle",
            "controletv",
            "com.bruno.controletv_preferences",
    };

    /**
     * Funde {@code legacy} em {@code current} sem sobrescrever
     * chave existente. Retorna quantas chaves foram copiadas.
     * Lógica pura (mapas) para teste na JVM.
     */
    public static int mergeInto(Map<String, Object> current,
                                Map<String, ?> legacy) {
        if (current == null || legacy == null) return 0;
        int copied = 0;
        for (Map.Entry<String, ?> e : legacy.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            if (!current.containsKey(e.getKey())) {
                current.put(e.getKey(), e.getValue());
                copied++;
            }
        }
        return copied;
    }

    /** Há dado legado aproveitável (TV/Chromecast/histórico)? */
    public static boolean hasLegacyData(Map<String, ?> map) {
        if (map == null || map.isEmpty()) return false;
        return map.containsKey("tv_ip")
                || map.containsKey("cast_ip")
                || map.containsKey("theme_mode")
                || notEmpty(map.get("yt_history"))
                || notEmpty(map.get("profile_events"));
    }

    private static boolean notEmpty(Object v) {
        return v instanceof String && !((String) v).isEmpty();
    }

    /**
     * Executa a migração no Android: lê todos os arquivos de
     * shared_prefs (menos o atual e o de lembretes, que tem
     * arquivo próprio desde sempre) e funde no atual.
     * Retorna total de chaves copiadas.
     */
    public static int migrate(Context ctx) {
        int total = 0;
        try {
            SharedPreferences current = ctx.getSharedPreferences(
                    CURRENT, Context.MODE_PRIVATE);
            // v3.3 (auditoria): uma vez só — rodar sempre podia
            // ressuscitar token apagado de arquivo legado.
            if (current.getBoolean(KEY_MIGRATED, false)) {
                return 0;
            }
            Map<String, Object> merged =
                    new LinkedHashMap<>(current.getAll());
            Set<String> names = new HashSet<>();
            for (String n : LEGACY_NAMES) names.add(n);
            File dir = new File(ctx.getApplicationInfo().dataDir,
                    "shared_prefs");
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    String name = f.getName();
                    if (name.endsWith(".xml")) {
                        names.add(name.substring(
                                0, name.length() - 4));
                    }
                }
            }
            names.remove(CURRENT);
            names.remove(REMINDERS);
            List<String> sources = new ArrayList<>();
            for (String name : names) {
                try {
                    SharedPreferences legacy =
                            ctx.getSharedPreferences(name,
                                    Context.MODE_PRIVATE);
                    int copied = mergeInto(merged, legacy.getAll());
                    if (copied > 0) {
                        sources.add(name + ":" + copied);
                        total += copied;
                    }
                } catch (Throwable ignored) {}
            }
            if (total == 0) {
                current.edit().putBoolean(KEY_MIGRATED, true)
                        .apply();
            }
            if (total > 0) {
                SharedPreferences.Editor editor = current.edit();
                for (Map.Entry<String, Object> e
                        : merged.entrySet()) {
                    if (!current.contains(e.getKey())) {
                        put(editor, e.getKey(), e.getValue());
                    }
                }
                editor.putBoolean(KEY_MIGRATED, true).apply();
                Diag.log("app", "migração de preferências: "
                        + total + " chave(s) recuperada(s) de "
                        + sources);
            }
        } catch (Throwable e) {
            Diag.logError("app", "migração de preferências falhou", e);
        }
        return total;
    }

    @SuppressWarnings("unchecked")
    private static void put(SharedPreferences.Editor editor,
                            String key, Object value) {
        if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof Set) {
            editor.putStringSet(key, (Set<String>) value);
        }
    }
}
