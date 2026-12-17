# Histórico de desenvolvimento — CastControl

Registro das versões até a v3.5.1, quando o aplicativo se chamava **Controle TV do Bruno** (renomeado para CastControl na v3.6.0). O README atual é o [README.md](README.md); a tabela de versões fica em [VERSIONS.md](VERSIONS.md).

---

## v3.12.0 — Automação + Informação

- **Rotinas** (Configurações, lugar canônico único):
  nome + aparelho + passos em ordem (ligar TV WoL,
  selecionar aparelho, abrir app/canal TV Plus/HDMI,
  volume por passos, cinema, sleep, fechar outros,
  play/pausa); editor adicionar/remover/reordenar;
  executar por toque, voz pelo nome, horário/dia
  (AlarmManager + notificação Executar, reagenda) ou ao
  abrir o app. Contexto respeitado; falha num passo
  avisa e continua, resumo honesto no diagnóstico.
- **Informação**: painel do aparelho (conectado, app
  atual quando detectável, volume quando informado, IP
  mascarado), histórico local com pausar/apagar,
  estatísticas por app/aparelho ligadas ao perfil.
  Tudo local.
- 557 testes JVM (16 novos). `update.json` v3.12.0 na
  main; falta a Release manual v3.12.0 com o APK.

## v3.11.0 — 4 abas profissionais, contexto estrito, mouse

- **Abas**: Início = controle remoto essencial (sem
  catálogo/listas); Catálogo = busca, Samsung TV Plus bem
  visível, YouTube, novidades/para você, aplicativos do
  contexto e listas guardadas; Touch = touchpad/mouse,
  tocando agora/progresso, reprodução, propagandas;
  Configurações = aparelhos/rede, perfil, tema, avançado,
  organizar/otimizar, atualizações, sobre, diagnóstico.
  Mapa função→aba em FEATURES.md; nenhuma função some.
- **Contexto estrito** (`domain/ContextUi`): Samsung só
  funções da TV; Chromecast só as dele; aparelho discreto
  no topo de cada aba (toque abre seletor); trocar troca
  a interface inteira.
- **Samsung TV Plus achável**: seção sempre visível no
  Catálogo; com Chromecast selecionado vira atalho claro
  "abrir na TV Samsung" (antes sumia). Sem fonte pública
  estável de grade: lista de canais + sintonizar na TV,
  programação no guia do TV Plus na TV (sem inventar).
- **Mouse na TV**: evidência do canal
  ProcessMouseDevice (samsungctl/openHAB) + touchEnable
  emitido pela BU8000; modo Mouse (Move/LeftClick/
  RightClick, throttle, diagnóstico resumido) e modo
  Setas como reserva. Só a TV real prova o ponteiro.
- **Excluir app**: guia pelo gerenciamento de
  armazenamento (confirmado na BU8000), lista do que
  excluir, sondagem depois; pré-instalado só atalho/cache.
- 541 testes JVM (12 novos). `update.json` v3.11.0 na
  main; falta a Release manual v3.11.0 com o APK.

## v3.10.1 — correções do diagnóstico real (BU8000)

- **Spam de reconexão do Chromecast corrigido**: dezenas de
  tentativas ~2s p/ Chromecast salvo inalcançável
  (EHOSTUNREACH) mesmo com a TV selecionada. Agora
  `domain/ReconnectPolicy`: automático só no selecionado,
  backoff 2/5/10/20/40/60s, para após 6 falhas seguidas
  até nova busca/seleção manual/toque; relógio/vigia e
  sonda leve não conectam não selecionado (sonda usa
  mDNS); diagnóstico resumido (1 linha por mudança de
  estado + falhas suprimidas contadas).
- **Busca de conteúdo confusa corrigida**: fila serial de
  abrir/buscar (`domain/LaunchQueue`) — 2º pedido executa
  em ordem com aviso de posição (antes: HBO ignorado
  porque abrir em andamento); `ContentSearch.classify` —
  nome do serviço nunca vira título (só abre o app),
  vazio/genérico só abre, ID/link do YouTube vai p/ o
  YouTube (nunca busca em streaming).
- **Fechamento conferido com honestidade**: conferência
  repete também com HTTP -1/null (caso Netflix; antes
  desistia e contava como fechado), até 4 checagens com
  espera fora da UI; relatório fechado confirmado /
  ainda aberto / não foi possível confirmar.
- Não quebrado (provado no diagnóstico): pareamento sem
  novo pedido, Tocando na TV, teclas, touchpad, busca
  automática, abrir/fechar apps HTTP 200.
- 529 testes JVM (36 novos/atualizados). `update.json`
  v3.10.1 na main; falta a Release manual v3.10.1 com o APK.

## v3.10.0 — touchpad, Samsung TV Plus, Alexa/voz

- **Touchpad** no Controle Samsung: deslizar = setas com
  aceleração/debounce, toque = OK, dois dedos = Voltar,
  segurar = Opções (`KEY_TOOLS`); botões visíveis e D-pad
  mantidos; sensibilidade Baixa/Normal/Alta em
  Configurações avançadas.
- **Samsung TV Plus** no Início: lista curada inicial de
  canais do Brasil (nomes/números públicos, dez/2026),
  busca, favoritos persistidos, sem grade ao vivo. Tocar
  abre `TVPLUS` na TV (POST, reserva `ed.apps.launch`) e
  tenta sintonizar pelo número (desativável; TV não
  confirma). Voz "abre o Samsung TV Plus"/"Pulse" e
  "coloca no canal X do TV Plus". Canais/numeração variam
  por região/modelo.
- **Alexa/voz**: guia em Configurações → Aparelhos e rede
  com limite Bluetooth/LAN explícito; voz ganhou
  fonte/HDMI 1–4, menu e tela inicial.
- Gerenciar apps: 3 D-pads repetidos viraram um cartão
  Teclas da TV só.
- 493 testes JVM (18 novos). `update.json` v3.10.0 na
  main; falta a Release manual v3.10.0 com o APK.

## v3.9.0 — desduplicação, Tocando na TV, pareamento permanente, Organizar/Otimizar

