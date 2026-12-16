# Auditoria — arquitetura, segurança e lógica (v3.3.0)

Auditoria pedida pelo Bruno e aplicada na v3.3.0 (15/12/2026).
Modelo de ameaça: rede de casa com outros aparelhos/pessoas
(visita, IoT comprometido, app malicioso em outro celular) e o
canal público de atualização (GitHub). Não assumimos celular
rooteado nem acesso físico.

## Arquitetura como está

- **Tecnologia**: Android Java puro, sem dependências, sem
  Gradle/Kotlin. Build próprio (`android/build.sh`): aapt2 +
  javac + d8 + zipalign + apksigner. minSdk 26, targetSdk 34.
  52 arquivos Java, ~28 mil linhas (src+testes).
- **Pacotes** (`com.bruno.controletv`):
  - `ui/` — `MainActivity` (coordenador de telas, ~11,7 mil
    linhas), `ScrollState` (rolagem preservada), `MicView`,
    `ListeningOrbView`, `UiKit`.
  - `domain/` — regras puras: `Settings`, `DeviceContext`,
    `DeviceHome`, `PhoneApps`, `AppVersion`, `RetryPolicy`,
    `UserName`, `Cinema`.
  - `data/` — `Diag`, `NetUtil`, `PrefsMigration`,
    `Reminders`/`ReminderScheduler`/`ReminderReceiver`,
    `SleepReceiver`, `SecretStore` (Keystore), `App`.
  - `devices/` — `Scanner`, `CertPin` (TOFU);
    `devices/samsung/` (`WsClient`, `WsFrames`,
    `SamsungProtocol`, `TvApps`); `devices/cast/`
    (`ChromecastClient`, `CastProtocol`, `PlaybackProgress`).
  - `voice/` — parser pt-BR + estado da escuta.
  - `catalog/` — `Catalog` (TMDB/curado), `ContentSearch`
    (deep links), `YouTubePlay` (Innertube/Lounge/DIAL),
    `Favorites`, `PlaybackQueue`, `ContinueWatching`.
  - `profile/` — eventos, recomendador heurístico no aparelho,
    preferências declaradas, novidades (`ProfileNews` +
    `NewsReceiver`).
  - `ads/` — vigia de propaganda (só anúncio oficial do
    receptor: `breakStatus` + `SKIP_AD`).
  - `theme/`, `update/` (manifesto HTTPS, SHA-256, instalador).
- **Protocolos**: Samsung REST `http://<tv>:8001/api/v2`
  (identificar/apps) + WebSocket `wss://<tv>:8002` (controle,
  token de pareamento) + Wake-on-LAN; Cast v2 TLS 8009
  (protobuf à mão, mDNS `_googlecast._tcp`, MDX+Lounge p/
  YouTube); Innertube (busca/duração, não oficial); TMDB v3
  (chave do Bruno, só no celular).
- **Dados**: `SharedPreferences` `controle_tv` (aparelhos,
  histórico, fila, favoritos, perfil, continuar assistindo) e
  `reminders`; `allowBackup=false`. Token Samsung e chave
  TMDB cifrados via Android Keystore (`SecretStore`).
- **Fluxo**: voz/toque → parser/regras (`domain`/`voice`) →
  contexto do aparelho selecionado → cliente do aparelho
  (thread própria, fila de escrita única) → status na UI via
  `postUi`. Rede nunca na thread da UI.

## Documentação

`README.md` (uso + histórico por versão), `ARCHITECTURE.md`
(pacotes/regras), `FEATURES.md` (função → lugar → verificação),
`VERSIONS.md` (tabela + SHA), `UPDATE.md` (publicar atualização),
este `AUDIT.md`, changelog no app (`AppVersion`) e Javadoc nas
classes públicas/lógica pura. Lacuna conhecida: `MainActivity`
tem comentários por seção, mas não Javadoc método a método.

## Pontos fortes

- Zero dependências: superfície de ataque e tamanho mínimos
  (~295 KB), build reproduzível sem Gradle.
