import com.bruno.controletv.ads.AdGuard;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.domain.AutoDiscovery;
import com.bruno.controletv.domain.AppVersion;
import com.bruno.controletv.domain.DeviceSummary;
import com.bruno.controletv.domain.Format;
import com.bruno.controletv.domain.Cinema;
import com.bruno.controletv.domain.ContextUi;
import com.bruno.controletv.domain.UsageHistory;
import com.bruno.controletv.domain.Routines;
import com.bruno.controletv.catalog.ContinueWatching;
import com.bruno.controletv.profile.ProfileNews;
import com.bruno.controletv.ui.LayoutGrid;
import com.bruno.controletv.ui.TouchpadGestures;
import com.bruno.controletv.ui.ScrollState;
import com.bruno.controletv.domain.Settings;
import com.bruno.controletv.theme.Theme;
import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.catalog.Favorites;
import com.bruno.controletv.catalog.PlaybackQueue;
import com.bruno.controletv.catalog.TvPlus;
import com.bruno.controletv.domain.DeviceHome;
import com.bruno.controletv.domain.DeviceList;
import com.bruno.controletv.domain.UserName;
import com.bruno.controletv.profile.DeclaredPrefs;
import com.bruno.controletv.update.UpdateManifest;
import com.bruno.controletv.ui.DiagnosticsText;
import com.bruno.controletv.update.UpdatePolicy;
import com.bruno.controletv.update.UpdateText;
import com.bruno.controletv.voice.VoiceErrorText;
import com.bruno.controletv.profile.Profile;
import com.bruno.controletv.profile.Recommender;
import com.bruno.controletv.devices.cast.CastProtocol;
import com.bruno.controletv.catalog.ContentSearch;
import com.bruno.controletv.devices.cast.ChromecastClient;
import com.bruno.controletv.domain.DeviceContext;
import com.bruno.controletv.domain.PhoneApps;
import com.bruno.controletv.devices.cast.PlaybackProgress;
import com.bruno.controletv.profile.VideoHistory;
import com.bruno.controletv.data.Diag;
import com.bruno.controletv.data.NetUtil;
import com.bruno.controletv.data.PrefsMigration;
import com.bruno.controletv.domain.LaunchQueue;
import com.bruno.controletv.domain.ReconnectPolicy;
import com.bruno.controletv.domain.RetryPolicy;
import com.bruno.controletv.devices.samsung.OptimizeTv;
import com.bruno.controletv.devices.samsung.OrganizeTv;
import com.bruno.controletv.devices.samsung.Pairing;
import com.bruno.controletv.devices.samsung.SamsungProtocol;
import com.bruno.controletv.devices.samsung.TvNowPlaying;
import com.bruno.controletv.data.Reminders;
import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.voice.VoiceCommands;
import com.bruno.controletv.voice.VoiceUiState;
import com.bruno.controletv.catalog.YouTubePlay;
import com.bruno.controletv.devices.samsung.WsFrames;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Testes da lógica pura na JVM: java TestMain (sem framework). */
public class TestMain {
    private static int checks = 0;

    private static void check(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError("FALHOU: " + what);
    }

