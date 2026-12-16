# CastControl — histórico de versões

Até a v3.5.1 o aplicativo se chamava Controle TV do Bruno; renomeado para **CastControl** na v3.6.0 (pacote, preferências, assinatura e nome do arquivo do APK mantidos).

Controle de versões pedido pelo Bruno na v2.1.0 ("colocar
versionamento no aplicativo para a gente ter um controle maior").

## Disciplina

- **versionName semântico `MAJOR.MINOR.PATCH`**: MAJOR = mudança
  grande de organização/comportamento; MINOR = função nova;
  PATCH = correção/ajuste sem função nova.
- **versionCode** inteiro sempre crescente (+1 por entrega) — é ele
  que o Android usa para aceitar instalar por cima preservando
  dados (TV/token, Chromecast, lembretes, histórico).
- Toda entrega: APK preservado como `controle-tv-bruno-vX.Y.Z.apk`,
  linha nova nesta tabela, entrada no changelog do app
  (`domain/AppVersion.java`, tela **Configurações → Sobre e versões**) e seção no
  README.
- Atualização automática (v3.1.0): o app verifica manifesto
  HTTPS `{"versionCode","versionName","apkUrl","sha256",
  "sizeBytes","notes","minVersionCode"?}` (Configurações →
  Atualizações; fonte GitHub usuário/repositório ou endereço no
  avançado; vazio = desligado), baixa com progresso, confere
  SHA-256 e instala por cima. Publicação: `tools/publish-update.py`
  + GitHub Release + `update.json` na main (ver `UPDATE.md`).
  Ativa quando o Bruno criar o repositório/release; nenhum
  endereço temporário fica gravado no código.

## Versões entregues

| Versão | Código | Data | APK | Bytes | SHA-256 | Destaques |
|---|---|---|---|---|---|---|
| 3.6.0 | 27 | 2026-12-16 | `controle-tv-bruno-v3.6.0.apk` | 311878 | `5738f50f6e80b37f098d7f5ec08b8aae1d71f121c53b1ff69f0c979d04f8e079` | Renomeação para **CastControl** (nome visível em todo o app; pacote/prefs/assinatura/arquivo do APK mantidos p/ instalar por cima) + refatoração de manutenibilidade (MainActivity 12431→12318 linhas; extraídos domain/AppInfo, domain/Format, domain/DeviceSummary, update/UpdateText, ui/DiagnosticsText, voice/VoiceErrorText; código morto otherResult removido) + documentação completa (README/CONTRIBUTING/CHANGELOG) e código publicado em github.com/bruno-0liveira/controle-tv (sem chave de assinatura/APKs/dados de rede); 414 testes |
| 3.5.1 | 26 | 2026-12-16 | `controle-tv-bruno-v3.5.1.apk` | 307782 | `40ff5b23adcfac40361918d71d19b1199c7e7c9b08d38c164136ad316f0d4dd9` | Correções do diagnóstico real v3.5.0: SKIP_AD oficial agora é mandado também no anúncio heurístico (gate AdGuard.skipSendAllowed; antes bloqueado 14x), mudo como primeira ação ao detectar, seek de retomada suprimido durante propaganda (espera principal voltar), acelerar tenta 10x com velocidade real no cartão e para retries automáticos após ignorada na sessão (manual continua); 402 testes |
| 3.5.0 | 25 | 2026-12-16 | `controle-tv-bruno-v3.5.0.apk` | 307782 | `9644b43ffd9ba912e02fcfa68ae28843ce56ae8fd015af41d7e8ef1fa0c2f0c8` | Detectar propaganda pela duração curta: AdGuard.HeuristicDetector reconhece a assinatura do diagnóstico real (principal ≥120s → segmento ≤60s/≤90s forte sem seek, posição zerada, 2 confirmações; curto escolhido/Shorts/live não disparam), alimenta silenciar/tentar SKIP_AD/acelerar oficiais, cartão com restantes, interruptor ligado + Não é propaganda, diagnóstico com evidência sem ids; 395 testes |
| 3.4.1 | 24 | 2026-12-16 | `controle-tv-bruno-v3.4.1.apk` | 303686 | `f2f59cb43f0a1dadceb3c7a233de415d0cab2b0fd14469523e76da48a89b010c` | Tentar acelerar propaganda: botão Acelerar propaganda (2x)/Voltar ao normal + interruptor automático (só com anúncio anunciado) no cartão (Controle+Configurações), voz "acelera a propaganda"; SET_PLAYBACK_RATE oficial, observa playbackRate (aceita/ignora/não informado no cartão+diagnóstico sem ids), restaura 1.0 no fim/60s manual/pausa/desligar/sair; 387 testes |
| 3.4.0 | 23 | 2026-12-16 | `controle-tv-bruno-v3.4.0.apk` | 299590 | `bbe96bdcab04abc0576bf01f4b349bfe7355ab33a8eca42246b7c8992b50d4b7` | Layout responsivo/enquadrado: régua 4/8dp (ui/LayoutGrid+UiKit), página centrada c/ teto 840dp, cartão 16dp/seção 16dp, colunas por largura+fonte (apps 2/4/5, botões/chips caem c/ fonte grande, fileira longa quebra em linhas iguais, altura igual), pôster 2:3/miniatura 16:9 proporcionais, ellipsis+tabular, estado vazio centrado, formulário largura do cartão, paisagem liberada c/ redesenho sem perder rolagem/conexão; 381 testes |
| 3.3.0 | 22 | 2026-12-15 | `controle-tv-bruno-v3.3.0.apk` | 295494 | `7a9b4be7445ce36ce1b2d2d99e2aca335408eea2f3383642bae95f5bd44ae71d` | Rolagem preservada por tela (só seção volta ao topo); Continuar assistindo %/retomada; lembrete de jogo c/ aparelho/antecedência/editar; novidades do perfil ~diária (TMDB); modo cinema + sleep timer (voz); busca streamings começa na rota que abre e aprende falha; auditoria arquitetura/segurança/lógica aplicada (AUDIT.md: pin TOFU, segredos Keystore, identidade do update, redirects off, diag mascarado, reenvio Cast); 372 testes |
| 3.2.0 | 21 | 2026-12-15 | `controle-tv-bruno-v3.2.0.apk` | 270918 | `9727bfd18795e123151a279ecbff9bdcc01eec33702e227334a2ceb927dd95e3` | Refatoração/auditoria completa: código morto removido, cartão de propagandas único e sempre visível (Configurações + Controle Chromecast, "Pular propaganda automaticamente"), FEATURES.md, WsSmokeTest corrigido, mic 3D esfera + orb com profundidade; 343 testes |
| 3.1.1 | 20 | 2026-12-15 | `controle-tv-bruno-v3.1.1.apk` | 270918 | `e73b87a819f3beddc0ac71cec9ae8994ff8a3e6634a63da82f4d3c3d3ad0eefd` | Correção urgente: migração defensiva de preferências legadas na abertura (varre shared_prefs, funde sem sobrescrever; verificação nos APKs v1.0–v3.1.0 mostrou nome `controle_tv`, pacote e assinatura sempre iguais) + Início descobre Chromecast via mDNS sem ele salvo, adota/salva/conecta e seleciona se a TV não responder |
| 3.1.0 | 19 | 2026-12-15 | `controle-tv-bruno-v3.1.0.apk` | 266822 | `7bec9d01d1277a7dcfb1649bca9c5721d5e69a00bd84af1d552a6de902d46bea` | Atualização automática no app (manifesto HTTPS, GitHub usuário/repo, download+SHA-256+instalador, snooze/throttle; ativa ao publicar — UPDATE.md); mic discreto + escuta gigante estilo Ok Google; Início identifica primeiro TV/Chromecast (destaque/seletor) e hub só do selecionado; Assistir só listas (fila c/ avanço, favoritos, já assistidos) e progresso barra+parar/pausar/continuar sem ±30s; rede/aparelhos em Configurações; nome na primeira vez + Perfil completo declarado |
| 3.0.0 | 18 | 2026-12-15 | `controle-tv-bruno-v3.0.0.apk` | 238150 | `55a8fd03d1aba9c800ce24f4967357a44576a60f835ff836eb3cc1ce605f346d` | Reorganização completa (MAJOR): 4 seções (Início/Assistir/Controle/Configurações), modo simples por padrão e interruptor de configurações avançadas (scanner/pareamento, gerenciar apps/teclado, rotas de busca, TMDB, atualização, diagnóstico, dados do perfil, vigia detalhado); visibilidade contextual; código em pacotes documentados (ui/domain/data/devices/voice/catalog/profile/ads/theme, ARCHITECTURE.md), sem perder função/dados |
| 2.6.0 | 17 | 2026-12-15 | `controle-tv-bruno-v2.6.0.apk` | 238150 | `1dec7dd5fbcfd824e2eae52effa9702e9c31f1ccbd6b4030404261eea22126f2` | Tema Claro/Escuro/Automático (Mais + toque rápido no Início, segue modo noturno) + visual mais quadrado com botões/cartões 3D táteis; YouTube no topo do Assistir com lista sempre visível/persistente, tocando agora, anterior/próximo, menu ao segurar e Minhas buscas no YouTube (data/aparelho/resultados/escolhido, reexecutar/apagar); vigia de propaganda no Chromecast (silencia anunciada, tenta SKIP_AD oficial repetido com limite quando liberar, não-pulável silenciada) |
| 2.5.0 | 16 | 2026-12-15 | `controle-tv-bruno-v2.5.0.apk` | 217670 | `00e0dc3bdc3e1af444e44c3b0d0b20e5b535ccad84e483db260c6165a2942ff7` | Visual Google/Material claro + folha de escuta com 4 pontos coloridos e FAB; catálogo Netflix/Prime/HBO (novidades/em alta/Para você, TMDB grátis opcional, cache); aparelho Automático (primeiro na rede); Meu perfil/relatórios + heurística de recomendação no aparelho; duração do YouTube completada (barra/Meio); voz título solto/buscar/vídeos/catálogo |
| 2.4.0 | 15 | 2026-12-15 | `controle-tv-bruno-v2.4.0.apk` | 180806 | `c45ff2e59d673454f1bd4c4450b2dd0e996dc92801118010786ca525895ebe4a` | Barra de progresso do Chromecast p/ qualquer receiver (YouTube/Netflix/HBO/Prime): arrastar c/ prévia, tempo decorrido/total, Início/−30s/Play-Pausa/+30s/Meio/Quase-fim, polling+interpolação, voz de seek, mini no Início |
| 2.3.0 | 14 | 2026-12-15 | `controle-tv-bruno-v2.3.0.apk` | 172614 | `89726650a287c11cd9a950899a7f16d8a514359882b38e1430b6618caf1d33ba` | Sinal de escuta de voz (overlay "Ouvindo...", pulso, barras, parcial ao vivo, cancelar) + "Verifica se tem X no Netflix" busca X + novos caminhos de busca (intents Android) com "Tentar outro caminho"/"Esse funcionou" |
| 2.2.0 | 13 | 2026-12-15 | `controle-tv-bruno-v2.2.0.apk` | 168518 | `8f11a1e06ba966a05ed7ca4d4be6d66f6f5894d61ebbc3b664c4ffe8f8d4f5e7` | Abertura automática sem diálogos de permissão + busca de filme mais forte (variantes de deep link, título copiado, busca dentro do serviço na Samsung) + voz entende as frases reais do teste da v2.1.0 |
| 2.1.0 | 12 | 2026-12-15 | `controle-tv-bruno-v2.1.0.apk` | 164422 | `c30dc529cf86d6b9250e98f7d151341502de17d51c6760a72ff613d0190de239` | Versionamento (Sobre e versões, histórico, verificar atualização) + Buscar filme/série por título e serviço, pelo contexto |
| 2.0 | 11 | 2026-12-15 | `controle-tv-bruno-v2.0.apk` | 156230 | `a3b9db202bd31335f90b4dc8ba7e7b8188456ad94e3afb6da205011f9706671a` | Aplicativos pelo aparelho selecionado (Samsung abre na TV; Chromecast abre no celular p/ transmitir), grade única, voz pelo contexto |
| 1.9 | 10 | 2026-12-15 | `controle-tv-bruno-v1.9.apk` | 148038 | `74d5bea272bb861a72b93e3315ad3998655d3016a25a3d9b35fbba979a9a956f` | Lista de vídeos + histórico, aplicativos do celular, TV desligada/WoL, correção Cast UI-thread |
| 1.8 | 9 | 2026-12-15 | `controle-tv-bruno-v1.8.apk` | 131654 | `4e89d936b589b73a97de90c75641f6eeb7555205a5db08c2fabad1524f9dff09` | Voz natural no aparelho selecionado, volume Cast com barra/limites, botões menores em grades |
| 1.7 | 8 | 2026-12-15 | `controle-tv-bruno-v1.7.apk` | 131654 | `bfb8cef799456d8d789b64a996c8dce2d579660ae33083d1dcaa4dbd923a825c` | Chromecast clássico + redesign corporativo + 5 seções |
| 1.6 | 7 | 2026-12-15 | `controle-tv-bruno-v1.6.apk` | 107078 | `703020873393bcbc215cc36c4299df27acb8588bccac323b5ac11965db9dc636` | Correção Lounge YouTube TV, métodos em cascata, diagnóstico sem sessão |
| 1.5 | 6 | 2026-12-15 | `controle-tv-bruno-v1.5.apk` | 102982 | `8681cf01499bf6e8e97bf00a144cb63d568443535f68025521aa706c087a04a3` | Instalar guiado + fila, voz, YouTube por voz, lembretes, desinstalar guiado |
| 1.4 | 5 | 2026-12-15 | `controle-tv-bruno-v1.4.apk` | 70214 | `6786bd09ad975086dadb036727488d54ccbb5c8f9b20f53314de5eca077a4c8e` | Instalar só com códigos confirmados + verificação, rotas da loja |
| 1.3 | 4 | 2026-12-15 | `controle-tv-bruno-v1.3.apk` | 66118 | `00c7f05ba48ba0d9946fb6385179c8c7e007fdac1c27edd9ac7fbbcb99784a70` | Fechar app / fechar os outros, gerenciar apps |
| 1.2 | 3 | 2026-12-15 | `controle-tv-bruno-v1.2.apk` | 57926 | `4498ccb6aca07378784d28214db7f223f29bce8a4d22f24234c14b108f55642e` | Mapeamento dos apps instalados na TV |
| 1.1 | 2 | 2026-12-15 | `controle-tv-bruno-v1.1.apk` | 49734 | `2437e3f742484ba9eedacfbc12f982c63974d2eb84bb4caa42a729f1558d7b85` | Correção do crash em qualquer comando, diagnóstico compartilhável |
| 1.0 | 1 | 2026-12-15 | `controle-tv-bruno-v1.0.apk` | 37446 | `dde2dbe46b17cc9c0298f0fd33490a17e61594de45d6f0d69514479917e2e759` | Scanner Wi-Fi + controle remoto Samsung (pareamento, WoL) |
