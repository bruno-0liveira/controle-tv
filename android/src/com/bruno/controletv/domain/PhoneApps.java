package com.bruno.controletv.domain;

import com.bruno.controletv.devices.samsung.TvApps;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aplicativos de streaming do celular (v1.9, ideia do Bruno: usar
 * os apps do aparelho, tipo HBO Max, para assistir na TV).
 *
 * Verdade técnica, dita na tela sem rodeio: filme de streaming tem
 * DRM — nosso app NÃO consegue pegar o vídeo de dentro do HBO Max
 * e mandar para a TV. Quem transmite é o próprio aplicativo, pelo
 * botão Cast dele, para o Chromecast. Nosso papel é deixar isso
 * fácil: detectar o que está instalado no celular, abrir o app com
 * um toque, mostrar o passo a passo e, quando o mesmo serviço
 * existe na Samsung, oferecer abrir direto nela.
 *
 * Catálogo puro (testável na JVM): nome, pacotes Android conhecidos
 * (o primeiro que estiver instalado ganha) e o appId equivalente na
 * TV Samsung, quando conhecido.
 */
public final class PhoneApps {
    private PhoneApps() {}

    public static final class PhoneApp {
        public final String name;
        public final String[] packages;
        /** appId na Samsung, ou null se não conhecemos/não há. */
        public final String tvAppId;

        PhoneApp(String name, String tvAppId, String... packages) {
            this.name = name;
            this.tvAppId = tvAppId;
            this.packages = packages;
        }

        public boolean hasTvVersion() { return tvAppId != null; }
    }

    private static final List<PhoneApp> CATALOG = new ArrayList<>();
    static {
        // Max: pacote novo (com.wbd.stream) e o antigo do HBO Max.
        CATALOG.add(new PhoneApp("HBO Max", TvApps.HBO_MAX_ID,
                "com.wbd.stream", "com.hbo.hbonow"));
        CATALOG.add(new PhoneApp("Netflix", TvApps.NETFLIX_ID,
                "com.netflix.mediaclient"));
        CATALOG.add(new PhoneApp("Prime Video", TvApps.PRIME_VIDEO_ID,
                "com.amazon.avod.thirdpartyclient", "com.amazon.avod"));
        CATALOG.add(new PhoneApp("Disney+", "3201901017640",
                "com.disney.disneyplus"));
        CATALOG.add(new PhoneApp("Globoplay", "3201908019022",
                "com.globo.globoplay"));
        CATALOG.add(new PhoneApp("YouTube", TvApps.YOUTUBE_ID,
                "com.google.android.youtube"));
        CATALOG.add(new PhoneApp("Spotify", "3201606009684",
                "com.spotify.music"));
        CATALOG.add(new PhoneApp("Plex", "3201512006963",
                "com.plexapp.android"));
        CATALOG.add(new PhoneApp("Paramount+", "3201710014981",
                "com.cbs.ott"));
        CATALOG.add(new PhoneApp("Apple TV", "3201807016597",
                "com.apple.atve.androidtv.appletv"));
    }

    public static List<PhoneApp> catalog() {
        return Collections.unmodifiableList(CATALOG);
    }

    /** Todos os pacotes do catálogo (para o <queries> do manifesto). */
    public static List<String> allPackages() {
        List<String> out = new ArrayList<>();
        for (PhoneApp app : CATALOG) {
            for (String pkg : app.packages) {
                if (!out.contains(pkg)) out.add(pkg);
            }
        }
        return out;
    }

    /** App do catálogo pelo nome falado/digitado, ou null. */
    public static PhoneApp byName(String name) {
        if (name == null) return null;
        String n = TvApps.normalize(name).trim();
        for (PhoneApp app : CATALOG) {
            if (TvApps.normalize(app.name).equals(n)) return app;
        }
        // "max" sozinho é o HBO Max; "prime"/"amazon" é o Prime Video.
        if (n.equals("max") || n.equals("hbo")) return CATALOG.get(0);
        if (n.equals("prime") || n.equals("amazon")) {
            for (PhoneApp app : CATALOG) {
                if (app.name.equals("Prime Video")) return app;
            }
        }
        return null;
    }

    /** App do catálogo pelo appId da Samsung, ou null. */
    public static PhoneApp byTvAppId(String tvAppId) {
        if (tvAppId == null) return null;
        for (PhoneApp app : CATALOG) {
            if (tvAppId.equals(app.tvAppId)) return app;
        }
        return null;
    }

    /**
     * Passo a passo honesto para assistir na TV pelo app do celular.
     * castName: nome do Chromecast ("Chromecast da sala") ou null.
     */
    public static String castGuidance(String appName, String castName) {
        String cast = castName != null && !castName.isEmpty()
                ? "\"" + castName + "\"" : "seu Chromecast";
        return "Para ver o " + appName + " na TV, quem transmite é o "
                + "próprio aplicativo (o filme é protegido, nosso app "
                + "não consegue puxar o vídeo de dentro dele):\n"
                + "1) Deixe a TV na entrada HDMI do Chromecast "
                + cast + ".\n"
                + "2) Toque em \"Abrir " + appName + " no celular\".\n"
                + "3) Escolha o filme e toque no ícone de transmitir "
                + "(Cast) dentro do " + appName + ".\n"
                + "4) Selecione " + cast + " — o filme aparece na TV "
                + "e o celular vira o controle (pausar, volume).";
    }
}