- **Desduplicação** (Bruno: "muitas funções duplicadas,
  tanto no controle quanto no início"): Início =
  aparelhos/selecionar/navegar-assistir (resumo de uma
  linha do tocando agora); Controle = todos os controles;
  Assistir = listas guardadas; Configurações = ajustes.
  Lista completa do que saiu de onde em FEATURES.md.
  Nenhuma função removida.
- **Tocando na TV** no Controle Samsung: identifica o
  aplicativo aberto (REST visible/running dos appIds
  conhecidos), pausar/continuar/avançar/voltar/parar por
  teclas do controle, voz pt-BR ("pausa a TV", "avança",
  "retrocede"). Barra real arrastável só com posição
  informada pela TV via DLNA/UPnP AVTransport; em
  Netflix/Prime/HBO/YouTube a Samsung não expõe posição
  pela rede local → barra indeterminada com aviso honesto.
- **Pareamento permanente**: nome do cliente fixo
  `CastControl` (não deriva mais do nome visível — a
  renomeação da v3.6.0 fez a TV pedir de novo), token por
  MAC normalizado + espelho IP reutilizado em toda
  conexão (controle, lembretes, sleep, pós-Wake-on-LAN),
  conexão mantida ao voltar ao Início, token recusado
  repareia uma vez. Ajuda no app: Notificação de acesso
  "Primeira vez apenas" + manter CastControl permitido +
  "Ligar com dispositivo móvel" (Wake-on-LAN).
- **Organizar minha TV**: marcar ★ uso/remover/ocultar,
  fila guiada com teclas pelo celular e confirmação por
  sondagem (baixado excluído pelo menu da TV confirma
  sumiu; pré-instalado só atalho da Home — não desinstala;
  instalar favorito pela loja confirma na TV; 404 marca
  indisponível e avança), fechar abertos não usados,
  grade só favoritos/Mostrar todos. **Jellyfin** incluído
  (appId relatado 3202007021208, Tizen 6+, pode variar
  por região; precisa servidor Jellyfin em outro aparelho
  da rede, `http://IP-do-servidor:8096`; voz "abrir
  Jellyfin").
- **Otimizar TV**: checklist guiado (software, Smart Hub
  automático, atalhos, recomendações/anúncios, imagem,
  energia/sensor, cache, reiniciar) abrindo a tela certa
  na TV com teclas pelo celular, feito/pular persistido;
  sem prometer alterar configuração por comando.
- 475 testes JVM (34 novos). `update.json` v3.9.0 na
  main; falta a Release manual v3.9.0 com o APK.

## v3.8.0 — lista de aparelhos no início, usuário seleciona

- Pedido do Bruno: "Refatore para exibir no início a lista
  de aparelhos encontrados, o usuário seleciona." A busca
  automática da v3.7.0 (ao abrir/voltar/periódico + botão
  único **🔍 Buscar aparelhos**) agora alimenta uma **lista
  tocável** no Início com todas as TVs Samsung e
  Chromecasts encontrados/salvos, atualizando ao vivo sem
  piscar (redesenha só quando a lista visível muda, rolagem
  preservada). Tocar num item seleciona; a seleção persiste
  e vale para todo o app (contexto de apps, voz, controle).
  Um só aparelho disponível continua selecionando sozinho.
- Vários aparelhos salvos (`domain/DeviceList`): registro
  persistente semeado do cadastro antigo sem perda (chaves
  antigas viram espelho do ativo de cada tipo). Segunda TV
  Samsung aparece selecionável sem roubar cadastro/
  pareamento da primeira — token por MAC (`token_mac_…`,
  com espelho legado por IP) e pin por MAC/IP, por aparelho;
  idem vários Chromecasts (pin por IP, seleção persistida,
  sessão só do selecionado). IP novo do conhecido acompanha
  migrando token/pin; outra TV herdando IP antigo não herda
  cadastro (MAC manda). Esquecer em Configurações apaga só
  aquele aparelho e promove outro salvo do mesmo tipo.
- Indisponível sem sumir: salvo que não respondeu continua
  no fim da lista, esmaecido e não selecionável por toque
  (evita selecionar por engano); tocar explica e, numa TV
  com MAC conhecido, oferece **Ligar TV (Wake-on-LAN)**.
  Durante a busca, "procurando…" sem trocar a seleção até
  responder. Ordem estável: disponíveis (TVs antes de
  Chromecasts, nome/IP), procurando, indisponíveis;
  selecionar não move o item. Linhas ≥64dp com descrição
  acessível (estado/selecionado), pt-BR, temas mantidos.
- Diagnóstico registra a lista (contagens/selecionado) com
  IPs mascarados e sem tokens/MACs. 441 testes JVM
  (16 novos de DeviceList). `update.json` v3.8.0 na main;
  falta a Release manual v3.8.0 com o APK.

## v3.7.0 — busca automática de aparelhos na tela inicial

- Pedido do Bruno: "na tela de início, põe para ele buscar
  automaticamente os aparelhos conectados na rede" — com
  **apenas um botão** de buscar: a busca roda sozinha ao
  abrir o Início e o botão **🔍 Buscar aparelhos** força na
  hora (desabilitado/"Buscando aparelhos na rede..." durante
  a varredura; é o mesmo botão do "tentar de novo" quando
  nada responde, sem outros controles de rede no Início).
- Samsung: varredura da sub-rede Wi-Fi (não só o IP salvo),
  24 sondagens simultâneas com timeout curto na porta 8001
  e identificação por `GET /api/v2/` (modelo/nome/MAC).
  Chromecast: descoberta mDNS `_googlecast._tcp` sempre
  (não só sem salvo). Sonda rápida dos salvos em paralelo;
  lista/chooser atualizando ao vivo; um só aparelho
  seleciona sozinho, os dois mostram o seletor (escolha
  lembrada/manual respeitada, anti-flap com histerese).
- Repetição com debounce: voltar ao Início em seguida não
  revarre (20s), re-busca completa a cada ~60s enquanto
  estiver no Início, teto de 12s, para ao sair da tela ou
  ir para segundo plano. Sem Wi-Fi: mensagem clara.
- Adoção segura (`domain/AutoDiscovery`): aparelho novo é
  salvo; IP novo da TV conhecida (MAC/modelo) ou do
  Chromecast conhecido (mesmo nome) atualiza o cadastro
  migrando token/pin sem apagar pareamento; outra
  TV/Chromecast da casa é listada, mas não substitui o
  salvo automaticamente.
- Diagnóstico registra a busca (início, achados por tipo,
  duração) com IPs mascarados e sem tokens. Interruptor
  "Buscar aparelhos automaticamente na tela inicial" nas
  configurações avançadas, ligado por padrão.
- 425 testes JVM passando (11 novos de AutoDiscovery).
  Versão pronta para atualização automática: `update.json`
  v3.7.0 na main; falta a Release manual v3.7.0 com o APK.

# Controle TV do Bruno

App Android feito só para o Bruno (que vive perdendo o controle
físico): Samsung BU8000 65" + Chromecast clássico o Chromecast,
por voz ou toque, com catálogo dos streamings e perfil de gosto
no aparelho. Java puro, sem dependências; arquitetura e mapa de
pacotes em [`ARCHITECTURE.md`](ARCHITECTURE.md), histórico em
[`VERSIONS.md`](VERSIONS.md).

**APK pronto para instalar: [`controle-tv-bruno.apk`](controle-tv-bruno.apk)**
(v3.5.1, código 26, Android 8.0+, feito para o Galaxy S20 FE do
Bruno; instalar por cima, sem desinstalar — pareamento, aparelhos,
lembretes e históricos são preservados. Versões anteriores
guardadas como `controle-tv-bruno-vX.Y.Z.apk`.)

## v3.5.1 — SKIP_AD heurístico de verdade + acelerar 10x

- Diagnóstico real da v3.5.0 provou a heurística (detectou
  anúncio de 15s, silenciou, restaurou o som, vídeo retomou
  em 9:49), mas o `SKIP_AD` nunca saía: o gate do cliente
  Cast bloqueava sem anúncio do receptor (14 tentativas).
  Agora propaganda detectada pela duração curta **manda o
  comando oficial** repetido com limite (1x/s, teto 30),
  com log de envio/resposta — sem seek por cima do anúncio,
  sem recarregar o vídeo, sem mexer no stream.
- **Mudo é a primeira ação** ao detectar (antes de
  acelerar/pular), na mesma thread do pular.
- Retomada do Continuar assistindo não dispara mais seek
  durante a propaganda (o seek caía no segmento de 6s e era
  clampado): espera o vídeo principal voltar
  (duração/seek) ou a posição chegar ao alvo sozinha.
- Acelerar agora tenta **10x** (botão **Acelerar propaganda
  10x**): se o receptor capar (ex.: 2x), o cartão mostra a
  velocidade real; restaura 1x sozinho; veredito "ignorou"
  para os retries automáticos na sessão (manual continua).
- 402 testes JVM passando (7 novos: gate, retomada, 10x).

## v3.5.0 — detectar propaganda pela duração curta

- O YouTube do Chromecast do Bruno não anuncia a propaganda
  (`breakStatus` ausente; acelerar 2x foi ignorado no teste
  real), mas o anúncio de 6s deixou assinatura: vídeo
  principal 12:38 com seek → segmento 0:06 **sem seek**,
  posição zerada → volta a 9:46/12:38.
- Novo `AdGuard.HeuristicDetector`: principal conhecido
  ≥120s + segmento ≤60s (≤90s só com evidência forte) sem
  seek, posição resetada, **2 confirmações** em estados
  distintos. Vídeo curto escolhido, Shorts e ao vivo não
  disparam; buffering sem duração não confirma.
- Detectado = mesmas ações oficiais do anúncio anunciado:
  silencia/restaura, tenta `SKIP_AD` repetido com limite,
  tenta acelerar se o interruptor estiver ligado; cartão
  mostra "Propaganda detectada (duração curta)" com segundos
  restantes. Fim do segmento restaura som/velocidade.
- Interruptor **Detectar propaganda pela duração curta**
  (ligado) + botão **Não é propaganda** no cartão
  (Controle e Configurações); diagnóstico registra a
  evidência (durações/seek/posição, sem ids de sessão).
- 395 testes JVM passando (8 novos da heurística).

## v3.4.1 — tentar acelerar a propaganda (2x)

- Cartão **Propagandas no Chromecast** (Controle e
  Configurações): botão **Acelerar propaganda (2x)** /
  **Voltar ao normal (1x)** e interruptor **Tentar acelerar
  propaganda automaticamente** (ligado; só age quando o
  receptor anuncia o anúncio). Voz: "acelera a propaganda".
- Comando oficial `SET_PLAYBACK_RATE` do Cast (2.0); o
  `playbackRate` do `MEDIA_STATUS` diz se aceitou — cartão
  mostra "tentando acelerar…", "acelerada 2x ✓" ou "o
  YouTube ignorou", e o diagnóstico registra (sem ids de
  sessão). Sem comando de velocidade documentado na Lounge,
  então é só Cast.
- Nunca deixa o vídeo em 2x: restaura 1.0 ao fim do anúncio,
  em 60s no manual, ao pausar, ao desligar o automático ou
  ao sair do app. Tentativas com limite (2s, teto 30).
- 387 testes JVM passando (6 novos de velocidade/
  restauração/voz).

## v3.4.0 — layout responsivo, tudo enquadrado no grid

- **Uma régua só** (`ui/LayoutGrid` + tokens no `UiKit`):
  espaçamento 4/8dp, página com padding único e **teto de
  conteúdo de 840dp** centrado em tela larga/tablet, cartão
  com padding de 16dp e vão de seção de 16dp em toda tela —
  campo nenhum encosta na borda nem vaza do cartão.
- **Colunas calculadas** pela largura útil e pela escala de
  fonte do Android: grade de apps 2 em pé, 4 em paisagem,
  até 5 em tablet; botões/chips caem de coluna com fonte
  grande em vez de apertar/cortar; fileira longa de ações
  (5–6 botões do vídeo) quebra em linhas iguais; tiles da
  mesma linha com altura igual e última linha completada.
- **Proporção fixa**: pôster do catálogo sempre 2:3 e
  miniatura de vídeo 16:9, proporcionais à largura; título
  com reticências (2 linhas), tempo/volume/contagem com
  números tabulares alinhados, barras do Perfil com rótulo
  e valor em colunas alinhadas, estado vazio centrado.
- **Formulários enquadrados**: campo/slider/checkbox ocupa
  a largura do cartão com margem da escala, alvo de toque
  mínimo de 48dp; orbe de escuta pela menor dimensão (em
  paisagem não estoura a altura).
- **Girar/fonte grande redesenha** no grid novo (paisagem
  liberada) sem recriar a Activity: rolagem preservada,
  TV/Chromecast continuam conectados. Estilo quadrado 3D e
  microfone 3D mantidos; nenhuma função removida.
- 381 testes JVM passando (9 novos do grid: breakpoints,
  colunas por fonte, tiles/poster/miniatura).

## v3.3.0 — rolagem travada, continuar, jogo, novidades, cinema/sleep, auditoria

- **Rolagem não volta ao topo**: tocar em botão/alternar ou
  atualização assíncrona mantém você onde estava (posição +
  âncora + linhas horizontais, por tela). Só trocar de seção
  na barra inferior abre no topo; resultados do YouTube
  continuam rolando até a lista.
- **Continuar assistindo** (Início + Assistir): posição do
  YouTube no Chromecast vira % assistido; toque retoma do
  ponto exato (−5s); >95% sai; título do catálogo aberto
  entra como começado. Na Samsung (sem posição) fica começado.
- **Lembrete de jogo**: jogo, data/hora, canal/app, aparelho
  (Automático/TV/Chromecast), avisar X min antes, editar/
  apagar; notificação com **Abrir** executa no aparelho;
  voz: "me lembra do jogo amanhã às 21h no Prime Video, me
  avisa 15 minutos antes, no Chromecast".
- **Novidades do perfil** (Perfil): checagem ~diária, só
  título novo que combina com seu gosto, sem repetir; toque
  abre o título. Precisa da chave TMDB (sem ela, sem spam).
- **Modo cinema + sleep timer** (Início/Controle): um toque
  (volume preset no Chromecast + app/último vídeo; tema
  escuro opcional) e sleep 15/30/60/90/personalizado
  pausando/parando/desligando, contagem visível, cancelar;
  voz: "modo cinema", "desliga em 30 minutos".
- **Busca Netflix/Prime/HBO**: começa pela rota que abre
  (https com pacote), pula rota que falhou/não buscou nesta
  versão do app, título copiado + "segure no campo e cole"
  ao voltar. Nenhum serviço documenta busca preenchida —
  detalhe honesto em `AUDIT.md`.
- **Auditoria aplicada** (`AUDIT.md`): `.gitignore` da chave
  de assinatura, token nunca em texto puro + pin TOFU de
  TV/Chromecast, segredos cifrados (Keystore), atualização
  confere pacote/versão/assinatura, redirects desligados,
  diagnóstico mascarado, Esquecer aparelho, comando Cast
  durante queda reenviado 1x ao reconectar.
- 372 testes JVM passando.

## v3.2.0 — refatoração/auditoria + propaganda fácil de achar + mic 3D

- Auditoria completa (mapa em `FEATURES.md`): código morto
  removido (`appBtn`, `fullWidthBtn`, `unifiedServicesCard`,
  `ytOtherResult`, `MicView.setHeard`), duplicação do cartão de
  propagandas mesclada, `WsSmokeTest` corrigido p/ o construtor
  atual. MainActivity: 10.824 → 10.770 linhas.
- **Pular propaganda automaticamente** agora é fácil de achar:
  cartão único **Propagandas no Chromecast** em Configurações
  (modo simples, completo) e **sempre visível no Controle** com o
  Chromecast selecionado — status do vigia, silenciar, pular
  automático, pular agora e mudo rápido.
- Microfone 3D: esfera com degradê radial, brilho, sombra e
  afundamento ao tocar; orb de escuta com sombra/profundidade.
- 343 testes JVM passando.

## v3.1.1 — correção urgente (dados + Chromecast identificado)

- Diagnóstico real da v3.1.0: TV/Chromecast salvos e pareamento
  vieram nulos, onboarding rodou como instalação nova e o contexto
  ficou na TV com o Chromecast o Chromecast achado no mDNS.
- Verificação nos APKs preservados v1.0–v3.1.0: nome das
  preferências sempre `controle_tv` (explícito), mesmo pacote e
  mesma assinatura — a refatoração de pacotes não órfã o arquivo.
  Ainda assim, `data/PrefsMigration` varre `shared_prefs/` na
  abertura (antes de qualquer leitura/onboarding) e funde qualquer
  arquivo legado no atual sem sobrescrever valor novo, idempotente,
  só contagens no diagnóstico.
- Causa da identificação: a sonda do Início só testava IP já salvo.
  Agora, sem Chromecast salvo, ela descobre via mDNS; achou, adota
  (salva, conecta) e seleciona se a TV não responder. Scanner das
  Configurações também adota ao achar.

## v3.1.0 — atualização automática, Início-hub, Assistir listas, Perfil completo

- **Atualização automática**: Configurações → Atualizações
  (verificar agora, automático a cada 12h, Depois lembra em 24h);
  baixa com progresso/cancelar, confere SHA-256 e instala por cima
  (mesma assinatura, preserva tudo). Fonte no avançado: GitHub
  usuário/repositório ou manifesto HTTPS. **Ativa ao publicar no
  GitHub** — passo a passo em [`UPDATE.md`](UPDATE.md),
  ferramenta `tools/publish-update.py`, exemplo `update.json`.
- **Microfone pequeno/discreto (48dp)** e **escuta enorme** no
  centro, redonda estilo Ok Google: anéis reagindo à voz, arcos
  das quatro cores, "Ouvindo..." e transcrição grandes.
- **Início identifica primeiro** TV ou Chromecast: um só vira
  destaque automático; os dois mostram **Onde você quer
  assistir?** (primeiro pré-selecionado, escolha guardada). Hub
  só do selecionado: tocando agora, controles rápidos, apps,
  YouTube + Minhas buscas e catálogo — navegar já no Home.
- **Assistir só listas**: fila (adicionar/reordenar/remover,
  avanço automático ao terminar no Chromecast), ★ favoritos,
  já assistidos/histórico, resultados, Minhas buscas, recentes.
  Progresso só barra arrastável + Parar/Pausar/Continuar
  (sem ±30s em lugar nenhum do cartão; voz de seek continua).
- **Mapa final**: rede/aparelhos/scanner/IP em Configurações →
  **Aparelhos e rede** (técnico atrás do avançado); Controle
  gerencia o sistema selecionado (remoto completo/apps/fechar;
  Chromecast volume/progresso/liberar; propaganda só ativa).
- **Primeira vez** pergunta o nome ("Olá, <nome>"; quem já usa
  migra sem interromper; editar em Perfil) + passo opcional de
  gostos. **Perfil completo** em Configurações: avatar+nome,
  características declaradas (gêneros, tipos de vídeo YouTube,
  serviços, idioma dublado/legendado, família, duração, temas
  livres) alimentando Para você/sugeridos/sugestões de busca,
  relatórios, Seu estilo, listas, pausar/apagar/reiniciar e
  compartilhar — tudo de gosto num lugar só.

## v3.0.0 — reorganização completa: simples por padrão, avançado atrás de interruptor

Pedido do Bruno: *"Reorganize o aplicativo, oculta o que não está
sendo utilizado, o que for configuração, coloque em configurações.
Eu quero que você faça uma reorganização completa no aplicativo,
refatorando totalmente e exibir somente o que é necessário. Caso o
usuário queira ter acessos mais avançados, incluir no
configurações, ativar um botão para ativar configurações mais
avançadas. Eu quero um aplicativo limpo, com clean code, bem
estruturado e documentado."*

### Interface limpa (4 seções)

- Navegação inferior com **quatro** seções: **Início · Assistir ·
  Controle · Configurações** (Apps e Mais saíram do topo).
- **Início**: seletor Automático/Samsung/Chromecast, aparelhos
  salvos, "tocando agora" só com sessão ativa, grade rápida só
  com apps mapeados na TV/instalados no celular e microfone
  flutuante. Nada de scanner, IP manual, atalhos ou diagnóstico
  (scanner só aparece sem aparelho salvo, no primeiro uso).
- **Assistir**: YouTube (busca, lista sempre visível, Minhas
  buscas) e catálogo dos streamings (novidades/Para você/
  sugeridos). Perfil, busca de filme/série, grade de apps e
  lembretes saíram daqui.
- **Controle**: só o controle do aparelho selecionado
  (D-pad/volume/canal/ligar ou progresso/volume do Chromecast);
  cartão de propaganda só quando há anúncio ativo; conexão/
  reconectar só quando não está pareado ou a TV não responde.
- **Configurações** (simples): tema Claro/Escuro/Automático, Meu
  perfil/relatórios, lembretes, interruptores de propagandas,
  Sobre e versões e o interruptor **Configurações avançadas**
  (guardado, desligado por padrão).

### Modo avançado

Ligando o interruptor em Configurações, aparecem agrupados:
**Rede e pareamento** (scanner, reconectar, Wake-on-LAN),
**Aplicativos da TV** (grade completa, instalar/desinstalar/
teclado, fechar os outros, liberar Chromecast, fila pendente só
quando há pendência), **busca de filme/série** com rotas/
variantes, **chave TMDB**, **vigia de propaganda detalhado**,
**perfil e dados** (pausar/apagar/reiniciar no fim de Meu
perfil), **atualização** (em Sobre) e **diagnóstico/exportar**.
Desligar oculta tudo isso em todo o app, sem apagar nada e sem
botão morto: visibilidade contextual (Samsung só com TV,
Chromecast só com sessão, propaganda só com anúncio).

### Clean code

- Código refatorado em pacotes por responsabilidade — `ui/`,
  `domain/`, `data/`, `devices/samsung`, `devices/cast`,
  `voice/`, `catalog/`, `profile/`, `ads/`, `theme/` — com
  Javadoc nas classes públicas, regras de visibilidade puras e
  testáveis em `domain/Settings`, componentes da folha de escuta
  extraídos (`ui/MicView`, `ui/DotsView`, `ui/UiKit`) e código
  morto removido. Mapa, fluxo de dados e como adicionar função
  em [`ARCHITECTURE.md`](ARCHITECTURE.md).
- Sem mudança de comportamento nem de dados: mesmas chaves de
  preferência, mesmo pareamento/token, mesma assinatura debug —
  instala por cima da v2.6.0 preservando tudo.

## v2.6.0 — tema claro/escuro, botões 3D, YouTube visível, vigia de propaganda

Retornos do Bruno sobre a v2.5.0: *"Gostei do layout, mas gostaria
de um tema mais escuro ou que desse possibilidade do usuário
escolher automaticamente ou manualmente entre light e dark.
Melhora um pouco os botões e o visual está muito arredondado e
quero um pouco mais quadrado com o efeito 3D"*; *"A lista dos
vídeos que estão rolando no YouTube, por exemplo, não está
aparecendo. Refatorar para deixar também visível todas as buscas
que foram feitas no YouTube. Quero identificar tudo o que foi
buscado e ir selecionando"*; e *"É possível colocar um script
dentro do programa para que ele fique tentando pular a propaganda
no YouTube quando aparecer?"*.

### Tema + forma

- **Claro / Escuro / Automático** (padrão Automático, seguindo o
  modo noturno do Android ao vivo, sem recriar a tela nem derrubar
  TV/Chromecast): seletor em **Mais → Tema** e botão rápido no
  cabeçalho do Início que gira os três. A escolha fica guardada,
  aplica na hora em todas as telas (folha de escuta, diálogos,
  catálogo, gráficos do perfil, barras do sistema).
- Escuro grafite/azul-marinho (`#0F141A`, cartões `#1B232E`) com
  acentos Google clareados e contraste AA; claro mantém o visual
  da v2.5.0.
- **Mais quadrado + 3D tátil**: cartão 24→12dp, botão pílula→10dp,
  chip 8dp, bloco de app 12dp, busca 10dp, folha de escuta 16dp,
  microfone flutuante vira squircle. Botões/cartões com degradê
  (topo claro), contorno de 1dp e **borda inferior escura**;
  pressionado afunda sobre a borda, desativado fica plano. Vale
  para D-pad, volume/canal, navegação, grade de apps, pôsteres e
  o polegar da barra de progresso (quadrado).

### YouTube sempre visível (Assistir)

Diagnóstico do "não está aparecendo": o catálogo + perfil vinham
antes do YouTube e empurravam a lista para baixo da dobra; a voz
tocava sem trocar de tela (a lista ficava noutra seção); e a
última lista vivia só na memória (sumia ao fechar/recriar).
Correções:

- **YouTube no topo do Assistir**, com atalhos **▶ YouTube |
  🔎 Minhas buscas | 🎬 Catálogo**; depois da busca a tela rola
  até a lista. Voz fora do Assistir abre o Assistir já mostrando
  a lista (no Chromecast, a lista da tela dele continua).
- Lista **sempre com estado**: procurando, erro com **Tentar de
  novo**, vazia com orientação ou os resultados (miniatura,
  título, canal, duração), selo **▶ Tocando agora** no vídeo que
  está rolando, **Anterior/Próximo resultado** e menu ao segurar
  um vídeo (tocar no selecionado/Chromecast/TV/celular,
  próximo/anterior, compartilhar). A última busca + resultados +
  tocando ficam guardados e voltam ao reabrir.
- **Minhas buscas no YouTube**: toda busca (voz ou digitada)
  registrada com data/hora, aparelho, nº de resultados e vídeo
  escolhido (até 30, semeado do histórico antigo e do perfil).
  Tocar em **Ver resultados desta busca** reexecuta e mostra a
  lista para selecionar; **Repetir o escolhido** toca de novo;
  ✕ apaga uma; limpar apaga tudo. **Vídeos recentes** logo abaixo.

### Vigia de propaganda no Chromecast (só caminho oficial)

Pesquisa na documentação do Cast: o `MEDIA_STATUS` traz
`breakStatus` (tempos do anúncio e `whenSkippable`) **somente
enquanto a propaganda toca e só se o aplicativo receptor
anunciar**; pular é o comando oficial `SKIP_AD`, anunciado no bit
`COMMAND_SKIP_AD` (512) de `supportedMediaCommands`. O receptor
do YouTube (MDX/Lounge) não expôs esses campos nos testes reais —
sem campo explícito, não dá para saber que é propaganda, e o app
não chuta pelo título.

- **Vigia** (Controle do Chromecast e Mais → Propagandas):
  interruptores **Silenciar propaganda** e **Tentar pular
  propaganda automaticamente** (ligados por padrão). Com sessão
  do YouTube no Chromecast, o app consulta o estado ~1x/s (fora
  da thread da UI; para em segundo plano e quando a sessão acaba).
- Propaganda anunciada: **silencia** o Chromecast e devolve o som
  ao acabar (respeitando mudo anterior e desmudo manual), com selo
  "Propaganda detectada — tentando pular…" / contagem até liberar
  / "não pulável, silenciada". No instante em que o receptor
  libera o pular, manda o **SKIP_AD oficial**, repetindo com
  limite (1x/s, até 30 tentativas por anúncio) até acabar; botão
  **Pular propaganda** só acende quando o receptor anuncia que
  pode. Tentativas e campos presentes vão para o Diagnóstico
  (sem ids de sessão).
- Limite honesto: anúncio **não-pulável ele não força** — nada de
  seek por cima, recarregar o vídeo ou mexer no stream; fica
  silenciado até acabar. `QUEUE_NEXT` não é usado (pula para o
  próximo vídeo da fila, não é pular propaganda). Se o aplicativo
  não anunciar a propaganda, vale o **Mudo rápido** manual — ou o
  **YouTube Premium**, caminho oficial sem propagandas.

## v2.5.0 — visual Google, catálogo dos streamings, aparelho automático, meu perfil

Pedidos do Bruno nesta rodada: *"Não funciona corretamente. Melhore
também o ícone de escuta. Coloque algo parecido com o do Google"*;
*"Refatore o layout para ficar mais tecnológico. Faça algo parecido
com o Google. Algo bem tecnológico, simples, intuitivo. Deixe
robusto"*; o catálogo de cada streaming para acompanhar as
novidades e, ao clicar, abrir automaticamente no Chromecast ou na
televisão — **o que identificar primeiro na rede**; relatórios do
perfil de gosto; e uma **inteligência heurística** que acompanha o
estilo de filme que ele gosta e sugere pelos catálogos.

### A ideia do projeto

Catálogo de cada streaming (Netflix, Prime Video, HBO Max) para
acompanhar as **novidades**; interessou, um toque em **Assistir**
abre automaticamente no aparelho — no modo **Automático** (novo,
ao lado de Samsung/Chromecast no seletor), o app sonda os dois em
paralelo e usa o primeiro que identificar na rede (quem já estiver
tocando/ligado ganha; a última escolha vale por 10 min para não
ficar trocando), com selo "Automático: Chromecast" /
"Automático: Samsung …" e a corrida registrada no Diagnóstico.

### Visual (inspirado em Google Home / Material You, original)

Tema claro: fundo off-white `#F8F9FA`, cartões brancos com cantos
de 24dp e sombra suave, botões tonais em pílula (azul primário
`#1A73E8`, vermelho/amarelo/verde só em voz/estado), navegação
inferior com indicador em pílula, Início com saudação e cartões de
aparelho com selo de estado (conectado/desligada/tocando) e
mini-progresso, grade de apps com bloco colorido de inicial,
controle com D-pad grande arredondado, busca em pílula estilo
Google, fileiras de pôsteres com rolagem horizontal. **Microfone
flutuante colorido** (desenhado em canvas, sem emoji) em todas as
telas; ao tocar, sobe a **folha de escuta estilo Google**: folha
branca, microfone grande em círculo em degradê, **quatro pontos
coloridos (azul, vermelho, amarelo, verde)** animados em onda com
o volume da voz, "Ouvindo...", transcrição ao vivo e Cancelar;
estados entendendo (pontos convergem), entendi (✓ + frase) e erro
(pontos param, tentar de novo). A folha nunca fica travada:
timeout de 15s/6s, reconhecedor recriado e uma nova tentativa
automática em não-entendi.

### Catálogo (Assistir)

- Fileiras **Novidades na Netflix / Prime Video / HBO Max**,
  **Em alta hoje**, **Para você** e **Sugeridos para você na
  \<serviço\>**, com chips de filtro, busca no catálogo e sugestões
  do histórico. Atualizar novidades + última atualização; cache de
  12h no aparelho (abre rápido e funciona offline com a última
  cópia).
- Fonte legítima: **TMDB** com a **chave gratuita do próprio
  Bruno** (Mais → Catálogo TMDB tem o passo a passo em pt-BR:
  themoviedb.org → conta grátis → perfil → Configurações → API →
  chave de desenvolvedor → colar no app). A chave fica só no
  celular e nunca aparece no diagnóstico. Com ela: discover por
  provedor no Brasil (Netflix 8, Prime Video 9, Max 1899),
  ordenado por estreia, pôsteres, sinopse, gêneros e onde assistir
  (assinatura BR). Atribuição TMDB na tela. **Sem chave**: catálogo
  inicial curado, rotulado como tal, com blocos coloridos de
  inicial — sem pôster falso — e busca que cai para a busca do
  serviço.
- Toque no título → detalhe (pôster/bloco, ano, sinopse, gêneros,
  selos do porquê da sugestão, serviços onde assistir) →
  **Assistir** executa sem diálogo pelo aparelho
  automático/selecionado. Voz: "abrir catálogo da Netflix",
  "mostrar filmes do HBO Max".
- **Limite honesto**: metadados/pôsteres vêm do TMDB; a reprodução
  continua no aplicativo oficial (DRM/conta). No Chromecast abre o
  app do celular já buscando o título e resta **um toque no Cast
  de dentro dele**; na Samsung abre o serviço na TV e tenta a busca
  (experimental). YouTube continua tocando direto.

### Meu perfil / relatórios + heurística (Mais → Meu perfil)

- Registro de uso **só neste celular** (buscas, aberturas,
  reproduções, toques no catálogo, gêneros quando o TMDB informa,
  consultas do YouTube; máximo de 500 eventos, semeado do histórico
  existente). **Nada sai do aparelho**; botões pausar registro,
  apagar histórico, reiniciar perfil e compartilhar relatório em
  texto.
- Relatórios por período (7/30 dias/tudo): totais, serviços mais
  usados, buscas/títulos, gêneros, aparelhos (TV/Chromecast/
  automático) com barras coloridas, horários de uso (barras por
  hora) e dias da semana, atividade recente.
- **Heurística de recomendação no aparelho** (não é ML nem IA na
  nuvem): vetor de gosto aprendido dos eventos — gêneros,
  palavras/temas, serviços, década, nota, filme vs série,
  animação/família, sinal "em português/dublado", horário — com
  pesos (tocar > abrir > buscar), decaimento de recência
  (meia-vida ~30 dias) e sinais negativos. Pontua os candidatos
  dos catálogos com diversidade (não inunda com a mesma
  franquia/gênero) e explica cada sugestão: "Porque você procura
  ficção científica", "Parecido com Matrix", "Novidade no HBO Max,
  seu serviço mais usado". No detalhe: **👍 Gostei / 👎 Não é pra
  mim / 👁 Já assisti** ajustam na hora. Começo frio: seletor
  rápido "Do que você gosta?" em Meu perfil + histórico existente.
  Resumo "Seu estilo: …" com barras de peso.

### Correções da v2.4.0 (diagnóstico real)

- **Duração do YouTube**: o receiver não manda `media.duration`
  (posição 16:44 / --:--, "Meio" falhava). Agora a duração vem do
  resultado da busca (`lengthText`) quando o app manda tocar, do
  cache por vídeo e, em sessão começada fora do app, do Innertube
  player (`lengthSeconds`) pelo videoId do contentId/customData;
  campos alternativos de duração também são lidos e o Diagnóstico
  registra a fonte e os campos presentes (sem valores de sessão).
  Sem duração: arrastar/Meio/Quase fim desligados com explicação,
  Início/−30s/+30s/play-pausa funcionam; arrastar não briga com a
  atualização de posição.
- **Voz**: só o título ("My Little Pony") toca o vídeo no aparelho
  selecionado; "buscar My Little Pony" no Chromecast busca/toca no
  YouTube dele (não vai mais para o teclado da TV desligada; na
  Samsung conectada mantém a busca na TV); "abrir vídeos do My
  Little Pony em português" vira vídeo preservando "em português".
  Comando conhecido/app citado continua ganhando do título solto.
- Trocar para o Chromecast cancela a conexão pendente da Samsung
  (TV desligada) sem confundir status.

### Como testar (Bruno)

1. Instale por cima (não desinstale). Confira o visual novo e o
   microfone flutuante; toque nele e veja a folha de escuta com os
   quatro pontos coloridos.
2. Fale só **"My Little Pony"**; depois **"buscar My Little
   Pony"** e **"abrir vídeos do My Little Pony em português"**.
3. Com o vídeo tocando no Chromecast, a barra deve mostrar o
   **total** (ex.: 16:44 / 22:14): arraste, toque em **Meio**.
4. Em **Assistir**, veja o catálogo (inicial, sem chave), toque
   num título e em **Assistir** no modo Automático. Se quiser
   novidades com pôsteres, pegue a chave grátis do TMDB seguindo o
   guia em **Mais → Catálogo TMDB**.
5. Em **Mais → Meu perfil**, escolha do que você gosta e veja
   "Seu estilo" e os relatórios; volte ao catálogo e confira a
   fileira **Para você** com os selos do porquê.

## v2.4.0 — barra de progresso do Chromecast (arrastar/início/meio/fim)

Pedido do Bruno: *"Implemente no Chromecast quando tiver abrindo
algum vídeo do YouTube, seja do Prime Video, do Netflix ou HBO, a
barra de progresso do vídeo para que o usuário consiga arrastar,
voltar do início, empurrar por meio, por fim etc."*

### Como funciona

- Cartão **"Reprodução — barra de progresso"** no Controle do
  Chromecast e no Assistir (contexto Chromecast), e **mini barra**
  no Início ("Tocando no Chromecast"): título + aplicativo,
  barra arrastável com prévia do ponto enquanto arrasta (o SEEK só
  sai ao soltar o dedo), tempo decorrido/total (`12:34 / 2:16:00`),
  estado (tocando/pausado/carregando) e botões compactos em grade:
  **⏮ Início · ⏪ −30s · ⏯ Play/Pausa · ⏩ +30s · Meio ·
  ⏭ Quase fim** (vai para 10s antes do fim, para não cair nos
  créditos nem pular para o próximo episódio), mais Parar vídeo /
  Fechar app. Seek preserva play/pausa: arrastar pausado continua
  pausado no ponto novo.
- **Vale para qualquer receiver**: YouTube aberto pelo nosso app
  ou Netflix/HBO Max/Prime Video transmitidos do aplicativo do
  celular — todos falam o mesmo namespace de mídia do Cast. O app
  conecta no `transportId` do aplicativo que estiver rodando
  (sessão nova reconecta), pede `GET_STATUS` da mídia a cada ~2s
  com a barra visível e interpola a posição entre respostas
  (tocando, a barra anda sozinha; pausado, fica parada).
- **Voz** (contexto Chromecast): "voltar do início",
  "avançar 30 segundos", "voltar 10 segundos" (também "trinta",
  "um minuto"), "ir para o meio", "ir para o fim".
- Diagnóstico: resumo da mídia quando muda (aplicativo, estado,
  posição/duração, seek sim/não/não informado, título), cada SEEK
  com alvo e estado preservado; o polling não inunda o registro
  (estado repetido não é relogado).

### Limites honestos

Quem decide é o aplicativo receptor: se ele não expõe a sessão de
mídia, não informa duração, é transmissão ao vivo ou anuncia que
não aceita seek (`supportedMediaCommands` sem o bit SEEK — anúncio
e restrição do serviço são os casos típicos), a barra desliga e a
tela explica, em vez de fingir. Sem duração, ±30s e Início ainda
funcionam. Qual serviço deixa arrastar em cada conteúdo, só o
teste no aparelho diz — o Diagnóstico mostra `seek=sim/não`.

### Teste do Bruno (v2.4.0)

1. Instala por cima da v2.3.0, sem desinstalar.
2. Fala "assistir My Little Pony no Chromecast"; abre **Controle**
   (Chromecast) e **arrasta a barra** para o meio — solta e o
   vídeo deve ir para lá. Testa **⏮ Início**, **Meio**,
   **⏭ Quase fim**, −30s/+30s e pausar/continuar.
3. Transmite um filme do **Netflix ou HBO Max** do celular para
   o Chromecast e volta ao nosso app: a mesma barra deve mostrar
   o filme e controlar ele (arrastar/início/meio).
4. Voz: "voltar do início", "avançar 30 segundos",
   "ir para o meio".
5. Se a barra não andar ou algum serviço não deixar arrastar,
   manda o Diagnóstico (mostra aplicativo/estado/posição/seek).

## v2.3.0 — sinal de escuta + novos caminhos de busca

Feedback do Bruno no teste da v2.2.0 (diagnóstico 2026-12-15
22:14–22:15): abrir direto sem diálogo funcionou e "Verifique se
tem Matrix no prime vídeo" buscou "matrix" no Prime Video, mas
"Verifica se tem Matrix no Netflix" só abriu o Netflix e perdeu o
título; e ele confirmou que Netflix/Prime abriram **sem buscar**
(tela inicial). Pedidos: (1) sinal claro na tela de que o app está
ouvindo ao tocar no botão de falar; (2) buscar de verdade.

### Sinal de escuta (overlay "Ouvindo...")

Ao tocar em **🎤 Falar comando** (Início, Controle, Assistir —
qualquer entrada de voz), aparece na hora um cartão flutuante
embaixo, por cima da tela atual, sem diálogo modal:

- **🎙️ Ouvindo... pode falar**, com o microfone **pulsando**
  (escala/transparência) e **barrinhas que reagem ao volume da
  voz** (`onRmsChanged`);
- **transcrição parcial ao vivo** (`EXTRA_PARTIAL_RESULTS`) e
  exemplos de frases;
- **✕ Cancelar** (ou tocar fora) para a escuta;
- ao entender: **✅ Entendi ✓ Executando...** com a frase, some
  sozinho; em erro, mensagem amigável no próprio cartão.
  Estado puro testável em `VoiceUiState.java`.

### Voz: "Verifica se tem X no serviço"

A lista de molduras só tinha "verifique se tem"; agora
verifica/verifique/veja/vê/confere/confira/checa/cheque + "se
tem" + título + serviço, em qualquer ordem, é busca de conteúdo
e ganha de só abrir o app: "Verifica se tem Matrix no Netflix" →
buscar **"matrix"** no Netflix; idem HBO/Prime. "Abrir Netflix"
continua só abrindo.

### Busca: intents do Android + ciclo de caminhos

Os endereços da v2.2.0 abriram o app sem buscar. Novas rotas, em
ordem, cada uma registrada no Diagnóstico (`variante=`, `acao=`):

- **Netflix**: `android.intent.action.SEARCH` fixado no pacote
  primeiro — o Netflix do celular registra essa ação para a tela
  de busca dele (`SearchActivity`/`PortraitSearchActivity` no
  manifesto, relatado em
  https://community.home-assistant.io/t/lovelace-firemote-card-remote-controls-for-amazon-fire-android-devices/471038?page=8);
  depois `nflx://…/search`, https fixado,
  `VIDEO_PLAY_FROM_SEARCH`, busca do Google
  (`com.google.android.gms.actions.SEARCH_ACTION`, documentada em
  https://developers.google.com/android/reference/com/google/android/gms/actions/SearchIntents)
  e https livre.
- **Prime Video**: `ACTION_SEARCH` e `VIDEO_PLAY_FROM_SEARCH`
  fixados (a Amazon não documenta busca de terceiros e há relatos
  de bloqueio a deep link —
  https://forums.plex.tv/t/discover-doesnt-open-prime-video-app-on-android/826098;
  intent que não resolve cai para a próxima rota), depois
  `app.primevideo.com/search`, `primevideo.com/search`,
  `amazon.com.br/gp/video/search`, `amazon.com/gp/video/search`,
  `aiv://search`, busca do Google e https livre.
- **HBO Max**: `ACTION_SEARCH` fixado, `hbomax://deeplink/search`,
  `play.max.com`, `play.hbomax.com`, busca do Google, https livre.
- **Ciclo no Assistir**: depois de uma busca, o cartão Buscar
  filme/série mostra **🔁 Tentar outro caminho** (repete a busca
  pelo próximo caminho), **✗ Não buscou** (registra e já tenta o
  próximo) e **✓ Esse funcionou** (guarda o caminho como
  preferido daquele serviço; nas próximas buscas ele vai
  primeiro). Título copiado + toast continuam como reserva:
  colar na lupa do serviço.

Limite honesto: Netflix/Prime/Max podem ignorar toda entrada de
busca de terceiros; nesse caso o piso é título copiado + colar
na busca. Sem automação de acessibilidade nem truques de
credencial. Qual caminho busca de verdade, só o teste no
aparelho do Bruno diz — o Diagnóstico registra cada tentativa.

261 testes JVM passaram (eram 255; +6: frases verifica/ve/confere,
rotas/intents, ciclo/preferência e estado do sinal de escuta);
build, `apksigner verify` (mesmo certificado `6812ebe3…2789`) e
`aapt2` (versionCode 14 / versionName 2.3.0) conferidos. APK de
172.614 bytes, SHA-256 `89726650a287c11cd9a950899a7f16d8a514359882b38e1430b6618caf1d33ba`.
**Não testado ainda nos aparelhos do Bruno.**

### Teste do Bruno (v2.3.0)

1. Instale por cima da v2.2.0 (não desinstale — tudo fica).
2. Toque no **🎤**: deve aparecer **"🎙️ Ouvindo... pode falar"**
   com o microfone pulsando e as barrinhas mexendo enquanto você
   fala; a frase aparece ao vivo no cartão.
3. Fale **"Verifica se tem Matrix no Netflix"** — deve buscar
   "Matrix" no Netflix do celular (contexto Chromecast), sem
   diálogo. Escolha o filme e toque no Cast para o o Chromecast.
4. Se o Netflix abrir na tela inicial sem buscar, volte ao nosso
   app em **Assistir → Buscar filme/série** e toque em **🔁
   Tentar outro caminho**; repita até um buscar. Quando buscar,
   volte e toque em **✓ Esse funcionou** — fica guardado.
5. Repita o mesmo com o Prime Video ("Verifique se tem Matrix no
   prime vídeo" / ciclo de caminhos).
6. Envie o Diagnóstico contando qual caminho buscou em cada
   serviço (ele registra a variante de cada tentativa).

## v2.2.0 — abrir automaticamente + busca de filme de verdade

Feedback do Bruno no teste da v2.1.0 (diagnóstico 2026-12-15
22:06–22:09): o contexto funcionou (Netflix no contexto
Chromecast → aplicativo do celular), os apps do celular foram
detectados (HBO Max, Netflix, Prime Video, YouTube) e o HBO Max
chegou a transmitir para o Chromecast. Mas: (1) pedir para
Netflix/HBO/Prime buscarem "Matrix" **abriu o aplicativo e não
buscou**; (2) ele quer que **abra automaticamente, sem ficar
pedindo permissão**, nos dois contextos; (3) a extração do título
falhou nas frases naturais dele.

### Sem diálogos de permissão

Auditoria de todos os `AlertDialog` dos caminhos de abrir
aplicativo/conteúdo:

- **Removidos**: passo a passo antes de abrir app do celular
  (contexto Chromecast), diálogo antes da busca de filme/série e
  confirmação no celular antes de instalar na TV. Toque/voz →
  abre na hora; a orientação vira status/toast depois da ação.
- **Mantidos** (só onde faz sentido): app não instalado no
  celular (Play Store ou abrir na Samsung), fechar apps
  (pode parar reprodução), desligar a TV, menu de segurar o dedo,
  atualização disponível. A confirmação de instalar continua
  sendo **na própria TV** (Instalar + OK), que é da Samsung.

### Busca mais forte (variantes de deep link)

O endereço https de busca fixado no pacote abriu o app e caiu na
tela inicial. Agora cada serviço tem variantes em ordem de
evidência (`ContentSearch.searchVariants`), com a usada registrada
no Diagnóstico (`variante=...`), e o **título vai copiado para a
área de transferência** ("título copiado — cole na busca se não
preencher") como reserva:

- **Netflix**: `nflx://www.netflix.com/search?q=…` primeiro — o
  app registra o esquema `nflx://` com host `www.netflix.com`
  espelhando o caminho do site (filtro do app de TV relatado no
  fórum do Plex: https://forums.plex.tv/t/android-tv-netflix-discover-link-fails-nflx-host-mismatch-missing-www/943153)
  e o caminho `/search/` é reivindicado nos app links da Netflix
  (https://u2l.ai/blog/netflix-deep-link). Depois o https de
  busca fixado no pacote e, por último, sem fixar.
- **HBO Max**: `hbomax://deeplink/search?q=…` primeiro —
  `hbomax://deeplink` é o esquema que a comunidade confirma abrir
  o app (guia Home Assistant:
  https://community.home-assistant.io/t/android-tv-remote-app-links-deep-linking-guide/567921);
  o caminho de busca dentro dele **não é documentado** (melhor
  esforço). Depois `play.max.com/search?q=…`,
  `play.hbomax.com/search?q=…` e sem fixar.
- **Prime Video**: `app.primevideo.com/search?phrase=…` primeiro
  (`app.primevideo.com` é o host de deep link do app, mesmo guia
  acima; o formato de título conhecido é `detail?gti=…`), depois
  `primevideo.com/search?phrase=…`, busca de vídeo da Amazon e
  `aiv://search?phrase=…` por último. A Amazon **não documenta**
  busca por deep link e há relatos de bloqueio a deep linking de
  terceiros (https://forums.plex.tv/t/discover-doesnt-open-prime-video-app-on-android/826098)
  — é o serviço com maior chance de cair na tela inicial, e aí o
  título copiado resolve em um colar.
- **Samsung**: buscar filme/série agora abre o serviço na TV e
  **tenta buscar dentro dele** (espera abrir, `KEY_SEARCH`,
  aguarda o teclado da TV/`imeStart`, digita o título com
  `SendInputString` + `SendInputEnd`), tudo registrado no
  Diagnóstico. Experimental: depende de cada app da TV aceitar a
  tecla de busca e o texto.

Limite honesto: se a primeira variante abrir o app na tela
inicial sem buscar, o app não tem como saber (não há retorno do
aplicativo oficial) — por isso o Diagnóstico registra a variante
e o título copiado é a reserva. Sem automação de acessibilidade
nem truques de credencial.

### Voz: frases reais do teste

- "quero assistir Matrix, tem algum lugar para assistir?" →
  **onde assistir**: abre **Buscar filme/série** com "matrix"
  preenchido para escolher o serviço (não vai mais pro YouTube).
- "na HBO tem algum filme do Matrix para mim assistir" → buscar
  **"matrix"** no HBO Max (antes: "tem algum filme do matrix
  para mim").
- "quero assistir Matrix, verifique se tem na HBO" → **"matrix"**
  no HBO Max.
- "abre o Netflix e coloca Matrix" → **"matrix"** na Netflix.
- Erro de reconhecimento 7 (sem correspondência) já tinha
  mensagem amigável; ganhou exemplo na dica de tentar de novo.

255 testes JVM passaram (eram 246; +9: as 4 frases exatas,
regressões, variantes de deep link e roteamento direto por
contexto); build, `apksigner verify` (mesmo certificado) e
`aapt2` (versionCode 13 / versionName 2.2.0) conferidos. APK de
168.518 bytes, SHA-256
`8f11a1e06ba966a05ed7ca4d4be6d66f6f5894d61ebbc3b664c4ffe8f8d4f5e7`.
**Não testado ainda nos aparelhos do Bruno.**

### Teste do Bruno (v2.2.0)

1. Instale por cima da v2.1.0 (não desinstale — tudo fica).
2. **Chromecast selecionado** (TV na HDMI dele): fale **"abre o
   Netflix e coloca Matrix"** — deve abrir o Netflix do celular
   **automaticamente, sem diálogo**, já buscando "Matrix" (se
   cair na tela inicial, o título está copiado: cole na lupa).
   Escolha o filme e toque no Cast para o o Chromecast. Repita
   com **"na HBO tem algum filme do Matrix para mim assistir"**.
3. Fale **"quero assistir Matrix, tem algum lugar para
   assistir?"** — deve abrir o Buscar filme/série com "matrix"
   preenchido para você escolher o serviço.
4. **Samsung selecionada** (TV ligada): fale a mesma frase do
   Netflix — deve abrir o Netflix **na televisão** e tentar
   buscar "Matrix" dentro dele, sem pedir autorização.
5. Toque num aplicativo da grade nos dois contextos: abre direto,
   sem diálogo. Se alguma busca não preencher, envie o
   Diagnóstico — ele mostra qual variante foi usada em cada
   serviço.

## v2.1.0 — versionamento + buscar filme/série (e a resposta sobre APIs)

O Bruno pediu duas coisas: (1) "colocar versionamento no
aplicativo para a gente ter um controle maior" e (2) se existe
"alguma API disponível no mercado que faz a conexão direta com os
aplicativos como Prime Video, Netflix, HBO, onde eu posso
selecionar direto do aplicativo que eu quero assistir e ele executa
diretamente no Chromecast".

### Versionamento (controle maior)

- **Versão semântica** `MAJOR.MINOR.PATCH` (esta é a **2.1.0**,
  versionCode **12**): MAJOR = mudança grande, MINOR = função nova,
  PATCH = correção. O código sempre sobe +1 por entrega — é ele que
  faz o Android aceitar instalar por cima sem perder nada.
- Tela **Mais → Sobre e versões**: versão atual + código + data da
  entrega, resumo dos aparelhos/contexto, **histórico completo
  v1.0 → 2.1.0**, copiar/compartilhar o resumo.
- Versão visível no Início e no cabeçalho do Diagnóstico.
- [`VERSIONS.md`](VERSIONS.md): tabela de todas as entregas
  (versão, código, data, tamanho, SHA-256, destaques) e os APKs
  preservados `controle-tv-bruno-vX.Y.Z.apk`.
- **Verificar atualização**: já implementado, mas desligado até
  existir um endereço fixo — em Sobre e versões dá para colar o
  endereço (HTTPS) de um manifesto JSON
  `{"versionName","versionCode","apkUrl","notes"}` e o app compara
  e oferece baixar. Sem endereço, ele diz honestamente que as
  versões chegam pelo link da Muse. Opções para hospedar depois
  (decisão do Bruno): **GitHub Releases** (APK + manifesto na
  release), arquivo raw de um repositório, ou qualquer hospedagem
  HTTPS estável. Nenhum link temporário/expirável fica no código.

### Existe API direta Netflix/Prime/Max → Chromecast? Não.

Pesquisa feita para esta versão (fontes abaixo). Resumo honesto:

- **Netflix** aposentou a API pública em 14/11/2014; depois disso,
  só apps próprios e parceiros selecionados, sem chave para
  desenvolvedor independente
  (https://techcrunch.com/2014/06/13/netflix-api-shutdown/).
- **Prime Video** não tem API pública de catálogo/busca/playback
  para terceiros (https://data.reelgood.com/prime-video-api-for-developers/);
  o Alexa Video Skills Kit é para o dono de um serviço controlar o
  próprio serviço, não para tocar o catálogo Prime.
- **Max/HBO Max** idem: sem API pública para desenvolvedores
  externos (https://flixed.io/max-api-for-developers).
- **Google Cast**: quem toca no Chromecast é um *receiver app* do
  serviço, com autenticação e licença DRM negociadas entre o app
  oficial e o receiver oficial, em namespace privado. Um sender de
  terceiro não tem URL do stream, token de licença nem a conta do
  Bruno dentro do receiver deles — não dá para dar `LOAD` num
  filme da Netflix/Prime/Max a partir do nosso app, e os IDs/
  namespaces desses receivers não são documentados para terceiros
  (https://developers.google.com/cast/docs/registration).
  **Cast Connect** é para o dono do serviço integrar o Cast ao app
  de Android TV dele; não ajuda um sender de terceiro nem o
  Chromecast clássico
  (https://developers.googleblog.com/2020/08/introducing-cast-connect-android-tv.html).
  Boa notícia: a Netflix manteve o Cast do app móvel justamente
  para Chromecasts antigos sem controle, como o do Bruno
  (https://www.androidauthority.com/netflix-casting-chromecast-google-tv-streamer-3620784/).
- **Catálogo/"onde assistir"** existe, mas só dados e links, sem
  playback: **TMDB** (chave gratuita, uso não comercial, pôsteres/
  sinopse e disponibilidade por país vinda do JustWatch —
  https://developer.themoviedb.org/docs/faq), **JustWatch** (sem
  API pública self-service; só parceiro com contrato —
  https://apis.justwatch.com/docs/api/), **Watchmode** (grátis
  2.500 créditos/mês sem deep links; pago a partir de US$ 349/mês —
  https://api.watchmode.com/), **Trakt** (busca/listas, sem
  disponibilidade por serviço). Fica como opção futura: um
  "catálogo único" com pôsteres via TMDB (exige chave gratuita e
  crédito ao TMDB/JustWatch) — o Bruno decide se quer.
- **Deep links** abrem o app oficial já na busca/título (quem toca
  e transmite continua sendo ele): Netflix
  `netflix.com/search?q=…`/`netflix.com/title/<id>`, Prime Video
  `primevideo.com/search?phrase=…`, Max `play.max.com/search?q=…`
  (busca do Max não é documentada oficialmente — pode cair na tela
  inicial dele; o passo a passo cobre isso). Na Samsung, lançar
  app com `metaTag` de conteúdo existe na comunidade
  (ex.: Netflix `m=<id>…`), mas exige o ID interno do serviço e a
  aceitação varia por firmware — não fingimos que funciona sem
  testar na BU8000.

### O mais perto que dá, implementado: "Buscar filme/série"

Em **Assistir**, cartão novo **Buscar filme/série**: digita o
título, escolhe o serviço (Netflix, HBO Max, Prime Video, Disney+,
Globoplay, Paramount+, Apple TV, Spotify) e busca — ou fala
**"assistir Duna no HBO Max"**, **"procurar Matrix na Netflix"**,
**"quero ver Breaking Bad no Prime Video"**. Pelo contexto (v2.0):

- **Chromecast selecionado**: abre a busca do serviço **no
  aplicativo do celular, já preenchida** (deep link; reserva:
  navegador), com o passo a passo antes: escolher o título, tocar
  no **Cast** e selecionar o o Chromecast. É um toque a mais que o
  sonho — inevitável, porque só o app oficial tem sender
  autorizado + DRM. YouTube continua direto, sem esse passo.
- **Samsung selecionada**: abre o serviço **na televisão** e
  orienta procurar o título na busca dele (o teclado do app digita
  se o campo estiver aberto).
- Buscas recentes de filme/série ficam salvas para repetir com um
  toque. "Assistir filme no HBO Max" (sem título) continua só
  abrindo o app, como antes.

246 testes JVM passaram (eram 238; +8 de versão/manifesto, deep
links, recentes e voz título+serviço); build, `apksigner verify`
(mesma assinatura da v2.0) e `aapt2` (versionCode 12 /
versionName 2.1.0) conferidos. **Não testado ainda nos aparelhos
do Bruno** — em especial se cada app do celular aceita o deep link
de busca (o Diagnóstico registra pacote e caminho usado).

### Teste do Bruno (v2.1.0)

1. Instale por cima da v2.0 (não desinstale — tudo fica).
2. **Mais → Sobre e versões**: confira a versão 2.1.0 (código 12),
   o histórico desde a v1.0 e toque em **Verificar atualização**
   (deve dizer que, por enquanto, as versões chegam pelo link da
   Muse).
3. Com o **Chromecast selecionado** (TV na HDMI dele), fale
   **"assistir Duna no HBO Max"**: deve abrir a busca do HBO Max no
   celular já com "Duna" — escolha o filme, Cast, o Chromecast.
   Repita digitando em **Assistir → Buscar filme/série** (ex.:
   "Matrix" + Netflix).
4. Com a **Samsung selecionada**, fale **"procurar Matrix na
   Netflix"**: deve abrir a Netflix na televisão.
5. Se algum serviço não abrir já na busca, me conte qual e envie o
   Diagnóstico — ajustamos o caminho dele.

## v2.0 — aplicativos pelo aparelho selecionado (contexto)

Pedido explícito do Bruno: *"quando estiver usando televisão e eu
selecionar HBO, Netflix ou qualquer outro aplicativo, que ele
execute na televisão. Quando eu estiver utilizando Chromecast,
que ele use o aplicativo do aparelho celular."*

- **Seletor de aparelho** (📺 Samsung TV | 📡 Chromecast) no topo
  de Início, Controle, Apps e Assistir. A escolha fica salva e
  vale para toques e comandos de voz.
- **Grade única de aplicativos**: acabaram as seções duplicadas
  "Apps da TV" × "Aplicativos do celular". É uma grade só
  (Netflix, HBO Max, Prime Video, YouTube, Disney+, Globoplay,
  Plex, Spotify, Paramount+, Apple TV, DAZN, Telecine,
  Discovery+, Deezer + o que a TV confirmar), união dos apps
  mapeados na TV, do catálogo de instalar e dos apps detectados
  no celular, sem duplicar serviço. Cada bloco tem selo de onde
  está ("na TV", "no celular", "na TV · no celular", "● aberto
  agora") e subtítulo dizendo o que o toque faz ("Abre na TV"
  × "Abre no celular p/ transmitir").
- **Contexto Samsung**: tocar em HBO/Netflix executa **na
  televisão** (abrir via REST, como já funcionava). Não
  confirmado na TV e com código de instalar: oferece o instalar
  guiado. Fechar, fechar os outros, desinstalar guiado e o
  catálogo **⬇️ Instalar na TV** ficam neste contexto, rotulados.
- **Contexto Chromecast**: o mesmo toque abre o **aplicativo do
  celular** com o passo a passo do Cast para o o Chromecast
  (liberar o Chromecast, TV na HDMI dele; DRM: quem transmite é
  o botão Cast do próprio app). **YouTube é a exceção**: abre/
  toca direto no Chromecast, como já provado. Sem o app no
  celular: oferece instalar pela **Play Store** ou abrir na
  Samsung. Serviço só da TV (ex.: navegador) idem.
- **Segurar o dedo** num bloco mostra as alternativas fora do
  contexto (abrir na TV, abrir no celular, Play Store, instalar/
  desinstalar na TV, buscar vídeos, compartilhar lista).
- **Voz pelo contexto**: "abrir HBO Max" / "quero ver Netflix"
  executam no aparelho selecionado; citar o aparelho vence a
  seleção — "abrir HBO Max **na TV**", "abrir HBO Max **no
  Chromecast**", "abrir Netflix **no celular**". "Assistir filme
  no HBO Max" usando a televisão abre na TV; usando o
  Chromecast, abre no celular. Volume/pausa/fechar app também
  seguem o contexto. O Diagnóstico registra contexto e decisão
  de cada toque/comando.
- Lista de vídeos, histórico, lembretes, pareamento, Chromecast
  salvo e pendências de instalação preservados (instala por cima).

238 testes JVM passaram (eram 227; +11 da matriz de roteamento
por contexto, fusão da grade sem duplicar, selos/subtítulos e
frases de voz com aparelho citado); build, `apksigner verify`
(mesma assinatura da v1.9) e `aapt2` (versionCode 11 /
versionName 2.0) conferidos. **Não testado ainda nos aparelhos
do Bruno.**

### Teste do Bruno (v2.0)

1. Instale por cima da v1.9 (não desinstale — tudo fica).
2. Selecione **📺 Samsung TV** no aparelho selecionado, vá em
   **Apps** e toque em **HBO Max**: deve abrir **na televisão**
   (o bloco diz "Abre na TV"). Fale **"abrir Netflix"**: idem.
3. Selecione **📡 Chromecast** (TV na entrada HDMI dele), vá em
   **Apps** e toque no mesmo **HBO Max**: agora deve abrir o
   **aplicativo do celular** com o passo a passo — escolha o
   filme, toque no Cast dentro do HBO Max e selecione
   **o Chromecast**. Fale **"abrir Netflix"**: idem, pelo celular.
4. Teste a exceção e a citação: no contexto Chromecast, fale
   **"abrir HBO Max na TV"** (deve abrir na televisão) e toque
   em **YouTube** (deve abrir direto no Chromecast).
5. Se algo falhar, envie o Diagnóstico (Mais → Diagnóstico) —
   ele registra o contexto e a decisão de cada toque.

## v1.9 — lista de vídeos, aplicativos do celular e correções

O teste da v1.8 provou a voz natural no Chromecast ("coloque
desenho do My Little Pony" e "quero assistir Pokémon" tocaram via
MDX+Lounge) e mostrou três coisas: um erro
`NetworkOnMainThreadException` ao reabrir a tela do Chromecast, a
Samsung inalcançável (desligada, `EHOSTUNREACH`) sem explicação
clara, e o 1º resultado de "Pokémon" sendo um vídeo de jogo. O
Bruno ainda pediu: "gerar uma lista dos vídeos em busca e integrar
com os aplicativos do aparelho" e usar os apps de streaming do
celular (tipo HBO Max) para assistir na TV.

- **Bug Cast corrigido**: todo envio do cliente Cast
  (connection/heartbeat/receiver/media/MDX, volume, abrir/fechar,
  estado ao abrir a tela, fechar) passa por uma fila de escrita
  única (`cast-writer`); chamar da tela só enfileira. Reabrir a
  tela do Chromecast várias vezes não abre vários sockets nem
  escreve na thread da UI. Teste JVM com stream falso confere a
  fila escrevendo GET_STATUS/SET_VOLUME/LAUNCH em ordem.
- **TV desligada sem mistério**: se a Samsung salva não responde
  (nem wss/8002 nem ws/8001, ou some da procura, ou o catálogo
  recebe zero respostas), a tela diz "TV Samsung não respondeu —
  ela pode estar desligada", com botões **⏻ Ligar TV
  (Wake-on-LAN)** e **🔍 Procurar de novo** (Início, Controle e
  Apps), o caminho do menu para ativar "Ligar com dispositivo
  móvel" (Configurações → Todas as configurações → Conexão →
  Rede → Configurações avançadas) e o aviso de que o pareamento
  continua guardado. A sondagem do catálogo não repete à toa
  quando a TV já se mostrou inalcançável.
- **Lista de vídeos**: buscar mostra até 10 resultados com
  miniatura (assíncrona, com cache), título, canal e duração
  quando o YouTube manda. **Voz** ("quero assistir Pokémon") toca
  o 1º na hora e deixa a lista embaixo para trocar; **digitado**
  mostra a lista primeiro e tocar num vídeo toca no aparelho
  selecionado. Cada linha tem **▶ TV**, **▶ Cast**, **📱 Celular**
  (abre no YouTube do celular) e **↗ Compartilhar**; o vídeo
  tocando fica destacado ("Tocando agora"). Ranking simples tira
  gameplay/live da frente (a menos que a busca peça jogo/live) e
  sobe episódio/desenho/dublado — "Pokémon" não começa mais pelo
  vídeo de jogo, e a lista completa continua lá para escolher.
  Na seção Apps, a linha do YouTube ganhou **🔎 Buscar vídeos**,
  que pula direto para a lista na seção Assistir.
- **Histórico**: últimos 10 vídeos tocados e últimas 10 buscas,
  guardados no celular, na seção Assistir — tocar repete no
  aparelho selecionado; dá para limpar.
- **Aplicativos do celular** (Apps e Assistir): detecta quais
  apps de streaming estão instalados no celular (HBO Max/Max,
  Netflix, Prime Video, Disney+, Globoplay, YouTube, Spotify,
  Plex, Paramount+, Apple TV — pacotes declarados no
  `<queries>` do manifesto) e mostra só os instalados, em grade.
  Tocar abre o passo a passo honesto: filme de streaming tem
  DRM, nosso app não puxa o vídeo de dentro do HBO Max — quem
  transmite é o botão **Cast** do próprio aplicativo, para o
  Chromecast o Chromecast (TV na entrada HDMI dele). Botões:
  abrir o app no celular, abrir o mesmo serviço na TV Samsung
  (quando existe lá) e liberar o Chromecast parando o atual,
  com o estado dele na tela. Voz: "abrir HBO Max no celular" e
  "assistir filme no HBO Max" abrem o app do celular com a
  orientação; "abrir Netflix no Chromecast" idem. O Diagnóstico
  registra os apps detectados/abertos.

227 testes JVM passaram (eram 212); build, `apksigner verify`
(mesma assinatura) e `aapt2` (versionCode 10 / versionName 1.9)
conferidos. **Não testado ainda nos aparelhos do Bruno.**

### Teste do Bruno (v1.9)

1. Instale por cima da v1.8 (não desinstale — TV, Chromecast,
   lembretes e histórico ficam).
2. Abra e feche a tela do Chromecast algumas vezes: não pode dar
   erro; volume/play continuam respondendo.
3. Com a Samsung desligada, abra o controle dela: deve dizer que
   ela pode estar desligada, com **Ligar TV (Wake-on-LAN)**.
   Toque e veja se ela acorda (se não acordar, ative "Ligar com
   dispositivo móvel" no menu da TV, caminho na própria tela).
4. Fale **"quero assistir Pokémon"**: deve tocar um episódio (não
   vídeo de jogo) e a lista de vídeos fica em Assistir/Chromecast
   para trocar com um toque. Digite uma busca em Assistir para
   ver a lista primeiro, com miniaturas.
5. Filme no HBO Max: TV na entrada HDMI do Chromecast → Assistir
   → **Aplicativos do celular** → **HBO Max** → **Abrir HBO Max
   no celular** → escolha o filme → ícone de transmitir (Cast)
   dentro do HBO Max → selecione **o Chromecast**.
6. Se algo falhar, envie o Diagnóstico (Mais → Diagnóstico).

## v1.8 — voz natural, volume do Chromecast e botões menores

O teste da v1.7 no Chromecast real funcionou: o Chromecast descoberto
por mDNS, conectado, YouTube aberto, screenId MDX recebido, Lounge
`setPlaylist` aceito e vídeo tocando (Billy e Mandy); pausa/play e
volume responderam. O Bruno aprovou o visual ("ficou muito bom") e
pediu botões menores, melhor organizados e mais intuitivos. A v1.8
corrige os três pontos que o diagnóstico mostrou, sem tirar função:

- **Voz natural**: "mudei de ideia quero ver My Little Pony" (e a
  versão ouvida errado, "Maria Little Pony") caíam em UNKNOWN; agora
  viram tocar no YouTube. Também "quero ver/assistir/ouvir X",
  "coloca X pra eu ver", "põe X aí", com remoção de bordão inicial
  ("mudei de ideia", "agora", "por favor"). Sem aparelho citado, o
  comando vai para o aparelho selecionado (tela do Chromecast →
  Chromecast; Samsung → Samsung), e a aba Controle lembra a última
  escolha. "Quero ver Netflix" continua abrindo a Netflix.
- **Volume do Chromecast**: percentual claro ("Volume: 100% —
  máximo"), slider 0–100 que envia ao soltar, botões Volume −/+
  desativados nos limites com aviso "já está no máximo/mínimo" e
  nenhum `SET_VOLUME` repetido igual (o log da v1.7 tinha seis
  seguidos em 100%).
- **Diagnóstico mais claro**: cabeçalho mostra TV Samsung e
  Chromecast separados, com token salvo e aparelho selecionado —
  `pareado=false` não parece mais pareamento perdido.
- **Layout compacto**: botões menores (altura mínima de toque de
  48dp, fonte 14sp; 13sp em grades de 3–4 colunas), cartões e
  espaçamentos mais apertados, ações relacionadas em grades de 2–3
  colunas agrupadas por tarefa com títulos de seção (TV, Volume e
  canal, Reprodução...), rótulos curtos com ícone (ex.: "🧹 Fechar os
  outros", "▶ Abrir"/"✖ Fechar" em cada app, atalho do Plex junto
  aos outros apps), voz em destaque sem exagero. Mesmo tema escuro
  corporativo e mesmas cinco seções.

212 testes JVM passaram; build, `apksigner verify` (mesma assinatura)
e `aapt2` (versionCode 9 / versionName 1.8) conferidos.
**Não testado ainda nos aparelhos do Bruno.**

### Teste do Bruno (v1.8)

1. Instale por cima da v1.7 (não desinstale — TV, Chromecast,
   lembretes e pendências ficam).
2. Abra a tela do Chromecast e fale: **"quero ver My Little Pony"** —
   deve tocar no Chromecast. Se quiser, repita com "mudei de ideia
   quero ver My Little Pony".
3. Arraste o **slider de volume** e, com ele em 100%, toque em
   Volume +: deve avisar que já está no máximo, sem travar.
4. Dê uma volta nas telas e diga se os botões menores ficaram mais
   fáceis de achar/tocar. Se algo falhar, envie o Diagnóstico.

## v1.7 — Chromecast clássico + app reorganizado e redesenhado

O Bruno confirmou que o Chromecast dele é o **redondo antigo, sem
controle** (não é o com Google TV), e pediu três coisas: controlar
ele pelo app, um layout mais bonito/corporativo/simples e reorganizar
o aplicativo.

### Nova navegação (cinco seções embaixo)

- **Início** — aparelhos (TV Samsung e Chromecast) com estado,
  botão de voz em destaque e atalhos.
- **Controle** — o controle do aparelho escolhido: teclas da Samsung
  ou reprodução/volume do Chromecast.
- **Apps** — apps instalados da TV (abrir/fechar/fechar todos),
  instalar com fila e pendências, desinstalar guiado, loja/busca.
- **Assistir** — YouTube por voz ou digitado (TV ou Chromecast) e
  lembretes.
- **Mais** — procurar aparelhos, diagnóstico e ajuda.

Toda função fica a no máximo 2 toques da tela inicial; o botão Voltar
volta para a seção anterior/Início de forma consistente. Visual novo:
tema escuro único navy corporativo (fundo `#0A101F`, cartões
`#111A2E` com borda sutil, azul de destaque `#2563EB`, verde/vermelho
só para estado), cartões arredondados, hierarquia de títulos simples,
botões primário/secundário/perigo consistentes e ícone renovado no
mesmo estilo. Nenhuma função mudou de comportamento; TV/token,
lembretes e instalações pendentes são preservados (mesma assinatura).

### Chromecast clássico (protocolo Cast v2, sem dependências)

- **Descoberta** por mDNS (`_googlecast._tcp`, NsdManager) na tela
  Início, com nome/modelo dos registros TXT; IP manual como reserva.
  O Chromecast escolhido fica salvo.
- **Cliente Cast v2** em Java puro (`CastProtocol` +
  `ChromecastClient`): TLS na porta 8009 aceitando o certificado
  autoassinado do aparelho (como o pychromecast), CastMessage
  protobuf montado/lido à mão com prefixo de 4 bytes, namespaces de
  conexão, heartbeat (PING/PONG a cada 5s), receiver
  (LAUNCH/STOP/GET_STATUS/SET_VOLUME) e media
  (PLAY/PAUSE/SEEK/STOP/GET_STATUS no transportId do app).
- **Tela do Chromecast**: o que está tocando (app, título, estado,
  tempo, volume/mudo), play/pausa, parar vídeo, fechar app,
  −30s/+30s, volume +/− e mudo.
- **YouTube por voz/digitado**: mesma busca Innertube; toca abrindo
  o app YouTube do Chromecast (`233637DE`), pegando o screenId pelo
  canal MDX (`urn:x-cast:com.google.youtube.mdx`,
  `getMdxSessionStatus` — caminho do pychromecast/casttube) e
  mandando `setPlaylist` pela Lounge API corrigida na v1.6.
  Experimental até o teste no aparelho dele.
- **Voz**: "assistir X no Chromecast", "pausar o Chromecast",
  "parar o Chromecast", "aumentar o volume do Chromecast",
  "abrir YouTube no Chromecast". Sem citar aparelho, o padrão é a
  Samsung — exceto na tela do Chromecast, onde volume/pausa/assistir
  vão para ele.
- **Limites honestos**: o Chromecast clássico é só "cast" — não tem
  telas para navegar, nem loja para instalar/desinstalar. Ele precisa
  estar ligado e no mesmo Wi-Fi, e a TV precisa estar na entrada
  HDMI dele para a imagem aparecer (trocar a entrada é pelo controle
  da Samsung, seção Controle → Fonte).

### Teste do Bruno (v1.7)

1. Instale por cima da v1.6 (não desinstale o antigo).
2. Ligue o Chromecast na TV, deixe a Samsung na entrada HDMI dele e
   o celular no mesmo Wi-Fi.
3. Abra o app: em **Início**, o Chromecast deve aparecer sozinho
   (ou toque em Procurar aparelhos). Toque nele.
4. Teste **Volume +/−** e **Mudo** na tela do Chromecast.
5. Fale **"assistir My Little Pony no Chromecast"** — o vídeo tocou
   direto? Depois **"pausar o Chromecast"** e **"parar o
   Chromecast"**.
6. Passe pelas seções de baixo (Início, Controle, Apps, Assistir,
   Mais) e diga se ficou mais fácil de achar as coisas.
7. Se o Chromecast não aparecer ou o vídeo não tocar, mande o
   **Diagnóstico** (Mais → Diagnóstico → Compartilhar).

Verificação: 207 testes JVM (eram 189; +18 de protobuf Cast, parsers
de estado/MDX/TXT e voz do Chromecast), build via `build.sh`,
`apksigner verify` OK com o mesmo certificado da v1.6, versionCode 8
/ versionName 1.7. **Não testado ainda no Chromecast real do Bruno.**

## v1.6 — corrigir "assistir X no YouTube" (o 401 da Lounge)

O Bruno testou a v1.5 (2026-12-15 20:23–20:29) e disse que no geral
"funcionou muito bem": o **Plex instalou de ponta a ponta** pelo
fluxo guiado (PUT 200 → OK na TV → pendência confirmou instalado e
rodando; mapeamento agora tem 5 apps), o reconhecimento de voz
funcionou e a busca de vídeos achou os títulos certos. Mas tocar o
vídeo direto falhou: "não consegui fazer a pesquisa por áudio no
YouTube, nem selecionar o vídeo direto do aplicativo; ele abriu o
YouTube normal". No log: Lounge `setPlaylist` **HTTP 401 sempre**,
DIAL **403 sempre**, e três frases reais foram entendidas como só
"abrir YouTube".

### Causa do 401 (pesquisa nas implementações que funcionam)

Comparando com **ytcast** (MarcoLucidi01/ytcast, `youtube/remote.go`)
e **pyytlounge** (FabioGNR/pyytlounge), a v1.5 montava o bind da
Lounge diferente em tudo que importa:

- Token: v1.5 fazia GET com `screen_ids` na query; o certo é **POST**
  com `screen_ids` no corpo.
- Sessão: v1.5 mandava os parâmetros **no corpo** (RID=0, id aleatório,
  `pairing_type=cast`…); o certo é **tudo na query** — `CVER=1&RID=1&
  VER=8&app=youtube-desktop&device=REMOTE_CONTROL&id=remote&
  loungeIdToken=…&name=…` — com corpo vazio.
- Comando: v1.5 usava RID=1 e **não mandava o `loungeIdToken`** no
  `setPlaylist` — é isso que o servidor responde com **401**. O certo
  é RID=2 com `SID`, `gsessionid` **e** `loungeIdToken` na query, e
  corpo `count=1, req0__sc=setPlaylist, req0_videoId,
  req0_currentTime=0, req0_currentIndex=0, req0_videoIds`.
- Também alinhados: User-Agent de navegador desktop + `Origin:
  https://www.youtube.com` (como o ytcast). Cookies não são usados
  por essas implementações; a continuidade é SID+gsessionid+token.
  Código de pareamento (pairing code) não é necessário: a TV já
  entrega o screenId.

### Métodos de tocar, em cascata (cada tentativa no Diagnóstico)

Automático tenta em ordem e para no primeiro aceito; o botão
**🔁 Tentar outro método** gira pelos cinco:

1. **Lounge** (corrigido acima) — o único com confirmação real.
2. **Deep link Samsung** `ed.apps.launch` com `DEEP_LINK` +
   `metaTag=v=<videoId>` pelo WebSocket pareado — experimental:
   o formato de metaTag varia por app (Netflix/Amazon têm os
   deles) e não há formato público confirmado para o YouTube;
   a TV não confirma, então a tela pede para conferir.
3. **REST metaTag**: `POST /api/v2/applications/111299001912` com
   corpo `{"metaTag": …}` (duas variantes) — experimental.
4. **DIAL** `POST :8080/ws/apps/YouTube` `v=<id>` — deu 403 sempre
   na BU8000; fica por último.
5. **Busca dentro do YouTube** (automação): `KEY_SEARCH`, espera o
   teclado da TV (`ms.remote.imeStart`), envia a busca com
   `SendInputString`+`SendInputEnd`, seta+OK no 1º resultado —
   experimental, depende de onde está o foco na TV.

Se nenhum método aceitar, o app abre o YouTube e envia o texto da
busca (reserva honesta), como antes.

### Voz: as frases reais do Bruno

"coloque My Little Pony no YouTube", "Abrir YouTube pesquisar My
Little Pony" e "Pesquise no YouTube agora as notícias" agora viram
**tocar vídeo** (a última busca "notícias", sem o enchimento). Regra:
citou YouTube e sobrou conteúdo além dos verbos de abrir/buscar =
vídeo; só "abrir YouTube" puro abre o app; "fechar YouTube" continua
fechando. Testes com as três frases exatas.

### Loja/teclado

- Tentativa `KEY_CONTENTS` **removida** (não apareceu nada na TV
  dele); ficam Início, Apps direto e busca direta, com autorrelato.
- Texto digitado: agora envia `SendInputString` **e**
  `SendInputEnd` (fecha/submete o campo; sem ele o texto pode ficar
  pendurado no teclado da TV). O app acompanha `imeStart/imeEnd`:
  se o teclado da TV não parecer aberto, avisa para abrir a busca e
  tocar no campo (setas+OK) antes de enviar — era o provável motivo
  de o texto não aparecer na v1.5.
- **Diagnóstico sem segredos:** query strings de URL e parâmetros
  de sessão/token são redigidos em toda linha do log (a v1.5 vazou
  identificadores de sessão da Lounge nas URLs).

189 testes JVM (eram 171). **Limitação honesta:** nenhum método de
tocar está provado na BU8000 do Bruno ainda — a Lounge corrigida é
a aposta principal (mesmo fluxo do ytcast/pyytlounge), os demais
são experimentais rotulados. O teste dele decide.

### Teste do Bruno (v1.6)

1. Instale por cima (mantém TV pareada e lembretes).
2. Toque em 🎤 e diga: **"coloque My Little Pony no YouTube"**.
   O vídeo certo tocou sozinho na TV?
3. Diga: **"pesquise notícias no YouTube"**. Tocou?
4. Se não tocar: toque em **🔁 Tentar outro método** (cada toque
   tenta o próximo método) e veja qual funciona.
5. Me conte o que aconteceu e envie o **🩺 Diagnóstico** — agora
   ele mostra cada método tentado e o HTTP de cada um, sem segredos.

## v1.5 — voz, YouTube, lembretes e instalar do jeito que a TV funciona

O Bruno testou a v1.4 na BU8000 real (2026-12-15) e contou o que
faltava: o `PUT` de instalar **abre a página do app na TV, mas não
instala sozinho** (ele viu a página do Disney+ só exibindo) — a
confirmação é selecionar **Instalar + OK** na própria TV. Disney+ e
Spotify retornaram HTTP 200 no `PUT` (códigos existem na loja), mas
não constavam instalados na conferência; Globoplay deu 404 duas
vezes. A tentativa 3 da loja (`KEY_CONTENTS`) mostrou algo como
"DTV / nenhum aplicativo conectado" — provavelmente **não** é a
loja. E ele pediu três coisas novas: **comandos de voz**, **assistir
no YouTube falando o que quer** e **lembretes** de programas/jogos.

### Instalar (corrigido pelo comportamento real da TV)

- A tela agora diz a verdade: tocar em Instalar **abre a página do
  app na TV**; setas + **OK grande** no próprio cartão confirmam
  Instalar sem trocar de tela. Nada de OK automático às cegas (não
  sabemos onde está o foco na TV).
- **Fila de instalação:** tocar em vários apps enfileira (um por
  vez), com status da fila e botão cancelar — na v1.4 os toques
  extras eram ignorados durante a conferência de 60s.
- Conferência curta (~20s); se ainda não constar, vira **instalação
  pendente** guardada no celular (sobrevive a fechar o app) para
  reconferir pelo botão **🔍 Verificar instalações pendentes** ou
  automaticamente ao abrir 📱 Apps da TV ("Disney+ agora consta
  instalado ✓").
- **Conta Samsung:** a Samsung Brasil diz que baixar/instalar app
  novo pelo Smart Hub exige internet + Samsung Account logada na TV.
  Se a página abrir e não instalar, confira o login na TV.
- **Globoplay saiu da lista de instalar** (404 2×; a única fonte do
  código era a lista openHAB/homebridge, sem alternativa
  justificada) — buscar "Globoplay" na loja da TV. Ele continua no
  catálogo de sondagem, caso seja instalado pela loja.
- Rotas da loja e texto digitado ganharam **autorrelato**
  "apareceu / não apareceu" registrado no Diagnóstico, para o
  próximo log dizer qual rota funciona na BU8000 dele.

### 🎤 Comandos de voz (push-to-talk)

Botão **🎤 Falar comando** no controle e em Gerenciar apps. Toca,
fala, executa — **sem escuta contínua/palavra de ativação** nesta
versão. Permissão do microfone pedida com explicação; o
reconhecimento do Galaxy pode usar serviços do Google/internet. A
tela mostra o que ouviu e o comando entendido; tudo vai pro
Diagnóstico. Entende (sem acento/caixa, com apelidos tipo "iu
tiubi"): abrir/fechar app, "fechar tudo menos Netflix" (com
confirmação), instalar (enfileira), desinstalar (guiado), volume
(com quantidade: "aumentar o volume três vezes"), mudo, canal
+/−/número, início/voltar/OK/setas, pausar/play, desligar TV (com
confirmação), ligar TV (Wake-on-LAN), "buscar X" (texto pra TV) e
lembretes (abaixo). Comando desconhecido mostra exemplos, sem
travar.

### ▶️ Assistir no YouTube falando/digitando

"assistir jogo do Brasil no YouTube", "coloca evidências pra
tocar", "toca legião urbana" — ou digitar no cartão do YouTube no
controle. O app busca o vídeo **sem chave de API** pelo endpoint
interno Innertube (`youtubei/v1/search`, contexto WEB; reserva:
HTML de resultados), mostra **"Achei: <título>"** no celular e manda
tocar na TV: primeiro pela **Lounge API** (screenId via DIAL em
`:8080/ws/app/YouTube`, token + `setPlaylist` — o caminho do
"transmitir" do celular; relatos de automação em Samsung Tizen
dizem que DIAL launch pode dar 403 e deep-link é ignorado), depois
**DIAL direto** (`POST :8080/ws/apps/YouTube`, corpo `v=<videoId>`,
pode pedir confirmação na TV). Botões **⏭ Outro resultado** (até 5)
e **🔁 Tentar outro método**. Se nada tocar direto, abre o YouTube
e envia o texto da busca — aí ele escolhe o vídeo (dito na tela).
Tudo experimental: Innertube/Lounge não são documentados e podem
mudar/quebrar.

### ⏰ Lembretes

Tela **⏰ Lembretes** (botão no controle): título, data/hora,
avisar na hora/10/30 min antes e ação ao tocar — abrir app, ir para
um canal (dígitos + OK) ou assistir busca no YouTube. Persiste,
lista e apaga. Na hora, **notificação no celular** com botão
**▶ Abrir na TV** que executa mesmo com o app fechado; tocar no
corpo abre os lembretes. O app **não manda WhatsApp sozinho** — quem
avisa é a notificação do Android (o Muse no WhatsApp também pode
lembrar, se pedir lá). Android 13: permissão de notificação pedida
com explicação; alarme exato depende da permissão "Alarmes e
lembretes" — sem ela, avisa com possível atraso de minutos e a
tela explica como liberar. TV inacessível na execução vira
notificação calma. Por voz, subconjunto: "me lembra do jogo amanhã
às 21h no Prime Video" (hoje/amanhã + hora + app/canal); sem hora
entendida, abre o formulário preenchido.

### Desinstalar (guiado — continua sem API)

Não existe comando externo de desinstalar; o fluxo guiado é a
implementação. Melhorias: **segurar o dedo num app** em 📱 Apps da
TV → **🗑️ Desinstalar (guiado)** abre o cartão com passos +
setas/OK/Segurar OK/Voltar e tenta abrir a tela inicial/Apps na TV;
voz "desinstalar Disney" cai no mesmo fluxo nomeando o app. Os 4
apps atuais dele provavelmente são de fábrica — **Excluir não
aparece neles e isso não é defeito**; testar com app recém-instalado
(ex.: Disney+ depois de confirmar a instalação).

Limitações honestas: v1.5 **não testada na TV real** — Lounge/DIAL,
busca Innertube, voz e lembretes precisam do teste dele. Instalar
depende de confirmar na TV (e talvez login Samsung). Desinstalar
continua pelo menu da TV, só app baixado.

### Como atualizar para a v1.5 e testar

1. Baixe o novo `controle-tv-bruno.apk`, toque nele e em
   **Atualizar/Instalar** (não desinstale o antigo). **📺 Minha TV**,
   aguarde "Conectado à TV ✓".
2. **Instalar:** 🧩 Gerenciar apps → **Instalar Disney+**. A página
   dele deve abrir na TV: com as setas + **OK grande** aqui no app,
   selecione **Instalar** na TV e confirme (faça login da conta
   Samsung se ela pedir). Depois toque em **🔍 Verificar
   instalações pendentes** e veja se consta instalado. Confira
   também em 📱 Apps da TV se o Disney+ entrou na lista.
3. **Voz:** toque no **🎤** (autorize o microfone) e fale:
   "abrir Netflix", "fechar YouTube", "fechar tudo menos Netflix",
   "aumentar o volume", "instalar Spotify", "desinstalar Disney".
   Me conte o que ele ouviu/executou.
4. **YouTube:** fale **"assistir <algo específico> no YouTube"**
   (ex.: um jogo ou uma música). Me conte se tocou **exatamente o
   vídeo pedido**; se não, use ⏭ Outro resultado / 🔁 Tentar outro
   método e me mande o Diagnóstico.
5. **Lembrete:** ⏰ Lembretes → crie um **daqui a 2 minutos** para
   abrir a Netflix (autorize as notificações se pedir). Espere a
   notificação, toque em **▶ Abrir na TV** e confirme se a Netflix
   abriu.
6. **Loja/busca:** nas tentativas de abrir a loja e no texto
   digitado, toque em **✅ Sim / ❌ Não apareceu** — é isso que me
   diz qual rota funciona na sua TV.
7. Se algo falhar: **🩺 Diagnóstico → 📤 Compartilhar diagnóstico**
   (voz, YouTube, fila, autorrelatos e lembretes ficam registrados).

## v1.4 — instalar/buscar/desinstalar que funcionam (correções do teste da v1.3)

O Bruno testou a v1.3 na BU8000 real (2026-12-15): **abrir e fechar
apps funcionam muito bem** — fechar via `DELETE` conferido
(Prime/YouTube/HBO Max, depois Netflix+YouTube; os 4 estavam abertos
ao mesmo tempo), instalar via `PUT` aceito (Netflix, HTTP 200). Mas
**instalar, buscar e desinstalar não funcionaram** para ele: TikTok
retornou HTTP 404 3×, os atalhos Prime antigo (`3201512006785`) e
Apple Music deram 404, a lista completa nunca responde, a Netflix
ainda constava rodando na 1ª conferência de fechamento e, depois de
fechar tudo, abrir app deu timeout por ~30s com a TV ocupada.

A v1.4 ataca exatamente isso:

- **Instalar só com código justificado + conferência:** a lista de
  instalar agora é curta e só tem appIds com fonte pública razoável
  (lista openHAB/homebridge, exemplos samsungtvws, log Roomie) de
  serviços da loja Samsung do Brasil que o Bruno ainda não tem:
  Globoplay `3201908019022`, Disney+ `3201901017640`, Spotify
  `3201606009684`, Paramount+ `3201710014981`, Apple TV
  `3201807016597`, DAZN `3201806016390`, Plex `3201512006963`, e
  Deezer/Telecine/Discovery+ marcados **(experimental)**. TikTok,
  Pluto TV e DIRECTV saíram: sem código justificado para o Brasil
  (TikTok 404 na TV dele; o ID "Pluto" era do Tubi) — procurar na
  loja. Samsung TV Plus já vem na TV. Depois do `PUT` aceito, o app
  confere a cada 5s por até ~60s se o app passou a constar instalado
  e avisa; 404 vira "a TV não encontrou esse app na loja para este
  modelo/região" + caminho da loja. Um instalar por vez.
- **Buscar na loja com rotas rotuladas:** como não sabemos qual tecla
  abre a loja na BU8000 dele (o `KEY_APP_LIST` da v1.3 não se
  provou), a tela traz **Tentativa 1** `KEY_HOME` (rota oficial:
  Início → Apps), **Tentativa 2** `KEY_APP_LIST`, **Tentativa 3**
  `KEY_CONTENTS` (Smart Hub) e **🔍 busca direta** `KEY_SEARCH`,
  cada uma registrada no Diagnóstico e dizendo o que deve aparecer
  na TV. Passo a passo numerado, setas/OK/Voltar no mesmo cartão e
  aviso claro de que o texto digitado só aparece se o campo de busca
  estiver aberto na TV.
- **Desinstalar honesto e utilizável:** passos numerados com
  setas/OK/Segurar OK/Voltar na mesma tela e o aviso de que os 4 apps
  atuais dele provavelmente são pré-instalados — **Excluir não
  aparece neles e isso não é defeito**; para testar, instalar um app
  novo e excluir esse. Continua sem API de desinstalar.
- **Atalhos corrigidos:** Prime Video `3201910019365` e HBO Max
  `3202301029760` (confirmados), fora Prime antigo/Apple Music.
- **Apps da TV abre rápido:** lista completa bloqueada é lembrada por
  TV (MAC/IP) e pulada nas próximas aberturas; botão **Tentar lista
  completa da TV** força de novo. Sondagem sem nenhuma resposta
  repete uma vez após 3s.
- **Fechar confere até 3×** em ~3s (app ainda "desligando" não vira
  falso "não fechou").
- **Abrir app serializado:** um pedido por vez, timeout maior e uma
  repetição automática com status "a TV está ocupada, tentando de
  novo…" se ela não responder.

Limitações honestas: nenhum código novo de instalação foi testado
ainda na BU8000 (só o mecanismo `PUT` se provou, com a Netflix já
instalada); qual rota abre a loja/busca na TV dele, só o teste diz;
desinstalar continua sendo pelo menu da TV e só de app baixado.

### Como atualizar para a v1.4 e testar (instalar, buscar, desinstalar)

1. Baixe o novo `controle-tv-bruno.apk`, toque nele e em
   **Atualizar/Instalar** (não desinstale o antigo).
2. **📺 Minha TV**, aguarde "Conectado à TV ✓". Confira os atalhos
   **Prime Video** e **HBO Max**.
3. **📱 Apps da TV** deve carregar rápido agora (sem esperar a lista
   completa). Abra Netflix + YouTube e use **🧹 Fechar todos os
   outros apps** mantendo a Netflix.
4. **Instalar:** **🧩 Gerenciar apps → Instalar** num app da lista
   (ex.: Globoplay ou Spotify), confirme e aguarde a conferência de
   até 1 minuto. **Me conte o que a tela do celular disse no fim e o
   que apareceu na TV** (baixando? pediu login Samsung? nada?).
5. **Buscar na loja:** no cartão 🛒, teste **uma tentativa de cada
   vez** (1, depois 2, depois 3) e **me conte o que apareceu na TV
   em cada uma**. Na que abrir a loja, vá com as setas até a lupa,
   OK, digite o nome no celular, **Enviar texto pra TV** e me conte
   se o texto apareceu na TV.
6. **Desinstalar:** com um app recém-instalado na tela Apps da TV,
   setas até ele, **Segurar OK**, escolha **Excluir** e confirme.
   **Me conte se o menu abriu e se Excluir apareceu.** Nos 4 apps de
   fábrica, Excluir não aparecer é o esperado.
7. Se algo falhar, envie **🩺 Diagnóstico → 📤 Compartilhar
   diagnóstico** — as tentativas de loja e os HTTP de instalar ficam
   registrados.

## v1.3 — gerenciar apps: instalar, desinstalar e fechar

O Bruno testou a v1.2 na BU8000 real (2026-12-15): a TV **ignora o
pedido da lista completa** (`ed.installedApp.get`, timeout 2×), então a
espera caiu de 8s para 5s antes do catálogo reserva. A sondagem
confirmou 4 apps instalados — Netflix `3201907018807`, YouTube
`111299001912`, HBO Max `3202301029760` e Prime Video `3201910019365`
(abrir Max/Prime retornou HTTP 200, IDs confirmados) — e três deles
abertos ao mesmo tempo (Netflix, HBO Max e YouTube). Daí os pedidos:
instalar/desinstalar apps e fechar os que ficam abertos.

A v1.3 adiciona a tela **🧩 Gerenciar apps** e ações de fechar:

- **Instalar direto da loja oficial (experimental):** lista de apps
  conhecidos com botão **Instalar**, que envia
  `PUT /api/v2/applications/<appId>` — o `rest_app_install` da
  biblioteca samsungtvws ("install from official store"). Nem todo
  firmware aceita; o HTTP é mostrado na tela e no Diagnóstico. Se a TV
  recusar, o caminho é a loja na tela dela.
- **Loja na TV + digitar a busca:** botão **Abrir Apps na TV**
  (`KEY_APP_LIST`, código da lista de teclas Samsung) e campo
  **⌨️ Enviar texto pra TV** (`SendInputString`: `Cmd` = texto em
  base64, `DataOfCmd` = `"base64"` — formato do SDK Samsung
  Multiscreen), para buscar sem soletrar com as setas.
- **Desinstalar app baixado:** não existe API de desinstalar; é pelo
  menu da TV. A tela traz o passo a passo, setas/OK/Voltar e o botão
  **👆 Segurar OK** (`Press` + 1,5s + `Release`, formato
  samsungtvws/samsungctl), que abre o menu Excluir/Mover sobre o app.
  App pré-instalado (Netflix, YouTube…) **não pode** ser desinstalado —
  isso está escrito na tela.
- **Fechar apps:** na lista 📱 Apps da TV, app aberto ganha
  **✖ Fechar este app** e há o **🧹 Fechar todos os outros apps**:
  mantém o visível (ou a Netflix, ou o que o Bruno escolher; ou fecha
  todos), com confirmação antes. Fechar usa
  `DELETE /api/v2/applications/<appId>` (o `rest_app_close` da
  samsungtvws) e **confere depois** com `GET` do estado
  (`running`/`visible`), relatando por app: fechado ✓ / pedido aceito
  sem confirmação / a TV não fechou / não permitiu (HTTP). A lista é
  atualizada no fim. Fechar app em segundo plano **não é garantido**
  pela TV — por isso a conferência e o relato honesto.
- **✖ Fechar app atual** no controle: segurar o Voltar
  (`KEY_RETURN` Press/Release). A documentação Samsung diz que
  long-press Return/Exit encerra o app em primeiro plano.
- Queda de conexão no meio de qualquer ação vira mensagem pedindo pra
  tentar de novo (a reconexão automática com token já funciona, vista
  no teste real); sem loop de repetição. Nada de rede na thread da
  tela; token nunca no Diagnóstico.

Fontes do protocolo: samsungtvws (PyPI/GitHub xchwarze) — REST
GET/POST/PUT/DELETE `/api/v2/applications/<id>`, `Cmd`
Click/Press/Release; Samsung Multiscreen SDK — `SendInputString`;
Samsung Developer "Terminating Applications" — long-press
Return/Exit; lista de teclas Samsung (KEY_APP_LIST).

### Como atualizar para a v1.3 e testar

1. Baixe o novo `controle-tv-bruno.apk`, toque nele e em
   **Atualizar/Instalar** (não desinstale o antigo; TV e pareamento
   ficam).
2. Abra **📺 Minha TV**, aguarde "Conectado à TV ✓".
3. **Fechar os outros:** abra a Netflix e outro app (ex.: YouTube),
   volte ao app do celular, **📱 Apps da TV → 🧹 Fechar todos os
   outros apps**, escolha manter a Netflix e confirme. Confira se só
   a Netflix continua aberta.
4. **Instalar:** **🧩 Gerenciar apps**, toque em **Instalar** num app
   gratuito que você queira e confirme; veja se a TV baixa. Se ela
   recusar, toque em **Abrir Apps na TV**, selecione a busca na TV,
   digite o nome no celular e **Enviar texto pra TV**, depois
   **Instalar** na TV.
5. **Desinstalar:** na tela Apps da TV, vá com as setas até um app que
   você baixou, toque em **Segurar OK**, escolha **Excluir** e
   confirme com OK.
6. Se qualquer app se recusar a fechar/instalar, me envie
   **🩺 Diagnóstico → 📤 Compartilhar diagnóstico**.

## v1.2 — mapeamento dos apps instalados na TV

O Bruno perguntou se conseguimos mapear todos os aplicativos instalados
na televisão. A v1.2 adiciona a tela **📱 Apps da TV** (botão na seção
APPS do controle):

- **Caminho principal — lista completa da TV:** o app pede a lista pelo
  WebSocket já pareado (`ms.channel.emit` com evento
  `ed.installedApp.get`) e mostra tudo que a TV informar: nome, appId,
  se está aberto agora, bloqueado ou oculto. Contagem no topo e busca
  por nome/appId.
- **Reserva — catálogo sondado:** alguns firmwares Samsung mais novos
  bloqueiam ou ignoram esse pedido para controles de terceiros. Se a TV
  não responder em 8 segundos, responder vazia ou a conexão cair no
  meio, o app sonda um catálogo de appIds conhecidos (Netflix, YouTube,
  Prime Video, Disney+, Max, Globoplay, Paramount+, Apple TV/Music,
  Spotify, Deezer, Plex, DAZN, Telecine, TikTok, navegador, SmartThings
  etc.) via `GET /api/v2/applications/<appId>` e lista só os que a TV
  confirmar. Essa lista é **parcial** e vem rotulada assim na tela:
  appId varia por modelo, ano e região, então pode faltar app que o
  catálogo não conhece.
- **Tocar num app abre ele na TV** (mesmo caminho dos atalhos, com o
  código HTTP mostrado se falhar).
- **📤 Compartilhar lista** (ou segurar o dedo num app) envia a lista
  mapeada — nome e appId, um por linha — pelo WhatsApp, para a Muse
  analisar e ajustar os atalhos ao que realmente está instalado.
- Tudo fora da thread da tela (sem regressão do crash da v1.0), com
  timeouts, mensagens calmas em pt-BR e registro completo no
  Diagnóstico (pedido enviado, resposta da TV, contagem, resultado da
  sondagem). O token nunca entra no registro.

### Como atualizar da v1.1 para a v1.2 e testar o mapeamento

1. Baixe o novo `controle-tv-bruno.apk` e toque nele. O Android reconhece
   como **atualização** (mesmo pacote e mesma assinatura): toque em
   **Atualizar/Instalar**. Não desinstale o antigo — a TV salva e o
   pareamento são mantidos.
2. Abra o app, toque em **📺 Minha TV** e aguarde o
   **"Conectado à TV ✓"**.
3. Toque em **📱 Apps da TV — ver todos os instalados** e aguarde alguns
   segundos. A tela mostra quantos apps foram mapeados e se a lista é
   **completa** (informada pela TV) ou **parcial** (catálogo sondado).
4. Toque num app da lista para abrir ele na TV e confirmar que abre.
5. Toque em **📤 Compartilhar lista** e me envie pelo WhatsApp — assim eu
   vejo exatamente o que está instalado e ajusto os atalhos.
6. Se a lista vier **parcial ou vazia**, não se preocupe: compartilhe a
   lista mesmo assim e, em seguida, **🩺 Diagnóstico → 📤 Compartilhar
   diagnóstico**. O registro mostra se a TV bloqueou o pedido da lista
   completa e o que a sondagem encontrou.

## v1.1 — correção do "fecha ao executar qualquer comando"

O Bruno instalou a v1.0, o scanner achou a TV e ele conseguiu abrir o
controle, mas **o app fechava ao apertar qualquer botão**. Causa encontrada
na auditoria do código e corrigida:

- **Crash principal (comando):** o botão escrevia direto no socket a partir
  da thread da tela. O Android proíbe rede na thread principal e lança
  `NetworkOnMainThreadException` — que é `RuntimeException`, não
  `IOException`, então escapava do `catch` e matava o app a cada comando.
  Agora o comando só entra numa fila e uma thread escritora dedicada faz o
  envio; `sendText()` nunca lança exceção e qualquer falha vira mensagem
  de status na tela, sem fechar.
- **"Conectado" cedo demais:** a v1.0 dizia conectado logo após o handshake,
  antes de a TV confirmar o pareamento. Agora só diz conectado depois do
  `ms.channel.connect`; comando antes disso explica que está aguardando a
  autorização, em vez de falhar calado.
- **Token numérico:** alguns firmwares mandam o token sem aspas; a v1.0 não
  guardava e a TV pedia autorização toda vez. Agora guarda dos dois jeitos.
- **Sem timeout de handshake / pareamento pendurado:** timeout de 15 s no
  handshake e watchdog de 60 s no pareamento, com mensagem clara e botão
  Reconectar reativado (antes podia ficar em "Conectando…" para sempre e
  cada toque em Reconectar empilhava tentativas/pedidos na TV).
- **Caminho reserva:** se o `wss/8002` falhar antes de abrir (firmware
  antigo/certificado), tenta `ws/8001` uma vez, automaticamente.
- **Reconexão sem loop:** só reconecta sozinho se já estava pareado, no
  máximo 3 vezes com espera de 2 s/5 s/10 s. Falha inicial nunca vira loop.
- **Callbacks velhos:** cada conexão tem uma geração; resposta de conexão
  antiga não sobrescreve o status/token da nova. Exceção dentro de callback
  não derruba mais as threads do WebSocket. Aviso de queda entregue 1 vez.
- **Scanner mais calmo:** uma procura por vez e cancelável; o resultado
  final é garantido mesmo se algo falhar no meio (antes o botão podia ficar
  preso em "Procurando…"); removido o `isReachable()` que listava aparelhos
  fantasma em várias redes e o DNS reverso que mutava a lista depois de
  exibida; IP do Wi-Fi agora vem da rede Wi-Fi ativa (ignora VPN/dados
  móveis); segunda passada de identificação Samsung; lista exibida limitada
  (TV sempre no topo) para não montar centenas de cartões de uma vez.
- **Outros:** frame WebSocket com tamanho inválido rejeitado sem crash;
  escape `\u` inválido no JSON da TV não derruba o parsing; Wake-on-LAN
  sai amarrado ao IP do Wi-Fi; abrir app mostra o código HTTP quando falha;
  segurar volume não vira metralhadora de comandos; IP manual/genérico só
  substitui a TV salva depois de parear de verdade.

### Diagnóstico embutido (novo)

- Botão **🩺 Diagnóstico** nas duas telas: registro com horário da procura,
  identificação da TV, tentativas de conexão/pareamento (com classe e
  mensagem do erro), comandos enviados e resultados.
- **📤 Compartilhar diagnóstico** envia o registro pelo WhatsApp (ou Copiar
  e colar). O token de pareamento nunca entra no registro.
- Se o app fechar por qualquer motivo, o relatório da falha fica salvo e a
  próxima abertura mostra um aviso vermelho com atalho para compartilhar.

### Como atualizar da v1.0 para a v1.1

1. Baixe o novo `controle-tv-bruno.apk` e toque nele.
2. O Android reconhece como **atualização** do app já instalado (mesmo
   pacote e mesma assinatura): toque em **Atualizar/Instalar**. Não precisa
   desinstalar — a TV salva e o token de pareamento são preservados.
3. Abra, toque em **📺 Minha TV**, aguarde o **"Conectado à TV ✓"** e teste
   volume e setas.
4. Se algo ainda falhar: **🩺 Diagnóstico → 📤 Compartilhar diagnóstico** e
   me envie pelo WhatsApp, contando em que botão/passo foi.

## Como instalar no celular (Galaxy S20 FE)

1. Baixe o `controle-tv-bruno.apk` (pelo WhatsApp ou pelo navegador).
2. Toque no arquivo baixado para instalar.
3. O Android vai avisar que é um app de fora da Play Store. Toque em
   **Configurações** na tela do aviso e ative **Permitir desta fonte**
   (para o WhatsApp ou para o navegador, conforme de onde baixou), volte e
   toque em **Instalar**. É o aviso normal para qualquer APK instalado por
   fora da loja; o app foi feito aqui, só para você.
4. Abra o **Controle TV do Bruno**.

## Como usar

1. Deixe a **TV ligada** e o celular no **mesmo Wi-Fi** da TV.
2. Toque em **🔍 Procurar aparelhos no Wi-Fi**. O app varre a rede da sua
   casa (só a sua rede local) e lista o que encontrar: IP, nome do aparelho
   quando dá para descobrir, portas abertas e MAC quando disponível.
3. A **TV Samsung aparece destacada no topo, em verde**, com modelo, IP e
   estado. Toque nela.
4. Na primeira vez, a TV mostra um **pedido de autorização na tela** —
   aceite com o controle físico (é a última vez que você precisa dele 😄).
   O app guarda o token de pareamento, o IP, o MAC e o modelo: nas próximas
   vezes é só abrir e usar, pelo botão **📺 Minha TV**.
5. Botões: ligar/desligar, fonte, menu, início, voltar, sair, setas + OK,
   volume, canais, mudo, play/pausa/parar/avanço/retrocesso e atalhos para
   Netflix, YouTube, Prime Video e Apple Music. Os **botões físicos de
   volume do celular** também controlam a TV com o app aberto.
6. TV desligada? Use **Ligar TV (Wake-on-LAN)** na tela do controle — o app
   manda o sinal de despertar pela rede usando o MAC aprendido na procura
   e tenta reconectar sozinho depois de alguns segundos. Para isso funcionar,
   a TV precisa estar na tomada e, em alguns modelos, com a opção de ligar
   pela rede/Wi-Fi ativada nas configurações dela.

Se a TV não aparecer na procura:

- Confira se o celular está no Wi-Fi de casa (e não nos dados móveis) e se
  é a mesma rede da TV (cuidado com rede de convidados e com 2,4 GHz x 5 GHz
  separadas no roteador — normalmente elas se enxergam, mas nem sempre).
- Ligue a TV com o controle físico e procure de novo.
- Se existir a opção, ative na TV: Configurações > Geral > Rede >
  Configurações de rede especializada > **Controle remoto IP** = Ligado.
- Último recurso: digite o IP manualmente no app (na TV: Configurações >
  Geral > Rede > Status da rede > Configurações de IP). Depois que
  funcionar, vale reservar esse IP fixo para a TV no roteador, para ela
  nunca trocar de endereço.

## Como funciona (parte técnica)

TVs Samsung (Tizen, 2016+) têm uma API local de controle remoto:

- **Procura**: o app descobre o IP do celular no Wi-Fi, varre a sub-rede
  (no máximo um /24, com sondagens TCP rápidas e concorrentes nas portas
  8001, 8002, 80, 443, 8080, 554 e 22; a tabela ARP só completa o MAC de quem já respondeu) e, para quem
  responde na porta 8001, faz `GET http://<IP>:8001/api/v2/` — a resposta
  JSON identifica a TV Samsung (modelo, nome, `PowerState`, `wifiMac`).
- **Controle**: WebSocket em
  `wss://<IP>:8002/api/v2/channels/samsung.remote.control?name=<base64>&token=<token>`.
  Na primeira conexão a TV pede autorização na tela e devolve um token,
  guardado no aparelho por IP. Tecla:
  `{"method":"ms.remote.control","params":{"Cmd":"Click","DataOfCmd":"KEY_VOLUP","Option":"false","TypeOfRemote":"SendRemoteKey"}}`
- **Abrir app**: `POST http://<IP>:8001/api/v2/applications/<appId>`
  (Netflix `3201907018807`, YouTube `111299001912`, Prime Video
  `3201512006785`, Apple Music `3201908019041` — IDs comuns, confirmar na
  TV do Bruno; se algum não abrir, ajustamos).
- **Mapear apps (v1.2)**: pedido `ed.installedApp.get` pelo WebSocket
  pareado para a lista completa; reserva por sondagem
  `GET http://<IP>:8001/api/v2/applications/<appId>` num catálogo de
  appIds conhecidos (`TvApps.java`), rotulada como parcial.
- **Ligar**: Wake-on-LAN (pacote mágico UDP porta 9, broadcast geral e
  dirigido) com o MAC da TV.
- A Muse roda fora da rede da casa do Bruno, então quem fala com a TV é o
  app no celular dele. Nada sai da rede local.

### Sobre o certificado da TV

A TV usa um certificado TLS **autoassinado** no `wss://…:8002`, então a
validação normal de certificado sempre falharia. O app aceita o certificado
**apenas nessa conexão direta para o IP da TV na rede de casa** (nunca para
a internet) — é o mesmo comportamento das bibliotecas conhecidas de
controle de TV Samsung. O risco prático é alguém já dentro do Wi-Fi de casa
se passar pela TV, o que é aceitável para um controle remoto doméstico.

## Código e compilação

- `android/` — app em **Java puro**, sem Gradle/Kotlin: interface montada em
  código, cliente WebSocket próprio sobre `SSLSocket` (frames mascarados,
  ping→pong, fragmentos), scanner de LAN e Wake-on-LAN.
  - `src/com/bruno/controletv/MainActivity.java` — telas (procura + controle)
  - `Scanner.java` — varredura da LAN, identificação da TV, WoL, abrir apps
  - `WsClient.java` / `WsFrames.java` — WebSocket mínimo (RFC 6455)
  - `SamsungProtocol.java` / `NetUtil.java` — protocolo e matemática de rede
  - `tests/` — testes da lógica pura na JVM + teste de fumaça do WebSocket
  - `build.sh` — compila e assina o APK com aapt2/javac/d8/zipalign/apksigner
    (precisa de JDK 17 e Android SDK platform 34 + build-tools 34.0.0)
- `index.html` — protótipo web v0.1 anterior (mantido como referência).

### O que foi verificado

- ✅ 89 testes de lógica pura na JVM passando (sub-rede /24, /16, /25,
  broadcast dirigido, pacote Wake-on-LAN, codificação/decodificação de
  frames WebSocket incluindo frame grande e ping, JSON de tecla, parsing do
  JSON da TV, token de pareamento em texto e numérico, frame com tamanho
  inválido, política de reconexão, registro de diagnóstico e, na v1.2,
  parsing da lista de apps nos formatos conhecidos, sondagem do catálogo,
  fusão de IDs duplicados, filtro de busca e exportação da lista).
- ✅ APK compila do zero com `build.sh`; `apksigner verify` passa
  (assinatura v2/v3, chave debug); `aapt2 dump badging` confere pacote
  `com.bruno.controletv`, versão 1.2 (versionCode 3), minSdk 26, targetSdk 34, permissões e o mesmo certificado da v1.1 (atualiza por cima, preservando TV salva e token).
- ⚠️ O teste de fumaça do WebSocket contra um servidor TLS local não roda na
  VM da Muse (o TCP direto de programas Java é interceptado pela política
  de rede da VM); ele está em `tests/WsSmokeTest.java` para rodar num PC.
- ✅ A v1.1 foi testada pelo Bruno na TV real (BU8000 65",
  UN65BU8000GXZD): scanner achou as duas TVs Samsung da rede, pareamento
  completou com token guardado e os comandos (voltar, setas, volume,
  canal) funcionaram sem fechar.
- ⚠️ A v1.2 (mapeamento de apps) ainda não foi testada na TV real: o
  firmware pode bloquear a lista completa, e aí vale a lista parcial do
  catálogo. Se algo falhar, o botão Diagnóstico compartilha o registro
  completo pelo WhatsApp.

## Limitações conhecidas

- A procura enxerga aparelhos que respondem a TCP na mesma
  sub-rede; aparelho totalmente silencioso pode não aparecer. A TV Samsung
  responde na 8001 quando ligada/em espera com rede ativa.
- Wake-on-LAN depende de a TV aceitar despertar pela rede (configuração e
  modelo); se não acordar, o botão de ligar/desligar do controle só funciona
  com a TV já ligada/em espera.
- IDs de apps de streaming variam por modelo/região; os incluídos são os
  mais comuns e podem precisar de ajuste após o primeiro teste. O
  mapeamento de apps pode vir parcial se o firmware bloquear a lista
  completa e algum app instalado não estiver no catálogo sondado.
- Assinatura debug: perfeita para uso pessoal; para publicar na Play Store
  seria preciso uma chave de release.
- Sem teclado de texto nem touchpad ainda (ideias para a v2, junto com
  widget na tela inicial).
