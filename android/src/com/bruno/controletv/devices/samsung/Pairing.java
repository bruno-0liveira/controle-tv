package com.bruno.controletv.devices.samsung;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pareamento Samsung permanente (v3.9.0): a TV não deve
 * pedir autorização a cada conexão.
 *
 * Como a Samsung decide pedir de novo:
 * - O pedido aparece quando a conexão chega SEM token válido
 *   para aquele nome de cliente, ou quando o ajuste da TV
 *   "Notificação de acesso" está em "Sempre" (aí pede mesmo
 *   com token — só o ajuste na TV resolve; ver HELP_TEXT).
 * - O token é emitido por TV e por nome de cliente: se o
 *   nome muda entre conexões/versões, a TV trata como um
 *   aparelho novo e pede de novo. Por isso o nome é FIXO
 *   aqui ({@link #CLIENT_NAME}), desacoplado do nome
 *   visível do aplicativo — renomear o app nunca mais
 *   quebra o pareamento.
 *
 * Regras de persistência (lógica pura, testável na JVM):
 * - Token guardado por MAC (manda: sobrevive à troca de IP
 *   no DHCP) + espelho legado por IP. MAC sempre normalizado
 *   (maiúsculas, separador ":") — caixa diferente não pode
 *   esconder o token; a leitura ainda tenta a grafia antiga.
 * - Toda conexão lê MAC → IP → grafia antiga do MAC, nessa
 *   ordem, e regrava (backfill) nas chaves que faltarem:
 *   pareou uma vez, fica guardado dos dois jeitos.
 * - Token só é apagado quando a TV recusa explicitamente
 *   (ms.channel.unauthorized com token enviado) — e aí o
 *   app reconecta uma vez sem token para o novo pedido
 *   aparecer na hora. Falha de rede, troca de TV, troca de
 *   IP ou esquecer OUTRA TV nunca apagam token.
 */
public final class Pairing {
    private Pairing() {}

    /**
     * Nome do cliente que a TV vê — FIXO para sempre.
     * Não derive do nome visível do app: foi a renomeação
     * para CastControl (v3.6.0) que fez a TV pedir
     * autorização de novo na época.
     */
    public static final String CLIENT_NAME = "CastControl";

    /** De onde o token usado na conexão veio. */
    public enum Source { MAC, IP, LEGACY_MAC, NONE }

    public static final class Choice {
        public final String token;
        public final Source source;

        Choice(String token, Source source) {
            this.token = token;
            this.source = source;
        }

        public boolean hasToken() {
            return token != null && !token.isEmpty();
        }

        /** Rótulo p/ diagnóstico (sem o valor do token). */
        public String sourceLabel() {
            switch (source) {
                case MAC: return "MAC";
                case IP: return "IP";
                case LEGACY_MAC: return "MAC (grafia antiga)";
                default: return "nenhum";
            }
        }
    }

    /** MAC normalizado "AA:BB:CC:DD:EE:FF" ou null. */
    public static String normalizeMac(String mac) {
        if (mac == null) return null;
        String hex = mac.replaceAll("[^0-9A-Fa-f]", "");
        if (hex.length() != 12) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i += 2) {
            if (i > 0) sb.append(':');
            sb.append(hex.substring(i, i + 2)
                    .toUpperCase(Locale.ROOT));
        }
        return sb.toString();
    }

    /** Chave do token por MAC (normalizado), ou null. */
    public static String macKey(String mac) {
        String normalized = normalizeMac(mac);
        return normalized == null ? null
                : "token_mac_" + normalized;
    }

    /**
     * Chave antiga por MAC como ele veio (caixa/separador de
     * antes da normalização), só se for diferente da atual.
     */
    public static String legacyMacKey(String mac) {
        if (mac == null || mac.trim().isEmpty()) return null;
        String legacy = "token_mac_" + mac.trim();
        return legacy.equals(macKey(mac)) ? null : legacy;
    }

    /** Chave espelho legada por IP, ou null. */
    public static String ipKey(String ip) {
        return ip == null || ip.trim().isEmpty() ? null
                : "token_" + ip.trim();
    }

    /**
     * Escolhe o token da conexão: MAC manda (é a identidade
     * da TV), depois o espelho por IP, depois a grafia
     * antiga do MAC. Valores vazios contam como ausentes.
     */
    public static Choice choose(String macToken, String ipToken,
                                String legacyMacToken) {
        if (present(macToken)) {
            return new Choice(macToken, Source.MAC);
        }
        if (present(ipToken)) {
            return new Choice(ipToken, Source.IP);
        }
        if (present(legacyMacToken)) {
            return new Choice(legacyMacToken, Source.LEGACY_MAC);
        }
        return new Choice(null, Source.NONE);
    }

    private static boolean present(String value) {
        return value != null && !value.isEmpty();
    }

    /**
     * Chaves onde um token (novo ou reaproveitado) deve ficar
     * guardado para ESTA TV: MAC normalizado + espelho por
     * IP. Outra TV tem outras chaves — nada é roubado.
     */
    public static List<String> writeKeys(String mac, String ip) {
        List<String> keys = new ArrayList<>();
        String macKey = macKey(mac);
        if (macKey != null) keys.add(macKey);
        String ipKey = ipKey(ip);
        if (ipKey != null) keys.add(ipKey);
        return keys;
    }

    /** O que fazer quando a TV manda ms.channel.unauthorized. */
    public enum UnauthorizedAction {
        /** Token recusado: apagar só o desta TV e reparear já. */
        DELETE_AND_REPAIR,
        /** Sem token (pedido negado): não apagar nem repetir. */
        KEEP_AND_WAIT
    }

    /**
     * Só apaga token quando ele foi enviado e a TV recusou
     * mesmo assim (expirou/foi revogado na TV) — e só
     * repareia automaticamente uma vez por tentativa manual,
     * para nunca virar loop de pedidos na tela da TV.
     */
    public static UnauthorizedAction onUnauthorized(
            boolean sentToken, boolean alreadyRetried) {
        return sentToken && !alreadyRetried
                ? UnauthorizedAction.DELETE_AND_REPAIR
                : UnauthorizedAction.KEEP_AND_WAIT;
    }

    /**
     * Ajuda em pt-BR (Configurações → Aparelhos e rede):
     * autorizar uma única vez na TV, inclusive Wake-on-LAN.
     * O nome dos menus varia por modelo/firmware — o texto
     * diz isso em vez de prometer um caminho exato.
     */
    public static final String HELP_TITLE =
            "Autorização permanente na TV (pedir uma vez só)";

    public static final String HELP_TEXT =
            "Se a TV pede permissão toda vez que o CastControl"
            + " conecta, quase sempre é um ajuste dela:\n\n"
            + "1. Na TV: Configurações → Geral → Gerenciador de"
            + " dispositivos externos → Gerenciador de conexão"
            + " de dispositivos → Notificação de acesso:"
            + " escolha \"Primeira vez apenas\" (ou desligue a"
            + " notificação, conforme o modelo). Se estiver em"
            + " \"Sempre\", a TV pede em toda conexão, mesmo já"
            + " autorizado.\n"
            + "2. Na mesma tela, mantenha o CastControl na lista"
            + " de dispositivos permitidos (não apague ele de"
            + " lá; apagar faz a TV pedir de novo).\n"
            + "3. Para ligar a TV pelo aplicativo"
            + " (Wake-on-LAN): Configurações → Geral → Rede →"
            + " Configurações de rede especialista → ative"
            + " \"Ligar com dispositivo móvel\".\n\n"
            + "Depois disso, aceite o pedido uma última vez:"
            + " o CastControl guarda a autorização (token) por"
            + " TV e reutiliza em toda conexão — inclusive"
            + " depois de ligar pelo Wake-on-LAN. O nome dos"
            + " menus pode variar um pouco por modelo e"
            + " firmware.";
}