    public static void main(String[] args) throws Exception {
        // --- NetUtil: IPs e sub-redes
        check(NetUtil.isValidIp("192.168.0.15"), "IP válido");
        check(!NetUtil.isValidIp("192.168.0.300"), "IP inválido (300)");
        check(!NetUtil.isValidIp("tv.local"), "hostname não é IP");
        check(NetUtil.longToIp(NetUtil.ipToLong("10.0.0.7")).equals("10.0.0.7"), "ida e volta IP");
        check(NetUtil.prefixFromNetmask(0xffffff00L) == 24, "máscara /24");
        check(NetUtil.prefixFromNetmask(0xffff0000L) == 16, "máscara /16");
        check(NetUtil.maskFromPrefix(24) == 0xffffff00L, "prefixo 24 -> máscara");

        List<String> t24 = NetUtil.scanTargets("192.168.0.10", 24);
        check(t24.size() == 253, "/24 tem 253 alvos (sem rede/broadcast/celular): " + t24.size());
        check(t24.contains("192.168.0.1") && t24.contains("192.168.0.254"), "/24 extremos");
        check(!t24.contains("192.168.0.10") && !t24.contains("192.168.0.0")
                && !t24.contains("192.168.0.255"), "/24 exclusões");

        List<String> t16 = NetUtil.scanTargets("192.168.5.10", 16);
        check(t16.size() == 253 && t16.contains("192.168.5.200"),
                "rede /16 varre só o /24 do celular");

        List<String> t25 = NetUtil.scanTargets("192.168.0.200", 25);
        check(t25.size() == 125 && t25.contains("192.168.0.129")
                && !t25.contains("192.168.0.10"), "/25 metade de cima");

        check(NetUtil.directedBroadcast("192.168.0.10", 24).equals("192.168.0.255"),
                "broadcast dirigido /24");
        check(NetUtil.directedBroadcast("192.168.0.200", 25).equals("192.168.0.255"),
                "broadcast dirigido /25");

        // --- Wake-on-LAN
        byte[] pkt = NetUtil.wolPacket("AA:BB:CC:DD:EE:FF");
        check(pkt.length == 102, "pacote WoL tem 102 bytes");
        boolean head = true;
        for (int i = 0; i < 6; i++) head &= pkt[i] == (byte) 0xff;
        check(head, "pacote WoL começa com 6x FF");
        check(pkt[6] == (byte) 0xAA && pkt[11] == (byte) 0xFF
                && pkt[96] == (byte) 0xAA && pkt[101] == (byte) 0xFF,
                "MAC repetido no pacote WoL");
        check(NetUtil.isValidMac("aa-bb-cc-dd-ee-ff"), "MAC com hífen");
        check(!NetUtil.isValidMac("AA:BB:CC"), "MAC curto inválido");

        // --- Frames WebSocket: codificar (cliente, mascarado) e decodificar
        byte[] mask = {1, 2, 3, 4};
        byte[] payload = "oi".getBytes(StandardCharsets.UTF_8);
        byte[] frame = WsFrames.encodeClientFrame(WsFrames.OP_TEXT, payload, mask);
        check((frame[0] & 0xff) == 0x81, "frame texto FIN+opcode");
        check((frame[1] & 0xff) == 0x82, "frame mascarado len 2");
        WsFrames.Frame decoded = WsFrames.readFrame(new ByteArrayInputStream(frame));
        check(decoded.fin && decoded.opcode == WsFrames.OP_TEXT, "frame decodificado opcode");
        check(new String(decoded.payload, StandardCharsets.UTF_8).equals("oi"),
                "frame decodificado payload (desmascarado)");

        byte[] big = new byte[300];
        for (int i = 0; i < big.length; i++) big[i] = (byte) (i % 251);
        byte[] bigFrame = WsFrames.encodeClientFrame(WsFrames.OP_TEXT, big, mask);
        check((bigFrame[1] & 0x7f) == 126, "frame 300 bytes usa len 16-bit");
        WsFrames.Frame bigDecoded = WsFrames.readFrame(new ByteArrayInputStream(bigFrame));
        check(bigDecoded.payload.length == 300 && bigDecoded.payload[299] == big[299],
                "frame grande ida e volta");

        // Frame de servidor sem máscara (como a TV manda), ping
        byte[] ping = {(byte) 0x89, 0x02, 'h', 'i'};
        WsFrames.Frame pingDecoded = WsFrames.readFrame(new ByteArrayInputStream(ping));
        check(pingDecoded.opcode == WsFrames.OP_PING
                && new String(pingDecoded.payload, StandardCharsets.UTF_8).equals("hi"),
                "ping do servidor");

        // --- Protocolo Samsung
        check(SamsungProtocol.keyMessage("KEY_VOLUP").equals(
                "{\"method\":\"ms.remote.control\",\"params\":{\"Cmd\":\"Click\","
                + "\"DataOfCmd\":\"KEY_VOLUP\",\"Option\":\"false\","
                + "\"TypeOfRemote\":\"SendRemoteKey\"}}"), "JSON da tecla");

        String path = SamsungProtocol.remotePath(null);
        check(path.startsWith("/api/v2/channels/samsung.remote.control?name="),
                "caminho do canal sem token");
        check(!path.contains("token="), "sem token quando não pareado");
        check(SamsungProtocol.remotePath("12345678").endsWith("&token=12345678"),
                "caminho do canal com token");
        // "CastControl" em base64 = Q2FzdENvbnRyb2w= ('=' cru,
        // como nos exemplos conhecidos; firmware Samsung pode não decodificar %3D)
        check(path.contains("Q2FzdENvbnRyb2w="), "nome do cliente em base64 com = cru");

        String tvJson = "{\"device\":{\"type\":\"Samsung SmartTV\",\"modelName\":\"UN65CU7700\","
                + "\"name\":\"TV da Sala\",\"PowerState\":\"on\",\"wifiMac\":\"AA:BB:CC:DD:EE:FF\","
                + "\"TokenAuthSupport\":\"true\"},\"id\":\"uuid\",\"name\":\"TV da Sala\","
                + "\"type\":\"Samsung SmartTV\",\"version\":\"2.0\"}";
        SamsungProtocol.TvInfo info = SamsungProtocol.parseTvInfo(tvJson);
        check(info != null && info.isSamsungTv, "JSON da TV reconhecido como Samsung");
        check("UN65CU7700".equals(info.modelName), "modelo extraído");
        check("TV da Sala".equals(info.displayName()), "nome extraído");
        check("on".equals(info.powerState), "PowerState extraído");
        check("AA:BB:CC:DD:EE:FF".equals(info.wifiMac), "wifiMac extraído");

        check(SamsungProtocol.parseTvInfo("{\"hello\":\"world\"}") == null,
                "JSON que não é TV retorna null");
        check(SamsungProtocol.parseTvInfo(null) == null, "JSON nulo retorna null");

        String connect = "{\"event\":\"ms.channel.connect\",\"data\":{\"token\":\"87654321\"}}";
        check("ms.channel.connect".equals(SamsungProtocol.channelEvent(connect)),
                "evento de conexão");
        check("87654321".equals(SamsungProtocol.channelToken(connect)), "token extraído");
        check("ms.channel.unauthorized".equals(SamsungProtocol.channelEvent(
                "{\"event\":\"ms.channel.unauthorized\"}")), "evento não autorizado");

        // --- v1.1: token numérico (firmware que manda sem aspas)
        check("12345678".equals(SamsungProtocol.channelToken(
                "{\"event\":\"ms.channel.connect\",\"data\":{\"token\":12345678}}")),
                "token numérico extraído");
        check(SamsungProtocol.channelToken("{\"event\":\"ms.channel.connect\"}") == null,
                "sem token retorna null");

        // --- v1.1: escape unicode inválido não derruba o parsing
        check("TV ?".equals(SamsungProtocol.jsonString(
                "{\"name\":\"TV \\uZZZZ\"}", "name")), "unicode inválido vira ?");
        check("TV é".equals(SamsungProtocol.jsonString(
                "{\"name\":\"TV \\u00e9\"}", "name")), "unicode válido decodificado");

        // --- v1.1: frame com tamanho de 64 bits negativo é rejeitado limpo
        byte[] evil = {(byte) 0x81, 0x7f,
                (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff,
                (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff};
        boolean rejected = false;
        try {
            WsFrames.readFrame(new ByteArrayInputStream(evil));
        } catch (java.io.IOException expected) {
            rejected = true;
        }
        check(rejected, "frame com tamanho negativo rejeitado com IOException");

        // --- v1.1: política de reconexão (limitada, com backoff, sem loop)
        check(!RetryPolicy.shouldAutoRetry(false, 0),
                "primeira falha não reconecta sozinha (sem loop)");
        check(RetryPolicy.shouldAutoRetry(true, 0), "queda após parear reconecta");
        check(RetryPolicy.delayForAttempt(0) == 2000
                && RetryPolicy.delayForAttempt(1) == 5000
                && RetryPolicy.delayForAttempt(2) == 10000, "backoff 2s/5s/10s");
        check(RetryPolicy.delayForAttempt(3) == -1
                && !RetryPolicy.shouldAutoRetry(true, 3), "para após 3 tentativas");

        // --- v1.1: diagnóstico (anel limitado, nunca lança)
        Diag.clear();
        Diag.log("teste", "linha um");
        Diag.logError("teste", "falhou", new IllegalStateException("boom"));
        String snap = Diag.snapshot();
        check(snap.contains("[teste] linha um"), "diag registra linha");
        check(snap.contains("IllegalStateException: boom"), "diag registra exceção");
        for (int i = 0; i < 500; i++) Diag.log("teste", "spam " + i);
        check(Diag.size() <= 400, "diag é limitado a 400 linhas: " + Diag.size());
        check(!Diag.snapshot().contains("linha um"), "diag descarta linhas velhas");
        Diag.clear();
        check(Diag.snapshot().contains("sem registros"), "diag vazio");


        // --- v1.2: mapeamento de apps instalados
        check(TvApps.installedAppsRequest().equals(
                "{\"method\":\"ms.channel.emit\",\"params\":"
                + "{\"event\":\"ed.installedApp.get\",\"to\":\"host\"}}"),
                "JSON do pedido ed.installedApp.get");

        // Formato principal: data.data[] com appId/name/icon/is_lock/app_type
        String appsJson = "{\"event\":\"ed.installedApp.get\",\"data\":{\"data\":["
                + "{\"appId\":\"3201907018807\",\"name\":\"Netflix\","
                + "\"icon\":\"/opt/share/.../netflix.png\",\"is_lock\":0,\"app_type\":2},"
                + "{\"appId\":\"3201908019022\",\"name\":\"Globoplay\","
                + "\"icon\":\"/opt/share/.../globo.png\",\"is_lock\":1,\"app_type\":2},"
                + "{\"appId\":\"111299001912\",\"name\":\"YouTube\",\"is_lock\":0,"
                + "\"app_type\":2,\"running\":true,\"visible\":true}"
                + "]}}";
        List<TvApps.TvApp> apps = TvApps.parseInstalledApps(appsJson);
        check(apps.size() == 3, "lista completa: 3 apps, veio " + apps.size());
        check("Globoplay".equals(apps.get(0).name), "ordenado por nome (Globoplay 1º)");
        check(Boolean.TRUE.equals(apps.get(0).locked), "is_lock=1 vira bloqueado");
        check("Netflix".equals(apps.get(1).name)
                && "3201907018807".equals(apps.get(1).appId), "Netflix com appId");
        check(Boolean.TRUE.equals(apps.get(2).running), "running=true preservado");
        check(!apps.get(1).fromCatalog, "lista da TV não é catálogo");

        // Formato alternativo: data[] direto, appId numérico, sem nome
        String altJson = "{\"event\":\"ed.installedApp.get\",\"data\":["
                + "{\"appId\":3201606009684,\"name\":\"Spotify\"},"
                + "{\"appId\":\"3201512006963\"},"
                + "{\"name\":\"Sem ID, ignora\"},"
                + "{\"appId\":\"3201606009684\",\"name\":\"Spotify de novo\"}"
                + "]}";
        List<TvApps.TvApp> alt = TvApps.parseInstalledApps(altJson);
        check(alt.size() == 2, "formato alternativo + dedupe + sem-ID fora: " + alt.size());
        check(alt.stream().anyMatch(a -> "3201606009684".equals(a.appId)
                && "Spotify".equals(a.name)), "appId numérico extraído");
        check(alt.stream().anyMatch(a -> "3201512006963".equals(a.appId)
                && "3201512006963".equals(a.displayName())),
                "sem nome mostra o appId");

        // Formato com applications[] e escapes no nome
        String appsField = "{\"data\":{\"applications\":["
                + "{\"appId\":\"1\",\"name\":\"TV \\u00e9 Legal\"}]}}";
        check(TvApps.parseInstalledApps(appsField).size() == 1
                && "TV é Legal".equals(TvApps.parseInstalledApps(appsField).get(0).name),
                "applications[] + unicode no nome");

        check(TvApps.parseInstalledApps(null).isEmpty(), "lista nula -> vazia");
        check(TvApps.parseInstalledApps("{}").isEmpty(), "lista vazia -> vazia");
        check(TvApps.parseInstalledApps("lixo {{{").isEmpty(),
                "lixo não derruba o parsing");
        check(TvApps.parseInstalledApps(
                "{\"event\":\"ed.installedApp.get\",\"data\":{\"data\":[]}}").isEmpty(),
                "data.data vazio -> vazia");

        // Catálogo reserva: IDs conhecidos e sondagem REST
        List<TvApps.TvApp> catalog = TvApps.catalog();
        check(catalog.size() >= 20, "catálogo tem 20+ candidatos: " + catalog.size());
        check(catalog.stream().anyMatch(a -> "Globoplay".equals(a.name)
                && "3201908019022".equals(a.appId)), "catálogo tem Globoplay");
        check(catalog.stream().allMatch(a -> a.fromCatalog),
                "catálogo marcado como catálogo");

        TvApps.TvApp probeOk = TvApps.parseCatalogProbe("Netflix", "3201907018807",
                200, "{\"id\":\"3201907018807\",\"name\":\"Netflix\","
                + "\"running\":false,\"visible\":true}");
        check(probeOk != null && "Netflix".equals(probeOk.name)
                && Boolean.FALSE.equals(probeOk.running)
                && Boolean.TRUE.equals(probeOk.visible),
                "sondagem 200 com nome = instalado");
        check(TvApps.parseCatalogProbe("Netflix", "3201907018807", 404,
                "{\"error\":\"not found\"}") == null, "sondagem 404 = não instalado");
        check(TvApps.parseCatalogProbe("Netflix", "3201907018807", -1, null) == null,
                "sondagem sem rede = não confirmado");
        check(TvApps.parseCatalogProbe("X", "1", 200, "{}") == null,
                "sondagem 200 vazio não confirma");
        check(TvApps.parseCatalogProbe("X", "1", 200,
                "{\"visible\":false}") == null,
                "sondagem só visible:false não confirma");
        TvApps.TvApp probeVisible = TvApps.parseCatalogProbe("Plex", "3201512006963",
                200, "{\"visible\":true,\"running\":true}");
        check(probeVisible != null && "Plex".equals(probeVisible.name)
                && Boolean.TRUE.equals(probeVisible.running),
                "sondagem visible:true confirma com nome do catálogo");

        // Fusão do catálogo: dois IDs do mesmo app -> um só
        List<TvApps.TvApp> merged = TvApps.mergeCatalogResults(java.util.Arrays.asList(
                TvApps.parseCatalogProbe("Prime Video", "3201512006785", 200,
                        "{\"name\":\"Prime Video\",\"visible\":true}"),
                TvApps.parseCatalogProbe("Prime Video", "3201910019365", 200,
                        "{\"name\":\"Prime Video\",\"visible\":true}"),
                TvApps.parseCatalogProbe("Netflix", "3201907018807", 200,
                        "{\"name\":\"Netflix\",\"visible\":true}"),
                null));
        check(merged.size() == 2, "catálogo funde IDs duplicados: " + merged.size());

        // Filtro de busca sem acento/caixa
        check(TvApps.filter(apps, "globo").size() == 1, "filtro por nome parcial");
        check(TvApps.filter(apps, "NETFLIX").size() == 1, "filtro ignora caixa");
        check(TvApps.filter(apps, "111299").size() == 1, "filtro por appId");
        check(TvApps.filter(apps, "").size() == 3, "filtro vazio mostra tudo");
        check(TvApps.filter(apps, "xyz").isEmpty(), "filtro sem resultado");

        // Exportação compartilhável
        String export = TvApps.exportText(apps, true, "BU8000 65");
        check(export.contains("Lista completa") && export.contains("3 app(s)"),
                "exportação diz completa + contagem");
        check(export.contains("Netflix — 3201907018807"), "exportação nome — appId");
        check(export.contains("aberto agora"), "exportação marca app aberto");
        check(TvApps.exportText(merged, false, null).contains("Lista parcial"),
                "exportação parcial rotulada");


        // v1.3: Press/Release (segurar OK/Voltar) e SendInputString
        String press = SamsungProtocol.keyMessage("KEY_ENTER", "Press");
        check(press.contains("\"Cmd\":\"Press\"")
                && press.contains("\"DataOfCmd\":\"KEY_ENTER\"")
                && press.contains("SendRemoteKey"), "Press KEY_ENTER");
        check(SamsungProtocol.keyMessage("KEY_RETURN", "Release")
                .contains("\"Cmd\":\"Release\""), "Release KEY_RETURN");
        check(SamsungProtocol.keyMessage("KEY_HOME")
                .contains("\"Cmd\":\"Click\""), "Click continua padrão");
        String input = SamsungProtocol.inputStringMessage("globoplay çã");
        check(input.contains("SendInputString")
                && input.contains("\"DataOfCmd\":\"base64\""),
                "SendInputString formato");
        String b64 = SamsungProtocol.jsonString(input, "Cmd");
        check("globoplay çã".equals(new String(
                java.util.Base64.getDecoder().decode(b64),
                java.nio.charset.StandardCharsets.UTF_8)),
                "SendInputString base64 decodifica o texto");

        // v1.3: fechar apps — quem fica, quem fecha, conferência
        TvApps.TvApp nf = new TvApps.TvApp("3201907018807", "Netflix");
        nf.running = true; nf.visible = true;
        TvApps.TvApp yt = new TvApps.TvApp("111299001912", "YouTube");
        yt.running = true; yt.visible = false;
        TvApps.TvApp mx = new TvApps.TvApp("3202301029760", "Max");
        mx.running = true;
        TvApps.TvApp idle = new TvApps.TvApp("3201910019365", "Prime Video");
        idle.running = false;
        java.util.List<TvApps.TvApp> all =
                java.util.Arrays.asList(nf, yt, mx, idle);
        check(TvApps.runningApps(all).size() == 3, "3 apps abertos");
        check(TvApps.foregroundApp(all) == nf, "visível é a Netflix");
        check(TvApps.chooseKeep(all) == nf, "manter = visível");
        check(TvApps.appsToClose(all, nf.appId).size() == 2
                && !TvApps.appsToClose(all, nf.appId).contains(nf),
                "fecha os outros 2, mantém Netflix");
        check(TvApps.appsToClose(all, null).size() == 3, "fechar todos os abertos");
        nf.visible = null;
        check(TvApps.chooseKeep(all) == nf,
                "sem visível, manter = Netflix aberta");
        yt.visible = true;
        check(TvApps.chooseKeep(all) == yt, "visível ganha da Netflix");
        check(TvApps.isClosed(TvApps.parseAppStatus("1", 200,
                "{\"running\":false,\"visible\":false}")) == Boolean.TRUE,
                "conferido fechado");
        check(TvApps.isClosed(TvApps.parseAppStatus("1", 200,
                "{\"running\":true}")) == Boolean.FALSE,
                "continua aberto");
        check(TvApps.isClosed(TvApps.parseAppStatus("1", 200, "{}")) == null,
                "sem estado = não deu pra saber");
        check(TvApps.parseAppStatus("1", 404, "{}") == null,
                "status 404 = sem conferência");
        check(TvApps.catalog().stream()
                .filter(a -> "Prime Video".equals(a.name))
                .findFirst().get().appId.equals("3201910019365"),
                "Prime Video: ID confirmado na BU8000 vem primeiro");

        // v1.4: atalhos/IDs confirmados e catálogo de instalação limpo
        check("3201907018807".equals(TvApps.NETFLIX_ID)
                && "111299001912".equals(TvApps.YOUTUBE_ID)
                && "3202301029760".equals(TvApps.HBO_MAX_ID)
                && "3201910019365".equals(TvApps.PRIME_VIDEO_ID),
                "IDs confirmados na BU8000");
        check(TvApps.catalog().stream().noneMatch(a ->
                "3202008021577".equals(a.appId)
                        || "3201504001965".equals(a.appId)
                        || "3201907018786".equals(a.appId)),
                "catálogo sem TikTok/Tubi/DIRECTV (404/incertos)");
        java.util.List<TvApps.InstallApp> install = TvApps.installCatalog();
        check(install.stream().noneMatch(a -> "Globoplay".equals(a.name)),
                "instalar: Globoplay fora (404 2x na BU8000, v1.5)");
        check(install.stream().anyMatch(a -> "Spotify".equals(a.name)
                && "3201606009684".equals(a.appId)),
                "instalar: Spotify (exemplo samsungtvws)");
        check(install.stream().anyMatch(a -> "Disney+".equals(a.name)
                && "3201901017640".equals(a.appId)),
                "instalar: Disney+");
        check(install.stream().noneMatch(a ->
                TvApps.NETFLIX_ID.equals(a.appId)
                        || TvApps.YOUTUBE_ID.equals(a.appId)
                        || TvApps.HBO_MAX_ID.equals(a.appId)
                        || TvApps.PRIME_VIDEO_ID.equals(a.appId)),
                "instalar: não oferece os 4 já instalados");
        check(install.stream().noneMatch(a ->
                a.name.contains("TikTok") || a.name.contains("Pluto")),
                "instalar: sem TikTok/Pluto sem código justificado");
        check(install.stream().filter(a -> a.experimental).count() >= 1
                && install.stream().filter(a -> !a.experimental).count() >= 5,
                "instalar: maioria justificada, resto marcado experimental");
        check(TvApps.installResultMessage("TikTok", 404)
                .contains("não encontrou o TikTok na loja para este modelo/região"),
                "mensagem 404 em pt-BR clara");
        check(TvApps.installResultMessage("Disney+", 200)
                .contains("página do Disney+ abriu na TV"),
                "mensagem 200: pagina abriu na TV (v1.5)");
        check(TvApps.installResultMessage("Globoplay", -1).contains("não respondeu"),
                "mensagem sem resposta");

        // v1.4: lista completa bloqueada lembrada por TV
        check(TvApps.blockedListKey("AA:BB:CC:DD:EE:FF", "192.168.0.50")
                .equals("apps_list_blocked_AABBCCDDEEFF"),
                "chave de bloqueio pelo MAC");
        check(TvApps.blockedListKey(null, "192.168.0.50")
                .equals("apps_list_blocked_192.168.0.50"),
                "chave de bloqueio pelo IP sem MAC");
        check(TvApps.shouldSkipFullList(true, false),
                "bloqueada conhecida: pula lista completa");
        check(!TvApps.shouldSkipFullList(true, true),
                "botão manual força lista completa");
        check(!TvApps.shouldSkipFullList(false, false),
                "sem bloqueio conhecido: tenta lista completa");

        // v3.10.1: conferência repete também sem resposta
        // (HTTP -1/null, caso real Netflix), até 4 checagens
        check(TvApps.shouldRecheckClose(Boolean.FALSE, 0)
                && TvApps.shouldRecheckClose(Boolean.FALSE, 2)
                && !TvApps.shouldRecheckClose(Boolean.FALSE, 3),
                "fechar: recheca até 4 checagens");
        check(TvApps.shouldRecheckClose(null, 0)
                && TvApps.shouldRecheckClose(null, 2)
                && !TvApps.shouldRecheckClose(null, 3)
                && !TvApps.shouldRecheckClose(Boolean.TRUE, 0),
                "fechar: sem resposta recheca; confirmado para");
        check(TvApps.closeCheckState(Boolean.TRUE)
                        == TvApps.CloseCheck.CLOSED
                && TvApps.closeCheckState(Boolean.FALSE)
                        == TvApps.CloseCheck.STILL_OPEN
                && TvApps.closeCheckState(null)
                        == TvApps.CloseCheck.UNCONFIRMED,
                "fechar: estados fechado/aberto/não confirmado");
        check(TvApps.countsAsClosed(TvApps.CloseCheck.CLOSED)
                && !TvApps.countsAsClosed(
                        TvApps.CloseCheck.UNCONFIRMED)
                && !TvApps.countsAsClosed(
                        TvApps.CloseCheck.STILL_OPEN),
                "fechar: só confirmado conta como fechado");
        check(TvApps.closeCheckDelayMs(0) == 800
                && TvApps.closeCheckDelayMs(3) == 2000
                && TvApps.closeCheckDelayMs(9) == 2000,
                "fechar: espera crescente com teto");
        check(TvApps.closeReportLine("Netflix", -1,
                        TvApps.CloseCheck.UNCONFIRMED)
                        .contains("não foi possível confirmar")
                && TvApps.closeReportLine("Netflix", 200,
                        TvApps.CloseCheck.CLOSED)
                        .contains("fechado")
                && TvApps.closeReportLine("Netflix", 200,
                        TvApps.CloseCheck.STILL_OPEN)
                        .contains("ainda aberto"),
                "fechar: relatório honesto por estado");
        check(TvApps.shouldRetryLaunch(-1, 0)
                && !TvApps.shouldRetryLaunch(-1, 1)
                && !TvApps.shouldRetryLaunch(404, 0)
                && !TvApps.shouldRetryLaunch(200, 0),
                "abrir: repete só sem resposta, uma vez");
        check(TvApps.shouldRetryProbe(0, 0)
                && !TvApps.shouldRetryProbe(0, 1)
                && !TvApps.shouldRetryProbe(26, 0),
                "sondagem: repete só se ninguém respondeu");

        // v1.4: trava um-por-vez
        TvApps.BusyGate gate = new TvApps.BusyGate();
        check(gate.tryAcquire() && !gate.tryAcquire() && gate.isBusy(),
                "trava: segundo pedido é recusado");
        gate.release();
        check(gate.tryAcquire() && gate.isBusy(),
                "trava: libera e aceita de novo");
        gate.release();
        check(!gate.isBusy(), "trava: livre no fim");


        // v1.5: fila de instalacao, pendentes, fases, autorrelato
        TvApps.InstallQueue queue = new TvApps.InstallQueue();
        TvApps.InstallApp disney = install.stream()
                .filter(a -> "Disney+".equals(a.name)).findFirst().get();
        TvApps.InstallApp spotify = install.stream()
                .filter(a -> "Spotify".equals(a.name)).findFirst().get();
        check(queue.enqueue(disney) && queue.enqueue(spotify),
                "fila: dois apps enfileiram");
        check(!queue.enqueue(disney), "fila: duplicado recusado");
        check(queue.next() == disney
                && "Disney+".equals(queue.currentName())
                && queue.waitingNames().equals(
                        java.util.Collections.singletonList("Spotify")),
                "fila: atual + aguardando");
        check(TvApps.queueStatusText(queue.currentName(),
                queue.waitingNames()).contains("Na fila: Spotify"),
                "fila: texto de status");
        queue.finishCurrent();
        check(queue.next() == spotify, "fila: proximo apos terminar");
        queue.finishCurrent();
        check(!queue.isActive() && queue.next() == null, "fila: vazia no fim");
        queue.enqueue(disney); queue.enqueue(spotify);
        check(queue.cancelWaiting() == 2 && !queue.isActive(),
                "fila: cancelar aguardando");

        java.util.List<TvApps.PendingInstall> pending = new java.util.ArrayList<>();
        TvApps.addPending(pending,
                new TvApps.PendingInstall("3201901017640", "Disney+", 123L));
        TvApps.addPending(pending,
                new TvApps.PendingInstall("3201901017640", "Disney+", 456L));
        check(pending.size() == 1 && pending.get(0).requestedAtMs == 456L,
                "pendente: sem duplicar, atualiza timestamp");
        String savedPending = TvApps.serializePending(pending);
        java.util.List<TvApps.PendingInstall> loadedPending =
                TvApps.deserializePending(savedPending + "linha\truim\n");
        check(loadedPending.size() == 1
                && "Disney+".equals(loadedPending.get(0).name),
                "pendente: serializa e le de volta");
        check(TvApps.pendingNowInstalled(pending,
                java.util.Collections.singletonList(
                        new TvApps.TvApp("3201901017640", "Disney+")))
                .equals(java.util.Collections.singletonList("Disney+")),
                "pendente: aparece no mapeamento");
        check(TvApps.removePending(pending, "3201901017640")
                && pending.isEmpty(), "pendente: remover");

        check(TvApps.phaseAfterPut(200) == TvApps.InstallPhase.PAGE_OPEN
                && TvApps.phaseAfterPut(404) == TvApps.InstallPhase.FAILED,
                "fases: PUT 200 abre pagina, 404 falha");
        check(TvApps.phaseAfterVerify(true, 0)
                        == TvApps.InstallPhase.INSTALLED
                && TvApps.phaseAfterVerify(false, 10)
                        == TvApps.InstallPhase.WAITING_CONFIRM
                && TvApps.phaseAfterVerify(false, 20)
                        == TvApps.InstallPhase.NOT_YET_PENDING,
                "fases: conferindo -> instalado/pendente");
        check(TvApps.storeSelfReport("tentativa 2 (KEY_APP_LIST)", true)
                .contains("APARECEU")
                && TvApps.storeSelfReport("tentativa 3 (KEY_CONTENTS)", false)
                        .contains("NÃO apareceu")
                && TvApps.keyboardSelfReport(false).contains("NÃO apareceu"),
                "autorrelato: linhas de diagnostico");

        // v1.5: comandos de voz pt-BR
        check(VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && TvApps.NETFLIX_ID.equals(
                        VoiceCommands.parse("abrir Netflix").appId),
                "voz: abrir Netflix");
        check(VoiceCommands.parse("iu tiubi").type
                        == VoiceCommands.Type.LAUNCH,
                "voz: apelido iu tiubi abre YouTube");
        check(VoiceCommands.parse("abrir YouTube").type
                        == VoiceCommands.Type.LAUNCH,
                "voz: abrir YouTube nao e video");
        check(VoiceCommands.parse("fechar YouTube").type
                        == VoiceCommands.Type.CLOSE_APP,
                "voz: fechar YouTube");
        VoiceCommands.Command others =
                VoiceCommands.parse("fechar tudo menos Netflix");
        check(others.type == VoiceCommands.Type.CLOSE_OTHERS
                && TvApps.NETFLIX_ID.equals(others.appId),
                "voz: fechar tudo menos Netflix");
        check(VoiceCommands.parse("só Netflix").type
                        == VoiceCommands.Type.CLOSE_OTHERS,
                "voz: so Netflix fecha os outros");
        check(VoiceCommands.parse("instalar Spotify").type
                        == VoiceCommands.Type.INSTALL,
                "voz: instalar Spotify");
        check(VoiceCommands.parse("desinstalar Disney").type
                        == VoiceCommands.Type.UNINSTALL,
                "voz: desinstalar nao vira instalar");
        check(VoiceCommands.parse("aumentar o volume").type
                        == VoiceCommands.Type.VOLUME_UP
                && VoiceCommands.parse("aumentar o volume três vezes").count == 3
                && VoiceCommands.parse("diminuir o volume").type
                        == VoiceCommands.Type.VOLUME_DOWN
                && VoiceCommands.parse("mudo").type
                        == VoiceCommands.Type.MUTE,
                "voz: volume e mudo");
        check(VoiceCommands.parse("canal mais").type
                        == VoiceCommands.Type.CHANNEL_UP
                && VoiceCommands.parse("canal 12").number == 12,
                "voz: canal");
        check("KEY_HOME".equals(VoiceCommands.parse("início").key)
                && "KEY_RETURN".equals(VoiceCommands.parse("voltar").key)
                && "KEY_PAUSE".equals(VoiceCommands.parse("pausar").key),
                "voz: navegacao");
        check(VoiceCommands.parse("desligar a TV").type
                        == VoiceCommands.Type.POWER_OFF
                && VoiceCommands.parse("ligar a TV").type
                        == VoiceCommands.Type.POWER_ON,
                "voz: ligar/desligar");
        check(VoiceCommands.parse("buscar globoplay").type
                        == VoiceCommands.Type.SEARCH_TEXT,
                "voz: buscar sem YouTube e busca na loja");

        // v1.5: assistir X no YouTube
        VoiceCommands.Command yt1 = VoiceCommands.parse(
                "assistir jogo do Brasil no YouTube");
        check(yt1.type == VoiceCommands.Type.PLAY_YOUTUBE
                && yt1.text.contains("jogo do brasil"),
                "voz youtube: assistir X no YouTube");
        check(VoiceCommands.parse("coloca evidências pra tocar").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz youtube: coloca X pra tocar");
        check(VoiceCommands.parse("toca legião urbana").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz youtube: toca artista");
        check(VoiceCommands.parse("buscar receita de bolo no YouTube").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz youtube: buscar X no YouTube");
        check(VoiceCommands.parse("coloca Netflix").type
                        == VoiceCommands.Type.LAUNCH,
                "voz youtube: coloca Netflix abre o app");
        check(VoiceCommands.parse("aumentar brilho").type
                        == VoiceCommands.Type.UNKNOWN
                && VoiceCommands.parse("blablabla qualquer").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz: comando sem suporte nao vira busca; titulo "
                + "solto vira video (v2.5)");

        // v1.5: parser da busca do YouTube (fixture Innertube/HTML)
        String fixture = "{\"contents\":[{\"itemSectionRenderer\":"
                + "{\"contents\":[{\"videoRenderer\":{\"videoId\":"
                + "\"dQw4w9WgXcQ\",\"title\":{\"runs\":[{\"text\":"
                + "\"Rick Astley - Never Gonna Give You Up\"}]}}},"
                + "{\"videoRenderer\":{\"videoId\":\"abcDEF123_-\","
                + "\"title\":{\"simpleText\":\"Outro v\\u00eddeo\"}}},"
                + "{\"videoRenderer\":{\"videoId\":\"dQw4w9WgXcQ\","
                + "\"title\":{\"runs\":[{\"text\":\"duplicado\"}]}}}]}}]}";
        java.util.List<YouTubePlay.VideoResult> videos =
                YouTubePlay.parseSearchResults(fixture, 5);
        check(videos.size() == 2
                && "dQw4w9WgXcQ".equals(videos.get(0).videoId)
                && videos.get(0).title.contains("Rick Astley")
                && videos.get(1).title.contains("vídeo"),
                "youtube: parser extrai id+titulo sem duplicar");
        check(YouTubePlay.parseSearchResults(null, 5).isEmpty()
                && YouTubePlay.parseSearchResults("lixo", 5).isEmpty(),
                "youtube: parser tolera lixo");
        check(YouTubePlay.parseScreenId(
                "<service><additionalData><screenId>ABC123</screenId>"
                        + "</additionalData></service>").equals("ABC123"),
                "youtube: screenId do DIAL");

        // v1.5: lembretes (modelo, serializacao, disparo, voz)
        Reminders.Reminder rem = new Reminders.Reminder(7L, "Jogo do Brasil",
                1_800_000_000_000L, 10, Reminders.ActionType.APP,
                TvApps.PRIME_VIDEO_ID, "Prime Video", false);
        check(rem.triggerMs() == rem.whenMs - 600_000L,
                "lembrete: dispara 10 min antes");
        java.util.List<Reminders.Reminder> remList =
                Reminders.deserialize(Reminders.serialize(
                        java.util.Collections.singletonList(rem)) + "lixo\n");
        check(remList.size() == 1
                && "Jogo do Brasil".equals(remList.get(0).title)
                && remList.get(0).actionType == Reminders.ActionType.APP,
                "lembrete: serializa e le de volta");
        long now = java.util.Calendar.getInstance()
                .getTimeInMillis();
        Reminders.Draft draft = Reminders.parseVoice(
                "me lembra do jogo amanhã às 21h no Prime Video", now);
        java.util.Calendar expected = java.util.Calendar.getInstance();
        expected.setTimeInMillis(now);
        expected.add(java.util.Calendar.DAY_OF_YEAR, 1);
        expected.set(java.util.Calendar.HOUR_OF_DAY, 21);
        expected.set(java.util.Calendar.MINUTE, 0);
        expected.set(java.util.Calendar.SECOND, 0);
        expected.set(java.util.Calendar.MILLISECOND, 0);
        check(draft.complete()
                && draft.whenMs == expected.getTimeInMillis()
                && TvApps.PRIME_VIDEO_ID.equals(draft.actionValue)
                && draft.title.toLowerCase().contains("jogo"),
                "lembrete voz: amanha 21h Prime Video");
        Reminders.Draft draftCh = Reminders.parseVoice(
                "me lembra do jornal hoje às 9 da noite no canal 12", now);
        check(draftCh.actionType == Reminders.ActionType.CHANNEL
                && "12".equals(draftCh.actionValue),
                "lembrete voz: canal 12");
        check(!Reminders.parseVoice("me lembra do jogo", now).complete(),
                "lembrete voz: sem hora abre formulario");
        check(VoiceCommands.parse(
                "me lembra do jogo amanhã às 21h no Prime Video").type
                        == VoiceCommands.Type.REMINDER,
                "voz: pedido de lembrete reconhecido");

        // v1.6: frases reais do Bruno que a v1.5 classificou errado
        VoiceCommands.Command real1 = VoiceCommands.parse(
                "coloque My Little Pony no YouTube");
        check(real1.type == VoiceCommands.Type.PLAY_YOUTUBE
                && real1.text.contains("my little pony"),
                "voz v1.6: coloque X no YouTube e video");
        VoiceCommands.Command real2 = VoiceCommands.parse(
                "Abrir YouTube pesquisar My Little Pony");
        check(real2.type == VoiceCommands.Type.PLAY_YOUTUBE
                && real2.text.contains("my little pony"),
                "voz v1.6: abrir YouTube pesquisar X e video");
        VoiceCommands.Command real3 = VoiceCommands.parse(
                "Pesquise no YouTube agora as notícias");
        check(real3.type == VoiceCommands.Type.PLAY_YOUTUBE
                && real3.text.equals("noticias"),
                "voz v1.6: pesquise no YouTube agora as noticias");
        check(VoiceCommands.parse("pesquisar My Little Pony no YouTube").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz v1.6: pesquisar X no YouTube continua video");
        check(VoiceCommands.parse("abrir YouTube").type
                        == VoiceCommands.Type.LAUNCH,
                "voz v1.6: abrir YouTube puro continua LAUNCH");
        check(VoiceCommands.parse("fechar YouTube").type
                        == VoiceCommands.Type.CLOSE_APP,
                "voz v1.6: fechar YouTube nao vira video");

        // v1.6: Lounge no formato das implementacoes que funcionam
        String sessionQ = YouTubePlay.loungeSessionQuery("TOK123",
                "CastControl");
        check(sessionQ.contains("RID=1") && sessionQ.contains("VER=8")
                && sessionQ.contains("app=youtube-desktop")
                && sessionQ.contains("device=REMOTE_CONTROL")
                && sessionQ.contains("id=remote")
                && sessionQ.contains("loungeIdToken=TOK123"),
                "lounge: query da sessao (RID=1, tudo na query)");
        String cmdQ = YouTubePlay.loungeCommandQuery("SID1", "GS1", "TOK123");
        check(cmdQ.contains("RID=2") && cmdQ.contains("SID=SID1")
                && cmdQ.contains("gsessionid=GS1")
                && cmdQ.contains("loungeIdToken=TOK123"),
                "lounge: comando leva loungeIdToken (faltava na v1.5 -> 401)");
        String playBody = YouTubePlay.loungeSetPlaylistBody("dQw4w9WgXcQ");
        check(playBody.contains("count=1")
                && playBody.contains("req0__sc=setPlaylist")
                && playBody.contains("req0_videoId=dQw4w9WgXcQ")
                && playBody.contains("req0_currentIndex=0")
                && playBody.contains("req0_videoIds=dQw4w9WgXcQ"),
                "lounge: corpo do setPlaylist");
        String[] session = YouTubePlay.parseSessionIds(
                "[[0,[\"c\",\"SIDABC\"]],[1,[\"S\",\"GSXYZ\"]]]");
        check(session != null && "SIDABC".equals(session[0])
                && "GSXYZ".equals(session[1]),
                "lounge: extrai SID/gsessionid do bind");
        check(YouTubePlay.parseSessionIds("lixo") == null
                && YouTubePlay.parseSessionIds(null) == null,
                "lounge: bind invalido nao quebra");

        // v1.6: ordem dos metodos e ciclo do botao
        int[] order = YouTubePlay.methodOrder(YouTubePlay.METHOD_AUTO);
        check(order.length == 4
                && order[0] == YouTubePlay.METHOD_LOUNGE
                && order[1] == YouTubePlay.METHOD_DEEP_LINK
                && order[2] == YouTubePlay.METHOD_REST_META
                && order[3] == YouTubePlay.METHOD_DIAL,
                "metodos: automatico Lounge->deep link->REST->DIAL");
        check(YouTubePlay.methodOrder(YouTubePlay.METHOD_DIAL).length == 1,
                "metodos: pedido explicito tenta so ele");
        check(YouTubePlay.nextMethod(0) == 1
                && YouTubePlay.nextMethod(1) == 2
                && YouTubePlay.nextMethod(5) == 1,
                "metodos: ciclo do tentar outro metodo");

        // v1.6: deep link + SendInputEnd
        String deep = SamsungProtocol.deepLinkLaunchMessage(
                TvApps.YOUTUBE_ID, "v=dQw4w9WgXcQ");
        check(deep.contains("ed.apps.launch")
                && deep.contains("DEEP_LINK")
                && deep.contains("111299001912")
                && deep.contains("v=dQw4w9WgXcQ"),
                "deep link: ed.apps.launch DEEP_LINK com metaTag");
        check(SamsungProtocol.inputEndMessage().contains("SendInputEnd"),
                "teclado: SendInputEnd apos o texto");

        // v1.6: diagnostico sem segredos/sessoes
        String dirty = "POST https://www.youtube.com/api/lounge/bc/bind?"
                + "SID=SEGREDO1&gsessionid=SEGREDO2&loungeIdToken=SEGREDO3"
                + " -> HTTP 401 token=SEGREDO4 screen_ids=SEGREDO5";
        String clean = Diag.sanitize(dirty);
        check(!clean.contains("SEGREDO")
                && clean.contains("bc/bind?…")
                && clean.contains("HTTP 401"),
                "diag: query string e tokens redigidos");
        check("sem segredo".equals(Diag.sanitize("sem segredo"))
                && "".equals(Diag.sanitize(null)),
                "diag: texto comum intacto");


        // --- v1.7 Chromecast: protobuf CastMessage ida e volta
        CastProtocol.CastMessage msg = new CastProtocol.CastMessage(
                "sender-0", "receiver-0", CastProtocol.NS_RECEIVER,
                CastProtocol.launchJson(CastProtocol.APP_YOUTUBE, 7));
        byte[] encoded = CastProtocol.encode(msg);
        CastProtocol.CastMessage castDecoded = CastProtocol.decode(encoded);
        check(castDecoded != null
                && "sender-0".equals(castDecoded.sourceId)
                && "receiver-0".equals(castDecoded.destinationId)
                && CastProtocol.NS_RECEIVER.equals(castDecoded.namespace)
                && castDecoded.payload.contains("\"LAUNCH\"")
                && castDecoded.payload.contains("233637DE")
                && castDecoded.payload.contains("\"requestId\":7"),
                "cast: CastMessage protobuf ida e volta");
        byte[] packet = CastProtocol.frame(msg);
        int packetLen = ((packet[0] & 0xff) << 24)
                | ((packet[1] & 0xff) << 16) | ((packet[2] & 0xff) << 8)
                | (packet[3] & 0xff);
        check(packetLen == encoded.length
                && packet.length == encoded.length + 4,
                "cast: prefixo de tamanho 4 bytes BE");
        check(CastProtocol.decode(new byte[]{1, 2, 3}) == null
                && CastProtocol.decode(null) == null
                && CastProtocol.decode(new byte[0]) == null,
                "cast: pacote invalido retorna null");
        // Payload com acentos sobrevive ao UTF-8
        CastProtocol.CastMessage acc = CastProtocol.decode(
                CastProtocol.encode(new CastProtocol.CastMessage(
                        "sender-0", "web-1", CastProtocol.NS_MEDIA,
                        "{\"title\":\"Notícias\"}" )));
        check(acc != null && acc.payload.contains("Notícias"),
                "cast: payload UTF-8 com acento");

        // --- v1.7 Chromecast: mensagens JSON
        check(CastProtocol.connectJson().contains("CONNECT")
                && CastProtocol.pingJson().contains("PING")
                && CastProtocol.pongJson().contains("PONG"),
                "cast: connect/heartbeat");
        check(CastProtocol.setVolumeJson(0.5, null, 3)
                        .contains("\"level\":0.500")
                && CastProtocol.setVolumeJson(null, true, 3)
                        .contains("\"muted\":true")
                && CastProtocol.setVolumeJson(2.0, null, 3)
                        .contains("\"level\":1.000"),
                "cast: SET_VOLUME nivel/mudo com clamp");
        check(Math.abs(CastProtocol.volumeAfterStep(0.5, 1) - 0.55) < 1e-9
                && CastProtocol.volumeAfterStep(0.99, 5) == 1.0
                && CastProtocol.volumeAfterStep(0.01, -5) == 0.0,
                "cast: passo de volume 5% com clamp");
        check(CastProtocol.mediaSeekJson(2, 95.5, 9)
                        .contains("\"currentTime\":95.5")
                && CastProtocol.mediaPlayJson(2, 9).contains("PLAY")
                && CastProtocol.mediaPauseJson(2, 9).contains("PAUSE")
                && CastProtocol.mdxGetSessionStatusJson()
                        .contains("getMdxSessionStatus"),
                "cast: comandos de midia e MDX");

        // --- v1.7 Chromecast: parsers de estado
        String receiverJson = "{\"type\":\"RECEIVER_STATUS\","
                + "\"requestId\":1,\"status\":{"
                + "\"volume\":{\"level\":0.65,\"muted\":false},"
                + "\"applications\":[{\"appId\":\"233637DE\","
                + "\"displayName\":\"YouTube\","
                + "\"sessionId\":\"sess-1\","
                + "\"transportId\":\"web-9\","
                + "\"statusText\":\"My Little Pony\","
                + "\"namespaces\":[{\"name\":"
                + "\"urn:x-cast:com.google.cast.media\"},{\"name\":"
                + "\"urn:x-cast:com.google.youtube.mdx\"}]}]}}";
        CastProtocol.ReceiverStatus rst =
                CastProtocol.parseReceiverStatus(receiverJson);
        check(rst != null && rst.hasApp() && rst.isYouTube()
                && "web-9".equals(rst.transportId)
                && "sess-1".equals(rst.sessionId)
                && Math.abs(rst.volumeLevel - 0.65) < 1e-9
                && !rst.muted
                && rst.namespaces.contains(CastProtocol.NS_YOUTUBE_MDX)
                && rst.describe().contains("YouTube"),
                "cast: RECEIVER_STATUS com YouTube");
        CastProtocol.ReceiverStatus castIdle = CastProtocol
                .parseReceiverStatus("{\"type\":\"RECEIVER_STATUS\","
                        + "\"status\":{\"volume\":{\"level\":1,"
                        + "\"muted\":true},\"applications\":[]}}");
        check(idle != null && !castIdle.hasApp() && castIdle.muted
                && CastProtocol.parseReceiverStatus("{\"type\":\"X\"}")
                        == null,
                "cast: RECEIVER_STATUS parado/mudo");
        String mediaJson = "{\"type\":\"MEDIA_STATUS\",\"status\":[{"
                + "\"mediaSessionId\":3,\"playerState\":\"PLAYING\","
                + "\"currentTime\":42.5,\"media\":{\"contentId\":\"abc\","
                + "\"duration\":596,\"metadata\":{\"title\":"
                + "\"Video Teste\"}}}]}";
        CastProtocol.MediaStatus mst =
                CastProtocol.parseMediaStatus(mediaJson);
        check(mst != null && mst.mediaSessionId == 3 && mst.isPlaying()
                && "Video Teste".equals(mst.title)
                && mst.describe().contains("0:43 / 9:56"),
                "cast: MEDIA_STATUS tocando com titulo e tempo");
        check("screen-xyz".equals(CastProtocol.parseMdxScreenId(
                        "{\"type\":\"mdxSessionStatus\",\"data\":{"
                        + "\"screenId\":\"screen-xyz\"}}"))
                && CastProtocol.parseMdxScreenId("{}") == null,
                "cast: screenId do MDX");

        // --- v1.7 Chromecast: TXT do mDNS
        java.util.Map<String, byte[]> txt = new java.util.HashMap<>();
        txt.put("fn", "Sala de estar".getBytes(StandardCharsets.UTF_8));
        txt.put("md", "Chromecast".getBytes(StandardCharsets.UTF_8));
        check("Sala de estar".equals(
                        CastProtocol.friendlyNameFromTxt(txt, "fallback"))
                && "Chromecast".equals(CastProtocol.modelFromTxt(txt))
                && "fallback".equals(CastProtocol.friendlyNameFromTxt(
                        null, "fallback")),
                "cast: nome/modelo dos TXT do mDNS");

        // --- v1.7 voz do Chromecast
        check(VoiceCommands.parse("assistir My Little Pony no Chromecast")
                        .type == VoiceCommands.Type.CAST_PLAY_YOUTUBE
                && "my little pony".equals(VoiceCommands.parse(
                        "assistir My Little Pony no Chromecast").text),
                "voz cast: assistir X no Chromecast");
        check(VoiceCommands.parse("coloque noticias no chromecast").type
                        == VoiceCommands.Type.CAST_PLAY_YOUTUBE,
                "voz cast: coloque X no chromecast");
        check(VoiceCommands.parse("pausar o Chromecast").type
                        == VoiceCommands.Type.CAST_PAUSE
                && VoiceCommands.parse("parar o Chromecast").type
                        == VoiceCommands.Type.CAST_STOP
                && VoiceCommands.parse("continuar no Chromecast").type
                        == VoiceCommands.Type.CAST_PLAY,
                "voz cast: pausar/parar/continuar");
        check(VoiceCommands.parse("aumentar o volume do Chromecast").type
                        == VoiceCommands.Type.CAST_VOLUME_UP
                && VoiceCommands.parse("diminuir o volume do chromecast")
                        .type == VoiceCommands.Type.CAST_VOLUME_DOWN
                && VoiceCommands.parse("mudo no chromecast").type
                        == VoiceCommands.Type.CAST_MUTE,
                "voz cast: volume e mudo");
        check(VoiceCommands.parse("abrir YouTube no Chromecast").type
                        == VoiceCommands.Type.CAST_LAUNCH_YOUTUBE
                && VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH,
                "voz cast: abrir YouTube nele, Netflix continua na TV");

        // --- v1.8 frases naturais reais do Bruno (teste do Chromecast)
        VoiceCommands.Command nat1 = VoiceCommands.parse(
                "mudei de ideia quero ver My Little Pony");
        check(nat1.type == VoiceCommands.Type.PLAY_YOUTUBE
                && "my little pony".equals(nat1.text),
                "voz v1.8: mudei de ideia quero ver X");
        VoiceCommands.Command nat2 = VoiceCommands.parse(
                "mudei de ideia quero ver Maria Little Pony");
        check(nat2.type == VoiceCommands.Type.PLAY_YOUTUBE
                && "maria little pony".equals(nat2.text),
                "voz v1.8: mesma frase com nome ouvido errado");
        check(VoiceCommands.parse("quero ver My Little Pony").type
                        == VoiceCommands.Type.PLAY_YOUTUBE
                && VoiceCommands.parse("coloca My Little Pony pra eu ver")
                        .type == VoiceCommands.Type.PLAY_YOUTUBE
                && "my little pony".equals(VoiceCommands.parse(
                        "coloca My Little Pony pra eu ver").text)
                && VoiceCommands.parse("põe My Little Pony aí").type
                        == VoiceCommands.Type.PLAY_YOUTUBE
                && VoiceCommands.parse("quero ouvir legião urbana").type
                        == VoiceCommands.Type.PLAY_YOUTUBE
                && VoiceCommands.parse("agora, por favor, quero ver "
                        + "notícias").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz v1.8: quero ver/coloca pra eu ver/poe ai/quero ouvir");
        check(VoiceCommands.parse("quero ver Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse("quero ver My Little Pony "
                        + "no Chromecast").type
                        == VoiceCommands.Type.CAST_PLAY_YOUTUBE,
                "voz v1.8: quero ver <app> abre app; no Chromecast vai pra ele");

        // --- v1.8 volume do Chromecast sem comando repetido
        check(CastProtocol.volumePercent(1.0) == 100
                && CastProtocol.volumePercent(0.0) == 0
                && CastProtocol.volumePercent(0.654) == 65
                && !CastProtocol.volumeWouldChange(1.0,
                        CastProtocol.volumeAfterStep(1.0, 1))
                && !CastProtocol.volumeWouldChange(0.0,
                        CastProtocol.volumeAfterStep(0.0, -1))
                && CastProtocol.volumeWouldChange(0.95,
                        CastProtocol.volumeAfterStep(0.95, 1)),
                "cast v1.8: percentual e trava nos limites do volume");


        // --- v1.9 parser com canal/duracao/miniatura
        String fixture19 = "{\"contents\":[{\"videoRenderer\":{"
                + "\"videoId\":\"abcDEF123_-\","
                + "\"thumbnail\":{\"thumbnails\":[{\"url\":"
                + "\"https://i.ytimg.com/vi/abcDEF123_-/hqdefault.jpg"
                + "?sqp=-oaymw\\u0026rs=abc\",\"width\":480}]},"
                + "\"title\":{\"runs\":[{\"text\":"
                + "\"Pokémon Episódio 1 Dublado\"}]},"
                + "\"longBylineText\":{\"runs\":[{\"text\":"
                + "\"Canal Desenhos\"}]},"
                + "\"lengthText\":{\"accessibility\":{\"accessibilityData\":"
                + "{\"label\":\"22 minutos\"}},"
                + "\"simpleText\":\"22:31\"}}},"
                + "{\"videoRenderer\":{\"videoId\":\"dQw4w9WgXcQ\","
                + "\"title\":{\"simpleText\":\"Sem canal\"}}}]}";
        java.util.List<YouTubePlay.VideoResult> v19 =
                YouTubePlay.parseSearchResults(fixture19, 10);
        check(v19.size() == 2
                && "Canal Desenhos".equals(v19.get(0).channel)
                && "22:31".equals(v19.get(0).duration)
                && v19.get(0).thumbnailUrl.startsWith(
                        "https://i.ytimg.com/vi/abcDEF123_-/hqdefault.jpg")
                && v19.get(0).thumbnailUrl.contains("&rs=abc")
                && "Canal Desenhos · 22:31".equals(v19.get(0).subtitle())
                && v19.get(1).channel.isEmpty()
                && v19.get(1).thumbnailUrl.equals(
                        "https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg"),
                "youtube v1.9: canal/duracao/miniatura + reserva");
        check(YouTubePlay.watchUrl("abcDEF123_-").equals(
                        "https://www.youtube.com/watch?v=abcDEF123_-")
                && YouTubePlay.shareText(v19.get(0)).contains(
                        "watch?v=abcDEF123_-"),
                "youtube v1.9: link assistir/compartilhar");

        // --- v1.9 ranking: Pokemon jogo desce, episodio sobe
        java.util.List<YouTubePlay.VideoResult> poke = java.util.Arrays.asList(
                new YouTubePlay.VideoResult("aaaaaaaaaaa",
                        "ZEREI POKÉMON FIRE RED USANDO APENAS POKÉMON "
                                + "DO TIPO VOADOR!"),
                new YouTubePlay.VideoResult("bbbbbbbbbbb",
                        "Pokémon Episódio 1 - Eu Escolho Você Dublado"),
                new YouTubePlay.VideoResult("ccccccccccc",
                        "Pokémon ao vivo gameplay detonado"));
        java.util.List<YouTubePlay.VideoResult> ranked =
                YouTubePlay.rankResults("pokemon", poke);
        check(ranked.get(0).videoId.equals("bbbbbbbbbbb")
                && ranked.get(2).videoId.equals("ccccccccccc"),
                "youtube v1.9: ranking tira gameplay/live da frente");
        check(YouTubePlay.rankResults("pokemon fire red jogo", poke)
                        .get(0).videoId.equals("aaaaaaaaaaa"),
                "youtube v1.9: busca de jogo nao penaliza gameplay");
        java.util.List<YouTubePlay.VideoResult> pony = java.util.Arrays.asList(
                new YouTubePlay.VideoResult("aaaaaaaaaaa",
                        "My Little Pony gameplay zerado"),
                new YouTubePlay.VideoResult("bbbbbbbbbbb",
                        "My Little Pony em português 1 hora compilação"));
        check(YouTubePlay.rankResults("desenho do my little pony", pony)
                        .get(0).videoId.equals("bbbbbbbbbbb"),
                "youtube v1.9: desenho prefere compilacao/dublado");

        // --- v1.9 historico
        java.util.List<VideoHistory.Entry> hist = VideoHistory.add(null,
                new VideoHistory.Entry("aaaaaaaaaaa", "Um\tvídeo\nlegal",
                        "Canal", "1:00", "https://i.ytimg.com/x.jpg",
                        "busca", 123L), 10);
        hist = VideoHistory.add(hist, new VideoHistory.Entry(
                "bbbbbbbbbbb", "Outro", "", "", "", "", 124L), 10);
        hist = VideoHistory.add(hist, new VideoHistory.Entry(
                "aaaaaaaaaaa", "Um de novo", "", "", "", "", 125L), 10);
        check(hist.size() == 2
                && hist.get(0).videoId.equals("aaaaaaaaaaa")
                && hist.get(0).title.equals("Um de novo"),
                "historico v1.9: topo sem duplicar");
        java.util.List<VideoHistory.Entry> histRt =
                VideoHistory.decode(VideoHistory.encode(hist));
        check(histRt.size() == 2 && histRt.get(0).whenMs == 125L
                && VideoHistory.decode("lixo\n\t\n").isEmpty()
                && VideoHistory.decode(null).isEmpty(),
                "historico v1.9: ida e volta tolerante");
        java.util.List<String> searches = VideoHistory.addSearch(
                VideoHistory.addSearch(null, "Pokémon", 10),
                "pokemon", 10);
        check(searches.size() == 1
                && VideoHistory.decodeSearches(
                        VideoHistory.encodeSearches(searches)).size() == 1,
                "historico v1.9: buscas recentes sem duplicar");

        // --- v1.9 aplicativos do celular
        check(PhoneApps.byName("HBO Max") != null
                && PhoneApps.byName("max") == PhoneApps.byName("HBO Max")
                && PhoneApps.byTvAppId(TvApps.HBO_MAX_ID)
                        == PhoneApps.byName("HBO Max")
                && PhoneApps.byName("inexistente") == null,
                "celular v1.9: catalogo por nome/appId");
        java.util.Set<String> pkgs = new java.util.HashSet<>(
                PhoneApps.allPackages());
        check(pkgs.size() == PhoneApps.allPackages().size()
                && pkgs.contains("com.wbd.stream")
                && pkgs.contains("com.hbo.hbonow")
                && pkgs.contains("com.netflix.mediaclient")
                && pkgs.contains("com.amazon.avod.thirdpartyclient")
                && pkgs.contains("com.disney.disneyplus")
                && pkgs.contains("com.globo.globoplay")
                && pkgs.contains("com.spotify.music")
                && pkgs.contains("com.google.android.youtube")
                && pkgs.contains("com.plexapp.android")
                && pkgs.contains("com.cbs.ott")
                && pkgs.contains("com.apple.atve.androidtv.appletv"),
                "celular v1.9: pacotes conhecidos sem duplicar");
        check(PhoneApps.castGuidance("HBO Max", "Chromecast da sala")
                        .contains("Chromecast da sala")
                && PhoneApps.castGuidance("HBO Max", "Chromecast da sala")
                        .contains("Cast"),
                "celular v1.9: passo a passo do Cast");
        check(VoiceCommands.parse("abrir HBO Max no celular").type
                        == VoiceCommands.Type.PHONE_APP
                && VoiceCommands.parse("assistir filme no HBO Max").type
                        == VoiceCommands.Type.PHONE_APP
                && VoiceCommands.parse("abrir Netflix no Chromecast").type
                        == VoiceCommands.Type.PHONE_APP
                && VoiceCommands.parse("abrir HBO Max").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse("quero ver Netflix").type
                        == VoiceCommands.Type.LAUNCH,
                "voz v1.9: app do celular vs TV");

        // --- v1.9 fila de escrita Cast (bug NetworkOnMainThread)
        ByteArrayOutputStream castOut = new ByteArrayOutputStream();
        ChromecastClient castClient = new ChromecastClient(
                "192.168.0.60", "Chromecast da sala", null, castOut);
        check(castClient.refreshStatus()
                && castClient.setVolumeLevel(0.5)
                && castClient.launchApp(CastProtocol.APP_YOUTUBE),
                "cast v1.9: envios da thread chamadora sao enfileirados");
        long castUntil = System.currentTimeMillis() + 3000;
        while (castOut.size() < 340
                && System.currentTimeMillis() < castUntil) {
            Thread.sleep(20);
        }
        byte[] castBytes = castOut.toByteArray();
        StringBuilder castPayloads = new StringBuilder();
        int castOff = 0;
        while (castOff + 4 <= castBytes.length) {
            int len = ((castBytes[castOff] & 0xff) << 24)
                    | ((castBytes[castOff + 1] & 0xff) << 16)
                    | ((castBytes[castOff + 2] & 0xff) << 8)
                    | (castBytes[castOff + 3] & 0xff);
            if (len <= 0 || castOff + 4 + len > castBytes.length) break;
            CastProtocol.CastMessage castFrame = CastProtocol.decode(
                    java.util.Arrays.copyOfRange(castBytes, castOff + 4,
                            castOff + 4 + len));
            if (castFrame != null) castPayloads.append(castFrame.payload);
            castOff += 4 + len;
        }
        check(castPayloads.toString().contains("GET_STATUS")
                && castPayloads.toString().contains("SET_VOLUME")
                && castPayloads.toString().contains("LAUNCH"),
                "cast v1.9: fila escreveu receiver/volume/launch em ordem");
        castClient.close();
        check(!castClient.refreshStatus(),
                "cast v1.9: depois de fechar nao enfileira");


        // --- v2.0 contexto do aparelho (pedido do Bruno)
        // Samsung selecionada: HBO/Netflix executam NA TELEVISÃO.
        // Chromecast selecionado: usam o aplicativo DO CELULAR.
        java.util.List<TvApps.TvApp> ctxTv = new java.util.ArrayList<>();
        TvApps.TvApp ctxNetflix = new TvApps.TvApp(TvApps.NETFLIX_ID, "Netflix");
        TvApps.TvApp ctxHbo = new TvApps.TvApp(TvApps.HBO_MAX_ID, "Max");
        ctxHbo.running = true;
        TvApps.TvApp ctxYt = new TvApps.TvApp(TvApps.YOUTUBE_ID, "YouTube");
        TvApps.TvApp ctxBrowser = new TvApps.TvApp("3201907018784",
                "Internet (navegador)");
        ctxTv.add(ctxNetflix); ctxTv.add(ctxHbo);
        ctxTv.add(ctxYt); ctxTv.add(ctxBrowser);
        java.util.Set<String> ctxPhone = new java.util.HashSet<>(
                java.util.Arrays.asList("HBO Max", "Netflix", "YouTube"));
        java.util.List<DeviceContext.Service> services =
                DeviceContext.merge(ctxTv, ctxPhone);
        long hboCount = services.stream()
                .filter(sv -> sv.name.equals("HBO Max")).count();
        check(hboCount == 1,
                "contexto v2.0: grade unica sem duplicar HBO Max");
        DeviceContext.Service hbo = DeviceContext.find(services,
                "HBO Max", null);
        check(hbo != null && hbo.onTv && hbo.running && hbo.phoneInstalled
                && DeviceContext.badge(hbo).contains("na TV")
                && DeviceContext.badge(hbo).contains("no celular"),
                "contexto v2.0: selo na TV + no celular + aberto");
        check(DeviceContext.route(hbo, DeviceContext.Context.SAMSUNG)
                        == DeviceContext.Action.OPEN_ON_TV
                && DeviceContext.route(hbo,
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Action.OPEN_PHONE_CAST,
                "contexto v2.0: HBO na TV vs no celular pelo contexto");
        check(DeviceContext.subtitle(hbo, DeviceContext.Context.SAMSUNG)
                        .equals("Abre na TV")
                && DeviceContext.subtitle(hbo,
                        DeviceContext.Context.CHROMECAST)
                        .contains("celular"),
                "contexto v2.0: subtitulo diz o que o toque faz");
        DeviceContext.Service ctxYtSvc = DeviceContext.find(services,
                "YouTube", null);
        check(DeviceContext.route(ctxYtSvc, DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Action.OPEN_YOUTUBE_CAST
                && DeviceContext.route(ctxYtSvc, DeviceContext.Context.SAMSUNG)
                        == DeviceContext.Action.OPEN_ON_TV,
                "contexto v2.0: YouTube direto no Chromecast");
        DeviceContext.Service ctxDisney = DeviceContext.find(services,
                "Disney+", null);
        check(ctxDisney != null && !ctxDisney.onTv && !ctxDisney.phoneInstalled
                && DeviceContext.route(ctxDisney,
                        DeviceContext.Context.SAMSUNG)
                        == DeviceContext.Action.INSTALL_ON_TV
                && DeviceContext.route(ctxDisney,
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Action.PLAY_STORE_OR_TV,
                "contexto v2.0: nao instalado -> instalar na TV / "
                        + "Play Store ou TV");
        DeviceContext.Service globo = DeviceContext.find(services,
                "Globoplay", null);
        check(globo != null
                && DeviceContext.route(globo,
                        DeviceContext.Context.SAMSUNG)
                        == DeviceContext.Action.OPEN_ON_TV
                && DeviceContext.route(globo,
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Action.PLAY_STORE_OR_TV,
                "contexto v2.0: Globoplay conhecido na TV, sem app "
                        + "no celular");
        DeviceContext.Service browser = DeviceContext.find(services,
                "Internet (navegador)", null);
        check(browser != null && browser.phoneApp == null
                && DeviceContext.route(browser,
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Action.PLAY_STORE_OR_TV,
                "contexto v2.0: servico so da TV no contexto Cast");
        check(services.get(0).name.equals("Netflix")
                && services.get(1).name.equals("HBO Max"),
                "contexto v2.0: ordem preferida da grade");
        check(DeviceContext.explicitContext("abrir HBO Max na TV")
                        == DeviceContext.Context.SAMSUNG
                && DeviceContext.explicitContext(
                        "abrir HBO Max no Chromecast")
                        == DeviceContext.Context.CHROMECAST
                && DeviceContext.explicitContext(
                        "abrir Netflix no celular")
                        == DeviceContext.Context.CHROMECAST
                && DeviceContext.explicitContext("abrir HBO Max") == null
                && DeviceContext.effectiveContext("abrir HBO Max",
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Context.CHROMECAST
                && DeviceContext.effectiveContext(
                        "abrir HBO Max na TV",
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Context.SAMSUNG,
                "contexto v2.0: citado na frase vence o selecionado");
        check(VoiceCommands.parse("abrir HBO Max na TV").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse("abrir HBO Max no Chromecast").type
                        == VoiceCommands.Type.PHONE_APP
                && VoiceCommands.parse("quero ver Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && "desenho".equals(VoiceCommands.parse(
                        "quero ver desenho na TV").text),
                "voz v2.0: frases de contexto do Bruno");


        // --- v2.1 versionamento (pedido do Bruno: controle maior)
        check(AppVersion.VERSION_NAME.equals("3.12.0")
                && AppVersion.VERSION_CODE == 34
                && AppVersion.label().contains("3.12.0"),
                "versao v2.1: nome semantico + codigo");
        check(AppVersion.compare("2.1.0", "2.0") > 0
                && AppVersion.compare("2.0", "2.0.0") == 0
                && AppVersion.compare("1.9", "2.0") < 0
                && AppVersion.compare("v2.1.1", "2.1.0") > 0
                && AppVersion.compare(null, "0.0.1") < 0,
                "versao v2.1: comparacao semantica");
        java.util.List<AppVersion.Entry> changelog =
                AppVersion.changelog();
        boolean changelogOk = changelog.size() == 34
                && changelog.get(0).versionName.equals("3.12.0")
                && changelog.get(changelog.size() - 1).versionName
                        .equals("1.0");
        for (int i = 1; i < changelog.size(); i++) {
            changelogOk &= changelog.get(i - 1).versionCode
                    > changelog.get(i).versionCode;
            changelogOk &= !changelog.get(i).highlights.isEmpty()
                    && changelog.get(i).date.matches("\\d{4}-\\d{2}-\\d{2}");
        }
        check(changelogOk
                && AppVersion.changelogText().contains("v1.0")
                && AppVersion.shareText("TV Samsung: teste")
                        .contains("3.12.0"),
                "versao v2.1: historico completo e ordenado");
        UpdateManifest legacyManifest = UpdateManifest.parse(
                "{\"versionName\":\"3.12.1\",\"versionCode\":35,"
                + "\"apkUrl\":\"https://exemplo.com/app.apk\","
                + "\"sha256\":\"" + "b".repeat(64) + "\","
                + "\"notes\":\"novidades\"}");
        check(legacyManifest != null
                && legacyManifest.decide(AppVersion.VERSION_CODE)
                        == UpdateManifest.Decision.UPDATE_AVAILABLE
                && UpdateManifest.parse(
                        "{\"versionCode\":99,"
                        + "\"apkUrl\":\"http://exemplo.com/a.apk\","
                        + "\"sha256\":\"" + "b".repeat(64)
                        + "\"}") == null,
                "versao v2.1: manifesto de atualizacao seguro");

        // --- v2.1 buscar filme/serie (deep link, sem API de DRM)
        check(ContentSearch.searchUrl(
                        ContentSearch.byName("Netflix"), "Matrix")
                        .equals("https://www.netflix.com/search?q=Matrix")
                && ContentSearch.searchUrl(
                        ContentSearch.byName("max"), "Duna Parte 2")
                        .equals("https://play.max.com/search?q="
                                + "Duna%20Parte%202")
                && ContentSearch.searchUrl(
                        ContentSearch.byName("prime"), "Breaking Bad")
                        .contains("primevideo.com/search?phrase="
                                + "Breaking%20Bad")
                && ContentSearch.byName("inexistente") == null
                && ContentSearch.searchUrl(
                        ContentSearch.byName("Netflix"), "filme")
                        == null,
                "conteudo v2.1: deep links de busca por servico");
        java.util.List<ContentSearch.Recent> recents =
                ContentSearch.addRecent(
                        ContentSearch.addRecent(null, "Duna", "HBO Max"),
                        "duna", "HBO Max");
        check(recents.size() == 1
                && ContentSearch.decodeRecent(
                        ContentSearch.encodeRecent(recents)).size() == 1
                && ContentSearch.decodeRecent(null).isEmpty()
                && ContentSearch.decodeRecent("lixo").size() == 1,
                "conteudo v2.1: buscas recentes sem duplicar");
        VoiceCommands.Command content1 =
                VoiceCommands.parse("assistir Duna no HBO Max");
        VoiceCommands.Command content2 =
                VoiceCommands.parse("procurar Matrix na Netflix");
        VoiceCommands.Command content3 = VoiceCommands.parse(
                "quero ver Breaking Bad no Prime Video");
        check(content1.type == VoiceCommands.Type.CONTENT_SEARCH
                && "duna".equals(content1.text)
                && "HBO Max".equals(content1.appName)
                && content2.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(content2.text)
                && "Netflix".equals(content2.appName)
                && content3.type == VoiceCommands.Type.CONTENT_SEARCH
                && "breaking bad".equals(content3.text)
                && "Prime Video".equals(content3.appName),
                "voz v2.1: titulo + servico");
        check(VoiceCommands.parse("assistir filme no HBO Max").type
                        == VoiceCommands.Type.PHONE_APP
                && VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse(
                        "assistir Duna no HBO Max no Chromecast").type
                        == VoiceCommands.Type.CONTENT_SEARCH
                && VoiceCommands.parse(
                        "quero ver My Little Pony").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz v2.1: generico/app/youtube nao viram conteudo");

        // --- v2.2 frases reais do Bruno (teste da v2.1.0)
        VoiceCommands.Command where1 = VoiceCommands.parse(
                "quero assistir Matrix tem algum lugar para assistir");
        check(where1.type == VoiceCommands.Type.WHERE_TO_WATCH
                && "matrix".equals(where1.text),
                "voz v2.2: tem algum lugar para assistir -> escolher servico");
        VoiceCommands.Command frase2 = VoiceCommands.parse(
                "na HBO tem algum filme do Matrix para mim assistir");
        check(frase2.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(frase2.text)
                && "HBO Max".equals(frase2.appName),
                "voz v2.2: na HBO tem algum filme do X para mim assistir");
        VoiceCommands.Command frase3 = VoiceCommands.parse(
                "quero assistir Matrix Verifique se tem na HBO");
        check(frase3.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(frase3.text)
                && "HBO Max".equals(frase3.appName),
                "voz v2.2: quero assistir X verifique se tem na HBO");
        VoiceCommands.Command frase4 = VoiceCommands.parse(
                "abre o Netflix e coloca Matrix");
        check(frase4.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(frase4.text)
                && "Netflix".equals(frase4.appName),
                "voz v2.2: abre o Netflix e coloca X");
        check(VoiceCommands.parse("assistir Duna no HBO Max").type
                        == VoiceCommands.Type.CONTENT_SEARCH
                && "duna".equals(VoiceCommands.parse(
                        "assistir Duna no HBO Max").text)
                && VoiceCommands.parse("quero ver My Little Pony").type
                        == VoiceCommands.Type.PLAY_YOUTUBE
                && "my little pony".equals(VoiceCommands.parse(
                        "quero ver My Little Pony").text)
                && "desenho do my little pony".equals(
                        VoiceCommands.parse(
                                "coloque desenho do My Little Pony").text)
                && VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse("quero assistir Pokémon").type
                        == VoiceCommands.Type.PLAY_YOUTUBE
                && "pokemon".equals(VoiceCommands.parse(
                        "quero assistir Pokémon").text),
                "voz v2.2: regressoes das frases anteriores");

        // --- v2.3 rotas de busca (intent primeiro + ciclo)
        java.util.List<ContentSearch.DeepLink> nfLinks =
                ContentSearch.searchVariants(
                        ContentSearch.byName("Netflix"), "Matrix");
        check(nfLinks.size() == 7
                && nfLinks.get(0).label.equals(
                        "https-busca-pacote")
                && nfLinks.get(0).url.equals(
                        "https://www.netflix.com/search?q=Matrix")
                && nfLinks.get(0).pinPackage
                && nfLinks.stream().anyMatch(v ->
                        "intent-busca".equals(v.label)
                                && "SEARCH".equals(v.action)
                                && "Matrix".equals(v.query))
                && !nfLinks.get(nfLinks.size() - 1).pinPackage,
                "conteudo v3.3: Netflix https com pacote primeiro");
        java.util.List<ContentSearch.DeepLink> mxLinks =
                ContentSearch.searchVariants(
                        ContentSearch.byName("HBO Max"), "Duna Parte 2");
        check(mxLinks.get(0).url.contains(
                        "play.max.com/search?q=")
                && mxLinks.stream().anyMatch(v -> v.url != null
                        && v.url.equals("hbomax://deeplink/search"
                                + "?q=Duna%20Parte%202"))
                && !mxLinks.get(mxLinks.size() - 1).pinPackage,
                "conteudo v3.3: Max play.max primeiro");
        java.util.List<ContentSearch.DeepLink> pv =
                ContentSearch.searchVariants(
                        ContentSearch.byName("Prime Video"), "Matrix");
        check(pv.get(0).url.equals("https://app.primevideo.com"
                        + "/search?phrase=Matrix")
                && pv.stream().anyMatch(v ->
                        "SEARCH".equals(v.action))
                && pv.stream().anyMatch(v -> v.url != null
                        && v.url.contains("amazon.com.br"))
                && pv.stream().anyMatch(v -> v.url != null
                        && v.url.startsWith("aiv://"))
                && !pv.get(pv.size() - 1).pinPackage
                && ContentSearch.searchVariants(
                        ContentSearch.byName("Netflix"), "filme")
                        .isEmpty(),
                "conteudo v2.3: Prime intents e enderecos em ordem");
        // Ciclo "tentar outro caminho" + preferida persistida
        check(ContentSearch.nextVariantIndex(0, 6) == 1
                && ContentSearch.nextVariantIndex(5, 6) == 0
                && ContentSearch.nextVariantIndex(-1, 6) == 0
                && ContentSearch.nextVariantIndex(0, 0) == -1,
                "conteudo v2.3: ciclo de caminhos");
        String pref = ContentSearch.withPreferredVariant(
                ContentSearch.withPreferredVariant("",
                        "Netflix", "nflx-busca"),
                "Prime Video", "aiv-busca");
        pref = ContentSearch.withPreferredVariant(pref,
                "Netflix", "intent-busca");
        check("intent-busca".equals(ContentSearch.preferredVariant(
                        pref, "Netflix"))
                && "aiv-busca".equals(ContentSearch.preferredVariant(
                        pref, "Prime Video"))
                && ContentSearch.preferredVariant(pref, "HBO Max")
                        == null
                && ContentSearch.orderedVariants(
                        ContentSearch.byName("Netflix"), "Matrix",
                        "nflx-busca").get(0).label
                        .equals("nflx-busca")
                && ContentSearch.orderedVariants(
                        ContentSearch.byName("Netflix"), "Matrix",
                        null).get(0).label.equals(
                                "https-busca-pacote"),
                "conteudo v2.3: caminho que funcionou fica primeiro");
        // Sinal de escuta (v2.3)
        VoiceUiState.State listening = VoiceUiState.listening();
        VoiceUiState.State partial = VoiceUiState.partial(
                VoiceUiState.rms(listening, 8f),
                "verifica se tem matrix");
        check(listening.visible()
                && listening.title().contains("Ouvindo")
                && partial.detail().contains("verifica se tem matrix")
                && partial.level == 5
                && partial.bars().length() == 5
                && VoiceUiState.rms(listening, -5f).level == 1
                && VoiceUiState.heard("abrir Netflix").title()
                        .contains("Entendi")
                && VoiceUiState.error("falhou").visible()
                && !VoiceUiState.idle().visible(),
                "voz v2.3: estado do sinal de escuta");
        // Roteamento sem dialogo: contexto decide a abertura direta
        DeviceContext.Service svcNf = DeviceContext.find(
                DeviceContext.merge(
                        java.util.Collections.singletonList(
                                new TvApps.TvApp(TvApps.NETFLIX_ID,
                                        "Netflix")),
                        java.util.Collections.singleton("Netflix")),
                "Netflix", null);
        check(DeviceContext.route(svcNf,
                        DeviceContext.Context.CHROMECAST)
                        == DeviceContext.Action.OPEN_PHONE_CAST
                && DeviceContext.route(svcNf,
                        DeviceContext.Context.SAMSUNG)
                        == DeviceContext.Action.OPEN_ON_TV,
                "contexto v2.2: abertura direta pelo aparelho selecionado");


        // --- v2.3 frase real do Bruno (teste da v2.2.0):
        // "Verifica se tem Matrix no Netflix" caia em LAUNCH e
        // perdia o titulo (a lista so tinha "verifique").
        VoiceCommands.Command verifica1 = VoiceCommands.parse(
                "Verifica se tem Matrix no Netflix");
        check(verifica1.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(verifica1.text)
                && "Netflix".equals(verifica1.appName),
                "voz v2.3: Verifica se tem X no Netflix busca X");
        VoiceCommands.Command verifica2 = VoiceCommands.parse(
                "verifica se tem Matrix na HBO");
        VoiceCommands.Command verifica3 = VoiceCommands.parse(
                "vê se tem Duna no Prime");
        VoiceCommands.Command verifica4 = VoiceCommands.parse(
                "confere se tem Matrix no Netflix");
        check(verifica2.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(verifica2.text)
                && "HBO Max".equals(verifica2.appName)
                && verifica3.type == VoiceCommands.Type.CONTENT_SEARCH
                && "duna".equals(verifica3.text)
                && "Prime Video".equals(verifica3.appName)
                && verifica4.type == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(verifica4.text)
                && "Netflix".equals(verifica4.appName),
                "voz v2.3: verifica/ve/confere se tem em qualquer servico");
        check(VoiceCommands.parse(
                        "Verifique se tem Matrix no prime vídeo").type
                        == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(VoiceCommands.parse(
                        "Verifique se tem Matrix no prime vídeo").text)
                && VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse("assistir Duna no HBO Max").type
                        == VoiceCommands.Type.CONTENT_SEARCH
                && "duna".equals(VoiceCommands.parse(
                        "assistir Duna no HBO Max").text)
                && VoiceCommands.parse(
                        "abre o Netflix e coloca Matrix").type
                        == VoiceCommands.Type.CONTENT_SEARCH
                && "matrix".equals(VoiceCommands.parse(
                        "abre o Netflix e coloca Matrix").text),
                "voz v2.3: regressoes (abrir app continua LAUNCH)");


        // --- v2.4 barra de progresso do Chromecast (qualquer receiver)
        String netflixMedia = "{\"type\":\"MEDIA_STATUS\",\"status\":[{"
                + "\"mediaSessionId\":7,\"playerState\":\"PAUSED\","
                + "\"currentTime\":754.2,\"supportedMediaCommands\":15,"
                + "\"media\":{\"contentId\":\"80100179\","
                + "\"streamType\":\"BUFFERED\",\"duration\":8160,"
                + "\"metadata\":{\"title\":\"Matrix\",\"subtitle\":"
                + "\"Filme\"}}}]}";
        CastProtocol.MediaStatus nfMedia =
                CastProtocol.parseMediaStatus(netflixMedia);
        check(nfMedia != null && nfMedia.hasSession() && !nfMedia.isPlaying()
                && "Matrix".equals(nfMedia.title)
                && Math.abs(nfMedia.duration - 8160) < 1e-9
                && nfMedia.supportedMediaCommands != null
                && nfMedia.supportedMediaCommands == 15
                && nfMedia.seekSupported() && nfMedia.canSeek() && !nfMedia.isLive()
                && nfMedia.diagSummary("Netflix").contains("Netflix")
                && nfMedia.diagSummary("Netflix").contains("seek=sim"),
                "progresso v2.4: MEDIA_STATUS Netflix pausado c/ seek");
        String hboLive = "{\"type\":\"MEDIA_STATUS\",\"status\":[{"
                + "\"mediaSessionId\":2,\"playerState\":\"PLAYING\","
                + "\"currentTime\":120,\"supportedMediaCommands\":1,"
                + "\"media\":{\"streamType\":\"LIVE\","
                + "\"metadata\":{\"title\":\"Jogo ao vivo\"}}}]}";
        CastProtocol.MediaStatus live =
                CastProtocol.parseMediaStatus(hboLive);
        check(live != null && live.isLive() && !live.canSeek()
                && !live.seekSupported()
                && live.describe().contains("ao vivo"),
                "progresso v2.4: ao vivo sem seek nao arrasta");
        CastProtocol.MediaStatus emptyStatus =
                CastProtocol.parseMediaStatus(
                        "{\"type\":\"MEDIA_STATUS\",\"status\":[]}");
        check(emptyStatus != null && !emptyStatus.hasSession(),
                "progresso v2.4: MEDIA_STATUS vazio = sem sessao");
        check("0:07".equals(PlaybackProgress.fmt(7))
                && "12:34".equals(PlaybackProgress.fmt(754))
                && "2:16:00".equals(PlaybackProgress.fmt(8160))
                && "--:--".equals(PlaybackProgress.fmt(-1)),
                "progresso v2.4: fmt m:ss e h:mm:ss");
        check(PlaybackProgress.startTarget() == 0
                && PlaybackProgress.middleTarget(8160) == 4080
                && PlaybackProgress.middleTarget(-1) == -1
                && PlaybackProgress.endTarget(8160) == 8150
                && PlaybackProgress.endTarget(60) == 57
                && PlaybackProgress.endTarget(-1) == -1,
                "progresso v2.4: alvos inicio/meio/quase-fim");
        check(PlaybackProgress.fractionTarget(0.5, 600) == 300
                && PlaybackProgress.fractionTarget(2, 600) == 600
                && PlaybackProgress.fractionTarget(-1, 600) == 0
                && PlaybackProgress.fractionTarget(0.5, -1) == -1
                && PlaybackProgress.deltaTarget(10, -30, 600) == 0
                && PlaybackProgress.deltaTarget(590, 30, 600) == 600
                && PlaybackProgress.clampSeek(-5, 600) == 0,
                "progresso v2.4: fracao/delta presos no video");
        check(Math.abs(PlaybackProgress.positionAt(100, "PLAYING",
                        1000, 3500, 600) - 102.5) < 1e-9
                && PlaybackProgress.positionAt(100, "PAUSED",
                        1000, 9000, 600) == 100
                && PlaybackProgress.positionAt(599, "PLAYING",
                        1000, 61000, 600) == 600
                && PlaybackProgress.positionAt(-1, "PLAYING",
                        0, 1000, 600) == -1,
                "progresso v2.4: interpolacao tocando, parado pausado");
        check(PlaybackProgress.seekSupported(null)
                && PlaybackProgress.seekSupported(15)
                && !PlaybackProgress.seekSupported(1)
                && PlaybackProgress.seekExplicitlyUnsupported(1)
                && !PlaybackProgress.seekExplicitlyUnsupported(null)
                && PlaybackProgress.canSeek(600, "BUFFERED", null)
                && !PlaybackProgress.canSeek(600, "LIVE", 15)
                && !PlaybackProgress.canSeek(-1, "BUFFERED", 15),
                "progresso v2.4: capacidade de seek do receiver");
        check(CastProtocol.mediaSeekJson(7, 4080, 3, false)
                        .contains("\"resumeState\":\"PLAYBACK_PAUSE\"")
                && CastProtocol.mediaSeekJson(7, 4080, 3, true)
                        .contains("\"resumeState\":\"PLAYBACK_START\""),
                "progresso v2.4: SEEK preserva play/pausa");
        check("start".equals(VoiceCommands.parse(
                        "voltar do início").text)
                && VoiceCommands.parse("voltar do início").type
                        == VoiceCommands.Type.CAST_SEEK
                && "middle".equals(VoiceCommands.parse(
                        "ir para o meio").text)
                && "end".equals(VoiceCommands.parse(
                        "ir para o fim").text)
                && "+30".equals(VoiceCommands.parse(
                        "avançar 30 segundos").text)
                && "-10".equals(VoiceCommands.parse(
                        "voltar 10 segundos").text)
                && "+30".equals(VoiceCommands.parse(
                        "avançar trinta segundos no Chromecast").text)
                && "-60".equals(VoiceCommands.parse(
                        "voltar um minuto").text),
                "voz v2.4: inicio/meio/fim/+-segundos");
        check("KEY_RETURN".equals(VoiceCommands.parse("voltar").key)
                && VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && VoiceCommands.parse("quero ver My Little Pony").type
                        == VoiceCommands.Type.PLAY_YOUTUBE,
                "voz v2.4: regressoes (voltar puro, abrir, assistir)");


        // --- v2.5 duração do YouTube + voz solta/buscar/vídeos
        String ytMedia = "{\"type\":\"MEDIA_STATUS\",\"status\":[{"
                + "\"mediaSessionId\":9,\"playerState\":\"PLAYING\","
                + "\"currentTime\":1004,\"supportedMediaCommands\":15,"
                + "\"media\":{\"contentId\":\"dQw4w9WgXcQ\","
                + "\"streamType\":\"BUFFERED\",\"metadata\":"
                + "{\"title\":\"My Little Pony\"}}}]}";
        CastProtocol.MediaStatus ytMs =
                CastProtocol.parseMediaStatus(ytMedia);
        check(ytMs != null && ytMs.duration <= 0
                && "dQw4w9WgXcQ".equals(ytMs.videoId)
                && ytMs.fieldsPresent.contains("contentId")
                && !ytMs.fieldsPresent.contains("duration")
                && ytMs.diagSummary("YouTube").contains("duracaoFonte="),
                "v2.5: YouTube sem duracao, videoId do contentId");
        check("abc123XYZ09".equals(CastProtocol.youtubeVideoIdOf(
                        "https://www.youtube.com/watch?v=abc123XYZ09"))
                && CastProtocol.youtubeVideoIdOf("lixo") == null,
                "v2.5: extrair videoId de URL");
        CastProtocol.MediaStatus altMs = CastProtocol.parseMediaStatus(
                "{\"type\":\"MEDIA_STATUS\",\"status\":[{\"mediaSessionId\":1,"
                + "\"playerState\":\"PLAYING\",\"currentTime\":10,"
                + "\"media\":{\"durationSeconds\":\"1320\","
                + "\"customData\":{\"videoId\":\"dQw4w9WgXcQ\"}}}]}");
        check(altMs != null && altMs.duration == 1320
                && "receiver:durationSeconds".equals(
                        altMs.durationSource)
                && "dQw4w9WgXcQ".equals(altMs.videoId),
                "v2.5: duracao alternativa + customData");
        check(YouTubePlay.parseDurationText("22:14") == 1334
                && YouTubePlay.parseDurationText("1:02:03") == 3723
                && YouTubePlay.parseDurationText("AO VIVO") == -1
                && YouTubePlay.parseLengthSeconds(
                        "{\"videoDetails\":{\"lengthSeconds\":"
                        + "\"1334\"}}") == 1334,
                "v2.5: lengthText e lengthSeconds");
        check(VoiceCommands.parse("My Little Pony").type
                        == VoiceCommands.Type.PLAY_YOUTUBE
                && "my little pony".equals(
                        VoiceCommands.parse("My Little Pony").text)
                && VoiceCommands.parse("buscar My Little Pony").type
                        == VoiceCommands.Type.SEARCH_TEXT
                && "my little pony".equals(VoiceCommands.parse(
                        "buscar My Little Pony").text)
                && VoiceCommands.parse(
                        "abrir vídeos do My Little Pony em português")
                        .type == VoiceCommands.Type.PLAY_YOUTUBE
                && VoiceCommands.parse(
                        "abrir vídeos do My Little Pony em português")
                        .text.contains("portugues")
                && VoiceCommands.parse("abrir Netflix").type
                        == VoiceCommands.Type.LAUNCH
                && "KEY_RETURN".equals(
                        VoiceCommands.parse("voltar").key)
                && VoiceCommands.parse("assistir Duna no HBO Max").type
                        == VoiceCommands.Type.CONTENT_SEARCH
                && VoiceCommands.parse(
                        "Verifica se tem Matrix no Netflix").type
                        == VoiceCommands.Type.CONTENT_SEARCH,
                "v2.5: voz titulo solto/buscar/videos + regressoes");
        check(VoiceCommands.parse("abrir catálogo da Netflix").type
                        == VoiceCommands.Type.OPEN_CATALOG
                && "Netflix".equals(VoiceCommands.parse(
                        "abrir catálogo da Netflix").appName)
                && VoiceCommands.parse("mostrar filmes do HBO Max")
                        .type == VoiceCommands.Type.OPEN_CATALOG
                && "HBO Max".equals(VoiceCommands.parse(
                        "mostrar filmes do HBO Max").appName),
                "v2.5: voz catalogo");
        VoiceUiState.State dots = VoiceUiState.rms(
                VoiceUiState.listening(), 8f);
        float[] heights = dots.dotHeights(3);
        check(heights.length == 4 && heights[0] > 0
                && VoiceUiState.DOT_COLORS.length == 4
                && VoiceUiState.processing(dots).phase
                        == VoiceUiState.Phase.PROCESSING
                && VoiceUiState.processing(dots)
                        .dotConvergence(2) > 0
                && VoiceUiState.error("x").dotHeights(9)[0] < 0.3f,
                "v2.5: pontos coloridos da escuta");

        // --- v2.5 catálogo TMDB + automático + cache
        String tmdb = "{\"results\":[{\"id\":11,\"title\":\"Duna\","
                + "\"release_date\":\"2024-02-28\",\"overview\":"
                + "\"Paul Atreides\",\"poster_path\":\"/duna.jpg\","
                + "\"media_type\":\"movie\",\"vote_average\":8.1,"
                + "\"genre_ids\":[878,12]},{\"id\":22,\"name\":"
                + "\"Série X\",\"first_air_date\":\"2025-01-01\","
                + "\"media_type\":\"tv\",\"genre_ids\":[16,10751]}]}";
        java.util.List<Catalog.Title> tmdbTitles =
                Catalog.parseTitles(tmdb, "HBO Max");
        check(tmdbTitles.size() == 2
                && "Duna".equals(tmdbTitles.get(0).name)
                && "2024".equals(tmdbTitles.get(0).year)
                && tmdbTitles.get(0).posterUrl.endsWith("/duna.jpg")
                && tmdbTitles.get(0).genres.contains(
                        "ficção científica")
                && tmdbTitles.get(1).genres.contains("animação"),
                "v2.5: parse TMDB com generos/poster");
        check(Catalog.serviceByName("Netflix").providerId == 8
                && Catalog.serviceByName("Prime Video").providerId == 9
                && Catalog.serviceByName("HBO Max").providerId == 1899
                && Catalog.novidadesUrl("Netflix", false, "K")
                        .contains("with_watch_providers=8")
                && Catalog.novidadesUrl("HBO Max", true, "K")
                        .contains("first_air_date.desc")
                && Catalog.novidadesUrl("Netflix", false, "K")
                        .contains("watch_region=BR"),
                "v2.5: provedores TMDB BR + novidades");
        check(Catalog.parseBrProviders("{\"results\":{\"BR\":"
                        + "{\"flatrate\":[{\"provider_name\":"
                        + "\"Netflix\"},{\"provider_name\":\"Max\"}]}}}")
                        .size() == 2
                && Catalog.curated("Netflix").size() == 6
                && Catalog.curated("Netflix").get(0).posterUrl == null
                && Catalog.cacheFresh(1000, 2000)
                && !Catalog.cacheFresh(1000,
                        1000 + Catalog.CACHE_TTL_MS + 1),
                "v2.5: provedores BR, curado sem poster falso, cache");
        java.util.List<Catalog.Title> roundTrip = Catalog.decodeTitles(
                Catalog.encodeTitles(tmdbTitles));
        check(roundTrip.size() == 2
                && roundTrip.get(0).genres.contains(
                        "ficção científica"),
                "v2.5: cache do catalogo ida e volta");
        Catalog.Probe tvFast = new Catalog.Probe(
                Catalog.Device.SAMSUNG, true, false, 100);
        Catalog.Probe castSlow = new Catalog.Probe(
                Catalog.Device.CHROMECAST, true, false, 900);
        Catalog.Probe castActive = new Catalog.Probe(
                Catalog.Device.CHROMECAST, true, true, 900);
        check(Catalog.decideAuto(tvFast, castSlow,
                        Catalog.Device.NONE, 0, 100000)
                        == Catalog.Device.SAMSUNG
                && Catalog.decideAuto(tvFast, castActive,
                        Catalog.Device.NONE, 0, 100000)
                        == Catalog.Device.CHROMECAST
                && Catalog.decideAuto(tvFast, castSlow,
                        Catalog.Device.CHROMECAST, 99000, 100000)
                        == Catalog.Device.CHROMECAST
                && Catalog.decideAuto(
                        Catalog.Probe.unavailable(
                                Catalog.Device.SAMSUNG),
                        Catalog.Probe.unavailable(
                                Catalog.Device.CHROMECAST),
                        Catalog.Device.NONE, 0, 0)
                        == Catalog.Device.NONE
                && Catalog.autoBadge(Catalog.Device.CHROMECAST,
                        null, "Chromecast da sala").contains("Chromecast da sala"),
                "v2.5: automatico primeiro/ativo/anti-troca");

        // --- v2.5 perfil/relatórios + heurística
        long now25 = System.currentTimeMillis();
        java.util.List<Profile.Event> events = new java.util.ArrayList<>();
        events = Profile.add(events, new Profile.Event("busca",
                "Netflix", "Matrix", "ficção científica", "tv",
                "voz", now25 - 1000), false);
        events = Profile.add(events, new Profile.Event("tocar",
                "Netflix", "Matrix", "ficção científica",
                "automatico", "catalogo", now25 - 2000), false);
        events = Profile.add(events, new Profile.Event("youtube",
                "YouTube", "My Little Pony em português", "animação",
                "chromecast", "voz", now25 - 3000), false);
        events = Profile.add(events, new Profile.Event("busca",
                "HBO Max", "Antigo", "drama", "tv", "voz",
                now25 - 40L * Profile.DAY_MS), false);
        check(Profile.inPeriod(events, 7, now25).size() == 3
                && Profile.topServices(events, 5).get(0).label
                        .equals("Netflix")
                && Profile.topGenres(events, 5).get(0).label
                        .equals("ficção científica")
                && Profile.byHour(events).length == 24
                && Profile.add(events, events.get(0), true).size()
                        == events.size()
                && Profile.decode(Profile.encode(events)).size()
                        == events.size()
                && Profile.reportText(events, 30, now25)
                        .contains("Netflix"),
                "v2.5: perfil agregacao/periodo/pausa/relatorio");
        Recommender.Taste taste = Recommender.learn(events,
                java.util.Collections.singletonList("animação"), now25);
        check(taste.styleLabels(3).contains("ficção científica")
                && Recommender.decay(now25 - 30L * Profile.DAY_MS, now25)
                        < 0.51
                && Recommender.signalWeight("tocar")
                        > Recommender.signalWeight("busca"),
                "v2.5: gosto aprendido + decaimento + pesos");
        Catalog.Title sciFi = new Catalog.Title();
        sciFi.name = "Ficção Nova";
        sciFi.year = "2026";
        sciFi.mediaType = "movie";
        sciFi.genres.add("ficção científica");
        sciFi.services.add("Netflix");
        Catalog.Title romance = new Catalog.Title();
        romance.name = "Romance Antigo";
        romance.year = "1990";
        romance.mediaType = "movie";
        romance.genres.add("romance");
        romance.services.add("Prime Video");
        java.util.List<Catalog.Title> ranked25 = Recommender.rank(
                java.util.Arrays.asList(romance, sciFi), taste, 2,
                2026);
        check(ranked25.get(0) == sciFi
                && Recommender.explain(sciFi, taste, events, 2026)
                        .toString().contains("ficção"),
                "v2.5: ranking Para voce + explicacao");
        java.util.List<Profile.Event> negative = new java.util.ArrayList<>(
                events);
        negative.add(new Profile.Event("nao_interesse", "Netflix",
                "Ficção Nova", "ficção científica", "tv",
                "catalogo", now25));
        check(Recommender.rank(java.util.Arrays.asList(sciFi, romance),
                        Recommender.learn(negative, null, now25), 2,
                        2026).get(0) == romance,
                "v2.5: feedback negativo tira da sugestao");
        Catalog.Title sameA = new Catalog.Title();
        sameA.name = "Saga: Parte 1";
        sameA.genres.add("drama");
        sameA.services.add("Netflix");
        Catalog.Title sameB = new Catalog.Title();
        sameB.name = "Saga: Parte 2";
        sameB.genres.add("drama");
        sameB.services.add("Netflix");
        Catalog.Title other = new Catalog.Title();
        other.name = "Outro Filme";
        other.genres.add("comédia");
        other.services.add("HBO Max");
        java.util.List<Catalog.Title> diverse = Recommender.rank(
                java.util.Arrays.asList(sameA, sameB, other),
                Recommender.learn(new java.util.ArrayList<>(),
                        java.util.Collections.singletonList("drama"),
                        now25), 3, 2026);
        check(diverse.size() == 3 && diverse.get(1) == other,
                "v2.5: diversidade evita mesma franquia seguida");
        check(Recommender.learn(new java.util.ArrayList<>(),
                        java.util.Collections.singletonList("terror"),
                        now25).styleLabels(1).get(0).equals("terror"),
                "v2.5: comeco frio pelo seletor de gosto");


        // --- v2.6 tema claro/escuro/automatico + forma quadrada
        check(Theme.parseMode(null).equals(Theme.AUTO)
                && Theme.parseMode("lixo").equals(Theme.AUTO)
                && Theme.parseMode("escuro").equals(Theme.DARK)
                && Theme.resolveDark(Theme.AUTO, true)
                && !Theme.resolveDark(Theme.AUTO, false)
                && Theme.resolveDark(Theme.DARK, false)
                && !Theme.resolveDark(Theme.LIGHT, true),
                "v2.6 tema: automatico segue sistema, manual manda");
        check(Theme.nextMode(Theme.AUTO).equals(Theme.DARK)
                && Theme.nextMode(Theme.DARK).equals(Theme.LIGHT)
                && Theme.nextMode(Theme.LIGHT).equals(Theme.AUTO)
                && Theme.label(Theme.DARK).equals("Escuro"),
                "v2.6 tema: ciclo do toque rapido + rotulos");
        Theme.Palette darkPal = Theme.dark();
        Theme.Palette lightPal = Theme.light();
        check(Theme.contrast(darkPal.txt, darkPal.card) >= 4.5
                && Theme.contrast(darkPal.mut, darkPal.card) >= 4.5
                && Theme.contrast(darkPal.acc, darkPal.btn) >= 4.5
                && Theme.contrast(darkPal.onAcc, darkPal.acc) >= 4.5
                && Theme.contrast(darkPal.onOk, darkPal.ok) >= 4.5
                && Theme.contrast(darkPal.bad, darkPal.powerBg) >= 4.5
                && Theme.contrast(darkPal.warn, darkPal.tonalYellow)
                        >= 4.5
                && Theme.contrast(lightPal.txt, lightPal.card) >= 4.5
                && Theme.contrast(lightPal.mut, lightPal.card) >= 4.5,
                "v2.6 tema: contraste AA nos dois temas");
        check(Theme.CARD_RADIUS_DP == 12
                && Theme.BUTTON_RADIUS_DP == 10
                && Theme.CHIP_RADIUS_DP == 8
                && Theme.TILE_RADIUS_DP == 12
                && Theme.shade(0xFF808080, 0.5) > 0xFF808080
                && Theme.shade(0xFF808080, -0.5) < 0xFF808080,
                "v2.6 forma: cantos menores + degradê 3D");

        // --- v2.6 minhas buscas no YouTube + lista persistente
        java.util.List<VideoHistory.SearchRecord> ytSearches =
                new java.util.ArrayList<>();
        ytSearches = VideoHistory.addSearchRecord(ytSearches,
                new VideoHistory.SearchRecord("My Little Pony",
                        1000, "chromecast", "voz", 10, "", ""), 30);
        ytSearches = VideoHistory.addSearchRecord(ytSearches,
                new VideoHistory.SearchRecord("Pokémon",
                        2000, "tv", "digitado", 8, "", ""), 30);
        ytSearches = VideoHistory.markChosen(ytSearches, "pokemon",
                "abc12345678", "Pokémon desenho");
        check(ytSearches.size() == 2
                && ytSearches.get(0).query.equals("Pokémon")
                && ytSearches.get(0).chosenVideoId.equals("abc12345678")
                && ytSearches.get(0).detailLabel().contains("8 vídeos")
                && ytSearches.get(0).detailLabel().contains("TV Samsung"),
                "v2.6 buscas: registro + escolhido + detalhe");
        ytSearches = VideoHistory.addSearchRecord(ytSearches,
                new VideoHistory.SearchRecord("pokemon",
                        3000, "chromecast", "historico", 9, "", ""), 30);
        check(ytSearches.size() == 2
                && ytSearches.get(0).whenMs == 3000
                && ytSearches.get(0).resultCount == 9
                && ytSearches.get(0).chosenTitle.equals("Pokémon desenho"),
                "v2.6 buscas: repetir atualiza sem duplicar/perder escolhido");
        check(VideoHistory.decodeSearchRecords(
                        VideoHistory.encodeSearchRecords(ytSearches))
                        .size() == 2
                && VideoHistory.removeSearch(ytSearches, "My Little Pony")
                        .size() == 1
                && VideoHistory.decodeSearchRecords("\t\t").isEmpty(),
                "v2.6 buscas: serializacao + apagar uma");
        java.util.List<VideoHistory.SearchRecord> seeded =
                VideoHistory.seedSearchRecords(
                        new java.util.ArrayList<>(),
                        java.util.Collections.singletonList(
                                new VideoHistory.Entry("vid12345678",
                                        "Billy e Mandy ep", "CN",
                                        "11:00", "", "Billy e Mandy",
                                        5000)),
                        java.util.Arrays.asList("Matrix", "billy e mandy"),
                        30);
        check(seeded.size() == 2
                && seeded.get(0).chosenTitle.equals("Billy e Mandy ep")
                && seeded.get(1).query.equals("Matrix"),
                "v2.6 buscas: semeia do historico antigo sem duplicar");
        java.util.List<YouTubePlay.VideoResult> ytResults =
                java.util.Arrays.asList(
                        new YouTubePlay.VideoResult("aaaaaaaaaaa",
                                "Video A", "Canal", "10:00", ""),
                        new YouTubePlay.VideoResult("bbbbbbbbbbb",
                                "Video B", "Canal", "5:00", ""));
        VideoHistory.ResultsState restored = VideoHistory.decodeResults(
                VideoHistory.encodeResults("desenho", "bbbbbbbbbbb",
                        ytResults));
        check(restored.query.equals("desenho")
                && restored.results.size() == 2
                && restored.playingIndex() == 1
                && VideoHistory.decodeResults("lixo").results.isEmpty(),
                "v2.6 lista: ultima busca/resultados/tocando restauram");

        // --- v2.6 propaganda: parse explicito + gating do pular
        String adJson = "{\"type\":\"MEDIA_STATUS\",\"status\":[{"
                + "\"mediaSessionId\":3,\"playerState\":\"PLAYING\","
                + "\"currentTime\":42,\"supportedMediaCommands\":515,"
                + "\"breakStatus\":{\"breakId\":\"b1\","
                + "\"breakClipId\":\"bc1\",\"currentBreakTime\":7,"
                + "\"currentBreakClipTime\":7,\"whenSkippable\":5},"
                + "\"media\":{\"contentId\":\"x\","
                + "\"metadata\":{\"title\":\"Video\"}}}]}";
        CastProtocol.MediaStatus adMs =
                CastProtocol.parseMediaStatus(adJson);
        check(adMs != null && adMs.adPlaying && adMs.canSkipAd()
                && adMs.skipAdSupported()
                && adMs.fieldsPresent.contains("breakStatus")
                && CastProtocol.mediaSkipAdJson(3, 9)
                        .contains("\"SKIP_AD\""),
                "v2.6 propaganda: breakStatus + SKIP_AD oficial");
        String adEarlyJson = adJson.replace(
                "\"currentBreakClipTime\":7",
                "\"currentBreakClipTime\":2");
        CastProtocol.MediaStatus adEarly =
                CastProtocol.parseMediaStatus(adEarlyJson);
        check(adEarly.adPlaying && !adEarly.canSkipAd()
                && AdGuard.secondsUntilSkippable(
                        adEarly.whenSkippable,
                        adEarly.currentBreakClipTime) == 3,
                "v2.6 propaganda: antes do whenSkippable nao pula");
        String noAdJson = "{\"type\":\"MEDIA_STATUS\",\"status\":[{"
                + "\"mediaSessionId\":3,\"playerState\":\"PLAYING\","
                + "\"supportedMediaCommands\":515,"
                + "\"media\":{\"metadata\":{\"title\":"
                + "\"Propaganda enganosa no titulo\"}}}]}";
        CastProtocol.MediaStatus noAd =
                CastProtocol.parseMediaStatus(noAdJson);
        check(noAd != null && !noAd.adPlaying && !noAd.canSkipAd()
                && !AdGuard.skipAllowed(true, null, 0, 10)
                && !AdGuard.skipAllowed(true, 3, 0, 10),
                "v2.6 propaganda: sem campo explicito nao adivinha");
        String emptyBreakJson = noAdJson.replace(
                "\"supportedMediaCommands\":515,",
                "\"supportedMediaCommands\":515,\"breakStatus\":{},");
        check(!CastProtocol.parseMediaStatus(emptyBreakJson).adPlaying,
                "v2.6 propaganda: breakStatus vazio = sem anuncio");

        // --- v2.6 propaganda: silenciar/restaurar com respeito
        AdGuard.Machine machine = new AdGuard.Machine();
        check(machine.onStatus(true, false, true, "bc1", false, false)
                        == AdGuard.Action.MUTE
                && machine.mutedByUs()
                && machine.onStatus(true, false, true, "bc1", true,
                        false) == AdGuard.Action.NONE
                && machine.onStatus(true, false, false, null, true,
                        false) == AdGuard.Action.UNMUTE
                && !machine.mutedByUs(),
                "v2.6 propaganda: silencia e restaura o som");
        AdGuard.Machine respect = new AdGuard.Machine();
        respect.onStatus(true, false, true, "bc1", false, false);
        respect.onStatus(true, false, true, "bc1", true, false);
        check(respect.onStatus(true, false, true, "bc1", false, false)
                        == AdGuard.Action.NONE
                && respect.onStatus(true, false, false, null, false,
                        false) == AdGuard.Action.NONE,
                "v2.6 propaganda: desmudo manual e respeitado");
        AdGuard.Machine alreadyMuted = new AdGuard.Machine();
        check(alreadyMuted.onStatus(true, false, true, "bc1", true,
                        false) == AdGuard.Action.NONE
                && alreadyMuted.onStatus(true, false, false, null,
                        true, false) == AdGuard.Action.NONE,
                "v2.6 propaganda: ja estava mudo, nao desmuta depois");

        // --- v2.6 vigia: tenta repetido com limite, para certo
        AdGuard.Watcher watcher = new AdGuard.Watcher();
        check(!watcher.tick(0, true, true, false, "bc1")
                && watcher.tick(1000, true, true, true, "bc1")
                && !watcher.tick(1500, true, true, true, "bc1")
                && watcher.tick(2000, true, true, true, "bc1")
                && watcher.attempts() == 2 && watcher.trying(),
                "v2.6 vigia: tenta 1x/s quando libera o pular");
        check(!watcher.tick(3000, true, false, false, null)
                && watcher.skippedLastAd() && !watcher.trying(),
                "v2.6 vigia: propaganda acabou = pulada, para");
        AdGuard.Watcher capped = new AdGuard.Watcher();
        int tries = 0;
        for (int i = 0; i < 100; i++) {
            if (capped.tick(i * 1000L, true, true, true, "bc9")) {
                tries++;
            }
        }
        check(tries == AdGuard.Watcher.MAX_ATTEMPTS_PER_CLIP
                && !capped.tick(200000, false, true, true, "bc9"),
                "v2.6 vigia: teto de tentativas + desligado nao tenta");
        AdGuard.Watcher nonSkippable = new AdGuard.Watcher();
        check(!nonSkippable.tick(0, true, true, false, "bc2")
                && nonSkippable.attempts() == 0
                && !nonSkippable.trying(),
                "v2.6 vigia: nao-pulavel nao forca nada");

        // --- v3.4.1 acelerar propaganda: protocolo + parse
        String rateJson = CastProtocol.mediaSetPlaybackRateJson(3, 2.0, 9);
        CastProtocol.MediaStatus rateMs = CastProtocol.parseMediaStatus(
                adJson.replace("\"currentTime\":42,",
                        "\"currentTime\":42,\"playbackRate\":2.0,"));
        check(rateJson.contains("\"SET_PLAYBACK_RATE\"")
                && rateJson.contains("\"playbackRate\":2.00")
                && CastProtocol.mediaSetPlaybackRateJson(3, 99, 9)
                        .contains("\"playbackRate\":10.00")
                && rateMs.playbackRate == 2.0
                && rateMs.fieldsPresent.contains("playbackRate")
                && rateMs.diagSummary("YouTube")
                        .contains("velocidade=2.00x")
                && adMs.playbackRate == -1,
                "v3.4.1 velocidade: SET_PLAYBACK_RATE + parse");
        // Automático: anuncia -> 2x, aceita -> para, fim -> 1.0
        AdGuard.RateMachine autoRate = new AdGuard.RateMachine();
        check(autoRate.tick(0, true, true, "bc1", "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.SEND_FAST
                && autoRate.tick(1000, true, true, "bc1", "PLAYING",
                        true, 1.0)
                        == AdGuard.RateMachine.Decision.NONE
                && autoRate.tick(2000, true, true, "bc1", "PLAYING",
                        true, 2.0)
                        == AdGuard.RateMachine.Decision.NONE
                && autoRate.accepted()
                && autoRate.tick(3000, true, false, null, "PLAYING",
                        true, 2.0)
                        == AdGuard.RateMachine.Decision.SEND_NORMAL
                && !autoRate.active(),
                "v3.4.1 velocidade: auto aceita e restaura no fim");
        // Ignorado: continua 1x apos tentativas -> status honesto,
        // pausar restaura; desligado nao comeca sozinho.
        AdGuard.RateMachine ignoredRate = new AdGuard.RateMachine();
        ignoredRate.tick(0, true, true, "bc2", "PLAYING", true, 1.0);
        ignoredRate.tick(2000, true, true, "bc2", "PLAYING", true, 1.0);
        ignoredRate.tick(4000, true, true, "bc2", "PLAYING", true, 1.0);
        check(ignoredRate.ignored()
                && ignoredRate.statusText().contains("ignorou")
                && ignoredRate.tick(5000, true, true, "bc2",
                        "PAUSED", true, 1.0)
                        == AdGuard.RateMachine.Decision.SEND_NORMAL
                && new AdGuard.RateMachine().tick(0, false, true,
                        "bc2", "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.NONE,
                "v3.4.1 velocidade: ignorado detectado, pausa restaura");
        // Manual: 60s e volta; botao de novo volta; sessao fim limpa.
        AdGuard.RateMachine manualRate = new AdGuard.RateMachine();
        check(manualRate.startManual(0)
                        == AdGuard.RateMachine.Decision.SEND_FAST
                && manualRate.tick(59000, false, false, null,
                        "PLAYING", true, -1)
                        == AdGuard.RateMachine.Decision.SEND_FAST
                && manualRate.tick(60000, false, false, null,
                        "PLAYING", true, -1)
                        == AdGuard.RateMachine.Decision.SEND_NORMAL
                && !manualRate.active(),
                "v3.4.1 velocidade: manual expira em 60s e restaura");
        AdGuard.RateMachine stopRate = new AdGuard.RateMachine();
        stopRate.startManual(0);
        check(stopRate.stop()
                        == AdGuard.RateMachine.Decision.SEND_NORMAL
                && stopRate.stop()
                        == AdGuard.RateMachine.Decision.NONE,
                "v3.4.1 velocidade: voltar ao normal uma vez so");
        check(VoiceCommands.parse("acelera a propaganda").type
                        == VoiceCommands.Type.CAST_AD_SPEED
                && VoiceCommands.parse("acelerar propaganda").type
                        == VoiceCommands.Type.CAST_AD_SPEED,
                "v3.4.1 voz: acelera a propaganda");

        // --- v3.5.0 heuristica: assinatura do diagnostico real
        // Principal 12:38 seek sim em 9:46 -> 0:06 seek nao
        // posicao zerada (2 confirmacoes) -> volta 9:46/12:38.
        AdGuard.HeuristicDetector heur =
                new AdGuard.HeuristicDetector();
        check(heur.tick(0, 1000, true, true, true, "PLAYING",
                        758, 586, false, false, "Rick and Morty",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && heur.tick(1000, 2000, true, true, true,
                        "BUFFERING", -1, 1, true, false,
                        "Rick and Morty", "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && !heur.heuristicAd(),
                "v3.5 heuristica: principal + buffering nao dispara");
        check(heur.tick(2000, 3000, true, true, true, "BUFFERING",
                        6, 2, true, false, "Rick and Morty",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && heur.candidateCount() == 1
                && heur.tick(2500, 3000, true, true, true,
                        "BUFFERING", 6, 2, true, false,
                        "Rick and Morty", "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && heur.candidateCount() == 1,
                "v3.5 heuristica: 1 confirmacao + repetido nao conta");
        check(heur.tick(3000, 4000, true, true, true, "PLAYING",
                        6, 3, true, false, "Rick and Morty",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.STARTED
                && heur.heuristicAd()
                && heur.remainingSeconds(3) == 3
                && heur.evidence().contains("principal=12:38")
                && heur.evidence().contains("segmento=0:06")
                && heur.evidence().contains("seek=nao"),
                "v3.5 heuristica: 2 confirmacoes detecta 6s");
        check(heur.tick(4000, 5000, true, true, true, "BUFFERING",
                        -1, 3, true, false, "Rick and Morty",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && heur.heuristicAd()
                && heur.tick(9000, 6000, true, true, true,
                        "PLAYING", 758, 586, false, false,
                        "Rick and Morty", "videoMain1")
                        == AdGuard.HeuristicDetector.Event.ENDED
                && !heur.heuristicAd()
                && heur.lastAdElapsedSeconds() == 6,
                "v3.5 heuristica: fim restaura, duracao registrada");
        // Falsos positivos: curto escolhido sem principal,
        // curto com seek, nao-YouTube, live, desligado.
        AdGuard.HeuristicDetector shortChosen =
                new AdGuard.HeuristicDetector();
        check(shortChosen.tick(0, 1000, true, true, true,
                        "PLAYING", 30, 1, true, false, "Curto",
                        "shortVideo")
                        == AdGuard.HeuristicDetector.Event.NONE
                && shortChosen.tick(1000, 2000, true, true, true,
                        "PLAYING", 30, 2, true, false, "Curto",
                        "shortVideo")
                        == AdGuard.HeuristicDetector.Event.NONE
                && !shortChosen.heuristicAd(),
                "v3.5 heuristica: curto escolhido nao dispara");
        AdGuard.HeuristicDetector seekShort =
                new AdGuard.HeuristicDetector();
        seekShort.tick(0, 1000, true, true, true, "PLAYING",
                758, 100, false, false, "Longo", "videoMain1");
        check(seekShort.tick(1000, 2000, true, true, true,
                        "PLAYING", 45, 1, false, false, "Curto",
                        "shortVideo")
                        == AdGuard.HeuristicDetector.Event.NONE
                && seekShort.tick(2000, 3000, true, true, true,
                        "PLAYING", 45, 2, false, false, "Curto",
                        "shortVideo")
                        == AdGuard.HeuristicDetector.Event.NONE
                && seekShort.tick(3000, 4000, true, false, true,
                        "PLAYING", 6, 1, true, false, "Longo",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && seekShort.tick(4000, 5000, true, true, true,
                        "PLAYING", 6, 1, true, true, "Longo",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && !seekShort.heuristicAd(),
                "v3.5 heuristica: seek/outro app/live nao dispara");
        // 75s so com evidencia forte; "Nao e propaganda" suprime
        // o segmento e o proximo anuncio igual volta a detectar.
        AdGuard.HeuristicDetector strong =
                new AdGuard.HeuristicDetector();
        strong.tick(0, 1000, true, true, true, "PLAYING",
                758, 586, false, false, "Longo", "videoMain1");
        check(strong.tick(1000, 2000, true, true, true, "PLAYING",
                        75, 2, true, false, "Longo", "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && strong.tick(2000, 3000, true, true, true,
                        "PLAYING", 75, 3, true, false, "Longo",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.STARTED
                && strong.suppressCurrent(3000)
                        == AdGuard.HeuristicDetector.Event.ENDED
                && strong.tick(4000, 4000, true, true, true,
                        "PLAYING", 75, 4, true, false, "Longo",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.NONE
                && !strong.heuristicAd(),
                "v3.5 heuristica: 75s forte + nao-e-propaganda");
        // Desligar no meio encerra (restaura); posicao alem do
        // segmento encerra (transicao 9:46/0:06 real).
        AdGuard.HeuristicDetector offMid =
                new AdGuard.HeuristicDetector();
        offMid.tick(0, 1000, true, true, true, "PLAYING",
                758, 586, false, false, "Longo", "videoMain1");
        offMid.tick(1000, 2000, true, true, true, "PLAYING",
                6, 1, true, false, "Longo", "videoMain1");
        offMid.tick(2000, 3000, true, true, true, "PLAYING",
                6, 2, true, false, "Longo", "videoMain1");
        check(offMid.heuristicAd()
                && offMid.tick(3000, 4000, false, true, true,
                        "PLAYING", 6, 3, true, false, "Longo",
                        "videoMain1")
                        == AdGuard.HeuristicDetector.Event.ENDED
                && !offMid.heuristicAd(),
                "v3.5 heuristica: desligar no meio restaura");



        // --- v3.5.1 gate SKIP_AD: heuristico manda de verdade
        check(AdGuard.skipSendAllowed(true, true, false)
                && AdGuard.skipSendAllowed(true, false, true)
                && !AdGuard.skipSendAllowed(true, false, false)
                && !AdGuard.skipSendAllowed(false, true, true),
                "v3.5.1 gate: anunciado ou heuristico manda SKIP_AD");
        // --- v3.5.1 retomada: sem seek durante propaganda
        check(!AdGuard.resumeSeekAllowed(true, false, 758, 758,
                        false, 588)
                && !AdGuard.resumeSeekAllowed(false, true, 758,
                        758, false, 588)
                && !AdGuard.resumeSeekAllowed(false, false, 6,
                        758, false, 588)
                && !AdGuard.resumeSeekAllowed(false, false, 15,
                        758, false, 10)
                && !AdGuard.resumeSeekAllowed(false, false, 758,
                        758, true, 588)
                && AdGuard.resumeSeekAllowed(false, false, 758,
                        758, false, 588)
                && AdGuard.resumeSeekAllowed(false, false, -1,
                        -1, false, 588),
                "v3.5.1 retomada: suprime no anuncio, libera no principal");
        // --- v3.5.1 velocidade 10x: pedido, cap e ignorada
        check(AdGuard.RateMachine.FAST_RATE == 10.0
                && CastProtocol.mediaSetPlaybackRateJson(3, 10.0, 9)
                        .contains("\"playbackRate\":10.00")
                && CastProtocol.mediaSetPlaybackRateJson(3, 99, 9)
                        .contains("\"playbackRate\":10.00"),
                "v3.5.1 velocidade: pede 10x no protocolo");
        AdGuard.RateMachine cappedRate = new AdGuard.RateMachine();
        cappedRate.tick(0, true, true, "bc9", "PLAYING", true, 1.0);
        check(cappedRate.tick(2000, true, true, "bc9", "PLAYING",
                        true, 2.0)
                        == AdGuard.RateMachine.Decision.NONE
                && cappedRate.accepted()
                && cappedRate.lastObservedRate() == 2.0
                && cappedRate.statusText().contains("acelerada 2x")
                && cappedRate.statusText().contains("pedido 10x"),
                "v3.5.1 velocidade: capado mostra velocidade real");
        AdGuard.RateMachine ignoredSession =
                new AdGuard.RateMachine();
        ignoredSession.tick(0, true, true, "bc10", "PLAYING",
                true, 1.0);
        ignoredSession.tick(2000, true, true, "bc10", "PLAYING",
                true, 1.0);
        check(ignoredSession.tick(4000, true, true, "bc10",
                        "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.NONE
                && ignoredSession.ignored()
                && ignoredSession.ignoredThisSession()
                && ignoredSession.tick(6000, true, true, "bc10",
                        "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.NONE
                && ignoredSession.attempts() == 2
                && ignoredSession.tick(8000, true, false, null,
                        "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.SEND_NORMAL
                && ignoredSession.tick(10000, true, true, "bc11",
                        "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.NONE
                && !ignoredSession.active(),
                "v3.5.1 velocidade: ignorada para retries na sessao");
        check(ignoredSession.startManual(12000)
                        == AdGuard.RateMachine.Decision.SEND_FAST,
                "v3.5.1 velocidade: manual ainda pode tentar");
        ignoredSession.tick(14000, false, false, null, "IDLE",
                false, -1);
        check(!ignoredSession.ignoredThisSession()
                && ignoredSession.tick(16000, true, true, "bc12",
                        "PLAYING", true, 1.0)
                        == AdGuard.RateMachine.Decision.SEND_FAST,
                "v3.5.1 velocidade: sessao nova rearma automatico");

        // --- v3.0 organização simples x avançado (Settings)
        check(Settings.SECTIONS.length == 4
                && "configuracoes".equals(Settings.SECTIONS[3]),
                "v3.0 navegacao com 4 secoes");
        check("catalogo".equals(Settings.normalizeSection("apps"))
                && "configuracoes".equals(
                        Settings.normalizeSection("mais"))
                && "catalogo".equals(
                        Settings.normalizeSection("assistir"))
                && "inicio".equals(Settings.normalizeSection(null)),
                "v3.0 secoes antigas normalizadas");
        check(!Settings.showScanner(false, true)
                && Settings.showScanner(false, false)
                && Settings.showScanner(true, true),
                "v3.0 scanner so avancado ou primeiro uso");
        check(Settings.showAdStatusInControl(true)
                && !Settings.showAdStatusInControl(false)
                && Settings.showInstallQueue(true)
                && !Settings.showInstallQueue(false),
                "v3.2 propaganda sempre visivel no Controle cast");
        check(Settings.showSamsungControls(true, false)
                && !Settings.showSamsungControls(true, true)
                && Settings.showCastControls(true, true)
                && !Settings.showCastControls(true, false),
                "v3.0 controles pelo contexto do aparelho");
        check(AppVersion.changelog().get(16).versionCode == 18,
                "v3.0 historico preservado");


        // --- v3.1 atualização automática
        String sha = "a".repeat(64);
        UpdateManifest upd = UpdateManifest.parse(
                "{\"versionCode\":21,\"versionName\":\"3.2.0\","
                + "\"apkUrl\":\"https://github.com/u/r/releases/"
                + "download/v3.2.0/controle-tv-bruno.apk\","
                + "\"sha256\":\"" + sha + "\",\"sizeBytes\":123456,"
                + "\"notes\":\"novidades\"}");
        check(upd != null && upd.versionCode == 21
                && upd.decide(20)
                        == UpdateManifest.Decision.UPDATE_AVAILABLE
                && upd.decide(21)
                        == UpdateManifest.Decision.UP_TO_DATE
                && upd.decide(22)
                        == UpdateManifest.Decision.UP_TO_DATE,
                "v3.1 update: manifesto + sem downgrade");
        check(UpdateManifest.parse(
                        "{\"versionCode\":21,\"apkUrl\":"
                        + "\"http://x.com/a.apk\",\"sha256\":\""
                        + sha + "\"}") == null
                && UpdateManifest.parse(
                        "{\"versionCode\":21,\"apkUrl\":"
                        + "\"https://x.com/a.apk\"}") == null
                && UpdateManifest.parse("lixo") == null
                && UpdateManifest.parse(null) == null,
                "v3.1 update: exige https + sha256");
        UpdateManifest gated = UpdateManifest.parse(
                "{\"versionCode\":22,\"versionName\":\"4.0.0\","
                + "\"apkUrl\":\"https://x.com/a.apk\",\"sha256\":\""
                + sha + "\",\"minVersionCode\":21}");
        check(gated != null && gated.decide(19)
                        == UpdateManifest.Decision.NEEDS_INTERMEDIATE
                && gated.decide(21)
                        == UpdateManifest.Decision.UPDATE_AVAILABLE,
                "v3.1 update: versao intermediaria");
        check(!UpdatePolicy.shouldAutoCheck(true, "", 0, 99999999)
                && UpdatePolicy.shouldAutoCheck(true,
                        "https://x.com/update.json", 0, 99999999)
                && !UpdatePolicy.shouldAutoCheck(true,
                        "https://x.com/update.json",
                        1000, 1000 + 3600000)
                && !UpdatePolicy.shouldAutoCheck(false,
                        "https://x.com/update.json", 0, 99999999),
                "v3.1 update: throttle 12h do auto-check");
        check(UpdatePolicy.isSnoozed(20, 20, 5000, 4000)
                && !UpdatePolicy.isSnoozed(20, 20, 5000, 6000)
                && !UpdatePolicy.isSnoozed(21, 20, 5000, 4000),
                "v3.1 update: snooze 24h por versao");
        check("https://raw.githubusercontent.com/usuario-exemplo/"
                        .concat("controle-tv/main/update.json")
                        .equals(UpdatePolicy.githubManifestUrl(
                                "usuario-exemplo", "controle-tv"))
                && UpdatePolicy.githubManifestUrl("a/b", "x")
                        == null
                && UpdatePolicy.githubManifestUrl("ok", "..")
                        == null
                && UpdatePolicy.githubReleaseApkUrl(
                                "usuario-exemplo", "controle-tv", "3.1.0")
                        .contains("/releases/download/v3.1.0/"),
                "v3.1 update: GitHub usuario/repositorio");
        check(UpdatePolicy.redactUrl(
                        "https://x.com/a.apk?token=segredo#frag")
                        .equals("https://x.com/a.apk")
                && !UpdatePolicy.isHttpsUrl(
                        "https://user:pass@x.com/a.apk"),
                "v3.1 update: diagnostico sem token");
        try {
            byte[] updFixture = "controle-tv".getBytes("UTF-8");
            String digest = UpdatePolicy.sha256Hex(updFixture);
            check(digest.length() == 64
                    && UpdatePolicy.verifySha256(
                            new java.io.ByteArrayInputStream(
                                    updFixture), digest)
                    && !UpdatePolicy.verifySha256(
                            new java.io.ByteArrayInputStream(
                                    updFixture), sha),
                    "v3.1 update: sha256 confere updFixture");
        } catch (Exception e) {
            check(false, "v3.1 update: sha256 excecao");
        }

        // --- v3.1 mic/orb de escuta
        VoiceUiState.State quiet = VoiceUiState.rms(
                VoiceUiState.listening(), -2f);
        VoiceUiState.State loud = VoiceUiState.rms(
                VoiceUiState.listening(), 9f);
        check(loud.orbScale(10) > quiet.orbScale(10)
                && loud.ringScale(30, 0) >= quiet.ringScale(30, 0)
                && VoiceUiState.processing(loud).orbitAngle(10)
                        > loud.orbitAngle(10)
                && "Ouvindo...".equals(loud.title())
                && "Entendi ✓".equals(
                        VoiceUiState.heard("netflix").title()),
                "v3.1 orb: RMS escala aneis + estados");

        // --- v3.1 Início: identificação e hub
        check(DeviceHome.decide(true, false, false,
                        DeviceHome.Device.NONE,
                        DeviceHome.Device.NONE).presence
                        == DeviceHome.Presence.SEARCHING
                && DeviceHome.decide(false, true, false,
                        DeviceHome.Device.SAMSUNG,
                        DeviceHome.Device.NONE).selected
                        == DeviceHome.Device.SAMSUNG
                && DeviceHome.decide(false, false, true,
                        DeviceHome.Device.CHROMECAST,
                        DeviceHome.Device.NONE).selected
                        == DeviceHome.Device.CHROMECAST
                && DeviceHome.decide(false, false, false,
                        DeviceHome.Device.NONE,
                        DeviceHome.Device.NONE).presence
                        == DeviceHome.Presence.NONE,
                "v3.1 inicio: matriz nenhum/um so");
        DeviceHome.Decision both = DeviceHome.decide(false,
                true, true, DeviceHome.Device.CHROMECAST,
                DeviceHome.Device.NONE);
        DeviceHome.Decision bothRemembered = DeviceHome.decide(
                false, true, true, DeviceHome.Device.CHROMECAST,
                DeviceHome.Device.SAMSUNG);
        check(both.showChooser
                && both.selected == DeviceHome.Device.CHROMECAST
                && bothRemembered.selected
                        == DeviceHome.Device.SAMSUNG,
                "v3.1 inicio: os dois, primeiro/lembrado");
        java.util.List<DeviceHome.HomeSection> homeTv =
                DeviceHome.visibleSections(bothRemembered,
                        false, false);
        java.util.List<DeviceHome.HomeSection> homeCast =
                DeviceHome.visibleSections(both, true, false);
        check(homeTv.contains(DeviceHome.HomeSection.CATALOG)
                && homeTv.contains(DeviceHome.HomeSection.APPS)
                && !homeTv.contains(
                        DeviceHome.HomeSection.NOW_PLAYING)
                && homeCast.contains(
                        DeviceHome.HomeSection.NOW_PLAYING)
                && DeviceHome.samsungSelected(bothRemembered)
                && !DeviceHome.samsungSelected(both),
                "v3.1 inicio: hub so do selecionado");

        // --- v3.1 Assistir: fila
        YouTubePlay.VideoResult v1 =
                new YouTubePlay.VideoResult("aaa", "Um");
        YouTubePlay.VideoResult v2 =
                new YouTubePlay.VideoResult("bbb", "Dois");
        java.util.List<YouTubePlay.VideoResult> ytQueue31 =
                PlaybackQueue.add(new java.util.ArrayList<>(), v1);
        ytQueue31 = PlaybackQueue.add(ytQueue31, v2);
        ytQueue31 = PlaybackQueue.add(ytQueue31, v1);
        check(ytQueue31.size() == 2,
                "v3.1 fila: adiciona sem duplicar");
        ytQueue31 = PlaybackQueue.move(ytQueue31, 1, -1);
        check(ytQueue31.get(0).videoId.equals("bbb")
                && PlaybackQueue.decode(
                        PlaybackQueue.encode(ytQueue31)).size() == 2,
                "v3.1 fila: reordena + persiste");
        check(PlaybackQueue.currentFinished("IDLE", "FINISHED",
                        true, 100, 100, true)
                && PlaybackQueue.currentFinished("IDLE", "",
                        false, 99, 100, true)
                && !PlaybackQueue.currentFinished("PLAYING", "",
                        true, 50, 100, true)
                && !PlaybackQueue.currentFinished("IDLE",
                        "FINISHED", true, 100, 100, false),
                "v3.1 fila: avanco ao terminar");
        check(PlaybackQueue.poll(ytQueue31).videoId.equals("bbb")
                && PlaybackQueue.remove(ytQueue31, 0).isEmpty(),
                "v3.1 fila: proximo/remove");

        // --- v3.1 nome/onboarding
        check(UserName.shouldOnboard("", false, false)
                && !UserName.shouldOnboard("", false, true)
                && !UserName.shouldOnboard("", true, false)
                && !UserName.shouldOnboard("Maria", false, false),
                "v3.1 nome: primeira vez x existente");
        check("Bruno".equals(UserName.effectiveName(
                        "", false, true))
                && "".equals(UserName.effectiveName(
                        "", true, false))
                && "Maria".equals(UserName.effectiveName(
                        " Maria ", false, true))
                && "Olá, Maria".equals(UserName.greeting("Maria"))
                && "Olá!".equals(UserName.greeting(""))
                && "Ana Clara".equals(
                        UserName.normalize("  Ana   Clara ")),
                "v3.1 nome: migracao/apresentacao");

        // --- v3.1 favoritos
        java.util.List<Favorites.Item> favs = new java.util.ArrayList<>();
        Favorites.Item favVideo = Favorites.video(v1);
        check(Favorites.toggle(favs, favVideo)
                && Favorites.contains(favs, favVideo)
                && Favorites.decode(Favorites.encode(favs))
                        .size() == 1
                && !Favorites.toggle(favs, favVideo)
                && favs.isEmpty(),
                "v3.1 favoritos: alterna + persiste");

        // --- v3.1 Perfil declarado
        DeclaredPrefs declared = new DeclaredPrefs();
        declared.genres.add("animação");
        declared.youtubeTypes.add("desenho/animação");
        declared.services.add("Netflix");
        declared.language = "dublado";
        declared.audience = "família/crianças";
        declared.setTags("my little ponyTitle, futebol");
        DeclaredPrefs declaredRoundTrip = DeclaredPrefs.decode(
                declared.encode());
        check(declaredRoundTrip.genres.contains("animação")
                && declaredRoundTrip.tags.size() == 2
                && "dublado".equals(declaredRoundTrip.language),
                "v3.1 perfil: caracteristicas persistem");
        Catalog.Title ponyTitle = new Catalog.Title();
        ponyTitle.name = "My Little Pony: O Filme";
        ponyTitle.genres.add("animação");
        ponyTitle.genres.add("família");
        ponyTitle.services.add("Netflix");
        Catalog.Title horror = new Catalog.Title();
        horror.name = "Terror na Noite";
        horror.genres.add("terror");
        horror.services.add("Prime Video");
        check(declared.score(ponyTitle) > declared.score(horror)
                && declared.videoScore(
                        "My Little Pony desenho dublado") > 0
                && !declared.searchSuggestions().isEmpty(),
                "v3.1 perfil: declarado influencia ranking");
        // --- v3.1.1 migração de preferências + só Chromecast
        java.util.Map<String, Object> cur =
                new java.util.HashMap<>();
        cur.put("user_name", "Bruno");
        java.util.Map<String, Object> legacy =
                new java.util.HashMap<>();
        legacy.put("tv_ip", "192.168.0.50");
        legacy.put("cast_ip", "192.168.0.60");
        legacy.put("user_name", "Outro");
        int copied = PrefsMigration.mergeInto(cur, legacy);
        check(copied == 2
                && "192.168.0.50".equals(cur.get("tv_ip"))
                && "Bruno".equals(cur.get("user_name")),
                "v3.1.1 migracao funde sem sobrescrever");
        check(PrefsMigration.mergeInto(cur, legacy) == 0,
                "v3.1.1 migracao idempotente");
        check(PrefsMigration.hasLegacyData(legacy)
                && !PrefsMigration.hasLegacyData(
                        new java.util.HashMap<>()),
                "v3.1.1 detecta dado legado");
        check(DeviceHome.decide(false, false, true,
                        DeviceHome.Device.CHROMECAST,
                        DeviceHome.Device.NONE).selected
                        == DeviceHome.Device.CHROMECAST
                && DeviceHome.decide(false, false, true,
                        DeviceHome.Device.CHROMECAST,
                        DeviceHome.Device.SAMSUNG).presence
                        == DeviceHome.Presence.CAST_ONLY,
                "v3.1.1 so Chromecast seleciona Chromecast");
        // --- v3.2 auditoria: propaganda visível + versão
        check(Settings.showAdStatusInControl(true)
                && !Settings.showAdStatusInControl(false),
                "v3.2 cartao propagandas sempre no Controle cast");
        check(AppVersion.VERSION_CODE >= 21,
                "v3.2 versionamento nao regride");

        // --- v3.3 rolagem travada onde o Bruno está
        ScrollState scroll = new ScrollState();
        scroll.capture("configuracoes", 1450,
                new ScrollState.Anchor(7, 40),
                java.util.Arrays.asList(300, 0, 120));
        check(scroll.targetFor("configuracoes") == 1450
                && scroll.anchorFor("configuracoes").childIndex == 7
                && scroll.horizontalsFor("configuracoes").size() == 3,
                "v3.3 rolagem salva/restaura por tela");
        scroll.markExplicit("configuracoes");
        check(scroll.targetFor("configuracoes") == -1
                && scroll.targetFor("configuracoes") == 1450,
                "v3.3 rolagem explicita vence uma vez");
        scroll.capture("assistir", 900, null, null);
        scroll.resetSection("assistir");
        check(scroll.targetFor("assistir") == 0
                && scroll.targetFor("configuracoes") == 1450,
                "v3.3 trocar de secao volta ao topo so dela");
        check(ScrollState.clamp(5000, 2000) == 2000
                && ScrollState.clamp(-10, 2000) == 0
                && ScrollState.resolveY(1450,
                        new ScrollState.Anchor(7, 40), 1500, 3000)
                        == 1540
                && ScrollState.resolveY(1450,
                        new ScrollState.Anchor(7, 40), -1, 3000)
                        == 1450,
                "v3.3 rolagem ancora e limita");

        // --- v3.3 continuar assistindo
        java.util.List<ContinueWatching.Item> cont =
                new java.util.ArrayList<>();
        ContinueWatching.Item half = new ContinueWatching.Item(
                "youtube", "abc123", "Billy e Mandy", "Canal",
                "", 1618, 1146, 1000, "chromecast");
        check(ContinueWatching.upsert(cont, half)
                && half.percent() == 71
                && half.resumeSeconds() == 1141,
                "v3.3 continuar % e retomada -5s");
        ContinueWatching.Item later = new ContinueWatching.Item(
                "youtube", "abc123", "Billy e Mandy", "Canal",
                "", -1, 1200, 2000, "chromecast");
        ContinueWatching.upsert(cont, later);
        check(cont.size() == 1
                && cont.get(0).durationSec == 1618
                && cont.get(0).positionSec == 1200,
                "v3.3 continuar atualiza sem perder duracao");
        ContinueWatching.Item done = new ContinueWatching.Item(
                "youtube", "abc123", "Billy e Mandy", "Canal",
                "", 1618, 1600, 3000, "chromecast");
        check(done.finished()
                && ContinueWatching.upsert(cont, done)
                && cont.isEmpty(),
                "v3.3 continuar >95% sai da lista");
        Catalog.Title matrixTitle = new Catalog.Title();
        matrixTitle.name = "Matrix";
        matrixTitle.services.add("Netflix");
        ContinueWatching.upsert(cont, ContinueWatching.catalog(
                matrixTitle, "Netflix", 4000));
        java.util.List<ContinueWatching.Item> contBack =
                ContinueWatching.decode(
                        ContinueWatching.encode(cont));
        check(contBack.size() == 1
                && "Matrix".equals(contBack.get(0).title)
                && contBack.get(0).percent() == -1,
                "v3.3 continuar catalogo comecado persiste");
        check(YouTubePlay.loungeSetPlaylistBody("abc123", 1141)
                        .contains("req0_currentTime=1141")
                && YouTubePlay.loungeSetPlaylistBody("abc123")
                        .contains("req0_currentTime=0"),
                "v3.3 lounge retoma no tempo pedido");

        // --- v3.3 lembrete de jogo
        Reminders.Draft gameDraft = Reminders.parseVoice(
                "me lembra do jogo amanhã às 21h no Prime Video, "
                        + "me avisa 15 minutos antes, no Chromecast",
                System.currentTimeMillis());
        check(gameDraft.complete()
                && gameDraft.advanceMin == 15
                && "chromecast".equals(gameDraft.device)
                && !gameDraft.title.contains("15")
                && !gameDraft.title.contains("chromecast"),
                "v3.3 voz lembrete jogo antecedencia/aparelho");
        Reminders.Reminder game = new Reminders.Reminder(
                7, "Jogo do Brasil", 9999999999999L, 15,
                Reminders.ActionType.APP, "3201910019365",
                "Prime Video", false, "chromecast");
        java.util.List<Reminders.Reminder> gamesBack =
                Reminders.deserialize(Reminders.serialize(
                        java.util.Arrays.asList(game)));
        check(gamesBack.size() == 1
                && "chromecast".equals(gamesBack.get(0).device)
                && gamesBack.get(0).describe()
                        .contains("Chromecast"),
                "v3.3 lembrete aparelho persiste");
        String legacyReminder = "7\tJogo\t9999999999999\t10\tAPP"
                + "\t123\tNetflix\t0";
        check("automatico".equals(Reminders.deserialize(
                legacyReminder).get(0).device),
                "v3.3 lembrete antigo sem aparelho = automatico");

        // --- v3.3 novidades do perfil
        Catalog.Title novo1 = new Catalog.Title();
        novo1.name = "Desenho Novo";
        novo1.tmdbId = 1;
        novo1.mediaType = "tv";
        Catalog.Title novo2 = new Catalog.Title();
        novo2.name = "Terror Novo";
        novo2.tmdbId = 2;
        novo2.mediaType = "movie";
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.List<Catalog.Title> first = ProfileNews
                .selectNew(java.util.Arrays.asList(novo1, novo2),
                        seen, t -> 20.0, true);
        check(first.isEmpty() && seen.size() == 2,
                "v3.3 novidades 1a checagem so aprende");
        check(ProfileNews.selectNew(
                        java.util.Arrays.asList(novo1, novo2),
                        seen, t -> 20.0, false).isEmpty(),
                "v3.3 novidades nao repete visto");
        Catalog.Title novo3 = new Catalog.Title();
        novo3.name = "Animação Nova";
        novo3.tmdbId = 3;
        novo3.mediaType = "movie";
        java.util.List<Catalog.Title> third = ProfileNews
                .selectNew(java.util.Arrays.asList(novo3, novo3),
                        seen, t -> ProfileNews.THRESHOLD, false);
        check(third.size() == 1,
                "v3.3 novidades acima do limiar avisa 1x");
        check(ProfileNews.decodeSeen(ProfileNews.encodeSeen(
                        seen)).size() == 3
                && ProfileNews.due(0, 1000)
                && !ProfileNews.due(1000, 2000),
                "v3.3 novidades vistos persistem e periodo");

        // --- v3.3 modo cinema + sleep
        check(Cinema.isCinemaPhrase("modo cinema")
                && Cinema.isCinemaPhrase("cinema em casa")
                && !Cinema.isCinemaPhrase("abrir cinema"),
                "v3.3 voz modo cinema");
        check(Cinema.sleepRequestMinutes(
                        "desliga em 30 minutos") == 30
                && Cinema.sleepRequestMinutes(
                        "sleep timer de meia hora") == 30
                && Cinema.sleepRequestMinutes(
                        "pausa em 1 hora") == 60
                && Cinema.sleepRequestMinutes(
                        "cancela o sleep timer") == 0
                && Cinema.sleepRequestMinutes(
                        "abrir netflix") == -1,
                "v3.3 voz sleep timer minutos");
        check(VoiceCommands.parse("modo cinema").type
                        == VoiceCommands.Type.CINEMA
                && VoiceCommands.parse("desliga em 45 minutos")
                        .type == VoiceCommands.Type.SLEEP_TIMER
                && VoiceCommands.parse("desliga em 45 minutos")
                        .number == 45,
                "v3.3 comandos cinema/sleep no parser");
        check("29:41".equals(Cinema.countdownLabel(29 * 60_000L
                        + 41_000L))
                && Cinema.nextSleepMinutes(30) == 60
                && "desligar".equals(
                        Cinema.parseSleepAction("desligar"))
                && "pausar".equals(
                        Cinema.parseSleepAction("lixo")),
                "v3.3 sleep contagem/opcoes/acao");

        // --- v3.3 rotas de busca que falharam
        String failedStored = ContentSearch.withFailedVariant(
                "", "Netflix", "com.netflix.mediaclient", 123,
                "intent-busca");
        failedStored = ContentSearch.withFailedVariant(
                failedStored, "Netflix",
                "com.netflix.mediaclient", 123, "nflx-busca");
        java.util.Set<String> failedSet =
                ContentSearch.failedVariants(failedStored,
                        "Netflix", "com.netflix.mediaclient", 123);
        check(failedSet.size() == 2
                && ContentSearch.failedVariants(failedStored,
                        "Netflix", "com.netflix.mediaclient",
                        124).isEmpty(),
                "v3.3 rota falha pula e app novo tenta de novo");
        java.util.List<ContentSearch.DeepLink> ordered =
                ContentSearch.orderedVariants(
                        ContentSearch.byName("Netflix"), "Matrix",
                        null, failedSet);
        check(!ordered.isEmpty()
                && "https-busca-pacote".equals(
                        ordered.get(0).label),
                "v3.3 netflix comeca na rota https com pacote");
        check("https-busca-pacote".equals(ContentSearch
                        .orderedVariants(
                                ContentSearch.byName("HBO Max"),
                                "Matrix", null, null).get(0).label)
                && "app-primevideo-busca-pacote".equals(
                        ContentSearch.orderedVariants(
                                ContentSearch.byName(
                                        "Prime Video"),
                                "Matrix", null, null).get(0).label),
                "v3.3 hbo/prime comecam na rota que abre");

        // --- v3.3 auditoria: diag/ip/update
        check(!Diag.sanitize("api_key=SEGREDO123 fim")
                        .contains("SEGREDO123")
                && !Diag.sanitize(
                        "{\"loungeToken\":\"abc123\"}")
                        .contains("abc123")
                && !Diag.sanitize("mac AA:BB:CC:DD:EE:FF")
                        .contains("AA:BB"),
                "v3.3 diag redige api_key/json/mac");
        check(NetUtil.isPrivateIp("192.168.0.50")
                && NetUtil.isPrivateIp("10.0.0.5")
                && !NetUtil.isPrivateIp("8.8.8.8"),
                "v3.3 ip manual so rede de casa");
        check(UpdateManifest.MAX_APK_BYTES
                        == 20L * 1024 * 1024,
                "v3.3 update teto de tamanho saneado");
        check(AppVersion.VERSION_CODE >= 29,
                "v3.8.0 versionamento nao regride");

        // --- v3.3 auditoria logica: mute nao confirmado
        AdGuard.Machine adMachine = new AdGuard.Machine();
        check(adMachine.onStatus(true, false, true, "clip1",
                        false, false) == AdGuard.Action.MUTE
                && adMachine.onStatus(true, false, true,
                        "clip1", false, false)
                        == AdGuard.Action.NONE
                && adMachine.mutedByUs(),
                "v3.3 propaganda mute nao confirmado nao cancela");
        adMachine.onStatus(true, false, true, "clip1", true,
                false);
        check(adMachine.onStatus(true, false, false, "",
                        true, false) == AdGuard.Action.UNMUTE,
                "v3.3 propaganda fim restaura som");

        // --- v3.4 grid responsivo: pagina enquadrada
        check(LayoutGrid.pagePaddingDp(320)
                        == LayoutGrid.PAGE_PADDING_NARROW_DP
                && LayoutGrid.pagePaddingDp(360) == 16
                && LayoutGrid.pagePaddingDp(412) == 16
                && LayoutGrid.contentWidthDp(412) == 380
                && LayoutGrid.innerWidthDp(412) == 348,
                "v3.4 pagina celular padding/conteudo/interno");
        check(LayoutGrid.contentWidthDp(1280)
                        == LayoutGrid.MAX_CONTENT_DP
                && LayoutGrid.pagePaddingDp(1280) == 220
                && LayoutGrid.contentWidthDp(800) == 768,
                "v3.4 tablet centra no teto, paisagem usa a tela");
        // Colunas por largura/fonte
        check(LayoutGrid.columnsFor(348, 148, 8, 5) == 2
                && LayoutGrid.columnsFor(736, 148, 8, 5) == 4
                && LayoutGrid.columnsFor(808, 148, 8, 5) == 5
                && LayoutGrid.columnsFor(100, 148, 8, 5) == 1
                && LayoutGrid.tileWidthDp(348, 2, 8) == 170,
                "v3.4 columnsFor/tileWidth breakpoints");
        check(LayoutGrid.appColumns(
                        LayoutGrid.innerWidthDp(360), 1f) == 2
                && LayoutGrid.appColumns(
                        LayoutGrid.innerWidthDp(412), 1f) == 2
                && LayoutGrid.appColumns(
                        LayoutGrid.innerWidthDp(800), 1f) == 4
                && LayoutGrid.appColumns(
                        LayoutGrid.innerWidthDp(1280), 1f) == 5
                && LayoutGrid.appColumns(
                        LayoutGrid.innerWidthDp(360), 1.3f) == 1,
                "v3.4 apps 2 em pe, 4 paisagem, 5 tablet, fonte cai");
        check(LayoutGrid.buttonColumns(296, 3, 1f) == 2
                && LayoutGrid.buttonColumns(348, 3, 1f) == 3
                && LayoutGrid.buttonColumns(296, 4, 1f) == 2
                && LayoutGrid.buttonColumns(736, 4, 1f) == 4
                && LayoutGrid.buttonColumns(296, 3, 1.3f) == 2
                && LayoutGrid.buttonColumns(296, 2, 1f) == 2
                && LayoutGrid.buttonColumns(296, 1, 1f) == 1,
                "v3.4 botoes/chips colunas por largura e fonte");
        check(LayoutGrid.actionsPerRow(296, 3, 1f) == 3
                && LayoutGrid.actionsPerRow(296, 6, 1f) == 3
                && LayoutGrid.actionsPerRow(296, 5, 1f) == 3
                && LayoutGrid.actionsPerRow(736, 6, 1f) == 6
                && LayoutGrid.actionsPerRow(296, 6, 1.3f) == 2,
                "v3.4 fileira longa quebra em linhas iguais");
        // Tiles em proporcao fixa
        check(LayoutGrid.posterTileWidthDp(328) == 126
                && LayoutGrid.posterHeightDp(126) == 189
                && LayoutGrid.posterTileWidthDp(768) == 144
                && LayoutGrid.posterTileWidthDp(200) == 112
                && LayoutGrid.thumbWidthDp(348) == 97
                && LayoutGrid.thumbHeightDp(96) == 54
                && LayoutGrid.thumbWidthDp(736) == 128,
                "v3.4 poster 2:3 e miniatura 16:9 proporcionais");
        check(LayoutGrid.barLabelWidthDp(348) == 132
                && LayoutGrid.barLabelWidthDp(200) == 96
                && LayoutGrid.barLabelWidthDp(736) == 168
                && LayoutGrid.orbDiameterDp(412, 915) == 255
                && LayoutGrid.orbDiameterDp(915, 412) == 255
                && LayoutGrid.orbDiameterDp(320, 640) == 198,
                "v3.4 barra do perfil e orbe pela menor dimensao");
        check(LayoutGrid.SPACE_XS == 4
                && LayoutGrid.SPACE_SM == 8
                && LayoutGrid.CARD_PADDING_DP == 16
                && LayoutGrid.SECTION_GAP_DP == 16
                && LayoutGrid.GRID_GAP_DP == 8
                && LayoutGrid.TOUCH_MIN_DP == 48,
                "v3.4 tokens 4/8dp e alvo de toque 48dp");


        // --- v3.6.0 CastControl: nome novo, compatibilidade velha
        check("CastControl".equals(AppInfo.NAME)
                && "controle-tv-bruno.apk".equals(AppInfo.APK_FILE_NAME)
                && "controle-tv".equals(AppInfo.REPOSITORY_HINT),
                "v3.6 nome CastControl, APK e repo compativeis");
        check(AppInfo.NAME.equals(SamsungProtocol.CLIENT_NAME)
                && AppVersion.shareText(null)
                        .startsWith("CastControl " + AppVersion.label().split(" ")[0])
                && Profile.reportText(
                        java.util.Collections.emptyList(), 30,
                        System.currentTimeMillis())
                        .contains("Meu perfil \u2014 CastControl"),
                "v3.6 nome novo em TV, compartilhar e perfil");
        check(UpdatePolicy.githubReleaseApkUrl("u", "controle-tv",
                        "3.6.0").endsWith(
                        "/v3.6.0/controle-tv-bruno.apk"),
                "v3.6 url do release mantem nome do APK");

        // --- v3.6.0 Format (extraido da MainActivity)
        java.util.Calendar cal36 = java.util.Calendar.getInstance();
        cal36.set(2026, 11, 16, 22, 41, 0);
        cal36.set(java.util.Calendar.MILLISECOND, 0);
        long when36 = cal36.getTimeInMillis();
        check("hoje 22:41".equals(Format.searchWhen(when36, when36))
                && "16/12 22:41".equals(Format.searchWhen(when36,
                        when36 + 24L * 3600 * 1000))
                && "busca antiga".equals(Format.searchWhen(0, when36)),
                "v3.6 Format.searchWhen hoje/outro dia/antiga");
        check("16/12/2026 22:41".equals(Format.reminderWhen(when36))
                && "16/12 22:41".equals(Format.dayTime(when36)),
                "v3.6 Format datas de lembrete e curta");
        check("192.168.*.*".equals(Format.maskIp("192.168.0.50"))
                && Format.maskIp(null) == null
                && "***".equals(Format.maskIp("tv.local")),
                "v3.6 Format.maskIp mascara e invalido");
        check(Format.advanceLabel(0).contains("na hora")
                && Format.advanceLabel(15).contains("15 min antes")
                && "TV Samsung".equals(Format.reminderDeviceLabel("tv"))
                && "Chromecast".equals(
                        Format.reminderDeviceLabel("chromecast"))
                && Format.reminderDeviceLabel(null)
                        .startsWith("Autom\u00e1tico"),
                "v3.6 Format rotulos de lembrete");

        // --- v3.6.0 DeviceSummary + UpdateText (extraidos)
        String summary36 = DeviceSummary.text(true, "192.168.0.10",
                "UN65BU8000", true, "192.168.0.20", "Sala", false,
                "samsung", "SM-G781B", "13", "[Netflix]");
        check(summary36.startsWith("Aparelho selecionado: Chromecast")
                && summary36.contains(
                        "TV Samsung: UN65BU8000 \u00b7 192.168.0.10"
                        + " \u00b7 conectada")
                && summary36.contains("Chromecast: Sala \u00b7 192.168.0.20\n")
                && summary36.endsWith(
                        "Apps de streaming no celular: [Netflix]"),
                "v3.6 DeviceSummary texto completo");
        check(DeviceSummary.text(false, null, null, false, null,
                        null, false, "x", "y", "13", "[]")
                        .contains("TV Samsung: n\u00e3o salva")
                && DeviceSummary.castStatusLine(null, null, null)
                        .contains("nenhum salvo")
                && DeviceSummary.castStatusLine("10.0.0.2", "Sala",
                        "YouTube tocando")
                        .equals("Chromecast \"Sala\": YouTube tocando.")
                && DeviceSummary.castStatusLine("10.0.0.2", null, null)
                        .contains("salvo, conectando"),
                "v3.6 DeviceSummary vazio e linha do Chromecast");
        check(UpdateText.badge(28, "3.6.1", 27).contains("3.6.1")
                && UpdateText.badge(27, "3.6.0", 27).isEmpty()
                && UpdateText.badge(26, "3.5.1", 27).isEmpty()
                && "Última verificação: nunca."
                        .equals(UpdateText.lastCheck(0))
                && UpdateText.lastCheck(when36)
                        .contains("16/12 22:41."),
                "v3.6 UpdateText selo e ultima verificacao");

        // --- v3.6.0 DiagnosticsText + VoiceErrorText (extraidos)
        DiagnosticsText.State diag36 = new DiagnosticsText.State();
        diag36.manufacturer = "samsung";
        diag36.model = "SM-G781B";
        diag36.androidRelease = "13";
        diag36.apiLevel = 33;
        diag36.tvIp = "192.168.0.50";
        diag36.tvModel = "UN65BU8000";
        diag36.tvMacSaved = true;
        diag36.wsPaired = false;
        diag36.tokenSaved = true;
        diag36.castName = "Chromecast da sala";
        diag36.castIp = "192.168.0.30";
        diag36.castConnected = true;
        diag36.castSelected = true;
        diag36.castMediaSummary = "YouTube tocando";
        diag36.tvAppsCount = 12;
        diag36.crashReport = "falha de teste";
        diag36.logSnapshot = "registro de teste";
        String diagText36 = DiagnosticsText.build(diag36);
        check(diagText36.startsWith("CastControl " + AppVersion.label().split(" ")[0])
                && diagText36.contains("ip=192.168.*.*")
                && !diagText36.contains("192.168.0.50")
                && diagText36.contains("n\u00e3o verificado ainda")
                && diagText36.contains(
                        "M\u00eddia no Chromecast: YouTube tocando")
                && diagText36.contains("RELAT\u00d3RIO DA \u00daLTIMA FALHA")
                && diagText36.endsWith("registro de teste"),
                "v3.6 DiagnosticsText nome, ip mascarado, secoes");
        check(VoiceErrorText.message(
                        android.speech.SpeechRecognizer.ERROR_NO_MATCH)
                        .contains("N\u00e3o entendi")
                && VoiceErrorText.message(
                        android.speech.SpeechRecognizer.ERROR_NETWORK)
                        .equals(VoiceErrorText.message(
                        android.speech.SpeechRecognizer
                                .ERROR_NETWORK_TIMEOUT))
                && VoiceErrorText.message(999).contains("c\u00f3digo 999"),
                "v3.6 VoiceErrorText mensagens por codigo");


        // --- v3.7.0 busca automatica no Inicio (AutoDiscovery)
        long t0 = 1_000_000L;
        check(AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        true, true, true, false, 0, t0)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        false, true, true, false, 0, t0)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        true, false, true, false, 0, t0)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        true, true, false, false, 0, t0)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        true, true, true, true, 0, t0),
                "v3.7 busca auto ao abrir: ligado+inicio+frente");
        check(!AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        true, true, true, false, t0,
                        t0 + AutoDiscovery.MIN_AUTO_GAP_MS - 1)
                && AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        true, true, true, false, t0,
                        t0 + AutoDiscovery.MIN_AUTO_GAP_MS)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_PERIODIC,
                        true, true, true, false, t0,
                        t0 + AutoDiscovery.MIN_AUTO_GAP_MS)
                && AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.AUTO_PERIODIC,
                        true, true, true, false, t0,
                        t0 + AutoDiscovery.PERIODIC_MS),
                "v3.7 debounce voltar x periodica 60s");
        check(AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.MANUAL,
                        false, true, true, false, t0, t0 + 1)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.MANUAL,
                        true, true, true, true, 0, t0)
                && !AutoDiscovery.shouldSearch(
                        AutoDiscovery.Trigger.MANUAL,
                        true, false, true, false, 0, t0),
                "v3.7 botao forca mesmo desligado, nunca 2x");
        check(AutoDiscovery.firstIdentifiedFor(
                        AutoDiscovery.Trigger.AUTO_PERIODIC,
                        DeviceHome.Device.CHROMECAST)
                        == DeviceHome.Device.CHROMECAST
                && AutoDiscovery.firstIdentifiedFor(
                        AutoDiscovery.Trigger.AUTO_ENTER,
                        DeviceHome.Device.CHROMECAST)
                        == DeviceHome.Device.NONE
                && AutoDiscovery.firstIdentifiedFor(
                        AutoDiscovery.Trigger.MANUAL, null)
                        == DeviceHome.Device.NONE,
                "v3.7 anti-flap primeiro identificado");
        check(AutoDiscovery.decideTv(false, null, null, null,
                        "192.168.0.50", null, "X", "X")
                        == AutoDiscovery.TvAdoption.IGNORE_NOT_SAMSUNG
                && AutoDiscovery.decideTv(true, null, null, null,
                        "192.168.0.50", "AA:BB:CC:DD:EE:FF",
                        "UN65BU8000", "TV da Sala")
                        == AutoDiscovery.TvAdoption.ADOPT_NEW
                && AutoDiscovery.decideTv(true, "192.168.0.50",
                        "AA:BB:CC:DD:EE:FF", "TV da Sala",
                        "192.168.0.50", "AA:BB:CC:DD:EE:FF",
                        "UN65BU8000", "TV da Sala")
                        == AutoDiscovery.TvAdoption.KEEP_SAME_IP,
                "v3.7 adocao TV nova/mesmo IP/nao Samsung");
        check(AutoDiscovery.decideTv(true, "192.168.0.50",
                        "AA:BB:CC:DD:EE:FF", "TV da Sala",
                        "192.168.0.60", "aa-bb-cc-dd-ee-ff",
                        "UN65BU8000", "TV da Sala")
                        == AutoDiscovery.TvAdoption.UPDATE_IP_SAME_TV
                && AutoDiscovery.decideTv(true, "192.168.0.50",
                        "AA:BB:CC:DD:EE:FF", "TV da Sala",
                        "192.168.0.60", "11:22:33:44:55:66",
                        "UN65BU8000", "TV da Sala")
                        == AutoDiscovery.TvAdoption.IGNORE_DIFFERENT_TV,
                "v3.7 IP novo mesmo MAC atualiza, MAC outro nao");
        check(AutoDiscovery.decideTv(true, "192.168.0.50",
                        null, "UN65BU8000", "192.168.0.60", null,
                        "UN65BU8000", "Outra")
                        == AutoDiscovery.TvAdoption.UPDATE_IP_SAME_TV
                && AutoDiscovery.decideTv(true, "192.168.0.50",
                        null, "TV da Sala", "192.168.0.60", null,
                        "UN55MU6100", "TV do Quarto")
                        == AutoDiscovery.TvAdoption.IGNORE_DIFFERENT_TV
                && AutoDiscovery.decideTv(true, "192.168.0.50",
                        null, null, "192.168.0.60", null,
                        "UN65BU8000", "TV da Sala")
                        == AutoDiscovery.TvAdoption.UPDATE_IP_SAME_TV,
                "v3.7 modelo bate atualiza, outra TV nao rouba");
        check(AutoDiscovery.decideCast(null, null,
                        "192.168.0.30", "Sala")
                        == AutoDiscovery.CastAdoption.ADOPT_NEW
                && AutoDiscovery.decideCast("192.168.0.30",
                        "Sala", "192.168.0.30", "Sala")
                        == AutoDiscovery.CastAdoption.KEEP_SAME_IP
                && AutoDiscovery.decideCast("192.168.0.30",
                        "Sala", "192.168.0.31", "sala")
                        == AutoDiscovery.CastAdoption.UPDATE_IP_SAME_CAST
                && AutoDiscovery.decideCast("192.168.0.30",
                        "Sala", "192.168.0.31", "Quarto")
                        == AutoDiscovery.CastAdoption.IGNORE_DIFFERENT_CAST
                && AutoDiscovery.decideCast("192.168.0.30",
                        "Sala", null, "Sala")
                        == AutoDiscovery.CastAdoption.IGNORE,
                "v3.7 adocao Chromecast/IP novo/outro");
        check(AutoDiscovery.statusText(true, false,
                        java.util.Collections.emptyList())
                        .equals("Buscando aparelhos na rede...")
                && AutoDiscovery.statusText(true, false,
                        java.util.Arrays.asList(
                                "\uD83D\uDCFA TV da Sala"))
                        .contains("j\u00e1 achei")
                && AutoDiscovery.statusText(false, true, null)
                        .startsWith("Sem Wi-Fi")
                && AutoDiscovery.statusText(false, false, null)
                        .contains("Buscar aparelhos")
                && AutoDiscovery.statusText(false, false,
                        java.util.Arrays.asList("A", "A", "B"))
                        .equals("Na rede agora: A \u00b7 B"),
                "v3.7 textos buscando/sem wifi/vazio/lista");
        check("🔍 Buscar aparelhos".equals(
                        AutoDiscovery.BUTTON_LABEL)
                && AutoDiscovery.BUTTON_SEARCHING_LABEL
                        .equals("Buscando aparelhos na rede...")
                && AutoDiscovery.toggleLabel(true).contains(
                        "automaticamente na tela inicial: ligado")
                && AutoDiscovery.toggleLabel(false)
                        .endsWith("desligado")
                && "home_auto_search".equals(
                        AutoDiscovery.KEY_AUTO_SEARCH),
                "v3.7 botao unico e interruptor avancado");
        check(AutoDiscovery.joinLabels(java.util.Arrays.asList(
                        "1", "2", "3", "4", "5", "6"))
                        .equals("1 \u00b7 2 \u00b7 3 \u00b7 4 \u00b7 +2")
                && AutoDiscovery.SEARCH_WINDOW_MS
                        > AutoDiscovery.CAST_WINDOW_MS,
                "v3.7 lista com teto e janelas de tempo");


        // --- v3.8.0 lista de aparelhos no Inicio (DeviceList)
        check(AppVersion.VERSION_CODE >= 29,
                "v3.8.0 versionamento nao regride");
        java.util.List<DeviceList.Entry> reg38 =
                DeviceList.seedFromLegacy("192.168.0.50",
                        "AA:BB:CC:DD:EE:FF", "TV da Sala",
                        "192.168.0.30", "Sala");
        check(reg38.size() == 2
                && reg38.get(0).isTv()
                && reg38.get(0).id.contains("AA:BB")
                && !reg38.get(1).isTv()
                && DeviceList.seedFromLegacy(null, null, null,
                        null, null).isEmpty(),
                "v3.8 migracao semeia TV+Chromecast do legado");
        check(DeviceList.initialSelection(reg38, null,
                        DeviceList.Kind.CHROMECAST)
                        .equals(reg38.get(1).id)
                && DeviceList.initialSelection(reg38,
                        reg38.get(0).id,
                        DeviceList.Kind.CHROMECAST)
                        .equals(reg38.get(0).id)
                && DeviceList.initialSelection(reg38, "sumiu",
                        null).equals(reg38.get(0).id),
                "v3.8 selecao inicial guardada/lembrada/primeira");
        // Segunda TV entra sem roubar a primeira.
        DeviceList.Upsert secondTv = DeviceList.upsert(reg38,
                DeviceList.tvEntry("TV do Quarto", "UN55MU6100",
                        "192.168.0.60", "11:22:33:44:55:66"));
        check(secondTv.created && reg38.size() == 3
                && "192.168.0.50".equals(reg38.get(0).ip)
                && DeviceList.countOfKind(reg38,
                        DeviceList.Kind.SAMSUNG) == 2,
                "v3.8 segunda TV selecionavel sem roubar cadastro");
        // IP novo da conhecida (mesmo MAC) atualiza, id estavel.
        String idTvSala = reg38.get(0).id;
        DeviceList.Upsert movedTv = DeviceList.upsert(reg38,
                DeviceList.tvEntry("TV da Sala", "UN65BU8000",
                        "192.168.0.70", "aa-bb-cc-dd-ee-ff"));
        check(!movedTv.created
                && "192.168.0.50".equals(movedTv.oldIp)
                && "192.168.0.70".equals(movedTv.entry.ip)
                && idTvSala.equals(movedTv.entry.id)
                && reg38.size() == 3,
                "v3.8 IP novo mesmo MAC atualiza mantendo id");
        // Outra TV herdando IP antigo nao herda cadastro.
        DeviceList.Upsert heirTv = DeviceList.upsert(reg38,
                DeviceList.tvEntry("TV Vizinha", "UN43AU7700",
                        "192.168.0.50", "22:33:44:55:66:77"));
        check(heirTv.created && reg38.size() == 4
                && "192.168.0.70".equals(reg38.get(0).ip),
                "v3.8 MAC diferente no IP antigo vira outra TV");
        // Chromecast: mesmo nome IP novo atualiza; outro entra.
        DeviceList.Upsert movedCast = DeviceList.upsert(reg38,
                DeviceList.castEntry("sala", "Chromecast",
                        "192.168.0.31"));
        DeviceList.Upsert secondCast = DeviceList.upsert(reg38,
                DeviceList.castEntry("Quarto", "Chromecast",
                        "192.168.0.32"));
        check(!movedCast.created
                && "192.168.0.30".equals(movedCast.oldIp)
                && secondCast.created
                && DeviceList.countOfKind(reg38,
                        DeviceList.Kind.CHROMECAST) == 2,
                "v3.8 Chromecast IP novo/outro na lista");
        // Persistencia ida e volta + lixo tolerado.
        java.util.List<DeviceList.Entry> reg38b =
                DeviceList.decode(DeviceList.encode(reg38)
                        + "\nlixo\tsem\tcampos");
        check(reg38b.size() == reg38.size()
                && reg38b.get(0).id.equals(idTvSala)
                && "TV da Sala".equals(reg38b.get(0).name)
                && DeviceList.decode(null).isEmpty()
                && DeviceList.decode("").isEmpty(),
                "v3.8 registro encode/decode sem perda");
        // Lista: disponiveis (TV antes de Cast), depois
        // procurando, indisponivel por ultimo; ordem estavel.
        java.util.Set<String> avail38 =
                new java.util.HashSet<>(java.util.Arrays.asList(
                        secondCast.entry.id, secondTv.entry.id));
        java.util.Set<String> unavail38 =
                new java.util.HashSet<>(java.util.Arrays.asList(
                        idTvSala));
        java.util.List<DeviceList.Entry> list38 =
                DeviceList.displayList(reg38, avail38,
                        unavail38, false, secondTv.entry.id);
        check(list38.get(0).id.equals(secondTv.entry.id)
                && list38.get(0).selected
                && list38.get(1).id.equals(secondCast.entry.id)
                && list38.get(list38.size() - 1).id
                        .equals(idTvSala)
                && list38.get(list38.size() - 1).availability
                        == DeviceList.Availability.UNAVAILABLE,
                "v3.8 ordem disponiveis TV>Cast, indisponivel fim");
        java.util.List<DeviceList.Entry> searching38 =
                DeviceList.displayList(reg38,
                        java.util.Collections.emptySet(),
                        unavail38, true, idTvSala);
        check(searching38.stream().allMatch(e ->
                        e.availability
                                == DeviceList.Availability
                                        .SEARCHING)
                && !DeviceList.selectable(searching38.get(0)),
                "v3.8 durante busca salvo mostra procurando");
        check(DeviceList.selectable(list38.get(0))
                && !DeviceList.selectable(
                        list38.get(list38.size() - 1))
                && DeviceList.chipText(list38.get(0), false)
                        .contains("Selecionado")
                && DeviceList.chipText(
                        list38.get(list38.size() - 1), false)
                        .contains("não respondeu")
                && DeviceList.actionText(
                        list38.get(list38.size() - 1))
                        .contains("opções"),
                "v3.8 selecionavel x indisponivel e textos");
        // Selecao: mantem respondendo/procurando; some -> cede
        // p/ disponivel; sem selecao um disponivel assume.
        check(DeviceList.resolveSelection(list38,
                        secondTv.entry.id, null, null)
                        .equals(secondTv.entry.id)
                && DeviceList.resolveSelection(list38, idTvSala,
                        DeviceList.Kind.CHROMECAST, null)
                        .equals(secondCast.entry.id)
                && DeviceList.resolveSelection(list38, null,
                        null, DeviceList.Kind.SAMSUNG)
                        .equals(secondTv.entry.id)
                && DeviceList.resolveSelection(searching38,
                        idTvSala, null, null).equals(idTvSala),
                "v3.8 resolucao selecao anti-flap e um-sozinho");
        check(DeviceList.renderKey(list38, false).equals(
                        DeviceList.renderKey(
                                DeviceList.displayList(reg38,
                                        avail38, unavail38,
                                        false, secondTv.entry.id),
                                false))
                && !DeviceList.renderKey(list38, false).equals(
                        DeviceList.renderKey(list38, true)),
                "v3.8 renderKey estavel sem piscar");
        check(DeviceList.contentDescription(list38.get(0))
                        .contains("selecionado")
                && DeviceList.contentDescription(
                        list38.get(list38.size() - 1))
                        .contains("não respondeu")
                && DeviceList.unavailableText(
                        list38.get(list38.size() - 1))
                        .contains("continua salvo")
                && DeviceList.summaryLine(reg38,
                        secondTv.entry.id)
                        .contains("selecionado: TV Samsung")
                && !DeviceList.summaryLine(reg38, null)
                        .contains("192.168")
                && !DeviceList.summaryLine(reg38, null)
                        .contains("AA:BB"),
                "v3.8 acessibilidade e resumo sem IP/MAC");
        check(DeviceList.remove(reg38, heirTv.entry.id) != null
                && DeviceList.byId(reg38, heirTv.entry.id)
                        == null
                && DeviceList.remove(reg38, "nada") == null
                && "devices_registry_v380".equals(
                        DeviceList.KEY_REGISTRY),
                "v3.8 esquecer remove so aquele aparelho");
        // Modelo igual sem MAC e ambiguo: nao chuta casamento.
        java.util.List<DeviceList.Entry> amb38 =
                new java.util.ArrayList<>(java.util.Arrays.asList(
                        DeviceList.tvEntry("TV A", "UN65BU8000",
                                "192.168.0.10", null),
                        DeviceList.tvEntry("TV B", "UN65BU8000",
                                "192.168.0.11", null)));
        DeviceList.Upsert ambUp = DeviceList.upsert(amb38,
                DeviceList.tvEntry("TV C", "UN65BU8000",
                        "192.168.0.12", null));
        check(ambUp.created && amb38.size() == 3,
                "v3.8 mesmo modelo ambiguo nao casa por chute");

        // --- v3.9.0 Tocando na TV: detecção/barra/comandos
        TvNowPlaying.Detection detVisible = TvNowPlaying.detect(
                java.util.Arrays.asList(
                        new TvNowPlaying.Probe("Netflix",
                                TvApps.NETFLIX_ID, 200, true, true),
                        new TvNowPlaying.Probe("YouTube",
                                TvApps.YOUTUBE_ID, 200, false, true)));
        check("Netflix".equals(detVisible.appName)
                && detVisible.visible,
                "v3.9 tocando: visivel ganha de rodando");
        TvNowPlaying.Detection detRunning = TvNowPlaying.detect(
                java.util.Arrays.asList(
                        new TvNowPlaying.Probe("Netflix",
                                TvApps.NETFLIX_ID, 200, false, false),
                        new TvNowPlaying.Probe("HBO Max",
                                TvApps.HBO_MAX_ID, 200, null, true)));
        check("HBO Max".equals(detRunning.appName)
                && !detRunning.visible && detRunning.tvAnswered,
                "v3.9 tocando: so rodando detecta");
        TvNowPlaying.Detection detNone = TvNowPlaying.detect(
                java.util.Arrays.asList(
                        new TvNowPlaying.Probe("Netflix",
                                TvApps.NETFLIX_ID, 404, null, null)));
        TvNowPlaying.Detection detNoAnswer = TvNowPlaying.detect(
                java.util.Arrays.asList(
                        new TvNowPlaying.Probe("Netflix",
                                TvApps.NETFLIX_ID, -1, null, null)));
        check(!detNone.hasApp() && detNone.tvAnswered
                && !detNoAnswer.hasApp()
                && !detNoAnswer.tvAnswered,
                "v3.9 tocando: nenhum x TV nao respondeu");
        check(TvNowPlaying.barMode(detVisible,
                        TvNowPlaying.PositionSource.NONE, -1, -1,
                        TvNowPlaying.PlayState.UNKNOWN)
                == TvNowPlaying.BarMode.INDETERMINATE
                && TvNowPlaying.barMode(detVisible,
                        TvNowPlaying.PositionSource.DLNA, 600,
                        3600, TvNowPlaying.PlayState.PLAYING)
                        == TvNowPlaying.BarMode.REAL
                && TvNowPlaying.barMode(detNone,
                        TvNowPlaying.PositionSource.NONE, -1, -1,
                        TvNowPlaying.PlayState.UNKNOWN)
                        == TvNowPlaying.BarMode.NONE
                && TvNowPlaying.barMode(detNone,
                        TvNowPlaying.PositionSource.DLNA, 60,
                        600, TvNowPlaying.PlayState.PAUSED)
                        == TvNowPlaying.BarMode.REAL,
                "v3.9 barra: real so com posicao DLNA valida");
        check(!TvNowPlaying.hasRealPosition(
                        TvNowPlaying.PositionSource.DLNA, 0, 0,
                        TvNowPlaying.PlayState.PLAYING)
                && !TvNowPlaying.hasRealPosition(
                        TvNowPlaying.PositionSource.DLNA, 9999,
                        600, TvNowPlaying.PlayState.PLAYING)
                && TvNowPlaying.fraction(1800, 3600) == 0.5,
                "v3.9 barra: duracao zero/fora nao inventa");
        check(TvNowPlaying.KEY_PAUSE.equals(
                        TvNowPlaying.toggleKey(
                                TvNowPlaying.PlayState.PLAYING))
                && TvNowPlaying.KEY_PLAY.equals(
                        TvNowPlaying.toggleKey(
                                TvNowPlaying.PlayState.PAUSED))
                && TvNowPlaying.KEY_PAUSE.equals(
                        TvNowPlaying.toggleKey(
                                TvNowPlaying.PlayState.UNKNOWN))
                && TvNowPlaying.stateAfterKey(
                        TvNowPlaying.KEY_PAUSE,
                        TvNowPlaying.PlayState.PLAYING)
                        == TvNowPlaying.PlayState.PAUSED,
                "v3.9 tocando: toggle pausar/continuar");
        check(TvNowPlaying.indeterminateNote("Netflix")
                        .contains("não informa a posição")
                && TvNowPlaying.diagLine(detVisible,
                        TvNowPlaying.PositionSource.NONE,
                        "KEY_PAUSE").contains("Netflix")
                && !TvNowPlaying.diagLine(detVisible,
                        TvNowPlaying.PositionSource.NONE, null)
                        .contains("192.168"),
                "v3.9 tocando: texto honesto e diag sem IP");
        // DLNA: descrição, SOAP, posição, estado, seek
        String dlnaDesc = "<root><device><serviceList>"
                + "<service><serviceType>urn:schemas-upnp-org"
                + ":service:RenderingControl:1</serviceType>"
                + "<controlURL>/upnp/control/RenderingControl1"
                + "</controlURL></service>"
                + "<service><serviceType>urn:schemas-upnp-org"
                + ":service:AVTransport:1</serviceType>"
                + "<controlURL>/upnp/control/AVTransport1"
                + "</controlURL></service>"
                + "</serviceList></device></root>";
        check("http://192.168.0.15:9197/upnp/control/AVTransport1"
                        .equals(TvNowPlaying
                                .parseAvTransportControlUrl(
                                        dlnaDesc,
                                        TvNowPlaying
                                                .dlnaDescriptionUrl(
                                                        "192.168.0.15")))
                && TvNowPlaying.parseAvTransportControlUrl(
                        "<root/>", "http://tv:9197/dmr") == null,
                "v3.9 DLNA: controlURL do AVTransport");
        TvNowPlaying.Position pos39 = TvNowPlaying
                .parsePositionInfo("<u:GetPositionInfoResponse>"
                        + "<TrackDuration>1:00:00</TrackDuration>"
                        + "<RelTime>0:10:30</RelTime>"
                        + "</u:GetPositionInfoResponse>");
        check(pos39.positionSec == 630
                && pos39.durationSec == 3600
                && TvNowPlaying.parseHms("NOT_IMPLEMENTED") == -1
                && TvNowPlaying.parseTransportState(
                        "<CurrentTransportState>PAUSED_PLAYBACK"
                                + "</CurrentTransportState>")
                        == TvNowPlaying.PlayState.PAUSED
                && TvNowPlaying.soapBody("Seek",
                        TvNowPlaying.seekArgs(0.5, 3600))
                        .contains("<Target>0:30:00</Target>"),
                "v3.9 DLNA: posicao/estado/seek");
        check(TvNowPlaying.knownApps().size() >= 4
                && TvNowPlaying.knownApps().get(0).name
                        .equals("Netflix"),
                "v3.9 tocando: apps conhecidos sondados");

        // --- v3.9.0 pareamento permanente
        check("CastControl".equals(Pairing.CLIENT_NAME)
                && Pairing.CLIENT_NAME.equals(
                        SamsungProtocol.CLIENT_NAME)
                && SamsungProtocol.remotePath(null)
                        .contains("name="),
                "v3.9 pareamento: nome do cliente fixo");
        check("AA:BB:CC:DD:EE:FF".equals(
                        Pairing.normalizeMac("aa-bb-cc-dd-ee-ff"))
                && Pairing.normalizeMac("xyz") == null
                && "token_mac_AA:BB:CC:DD:EE:FF".equals(
                        Pairing.macKey("aa:bb:cc:dd:ee:ff"))
                && "token_mac_aa:bb:cc:dd:ee:ff".equals(
                        Pairing.legacyMacKey(
                                "aa:bb:cc:dd:ee:ff"))
                && Pairing.legacyMacKey("AA:BB:CC:DD:EE:FF")
                        == null,
                "v3.9 pareamento: MAC normalizado + grafia antiga");
        check(Pairing.choose("tokMac", "tokIp", "tokOld").source
                        == Pairing.Source.MAC
                && Pairing.choose(null, "tokIp", "tokOld")
                        .source == Pairing.Source.IP
                && Pairing.choose("", null, "tokOld").source
                        == Pairing.Source.LEGACY_MAC
                && !Pairing.choose(null, null, null).hasToken(),
                "v3.9 pareamento: MAC manda, IP espelho, legado");
        check(Pairing.writeKeys("aa:bb:cc:dd:ee:ff",
                        "192.168.0.15").size() == 2
                && Pairing.writeKeys(null, "192.168.0.15")
                        .size() == 1
                && !Pairing.writeKeys("aa:bb:cc:dd:ee:ff",
                        "192.168.0.15").contains(
                                Pairing.macKey(
                                        "11:22:33:44:55:66")),
                "v3.9 pareamento: grava MAC+IP, outra TV nao rouba");
        check(Pairing.onUnauthorized(true, false)
                        == Pairing.UnauthorizedAction
                                .DELETE_AND_REPAIR
                && Pairing.onUnauthorized(true, true)
                        == Pairing.UnauthorizedAction.KEEP_AND_WAIT
                && Pairing.onUnauthorized(false, false)
                        == Pairing.UnauthorizedAction.KEEP_AND_WAIT,
                "v3.9 pareamento: recusado repareia uma vez so");
        check(Pairing.HELP_TEXT.contains(
                        "Notificação de acesso")
                && Pairing.HELP_TEXT.contains(
                        "Ligar com dispositivo móvel")
                && Pairing.HELP_TEXT.contains("pode variar"),
                "v3.9 pareamento: ajuda permanente + WoL");

        // --- v3.9.0 Organizar minha TV
        OrganizeTv.Marks marks39 = new OrganizeTv.Marks();
        marks39.setMark("plex", OrganizeTv.Mark.REMOVE);
        marks39.setMark("plex", OrganizeTv.Mark.FAVORITE);
        check(marks39.markOf("plex")
                        == OrganizeTv.Mark.FAVORITE
                && marks39.remove.isEmpty()
                && OrganizeTv.decodeIds(OrganizeTv.encodeIds(
                        marks39.favorites)).contains("plex"),
                "v3.9 organizar: uma marca por app + persistencia");
        check(OrganizeTv.planFor(new OrganizeTv.Candidate(
                        "Plex", "plex", true),
                        OrganizeTv.Mark.REMOVE)
                        == OrganizeTv.Action.UNINSTALL_GUIDED
                && OrganizeTv.planFor(new OrganizeTv.Candidate(
                        "Netflix", TvApps.NETFLIX_ID, true),
                        OrganizeTv.Mark.REMOVE)
                        == OrganizeTv.Action.REMOVE_SHORTCUT
                && OrganizeTv.planFor(new OrganizeTv.Candidate(
                        "Jellyfin", TvApps.JELLYFIN_ID, false),
                        OrganizeTv.Mark.FAVORITE)
                        == OrganizeTv.Action.INSTALL_GUIDED
                && OrganizeTv.planFor(new OrganizeTv.Candidate(
                        "Netflix", TvApps.NETFLIX_ID, true),
                        OrganizeTv.Mark.FAVORITE)
                        == OrganizeTv.Action.NONE,
                "v3.9 organizar: plano remover/atalho/instalar");
        OrganizeTv.Marks qMarks = new OrganizeTv.Marks();
        qMarks.setMark("plex", OrganizeTv.Mark.REMOVE);
        qMarks.setMark(TvApps.NETFLIX_ID,
                OrganizeTv.Mark.HIDE);
        qMarks.setMark(TvApps.JELLYFIN_ID,
                OrganizeTv.Mark.FAVORITE);
        OrganizeTv.Queue queue39 = OrganizeTv.Queue.build(
                java.util.Arrays.asList(
                        new OrganizeTv.Candidate("Jellyfin",
                                TvApps.JELLYFIN_ID, false),
                        new OrganizeTv.Candidate("Netflix",
                                TvApps.NETFLIX_ID, true),
                        new OrganizeTv.Candidate("Plex",
                                "plex", true)),
                qMarks);
        check(queue39.items.size() == 3
                && queue39.next().candidate.name.equals("Plex"),
                "v3.9 organizar: fila remover>atalho>instalar");
        queue39.finishActive(OrganizeTv.ItemState.DONE,
                "desinstalado confirmado");
        check(queue39.next().candidate.name.equals("Netflix")
                && queue39.summary().contains("1 concluído"),
                "v3.9 organizar: avanca e resume");
        queue39.finishActive(OrganizeTv.ItemState.SKIPPED, "");
        check(queue39.next().candidate.name.equals("Jellyfin")
                && queue39.next() == null,
                "v3.9 organizar: pular nao trava a fila");
        check(OrganizeTv.decideUninstall(404, 1000, 60000)
                        == OrganizeTv.PollDecision.GONE
                && OrganizeTv.decideUninstall(200, 1000, 60000)
                        == OrganizeTv.PollDecision.WAITING
                && OrganizeTv.decideUninstall(200, 61000, 60000)
                        == OrganizeTv.PollDecision.TIMEOUT
                && OrganizeTv.decideInstall(200, 1000, 60000)
                        == OrganizeTv.PollDecision.PRESENT
                && OrganizeTv.decideInstall(404, 61000, 60000)
                        == OrganizeTv.PollDecision.TIMEOUT,
                "v3.9 organizar: polling sumiu/apareceu/timeout");
        check(OrganizeTv.likelyPreinstalled("Netflix")
                && !OrganizeTv.likelyPreinstalled("Plex")
                && OrganizeTv.preinstalledWarning("Netflix")
                        .contains("não permite")
                && OrganizeTv.uninstallTimeoutText("Plex")
                        .contains("ainda aparece instalado"),
                "v3.9 organizar: pre-instalado e timeout honestos");
        OrganizeTv.Marks gridMarks = new OrganizeTv.Marks();
        gridMarks.setMark("a", OrganizeTv.Mark.FAVORITE);
        gridMarks.setMark("b", OrganizeTv.Mark.HIDE);
        check(OrganizeTv.showInGrid("a", gridMarks, false)
                && !OrganizeTv.showInGrid("b", gridMarks, false)
                && !OrganizeTv.showInGrid("c", gridMarks, false)
                && OrganizeTv.showInGrid("b", gridMarks, true)
                && OrganizeTv.showInGrid("c",
                        new OrganizeTv.Marks(), false),
                "v3.9 organizar: grade so favoritos/mostrar todos");
        // Jellyfin: catalogo, instalacao guiada, guia servidor
        boolean jellyCatalog = false;
        for (TvApps.TvApp a : TvApps.catalog()) {
            if (TvApps.JELLYFIN_ID.equals(a.appId)) {
                jellyCatalog = "Jellyfin".equals(a.displayName());
            }
        }
        boolean jellyInstall = false;
        for (TvApps.InstallApp a : TvApps.installCatalog()) {
            if (TvApps.JELLYFIN_ID.equals(a.appId)) {
                jellyInstall = a.experimental;
            }
        }
        check(jellyCatalog && jellyInstall
                && "3202007021208".equals(TvApps.JELLYFIN_ID),
                "v3.9 jellyfin: catalogo + instalar (relatado)");
        OrganizeTv.Queue jellyQueue = OrganizeTv.Queue.build(
                java.util.Collections.singletonList(
                        new OrganizeTv.Candidate("Jellyfin",
                                TvApps.JELLYFIN_ID, false)),
                qMarks);
        check(OrganizeTv.guideFor(jellyQueue.next())
                        .contains("8096")
                && OrganizeTv.guideFor(jellyQueue.active())
                        .contains("servidor"),
                "v3.9 jellyfin: guia servidor 8096");
        check(TvApps.installResultMessage("Jellyfin", 404)
                        .contains("não encontrou"),
                "v3.9 jellyfin: 404 indisponivel honesto");

        // --- v3.9.0 voz Samsung reproducao
        check(VoiceCommands.parse("pausa a TV").type
                        == VoiceCommands.Type.KEY
                && "KEY_PAUSE".equals(
                        VoiceCommands.parse("pausa a TV").key)
                && "KEY_PLAY".equals(
                        VoiceCommands.parse("continua").key)
                && VoiceCommands.parse("avança").type
                        == VoiceCommands.Type.CAST_SEEK
                && VoiceCommands.parse("retrocede").type
                        == VoiceCommands.Type.CAST_SEEK
                && VoiceCommands.parse("volta o vídeo").type
                        == VoiceCommands.Type.CAST_SEEK
                && "KEY_RETURN".equals(
                        VoiceCommands.parse("volta").key),
                "v3.9 voz: pausa/continua/avanca/retrocede");
        check(VoiceCommands.parse("abrir Jellyfin").type
                        == VoiceCommands.Type.LAUNCH
                && TvApps.JELLYFIN_ID.equals(
                        VoiceCommands.parse("abrir Jellyfin")
                                .appId),
                "v3.9 voz: abrir Jellyfin");
        // Início sem controles duplicados (seções)
        check(!DeviceHome.visibleSections(both, true, false)
                        .toString().contains("QUICK")
                && DeviceHome.visibleSections(both, true, false)
                        .contains(DeviceHome.HomeSection.APPS),
                "v3.9 inicio: sem controles rapidos duplicados");


        // --- v3.9.0 Otimizar TV (checklist guiado)
        java.util.List<OptimizeTv.Item> optItems =
                OptimizeTv.items();
        OptimizeTv.Progress optProgress =
                new OptimizeTv.Progress();
        check(optItems.size() >= 8
                && OptimizeTv.nextPending(optItems,
                        optProgress) == optItems.get(0)
                && OptimizeTv.summary(optItems, optProgress)
                        .contains("pendente"),
                "v3.9 otimizar: checklist e proximo pendente");
        optProgress.markDone(optItems.get(0).id);
        optProgress.markSkipped(optItems.get(1).id);
        check(OptimizeTv.nextPending(optItems, optProgress)
                        == optItems.get(2)
                && optProgress.isResolved(optItems.get(0).id),
                "v3.9 otimizar: feito/pulado avanca");
        for (OptimizeTv.Item item : optItems) {
            optProgress.markDone(item.id);
        }
        check(OptimizeTv.nextPending(optItems, optProgress)
                        == null
                && OptimizeTv.summary(optItems, optProgress)
                        .contains("concluída")
                && OptimizeTv.LIMITS_TEXT.contains(
                        "não altera configurações"),
                "v3.9 otimizar: resumo final e limites honestos");
        boolean optRoutes = true;
        for (OptimizeTv.Item item : optItems) {
            if (item.routeKey != null
                    && !item.routeKey.startsWith("KEY_")) {
                optRoutes = false;
            }
        }
        check(optRoutes, "v3.9 otimizar: rotas sao teclas reais");


        // --- v3.10.0 touchpad: gestos -> teclas
        TouchpadGestures.Engine pad =
                new TouchpadGestures.Engine(48);
        pad.onDown(100, 100, 0, 1);
        check(pad.onUp(120).equals(java.util.Collections
                        .singletonList(
                                TouchpadGestures.KEY_ENTER)),
                "v3.10 touchpad: toque = OK");
        pad.onDown(100, 100, 1000, 2);
        check(pad.onUp(1150).equals(java.util.Collections
                        .singletonList(
                                TouchpadGestures.KEY_RETURN)),
                "v3.10 touchpad: dois dedos = Voltar");
        pad.onDown(100, 100, 2000, 1);
        check(pad.onUp(2700).equals(java.util.Collections
                        .singletonList(
                                TouchpadGestures.KEY_TOOLS)),
                "v3.10 touchpad: segurar = Opcoes");
        TouchpadGestures.Engine swipe =
                new TouchpadGestures.Engine(48);
        swipe.onDown(0, 100, 0, 1);
        java.util.List<String> swipeKeys =
                swipe.onMove(60, 104, 100);
        check(swipeKeys.size() == 1
                && TouchpadGestures.KEY_RIGHT.equals(
                        swipeKeys.get(0)),
                "v3.10 touchpad: deslize direita = seta");
        check(swipe.onMove(65, 160, 200).contains(
                        TouchpadGestures.KEY_DOWN),
                "v3.10 touchpad: eixo dominante vertical");
        check(swipe.onUp(250).isEmpty(),
                "v3.10 touchpad: deslize nao vira toque");
        TouchpadGestures.Engine fast =
                new TouchpadGestures.Engine(48);
        fast.onDown(0, 0, 0, 1);
        fast.onMove(400, 0, 50);
        check(fast.pendingSteps() > 0
                && fast.pendingSteps() <= 12
                && fast.drain(60).isEmpty()
                && fast.drain(200).size() == 1,
                "v3.10 touchpad: aceleracao com debounce/teto");
        fast.onCancel();
        check(fast.pendingSteps() == 0
                && TouchpadGestures.Sensitivity.parse("alta")
                        == TouchpadGestures.Sensitivity.NORMAL
                && TouchpadGestures.Sensitivity.parse("HIGH")
                        == TouchpadGestures.Sensitivity.HIGH
                && TouchpadGestures.Sensitivity.NORMAL.next()
                        == TouchpadGestures.Sensitivity.HIGH,
                "v3.10 touchpad: cancelar e sensibilidade");

        // --- v3.10.0 voz paridade TV (Alexa pratica)
        check("KEY_HDMI1".equals(
                        VoiceCommands.parse("HDMI 1").key)
                && "KEY_HDMI2".equals(
                        VoiceCommands.parse("entrada 2").key)
                && "KEY_SOURCE".equals(
                        VoiceCommands.parse("trocar fonte").key)
                && "KEY_MENU".equals(
                        VoiceCommands.parse("abrir menu").key)
                && "KEY_HOME".equals(
                        VoiceCommands.parse("tela inicial").key),
                "v3.10 voz: fonte/HDMI/menu/inicio");
        check(VoiceCommands.parse("aumenta o volume").type
                        == VoiceCommands.Type.VOLUME_UP
                && VoiceCommands.parse("diminui o volume")
                        .type == VoiceCommands.Type.VOLUME_DOWN
                && VoiceCommands.parse("mudo").type
                        == VoiceCommands.Type.MUTE
                && VoiceCommands.parse("canal 5").type
                        == VoiceCommands.Type.CHANNEL_NUMBER
                && VoiceCommands.parse("fechar Netflix").type
                        == VoiceCommands.Type.CLOSE_APP
                && VoiceCommands.parse("desligar a TV").type
                        == VoiceCommands.Type.POWER_OFF,
                "v3.10 voz: volume/mudo/canal/fechar/desligar");


        // ---- v3.10.0 Samsung TV Plus
        boolean tvPlusCatalog = false;
        for (TvApps.TvApp app : TvApps.catalog()) {
            if ("Samsung TV Plus".equals(app.name)) {
                tvPlusCatalog = "TVPLUS".equals(app.appId);
            }
        }
        check(tvPlusCatalog,
                "TV Plus no catálogo como TVPLUS");
        check(TvPlus.channels().size() >= 30
                && TvPlus.byNumber(2042) != null
                && TvPlus.byNumber(2042).name.contains("CNN"),
                "lista curada TV Plus (CNN 2042)");
        check(TvPlus.filter("cnn").size() == 1
                && !TvPlus.filter("filmes").isEmpty(),
                "busca canal TV Plus nome/categoria");
        check(TvPlus.tuneKeys(2042).equals(
                java.util.Arrays.asList("KEY_2", "KEY_0",
                        "KEY_4", "KEY_2", "KEY_ENTER"))
                && TvPlus.tuneKeys(0).isEmpty(),
                "sintonia TV Plus por teclas numéricas");
        java.util.Set<String> tvPlusFavs =
                new java.util.HashSet<>();
        tvPlusFavs.add("2734");
        check(TvPlus.favoritesFirst(TvPlus.channels(),
                tvPlusFavs).get(0).number == 2734,
                "canal TV Plus favorito primeiro");
        check(TvPlus.LIMITS_TEXT.contains("variam")
                && SamsungProtocol.appLaunchMessage("TVPLUS")
                        .contains("ed.apps.launch"),
                "limite TV Plus + reserva ed.apps.launch");
        VoiceCommands.Command tvPlusOpen = VoiceCommands
                .parse("abre o Samsung TV Plus");
        VoiceCommands.Command tvPlusPulse = VoiceCommands
                .parse("abrir pulse");
        VoiceCommands.Command tvPlusCh = VoiceCommands
                .parse("coloca no canal 2042 do TV Plus");
        check(tvPlusOpen != null
                && "TVPLUS".equals(tvPlusOpen.appId)
                && tvPlusPulse != null
                && "TVPLUS".equals(tvPlusPulse.appId),
                "voz abre TV Plus / Pulse");
        check(tvPlusCh != null
                && tvPlusCh.type == VoiceCommands.Type
                        .CHANNEL_NUMBER
                && tvPlusCh.number == 2042
                && "Samsung TV Plus".equals(tvPlusCh.appName),
                "voz canal X do TV Plus");


        // --- v3.10.1: reconexão Chromecast sem spam
        check(ReconnectPolicy.delayAfterFailures(1) == 2000
                && ReconnectPolicy.delayAfterFailures(2) == 5000
                && ReconnectPolicy.delayAfterFailures(3) == 10000
                && ReconnectPolicy.delayAfterFailures(4) == 20000
                && ReconnectPolicy.delayAfterFailures(5) == 40000
                && ReconnectPolicy.delayAfterFailures(6) == 60000
                && ReconnectPolicy.delayAfterFailures(20) == 60000,
                "reconexão: backoff 2/5/10/20/40/60s com teto");
        ReconnectPolicy.Gate rg = new ReconnectPolicy.Gate();
        check(rg.tryAcquire(0, false,
                        ReconnectPolicy.Trigger.AUTOMATIC) == -1,
                "reconexão: automático não tenta não selecionado");
        check(rg.tryAcquire(0, true,
                        ReconnectPolicy.Trigger.AUTOMATIC) == 0,
                "reconexão: automático tenta selecionado");
        check(rg.recordFailure(0),
                "reconexão: 1ª falha vira linha de diagnóstico");
        check(rg.tryAcquire(1000, true,
                        ReconnectPolicy.Trigger.AUTOMATIC) == -1
                && rg.tryAcquire(2000, true,
                        ReconnectPolicy.Trigger.AUTOMATIC) == 0,
                "reconexão: respeita o backoff de 2s");
        check(!rg.recordFailure(2000) && rg.suppressedDiag() == 1,
                "reconexão: 2ª falha suprimida e contada");
        check(rg.tryAcquire(3000, false,
                        ReconnectPolicy.Trigger.MANUAL) == 1
                && rg.failures() == 0 && !rg.stopped(),
                "reconexão: toque libera, zera e devolve suprimidas");
        ReconnectPolicy.Gate rg2 = new ReconnectPolicy.Gate();
        long t = 0;
        boolean lastLogged = false;
        for (int i = 0; i < ReconnectPolicy.MAX_AUTO_FAILURES;
                i++) {
            check(rg2.tryAcquire(t, true,
                            ReconnectPolicy.Trigger.AUTOMATIC) == 0,
                    "reconexão: tentativa automática " + (i + 1));
            lastLogged = rg2.recordFailure(t);
            t += ReconnectPolicy.delayAfterFailures(i + 1);
        }
        check(rg2.stopped() && lastLogged
                && rg2.tryAcquire(t + 999999, true,
                        ReconnectPolicy.Trigger.AUTOMATIC) == -1,
                "reconexão: para após falhas seguidas (com linha)");
        check(rg2.tryAcquire(t, false,
                        ReconnectPolicy.Trigger.SEARCH) >= 0
                && !rg2.stopped(),
                "reconexão: nova busca libera de novo");
        rg2.recordFailure(t);
        check(rg2.recordSuccess() == 0 && rg2.failures() == 0,
                "reconexão: sucesso zera o gate");
        check(ReconnectPolicy.isUserTrigger(
                        ReconnectPolicy.Trigger.SELECTION)
                && !ReconnectPolicy.isUserTrigger(
                        ReconnectPolicy.Trigger.AUTOMATIC),
                "reconexão: seleção é gatilho do usuário");

        // --- v3.10.1: fila serial de abrir/buscar
        LaunchQueue<String> lq = new LaunchQueue<>();
        check(lq.offer("tv:prime", "Abrir Prime Video", "a").offer
                        == LaunchQueue.Offer.START_NOW
                && lq.isBusy(),
                "fila: primeiro pedido começa já");
        LaunchQueue.Result second = lq.offer("tv:hbo",
                "Abrir HBO Max", "b");
        check(second.offer == LaunchQueue.Offer.QUEUED
                && second.position == 1,
                "fila: segundo pedido entra na fila (não some)");
        check(lq.offer("tv:netflix", "Abrir Netflix", "c")
                        .position == 2
                && lq.pendingCount() == 2,
                "fila: ordem de chegada preservada");
        check(lq.offer("tv:hbo", "Abrir HBO Max", "b2").offer
                        == LaunchQueue.Offer.DUPLICATE
                && lq.offer("tv:prime", "Abrir Prime Video", "a2")
                        .offer == LaunchQueue.Offer.DUPLICATE,
                "fila: repetido não duplica (avisa)");
        LaunchQueue.Entry<String> next = lq.finish();
        check(next != null && "b".equals(next.item)
                && "Abrir HBO Max".equals(lq.runningLabel()),
                "fila: finish executa o próximo em ordem");
        check("c".equals(lq.finish().item)
                && lq.finish() == null && !lq.isBusy(),
                "fila: esvazia em ordem e libera");
        LaunchQueue<String> full = new LaunchQueue<>();
        full.offer("k0", "rodando", "0");
        for (int i = 1; i <= LaunchQueue.MAX_PENDING; i++) {
            full.offer("k" + i, "esperando " + i, "" + i);
        }
        check(full.offer("kx", "extra", "x").offer
                        == LaunchQueue.Offer.FULL,
                "fila: cheia recusa com aviso (não silêncio)");

        // --- v3.10.1: parser abrir/buscar confuso
        ContentSearch.Request primeSelf = ContentSearch.classify(
                "Prime Video", "Prime Video");
        check(primeSelf.route == ContentSearch.Route.OPEN_ONLY
                && "Prime Video".equals(primeSelf.service.name),
                "parser: nome do serviço só abre, nunca busca");
        check(ContentSearch.classify("", "Netflix").route
                        == ContentSearch.Route.OPEN_ONLY
                && ContentSearch.classify("filme", "Netflix").route
                        == ContentSearch.Route.OPEN_ONLY
                && ContentSearch.classify(null, "HBO Max").route
                        == ContentSearch.Route.OPEN_ONLY,
                "parser: vazio/genérico só abre o app");
        ContentSearch.Request ytId = ContentSearch.classify(
                "dQw4w9WgXcQ", "Netflix");
        check(ytId.route == ContentSearch.Route.YOUTUBE
                && "dQw4w9WgXcQ".equals(ytId.videoId),
                "parser: ID YouTube não vira busca na Netflix");
        check("dQw4w9WgXcQ".equals(ContentSearch
                        .youtubeVideoIdFrom(
                                "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3"))
                && "dQw4w9WgXcQ".equals(ContentSearch
                        .youtubeVideoIdFrom(
                                "https://youtu.be/dQw4w9WgXcQ"))
                && "dQw4w9WgXcQ".equals(ContentSearch
                        .youtubeVideoIdFrom(
                                "youtube.com/shorts/dQw4w9WgXcQ")),
                "parser: link YouTube (watch/youtu.be/shorts)");
        check(ContentSearch.youtubeVideoIdFrom("Matrix") == null
                && ContentSearch.youtubeVideoIdFrom(
                        "interstelar") == null
                && ContentSearch.classify("Matrix", "Netflix")
                        .route == ContentSearch.Route.SEARCH,
                "parser: título normal continua busca");
        ContentSearch.Request normal = ContentSearch.classify(
                "Duna Parte 2", "hbo");
        check(normal.route == ContentSearch.Route.SEARCH
                && "Duna Parte 2".equals(normal.title)
                && "HBO Max".equals(normal.service.name),
                "parser: busca normal título+serviço");
        check(ContentSearch.classify("Netflix", "Prime Video")
                        .service.name.equals("Netflix"),
                "parser: título-serviço abre aquele serviço");
        check(ContentSearch.classify("Matrix", "inexistente")
                        == null,
                "parser: serviço desconhecido volta null");

        // --- v3.11.0: abas + contexto estrito + mouse
        check(Settings.SECTIONS.length == 4
                && "inicio".equals(Settings.SECTIONS[0])
                && "catalogo".equals(Settings.SECTIONS[1])
                && "controle".equals(Settings.SECTIONS[2])
                && "configuracoes".equals(Settings.SECTIONS[3])
                && "Catálogo".equals(Settings.SECTION_LABELS[1]),
                "abas v3.11: Início/Catálogo/Touch/Configurações");
        check("catalogo".equals(Settings.normalizeSection("assistir"))
                && "catalogo".equals(Settings.normalizeSection("apps"))
                && "inicio".equals(Settings.normalizeSection(null)),
                "abas v3.11: legado assistir/apps cai no Catálogo");
        ContextUi.Context tv = ContextUi.of(false, true, true);
        ContextUi.Context cast = ContextUi.of(true, true, true);
        check(tv == ContextUi.Context.SAMSUNG
                && cast == ContextUi.Context.CHROMECAST
                && ContextUi.of(false, false, false)
                        == ContextUi.Context.NONE,
                "contexto v3.11: seleção define a interface");
        check(ContextUi.showSamsungRemote(tv)
                && !ContextUi.showCastRemote(tv)
                && ContextUi.showTouchpadMouse(tv)
                && ContextUi.showTvPlusChannels(tv)
                && !ContextUi.showAdGuard(tv)
                && !ContextUi.showCastProgress(tv),
                "contexto Samsung: só funções da TV");
        check(ContextUi.showCastRemote(cast)
                && ContextUi.showCastProgress(cast)
                && ContextUi.showAdGuard(cast)
                && !ContextUi.showTouchpadMouse(cast)
                && !ContextUi.showOrganizeTv(cast)
                && !ContextUi.showTvPlusChannels(cast),
                "contexto Chromecast: só funções do Cast");
        check(ContextUi.showTvPlusSection(cast, true)
                && ContextUi.showTvPlusShortcut(cast, true)
                && ContextUi.showTvPlusSection(tv, true)
                && !ContextUi.showTvPlusShortcut(tv, true)
                && !ContextUi.showTvPlusSection(cast, false),
                "TV Plus: sempre visível no Catálogo c/ TV salva");
        check(ContextUi.deviceLabel(tv, "BU8000", "Sala")
                        .contains("BU8000")
                && ContextUi.deviceLabel(cast, "BU8000", "Sala")
                        .contains("Sala"),
                "contexto: aparelho discreto no topo");
        String move = SamsungProtocol.mouseMoveMessage(12, -7,
                123456L);
        check(move.contains("\"Cmd\":\"Move\"")
                && move.contains("ProcessMouseDevice")
                && move.contains("\"x\":12")
                && move.contains("\"y\":-7"),
                "mouse: Move ProcessMouseDevice c/ Position");
        check(SamsungProtocol.mouseClickMessage(true)
                        .contains("LeftClick")
                && SamsungProtocol.mouseClickMessage(false)
                        .contains("RightClick")
                && SamsungProtocol.isTouchEvent(
                        "ms.remote.touchEnable")
                && SamsungProtocol.isTouchEvent(
                        "ms.remote.touchDisable")
                && !SamsungProtocol.isTouchEvent(
                        "ms.remote.imeStart"),
                "mouse: cliques + eventos touch da TV");
        int[] d1 = TouchpadGestures.mouseDelta(10, -10,
                TouchpadGestures.Sensitivity.NORMAL);
        int[] d2 = TouchpadGestures.mouseDelta(10000, 0,
                TouchpadGestures.Sensitivity.HIGH);
        check(d1[0] == 16 && d1[1] == -16
                && d2[0] == TouchpadGestures.MOUSE_MAX_DELTA,
                "mouse: delta escala e limita");
        check(TouchpadGestures.mouseMoveDue(0, 40)
                && !TouchpadGestures.mouseMoveDue(100, 120)
                && TouchpadGestures.Mode.parse("ARROWS")
                        == TouchpadGestures.Mode.ARROWS
                && TouchpadGestures.Mode.parse(null)
                        == TouchpadGestures.Mode.MOUSE,
                "mouse: throttle + modo persistido");
        OrganizeTv.Marks rmMarks = new OrganizeTv.Marks();
        rmMarks.setMark("plex", OrganizeTv.Mark.REMOVE);
        OrganizeTv.Queue rmQueue = OrganizeTv.Queue.build(
                java.util.Collections.singletonList(
                        new OrganizeTv.Candidate("Plex",
                                "plex", true)), rmMarks);
        check(OrganizeTv.guideFor(rmQueue.next())
                        .contains("armazenamento"),
                "organizar: guia pelo armazenamento (BU8000)");

        // --- v3.12.0 rotinas/historico ---
        Routines.Routine routine = new Routines.Routine(7,
                "modo filme");
        routine.context = Routines.Context.SAMSUNG;
        routine.steps.add(new Routines.Step(
                Routines.StepType.WAKE_TV, ""));
        routine.steps.add(new Routines.Step(
                Routines.StepType.OPEN_APP, "Netflix"));
        routine.steps.add(new Routines.Step(
                Routines.StepType.VOLUME_UP, "3"));
        check(routine.valid(), "rotina valida");
        check(!routine.visibleIn(Routines.Context.CHROMECAST),
                "rotina TV nao aparece no Cast");
        check(routine.visibleIn(Routines.Context.SAMSUNG),
                "rotina TV aparece na TV");
        Routines.Routine bad = new Routines.Routine(8, "x");
        bad.context = Routines.Context.CHROMECAST;
        bad.steps.add(new Routines.Step(
                Routines.StepType.TVPLUS_CHANNEL, "2042"));
        check(!bad.valid(), "passo TV invalido em rotina Cast");
        check(!new Routines.Routine(9, "").valid(),
                "rotina sem nome/passo invalida");
        routine.scheduleMinutes = 20 * 60;
        routine.daysMask = 31;
        java.util.List<Routines.Routine> round =
                Routines.decode(Routines.encode(
                        java.util.List.of(routine)));
        check(round.size() == 1
                && round.get(0).steps.size() == 3
                && round.get(0).steps.get(1).param
                        .equals("Netflix")
                && round.get(0).scheduleMinutes == 1200,
                "rotina encode/decode mantem ordem/passos");
        check(Routines.bySpokenName(round, "Modo Filme")
                != null, "voz acha rotina pelo nome");
        check(Routines.bySpokenName(round, "outra") == null,
                "voz ignora nome diferente");
        java.util.Calendar cal = java.util.Calendar
                .getInstance();
        cal.set(2026, 11, 16, 19, 0, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        long nextTrig = Routines.nextTriggerMs(
                cal.getTimeInMillis(), 20 * 60, 31);
        java.util.Calendar nextCal = java.util.Calendar
                .getInstance();
        nextCal.setTimeInMillis(nextTrig);
        check(nextCal.get(java.util.Calendar.HOUR_OF_DAY)
                == 20 && nextCal.get(
                        java.util.Calendar.DAY_OF_MONTH)
                        == 16,
                "proximo disparo hoje 20h seg-sex");
        cal.set(2026, 11, 18, 21, 0, 0);
        nextTrig = Routines.nextTriggerMs(cal.getTimeInMillis(),
                20 * 60, 31);
        nextCal.setTimeInMillis(nextTrig);
        check(nextCal.get(java.util.Calendar.DAY_OF_WEEK)
                == java.util.Calendar.MONDAY,
                "seg-sex pula fim de semana");
        check(Routines.nextTriggerMs(0, -1, 0) == -1,
                "sem agendamento sem disparo");
        check(Routines.daysLabel(31).equals("seg–sex"),
                "rotulo dias");
        java.util.List<UsageHistory.Entry> history =
                UsageHistory.add(java.util.List.of(),
                        new UsageHistory.Entry(1000, "tv",
                                "Netflix", "Filme A"), false);
        history = UsageHistory.add(history,
                new UsageHistory.Entry(2000, "tv",
                        "Netflix", "Filme B"), false);
        history = UsageHistory.add(history,
                new UsageHistory.Entry(3000, "chromecast",
                        "YouTube", "Video"), false);
        check(history.size() == 3
                && UsageHistory.countByApp(history)
                        .get("Netflix") == 2
                && UsageHistory.countByDevice(history)
                        .get("tv") == 2,
                "historico estatisticas por app/aparelho");
        check(UsageHistory.add(history,
                new UsageHistory.Entry(4000, "tv", "HBO Max",
                        "X"), true).size() == 3,
                "historico pausado nao registra");
        check(UsageHistory.decode(UsageHistory.encode(
                history)).size() == 3,
                "historico encode/decode");
        check(UsageHistory.statsText(history)
                .contains("Netflix (2x)"),
                "texto estatisticas");

        System.out.println("TODOS OS " + checks + " TESTES PASSARAM");
    }
}
