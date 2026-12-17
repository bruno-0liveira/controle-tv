package com.bruno.controletv.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versionamento do app (v2.1, pedido do Bruno: "colocar
 * versionamento no aplicativo para a gente ter um controle maior").
 *
 * Disciplina (documentada também no README e em VERSIONS.md):
 * - versionName semântico MAJOR.MINOR.PATCH: MAJOR = mudança grande
 *   de organização/comportamento; MINOR = função nova; PATCH =
 *   correção/ajuste sem função nova.
 * - versionCode inteiro sempre crescente (+1 por entrega), é ele que
 *   o Android usa para aceitar instalar por cima.
 * - Toda entrega: APK preservado como controle-tv-bruno-vX.Y.Z.apk,
 *   linha nova em VERSIONS.md (versão, código, data, SHA-256,
 *   destaques) e entrada neste changelog (tela Configurações → Sobre e
 *   versões).
 *
 * Atualização: hoje o APK novo chega por link da Muse. O app já
 * sabe verificar um manifesto JSON hospedado num endereço fixo
 * (configurável na tela Sobre; vazio = desligado) no formato
 * {"versionName":"2.6.0","versionCode":17,"apkUrl":"https://…",
 *  "notes":"…"} — quando o Bruno escolher onde hospedar (ex.:
 * GitHub Releases), basta colar o endereço lá. Nenhum endereço
 * temporário/expirável fica gravado no código.
 *
 * Lógica pura, testável na JVM.
 */
public final class AppVersion {
    private AppVersion() {}

    public static final String VERSION_NAME = "3.12.0";
    public static final int VERSION_CODE = 34;
    /** Data da entrega desta versão (AAAA-MM-DD). */
    public static final String BUILD_DATE = "2026-12-16";

    public static String label() {
        return "v" + VERSION_NAME + " (código " + VERSION_CODE + ")";
    }

    /** Uma entrada do histórico de versões (tela Sobre). */
    public static final class Entry {
        public final String versionName;
        public final int versionCode;
        public final String date;       // AAAA-MM-DD
        public final String highlights; // pt-BR, curto

        Entry(String versionName, int versionCode, String date,
              String highlights) {
            this.versionName = versionName;
            this.versionCode = versionCode;
            this.date = date;
            this.highlights = highlights;
        }
    }

    private static final List<Entry> CHANGELOG = new ArrayList<>();
    static {
        // Mais nova primeiro. Datas = dia da entrega ao Bruno.
        CHANGELOG.add(new Entry("3.12.0", 34, "2026-12-16",
                "Automação + Informação: rotinas suas "
                + "(ligar TV, abrir app/canal TV Plus/HDMI, "
                + "volume, cinema, sleep, fechar outros) "
                + "por toque, voz pelo nome, horário/dia "
                + "com notificação Executar ou ao abrir o "
                + "app — em Configurações, respeitando TV/"
                + "Chromecast. Painel do aparelho, histórico "
                + "local com pausar/apagar e estatísticas "
                + "por app/aparelho, tudo só no celular."));
        CHANGELOG.add(new Entry("3.11.0", 33, "2026-12-16",
                "Reorganização profissional em 4 abas: "
                + "Início virou controle remoto essencial "
                + "(só power/volume/canal/D-pad/play, sem "
                + "catálogo); Catálogo concentra busca, "
                + "Samsung TV Plus bem visível (não some "
                + "mais com Chromecast selecionado — vira "
                + "atalho claro p/ abrir na TV), YouTube, "
                + "novidades e suas listas; Touch reúne "
                + "touchpad, tocando agora e progresso; "
                + "Configurações com aparelhos, perfil e "
                + "avançado. Interface por contexto estrito: "
                + "TV selecionada só mostra funções da TV, "
                + "Chromecast só as dele. Novo modo Mouse no "
                + "touchpad (ponteiro na TV pelo canal que "
                + "ela anunciou; modo Setas continua). "
                + "Excluir app guiado pelo gerenciamento de "
                + "armazenamento da TV (confirmado na "
                + "BU8000), com conferência depois."));
        CHANGELOG.add(new Entry("3.10.1", 32, "2026-12-16",
                "Correções do diagnóstico real na TV: o "
                + "Chromecast salvo inalcançável não é mais "
                + "tentado a cada 2 segundos (espera crescente "
                + "2/5/10/20/40/60s, para após falhas seguidas "
                + "e nunca reconecta em loop o aparelho não "
                + "selecionado; busca, seleção ou toque "
                + "liberam de novo). Abrir/buscar virou fila: "
                + "o segundo pedido executa em ordem em vez de "
                + "ser ignorado, com aviso da posição; o nome "
                + "do serviço nunca vira busca dentro dele "
                + "(só abre o app) e ID/link do YouTube vai "
                + "para o YouTube, nunca busca em streaming. "
                + "Fechar aplicativo confere de novo quando a "
                + "TV não responde e relata com honestidade: "
                + "fechado confirmado, ainda aberto ou não "
                + "foi possível confirmar."));
        CHANGELOG.add(new Entry("3.10.0", 31, "2026-12-16",
                "Touchpad no Controle Samsung: deslize para "
                + "navegar com as setas (com aceleração), "
                + "toque = OK, dois dedos = Voltar, segurar "
                + "= Opções; sensibilidade ajustável nas "
                + "configurações avançadas e D-pad continua "
                + "disponível. Voz com paridade prática do "
                + "controle original (fonte/HDMI/menu/"
                + "início e demais comandos) e guia da Alexa "
                + "na TV em Configurações → Aparelhos e rede "
                + "(o microfone do controle original falava "
                + "com ela por Bluetooth; pelo Wi-Fi a "
                + "Samsung não recebe áudio do celular). "
                + "Samsung TV Plus no Início: canais "
                + "gratuitos pelo celular (lista inicial "
                + "curada, busca e favoritos), tocar abre "
                + "na TV e tenta sintonizar pelo número; "
                + "voz \"abre o Samsung TV Plus\" e "
                + "\"coloca no canal 2042 do TV Plus\". "
                + "Gerenciar apps sem teclas repetidas: "
                + "um cartão Teclas da TV só."));
        CHANGELOG.add(new Entry("3.9.0", 30, "2026-12-16",
                "Reorganização sem duplicatas: Início = "
                + "aparelhos + navegar/assistir; Controle = "
                + "todos os controles; Assistir = suas "
                + "listas; Configurações = ajustes. Novo "
                + "cartão Tocando na TV no Controle Samsung: "
                + "identifica o aplicativo aberto (Netflix/"
                + "Prime/HBO/YouTube) e pausar/avançar/"
                + "voltar/parar funcionam; a barra só mostra "
                + "posição quando a TV informa (DLNA) — "
                + "senão avisa com honestidade. Pareamento "
                + "permanente: nome fixo e token guardado "
                + "por TV, sem pedir autorização toda vez "
                + "(ajuda em Configurações → Aparelhos e "
                + "rede). Organizar minha TV + Otimizar TV: "
                + "marcar o que usa, remover baixados com "
                + "guia e confirmação, tirar atalho de "
                + "pré-instalado, instalar favoritos pela "
                + "loja (inclui Jellyfin) e checklist de "
                + "otimização guiado."));
        CHANGELOG.add(new Entry("3.8.0", 29, "2026-12-16",
                "Lista de aparelhos no Início: a busca "
                + "automática (e o botão \"Buscar "
                + "aparelhos\") agora exibe a lista de "
                + "aparelhos encontrados na rede — todas as "
                + "TVs Samsung e Chromecasts — e você toca "
                + "num item para selecionar onde assistir. "
                + "A seleção fica guardada e vale para o "
                + "aplicativo todo; um só aparelho "
                + "disponível continua selecionando sozinho. "
                + "Aparelho salvo que não respondeu continua "
                + "na lista como indisponível (sem selecionar "
                + "por engano; TV com Wake-on-LAN pode ser "
                + "ligada dali). Segunda TV/Chromecast entra "
                + "na lista sem apagar pareamento nem "
                + "cadastro do primeiro: cada TV guarda o "
                + "seu pareamento."));
        CHANGELOG.add(new Entry("3.7.0", 28, "2026-12-16",
                "Busca automática de aparelhos na tela "
                + "inicial: ao abrir o Início (e de tempos "
                + "em tempos enquanto estiver nele), o "
                + "aplicativo procura sozinho a TV Samsung "
                + "em toda a rede Wi-Fi e o Chromecast, "
                + "mostrando \"Buscando aparelhos na "
                + "rede...\" e o que já achou. Um único "
                + "botão \"Buscar aparelhos\" força a "
                + "busca na hora. Um só aparelho conectado "
                + "é selecionado sozinho; os dois mostram "
                + "o seletor de sempre. Se o IP da TV ou "
                + "do Chromecast conhecido mudar, o "
                + "cadastro acompanha sem perder o "
                + "pareamento. Dá para desligar a busca "
                + "automática nas configurações avançadas."));
        CHANGELOG.add(new Entry("3.6.0", 27, "2026-12-16",
                "O aplicativo agora se chama CastControl: "
                + "nome novo no celular, nas telas, nas "
                + "notificações, no diagnóstico e no nome "
                + "que a TV e o YouTube veem. Por dentro "
                + "nada muda para você: instala por cima da "
                + "versão anterior e mantém pareamento, "
                + "aparelhos salvos, histórico e perfil (o "
                + "arquivo do APK e a atualização automática "
                + "continuam os mesmos). Junto veio uma "
                + "refatoração de manutenção, sem mudar "
                + "comportamento: formatação de datas e "
                + "rótulos, resumo dos aparelhos, textos de "
                + "atualização e o texto do diagnóstico "
                + "saíram da tela principal para classes "
                + "próprias testadas, e código morto foi "
                + "removido."));
        CHANGELOG.add(new Entry("3.5.1", 26, "2026-12-16",
                "Correções do teste real da detecção: o comando "
                + "oficial de pular propaganda agora é MANDADO "
                + "também quando a propaganda é detectada pela "
                + "duração curta (antes o gate bloqueava sem "
                + "mandar), repetindo com limite e com o mudo "
                + "como primeira ação ao detectar. A retomada "
                + "do Continuar assistindo não dispara mais "
                + "seek durante a propaganda: espera o vídeo "
                + "principal voltar. Acelerar agora tenta 10x "
                + "(botão \"Acelerar propaganda 10x\"), mostra a "
                + "velocidade real se o receptor capar, restaura "
                + "1x sozinho e para de retentar na sessão "
                + "quando o YouTube ignora; o manual continua "
                + "podendo tentar."));
        CHANGELOG.add(new Entry("3.5.0", 25, "2026-12-16",
                "Detectar propaganda pela duração curta: o "
                + "YouTube do Chromecast não anuncia o anúncio, "
                + "mas ele deixa assinatura — vídeo longo vira "
                + "segmento de poucos segundos sem poder "
                + "arrastar, com a posição zerada. O vigia "
                + "reconhece (2 confirmações), silencia, tenta "
                + "pular pelo comando oficial e mostra quantos "
                + "segundos restam; ao voltar o vídeo, som e "
                + "velocidade restauram sozinhos. Interruptor "
                + "no cartão de propagandas (ligado) e botão "
                + "\"Não é propaganda\" para corrigir se errar. "
                + "Vídeo curto que você escolheu, Shorts e ao "
                + "vivo não disparam."));
        CHANGELOG.add(new Entry("3.4.1", 24, "2026-12-16",
                "Tentar acelerar a propaganda: botão "
                + "\"Acelerar propaganda (2x)\" e interruptor "
                + "\"Tentar acelerar propaganda "
                + "automaticamente\" no cartão de propagandas "
                + "(Controle e Configurações), e voz "
                + "\"acelera a propaganda\". Manda o comando "
                + "oficial de velocidade do Chromecast e "
                + "observa a resposta: se o YouTube aceitar, "
                + "mostra acelerado e volta ao normal sozinho "
                + "ao fim do anúncio (manual: 60s ou tocar de "
                + "novo); se ignorar, o cartão e o diagnóstico "
                + "dizem. O vídeo nunca fica em 2x."));
        CHANGELOG.add(new Entry("3.4.0", 23, "2026-12-16",
                "Layout responsivo e enquadrado: uma régua só "
                + "de espaçamento (4/8dp), página centrada com "
                + "teto de largura em tela larga, cartões com "
                + "o mesmo respiro e campo nenhum vazando. "
                + "Grades calculam as colunas pela largura e "
                + "pela fonte do Android: apps 2 em pé e mais "
                + "em paisagem/tablet, botões e chips caem de "
                + "coluna com fonte grande em vez de cortar, "
                + "fileira longa de ações quebra em linhas "
                + "iguais. Pôster sempre 2:3, miniatura 16:9, "
                + "título com reticências, tempo/volume com "
                + "números alinhados, estado vazio centrado. "
                + "Girar o celular ou aumentar a fonte "
                + "redesenha no grid novo sem perder a "
                + "rolagem nem a conexão."));
        CHANGELOG.add(new Entry("3.3.0", 22, "2026-12-15",
                "Rolagem travada onde você está: tocar em "
                + "botão/alternar/atualizar não volta mais ao "
                + "topo (só trocar de seção volta). Continuar "
                + "assistindo com % e retomada do ponto exato. "
                + "Lembrete de jogo com aparelho, antecedência "
                + "e editar. Novidades do perfil 1x/dia (com "
                + "chave TMDB). Modo cinema + sleep timer "
                + "(voz: 'modo cinema', 'desliga em 30 "
                + "minutos'). Busca Netflix/Prime/HBO começa "
                + "pela rota que abre e aprende a que não "
                + "busca. Auditoria de arquitetura/segurança/"
                + "lógica aplicada (AUDIT.md): token cifrado, "
                + "pin do aparelho, atualização confere "
                + "assinatura."));
        CHANGELOG.add(new Entry("3.2.0", 21, "2026-12-15",
                "Refatoração e auditoria completa: código "
                + "morto e duplicações removidos, cada função "
                + "num lugar só (mapa em FEATURES.md). "
                + "Propagandas fácil de achar: cartão único em "
                + "Configurações e sempre visível no Controle "
                + "do Chromecast, com Pular propaganda "
                + "automaticamente e Silenciar propaganda. "
                + "Microfone 3D (esfera com brilho/sombra, "
                + "afunda ao tocar) e orb de escuta com "
                + "profundidade."));
        CHANGELOG.add(new Entry("3.1.1", 20, "2026-12-15",
                "Correção urgente: migração defensiva de "
                + "preferências legadas na abertura (recupera "
                + "TV, pareamento, Chromecast, histórico e "
                + "perfil de qualquer arquivo antigo, sem "
                + "sobrescrever o novo) e Início descobre o "
                + "Chromecast na rede mesmo sem ele salvo — "
                + "achou, salva, conecta e seleciona se a TV "
                + "não responder."));
        CHANGELOG.add(new Entry("3.1.0", 19, "2026-12-15",
                "Atualização automática dentro do app "
                + "(Configurações → Atualizações: verifica, "
                + "baixa com progresso, confere SHA-256 e "
                + "instala por cima; fonte GitHub/manifesto no "
                + "avançado — ativa ao publicar no GitHub). "
                + "Microfone pequeno e discreto; escuta enorme "
                + "no centro, redonda estilo Ok Google, com "
                + "anéis reagindo à voz. Início identifica TV "
                + "ou Chromecast (primeiro vira destaque; os "
                + "dois mostram Onde você quer assistir?) e "
                + "vira hub só do selecionado: apps, YouTube, "
                + "minhas buscas e catálogo. Assistir só listas "
                + "(fila com avanço automático, favoritos ★, já "
                + "assistidos, resultados, buscas, recentes) e "
                + "progresso só com barra + parar/pausar/"
                + "continuar, sem ±30s. Rede/aparelhos/scanner "
                + "em Configurações → Aparelhos e rede; "
                + "Controle gerencia o sistema selecionado. "
                + "Primeira vez pergunta seu nome (quem já usa "
                + "não é interrompido) e Perfil completo com "
                + "suas características (gêneros, tipos de "
                + "vídeo, serviços, idioma, família, duração, "
                + "temas) alimentando Para você e sugestões."));
        CHANGELOG.add(new Entry("3.0.0", 18, "2026-12-15",
                "Reorganização completa: só quatro seções "
                + "(Início, Assistir, Controle e Configurações). "
                + "Início limpo com aparelho, tocando agora e "
                + "apps rápidos; Assistir só YouTube, minhas "
                + "buscas e catálogo; Controle só o controle do "
                + "aparelho (propaganda só quando há anúncio). "
                + "Configurações simples por padrão (tema, "
                + "perfil, lembretes, propagandas, sobre) e "
                + "interruptor de configurações avançadas que "
                + "revela scanner/pareamento, gerenciar apps, "
                + "teclado da TV, rotas de busca, TMDB, "
                + "atualização, diagnóstico e dados do perfil. "
                + "Código refatorado em pacotes documentados "
                + "(ui, domain, data, devices, voice, catalog, "
                + "profile, ads, theme), sem perder função nem "
                + "dados/pareamento."));
        CHANGELOG.add(new Entry("2.6.0", 17, "2026-12-15",
                "Tema Claro/Escuro/Automático (segue o modo "
                + "noturno do Android; seletor em Mais → Tema e "
                + "toque rápido no Início) e visual mais "
                + "quadrado com botões 3D que afundam ao tocar. "
                + "YouTube no topo do Assistir: a lista de "
                + "vídeos fica sempre visível (com o tocando "
                + "agora destacado, anterior/próximo e menu ao "
                + "segurar) e \"Minhas buscas no YouTube\" "
                + "guarda tudo o que você buscou, com data, "
                + "aparelho e vídeo escolhido — toque para ver "
                + "os resultados de novo e selecionar. Vigia "
                + "de propaganda no Chromecast: silencia a "
                + "propaganda anunciada e tenta pular pelo "
                + "comando oficial no instante que o YouTube "
                + "libera (anúncio não-pulável fica silenciado, "
                + "sem forçar)."));
        CHANGELOG.add(new Entry("2.5.0", 16, "2026-12-15",
                "Visual novo estilo Google (claro, tecnológico, "
                + "simples): cartões grandes arredondados, botões "
                + "em pílula, navegação com indicador, microfone "
                + "flutuante colorido e folha de escuta com quatro "
                + "pontos coloridos animados. Catálogo de Netflix, "
                + "Prime Video e HBO Max com novidades, em alta, "
                + "Para você e sugeridos por serviço (TMDB grátis "
                + "com sua chave em Mais; sem chave, catálogo "
                + "inicial). Toque em Assistir e abre no aparelho "
                + "automático — o primeiro que identificar na rede "
                + "— ou no selecionado. Meu perfil com relatórios "
                + "do seu gosto e recomendações heurísticas no "
                + "aparelho (nada sai do celular), com 👍/👎/👁 no "
                + "detalhe. Barra de progresso agora completa a "
                + "duração do YouTube (arrastar/Meio funcionam) e "
                + "voz entende só o título (\"My Little Pony\"), "
                + "\"buscar My Little Pony\", \"abrir vídeos do "
                + "My Little Pony em português\" e \"abrir "
                + "catálogo da Netflix\"."));
        CHANGELOG.add(new Entry("2.4.0", 15, "2026-12-15",
                "Barra de progresso do Chromecast: arraste para "
                + "ir a qualquer ponto do vídeo, com tempo "
                + "decorrido/total, botões Início, −30s, "
                + "Play/Pausa, +30s, Meio e Quase fim. Funciona "
                + "com YouTube, Netflix, HBO Max e Prime Video "
                + "tocando no Chromecast (Controle, Assistir e "
                + "mini no Início). Voz: \"voltar do início\", "
                + "\"avançar 30 segundos\", \"ir para o meio\"."));
        CHANGELOG.add(new Entry("2.3.0", 14, "2026-12-15",
                "Sinal de escuta: ao tocar no microfone aparece "
                + "\"🎙️ Ouvindo... pode falar\" com microfone "
                + "pulsante, barrinhas da voz, o que está sendo "
                + "ouvido ao vivo e botão Cancelar. Voz entende "
                + "\"Verifica se tem Matrix no Netflix\". Busca de "
                + "filme com novos caminhos (busca do Android "
                + "direto no aplicativo) e botões \"Tentar outro "
                + "caminho\" / \"Esse funcionou\" no Assistir."));
        CHANGELOG.add(new Entry("2.2.0", 13, "2026-12-15",
                "Abrir automaticamente, sem diálogos de permissão: "
                + "toque/voz abre o app ou a busca direto no "
                + "aparelho selecionado. Busca de filme mais forte "
                + "(esquema do app primeiro, título copiado como "
                + "reserva) e busca dentro do serviço na Samsung. "
                + "Voz entende \"abre o Netflix e coloca Matrix\" e "
                + "\"tem algum lugar para assistir…?\"."));
        CHANGELOG.add(new Entry("2.1.0", 12, "2026-12-15",
                "Versionamento com tela \"Sobre e versões\" e histórico "
                + "completo; \"Buscar filme/série\": diga ou digite o "
                + "título e o serviço (\"assistir Duna no HBO Max\") e "
                + "o app abre a busca dele no aparelho selecionado."));
        CHANGELOG.add(new Entry("2.0", 11, "2026-12-15",
                "Aplicativos pelo aparelho selecionado: Samsung abre "
                + "na televisão; Chromecast abre no celular para "
                + "transmitir. Grade única, voz pelo contexto."));
        CHANGELOG.add(new Entry("1.9", 10, "2026-12-15",
                "Lista de vídeos do YouTube com miniaturas e "
                + "histórico; aplicativos do celular (HBO Max etc.) "
                + "com passo a passo do Cast; TV desligada com botão "
                + "Ligar TV; correção de erro ao reabrir o Chromecast."));
        CHANGELOG.add(new Entry("1.8", 9, "2026-12-15",
                "Voz natural (\"quero ver My Little Pony\") no "
                + "aparelho selecionado; volume do Chromecast com "
                + "barra e limites; botões menores em grades."));
        CHANGELOG.add(new Entry("1.7", 8, "2026-12-15",
                "Chromecast clássico (descoberta, volume, pausa, "
                + "YouTube por voz) + visual corporativo escuro e "
                + "reorganização em cinco seções."));
        CHANGELOG.add(new Entry("1.6", 7, "2026-12-15",
                "Correção do comando de tocar vídeo no YouTube da TV "
                + "(Lounge) com métodos em cascata; voz entende as "
                + "frases reais; diagnóstico sem dados de sessão."));
        CHANGELOG.add(new Entry("1.5", 6, "2026-12-15",
                "Instalar com confirmação guiada na TV e fila; "
                + "comandos de voz; YouTube por voz (experimental); "
                + "lembretes com notificação; desinstalar guiado."));
        CHANGELOG.add(new Entry("1.4", 5, "2026-12-15",
                "Instalar só com códigos confirmados e verificação; "
                + "caminhos para abrir a loja/busca na TV; atalhos "
                + "corrigidos."));
        CHANGELOG.add(new Entry("1.3", 4, "2026-12-15",
                "Fechar aplicativo e fechar todos os outros; "
                + "gerenciar apps (instalar da loja, teclado do "
                + "celular, desinstalar guiado)."));
        CHANGELOG.add(new Entry("1.2", 3, "2026-12-15",
                "Mapeamento dos aplicativos instalados na TV "
                + "(lista da TV ou catálogo), tocar para abrir."));
        CHANGELOG.add(new Entry("1.1", 2, "2026-12-15",
                "Correção do fechamento ao apertar qualquer botão; "
                + "pareamento com estados claros; diagnóstico "
                + "compartilhável."));
        CHANGELOG.add(new Entry("1.0", 1, "2026-12-15",
                "Primeira versão: procura a Samsung no Wi-Fi e vira "
                + "controle remoto (pareamento, Wake-on-LAN, "
                + "atalhos de streaming)."));
    }

    public static List<Entry> changelog() {
        return Collections.unmodifiableList(CHANGELOG);
    }

    /** Texto do histórico para a tela Sobre / compartilhar. */
    public static String changelogText() {
        StringBuilder sb = new StringBuilder();
        for (Entry e : CHANGELOG) {
            sb.append("v").append(e.versionName)
              .append(" (código ").append(e.versionCode)
              .append(") — ").append(e.date).append('\n')
              .append(e.highlights).append("\n\n");
        }
        return sb.toString().trim();
    }

    /**
     * Compara versões semânticas "2.1.0" x "2.0" (partes que faltam
     * valem 0; sufixo não numérico é ignorado). Retorna <0, 0 ou >0.
     * Entrada inválida/nula conta como 0.0.0.
     */
    public static int compare(String a, String b) {
        int[] pa = parseSemver(a);
        int[] pb = parseSemver(b);
        for (int i = 0; i < 3; i++) {
            if (pa[i] != pb[i]) return pa[i] < pb[i] ? -1 : 1;
        }
        return 0;
    }

    static int[] parseSemver(String v) {
        int[] out = {0, 0, 0};
        if (v == null) return out;
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        String[] parts = s.split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            String digits = parts[i].replaceAll("[^0-9].*$", "");
            try {
                out[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            } catch (NumberFormatException ignored) {
                out[i] = 0;
            }
        }
        return out;
    }

    /** Manifesto de atualização hospedado (JSON simples). */
    public static final class UpdateManifest {
        public final String versionName;
        public final int versionCode;
        public final String apkUrl;
        public final String notes;

        UpdateManifest(String versionName, int versionCode,
                       String apkUrl, String notes) {
            this.versionName = versionName;
            this.versionCode = versionCode;
            this.apkUrl = apkUrl;
            this.notes = notes;
        }
    }

    /**
     * Lê o manifesto JSON sem biblioteca: campos de texto/numero
     * simples. Retorna null se faltar versionCode ou apkUrl https
     * (não aceitamos baixar APK por http nem de manifesto quebrado).
     */
    public static UpdateManifest parseManifest(String json) {
        if (json == null) return null;
        String versionName = jsonString(json, "versionName");
        String apkUrl = jsonString(json, "apkUrl");
        String notes = jsonString(json, "notes");
        int code = jsonInt(json, "versionCode");
        if (code <= 0 || apkUrl == null
                || !apkUrl.startsWith("https://")) {
            return null;
        }
        return new UpdateManifest(
                versionName == null ? "" : versionName, code, apkUrl,
                notes == null ? "" : notes);
    }

    /** Há atualização? Código maior manda; nome desempata. */
    public static boolean isUpdateAvailable(UpdateManifest m) {
        if (m == null) return false;
        if (m.versionCode != VERSION_CODE) {
            return m.versionCode > VERSION_CODE;
        }
        return compare(m.versionName, VERSION_NAME) > 0;
    }

    private static String jsonString(String json, String field) {
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(field) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .matcher(json);
        if (!m.find()) return null;
        return m.group(1)
                .replace("\\\"", "\"")
                .replace("\\/", "/")
                .replace("\\n", "\n")
                .replace("\\\\", "\\");
    }

    private static int jsonInt(String json, String field) {
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(field) + "\"\\s*:\\s*\"?(\\d+)\"?")
                .matcher(json);
        if (!m.find()) return -1;
        try { return Integer.parseInt(m.group(1)); }
        catch (NumberFormatException e) { return -1; }
    }

    /**
     * Resumo de versão para copiar/compartilhar (a tela completa
     * com os aparelhos). deviceSummary pode ser null.
     */
    public static String shareText(String deviceSummary) {
        StringBuilder sb = new StringBuilder();
        sb.append(AppInfo.NAME).append(' ').append(label()).append('\n');
        sb.append("Entrega: ").append(BUILD_DATE).append('\n');
        if (deviceSummary != null && !deviceSummary.trim().isEmpty()) {
            sb.append(deviceSummary.trim()).append('\n');
        }
        sb.append('\n').append(changelogText());
        return sb.toString();
    }
}
