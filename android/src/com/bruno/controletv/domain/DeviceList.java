package com.bruno.controletv.domain;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lista de aparelhos do Início (v3.8.0, pedido do Bruno:
 * "Refatore para exibir no início a lista de aparelhos
 * encontrados, o usuário seleciona").
 *
 * Antes o aplicativo guardava UMA TV Samsung e UM Chromecast:
 * outra TV/Chromecast da casa aparecia na busca, mas nunca
 * virava selecionável nem substituía o salvo. Agora existe um
 * registro persistente de aparelhos salvos (várias TVs Samsung
 * e vários Chromecasts), alimentado pela busca automática/
 * manual do Início e semeado, na primeira abertura da v3.8.0,
 * a partir do cadastro antigo (tv_ip/tv_mac/tv_model e
 * cast_ip/cast_name) — migração sem perda: as chaves antigas
 * continuam existindo como espelho do aparelho ativo de cada
 * tipo, e token/pin de cada TV continuam nas chaves próprias
 * (token_&lt;ip&gt;/token_mac_&lt;mac&gt;, pin_tv_&lt;mac|ip&gt;),
 * então parear a segunda TV não apaga o pareamento da primeira.
 *
 * Lógica pura, testável na JVM: identidade estável, casamento
 * do achado com o salvo (MAC manda; depois IP; depois nome/
 * modelo sem conflito de MAC), disponibilidade, ordem estável
 * da lista, quem pode ser selecionado, resolução da seleção
 * (um só disponível seleciona sozinho; selecionado que some
 * cede para um disponível só depois que a busca termina —
 * anti-flap) e os textos pt-BR da lista.
 *
 * Ordem da lista (documentada): disponíveis primeiro (TVs
 * Samsung antes de Chromecasts, depois nome e IP), depois os
 * que estão sendo procurados/desconhecidos e por último os
 * salvos que não responderam. O selecionado NÃO pula para o
 * topo ao ser tocado: destaque visual basta e a lista não
 * perde a posição de rolagem/foco à toa.
 *
 * Indisponível (salvo que não respondeu na última busca
 * completa) continua visível, esmaecido, e NÃO é selecionável
 * por toque — tocar explica e, numa TV com MAC conhecido,
 * oferece Ligar TV (Wake-on-LAN, que já existia). Durante a
 * busca, salvo ainda não achado mostra "procurando…" e também
 * não troca a seleção até responder (evita selecionar no
 * escuro); o já selecionado continua valendo durante a busca.
 */
public final class DeviceList {
    private DeviceList() {}

    /** Registro persistente (SharedPreferences controle_tv). */
    public static final String KEY_REGISTRY =
            "devices_registry_v380";
    /** Id do aparelho selecionado pelo usuário. */
    public static final String KEY_SELECTED =
            "selected_device_id";

    /** Teto do registro (casa real tem poucos; evita lixo). */
    public static final int MAX_DEVICES = 32;

    public enum Kind { SAMSUNG, CHROMECAST }

    public enum Availability {
        /** Respondeu na rede agora. */
        AVAILABLE,
        /** Salvo, busca rodando e ainda não respondeu. */
        SEARCHING,
        /** Salvo que não respondeu na última busca completa. */
        UNAVAILABLE,
        /** Salvo, disponibilidade ainda não verificada. */
        UNKNOWN
    }

    /** Um aparelho salvo/encontrado. Campos mutáveis: o
     *  registro atualiza IP/nome/modelo/MAC ao reencontrar. */
    public static final class Entry {
        public final String id;
        public final Kind kind;
        public String name;
        public String model;
        public String ip;
        public String mac;
        /** Só nas cópias de exibição (displayList). */
        public Availability availability = Availability.UNKNOWN;
        /** Só nas cópias de exibição (displayList). */
        public boolean selected;

        Entry(String id, Kind kind, String name, String model,
              String ip, String mac) {
            this.id = id;
            this.kind = kind;
            this.name = name;
            this.model = model;
            this.ip = ip;
            this.mac = mac;
        }

        Entry copy() {
            Entry e = new Entry(id, kind, name, model, ip, mac);
            e.availability = availability;
            e.selected = selected;
            return e;
        }

        public boolean isTv() { return kind == Kind.SAMSUNG; }

        /** Nome para mostrar (nunca vazio). */
        public String displayName() {
            if (!isBlank(name)) return name.trim();
            if (!isBlank(model)) return model.trim();
            return isTv() ? "TV Samsung" : "Chromecast";
        }
    }

    // ------------------------------------------------ identidade

    /**
     * Id estável: TV pelo MAC quando conhecido (sobrevive à
     * troca de IP), senão modelo/nome, senão IP; Chromecast
     * pelo nome amigável, senão IP. O id de um registro NÃO
     * muda quando aprendemos o MAC depois (upsert mantém o
     * id), para a seleção guardada nunca órfã.
     */
    public static String idFor(Kind kind, String name,
                               String model, String ip,
                               String mac) {
        String m = normalizeMac(mac);
        if (kind == Kind.SAMSUNG && m != null) {
            return "tv:mac:" + m;
        }
        String label = !isBlank(name) ? name : model;
        if (!isBlank(label)) {
            return (kind == Kind.SAMSUNG ? "tv:name:" : "cast:name:")
                    + key(label);
        }
        return (kind == Kind.SAMSUNG ? "tv:ip:" : "cast:ip:")
                + (ip == null ? "" : ip.trim());
    }

    public static Entry tvEntry(String name, String model,
                                String ip, String mac) {
        return new Entry(idFor(Kind.SAMSUNG, name, model, ip, mac),
                Kind.SAMSUNG, trimOrNull(name), trimOrNull(model),
                trimOrNull(ip), normalizeMac(mac));
    }

    public static Entry castEntry(String name, String model,
                                  String ip) {
        return new Entry(
                idFor(Kind.CHROMECAST, name, model, ip, null),
                Kind.CHROMECAST, trimOrNull(name),
                trimOrNull(model), trimOrNull(ip), null);
    }

    // ------------------------------------------- registro salvo

    /**
     * Semeia o registro a partir do cadastro antigo (uma TV +
     * um Chromecast) na primeira abertura da v3.8.0. Sem perda:
     * as chaves antigas continuam valendo como espelho.
     */
    public static List<Entry> seedFromLegacy(String tvIp,
                                             String tvMac,
                                             String tvModel,
                                             String castIp,
                                             String castName) {
        List<Entry> out = new ArrayList<>();
        if (!isBlank(tvIp)) {
            out.add(tvEntry(tvModel, tvModel, tvIp, tvMac));
        }
        if (!isBlank(castIp)) {
            out.add(castEntry(castName, null, castIp));
        }
        return out;
    }

    /**
     * Seleção inicial: a guardada (se ainda existir), senão a
     * do tipo lembrado (home_device_choice/cast_selected),
     * senão a primeira TV, senão o primeiro Chromecast.
     */
    public static String initialSelection(List<Entry> registry,
                                          String storedId,
                                          Kind rememberedKind) {
        if (registry == null || registry.isEmpty()) return null;
        if (byId(registry, storedId) != null) return storedId;
        if (rememberedKind != null) {
            Entry e = firstOfKind(registry, rememberedKind);
            if (e != null) return e.id;
        }
        return registry.get(0).id;
    }

    public static Entry byId(List<Entry> registry, String id) {
        if (registry == null || id == null) return null;
        for (Entry e : registry) {
            if (e != null && id.equals(e.id)) return e;
        }
        return null;
    }

    public static Entry firstOfKind(List<Entry> registry,
                                    Kind kind) {
        if (registry == null) return null;
        for (Entry e : registry) {
            if (e != null && e.kind == kind) return e;
        }
        return null;
    }

    public static int countOfKind(List<Entry> registry,
                                  Kind kind) {
        int n = 0;
        if (registry != null) {
            for (Entry e : registry) {
                if (e != null && e.kind == kind) n++;
            }
        }
        return n;
    }

    /** Remove do registro; retorna o removido ou null. */
    public static Entry remove(List<Entry> registry, String id) {
        if (registry == null || id == null) return null;
        for (int i = 0; i < registry.size(); i++) {
            if (id.equals(registry.get(i).id)) {
                return registry.remove(i);
            }
        }
        return null;
    }

    // --------------------------------- casamento achado x salvo

    public static final class Upsert {
        public final Entry entry;
        /** true = aparelho novo no registro. */
        public final boolean created;
        /** IP anterior, se o conhecido mudou de IP. */
        public final String oldIp;

        Upsert(Entry entry, boolean created, String oldIp) {
            this.entry = entry;
            this.created = created;
            this.oldIp = oldIp;
        }
    }

    /**
     * Casa um achado da rede com o registro e atualiza o salvo
     * (IP novo do conhecido acompanha, mantendo id — e quem
     * chama migra token/pin do IP antigo para o novo). Outra
     * TV/Chromecast entra como registro novo, selecionável,
     * sem roubar cadastro nem pareamento do existente.
     *
     * Casamento, nesta ordem: MAC igual; IP igual sem conflito
     * de MAC; nome/modelo igual sem conflito de MAC e sem
     * ambiguidade (dois salvos com o mesmo modelo/nome e sem
     * MAC comparável não casam por nome — o achado vira
     * registro próprio em vez de chutar).
     */
    public static Upsert upsert(List<Entry> registry,
                                Entry found) {
        if (registry == null || found == null) return null;
        Entry match = match(registry, found);
        if (match == null) {
            if (registry.size() >= MAX_DEVICES) {
                // Registro cheio: não cresce sem limite; o
                // achado ainda pode ser exibido por quem chama.
                return new Upsert(found, true, null);
            }
            registry.add(found);
            return new Upsert(found, true, null);
        }
        String oldIp = match.ip;
        boolean ipChanged = !isBlank(found.ip)
                && !found.ip.equals(match.ip);
        if (!isBlank(found.ip)) match.ip = found.ip;
        if (found.mac != null) match.mac = found.mac;
        if (!isBlank(found.name)) match.name = found.name;
        if (!isBlank(found.model)) match.model = found.model;
        return new Upsert(match, false,
                ipChanged ? oldIp : null);
    }

    static Entry match(List<Entry> registry, Entry found) {
        // 1) MAC manda.
        if (found.mac != null) {
            for (Entry e : registry) {
                if (e.kind == found.kind
                        && found.mac.equals(e.mac)) {
                    return e;
                }
            }
        }
        // 2) Mesmo IP, sem MAC conflitante (outra TV que
        //    herdou o IP no DHCP não herda o cadastro).
        if (!isBlank(found.ip)) {
            for (Entry e : registry) {
                if (e.kind == found.kind
                        && found.ip.equals(e.ip)
                        && !macConflict(e, found)) {
                    return e;
                }
            }
        }
        // 3) Nome/modelo, sem conflito e sem ambiguidade.
        Entry candidate = null;
        for (Entry e : registry) {
            if (e.kind != found.kind || macConflict(e, found)) {
                continue;
            }
            if (sameLabel(e, found)) {
                if (candidate != null) return null; // ambíguo
                candidate = e;
            }
        }
        return candidate;
    }

    private static boolean macConflict(Entry a, Entry b) {
        return a.mac != null && b.mac != null
                && !a.mac.equals(b.mac);
    }

    private static boolean sameLabel(Entry a, Entry b) {
        // Chromecast: só o nome amigável identifica (o modelo
        // é genérico, ex. "Chromecast", e casaria aparelhos
        // diferentes da casa).
        if (a.kind == Kind.CHROMECAST) {
            return sameText(a.name, b.name);
        }
        return sameText(a.name, b.name)
                || sameText(a.model, b.model)
                || sameText(a.model, b.name)
                || sameText(a.name, b.model);
    }

    // --------------------------------------------------- lista

    /**
     * Lista de exibição do Início: cópias ordenadas do
     * registro com disponibilidade e seleção marcadas.
     * Disponíveis primeiro (TVs, depois Chromecasts; nome e
     * IP desempatam), procurando/desconhecidos no meio,
     * não-responderam por último. Ordem estável entre buscas:
     * selecionar não move o item.
     */
    public static List<Entry> displayList(List<Entry> registry,
                                          Set<String> availableIds,
                                          Set<String> unavailableIds,
                                          boolean searching,
                                          String selectedId) {
        List<Entry> out = new ArrayList<>();
        if (registry != null) {
            for (Entry e : registry) {
                if (e == null) continue;
                Entry copy = e.copy();
                if (availableIds != null
                        && availableIds.contains(e.id)) {
                    copy.availability = Availability.AVAILABLE;
                } else if (searching) {
                    copy.availability = Availability.SEARCHING;
                } else if (unavailableIds != null
                        && unavailableIds.contains(e.id)) {
                    copy.availability = Availability.UNAVAILABLE;
                } else {
                    copy.availability = Availability.UNKNOWN;
                }
                copy.selected = e.id.equals(selectedId);
                out.add(copy);
            }
        }
        out.sort(DeviceList::compareForDisplay);
        return out;
    }

    static int compareForDisplay(Entry a, Entry b) {
        int ra = availabilityRank(a.availability);
        int rb = availabilityRank(b.availability);
        if (ra != rb) return Integer.compare(ra, rb);
        if (a.kind != b.kind) {
            return a.kind == Kind.SAMSUNG ? -1 : 1;
        }
        int byName = key(a.displayName())
                .compareTo(key(b.displayName()));
        if (byName != 0) return byName;
        String ia = a.ip == null ? "" : a.ip;
        String ib = b.ip == null ? "" : b.ip;
        int byIp = ia.compareTo(ib);
        if (byIp != 0) return byIp;
        return a.id.compareTo(b.id);
    }

    private static int availabilityRank(Availability a) {
        switch (a) {
            case AVAILABLE: return 0;
            case SEARCHING: return 1;
            case UNKNOWN: return 1;
            default: return 2; // UNAVAILABLE
        }
    }

    /**
     * Pode selecionar tocando? Disponível sim; salvo ainda não
     * verificado (busca automática desligada) sim — é escolha
     * do usuário sobre aparelho conhecido. Procurando ainda
     * não (espera responder) e não-respondeu nunca por toque
     * (explica + Wake-on-LAN na TV).
     */
    public static boolean selectable(Entry e) {
        return e != null
                && (e.availability == Availability.AVAILABLE
                        || e.availability == Availability.UNKNOWN);
    }

    /**
     * Resolve a seleção depois de uma busca/sonda: mantém a
     * atual enquanto ela não estiver confirmada indisponível
     * (anti-flap durante a busca); se ela sumiu e há outro
     * disponível, cede para um disponível (tipo lembrado,
     * depois primeiro identificado, depois ordem da lista);
     * sem seleção, um disponível vira a seleção (um só
     * aparelho continua selecionando sozinho). Sem nenhum
     * disponível, mantém a seleção guardada.
     */
    public static String resolveSelection(List<Entry> display,
                                          String currentId,
                                          Kind rememberedKind,
                                          Kind firstKind) {
        if (display == null || display.isEmpty()) {
            return currentId;
        }
        Entry current = byId(display, currentId);
        if (current != null
                && current.availability
                        != Availability.UNAVAILABLE) {
            return currentId;
        }
        Entry pick = null;
        if (rememberedKind != null) {
            pick = firstAvailable(display, rememberedKind);
        }
        if (pick == null && firstKind != null) {
            pick = firstAvailable(display, firstKind);
        }
        if (pick == null) pick = firstAvailable(display, null);
        if (pick != null) return pick.id;
        return currentId;
    }

    private static Entry firstAvailable(List<Entry> display,
                                        Kind kind) {
        for (Entry e : display) {
            if (e.availability == Availability.AVAILABLE
                    && (kind == null || e.kind == kind)) {
                return e;
            }
        }
        return null;
    }

    public static boolean anyAvailable(List<Entry> display,
                                       Kind kind) {
        return display != null
                && firstAvailable(display, kind) != null;
    }

    /**
     * Chave estável da lista desenhada: redesenha só quando
     * algo visível muda (não pisca nem perde rolagem/foco a
     * cada achado repetido da mesma busca).
     */
    public static String renderKey(List<Entry> display,
                                   boolean searching) {
        StringBuilder sb = new StringBuilder();
        sb.append(searching ? "buscando" : "parado");
        if (display != null) {
            for (Entry e : display) {
                sb.append('|').append(e.id)
                        .append(':').append(e.availability)
                        .append(e.selected ? ":sel" : "")
                        .append(':').append(e.displayName())
                        .append(':')
                        .append(e.ip == null ? "" : e.ip);
            }
        }
        return sb.toString();
    }

    // -------------------------------------------------- textos

    public static String kindLabel(Kind kind) {
        return kind == Kind.SAMSUNG ? "TV Samsung" : "Chromecast";
    }

    /** Título da linha: 📺/📡 + nome. */
    public static String title(Entry e) {
        return (e.isTv() ? "📺 " : "📡 ") + e.displayName();
    }

    /**
     * Subtítulo da linha: tipo · modelo (se diferente do nome)
     * · IP (ajuda a distinguir duas TVs do mesmo modelo; é a
     * tela do próprio usuário — diagnóstico mascara).
     */
    public static String subtitle(Entry e) {
        StringBuilder sb = new StringBuilder(kindLabel(e.kind));
        if (!isBlank(e.model)
                && !sameText(e.model, e.displayName())) {
            sb.append(" · ").append(e.model.trim());
        }
        if (!isBlank(e.ip)) sb.append(" · ").append(e.ip);
        return sb.toString();
    }

    /** Selo de estado da linha. */
    public static String chipText(Entry e, boolean playingHere) {
        if (playingHere) return "● tocando";
        if (e.selected) return "✓ Selecionado";
        switch (e.availability) {
            case AVAILABLE: return "● conectado";
            case SEARCHING: return "● procurando…";
            case UNAVAILABLE: return "● não respondeu agora";
            default: return "● salvo";
        }
    }

    /** Linha de ação sob o nome. */
    public static String actionText(Entry e) {
        if (e.selected) return "Assistindo neste aparelho";
        switch (e.availability) {
            case AVAILABLE:
            case UNKNOWN:
                return "Toque para assistir aqui";
            case SEARCHING:
                return "Procurando na rede…";
            default:
                return "Desligado ou fora da rede — toque "
                        + "para opções";
        }
    }

    /** Descrição acessível completa da linha. */
    public static String contentDescription(Entry e) {
        StringBuilder sb = new StringBuilder();
        sb.append(kindLabel(e.kind)).append(' ')
                .append(e.displayName());
        if (!isBlank(e.model)
                && !sameText(e.model, e.displayName())) {
            sb.append(", modelo ").append(e.model.trim());
        }
        switch (e.availability) {
            case AVAILABLE: sb.append(", conectado"); break;
            case SEARCHING: sb.append(", procurando na rede"); break;
            case UNAVAILABLE:
                sb.append(", não respondeu agora"); break;
            default: sb.append(", salvo"); break;
        }
        if (e.selected) sb.append(", selecionado");
        else if (selectable(e)) {
            sb.append(". Toque para assistir aqui");
        }
        return sb.toString();
    }

    /** Explicação ao tocar num indisponível. */
    public static String unavailableText(Entry e) {
        return e.displayName() + " não respondeu na rede agora "
                + "(pode estar desligado ou em outro Wi-Fi), "
                + "então não dá para assistir nele neste "
                + "momento. Ele continua salvo na lista: "
                + "quando voltar a responder, é só tocar "
                + "nele para selecionar.";
    }

    /**
     * Resumo sem dados de rede (diagnóstico/Configurações):
     * contagens e selecionado por tipo/nome — sem IP/MAC.
     */
    public static String summaryLine(List<Entry> registry,
                                     String selectedId) {
        int tvs = countOfKind(registry, Kind.SAMSUNG);
        int casts = countOfKind(registry, Kind.CHROMECAST);
        StringBuilder sb = new StringBuilder();
        sb.append(tvs).append(tvs == 1
                ? " TV Samsung salva" : " TVs Samsung salvas");
        sb.append(", ").append(casts).append(casts == 1
                ? " Chromecast salvo" : " Chromecasts salvos");
        Entry sel = byId(registry, selectedId);
        if (sel != null) {
            sb.append("; selecionado: ")
                    .append(kindLabel(sel.kind)).append(' ')
                    .append(sel.displayName());
        }
        return sb.toString();
    }

    // ------------------------------------------- persistência

    /**
     * Codifica o registro numa string (uma linha por aparelho,
     * campos URL-encoded separados por tab): id, tipo, nome,
     * modelo, IP, MAC. Sem token/pin — segredo mora nas chaves
     * próprias de cada aparelho.
     */
    public static String encode(List<Entry> registry) {
        StringBuilder sb = new StringBuilder();
        if (registry != null) {
            for (Entry e : registry) {
                if (e == null) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(enc(e.id)).append('\t')
                        .append(e.kind.name()).append('\t')
                        .append(enc(e.name)).append('\t')
                        .append(enc(e.model)).append('\t')
                        .append(enc(e.ip)).append('\t')
                        .append(enc(e.mac));
            }
        }
        return sb.toString();
    }

    /** Decodifica tolerando lixo: linha ruim é pulada. */
    public static List<Entry> decode(String stored) {
        List<Entry> out = new ArrayList<>();
        if (stored == null || stored.trim().isEmpty()) return out;
        for (String line : stored.split("\n")) {
            if (out.size() >= MAX_DEVICES) break;
            String[] f = line.split("\t", -1);
            if (f.length < 6) continue;
            String id = dec(f[0]);
            Kind kind;
            try {
                kind = Kind.valueOf(f[1].trim());
            } catch (IllegalArgumentException e) {
                continue;
            }
            if (isBlank(id) || byId(out, id) != null) continue;
            out.add(new Entry(id, kind, trimOrNull(dec(f[2])),
                    trimOrNull(dec(f[3])), trimOrNull(dec(f[4])),
                    normalizeMac(dec(f[5]))));
        }
        return out;
    }

    private static String enc(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s,
                    StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    private static String dec(String s) {
        if (s == null) return null;
        try {
            return URLDecoder.decode(s,
                    StandardCharsets.UTF_8.name());
        } catch (IllegalArgumentException
                | UnsupportedEncodingException e) {
            return s;
        }
    }

    // -------------------------------------------------- helpers

    static String normalizeMac(String mac) {
        return AutoDiscovery.normalizeMac(mac);
    }

    static boolean sameText(String a, String b) {
        return AutoDiscovery.sameText(a, b);
    }

    static boolean isBlank(String s) {
        return AutoDiscovery.isBlank(s);
    }

    private static String trimOrNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    /** Chave de comparação: minúscula, sem acento/espaço extra. */
    static String key(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s.trim(),
                Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.US)
                .replaceAll("\\s+", " ");
        return n;
    }
}
