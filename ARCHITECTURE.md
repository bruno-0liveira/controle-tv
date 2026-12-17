# Arquitetura — CastControl (v3.12.0)

App Android nativo em **Java puro, sem dependências e sem Gradle**
(`android/build.sh`: aapt2 + javac + d8 + zipalign + apksigner).
UI em Views programáticas (sem XML de layout), textos em pt-BR,
código e nomes em inglês. Pacote base: `com.bruno.controletv`.

## Novidades v3.12.0 — Automação + Informação

- `domain/Routines` (pura): rotina nomeada c/ contexto,
  passos ordenados validados (passo de TV inválido em
  rotina Cast), encode/decode, próximo disparo por
  horário/dias, busca por nome falado. Editor/execução em
  Configurações (lugar canônico único); execução em
  thread, falha num passo avisa e continua, resumo
  honesto. `data/RoutineScheduler`: AlarmManager +
  notificação com **Executar** (abre o app e roda;
  reagenda próximo dia/semana, boot reagenda). Voz pelo
  nome da rotina; rotina ao abrir opcional.
- `domain/UsageHistory` (pura): histórico local (teto
  200, pausar/apagar) + estatísticas por app/aparelho,
  alimentado pelo mesmo registro do perfil (sem duplicar
  relatório). Painel do aparelho sem inventar volume/
  entrada; IP mascarado.

## Novidades v3.11.0 — 4 abas, contexto estrito, mouse

- Abas: Início (controle remoto essencial) · Catálogo
  (busca/TV Plus/YouTube/catálogo/listas) · Touch
  (touchpad/tocando/progresso) · Configurações
  (aparelhos/perfil/tema/avançado). `Settings.SECTIONS`
  v3.11; legado assistir/apps → catalogo.
- `domain/ContextUi` (pura): interface por contexto
  estrito — Samsung só funções da TV, Chromecast só as
  dele; TV Plus sempre visível no Catálogo (canais no
  Samsung, atalho de troca no Chromecast).
- Mouse: `SamsungProtocol.mouseMoveMessage/
  mouseClickMessage` (ProcessMouseDevice, evidência
  samsungctl/openHAB; TV emitiu touchEnable/Disable no
  diagnóstico real), `TouchpadGestures.Mode/mouseDelta`
  (escala/teto/throttle), TouchpadView modo mouse
  (deslizar=Move, toque=LeftClick, 2 dedos=RightClick,
  segurar=Opções). Sem press/release documentado:
  arrastar c/ botão segurado não é prometido. Modo
  Setas é a reserva honesta.
- Organizar: exclusão guiada pelo gerenciamento de
  armazenamento (confirmado na BU8000) + sondagem.

## Novidades v3.10.1 — correções do diagnóstico real

- `domain/ReconnectPolicy` (pura): gate de reconexão do
  Chromecast — automático só no selecionado, backoff
  2/5/10/20/40/60s, para após 6 falhas seguidas até
  busca/seleção/toque; diagnóstico 1 linha por mudança de
  estado + contagem de suprimidas (também no
  `ChromecastClient`). Relógio/vigia e sonda leve não
  conectam aparelho não selecionado (sonda usa mDNS).
- `domain/LaunchQueue` (pura): fila serial de abrir/buscar
  (FIFO, máx. 4 esperando, repetido não duplica, cheia
  avisa). Abrir+buscar na Samsung é um trabalho só.
- `catalog/ContentSearch.classify`: nome do serviço/vazio
  = só abrir; ID (11 chars) ou link do YouTube = YouTube;
  resto = busca. Nunca buscar o serviço dentro dele nem
  ID de vídeo em streaming.
- `TvApps.CloseCheck`: conferência de fechamento repete
  também sem resposta (HTTP -1/null, até 4 checagens com
  espera) e só "fechado confirmado" conta como fechado.

## Novidades v3.10.0 — touchpad, TV Plus, voz

- `ui/TouchpadGestures` (pura) + `ui/TouchpadView`
  (trilha/captura); teclas pelo WebSocket existente.
