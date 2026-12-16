package com.bruno.controletv.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Busca automática de aparelhos na tela inicial (v3.7.0,
 * pedido do Bruno: "na tela de início, põe para ele buscar
 * automaticamente os aparelhos conectados na rede" + um único
 * botão "Buscar aparelhos" para forçar na hora).
 *
 * Lógica pura, testável na JVM: quando buscar (abrir/voltar/
 * periódico/manual, com debounce e anti-flap), como adotar o
 * que a rede respondeu sem apagar pareamento nem trocar a TV
 * conhecida por outra, e os textos discretos do estado.
 * A varredura em si mora em devices/Scanner (Samsung, sub-rede
 * Wi-Fi) e na descoberta mDNS _googlecast._tcp da Activity;
 * aqui só entram decisões.
 */
public final class AutoDiscovery {
    private AutoDiscovery() {}

    /** Preferência do interruptor (avançado; ligado por padrão). */
    public static final String KEY_AUTO_SEARCH = "home_auto_search";

    /**
     * Intervalo mínimo entre buscas automáticas completas:
     * voltar ao Início em seguida não varre a rede de novo
     * (a sonda leve dos aparelhos salvos continua valendo).
     */
    public static final long MIN_AUTO_GAP_MS = 20_000;

    /** Re-busca completa periódica enquanto estiver no Início. */
    public static final long PERIODIC_MS = 60_000;

    /** Teto da janela "buscando" (mDNS + varredura Samsung). */
    public static final long SEARCH_WINDOW_MS = 12_000;

    /** Janela de escuta mDNS do Chromecast numa busca. */
    public static final long CAST_WINDOW_MS = 5_000;

    /** Rótulo único do botão de busca do Início. */
    public static final String BUTTON_LABEL = "🔍 Buscar aparelhos";
    /** Rótulo do mesmo botão durante a varredura (desabilitado). */
    public static final String BUTTON_SEARCHING_LABEL =
            "Buscando aparelhos na rede...";

    public enum Trigger { AUTO_ENTER, AUTO_PERIODIC, MANUAL }

    /**
     * Deve começar uma busca completa agora?
     * Manual (botão) força mesmo com o automático desligado e
     * sem esperar o debounce; automática exige interruptor
     * ligado, Início visível, app em primeiro plano e o
     * intervalo mínimo desde a última busca. Nunca duas ao
     * mesmo tempo.
     */
    public static boolean shouldSearch(Trigger trigger,
                                       boolean autoEnabled,
                                       boolean onHome,
                                       boolean foreground,
                                       boolean alreadySearching,
                                       long lastSearchStartMs,
                                       long nowMs) {
        if (alreadySearching || !foreground) return false;
        if (trigger == Trigger.MANUAL) return onHome;
        if (!autoEnabled || !onHome) return false;
        if (lastSearchStartMs <= 0) return true;
        long gap = trigger == Trigger.AUTO_PERIODIC
                ? PERIODIC_MS : MIN_AUTO_GAP_MS;
        return nowMs - lastSearchStartMs >= gap;
    }

    /**
     * Primeiro identificado: numa re-busca silenciosa
     * (periódica) mantém o anterior para o destaque/seletor
     * não trocar à toa por corrida de rede; busca ao abrir ou
     * manual re-identifica do zero.
     */
    public static DeviceHome.Device firstIdentifiedFor(
            Trigger trigger, DeviceHome.Device previous) {
        if (trigger == Trigger.AUTO_PERIODIC
                && previous != null
                && previous != DeviceHome.Device.NONE) {
            return previous;
        }
        return DeviceHome.Device.NONE;
    }

    // ------------------------------------------------ adoção TV

    public enum TvAdoption {
        /** Não é TV Samsung: ignora. */
        IGNORE_NOT_SAMSUNG,
        /** Nenhuma TV salva: adota a encontrada. */
        ADOPT_NEW,
        /** É a TV salva, no mesmo IP: só refresca dados. */
        KEEP_SAME_IP,
        /** É a TV conhecida em IP novo: atualiza mantendo token. */
        UPDATE_IP_SAME_TV,
        /** Outra TV Samsung: lista, mas não substitui a salva. */
        IGNORE_DIFFERENT_TV
    }

