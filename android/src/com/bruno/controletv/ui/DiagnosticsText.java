package com.bruno.controletv.ui;

import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.domain.AppVersion;
import com.bruno.controletv.domain.Format;

/**
 * Texto do diagnóstico compartilhável (tela Diagnóstico).
 * Extraído da MainActivity na v3.6.0 sem mudar o conteúdo: a
 * Activity coleta o estado da sessão num {@link State} e esta
 * classe só monta o texto, com IPs mascarados e sem token,
 * chave nem ids de sessão.
 *
 * Lógica pura, testável na JVM.
 */
public final class DiagnosticsText {
    private DiagnosticsText() {}

    /** Estado coletado pela Activity para montar o texto. */
    public static final class State {
        public String manufacturer;
        public String model;
        public String androidRelease;
        public int apiLevel;
        public String tvIp;
        public String tvModel;
        public boolean tvMacSaved;
        public boolean wsPaired;
        public boolean wsConnecting;
        public boolean tokenSaved;
        /** v3.9.0: fonte do token (MAC/IP/nenhum), sem valor. */
        public String tokenSource;
        public String clientName;
        public String pairingOutcome;
        /** v3.9.0: Tocando na TV (app/fonte/comando). */
        public String tvNowPlaying;
        public String castName;
        public String castIp;
        public boolean castConnected;
        public boolean tvUnreachable;
        /** Null = apps do celular ainda não verificados. */
        public String phoneApps;
        public boolean castSelected;
        /** v3.8.0: lista de aparelhos salvos (sem IP/MAC). */
        public String devicesSummary;
        /** Null = nada tocando no Chromecast. */
        public String castMediaSummary;
        public int tvAppsCount;
        public boolean tvAppsFullList;
        /** Null = sem relatório de falha guardado. */
        public String crashReport;
        public String logSnapshot;
    }

    public static String build(State s) {
        StringBuilder sb = new StringBuilder();
        sb.append(AppInfo.NAME).append(' ').append(AppVersion.label())
          .append(" · entrega ").append(AppVersion.BUILD_DATE)
          .append(" — diagnóstico\n");
        sb.append("Aparelho: ").append(s.manufacturer).append(' ')
          .append(s.model)
          .append(", Android ").append(s.androidRelease)
          .append(" (API ").append(s.apiLevel).append(")\n");
        // v1.8: estado de cada aparelho separado — "pareado=false"
        // sozinho parecia pareamento perdido quando o Bruno estava
        // usando o Chromecast; é só a Samsung não conectada agora.
        sb.append("TV Samsung: ip=").append(Format.maskIp(s.tvIp))
          .append(" modelo=").append(s.tvModel)
          .append(" mac=").append(s.tvMacSaved
                  ? "**:**:**:**:**:**" : null).append('\n');
        sb.append("  conexão Samsung agora: pareado=")
          .append(s.wsPaired)
          .append(" conectando=").append(s.wsConnecting)
          .append(" (pareamento guardado=").append(s.tokenSaved)
          .append("; pareado=false = só não está conectada agora, "
                  + "o pareamento não se perdeu)\n");
        sb.append("  pareamento: token salvo=")
          .append(s.tokenSaved)
          .append(" fonte=").append(s.tokenSource)
          .append(" cliente=").append(s.clientName)
          .append(" última conexão=")
          .append(s.pairingOutcome).append('\n');
        if (s.tvNowPlaying != null) {
            sb.append("  ").append(s.tvNowPlaying).append('\n');
        }
        sb.append("Chromecast: ").append(s.castName)
          .append(" ip=").append(Format.maskIp(s.castIp))
          .append(" conectado=").append(s.castConnected)
          .append('\n');
        sb.append("TV Samsung não respondeu (desligada?): ")
          .append(s.tvUnreachable).append('\n');
        sb.append("Apps de streaming no celular: ")
          .append(s.phoneApps == null ? "não verificado ainda"
                  : s.phoneApps)
          .append('\n');
        sb.append("Aparelho selecionado: ")
                .append(s.castSelected ? "Chromecast" : "TV Samsung")
                .append(" (contexto: ")
                .append(s.castSelected
                        ? "aplicativos abrem no celular p/ transmitir"
                        : "aplicativos abrem na televisão")
          .append(")\n");
        if (s.devicesSummary != null) {
            sb.append("Aparelhos salvos: ")
              .append(s.devicesSummary).append('\n');
        }
        if (s.castMediaSummary != null) {
            sb.append("Mídia no Chromecast: ")
              .append(s.castMediaSummary).append('\n');
        }
        sb.append("Apps mapeados: ").append(s.tvAppsCount)
          .append(s.tvAppsFullList ? " (lista completa da TV)"
                                 : " (parcial, via catálogo)")
          .append("\n\n");
        if (s.crashReport != null) {
            sb.append("=== RELATÓRIO DA ÚLTIMA FALHA ===\n")
              .append(s.crashReport).append("\n\n");
        }
        sb.append("=== REGISTRO ===\n").append(s.logSnapshot);
        return sb.toString();
    }
}