- `catalog/TvPlus` (pura: canais curados/busca/favoritos/
  sintonia); abertura POST `TVPLUS` + reserva
  `ed.apps.launch`; diagnóstico por rota.
- Voz fonte/HDMI/menu/início/canal TV Plus; guia Alexa.
- Gerenciar apps: um cartão Teclas da TV.

## Novidades v3.9.0 — desduplicação, Tocando na TV, pareamento, Organizar

- **Desduplicação**: Início (aparelhos/seleção/resumo de
  uma linha/apps/busca filme-série/YouTube/catálogo),
  Controle (todos os controles do selecionado), Assistir
  (listas guardadas), Configurações (ajustes). Saíram
  controles rápidos e progresso inteiro do Início,
  progresso/resultados do Assistir, seletor de aparelho do
  Controle/Apps (Automático virou interruptor em
  Aparelhos e rede), propagandas inteiras do Controle
  Chromecast (atalho), fechar/liberar de Apps/Config.
  Nenhuma função removida; mapa em FEATURES.md.
- **Tocando na TV** (`devices/samsung/TvNowPlaying` +
  `DlnaClient`, lógica pura testada): polling leve no
  Controle Samsung dos appIds conhecidos
  (`GET :8001/api/v2/applications/<id>`, visible manda,
  rodando depois; sequencial, para no visível, ~5s, só
  com a tela aberta). Reprodução por teclas
  KEY_PLAY/KEY_PAUSE/KEY_FF/KEY_REWIND/KEY_STOP com
  toggle pelo estado conhecido (DLNA ou último comando).
  Posição: API local não expõe dentro de
  Netflix/Prime/HBO/YouTube (pesquisa samsungtvws/
  samsungctl); barra real arrastável só se o DLNA/UPnP da
  TV (`:9197/dmr`, AVTransport GetPositionInfo/Seek
  REL_TIME) responder com duração válida — senão
  indeterminada honesta. Resumo de uma linha no Início.
  Voz: "pausa a TV"/"continua"/"avança"/"retrocede"/
  "volta o vídeo" (Samsung = teclas FF/REW).
- **Pareamento permanente** (`devices/samsung/Pairing` +
  `data/PairingStore`): causa provável dos pedidos
  repetidos — nome do cliente derivava do nome visível
  (renomeação v3.6.0 fez a TV tratar como aparelho novo),
  conexão era refeita a cada visita ao Início/Controle,
  token por MAC sem normalização de caixa e
  lembretes/sleep liam só `token_<ip>`. Correção: nome
  FIXO `CastControl`, token MAC normalizado + espelho IP
  (+ grafia antiga) lido/regravado em todo caminho,
  conexão pareada mantida ao voltar ao Início e ao
  reabrir o Controle da mesma TV, token só apagado se a
  TV recusar explicitamente (repareia uma vez), ajuda no
  app (Notificação de acesso "Primeira vez apenas" +
  Ligar com dispositivo móvel p/ Wake-on-LAN).
  Diagnóstico: token salvo/fonte/cliente/desfecho, sem
  valor.
- **Organizar minha TV + Otimizar TV**
  (`devices/samsung/OrganizeTv`/`OptimizeTv`): marcas
  ★/remover/ocultar persistidas, plano e fila guiada
  (remover baixado com guia+teclas+sondagem 404 confirma
  sumiu; pré-instalado provável só atalho da Home;
  instalar favorito pela loja PUT+confirmação na TV+
  sondagem 200, 404 marca indisponível e avança), fechar
  abertos não usados (exceto favorito/tocando), grade só
  favoritos com Mostrar todos. Jellyfin no
  catálogo/instalação/voz (appId relatado 3202007021208;
  servidor em outro aparelho, porta 8096). Otimizar:
  checklist guiado com rotas/teclas e progresso
  persistido; configuração da TV não é alterável por
  comando. 475 testes JVM (34 novos).

## Novidades v3.8.0 — lista de aparelhos no Início