    /**
     * O que fazer com uma TV Samsung achada na varredura.
     * Identidade: MAC manda quando os dois lados têm MAC
     * (igual = mesma TV; diferente = outra TV, mesmo com o
     * mesmo modelo). Sem MAC comparável, modelo/nome iguais
     * contam como a TV conhecida (IP pode ter mudado no DHCP).
     * Sem nenhuma identidade salva, a achada vira a TV (não há
     * o que contradizer; o token guardado é migrado junto).
     */
    public static TvAdoption decideTv(boolean isSamsung,
                                      String savedIp,
                                      String savedMac,
                                      String savedModel,
                                      String foundIp,
                                      String foundMac,
                                      String foundModel,
                                      String foundName) {
        if (!isSamsung || foundIp == null) {
            return TvAdoption.IGNORE_NOT_SAMSUNG;
        }
        if (savedIp == null || savedIp.isEmpty()) {
            return TvAdoption.ADOPT_NEW;
        }
        if (savedIp.equals(foundIp)) {
            return TvAdoption.KEEP_SAME_IP;
        }
        String sm = normalizeMac(savedMac);
        String fm = normalizeMac(foundMac);
        if (sm != null && fm != null) {
            return sm.equals(fm)
                    ? TvAdoption.UPDATE_IP_SAME_TV
                    : TvAdoption.IGNORE_DIFFERENT_TV;
        }
        if (sameText(savedModel, foundModel)
                || sameText(savedModel, foundName)) {
            return TvAdoption.UPDATE_IP_SAME_TV;
        }
        boolean noIdentity = sm == null && isBlank(savedModel);
        return noIdentity
                ? TvAdoption.UPDATE_IP_SAME_TV
                : TvAdoption.IGNORE_DIFFERENT_TV;
    }

    // ------------------------------------------- adoção Chromecast

    public enum CastAdoption {
        IGNORE,
        ADOPT_NEW,
        KEEP_SAME_IP,
        /** Mesmo nome em IP novo: atualiza mantendo o pin. */
        UPDATE_IP_SAME_CAST,
        /** Outro Chromecast: lista, não substitui o salvo. */
        IGNORE_DIFFERENT_CAST
    }

    /**
     * O que fazer com um Chromecast achado via mDNS. Sem um
     * salvo, adota o primeiro. Com salvo, só o mesmo aparelho
     * (mesmo IP ou mesmo nome amigável) atualiza o cadastro;
     * outro Chromecast da casa não rouba o lugar sozinho.
     */
    public static CastAdoption decideCast(String savedIp,
                                          String savedName,
                                          String foundIp,
                                          String foundName) {
        if (foundIp == null || foundIp.isEmpty()) {
            return CastAdoption.IGNORE;
        }
        if (savedIp == null || savedIp.isEmpty()) {
            return CastAdoption.ADOPT_NEW;
        }
        if (savedIp.equals(foundIp)) {
            return CastAdoption.KEEP_SAME_IP;
        }
        if (sameText(savedName, foundName)) {
            return CastAdoption.UPDATE_IP_SAME_CAST;
        }
        return CastAdoption.IGNORE_DIFFERENT_CAST;
    }

    // --------------------------------------------------- textos

    /** Linha discreta de estado da busca no Início. */
    public static String statusText(boolean searching,
                                    boolean noWifi,
                                    List<String> foundLabels) {
        List<String> labels = foundLabels == null
                ? new ArrayList<>() : foundLabels;
        if (searching) {
            return labels.isEmpty()
                    ? "Buscando aparelhos na rede..."
                    : "Buscando aparelhos na rede... já achei: "
                            + joinLabels(labels);
        }
        if (noWifi) {
            return "Sem Wi-Fi: conecte o celular no mesmo Wi-Fi "
                    + "da TV e do Chromecast e toque em "
                    + "\"Buscar aparelhos\".";
        }
        if (labels.isEmpty()) {
            return "Nenhum aparelho encontrado na rede agora. "
                    + "Confira se estão ligados e no mesmo Wi-Fi "
                    + "e toque em \"Buscar aparelhos\" para "
                    + "tentar de novo.";
        }
        return "Na rede agora: " + joinLabels(labels);
    }

    /** Junta rótulos sem repetir, com teto para não poluir. */
    public static String joinLabels(List<String> labels) {
        List<String> unique = new ArrayList<>();
        if (labels != null) {
            for (String label : labels) {
                if (label != null && !label.trim().isEmpty()
                        && !unique.contains(label)) {
                    unique.add(label);
                }
            }
        }
        int max = 4;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(unique.size(), max); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(unique.get(i));
        }
        if (unique.size() > max) {
            sb.append(" · +").append(unique.size() - max);
        }
        return sb.toString();
    }

    /** Rótulo do interruptor nas configurações avançadas. */
    public static String toggleLabel(boolean enabled) {
        return "Buscar aparelhos automaticamente na tela "
                + "inicial: " + (enabled ? "ligado" : "desligado");
    }

    // -------------------------------------------------- helpers

    static String normalizeMac(String mac) {
        if (mac == null) return null;
        String m = mac.trim().toUpperCase(Locale.US)
                .replace('-', ':');
        return m.isEmpty() || "00:00:00:00:00:00".equals(m)
                ? null : m;
    }

    static boolean sameText(String a, String b) {
        return !isBlank(a) && !isBlank(b)
                && a.trim().equalsIgnoreCase(b.trim());
    }

    static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
