# Funcionalidades — onde fica e como foi verificada (v3.8.0 — CastControl)

Auditoria da v3.2.0, atualizada na v3.3.0: cada função tem **um lugar canônico**.
Verificação: **JVM** = teste automatizado em
`android/tests/TestMain.java` (441 testes); **manual** = só
confirma no aparelho do Bruno (TV/Chromecast reais).

| Função | Onde fica | Verificação |
|---|---|---|
| **Lista de aparelhos encontrados** (todas as TVs Samsung + Chromecasts, usuário toca para selecionar; seleção persiste e vale p/ todo o app; salvo que não respondeu fica indisponível sem selecionar por engano, TV com Wake-on-LAN dali; ordem estável disponíveis TV>Chromecast, indisponíveis no fim) | Início | JVM (DeviceList: registro/migração/casamento/ordem/seleção/textos) + manual |
| **Busca automática de aparelhos** (varredura Samsung na sub-rede + mDNS Chromecast ao abrir/voltar/periódico, botão único **🔍 Buscar aparelhos**) | Início (interruptor em Configurações avançadas) | JVM (AutoDiscovery: quando buscar/debounce/adoção/IP novo) + manual na rede real |
| Várias TVs/Chromecasts salvos (2ª TV selecionável, pareamento/token/pin por aparelho, esquecer só um) | Início + Configurações → Aparelhos e rede | JVM (DeviceList upsert/migração) + manual nas duas TVs |
| Navegar/buscar/assistir, catálogo, apps do selecionado | Início | JVM + manual |
| YouTube busca/resultados/Minhas buscas | Início e Assistir (mesma lista) | JVM + manual |
| Fila, favoritos ★, já assistidos, recentes | Assistir | JVM (fila/favoritos) + manual |
| Progresso: barra + Parar/Pausar/Continuar | Início/Assistir/Controle | JVM + manual |
| Controle Samsung (D-pad/volume/canal/power/apps) | Controle | manual (TV real) |
| Controle Chromecast (volume/progresso/liberar) | Controle | JVM + manual |
| **Acelerar propaganda 10x** + Tentar acelerar automaticamente | **Configurações → Propagandas no Chromecast** e **Controle (Chromecast)**; voz "acelera a propaganda" | JVM (AdGuard.RateMachine: pedido 10x, cap mostra real, ignorada para retries na sessão, manual continua, restaura 1x) + manual no aparelho (YouTube pode ignorar/capar) |
| **Pular propaganda automaticamente** + Silenciar propaganda | **Configurações → Propagandas no Chromecast** e **Controle (Chromecast)**, cartão sempre visível | JVM (AdGuard: gate anunciado OU heurístico manda SKIP_AD oficial rate-limited, mudo primeiro, mute/restore) + manual (pular depende do receptor aceitar) |
| **Detectar propaganda pela duração curta** + Não é propaganda | **Configurações → Propagandas no Chromecast** e **Controle (Chromecast)** | JVM (AdGuard.HeuristicDetector + skipSendAllowed + resumeSeekAllowed: assinatura 12:38→0:06 sem seek, 2 confirmações, falsos positivos, restaura, retomada sem seek no anúncio) + manual no aparelho |
| Voz + escuta gigante (orb) + mic 3D discreto | botão mic em todas as telas | JVM (parser/estados) + manual |
| Perfil: nome, características, relatórios, estilo | Configurações → Perfil | JVM + manual |
| Rede/aparelhos/scanner/pareamento/IP | Configurações → Aparelhos e rede (técnico no avançado) | JVM + manual |
| Atualização automática | Configurações → Atualizações | JVM; ao vivo pelo repositório bruno-0liveira/controle-tv + Release manual |
| Tema Claro/Escuro/Automático | Configurações → Tema | JVM + manual |
| Lembretes | Configurações → Lembretes | JVM + manual |
| Instalar/desinstalar/teclado TV, rotas de busca, TMDB, diagnóstico | Configurações avançadas | manual |
| Migração de dados legados | automática na abertura (uma vez) | JVM |
| Rolagem preservada por tela | todas as telas | JVM (ScrollState) + manual |
| Continuar assistindo (%/retomar) | Início e Assistir | JVM + manual |
| Lembrete de jogo (aparelho/antecedência/editar) | Configurações → Lembretes + voz | JVM + manual |
| Novidades do perfil (~diária) | Configurações → Perfil | JVM; precisa chave TMDB |
| Modo cinema + sleep timer | Início e Controle + voz | JVM + manual |
| Esquecer TV/Chromecast (só o ativo; outros salvos ficam) | Configurações → Aparelhos e rede | JVM (DeviceList.remove) + manual |

## Removido/mesclado na v3.2.0

- Métodos mortos sem nenhum chamador: `appBtn`,
  `fullWidthBtn`, `unifiedServicesCard`, `ytOtherResult`
  (MainActivity) e `MicView.setHeard` — 54 linhas.
- Cartão de propagandas duplicado (simples + avançado
  detalhado) → **um cartão único** completo em
  Configurações, espelhado no Controle do Chromecast.
- `WsSmokeTest` estava quebrado (construtor antigo do
  WsClient) → corrigido e compila junto da suíte.
- Rótulo ambíguo "Tentar pular propaganda" →
  **"Pular propaganda automaticamente"**.