- Pedido do Bruno: "exibir no início a lista de aparelhos
  encontrados, o usuário seleciona". A busca automática da
  v3.7.0 continua igual (ao abrir/voltar/periódico + botão
  único **🔍 Buscar aparelhos**), mas o resultado é uma
  **lista tocável** no Início com todas as TVs Samsung e
  Chromecasts encontrados/salvos; tocar seleciona, a seleção
  persiste (`selected_device_id`) e vale para todo o app
  (contexto de apps/voz/controle). Um só disponível continua
  selecionando sozinho; selecionado que some só cede para um
  disponível depois que a busca termina (anti-flap).
- Registro de vários aparelhos (`domain/DeviceList`, lógica
  pura testada; `devices_registry_v380` nas preferências
  `controle_tv`): semeado na primeira abertura a partir do
  cadastro antigo (uma TV + um Chromecast) sem perda — as
  chaves antigas seguem como espelho do aparelho ativo de
  cada tipo. Casamento achado×salvo: MAC manda, depois IP
  sem conflito de MAC, depois nome/modelo sem ambiguidade
  (Chromecast só por nome; modelo genérico não casa).
  IP novo do conhecido atualiza mantendo o id e migrando
  token/pin; outra TV/Chromecast entra como registro novo,
  selecionável, sem roubar cadastro nem pareamento.
- Pareamento por TV: token em `token_mac_<mac>` (manda) +
  espelho legado `token_<ip>`, pin `pin_tv_<mac|ip>`; recusar/
  esquecer uma TV apaga só os segredos dela. Trocar de TV
  desconecta o WebSocket anterior (comando nunca vai para a
  TV errada) e o pareamento da nova é pedido ao abrir o
  controle, se preciso.
- Indisponível: salvo que não respondeu na última busca
  completa continua visível no fim da lista, esmaecido e
  **não selecionável** por toque — tocar explica e, numa TV
  com MAC, oferece Ligar TV (Wake-on-LAN). Durante a busca,
  salvo ainda não achado mostra "procurando…" e não troca a
  seleção até responder. Ordem estável: disponíveis (TVs
  antes de Chromecasts, nome/IP), procurando/desconhecidos,
  indisponíveis; selecionar não move o item (rolagem/foco
  preservados; redesenha só quando a chave da lista muda).
  Linhas com alvo ≥64dp, `contentDescription` com estado/
  seleção, textos pt-BR, tema claro/escuro/automático.
- Diagnóstico ganha o resumo da lista (contagens +
  selecionado por tipo/nome), sem IP/MAC/token.

## Novidades v3.7.0 — busca automática no Início

- Ao abrir/voltar à tela inicial (e a cada ~60s enquanto
  estiver nela, com debounce de 20s), o app busca sozinho os
  aparelhos da rede: `Scanner.searchSamsungTvs` varre a
  sub-rede Wi-Fi (24 sondagens simultâneas, 250ms por porta
  8001, identificação por `GET /api/v2/`) e a descoberta mDNS
  `_googlecast._tcp` roda em paralelo, junto da sonda rápida
  dos aparelhos salvos. Tudo em segundo plano, teto de 12s,
  cancelado ao sair do Início ou ir para segundo plano.
- UI limpa: linha discreta "Buscando aparelhos na rede..."
  com o que já foi achado ao vivo e **um único botão**
  **🔍 Buscar aparelhos** (desabilitado/buscando durante a
  varredura) para forçar na hora — também é o "tentar de
  novo" do estado vazio. Um só aparelho seleciona sozinho;
  TV + Chromecast mostram o seletor de sempre (escolha
  lembrada vence; re-busca periódica mantém o primeiro
  identificado e a disponibilidade anterior só cai no fim
  da busca — anti-flap).
- Adoção sem perder pareamento (`domain/AutoDiscovery`,
  lógica pura testada): aparelho novo é salvo; IP novo da
  TV conhecida (MAC ou modelo conferindo) ou do Chromecast
  conhecido (mesmo nome) atualiza o cadastro migrando
  token/pin (nada é apagado); outra TV/Chromecast da casa
  aparece na lista, mas não substitui o salvo sozinho.
- Sem Wi-Fi: mensagem clara, sem varredura infinita.
  Diagnóstico registra início/achados por tipo/duração com
  IPs mascarados e sem tokens. Interruptor "Buscar
  aparelhos automaticamente na tela inicial" nas
  configurações avançadas (ligado por padrão; o botão
  manual funciona mesmo desligado).

