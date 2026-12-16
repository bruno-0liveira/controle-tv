package com.bruno.controletv.domain;

/**
 * Resumo dos aparelhos/contexto em texto (tela Sobre,
 * compartilhar versão, diagnóstico). Extraído da MainActivity
 * na v3.6.0 sem mudar o texto: a Activity coleta o estado
 * (aparelho selecionado, IPs, conexões, celular) e esta classe
 * só monta as linhas.
 *
 * Lógica pura, testável na JVM.
 */
public final class DeviceSummary {
    private DeviceSummary() {}

    /**
     * Monta o resumo. {@code phoneApps} é o texto da lista de
     * apps de streaming detectados no celular (ex.: "[Netflix]").
     */
    public static String text(boolean castSelected,
                              String tvIp, String tvModel,
                              boolean tvConnected,
                              String castIp, String castName,
                              boolean castConnected,
                              String manufacturer, String model,
                              String androidRelease,
                              String phoneApps) {
        return "Aparelho selecionado: "
                + (castSelected ? "Chromecast" : "TV Samsung") + "\n"
                + "TV Samsung: " + (tvIp == null ? "não salva"
                        : (tvModel != null ? tvModel : "TV") + " · "
                                + tvIp + (tvConnected
                                        ? " · conectada" : ""))
                + "\nChromecast: " + (castIp == null
                        ? "não encontrado ainda"
                        : (castName != null ? castName : "Chromecast")
                                + " · " + castIp
                                + (castConnected
                                        ? " · conectado" : ""))
                + "\nCelular: " + manufacturer + " " + model
                + ", Android " + androidRelease
                + "\nApps de streaming no celular: " + phoneApps;
    }

    /**
     * Linha de estado do Chromecast (tela Gerenciar apps).
     * {@code receiverDescribe} é a descrição do receptor quando
     * conectado; null = salvo, mas sem sessão agora.
     */
    public static String castStatusLine(String castIp,
                                        String castName,
                                        String receiverDescribe) {
        if (castIp == null) {
            return "Chromecast: nenhum salvo ainda (procure em Início).";
        }
        String name = castName != null ? castName : "Chromecast";
        if (receiverDescribe != null) {
            return "Chromecast \"" + name + "\": "
                    + receiverDescribe + ".";
        }
        return "Chromecast \"" + name + "\": salvo, conectando quando "
                + "precisar.";
    }
}