- Lógica pura separada e testada na JVM (372 testes):
  parser de voz, fila, perfil, catálogo, rotas, rolagem,
  continuar, novidades, cinema/sleep.
- Honestidade de produto: sem fingir playback DRM, sem
  adblock/download, limites ditos na tela.
- Diagnóstico com redação de segredos e anel limitado.

## Fraquezas

- **`MainActivity` gigante** (~11,7 mil linhas): risco de
  "god class" — telas, estado e orquestração juntos. Mitigado
  por lógica pura nos pacotes, mas extrair telas (Assistir,
  Perfil, Configurações) é o próximo passo estrutural.
- **Threading manual**: threads nomeadas + filas próprias;
  funciona e é testado no aparelho, mas cada recurso novo
  precisa lembrar das regras (nada de rede na UI, callbacks
  postados). Sem DI/framework: construção manual no
  `MainActivity`.
- Protocolos não oficiais (Innertube/Lounge, REST Samsung,
  Cast v2) podem quebrar com firmware/app novo — tratado com
  fallbacks e diagnóstico, não eliminado.

## Segurança — achados e correções (v3.3.0)

### Crítico (condicional) — corrigido por processo
1. **Chave de assinatura no projeto + repo público**: publicar
   a pasta entregaria a chave e permitiria APK falso instalando
   por cima herdando dados/permissões. Correção: `.gitignore`
   (`*.keystore`, `*.apk`, `android/build/`), aviso grande no
   `UPDATE.md` (publicar só `update.json` + APK da Release,
   backup cifrado da chave fora do repo). Trocar a chave
   quebraria instalar por cima — decisão documentada, não
   silenciosa.

### Alto — corrigido
2. **Token Samsung**: viajava também no fallback em texto puro
   `ws/8001` e qualquer certificado era aceito. Agora: token
   guardado **nunca** vai em texto puro (reserva só sem
   pareamento, firmware antigo) e **pin TOFU** do certificado
   (`CertPin`): após parear, troca de certificado aborta o
   handshake antes de o token sair. Token cifrado no
   Keystore. Identidade ainda ancorada no IP salvo + pin;
   re-parear quando a TV voltar é o fluxo guiado.
3. **Chromecast**: certificado autoassinado aceito sem pin e
   adoção automática do primeiro mDNS. Agora pin TOFU gravado
   na conexão e exigido nas seguintes; adoção continua
   automática (pedido do Bruno: identificar sozinho), mas um
   impostor posterior com outro certificado é recusado.

### Médio — corrigido
4. **Atualização**: só o SHA do manifesto conferia. Agora,
   antes de instalar, pacote + versionCode + **assinatura**
   do APK baixado precisam bater com o app instalado
   (`UpdateInstaller.verifyArchive`); instalador do sistema
   fixado; teto do APK 200 MB → 20 MB; notas do manifesto
   limitadas a 500 caracteres.
5. **Pending install**: caminho guardado sem expiração/hash.
   Agora expira em 10 min, precisa estar em `cache/updates`
   e re-verifica identidade antes de reabrir o instalador.
6. **Cleartext/redirects**: `networkSecurityConfig` não sabe
   expressar "só IPs privados" (sem CIDR), então o cleartext
   continua permitido p/ a TV na LAN — mas **redirects
   desligados** em todas as conexões (Samsung, Lounge, TMDB,
   miniaturas, novidades): aparelho falso não redireciona o
   celular p/ outro endereço. IP manual só aceita rede de
   casa (RFC1918/link-local/CGNAT).
7. **Diagnóstico**: redação ampliada (`api_key`, JSON
   `"token":"…"`, `loungeToken`, MAC), crash sanitizado,
   IP/MAC mascarados no cabeçalho, clipboard marcado
   sensível (API 33+) p/ diagnóstico e título copiado.
8. **Segredos em repouso**: token/TMDB cifrados (AES-GCM,
   chave no Android Keystore; defesa em profundidade),
   campo TMDB vira senha, migração de prefs roda **uma vez**
   (não ressuscita token apagado) e existe **Esquecer
   TV/Chromecast** (apaga pareamento/pin).