## Novidades v3.6.0 — CastControl + refatoração

- O aplicativo foi renomeado de **Controle TV do Bruno** para
  **CastControl** (nome visível, `domain/AppInfo.NAME` como fonte
  única). Pacote `com.bruno.controletv`, preferências
  `controle_tv`, chave de assinatura e nome do arquivo do APK
  (`controle-tv-bruno.apk`) foram mantidos para instalar por cima
  sem perder dados e sem quebrar a fonte de atualização já
  configurada.
- Extrações da `MainActivity` (12431 → 12318 linhas), sem mudar
  comportamento: `domain/Format` (datas/rótulos/máscara de IP),
  `domain/DeviceSummary` (resumo de aparelhos/status Cast),
  `update/UpdateText` (textos de atualização),
  `ui/DiagnosticsText` (montagem do diagnóstico) e
  `voice/VoiceErrorText` (erros do reconhecedor de voz).
  Código morto removido: `otherResult()`.
- Código-fonte e documentação publicados em
  `github.com/bruno-0liveira/controle-tv`. Nunca vão para o
  repositório: chave de assinatura, APKs (vão para a Release),
  tokens e dados de rede reais.

### Plano restante de refatoração (próximos passos)

1. Extrair controladores de seção da `MainActivity` um por vez
   (Configurações/Atualizações, depois Assistir/fila, depois
   Controle Samsung e Chromecast), cada um recebendo estado por
   parâmetro e devolvendo Views, com testes da lógica pura antes
   de mover a parte de UI.
2. Separar o estado de sessão (TV/Chromecast/voz) num objeto
   próprio (`SessionState`) para as telas pararem de ler campos
   soltos da Activity.
3. Unificar os `StatusSink` por tela num único canal de status
   com destino explícito.
4. Meta: `MainActivity` abaixo de ~4 mil linhas, só coordenando
   navegação e ciclo de vida.

## Novidades v3.3.0

- `ui/ScrollState`: rolagem (Y + âncora + linhas horizontais)
  preservada por chave de tela entre re-renderizações; troca
  de seção pela barra inferior reseta só aquela seção.
- `catalog/ContinueWatching`, `profile/ProfileNews` +
  `NewsReceiver` (alarme ~diário), `domain/Cinema` +
  `data/SleepReceiver`, lembrete com aparelho/antecedência.
- Segurança (`AUDIT.md`): `devices/CertPin` (pin TOFU
  TV/Chromecast), `data/SecretStore` (AES-GCM/Keystore p/
  token e chave TMDB), verificação de identidade do APK de
  atualização, redirects desligados, fila de reenvio Cast.

## Organização da interface (v3.1 — mapa final)

