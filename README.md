# CastControl

Controle remoto Android para **TV Samsung (Tizen)** e **Chromecast
clássico** na mesma rede Wi-Fi: comandos por voz em pt-BR, abertura
de aplicativos de streaming no aparelho certo, catálogo com perfil
de gostos, lembretes e vigia de propagandas do YouTube no
Chromecast. Java puro, sem dependências e sem Gradle.

> Até a v3.5.1 o aplicativo se chamava **Controle TV do Bruno**.
> A partir da **v3.6.0** ele se chama **CastControl**. O pacote
> Android (`com.bruno.controletv`), as preferências salvas
> (`controle_tv`), a chave de assinatura e o nome do arquivo do APK
> (`controle-tv-bruno.apk`) foram mantidos de propósito: mudar o
> pacote impediria instalar por cima e apagaria pareamento,
> aparelhos, lembretes e históricos.

## Recursos

- **Lista de aparelhos no Início** (v3.8.0; busca automática
  da v3.7.0): ao abrir a tela inicial — e de tempos em tempos
  enquanto estiver nela — o aplicativo procura sozinho os
  aparelhos conectados na rede (varredura da sub-rede Wi-Fi
  atrás de TVs Samsung, porta 8001 + `/api/v2/`, e descoberta
  mDNS de Chromecasts) e **exibe a lista de aparelhos
  encontrados**; o usuário toca num item para selecionar
  onde assistir, e a seleção fica guardada valendo para o
  aplicativo todo. Um único botão discreto **🔍 Buscar
  aparelhos** força a busca na hora (é também o "tentar de
  novo" quando nada responde). Um só aparelho disponível é
  selecionado sozinho. Aparelho salvo que não respondeu
  continua na lista como indisponível, sem selecionar por
  engano (TV com Wake-on-LAN pode ser ligada dali). Várias
  TVs Samsung e vários Chromecasts ficam salvos: a segunda
  TV entra na lista sem apagar cadastro/pareamento da
  primeira (cada TV guarda o seu token/pin), e se o IP de um
  conhecido mudar, o cadastro acompanha. Dá para desligar a
  busca automática nas configurações avançadas.
- **Sem duplicatas** (v3.9.0): Início = aparelhos +
  navegar/assistir; Controle = todos os controles;
  Assistir = listas guardadas; Configurações = ajustes.
- **Tocando na TV** (v3.9.0, Controle Samsung): identifica
  o aplicativo aberto na TV (Netflix, Prime Video, HBO
  Max, YouTube…) e pausar/continuar/avançar/voltar/parar
  funcionam como no controle físico. A barra só mostra a
  posição quando a TV a informa (renderizador DLNA);
  dentro dos aplicativos de streaming a Samsung não expõe
  posição/duração pela rede local, então a barra fica
  indeterminada com aviso honesto — posição nunca é
  inventada.
- **Pareamento permanente** (v3.9.0): nome do cliente fixo
  (`CastControl`) e token guardado por TV (MAC + espelho
  IP) reutilizado em toda conexão, inclusive depois de
  Wake-on-LAN. Se a TV ainda pedir permissão toda vez, é o
  ajuste dela: Configurações → Geral → Gerenciador de
  dispositivos externos → Gerenciador de conexão de
  dispositivos → Notificação de acesso em "Primeira vez
  apenas" (não "Sempre"), mantendo o CastControl nos
  permitidos; e "Ligar com dispositivo móvel" em
  Configurações → Geral → Rede → Configurações de rede
  especialista para o Wake-on-LAN (nomes variam por
  modelo/firmware; ajuda completa em Configurações →
  Aparelhos e rede).
- **Organizar minha TV + Otimizar TV** (v3.9.0,
  Configurações avançadas → Aplicativos da TV): marque o
  que usa (★), remover ou ocultar; fila guiada um por um
  com teclas pelo celular e confirmação por sondagem —
  aplicativo baixado sai pelo menu da TV, pré-instalado
  só perde o atalho da Home (a Samsung não permite
  desinstalar de fábrica), favorito que falta instala
  pela página da loja com confirmação na TV. Inclui
  **Jellyfin** (appId relatado `3202007021208`, cliente
  oficial Tizen 6+; disponibilidade varia por região —
  404 = buscar manualmente na loja; precisa de servidor
  Jellyfin rodando em outro aparelho da rede, endereço
  `http://IP-do-servidor:8096` digitado no cliente da TV;
  a TV é só o cliente). Checklist Otimizar TV guia
  atualização, Smart Hub automático, atalhos,
  recomendações/anúncios, imagem, energia e cache na tela
  da TV — configuração da TV não é alterável por comando.
- **Automação + Informação** (v3.12.0, em
  **Configurações**): rotinas nomeadas suas (ligar TV por
  Wake-on-LAN, selecionar aparelho, abrir app/canal TV
  Plus/HDMI, volume por passos, modo cinema, sleep,
  fechar outros apps, play/pausa) executadas por toque,
  voz pelo nome da rotina, horário/dia (notificação com
  botão **Executar** — o Android não garante rodar em
  segundo plano sem abrir o app) ou ao abrir o app;
  editor simples (nome, aparelho, passos em ordem,
  adicionar/remover/reordenar); rotina de TV não aparece
  no contexto Chromecast e vice-versa. Painel do aparelho
  selecionado (conectado, app/entrada quando detectável,
  volume quando informado — sem inventar, IP mascarado),
  histórico local do que foi aberto pelo app (pausar/
  apagar) e estatísticas por app/aparelho ligadas ao
  perfil. Tudo só neste celular.
- **4 abas profissionais** (v3.11.0): **Início** = controle
  remoto essencial (power/volume/canal/D-pad/play, sem
  catálogo); **Catálogo** = busca, Samsung TV Plus bem
  visível, YouTube, novidades e listas; **Touch** =
  touchpad/mouse, tocando agora e progresso;
  **Configurações** = aparelhos/perfil/tema/avançado.
  Interface por **contexto estrito**: TV selecionada só
  mostra funções da TV, Chromecast só as dele; aparelho
  discreto no topo (toque troca). TV Plus não some mais
  com Chromecast selecionado (atalho claro p/ abrir na
  TV); sem grade pública estável, a programação aparece
  no guia do TV Plus na própria TV.
- **Mouse na TV** (v3.11.0, experimental): modo Mouse no
  touchpad move o ponteiro pelo canal
  `ProcessMouseDevice` que a TV anunciou
  (`ms.remote.touchEnable`; evidência samsungctl/openHAB),
  toque clica, dois dedos clique direito; modo Setas
  continua como reserva se o app da TV ignorar ponteiro.
- **Excluir app** (v3.11.0): guia pelo gerenciamento de
  armazenamento da TV (Configurações → Suporte/Geral →
  Gerenciamento de dispositivo → Gerenciar
  armazenamento; confirmado na BU8000), conferindo depois
  por sondagem; pré-instalado só atalho/cache.
- **Correções do diagnóstico real** (v3.10.1): Chromecast
  salvo inalcançável não é tentado a cada 2s (backoff
  2/5/10/20/40/60s, para após falhas seguidas, nunca
  reconecta em loop o aparelho não selecionado); abrir/
  buscar virou fila serial (2º pedido executa em ordem,
  com aviso); nome do serviço nunca vira busca dentro
  dele e ID/link do YouTube vai p/ o YouTube; fechar app
  confere de novo sem resposta da TV e relata fechado/
  ainda aberto/não confirmado com honestidade.
- **Touchpad** (v3.10.0, Controle Samsung): deslizar move
  o foco com aceleração, toque = OK, dois dedos = Voltar,
  segurar = Opções; sensibilidade em Configurações
  avançadas, D-pad continua.
- **Samsung TV Plus** (v3.10.0, Início): canais gratuitos
  navegáveis pelo celular (lista inicial curada do
  Brasil, busca e favoritos); tocar abre o TV Plus na TV
  e tenta sintonizar pelo número (desativável). Sem grade
  ao vivo; canais/numeração variam por região/modelo.
- **Alexa** (v3.10.0): guia em Configurações → Aparelhos
  e rede. O microfone do controle original fala com a
  Alexa por Bluetooth direto à TV; pela rede local a
  Samsung não recebe áudio do celular — a voz do
  CastControl cobre os comandos práticos.
- **Contexto do aparelho**: com a TV selecionada, Netflix/HBO
  Max/Prime Video/YouTube abrem na TV; com o Chromecast, abrem no
  aplicativo do celular para transmitir (Cast).
- **Voz em pt-BR**: abrir aplicativos, assistir a vídeos do YouTube
  direto no Chromecast, buscar títulos nos streamings, volume,
  pausa, lembretes e modo cinema.
- **YouTube no Chromecast**: busca com lista de resultados, fila,
  favoritos, histórico, continuar assistindo e barra de progresso
  arrastável.
- **Propagandas no Chromecast**: detecção heurística pela duração
  curta do segmento, mudo imediato e tentativa de pular/acelerar
  somente pelos comandos oficiais do Cast (o receptor pode ignorar;
  ver limites abaixo).
- **Catálogo e perfil**: novidades por streaming, recomendações
  heurísticas locais a partir dos gostos declarados e do uso,
  relatórios de perfil — tudo guardado só no celular. Pôsteres e
  novidades reais usam a API gratuita do TMDB com chave do próprio
  usuário.
- **Lembretes** (inclusive de jogo) com notificação que abre o
  conteúdo no aparelho escolhido, **modo cinema** e **sleep timer**.
- **Tema** Claro/Escuro/Automático, layout responsivo e
  configurações avançadas atrás de um interruptor.
- **Atualização automática** pelo manifesto `update.json` deste
  repositório (ver [`UPDATE.md`](UPDATE.md)).

## Instalar e atualizar

1. Baixe `controle-tv-bruno.apk` da
   [Release mais recente](https://github.com/bruno-0liveira/controle-tv/releases)
   (Android 8.0 ou mais novo).
2. Instale **por cima** da versão anterior, sem desinstalar:
   pareamento, aparelhos, lembretes e históricos são preservados.
3. Nas Configurações do aplicativo, a fonte de atualização pode
   apontar para este repositório (usuário `bruno-0liveira`,
   repositório `controle-tv`) para receber as próximas versões
   automaticamente.

## Compilar e testar

Requer JDK 17 e Android SDK (platform android-34, build-tools
34.0.0). Sem Gradle e sem dependências externas:

```bash
export JAVA_HOME=/caminho/para/jdk17
export ANDROID_SDK_ROOT=/caminho/para/android-sdk
cd android && bash build.sh   # gera ../controle-tv-bruno.apk
```

Testes da lógica pura na JVM:

```bash
mkdir -p /tmp/testclasses
(find android/src -name '*.java'; echo android/tests/TestMain.java) > /tmp/srcs.txt
javac --release 11 -encoding UTF-8 \
  -cp "$ANDROID_SDK_ROOT/platforms/android-34/android.jar" \
  -d /tmp/testclasses @/tmp/srcs.txt
java -cp /tmp/testclasses TestMain
```

⚠️ O `build.sh` assina com `android/debug.keystore` se ela existir.
Essa chave **nunca** é publicada: quem a tiver consegue assinar um
APK falso que instala por cima do verdadeiro. Sem a chave original,
um APK compilado do código-fonte não instala por cima das versões
oficiais (é preciso desinstalar antes, perdendo os dados salvos).

## Estrutura

```
android/src/com/bruno/controletv/
├── ui/         telas e componentes (MainActivity coordena)
├── domain/     regras puras (contexto, versões, ajustes)
├── data/       diagnóstico, lembretes, segredos locais
├── devices/    scanner de rede, Samsung (samsung/) e Cast (cast/)
├── voice/      interpretação de comandos de voz em pt-BR
├── catalog/    catálogo, busca, YouTube, fila, favoritos
├── profile/    perfil de gostos e recomendações locais
├── ads/        vigia de propagandas do Chromecast
├── update/     atualização automática (manifesto/download)
└── theme/      paletas claro/escuro
android/tests/  testes JVM da lógica pura
tools/          publish-update.py (gera o update.json)
```

Detalhes em [`ARCHITECTURE.md`](ARCHITECTURE.md); mapa de
funcionalidades em [`FEATURES.md`](FEATURES.md); histórico em
[`VERSIONS.md`](VERSIONS.md); manutenção em
[`CONTRIBUTING.md`](CONTRIBUTING.md).

## Limites honestos

- **TV Samsung roda Tizen, não Android**: não dá para instalar APK
  nela nem remover aplicativos pré-instalados. Instalar/desinstalar
  aplicativos da TV é guiado pela interface da própria TV e exige
  confirmação nela.
- **Chromecast clássico não tem tela nem loja**: ele só recebe
  transmissão; a TV precisa estar na entrada HDMI dele.
- **Netflix/Prime Video/HBO Max não têm API pública** de catálogo
  nem de reprodução para terceiros, e não documentam busca com o
  título já preenchido. O CastControl abre o aplicativo oficial
  (na TV ou no celular) e copia o título para colar na busca quando
  ela não vem preenchida. A reprodução é sempre do aplicativo
  oficial, por DRM.
- **Propaganda do YouTube**: o receptor nem sempre anuncia o
  anúncio nem aceita pular/acelerar. O aplicativo detecta pela
  duração curta, silencia e tenta os comandos oficiais; anúncio
  não pulável não é forçado. Não há bloqueio de propaganda nem
  download de vídeos.

## Segurança e privacidade

- Perfil, histórico e recomendações ficam **só no celular**.
- Token de pareamento da TV e chave do TMDB ficam cifrados no
  aparelho (Android Keystore) e nunca vão para o diagnóstico.
- O diagnóstico compartilhável mascara IPs/MACs e não registra
  tokens nem ids de sessão.
- A atualização automática só aceita HTTPS, confere SHA-256,
  pacote, versão e assinatura do APK antes de instalar.
- Nunca publique `*.keystore`, tokens ou dados da sua rede neste
  repositório (o `.gitignore` já bloqueia chave e APKs).