### Baixo/documentado
- Superfície exportada mínima (só MainActivity launcher;
  receivers/provider não exportados; PendingIntents
  imutáveis) — já estava certo.
- Permissões justificadas por função; microfone pedido no
  uso. Reconhecimento de voz pode usar serviço do Google
  (sem `EXTRA_PREFER_OFFLINE` p/ não piorar o pt-BR).
- **Inerente aos protocolos** (não é bug do app): REST
  Samsung 8001 e Cast v2 não têm autenticação — qualquer
  aparelho na mesma rede controla TV/Chromecast; WoL idem.
  Mitigação: Wi-Fi forte, rede de visitas/IoT separada.
- Chave TMDB vai como `?api_key=` (padrão TMDB v3; chave de
  baixo valor, nunca registrada no diagnóstico).

## Lógica — correções aplicadas

- **Rolagem** (bug do Bruno): posição + âncora + linhas
  horizontais preservadas por tela entre re-renderizações;
  só trocar de seção pela barra inferior volta ao topo;
  rolagem explícita (resultados do YouTube) continua vencendo.
- **Cast**: comando durante queda de socket entra em fila
  curta (≤20, 30 s) e é reenviado **uma vez** ao reconectar;
  sem crash (evidência real: abort/broken pipe + reconexão).
- **Diagnóstico** não inicia mais um segundo relógio da barra
  de progresso (ticker duplicado removido).
- **Rotas de busca**: variante que deu `ActivityNotFound` ou
  "Não buscou" é pulada naquela versão do app do serviço;
  ordem começa pela rota https com pacote (a que abre no
  aparelho do Bruno).
- Propaganda: mute ainda não confirmado pelo receiver não é
  confundido com desmudo do Bruno (não fica mudo preso);
  sair do app durante anúncio restaura o som; ticker único
  e só em primeiro plano; cliente Cast sincronizado e sem
  ressuscitar após fechar; heartbeat por geração de conexão.
- Voz cancela ao sair do app; busca do YouTube com geração
  (resultado velho não toca por cima); lembretes reagendam
  ao abrir e antecedência maior que o tempo é recusada.
- Lembrete editado substitui o mesmo id (não duplica);
  sleep/novidades reagendam no boot; novidades sem chave
  TMDB não avisam (sem spam do catálogo fixo).

## Deep links de busca — pesquisa e limite honesto

Pesquisa (15/12/2026): **nenhum** dos três serviços documenta
deep link oficial de *busca* com consulta preenchida.
Netflix documenta app links de título (`/title/`, `/watch/`);
`/search/` existe como caminho, comportamento da consulta não
documentado. Prime Video: `app.primevideo.com` abre o app,
parâmetro de busca não documentado. Max: `play.max.com` é o
link atual; consulta não documentada. No aparelho do Bruno a
rota https com pacote abre o campo de busca mas o serviço
ignora a consulta — limitação conhecida do Android/serviços,
sem automação de acessibilidade (não fazemos). Fallback:
título copiado + orientação ao voltar ("segure no campo e
cole"), **Tentar outro caminho / Esse funcionou / Não buscou**
com aprendizado por versão do app. Link direto de título só
quando o TMDB entregar URL do provedor (não inventamos IDs).

## Roadmap priorizado

1. Bruno criar repo GitHub (só `update.json` + Release) e
   ativar atualização ao vivo; guardar backup cifrado da chave.
2. Extrair telas do `MainActivity` (Assistir/Perfil/
   Configurações) p/ classes próprias, sem mudar comportamento.
3. Chave TMDB do Bruno p/ catálogo/novidades reais.
4. Confirmar no aparelho: pin TOFU (TV ligada), anúncio de
   propaganda durante anúncio real, retomada Samsung.
5. Widget/tile, player local + podcasts, perfis da família
   (sugestões ainda não escolhidas).