- **Início (Home)**: só navegar/buscar/assistir no aparelho
  selecionado. Identifica TV/Chromecast em paralelo (primeiro =
  destaque; um só automático; os dois = seletor "Onde você quer
  assistir?", escolha guardada; nenhum = atalho p/ Configurações).
  Hub do selecionado: tocando agora, controles rápidos, apps,
  YouTube+resultados+Minhas buscas, fila (se houver), catálogo
  (Para você/novidades/sugeridos). Nada do outro aparelho, nada
  de conexão/scanner.
- **Assistir**: só listas — tocando agora mínimo, fila
  (reordenar/remover/avanço automático), ★ favoritos, já
  assistidos/histórico, resultados, Minhas buscas, recentes.
  Progresso em todo o app: barra arrastável + Parar/Pausar/
  Continuar (sem ±30s; voz de seek continua).
- **Controle**: gerencia o sistema selecionado — Samsung remoto
  completo (power/fonte/menu/D-pad/volume/canal/reprodução) +
  apps/fechar os outros; Chromecast volume/progresso/liberar;
  propagandas sempre visível (vigia).
- **Configurações**: Aparelhos e rede (status, reconectar, WoL,
  diagnóstico; scanner/pareamento/IP atrás do avançado ou sem
  aparelho salvo), Perfil completo (nome, características
  declaradas, relatórios, Seu estilo, listas, privacidade),
  Atualizações, tema, lembretes, propagandas, Sobre e o
  interruptor avançado (gerenciar apps TV, rotas de busca, TMDB,
  fonte de atualização, diagnóstico).
- **Primeira vez**: nome + gostos opcionais (pulável); instalação
  existente migra sem interromper.
- **Voz**: mic discreto 48dp; escuta gigante central (orb com
  anéis por RMS, arcos orbitais, estados ouvindo/entendendo/
  entendi/erro).

## Organização anterior (v3.0)

Quatro seções na navegação inferior — **Início · Assistir ·
Controle · Configurações** — e dois modos:

- **Simples (padrão)**: só o necessário.
  - *Início*: seletor Automático/Samsung/Chromecast, aparelhos
    salvos, "tocando agora" (só com sessão ativa), grade rápida
    só com apps mapeados na TV/instalados no celular, microfone
    flutuante. Scanner/IP manual só aparecem sem aparelho salvo
    (primeiro uso).
  - *Assistir*: YouTube (busca, lista sempre visível, Minhas
    buscas) e catálogo dos streamings (novidades/Para você/
    sugeridos). Barra de progresso só com sessão ativa.
  - *Controle*: D-pad/volume/canal/ligar da Samsung ou
    progresso/volume do Chromecast, pelo aparelho selecionado.
    Cartão de propaganda só quando há anúncio ativo.
  - *Configurações*: tema, Meu perfil/relatórios, lembretes,
    interruptores de propagandas, Sobre e versões e o
    interruptor **Configurações avançadas**.
- **Avançado (interruptor em Configurações, guardado em
  `advanced_settings`, desligado por padrão)**: revela, agrupado
  em Configurações, scanner/rede e pareamento, gerenciar apps
  da TV (instalar/desinstalar/fechar todos/teclado), grade
  completa de apps, busca de filme/série com rotas/variantes,
  chave TMDB, atualização, diagnóstico/exportar, dados do
  perfil (pausar/apagar/reiniciar) e detalhes do vigia de
  propaganda. Nada é removido: desligar só oculta.

As regras de visibilidade são lógica pura em
`domain/Settings.java` (testável na JVM): seções, normalização
das seções antigas (`apps`→Início, `mais`→Configurações),
scanner, propaganda, fila de instalação e controles por
contexto.

## Mapa de pacotes

```
android/src/com/bruno/controletv/
├── ui/            MainActivity (coordenadora de telas/estado),
│                  MicView (discreto), ListeningOrbView (orb
│                  gigante), UiKit (tokens/ellipsis/tabular),
│                  LayoutGrid (grid responsivo v3.4: escala
│                  4/8dp, teto de conteúdo, colunas por
│                  largura/fonte, tiles 2:3 e 16:9)
├── domain/        AppInfo (nome/arquivo), Format, DeviceSummary,
│                  Settings, DeviceContext, DeviceHome
│                  (identificação/hub), DeviceList (registro/
│                  lista/seleção de aparelhos v3.8.0),
│                  AutoDiscovery (busca automática v3.7.0),
│                  UserName (onboarding),
│                  PhoneApps, AppVersion, RetryPolicy
├── update/        UpdateManifest, UpdatePolicy (throttle/
│                  snooze/GitHub/SHA-256), UpdateClient
│                  (HTTPS+download), UpdateInstaller,
│                  UpdateFileProvider
├── data/          App (crash report), Diag (diagnóstico sem
│                  segredos), NetUtil, Reminders +
│                  ReminderScheduler + ReminderReceiver
├── devices/       Scanner (Wi-Fi/mDNS)
│   ├── samsung/   SamsungProtocol, TvApps, WsClient, WsFrames
│   └── cast/      CastProtocol, ChromecastClient,
│                  PlaybackProgress
├── voice/         VoiceCommands (parser pt-BR), VoiceUiState
├── catalog/       Catalog, ContentSearch, YouTubePlay,
│                  PlaybackQueue (fila), Favorites (★)
├── profile/       Profile, Recommender, VideoHistory,
│                  DeclaredPrefs (características do Perfil)
├── ads/           AdGuard (máquina + vigia de propaganda)
└── theme/         Theme (paletas claro/escuro, raios, contraste)
android/tests/     TestMain.java (lógica pura na JVM)
```

Responsabilidade única por classe; a `MainActivity` é a única
que conhece Android Views e o estado de sessão (TV/Chromecast/
voz) — ela chama os pacotes de lógica e desenha o resultado.
Regras que valem em todo o código:

- **Nenhum I/O de rede na thread da UI** (foi o crash da v1.0).
- Handlers blindados: exceção vira status/toast + Diagnóstico,
  nunca fecha o app.
- Diagnóstico **nunca** registra token de pareamento, chave
  TMDB nem ids de sessão.
- Dados do perfil e histórico ficam **só no celular**
  (SharedPreferences `controle_tv`); chaves de preferência são
  estáveis entre versões — instalar por cima preserva
  pareamento, aparelhos, lembretes e históricos.
- **Layout na régua do `LayoutGrid`** (v3.4): espaçamento
  só da escala 4/8dp, página enquadrada com teto de 840dp,
  colunas calculadas por largura/fonte (nunca grade fixa que
  aperta em tela estreita/fonte grande), pôster 2:3 e
  miniatura 16:9, título com reticências e número tabular.
  Rotação/fonte redesenha sem recriar a Activity.
- Sem contornar DRM/propaganda: streaming toca pelo app
  oficial (Cast na mão do Bruno), anúncio só pelo comando
  oficial `SKIP_AD` quando o receptor anuncia.

## Fluxo de dados (exemplos)

- **Voz**: microfone → `voice/VoiceCommands.parse` →
  `MainActivity.handleVoiceText` roteia por contexto
  (`domain/DeviceContext`) → `devices/samsung` (WebSocket/REST)
  ou `devices/cast` (Cast v2/MDX+Lounge) ou `catalog`.
- **Catálogo**: `catalog/Catalog` (TMDB com chave do Bruno ou
  catálogo inicial) + `profile/Recommender` (Para você) →
  tocar Assistir resolve o aparelho automático (primeiro
  identificado na rede) → app oficial na TV ou no celular.
- **Propaganda**: `devices/cast` expõe `breakStatus` (quando o
  receptor anuncia) e o `MEDIA_STATUS` cru → `ads/AdGuard`
  decide: anúncio anunciado OU heurística da duração curta
  (v3.5.0, `HeuristicDetector`: principal longo → segmento
  curto sem seek) → silenciar/tentar `SKIP_AD`/acelerar pelos
  comandos oficiais → UI no cartão (Controle/Configurações).

## Como adicionar uma função

1. Lógica pura primeiro, no pacote do assunto (ou novo pacote
   irmão), com Javadoc na classe pública e testes em
   `android/tests/TestMain.java`.
2. Tela/entrada na `MainActivity` respeitando o modo: função
   do dia a dia entra no simples; configuração/ferramenta
   entra nos grupos avançados de Configurações
   (`advancedSettingsGroups`) e some com o modo desligado.
3. Visibilidade contextual via `domain/Settings` (nada de
   botão morto: sem sessão/aparelho, o cartão não aparece).
4. Versão: subir `versionName`/`versionCode` (manifesto +
   `domain/AppVersion`), entrada no changelog do app, linha
   em `VERSIONS.md`, seção no README e APK preservado como
   `controle-tv-bruno-vX.Y.Z.apk` (mesma chave debug, instala
   por cima).

## Build e testes

```bash
export JAVA_HOME=~/workspace/toolchains/jdk17
export PATH=$JAVA_HOME/bin:$PATH
cd android && bash build.sh          # gera ../controle-tv-bruno.apk

# Testes da lógica pura (JVM):
mkdir -p /tmp/testclasses
(find src -name '*.java'; echo tests/TestMain.java) > /tmp/srcs.txt
javac --release 11 -encoding UTF-8 \
  -cp ~/workspace/toolchains/android-sdk/platforms/android-34/android.jar \
  -d /tmp/testclasses @/tmp/srcs.txt
java -cp /tmp/testclasses TestMain
```
