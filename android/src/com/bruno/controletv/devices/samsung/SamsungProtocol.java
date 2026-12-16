package com.bruno.controletv.devices.samsung;


import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Protocolo local das TVs Samsung Tizen + parsing tolerante do JSON da TV.
 * Lógica pura (sem Android) para poder testar na JVM.
 */
public final class SamsungProtocol {
    private SamsungProtocol() {}

    /** Nome fixo p/ sempre (v3.9.0): mudar o nome faz a TV
     * pedir autorização de novo. Ver Pairing. */
    public static final String CLIENT_NAME = Pairing.CLIENT_NAME;

    public static String remotePath(String token) {
        String name = Base64.getEncoder()
                .encodeToString(CLIENT_NAME.getBytes(StandardCharsets.UTF_8));
        // '=' do base64 vai cru, como nos exemplos conhecidos (wscat etc.):
        // alguns firmwares Samsung não decodificam %3D no nome do cliente.
        String path = "/api/v2/channels/samsung.remote.control?name="
                + urlEncode(name).replace("%3D", "=");
        if (token != null && !token.isEmpty()) path += "&token=" + urlEncode(token);
        return path;
    }

    static String urlEncode(String s) {
        StringBuilder sb = new StringBuilder();
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            int c = b & 0xff;
            boolean safe = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~';
            if (safe) sb.append((char) c);
            else sb.append('%').append(String.format("%02X", c));
        }
        return sb.toString();
    }

    public static String keyMessage(String key) {
        return keyMessage(key, "Click");
    }

    /**
     * Tecla com Cmd Click/Press/Release (v1.3). Press + espera + Release
     * simula segurar o botão físico — é o gesto que abre o menu
     * Excluir/Mover sobre um app baixado na tela Apps da TV.
     * Formato confirmado nas bibliotecas samsungtvws/samsungctl.
     */
    public static String keyMessage(String key, String cmd) {
        return "{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\""
             + cmd + "\",\"DataOfCmd\":\"" + key + "\",\"Option\":\"false\","
             + "\"TypeOfRemote\":\"SendRemoteKey\"}}";
    }

    /**
     * Texto digitado no celular para o campo focado na TV (busca da loja).
     * Formato do SDK Samsung Multiscreen: Cmd = texto em base64,
     * DataOfCmd = "base64", TypeOfRemote = SendInputString.
     */
    public static String inputStringMessage(String text) {
        String b64 = Base64.getEncoder()
                .encodeToString((text == null ? "" : text)
                        .getBytes(StandardCharsets.UTF_8));
        return "{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\""
             + b64 + "\",\"DataOfCmd\":\"base64\",\"Option\":\"false\","
             + "\"TypeOfRemote\":\"SendInputString\"}}";
    }

    /**
     * Fecha/submete o campo de texto depois do SendInputString (v1.6).
     * Sem ele, em alguns firmwares o texto fica "pendurado" no teclado
     * da TV e não entra na busca (relato + script de referência:
     * SendInputString seguido de SendInputEnd). Só funciona com o
     * teclado/campo aberto na TV (evento ms.remote.imeStart).
     */
    public static String inputEndMessage() {
        return "{\"method\":\"ms.remote.control\",\"params\":"
             + "{\"TypeOfRemote\":\"SendInputEnd\"}}";
    }

    /**
     * Mouse/ponteiro na TV (v3.11.0): a BU8000 emitiu
     * ms.remote.touchEnable/touchDisable no diagnóstico real.
     * Protocolo com evidência na comunidade (samsungctl
     * RemoteWebsocket.Mouse, openHAB Samsung TV binding):
     * method ms.remote.control, TypeOfRemote
     * ProcessMouseDevice, Cmd Move/LeftClick/RightClick e
     * Position {x, y, Time} no Move. Coordenadas tratadas
     * como deslocamento relativo do touchpad (como um mouse);
     * se o firmware ignorar, o modo Setas continua disponível
     * e o diagnóstico registra touchEnable/Disable recebidos.
     * Não há press/release de botão documentado: arrastar com
     * botão segurado não é prometido.
     */
    public static String mouseMoveMessage(int dx, int dy,
                                          long timeMs) {
        return "{\"method\":\"ms.remote.control\",\"params\":{"
             + "\"Cmd\":\"Move\",\"TypeOfRemote\":"
             + "\"ProcessMouseDevice\",\"Position\":{\"x\":"
             + dx + ",\"y\":" + dy + ",\"Time\":\""
             + timeMs + "\"}}}";
    }

    public static String mouseClickMessage(boolean left) {
        return "{\"method\":\"ms.remote.control\",\"params\":{"
             + "\"Cmd\":\"" + (left ? "LeftClick" : "RightClick")
             + "\",\"TypeOfRemote\":\"ProcessMouseDevice\"}}";
    }

    /** Evento touch da TV? (touchEnable/touchDisable) */
    public static boolean isTouchEvent(String event) {
        return "ms.remote.touchEnable".equals(event)
                || "ms.remote.touchDisable".equals(event);
    }

    private static String jsonEscape(String s) {
        return (s == null ? "" : s).replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }

    /**
     * Deep link via WebSocket (v1.6, experimental): ed.apps.launch com
     * action_type DEEP_LINK e metaTag — o caminho que samsungctl usa
     * para abrir conteúdo específico dentro de um app (meta_tag varia
     * por app: Netflix usa parâmetros, Amazon usa --deepLinkParameter).
     * Para o YouTube não há formato público confirmado; tentamos
     * "v=<videoId>" e a URL do vídeo como variantes rotuladas.
     */
    /**
     * Abrir aplicativo pelo WebSocket (ed.apps.launch,
     * padrão samsungctl): reserva quando o POST REST
     * /applications/<id> não abre (ex.: TVPLUS).
     */
    public static String appLaunchMessage(String appId) {
        return "{\"method\":\"ms.channel.emit\",\"params\":{"
             + "\"event\":\"ed.apps.launch\",\"to\":\"host\",\"data\":{"
             + "\"appId\":\"" + jsonEscape(appId) + "\","
             + "\"action_type\":\"NATIVE_LAUNCH\"}}}}";
    }

    public static String deepLinkLaunchMessage(String appId, String metaTag) {
        return "{\"method\":\"ms.channel.emit\",\"params\":{"
             + "\"event\":\"ed.apps.launch\",\"to\":\"host\",\"data\":{"
             + "\"appId\":\"" + jsonEscape(appId) + "\","
             + "\"action_type\":\"DEEP_LINK\","
             + "\"metaTag\":\"" + jsonEscape(metaTag) + "\"}}}";
    }

    /** Extrai o valor string de "campo":"valor" (primeira ocorrência). */
    public static String jsonString(String json, String field) {
        if (json == null) return null;
        String needle = "\"" + field + "\"";
        int i = json.indexOf(needle);
        while (i >= 0) {
            int colon = json.indexOf(':', i + needle.length());
            if (colon < 0) return null;
            int j = colon + 1;
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            if (j < json.length() && json.charAt(j) == '"') {
                StringBuilder sb = new StringBuilder();
                for (int k = j + 1; k < json.length(); k++) {
                    char c = json.charAt(k);
                    if (c == '\\' && k + 1 < json.length()) {
                        char n = json.charAt(++k);
                        switch (n) {
                            case 'n': sb.append('\n'); break;
                            case 't': sb.append('\t'); break;
                            case 'r': sb.append('\r'); break;
                            case 'u':
                                if (k + 4 < json.length()) {
                                    try {
                                        sb.append((char) Integer.parseInt(
                                                json.substring(k + 1, k + 5), 16));
                                    } catch (NumberFormatException badHex) {
                                        // Escape inválido vindo da TV não pode
                                        // derrubar o parsing (nem a conexão).
                                        sb.append('?');
                                    }
                                    k += 4;
                                }
                                break;
                            default: sb.append(n);
                        }
                    } else if (c == '"') {
                        return sb.toString();
                    } else {
                        sb.append(c);
                    }
                }
                return sb.toString();
            }
            i = json.indexOf(needle, i + needle.length());
        }
        return null;
    }

    /** Informações de GET http://<ip>:8001/api/v2/ */
    public static final class TvInfo {
        public String name;
        public String modelName;
        public String powerState;
        public String wifiMac;
        public String type;
        public boolean isSamsungTv;

        public String displayName() {
            if (name != null && !name.isEmpty()) return name;
            if (modelName != null && !modelName.isEmpty()) return modelName;
            return "TV Samsung";
        }
    }

    public static TvInfo parseTvInfo(String json) {
        if (json == null) return null;
        TvInfo info = new TvInfo();
        info.modelName = jsonString(json, "modelName");
        info.name = jsonString(json, "name");
        info.powerState = jsonString(json, "PowerState");
        if (info.powerState == null) info.powerState = jsonString(json, "powerState");
        info.wifiMac = jsonString(json, "wifiMac");
        if (info.wifiMac == null) info.wifiMac = jsonString(json, "mac");
        info.type = jsonString(json, "type");
        String all = json.toLowerCase();
        info.isSamsungTv = all.contains("samsung")
                || (info.modelName != null && json.contains("TokenAuthSupport"));
        if (!info.isSamsungTv && info.modelName == null && info.name == null) return null;
        return info;
    }

    /** Evento do canal de controle: ms.channel.connect / .unauthorized / outro. */
    public static String channelEvent(String json) {
        return jsonString(json, "event");
    }

    public static String channelToken(String json) {
        String token = jsonString(json, "token");
        if (token != null) return token;
        // Alguns firmwares mandam o token como número, sem aspas. Sem isto o
        // token nunca era guardado e a TV pedia autorização toda vez.
        if (json == null) return null;
        String needle = "\"token\"";
        int i = json.indexOf(needle);
        while (i >= 0) {
            int colon = json.indexOf(':', i + needle.length());
            if (colon < 0) return null;
            int j = colon + 1;
            while (j < json.length() && Character.isWhitespace(json.charAt(j))) j++;
            int k = j;
            while (k < json.length() && (Character.isDigit(json.charAt(k))
                    || json.charAt(k) == '-')) k++;
            if (k > j) return json.substring(j, k);
            i = json.indexOf(needle, i + needle.length());
        }
        return null;
    }
}
