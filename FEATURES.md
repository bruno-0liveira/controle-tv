# Funcionalidades — onde fica e como foi verificada (v3.12.0 — CastControl)

Auditoria da v3.2.0; **desduplicação da v3.9.0** (pedido do
Bruno: "muitas funções duplicadas, tanto no controle quanto
no início"): cada função tem **um lugar canônico** —
**Início** = lista de aparelhos + selecionar +
navegar/assistir; **Controle** = todos os controles do
aparelho selecionado; **Assistir** = listas guardadas;
**Configurações** = ajustes/rede/perfil. Atalho só de
navegação (um botão), nunca o cartão inteiro duplicado.
Verificação: **JVM** = teste automatizado em
`android/tests/TestMain.java` (557 testes); **manual** = só
confirma no aparelho do Bruno (TV/Chromecast reais).

## Mapa função → aba (v3.11.0, contexto estrito)

| Aba | Conteúdo | Contexto |
|---|---|---|
| **Início** | Controle remoto essencial: power, volume, canal, D-pad/OK, voltar/home, play/pausa (Samsung) ou play/pausa/parar/volume/mudo (Chromecast); aparelho discreto no topo (toque troca); mic flutuante | só o selecionado |
| **Catálogo** | Busca filme/série, **Samsung TV Plus** (canais/busca/favoritos; no Chromecast, atalho "abrir na TV Samsung"), YouTube, catálogo/novidades/para você, aplicativos do contexto, continuar/fila/favoritos/já assistidos/histórico | abre no selecionado; TV Plus só canais no Samsung |
| **Touch** | Touchpad **Mouse/Setas**, tocando agora (TV) ou progresso/propagandas (Chromecast), reprodução completa, cinema/sleep, apps/fechar (TV) | só o selecionado |
| **Configurações** | Aparelhos e rede (lista/busca/pareamento), perfil, **rotinas/automação + painel/histórico/estatísticas (v3.12, lugar canônico único)**, tema, lembretes, organizar/otimizar TV (só Samsung), propagandas (só Chromecast), avançado, atualizações, sobre/versões, diagnóstico | relevante ao aparelho + gerais; rotina só no contexto dela |

Nenhuma função removida na reorganização: Assistir virou
Catálogo (listas dentro), Início perdeu catálogo/listas
p/ o Catálogo, Controle virou Touch.

| Função | Onde fica | Verificação |
|---|---|---|
| **Lista de aparelhos encontrados** (todas as TVs Samsung + Chromecasts, tocar seleciona; seleção persiste; indisponível sem selecionar por engano, Wake-on-LAN dali) | Início | JVM (DeviceList) + manual |
| **Busca automática de aparelhos** (ao abrir/voltar/periódico, botão único **🔍 Buscar aparelhos**) | Início (interruptor em Configurações avançadas) | JVM (AutoDiscovery) + manual |
| Resumo "tocando agora" (uma linha, toque leva ao Controle) | Início | JVM + manual |
| Aplicativos do aparelho selecionado (grade; só favoritos por padrão após Organizar, Mostrar todos volta) | Início | JVM (OrganizeTv.showInGrid) + manual |
| Buscar filme/série por título+serviço (fila serial abrir/buscar: 2º pedido executa em ordem c/ aviso; nome do serviço só abre; ID/link YouTube vai p/ YouTube) | Início | JVM (LaunchQueue/ContentSearch.classify) + manual |
| Reconexão Chromecast sem spam (backoff 2/5/10/20/40/60s, para após 6 falhas, não selecionado não reconecta em loop; busca/seleção/toque liberam) | automática | JVM (ReconnectPolicy) + manual |
| Fechar apps c/ conferência honesta (repete sem resposta HTTP -1/null; fechado/ainda aberto/não confirmado) | Controle (Samsung) | JVM (TvApps.CloseCheck) + manual na TV real |
| YouTube busca + resultados | Início | JVM + manual |
| Catálogo/novidades dos streamings | Início | JVM + manual |
| Continuar assistindo, fila, favoritos ★, já assistidos, minhas buscas | Assistir | JVM + manual |
| **Tocando na TV** Samsung: identifica app aberto (Netflix/Prime/HBO/YouTube/outros via REST visible/running), pausar/continuar/avançar/voltar/parar por teclas; barra real arrastável só com posição DLNA válida, senão indeterminada + "a TV não informa a posição neste aplicativo" | Controle (Samsung) | JVM (TvNowPlaying: detecção/barra/DLNA) + manual na TV real |
| Controle Samsung (power/fonte/menu/home/voltar, D-pad, volume/canal, Info, apps da TV, fechar os outros, cinema/sleep) | Controle (Samsung) | manual (TV real) |
| Controle Chromecast (progresso arrastável, volume, liberar, cinema/sleep; atalho p/ propagandas) | Controle (Chromecast) | JVM + manual |
| **Pareamento permanente** Samsung: nome do cliente fixo `CastControl`, token por MAC normalizado + espelho IP reutilizado em toda conexão (controle/lembretes/sleep/WoL), conexão pareada mantida ao voltar ao Início, token recusado repareia uma vez; ajuda "Autorização permanente na TV" (Notificação de acesso + Ligar com dispositivo móvel) | automático + Configurações → Aparelhos e rede | JVM (Pairing) + manual na TV real |
| Propagandas no Chromecast (silenciar/pular/acelerar/detectar) | Configurações → Propagandas (atalho no Controle Chromecast) | JVM (AdGuard) + manual |
| **Organizar minha TV**: marcar ★ uso/remover/ocultar (persistido), fila guiada remover baixado (guia + teclas + sondagem confirma sumiu), pré-instalado só atalho da Home, instalar favoritos que faltam pela loja (PUT abre página, confirma na TV, sondagem confirma; 404 = indisponível e avança), fechar abertos não usados, grade só favoritos/Mostrar todos | Configurações avançadas → Aplicativos da TV (atalho na tela Apps) | JVM (OrganizeTv) + manual na TV real |
| **Otimizar TV**: checklist guiado (atualizar software, Smart Hub automático, atalhos, recomendações/anúncios, modo de imagem, energia/sensor, cache, reiniciar) com abrir tela certa + teclas, feito/pular persistido e resumo; sem alterar configuração por comando | junto do Organizar minha TV | JVM (OptimizeTv) + manual |
| **Jellyfin** (appId relatado 3202007021208, Tizen 6+): sonda/instalação guiada/abertura/voz "abrir Jellyfin"; precisa servidor Jellyfin em outro aparelho da rede (`http://IP-do-servidor:8096`); 404 = indisponível na região/modelo, buscar manualmente na loja | grade/Organizar/voz | JVM (catálogo/404) + manual na TV real |
| Instalar/desinstalar guiado/teclado da TV/loja | Configurações avançadas → Aplicativos da TV | manual |
| Voz pt-BR (contexto Samsung/Chromecast; "pausa a TV", "continua", "avança", "retrocede", "volta o vídeo", fonte/HDMI 1–4, menu, tela inicial) | botão mic em todas as telas | JVM (parser) + manual |
| **Touchpad** Samsung: deslizar=setas c/ aceleração/debounce, toque=OK, 2 dedos=Voltar, segurar=Opções (`KEY_TOOLS`); D-pad mantido | Controle (Samsung); sensibilidade em Configurações avançadas | JVM (TouchpadGestures) + manual na TV real |
| **Samsung TV Plus**: canais curados iniciais Brasil, busca, favoritos; abre `TVPLUS` (POST, reserva `ed.apps.launch`) e tenta sintonizar por número (desativável, sem confirmação da TV); sem grade ao vivo; voz "abre o Samsung TV Plus"/"Pulse", "coloca no canal X do TV Plus" | Início (Samsung selecionada) | JVM (TvPlus/voz) + manual na TV real |
| **Alexa na TV** (guia): ativar Alexa/login Amazon/Voice Wake-up; limite Bluetooth/LAN explícito | Configurações → Aparelhos e rede | manual |
| Teclas da TV em Gerenciar apps: um D-pad só (eram 3 repetidos) | topo de Gerenciar apps | manual |
| Perfil, tema, lembretes, atualização, TMDB, diagnóstico | Configurações | JVM + manual |
| Aparelho automático (liga/desliga) | Configurações → Aparelhos e rede | JVM + manual |
| Migração de dados legados, rolagem preservada | automática / todas as telas | JVM |

## Duplicatas removidas na v3.9.0

- Início: controles rápidos (power/volume/canal/mudo do
  Chromecast) → só no Controle; cartão de progresso do
  Chromecast inteiro → resumo de uma linha; continuar
  assistindo/fila/minhas buscas → só no Assistir; modo
  cinema/sleep → só no Controle.
- Assistir: cartão de progresso e resultados da busca
  saíram (progresso no Controle; busca/resultados no
  Início).
- Controle (TV e Chromecast) e Apps: seletor de aparelho
  (Automático/Samsung/Chromecast) saiu — selecionar é na
  lista do Início; modo Automático virou interruptor em
  Configurações → Aparelhos e rede.
- Controle Samsung: cartão Reprodução fundido no cartão
  Tocando na TV (Info ficou).
- Controle Chromecast: cartão de propagandas inteiro →
  atalho de um botão para Configurações.
- Apps/Configurações avançadas: "Fechar os outros" e
  "Liberar Chromecast" → só no Controle; buscar
  filme/série saiu das configurações avançadas → Início.
- Voz de catálogo/"onde assistir" apontava para o
  Assistir (onde o catálogo não estava) → Início.

## Limites honestos (não é defeito)

- A API local Samsung não informa posição/duração dentro
  de Netflix/Prime/HBO/YouTube: barra indeterminada nesses
  aplicativos; posição real só se o DLNA da TV responder.
- Não existe API de desinstalação no Tizen e
  pré-instalado não pode ser removido (só atalho da Home).
- Instalar abre a página na loja; confirmar é na TV e
  pode exigir conta Samsung.
- Configurações da TV (imagem/energia/anúncios) não são
  alteráveis por comando: Otimizar TV guia na tela dela.
