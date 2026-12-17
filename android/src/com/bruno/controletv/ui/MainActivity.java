package com.bruno.controletv.ui;

import com.bruno.controletv.ads.AdGuard;
import com.bruno.controletv.catalog.Catalog;
import com.bruno.controletv.catalog.ContinueWatching;
import com.bruno.controletv.catalog.ContentSearch;
import com.bruno.controletv.catalog.Favorites;
import com.bruno.controletv.catalog.PlaybackQueue;
import com.bruno.controletv.catalog.TvPlus;
import com.bruno.controletv.catalog.YouTubePlay;
import com.bruno.controletv.data.App;
import com.bruno.controletv.data.Diag;
import com.bruno.controletv.data.NetUtil;
import com.bruno.controletv.data.PrefsMigration;
import com.bruno.controletv.data.ReminderScheduler;
import com.bruno.controletv.data.Reminders;
import com.bruno.controletv.data.SecretStore;
import com.bruno.controletv.data.SleepReceiver;
import com.bruno.controletv.devices.Scanner;
import com.bruno.controletv.devices.cast.CastProtocol;
import com.bruno.controletv.devices.cast.ChromecastClient;
import com.bruno.controletv.devices.cast.PlaybackProgress;
import com.bruno.controletv.devices.samsung.DlnaClient;
import com.bruno.controletv.devices.samsung.OptimizeTv;
import com.bruno.controletv.devices.samsung.OrganizeTv;
import com.bruno.controletv.devices.samsung.Pairing;
import com.bruno.controletv.devices.samsung.SamsungProtocol;
import com.bruno.controletv.devices.samsung.TvNowPlaying;
import com.bruno.controletv.devices.samsung.TvApps;
import com.bruno.controletv.devices.samsung.WsClient;
import com.bruno.controletv.domain.AppInfo;
import com.bruno.controletv.domain.AutoDiscovery;
import com.bruno.controletv.domain.AppVersion;
import com.bruno.controletv.domain.DeviceSummary;
import com.bruno.controletv.domain.Format;
import com.bruno.controletv.domain.Cinema;
import com.bruno.controletv.domain.DeviceContext;
import com.bruno.controletv.domain.DeviceHome;
import com.bruno.controletv.domain.ContextUi;
import com.bruno.controletv.domain.UsageHistory;
import com.bruno.controletv.domain.Routines;
import com.bruno.controletv.data.RoutineScheduler;
import com.bruno.controletv.domain.DeviceList;
import com.bruno.controletv.domain.LaunchQueue;
import com.bruno.controletv.domain.ReconnectPolicy;
import com.bruno.controletv.domain.PhoneApps;
import com.bruno.controletv.domain.RetryPolicy;
import com.bruno.controletv.domain.Settings;
import com.bruno.controletv.domain.UserName;
import com.bruno.controletv.profile.DeclaredPrefs;
import com.bruno.controletv.profile.NewsReceiver;
import com.bruno.controletv.profile.ProfileNews;
import com.bruno.controletv.profile.Profile;
import com.bruno.controletv.profile.Recommender;
import com.bruno.controletv.profile.VideoHistory;
import com.bruno.controletv.theme.Theme;
import com.bruno.controletv.update.UpdateClient;
import com.bruno.controletv.update.UpdateInstaller;
import com.bruno.controletv.update.UpdateManifest;
import com.bruno.controletv.update.UpdatePolicy;
import com.bruno.controletv.update.UpdateText;
import com.bruno.controletv.voice.VoiceCommands;
import com.bruno.controletv.voice.VoiceErrorText;
import com.bruno.controletv.voice.VoiceUiState;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import android.os.Vibrator;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Coordenadora de UI (v3.0): quatro seções — Início, Assistir,
 * Controle e Configurações (simples por padrão; avançado atrás
 * de interruptor). A lógica mora nos pacotes irmãos (domain,
 * data, devices, voice, catalog, profile, ads, theme); aqui só
 * telas, estado de sessão e ligação com os aparelhos. Mapa
 * completo em ARCHITECTURE.md na raiz do projeto.
 *
 * Histórico resumido das versões que moldaram esta tela:
 *
 * v1.1 — correções do crash "fecha ao executar qualquer comando":
 * o comando não faz mais I/O de rede na thread da UI (era
 * NetworkOnMainThreadException escapando do catch), todo handler é
 * blindado com try/catch que vira mensagem de status, "conectado" só
 * depois do pareamento confirmado pela TV, watchdog de pareamento,
 * reconexão automática limitada com backoff, caminho reserva ws/8001
 * e tela de Diagnóstico compartilhável.
 *
 * v1.2 — mapeamento dos apps instalados na TV ("📱 Apps da TV"):
 * pede a lista completa pelo WebSocket pareado
 * (ed.installedApp.get); se o firmware bloquear/ignorar, sonda um
 * catálogo de appIds conhecidos via REST e rotula como parcial.
 * Tocar num app abre ele; a lista pode ser compartilhada.
 *
 * v1.3 — "🧩 Gerenciar apps": instalar app da loja oficial pelo appId
 * via PUT /api/v2/applications/<id> (rest_app_install da samsungtvws;
 * experimental, nem todo firmware aceita), abrir a tela Apps da TV
 * (KEY_APP_LIST), digitar texto na busca da TV (SendInputString) e
 * desinstalar app baixado do jeito que a Samsung permite: navegar até
 * o app e segurar o OK (Press/Release) para abrir o menu Excluir.
 * Não existe API de desinstalar nem remoção de app pré-instalado.
 *
 * v1.4 — correções do teste real da v1.3 (abrir/fechar apps funcionam
 * muito bem; instalar/buscar/desinstalar não funcionaram para o Bruno):
 * catálogo de instalação só com códigos justificados e conferência da
 * instalação depois do PUT; três rotas rotuladas para abrir a loja na
 * TV (Início oficial, KEY_APP_LIST, KEY_CONTENTS) + busca direta
 * (KEY_SEARCH) para o teste dizer qual funciona; passo a passo
 * numerado de buscar/desinstalar; atalhos com IDs confirmados
 * (Prime/HBO Max); lista completa bloqueada é lembrada por TV e
 * pulada; conferência de fechamento repete até 3×; abrir app é
 * serializado com uma repetição automática se a TV estiver ocupada.
 *
 * v1.5 — pelo teste real da v1.4: o PUT de instalar ABRE A PÁGINA do
 * app na TV (o Bruno viu a página do Disney+ só exibindo), não instala
 * sozinho — a confirmação (Instalar + OK) é na TV, e baixar app novo
 * pode exigir conta Samsung logada nela. Disney+/Spotify: PUT 200;
 * Globoplay: 404 2×, saiu da lista de instalar. Agora: fila de
 * instalação (vários toques enfileiram, um por vez), setas + OK grande
 * + Voltar no cartão de instalar para confirmar sem trocar de tela,
 * conferência curta (~20s) e instalações pendentes persistidas para
 * reconferir depois, e autorrelato "apareceu/não apareceu" das rotas
 * da loja e do texto digitado, registrado no Diagnóstico.
 */
public class MainActivity extends Activity {
    // Design system v2.5 (pedido do Bruno: "mais tecnológico,
    // parecido com o Google, simples, intuitivo, robusto"),
    // evoluído na v2.6 pelo retorno dele ("gostei do layout, mas
    // gostaria de um tema mais escuro ou escolher automaticamente
    // ou manualmente entre light e dark... visual muito
    // arredondado, quero um pouco mais quadrado com efeito 3D"):
    // tema Claro/Escuro/Automático (Theme.java, padrão automático
    // seguindo o Android, seletor em Configurações
    // Início), cantos menores (cartão 12dp, botão 10dp, chip 8dp)
    // e botões/cartões táteis 3D (degradê claro no topo, borda
    // inferior escura, pressionado afunda). As cores abaixo são a
    // paleta ATUAL (começa clara; applyTheme troca pelos valores
    // do tema escolhido antes de montar qualquer tela).
    private int BG = Theme.light().bg;
    private int CARD = Theme.light().card;
    private int BTN = Theme.light().btn;
    private int BORDER = Theme.light().border;
    private int TXT = Theme.light().txt;
    private int MUT = Theme.light().mut;
    private int ACC = Theme.light().acc;
    private int ON_ACC = Theme.light().onAcc;
    private int OK = Theme.light().ok;
    private int ON_OK = Theme.light().onOk;
    private int WARN = Theme.light().warn;
    private int BAD = Theme.light().bad;
    private int POWER_BG = Theme.light().powerBg;
    private int G_BLUE = Theme.light().gBlue;
    private int G_RED = Theme.light().gRed;
    private int G_YELLOW = Theme.light().gYellow;
    private int G_GREEN = Theme.light().gGreen;
    private int TONAL_GREEN = Theme.light().tonalGreen;
    private int TONAL_YELLOW = Theme.light().tonalYellow;
    private int INPUT_BG = Theme.light().inputBg;
    private int TRACK_BG = Theme.light().trackBg;
    // v2.6: modo de tema guardado + escuro efetivo + redesenho
    // por troca de tema (sem os efeitos colaterais de navegar:
    // não desconecta a TV, não registra evento de perfil).
    private String themeMode = Theme.DEFAULT_MODE;
    // v3.0: modo simples (padrão) x configurações avançadas.
    private boolean advancedSettings;
    private String userName = "";
    private boolean darkTheme;
    private boolean themeRerender;
    private Runnable currentRenderer;
    // v3.2.1: posição de rolagem por tela — redesenho (toque,
    // interruptor, atualização assíncrona) não volta pro topo;
    // só troca de seção pela navegação inferior e rolagem
    // explícita (resultados/atalhos) movem a tela.
    private final ScrollState scrollState = new ScrollState();
    private ScrollView currentScrollView;
    private String currentScreenKey;
    private int scrollRestoreGen;
    private String pendingTopSection;
    // v3.4: última largura/fonte do grid — rotação ou fonte
    // grande redesenha a tela com as colunas recalculadas.
    private int lastLayoutWidthDp = -1;
    private float lastLayoutFontScale = -1f;
    private static final long PAIRING_WATCHDOG_MS = 60_000;
    private static final int MAX_DEVICE_CARDS = 30;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private boolean destroyed;

    // Estado da TV escolhida
    private String tvIp;
    private String tvMac;
    private String tvModel;
    private boolean tvIdentified; // veio do scanner/salva (pode persistir já)

    // Estado da conexão
    private WsClient ws;
    private int wsGeneration;          // invalida callbacks de conexões velhas
    private boolean wsOpened;          // handshake 101 feito
    private boolean wsPaired;          // ms.channel.connect recebido
    private boolean wsConnecting;      // tentando conectar/parear
    private boolean triedPlainFallback;
    private int autoRetryAttempt;
    private Runnable pendingAutoRetry;
    private Runnable pairingWatchdog;

    private TextView statusView;
    private Button reconnectBtn;
    private String lastStatus = "";
    private int lastStatusColor = MUT;
    private boolean onRemoteScreen;
    private boolean onDiagScreen;
    private boolean onAppsScreen;
    private boolean onManageScreen;
    private String diagReturn = "inicio"; // inicio | configuracoes | remote | apps | manage
    private TextView manageStatusView;
    private String lastManageStatus = "";
    private int lastManageStatusColor = MUT;
    private boolean holdingOk;
    private volatile boolean imeOpen; // teclado da TV (imeStart/imeEnd)
    // v3.11.0 mouse: acumulador/throttle/resumo de diagnóstico
    private double mouseAccX, mouseAccY;
    private long mouseLastSentMs;
    private int mouseMovesSent;
    private volatile boolean tvTouchEnabled;

    // Estado da tela de apps (v1.2)
    private List<TvApps.TvApp> tvApps = new ArrayList<>();
    private boolean tvAppsFullList;        // true = lista completa da TV
    private boolean appsLoading;
    private int appsRequestGen;            // invalida pedidos velhos
    private Runnable appsTimeout;
    private TextView appsStatusView;
    private TextView appsCountView;
    private LinearLayout appsListView;
    private EditText appsSearchView;
    private Button appsRefreshBtn;
    private String lastAppsStatus = "";
    private int lastAppsStatusColor = MUT;
    private long lastVolumeKeyAt;
    // v3.10.1: abrir/buscar serializados em fila (antes o 2º
    // pedido era ignorado — diagnóstico real: HBO ignorado
    // porque um abrir estava em andamento). Agora entra na
    // fila, executa em ordem e a tela avisa a posição.
    private final LaunchQueue<Runnable> launchQueue =
            new LaunchQueue<>();
    // v3.10.1: reconexão do Chromecast com backoff e sem loop
    // p/ aparelho não selecionado (spam EHOSTUNREACH no
    // diagnóstico real, mesmo com a TV selecionada).
    private final ReconnectPolicy.Gate castReconnect =
            new ReconnectPolicy.Gate();
    private String castReconnectIp;
    // v1.5: fila de instalação (vários toques enfileiram) + pendentes
    private final TvApps.InstallQueue installQueue = new TvApps.InstallQueue();
    private boolean installWorkerRunning;
    private TextView queueStatusView;
    private String lastStoreRoute = "";

    // v1.7: Chromecast clássico + navegação por seções
    private String castIp;
    private String castName;
    private ChromecastClient castClient;
    private boolean onCastScreen;
    private boolean onAssistirScreen;
    private boolean onHomeScreen;
    private ScrollView homeScrollView;
    private TextView homeStatusView;
    private String lastHomeStatus = "";
    private int lastHomeStatusColor;
    private boolean onSettingsScreen;
    private String currentSection = "inicio";
    private TextView castStatusView;
    private TextView castNowView;
    // v1.8: aparelho selecionado (alvo da voz sem citar aparelho) e
    // volume do Chromecast com slider/%/limites.
    private boolean castSelected;
    // v2.5: modo Automático (o que identificar primeiro na rede)
    // ao lado de Samsung/Chromecast; castSelected guarda o último
    // aparelho efetivo. Catálogo/perfil abaixo.
    private boolean autoMode = true;
    private Catalog.Device lastAutoChoice = Catalog.Device.NONE;
    private long lastAutoAtMs;
    private String catalogFilter = ""; // "" = todos
    private LinearLayout catalogView;
    private String catalogStatus = "";
    private int profilePeriodDays = 30;
    private TextView castVolumeLabel;
    private SeekBar castVolumeBar;
    private Button castVolumeMinusBtn;
    private Button castVolumePlusBtn;
    private boolean castVolumeDragging;
    // v2.4: barra de progresso do Chromecast (qualquer receiver:
    // YouTube nosso ou Netflix/HBO/Prime transmitidos do celular).
    private TextView castProgressTitle;
    private TextView castProgressTime;
    private TextView castProgressNote;
    private SeekBar castProgressBar;
    private Button castPauseBtn;
    private Button castResumeBtn;
    private Button castStopBtn;
    // v3.1: fila de reprodução (Assistir) + avanço automático.
    private java.util.List<YouTubePlay.VideoResult> ytQueue =
            new ArrayList<>();
    private java.util.List<Favorites.Item> favorites =
            new ArrayList<>();
    private LinearLayout favoritesView;
    private LinearLayout queueView;
    private boolean queueWasPlaying;
    private double queueLastPosition = -1;
    private double queueLastDuration = -1;
    private long queueAdvanceCooldownUntil;
    private boolean castProgressDragging;
    private double castProgressPreview = -1;
    private long lastCastPollAt;
    private String lastCastStatus = "";
    private int lastCastStatusColor = MUT;
    private TextView assistirStatusView;
    private String lastAssistirStatus = "";
    private int lastAssistirStatusColor = MUT;
    // v1.9: lista de vídeos compartilhada (Assistir + Chromecast),
    // histórico e miniaturas.
    private boolean ytTargetCast;   // último alvo: true=Chromecast
    private String ytPlayingId;     // vídeo tocando agora (destaque)
    private LinearLayout assistirYtListView;
    private LinearLayout castYtListView;
    private LinearLayout assistirHistoryView;
    private EditText assistirYtInput;
    private java.util.List<VideoHistory.Entry> videoHistory =
            new ArrayList<>();
    private java.util.List<String> recentSearches = new ArrayList<>();
    // v2.6: "Minhas buscas no YouTube" (todas visíveis, com
    // data/aparelho/resultados/escolhido) + estado da lista
    // sempre visível no topo do Assistir.
    private java.util.List<VideoHistory.SearchRecord> ytSearchRecords =
            new ArrayList<>();
    private String ytSearchState = ""; // ""|procurando|erro
    private String ytSearchError = "";
    private ScrollView assistirScrollView;
    private View assistirYtCardView;
    private View assistirCatalogView;
    private View assistirHistoryCardView;
    private boolean ytScrollPending;
    // v2.6: propagandas no Chromecast (campo explícito).
    private boolean adAutoMute = true;
    private boolean adAutoSkip = true;
    // v3.4.1: tentar acelerar propaganda 10x. Automático só
    // quando o receptor anuncia o anúncio; manual sempre.
    private boolean adAutoSpeed = true;
    // v3.5.0: detectar propaganda pela duração curta (o
    // YouTube do Bruno não anuncia breakStatus; o segmento de
    // 6s sem seek após vídeo longo é a assinatura).
    private boolean adHeuristic = true;
    private final AdGuard.HeuristicDetector adDetector =
            new AdGuard.HeuristicDetector();
    private Button adNotAdBtn;
    private final AdGuard.RateMachine adRate =
            new AdGuard.RateMachine();
    private Button adSpeedBtn;
    private String lastAdRateDiagKey = "";
    private final AdGuard.Machine adMachine = new AdGuard.Machine();
    private final AdGuard.Watcher adWatcher = new AdGuard.Watcher();
    private boolean appForeground = true;
    private TextView adStatusView;
    private Button adSkipBtn;
    private String lastAdDiagKey = "";
    private final android.util.LruCache<String, Bitmap> thumbCache =
            new android.util.LruCache<String, Bitmap>(4 * 1024 * 1024) {
                @Override protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };
    private final java.util.concurrent.ExecutorService thumbPool =
            java.util.concurrent.Executors.newFixedThreadPool(4,
                    runnable -> {
                        Thread t = new Thread(runnable, "yt-thumb");
                        t.setDaemon(true);
                        return t;
                    });
    // v1.9: TV Samsung que não respondeu (desligada/standby sem rede)
    private boolean tvUnreachable;
    private LinearLayout tvUnreachableCard;
    private LinearLayout appsWolRow;
    private Button scanNowBtn;
    // v1.9: aplicativos de streaming do celular detectados
    private java.util.List<PhoneApps.PhoneApp> installedPhoneApps;
    // v2.1: busca de filme/série + versionamento
    private java.util.List<ContentSearch.Recent> contentRecents =
            new ArrayList<>();
    private String contentService = "HBO Max";
    private String contentTitleDraft = "";
    // v2.3: última busca de filme/série no celular, para ciclar
    // as rotas ("Tentar outro caminho") e marcar a que funcionou.
    private String lastContentTitle = "";
    private String lastContentService = "";
    private String lastContentVariant = "";
    private int lastContentVariantIndex = -1;
    private boolean contentSearchDirty;
    // v2.3: sinal visual de escuta de voz (overlay "Ouvindo...")
    private VoiceUiState.State voiceUi = VoiceUiState.idle();
    private FrameLayout voiceOverlay;
    private View voiceOverlaySheet;
    private ListeningOrbView voiceOverlayOrb;
    private TextView voiceOverlayTitle;
    private TextView voiceOverlayDetail;
    // v3.1: identificação de aparelhos no Início (primeiro
    // identificado vira destaque; os dois = seletor grande).
    private LinearLayout homeHeroView;
    private LinearLayout homeHubView;
    private int homeProbeGen;
    private boolean homeSearching;
    private Boolean homeTvAvailable;
    private Boolean homeCastAvailable;
    private DeviceHome.Device homeFirstIdentified =
            DeviceHome.Device.NONE;
    private DeviceHome.Device homeRememberedChoice =
            DeviceHome.Device.NONE;
    private String homeRenderKey;
    private long homeLastChangeMs;
    private boolean homeLiveScheduled;
    // v3.7.0: busca automática de aparelhos no Início +
    // um único botão "Buscar aparelhos" para forçar.
    private boolean autoSearchHome = true;
    private Button homeSearchBtn;
    private TextView homeSearchStatusView;
    private boolean homeSearchActive;
    private int homeSearchGen;
    private long homeSearchStartMs;
    private long lastHomeSearchStartMs;
    private boolean homeSearchNoWifi;
    private boolean homeSearchTvDone;
    private boolean homeSearchCastWindowDone;
    private boolean homeFoundTvThisRound;
    private boolean homeFoundCastThisRound;
    private final java.util.List<String> homeFoundLabels =
            new ArrayList<>();
    private final java.util.Set<String> homeFoundKeys =
            new java.util.HashSet<>();
    private int homeFoundTvCount;
    private int homeFoundCastCount;
    // v3.8.0: lista de aparelhos do Início — registro de
    // várias TVs/Chromecasts salvos, o usuário seleciona.
    private java.util.List<DeviceList.Entry> deviceRegistry =
            new ArrayList<>();
    private String selectedDeviceId;
    private final java.util.Set<String> homeAvailableIds =
            new java.util.HashSet<>();
    private final java.util.Set<String> homeUnavailableIds =
            new java.util.HashSet<>();
    private final java.util.Set<String> homeFoundIdsThisRound =
            new java.util.HashSet<>();
    private long lastManualHomeChoiceMs;
    private long lastHomeLightProbeMs;
    // v3.1: atualização automática (manifesto + download +
    // SHA-256 + instalador oficial).
    private UpdateManifest knownUpdate;
    private boolean updateChecking;
    private boolean updateDownloading;
    private final java.util.concurrent.atomic.AtomicBoolean
            updateCancelled =
            new java.util.concurrent.atomic.AtomicBoolean();
    private TextView updateStatusView;
    private String lastUpdateStatus = "";
    private int lastUpdateStatusColor;
    private int voiceSession;
    private long voiceTick;
    private boolean voiceAnimating;
    private final java.util.Map<String, String> installedPhonePackages =
            new java.util.HashMap<>();
    private boolean castDiscoveryForHome;
    private android.net.nsd.NsdManager nsdManager;
    private android.net.nsd.NsdManager.DiscoveryListener nsdListener;
    private android.net.wifi.WifiManager.MulticastLock multicastLock;
    private final java.util.Set<String> castFoundIps =
            new java.util.HashSet<>();
    private LinearLayout castResultsView;
    private TextView castScanStatusView;
    // v3.3: continuar assistindo + cinema/sleep.
    private java.util.List<ContinueWatching.Item> continueItems =
            new ArrayList<>();
    private long lastContinueSaveMs;
    private volatile int ytSearchGen;
    private int sleepMinutesChoice = 30;
    private TextView sleepStatusView;
    private String pendingCatalogTitle;
    private String pendingCatalogService;
    // v3.9.0: "Tocando na TV" Samsung (Controle) + pareamento
    // permanente. Estado conhecido, nunca inventado: aplicativo
    // detectado via REST visible/running; posição só via DLNA.
    private TvNowPlaying.Detection tvDetection;
    private TvNowPlaying.PlayState tvPlayState =
            TvNowPlaying.PlayState.UNKNOWN;
    private TvNowPlaying.PositionSource tvPositionSource =
            TvNowPlaying.PositionSource.NONE;
    private double tvPositionSec = -1;
    private double tvDurationSec = -1;
    private long tvPositionAtMs;
    private String tvLastCommand;
    private long tvNowPlayingProbeAtMs;
    private boolean tvNowPlayingProbing;
    private boolean tvNowPlayingTickerStarted;
    private TextView tvNowPlayingTitle;
    private TextView tvNowPlayingNote;
    private TextView tvNowPlayingTime;
    private SeekBar tvNowPlayingBar;
    private ProgressBar tvNowPlayingIndeterminate;
    private Button tvToggleBtn;
    private boolean tvBarDragging;
    private String dlnaControlUrl;
    private String dlnaControlIp;
    private long dlnaCheckedAtMs;
    private TextView homeNowPlayingView;
    // Pareamento: fonte do token e desfecho da última conexão
    // (diagnóstico sem expor o token).
    private String lastTokenSource = "nenhum";
    private String lastPairingOutcome = "ainda não conectou";
    private boolean pairingRetriedWithoutToken;
    // v3.9.0: Organizar minha TV (fila guiada).
    private OrganizeTv.Queue organizeQueue;
    private boolean organizePolling;
    private String lastOrganizeStatus = "";
    private boolean tvPlusShowAll;
    private String tvPlusQuery = "";
    private int lastOrganizeStatusColor = MUT;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // v3.1.1: recuperar qualquer preferência legada ANTES
        // de ler qualquer coisa (onboarding inclusive).
        PrefsMigration.migrate(this);
        prefs = getSharedPreferences(
                PrefsMigration.CURRENT, MODE_PRIVATE);
        themeMode = Theme.parseMode(prefs.getString("theme_mode", null));
        advancedSettings = prefs.getBoolean(
                Settings.KEY_ADVANCED, false);
        // v3.1: nome de quem usa (primeira vez pergunta;
        // instalação existente migra sem interromper).
        boolean hasPriorData = prefs.contains("tv_ip")
                || prefs.contains("cast_ip")
                || !prefs.getString("yt_history", "").isEmpty()
                || !prefs.getString("profile_events", "")
                        .isEmpty()
                || prefs.contains("theme_mode");
        boolean onboardingDone = prefs.getBoolean(
                UserName.KEY_ONBOARDING_DONE, false);
        userName = UserName.effectiveName(
                prefs.getString(UserName.KEY_NAME, ""),
                onboardingDone, hasPriorData);
        if (!userName.isEmpty()
                && prefs.getString(UserName.KEY_NAME, "")
                        .isEmpty()) {
            prefs.edit().putString(UserName.KEY_NAME, userName)
                    .putBoolean(UserName.KEY_ONBOARDING_DONE,
                            true).apply();
            Diag.log("app", "nome migrado da instalação "
                    + "existente");
        }
        boolean needsOnboarding = UserName.shouldOnboard(
                prefs.getString(UserName.KEY_NAME, ""),
                onboardingDone, hasPriorData);
        applyThemePalette(Theme.resolveDark(themeMode, systemNight()));
        applyWindowBars();
        tvIp = prefs.getString("tv_ip", null);
        tvMac = prefs.getString("tv_mac", null);
        tvModel = prefs.getString("tv_model", null);
        castIp = prefs.getString("cast_ip", null);
        castName = prefs.getString("cast_name", null);
        castSelected = prefs.getBoolean("cast_selected", false)
                && castIp != null;
        videoHistory = VideoHistory.decode(
                prefs.getString("yt_history", ""));
        recentSearches = VideoHistory.decodeSearches(
                prefs.getString("yt_searches", ""));
        contentRecents = ContentSearch.decodeRecent(
                prefs.getString("content_recents", ""));
        contentService = prefs.getString("content_service", "HBO Max");
        ytQueue = PlaybackQueue.decode(
                prefs.getString(PlaybackQueue.KEY, ""));
        favorites = Favorites.decode(
                prefs.getString(Favorites.KEY, ""));
        continueItems = ContinueWatching.decode(
                prefs.getString(ContinueWatching.KEY, ""));
        autoMode = prefs.getBoolean("auto_mode", true);
        homeRememberedChoice = DeviceHome.parseChoice(
                prefs.getString(DeviceHome.KEY_CHOICE, ""));
        autoSearchHome = prefs.getBoolean(
                AutoDiscovery.KEY_AUTO_SEARCH, true);
        // v3.8.0: registro de aparelhos (várias TVs/
        // Chromecasts); primeira vez semeia do cadastro
        // antigo sem perda e guarda a seleção.
        loadDeviceRegistry();
        lastUpdateStatusColor = MUT;
        lastHomeStatusColor = MUT;
        adAutoMute = prefs.getBoolean("ad_auto_mute", true);
        adAutoSkip = prefs.getBoolean("ad_auto_skip", true);
        adAutoSpeed = prefs.getBoolean("ad_auto_speed", true);
        adHeuristic = prefs.getBoolean("ad_heuristic_duration",
                true);
        // v2.6: restaura a última lista do YouTube (ela sumia ao
        // fechar/recriar) e semeia "Minhas buscas" do histórico
        // antigo + eventos de perfil do YouTube.
        VideoHistory.ResultsState ytState =
                VideoHistory.decodeResults(
                        prefs.getString("yt_last_results", ""));
        lastYtQuery = ytState.query;
        ytPlayingId = ytState.playingVideoId.isEmpty()
                ? null : ytState.playingVideoId;
        lastYtResults = ytState.results;
        lastYtIndex = Math.max(0, ytState.playingIndex());
        ytSearchRecords = VideoHistory.decodeSearchRecords(
                prefs.getString("yt_search_records", ""));
        ytSearchRecords = VideoHistory.seedSearchRecords(
                ytSearchRecords, videoHistory, recentSearches,
                VideoHistory.MAX_SEARCH_RECORDS);
        seedYtSearchesFromProfile();
        seedProfileFromHistory();
        Diag.log("app", "abriu " + AppVersion.label() + " em " + Build.MANUFACTURER + " " + Build.MODEL
                + ", Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"
                + ", TV salva=" + tvIp + ", Chromecast salvo=" + castIp);
        startCastProgressTicker();
        // v3.3: novidades do perfil (~diária, inexata).
        NewsReceiver.schedule(this);
        // v3.3: force-stop/revogação de alarme não mata
        // lembrete em silêncio — reagenda ao abrir.
        ReminderScheduler.rescheduleAll(this);
        RoutineScheduler.rescheduleAll(this);
        if (getIntent() != null) {
            pendingCatalogTitle = getIntent().getStringExtra(
                    "open_catalog_title");
            pendingCatalogService = getIntent().getStringExtra(
                    "open_catalog_service");
        }
        String crash = App.readCrashReport(this);
        if (crash != null) Diag.log("app", "há relatório de falha da sessão anterior");
        if (needsOnboarding) {
            showWelcomeScreen();
        } else if (getIntent() != null
                && getIntent().getBooleanExtra("open_reminders", false)
                && tvIp != null) {
            showRemindersScreen();
        } else {
            showHomeScreen();
        }
        // v3.1: atualização automática ao abrir (12h, silenciosa
        // se não houver nada ou se falhar).
        maybeAutoCheckUpdate();
        // v3.12: rotina agendada (notificação Executar) e
        // rotina ao abrir o app.
        long routineId = getIntent() != null
                ? getIntent().getLongExtra(
                        RoutineScheduler.EXTRA_ROUTINE_ID, -1)
                : -1;
        boolean ranRoutine = false;
        for (Routines.Routine routine : loadRoutines()) {
            if (routine.id == routineId && routine.enabled) {
                executeRoutine(routine, msg -> toast(msg));
                ranRoutine = true;
            }
        }
        if (!ranRoutine && !needsOnboarding) {
            for (Routines.Routine routine : loadRoutines()) {
                if (routine.onOpen && routine.enabled
                        && routine.visibleIn(
                                routineContext())) {
                    executeRoutine(routine,
                            msg -> toast(msg));
                    break;
                }
            }
        }
        // v3.3: toque na notificação de novidade abre o título.
        if (pendingCatalogTitle != null
                && !pendingCatalogTitle.isEmpty()
                && !needsOnboarding) {
            Catalog.Title title = new Catalog.Title();
            title.name = pendingCatalogTitle;
            if (pendingCatalogService != null
                    && !pendingCatalogService.isEmpty()) {
                title.services.add(pendingCatalogService);
            }
            pendingCatalogTitle = null;
            ui.postDelayed(() -> {
                if (!destroyed) {
                    showCatalogDetail(title, currentSink());
                }
            }, 600);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Vigia de propaganda para em segundo plano (limite do
        // Android); volta a vigiar ao reabrir o app.
        appForeground = false;
        // v3.7.0: busca de aparelhos para em segundo plano.
        cancelHomeDeviceSearch("app em segundo plano");
        adWatcher.stop();
        adDetector.reset(System.currentTimeMillis());
        if (castClient != null) {
            castClient.setHeuristicAdActive(false);
        }
        // v3.4.1: sair do app nunca deixa o vídeo acelerado.
        restoreAdRateIfNeeded();
        // v3.3: sair durante propaganda não deixa mudo preso;
        // escuta de voz não continua em segundo plano.
        restoreAdMuteIfNeeded();
        voiceSession++;
        destroyRecognizer();
    }

    private void restoreAdRateIfNeeded() {
        try {
            if (adRate.stop()
                    == AdGuard.RateMachine.Decision.SEND_NORMAL) {
                Diag.log("propaganda", "velocidade: restaurando "
                        + "1.0x (saindo do app)");
                ChromecastClient client = castClient;
                if (client != null && client.isConnected()) {
                    new Thread(() -> client.setPlaybackRate(1.0),
                            "ad-rate-restore").start();
                }
            }
        } catch (Throwable ignored) {}
    }

    private void restoreAdMuteIfNeeded() {
        try {
            if (adMachine.mutedByUs()
                    || prefs.getBoolean("ad_muted_by_us", false)) {
                prefs.edit().remove("ad_muted_by_us").apply();
                ChromecastClient client = castClient;
                if (client != null && client.isConnected()) {
                    new Thread(() -> client.setMuted(false),
                            "ad-unmute").start();
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        appForeground = true;
        // v3.7.0: voltou ao app com o Início aberto -> busca
        // automática de novo (debounce evita varrer à toa).
        if (onHomeScreen && !destroyed) {
            ui.postDelayed(() -> {
                if (onHomeScreen && appForeground && !destroyed
                        && !homeSearchActive) {
                    maybeStartHomeSearchOnEnter();
                }
            }, 400);
        }
        resumePendingInstallIfAllowed();
        updateSleepStatus();
        // v3.3: voltou do Netflix/Prime/HBO — orientação clara
        // se a busca não preencheu (limitação dos serviços).
        if (contentSearchDirty && !lastContentTitle.isEmpty()
                && !destroyed) {
            toast("Se a busca do " + lastContentService
                    + " não preencheu \"" + lastContentTitle
                    + "\": segure no campo de busca e cole "
                    + "(título copiado). Ou em Configurações "
                    + "→ Buscar filme/série: Tentar outro "
                    + "caminho / Esse funcionou.");
            contentSearchDirty = false;
        }
        // Voltou do Netflix/Prime/HBO: redesenha o Assistir para
        // mostrar "Tentar outro caminho / Esse funcionou" da
        // última busca (v2.3).
        if (contentSearchDirty && onSettingsScreen && !destroyed) {
            contentSearchDirty = false;
            try { showSettingsScreen(); }
            catch (Throwable e) {
                Diag.logError("ui", "redesenhar Configurações falhou", e);
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Automático segue o modo noturno do Android ao vivo
        // (uiMode está em configChanges no manifesto: sem
        // recriar a Activity nem derrubar TV/Chromecast).
        // v3.4: rotação/fonte grande também redesenham — o grid
        // recalcula colunas p/ a nova largura sem perder a
        // rolagem (ScrollState) nem a sessão dos aparelhos.
        boolean changed = false;
        if (Theme.AUTO.equals(themeMode)) {
            boolean dark = Theme.resolveDark(themeMode,
                    (newConfig.uiMode
                            & Configuration.UI_MODE_NIGHT_MASK)
                            == Configuration.UI_MODE_NIGHT_YES);
            if (dark != darkTheme) {
                applyThemePalette(dark);
                applyWindowBars();
                changed = true;
            }
        }
        int widthDp = newConfig.screenWidthDp;
        float font = newConfig.fontScale;
        if (widthDp != lastLayoutWidthDp
                || Math.abs(font - lastLayoutFontScale) > 0.01f) {
            lastLayoutWidthDp = widthDp;
            lastLayoutFontScale = font;
            changed = true;
        }
        if (changed) rerenderCurrentScreen();
    }

    @Override
    protected void onDestroy() {
        restoreAdMuteIfNeeded();
        voiceSession++;
        destroyRecognizer();
        destroyed = true;
        cancelPendingRetries();
        Scanner.cancel();
        stopCastDiscovery();
        if (castClient != null) {
            try { castClient.close(); } catch (Throwable ignored) {}
            castClient = null;
        }
        disconnectWs();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Posta na UI sem risco: atividade morta ou exceção não derrubam nada. */
    private void postUi(Runnable r) {
        if (destroyed) return;
        ui.post(() -> {
            if (destroyed) return;
            try { r.run(); }
            catch (Throwable e) { Diag.logError("ui", "callback de UI lançou", e); }
        });
    }

    // ------------------------------------------------------------------ UI base

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // -------------------------------- grid responsivo (v3.4)
    // Uma régua só (LayoutGrid): página enquadrada com teto de
    // conteúdo, cartão com padding único, colunas calculadas
    // pela largura útil e pela escala de fonte do sistema.

    /** Largura atual da tela em dp (retrato/paisagem/tablet). */
    private int screenWidthDp() {
        Configuration cfg = getResources().getConfiguration();
        if (cfg.screenWidthDp > 0) return cfg.screenWidthDp;
        return Math.round(getResources().getDisplayMetrics()
                .widthPixels
                / getResources().getDisplayMetrics().density);
    }

    private int screenHeightDp() {
        Configuration cfg = getResources().getConfiguration();
        if (cfg.screenHeightDp > 0) return cfg.screenHeightDp;
        return Math.round(getResources().getDisplayMetrics()
                .heightPixels
                / getResources().getDisplayMetrics().density);
    }

    /** Escala de fonte do Android (1,0 = padrão). */
    private float fontScale() {
        float scale = getResources().getConfiguration().fontScale;
        return scale > 0 ? scale : 1f;
    }

    /** Largura da coluna de conteúdo já enquadrada. */
    private int contentWidthDp() {
        return LayoutGrid.contentWidthDp(screenWidthDp());
    }

    /** Largura útil dentro de um cartão da página. */
    private int innerWidthDp() {
        return LayoutGrid.innerWidthDp(screenWidthDp());
    }

    // ------------------------------------------------ tema (v2.6)

    private boolean systemNight() {
        return (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Troca a paleta atual; cores de status guardadas acompanham. */
    private void applyThemePalette(boolean dark) {
        Theme.Palette old = Theme.palette(darkTheme);
        Theme.Palette pal = Theme.palette(dark);
        darkTheme = dark;
        BG = pal.bg; CARD = pal.card; BTN = pal.btn;
        BORDER = pal.border; TXT = pal.txt; MUT = pal.mut;
        ACC = pal.acc; ON_ACC = pal.onAcc;
        OK = pal.ok; ON_OK = pal.onOk;
        WARN = pal.warn; BAD = pal.bad; POWER_BG = pal.powerBg;
        G_BLUE = pal.gBlue; G_RED = pal.gRed;
        G_YELLOW = pal.gYellow; G_GREEN = pal.gGreen;
        TONAL_GREEN = pal.tonalGreen;
        TONAL_YELLOW = pal.tonalYellow;
        INPUT_BG = pal.inputBg; TRACK_BG = pal.trackBg;
        // Status guardados com a cor do tema anterior viram a
        // equivalente do novo (senão texto claro no fundo claro).
        lastStatusColor = remapColor(lastStatusColor, old, pal);
        lastManageStatusColor = remapColor(lastManageStatusColor,
                old, pal);
        lastAppsStatusColor = remapColor(lastAppsStatusColor,
                old, pal);
        lastCastStatusColor = remapColor(lastCastStatusColor,
                old, pal);
        lastAssistirStatusColor = remapColor(
                lastAssistirStatusColor, old, pal);
    }

    private int remapColor(int color, Theme.Palette old,
                           Theme.Palette pal) {
        if (color == old.mut) return pal.mut;
        if (color == old.txt) return pal.txt;
        if (color == old.acc) return pal.acc;
        if (color == old.ok) return pal.ok;
        if (color == old.warn) return pal.warn;
        if (color == old.bad) return pal.bad;
        return color;
    }

    /** Barras do sistema acompanham o tema (ícones legíveis). */
    private void applyWindowBars() {
        try {
            android.view.Window window = getWindow();
            window.setStatusBarColor(BG);
            window.setNavigationBarColor(CARD);
            int flags = window.getDecorView()
                    .getSystemUiVisibility();
            if (darkTheme) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            window.getDecorView().setSystemUiVisibility(flags);
        } catch (Throwable e) {
            Diag.logError("tema", "barras do sistema falharam", e);
        }
    }

    /**
     * Escolhe o tema (Claro/Escuro/Automático), guarda e aplica
     * na hora redesenhando a tela atual — sem recriar a Activity,
     * sem derrubar TV/Chromecast e sem perder estado.
     */
    private void setThemeMode(String mode) {
        themeMode = Theme.parseMode(mode);
        prefs.edit().putString("theme_mode", themeMode).apply();
        boolean dark = Theme.resolveDark(themeMode, systemNight());
        Diag.log("tema", "Bruno escolheu " + Theme.label(themeMode)
                + " (efetivo: " + (dark ? "escuro" : "claro") + ")");
        applyThemePalette(dark);
        applyWindowBars();
        rerenderCurrentScreen();
        toast("Tema: " + Theme.quickLabel(themeMode, darkTheme));
    }

    /** Redesenha a tela atual só p/ trocar o visual (v2.6). */
    private void rerenderCurrentScreen() {
        if (currentRenderer == null) return;
        themeRerender = true;
        try { currentRenderer.run(); }
        catch (Throwable e) {
            Diag.logError("tema", "redesenhar tela falhou", e);
        } finally {
            themeRerender = false;
        }
    }

    /** Cartão do seletor de tema (Configurações): Claro/Escuro/Automático. */
    private LinearLayout themeCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Tema"));
        card.addView(text("Claro, escuro ou automático seguindo "
                + "o modo noturno do Android. Aplica na hora e "
                + "fica guardado. Agora: "
                + Theme.quickLabel(themeMode, darkTheme) + ".",
                14, TXT, false));
        Button auto = button("🌗 Automático",
                Theme.AUTO.equals(themeMode) ? ACC : BTN);
        Button light = button("☀️ Claro",
                Theme.LIGHT.equals(themeMode) ? ACC : BTN);
        Button dark = button("🌙 Escuro",
                Theme.DARK.equals(themeMode) ? ACC : BTN);
        auto.setOnClickListener(v -> setThemeMode(Theme.AUTO));
        light.setOnClickListener(v -> setThemeMode(Theme.LIGHT));
        dark.setOnClickListener(v -> setThemeMode(Theme.DARK));
        LinearLayout row = buttonRow(auto, light, dark);
        row.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        card.addView(row);
        return card;
    }

    /** Botão rápido de tema do cabeçalho do Início (gira os 3). */
    // ------------------------------------- forma 3D tátil (v2.6)
    // Mais quadrado + efeito 3D: degradê com topo claro, contorno
    // de 1dp e borda inferior escura (a "altura" do botão);
    // pressionado afunda sobre a borda, desativado fica plano.

    private GradientDrawable faceDrawable(int base, int radiusDp,
            int strokeColor) {
        GradientDrawable face = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Theme.shade(base, darkTheme ? 0.10 : 0.06),
                        base,
                        Theme.shade(base, darkTheme ? -0.10 : -0.05)});
        face.setCornerRadius(dp(radiusDp));
        face.setStroke(Math.max(1, dp(1)), strokeColor);
        return face;
    }

    /**
     * Fundo tátil 3D com estados: normal elevado, pressionado
     * afundado (face desce e cobre a borda), desativado plano.
     */
    private Drawable tactileBg(int base, int radiusDp,
                               int strokeColor) {
        int edge = Theme.EDGE_DP;
        GradientDrawable edgeDrawable = new GradientDrawable();
        edgeDrawable.setColor(Theme.shade(base,
                darkTheme ? -0.45 : -0.28));
        edgeDrawable.setCornerRadius(dp(radiusDp));
        LayerDrawable normal = new LayerDrawable(new Drawable[]{
                edgeDrawable,
                faceDrawable(base, radiusDp, strokeColor)});
        normal.setLayerInset(0, 0, dp(edge), 0, 0);
        normal.setLayerInset(1, 0, 0, 0, dp(edge));
        LayerDrawable pressed = new LayerDrawable(new Drawable[]{
                faceDrawable(Theme.shade(base, -0.08), radiusDp,
                        strokeColor)});
        pressed.setLayerInset(0, 0, dp(edge), 0, 0);
        GradientDrawable disabled = new GradientDrawable();
        disabled.setColor(Theme.shade(base, darkTheme ? -0.25
                : 0.35));
        disabled.setCornerRadius(dp(radiusDp));
        disabled.setStroke(Math.max(1, dp(1)), BORDER);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},
                disabled);
        states.addState(new int[]{android.R.attr.state_pressed},
                pressed);
        states.addState(new int[]{}, normal);
        return states;
    }

    private Drawable tactileBg(int base, int radiusDp) {
        return tactileBg(base, radiusDp,
                base == CARD ? BORDER
                        : Theme.shade(base, darkTheme ? -0.35
                                                     : -0.22));
    }

    /** Diálogo no tema atual (claro/escuro), não no do sistema. */
    private AlertDialog.Builder alertBuilder() {
        return new AlertDialog.Builder(this, darkTheme
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
    }

    private int dialogThemeRes() {
        return darkTheme
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }

    /** Texto certo sobre cada fundo de botão, nos dois temas. */
    private int buttonTextColor(int bgColor) {
        if (bgColor == ACC) return ON_ACC;
        if (bgColor == OK) return ON_OK;
        if (bgColor == POWER_BG) return BAD;
        if (bgColor == BTN) return ACC;
        return TXT;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(BG);
        // v3.4: página enquadrada — padding da régua e, em
        // tela larga, margem extra centra a coluna no teto de
        // conteúdo em vez de esticar de ponta a ponta. O fundo
        // (96dp) é o respiro p/ navegação + microfone.
        int side = LayoutGrid.pagePaddingDp(screenWidthDp());
        l.setPadding(dp(side), dp(LayoutGrid.SPACE_LG), dp(side),
                dp(96));
        return l;
    }

    private ScrollView scrollOf(View content) {
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BG);
        s.addView(content);
        return s;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(0, 1.15f);
        // v3.4: sem padding de fonte extra — a linha de base de
        // título, subtítulo e chip alinha na mesma grade.
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        // v2.6: cartão mais quadrado (12dp) com borda 3D discreta.
        c.setBackground(tactileBg(CARD, Theme.CARD_RADIUS_DP));
        c.setElevation(dp(2));
        // v3.4: padding único de cartão (16dp) em toda tela —
        // campo nenhum encosta na borda nem vaza do cartão.
        int pad = dp(LayoutGrid.CARD_PADDING_DP);
        c.setPadding(pad, pad, pad, pad);
        c.setClipToPadding(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(LayoutGrid.SECTION_GAP_DP);
        c.setLayoutParams(lp);
        return c;
    }

    /**
     * Botão compacto (v1.8): o Bruno achou o visual muito bom, mas
     * pediu botões menores e mais intuitivos. Altura mínima de 48dp
     * (alvo de toque confortável), texto 14sp, respiro menor — cabe
     * mais na tela sem rolar e sem ficar difícil de tocar.
     */
    private Button button(String label, int bgColor) {
        Button b = new Button(this);
        b.setText(label);
        // Preenchido azul/verde = texto de contraste do tema
        // (branco no claro, azul-marinho no escuro); tonal =
        // texto azul; perigo tonal = texto vermelho.
        b.setTextColor(buttonTextColor(bgColor));
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setMinHeight(dp(48));
        b.setMinimumHeight(dp(48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMaxLines(2);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        // v2.6: botão mais quadrado (10dp) e tátil 3D — a
        // pílula da v2.5 saiu a pedido do Bruno.
        b.setBackground(tactileBg(bgColor,
                Theme.BUTTON_RADIUS_DP));
        b.setStateListAnimator(null);
        b.setElevation(bgColor == ACC ? dp(2) : 0);
        b.setPadding(dp(LayoutGrid.SPACE_MD),
                dp(LayoutGrid.SPACE_SM), dp(LayoutGrid.SPACE_MD),
                dp(LayoutGrid.SPACE_SM));
        return b;
    }

    /**
     * Fileira de botões iguais (v3.4): mesma largura e mesma
     * altura em cada linha, vão único de 8dp. Fileira longa
     * (5–6 ações) quebra em linhas iguais em vez de espremer
     * tudo numa linha só; fileira curta (segmentado/D-pad)
     * continua numa linha.
     */
    private LinearLayout buttonRow(Button... buttons) {
        int perRow = LayoutGrid.actionsPerRow(innerWidthDp(),
                buttons.length, fontScale());
        if (perRow >= buttons.length) {
            return buttonRowLine(buttons, 0, buttons.length);
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < buttons.length; i += perRow) {
            int end = Math.min(buttons.length, i + perRow);
            Button[] line = new Button[perRow];
            for (int j = 0; j < perRow; j++) {
                line[j] = i + j < end ? buttons[i + j] : spacer();
            }
            wrap.addView(buttonRowLine(line, 0, perRow));
        }
        return wrap;
    }

    /** Uma linha do grid: colunas iguais, altura igual. */
    private LinearLayout buttonRowLine(Button[] buttons,
                                       int from, int to) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.FILL_VERTICAL);
        int count = to - from;
        for (int i = from; i < to; i++) {
            // 3-4 colunas: fonte um pouco menor para não cortar o
            // rótulo na largura do S20 FE (sem mexer em botões que
            // pediram fonte maior de propósito, ex.: D-pad/OK).
            if (count >= 3
                    && buttons[i].getTextSize()
                            <= 16 * getResources().getDisplayMetrics()
                                    .scaledDensity) {
                buttons[i].setTextSize(count >= 4 ? 12 : 13);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > from) lp.leftMargin = dp(LayoutGrid.GRID_GAP_DP);
            lp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
            buttons[i].setLayoutParams(lp);
            row.addView(buttons[i]);
        }
        return row;
    }

    /**
     * Grade de ações relacionadas (v1.8, responsiva na v3.4):
     * o pedido de colunas é o teto — em tela estreita ou fonte
     * grande cai coluna em vez de apertar/cortar o rótulo; em
     * paisagem/tablet usa o pedido inteiro. Linha incompleta
     * é completada com espaçadores (colunas alinhadas).
     */
    private LinearLayout buttonGrid(int columns, Button... buttons) {
        int cols = LayoutGrid.buttonColumns(innerWidthDp(),
                columns, fontScale());
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < buttons.length; i += cols) {
            Button[] rowButtons = new Button[cols];
            for (int j = 0; j < cols; j++) {
                rowButtons[j] = i + j < buttons.length
                        ? buttons[i + j] : spacer();
            }
            grid.addView(buttonRowLine(rowButtons, 0, cols));
        }
        return grid;
    }

    private void toast(String msg) {
        try { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }
        catch (Throwable ignored) {}
    }

    private void vibrate() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(15);
        } catch (Throwable ignored) {}
    }

    /** Título de seção: pequeno, maiúsculo, discreto. */
    private TextView sectionLabel(String label) {
        TextView t = text(label, 16, TXT, true);
        // v3.4: alinhado à esquerda do cartão, sem recuo
        // solto; respiro da escala (4 em cima, 8 embaixo).
        t.setPadding(0, dp(LayoutGrid.SPACE_XS), 0,
                dp(LayoutGrid.SPACE_SM));
        UiKit.ellipsize(t, 2);
        return t;
    }

    /** Selo/chip de estado (conectado, tocando, serviço...). */
    private TextView chip(String label, int bgColor, int fgColor) {
        TextView t = text(label, 12, fgColor, true);
        t.setBackground(tactileBg(bgColor, Theme.CHIP_RADIUS_DP));
        t.setGravity(Gravity.CENTER);
        UiKit.ellipsize(t, 1);
        t.setPadding(dp(LayoutGrid.SPACE_MD),
                dp(LayoutGrid.SPACE_XS), dp(LayoutGrid.SPACE_MD),
                dp(LayoutGrid.SPACE_SM));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
        lp.rightMargin = dp(LayoutGrid.GRID_GAP_DP);
        t.setLayoutParams(lp);
        return t;
    }

    /**
     * Estado vazio enquadrado (v3.4): centrado, com respiro da
     * escala e largura total do cartão — nunca texto solto
     * encostado na borda nem buraco em branco.
     */
    private TextView emptyState(String message) {
        TextView t = text(message, 14, MUT, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(LayoutGrid.SPACE_LG),
                dp(LayoutGrid.SPACE_LG), dp(LayoutGrid.SPACE_LG),
                dp(LayoutGrid.SPACE_LG));
        t.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return t;
    }

    /** Cabeçalho padrão de tela: título + subtítulo. */
    private LinearLayout screenHeader(String title, String subtitle) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        // v3.4: título enquadrado (2 linhas + reticências) e
        // um pouco maior em tela larga; subtítulo na régua.
        TextView titleView = text(title,
                screenWidthDp() >= 600 ? 32 : 28, TXT, true);
        UiKit.ellipsize(titleView, 2);
        h.addView(titleView);
        if (subtitle != null) {
            TextView sub = text(subtitle, 14, MUT, false);
            sub.setPadding(0, dp(LayoutGrid.SPACE_XS), 0,
                    dp(LayoutGrid.SPACE_LG));
            h.addView(sub);
        } else {
            h.setPadding(0, 0, 0, dp(LayoutGrid.SPACE_LG));
        }
        return h;
    }

    /**
     * Navegação principal (v3.0): quatro seções fixas embaixo.
     * Início · Assistir · Controle · Configurações. Apps/Mais
     * saíram do topo: a grade vive no Início e o resto mora em
     * Configurações (avançado atrás do interruptor).
     */
    private View bottomNav(String section) {
        // v3.11.0: Início = controle remoto essencial;
        // Catálogo = assistir; Touch = touchpad/progresso;
        // Configurações = ajustes/perfil/aparelhos.
        String[][] items = {
                {"inicio", "⌂\nInício"},
                {"catalogo", "🎬\nCatálogo"},
                {"controle", "◉\nTouch"},
                {"configuracoes", "⚙\nConfigurações"},
        };
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        // Barra com linha superior do tema (claro e escuro).
        GradientDrawable navBg = new GradientDrawable();
        navBg.setColor(CARD);
        navBg.setStroke(Math.max(1, dp(1)), BORDER);
        nav.setBackground(navBg);
        nav.setElevation(dp(8));
        nav.setPadding(dp(LayoutGrid.SPACE_SM),
                dp(LayoutGrid.SPACE_SM), dp(LayoutGrid.SPACE_SM),
                dp(LayoutGrid.SPACE_MD));
        for (String[] item : items) {
            boolean active = item[0].equals(section);
            // Indicador quadrado 3D tonal na seção ativa; as
            // outras ficam planas sobre a barra.
            Button b = button(item[1], active ? BTN : CARD);
            if (!active) {
                b.setBackgroundColor(CARD);
                b.setElevation(0);
            }
            b.setTextSize(12);
            b.setTextColor(active ? ACC : MUT);
            b.setMaxLines(2);
            b.setPadding(dp(LayoutGrid.SPACE_XS),
                    dp(LayoutGrid.SPACE_XS),
                    dp(LayoutGrid.SPACE_XS),
                    dp(LayoutGrid.SPACE_XS));
            final String target = item[0];
            b.setContentDescription("Aba "
                    + item[1].replace("\n", " "));
            b.setMinHeight(dp(56));
            b.setOnClickListener(v -> {
                try { goSection(target); }
                catch (Throwable e) {
                    Diag.logError("ui", "navegar para " + target
                            + " falhou", e);
                }
            });
            LinearLayout.LayoutParams navLp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (nav.getChildCount() > 0) {
                navLp.leftMargin = dp(LayoutGrid.GRID_GAP_DP);
            }
            nav.addView(b, navLp);
        }
        return nav;
    }

    /** Mostra a tela com a navegação inferior da seção indicada. */
    private void setScreen(View scrollContent, String section) {
        setScreen(scrollContent, section, section);
    }

    /**
     * Mostra a tela preservando a rolagem (v3.2.1): guarda a
     * posição da tela que sai e restaura a da que entra depois
     * do layout — toque/interruptor/atualização assíncrona que
     * redesenha a mesma tela fica travado onde o Bruno estava.
     * screenKey distingue sub-telas da mesma seção
     * ("configuracoes:perfil" ≠ "configuracoes").
     */
    private void setScreen(View scrollContent, String section,
                           String screenKey) {
        captureScroll();
        // Troca de seção pela navegação inferior abre no topo
        // (depois de guardar a tela que sai, senão a captura
        // ressuscitaria a posição apagada).
        if (pendingTopSection != null) {
            if (pendingTopSection.equals(section)) {
                scrollState.resetSection(section);
            }
            pendingTopSection = null;
        }
        final ScrollView newScroll =
                scrollContent instanceof ScrollView
                        ? (ScrollView) scrollContent : null;
        final int targetY = scrollState.targetFor(screenKey);
        final ScrollState.Anchor anchor =
                scrollState.anchorFor(screenKey);
        final List<Integer> horizontals =
                scrollState.horizontalsFor(screenKey);
        currentSection = section;
        onHomeScreen = "inicio".equals(section);
        if (!onHomeScreen && !"catalogo".equals(section)) {
            // v3.7.0: sair do Início para a busca (a descoberta
            // mDNS das Configurações, se ela acabou de começar,
            // é preservada pelo dono registrado).
            cancelHomeDeviceSearch("saiu do Início");
        }
        if (!"controle".equals(section)) onCastScreen = false;
        if (!"catalogo".equals(section)) onAssistirScreen = false;
        if (!"configuracoes".equals(section)) onSettingsScreen = false;
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(BG);
        shell.addView(scrollContent, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        shell.addView(bottomNav(section));
        // v2.3: camada do sinal de escuta por cima de qualquer
        // tela (Início/Controle/Assistir...), sem diálogo modal.
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(BG);
        frame.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        styleTree(scrollContent);
        // Microfone discreto (v3.1): círculo compacto de 48dp,
        // sem dominar a tela; o destaque é o orb da escuta.
        MicView fab = new MicView(this, true,
                Theme.palette(darkTheme));
        fab.setContentDescription("Falar comando");
        fab.setOnClickListener(v -> startVoice());
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                dp(48), dp(48));
        fabLp.gravity = Gravity.BOTTOM | Gravity.END;
        fabLp.rightMargin = dp(LayoutGrid.SPACE_LG);
        fabLp.bottomMargin = dp(88);
        frame.addView(fab, fabLp);
        voiceOverlay = buildVoiceOverlay();
        frame.addView(voiceOverlay);
        setContentView(frame);
        currentScrollView = newScroll;
        currentScreenKey = screenKey;
        restoreScroll(newScroll, targetY, anchor, horizontals);
        refreshVoiceOverlay();
    }

    /** Guarda scrollY/âncora/fileiras da tela atual (v3.2.1). */
    private void captureScroll() {
        if (currentScrollView == null || currentScreenKey == null) {
            return;
        }
        try {
            int y = currentScrollView.getScrollY();
            ScrollState.Anchor anchor = null;
            View root = currentScrollView.getChildCount() > 0
                    ? currentScrollView.getChildAt(0) : null;
            if (root instanceof ViewGroup && y > 0) {
                ViewGroup group = (ViewGroup) root;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child.getBottom() > y) {
                        anchor = new ScrollState.Anchor(i,
                                y - child.getTop());
                        break;
                    }
                }
            }
            scrollState.capture(currentScreenKey, y, anchor,
                    horizontalXs(currentScrollView));
        } catch (Throwable e) {
            Diag.logError("ui", "guardar rolagem falhou", e);
        }
    }

    /** Posições das fileiras horizontais, na ordem da árvore. */
    private List<Integer> horizontalXs(View root) {
        List<Integer> xs = new ArrayList<>();
        collectHorizontal(root, xs, null);
        return xs;
    }

    private void collectHorizontal(View view, List<Integer> xs,
                                   List<HorizontalScrollView> views) {
        if (view instanceof HorizontalScrollView) {
            if (xs != null) {
                xs.add(((HorizontalScrollView) view).getScrollX());
            }
            if (views != null) {
                views.add((HorizontalScrollView) view);
            }
            return; // fileira não tem outra fileira dentro
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectHorizontal(group.getChildAt(i), xs, views);
            }
        }
    }

    /** Restaura fileiras horizontais de um conteúdo redesenhado. */
    private void restoreHorizontals(View root,
                                    List<Integer> xs) {
        if (root == null || xs == null || xs.isEmpty()) return;
        List<HorizontalScrollView> views = new ArrayList<>();
        collectHorizontal(root, null, views);
        for (int i = 0; i < Math.min(views.size(), xs.size()); i++) {
            final HorizontalScrollView row = views.get(i);
            final int x = xs.get(i);
            if (x > 0) row.post(() -> {
                try { row.scrollTo(x, 0); }
                catch (Throwable ignored) {}
            });
        }
    }

    /**
     * Restaura a rolagem depois do layout (v3.2.1). targetY -1
     * = rolagem explícita a caminho, não mexe. Uma segunda
     * conferência curta cobre conteúdo que cresce logo após
     * montar (catálogo/resultados), só se o Bruno não rolou
     * nesse meio-tempo nem pediu outra rolagem.
     */
    private void restoreScroll(final ScrollView scroll,
                               final int targetY,
                               final ScrollState.Anchor anchor,
                               final List<Integer> horizontals) {
        final int gen = ++scrollRestoreGen;
        if (scroll == null) return;
        restoreHorizontals(scroll, horizontals);
        if (targetY <= 0) return;
        final int[] applied = {-1};
        Runnable apply = () -> {
            if (gen != scrollRestoreGen || destroyed) return;
            try {
                View root = scroll.getChildCount() > 0
                        ? scroll.getChildAt(0) : null;
                int maxY = root == null ? 0
                        : root.getHeight() - scroll.getHeight();
                int anchorTop = -1;
                if (anchor != null && root instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) root;
                    if (anchor.childIndex < group.getChildCount()) {
                        anchorTop = group.getChildAt(
                                anchor.childIndex).getTop();
                    }
                }
                int y = ScrollState.resolveY(targetY, anchor,
                        anchorTop, maxY);
                // Segunda passada: só completa se ninguém mexeu.
                if (applied[0] >= 0
                        && scroll.getScrollY() != applied[0]) {
                    return;
                }
                scroll.scrollTo(0, y);
                applied[0] = y;
            } catch (Throwable ignored) {}
        };
        scroll.post(apply);
        ui.postDelayed(apply, 350);
    }

    /**
     * Rolagem explícita (resultados do YouTube, atalhos,
     * desinstalar guiado): vence qualquer restauração pendente.
     */
    private void explicitScroll() {
        // Só cancela a restauração pendente desta montagem; a
        // posição nova é guardada normalmente ao redesenhar.
        scrollRestoreGen++;
    }

    /**
     * Campo enquadrado (v3.4): dentro de coluna, campo/slider/
     * checkbox ocupa a largura toda do cartão e ganha margem
     * da escala — label e campo alinham na mesma grade em
     * qualquer tela, sem tocar em cada formulário.
     */
    private void frameField(View field) {
        ViewGroup.LayoutParams raw = field.getLayoutParams();
        if (raw instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp =
                    (LinearLayout.LayoutParams) raw;
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            if (lp.topMargin == 0) {
                lp.topMargin = dp(LayoutGrid.SPACE_XS);
            }
            if (lp.bottomMargin == 0) {
                lp.bottomMargin = dp(LayoutGrid.SPACE_SM);
            }
            field.setLayoutParams(lp);
        } else if (raw == null) {
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(LayoutGrid.SPACE_XS);
            lp.bottomMargin = dp(LayoutGrid.SPACE_SM);
            field.setLayoutParams(lp);
        }
    }

    /**
     * Acabamento Material em qualquer tela: campos viram pílula
     * estilo busca, sliders/barras azuis. Roda na árvore já montada
     * para não precisar tocar em cada tela.
     */
    private void styleTree(View view) {
        try {
            if (view instanceof EditText) {
                EditText input = (EditText) view;
                frameField(input);
                // Campo quadrado (10dp) afundado no cartão.
                GradientDrawable bg = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Theme.shade(INPUT_BG, -0.05),
                                INPUT_BG});
                bg.setCornerRadius(dp(Theme.INPUT_RADIUS_DP));
                bg.setStroke(Math.max(1, dp(1)), BORDER);
                input.setBackground(bg);
                input.setTextColor(TXT);
                input.setHintTextColor(MUT);
                input.setTextSize(16);
                input.setMinHeight(dp(52));
                input.setIncludeFontPadding(false);
                input.setGravity(Gravity.CENTER_VERTICAL);
                input.setPadding(dp(LayoutGrid.SPACE_LG),
                        dp(LayoutGrid.SPACE_MD),
                        dp(LayoutGrid.SPACE_LG),
                        dp(LayoutGrid.SPACE_MD));
            } else if (view instanceof SeekBar) {
                SeekBar bar = (SeekBar) view;
                frameField(bar);
                bar.setMinimumHeight(dp(LayoutGrid.TOUCH_MIN_DP));
                bar.getProgressDrawable().setTint(ACC);
                if (bar.getProgressDrawable() != null) {
                    bar.setProgressBackgroundTintList(
                            android.content.res.ColorStateList
                                    .valueOf(TRACK_BG));
                }
                // Polegar quadrado 3D (v2.6) no lugar da bolinha.
                GradientDrawable thumb = new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{Theme.shade(ACC, 0.15), ACC,
                                Theme.shade(ACC, -0.15)});
                thumb.setCornerRadius(dp(6));
                thumb.setStroke(Math.max(1, dp(1)),
                        Theme.shade(ACC, -0.35));
                thumb.setSize(dp(22), dp(22));
                bar.setThumb(thumb);
            } else if (view instanceof CheckBox) {
                CheckBox box = (CheckBox) view;
                frameField(box);
                box.setMinHeight(dp(LayoutGrid.TOUCH_MIN_DP));
                box.setGravity(Gravity.CENTER_VERTICAL);
                box.setIncludeFontPadding(false);
                box.setPadding(dp(LayoutGrid.SPACE_SM),
                        dp(LayoutGrid.SPACE_SM),
                        dp(LayoutGrid.SPACE_SM),
                        dp(LayoutGrid.SPACE_SM));
            } else if (view instanceof ProgressBar) {
                ((ProgressBar) view).getProgressDrawable().setTint(ACC);
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    styleTree(group.getChildAt(i));
                }
            }
        } catch (Throwable e) {
            Diag.logError("ui", "acabamento visual falhou", e);
        }
    }

    private void goSection(String section) {
        vibrate();
        // Navegação inferior = troca explícita de seção: abre
        // no topo (v3.2.1). Redesenhos internos preservam.
        pendingTopSection = Settings.normalizeSection(section);
        switch (Settings.normalizeSection(section)) {
            case "inicio":
                showHomeScreen();
                break;
            case "controle":
                if (onCastScreen || (castSelected && castIp != null)) {
                    openCast(castIp, castName);
                } else if (tvIp != null) {
                    if (ws == null) {
                        safeOpenRemote(tvIp, tvMac, tvModel, true);
                    } else {
                        showRemoteScreen();
                    }
                } else if (castIp != null) {
                    openCast(castIp, castName);
                } else {
                    toast("Primeiro procure os aparelhos no Wi-Fi.");
                    showHomeScreen();
                }
                break;
            case "catalogo":
                showCatalogScreen();
                break;
            case "configuracoes":
            default:
                showSettingsScreen();
                break;
        }
    }

    private Button navBtn(String label, Runnable action) {
        Button b = button(label, BTN);
        // Fora de grade, ocupa a largura do cartão; dentro de
        // buttonRow/buttonGrid os parâmetros são substituídos.
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            try { action.run(); }
            catch (Throwable e) {
                Diag.logError("ui", "atalho " + label + " falhou", e);
            }
        });
        return b;
    }

    private Button diagButton() {
        Button b = button("🩺 Diagnóstico", BTN);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            try {
                diagReturn = onManageScreen ? "manage" : onAppsScreen ? "apps" : onRemoteScreen ? "remote" : "scanner";
                showDiagScreen();
            }
            catch (Throwable e) { Diag.logError("ui", "abrir diagnóstico falhou", e); }
        });
        return b;
    }

    // ------------------------------------------------------------- Tela: scanner


    /**
     * Boas-vindas da primeira vez (v3.1): pergunta o nome para
     * apresentar certo ("Olá, <nome>"). Pular deixa genérico;
     * dá para editar depois em Configurações → Meu perfil.
     */
    private void showWelcomeScreen() {
        currentRenderer = this::showWelcomeScreen;
        onHomeScreen = false;
        LinearLayout root = column();
        root.setGravity(Gravity.CENTER_VERTICAL);
        TextView hello = text("Olá! 👋", 36, TXT, true);
        hello.setGravity(Gravity.CENTER);
        hello.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(hello);
        TextView question = text("Como você se chama?",
                24, TXT, true);
        question.setGravity(Gravity.CENTER);
        question.setPadding(0, dp(LayoutGrid.SPACE_LG), 0,
                dp(LayoutGrid.SPACE_SM));
        question.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(question);
        TextView hint = text("Uso seu nome só para te "
                + "apresentar aqui no aplicativo — fica guardado "
                + "neste celular.", 14, MUT, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(LayoutGrid.SPACE_MD), 0,
                dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_XL));
        hint.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(hint);
        EditText nameInput = new EditText(this);
        nameInput.setHint("Seu nome");
        nameInput.setHintTextColor(MUT);
        nameInput.setTextColor(TXT);
        nameInput.setTextSize(20);
        nameInput.setGravity(Gravity.CENTER);
        nameInput.setSingleLine(true);
        nameInput.setContentDescription("Seu nome");
        root.addView(nameInput);
        Button start = button("Começar", ACC);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(LayoutGrid.SPACE_LG);
        start.setLayoutParams(slp);
        start.setOnClickListener(v -> {
            String name = UserName.normalize(
                    nameInput.getText().toString());
            if (name.isEmpty()) {
                toast("Digite seu nome ou toque em Pular.");
                return;
            }
            saveUserName(name);
            showWelcomeTasteScreen();
        });
        root.addView(start);
        Button skip = button("Pular por agora", BTN);
        LinearLayout.LayoutParams klp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(LayoutGrid.SPACE_MD);
        skip.setLayoutParams(klp);
        skip.setOnClickListener(v -> {
            prefs.edit().putBoolean(
                    UserName.KEY_ONBOARDING_DONE, true).apply();
            userName = "";
            showWelcomeTasteScreen();
        });
        root.addView(skip);
        styleTree(root);
        captureScroll();
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(BG);
        ScrollView welcomeScroll = scrollOf(root);
        frame.addView(welcomeScroll);
        setContentView(frame);
        currentScrollView = welcomeScroll;
        currentScreenKey = "inicio:boasvindas";
        restoreScroll(welcomeScroll,
                scrollState.targetFor(currentScreenKey),
                scrollState.anchorFor(currentScreenKey),
                scrollState.horizontalsFor(currentScreenKey));
    }

    private void saveUserName(String name) {
        userName = UserName.normalize(name);
        prefs.edit().putString(UserName.KEY_NAME, userName)
                .putBoolean(UserName.KEY_ONBOARDING_DONE, true)
                .apply();
        Diag.log("app", "nome do usuário guardado");
    }

    /** Editar o nome (Configurações → Meu perfil). */
    private LinearLayout userNameCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Seu nome"));
        card.addView(text(userName.isEmpty()
                ? "Ainda não sei seu nome — a apresentação fica "
                        + "genérica (\"Olá!\")."
                : "Apresento você como \"" + userName
                        + "\" (\"" + UserName.greeting(userName)
                        + "\").", 13, MUT, false));
        EditText input = new EditText(this);
        input.setHint("Seu nome");
        input.setHintTextColor(MUT);
        input.setTextColor(TXT);
        input.setSingleLine(true);
        input.setText(userName);
        input.setContentDescription("Seu nome");
        LinearLayout.LayoutParams ilp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(LayoutGrid.SPACE_MD);
        input.setLayoutParams(ilp);
        card.addView(input);
        card.addView(buttonRow(
                navBtn("Salvar nome", () -> {
                    saveUserName(input.getText().toString());
                    toast(userName.isEmpty()
                            ? "Nome apagado. Olá!"
                            : UserName.greeting(userName) + "!");
                    rerenderCurrentScreen();
                }),
                navBtn("Apagar nome", () -> {
                    saveUserName("");
                    toast("Nome apagado. Olá!");
                    rerenderCurrentScreen();
                })));
        return card;
    }


    /** Passo rápido opcional: do que você gosta? (pulável) */
    private void showWelcomeTasteScreen() {
        currentRenderer = this::showWelcomeTasteScreen;
        LinearLayout root = column();
        root.addView(screenHeader(
                UserName.greeting(userName) + "!",
                "Do que você gosta? Toque em alguns estilos — "
                        + "as sugestões já nascem no seu gosto. "
                        + "Pode pular e ajustar depois no Perfil."));
        root.addView(declaredPrefsCard(
                this::showWelcomeTasteScreen));
        Button done = button("Começar a assistir", ACC);
        done.setOnClickListener(v -> showHomeScreen());
        root.addView(done);
        Button skip = button("Pular por agora", BTN);
        LinearLayout.LayoutParams klp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.topMargin = dp(LayoutGrid.SPACE_MD);
        skip.setLayoutParams(klp);
        skip.setOnClickListener(v -> showHomeScreen());
        root.addView(skip);
        setScreen(scrollOf(root), "inicio", "inicio:gostos");
    }

    /** Contexto estrito atual (v3.11.0). */
    private ContextUi.Context uiContext() {
        return ContextUi.of(castSelected, tvIp != null,
                castIp != null);
    }

    private String selectedTvName() {
        DeviceList.Entry e = DeviceList.byId(deviceRegistry,
                selectedDeviceId);
        if (e != null && e.isTv()) return e.displayName();
        return tvModel != null ? tvModel : "TV Samsung";
    }

    /** Aparelho selecionado discreto no topo; toque troca. */
    private View deviceChip() {
        Button chip = button(ContextUi.deviceLabel(uiContext(),
                selectedTvName(), castName), BTN);
        chip.setContentDescription("Aparelho selecionado: "
                + chip.getText() + ". Toque para trocar.");
        chip.setMinHeight(dp(48));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(LayoutGrid.SPACE_SM);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> showDeviceSelector());
        return chip;
    }

    /** Seletor de aparelho (lista completa em Configurações). */
    private void showDeviceSelector() {
        java.util.List<DeviceList.Entry> list =
                homeDeviceList();
        if (list.isEmpty()) {
            toast("Nenhum aparelho encontrado ainda — "
                    + "buscando na rede…");
            startHomeDeviceSearch(
                    AutoDiscovery.Trigger.MANUAL);
            return;
        }
        String[] labels = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) {
            DeviceList.Entry e = list.get(i);
            labels[i] = (e.selected ? "✓ " : "")
                    + DeviceList.kindLabel(e.kind) + " "
                    + e.displayName()
                    + (e.availability
                            == DeviceList.Availability
                                    .UNAVAILABLE
                            ? " (não respondeu)" : "");
        }
        labels[list.size()] = "🔍 Buscar aparelhos de novo";
        new AlertDialog.Builder(this)
                .setTitle("Assistir em qual aparelho?")
                .setItems(labels, (d, which) -> {
                    if (which == list.size()) {
                        startHomeDeviceSearch(
                                AutoDiscovery.Trigger.MANUAL);
                    } else {
                        onHomeDeviceTapped(list.get(which));
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /**
     * Controle remoto essencial da aba Início (v3.11.0): só o
     * necessário, pelo contexto estrito — Samsung: power,
     * volume, canal, D-pad/OK, voltar/home, play/pausa;
     * Chromecast: play/pausa/parar, volume, mudo. Catálogo e
     * listas moram na aba Catálogo; touchpad/progresso, na
     * aba Touch. Mic é o botão flutuante de sempre.
     */
    private LinearLayout essentialRemoteCard() {
        LinearLayout card = card();
        ContextUi.Context ctx = uiContext();
        if (ContextUi.showSamsungRemote(ctx)) {
            card.addView(sectionLabel("Controle remoto — TV"));
            card.addView(buttonGrid(3,
                    keyBtn("⏻ Power", "KEY_POWER", POWER_BG),
                    keyBtn("⌂ Home", "KEY_HOME", BTN),
                    keyBtn("← Voltar", "KEY_RETURN", BTN),
                    keyBtn("Vol −", "KEY_VOLDOWN", BTN),
                    keyBtn("🔇 Mudo", "KEY_MUTE", BTN),
                    keyBtn("Vol +", "KEY_VOLUP", BTN),
                    keyBtn("Canal −", "KEY_CHDOWN", BTN),
                    keyBtn("⏯ Play/Pausa", "KEY_PLAY", ACC),
                    keyBtn("Canal +", "KEY_CHUP", BTN)));
            Button up = keyBtn("▲", "KEY_UP", BTN);
            Button left = keyBtn("◀", "KEY_LEFT", BTN);
            Button ok = keyBtn("OK", "KEY_ENTER", ACC);
            Button right = keyBtn("▶", "KEY_RIGHT", BTN);
            Button down = keyBtn("▼", "KEY_DOWN", BTN);
            for (Button b : new Button[]{up, left, ok, right,
                    down}) {
                b.setTextSize(18);
                b.setMinHeight(dp(64));
                b.setMinimumHeight(dp(64));
            }
            card.addView(buttonRow(spacer(), up, spacer()));
            card.addView(buttonRow(left, ok, right));
            card.addView(buttonRow(spacer(), down, spacer()));
        } else if (ContextUi.showCastRemote(ctx)) {
            card.addView(sectionLabel(
                    "Controle remoto — Chromecast"));
            StatusSink sink = this::setHomeStatus;
            card.addView(buttonGrid(3,
                    navBtn("▶ Continuar", () -> castAction(
                            "Continuando no Chromecast", sink,
                            c -> c.play())),
                    navBtn("⏸ Pausar", () -> castAction(
                            "Chromecast pausado", sink,
                            c -> c.pause())),
                    navBtn("⏹ Parar", () -> castAction(
                            "Chromecast parado", sink,
                            c -> c.stopApp())),
                    navBtn("Vol −", () -> castVolumeStep(-1,
                            sink)),
                    navBtn("🔇 Mudo", () -> castAction(
                            "Mudo do Chromecast", sink, c -> {
                                CastProtocol.ReceiverStatus st =
                                        c.receiverStatus();
                                return c.setMuted(st == null
                                        || !st.muted);
                            })),
                    navBtn("Vol +", () -> castVolumeStep(1,
                            sink))));
            card.addView(text("Progresso, fila e propagandas "
                    + "ficam na aba Touch; filmes e vídeos, no "
                    + "Catálogo.", 13, MUT, false));
        } else {
            card.addView(sectionLabel("Controle remoto"));
            card.addView(text("Procure os aparelhos no Wi-Fi "
                    + "acima e toque num deles para começar. "
                    + "Depois, esta tela vira o controle remoto "
                    + "dele — simples, só o essencial.", 14,
                    TXT, false));
        }
        return card;
    }

    private void showHomeScreen() {
        showHomeScreen(true);
    }

    /**
     * Início-hub: a busca automática encontra os aparelhos e
     * a lista deles aparece no início para o usuário
     * selecionar (v3.8.0; um só disponível seleciona sozinho).
     * Abaixo da lista, somente as funções e o conteúdo do
     * aparelho selecionado — controles rápidos, apps, lista
     * de vídeos, minhas buscas e catálogo.
     */
    private void showHomeScreen(boolean probe) {
        currentRenderer = () -> showHomeScreen(false);
        onRemindersScreen = false;
        onRemoteScreen = false;
        onDiagScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        if (!themeRerender) {
            cancelAppsRequest();
            // v3.9.0: NÃO desconectar da TV ao voltar ao
            // Início. Reconectar a cada visita fazia a TV
            // pedir autorização de novo (principalmente com
            // "Notificação de acesso: Sempre"); a conexão
            // pareada fica viva enquanto o app está aberto e
            // o Controle reabre instantâneo. Trocar de TV ou
            // fechar o app continua desconectando.
        }
        LinearLayout root = column();
        root.addView(screenHeader(UserName.greeting(userName),
                "Controle remoto essencial. Catálogo e listas "
                        + "ficam na aba Catálogo."));
        root.addView(deviceChip());
        LinearLayout statusCard = card();
        homeStatusView = text(lastHomeStatus.isEmpty()
                        ? "Identificando seus aparelhos na rede…"
                        : lastHomeStatus, 14,
                lastHomeStatusColor, false);
        statusCard.addView(homeStatusView);
        // v3.7.0: busca automática ao abrir + UM único botão
        // discreto para forçar na hora (também é o "tentar de
        // novo" do estado vazio; nada de outros controles de
        // rede no Início).
        homeSearchStatusView = text(AutoDiscovery.statusText(
                        homeSearchActive, homeSearchNoWifi,
                        homeFoundLabels),
                13, MUT, false);
        homeSearchStatusView.setPadding(0,
                dp(LayoutGrid.SPACE_SM), 0, 0);
        statusCard.addView(homeSearchStatusView);
        homeSearchBtn = button(homeSearchActive
                        ? AutoDiscovery.BUTTON_SEARCHING_LABEL
                        : AutoDiscovery.BUTTON_LABEL, BTN);
        homeSearchBtn.setEnabled(!homeSearchActive);
        LinearLayout.LayoutParams searchLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.topMargin = dp(LayoutGrid.SPACE_MD);
        homeSearchBtn.setLayoutParams(searchLp);
        homeSearchBtn.setContentDescription(
                "Buscar aparelhos na rede");
        homeSearchBtn.setOnClickListener(v -> {
            vibrate();
            startHomeDeviceSearch(
                    AutoDiscovery.Trigger.MANUAL);
        });
        statusCard.addView(homeSearchBtn);
        root.addView(statusCard);
        homeHeroView = new LinearLayout(this);
        homeHeroView.setOrientation(LinearLayout.VERTICAL);
        root.addView(homeHeroView);
        if (App.readCrashReport(this) != null) {
            LinearLayout crashCard = card();
            crashCard.setBackground(tactileBg(POWER_BG,
                    Theme.CARD_RADIUS_DP, BAD));
            crashCard.addView(text("⚠️ O app fechou da última vez",
                    16, BAD, true));
            TextView hint = text("Guardei o relatório da falha. "
                    + "Toque em Diagnóstico para ver e me enviar "
                    + "pelo WhatsApp.", 13, TXT, false);
            hint.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_MD));
            crashCard.addView(hint);
            crashCard.addView(diagButton());
            root.addView(crashCard);
        }
        // v3.11.0: Início sem catálogo/listas — só o
        // essencial do contexto selecionado.
        root.addView(essentialRemoteCard());
        homeRenderKey = null;
        renderHomeHero(true);
        ScrollView homeScroll = scrollOf(root);
        homeScrollView = homeScroll;
        setScreen(homeScroll, "inicio", "inicio");
        if (probe) maybeStartHomeSearchOnEnter();
        scheduleHomeLiveCheck();
    }



    /**
     * Aparelhos e rede (v3.1): scanner, busca de conexões e IP
     * manual moram em Configurações — Home fica só navegar,
     * buscar e assistir. Técnico continua atrás do avançado
     * (ou aparece se nenhum aparelho estiver salvo).
     */
    private void confirmForgetTv() {
        if (tvIp == null) { toast("Nenhuma TV salva."); return; }
        new AlertDialog.Builder(this)
                .setTitle("Esquecer a TV?")
                .setMessage("Apaga esta TV salva, o pareamento e o pin dela "
                        + "deste celular. Para usar de novo, "
                        + "procure os aparelhos e aceite o "
                        + "pareamento na tela da TV.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Esquecer", (d, w) -> {
                    // v3.8.0: esquece só esta TV (registro,
                    // token e pin dela); outra TV salva fica
                    // intacta e vira a ativa.
                    DeviceList.Entry active = null;
                    for (DeviceList.Entry e : deviceRegistry) {
                        if (e.isTv() && tvIp != null
                                && tvIp.equals(e.ip)) {
                            active = e;
                            break;
                        }
                    }
                    SecretStore.remove(prefs, "token_" + tvIp);
                    if (tvMac != null) {
                        SecretStore.remove(prefs,
                                "token_mac_" + tvMac);
                    }
                    prefs.edit().remove("pin_tv_" + tvMac)
                            .remove("pin_tv_" + tvIp).apply();
                    disconnectWs();
                    if (active != null) {
                        DeviceList.remove(deviceRegistry,
                                active.id);
                        homeAvailableIds.remove(active.id);
                        homeUnavailableIds.remove(active.id);
                        if (active.id.equals(
                                selectedDeviceId)) {
                            selectedDeviceId = null;
                        }
                    }
                    tvIp = null; tvMac = null; tvModel = null;
                    wsPaired = false;
                    persistDeviceRegistry();
                    syncActiveDevicesFromRegistry();
                    if (selectedDeviceId == null
                            && !deviceRegistry.isEmpty()) {
                        selectedDeviceId =
                                deviceRegistry.get(0).id;
                    }
                    persistSelectedDevice();
                    if (tvIp == null) {
                        prefs.edit().remove("tv_ip")
                                .remove("tv_mac")
                                .remove("tv_model").apply();
                    } else {
                        persistTv();
                    }
                    Diag.log("app", "TV esquecida pelo Bruno; "
                            + DeviceList.summaryLine(
                                    deviceRegistry,
                                    selectedDeviceId));
                    showSettingsScreen();
                }).show();
    }

    private void confirmForgetCast() {
        if (castIp == null) {
            toast("Nenhum Chromecast salvo.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Esquecer o Chromecast?")
                .setMessage("Apaga este Chromecast salvo e o pin dele "
                        + "deste celular. Ele volta ao procurar "
                        + "aparelhos no Wi-Fi.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Esquecer", (d, w) -> {
                    // v3.8.0: esquece só este Chromecast;
                    // outro salvo fica intacto e vira o ativo.
                    DeviceList.Entry active = null;
                    for (DeviceList.Entry e : deviceRegistry) {
                        if (!e.isTv() && castIp != null
                                && castIp.equals(e.ip)) {
                            active = e;
                            break;
                        }
                    }
                    prefs.edit().remove("pin_cast_" + castIp)
                            .apply();
                    if (castClient != null) castClient.close();
                    castClient = null;
                    if (active != null) {
                        DeviceList.remove(deviceRegistry,
                                active.id);
                        homeAvailableIds.remove(active.id);
                        homeUnavailableIds.remove(active.id);
                        if (active.id.equals(
                                selectedDeviceId)) {
                            selectedDeviceId = null;
                        }
                    }
                    castIp = null; castName = null;
                    persistDeviceRegistry();
                    syncActiveDevicesFromRegistry();
                    if (selectedDeviceId == null
                            && !deviceRegistry.isEmpty()) {
                        selectedDeviceId =
                                deviceRegistry.get(0).id;
                    }
                    persistSelectedDevice();
                    if (castIp == null) {
                        prefs.edit().remove("cast_ip")
                                .remove("cast_name").apply();
                        setCastSelected(false);
                    } else {
                        persistCast();
                    }
                    Diag.log("app", "Chromecast esquecido; "
                            + DeviceList.summaryLine(
                                    deviceRegistry,
                                    selectedDeviceId));
                    showSettingsScreen();
                }).show();
    }

    /** Ajuda: autorizar uma vez só + Wake-on-LAN (v3.9.0). */
    private LinearLayout pairingHelpCard() {
        LinearLayout card = card();
        card.addView(sectionLabel(Pairing.HELP_TITLE));
        card.addView(text(Pairing.HELP_TEXT, 13, TXT, false));
        card.addView(text("Estado aqui: token guardado="
                + (tokenSavedForActiveTv() ? "sim" : "não")
                + " (fonte: " + lastTokenSource + "), nome do"
                + " cliente=" + Pairing.CLIENT_NAME
                + ", última conexão: " + lastPairingOutcome
                + ".", 13, MUT, false));
        return card;
    }

    private boolean tokenSavedForActiveTv() {
        String macKey = Pairing.macKey(tvMac);
        String ipKey = Pairing.ipKey(tvIp);
        return (macKey != null && SecretStore.has(prefs, macKey))
                || (ipKey != null
                        && SecretStore.has(prefs, ipKey));
    }

    /**
     * Regrava o token conhecido nas chaves que faltarem
     * (MAC normalizado + espelho IP): pareou uma vez, fica
     * guardado dos dois jeitos p/ toda conexão futura.
     */
    private void backfillTokenKeys() {
        try {
            String macKey = Pairing.macKey(tvMac);
            String legacyKey = Pairing.legacyMacKey(tvMac);
            String ipKey = Pairing.ipKey(tvIp);
            Pairing.Choice choice = Pairing.choose(
                    macKey == null ? null
                            : SecretStore.get(prefs, macKey),
                    ipKey == null ? null
                            : SecretStore.get(prefs, ipKey),
                    legacyKey == null ? null
                            : SecretStore.get(prefs, legacyKey));
            if (!choice.hasToken()) return;
            for (String key : Pairing.writeKeys(tvMac, tvIp)) {
                if (!SecretStore.has(prefs, key)) {
                    SecretStore.put(prefs, key, choice.token);
                }
            }
        } catch (Throwable e) {
            Diag.logError("ws", "regravar token falhou", e);
        }
    }

    /** Guia Alexa na TV + limite do microfone (v3.10.0). */
    private LinearLayout alexaHelpCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Alexa na TV e voz do"
                + " CastControl"));
        card.addView(text("O microfone do controle original"
                + " falava com a Alexa por Bluetooth direto"
                + " com a TV. Pela rede Wi-Fi não existe esse"
                + " caminho: a Samsung não recebe áudio do"
                + " celular nem expõe tecla de assistente —"
                + " então o CastControl não conversa com a"
                + " Alexa pelo microfone do celular.\n\n"
                + "Para usar a Alexa na TV: Configurações →"
                + " Geral → Voz → Assistente de voz → Alexa,"
                + " faça login na Amazon pelo QR/código que a"
                + " TV mostrar e, se o modelo tiver, ative a"
                + " ativação por voz (Voice Wake-up) para"
                + " falar sem controle. Sem isso, Alexa só"
                + " pelo microfone do controle original ou"
                + " por um Echo.\n\n"
                + "O que a voz do CastControl substitui são"
                + " os comandos práticos: \"abrir Netflix\","
                + " \"fechar Netflix\", \"aumenta o volume\","
                + " \"mudo\", \"canal 5\", \"trocar fonte\","
                + " \"HDMI 1\", \"pausa a TV\", \"continua\","
                + " \"avança\", \"retrocede\", \"quero ver"
                + " <vídeo> no YouTube\", \"ligar/desligar a"
                + " TV\", \"menu\", \"início\", \"volta\". Toque"
                + " no microfone aqui do aplicativo e fale.",
                13, TXT, false));
        return card;
    }

    private LinearLayout devicesNetworkCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Aparelhos e rede"));
        card.addView(text(deviceSummaryText(), 13, MUT, false));
        card.addView(buttonGrid(2,
                navBtn("📺 Reconectar TV", () -> {
                    if (tvIp == null) {
                        toast("Nenhuma TV Samsung salva ainda.");
                    } else {
                        safeOpenRemote(tvIp, tvMac, tvModel, true);
                    }
                }),
                navBtn("⏻ Ligar TV (Wake-on-LAN)", this::wakeTv),
                navBtn("📡 Reconectar Chromecast", () -> {
                    if (castIp == null) {
                        toast("Nenhum Chromecast salvo ainda.");
                    } else {
                        openCast(castIp, castName);
                    }
                }),
                navBtn("🩺 Diagnóstico de rede", () -> {
                    diagReturn = "configuracoes";
                    showDiagScreen();
                })));
        card.addView(buttonRow(
                navBtn("🗑️ Esquecer TV", this::confirmForgetTv),
                navBtn("🗑️ Esquecer Chromecast",
                        this::confirmForgetCast)));
        // v3.9.0: modo Automático (antes no seletor duplicado
        // do Controle/Apps) mora aqui; selecionar aparelho
        // continua sendo tocar na lista do Início.
        Button autoToggle = button(autoMode
                ? "✨ Aparelho automático: ligado"
                        + " (primeiro que identificar)"
                : "✨ Aparelho automático: desligado"
                        + " (vale o selecionado no Início)",
                autoMode ? ACC : BTN);
        LinearLayout.LayoutParams autoLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        autoLp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
        autoToggle.setLayoutParams(autoLp);
        autoToggle.setOnClickListener(v -> {
            vibrate();
            setAutoMode(!autoMode);
            Diag.log("contexto", "aparelho automático="
                    + autoMode);
            showSettingsScreen();
        });
        card.addView(autoToggle);
        card.addView(pairingHelpCard());
        card.addView(alexaHelpCard());
        boolean showScanner = Settings.showScanner(
                advancedSettings, tvIp != null || castIp != null);
        if (showScanner) {
            card.addView(sectionLabel("Procurar conexões"));
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        LinearLayout scanCard = card();
        Button scanBtn = button("🔍 Procurar aparelhos no Wi-Fi", ACC);
        scanNowBtn = scanBtn;
        scanCard.addView(scanBtn);
        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(LayoutGrid.SPACE_MD);
        progress.setLayoutParams(plp);
        scanCard.addView(progress);
        TextView scanStatus = text("A TV precisa estar ligada (ou em espera com a rede ativa) "
                + "e o celular no mesmo Wi-Fi que ela.", 13, MUT, false);
        scanStatus.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        scanCard.addView(scanStatus);
        castScanStatusView = text("Procurando Chromecast no Wi-Fi… "
                + "ele precisa estar ligado na TV e no mesmo Wi-Fi.",
                13, MUT, false);
        castScanStatusView.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        scanCard.addView(castScanStatusView);
        container.addView(scanCard);
        castResultsView = new LinearLayout(this);
        castResultsView.setOrientation(LinearLayout.VERTICAL);
        container.addView(castResultsView);

        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        container.addView(results);

        LinearLayout manual = card();
        manual.addView(sectionLabel("Ou digite o IP"));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        EditText ipInput = new EditText(this);
        ipInput.setHint("ex.: 192.168.0.15");
        ipInput.setHintTextColor(MUT);
        ipInput.setTextColor(TXT);
        ipInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        ipInput.setSingleLine(true);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.rightMargin = dp(LayoutGrid.SPACE_MD);
        ipInput.setLayoutParams(ilp);
        row.addView(ipInput);
        Button go = button("Abrir controle", BTN);
        go.setOnClickListener(v -> {
            String ip = ipInput.getText().toString().trim();
            if (!NetUtil.isPrivateIp(ip)) {
                toast("Use o IP da TV na sua rede de casa "
                        + "(ex.: 192.168.0.15).");
                return;
            }
            safeOpenRemote(ip, null, null, false);
        });
        row.addView(go);
        manual.addView(row);
        LinearLayout castRow = new LinearLayout(this);
        castRow.setOrientation(LinearLayout.HORIZONTAL);
        castRow.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        EditText castIpInput = new EditText(this);
        castIpInput.setHint("IP do Chromecast (ex.: 192.168.0.20)");
        castIpInput.setHintTextColor(MUT);
        castIpInput.setTextColor(TXT);
        castIpInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        castIpInput.setSingleLine(true);
        LinearLayout.LayoutParams cilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cilp.rightMargin = dp(LayoutGrid.SPACE_MD);
        castIpInput.setLayoutParams(cilp);
        castRow.addView(castIpInput);
        Button goCast = button("Abrir Chromecast", BTN);
        goCast.setOnClickListener(v -> {
            String ip = castIpInput.getText().toString().trim();
            if (!NetUtil.isPrivateIp(ip)) {
                toast("Use o IP do Chromecast na sua rede de "
                        + "casa (ex.: 192.168.0.20).");
                return;
            }
            openCast(ip, "Chromecast");
        });
        castRow.addView(goCast);
        manual.addView(castRow);
        container.addView(manual);

        scanBtn.setOnClickListener(v -> {
            try {
                scanBtn.setEnabled(false);
                scanBtn.setText("Procurando…");
                progress.setVisibility(View.VISIBLE);
                progress.setProgress(0);
                results.removeAllViews();
                startCastDiscovery();
                scanStatus.setText("Varrendo a sua rede… isso leva alguns segundos.");
                Diag.log("scan", "Bruno tocou em procurar");
                Scanner.scan(this, new Scanner.Callback() {
                    @Override public void onProgress(int done, int total) {
                        postUi(() -> progress.setProgress(
                                total == 0 ? 0 : done * 100 / total));
                    }
                    @Override public void onDevice(Scanner.Device device) {
                        // Lista final ordenada vem no onFinished.
                    }
                    @Override public void onFinished(List<Scanner.Device> devices,
                                                     String ownIp, int prefix) {
                        postUi(() -> {
                            scanBtn.setEnabled(true);
                            scanBtn.setText("🔍 Procurar de novo");
                            progress.setVisibility(View.GONE);
                            long tvs = devices.stream()
                                    .filter(Scanner.Device::isTv).count();
                            if (tvIp != null) {
                                boolean savedFound = false;
                                for (Scanner.Device d : devices) {
                                    if (d.isTv() && tvIp.equals(d.ip)) {
                                        savedFound = true;
                                    }
                                }
                                tvUnreachable = !savedFound;
                                if (tvUnreachable) {
                                    Diag.log("scan", "TV Samsung salva "
                                            + "não respondeu na procura "
                                            + "(pode estar desligada)");
                                }
                            }
                            scanStatus.setText("Seu celular: " + ownIp + " · "
                                    + devices.size() + " aparelho(s) encontrado(s)"
                                    + (tvs > 0 ? " · TV Samsung destacada no topo 📺"
                                               : " · nenhuma TV Samsung respondeu. "
                                                 + "TV ligada e no mesmo Wi-Fi?"));
                            results.removeAllViews();
                            if (devices.isEmpty()) {
                                results.addView(emptyState("Nada encontrado. Confira se o celular "
                                        + "está no Wi-Fi de casa (não nos dados móveis) "
                                        + "e tente de novo."));
                            }
                            int shown = 0;
                            for (Scanner.Device d : devices) {
                                if (!d.isTv() && shown >= MAX_DEVICE_CARDS) break;
                                results.addView(deviceCard(d));
                                shown++;
                            }
                            if (devices.size() > shown) {
                                results.addView(text("…e mais "
                                        + (devices.size() - shown)
                                        + " aparelho(s) (lista completa no Diagnóstico).",
                                        13, MUT, false));
                            }
                        });
                    }
                    @Override public void onError(String message) {
                        postUi(() -> {
                            scanBtn.setEnabled(true);
                            scanBtn.setText("🔍 Procurar aparelhos no Wi-Fi");
                            progress.setVisibility(View.GONE);
                            scanStatus.setText(message);
                        });
                    }
                });
            } catch (Throwable e) {
                Diag.logError("scan", "iniciar procura falhou", e);
                scanBtn.setEnabled(true);
                scanBtn.setText("🔍 Procurar aparelhos no Wi-Fi");
                progress.setVisibility(View.GONE);
                scanStatus.setText("Não consegui começar a procura (" 
                        + WsClient.describe(e) + "). Tente de novo.");
            }
        });

            card.addView(container);
        } else {
            card.addView(text("Scanner de rede, pareamento e IP "
                    + "manual ficam nas configurações avançadas.",
                    12, MUT, false));
        }
        return card;
    }

    // ---------------- v3.8.0: lista de aparelhos ------------

    /**
     * Carrega o registro de aparelhos salvos; na primeira
     * abertura da v3.8.0 semeia do cadastro antigo (uma TV +
     * um Chromecast) sem perda. As chaves antigas da TV/Chromecast
     * continuam como espelho do aparelho ativo de cada tipo,
     * para todo o resto do app seguir funcionando igual.
     */
    private void loadDeviceRegistry() {
        try {
            deviceRegistry = DeviceList.decode(prefs.getString(
                    DeviceList.KEY_REGISTRY, ""));
            if (deviceRegistry.isEmpty()
                    && (tvIp != null || castIp != null)) {
                deviceRegistry = DeviceList.seedFromLegacy(
                        tvIp, tvMac, tvModel, castIp, castName);
                persistDeviceRegistry();
                Diag.log("inicio", "registro de aparelhos "
                        + "semeado do cadastro antigo: "
                        + DeviceList.summaryLine(deviceRegistry,
                                null));
            }
            DeviceList.Kind remembered =
                    homeRememberedChoice
                            == DeviceHome.Device.CHROMECAST
                            ? DeviceList.Kind.CHROMECAST
                            : homeRememberedChoice
                                    == DeviceHome.Device.SAMSUNG
                                    ? DeviceList.Kind.SAMSUNG
                                    : (castSelected
                                            ? DeviceList.Kind
                                                    .CHROMECAST
                                            : null);
            selectedDeviceId = DeviceList.initialSelection(
                    deviceRegistry,
                    prefs.getString(DeviceList.KEY_SELECTED,
                            null),
                    remembered);
            syncActiveDevicesFromRegistry();
        } catch (Throwable e) {
            Diag.logError("inicio",
                    "carregar registro de aparelhos falhou", e);
            if (deviceRegistry == null) {
                deviceRegistry = new ArrayList<>();
            }
        }
    }

    private void persistDeviceRegistry() {
        try {
            prefs.edit().putString(DeviceList.KEY_REGISTRY,
                    DeviceList.encode(deviceRegistry)).apply();
        } catch (Throwable e) {
            Diag.logError("inicio",
                    "salvar registro de aparelhos falhou", e);
        }
    }

    private void persistSelectedDevice() {
        try {
            SharedPreferences.Editor e = prefs.edit();
            if (selectedDeviceId != null) {
                e.putString(DeviceList.KEY_SELECTED,
                        selectedDeviceId);
            } else {
                e.remove(DeviceList.KEY_SELECTED);
            }
            e.apply();
        } catch (Throwable ex) {
            Diag.logError("inicio",
                    "salvar aparelho selecionado falhou", ex);
        }
    }

    /**
     * Espelho ativo: tvIp/tvMac/tvModel = TV selecionada (ou a
     * primeira salva, para contexto/WoL) e castIp/castName =
     * Chromecast selecionado (ou o primeiro salvo). É o que
     * mantém voz, apps por contexto, controle e pareamento
     * apontando para o aparelho certo sem reescrever o app.
     */
    private void syncActiveDevicesFromRegistry() {
        DeviceList.Entry sel = DeviceList.byId(deviceRegistry,
                selectedDeviceId);
        DeviceList.Entry tv = sel != null && sel.isTv() ? sel
                : DeviceList.firstOfKind(deviceRegistry,
                        DeviceList.Kind.SAMSUNG);
        if (tv != null && tv.ip != null) {
            tvIp = tv.ip;
            if (tv.mac != null) tvMac = tv.mac;
            if (tv.name != null) tvModel = tv.name;
            else if (tv.model != null) tvModel = tv.model;
        }
        DeviceList.Entry cast = sel != null && !sel.isTv() ? sel
                : DeviceList.firstOfKind(deviceRegistry,
                        DeviceList.Kind.CHROMECAST);
        if (cast != null && cast.ip != null) {
            castIp = cast.ip;
            if (cast.name != null) castName = cast.name;
        }
    }

    /** Lista de exibição atual (ordem/disponibilidade/seleção). */
    private java.util.List<DeviceList.Entry> homeDeviceList() {
        return DeviceList.displayList(deviceRegistry,
                homeAvailableIds, homeUnavailableIds,
                homeSearchActive || homeSearching,
                selectedDeviceId);
    }

    private DeviceList.Kind selectedKind() {
        DeviceList.Entry sel = DeviceList.byId(deviceRegistry,
                selectedDeviceId);
        return sel == null ? null : sel.kind;
    }

    private DeviceHome.Decision homeDecision() {
        java.util.List<DeviceList.Entry> list = homeDeviceList();
        boolean tvAvailable = DeviceList.anyAvailable(list,
                DeviceList.Kind.SAMSUNG);
        boolean castAvailable = DeviceList.anyAvailable(list,
                DeviceList.Kind.CHROMECAST);
        boolean searching = (homeSearching || homeSearchActive)
                && !tvAvailable && !castAvailable;
        DeviceList.Kind kind = selectedKind();
        DeviceHome.Device remembered = kind != null
                ? (kind == DeviceList.Kind.CHROMECAST
                        ? DeviceHome.Device.CHROMECAST
                        : DeviceHome.Device.SAMSUNG)
                : homeRememberedChoice;
        return DeviceHome.decide(searching, tvAvailable,
                castAvailable, homeFirstIdentified, remembered);
    }

    /**
     * Desenha a lista de aparelhos encontrados/salvos no
     * Início (v3.8.0): o usuário toca num item para selecionar.
     * Só redesenha quando a chave da lista muda (sem piscar,
     * sem perder rolagem/foco a cada achado repetido); ao
     * redesenhar, preserva a posição de rolagem da tela.
     */
    private void renderHomeHero(boolean force) {
        if (homeHeroView == null || !onHomeScreen) return;
        // v3.11.0: com aparelho selecionado respondendo, a
        // lista completa sai do Início (chip no topo troca;
        // lista completa em Configurações/seletor).
        DeviceList.Entry selected = DeviceList.byId(
                deviceRegistry, selectedDeviceId);
        if (selected != null && !homeSearchActive
                && homeAvailableIds.contains(selected.id)) {
            homeHeroView.removeAllViews();
            return;
        }
        java.util.List<DeviceList.Entry> list = homeDeviceList();
        String key = DeviceList.renderKey(list,
                homeSearchActive || homeSearching)
                + "|" + homeSearchNoWifi;
        long now = System.currentTimeMillis();
        if (!force && key.equals(homeRenderKey)) return;
        // Anti-flap: mudança nova dentro da janela espera,
        // exceto sair de "procurando" ou lista vazia->cheia.
        if (!force && homeRenderKey != null
                && !homeRenderKey.startsWith("buscando|")
                && now - homeLastChangeMs
                        < DeviceHome.DEBOUNCE_MS
                && !list.isEmpty()) {
            ui.postDelayed(() -> renderHomeHero(false),
                    DeviceHome.DEBOUNCE_MS);
            return;
        }
        homeRenderKey = key;
        homeLastChangeMs = now;
        final int scrollY = homeScrollView != null
                ? homeScrollView.getScrollY() : 0;
        homeHeroView.removeAllViews();
        if (list.isEmpty()) {
            LinearLayout card = card();
            if (homeSearchActive || homeSearching) {
                ProgressBar spinner = new ProgressBar(this);
                LinearLayout.LayoutParams slp =
                        new LinearLayout.LayoutParams(dp(40),
                                dp(40));
                slp.gravity = Gravity.CENTER_HORIZONTAL;
                spinner.setLayoutParams(slp);
                card.addView(spinner);
                TextView label = text(
                        "Buscando aparelhos na rede...", 18, TXT,
                        true);
                label.setGravity(Gravity.CENTER);
                label.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
                card.addView(label);
                TextView hint = text("Procurando televisão "
                        + "Samsung e Chromecast na sua rede — "
                        + "os encontrados aparecem aqui para "
                        + "você selecionar.", 13, MUT, false);
                hint.setGravity(Gravity.CENTER);
                card.addView(hint);
            } else {
                card.addView(sectionLabel("Aparelhos"));
                card.addView(text(homeSearchNoWifi
                        ? "Sem Wi-Fi agora. Conecte o celular "
                                + "no mesmo Wi-Fi da televisão e "
                                + "do Chromecast e toque em "
                                + "\"Buscar aparelhos\" acima."
                        : "Nenhum aparelho encontrado na rede "
                                + "agora. Confira se a televisão "
                                + "ou o Chromecast estão ligados "
                                + "e no mesmo Wi-Fi do celular e "
                                + "toque em \"Buscar aparelhos\" "
                                + "acima para tentar de novo.",
                        15, TXT, false));
            }
            homeHeroView.addView(card);
        } else {
            homeHeroView.addView(sectionLabel(
                    "Aparelhos na rede"));
            TextView hint = text(
                    "Toque num aparelho para assistir nele.",
                    13, MUT, false);
            hint.setPadding(dp(LayoutGrid.SPACE_XS), 0, 0,
                    dp(LayoutGrid.SPACE_SM));
            homeHeroView.addView(hint);
            for (DeviceList.Entry entry : list) {
                homeHeroView.addView(homeDeviceRow(entry));
            }
        }
        if (homeScrollView != null && scrollY > 0) {
            homeScrollView.post(() ->
                    homeScrollView.scrollTo(0, scrollY));
        }
    }

    /** Linha tocável de um aparelho da lista (alvo ≥ 64dp). */
    private View homeDeviceRow(DeviceList.Entry entry) {
        boolean selected = entry.selected;
        boolean unavailable = entry.availability
                == DeviceList.Availability.UNAVAILABLE;
        LinearLayout row = card();
        row.setMinimumHeight(dp(64));
        row.setBackground(tactileBg(
                selected ? TONAL_GREEN : CARD,
                Theme.CARD_RADIUS_DP, selected ? OK : BORDER));
        if (unavailable && !selected) row.setAlpha(0.55f);
        row.setContentDescription(
                DeviceList.contentDescription(entry));
        row.setFocusable(true);
        String playing = castPlayingTitle();
        boolean playingHere = !entry.isTv() && selected
                && playing != null;
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.addView(chip(DeviceList.chipText(entry,
                        playingHere),
                selected || entry.availability
                        == DeviceList.Availability.AVAILABLE
                        || playingHere
                        ? TONAL_GREEN : TONAL_YELLOW,
                selected || entry.availability
                        == DeviceList.Availability.AVAILABLE
                        || playingHere ? OK : WARN));
        if (selected
                && entry.availability
                        == DeviceList.Availability.AVAILABLE) {
            chips.addView(chip("● conectado", TONAL_GREEN, OK));
        }
        row.addView(chips);
        TextView title = text(DeviceList.title(entry), 19, TXT,
                true);
        UiKit.ellipsize(title, 1);
        row.addView(title);
        String sub = DeviceList.subtitle(entry)
                + (playingHere ? "\n▶ " + playing : "");
        TextView subtitle = text(sub, 14, MUT, false);
        UiKit.ellipsize(subtitle, 2);
        row.addView(subtitle);
        TextView action = text(DeviceList.actionText(entry), 13,
                selected ? OK : ACC, true);
        action.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        row.addView(action);
        if (selected) {
            Button open = button("Abrir controle", ACC);
            LinearLayout.LayoutParams olp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            olp.topMargin = dp(LayoutGrid.SPACE_MD);
            open.setLayoutParams(olp);
            open.setContentDescription("Abrir controle de "
                    + entry.displayName());
            open.setOnClickListener(v -> {
                if (entry.isTv()) {
                    safeOpenRemote(entry.ip, entry.mac,
                            entry.displayName(), true);
                } else {
                    openCast(entry.ip, entry.name);
                }
            });
            row.addView(open);
        }
        row.setOnClickListener(v -> onHomeDeviceTapped(entry));
        return row;
    }

    private String castPlayingTitle() {
        try {
            if (castClient == null
                    || castClient.mediaStatus() == null
                    || !castClient.mediaStatus().hasSession()) {
                return null;
            }
            String title = castClient.mediaStatus().title;
            return title == null || title.isEmpty()
                    ? "Tocando agora" : title;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Toque num item da lista: seleciona ou explica. */
    private void onHomeDeviceTapped(DeviceList.Entry entry) {
        try {
            vibrate();
            if (entry.selected) return;
            if (DeviceList.selectable(entry)) {
                selectDevice(entry.id, true);
                return;
            }
            if (entry.availability
                    == DeviceList.Availability.SEARCHING) {
                toast("Ainda procurando " + entry.displayName()
                        + " na rede — quando responder, toque "
                        + "nele para selecionar.");
                return;
            }
            // Indisponível: não seleciona por engano; explica
            // e, numa TV com MAC, oferece Wake-on-LAN.
            AlertDialog.Builder dialog =
                    new AlertDialog.Builder(this)
                            .setTitle(entry.displayName()
                                    + " não respondeu")
                            .setMessage(
                                    DeviceList.unavailableText(
                                            entry))
                            .setNegativeButton("Entendi", null);
            if (entry.isTv() && entry.mac != null) {
                dialog.setPositiveButton(
                        "⏻ Ligar TV (Wake-on-LAN)",
                        (d, w) -> wakeTv(entry.mac,
                                entry.displayName()));
            }
            dialog.show();
        } catch (Throwable e) {
            Diag.logError("inicio",
                    "tocar aparelho da lista falhou", e);
        }
    }

    /**
     * Seleciona um aparelho do registro: vale para todo o app
     * (contexto Samsung/Chromecast, voz, apps) e persiste.
     * Trocar de TV não apaga token/pin de nenhuma: cada TV
     * guarda os seus (token por IP/MAC, pin por MAC/IP) e o
     * pareamento dela é pedido ao abrir o controle, se preciso.
     */
    private void selectDevice(String deviceId, boolean manual) {
        try {
            DeviceList.Entry entry = DeviceList.byId(
                    deviceRegistry, deviceId);
            if (entry == null) return;
            boolean tvChanged = entry.isTv()
                    && !entry.id.equals(selectedDeviceId);
            selectedDeviceId = entry.id;
            if (tvChanged && ws != null) {
                // Comandos nunca vão para a TV anterior.
                disconnectWs();
            }
            persistSelectedDevice();
            syncActiveDevicesFromRegistry();
            boolean useCast = !entry.isTv();
            homeRememberedChoice = useCast
                    ? DeviceHome.Device.CHROMECAST
                    : DeviceHome.Device.SAMSUNG;
            prefs.edit().putString(DeviceHome.KEY_CHOICE,
                    DeviceHome.choiceName(homeRememberedChoice))
                    .apply();
            if (manual) {
                lastManualHomeChoiceMs =
                        System.currentTimeMillis();
                setAutoMode(false);
            }
            setCastSelected(useCast);
            if (useCast) {
                cancelPendingSamsung();
                ensureCastClient(ReconnectPolicy.Trigger.SELECTION);
            } else {
                persistTv();
            }
            Diag.log("inicio", "aparelho selecionado"
                    + (manual ? " pelo usuário" : " (automático)")
                    + ": " + DeviceList.kindLabel(entry.kind)
                    + " " + entry.displayName() + " em "
                    + Format.maskIp(entry.ip));
            setHomeStatus("Assistindo "
                    + (useCast ? "no Chromecast " : "na TV ")
                    + entry.displayName() + ".", OK);
            homeRenderKey = null;
            renderHomeHero(true);
            if ("catalogo".equals(currentSection)) {
                buildHomeHub(homeDecision());
            } else if ("inicio".equals(currentSection)) {
                // Trocar aparelho troca a interface inteira.
                showHomeScreen(false);
            }
        } catch (Throwable e) {
            Diag.logError("inicio",
                    "selecionar aparelho falhou", e);
        }
    }

    /**
     * Ao abrir/voltar ao Início (v3.7.0): busca automática
     * completa se o interruptor estiver ligado e o debounce
     * permitir; senão, só a sonda leve dos salvos (como antes).
     */
    private void maybeStartHomeSearchOnEnter() {
        if (destroyed || homeSearchActive
                || (!onHomeScreen
                        && !"catalogo".equals(currentSection))) {
            return;
        }
        if (AutoDiscovery.shouldSearch(
                AutoDiscovery.Trigger.AUTO_ENTER, autoSearchHome,
                true, appForeground, homeSearchActive,
                lastHomeSearchStartMs,
                System.currentTimeMillis())) {
            startHomeDeviceSearch(
                    AutoDiscovery.Trigger.AUTO_ENTER);
        } else {
            startHomeLightProbe();
        }
    }

    /**
     * Busca completa de aparelhos (v3.7.0): varredura da
     * sub-rede Wi-Fi atrás de TV Samsung (Scanner, porta
     * 8001 + /api/v2/) e descoberta mDNS _googlecast._tcp em
     * paralelo, mais a sonda rápida dos aparelhos salvos.
     * Tudo em segundo plano; a lista de aparelhos atualiza
     * ao vivo conforme encontra e o usuário seleciona
     * tocando num item (um só disponível seleciona sozinho;
     * nenhum vira estado vazio com o mesmo botão de buscar).
     * Anti-flap: disponibilidade anterior só cai no fim da
     * busca, e re-busca periódica mantém o primeiro
     * identificado.
     */
    private boolean startHomeDeviceSearch(
            AutoDiscovery.Trigger trigger) {
        long now = System.currentTimeMillis();
        if (!AutoDiscovery.shouldSearch(trigger, autoSearchHome,
                onHomeScreen || "catalogo".equals(currentSection),
                appForeground, homeSearchActive,
                lastHomeSearchStartMs, now)) {
            Diag.log("busca", "busca " + trigger
                    + " não começou (automático="
                    + autoSearchHome + ", já buscando="
                    + homeSearchActive + ", debounce)");
            return false;
        }
        final int gen = ++homeSearchGen;
        homeProbeGen++; // invalida sonda leve anterior
        homeSearchActive = true;
        homeSearching = true;
        homeSearchStartMs = now;
        lastHomeSearchStartMs = now;
        homeSearchNoWifi = false;
        homeSearchTvDone = false;
        homeSearchCastWindowDone = false;
        homeFoundTvThisRound = false;
        homeFoundCastThisRound = false;
        homeFoundLabels.clear();
        homeFoundKeys.clear();
        homeFoundIdsThisRound.clear();
        homeFoundTvCount = 0;
        homeFoundCastCount = 0;
        homeFirstIdentified = AutoDiscovery.firstIdentifiedFor(
                trigger, homeFirstIdentified);
        Diag.log("busca", "busca de aparelhos começou ("
                + (trigger == AutoDiscovery.Trigger.MANUAL
                        ? "manual, botão Buscar aparelhos"
                        : trigger
                                == AutoDiscovery.Trigger.AUTO_PERIODIC
                                ? "automática periódica"
                                : "automática ao abrir o Início")
                + ")");
        updateHomeSearchUi();
        if (homeAvailableIds.isEmpty()) {
            homeRenderKey = null;
            renderHomeHero(true);
        } else {
            // Anti-flap: quem respondia continua "conectado"
            // até o fim desta busca; a lista só troca então.
            renderHomeHero(false);
        }
        // Sonda rápida da TV salva (resposta em <1s no caso comum).
        final String savedTvIp = tvIp;
        if (savedTvIp != null) {
            new Thread(() -> {
                SamsungProtocol.TvInfo info =
                        Scanner.fetchTvInfo(savedTvIp);
                if (info != null && info.isSamsungTv) {
                    Scanner.Device d = new Scanner.Device();
                    d.ip = savedTvIp;
                    d.tv = info;
                    if (info.wifiMac != null
                            && NetUtil.isValidMac(info.wifiMac)) {
                        d.mac = info.wifiMac.toUpperCase();
                    }
                    postUi(() -> homeTvFound(gen, d));
                }
            }, "home-search-tv-saved").start();
        }
        // Chromecast salvo já conectado conta como encontrado.
        if (castIp != null) {
            final String savedCastIp = castIp;
            final String savedCastName = castName;
            new Thread(() -> {
                ChromecastClient client = ensureCastClient(
                        ReconnectPolicy.Trigger.SEARCH);
                long deadline = System.currentTimeMillis() + 2500;
                while (System.currentTimeMillis() < deadline
                        && (client == null
                                || !client.isConnected())) {
                    try { Thread.sleep(150); }
                    catch (InterruptedException ignored) {}
                    client = castClient;
                }
                if (client != null && client.isConnected()) {
                    postUi(() -> homeCastFound(gen, savedCastIp,
                            savedCastName, null));
                }
            }, "home-search-cast-saved").start();
        }
        // Varredura Samsung da sub-rede (não só o IP salvo).
        try {
            Scanner.searchSamsungTvs(this,
                    new Scanner.TvSearchCallback() {
                @Override public void onTvFound(
                        Scanner.Device device) {
                    postUi(() -> homeTvFound(gen, device));
                }
                @Override public void onFinished(
                        List<Scanner.Device> tvs, String ownIp,
                        int prefix, long elapsedMs) {
                    postUi(() -> {
                        if (gen != homeSearchGen) return;
                        homeSearchTvDone = true;
                        maybeFinishHomeSearch(gen);
                    });
                }
                @Override public void onError(String message,
                                              boolean noWifi) {
                    postUi(() -> {
                        if (gen != homeSearchGen) return;
                        if (noWifi) {
                            homeSearchNoWifi = true;
                            homeSearchTvDone = true;
                            homeSearchCastWindowDone = true;
                            setHomeStatus(message, WARN);
                            finishHomeSearch(gen);
                        } else if (message != null
                                && message.startsWith(
                                        "Já estou buscando")) {
                            // Varredura anterior ainda encerrando:
                            // tenta de novo em seguida, sem travar.
                            ui.postDelayed(() -> {
                                if (gen == homeSearchGen
                                        && homeSearchActive
                                        && onHomeScreen
                                        && appForeground) {
                                    homeSearchActive = false;
                                    lastHomeSearchStartMs = 0;
                                    startHomeDeviceSearch(trigger);
                                }
                            }, 1500);
                        } else {
                            homeSearchTvDone = true;
                            setHomeStatus(message, WARN);
                            maybeFinishHomeSearch(gen);
                        }
                    });
                }
            });
        } catch (Throwable e) {
            Diag.logError("busca",
                    "iniciar varredura Samsung falhou", e);
            homeSearchTvDone = true;
        }
        // Descoberta mDNS do Chromecast (sempre, não só sem salvo:
        // acha IP novo do conhecido e outros da casa).
        startCastDiscovery(true);
        ui.postDelayed(() -> {
            if (gen == homeSearchGen && homeSearchActive) {
                homeSearchCastWindowDone = true;
                maybeFinishHomeSearch(gen);
            }
        }, AutoDiscovery.CAST_WINDOW_MS);
        // Teto total: busca nunca fica infinita.
        ui.postDelayed(() -> {
            if (gen == homeSearchGen && homeSearchActive) {
                Diag.log("busca", "teto da busca atingido; "
                        + "encerrando com o que respondeu");
                Scanner.cancelAutoSearch();
                homeSearchTvDone = true;
                homeSearchCastWindowDone = true;
                finishHomeSearch(gen);
            }
        }, AutoDiscovery.SEARCH_WINDOW_MS);
        return true;
    }

    /**
     * TV Samsung achada (salva ou varredura): entra/atualiza
     * no registro e na lista — inclusive a segunda TV, que
     * vira selecionável sem roubar cadastro/pareamento da
     * primeira. IP novo do conhecido migra token/pin.
     */
    private void homeTvFound(int gen, Scanner.Device device) {
        if (gen != homeSearchGen || destroyed
                || device == null || !device.isTv()) return;
        String label = "📺 " + device.tv.displayName();
        if (homeFoundKeys.add("tv:" + device.ip)) {
            homeFoundTvCount++;
            if (!homeFoundLabels.contains(label)) {
                homeFoundLabels.add(label);
            }
        }
        DeviceList.Entry found = DeviceList.tvEntry(
                device.tv.displayName(), device.tv.modelName,
                device.ip, device.mac);
        DeviceList.Upsert up = DeviceList.upsert(
                deviceRegistry, found);
        if (up == null) return;
        if (up.oldIp != null) {
            migrateTvSecrets(up.oldIp, device.ip);
            Diag.log("busca", "IP da TV conhecida mudou: "
                    + Format.maskIp(up.oldIp) + " -> "
                    + Format.maskIp(device.ip)
                    + " (pareamento/token mantidos)");
        }
        if (up.created) {
            Diag.log("busca", "TV Samsung nova na lista: "
                    + up.entry.displayName() + " em "
                    + Format.maskIp(device.ip));
        }
        persistDeviceRegistry();
        syncActiveDevicesFromRegistry();
        if (up.entry.id.equals(selectedDeviceId)) {
            tvIdentified = true;
            persistTv();
        }
        homeFoundTvThisRound = true;
        homeTvAvailable = true;
        tvUnreachable = false;
        markHomeAvailable(up.entry);
        markHomeFirstIdentified(DeviceHome.Device.SAMSUNG);
        updateHomeSearchUi();
        renderHomeHero(false);
        maybeFinishHomeSearch(gen);
    }

    /**
     * Chromecast achado (mDNS ou salvo conectado): entra/
     * atualiza no registro e na lista — inclusive outro
     * Chromecast da casa, selecionável sem substituir o
     * salvo. Só conecta no selecionado/ativo (não rouba a
     * sessão de outro). Retorna true se registrou.
     */
    private boolean homeCastFound(int gen, String ip,
                                  String friendly,
                                  String model) {
        if (destroyed || ip == null) return false;
        boolean currentSearch = gen == homeSearchGen
                && homeSearchActive;
        String name = friendly != null && !friendly.isEmpty()
                ? friendly : "Chromecast";
        String label = "📡 " + name;
        if (homeFoundKeys.add("cast:" + ip)) {
            homeFoundCastCount++;
            if (!homeFoundLabels.contains(label)) {
                homeFoundLabels.add(label);
            }
        }
        DeviceList.Entry found = DeviceList.castEntry(name,
                model, ip);
        DeviceList.Upsert up = DeviceList.upsert(
                deviceRegistry, found);
        if (up == null) return false;
        if (up.oldIp != null) {
            migrateCastPin(up.oldIp, ip);
            Diag.log("busca", "IP do Chromecast conhecido "
                    + "mudou: " + Format.maskIp(up.oldIp)
                    + " -> " + Format.maskIp(ip)
                    + " (pin mantido)");
        }
        if (up.created) {
            Diag.log("busca", "Chromecast novo na lista: "
                    + name + " em " + Format.maskIp(ip));
        }
        persistDeviceRegistry();
        syncActiveDevicesFromRegistry();
        if (ip.equals(castIp)) {
            persistCast();
            // Achado no mDNS = busca: pode tentar (uma vez,
            // com backoff zerado), mesmo não selecionado.
            ensureCastClient(ReconnectPolicy.Trigger.SEARCH);
        }
        if (currentSearch) {
            homeFoundCastThisRound = true;
        }
        homeCastAvailable = true;
        markHomeAvailable(up.entry);
        markHomeFirstIdentified(DeviceHome.Device.CHROMECAST);
        updateHomeSearchUi();
        renderHomeHero(false);
        if (currentSearch) {
            maybeFinishHomeSearch(gen);
        } else if (onHomeScreen) {
            // Achado tardio do mDNS, busca já encerrada:
            // atualiza lista/seleção ao vivo.
            applyHomeDecision();
            homeRenderKey = null;
            renderHomeHero(true);
            if ("catalogo".equals(currentSection)) {
                buildHomeHub(homeDecision());
            } else if ("inicio".equals(currentSection)) {
                // Trocar aparelho troca a interface inteira.
                showHomeScreen(false);
            }
        }
        return true;
    }

    /** Marca aparelho como respondendo agora (lista ao vivo). */
    private void markHomeAvailable(DeviceList.Entry entry) {
        if (entry == null) return;
        homeAvailableIds.add(entry.id);
        homeUnavailableIds.remove(entry.id);
        homeFoundIdsThisRound.add(entry.id);
    }

    private void markHomeFirstIdentified(
            DeviceHome.Device device) {
        if (homeFirstIdentified == DeviceHome.Device.NONE) {
            homeFirstIdentified = device;
            Diag.log("inicio", "primeiro identificado: "
                    + device);
        }
    }

    /** Encerra quando Samsung terminou e a janela mDNS fechou. */
    private void maybeFinishHomeSearch(int gen) {
        if (gen != homeSearchGen || !homeSearchActive) return;
        boolean bothFound = homeFoundTvThisRound
                && homeFoundCastThisRound;
        if (homeSearchTvDone
                && (homeSearchCastWindowDone || bothFound)) {
            finishHomeSearch(gen);
        }
    }

    private void finishHomeSearch(int gen) {
        if (gen != homeSearchGen || !homeSearchActive) return;
        homeSearchActive = false;
        homeSearching = false;
        // Histerese: só agora quem não respondeu nesta busca
        // deixa de contar como conectado — e continua na
        // lista como indisponível, sem sumir.
        homeAvailableIds.clear();
        homeAvailableIds.addAll(homeFoundIdsThisRound);
        homeUnavailableIds.clear();
        for (DeviceList.Entry e : deviceRegistry) {
            if (!homeAvailableIds.contains(e.id)) {
                homeUnavailableIds.add(e.id);
            }
        }
        homeTvAvailable = homeFoundTvThisRound;
        homeCastAvailable = homeFoundCastThisRound;
        tvUnreachable = tvIp != null && !homeFoundTvThisRound;
        long elapsed = System.currentTimeMillis()
                - homeSearchStartMs;
        Diag.log("busca", "busca terminou em " + elapsed
                + "ms: " + homeFoundTvCount + " TV(s) Samsung, "
                + homeFoundCastCount + " Chromecast(s)"
                + (homeSearchNoWifi ? ", sem Wi-Fi" : "")
                + "; lista: " + DeviceList.summaryLine(
                        deviceRegistry, selectedDeviceId));
        updateHomeSearchUi();
        applyHomeDecision();
        homeRenderKey = null;
        renderHomeHero(true);
        buildHomeHub(homeDecision());
    }

    /** Para a busca (sair do Início, segundo plano, destruir). */
    private void cancelHomeDeviceSearch(String reason) {
        if (!homeSearchActive) return;
        homeSearchGen++;
        homeSearchActive = false;
        homeSearching = false;
        Scanner.cancelAutoSearch();
        if (castDiscoveryForHome) stopCastDiscovery();
        Diag.log("busca", "busca de aparelhos cancelada ("
                + reason + ")");
        updateHomeSearchUi();
    }

    /** Botão único + linha de estado da busca no Início. */
    private void updateHomeSearchUi() {
        if (homeSearchBtn != null && onHomeScreen) {
            homeSearchBtn.setEnabled(!homeSearchActive);
            homeSearchBtn.setText(homeSearchActive
                    ? AutoDiscovery.BUTTON_SEARCHING_LABEL
                    : AutoDiscovery.BUTTON_LABEL);
        }
        if (homeSearchStatusView != null && onHomeScreen) {
            homeSearchStatusView.setText(
                    AutoDiscovery.statusText(homeSearchActive,
                            homeSearchNoWifi, homeFoundLabels));
        }
    }

    /** Token/pin da TV acompanham o IP novo (nada é apagado). */
    private void migrateTvSecrets(String oldIp, String newIp) {
        try {
            if (oldIp == null || newIp == null
                    || oldIp.equals(newIp)) return;
            String token = SecretStore.get(prefs,
                    "token_" + oldIp);
            if (token != null
                    && SecretStore.get(prefs,
                            "token_" + newIp) == null) {
                SecretStore.put(prefs, "token_" + newIp, token);
            }
            String pin = prefs.getString("pin_tv_" + oldIp, null);
            if (pin != null
                    && prefs.getString("pin_tv_" + newIp,
                            null) == null) {
                prefs.edit().putString("pin_tv_" + newIp, pin)
                        .apply();
            }
        } catch (Throwable e) {
            Diag.logError("busca",
                    "migrar pareamento da TV falhou", e);
        }
    }

    /** Pin do Chromecast acompanha o IP novo (nada é apagado). */
    private void migrateCastPin(String oldIp, String newIp) {
        try {
            if (oldIp == null || newIp == null
                    || oldIp.equals(newIp)) return;
            String pin = prefs.getString("pin_cast_" + oldIp,
                    null);
            if (pin != null
                    && prefs.getString("pin_cast_" + newIp,
                            null) == null) {
                prefs.edit().putString("pin_cast_" + newIp, pin)
                        .apply();
            }
        } catch (Throwable e) {
            Diag.logError("busca",
                    "migrar pin do Chromecast falhou", e);
        }
    }

    /**
     * Aplica a resolução da seleção (DeviceList): um só
     * disponível seleciona sozinho; seleção que sumiu cede
     * para um disponível só com a busca terminada; escolha
     * manual recente de aparelho respondendo nunca é trocada.
     */
    private void applyHomeDecision() {
        java.util.List<DeviceList.Entry> list = homeDeviceList();
        DeviceList.Kind remembered = selectedKind();
        DeviceList.Kind first = homeFirstIdentified
                == DeviceHome.Device.CHROMECAST
                ? DeviceList.Kind.CHROMECAST
                : homeFirstIdentified
                        == DeviceHome.Device.SAMSUNG
                        ? DeviceList.Kind.SAMSUNG : null;
        String resolved = DeviceList.resolveSelection(list,
                selectedDeviceId, remembered, first);
        DeviceHome.Decision decision = homeDecision();
        Diag.log("inicio", "lista de aparelhos: "
                + DeviceList.summaryLine(deviceRegistry,
                        selectedDeviceId)
                + " -> " + decision.presence + "/"
                + decision.selected);
        if (resolved != null
                && !resolved.equals(selectedDeviceId)) {
            selectDevice(resolved, false);
            return;
        }
        if (decision.selected == DeviceHome.Device.NONE) return;
        boolean useCast = decision.selected
                == DeviceHome.Device.CHROMECAST;
        if (decision.presence != DeviceHome.Presence.BOTH) {
            setAutoMode(true);
        }
        setCastSelected(useCast);
        if (useCast) cancelPendingSamsung();
        lastAutoChoice = useCast
                ? Catalog.Device.CHROMECAST
                : Catalog.Device.SAMSUNG;
        lastAutoAtMs = System.currentTimeMillis();
    }

    /**
     * Sonda leve dos aparelhos salvos (entre buscas completas
     * e com o automático desligado): TV pelo IP salvo e
     * Chromecast salvo/mDNS, sem varrer a sub-rede.
     */
    private void startHomeLightProbe() {
        if (homeSearchActive || destroyed) return;
        long now = System.currentTimeMillis();
        if (now - lastHomeLightProbeMs < 3000) return;
        lastHomeLightProbeMs = now;
        final int gen = ++homeProbeGen;
        homeSearching = true;
        homeTvAvailable = tvIp == null ? Boolean.FALSE : null;
        homeCastAvailable = null;
        final long start = System.currentTimeMillis();
        if (tvIp != null) {
            final String savedTvIp = tvIp;
            new Thread(() -> {
                SamsungProtocol.TvInfo info =
                        Scanner.fetchTvInfo(savedTvIp);
                boolean available = info != null
                        && info.isSamsungTv;
                postUi(() -> homeProbeResult(gen,
                        DeviceHome.Device.SAMSUNG, available,
                        System.currentTimeMillis() - start));
            }, "home-probe-tv").start();
        }
        if (castIp != null && (castSelected
                || (castClient != null
                        && castClient.isConnected()))) {
            // v3.10.1: sonda leve só conecta no selecionado
            // (com backoff). Não selecionado é procurado por
            // mDNS abaixo — nada de reconectar em loop num
            // aparelho que o Bruno nem está usando.
            new Thread(() -> {
                ChromecastClient client = ensureCastClient(
                        ReconnectPolicy.Trigger.AUTOMATIC);
                long deadline = System.currentTimeMillis() + 2500;
                while (System.currentTimeMillis() < deadline
                        && (client == null
                                || !client.isConnected())) {
                    try { Thread.sleep(150); }
                    catch (InterruptedException ignored) {}
                    client = castClient;
                }
                boolean available = client != null
                        && client.isConnected();
                postUi(() -> homeProbeResult(gen,
                        DeviceHome.Device.CHROMECAST, available,
                        System.currentTimeMillis() - start));
            }, "home-probe-cast").start();
        } else {
            startCastDiscovery(true);
            ui.postDelayed(() -> {
                if (gen == homeProbeGen && !destroyed
                        && homeCastAvailable == null) {
                    homeProbeResult(gen,
                            DeviceHome.Device.CHROMECAST, false,
                            System.currentTimeMillis() - start);
                }
            }, 6000);
        }
    }

    /**
     * Chromecast achado na rede (mDNS) fora da busca completa
     * (ex.: scanner das Configurações): registra na lista e
     * resolve a seleção (seleciona sozinho se for o único
     * disponível; nunca rouba de um selecionado respondendo).
     */
    private boolean adoptCastFound(String ip, String friendly,
                                   String model) {
        if (ip == null) return false;
        boolean registered = homeCastFound(homeSearchGen, ip,
                friendly, model);
        if (registered && !homeSearchActive) {
            applyHomeDecision();
        }
        return registered;
    }

    private void homeProbeResult(int gen,
                                 DeviceHome.Device device,
                                 boolean available, long elapsedMs) {
        if (gen != homeProbeGen || destroyed
                || homeSearchActive) return;
        if (device == DeviceHome.Device.SAMSUNG) {
            homeTvAvailable = available;
            tvUnreachable = !available && tvIp != null;
        } else {
            homeCastAvailable = available;
        }
        // Sonda leve só verifica o aparelho ativo de cada
        // tipo: atualiza a disponibilidade dele na lista sem
        // condenar os outros salvos (a busca completa faz isso).
        DeviceList.Entry active = DeviceList.firstOfKind(
                deviceRegistry,
                device == DeviceHome.Device.SAMSUNG
                        ? DeviceList.Kind.SAMSUNG
                        : DeviceList.Kind.CHROMECAST);
        DeviceList.Entry sel = DeviceList.byId(deviceRegistry,
                selectedDeviceId);
        if (sel != null
                && ((device == DeviceHome.Device.SAMSUNG)
                        == sel.isTv())) {
            active = sel;
        }
        if (active != null) {
            if (available) {
                homeAvailableIds.add(active.id);
                homeUnavailableIds.remove(active.id);
            } else {
                homeAvailableIds.remove(active.id);
                homeUnavailableIds.add(active.id);
            }
        }
        if (available) markHomeFirstIdentified(device);
        boolean done = homeTvAvailable != null
                && homeCastAvailable != null;
        if (done) {
            homeSearching = false;
            applyHomeDecision();
            homeRenderKey = null;
            renderHomeHero(true);
            if ("catalogo".equals(currentSection)) {
                buildHomeHub(homeDecision());
            } else if ("inicio".equals(currentSection)) {
                // Trocar aparelho troca a interface inteira.
                showHomeScreen(false);
            }
        } else {
            renderHomeHero(false);
        }
    }

    /**
     * Enquanto estiver no Início: sonda leve a cada 20s e
     * busca completa periódica (60s, com debounce) se o
     * automático estiver ligado. Fora do Início/segundo
     * plano, nada varre a rede.
     */
    private void scheduleHomeLiveCheck() {
        if (homeLiveScheduled) return;
        homeLiveScheduled = true;
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (destroyed) {
                    homeLiveScheduled = false;
                    return;
                }
                if (onHomeScreen && appForeground
                        && !homeSearchActive) {
                    if (AutoDiscovery.shouldSearch(
                            AutoDiscovery.Trigger.AUTO_PERIODIC,
                            autoSearchHome, onHomeScreen,
                            appForeground, homeSearchActive,
                            lastHomeSearchStartMs,
                            System.currentTimeMillis())) {
                        startHomeDeviceSearch(
                                AutoDiscovery
                                        .Trigger.AUTO_PERIODIC);
                    } else {
                        startHomeLightProbe();
                    }
                }
                ui.postDelayed(this, 20_000);
            }
        }, 20_000);
    }

    /**
     * Conteúdo do hub: somente o aparelho selecionado —
     * tocando agora, controles rápidos, apps, YouTube, minhas
     * buscas, fila (se houver) e catálogo, tudo tocável aqui.
     */
    /**
     * Início (v3.9.0, desduplicação pedida pelo Bruno): lista
     * de aparelhos + selecionar (hero) e navegar/assistir —
     * resumo de uma linha do que está tocando (leva ao
     * Controle), aplicativos do selecionado, busca de
     * filme/série, YouTube (busca+resultados) e catálogo.
     * Controles (volume/canal/power/progresso/cinema) moram
     * só no Controle; listas guardadas (continuar/fila/
     * favoritos/já assistidos/minhas buscas), só no Assistir.
     */
    private void buildHomeHub(DeviceHome.Decision decision) {
        if (homeHubView == null
                || !"catalogo".equals(currentSection)) return;
        // Sonda assíncrona redesenha o hub: fileiras do
        // catálogo ficam onde o Bruno deixou (v3.2.1).
        List<Integer> rowXs = horizontalXs(homeHubView);
        homeHubView.removeAllViews();
        boolean castPlaying = castPlayingTitle() != null
                && decision.selected
                        == DeviceHome.Device.CHROMECAST;
        boolean tvPlaying = tvDetection != null
                && tvDetection.hasApp()
                && decision.selected
                        == DeviceHome.Device.SAMSUNG;
        java.util.List<DeviceHome.HomeSection> sections =
                DeviceHome.visibleSections(decision,
                        castPlaying || tvPlaying, false);
        StatusSink sink = this::setAssistirStatus;
        if (sections.contains(
                DeviceHome.HomeSection.NOW_PLAYING)) {
            homeHubView.addView(nowPlayingSummaryCard(
                    castPlaying));
        } else if (decision.selected
                == DeviceHome.Device.SAMSUNG && tvIp != null) {
            // Resumo ainda desconhecido: uma sondagem leve
            // (no máximo a cada 30s) p/ a linha aparecer sem
            // abrir o Controle. Sem cartão duplicado.
            maybeProbeTvNowPlaying(false);
        }
        // Apps só do contexto selecionado.
        java.util.List<DeviceContext.Service> apps =
                new ArrayList<>();
        OrganizeTv.Marks organizeMarks = organizeMarks();
        boolean showAllApps = prefs.getBoolean(
                OrganizeTv.KEY_SHOW_ALL, false);
        for (DeviceContext.Service svc : unifiedServices()) {
            boolean show = DeviceHome.samsungSelected(
                    decision) ? svc.onTv : svc.phoneInstalled;
            if (DeviceHome.samsungSelected(decision)
                    && !OrganizeTv.showInGrid(svc.tvAppId,
                            organizeMarks, showAllApps)) {
                show = false;
            }
            if (show || svc.isYouTube()) apps.add(svc);
        }
        if (!apps.isEmpty() && sections.contains(
                DeviceHome.HomeSection.APPS)) {
            LinearLayout quick = card();
            quick.addView(sectionLabel(
                    DeviceHome.samsungSelected(decision)
                            ? "Aplicativos da TV"
                            : "Aplicativos para transmitir"));
            quick.addView(serviceGrid(apps, sink));
            homeHubView.addView(quick);
        }
        // v3.11.0 Catálogo: busca, Samsung TV Plus bem
        // visível (sempre, c/ TV salva), YouTube, catálogo
        // (recentes/mais assistidos/novidades/para você).
        // Listas guardadas vêm logo abaixo, na mesma aba.
        homeHubView.addView(contentSearchCard(sink));
        if (ContextUi.showTvPlusSection(uiContext(),
                tvIp != null)) {
            homeHubView.addView(tvPlusCard(sink));
        }
        homeHubView.addView(youtubeCard(sink));
        homeHubView.addView(catalogCard(sink));
        renderYtResults();
        restoreHorizontals(homeHubView, rowXs);
    }

    /**
     * Resumo de UMA linha do que está tocando (Início): não
     * duplica o cartão de progresso — tocar leva ao Controle,
     * onde ficam barra e botões.
     */
    /** Samsung TV Plus: canais curados + favoritos. */
    private LinearLayout tvPlusCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("📺 Samsung TV Plus"
                + " — programação e canais gratuitos"));
        if (ContextUi.showTvPlusShortcut(uiContext(),
                tvIp != null)) {
            // v3.11.0: não some com Chromecast selecionado —
            // atalho claro que troca o contexto p/ a TV.
            card.addView(text("O Samsung TV Plus é da TV "
                    + "Samsung (não do Chromecast). Toque "
                    + "abaixo para trocar para a TV e ver os "
                    + "canais e a programação lá.", 14, TXT,
                    false));
            card.addView(navBtn("📺 Abrir Samsung TV Plus "
                    + "na TV Samsung", () -> {
                        setCastSelected(false);
                        DeviceList.Entry tv =
                                DeviceList.firstOfKind(
                                        deviceRegistry,
                                        DeviceList.Kind.SAMSUNG);
                        if (tv != null) {
                            selectDevice(tv.id, true);
                        }
                        showCatalogScreen();
                    }));
            return card;
        }
        card.addView(text("Lista de canais do Samsung TV "
                + "Plus. Toque num canal para abrir e "
                + "sintonizar na TV — a programação "
                + "(agora/a seguir) aparece na própria TV, "
                + "no guia do TV Plus; não há grade pública "
                + "estável p/ mostrar aqui sem inventar.",
                13, MUT, false));
        card.addView(text(TvPlus.LIMITS_TEXT, 13, MUT,
                false));
        EditText search = new EditText(this);
        search.setHint("Buscar canal (ex.: cnn, filmes, 2042)");
        search.setHintTextColor(MUT);
        search.setTextColor(TXT);
        search.setSingleLine(true);
        search.setText(tvPlusQuery);
        card.addView(search);
        card.addView(navBtn("🔎 Buscar canal", () -> {
            tvPlusQuery = search.getText().toString().trim();
            buildHomeHub(homeDecision());
        }));
        java.util.Set<String> favorites = OrganizeTv
                .decodeIds(prefs.getString(
                        TvPlus.KEY_FAVORITES, ""));
        java.util.List<TvPlus.Channel> channels = TvPlus
                .favoritesFirst(TvPlus.filter(tvPlusQuery),
                        favorites);
        int limit = tvPlusShowAll ? channels.size()
                : Math.min(12, channels.size());
        for (int i = 0; i < limit; i++) {
            TvPlus.Channel channel = channels.get(i);
            boolean fav = favorites.contains(
                    String.valueOf(channel.number));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            Button open = button(channel.label() + " · "
                    + channel.category, BTN);
            open.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            open.setOnClickListener(v -> openTvPlusChannel(
                    channel.number, sink));
            row.addView(open);
            Button star = button(fav ? "★" : "☆",
                    fav ? ACC : BTN);
            star.setContentDescription((fav
                    ? "Desfavoritar " : "Favoritar ")
                    + channel.name);
            star.setOnClickListener(v -> {
                java.util.Set<String> favs = OrganizeTv
                        .decodeIds(prefs.getString(
                                TvPlus.KEY_FAVORITES, ""));
                String id = String.valueOf(channel.number);
                if (favs.contains(id)) favs.remove(id);
                else favs.add(id);
                prefs.edit().putString(TvPlus.KEY_FAVORITES,
                        OrganizeTv.encodeIds(favs)).apply();
                buildHomeHub(homeDecision());
            });
            row.addView(star);
            LinearLayout.LayoutParams rlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
            row.setLayoutParams(rlp);
            card.addView(row);
        }
        if (channels.isEmpty()) {
            card.addView(emptyState("Nenhum canal com esse"
                    + " nome na lista inicial."));
        }
        if (channels.size() > 12) {
            card.addView(navBtn(tvPlusShowAll
                    ? "Mostrar menos canais"
                    : "Mostrar todos os canais ("
                            + channels.size() + ")",
                    () -> {
                        tvPlusShowAll = !tvPlusShowAll;
                        buildHomeHub(homeDecision());
                    }));
        }
        boolean autoTune = prefs.getBoolean(
                TvPlus.KEY_AUTO_TUNE, true);
        card.addView(navBtn(autoTune
                ? "Sintonizar pelo número: ligado"
                : "Sintonizar pelo número: desligado",
                () -> {
                    prefs.edit().putBoolean(
                            TvPlus.KEY_AUTO_TUNE, !autoTune)
                            .apply();
                    buildHomeHub(homeDecision());
                }));
        return card;
    }

    /**
     * Abre o Samsung TV Plus (POST TVPLUS, reserva
     * ed.apps.launch) e tenta sintonizar pelo número.
     */
    private void openTvPlusChannel(int number,
                                   StatusSink sink) {
        vibrate();
        TvPlus.Channel channel = TvPlus.byNumber(number);
        String label = channel == null
                ? "canal " + number : channel.label();
        sink.show("Abrindo o Samsung TV Plus na TV"
                + (number > 0 ? " e tentando o " + label
                        : "") + "…", MUT);
        final String ip = tvIp;
        new Thread(() -> {
            int code = Scanner.launchApp(ip, TvPlus.APP_ID);
            Diag.log("tvplus", "abrir TVPLUS via POST"
                    + " /applications/TVPLUS: HTTP " + code);
            boolean opened = code >= 200 && code < 300;
            if (!opened) {
                WsClient client = ws;
                boolean sent = client != null
                        && client.isOpen() && wsPaired
                        && client.sendText(SamsungProtocol
                                .appLaunchMessage(
                                        TvPlus.APP_ID));
                Diag.log("tvplus", "reserva ed.apps.launch"
                        + " TVPLUS: "
                        + (sent ? "enviado" : "sem conexão"));
                opened = sent;
            }
            final boolean ok = opened;
            postUi(() -> {
                if (!ok) {
                    sink.show("Não consegui abrir o Samsung"
                            + " TV Plus agora. Confira se a TV"
                            + " está ligada/conectada e tente"
                            + " de novo, ou abra o TV Plus pelo"
                            + " Início da TV.", BAD);
                    return;
                }
                boolean autoTune = prefs.getBoolean(
                        TvPlus.KEY_AUTO_TUNE, true);
                if (number > 0 && autoTune) {
                    sink.show("TV Plus abrindo; em alguns"
                            + " segundos tento sintonizar o "
                            + label + " pelo número. Se não"
                            + " cair nele, selecione na tela"
                            + " da TV.", MUT);
                    ui.postDelayed(() -> {
                        for (String key
                                : TvPlus.tuneKeys(number)) {
                            sendKey(key);
                        }
                        Diag.log("tvplus", "sintonia tentada"
                                + " canal " + number
                                + " (sem confirmação da TV)");
                    }, 4000);
                } else {
                    sink.show("Samsung TV Plus aberto na TV"
                            + " ✓ Escolha o canal na tela dela.",
                            OK);
                }
            });
        }, "tvplus-open").start();
    }

    private LinearLayout nowPlayingSummaryCard(
            boolean castPlaying) {
        LinearLayout card = card();
        String label;
        if (castPlaying) {
            label = "▶ Tocando no Chromecast: "
                    + castPlayingTitle()
                    + "\nToque para pausar/avançar no Controle";
        } else {
            label = "▶ Tocando na TV: "
                    + (tvDetection == null ? ""
                            : tvDetection.appName)
                    + "\nToque para pausar/avançar no Controle";
        }
        homeNowPlayingView = text(label, 15, TXT, true);
        UiKit.ellipsize(homeNowPlayingView, 3);
        card.addView(homeNowPlayingView);
        card.setOnClickListener(v -> {
            vibrate();
            goSection("controle");
        });
        return card;
    }

    private View deviceCard(Scanner.Device d) {
        LinearLayout c = card();
        if (d.isTv()) {
            c.setBackground(tactileBg(TONAL_GREEN,
                    Theme.CARD_RADIUS_DP, OK));
            SamsungProtocol.TvInfo tv = d.tv;
            c.addView(text("📺 TV Samsung — toque para controlar", 17, OK, true));
            StringBuilder sb = new StringBuilder();
            sb.append(tv.displayName());
            if (tv.modelName != null && !tv.modelName.equals(tv.displayName()))
                sb.append(" · ").append(tv.modelName);
            sb.append("\nIP: ").append(d.ip);
            if (tv.powerState != null)
                sb.append(" · Estado: ").append("on".equalsIgnoreCase(tv.powerState)
                        ? "ligada" : tv.powerState);
            if (d.mac != null) sb.append("\nMAC: ").append(d.mac);
            TextView info = text(sb.toString(), 14, TXT, false);
            info.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            c.addView(info);
            c.setOnClickListener(v -> safeOpenRemote(d.ip, d.mac, tv.displayName(), true));
        } else {
            String title = d.hostname != null ? d.hostname : "Aparelho " + d.ip;
            c.addView(text(title, 16, TXT, true));
            StringBuilder sb = new StringBuilder("IP: ").append(d.ip);
            synchronized (d.openPorts) {
                if (!d.openPorts.isEmpty()) {
                    sb.append(" · Portas abertas: ");
                    for (int i = 0; i < d.openPorts.size(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(d.openPorts.get(i));
                    }
                }
            }
            if (d.mac != null) sb.append("\nMAC: ").append(d.mac);
            TextView info = text(sb.toString(), 13, MUT, false);
            info.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, 0);
            c.addView(info);
            c.setOnClickListener(v -> safeOpenRemote(d.ip, d.mac, null, false));
        }
        return c;
    }

    // ------------------------------------------------------------- Tela: controle

    private void safeOpenRemote(String ip, String mac, String model, boolean identified) {
        try {
            openRemote(ip, mac, model, identified);
        } catch (Throwable e) {
            Diag.logError("ui", "abrir controle falhou", e);
            toast("Não consegui abrir o controle (" + WsClient.describe(e) + ").");
        }
    }

    private void openRemote(String ip, String mac, String model, boolean identified) {
        // v3.9.0: já pareado NESTA TV = não reconecta (cada
        // reconexão é uma chance de a TV pedir autorização).
        boolean alreadyPaired = wsPaired && ws != null
                && ws.isOpen() && ip != null && ip.equals(tvIp);
        setCastSelected(false);
        // v3.8.0: trocar de TV não herda MAC/modelo da outra
        // (token/pin são por aparelho).
        if (ip != null && !ip.equals(tvIp)) {
            tvMac = null;
            tvModel = null;
            wsPaired = false;
        }
        tvIp = ip;
        tvIdentified = identified;
        if (mac != null) {
            String normalized = Pairing.normalizeMac(mac);
            tvMac = normalized != null ? normalized : mac;
        }
        if (model != null) tvModel = model;
        Diag.log("tv", "abrindo controle: "
                + Format.maskIp(ip) + " modelo=" + model
                + " identificada=" + identified);
        if (identified) {
            persistTv();
            DeviceList.Upsert up = DeviceList.upsert(
                    deviceRegistry, DeviceList.tvEntry(model,
                            model, ip, mac));
            if (up != null) {
                persistDeviceRegistry();
                selectDevice(up.entry.id, true);
            }
        }
        showRemoteScreen();
        if (alreadyPaired) {
            setStatus("Conectado à TV ✓ Pode usar os botões.", OK);
            Diag.log("ws", "controle reaberto sem reconectar"
                    + " (pareamento mantido)");
        } else {
            connectWs(true);
        }
        if (tvMac == null || tvModel == null) {
            final String targetIp = ip;
            new Thread(() -> {
                SamsungProtocol.TvInfo info = Scanner.fetchTvInfo(targetIp);
                if (info != null) {
                    postUi(() -> {
                        if (!targetIp.equals(tvIp)) return; // trocou de TV no meio
                        if (info.wifiMac != null && NetUtil.isValidMac(info.wifiMac)) {
                            tvMac = Pairing.normalizeMac(
                                    info.wifiMac);
                            // MAC aprendido depois do pareamento:
                            // token ganha a chave por MAC também.
                            backfillTokenKeys();
                        }
                        if (tvModel == null) tvModel = info.displayName();
                        if (info.isSamsungTv) {
                            // IP manual confirmado Samsung:
                            // entra na lista e vira o selecionado.
                            tvIdentified = true;
                            persistTv();
                            DeviceList.Upsert up =
                                    DeviceList.upsert(
                                            deviceRegistry,
                                            DeviceList.tvEntry(
                                                    info.displayName(),
                                                    info.modelName,
                                                    targetIp, tvMac));
                            if (up != null) {
                                persistDeviceRegistry();
                                selectDevice(up.entry.id, true);
                            }
                        } else if (tvIdentified || wsPaired) {
                            persistTv();
                        }
                    });
                }
            }, "tv-info").start();
        }
    }

    private void persistTv() {
        try {
            SharedPreferences.Editor e = prefs.edit().putString("tv_ip", tvIp);
            if (tvMac != null) e.putString("tv_mac", tvMac);
            if (tvModel != null) e.putString("tv_model", tvModel);
            e.apply();
            // v3.8.0: espelho no registro de aparelhos.
            if (tvIp != null) {
                DeviceList.upsert(deviceRegistry,
                        DeviceList.tvEntry(tvModel, tvModel,
                                tvIp, tvMac));
                persistDeviceRegistry();
            }
        } catch (Throwable ex) {
            Diag.logError("tv", "salvar TV falhou", ex);
        }
    }

    private void showRemoteScreen() {
        currentRenderer = this::showRemoteScreen;
        onRemindersScreen = false;
        onRemoteScreen = true;
        onDiagScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        LinearLayout root = column();

        root.addView(screenHeader(
                tvModel != null ? tvModel : "TV Samsung",
                advancedSettings ? tvIp
                        : "Controle da televisão · trocar de"
                                + " aparelho é no Início"));

        LinearLayout connCard = card();
        LinearLayout.LayoutParams clp = (LinearLayout.LayoutParams) connCard.getLayoutParams();
        clp.topMargin = dp(LayoutGrid.SPACE_MD);
        statusView = text(lastStatus.isEmpty() ? "Conectando à TV…" : lastStatus,
                14, lastStatusColor, false);
        connCard.addView(statusView);
        LinearLayout connRow = new LinearLayout(this);
        connRow.setOrientation(LinearLayout.HORIZONTAL);
        connRow.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        reconnectBtn = button("Reconectar", BTN);
        reconnectBtn.setOnClickListener(v -> {
            try { connectWs(true); }
            catch (Throwable e) {
                Diag.logError("ws", "reconectar falhou", e);
                setStatus("Não consegui tentar de novo (" + WsClient.describe(e)
                        + "). Feche e abra o app.", BAD);
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rlp.rightMargin = dp(LayoutGrid.SPACE_SM);
        reconnectBtn.setLayoutParams(rlp);
        connRow.addView(reconnectBtn);
        Button wol = button("Ligar TV", BTN);
        wol.setOnClickListener(v -> wakeTv());
        wol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        connRow.addView(wol);
        connCard.addView(connRow);
        if (!wsPaired || tvUnreachable || advancedSettings) {
            root.addView(connCard);
        }
        tvUnreachableCard = card();
        TextView unreachableText = text(tvUnreachableText(), 13, WARN,
                false);
        tvUnreachableCard.addView(unreachableText);
        tvUnreachableCard.addView(buttonRow(
                navBtn("⏻ Ligar TV (Wake-on-LAN)", this::wakeTv),
                navBtn("⚙️ Aparelhos e rede", this::showSettingsScreen)));
        tvUnreachableCard.setVisibility(
                tvUnreachable ? View.VISIBLE : View.GONE);
        root.addView(tvUnreachableCard);
        updateReconnectBtn();
        root.addView(tvNowPlayingCard());

        LinearLayout top = card();
        top.addView(sectionLabel("TV"));
        top.addView(buttonGrid(3,
                keyBtn("⏻ Ligar/Desl.", "KEY_POWER", POWER_BG),
                keyBtn("Fonte", "KEY_SOURCE", BTN),
                keyBtn("Menu", "KEY_MENU", BTN),
                keyBtn("⌂ Início", "KEY_HOME", BTN),
                keyBtn("← Voltar", "KEY_RETURN", BTN),
                keyBtn("Sair", "KEY_EXIT", BTN)));
        root.addView(top);

        LinearLayout dpad = card();
        Button up = keyBtn("▲", "KEY_UP", BTN);
        Button left = keyBtn("◀", "KEY_LEFT", BTN);
        Button ok = keyBtn("OK", "KEY_ENTER", ACC);
        Button right = keyBtn("▶", "KEY_RIGHT", BTN);
        Button down = keyBtn("▼", "KEY_DOWN", BTN);
        for (Button b : new Button[]{up, left, ok, right, down}) {
            b.setTextSize(18);
            b.setMinHeight(dp(64));
            b.setMinimumHeight(dp(64));
        }
        dpad.addView(sectionLabel("Controle"));
        ok.setOnLongClickListener(v -> { holdOk(this::setStatus); return true; });
        dpad.addView(buttonRow(spacer(), up, spacer()));
        dpad.addView(buttonRow(left, ok, right));
        dpad.addView(buttonRow(spacer(), down, spacer()));
        root.addView(dpad);
        root.addView(touchpadCard());

        LinearLayout vol = card();
        vol.addView(sectionLabel("Volume e canal"));
        vol.addView(buttonGrid(3,
                keyBtn("Vol −", "KEY_VOLDOWN", BTN),
                keyBtn("🔇 Mudo", "KEY_MUTE", BTN),
                keyBtn("Vol +", "KEY_VOLUP", BTN),
                keyBtn("Canal −", "KEY_CHDOWN", BTN),
                keyBtn("Canais", "KEY_CH_LIST", BTN),
                keyBtn("Canal +", "KEY_CHUP", BTN)));
        root.addView(vol);

        // v3.9.0: reprodução (play/pausa/avançar/voltar/
        // parar) mora só no cartão "Tocando na TV" acima;
        // Info continua aqui, sem duplicar o cartão.
        LinearLayout play = card();
        play.addView(buttonRow(
                keyBtn("ℹ️ Info do programa", "KEY_INFO", BTN)));
        root.addView(play);
        root.addView(cinemaCard(this::setStatus));
        // Controle gerencia o sistema selecionado (v3.1).
        LinearLayout manage = card();
        manage.addView(sectionLabel("Aplicativos da TV"));
        manage.addView(buttonRow(
                navBtn("▦ Apps da TV", this::showAppsScreen),
                navBtn("🧹 Fechar os outros apps",
                        this::confirmCloseOthers)));
        root.addView(manage);

        setScreen(scrollOf(root), "controle", "controle:tv");
    }

    // ------------- Tocando na TV Samsung (v3.9.0) -------------
    // Identifica o aplicativo aberto na TV (REST visible/
    // running dos appIds conhecidos) e controla a reprodução
    // pelas teclas do controle. Posição/duração: a API local
    // da Samsung NÃO informa dentro de Netflix/Prime/HBO/
    // YouTube; barra real arrastável só se o renderizador
    // DLNA/UPnP da TV responder com posição válida. Sem isso,
    // barra indeterminada + texto honesto. Nunca inventa.

    /**
     * Touchpad (v3.10.0): deslizar = setas com aceleração,
     * toque = OK, dois dedos = Voltar, segurar = Opções
     * (KEY_TOOLS). D-pad continua acima, acessível.
     */
    private LinearLayout touchpadCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Touchpad / Mouse da TV"));
        TouchpadGestures.Sensitivity sensitivity =
                TouchpadGestures.Sensitivity.parse(
                        prefs.getString(
                                TouchpadGestures
                                        .KEY_SENSITIVITY, null));
        TouchpadGestures.Mode mode = TouchpadGestures.Mode
                .parse(prefs.getString(
                        TouchpadGestures.KEY_MODE, null));
        card.addView(text(mode == TouchpadGestures.Mode.MOUSE
                ? "Modo Mouse: deslize para mover o ponteiro "
                        + "na TV, toque para clicar, dois dedos "
                        + "para clique direito, segure para "
                        + "opções. Se o ponteiro não aparecer "
                        + "nesta TV/app, troque para Setas — "
                        + "alguns aplicativos da TV só aceitam "
                        + "setas."
                : "Modo Setas: deslize para navegar (setas), "
                        + "toque para OK, dois dedos para "
                        + "voltar, segure para opções.",
                13, MUT, false));
        card.addView(buttonRow(
                navBtn(mode == TouchpadGestures.Mode.MOUSE
                                ? "🖱 Mouse: ligado"
                                : "🖱 Mouse",
                        () -> {
                            prefs.edit().putString(
                                    TouchpadGestures.KEY_MODE,
                                    TouchpadGestures.Mode.MOUSE
                                            .name()).apply();
                            Diag.log("mouse",
                                    "modo mouse ligado");
                            showRemoteScreen();
                        }),
                navBtn(mode == TouchpadGestures.Mode.ARROWS
                                ? "⬆ Setas: ligado"
                                : "⬆ Setas",
                        () -> {
                            prefs.edit().putString(
                                    TouchpadGestures.KEY_MODE,
                                    TouchpadGestures.Mode.ARROWS
                                            .name()).apply();
                            Diag.log("mouse",
                                    "modo setas ligado");
                            showRemoteScreen();
                        })));
        TouchpadView pad = new TouchpadView(this,
                dp(sensitivity.stepDp),
                new TouchpadView.Listener() {
                    @Override public void onTouchpadKey(
                            String key) {
                        vibrate();
                        Diag.log("touchpad", "tecla " + key);
                        sendKey(key);
                    }
                    @Override public void onMouseDelta(
                            float dx, float dy) {
                        sendMouseDelta(dx, dy, sensitivity);
                    }
                    @Override public void onMouseClick(
                            boolean left) {
                        sendMouseClick(left);
                    }
                });
        pad.setMode(mode);
        LinearLayout.LayoutParams padLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(240));
        padLp.topMargin = dp(LayoutGrid.SPACE_SM);
        pad.setLayoutParams(padLp);
        card.addView(pad);
        if (mode == TouchpadGestures.Mode.MOUSE) {
            card.addView(buttonRow(
                    navBtn("🖱 Clique", () ->
                            sendMouseClick(true)),
                    navBtn("Clique direito", () ->
                            sendMouseClick(false)),
                    navBtn("Opções", () -> sendKey(
                            TouchpadGestures.KEY_TOOLS))));
        } else {
            card.addView(buttonRow(
                    navBtn("← Voltar", () -> sendKey(
                            TouchpadGestures.KEY_RETURN)),
                    navBtn("OK", () -> sendKey(
                            TouchpadGestures.KEY_ENTER)),
                    navBtn("Opções", () -> sendKey(
                            TouchpadGestures.KEY_TOOLS))));
        }
        return card;
    }

    /**
     * Mouse (v3.11.0): acumula o delta do dedo, escala/limita
     * (TouchpadGestures.mouseDelta) e manda Move pelo canal
     * ProcessMouseDevice com throttle. Diagnóstico resumido:
     * 1ª linha + contagem a cada 50 movimentos, sem dados
     * sensíveis (só deltas).
     */
    private void sendMouseDelta(float dx, float dy,
            TouchpadGestures.Sensitivity sensitivity) {
        mouseAccX += dx;
        mouseAccY += dy;
        long now = System.currentTimeMillis();
        if (!TouchpadGestures.mouseMoveDue(mouseLastSentMs,
                now)) {
            return;
        }
        int[] delta = TouchpadGestures.mouseDelta(mouseAccX,
                mouseAccY, sensitivity);
        if (delta[0] == 0 && delta[1] == 0) return;
        mouseAccX = 0;
        mouseAccY = 0;
        mouseLastSentMs = now;
        WsClient client = ws;
        boolean sent = client != null && client.isOpen()
                && wsPaired && client.sendText(
                        SamsungProtocol.mouseMoveMessage(
                                delta[0], delta[1], now));
        mouseMovesSent++;
        if (mouseMovesSent == 1 || mouseMovesSent % 50 == 0) {
            Diag.log("mouse", "Move dx=" + delta[0] + " dy="
                    + delta[1] + " enviado=" + sent
                    + " (total " + mouseMovesSent
                    + ", touch da TV="
                    + (tvTouchEnabled ? "habilitado"
                            : "não anunciado") + ")");
        }
        if (!sent && mouseMovesSent == 1) {
            setStatus("Mouse: não estou conectado à TV — "
                    + "toque em Reconectar ou use o modo "
                    + "Setas.", BAD);
        }
    }

    private void sendMouseClick(boolean left) {
        vibrate();
        WsClient client = ws;
        boolean sent = client != null && client.isOpen()
                && wsPaired && client.sendText(
                        SamsungProtocol.mouseClickMessage(left));
        Diag.log("mouse", (left ? "LeftClick" : "RightClick")
                + " enviado=" + sent);
        setStatus(sent
                ? (left ? "Clique do mouse enviado ✓"
                        : "Clique direito enviado ✓")
                : "Mouse: não estou conectado à TV.", 
                sent ? OK : BAD);
    }

    private LinearLayout tvNowPlayingCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Tocando na TV"));
        tvNowPlayingTitle = text("Procurando o que está aberto"
                + " na TV…", 16, TXT, true);
        UiKit.ellipsize(tvNowPlayingTitle, 2);
        card.addView(tvNowPlayingTitle);
        tvNowPlayingBar = new SeekBar(this);
        tvNowPlayingBar.setMax(1000);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(LayoutGrid.SPACE_SM);
        tvNowPlayingBar.setLayoutParams(blp);
        tvNowPlayingBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,
                    int progress, boolean fromUser) {
                if (fromUser && tvDurationSec > 0
                        && tvNowPlayingTime != null) {
                    tvNowPlayingTime.setText(
                            TvNowPlaying.formatClock(
                                    progress / 1000.0
                                            * tvDurationSec)
                            + " / " + TvNowPlaying.formatClock(
                                    tvDurationSec)
                            + "  · solte para ir");
                }
            }
            @Override public void onStartTrackingTouch(
                    SeekBar bar) {
                tvBarDragging = true;
            }
            @Override public void onStopTrackingTouch(
                    SeekBar bar) {
                tvBarDragging = false;
                double fraction = bar.getProgress() / 1000.0;
                final String control = dlnaControlUrl;
                final double duration = tvDurationSec;
                if (control == null || duration <= 0) {
                    updateTvNowPlayingUi();
                    return;
                }
                tvLastCommand = "SEEK_DLNA";
                Diag.log("tv", TvNowPlaying.diagLine(tvDetection,
                        tvPositionSource, tvLastCommand));
                new Thread(() -> {
                    boolean ok = DlnaClient.seek(control,
                            fraction, duration);
                    postUi(() -> {
                        setStatus(ok
                                ? "Indo para "
                                        + Math.round(fraction * 100)
                                        + "% do vídeo ✓"
                                : "A TV não confirmou o avanço"
                                        + " pela barra; use ⏩"
                                        + " Avançar.", ok ? OK : MUT);
                        maybeProbeTvNowPlaying(true);
                    });
                }, "dlna-seek").start();
            }
        });
        card.addView(tvNowPlayingBar);
        tvNowPlayingIndeterminate = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        tvNowPlayingIndeterminate.setIndeterminate(true);
        tvNowPlayingIndeterminate.setLayoutParams(blp);
        card.addView(tvNowPlayingIndeterminate);
        tvNowPlayingTime = text("--:-- / --:--", 13, MUT, false);
        UiKit.tabular(tvNowPlayingTime);
        card.addView(tvNowPlayingTime);
        tvNowPlayingNote = text("", 13, MUT, false);
        tvNowPlayingNote.setPadding(0, dp(LayoutGrid.SPACE_XS),
                0, dp(LayoutGrid.SPACE_SM));
        card.addView(tvNowPlayingNote);
        tvToggleBtn = navBtn(
                TvNowPlaying.toggleLabel(tvPlayState),
                () -> sendTvPlaybackKey(
                        TvNowPlaying.toggleKey(tvPlayState)));
        card.addView(buttonRow(
                navBtn("⏪ Voltar", () -> sendTvPlaybackKey(
                        TvNowPlaying.KEY_REWIND)),
                tvToggleBtn,
                navBtn("⏩ Avançar", () -> sendTvPlaybackKey(
                        TvNowPlaying.KEY_FF)),
                navBtn("⏹ Parar", () -> sendTvPlaybackKey(
                        TvNowPlaying.KEY_STOP))));
        updateTvNowPlayingUi();
        maybeProbeTvNowPlaying(true);
        startTvNowPlayingTicker();
        return card;
    }

    /** Comando de reprodução na TV (tecla do controle). */
    private void sendTvPlaybackKey(String key) {
        tvLastCommand = key;
        tvPlayState = TvNowPlaying.stateAfterKey(key,
                tvPlayState);
        Diag.log("tv", TvNowPlaying.diagLine(tvDetection,
                tvPositionSource, key));
        sendKey(key);
        updateTvNowPlayingUi();
        ui.postDelayed(() -> maybeProbeTvNowPlaying(true), 1500);
    }

    private void startTvNowPlayingTicker() {
        if (tvNowPlayingTickerStarted) return;
        tvNowPlayingTickerStarted = true;
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (destroyed) return;
                try {
                    if (appForeground && onRemoteScreen) {
                        updateTvNowPlayingUi();
                        if (System.currentTimeMillis()
                                - tvNowPlayingProbeAtMs >= 5000) {
                            maybeProbeTvNowPlaying(false);
                        }
                    }
                } catch (Throwable e) {
                    Diag.logError("tv",
                            "relógio do Tocando na TV falhou", e);
                }
                ui.postDelayed(this, 1000);
            }
        }, 1000);
    }

    /**
     * Sondagem leve em segundo plano: aplicativos conhecidos
     * (sequencial, para no visível) + DLNA (descrição no
     * máximo a cada 60s se não expuser). Nunca trava a tela
     * nem inunda a rede: uma por vez, com respiro mínimo.
     */
    private void maybeProbeTvNowPlaying(boolean force) {
        final String ip = tvIp;
        if (ip == null || tvNowPlayingProbing) return;
        long now = System.currentTimeMillis();
        long minInterval = onRemoteScreen ? 4000 : 30000;
        if (!force && now - tvNowPlayingProbeAtMs
                < minInterval) {
            return;
        }
        tvNowPlayingProbing = true;
        tvNowPlayingProbeAtMs = now;
        new Thread(() -> {
            TvNowPlaying.Detection detection = null;
            DlnaClient.Reading reading = null;
            try {
                java.util.List<TvNowPlaying.Probe> probes =
                        new ArrayList<>();
                boolean foundVisible = false;
                for (TvNowPlaying.KnownApp app
                        : TvNowPlaying.knownApps()) {
                    if (foundVisible) break;
                    for (String appId : app.appIds) {
                        TvNowPlaying.Probe probe = Scanner
                                .nowPlayingProbe(ip, app.name,
                                        appId);
                        probes.add(probe);
                        if (Boolean.TRUE.equals(probe.visible)
                                || Boolean.TRUE.equals(
                                        probe.running)) {
                            foundVisible = Boolean.TRUE.equals(
                                    probe.visible);
                            break;
                        }
                    }
                }
                detection = TvNowPlaying.detect(probes);
                if (!ip.equals(dlnaControlIp)) {
                    dlnaControlIp = ip;
                    dlnaControlUrl = null;
                    dlnaCheckedAtMs = 0;
                }
                if (dlnaControlUrl == null
                        && System.currentTimeMillis()
                                - dlnaCheckedAtMs >= 60000) {
                    dlnaCheckedAtMs =
                            System.currentTimeMillis();
                    dlnaControlUrl =
                            DlnaClient.discoverControlUrl(ip);
                }
                if (dlnaControlUrl != null) {
                    reading = DlnaClient.readPosition(
                            dlnaControlUrl);
                }
            } catch (Throwable e) {
                Diag.logError("tv",
                        "sondar Tocando na TV falhou", e);
            }
            final TvNowPlaying.Detection result = detection;
            final DlnaClient.Reading dlna = reading;
            postUi(() -> {
                tvNowPlayingProbing = false;
                if (!ip.equals(tvIp)) return; // trocou de TV
                String before = tvDetection == null ? null
                        : tvDetection.appName;
                if (result != null) tvDetection = result;
                String after = tvDetection == null ? null
                        : tvDetection.appName;
                if (before == null ? after != null
                        : !before.equals(after)) {
                    tvPlayState = TvNowPlaying.PlayState.UNKNOWN;
                    Diag.log("tv", TvNowPlaying.diagLine(
                            tvDetection, tvPositionSource,
                            tvLastCommand));
                }
                if (dlna != null && dlna.hasRealPosition()) {
                    tvPositionSource =
                            TvNowPlaying.PositionSource.DLNA;
                    tvPositionSec = dlna.positionSec;
                    tvDurationSec = dlna.durationSec;
                    tvPositionAtMs =
                            System.currentTimeMillis();
                    tvPlayState = dlna.state;
                } else {
                    tvPositionSource =
                            TvNowPlaying.PositionSource.NONE;
                    tvPositionSec = -1;
                    tvDurationSec = -1;
                }
                updateTvNowPlayingUi();
                if (onHomeScreen && after != null) {
                    buildHomeHub(homeDecision());
                }
            });
        }, "tv-now-playing").start();
    }

    private void updateTvNowPlayingUi() {
        if (tvNowPlayingTitle == null || !onRemoteScreen) {
            return;
        }
        try {
            TvNowPlaying.BarMode mode = TvNowPlaying.barMode(
                    tvDetection, tvPositionSource, tvPositionSec,
                    tvDurationSec, tvPlayState);
            if (tvDetection != null && tvDetection.hasApp()) {
                tvNowPlayingTitle.setText(tvDetection.appName
                        + (tvDetection.visible
                                ? " aberto na TV"
                                : " rodando na TV"));
            } else if (mode == TvNowPlaying.BarMode.REAL) {
                tvNowPlayingTitle.setText(
                        "Reproduzindo na TV (DLNA)");
            } else if (tvDetection != null
                    && tvDetection.tvAnswered) {
                tvNowPlayingTitle.setText("Nenhum aplicativo"
                        + " conhecido aberto agora");
            } else {
                tvNowPlayingTitle.setText(
                        "A TV não respondeu à sondagem");
            }
            boolean real = mode == TvNowPlaying.BarMode.REAL;
            tvNowPlayingBar.setVisibility(
                    real ? View.VISIBLE : View.GONE);
            tvNowPlayingIndeterminate.setVisibility(
                    mode == TvNowPlaying.BarMode.INDETERMINATE
                            ? View.VISIBLE : View.GONE);
            if (real) {
                double shown = tvPositionSec;
                if (tvPlayState
                        == TvNowPlaying.PlayState.PLAYING
                        && tvPositionAtMs > 0) {
                    shown += (System.currentTimeMillis()
                            - tvPositionAtMs) / 1000.0;
                }
                shown = Math.min(shown, tvDurationSec);
                if (!tvBarDragging) {
                    tvNowPlayingBar.setProgress((int) Math.round(
                            TvNowPlaying.fraction(shown,
                                    tvDurationSec) * 1000));
                    tvNowPlayingTime.setText(
                            TvNowPlaying.formatClock(shown)
                            + " / " + TvNowPlaying.formatClock(
                                    tvDurationSec));
                }
                tvNowPlayingNote.setText("Posição informada"
                        + " pela TV (DLNA) — arraste a barra"
                        + " para adiantar ou retroceder.");
            } else if (mode
                    == TvNowPlaying.BarMode.INDETERMINATE) {
                tvNowPlayingTime.setText("--:-- / --:--");
                tvNowPlayingNote.setText(
                        TvNowPlaying.indeterminateNote(
                                tvDetection.appName));
            } else {
                tvNowPlayingTime.setText("--:-- / --:--");
                tvNowPlayingNote.setText(tvDetection != null
                        && tvDetection.tvAnswered
                        ? "Pode ser TV aberta, outro aplicativo"
                                + " ou o player da própria"
                                + " Samsung — a TV não diz qual."
                                + " Pausar/avançar/voltar pelos"
                                + " botões funciona do mesmo"
                                + " jeito."
                        : "Confira se a TV está ligada e no"
                                + " mesmo Wi-Fi. Os botões de"
                                + " reprodução funcionam quando"
                                + " ela responder.");
            }
            if (tvToggleBtn != null) {
                tvToggleBtn.setText(
                        TvNowPlaying.toggleLabel(tvPlayState));
            }
        } catch (Throwable e) {
            Diag.logError("tv",
                    "desenhar Tocando na TV falhou", e);
        }
    }

    private Button spacer() {
        Button b = new Button(this);
        b.setVisibility(View.INVISIBLE);
        b.setMinHeight(dp(LayoutGrid.TOUCH_MIN_DP));
        b.setMinimumHeight(dp(LayoutGrid.TOUCH_MIN_DP));
        b.setPadding(0, 0, 0, 0);
        return b;
    }

    private Button keyBtn(String label, String key, int bg) {
        Button b = button(label, bg);
        b.setOnClickListener(v -> sendKey(key));
        return b;
    }

    private interface StatusSink {
        void show(String msg, int color);
    }


    /**
     * Fila serial de abrir/buscar (v3.10.1): um pedido por vez,
     * os seguintes EXECUTAM EM ORDEM (antes o 2º era ignorado —
     * "pedido HBO ignorado porque abrir em andamento" no
     * diagnóstico real). Repetido/fila cheia avisam na tela e
     * no diagnóstico; nada some em silêncio. O trabalho deve
     * chamar finishLaunchJob() exatamente uma vez ao terminar.
     */
    private void enqueueLaunch(String key, String label,
                               StatusSink sink, Runnable job) {
        LaunchQueue.Result result = launchQueue.offer(key, label,
                job);
        switch (result.offer) {
            case START_NOW:
                job.run();
                break;
            case QUEUED:
                Diag.log("app", label + " entrou na fila (posição "
                        + result.position + ", depois de "
                        + launchQueue.runningLabel() + ")");
                sink.show(label + " entrou na fila (posição "
                        + result.position + ") — executa assim que "
                        + "o pedido atual terminar ✓", MUT);
                break;
            case DUPLICATE:
                Diag.log("app", label + " já está "
                        + (result.position == 0
                                ? "em andamento"
                                : "na fila (posição "
                                        + result.position + ")")
                        + "; não dupliquei");
                sink.show(label + " já está "
                        + (result.position == 0
                                ? "em andamento"
                                : "na fila (posição "
                                        + result.position + ")")
                        + " — não precisa pedir de novo.", MUT);
                break;
            default: // FULL
                Diag.log("app", label + " NÃO entrou: fila de "
                        + "abrir/buscar cheia ("
                        + launchQueue.pendingLabels() + ")");
                sink.show("Fila de pedidos cheia agora — espere "
                        + "os atuais terminarem e peça " + label
                        + " de novo.", BAD);
                break;
        }
    }

    /** Trabalho atual terminou: roda o próximo da fila, se houver. */
    private void finishLaunchJob() {
        LaunchQueue.Entry<Runnable> next = launchQueue.finish();
        if (next != null) {
            Diag.log("app", "fila: executando agora " + next.label);
            postUi(next.item);
        }
    }

    /**
     * Abre um app na TV pelo REST (POST /api/v2/applications/<id>),
     * serializado na fila de abrir/buscar (v3.10.1). Se a TV não
     * responder, repete uma vez depois de uma pausa curta.
     * Falha vira status, nunca crash.
     */
    private void launchTvApp(String label, String appId,
                             StatusSink sink) {
        vibrate();
        enqueueLaunch("tv:" + appId, "Abrir " + label, sink,
                () -> new Thread(() -> {
                    try {
                        int code = launchTvAppBlocking(label, appId,
                                sink);
                        showLaunchResult(label, code, sink);
                    } finally {
                        finishLaunchJob();
                    }
                }, "launch-app").start());
    }

    /** POST de abrir com 1 repetição; roda fora da UI. */
    private int launchTvAppBlocking(String label, String appId,
                                    StatusSink sink) {
        final String ip = tvIp;
        Diag.log("app", "Bruno pediu abrir " + label + " (" + appId
                + ") em " + Format.maskIp(ip));
        postUi(() -> sink.show("Abrindo " + label + " na TV…",
                MUT));
        int code = -1;
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                code = Scanner.launchApp(ip, appId);
                if (!TvApps.shouldRetryLaunch(code, attempt)) break;
                Diag.log("app", "abrir " + label + " sem resposta; "
                        + "TV pode estar ocupada, repetindo em 2,5s");
                postUi(() -> sink.show("A TV está ocupada agora "
                        + "(acabou de fechar/abrir apps?). Tentando "
                        + "abrir o " + label + " de novo…", MUT));
                try { Thread.sleep(2500); }
                catch (InterruptedException ignored) {}
            }
        } catch (Throwable e) {
            Diag.logError("app", "abrir " + label + " falhou", e);
        }
        return code;
    }

    private void showLaunchResult(String label, int result,
                                  StatusSink sink) {
        postUi(() -> {
            if (result >= 200 && result < 300) {
                sink.show(label + " aberto na TV ✓", OK);
            } else if (result == 404) {
                sink.show("A TV não achou o " + label + " instalado "
                        + "com esse código. Ele pode não estar "
                        + "instalado — veja em 🧩 Gerenciar apps.",
                        BAD);
            } else if (result == -1) {
                sink.show("A TV não respondeu para abrir o " + label
                        + ", mesmo tentando duas vezes. Espere alguns "
                        + "segundos (ela pode estar ocupada) e toque "
                        + "de novo.", BAD);
            } else {
                sink.show("Não consegui abrir o " + label
                        + " (HTTP " + result + "). A TV está ligada "
                        + "e no mesmo Wi-Fi?", BAD);
            }
        });
    }

    private void setStatus(String msg, int color) {
        lastStatus = msg;
        lastStatusColor = color;
        if (statusView != null && onRemoteScreen) {
            statusView.setText(msg);
            statusView.setTextColor(color);
        }
        // Na tela de apps, o estado da conexão também importa (mas não
        // atropela a mensagem do mapeamento enquanto ele roda).
        if (onAppsScreen && !appsLoading) setAppsStatus(msg, color);
        if (onManageScreen) setManageStatus(msg, color);
    }

    /** Aviso v1.9: TV que não respondeu, sem parecer pareamento perdido. */
    private String tvUnreachableText() {
        return "TV Samsung não respondeu — ela pode estar desligada. "
                + "Toque em Ligar TV (Wake-on-LAN) ou procure de novo. "
                + "O pareamento continua guardado. Para o sinal de "
                + "ligar funcionar, ative na TV: Configurações → Todas "
                + "as configurações → Conexão → Rede → Configurações "
                + "avançadas → Ligar com dispositivo móvel (o nome "
                + "pode variar um pouco).";
    }

    private void updateTvUnreachableUi() {
        if (tvUnreachableCard != null && onRemoteScreen) {
            tvUnreachableCard.setVisibility(
                    tvUnreachable ? View.VISIBLE : View.GONE);
        }
        if (appsWolRow != null && onAppsScreen) {
            appsWolRow.setVisibility(
                    tvUnreachable ? View.VISIBLE : View.GONE);
        }
    }

    private void updateReconnectBtn() {
        if (reconnectBtn != null) {
            reconnectBtn.setEnabled(!wsConnecting);
            reconnectBtn.setText(wsConnecting ? "Conectando…" : "Reconectar");
        }
    }


    // ------------------------------------------------- Tela: gerenciar apps

    private void setManageStatus(String msg, int color) {
        lastManageStatus = msg;
        lastManageStatusColor = color;
        if (manageStatusView != null && onManageScreen) {
            manageStatusView.setText(msg);
            manageStatusView.setTextColor(color);
        }
    }

    /**
     * v1.3: instalar/desinstalar dentro do que o Tizen permite.
     * Instalar: pedido direto à loja oficial pelo appId (PUT, catálogo)
     * ou pela tela Apps da TV com busca digitada no celular.
     * Desinstalar: só app baixado, pelo menu da TV (segurar OK > Excluir);
     * não existe API de desinstalar e pré-instalado não sai.
     */
    // ------------- Organizar minha TV (v3.9.0) -------------
    // Limpar a TV e instalar só o que usa, dentro do oficial:
    // baixado sai pela interface da TV (guiado + confirma por
    // sondagem), pré-instalado só perde o atalho da Home,
    // instalar abre a página da loja e confirma na TV.

    private OrganizeTv.Marks organizeMarks() {
        OrganizeTv.Marks marks = new OrganizeTv.Marks();
        marks.favorites.addAll(OrganizeTv.decodeIds(
                prefs.getString(OrganizeTv.KEY_FAVORITES, "")));
        marks.remove.addAll(OrganizeTv.decodeIds(
                prefs.getString(OrganizeTv.KEY_REMOVE, "")));
        marks.hidden.addAll(OrganizeTv.decodeIds(
                prefs.getString(OrganizeTv.KEY_HIDDEN, "")));
        return marks;
    }

    private void persistOrganizeMarks(OrganizeTv.Marks marks) {
        prefs.edit()
                .putString(OrganizeTv.KEY_FAVORITES,
                        OrganizeTv.encodeIds(marks.favorites))
                .putString(OrganizeTv.KEY_REMOVE,
                        OrganizeTv.encodeIds(marks.remove))
                .putString(OrganizeTv.KEY_HIDDEN,
                        OrganizeTv.encodeIds(marks.hidden))
                .apply();
    }

    /** Mapeados (instalados) + catálogo conhecido. */
    private java.util.List<OrganizeTv.Candidate>
            organizeCandidates() {
        java.util.Map<String, OrganizeTv.Candidate> byName =
                new java.util.LinkedHashMap<>();
        for (TvApps.TvApp app : TvApps.catalog()) {
            byName.putIfAbsent(
                    TvApps.normalize(app.displayName()),
                    new OrganizeTv.Candidate(
                            app.displayName(), app.appId, false));
        }
        for (TvApps.TvApp app : tvApps) {
            byName.put(TvApps.normalize(app.displayName()),
                    new OrganizeTv.Candidate(
                            app.displayName(), app.appId, true));
        }
        java.util.List<OrganizeTv.Candidate> out =
                new ArrayList<>(byName.values());
        out.sort((a, b) -> TvApps.normalize(a.name)
                .compareTo(TvApps.normalize(b.name)));
        return out;
    }

    private void setOrganizeStatus(String msg, int color) {
        lastOrganizeStatus = msg;
        lastOrganizeStatusColor = color;
        if (onManageScreen) setManageStatus(msg, color);
    }

    private void showOrganizeScreen() {
        currentRenderer = this::showOrganizeScreen;
        onManageScreen = true;
        onRemindersScreen = false;
        onRemoteScreen = false;
        onAppsScreen = false;
        onDiagScreen = false;
        LinearLayout root = column();
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("← Controle", BTN);
        back.setOnClickListener(v -> showRemoteScreen());
        header.addView(back);
        header.addView(text("  🧹 Organizar minha TV\n  "
                + (tvModel != null ? tvModel : "TV Samsung"),
                16, TXT, true));
        root.addView(header);

        LinearLayout intro = card();
        intro.addView(sectionLabel("Limpar e deixar só o"
                + " que você usa"));
        intro.addView(text("Marque cada aplicativo: ★ uso,"
                + " Remover ou Ocultar. Depois toque em"
                + " Começar organização: eu guio um por um"
                + " aqui no celular, com as teclas da TV, e"
                + " confirmo o resultado.\n\n"
                + "Limites honestos da Samsung: aplicativo"
                + " que já veio na TV (pré-instalado, como"
                + " Netflix/YouTube) NÃO pode ser"
                + " desinstalado — só dá para tirar o atalho"
                + " da tela inicial dela. Aplicativo baixado"
                + " sai pelo menu da própria TV (guiado"
                + " aqui). Instalar abre a página na loja da"
                + " TV e você confirma Instalar + OK nela"
                + " (pode pedir login da conta Samsung).",
                14, TXT, false));
        LinearLayout.LayoutParams introLp =
                (LinearLayout.LayoutParams)
                        intro.getLayoutParams();
        introLp.topMargin = dp(LayoutGrid.SPACE_LG);
        root.addView(intro);

        LinearLayout statusCard = card();
        manageStatusView = text(lastOrganizeStatus.isEmpty()
                ? "Marque os aplicativos e toque em Começar"
                        + " organização."
                : lastOrganizeStatus, 14,
                lastOrganizeStatusColor, false);
        statusCard.addView(manageStatusView);
        root.addView(statusCard);
        root.addView(tvKeysCard());

        // Fila em andamento (guia do item atual).
        if (organizeQueue != null
                && organizeQueue.active() != null) {
            root.addView(organizeActiveCard());
        }

        LinearLayout actions = card();
        actions.addView(sectionLabel("Organização"));
        actions.addView(text(organizeQueue == null
                ? "A fila monta nesta ordem: remover"
                        + " baixados, tirar atalhos de"
                        + " pré-instalados, instalar favoritos"
                        + " que faltam."
                : organizeQueue.summary(), 13, MUT, false));
        actions.addView(buttonRow(
                navBtn("▶ Começar organização",
                        this::startOrganizeQueue),
                navBtn("🔄 Atualizar lista da TV", () -> {
                    loadTvApps();
                    setOrganizeStatus("Mapeando os"
                            + " aplicativos da TV… volte aqui"
                            + " em alguns segundos.", MUT);
                })));
        actions.addView(buttonRow(
                navBtn("🧹 Fechar abertos que não uso",
                        this::closeUnusedApps),
                navBtn(prefs.getBoolean(
                                OrganizeTv.KEY_SHOW_ALL, false)
                        ? "👁 Grade: mostrando todos"
                        : "👁 Grade: só favoritos",
                        () -> {
                            boolean showAll = !prefs.getBoolean(
                                    OrganizeTv.KEY_SHOW_ALL,
                                    false);
                            prefs.edit().putBoolean(
                                    OrganizeTv.KEY_SHOW_ALL,
                                    showAll).apply();
                            Diag.log("organizar",
                                    "grade mostrar todos="
                                            + showAll);
                            showOrganizeScreen();
                        })));
        root.addView(actions);
        root.addView(optimizeCard());

        // Lista com marcas.
        OrganizeTv.Marks marks = organizeMarks();
        LinearLayout list = card();
        list.addView(sectionLabel("Aplicativos (marque o"
                + " que você usa)"));
        for (OrganizeTv.Candidate candidate
                : organizeCandidates()) {
            list.addView(organizeRow(candidate, marks));
        }
        root.addView(list);
        root.addView(diagButton());
        setScreen(scrollOf(root), "configuracoes",
                "configuracoes:organizar");
        Diag.log("organizar", "Bruno abriu Organizar minha TV"
                + " (mapeados=" + tvApps.size() + ")");
    }

    private LinearLayout organizeRow(
            OrganizeTv.Candidate candidate,
            OrganizeTv.Marks marks) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(LayoutGrid.SPACE_MD);
        row.setLayoutParams(rlp);
        OrganizeTv.Mark mark = marks.markOf(candidate.appId);
        String state = candidate.installed
                ? "instalado na TV" : "não detectado na TV";
        if (OrganizeTv.likelyPreinstalled(candidate.name)) {
            state += " · pré-instalado provável";
        }
        row.addView(text(candidate.name + " — " + state
                + (mark == OrganizeTv.Mark.NONE ? ""
                        : " · " + OrganizeTv.markLabel(mark)),
                15, TXT, mark != OrganizeTv.Mark.NONE));
        row.addView(buttonRow(
                organizeMarkBtn("★ Uso", candidate,
                        OrganizeTv.Mark.FAVORITE, mark),
                organizeMarkBtn("Remover", candidate,
                        OrganizeTv.Mark.REMOVE, mark),
                organizeMarkBtn("Ocultar", candidate,
                        OrganizeTv.Mark.HIDE, mark)));
        return row;
    }

    private Button organizeMarkBtn(String label,
            OrganizeTv.Candidate candidate,
            OrganizeTv.Mark wanted, OrganizeTv.Mark current) {
        Button b = button(label,
                current == wanted ? ACC : BTN);
        b.setOnClickListener(v -> {
            vibrate();
            OrganizeTv.Marks marks = organizeMarks();
            // Tocar de novo na mesma marca limpa.
            marks.setMark(candidate.appId,
                    current == wanted
                            ? OrganizeTv.Mark.NONE : wanted);
            persistOrganizeMarks(marks);
            Diag.log("organizar", candidate.name + " marcado="
                    + OrganizeTv.markLabel(
                            marks.markOf(candidate.appId)));
            if (wanted == OrganizeTv.Mark.REMOVE
                    && OrganizeTv.likelyPreinstalled(
                            candidate.name)
                    && current != wanted) {
                setOrganizeStatus(
                        OrganizeTv.preinstalledWarning(
                                candidate.name), WARN);
            }
            showOrganizeScreen();
        });
        return b;
    }

    private void startOrganizeQueue() {
        organizeQueue = OrganizeTv.Queue.build(
                organizeCandidates(), organizeMarks());
        Diag.log("organizar", "fila montada: "
                + organizeQueue.items.size() + " item(ns)");
        if (organizeQueue.isEmpty()) {
            setOrganizeStatus(organizeQueue.summary(), MUT);
            showOrganizeScreen();
            return;
        }
        OrganizeTv.Item first = organizeQueue.next();
        Diag.log("organizar",
                OrganizeTv.diagLine("começou", first));
        setOrganizeStatus("Começando: "
                + OrganizeTv.actionLabel(first.action) + " — "
                + first.candidate.name + ". Siga o passo a"
                + " passo abaixo.", MUT);
        showOrganizeScreen();
    }

    private LinearLayout organizeActiveCard() {
        OrganizeTv.Item item = organizeQueue.active();
        LinearLayout card = card();
        card.addView(sectionLabel("Agora: "
                + OrganizeTv.actionLabel(item.action) + " — "
                + item.candidate.name));
        card.addView(text(OrganizeTv.guideFor(item),
                14, TXT, false));
        // Rotas em cascata para a tela certa da TV.
        if (item.action
                == OrganizeTv.Action.INSTALL_GUIDED) {
            card.addView(navBtn("🛒 Abrir página na loja"
                    + " da TV", () -> openInstallPage(item)));
        } else {
            card.addView(buttonRow(
                    navBtn("1 · Abrir Apps na TV"
                            + " (Início)", () -> {
                        Diag.log("organizar",
                                OrganizeTv.diagLine(
                                        "rota KEY_HOME", item));
                        sendKey("KEY_HOME");
                        setOrganizeStatus("Enviei o Início"
                                + " pra TV. Com as setas, vá"
                                + " até Apps e aperte OK; se"
                                + " não abrir, tente a rota 2.",
                                MUT);
                        showOrganizeScreen();
                    }),
                    navBtn("2 · Apps direto", () -> {
                        Diag.log("organizar",
                                OrganizeTv.diagLine(
                                        "rota KEY_APP_LIST",
                                        item));
                        sendKey("KEY_APP_LIST");
                        setOrganizeStatus("Enviei o comando"
                                + " de Apps direto. Veja se a"
                                + " tela de aplicativos abriu"
                                + " na TV.", MUT);
                        showOrganizeScreen();
                    })));
        }
        // Teclas remotas sem controle físico.
        card.addView(buttonRow(spacer(),
                manageKeyBtn("▲", "KEY_UP", BTN), spacer()));
        card.addView(buttonRow(
                manageKeyBtn("◀", "KEY_LEFT", BTN),
                manageKeyBtn("OK", "KEY_ENTER", ACC),
                manageKeyBtn("▶", "KEY_RIGHT", BTN)));
        card.addView(buttonRow(spacer(),
                manageKeyBtn("▼", "KEY_DOWN", BTN), spacer()));
        Button hold = button("👆 Segurar OK — menu do"
                + " aplicativo", ACC);
        hold.setOnClickListener(
                v -> holdOk(this::setOrganizeStatus));
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(LayoutGrid.SPACE_MD);
        hold.setLayoutParams(hlp);
        card.addView(hold);
        card.addView(buttonRow(
                manageKeyBtn("← Voltar", "KEY_RETURN", BTN),
                manageKeyBtn("⌂ Início", "KEY_HOME", BTN),
                manageKeyBtn("Opções", "KEY_TOOLS", BTN)));
        card.addView(buttonRow(
                navBtn(organizePolling
                                ? "Verificando na TV…"
                                : "✅ Já confirmei — verificar",
                        () -> verifyOrganizeItem(item)),
                navBtn("Pular este", () -> {
                    Diag.log("organizar", OrganizeTv.diagLine(
                            "pulado", item));
                    organizeQueue.finishActive(
                            OrganizeTv.ItemState.SKIPPED,
                            "pulado pelo Bruno");
                    advanceOrganizeQueue();
                })));
        card.addView(navBtn("✖ Cancelar organização", () -> {
            Diag.log("organizar", "fila cancelada pelo Bruno");
            organizeQueue = null;
            setOrganizeStatus("Organização cancelada. As"
                    + " marcas continuam guardadas.", MUT);
            showOrganizeScreen();
        }));
        return card;
    }

    private void openInstallPage(OrganizeTv.Item item) {
        final String ip = tvIp;
        Diag.log("organizar",
                OrganizeTv.diagLine("abrir loja (PUT)", item));
        setOrganizeStatus("Abrindo a página do "
                + item.candidate.name + " na loja da TV…",
                MUT);
        new Thread(() -> {
            int code = Scanner.installApp(ip,
                    item.candidate.appId);
            postUi(() -> {
                Diag.log("organizar", OrganizeTv.diagLine(
                        "loja HTTP " + code, item));
                if (code == 404) {
                    // Indisponível p/ modelo/região: marca e
                    // avança, sem item quebrado em loop.
                    organizeQueue.finishActive(
                            OrganizeTv.ItemState.FAILED,
                            "indisponível na loja desta TV"
                                    + " (HTTP 404); buscar"
                                    + " manualmente na loja");
                    setOrganizeStatus(TvApps
                            .installResultMessage(
                                    item.candidate.name, code),
                            BAD);
                    advanceOrganizeQueue();
                    return;
                }
                setOrganizeStatus(TvApps.installResultMessage(
                        item.candidate.name, code),
                        code >= 200 && code < 300 ? OK : BAD);
                showOrganizeScreen();
            });
        }, "organize-install").start();
    }

    /**
     * Confirma na TV por sondagem leve (3s, até 60s):
     * exclusão = appId responde 404; instalação = 200;
     * atalho da Home não tem como sondar — confirmação do
     * Bruno vale, registrada como tal.
     */
    private void verifyOrganizeItem(OrganizeTv.Item item) {
        if (organizePolling) return;
        if (item.action
                == OrganizeTv.Action.REMOVE_SHORTCUT) {
            OrganizeTv.Marks marks = organizeMarks();
            marks.setMark(item.candidate.appId,
                    OrganizeTv.Mark.HIDE);
            persistOrganizeMarks(marks);
            Diag.log("organizar", OrganizeTv.diagLine(
                    "atalho confirmado pelo Bruno (sem"
                            + " sondagem possível)", item));
            organizeQueue.finishActive(
                    OrganizeTv.ItemState.DONE,
                    "atalho tirado da Home (confirmado pelo"
                            + " Bruno); app continua instalado");
            advanceOrganizeQueue();
            return;
        }
        final String ip = tvIp;
        organizePolling = true;
        setOrganizeStatus("Verificando na TV se o "
                + item.candidate.name
                + (item.action
                        == OrganizeTv.Action.UNINSTALL_GUIDED
                        ? " sumiu…" : " apareceu instalado…"),
                MUT);
        showOrganizeScreen();
        new Thread(() -> {
            long start = System.currentTimeMillis();
            OrganizeTv.PollDecision decision =
                    OrganizeTv.PollDecision.WAITING;
            int lastCode = -1;
            while (decision
                    == OrganizeTv.PollDecision.WAITING) {
                TvNowPlaying.Probe probe = Scanner
                        .nowPlayingProbe(ip,
                                item.candidate.name,
                                item.candidate.appId);
                lastCode = probe.httpCode;
                long elapsed = System.currentTimeMillis()
                        - start;
                decision = item.action
                        == OrganizeTv.Action.UNINSTALL_GUIDED
                        ? OrganizeTv.decideUninstall(lastCode,
                                elapsed, 60000)
                        : OrganizeTv.decideInstall(lastCode,
                                elapsed, 60000);
                if (decision
                        == OrganizeTv.PollDecision.WAITING) {
                    try { Thread.sleep(3000); }
                    catch (InterruptedException ignored) {}
                }
            }
            final OrganizeTv.PollDecision result = decision;
            final int code = lastCode;
            postUi(() -> {
                organizePolling = false;
                Diag.log("organizar", OrganizeTv.diagLine(
                        "sondagem HTTP " + code + " -> "
                                + result, item));
                if (result == OrganizeTv.PollDecision.GONE) {
                    tvApps.removeIf(a -> item.candidate.appId
                            .equals(a.appId));
                    OrganizeTv.Marks marks = organizeMarks();
                    marks.setMark(item.candidate.appId,
                            OrganizeTv.Mark.NONE);
                    persistOrganizeMarks(marks);
                    organizeQueue.finishActive(
                            OrganizeTv.ItemState.DONE,
                            "desinstalado confirmado na TV");
                    setOrganizeStatus(item.candidate.name
                            + " desinstalado ✓ (a TV confirmou"
                            + " que ele sumiu)", OK);
                    advanceOrganizeQueue();
                } else if (result
                        == OrganizeTv.PollDecision.PRESENT) {
                    boolean known = false;
                    for (TvApps.TvApp a : tvApps) {
                        if (item.candidate.appId
                                .equals(a.appId)) {
                            known = true;
                        }
                    }
                    if (!known) {
                        tvApps.add(new TvApps.TvApp(
                                item.candidate.appId,
                                item.candidate.name));
                    }
                    organizeQueue.finishActive(
                            OrganizeTv.ItemState.DONE,
                            "instalado confirmado na TV");
                    setOrganizeStatus(item.candidate.name
                            + " instalado ✓", OK);
                    advanceOrganizeQueue();
                } else {
                    // Timeout honesto: item continua ativo
                    // p/ verificar de novo ou pular.
                    setOrganizeStatus(item.action
                            == OrganizeTv.Action
                                    .UNINSTALL_GUIDED
                            ? OrganizeTv.uninstallTimeoutText(
                                    item.candidate.name)
                            : OrganizeTv.installTimeoutText(
                                    item.candidate.name),
                            WARN);
                    showOrganizeScreen();
                }
            });
        }, "organize-verify").start();
    }

    private void advanceOrganizeQueue() {
        OrganizeTv.Item next = organizeQueue == null ? null
                : organizeQueue.next();
        if (next == null) {
            setOrganizeStatus("TV organizada ✓ "
                    + (organizeQueue == null ? ""
                            : organizeQueue.summary())
                    + " A grade de aplicativos mostra só os"
                    + " favoritos (Mostrar todos volta tudo).",
                    OK);
            Diag.log("organizar", "fila terminou: "
                    + (organizeQueue == null ? ""
                            : organizeQueue.summary()));
        } else {
            Diag.log("organizar",
                    OrganizeTv.diagLine("próximo", next));
            setOrganizeStatus("Próximo: "
                    + OrganizeTv.actionLabel(next.action)
                    + " — " + next.candidate.name + ".", MUT);
        }
        showOrganizeScreen();
    }

    /** Fecha abertos que não são favoritos nem o tocando. */
    private void closeUnusedApps() {
        OrganizeTv.Marks marks = organizeMarks();
        java.util.List<TvApps.TvApp> toClose = new ArrayList<>();
        for (TvApps.TvApp app : TvApps.runningApps(tvApps)) {
            if (marks.favorites.contains(app.appId)) continue;
            if (tvDetection != null
                    && app.appId.equals(tvDetection.appId)) {
                continue;
            }
            toClose.add(app);
        }
        if (toClose.isEmpty()) {
            setOrganizeStatus("Nenhum aplicativo aberto fora"
                    + " dos favoritos agora (atualize a lista"
                    + " da TV se acabou de abrir algo).", MUT);
            showOrganizeScreen();
            return;
        }
        Diag.log("organizar", "fechar abertos não usados: "
                + toClose.size());
        setOrganizeStatus("Fechando " + toClose.size()
                + " aplicativo(s) aberto(s) que você não usa…",
                MUT);
        closeApps(toClose, null);
        showOrganizeScreen();
    }

    /** Checklist "Otimizar TV" (junto do Organizar). */
    private LinearLayout optimizeCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("⚡ Otimizar TV"
                + " (limpa e ágil)"));
        card.addView(text(OptimizeTv.LIMITS_TEXT, 13, MUT,
                false));
        OptimizeTv.Progress progress = optimizeProgress();
        java.util.List<OptimizeTv.Item> items =
                OptimizeTv.items();
        TextView summary = text(OptimizeTv.summary(items,
                progress), 13, TXT, true);
        summary.setPadding(0, dp(LayoutGrid.SPACE_SM), 0,
                dp(LayoutGrid.SPACE_SM));
        card.addView(summary);
        OptimizeTv.Item next = OptimizeTv.nextPending(items,
                progress);
        for (OptimizeTv.Item item : items) {
            boolean done = progress.isDone(item.id);
            boolean skipped = progress.isSkipped(item.id);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(LayoutGrid.SPACE_MD);
            row.setLayoutParams(rlp);
            row.addView(text((done ? "✅ " : skipped ? "⏭ "
                            : next != null
                                    && next.id.equals(item.id)
                                    ? "▶ " : "• ")
                    + item.title, 15, TXT,
                    next != null && next.id.equals(item.id)));
            row.addView(text(item.menuPath + "\n" + item.note,
                    13, MUT, false));
            java.util.List<Button> buttons = new ArrayList<>();
            if (item.routeKey != null) {
                buttons.add(navBtn("📺 " + item.routeLabel,
                        () -> {
                            Diag.log("otimizar", "rota "
                                    + item.routeKey + " p/ "
                                    + item.id);
                            sendKey(item.routeKey);
                            setOrganizeStatus("Abri a tela na"
                                    + " TV (" + item.routeLabel
                                    + "). Caminho: "
                                    + item.menuPath
                                    + " Use as setas do cartão"
                                    + " do item atual ou do"
                                    + " Controle.", MUT);
                            showOrganizeScreen();
                        }));
            }
            buttons.add(navBtn(done ? "✅ Feito (desfazer)"
                    : "✅ Marcar feito", () -> {
                OptimizeTv.Progress p = optimizeProgress();
                if (p.isDone(item.id)) p.done.remove(item.id);
                else p.markDone(item.id);
                persistOptimizeProgress(p);
                Diag.log("otimizar", item.id + " feito="
                        + p.isDone(item.id));
                showOrganizeScreen();
            }));
            buttons.add(navBtn(skipped ? "⏭ Pulado (voltar)"
                    : "Pular", () -> {
                OptimizeTv.Progress p = optimizeProgress();
                if (p.isSkipped(item.id)) {
                    p.skipped.remove(item.id);
                } else {
                    p.markSkipped(item.id);
                }
                persistOptimizeProgress(p);
                Diag.log("otimizar", item.id + " pulado="
                        + p.isSkipped(item.id));
                showOrganizeScreen();
            }));
            row.addView(buttonRow(buttons.toArray(
                    new Button[0])));
            card.addView(row);
        }
        // Teclas p/ navegar nos menus sem controle físico.
        card.addView(text("Teclas para os menus da TV:",
                13, MUT, true));
        card.addView(buttonRow(spacer(),
                manageKeyBtn("▲", "KEY_UP", BTN), spacer()));
        card.addView(buttonRow(
                manageKeyBtn("◀", "KEY_LEFT", BTN),
                manageKeyBtn("OK", "KEY_ENTER", ACC),
                manageKeyBtn("▶", "KEY_RIGHT", BTN)));
        card.addView(buttonRow(spacer(),
                manageKeyBtn("▼", "KEY_DOWN", BTN), spacer()));
        card.addView(buttonRow(
                manageKeyBtn("← Voltar", "KEY_RETURN", BTN),
                manageKeyBtn("⌂ Início", "KEY_HOME", BTN),
                manageKeyBtn("Menu", "KEY_MENU", BTN)));
        return card;
    }

    private OptimizeTv.Progress optimizeProgress() {
        OptimizeTv.Progress progress =
                new OptimizeTv.Progress();
        progress.done.addAll(OrganizeTv.decodeIds(
                prefs.getString(OptimizeTv.KEY_DONE, "")));
        progress.skipped.addAll(OrganizeTv.decodeIds(
                prefs.getString(OptimizeTv.KEY_SKIPPED, "")));
        return progress;
    }

    private void persistOptimizeProgress(
            OptimizeTv.Progress progress) {
        prefs.edit()
                .putString(OptimizeTv.KEY_DONE,
                        OrganizeTv.encodeIds(progress.done))
                .putString(OptimizeTv.KEY_SKIPPED,
                        OrganizeTv.encodeIds(progress.skipped))
                .apply();
    }

    /** Teclas da TV num cartão só (Gerenciar/Organizar). */
    private LinearLayout tvKeysCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Teclas da TV"));
        card.addView(buttonRow(spacer(),
                manageKeyBtn("▲", "KEY_UP", BTN), spacer()));
        card.addView(buttonRow(
                manageKeyBtn("◀", "KEY_LEFT", BTN),
                manageKeyBtn("OK", "KEY_ENTER", ACC),
                manageKeyBtn("▶", "KEY_RIGHT", BTN)));
        card.addView(buttonRow(spacer(),
                manageKeyBtn("▼", "KEY_DOWN", BTN), spacer()));
        card.addView(buttonRow(
                manageKeyBtn("← Voltar", "KEY_RETURN", BTN),
                manageKeyBtn("⌂ Início", "KEY_HOME", BTN),
                manageKeyBtn("Menu", "KEY_MENU", BTN)));
        return card;
    }

    private void showManageScreen() {
        showManageScreen(null);
    }

    /** uninstallAppName != null: abre direto no cartão Desinstalar (v1.5). */
    private void showManageScreen(String uninstallAppName) {
        currentRenderer = () -> showManageScreen(uninstallAppName);
        onManageScreen = true;
        onRemindersScreen = false;
        onRemoteScreen = false;
        onAppsScreen = false;
        onDiagScreen = false;
        LinearLayout root = column();

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("← Controle", BTN);
        back.setOnClickListener(v -> showRemoteScreen());
        header.addView(back);
        header.addView(text("  ⬇️ Instalar na TV\n  "
                + (tvModel != null ? tvModel : "TV Samsung") + " · " + tvIp,
                16, TXT, true));
        root.addView(header);

        LinearLayout statusCard = card();
        LinearLayout.LayoutParams slp = (LinearLayout.LayoutParams)
                statusCard.getLayoutParams();
        slp.topMargin = dp(LayoutGrid.SPACE_LG);
        manageStatusView = text(lastManageStatus.isEmpty()
                ? (wsPaired ? "Conectado à TV ✓" : lastStatus)
                : lastManageStatus, 14,
                lastManageStatus.isEmpty() ? MUT : lastManageStatusColor, false);
        statusCard.addView(manageStatusView);
        root.addView(statusCard);

        // ---- Instalar direto pelo catálogo (PUT na loja oficial)
        LinearLayout install = card();
        install.addView(text("⬇️ INSTALAR DIRETO DA LOJA SAMSUNG", 13, MUT, true));
        TextView installInfo = text("Toque em Instalar e a PÁGINA do app "
                + "abre na TV (descobrimos no seu teste: o pedido não "
                + "instala sozinho). Aí use as setas + OK grande aqui "
                + "embaixo para selecionar Instalar na tela da TV e "
                + "confirmar. Baixar app novo pode exigir a conta Samsung "
                + "logada na TV — se ela pedir login, faça o login nela.\n\n"
                + "Você pode tocar em vários apps: eles entram numa fila, "
                + "um por vez. Eu confiro por ~20 segundos se instalou; "
                + "se ainda não, guardo como pendente e reconfiro depois "
                + "(botão abaixo ou ao abrir ▦ Apps).\n\n"
                + "Netflix, YouTube, HBO Max e Prime Video você já tem. "
                + "O Samsung TV Plus já vem na TV. Globoplay, Pluto TV e "
                + "TikTok não têm código que funcione na sua TV (o do "
                + "Globoplay deu erro duas vezes): procure eles na loja, "
                + "no passo a passo abaixo.",
                14, TXT, false);
        installInfo.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_MD));
        install.addView(installInfo);
        for (TvApps.InstallApp app : TvApps.installCatalog()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            names.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            names.addView(text(app.name
                    + (app.experimental ? " (experimental)" : ""), 15, TXT, false));
            names.addView(text(app.note, 12, MUT, false));
            row.addView(names);
            Button inst = button("Instalar", ACC);
            final TvApps.InstallApp chosen = app;
            inst.setOnClickListener(v -> confirmInstall(chosen));
            row.addView(inst);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(LayoutGrid.SPACE_SM);
            row.setLayoutParams(rlp);
            install.addView(row);
        }
        queueStatusView = text(TvApps.queueStatusText(
                installQueue.currentName(), installQueue.waitingNames()),
                13, MUT, false);
        queueStatusView.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_SM));
        install.addView(queueStatusView);
        install.addView(buttonRow(
                queueBtn("✖ Cancelar fila", v -> cancelInstallQueue()),
                queueBtn("🔍 Verificar pendentes",
                        v -> verifyPendingInstalls(this::setManageStatus))));
        install.addView(text("Confirmar na TV (quando a página"
                + " do app abrir): use as teclas do cartão"
                + " \"Teclas da TV\" no topo desta tela —"
                + " setas até Instalar e OK.", 13, MUT, false));
        root.addView(install);

        // ---- Loja na TV + digitar busca (passos numerados, v1.4)
        LinearLayout store = card();
        store.addView(text("🛒 BUSCAR E INSTALAR NA LOJA DA TV", 13, MUT, true));
        TextView storeInfo = text("Se o Instalar direto não funcionar, faça assim:\n"
                + "1. Abra a loja na TV com um dos botões abaixo (são 2 "
                + "tentativas + a busca direta: teste uma de cada vez e "
                + "veja o que aparece na tela da TV — depois me conte "
                + "qual funcionou; a antiga tentativa KEY_CONTENTS saiu "
                + "na v1.6 porque não apareceu nada na sua TV).\n"
                + "2. Na TV, use as setas do cartão Teclas da TV (topo) até o ícone de busca "
                + "(lupa) e aperte OK para abrir o campo de texto.\n"
                + "3. Digite o nome do app aqui no celular e toque em "
                + "Enviar texto pra TV. ⚠️ O texto só aparece na TV se o "
                + "campo de busca estiver aberto nela, com o teclado da "
                + "TV na tela — sem isso ele não tem onde entrar (foi o "
                + "que aconteceu na v1.5).\n"
                + "4. Com as setas e o OK, escolha o app nos resultados e "
                + "toque em Instalar na TV.",
                14, TXT, false);
        storeInfo.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_MD));
        store.addView(storeInfo);
        store.addView(buttonGrid(3, storeRouteBtn(
                "1 · Início",
                "KEY_HOME", "tentativa 1 (KEY_HOME)",
                "Enviei o Início. Na TV deve aparecer a tela inicial "
                        + "(Smart Hub) embaixo. Use as setas até o ícone "
                        + "Apps e aperte OK para entrar na loja."),
                storeRouteBtn(
                "2 · Apps direto",
                "KEY_APP_LIST", "tentativa 2 (KEY_APP_LIST)",
                "Enviei o comando de abrir Apps direto. Na TV deve abrir "
                        + "a tela de aplicativos/loja. Se nada mudar na TV, "
                        + "essa tecla não funciona no seu modelo — me conte."),
                storeRouteBtn(
                "🔍 Busca direta",
                "KEY_SEARCH", "busca direta (KEY_SEARCH)",
                "Enviei o comando de busca. Se abrir um campo de texto na "
                        + "TV, digite aqui embaixo e envie. Se nada acontecer, "
                        + "abra a busca pela lupa com as setas (passo 2).")));
        TextView reportInfo = text("Depois de tocar numa tentativa: "
                + "apareceu algo na TV?", 13, MUT, false);
        reportInfo.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, dp(LayoutGrid.SPACE_SM));
        store.addView(reportInfo);
        store.addView(buttonRow(
                queueBtn("✅ Apareceu", v -> selfReportStore(true)),
                queueBtn("❌ Não apareceu", v -> selfReportStore(false))));
        EditText typeInput = new EditText(this);
        typeInput.setHint("Nome do app pra buscar… (ex.: globoplay)");
        typeInput.setHintTextColor(MUT);
        typeInput.setTextColor(TXT);
        typeInput.setSingleLine(true);
        store.addView(typeInput);
        Button sendTextBtn = button("⌨️ Enviar texto pra TV", ACC);
        sendTextBtn.setOnClickListener(v -> {
            try { sendTextToTv(typeInput.getText().toString()); }
            catch (Throwable e) {
                Diag.logError("teclado", "enviar texto falhou", e);
                setManageStatus("Não consegui enviar o texto ("
                        + WsClient.describe(e) + ").", BAD);
            }
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(LayoutGrid.SPACE_MD);
        sendTextBtn.setLayoutParams(tlp);
        store.addView(sendTextBtn);
        TextView kbInfo = text("Depois de enviar: o texto apareceu na TV?",
                13, MUT, false);
        kbInfo.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, dp(LayoutGrid.SPACE_SM));
        store.addView(kbInfo);
        store.addView(buttonRow(
                queueBtn("✅ Apareceu", v -> selfReportKeyboard(true)),
                queueBtn("❌ Não apareceu", v -> selfReportKeyboard(false))));
        root.addView(store);

        // ---- Desinstalar app baixado
        LinearLayout uninstall = card();
        uninstall.addView(text("🗑️ DESINSTALAR APP BAIXADO"
                + (uninstallAppName != null ? ": " + uninstallAppName : ""),
                13, MUT, true));
        TextView unInfo = text("A Samsung não deixa desinstalar por comando de fora; "
                + "é pela própria TV — caminho confirmado na BU8000:\n"
                + "1. Na TV: Configurações → Suporte (ou Geral) → "
                + "Gerenciamento de dispositivo → Gerenciar "
                + "armazenamento (nomes variam por modelo).\n"
                + "2. Na lista, vá até o app baixado com as setas/mouse "
                + "daqui e aperte OK.\n"
                + "3. Escolha Excluir/Desinstalar e confirme.\n"
                + "Alternativa: tela Apps, segurar OK sobre o app → "
                + "Excluir. Depois, em Organizar minha TV, eu confiro "
                + "por sondagem se o app sumiu.\n\n"
                + "⚠️ Importante: os 4 apps que você tem hoje (Netflix, "
                + "YouTube, HBO Max e Prime Video) provavelmente já vieram "
                + "na TV. App que já veio de fábrica NÃO mostra a opção "
                + "Excluir — isso não é defeito, a Samsung não deixa "
                + "remover. Só aparece Excluir em app que você mesmo "
                + "baixou da loja. Para testar o desinstalar de verdade, "
                + "primeiro instale um app novo (acima) e depois exclua ele.",
                14, TXT, false);
        unInfo.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_MD));
        uninstall.addView(unInfo);
        Button hold = button("👆 Segurar OK — menu do app", ACC);
        hold.setOnClickListener(v -> holdOk(this::setManageStatus));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(LayoutGrid.SPACE_MD);
        hold.setLayoutParams(hlp);
        uninstall.addView(hold);
        uninstall.addView(navBtn("🧹 Organizar minha TV"
                + " (escolher app e confirmar exclusão)",
                this::showOrganizeScreen));
        root.addView(uninstall);

        root.addView(diagButton());
        ScrollView manageScroll = scrollOf(root);
        setScreen(manageScroll, "configuracoes", "configuracoes:gerenciar");
        Diag.log("apps", "Bruno abriu a tela Gerenciar apps"
                + (uninstallAppName != null
                        ? " (desinstalar guiado: " + uninstallAppName + ")"
                        : ""));
        if (uninstallAppName != null) {
            // Tenta abrir a tela inicial/Apps na TV e rola até o cartão.
            Diag.log("loja", "desinstalar guiado: abrindo Início na TV "
                    + "para chegar em Apps");
            sendKey("KEY_HOME");
            setManageStatus("Desinstalar o " + uninstallAppName
                    + " (guiado): enviei o Início pra TV. Com as setas "
                    + "aqui embaixo, vá até Apps, aperte OK, navegue até o "
                    + uninstallAppName + ", toque em Segurar OK e escolha "
                    + "Excluir. Se o Excluir não aparecer, o app veio de "
                    + "fábrica e a Samsung não deixa remover.", MUT);
            explicitScroll();
            manageScroll.post(() -> {
                try { manageScroll.smoothScrollTo(0, uninstall.getTop()); }
                catch (Throwable ignored) {}
            });
        }
    }

    private Button queueBtn(String label, View.OnClickListener listener) {
        Button b = button(label, BTN);
        b.setOnClickListener(v -> {
            try { listener.onClick(v); }
            catch (Throwable e) {
                Diag.logError("apps", "botão " + label + " falhou", e);
                setManageStatus("Não consegui (" + WsClient.describe(e)
                        + ").", BAD);
            }
        });
        return b;
    }

    private void selfReportStore(boolean appeared) {
        Diag.log("loja", TvApps.storeSelfReport(lastStoreRoute, appeared));
        setManageStatus(appeared
                ? "Anotado: essa tentativa abriu algo na TV ✓ Agora use as "
                  + "setas até a lupa (busca) ou até o app, e OK."
                : "Anotado: não apareceu nada. Tente a próxima tentativa "
                  + "e toque em Sim/Não de novo — assim eu descubro qual "
                  + "funciona na sua TV.", MUT);
    }

    private void selfReportKeyboard(boolean appeared) {
        Diag.log("teclado", TvApps.keyboardSelfReport(appeared));
        setManageStatus(appeared
                ? "Anotado: o texto apareceu na TV ✓ Escolha o app com as "
                  + "setas e OK."
                : "Anotado: o texto não apareceu. Ele só entra se o campo "
                  + "de busca estiver aberto na TV (lupa + OK primeiro).",
                MUT);
    }


    /**
     * Rota para abrir a loja/Apps na TV (v1.4). Não sabemos qual tecla a
     * BU8000 do Bruno obedece (o KEY_APP_LIST da v1.3 não se provou),
     * então cada tentativa é um botão rotulado, registrada no
     * Diagnóstico, com o que deve aparecer na tela da TV.
     */
    private Button storeRouteBtn(String label, String key,
                                 String routeName, String guidance) {
        Button b = button(label, ACC);
        b.setOnClickListener(v -> {
            try {
                lastStoreRoute = routeName;
                Diag.log("loja", "Bruno tentou abrir a loja: " + routeName);
                sendKey(key);
                setManageStatus(guidance, MUT);
            } catch (Throwable e) {
                Diag.logError("loja", "rota " + routeName + " falhou", e);
                setManageStatus("Não consegui enviar o comando ("
                        + WsClient.describe(e) + ").", BAD);
            }
        });
        return b;
    }

    private Button manageKeyBtn(String label, String key, int bg) {
        Button b = button(label, bg);
        b.setOnClickListener(v -> sendKey(key));
        if ("KEY_ENTER".equals(key)) {
            b.setOnLongClickListener(v -> {
                holdOk(this::setManageStatus);
                return true;
            });
        }
        return b;
    }

    /**
     * Instalar na TV (v2.2, pedido do Bruno: abrir automaticamente,
     * sem pedir permissão): enfileira direto, sem diálogo no
     * celular. A única confirmação que resta é na própria TV
     * (Instalar + OK na página da loja), que é da Samsung.
     */
    private void confirmInstall(TvApps.InstallApp app) {
        confirmInstall(app, this::setManageStatus, false);
    }

    private void confirmInstall(TvApps.InstallApp app, StatusSink sink,
                                boolean goManage) {
        try {
            sink.show("Abrindo a página do " + app.name + " na loja da "
                    + "TV automaticamente. Lá, confirme Instalar + OK "
                    + "com as setas (pode pedir login da conta "
                    + "Samsung). Pode tocar em vários: entram na fila.",
                    MUT);
            enqueueInstall(app, sink);
            if (goManage) showManageScreen();
        } catch (Throwable e) {
            Diag.logError("app", "instalar " + app.name + " falhou", e);
            sink.show("Não consegui enfileirar a instalação ("
                    + WsClient.describe(e) + ").", BAD);
        }
    }

    // ------------------------------------- fila de instalação (v1.5)

    private void updateQueueStatus() {
        if (queueStatusView != null && onManageScreen) {
            queueStatusView.setText(TvApps.queueStatusText(
                    installQueue.currentName(), installQueue.waitingNames()));
        }
    }

    /** Enfileira uma instalação; o trabalhador processa uma por vez. */
    private void enqueueInstall(TvApps.InstallApp app, StatusSink sink) {
        try {
            vibrate();
            if (!installQueue.enqueue(app)) {
                Diag.log("app", "instalar " + app.name
                        + " já está na fila/em andamento");
                sink.show("O " + app.name + " já está na fila de "
                        + "instalação. Aguarde a página dele abrir na TV.",
                        MUT);
                return;
            }
            Diag.log("app", "Bruno enfileirou instalar " + app.name + " ("
                    + app.appId + "); fila=" + installQueue.waitingNames());
            sink.show(app.name + " entrou na fila de instalação. "
                    + TvApps.queueStatusText(installQueue.currentName(),
                            installQueue.waitingNames()), MUT);
            updateQueueStatus();
            startInstallWorker();
        } catch (Throwable e) {
            Diag.logError("app", "enfileirar instalação falhou", e);
            sink.show("Não consegui enfileirar o " + app.name + " ("
                    + WsClient.describe(e) + ").", BAD);
        }
    }

    private void cancelInstallQueue() {
        int n = installQueue.cancelWaiting();
        Diag.log("app", "Bruno cancelou a fila de instalação (" + n
                + " aguardando removidos)");
        setManageStatus(n > 0
                ? "Fila cancelada: tirei " + n + " app(s) que aguardavam. "
                  + "O que já abriu na TV continua lá."
                : "Não havia app aguardando na fila.", MUT);
        updateQueueStatus();
    }

    private synchronized void startInstallWorker() {
        if (installWorkerRunning) return;
        installWorkerRunning = true;
        new Thread(() -> {
            try {
                TvApps.InstallApp app;
                while (!destroyed && (app = installQueue.next()) != null) {
                    postUi(this::updateQueueStatus);
                    processInstall(app);
                    installQueue.finishCurrent();
                    postUi(this::updateQueueStatus);
                }
            } catch (Throwable e) {
                Diag.logError("app", "trabalhador da fila de instalação falhou", e);
            } finally {
                synchronized (MainActivity.this) {
                    installWorkerRunning = false;
                }
                postUi(this::updateQueueStatus);
            }
        }, "install-queue").start();
    }

    /**
     * Um item da fila: PUT abre a página do app na TV (provado na
     * BU8000; não instala sozinho), o Bruno confirma Instalar + OK na
     * TV, e eu confiro por ~20s. Se ainda não constar, vira pendente
     * persistido para reconferir depois — sem travar a tela por 60s
     * como na v1.4.
     */
    private void processInstall(TvApps.InstallApp app) {
        final String ip = tvIp;
        Diag.log("app", "fila: abrindo página de instalar " + app.name
                + " (" + app.appId + ") em " + ip);
        postUi(() -> setManageStatus("Abrindo a página do " + app.name
                + " na TV…", MUT));
        int code;
        try {
            code = Scanner.installApp(ip, app.appId);
        } catch (Throwable e) {
            Diag.logError("app", "instalar " + app.name + " falhou", e);
            code = -1;
        }
        if (TvApps.phaseAfterPut(code) == TvApps.InstallPhase.FAILED) {
            final int c = code;
            postUi(() -> setManageStatus(
                    TvApps.installResultMessage(app.name, c), BAD));
            return;
        }
        postUi(() -> setManageStatus(
                TvApps.installResultMessage(app.name, 200)
                        + "\n\nEstou conferindo por ~20 segundos se ele "
                        + "aparece instalado…", MUT));
        boolean installed = false;
        for (int waited = 0;
                waited <= TvApps.INSTALL_FOREGROUND_VERIFY_SEC && !destroyed;
                waited += 5) {
            if (Scanner.appInstalled(ip, app.name, app.appId) != null) {
                installed = true;
                break;
            }
            if (waited >= TvApps.INSTALL_FOREGROUND_VERIFY_SEC) break;
            try { Thread.sleep(5000); }
            catch (InterruptedException ignored) {}
        }
        Diag.log("app", "instalação de " + app.name + " fase="
                + TvApps.phaseAfterVerify(installed,
                        TvApps.INSTALL_FOREGROUND_VERIFY_SEC));
        if (installed) {
            removePendingInstall(app.appId);
            postUi(() -> setManageStatus(app.name
                    + " agora consta instalado ✓ Ele aparece em 📱 Apps "
                    + "da TV e dá pra abrir tocando nele.", OK));
        } else {
            addPendingInstall(app);
            postUi(() -> setManageStatus("A página do " + app.name
                    + " abriu na TV, mas ele ainda não consta instalado. "
                    + "Se você ainda não confirmou, selecione Instalar na "
                    + "TV com as setas + OK grande aqui embaixo (e faça "
                    + "login da conta Samsung se ela pedir). Guardei como "
                    + "pendente: toque em 🔍 Verificar instalações "
                    + "pendentes depois, ou abra ▦ Apps, que eu "
                    + "reconfero.", MUT));
        }
    }

    // ------------------------- instalações pendentes (v1.5)

    private java.util.List<TvApps.PendingInstall> loadPendingInstalls() {
        return TvApps.deserializePending(
                prefs.getString("pending_installs", ""));
    }

    private void savePendingInstalls(
            java.util.List<TvApps.PendingInstall> pending) {
        prefs.edit().putString("pending_installs",
                TvApps.serializePending(pending)).apply();
    }

    private void addPendingInstall(TvApps.InstallApp app) {
        java.util.List<TvApps.PendingInstall> pending = loadPendingInstalls();
        TvApps.addPending(pending, new TvApps.PendingInstall(
                app.appId, app.name, System.currentTimeMillis()));
        savePendingInstalls(pending);
        Diag.log("app", "instalação pendente guardada: " + app.name
                + " (" + app.appId + ")");
    }

    private void removePendingInstall(String appId) {
        java.util.List<TvApps.PendingInstall> pending = loadPendingInstalls();
        if (TvApps.removePending(pending, appId)) savePendingInstalls(pending);
    }

    /** Reconferir pendentes na TV (thread própria) e relatar. */
    private void verifyPendingInstalls(StatusSink sink) {
        final java.util.List<TvApps.PendingInstall> pending =
                loadPendingInstalls();
        if (pending.isEmpty()) {
            sink.show("Nenhuma instalação pendente. Quando um app abrir a "
                    + "página na TV e ainda não constar instalado, ele "
                    + "fica guardado aqui pra reconferir.", MUT);
            return;
        }
        final String ip = tvIp;
        sink.show("Conferindo " + pending.size()
                + " instalação(ões) pendente(s) na TV…", MUT);
        new Thread(() -> {
            java.util.List<String> found = new ArrayList<>();
            java.util.List<String> still = new ArrayList<>();
            for (TvApps.PendingInstall p : pending) {
                boolean ok = false;
                try {
                    ok = Scanner.appInstalled(ip, p.name, p.appId) != null;
                } catch (Throwable e) {
                    Diag.logError("app", "reconferir pendente " + p.name
                            + " falhou", e);
                }
                Diag.log("app", "pendente " + p.name + " (" + p.appId
                        + ") instalado=" + ok);
                if (ok) found.add(p.name); else still.add(p.name);
            }
            java.util.List<TvApps.PendingInstall> remaining =
                    loadPendingInstalls();
            for (TvApps.PendingInstall p : pending) {
                if (found.contains(p.name)) {
                    TvApps.removePending(remaining, p.appId);
                }
            }
            savePendingInstalls(remaining);
            postUi(() -> {
                StringBuilder sb = new StringBuilder();
                for (String name : found) {
                    sb.append(name).append(" agora consta instalado ✓\n");
                }
                if (!still.isEmpty()) {
                    sb.append("Ainda não consta: ")
                      .append(String.join(", ", still))
                      .append(". Confirme Instalar na página do app na "
                              + "TV (setas + OK) e o login da conta "
                              + "Samsung, depois confira de novo.");
                }
                sink.show(sb.toString().trim(),
                        found.isEmpty() ? MUT : OK);
            });
        }, "verify-pending").start();
    }

    /**
     * Depois de mapear os apps: se algum pendente apareceu na lista,
     * avisa e tira dos pendentes.
     */
    private void checkPendingAgainstMapped() {
        java.util.List<TvApps.PendingInstall> pending = loadPendingInstalls();
        if (pending.isEmpty() || tvApps.isEmpty()) return;
        java.util.List<String> found =
                TvApps.pendingNowInstalled(pending, tvApps);
        if (found.isEmpty()) return;
        for (TvApps.PendingInstall p : pending) {
            if (found.contains(p.name)) {
                TvApps.removePending(pending, p.appId);
                Diag.log("app", "pendente " + p.name
                        + " apareceu no mapeamento: instalado ✓");
            }
        }
        savePendingInstalls(pending);
        setAppsStatus(String.join(", ", found)
                + " agora consta instalado ✓ (era instalação pendente). "
                + "Toque nele na lista para abrir.", OK);
    }

    /** Digita texto no campo focado da TV (SendInputString, só enfileira). */
    private void sendTextToTv(String text) {
        sendTextToTv(text, this::setManageStatus);
    }

    private void sendTextToTv(String text, StatusSink sink) {
        vibrate();
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) {
            sink.show("Digite o nome do app primeiro.", BAD);
            return;
        }
        WsClient client = ws;
        if (client == null || !client.isOpen() || !wsPaired) {
            Diag.log("teclado", "texto não enviado: sem conexão/pareamento");
            sink.show("Não estou conectado à TV. Volte ao controle, "
                    + "toque em Reconectar e tente de novo.", BAD);
            return;
        }
        boolean queued = client.sendText(SamsungProtocol.inputStringMessage(clean));
        // v1.6: SendInputEnd depois do texto (fecha/submete o campo).
        boolean endQueued = queued && client.sendText(
                SamsungProtocol.inputEndMessage());
        Diag.log("teclado", "texto de " + clean.length() + " caractere(s) "
                + (queued ? "enviado" : "FALHOU ao enfileirar")
                + " SendInputEnd=" + endQueued
                + " tecladoDaTvAberto=" + imeOpen);
        sink.show(queued && !imeOpen
                ? "Texto enviado, mas o teclado da TV não parece aberto. "
                  + "Ele só aparece se o campo de busca estiver aberto na "
                  + "TV, com o teclado na tela (passo 2): abra a busca pela "
                  + "lupa, toque no campo com setas + OK e envie de novo."
                : queued
                ? "Texto enviado pra TV ✓ Se não apareceu nada, abra a "
                  + "busca pela lupa na TV e envie de novo. Depois escolha "
                  + "com as setas e OK."
                : "Não consegui enviar o texto. Toque em Reconectar no controle.",
                queued && imeOpen ? OK : queued ? MUT : BAD);
    }

    /** Segurar OK: abre o menu Excluir/Mover sobre um app baixado. */
    private void holdOk(StatusSink sink) {
        holdKey("KEY_ENTER", sink, "Segurando o OK na TV…",
                "Pronto: se o app estava selecionado na tela Apps, "
                + "o menu dele abriu na TV. Escolha Excluir e "
                + "confirme com OK.");
    }

    /**
     * Segurar uma tecla: Press, espera ~1,5s fora da UI, Release.
     * OK segurado abre menu do app; Voltar segurado fecha o app atual
     * (documentação Samsung: long-press Return/Exit encerra o app).
     * Release sempre é tentado; queda de conexão vira status, sem loop.
     */
    private void holdKey(String key, StatusSink sink,
                         String doingMsg, String doneMsg) {
        try {
            vibrate();
            if (holdingOk) return;
            WsClient client = ws;
            if (client == null || !client.isOpen() || !wsPaired) {
                Diag.log("tecla", "segurar " + key + " não enviado: sem conexão/pareamento");
                sink.show("Não estou conectado à TV. Toque em Reconectar "
                        + "no controle e tente de novo.", BAD);
                return;
            }
            holdingOk = true;
            sink.show(doingMsg, MUT);
            new Thread(() -> {
                try {
                    boolean pressed = client.sendText(
                            SamsungProtocol.keyMessage(key, "Press"));
                    Diag.log("tecla", key + " Press "
                            + (pressed ? "enviado" : "FALHOU ao enfileirar"));
                    Thread.sleep(1500);
                    boolean released = client.sendText(
                            SamsungProtocol.keyMessage(key, "Release"));
                    Diag.log("tecla", key + " Release "
                            + (released ? "enviado" : "FALHOU ao enfileirar"));
                    postUi(() -> sink.show(pressed && released
                            ? doneMsg
                            : "Não consegui segurar a tecla (a conexão pode "
                              + "ter caído). Toque em Reconectar e tente de novo.",
                            pressed && released ? OK : BAD));
                } catch (Throwable e) {
                    Diag.logError("tecla", "segurar " + key + " falhou", e);
                    try {
                        client.sendText(SamsungProtocol.keyMessage(
                                key, "Release"));
                    } catch (Throwable ignored) {}
                    postUi(() -> sink.show("Segurar a tecla falhou ("
                            + WsClient.describe(e) + "), mas o app continua "
                            + "aberto.", BAD));
                } finally {
                    holdingOk = false;
                }
            }, "hold-key").start();
        } catch (Throwable e) {
            holdingOk = false;
            Diag.logError("tecla", "segurar " + key + " falhou", e);
            sink.show("Não consegui segurar a tecla (" + WsClient.describe(e)
                    + ").", BAD);
        }
    }


    /**
     * 🧹 Fechar todos os outros: mantém o app visível (ou a Netflix, ou o
     * que o Bruno escolher) e fecha os demais abertos via DELETE REST,
     * conferindo o estado de cada um depois. Confirmação antes, porque
     * pode interromper reprodução em app de fundo.
     */
    private void confirmCloseOthers() {
        List<TvApps.TvApp> running = TvApps.runningApps(tvApps);
        if (running.isEmpty()) {
            setAppsStatus("Nenhum app aparece aberto agora. Toque em "
                    + "Atualizar lista pra conferir de novo.", MUT);
            return;
        }
        if (running.size() == 1) {
            setAppsStatus("Só o " + running.get(0).displayName()
                    + " está aberto — nada pra fechar. ✓", OK);
            return;
        }
        TvApps.TvApp keep = TvApps.chooseKeep(tvApps);
        String[] options = new String[running.size() + 1];
        for (int i = 0; i < running.size(); i++) {
            options[i] = "Manter " + running.get(i).displayName()
                    + " e fechar os outros"
                    + (keep != null && running.get(i).appId.equals(keep.appId)
                            ? "  ⭐" : "");
        }
        options[running.size()] = "Fechar TODOS os apps abertos";
        alertBuilder()
                .setTitle("🧹 Fechar apps abertos")
                .setItems(options, (d, which) -> {
                    try {
                        if (which < running.size()) {
                            TvApps.TvApp k = running.get(which);
                            confirmCloseList(TvApps.appsToClose(tvApps, k.appId), k);
                        } else {
                            confirmCloseList(TvApps.appsToClose(tvApps, null), null);
                        }
                    } catch (Throwable e) {
                        Diag.logError("apps", "escolher app pra manter falhou", e);
                        setAppsStatus("Não consegui fechar os apps ("
                                + WsClient.describe(e) + ").", BAD);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmCloseList(List<TvApps.TvApp> toClose, TvApps.TvApp keep) {
        if (toClose.isEmpty()) {
            setAppsStatus("Nada pra fechar. ✓", OK);
            return;
        }
        StringBuilder names = new StringBuilder();
        for (TvApps.TvApp a : toClose) {
            if (names.length() > 0) names.append(", ");
            names.append(a.displayName());
        }
        alertBuilder()
                .setTitle("Fechar " + toClose.size() + " app(s)?")
                .setMessage("Vou pedir pra TV fechar: " + names + "."
                        + (keep != null
                                ? "\nO " + keep.displayName() + " continua aberto."
                                : "")
                        + "\nSe algum estiver tocando algo, a reprodução para.")
                .setPositiveButton("Fechar", (d, w) -> closeApps(toClose, keep))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /**
     * Fecha apps um a um (DELETE REST, thread própria), confere o
     * estado (GET) e relata por app. v3.10.1: a conferência
     * repete também quando a TV não responde (HTTP -1/null —
     * caso real da Netflix), poucas vezes com espera, sem travar
     * a UI; o relatório é honesto (fechado confirmado / ainda
     * aberto / não foi possível confirmar) e só o confirmado
     * conta como fechado.
     */
    private void closeApps(List<TvApps.TvApp> toClose, TvApps.TvApp keep) {
        try {
            vibrate();
            final String ip = tvIp;
            final List<TvApps.TvApp> list = new ArrayList<>(toClose);
            Diag.log("app", "Bruno pediu fechar " + list.size() + " app(s)"
                    + (keep != null ? ", mantendo " + keep.displayName() : ""));
            setAppsStatus("Fechando apps…", MUT);
            if (!onAppsScreen) setStatus("Fechando apps…", MUT);
            new Thread(() -> {
                StringBuilder report = new StringBuilder();
                int closed = 0;
                int unconfirmed = 0;
                for (TvApps.TvApp app : list) {
                    postUi(() -> setAppsStatus(
                            "Fechando " + app.displayName() + "…", MUT));
                    int code = Scanner.closeApp(ip, app.appId);
                    Boolean verified = null;
                    // Confere mesmo se o DELETE não respondeu
                    // (-1): o pedido pode ter chegado e o GET
                    // confirma; se nem o GET responde, repete
                    // poucas vezes antes de declarar não
                    // confirmado.
                    for (int attempt = 0;
                            attempt < TvApps.MAX_CLOSE_CHECKS;
                            attempt++) {
                        try {
                            Thread.sleep(TvApps.closeCheckDelayMs(
                                    attempt));
                        } catch (InterruptedException ignored) {}
                        verified = TvApps.isClosed(
                                Scanner.appStatus(ip, app.appId));
                        Diag.log("app", "conferir fechamento de "
                                + app.displayName() + " tentativa "
                                + (attempt + 1) + "/"
                                + TvApps.MAX_CLOSE_CHECKS
                                + ": estado="
                                + TvApps.closeCheckState(verified));
                        if (!TvApps.shouldRecheckClose(verified,
                                attempt)) {
                            break;
                        }
                        final int next = attempt + 2;
                        postUi(() -> setAppsStatus("Fechando "
                                + app.displayName()
                                + "… conferindo de novo ("
                                + next + "/"
                                + TvApps.MAX_CLOSE_CHECKS + ")",
                                MUT));
                    }
                    TvApps.CloseCheck state =
                            TvApps.closeCheckState(verified);
                    if (TvApps.countsAsClosed(state)) closed++;
                    if (state == TvApps.CloseCheck.UNCONFIRMED) {
                        unconfirmed++;
                    }
                    String line = TvApps.closeReportLine(
                            app.displayName(), code, state);
                    Diag.log("app", "fechar " + app.displayName()
                            + " (" + app.appId + "): HTTP " + code
                            + ", estado=" + state);
                    if (report.length() > 0) report.append("\n");
                    report.append("• ").append(line);
                }
                final int closedCount = closed;
                final int unconfirmedCount = unconfirmed;
                final String text = report.toString();
                postUi(() -> {
                    setAppsStatus("Fechei (confirmado) "
                            + closedCount + " de " + list.size()
                            + " app(s)"
                            + (unconfirmedCount > 0
                                    ? "; " + unconfirmedCount
                                            + " sem confirmação da TV"
                                    : "")
                            + (keep != null ? "; " + keep.displayName()
                                    + " continua aberto" : "")
                            + ".\n" + text
                            + "\nAtualizando a lista…",
                            closedCount == list.size() ? OK : MUT);
                    loadTvApps();
                });
            }, "close-apps").start();
        } catch (Throwable e) {
            Diag.logError("app", "fechar apps falhou", e);
            setAppsStatus("Não consegui fechar os apps ("
                    + WsClient.describe(e) + ").", BAD);
        }
    }

    // ------------------------------------------------- Tela: apps instalados

    /**
     * v2.0: grade ÚNICA de aplicativos, pelo contexto do aparelho
     * selecionado (pedido do Bruno). Samsung selecionada: tocar em
     * HBO/Netflix executa NA TELEVISÃO. Chromecast selecionado: o
     * mesmo toque abre o aplicativo DO CELULAR para transmitir.
     * Acabaram as seções duplicadas "Apps da TV" x "Aplicativos do
     * celular" — é uma grade só, com selo de onde cada serviço está.
     */
    private void showAppsScreen() {
        currentRenderer = this::showAppsScreen;
        onAppsScreen = true;
        onRemindersScreen = false;
        onRemoteScreen = false;
        onDiagScreen = false;
        onManageScreen = false;
        LinearLayout root = column();

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("← Controle", BTN);
        back.setOnClickListener(v -> goSection("controle"));
        header.addView(back);
        header.addView(text("  Aplicativos\n  "
                + (castSelected
                        ? "Chromecast"
                                + (castName != null ? " \"" + castName + "\"" : "")
                                + " · abre no celular p/ transmitir"
                        : (tvModel != null ? tvModel : "TV Samsung")
                                + " · abre na TV"),
                16, TXT, true));
        root.addView(header);
        // v3.9.0: selecionar aparelho é só no Início.

        LinearLayout info = card();
        appsCountView = text("", 16, TXT, true);
        info.addView(appsCountView);
        appsStatusView = text(lastAppsStatus, 14, lastAppsStatusColor, false);
        appsStatusView.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        info.addView(appsStatusView);
        appsRefreshBtn = button("🔄 Atualizar", ACC);
        appsRefreshBtn.setOnClickListener(v -> {
            try {
                installedPhoneApps = null; // redetecta apps do celular
                if (tvIp != null) loadTvApps(); else renderAppsList();
            } catch (Throwable e) {
                Diag.logError("apps", "atualizar lista falhou", e);
                setAppsStatus("Não consegui atualizar a lista ("
                        + WsClient.describe(e) + ").", BAD);
            }
        });
        Button share = button("📤 Compartilhar", BTN);
        share.setOnClickListener(v -> shareAppsList());
        if (!castSelected) {
            // Contexto Samsung: fechar/instalar/desinstalar são da TV.
            Button manageBtn = button("⬇️ Instalar na TV", ACC);
            manageBtn.setOnClickListener(v -> {
                try { showManageScreen(); }
                catch (Throwable e) {
                    Diag.logError("apps", "abrir instalar na TV falhou", e);
                    setAppsStatus("Não consegui abrir o Instalar na TV ("
                            + WsClient.describe(e) + ").", BAD);
                }
            });
            // Fechar os outros mora só no Controle (v3.9.0).
            LinearLayout actions = buttonGrid(2,
                    appsRefreshBtn, manageBtn, share,
                    navBtn("🧹 Organizar minha TV",
                            this::showOrganizeScreen));
            actions.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            info.addView(actions);
            Button fullList = button("Lista completa da TV (tentar)", BTN);
            fullList.setOnClickListener(v -> {
                try { loadTvApps(true); }
                catch (Throwable e) {
                    Diag.logError("apps", "tentar lista completa falhou", e);
                    setAppsStatus("Não consegui pedir a lista completa ("
                            + WsClient.describe(e) + ").", BAD);
                }
            });
            info.addView(buttonRow(fullList));
            appsWolRow = buttonRow(
                    navBtn("⏻ Ligar TV (Wake-on-LAN)", this::wakeTv),
                    navBtn("⚙️ Aparelhos e rede", this::showSettingsScreen));
            appsWolRow.setVisibility(tvUnreachable ? View.VISIBLE : View.GONE);
            info.addView(appsWolRow);
        } else {
            // Contexto Chromecast: liberar mora no Controle;
            // instalar continua sendo na Samsung (rotulado).
            LinearLayout actions = buttonGrid(2,
                    appsRefreshBtn,
                    navBtn("⬇️ Instalar na TV (Samsung)", () -> {
                        setCastSelected(false);
                        if (tvIp != null) showManageScreen();
                        else showHomeScreen();
                    }),
                    share);
            actions.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            info.addView(actions);
            TextView castNote = text(castStatusLine()
                    + "\nDeixe a TV na entrada HDMI do Chromecast. "
                    + "Quem transmite o filme é o botão Cast de dentro "
                    + "do aplicativo do celular (o filme é protegido).",
                    13, MUT, false);
            castNote.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, 0);
            info.addView(castNote);
        }
        root.addView(info);

        LinearLayout searchCard = card();
        appsSearchView = new EditText(this);
        appsSearchView.setHint("Buscar aplicativo… (ex.: globo, netflix)");
        appsSearchView.setHintTextColor(MUT);
        appsSearchView.setTextColor(TXT);
        appsSearchView.setSingleLine(true);
        appsSearchView.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable e) {
                try { renderAppsList(); }
                catch (Throwable ex) {
                    Diag.logError("apps", "filtrar lista falhou", ex);
                }
            }
        });
        searchCard.addView(appsSearchView);
        root.addView(searchCard);

        appsListView = new LinearLayout(this);
        appsListView.setOrientation(LinearLayout.VERTICAL);
        root.addView(appsListView);

        root.addView(diagButton());
        TextView tip = text(castSelected
                ? "Contexto Chromecast: tocar num aplicativo abre ele "
                  + "NO CELULAR, para você escolher o filme e transmitir "
                  + "com o botão Cast de dentro dele. O YouTube abre "
                  + "direto no Chromecast. Segure o dedo num bloco para "
                  + "ver outras opções (abrir na TV, Play Store…)."
                : "Contexto Samsung: tocar num aplicativo abre ele NA "
                  + "TV. App aberto ganha botão Fechar; 🧹 fecha todos "
                  + "menos o que você está usando. Segure o dedo num "
                  + "bloco para desinstalar (guiado) ou abrir no celular.",
                13, MUT, false);
        tip.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        root.addView(tip);

        setScreen(scrollOf(root), "configuracoes", "configuracoes:apps");
        renderAppsList();
        if (tvIp != null) {
            loadTvApps();
        } else {
            setAppsStatus("Sem TV Samsung salva: mostrando os "
                    + "aplicativos do celular para transmitir ao "
                    + "Chromecast.", MUT);
        }
    }

    private void setAppsStatus(String msg, int color) {
        lastAppsStatus = msg;
        lastAppsStatusColor = color;
        if (appsStatusView != null && onAppsScreen) {
            appsStatusView.setText(msg);
            appsStatusView.setTextColor(color);
        }
    }

    private void updateAppsHeader() {
        if (appsCountView == null || !onAppsScreen) return;
        if (appsLoading && tvApps.isEmpty() && !castSelected) {
            appsCountView.setText("Mapeando os apps da TV…");
        } else {
            appsCountView.setText("Aplicativos — "
                    + (castSelected ? "contexto Chromecast"
                                    : "contexto TV Samsung"));
        }
        if (appsRefreshBtn != null) {
            appsRefreshBtn.setEnabled(!appsLoading);
            appsRefreshBtn.setText(appsLoading ? "Mapeando…" : "🔄 Atualizar");
        }
    }

    /** Grade única filtrada pela busca (v2.0). */
    private void renderAppsList() {
        if (appsListView == null || !onAppsScreen) return;
        appsListView.removeAllViews();
        String query = appsSearchView != null
                ? appsSearchView.getText().toString() : "";
        java.util.List<DeviceContext.Service> services = unifiedServices();
        String q = TvApps.normalize(query);
        java.util.List<DeviceContext.Service> shown = new ArrayList<>();
        OrganizeTv.Marks marks = organizeMarks();
        boolean showAll = prefs.getBoolean(
                OrganizeTv.KEY_SHOW_ALL, false);
        for (DeviceContext.Service svc : services) {
            if (!q.isEmpty()
                    && !TvApps.normalize(svc.name).contains(q)) {
                continue;
            }
            // Busca explícita mostra tudo; sem busca, vale
            // favoritos/ocultos do Organizar minha TV.
            if (q.isEmpty() && !castSelected
                    && !OrganizeTv.showInGrid(svc.tvAppId,
                            marks, showAll)) {
                continue;
            }
            shown.add(svc);
        }
        if (shown.isEmpty()) {
            appsListView.addView(emptyState(
                    "Nenhum aplicativo com esse nome."));
        }
        appsListView.addView(serviceGrid(shown, this::setAppsStatus));
        updateAppsHeader();
    }

    private void shareAppsList() {
        try {
            if (tvApps.isEmpty()) {
                toast("A lista ainda está vazia. Atualize primeiro.");
                return;
            }
            String label = (tvModel != null ? tvModel : "TV Samsung")
                    + (tvIp != null ? ", " + tvIp : "");
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Apps da TV do Bruno");
            send.putExtra(Intent.EXTRA_TEXT,
                    TvApps.exportText(tvApps, tvAppsFullList, label));
            startActivity(Intent.createChooser(send, "Enviar lista de apps"));
            Diag.log("apps", "Bruno compartilhou a lista ("
                    + tvApps.size() + " apps, completa=" + tvAppsFullList + ")");
        } catch (Throwable e) {
            Diag.logError("apps", "compartilhar lista falhou", e);
            toast("Não consegui abrir o compartilhamento.");
        }
    }

    private void loadTvApps() {
        loadTvApps(false);
    }

    /**
     * Mapeia os apps. Se esta TV já mostrou que ignora o pedido da
     * lista completa (a BU8000 do Bruno ignora; v1.4 lembra disso por
     * MAC/IP), vai direto à sondagem do catálogo e a tela abre rápido;
     * o botão "Tentar lista completa da TV" força o pedido de novo.
     * Sem resposta em 5s, marca como bloqueada e cai para o catálogo.
     * Nunca trava a UI nem fecha o app.
     */
    private void loadTvApps(boolean forceFullList) {
        if (appsLoading) {
            Diag.log("apps", "já há um mapeamento em andamento; ignorando");
            return;
        }
        final int gen = ++appsRequestGen;
        appsLoading = true;
        updateAppsHeader();
        renderAppsList();
        boolean blockedKnown = prefs.getBoolean(
                TvApps.blockedListKey(tvMac, tvIp), false);
        if (TvApps.shouldSkipFullList(blockedKnown, forceFullList)) {
            Diag.log("apps", "lista completa já se mostrou bloqueada nesta "
                    + "TV; indo direto ao catálogo");
            probeCatalogFallback(gen,
                    "sua TV não entrega a lista completa (já testamos); "
                    + "mapeando pelo catálogo");
            return;
        }
        WsClient client = ws;
        if (client != null && client.isOpen() && wsPaired) {
            Diag.log("apps", "pedindo lista completa à TV (ed.installedApp.get)");
            setAppsStatus("Perguntando à TV quais apps ela tem instalados…", MUT);
            boolean queued = client.sendText(TvApps.installedAppsRequest());
            if (!queued) {
                Diag.log("apps", "pedido da lista não entrou na fila; "
                        + "indo para o catálogo reserva");
                probeCatalogFallback(gen, "não consegui enviar o pedido à TV");
                return;
            }
            cancelAppsTimeout();
            appsTimeout = () -> {
                appsTimeout = null;
                if (gen != appsRequestGen || destroyed) return;
                Diag.log("apps", "TV não respondeu a lista em 5s "
                        + "(firmware pode bloquear); lembrando disso e indo "
                        + "para o catálogo reserva");
                prefs.edit().putBoolean(
                        TvApps.blockedListKey(tvMac, tvIp), true).apply();
                probeCatalogFallback(gen,
                        "a TV não entregou a lista completa (alguns firmwares "
                        + "bloqueiam esse pedido)");
            };
            ui.postDelayed(appsTimeout, 5000);
        } else {
            Diag.log("apps", "sem pareamento ativo (pareado=" + wsPaired
                    + "); indo direto para o catálogo reserva");
            probeCatalogFallback(gen, wsConnecting
                    ? "ainda conectando/pareando com a TV"
                    : "sem conexão pareada com a TV no momento");
        }
    }

    private void cancelAppsTimeout() {
        if (appsTimeout != null) {
            ui.removeCallbacks(appsTimeout);
            appsTimeout = null;
        }
    }

    private void cancelAppsRequest() {
        appsRequestGen++;
        appsLoading = false;
        cancelAppsTimeout();
    }

    /** Resposta ed.installedApp.get chegou pelo WebSocket (thread do WS). */
    private void onInstalledAppsMessage(String json) {
        List<TvApps.TvApp> apps = TvApps.parseInstalledApps(json);
        Diag.log("apps", "TV respondeu ed.installedApp.get: "
                + apps.size() + " app(s) na lista");
        postUi(() -> {
            if (!appsLoading) {
                // Resposta tardia sem pedido pendente: aproveita mesmo assim
                // se a tela de apps estiver aberta.
                if (!onAppsScreen) return;
            }
            cancelAppsTimeout();
            if (apps.isEmpty()) {
                Diag.log("apps", "lista da TV veio vazia; lembrando como "
                        + "bloqueada e indo para o catálogo");
                prefs.edit().putBoolean(
                        TvApps.blockedListKey(tvMac, tvIp), true).apply();
                probeCatalogFallback(appsRequestGen,
                        "a TV respondeu, mas com a lista vazia");
                return;
            }
            // A TV entregou a lista: esquece o bloqueio lembrado.
            prefs.edit().remove(TvApps.blockedListKey(tvMac, tvIp)).apply();
            tvApps = apps;
            tvAppsFullList = true;
            appsLoading = false;
            setAppsStatus("Lista completa informada pela TV ✓ "
                    + "Toque num app para abrir ele.", OK);
            renderAppsList();
            checkPendingAgainstMapped();
        });
    }

    /** Sondagem do catálogo em thread própria; resultado rotulado parcial. */
    private void probeCatalogFallback(int gen, String why) {
        if (gen != appsRequestGen || destroyed) return;
        final String ip = tvIp;
        setAppsStatus("Mapeando pelo catálogo de apps conhecidos (" + why
                + "). Isso leva alguns segundos…", MUT);
        updateAppsHeader();
        new Thread(() -> {
            List<TvApps.TvApp> found = new ArrayList<>();
            try {
                for (int attempt = 0; attempt < 2; attempt++) {
                    Scanner.ProbeResult probe = Scanner.probeCatalogResult(ip);
                    found = probe.found;
                    if (probe.answered == 0 && attempt == 0) {
                        // Ninguém respondeu: provavelmente desligada.
                        tvUnreachable = true;
                    }
                    if (!TvApps.shouldRetryProbe(probe.answered, attempt)
                            || tvUnreachable)
                        break;
                    // Ninguém respondeu (na v1.3 aconteceu logo após
                    // fechar todos os apps): espera e sonda mais uma vez.
                    Diag.log("apps", "sondagem sem nenhuma resposta; TV "
                            + "pode estar ocupada, repetindo em 3s");
                    postUi(() -> {
                        if (gen == appsRequestGen && !destroyed) {
                            setAppsStatus("A TV não respondeu agora (pode "
                                    + "estar ocupada). Tentando mapear de "
                                    + "novo…", MUT);
                        }
                    });
                    try { Thread.sleep(3000); }
                    catch (InterruptedException ignored) {}
                }
            } catch (Throwable e) {
                Diag.logError("apps", "sondagem do catálogo falhou", e);
                found = new ArrayList<>();
            }
            final List<TvApps.TvApp> result = found;
            postUi(() -> {
                if (gen != appsRequestGen || destroyed) return;
                appsLoading = false;
                if (!result.isEmpty()) {
                    tvApps = result;
                    tvAppsFullList = false;
                    setAppsStatus("Lista parcial: confirmei " + result.size()
                            + " app(s) conhecido(s) instalados. Pode haver "
                            + "outros que o catálogo não conhece. Toque num "
                            + "app para abrir, ou compartilhe a lista comigo.", MUT);
                } else if (tvApps.isEmpty()) {
                    setAppsStatus("Não consegui mapear os apps desta vez ("
                            + why + ", e nenhum app do catálogo respondeu). "
                            + tvUnreachableText(), BAD);
                } else {
                    setAppsStatus("Não consegui atualizar agora (" + why
                            + "); mostrando a lista anterior. Toque em "
                            + "Atualizar lista para tentar de novo.", BAD);
                }
                updateTvUnreachableUi();
                renderAppsList();
                checkPendingAgainstMapped();
            });
        }, "apps-catalog-probe").start();
    }


    // ------------------------------------- Chromecast clássico (v1.7)

    private void setCastStatus(String msg, int color) {
        lastCastStatus = msg;
        lastCastStatusColor = color;
        if (castStatusView != null && onCastScreen) {
            castStatusView.setText(msg);
            castStatusView.setTextColor(color);
        }
    }

    private void setAssistirStatus(String msg, int color) {
        lastAssistirStatus = msg;
        lastAssistirStatusColor = color;
        if (assistirStatusView != null && onAssistirScreen) {
            assistirStatusView.setText(msg);
            assistirStatusView.setTextColor(color);
        }
    }
    /** Status do Início-hub (v3.1). */
    private void setHomeStatus(String msg, int color) {
        lastHomeStatus = msg;
        lastHomeStatusColor = color;
        if (homeStatusView != null && onHomeScreen) {
            homeStatusView.setText(msg);
            homeStatusView.setTextColor(color);
        }
    }


    /** Descoberta mDNS (_googlecast._tcp) por ~10s, sem travar a UI. */
    private void startCastDiscovery() {
        startCastDiscovery(false);
    }

    /**
     * @param forHome true = busca do Início (v3.7.0): achados
     *        alimentam a lista/seleção do Início e sair da tela
     *        para a descoberta; false = Configurações/scanner.
     */
    private void startCastDiscovery(boolean forHome) {
        try {
            stopCastDiscovery();
            castDiscoveryForHome = forHome;
            final int searchGen = homeSearchGen;
            castFoundIps.clear();
            android.net.wifi.WifiManager wifi = (android.net.wifi
                    .WifiManager) getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wifi != null) {
                multicastLock = wifi.createMulticastLock("cast-discovery");
                multicastLock.setReferenceCounted(false);
                multicastLock.acquire();
            }
            nsdManager = (android.net.nsd.NsdManager)
                    getSystemService(Context.NSD_SERVICE);
            if (nsdManager == null) {
                if (castScanStatusView != null) {
                    castScanStatusView.setText("Este celular não liberou a "
                            + "procura automática do Chromecast. Digite o "
                            + "IP dele abaixo, se souber.");
                }
                return;
            }
            final java.util.Queue<android.net.nsd.NsdServiceInfo> pending =
                    new java.util.ArrayDeque<>();
            final boolean[] resolving = {false};
            nsdListener = new android.net.nsd.NsdManager.DiscoveryListener() {
                @Override public void onDiscoveryStarted(String type) {
                    Diag.log("cast", "descoberta mDNS iniciada");
                }
                @Override public void onServiceFound(
                        android.net.nsd.NsdServiceInfo info) {
                    synchronized (pending) {
                        pending.add(info);
                        if (!resolving[0]) {
                            resolving[0] = true;
                            resolveNextCast(pending, resolving,
                                    forHome, searchGen);
                        }
                    }
                }
                @Override public void onServiceLost(
                        android.net.nsd.NsdServiceInfo info) {}
                @Override public void onDiscoveryStopped(String type) {}
                @Override public void onStartDiscoveryFailed(String type,
                        int error) {
                    Diag.log("cast", "descoberta mDNS falhou: " + error);
                    postUi(() -> {
                        if (castScanStatusView != null) {
                            castScanStatusView.setText(
                                    "Não consegui procurar o Chromecast "
                                    + "automaticamente. Confira o Wi-Fi ou "
                                    + "digite o IP dele abaixo.");
                        }
                    });
                }
                @Override public void onStopDiscoveryFailed(String type,
                        int error) {}
            };
            nsdManager.discoverServices(CastProtocol.SERVICE_TYPE,
                    android.net.nsd.NsdManager.PROTOCOL_DNS_SD, nsdListener);
            final android.net.nsd.NsdManager.DiscoveryListener mine =
                    nsdListener;
            ui.postDelayed(() -> {
                // Só para a própria descoberta (uma nova pode
                // ter começado no meio-tempo).
                if (nsdListener == mine) stopCastDiscovery();
                postUi(() -> {
                    if (castScanStatusView != null
                            && castFoundIps.isEmpty()
                            && "inicio".equals(currentSection)) {
                        castScanStatusView.setText("Nenhum Chromecast "
                                + "encontrado por enquanto. Ele precisa "
                                + "estar ligado, no mesmo Wi-Fi do celular. "
                                + "Toque em Procurar para tentar de novo.");
                    }
                });
            }, 10000);
        } catch (Throwable e) {
            Diag.logError("cast", "iniciar descoberta falhou", e);
        }
    }

    private void resolveNextCast(
            java.util.Queue<android.net.nsd.NsdServiceInfo> pending,
            boolean[] resolving, boolean forHome,
            int searchGen) {
        android.net.nsd.NsdServiceInfo next;
        synchronized (pending) {
            next = pending.poll();
            if (next == null) {
                resolving[0] = false;
                return;
            }
        }
        try {
            nsdManager.resolveService(next,
                    new android.net.nsd.NsdManager.ResolveListener() {
                @Override public void onResolveFailed(
                        android.net.nsd.NsdServiceInfo info, int error) {
                    Diag.log("cast", "resolver Chromecast falhou: "
                            + error);
                    resolveNextCast(pending, resolving, forHome, searchGen);
                }
                @Override public void onServiceResolved(
                        android.net.nsd.NsdServiceInfo info) {
                    try {
                        String ip = info.getHost() == null ? null
                                : info.getHost().getHostAddress();
                        String friendly = CastProtocol.friendlyNameFromTxt(
                                info.getAttributes(), info.getServiceName());
                        String model = CastProtocol.modelFromTxt(
                                info.getAttributes());
                        Diag.log("cast", "Chromecast encontrado: "
                                + friendly + " ("
                                + Format.maskIp(ip) + ")"
                                + (model != null ? " modelo=" + model : ""));
                        if (ip != null && castFoundIps.add(ip)) {
                            postUi(() -> {
                                if (forHome) {
                                    // v3.7.0: alimenta a busca
                                    // do Início ao vivo (adota/
                                    // atualiza IP/lista).
                                    homeCastFound(searchGen, ip,
                                            friendly, model);
                                } else {
                                    // v3.1.1: achou e não tinha
                                    // salvo -> adota e seleciona
                                    // (scanner das Configurações
                                    // inclusive), sem esperar toque.
                                    adoptCastFound(ip, friendly, model);
                                    addCastCard(ip, friendly, model);
                                }
                            });
                        }
                    } catch (Throwable e) {
                        Diag.logError("cast",
                                "processar Chromecast achado falhou", e);
                    }
                    resolveNextCast(pending, resolving, forHome, searchGen);
                }
            });
        } catch (Throwable e) {
            Diag.logError("cast", "resolveService falhou", e);
            resolveNextCast(pending, resolving, forHome, searchGen);
        }
    }

    private void addCastCard(String ip, String friendly, String model) {
        if (castResultsView == null || !"inicio".equals(currentSection)) {
            return;
        }
        if (castScanStatusView != null) {
            castScanStatusView.setText("Chromecast encontrado — toque "
                    + "para controlar:");
        }
        LinearLayout c = card();
        c.setBackground(tactileBg(TONAL_GREEN,
                Theme.CARD_RADIUS_DP, OK));
        c.addView(text("Chromecast — toque para controlar", 16, OK, true));
        TextView info = text(friendly + "\nIP: " + ip
                + (model != null ? " · " + model : ""), 14, TXT, false);
        info.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        c.addView(info);
        c.setOnClickListener(v -> openCast(ip, friendly));
        castResultsView.addView(c);
    }

    private void stopCastDiscovery() {
        try {
            if (nsdManager != null && nsdListener != null) {
                nsdManager.stopServiceDiscovery(nsdListener);
            }
        } catch (Throwable ignored) {}
        nsdListener = null;
        castDiscoveryForHome = false;
        try {
            if (multicastLock != null && multicastLock.isHeld()) {
                multicastLock.release();
            }
        } catch (Throwable ignored) {}
        multicastLock = null;
    }

    private void persistCast() {
        try {
            SharedPreferences.Editor e = prefs.edit()
                    .putString("cast_ip", castIp);
            if (castName != null) e.putString("cast_name", castName);
            e.apply();
            // v3.8.0: espelho no registro de aparelhos.
            if (castIp != null) {
                DeviceList.upsert(deviceRegistry,
                        DeviceList.castEntry(castName, null,
                                castIp));
                persistDeviceRegistry();
            }
        } catch (Throwable ex) {
            Diag.logError("cast", "salvar Chromecast falhou", ex);
        }
    }

    /** Toque/comando do usuário: sempre pode tentar conectar. */
    private ChromecastClient ensureCastClient() {
        return ensureCastClient(ReconnectPolicy.Trigger.MANUAL);
    }

    /**
     * Garante um cliente conectado (ou conectando) para o
     * Chromecast salvo, respeitando o gate de reconexão
     * (v3.10.1): automático só no selecionado, com backoff
     * 2/5/10/20/40/60s e parada após falhas seguidas até
     * busca/seleção/toque. Bloqueado devolve o cliente atual
     * (desconectado) ou null — quem chama já trata.
     */
    private synchronized ChromecastClient ensureCastClient(
            ReconnectPolicy.Trigger trigger) {
        if (destroyed || castIp == null) return null;
        if (!castIp.equals(castReconnectIp)) {
            castReconnectIp = castIp;
            castReconnect.reset();
        }
        if (castClient != null && castIp.equals(castClient.host())
                && castClient.isConnected()) {
            return castClient;
        }
        int suppressed = castReconnect.tryAcquire(
                System.currentTimeMillis(), castSelected, trigger);
        if (suppressed < 0) {
            return castClient != null
                    && castIp.equals(castClient.host())
                    ? castClient : null;
        }
        if (suppressed > 0) {
            Diag.log("cast", "reconexão liberada por "
                    + trigger + " após " + suppressed
                    + " falha(s) suprimida(s) no diagnóstico");
        }
        if (castClient != null && castIp.equals(castClient.host())) {
            castClient.connectAsync();
            return castClient;
        }
        if (castClient != null) {
            try { castClient.close(); } catch (Throwable ignored) {}
        }
        castClient = new ChromecastClient(castIp, castName,
                new ChromecastClient.Listener() {
            @Override public void onConnected() {
                int suppressed = castReconnect.recordSuccess();
                if (suppressed > 0) {
                    Diag.log("cast", "Chromecast reconectou ✓ ("
                            + suppressed + " falha(s) anterior(es)"
                            + " suprimida(s) no diagnóstico)");
                }
                if (castClient != null
                        && castClient.seenPin() != null
                        && castIp != null) {
                    prefs.edit().putString("pin_cast_" + castIp,
                            castClient.seenPin()).apply();
                }
                postUi(() -> {
                    setCastStatus("Conectado ao Chromecast ✓", OK);
                    updateCastNow();
                });
            }
            @Override public void onStatus(
                    CastProtocol.ReceiverStatus receiver,
                    CastProtocol.MediaStatus media) {
                postUi(() -> {
                    handleAdStatus();
                    updateCastNow();
                    updateCastProgressUi();
                });
            }
            @Override public void onDisconnected(String reason) {
                // v3.10.1: 1 linha por mudança de estado; as
                // falhas seguintes contam suprimidas (resumo
                // ao reconectar ou ao liberar por busca/toque).
                boolean logWorthy = castReconnect.recordFailure(
                        System.currentTimeMillis());
                if (!logWorthy) return;
                boolean stopped = castReconnect.stopped();
                int suppressed = castReconnect.suppressedDiag();
                Diag.log("cast", "Chromecast desconectou (" + reason
                        + "); falhas seguidas="
                        + castReconnect.failures()
                        + (suppressed > 0
                                ? " (" + suppressed
                                        + " suprimida(s))"
                                : "")
                        + (stopped
                                ? "; parei de tentar sozinho até "
                                        + "nova busca/seleção/toque"
                                : "; próxima tentativa automática "
                                        + "só depois do backoff"));
                postUi(() -> setCastStatus(stopped
                        ? "Chromecast não respondeu várias vezes ("
                                + reason + "). Parei de tentar "
                                + "sozinho — confira se ele está "
                                + "ligado e no mesmo Wi-Fi e toque "
                                + "em Reconectar ou busque aparelhos."
                        : "Chromecast desconectou (" + reason
                                + "). Confira se ele está ligado e "
                                + "no mesmo Wi-Fi, e toque em "
                                + "Reconectar.", BAD));
            }
        });
        castClient.setExpectedPin(
                prefs.getString("pin_cast_" + castIp, null));
        castClient.connectAsync();
        return castClient;
    }

    private void openCast(String ip, String name) {
        try {
            if (ip != null && !ip.equals(castIp)
                    && castClient != null) {
                try { castClient.close(); }
                catch (Throwable ignored) {}
                castClient = null;
            }
            castIp = ip;
            if (name != null) castName = name;
            persistCast();
            setCastSelected(true);
            DeviceList.Upsert up = DeviceList.upsert(
                    deviceRegistry,
                    DeviceList.castEntry(castName, null, ip));
            if (up != null) {
                persistDeviceRegistry();
                selectDevice(up.entry.id, true);
            }
            Diag.log("cast", "abrindo Chromecast " + castName
                    + " (" + Format.maskIp(ip) + ")");
            ensureCastClient(ReconnectPolicy.Trigger.SELECTION);
            showCastScreen();
        } catch (Throwable e) {
            Diag.logError("cast", "abrir Chromecast falhou", e);
            toast("Não consegui abrir o Chromecast ("
                    + WsClient.describe(e) + ").");
        }
    }

    private void updateCastNow() {
        if (castNowView == null || !onCastScreen) return;
        ChromecastClient client = castClient;
        if (client == null || !client.isConnected()) {
            castNowView.setText("Conectando ao Chromecast…");
            return;
        }
        CastProtocol.ReceiverStatus st = client.receiverStatus();
        CastProtocol.MediaStatus ms = client.mediaStatus();
        StringBuilder sb = new StringBuilder();
        sb.append(st == null ? "Conectado. Pedindo o estado…"
                : st.describe());
        if (ms != null && !ms.describe().isEmpty()) {
            sb.append("\n").append(ms.describe());
        }
        if (st != null && st.volumeLevel >= 0) {
            sb.append("\nVolume: ")
                    .append(Math.round(st.volumeLevel * 100)).append("%")
                    .append(st.muted ? " (mudo)" : "");
        }
        castNowView.setText(sb.toString());
        updateCastVolumeUi();
        updateCastProgressUi();
    }

    /** Slider/%/botões do volume refletem o estado conhecido. */
    private void updateCastVolumeUi() {
        if (castVolumeBar == null || !onCastScreen) return;
        int pct = castClient != null ? castClient.volumePercent() : -1;
        boolean muted = castClient != null
                && castClient.receiverStatus() != null
                && castClient.receiverStatus().muted;
        if (castVolumeLabel != null) {
            castVolumeLabel.setText(pct < 0
                    ? "Volume: aguardando o Chromecast…"
                    : "Volume: " + pct + "%" + (muted ? " (mudo)" : "")
                            + (pct >= 100 ? " — máximo" : "")
                            + (pct <= 0 ? " — mínimo" : ""));
        }
        if (pct >= 0 && !castVolumeDragging) {
            castVolumeBar.setProgress(pct);
        }
        if (castVolumePlusBtn != null) {
            castVolumePlusBtn.setEnabled(pct < 100);
            castVolumePlusBtn.setAlpha(pct >= 100 ? 0.45f : 1f);
        }
        if (castVolumeMinusBtn != null) {
            castVolumeMinusBtn.setEnabled(pct != 0);
            castVolumeMinusBtn.setAlpha(pct == 0 ? 0.45f : 1f);
        }
    }

    /**
     * Passo de volume do Chromecast com trava nos limites (v1.8):
     * já no máximo/mínimo, avisa e não manda comando nenhum.
     */
    private void castVolumeStep(int steps, StatusSink sink) {
        int known = castClient != null ? castClient.volumePercent() : -1;
        if (known >= 0) {
            int target = Math.max(0, Math.min(100, known + steps * 5));
            if (target == known) {
                sink.show(steps > 0
                        ? "O volume do Chromecast já está no máximo (100%)."
                        : "O volume do Chromecast já está no mínimo (0%).",
                        MUT);
                updateCastVolumeUi();
                return;
            }
            castAction("Volume do Chromecast: " + target + "%", sink,
                    c -> c.volumeStep(steps));
            return;
        }
        castAction(steps > 0 ? "Volume do Chromecast +"
                        : "Volume do Chromecast −", sink,
                c -> c.volumeStep(steps));
    }

    /** Volume direto pelo slider, sem repetir o mesmo percentual. */
    private void castVolumeTo(int percent, StatusSink sink) {
        int target = Math.max(0, Math.min(100, percent));
        int known = castClient != null ? castClient.volumePercent() : -1;
        if (known == target) {
            sink.show("O volume do Chromecast já está em " + target + "%.",
                    MUT);
            updateCastVolumeUi();
            return;
        }
        castAction("Volume do Chromecast: " + target + "%", sink,
                c -> c.setVolumeLevel(target / 100.0));
    }

    /** Executa uma ação no Chromecast esperando a conexão se preciso. */
    private interface CastAction {
        boolean run(ChromecastClient client);
    }

    private void castAction(String what, StatusSink sink,
                            CastAction action) {
        if (castIp == null) {
            sink.show("Nenhum Chromecast salvo ainda. Vá em Início e "
                    + "procure os aparelhos no Wi-Fi.", BAD);
            return;
        }
        new Thread(() -> {
            try {
                ChromecastClient client = ensureCastClient();
                long until = System.currentTimeMillis() + 8000;
                while (client != null && !client.isConnected()
                        && System.currentTimeMillis() < until) {
                    Thread.sleep(250);
                }
                if (client == null || !client.isConnected()) {
                    postUi(() -> sink.show("Não consegui falar com o "
                            + "Chromecast. Ele está ligado, no mesmo "
                            + "Wi-Fi, e a TV na entrada HDMI dele?", BAD));
                    return;
                }
                boolean sent = action.run(client);
                postUi(() -> {
                    sink.show(sent ? what + " ✓"
                            : "O Chromecast não aceitou: " + what
                                    + ". Veja o Diagnóstico se repetir.",
                            sent ? OK : BAD);
                    updateCastNow();
                });
            } catch (Throwable e) {
                Diag.logError("cast", what + " falhou", e);
                postUi(() -> sink.show("Falhou: " + what + " ("
                        + WsClient.describe(e) + ").", BAD));
            }
        }, "cast-action").start();
    }

    private void setBtnEnabled(Button b, boolean enabled) {
        if (b == null) return;
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.4f);
    }

    /**
     * Trocar p/ Chromecast cancela a tentativa pendente da Samsung
     * (TV desligada): sem erro/status da TV confundindo a tela do
     * Chromecast. Pareamento já feito não é derrubado.
     */
    private void cancelPendingSamsung() {
        if (wsConnecting && !wsPaired) {
            Diag.log("contexto", "cancelando conexão pendente da "
                    + "Samsung ao usar o Chromecast");
            cancelPendingRetries();
            disconnectWs();
        }
    }

    private void setAutoMode(boolean auto) {
        autoMode = auto;
        try {
            prefs.edit().putBoolean("auto_mode", auto).apply();
        } catch (Throwable ignored) {}
    }

    /** Aparelho alvo da voz quando a frase não cita nenhum (v1.8). */
    private void setCastSelected(boolean selected) {
        castSelected = selected && castIp != null;
        try {
            prefs.edit().putBoolean("cast_selected", castSelected).apply();
        } catch (Throwable ignored) {}
    }


    // ---------------- Barra de progresso do Chromecast (v2.4)
    // Pedido do Bruno: "quando tiver abrindo algum vídeo do
    // YouTube, seja do Prime Video, do Netflix ou HBO, a barra de
    // progresso do vídeo para que o usuário consiga arrastar,
    // voltar do início, empurrar por meio, por fim etc."
    // Todos os receivers falam o mesmo namespace de mídia, então
    // um cartão só controla qualquer um — desde que o aplicativo
    // receptor exponha a sessão e aceite seek (ao vivo/anúncio/
    // restrição do serviço: a barra desliga e explica).

    /**
     * Cartão de progresso reutilizável (Controle do Chromecast,
     * Assistir no contexto Chromecast e mini no Início).
     * compact=true: só título/barra/tempo/play (Início).
     */
    private LinearLayout castProgressCard(StatusSink sink,
                                          boolean compact) {
        LinearLayout card = card();
        card.addView(sectionLabel(compact
                ? "Tocando no Chromecast"
                : "Reprodução — barra de progresso"));
        castProgressTitle = text("Nada tocando no Chromecast agora.",
                15, TXT, true);
        UiKit.ellipsize(castProgressTitle, 2);
        card.addView(castProgressTitle);
        castProgressBar = new SeekBar(this);
        castProgressBar.setMax(1000);
        castProgressBar.setProgress(0);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(LayoutGrid.SPACE_SM);
        blp.bottomMargin = dp(2);
        castProgressBar.setLayoutParams(blp);
        castProgressBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,
                    int progress, boolean fromUser) {
                if (!fromUser) return;
                CastProtocol.MediaStatus ms = castClient == null
                        ? null : castClient.mediaStatus();
                if (ms != null && ms.duration > 0) {
                    // Prévia ao vivo do ponto enquanto arrasta;
                    // o SEEK só sai quando soltar o dedo.
                    castProgressPreview = PlaybackProgress
                            .fractionTarget(progress / 1000.0,
                                    ms.duration);
                    if (castProgressTime != null) {
                        castProgressTime.setText(
                                PlaybackProgress.fmt(
                                        castProgressPreview)
                                + " / " + PlaybackProgress.fmt(
                                        ms.duration)
                                + "  · solte para ir");
                    }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {
                castProgressDragging = true;
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                castProgressDragging = false;
                double fraction = bar.getProgress() / 1000.0;
                castProgressPreview = -1;
                CastProtocol.MediaStatus ms = castClient == null
                        ? null : castClient.mediaStatus();
                if (ms == null || ms.duration <= 0) {
                    // Sem duração não há escala: não manda SEEK
                    // errado; Início/±30s continuam valendo.
                    sink.show("Ainda não sei a duração deste vídeo, "
                            + "então arrastar fica desligado por "
                            + "enquanto — a duração do YouTube é "
                            + "completada automaticamente.",
                            MUT);
                    updateCastProgressUi();
                    return;
                }
                castSeekAction("Indo para "
                        + Math.round(fraction * 100) + "% do vídeo",
                        sink, c -> c.seekFraction(fraction));
            }
        });
        card.addView(castProgressBar);
        castProgressTime = text("--:-- / --:--", 13, MUT, false);
        UiKit.tabular(castProgressTime);
        card.addView(castProgressTime);
        castProgressNote = text("", 13, MUT, false);
        castProgressNote.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, dp(LayoutGrid.SPACE_SM));
        card.addView(castProgressNote);
        // v3.1 (pedido do Bruno): só barra arrastável + Parar,
        // Pausar, Continuar — sem ±30s/Início/Meio/Quase fim
        // em nenhuma tela (voz de seek continua valendo).
        castStopBtn = navBtn("⏹ Parar", () -> castAction(
                "Vídeo parado", sink, c -> c.stopMedia()));
        castPauseBtn = navBtn("⏸ Pausar", () -> castAction(
                "Pausado", sink, c -> c.pause()));
        castResumeBtn = navBtn("▶ Continuar", () -> castAction(
                "Continuando", sink, c -> c.play()));
        card.addView(buttonRow(castStopBtn, castPauseBtn,
                castResumeBtn));
        updateCastProgressUi();
        return card;
    }

    /** Seek com mensagem honesta quando o receiver não deixa. */
    private void castSeekAction(String what, StatusSink sink,
                                CastAction action) {
        CastProtocol.MediaStatus ms = castClient == null
                ? null : castClient.mediaStatus();
        if (ms != null && ms.isLive()) {
            sink.show("É transmissão ao vivo: não tem barra para "
                    + "arrastar.", MUT);
            return;
        }
        if (ms != null && PlaybackProgress
                .seekExplicitlyUnsupported(
                        ms.supportedMediaCommands)) {
            sink.show("Este aplicativo não deixa avançar/voltar "
                    + "pelo controle agora (pode ser anúncio ou "
                    + "restrição do serviço).", BAD);
            Diag.log("cast", "seek barrado na tela: receiver sem "
                    + "seek (supportedMediaCommands="
                    + ms.supportedMediaCommands + ")");
            return;
        }
        castAction(what, sink, action);
    }

    /** Voz da barra: start|middle|end|+N|-N (VoiceCommands). */
    private void castSeekVoice(VoiceCommands.Command cmd,
                               String prefix, StatusSink sink) {
        String target = cmd.text == null ? "" : cmd.text;
        sink.show(prefix + cmd.description + "…", MUT);
        switch (target) {
            case "start":
                castSeekAction("Voltando do início", sink,
                        c -> c.seekToStart());
                break;
            case "middle":
                castSeekAction("Indo para o meio", sink,
                        c -> c.seekToMiddle());
                break;
            case "end":
                castSeekAction("Indo para quase o fim", sink,
                        c -> c.seekToEnd());
                break;
            default:
                int secs = 30;
                try { secs = Integer.parseInt(target); }
                catch (NumberFormatException ignored) {}
                final int delta = secs;
                castSeekAction((delta >= 0 ? "Avançou " : "Voltou ")
                        + Math.abs(delta) + "s", sink,
                        c -> c.seekBy(delta));
                break;
        }
    }

    /** Barra/tempo/título refletem a sessão de mídia conhecida. */
    private void updateCastProgressUi() {
        if (castProgressBar == null || castProgressTitle == null) {
            return;
        }
        try {
            ChromecastClient client = castClient;
            CastProtocol.ReceiverStatus st = client == null
                    ? null : client.receiverStatus();
            CastProtocol.MediaStatus ms = client == null
                    ? null : client.mediaStatus();
            if (client == null || !client.isConnected()) {
                castProgressTitle.setText(
                        "Chromecast não conectado agora.");
                castProgressTime.setText("--:-- / --:--");
                castProgressNote.setText(castIp == null
                        ? "Procure o Chromecast em Início primeiro."
                        : "Conectando… a barra aparece quando algo "
                                + "estiver tocando nele.");
                castProgressBar.setEnabled(false);
                if (!castProgressDragging) {
                    castProgressBar.setProgress(0);
                }
                return;
            }
            if (ms == null || !ms.hasSession()) {
                castProgressTitle.setText(st != null && st.hasApp()
                        ? st.describe()
                        : "Nada tocando no Chromecast agora.");
                castProgressTime.setText("--:-- / --:--");
                castProgressNote.setText(
                        "Toque um vídeo do YouTube por aqui, ou "
                        + "transmita um filme do Netflix/HBO Max/"
                        + "Prime Video do celular — a barra controla "
                        + "qualquer um deles.");
                castProgressBar.setEnabled(false);
                if (!castProgressDragging) {
                    castProgressBar.setProgress(0);
                }
                return;
            }
            String appName = st != null && st.displayName != null
                    ? st.displayName : "Chromecast";
            String title = ms.title != null && !ms.title.isEmpty()
                    ? ms.title : appName;
            castProgressTitle.setText(title
                    + (title.equals(appName) ? "" : " · " + appName));
            double pos = ms.positionNow(System.currentTimeMillis());
            if (castProgressDragging) {
                // Não briga com o dedo do Bruno enquanto arrasta.
            } else {
                castProgressTime.setText(ms.isLive()
                        ? PlaybackProgress.fmt(pos) + " · ao vivo"
                        : PlaybackProgress.fmt(pos) + " / "
                                + PlaybackProgress.fmt(ms.duration));
                castProgressBar.setProgress((int) Math.round(
                        PlaybackProgress.fraction(pos, ms.duration)
                                * 1000));
            }
            boolean canSeek = ms.canSeek();
            castProgressBar.setEnabled(canSeek);
            castProgressBar.setAlpha(canSeek ? 1f : 0.45f);
            setBtnEnabled(castPauseBtn, ms.isPlaying());
            setBtnEnabled(castResumeBtn, !ms.isPlaying());
            setBtnEnabled(castStopBtn, true);
            String state = "PLAYING".equals(ms.playerState)
                    ? "Tocando"
                    : "PAUSED".equals(ms.playerState) ? "Pausado"
                    : "BUFFERING".equals(ms.playerState)
                            ? "Carregando…" : ms.playerState;
            castProgressNote.setText(ms.isLive()
                    ? state + " · ao vivo: sem barra para arrastar."
                    : PlaybackProgress.seekExplicitlyUnsupported(
                            ms.supportedMediaCommands)
                            ? state + " · este aplicativo não deixa "
                                    + "avançar/voltar pelo controle "
                                    + "agora."
                            : ms.duration <= 0
                                    ? state + " · o aplicativo não "
                                            + "informou a duração ainda."
                                    : state + " · arraste a barra "
                                            + "para ir a qualquer "
                                            + "ponto.");
            // Pausar/Continuar são botões próprios (v3.1).
        } catch (Throwable e) {
            Diag.logError("cast", "atualizar barra de progresso "
                    + "falhou", e);
        }
    }

    /**
     * Relógio da barra (v2.4): a cada 500ms interpola a posição na
     * tela; a cada ~2s, com a barra visível (Início/Controle/
     * Assistir no contexto Chromecast), pede estado novo ao
     * Chromecast — é o que enxerga o filme que começou a ser
     * transmitido pelo Netflix/HBO/Prime do celular.
     */
    private boolean castTickerStarted;

    private void startCastProgressTicker() {
        if (castTickerStarted) return;
        castTickerStarted = true;
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (destroyed) return;
                try {
                    boolean barVisible = castProgressBar != null
                            && ("inicio".equals(currentSection)
                                    || ("controle".equals(currentSection)
                                            && onCastScreen)
                                    || ("catalogo".equals(currentSection)
                                            && castSelected));
                    // Propaganda automática vigia mesmo fora da
                    // barra (silenciar/pular não pode depender da
                    // tela aberta).
                    boolean adWatch = (adAutoMute || adAutoSkip
                                    || adAutoSpeed || adHeuristic
                                    || adRate.active())
                            && castIp != null && appForeground;
                    // v3.10.1: relógio/vigia nunca reconecta
                    // aparelho não selecionado (spam real com a
                    // TV selecionada). Já conectado, continua
                    // vigiando; selecionado, reconecta c/ backoff.
                    boolean castUsable = castSelected
                            || (castClient != null
                                    && castClient.isConnected());
                    if (appForeground
                            && (barVisible || adWatch)
                            && castIp != null && castUsable) {
                        ChromecastClient client = ensureCastClient(
                                ReconnectPolicy.Trigger.AUTOMATIC);
                        long now = System.currentTimeMillis();
                        // Vigia: ~1x/s com YouTube/propaganda no
                        // Chromecast, p/ pular no instante que
                        // liberar; senão, o ritmo normal de 2s.
                        CastProtocol.ReceiverStatus rst = client
                                == null ? null
                                : client.receiverStatus();
                        CastProtocol.MediaStatus mst = client
                                == null ? null
                                : client.mediaStatus();
                        long pollMs = adWatch && ((rst != null
                                && rst.isYouTube())
                                || (mst != null && mst.adPlaying)
                                || adDetector.heuristicAd())
                                ? 1000 : 2000;
                        if (client != null && client.isConnected()
                                && now - lastCastPollAt >= pollMs) {
                            lastCastPollAt = now;
                            client.refreshStatus();
                            client.requestMediaStatus();
                        }
                        updateCastProgressUi();
                        handleAdStatus();
                        checkQueueAdvance();
                        trackCastPosition();
                    }
                } catch (Throwable e) {
                    Diag.logError("cast", "relógio da barra falhou", e);
                }
                updateSleepStatus();
                ui.postDelayed(this, 500);
            }
        }, 500);
    }

    // ---------------- Propagandas no Chromecast (v2.6)
    // Caminho oficial: breakStatus explícito do receptor ->
    // silencia e restaura; SKIP_AD oficial quando o receptor
    // anuncia que já pode pular. O YouTube (MDX/Lounge) não
    // expõe breakStatus nos testes reais — v3.5.0 detecta
    // também pela assinatura do diagnóstico do Bruno (vídeo
    // longo -> segmento curto sem seek, posição zerada) e
    // alimenta as mesmas ações oficiais, com botão
    // "Não é propaganda" para corrigir. Nada de seek por
    // cima de anúncio.

    private LinearLayout adCard(StatusSink sink, boolean detailed) {
        LinearLayout card = card();
        card.addView(sectionLabel("Propagandas no Chromecast"));
        adStatusView = text("", 14, TXT, false);
        card.addView(adStatusView);
        Button muteToggle = button(
                (adAutoMute ? "🔇 Silenciar propaganda: ligado"
                        : "🔇 Silenciar propaganda: desligado"),
                adAutoMute ? ACC : BTN);
        muteToggle.setOnClickListener(v -> {
            adAutoMute = !adAutoMute;
            prefs.edit().putBoolean("ad_auto_mute", adAutoMute)
                    .apply();
            Diag.log("propaganda", "silenciar automático="
                    + adAutoMute);
            if (!adAutoMute && !adAutoSkip) {
                executeAdAction(adMachine.onDisabled(
                        receiverMutedNow()), sink);
            } else {
                handleAdStatus();
            }
            rerenderCurrentScreen();
        });
        Button skipToggle = button(
                (adAutoSkip
                        ? "⏭ Pular propaganda automaticamente: ligado"
                        : "⏭ Pular propaganda automaticamente: desligado"),
                adAutoSkip ? ACC : BTN);
        skipToggle.setOnClickListener(v -> {
            adAutoSkip = !adAutoSkip;
            prefs.edit().putBoolean("ad_auto_skip", adAutoSkip)
                    .apply();
            Diag.log("propaganda", "pular automático oficial="
                    + adAutoSkip);
            if (!adAutoMute && !adAutoSkip) {
                executeAdAction(adMachine.onDisabled(
                        receiverMutedNow()), sink);
            } else {
                handleAdStatus();
            }
            rerenderCurrentScreen();
        });
        card.addView(buttonRow(muteToggle, skipToggle));
        Button speedToggle = button(
                (adAutoSpeed
                        ? "⏩ Tentar acelerar propaganda "
                            + "automaticamente: ligado"
                        : "⏩ Tentar acelerar propaganda "
                            + "automaticamente: desligado"),
                adAutoSpeed ? ACC : BTN);
        speedToggle.setOnClickListener(v -> {
            adAutoSpeed = !adAutoSpeed;
            prefs.edit().putBoolean("ad_auto_speed", adAutoSpeed)
                    .apply();
            Diag.log("propaganda", "acelerar automático="
                    + adAutoSpeed);
            handleAdStatus();
            rerenderCurrentScreen();
        });
        adSpeedBtn = navBtn(adRate.active()
                ? "⏩ Voltar ao normal (1x)"
                : "⏩ Acelerar propaganda 10x", () -> {
            if (adRate.active()) {
                executeAdRate(adRate.stop(), sink,
                        "manual: voltar ao normal");
            } else {
                executeAdRate(adRate.startManual(
                        System.currentTimeMillis()), sink,
                        "manual: tentar 10x");
            }
            updateAdUi();
        });
        card.addView(buttonRow(speedToggle, adSpeedBtn));
        Button heuristicToggle = button(
                (adHeuristic
                        ? "🔎 Detectar propaganda pela duração "
                            + "curta: ligado"
                        : "🔎 Detectar propaganda pela duração "
                            + "curta: desligado"),
                adHeuristic ? ACC : BTN);
        heuristicToggle.setOnClickListener(v -> {
            adHeuristic = !adHeuristic;
            prefs.edit().putBoolean("ad_heuristic_duration",
                    adHeuristic).apply();
            Diag.log("propaganda", "detectar pela duração curta="
                    + adHeuristic);
            handleAdStatus();
            rerenderCurrentScreen();
        });
        adNotAdBtn = navBtn("✋ Não é propaganda", () -> {
            AdGuard.HeuristicDetector.Event event =
                    adDetector.suppressCurrent(
                            System.currentTimeMillis());
            if (event
                    == AdGuard.HeuristicDetector.Event.ENDED) {
                Diag.log("propaganda", "heurística: Bruno disse "
                        + "que não é propaganda — restaurando");
                sink.show("Entendido: não é propaganda. "
                        + "Som/velocidade de volta e não "
                        + "detecta este trecho de novo.", OK);
                handleAdStatus();
            } else {
                sink.show("Nenhuma propaganda detectada pela "
                        + "duração curta agora.", MUT);
            }
            updateAdUi();
        });
        card.addView(buttonRow(heuristicToggle, adNotAdBtn));
        if (detailed) {
            adSkipBtn = navBtn("⏭ Pular propaganda", () -> {
                CastProtocol.MediaStatus ms = castClient == null
                        ? null : castClient.mediaStatus();
                if (ms == null || (!ms.canSkipAd()
                        && !adDetector.heuristicAd())) {
                    sink.show("Agora não dá para pular: o "
                            + "Chromecast não anunciou propaganda "
                            + "pulável. Quando ele anunciar (ou a "
                            + "detecção pela duração curta pegar), "
                            + "este botão acende.", MUT);
                    updateAdUi();
                    return;
                }
                boolean heur = adDetector.heuristicAd();
                castAction("Propaganda pulada (comando oficial)",
                        sink, c -> c.skipAd(heur));
            });
            Button quickMute = navBtn("🔇 Mudo rápido", () ->
                    castAction("Mudo do Chromecast alternado", sink,
                            c -> {
                                CastProtocol.ReceiverStatus st =
                                        c.receiverStatus();
                                return c.setMuted(st == null
                                        || !st.muted);
                            }));
            card.addView(buttonRow(adSkipBtn, quickMute));
            TextView note = text("Como funciona o vigia: ele fica "
                    + "de olho no Chromecast (1x por segundo) e, no "
                    + "instante em que o YouTube libera o pular, "
                    + "manda o comando oficial de pular — repetindo "
                    + "com limite se o aparelho ignorar. Enquanto "
                    + "isso, silencio a propaganda e devolvo o som "
                    + "depois. Anúncio não-pulável ele não força "
                    + "(nada de avançar por cima nem recarregar o "
                    + "vídeo): fica silenciado até acabar. Se o "
                    + "aplicativo não anunciar a propaganda, a "
                    + "detecção pela duração curta reconhece a "
                    + "assinatura (vídeo longo vira segmento de "
                    + "poucos segundos sem poder arrastar) e "
                    + "silencia/tenta pular do mesmo jeito; se "
                    + "errar, toque em Não é propaganda. Vídeo "
                    + "curto que você escolheu não dispara. "
                    + "Acelerar é tentativa: mando "
                    + "o comando oficial de velocidade 10x e "
                    + "observo a resposta — o YouTube pode "
                    + "ignorar em propaganda. Se aceitar, volto "
                    + "ao normal sozinho ao fim do anúncio (ou "
                    + "em 60s no manual); o vídeo nunca fica "
                    + "acelerado.",
                    12, MUT, false);
            note.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            card.addView(note);
        }
        updateAdUi();
        return card;
    }

    private boolean receiverMutedNow() {
        return castClient != null
                && castClient.receiverStatus() != null
                && castClient.receiverStatus().muted;
    }

    /** Um estado novo do Chromecast: decide silenciar/pular. */
    private void handleAdStatus() {
        try {
            ChromecastClient client = castClient;
            CastProtocol.MediaStatus ms = client == null
                    ? null : client.mediaStatus();
            CastProtocol.ReceiverStatus st = client == null
                    ? null : client.receiverStatus();
            boolean announced = ms != null && ms.adPlaying;
            long nowMs = System.currentTimeMillis();
            // v3.5.0: heurística da duração curta roda mesmo
            // sem breakStatus (assinatura do diagnóstico real).
            AdGuard.HeuristicDetector.Event heuristicEvent =
                    adDetector.tick(nowMs,
                            ms == null ? 0 : ms.receivedAtMs,
                            adHeuristic && appForeground,
                            st != null && st.isYouTube(),
                            ms != null && ms.hasSession(),
                            ms == null ? null : ms.playerState,
                            ms == null ? -1 : ms.duration,
                            ms == null ? -1 : ms.currentTime,
                            ms != null && PlaybackProgress
                                    .seekExplicitlyUnsupported(
                                            ms.supportedMediaCommands),
                            ms != null && ms.isLive(),
                            ms == null ? null : ms.title,
                            ms == null ? null : ms.videoId);
            if (heuristicEvent
                    == AdGuard.HeuristicDetector.Event.STARTED) {
                Diag.log("propaganda", "heurística: propaganda "
                        + "detectada pela duração curta — "
                        + adDetector.evidence());
            } else if (heuristicEvent
                    == AdGuard.HeuristicDetector.Event.ENDED) {
                Diag.log("propaganda", "heurística: segmento "
                        + "acabou (durou "
                        + (adDetector.lastAdElapsedSeconds() < 0
                                ? "?"
                                : Math.round(adDetector
                                        .lastAdElapsedSeconds())
                                        + "s")
                        + ") — restaurando som/velocidade");
            }
            boolean heuristic = adDetector.heuristicAd();
            if (client != null) {
                client.setHeuristicAdActive(heuristic);
            }
            boolean ad = announced || heuristic;
            String clipId = announced
                    ? (ms == null ? null : ms.breakClipId)
                    : heuristic
                            ? "heuristica-"
                                    + adDetector.segmentKey()
                            : (ms == null ? null : ms.breakClipId);
            boolean canSkipNow = (ms != null && ms.canSkipAd())
                    || heuristic;
            String diagKey = ad + "|" + announced + "|"
                    + heuristic + "|" + canSkipNow + "|"
                    + (ms == null ? "" : ms.fieldsPresent);
            if (!diagKey.equals(lastAdDiagKey)) {
                lastAdDiagKey = diagKey;
                Diag.log("propaganda", "estado: propaganda="
                        + (announced ? "anunciada"
                                : heuristic
                                        ? "detectada (duração curta)"
                                        : "não anunciada")
                        + " pularAgora=" + canSkipNow
                        + " campos=["
                        + (ms == null ? "" : ms.fieldsPresent)
                        + "]");
            }
            if (!appForeground) {
                if (adRate.active()) restoreAdRateIfNeeded();
                // Em segundo plano o vigia para; só devolve o
                // som se a propaganda acabou silenciada por nós.
                if (adMachine.mutedByUs() && !ad) {
                    executeAdAction(adMachine.onStatus(false,
                            false, false, null,
                            st != null && st.muted, false),
                            this::setCastStatus);
                }
                return;
            }
            // v3.5.1: mudo e a PRIMEIRA acao ao detectar a
            // propaganda (antes de acelerar/pular disputarem
            // a fila de escrita do Cast).
            if (adAutoMute || adAutoSkip
                    || adMachine.mutedByUs()) {
                // Silenciar/restaurar pela máquina; pular pelo
                // vigia (tenta o SKIP_AD oficial repetido, com
                // limite, até a propaganda acabar). No heurístico
                // tenta mesmo sem anúncio do receptor: é o comando
                // oficial, rate-limited, sem seek por cima.
                AdGuard.Action action = adMachine.onStatus(
                        adAutoMute, false, ad, clipId,
                        st != null && st.muted, false);
                boolean attempt = adWatcher.tick(nowMs,
                        adAutoSkip && appForeground, ad,
                        canSkipNow, clipId);
                if (attempt) {
                    Diag.log("propaganda", "vigia tentando pular "
                            + "(tentativa " + adWatcher.attempts()
                            + " de " + AdGuard.Watcher
                                    .MAX_ATTEMPTS_PER_CLIP + ")");
                    // Mudo primeiro, pular depois, na mesma thread.
                    if (action == AdGuard.Action.MUTE) {
                        action = AdGuard.Action.MUTE_AND_SKIP;
                    } else if (action == AdGuard.Action.NONE) {
                        action = AdGuard.Action.SKIP;
                    }
                }
                executeAdAction(action, this::setCastStatus, heuristic);
            }
            // v3.4.1: velocidade roda mesmo com silenciar/
            // pular desligados (manual ou automático próprio).
            AdGuard.RateMachine.Decision rateDecision = adRate.tick(
                    nowMs,
                    adAutoSpeed && appForeground, ad, clipId,
                    ms == null ? null : ms.playerState,
                    ms != null && ms.hasSession(),
                    ms == null ? -1 : ms.playbackRate);
            executeAdRate(rateDecision, this::setCastStatus,
                    adRate.manual() ? "manual" : "automático");
            String rateKey = adRate.active() + "|"
                    + adRate.accepted() + "|" + adRate.ignored()
                    + "|" + adRate.rateKnown();
            if (adRate.active() && !rateKey.equals(lastAdRateDiagKey)) {
                lastAdRateDiagKey = rateKey;
                Diag.log("propaganda", "velocidade: "
                        + (adRate.accepted()
                                ? "ACEITA pelo receptor (pedido "
                                    + "10x, real "
                                    + adRate.lastObservedRate()
                                    + "x)"
                                : adRate.ignored()
                                        ? "IGNORADA pelo receptor "
                                            + "(continua 1x)"
                                        : adRate.rateKnown()
                                                ? "aguardando "
                                                    + "confirmação"
                                                : "receptor não "
                                                    + "informou a "
                                                    + "velocidade")
                        + " tentativas=" + adRate.attempts());
            }
            if (!adRate.active()) lastAdRateDiagKey = "";
            updateAdUi();
        } catch (Throwable e) {
            Diag.logError("propaganda", "tratar estado falhou", e);
        }
    }

    /** Manda 10x/1.0 fora da UI; status discreto, sem toast. */
    private void executeAdRate(
            AdGuard.RateMachine.Decision decision,
            StatusSink sink, String origem) {
        if (decision == null
                || decision == AdGuard.RateMachine.Decision.NONE) {
            return;
        }
        double rate = decision
                == AdGuard.RateMachine.Decision.SEND_FAST
                ? AdGuard.RateMachine.FAST_RATE
                : AdGuard.RateMachine.NORMAL_RATE;
        Diag.log("propaganda", "velocidade: mandando " + rate
                + "x (" + origem + ", tentativa "
                + adRate.attempts() + ")");
        new Thread(() -> {
            try {
                ChromecastClient client = ensureCastClient(
                        ReconnectPolicy.Trigger.AUTOMATIC);
                boolean sent = client != null
                        && client.setPlaybackRate(rate);
                if (!sent) {
                    Diag.log("propaganda", "velocidade: comando "
                            + rate + "x não saiu (sem sessão/"
                            + "conexão)");
                }
                postUi(() -> {
                    if (sink != null) {
                        sink.show(rate > 1.0
                                ? "⏩ Tentando acelerar a "
                                    + "propaganda 10x…"
                                : "Velocidade de volta ao "
                                    + "normal (1x) ✓",
                                rate > 1.0 ? MUT : OK);
                    }
                    updateAdUi();
                });
            } catch (Throwable e) {
                Diag.logError("propaganda",
                        "velocidade falhou", e);
            }
        }, "ad-rate").start();
    }

    private void executeAdAction(AdGuard.Action action,
                                 StatusSink sink) {
        executeAdAction(action, sink, adDetector.heuristicAd());
    }

    private void executeAdAction(AdGuard.Action action,
                                 StatusSink sink,
                                 boolean heuristic) {
        if (action == null || action == AdGuard.Action.NONE
                || castClient == null) {
            return;
        }
        Diag.log("propaganda", "ação automática: " + action);
        // Comandos fora da thread da UI (castAction já faz isso,
        // mas sem toast a cada propaganda: status discreto).
        new Thread(() -> {
            try {
                ChromecastClient client = ensureCastClient(
                        ReconnectPolicy.Trigger.AUTOMATIC);
                if (client == null) return;
                if (action == AdGuard.Action.MUTE
                        || action == AdGuard.Action.MUTE_AND_SKIP) {
                    prefs.edit().putBoolean("ad_muted_by_us",
                            true).apply();
                    client.setMuted(true);
                    postUi(() -> sink.show("📢 Propaganda — "
                            + "silenciado. Devolvo o som quando "
                            + "acabar.", MUT));
                }
                if (action == AdGuard.Action.UNMUTE) {
                    prefs.edit().remove("ad_muted_by_us").apply();
                    client.setMuted(false);
                    postUi(() -> sink.show("Propaganda acabou — "
                            + "som de volta ✓", OK));
                }
                if (action == AdGuard.Action.SKIP
                        || action == AdGuard.Action.MUTE_AND_SKIP) {
                    boolean sent = client.skipAd(heuristic);
                    postUi(() -> sink.show(sent
                            ? "⏭ Comando oficial de pular "
                                + "enviado ao Chromecast ✓"
                            : "O Chromecast não aceitou pular "
                                + "agora.", sent ? OK : MUT));
                }
            } catch (Throwable e) {
                Diag.logError("propaganda", "ação falhou", e);
            }
        }, "ad-guard").start();
    }

    /** Selo/botão de propaganda refletem o estado anunciado. */
    private void updateAdUi() {
        if (adStatusView == null) return;
        try {
            CastProtocol.MediaStatus ms = castClient == null
                    ? null : castClient.mediaStatus();
            boolean announced = ms != null && ms.adPlaying;
            boolean heuristic = adDetector.heuristicAd();
            boolean ad = announced || heuristic;
            boolean canSkip = (ms != null && ms.canSkipAd())
                    || heuristic;
            String text;
            int color = TXT;
            if (heuristic && !announced) {
                double remaining = adDetector.remainingSeconds(
                        ms == null ? -1 : ms.currentTime);
                text = "📢 Propaganda detectada (duração curta)"
                        + (adMachine.mutedByUs()
                                ? " — silenciada 🔇" : "")
                        + (adWatcher.trying()
                                ? " · tentando pular… (tentativa "
                                    + adWatcher.attempts() + ")"
                                : " · tentando pular")
                        + (remaining >= 0
                                ? " · restam "
                                    + (int) Math.ceil(remaining)
                                    + "s"
                                : "")
                        + ". Se não for, toque em "
                        + "Não é propaganda.";
                color = WARN;
            } else if (ad) {
                double until = AdGuard.secondsUntilSkippable(
                        ms.whenSkippable, ms.currentBreakClipTime);
                text = adWatcher.trying()
                        ? "📢 Propaganda detectada — tentando "
                            + "pular… (tentativa "
                            + adWatcher.attempts() + ")"
                            + (adMachine.mutedByUs()
                                    ? " · silenciada 🔇" : "")
                        : "📢 Propaganda tocando"
                            + (adMachine.mutedByUs()
                                    ? " — silenciada 🔇" : "")
                            + (canSkip
                                    ? " · já pode pular ⏭"
                                    : until > 0
                                            ? " · pode pular em "
                                                + (int) Math.ceil(
                                                        until)
                                                + "s"
                                            : " · não pulável, "
                                                + "silenciada até "
                                                + "acabar")
                            + ".";
                color = WARN;
            } else if (adWatcher.skippedLastAd()) {
                text = "⏭ Propaganda pulada ✓ Vigia de olho na "
                        + "próxima.";
                color = OK;
            } else if (ms != null && ms.hasSession()) {
                text = "Nenhuma propaganda agora. "
                        + "Se entrar uma"
                        + (adHeuristic
                                ? " (anunciada ou detectada pela "
                                    + "duração curta), "
                                : " e o aplicativo anunciar, ")
                        + (adAutoMute
                                ? "silencio automaticamente"
                                : "mostro aqui")
                        + (adAutoSkip
                                ? " e tento pular."
                                : ".");
            } else {
                text = "Nada tocando no Chromecast agora. "
                        + "Silenciar/pular automático vale para "
                        + "propaganda anunciada"
                        + (adHeuristic
                                ? " ou detectada pela duração "
                                    + "curta."
                                : ".");
                color = MUT;
            }
            if (adRate.active()) {
                text = text + "\n" + adRate.statusText();
                if (adRate.accepted()) color = OK;
            }
            adStatusView.setText(text);
            adStatusView.setTextColor(color);
            if (adSpeedBtn != null) {
                adSpeedBtn.setText(adRate.active()
                        ? "⏩ Voltar ao normal (1x)"
                        : "⏩ Acelerar propaganda 10x");
            }
            if (adSkipBtn != null) {
                setBtnEnabled(adSkipBtn, canSkip);
                adSkipBtn.setText(canSkip
                        ? "⏭ Pular propaganda agora"
                        : "⏭ Pular propaganda");
            }
            if (adNotAdBtn != null) {
                setBtnEnabled(adNotAdBtn, heuristic);
            }
        } catch (Throwable e) {
            Diag.logError("propaganda", "atualizar selo falhou", e);
        }
    }

    private void showCastScreen() {
        currentRenderer = this::showCastScreen;
        setCastSelected(true);
        onCastScreen = true;
        onRemoteScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        onDiagScreen = false;
        LinearLayout root = column();
        root.addView(screenHeader(
                castName != null ? castName : "Chromecast",
                advancedSettings
                        ? "Chromecast clássico · " + castIp
                        : "Deixe a TV na entrada HDMI dele."
                                + " Trocar de aparelho é no"
                                + " Início."));

        LinearLayout statusCard = card();
        castNowView = text("Conectando ao Chromecast…", 15, TXT, true);
        statusCard.addView(castNowView);
        castStatusView = text(lastCastStatus.isEmpty()
                        ? "Conectando…" : lastCastStatus, 14,
                lastCastStatusColor, false);
        castStatusView.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        statusCard.addView(castStatusView);
        statusCard.addView(buttonRow(
                navBtn("Reconectar", () -> {
                    if (castClient != null) {
                        try { castClient.close(); }
                        catch (Throwable ignored) {}
                        castClient = null;
                    }
                    ensureCastClient();
                    setCastStatus("Reconectando ao Chromecast…", MUT);
                }),
                navBtn("Atualizar", () -> castAction(
                        "Estado atualizado", this::setCastStatus,
                        c -> {
                            c.refreshStatus();
                            return c.requestMediaStatus()
                                    || c.receiverStatus() != null;
                        }))));
        root.addView(statusCard);

        // v2.4: reprodução virou barra de progresso completa
        // (arrastar, início/meio/quase-fim, ±30s, play/pausa) —
        // vale p/ YouTube, Netflix, HBO Max e Prime Video.
        root.addView(castProgressCard(this::setCastStatus, false));
        // v3.9.0: ajustes de propaganda moram só em
        // Configurações; aqui fica um atalho de navegação
        // (sem duplicar o cartão inteiro).
        LinearLayout adShortcut = card();
        adShortcut.addView(navBtn(
                "🚫 Propagandas no Chromecast"
                        + " (ajustes em Configurações)",
                this::showSettingsScreen));
        root.addView(adShortcut);
        root.addView(cinemaCard(this::setCastStatus));

        LinearLayout volCard = card();
        volCard.addView(sectionLabel("Volume do Chromecast"));
        castVolumeLabel = text("Volume: aguardando o Chromecast…",
                16, TXT, true);
        UiKit.tabular(castVolumeLabel);
        volCard.addView(castVolumeLabel);
        castVolumeBar = new SeekBar(this);
        castVolumeBar.setMax(100);
        castVolumeBar.setProgress(
                castClient != null && castClient.volumePercent() >= 0
                        ? castClient.volumePercent() : 50);
        castVolumeBar.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,
                    int progress, boolean fromUser) {
                if (fromUser && castVolumeLabel != null) {
                    castVolumeLabel.setText("Volume: " + progress + "%"
                            + (progress >= 100 ? " — máximo" : "")
                            + (progress <= 0 ? " — mínimo" : ""));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {
                castVolumeDragging = true;
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                castVolumeDragging = false;
                castVolumeTo(bar.getProgress(),
                        MainActivity.this::setCastStatus);
            }
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(LayoutGrid.SPACE_SM);
        vlp.bottomMargin = dp(LayoutGrid.SPACE_SM);
        castVolumeBar.setLayoutParams(vlp);
        volCard.addView(castVolumeBar);
        castVolumeMinusBtn = navBtn("Volume −",
                () -> castVolumeStep(-1, this::setCastStatus));
        castVolumePlusBtn = navBtn("Volume +",
                () -> castVolumeStep(1, this::setCastStatus));
        volCard.addView(buttonRow(
                castVolumeMinusBtn,
                navBtn("Mudo", () -> castAction("Mudo enviado",
                        this::setCastStatus, c -> {
                            CastProtocol.ReceiverStatus st =
                                    c.receiverStatus();
                            return c.setMuted(st == null || !st.muted);
                        })),
                castVolumePlusBtn));
        root.addView(volCard);
        LinearLayout manage = card();
        manage.addView(sectionLabel("Gerenciar Chromecast"));
        manage.addView(navBtn("⏹ Liberar Chromecast",
                () -> castAction("Chromecast liberado",
                        this::setCastStatus, c -> c.stopApp())));
        root.addView(manage);

        setScreen(scrollOf(root), "controle", "controle:chromecast");
        updateCastNow();
        updateCastVolumeUi();
        renderYtResults();
        if (castClient != null && castClient.isConnected()) {
            castClient.refreshStatus();
        }
    }

    /** Voz: busca e já toca o primeiro no Chromecast (+ lista). */
    private void playCastYouTubeQuery(String query, StatusSink sink) {
        searchVideos(query, true, true, sink);
    }

    private void playCastYtResult(YouTubePlay.VideoResult video,
                                  StatusSink sink) {
        playCastYtResult(video, sink, 0);
    }

    private void playCastYtResult(YouTubePlay.VideoResult video,
                                  StatusSink sink,
                                  double startSeconds) {
        postUi(() -> sink.show("Achei: " + video.title
                + "\nMandando tocar no Chromecast…", MUT));
        recordProfile("youtube", "YouTube", video.title, "",
                "chromecast", "catalogo");
        castAction("Tocando no Chromecast: " + video.title, sink,
                c -> {
                    // Duração da busca completa a barra (o receiver
                    // do YouTube não informa media.duration).
                    c.noteYouTubeVideo(video.videoId, video.title,
                            video.durationSeconds());
                    return c.playYouTube(video.videoId,
                            startSeconds);
                });
    }

    // ---------------- Lista de vídeos + histórico (v1.9)
    // Pedido do Bruno: "gerar uma lista dos vídeos em busca e
    // integrar com os aplicativos do aparelho". Voz toca o 1º na
    // hora E mostra a lista para trocar; digitado mostra a lista
    // primeiro e tocar num vídeo toca no aparelho selecionado.
    // Cada linha também manda explicitamente para TV ou Chromecast,
    // abre no YouTube do celular ou compartilha o link.

    private void searchVideos(String query, boolean autoplay,
                              boolean targetCast, StatusSink sink) {
        searchVideos(query, autoplay, targetCast, sink,
                autoplay ? "voz" : "digitado");
    }

    /**
     * Busca no YouTube (v2.6): registra em "Minhas buscas" (voz
     * ou digitada, com aparelho e nº de resultados), mantém a
     * lista SEMPRE visível no topo do Assistir (antes o catálogo
     * empurrava ela pra baixo da dobra e a voz nem trocava de
     * tela) e guarda a última lista p/ restaurar ao reabrir.
     * Voz continua tocando o melhor resultado na hora — com a
     * lista visível e o tocando destacado p/ trocar.
     */
    private void searchVideos(String query, boolean autoplay,
                              boolean targetCast, StatusSink sink,
                              String source) {
        final int searchGen = ++ytSearchGen;
        // Voz fora do Assistir/Chromecast: abre o Assistir p/ a
        // lista ficar visível (era metade do "não está
        // aparecendo" — tocava, mas a lista ficava noutra tela).
        final StatusSink effectiveSink;
        if (autoplay && "voz".equals(source)
                && !onAssistirScreen && !onCastScreen
                && !onHomeScreen) {
            showAssistirScreen();
            effectiveSink = this::setAssistirStatus;
            setAssistirStatus("Procurando \"" + query
                    + "\" no YouTube — a lista aparece aqui "
                    + "embaixo.", MUT);
        } else {
            effectiveSink = sink;
        }
        recordProfile("youtube", "YouTube", query, "",
                targetCast ? "chromecast" : "tv", source);
        lastYtQuery = query;
        ytTargetCast = targetCast;
        ytSearchState = "procurando";
        ytSearchError = "";
        ytScrollPending = true;
        // Registra já (mesmo se a busca falhar, ela foi feita).
        ytSearchRecords = VideoHistory.addSearchRecord(
                ytSearchRecords,
                new VideoHistory.SearchRecord(query,
                        System.currentTimeMillis(),
                        autoMode ? "automatico"
                                : targetCast ? "chromecast" : "tv",
                        source, -1, "", ""),
                VideoHistory.MAX_SEARCH_RECORDS);
        recentSearches = VideoHistory.addSearch(recentSearches,
                query, VideoHistory.MAX_SEARCHES);
        persistVideoHistory();
        postUi(() -> {
            renderYtResults();
            renderHistory();
        });
        new Thread(() -> {
            java.util.List<YouTubePlay.VideoResult> results =
                    YouTubePlay.search(query, 10);
            if (searchGen != ytSearchGen || destroyed) return;
            if (results.isEmpty()) {
                ytSearchState = "erro";
                ytSearchError = "Não achei vídeo para \"" + query
                        + "\" (a busca do YouTube pode ter "
                        + "falhado, ou não há resultado). Confira "
                        + "o Wi-Fi e toque em Tentar de novo, ou "
                        + "busque de outro jeito.";
                ytSearchRecords = VideoHistory.addSearchRecord(
                        ytSearchRecords,
                        new VideoHistory.SearchRecord(query,
                                System.currentTimeMillis(),
                                autoMode ? "automatico"
                                        : targetCast ? "chromecast"
                                                     : "tv",
                                source, 0, "", ""),
                        VideoHistory.MAX_SEARCH_RECORDS);
                persistVideoHistory();
                postUi(() -> {
                    effectiveSink.show(ytSearchError, BAD);
                    renderYtResults();
                    renderHistory();
                    scrollToYtList();
                });
                return;
            }
            lastYtResults = results;
            lastYtIndex = 0;
            lastYtMethod = 0;
            ytSearchState = "";
            ytSearchRecords = VideoHistory.addSearchRecord(
                    ytSearchRecords,
                    new VideoHistory.SearchRecord(query,
                            System.currentTimeMillis(),
                            autoMode ? "automatico"
                                    : targetCast ? "chromecast"
                                                 : "tv",
                            source, results.size(), "", ""),
                    VideoHistory.MAX_SEARCH_RECORDS);
            persistVideoHistory();
            Diag.log("youtube", "busca \"" + query + "\" (" + source
                    + ") achou " + results.size()
                    + " vídeo(s); lista visível no Assistir");
            postUi(() -> {
                renderYtResults();
                renderHistory();
                scrollToYtList();
            });
            if (autoplay) {
                playVideo(results.get(0), targetCast, effectiveSink);
            } else {
                postUi(() -> effectiveSink.show("Achei " + results.size()
                        + " vídeo(s) para \"" + query + "\" — a "
                        + "lista está logo abaixo. Toque num vídeo "
                        + "para tocar no aparelho selecionado, ou "
                        + "use ▶ TV / ▶ Cast na linha dele.", OK));
            }
        }, "youtube-search").start();
    }

    /** Rola o Assistir até a lista do YouTube (v2.6). */
    private void scrollToYtList() {
        ScrollView scroll = onHomeScreen ? homeScrollView
                : assistirScrollView;
        if ((!onAssistirScreen && !onHomeScreen)
                || scroll == null
                || assistirYtCardView == null) {
            return;
        }
        ytScrollPending = false;
        explicitScroll();
        scroll.post(() -> {
            try {
                scroll.smoothScrollTo(0,
                        Math.max(0, assistirYtCardView.getTop()
                                - dp(8)));
            } catch (Throwable ignored) {}
        });
    }

    /** Semeia buscas dos eventos de perfil antigos do YouTube. */
    private void seedYtSearchesFromProfile() {
        try {
            for (Profile.Event e : profileEvents()) {
                if ("youtube".equals(e.type)
                        && !e.title.trim().isEmpty()) {
                    boolean exists = false;
                    for (VideoHistory.SearchRecord r
                            : ytSearchRecords) {
                        if (TvApps.normalize(r.query).equals(
                                TvApps.normalize(e.title))) {
                            exists = true;
                            break;
                        }
                    }
                    if (!exists) {
                        ytSearchRecords.add(
                                new VideoHistory.SearchRecord(
                                        e.title, e.atMs, e.device,
                                        e.source.isEmpty()
                                                ? "historico"
                                                : e.source,
                                        -1, "", ""));
                    }
                }
            }
            while (ytSearchRecords.size()
                    > VideoHistory.MAX_SEARCH_RECORDS) {
                ytSearchRecords.remove(ytSearchRecords.size() - 1);
            }
        } catch (Throwable e) {
            Diag.logError("youtube", "semear buscas do perfil "
                    + "falhou", e);
        }
    }

    /** Toca o vídeo no aparelho indicado e marca na lista/histórico. */
    private void playVideo(YouTubePlay.VideoResult video,
                           boolean targetCast, StatusSink sink) {
        playVideo(video, targetCast, sink, 0);
    }

    private void playVideo(YouTubePlay.VideoResult video,
                           boolean targetCast, StatusSink sink,
                           double startSeconds) {
        if (targetCast && castIp == null) {
            sink.show("Nenhum Chromecast salvo. Procure em Início "
                    + "primeiro.", BAD);
            return;
        }
        if (!targetCast && tvIp == null) {
            sink.show("Conecte na TV Samsung em Início primeiro.", BAD);
            return;
        }
        ytTargetCast = targetCast;
        ytPlayingId = video.videoId;
        for (int i = 0; i < lastYtResults.size(); i++) {
            if (lastYtResults.get(i).videoId.equals(video.videoId)) {
                lastYtIndex = i;
                break;
            }
        }
        ytSearchRecords = VideoHistory.markChosen(ytSearchRecords,
                lastYtQuery, video.videoId, video.title);
        videoHistory = VideoHistory.add(videoHistory,
                new VideoHistory.Entry(video.videoId, video.title,
                        video.channel, video.duration,
                        video.thumbnailUrl, lastYtQuery,
                        System.currentTimeMillis()),
                VideoHistory.MAX_ENTRIES);
        persistVideoHistory();
        // v3.3: entra em Continuar assistindo como começado
        // (posição real vem do polling no Chromecast; na
        // Samsung, que não informa posição, fica começado).
        ContinueWatching.Item prior = ContinueWatching.find(
                continueItems, "youtube", video.videoId);
        trackContinue(ContinueWatching.youtube(video,
                startSeconds > 0 ? startSeconds
                        : prior == null ? 0 : prior.positionSec,
                targetCast ? "chromecast" : "tv",
                System.currentTimeMillis()));
        Diag.log("youtube", "tocar \"" + video.title + "\" em "
                + (targetCast ? "Chromecast" : "TV Samsung")
                + (startSeconds > 0
                        ? " de " + PlaybackProgress.fmt(
                                startSeconds) : ""));
        postUi(() -> {
            renderYtResults();
            renderHistory();
        });
        if (targetCast) {
            playCastYtResult(video, sink, startSeconds);
        } else {
            final String ip = tvIp;
            final int method = lastYtMethod;
            new Thread(() -> playYtResult(ip, video, method, sink,
                    startSeconds), "youtube-play-tv").start();
        }
    }

    /** Toque na linha: aparelho selecionado (com reserva no outro). */
    private void playVideoSelected(YouTubePlay.VideoResult video,
                                   StatusSink sink) {
        boolean targetCast = onCastScreen || castSelected;
        if (targetCast && castIp == null && tvIp != null) {
            targetCast = false;
        }
        if (!targetCast && tvIp == null && castIp != null) {
            targetCast = true;
        }
        lastYtMethod = 0;
        playVideo(video, targetCast, sink);
    }

    /** Próximo/anterior da lista visível (v2.6). */
    private void stepResult(int delta, StatusSink sink) {
        if (lastYtResults.isEmpty()) {
            sink.show("Nenhuma busca ainda. Fale ou digite o que quer "
                    + "assistir primeiro — a lista aparece aqui.", MUT);
            return;
        }
        int size = lastYtResults.size();
        lastYtIndex = ((lastYtIndex + delta) % size + size) % size;
        sink.show("Resultado " + (lastYtIndex + 1) + " de " + size
                + " de \"" + lastYtQuery + "\": "
                + lastYtResults.get(lastYtIndex).title, MUT);
        playVideo(lastYtResults.get(lastYtIndex), ytTargetCast, sink);
    }

    private void persistVideoHistory() {
        try {
            prefs.edit()
                    .putString("yt_history",
                            VideoHistory.encode(videoHistory))
                    .putString("yt_searches",
                            VideoHistory.encodeSearches(recentSearches))
                    .putString("yt_search_records",
                            VideoHistory.encodeSearchRecords(
                                    ytSearchRecords))
                    .putString("yt_last_results",
                            VideoHistory.encodeResults(lastYtQuery,
                                    ytPlayingId, lastYtResults))
                    .apply();
        } catch (Throwable e) {
            Diag.logError("youtube", "salvar histórico falhou", e);
        }
    }



    // ---------------- Continuar assistindo (v3.3) ----------------

    private void persistContinue() {
        try {
            prefs.edit().putString(ContinueWatching.KEY,
                    ContinueWatching.encode(continueItems)).apply();
        } catch (Throwable e) {
            Diag.logError("continuar", "salvar posição falhou", e);
        }
    }

    private void trackContinue(ContinueWatching.Item item) {
        if (ContinueWatching.upsert(continueItems, item)) {
            persistContinue();
        }
    }

    /**
     * Posição da sessão Chromecast (polling da barra): vídeo
     * do YouTube com posição/duração vira "continuar de onde
     * parou"; >95% sai da lista (terminou).
     */
    private void trackCastPosition() {
        try {
            if (castClient == null) return;
            CastProtocol.MediaStatus ms = castClient.mediaStatus();
            if (ms == null || !ms.hasSession() || ms.adPlaying) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastContinueSaveMs < 5000) return;
            String videoId = ms.videoId != null ? ms.videoId
                    : ytPlayingId;
            if (videoId == null || videoId.isEmpty()) return;
            double pos = ms.positionNow(now);
            if (pos < 10) return;
            lastContinueSaveMs = now;
            String title = ms.title != null && !ms.title.isEmpty()
                    ? ms.title : videoId;
            ContinueWatching.Item existing =
                    ContinueWatching.find(continueItems,
                            "youtube", videoId);
            trackContinue(new ContinueWatching.Item("youtube",
                    videoId, title,
                    existing == null ? "YouTube"
                            : existing.subtitle,
                    existing == null ? "" : existing.thumbUrl,
                    ms.duration, pos, now, "chromecast"));
        } catch (Throwable e) {
            Diag.logError("continuar", "acompanhar posição falhou",
                    e);
        }
    }

    /** Cartão Continuar assistindo (Início + Assistir). */
    private LinearLayout continueCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("▶ Continuar assistindo"));
        if (continueItems.isEmpty()) {
            card.addView(emptyState("Nada pela metade ainda. Quando "
                    + "você parar um vídeo do YouTube no meio, "
                    + "ele aparece aqui para retomar do ponto "
                    + "exato; filme do catálogo aberto também "
                    + "entra como começado."));
            return card;
        }
        for (ContinueWatching.Item item : continueItems) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(LayoutGrid.SPACE_SM), 0,
                    dp(LayoutGrid.SPACE_SM));
            int percent = item.percent();
            TextView continueTitle = text(item.title, 14, TXT, true);
            UiKit.ellipsize(continueTitle, 2);
            row.addView(continueTitle);
            String detail = item.subtitle
                    + (percent >= 0
                            ? " · " + percent + "% assistido"
                                    + " · parou em "
                                    + PlaybackProgress.fmt(
                                            item.positionSec)
                                    + " de "
                                    + PlaybackProgress.fmt(
                                            item.durationSec)
                            : " · começado");
            row.addView(text(detail, 12, MUT, false));
            if (percent >= 0) {
                ProgressBar bar = new ProgressBar(this, null,
                        android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgress(percent);
                LinearLayout.LayoutParams blp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                dp(8));
                blp.topMargin = dp(LayoutGrid.SPACE_XS);
                blp.bottomMargin = dp(LayoutGrid.SPACE_XS);
                bar.setLayoutParams(blp);
                row.addView(bar);
            }
            row.addView(buttonRow(
                    navBtn(item.isYouTube()
                                    ? "▶ Continuar de onde parei"
                                    : "▶ Abrir de novo",
                            () -> resumeContinue(item, sink)),
                    navBtn("✕ Tirar da lista", () -> {
                        ContinueWatching.remove(continueItems,
                                item);
                        persistContinue();
                        rerenderCurrentScreen();
                    })));
            card.addView(row);
        }
        return card;
    }

    private void resumeContinue(ContinueWatching.Item item,
                                StatusSink sink) {
        if (item.isYouTube()) {
            YouTubePlay.VideoResult video =
                    new YouTubePlay.VideoResult(item.id, item.title,
                            item.subtitle,
                            item.durationSec > 0
                                    ? PlaybackProgress.fmt(
                                            item.durationSec)
                                    : "",
                            item.thumbUrl);
            boolean targetCast = castSelected && castIp != null;
            if (!targetCast && tvIp == null && castIp != null) {
                targetCast = true;
            }
            sink.show("Continuando \"" + item.title + "\" de "
                    + PlaybackProgress.fmt(item.resumeSeconds())
                    + "…", MUT);
            playVideo(video, targetCast, sink,
                    item.resumeSeconds());
            return;
        }
        ContentSearch.Service service =
                ContentSearch.byName(item.subtitle);
        if (service == null) {
            sink.show("Não sei em qual serviço estava \""
                    + item.title + "\". Busque no catálogo.",
                    BAD);
            return;
        }
        executeContentSearch(item.title, service.name,
                currentContext(), sink);
    }

    // ---------------- Modo cinema + sleep (v3.3) ----------------

    private LinearLayout cinemaCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("🎬 Modo cinema"));
        int volume = prefs.getInt(Cinema.KEY_VOLUME,
                Cinema.DEFAULT_VOLUME);
        String app = prefs.getString(Cinema.KEY_APP, "YouTube");
        card.addView(text("Um toque: aparelho identificado, "
                + "volume " + volume + "% no Chromecast e abre "
                + app + " (ou o último vídeo, se for YouTube). "
                + "Na TV o volume fica como está — ela não "
                + "aceita volume absoluto pelo controle.",
                13, MUT, false));
        Button start = button("🎬 Começar modo cinema", ACC);
        start.setOnClickListener(v -> startCinema(null, sink));
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(LayoutGrid.SPACE_MD);
        slp.bottomMargin = dp(LayoutGrid.SPACE_SM);
        start.setLayoutParams(slp);
        card.addView(start);
        String[] apps = {"YouTube", "Netflix", "Prime Video",
                "HBO Max"};
        Button appBtn = button("Aplicativo: " + app, BTN);
        appBtn.setOnClickListener(v -> {
            int idx = 0;
            for (int i = 0; i < apps.length; i++) {
                if (apps[i].equals(prefs.getString(
                        Cinema.KEY_APP, "YouTube"))) idx = i;
            }
            String next = apps[(idx + 1) % apps.length];
            prefs.edit().putString(Cinema.KEY_APP, next).apply();
            appBtn.setText("Aplicativo: " + next);
        });
        Button volBtn = button("Volume: " + volume + "%", BTN);
        volBtn.setOnClickListener(v -> {
            int current = prefs.getInt(Cinema.KEY_VOLUME,
                    Cinema.DEFAULT_VOLUME);
            int next = current >= 80 ? 20 : current + 15;
            prefs.edit().putInt(Cinema.KEY_VOLUME, next).apply();
            volBtn.setText("Volume: " + next + "%");
        });
        card.addView(buttonRow(appBtn, volBtn));
        if (!darkTheme) {
            card.addView(navBtn("🌙 Tema escuro p/ cinema",
                    () -> setThemeMode(Theme.DARK)));
        }
        // Sleep timer
        card.addView(sectionLabel("😴 Sleep timer"));
        sleepStatusView = text("", 13, MUT, false);
        card.addView(sleepStatusView);
        LinearLayout minutesRow = new LinearLayout(this);
        minutesRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int minutes : Cinema.SLEEP_MINUTES) {
            Button b = button(minutes + " min",
                    minutes == sleepMinutesChoice ? ACC : BTN);
            b.setTextSize(13);
            b.setOnClickListener(v -> {
                sleepMinutesChoice = minutes;
                rerenderCurrentScreen();
            });
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            lp.rightMargin = dp(LayoutGrid.SPACE_SM);
            lp.bottomMargin = dp(LayoutGrid.SPACE_SM);
            b.setLayoutParams(lp);
            minutesRow.addView(b);
        }
        card.addView(minutesRow);
        EditText custom = new EditText(this);
        custom.setHint("Ou minutos personalizados (ex.: 45)");
        custom.setInputType(InputType.TYPE_CLASS_NUMBER);
        custom.setSingleLine(true);
        card.addView(custom);
        String action = Cinema.parseSleepAction(
                prefs.getString(Cinema.KEY_SLEEP_ACTION,
                        "pausar"));
        Button actionBtn = button("Ao fim: "
                + Cinema.sleepActionLabel(action), BTN);
        actionBtn.setOnClickListener(v -> {
            String current = Cinema.parseSleepAction(
                    prefs.getString(Cinema.KEY_SLEEP_ACTION,
                            "pausar"));
            String next = "pausar".equals(current) ? "parar"
                    : "parar".equals(current) ? "desligar"
                    : "pausar";
            prefs.edit().putString(Cinema.KEY_SLEEP_ACTION, next)
                    .apply();
            actionBtn.setText("Ao fim: "
                    + Cinema.sleepActionLabel(next));
        });
        Button startSleep = button("😴 Ligar sleep timer", OK);
        startSleep.setOnClickListener(v -> {
            int minutes = sleepMinutesChoice;
            String raw = custom.getText().toString().trim();
            if (!raw.isEmpty()) {
                try {
                    minutes = Math.max(1, Math.min(600,
                            Integer.parseInt(raw)));
                } catch (NumberFormatException ignored) {}
            }
            startSleep(minutes, sink);
            rerenderCurrentScreen();
        });
        card.addView(buttonRow(actionBtn, startSleep));
        if (SleepReceiver.untilMs(this)
                > System.currentTimeMillis()) {
            card.addView(navBtn("✕ Cancelar sleep timer", () -> {
                SleepReceiver.cancel(this);
                sink.show("Sleep timer cancelado.", MUT);
                rerenderCurrentScreen();
            }));
        }
        updateSleepStatus();
        return card;
    }

    private void updateSleepStatus() {
        if (sleepStatusView == null) return;
        try {
            long until = SleepReceiver.untilMs(this);
            long remaining = until - System.currentTimeMillis();
            if (remaining > 0) {
                sleepStatusView.setText("😴 Sleep timer: "
                        + Cinema.sleepActionLabel(
                                prefs.getString(
                                        Cinema.KEY_SLEEP_ACTION,
                                        "pausar"))
                        + " em " + Cinema.countdownLabel(remaining)
                        + " (vale mesmo com o app fechado).");
            } else {
                sleepStatusView.setText("Desliga/pausa sozinho "
                        + "depois do tempo escolhido.");
            }
        } catch (Throwable ignored) {}
    }

    private void startSleep(int minutes, StatusSink sink) {
        if (minutes <= 0) {
            SleepReceiver.cancel(this);
            sink.show("Sleep timer cancelado.", MUT);
            updateSleepStatus();
            return;
        }
        long until = System.currentTimeMillis()
                + minutes * 60_000L;
        String device = castSelected && castIp != null
                ? "chromecast" : tvIp != null ? "tv"
                : "automatico";
        boolean exact = SleepReceiver.schedule(this, until,
                prefs.getString(Cinema.KEY_SLEEP_ACTION,
                        "pausar"), device);
        sink.show("😴 Sleep timer ligado: "
                + Cinema.sleepActionLabel(prefs.getString(
                        Cinema.KEY_SLEEP_ACTION, "pausar"))
                + " em " + minutes + " min."
                + (exact ? "" : " (O Android pode atrasar "
                        + "alguns minutos sem alarme exato.)"),
                OK);
        updateSleepStatus();
    }

    private void startCinema(String appName, StatusSink sink) {
        String app = appName != null ? appName
                : prefs.getString(Cinema.KEY_APP, "YouTube");
        int volume = prefs.getInt(Cinema.KEY_VOLUME,
                Cinema.DEFAULT_VOLUME);
        Diag.log("cinema", "modo cinema: app=" + app
                + " volume=" + volume + " cast=" + castSelected);
        if (castSelected && castIp != null) {
            castAction("🎬 Modo cinema: volume " + volume + "%",
                    sink, c -> c.setVolumeLevel(volume / 100.0));
        }
        if ("YouTube".equals(app) && !continueItems.isEmpty()
                && continueItems.get(0).isYouTube()) {
            resumeContinue(continueItems.get(0), sink);
            return;
        }
        DeviceContext.Service svc = DeviceContext.find(
                unifiedServices(), app, null);
        if (svc == null) {
            sink.show("Não achei o " + app + " para abrir.", BAD);
            return;
        }
        sink.show("🎬 Modo cinema: abrindo " + app + "…", MUT);
        executeService(svc, sink);
    }

    // ---------------- Novidades do perfil (v3.3) ----------------

    private LinearLayout profileNewsCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("🎬 Novidades do seu perfil"));
        boolean enabled = prefs.getBoolean(
                ProfileNews.KEY_ENABLED, true);
        boolean hasKey = !tmdbKey().isEmpty();
        card.addView(text(hasKey
                ? "Uma vez por dia confiro as novidades de "
                        + "Netflix, Prime Video e HBO Max e só "
                        + "aviso título novo que combina com o "
                        + "seu perfil. Sem spam: a primeira "
                        + "checagem só aprende o catálogo."
                : "Precisa da chave gratuita do TMDB "
                        + "(Configurações → Avançado → Catálogo "
                        + "TMDB): sem ela o catálogo é fixo e "
                        + "avisar dele seria spam.",
                13, MUT, false));
        Button toggle = button(enabled
                ? "🔔 Avisar novidades: ligado"
                : "🔔 Avisar novidades: desligado",
                enabled ? ACC : BTN);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(LayoutGrid.SPACE_MD);
        tlp.bottomMargin = dp(LayoutGrid.SPACE_SM);
        toggle.setLayoutParams(tlp);
        toggle.setOnClickListener(v -> {
            boolean next = !prefs.getBoolean(
                    ProfileNews.KEY_ENABLED, true);
            prefs.edit().putBoolean(ProfileNews.KEY_ENABLED,
                    next).apply();
            if (next) {
                NewsReceiver.schedule(this);
                ensureNotificationPermission();
            } else {
                NewsReceiver.cancel(this);
            }
            Diag.log("novidades", "avisos=" + next);
            rerenderCurrentScreen();
        });
        card.addView(toggle);
        card.addView(navBtn("↻ Conferir novidades agora", () -> {
            sink.show("Conferindo novidades do catálogo…", MUT);
            new Thread(() -> {
                try {
                    NewsReceiver.checkNow(this);
                    postUi(() -> sink.show(hasKey
                            ? "Conferi ✓ Se tiver novidade com "
                                    + "a sua cara, aviso na "
                                    + "notificação."
                            : "Sem chave TMDB ainda — conecte "
                                    + "para receber novidades.",
                            OK));
                } catch (Throwable e) {
                    Diag.logError("novidades",
                            "conferir agora falhou", e);
                }
            }, "profile-news-now").start();
        }));
        return card;
    }

    // ---------------- Fila de reprodução (v3.1) ----------------

    private void persistQueue() {
        try {
            prefs.edit().putString(PlaybackQueue.KEY,
                    PlaybackQueue.encode(ytQueue)).apply();
        } catch (Throwable e) {
            Diag.logError("fila", "salvar fila falhou", e);
        }
    }

    private void addToQueue(YouTubePlay.VideoResult video,
                            StatusSink sink) {
        int before = ytQueue.size();
        ytQueue = PlaybackQueue.add(ytQueue, video);
        persistQueue();
        Diag.log("fila", "adicionado \"" + video.title
                + "\" (fila=" + ytQueue.size() + ")");
        sink.show(ytQueue.size() > before
                ? "Na fila (" + ytQueue.size() + "): \""
                        + video.title + "\""
                : "Esse vídeo já está na fila.", OK);
        renderQueue();
    }

    /** Cartão da fila (Assistir): aguardando, na ordem. */
    private LinearLayout queueCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("Fila — aguardando"));
        queueView = new LinearLayout(this);
        queueView.setOrientation(LinearLayout.VERTICAL);
        card.addView(queueView);
        renderQueueInto(sink);
        return card;
    }

    private void renderQueue() {
        renderQueueInto(currentSink());
    }

    private void renderQueueInto(StatusSink sink) {
        if (queueView == null) return;
        try {
            queueView.removeAllViews();
            if (ytQueue.isEmpty()) {
                queueView.addView(emptyState("Fila vazia. Nos resultados "
                        + "abaixo (ou no Início), toque em "
                        + "\"+ Fila\" ou segure um vídeo e escolha "
                        + "\"Adicionar à fila\". Quando o vídeo "
                        + "atual terminar no Chromecast, o próximo "
                        + "toca sozinho."));
                return;
            }
            queueView.addView(text(ytQueue.size()
                    + " vídeo(s) aguardando — toque para tocar "
                    + "agora, ↑↓ reordena, ✕ remove.", 13, MUT,
                    false));
            for (int i = 0; i < ytQueue.size(); i++) {
                final int index = i;
                YouTubePlay.VideoResult video = ytQueue.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
                TextView queueTitle = text((i + 1) + ". "
                        + video.title, 14, TXT, true);
                UiKit.ellipsize(queueTitle, 2);
                UiKit.tabular(queueTitle);
                row.addView(queueTitle);
                if (!video.subtitle().isEmpty()) {
                    row.addView(text(video.subtitle(), 12, MUT,
                            false));
                }
                row.addView(buttonGrid(4,
                        navBtn("▶ Tocar agora", () -> {
                            ytQueue = PlaybackQueue.remove(
                                    ytQueue, index);
                            persistQueue();
                            renderQueueInto(sink);
                            playVideoSelected(video, sink);
                        }),
                        navBtn("↑", () -> {
                            ytQueue = PlaybackQueue.move(
                                    ytQueue, index, -1);
                            persistQueue();
                            renderQueueInto(sink);
                        }),
                        navBtn("↓", () -> {
                            ytQueue = PlaybackQueue.move(
                                    ytQueue, index, 1);
                            persistQueue();
                            renderQueueInto(sink);
                        }),
                        navBtn("✕", () -> {
                            ytQueue = PlaybackQueue.remove(
                                    ytQueue, index);
                            persistQueue();
                            renderQueueInto(sink);
                        })));
                queueView.addView(row);
            }
            queueView.addView(navBtn("Limpar fila", () -> {
                ytQueue = new ArrayList<>();
                persistQueue();
                renderQueueInto(sink);
                sink.show("Fila limpa.", MUT);
            }));
        } catch (Throwable e) {
            Diag.logError("fila", "desenhar fila falhou", e);
        }
    }

    /**
     * Avanço automático da fila: só com fim explícito do
     * receptor Chromecast (FINISHED ou sessão sumiu no fim).
     * Na Samsung não há sinal confiável de fim — aí a fila
     * espera o toque em "Tocar agora" (dito na tela).
     */
    private void checkQueueAdvance() {
        try {
            if (ytQueue.isEmpty() || castClient == null) return;
            long now = System.currentTimeMillis();
            if (now < queueAdvanceCooldownUntil) return;
            CastProtocol.MediaStatus ms =
                    castClient.mediaStatus();
            boolean hasSession = ms != null && ms.hasSession();
            if (hasSession && ms.isPlaying()) {
                queueWasPlaying = true;
                queueLastPosition = ms.positionNow(now);
                queueLastDuration = ms.duration;
                return;
            }
            boolean finished = PlaybackQueue.currentFinished(
                    ms == null ? null : ms.playerState,
                    ms == null ? null : ms.idleReason,
                    hasSession, queueLastPosition,
                    queueLastDuration, queueWasPlaying);
            if (!finished) return;
            YouTubePlay.VideoResult next =
                    PlaybackQueue.poll(ytQueue);
            if (next == null) return;
            queueWasPlaying = false;
            queueLastPosition = -1;
            queueAdvanceCooldownUntil = now + 8000;
            persistQueue();
            Diag.log("fila", "atual terminou; tocando próximo "
                    + "da fila: \"" + next.title + "\" (restam "
                    + ytQueue.size() + ")");
            toast("Próximo da fila: " + next.title);
            renderQueue();
            playVideo(next, true, currentSink());
        } catch (Throwable e) {
            Diag.logError("fila", "avanço da fila falhou", e);
        }
    }

    /** Linha compacta: miniatura, título, canal·duração e ações. */
    private View videoRow(YouTubePlay.VideoResult video, StatusSink sink) {
        return videoRow(video, sink, false);
    }

    private View videoRow(YouTubePlay.VideoResult video,
                          StatusSink sink,
                          boolean selectedOnly) {
        LinearLayout row = card();
        row.setPadding(dp(LayoutGrid.SPACE_SM),
                dp(LayoutGrid.SPACE_SM), dp(LayoutGrid.SPACE_SM),
                dp(LayoutGrid.SPACE_XS));
        boolean playing = video.videoId.equals(ytPlayingId);
        if (playing) {
            row.setBackground(tactileBg(TONAL_GREEN,
                    Theme.CARD_RADIUS_DP, OK));
        }
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        ImageView thumb = new ImageView(this);
        thumb.setBackground(tactileBg(BTN, Theme.CHIP_RADIUS_DP));
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        int thumbW = LayoutGrid.thumbWidthDp(innerWidthDp());
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                dp(thumbW), dp(LayoutGrid.thumbHeightDp(thumbW)));
        tlp.rightMargin = dp(LayoutGrid.SPACE_MD);
        thumb.setLayoutParams(tlp);
        top.addView(thumb);
        loadThumbnail(thumb, video.thumbnailUrl);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = text((playing ? "▶ " : "") + video.title, 14,
                TXT, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(title);
        if (playing) {
            texts.addView(chip("▶ Tocando agora", TONAL_GREEN, OK));
        }
        String sub = video.subtitle();
        if (!sub.isEmpty()) {
            TextView subView = text(sub, 12, MUT, false);
            subView.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, 0);
            texts.addView(subView);
        }
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.setOnClickListener(v -> {
            try { playVideoSelected(video, sink); }
            catch (Throwable e) {
                Diag.logError("youtube", "tocar vídeo da lista falhou", e);
            }
        });
        // Segurar abre o menu do vídeo (v2.6).
        top.setOnLongClickListener(v -> {
            videoMenu(video, sink);
            return true;
        });
        row.addView(top);
        if (selectedOnly) {
            // Início-hub: só o aparelho selecionado aparece.
            row.addView(buttonRow(
                    navBtn(castSelected ? "▶ Chromecast"
                                    : "▶ TV Samsung",
                            () -> playVideoSelected(video, sink)),
                    navBtn("📱 Celular",
                            () -> openVideoOnPhone(video, sink)),
                    navBtn("+ Fila",
                            () -> addToQueue(video, sink)),
                    navBtn(favoriteLabel(Favorites.video(video)),
                            () -> toggleFavorite(
                                    Favorites.video(video), sink)),
                    navBtn("↗ Compartilhar",
                            () -> shareVideo(video, sink))));
        } else {
            row.addView(buttonRow(
                    navBtn("▶ TV", () -> {
                        lastYtMethod = 0;
                        playVideo(video, false, sink);
                    }),
                    navBtn("▶ Cast",
                            () -> playVideo(video, true, sink)),
                    navBtn("📱 Celular",
                            () -> openVideoOnPhone(video, sink)),
                    navBtn("+ Fila",
                            () -> addToQueue(video, sink)),
                    navBtn(favoriteLabel(Favorites.video(video)),
                            () -> toggleFavorite(
                                    Favorites.video(video), sink)),
                    navBtn("↗ Compartilhar",
                            () -> shareVideo(video, sink))));
        }
        return row;
    }

    /**
     * Lista de resultados SEMPRE com estado visível (v2.6):
     * procurando, erro com Tentar de novo, vazia com orientação
     * ou os vídeos — nunca um buraco em branco.
     */
    private void fillYtList(LinearLayout container, StatusSink sink) {
        fillYtList(container, sink, false);
    }

    private void fillYtList(LinearLayout container, StatusSink sink,
                            boolean selectedOnly) {
        container.removeAllViews();
        if ("procurando".equals(ytSearchState)) {
            container.addView(text("🔎 Procurando \"" + lastYtQuery
                    + "\" no YouTube…", 14, MUT, true));
            if (!lastYtResults.isEmpty()) {
                container.addView(text("Enquanto isso, a lista "
                        + "anterior continua aqui embaixo.",
                        12, MUT, false));
            }
        } else if ("erro".equals(ytSearchState)) {
            container.addView(text("⚠️ " + ytSearchError, 14, BAD,
                    false));
            container.addView(buttonRow(
                    navBtn("🔁 Tentar de novo", () -> {
                        sink.show("Procurando \"" + lastYtQuery
                                + "\" de novo…", MUT);
                        searchVideos(lastYtQuery, false,
                                ytTargetCast, sink, "historico");
                    }),
                    navBtn("Ver minhas buscas", () -> {
                        if (!onAssistirScreen) {
                            showAssistirScreen();
                        }
                        scrollToYtList();
                    })));
        }
        if (lastYtResults.isEmpty()) {
            if (ytSearchState.isEmpty()) {
                container.addView(emptyState("Nenhum vídeo na lista "
                        + "ainda. Digite acima e toque em Buscar, "
                        + "ou fale no microfone: \"quero ver "
                        + "My Little Pony\". A lista de resultados "
                        + "aparece aqui e fica guardada."));
            }
            return;
        }
        container.addView(sectionLabel("Resultados de \""
                + lastYtQuery + "\" (" + lastYtResults.size()
                + ") — toque para tocar"));
        for (YouTubePlay.VideoResult video : lastYtResults) {
            container.addView(videoRow(video, sink, selectedOnly));
        }
    }

    /** Menu de segurar num vídeo da lista (v2.6). */
    private void videoMenu(YouTubePlay.VideoResult video,
                           StatusSink sink) {
        // No Início-hub só o aparelho selecionado aparece.
        java.util.List<String> labels = new ArrayList<>();
        java.util.List<Runnable> actions = new ArrayList<>();
        labels.add("▶ Tocar no aparelho selecionado");
        actions.add(() -> playVideoSelected(video, sink));
        labels.add("➕ Adicionar à fila");
        actions.add(() -> addToQueue(video, sink));
        if (!onHomeScreen) {
            labels.add("📡 Tocar no Chromecast");
            actions.add(() -> playVideo(video, true, sink));
            labels.add("📺 Tocar na TV Samsung");
            actions.add(() -> {
                lastYtMethod = 0;
                playVideo(video, false, sink);
            });
        }
        labels.add("📱 Abrir no celular");
        actions.add(() -> openVideoOnPhone(video, sink));
        labels.add("⏭ Próximo resultado");
        actions.add(() -> stepResult(1, sink));
        labels.add("⏮ Resultado anterior");
        actions.add(() -> stepResult(-1, sink));
        labels.add("↗ Compartilhar");
        actions.add(() -> shareVideo(video, sink));
        alertBuilder()
                .setTitle(video.title)
                .setItems(labels.toArray(new String[0]),
                        (dialog, which) -> {
                    try {
                        actions.get(which).run();
                    } catch (Throwable e) {
                        Diag.logError("youtube",
                                "menu do vídeo falhou", e);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void renderYtResults() {
        try {
            if (assistirYtListView != null
                    && (onAssistirScreen || onHomeScreen)) {
                fillYtList(assistirYtListView,
                        onHomeScreen ? this::setHomeStatus
                                : this::setAssistirStatus,
                        onHomeScreen);
            }
            if (castYtListView != null && onCastScreen) {
                fillYtList(castYtListView, this::setCastStatus);
            }
        } catch (Throwable e) {
            Diag.logError("youtube", "desenhar lista de vídeos falhou", e);
        }
    }

    /**
     * "Minhas buscas no YouTube" + vídeos recentes (v2.6, pedido
     * do Bruno: identificar tudo o que foi buscado e ir
     * selecionando). Tocar numa busca reexecuta e mostra a
     * lista; tocar no escolhido repete o vídeo; ✕ apaga uma;
     * limpar apaga tudo.
     */
    private void renderHistory() {
        if (assistirHistoryView == null
                || (!onAssistirScreen && !onHomeScreen)) return;
        StatusSink sink = onHomeScreen ? this::setHomeStatus
                : this::setAssistirStatus;
        try {
            assistirHistoryView.removeAllViews();
            if (ytSearchRecords.isEmpty() && videoHistory.isEmpty()) {
                assistirHistoryView.addView(emptyState("Nada ainda. "
                        + "Busque um vídeo acima ou fale \"quero "
                        + "ver …\" no microfone — cada busca fica "
                        + "guardada aqui, com data e aparelho, "
                        + "para você selecionar de novo."));
                return;
            }
            if (!ytSearchRecords.isEmpty()) {
                assistirHistoryView.addView(sectionLabel(
                        "Minhas buscas no YouTube ("
                                + ytSearchRecords.size() + ")"));
                for (VideoHistory.SearchRecord record
                        : ytSearchRecords) {
                    assistirHistoryView.addView(
                            searchRecordRow(record, sink));
                }
            }
            if (!videoHistory.isEmpty()) {
                assistirHistoryView.addView(sectionLabel(
                        "Vídeos recentes — toque para repetir"));
                for (VideoHistory.Entry entry : videoHistory) {
                    assistirHistoryView.addView(videoRow(
                            entry.toVideo(),
                            sink));
                }
            }
            assistirHistoryView.addView(navBtn(
                    "🗑️ Limpar buscas e vídeos recentes", () -> {
                        alertBuilder()
                                .setTitle("Limpar histórico?")
                                .setMessage("Apaga minhas buscas "
                                        + "do YouTube e os vídeos "
                                        + "recentes deste celular.")
                                .setPositiveButton("Limpar",
                                        (d, w) -> {
                                            videoHistory =
                                                    new ArrayList<>();
                                            recentSearches =
                                                    new ArrayList<>();
                                            ytSearchRecords =
                                                    new ArrayList<>();
                                            persistVideoHistory();
                                            renderHistory();
                                            sink.show(
                                                    "Histórico "
                                                    + "limpo.", MUT);
                                        })
                                .setNegativeButton("Cancelar", null)
                                .show();
                    }));
        } catch (Throwable e) {
            Diag.logError("youtube", "desenhar histórico falhou", e);
        }
    }

    /** Linha de uma busca guardada: reexecutar/escolhido/apagar. */
    private View searchRecordRow(VideoHistory.SearchRecord record,
                                 StatusSink sink) {
        LinearLayout row = card();
        row.setPadding(dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_SM));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text("🔎 " + record.query, 15, TXT, true));
        String detail = Format.searchWhen(record.whenMs,
                System.currentTimeMillis());
        if (!record.detailLabel().isEmpty()) {
            detail += " · " + record.detailLabel();
        }
        texts.addView(text(detail, 12, MUT, false));
        if (!record.chosenTitle.isEmpty()) {
            texts.addView(text("Escolhido: " + record.chosenTitle,
                    12, OK, false));
        }
        top.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button del = button("✕", POWER_BG);
        del.setContentDescription("Apagar busca " + record.query);
        del.setOnClickListener(v -> {
            ytSearchRecords = VideoHistory.removeSearch(
                    ytSearchRecords, record.query);
            recentSearches = VideoHistory.removeSearch(
                    recentSearches.stream().map(q ->
                            new VideoHistory.SearchRecord(q, 0, "",
                                    "", -1, "", ""))
                            .collect(java.util.stream.Collectors
                                    .toList()),
                    record.query).stream().map(r -> r.query)
                    .collect(java.util.stream.Collectors.toList());
            persistVideoHistory();
            renderHistory();
            sink.show("Busca \"" + record.query
                    + "\" apagada do histórico.", MUT);
        });
        top.addView(del);
        row.addView(top);
        Button rerun = navBtn("▶ Ver resultados desta busca",
                () -> {
                    if (assistirYtInput != null) {
                        assistirYtInput.setText(record.query);
                    }
                    sink.show("Procurando \""
                            + record.query + "\" de novo — a "
                            + "lista aparece logo acima.", MUT);
                    searchVideos(record.query, false,
                            castSelected, sink,
                            "historico");
                });
        if (!record.chosenVideoId.isEmpty()) {
            Button replay = navBtn("↩ Repetir o escolhido",
                    () -> {
                        // Acha o vídeo no histórico p/ miniatura;
                        // senão monta só com id+título.
                        YouTubePlay.VideoResult video = null;
                        for (VideoHistory.Entry e : videoHistory) {
                            if (e.videoId.equals(
                                    record.chosenVideoId)) {
                                video = e.toVideo();
                                break;
                            }
                        }
                        if (video == null) {
                            video = new YouTubePlay.VideoResult(
                                    record.chosenVideoId,
                                    record.chosenTitle);
                        }
                        lastYtQuery = record.query;
                        playVideoSelected(video,
                                sink);
                    });
            row.addView(buttonRow(rerun, replay));
        } else {
            row.addView(rerun);
        }
        return row;
    }

    /** Miniatura assíncrona com cache leve; nunca na thread da UI. */
    private void loadThumbnail(ImageView view, String url) {
        if (url == null || url.isEmpty()) return;
        Bitmap cached = thumbCache.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        view.setTag(url);
        thumbPool.execute(() -> {
            java.net.HttpURLConnection conn = null;
            try {
                conn = (java.net.HttpURLConnection)
                        new java.net.URL(url).openConnection();
                conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                try (java.io.InputStream in = conn.getInputStream()) {
                    Bitmap bmp = BitmapFactory.decodeStream(in);
                    if (bmp != null) {
                        thumbCache.put(url, bmp);
                        postUi(() -> {
                            if (url.equals(view.getTag())) {
                                view.setImageBitmap(bmp);
                            }
                        });
                    }
                }
            } catch (Throwable e) {
                Diag.logError("youtube", "miniatura falhou", e);
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    /** Abre o vídeo no YouTube do celular (ou navegador, reserva). */
    private void openVideoOnPhone(YouTubePlay.VideoResult video,
                                  StatusSink sink) {
        try {
            Diag.log("youtube", "abrir no celular: " + video.videoId);
            Intent intent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse(YouTubePlay.watchUrl(video.videoId)));
            intent.setPackage("com.google.android.youtube");
            try {
                startActivity(intent);
            } catch (Throwable noApp) {
                intent.setPackage(null);
                startActivity(intent);
            }
            sink.show("Abrindo \"" + video.title + "\" no celular…", MUT);
        } catch (Throwable e) {
            Diag.logError("youtube", "abrir vídeo no celular falhou", e);
            sink.show("Não consegui abrir o vídeo no celular.", BAD);
        }
    }

    private void shareVideo(YouTubePlay.VideoResult video,
                            StatusSink sink) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, video.title);
            send.putExtra(Intent.EXTRA_TEXT,
                    YouTubePlay.shareText(video));
            startActivity(Intent.createChooser(send,
                    "Compartilhar vídeo"));
        } catch (Throwable e) {
            Diag.logError("youtube", "compartilhar vídeo falhou", e);
            sink.show("Não consegui abrir o compartilhamento.", BAD);
        }
    }

    // ---------------- Aplicativos do celular (v1.9) + contexto (v2.0)

    /** Detecta (uma vez) quais apps de streaming estão no celular. */
    private java.util.List<PhoneApps.PhoneApp> detectPhoneApps() {
        if (installedPhoneApps != null) return installedPhoneApps;
        installedPhoneApps = new ArrayList<>();
        android.content.pm.PackageManager pm = getPackageManager();
        for (PhoneApps.PhoneApp app : PhoneApps.catalog()) {
            for (String pkg : app.packages) {
                try {
                    if (pm.getLaunchIntentForPackage(pkg) != null) {
                        installedPhoneApps.add(app);
                        installedPhonePackages.put(app.name, pkg);
                        break;
                    }
                } catch (Throwable ignored) {}
            }
        }
        Diag.log("celular", "apps de streaming detectados: "
                + installedPhonePackages);
        return installedPhoneApps;
    }

    private String castStatusLine() {
        String describe = null;
        if (castClient != null && castClient.isConnected()
                && castClient.receiverStatus() != null) {
            describe = castClient.receiverStatus().describe();
        }
        return DeviceSummary.castStatusLine(castIp, castName,
                describe);
    }

    /** Contexto atual: aparelho selecionado manda no roteamento. */
    private DeviceContext.Context currentContext() {
        return castSelected ? DeviceContext.Context.CHROMECAST
                : DeviceContext.Context.SAMSUNG;
    }

    /**
     * Seletor de aparelho (Automático/Samsung/Chromecast) usado
     * em Início, Controle, Apps e Assistir. A escolha fica salva
     * e decide onde os aplicativos abrem.
     */
    /** Grade única: TV mapeada + catálogos, sem duplicar serviço. */
    private java.util.List<DeviceContext.Service> unifiedServices() {
        detectPhoneApps();
        return DeviceContext.merge(tvApps,
                installedPhonePackages.keySet());
    }

    /**
     * Blocos de serviço em grade responsiva (v3.4): 2 colunas
     * no celular em pé, mais em paisagem/tablet, menos com
     * fonte grande — tiles da mesma linha com altura igual e
     * última linha completada p/ manter as colunas alinhadas.
     */
    private LinearLayout serviceGrid(
            java.util.List<DeviceContext.Service> services,
            StatusSink sink) {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        DeviceContext.Context context = currentContext();
        int cols = LayoutGrid.appColumns(innerWidthDp(),
                fontScale());
        for (int i = 0; i < services.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.FILL_VERTICAL);
            for (int j = 0; j < cols; j++) {
                View tile;
                if (i + j < services.size()) {
                    tile = serviceTile(services.get(i + j), context, sink);
                } else {
                    tile = spacer();
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (j > 0) lp.leftMargin = dp(LayoutGrid.GRID_GAP_DP);
                lp.bottomMargin = dp(LayoutGrid.GRID_GAP_DP);
                tile.setLayoutParams(lp);
                row.addView(tile);
            }
            grid.addView(row);
        }
        return grid;
    }

    private View serviceTile(DeviceContext.Service svc,
                             DeviceContext.Context context,
                             StatusSink sink) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(tactileBg(CARD, Theme.TILE_RADIUS_DP,
                svc.running && !castSelected ? OK : BORDER));
        tile.setElevation(dp(2));
        int tilePad = dp(LayoutGrid.SPACE_LG);
        tile.setPadding(tilePad, tilePad, tilePad, tilePad);
        tile.setClipToPadding(true);
        TextView avatar = text(svc.name.substring(0, 1), 20,
                Color.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        Catalog.ServiceInfo catSvc = Catalog.serviceByName(svc.name);
        avatar.setBackground(tactileBg(
                catSvc != null ? catSvc.color : ACC,
                Theme.AVATAR_RADIUS_DP));
        if (catSvc == null) avatar.setTextColor(ON_ACC);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(
                dp(52), dp(52));
        avLp.bottomMargin = dp(LayoutGrid.SPACE_SM);
        avatar.setLayoutParams(avLp);
        tile.addView(avatar);
        TextView svcName = text(svc.name, 16,
                svc.running && !castSelected ? OK : TXT, true);
        UiKit.ellipsize(svcName, 2);
        tile.addView(svcName);
        TextView badge = text(DeviceContext.badge(svc), 12, MUT, false);
        badge.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, 0);
        UiKit.ellipsize(badge, 2);
        tile.addView(badge);
        TextView sub = text(DeviceContext.subtitle(svc, context),
                12, ACC, true);
        sub.setPadding(0, dp(LayoutGrid.SPACE_XS), 0, 0);
        UiKit.ellipsize(sub, 2);
        tile.addView(sub);
        // Ações secundárias do contexto Samsung (fechar/buscar vídeos).
        if (!castSelected && svc.running) {
            Button close = button("✖ Fechar", POWER_BG);
            close.setTextSize(13);
            close.setOnClickListener(v -> closeApps(
                    java.util.Collections.singletonList(
                            new TvApps.TvApp(svc.tvAppId, svc.name)),
                    null));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(LayoutGrid.SPACE_SM);
            close.setLayoutParams(clp);
            tile.addView(close);
        } else if (svc.isYouTube()) {
            Button search = button("🔎 Buscar vídeos", BTN);
            search.setTextSize(13);
            search.setOnClickListener(v -> showAssistirScreen());
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(LayoutGrid.SPACE_SM);
            search.setLayoutParams(slp);
            tile.addView(search);
        }
        tile.setOnClickListener(v -> {
            try { executeService(svc, sink); }
            catch (Throwable e) {
                Diag.logError("contexto", "abrir " + svc.name + " falhou", e);
                sink.show("Não consegui abrir o " + svc.name + " ("
                        + WsClient.describe(e) + ").", BAD);
            }
        });
        tile.setOnLongClickListener(v -> {
            try { serviceMenu(svc, sink); }
            catch (Throwable e) {
                Diag.logError("contexto", "menu " + svc.name + " falhou", e);
            }
            return true;
        });
        return tile;
    }

    /**
     * Executa o serviço pelo contexto selecionado — o coração da
     * v2.0. Samsung: na televisão. Chromecast: aplicativo do
     * celular + Cast (YouTube direto no Chromecast).
     */
    private void executeService(DeviceContext.Service svc,
                                StatusSink sink) {
        DeviceContext.Context context = currentContext();
        DeviceContext.Action action = DeviceContext.route(svc, context);
        recordProfile("abrir", svc.name, svc.name, "",
                autoMode ? "automatico"
                        : castSelected ? "chromecast" : "tv",
                "catalogo");
        Diag.log("contexto", "selecionou " + svc.name + " com contexto "
                + DeviceContext.label(context) + " -> " + action
                + " (naTV=" + svc.onTv + " noCelular="
                + svc.phoneInstalled + ")");
        vibrate();
        switch (action) {
            case OPEN_ON_TV:
                if (tvIp == null) {
                    sink.show("Nenhuma TV Samsung salva. Procure os "
                            + "aparelhos em Início primeiro.", BAD);
                    showHomeScreen();
                } else {
                    launchTvApp(svc.name, svc.tvAppId, sink);
                }
                break;
            case INSTALL_ON_TV:
                if (tvIp == null) {
                    sink.show("Nenhuma TV Samsung salva para instalar. "
                            + "Procure os aparelhos em Início primeiro.",
                            BAD);
                    showHomeScreen();
                    break;
                }
                sink.show("O " + svc.name + " ainda não está confirmado "
                        + "na TV. Abrindo a página dele na loja da TV "
                        + "automaticamente — confirme Instalar + OK "
                        + "lá.", MUT);
                confirmInstall(svc.installApp, sink, true);
                break;
            case OPEN_PHONE_CAST:
                phoneAppGuidance(svc.phoneApp, sink);
                break;
            case OPEN_YOUTUBE_CAST:
                sink.show("Abrindo o YouTube no Chromecast… Para "
                        + "escolher o vídeo, fale no microfone ou "
                        + "busque em Assistir.", MUT);
                castAction("YouTube aberto no Chromecast", sink,
                        c -> c.launchApp(CastProtocol.APP_YOUTUBE));
                break;
            case PLAY_STORE_OR_TV:
                playStoreOrTv(svc, sink);
                break;
            default:
                sink.show("Não tenho um caminho para abrir o " + svc.name
                        + " neste aparelho. Segure o dedo no bloco "
                        + "para ver as opções.", BAD);
        }
    }

    /** Sem app no celular: Play Store ou abrir na Samsung. */
    private void playStoreOrTv(DeviceContext.Service svc,
                               StatusSink sink) {
        String msg = svc.phoneApp != null
                ? "O " + svc.name + " não está instalado neste "
                  + "celular, então não dá para transmitir dele para "
                  + "o Chromecast. Você pode instalar o aplicativo "
                  + "pela Play Store ou abrir o " + svc.name
                  + " direto na TV Samsung."
                : "O " + svc.name + " só existe na TV Samsung (não "
                  + "tem aplicativo do celular para transmitir).";
        AlertDialog.Builder builder = alertBuilder()
                .setTitle(svc.name)
                .setMessage(msg)
                .setNegativeButton("Fechar", null);
        if (svc.phoneApp != null) {
            builder.setPositiveButton("Instalar pela Play Store",
                    (d, w) -> openPlayStore(svc.phoneApp, sink));
        }
        if (svc.tvAppId != null && tvIp != null) {
            builder.setNeutralButton("Abrir na TV Samsung", (d, w) -> {
                setCastSelected(false);
                launchTvApp(svc.name, svc.tvAppId, sink);
            });
        }
        builder.show();
    }

    private void openPlayStore(PhoneApps.PhoneApp app, StatusSink sink) {
        String pkg = app.packages.length > 0 ? app.packages[0] : null;
        try {
            Diag.log("celular", "abrindo Play Store para " + app.name
                    + " (" + pkg + ")");
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse(
                                "market://details?id=" + pkg)));
            } catch (Throwable noStore) {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://play.google.com"
                                + "/store/apps/details?id=" + pkg)));
            }
            sink.show("Abrindo a Play Store no " + app.name
                    + ". Depois de instalar, volte aqui com o "
                    + "Chromecast selecionado e toque nele de novo.",
                    MUT);
        } catch (Throwable e) {
            Diag.logError("celular", "Play Store " + app.name + " falhou", e);
            sink.show("Não consegui abrir a Play Store neste celular.",
                    BAD);
        }
    }

    /** Segurar o dedo: alternativas fora do contexto atual. */
    private void serviceMenu(DeviceContext.Service svc, StatusSink sink) {
        java.util.List<String> labels = new ArrayList<>();
        java.util.List<Runnable> actions = new ArrayList<>();
        if (svc.tvAppId != null && tvIp != null) {
            labels.add("▶ Abrir na TV Samsung");
            actions.add(() -> {
                setCastSelected(false);
                launchTvApp(svc.name, svc.tvAppId, sink);
            });
        }
        if (svc.phoneApp != null && svc.phoneInstalled) {
            labels.add("📱 Abrir no celular p/ transmitir");
            actions.add(() -> {
                if (castIp != null) setCastSelected(true);
                phoneAppGuidance(svc.phoneApp, sink);
            });
        }
        if (svc.phoneApp != null && !svc.phoneInstalled) {
            labels.add("⬇️ Instalar no celular (Play Store)");
            actions.add(() -> openPlayStore(svc.phoneApp, sink));
        }
        if (advancedSettings && !castSelected && svc.installApp != null && !svc.onTv) {
            labels.add("⬇️ Instalar na TV");
            actions.add(() -> confirmInstall(svc.installApp, sink, true));
        }
        if (advancedSettings && !castSelected && svc.onTv) {
            labels.add("🗑️ Desinstalar da TV (guiado)");
            actions.add(() -> showManageScreen(svc.name));
        }
        if (svc.isYouTube()) {
            labels.add("🔎 Buscar vídeos");
            actions.add(this::showAssistirScreen);
        }
        if (advancedSettings) {
            labels.add("📤 Compartilhar lista");
            actions.add(this::shareAppsList);
        }
        alertBuilder()
                .setTitle(svc.name + " — " + DeviceContext.badge(svc))
                .setItems(labels.toArray(new String[0]),
                        (d, which) -> actions.get(which).run())
                .setNegativeButton("Cancelar", null)
                .show();
    }


    /**
     * v2.2 (pedido do Bruno): sem diálogo de permissão — tocar no
     * aplicativo no contexto Chromecast abre ele no celular na
     * hora; a orientação do Cast vira status/toast depois.
     */
    private void phoneAppGuidance(PhoneApps.PhoneApp app, StatusSink sink) {
        Diag.log("celular", "abrindo " + app.name + " direto (sem "
                + "diálogo, contexto Chromecast)");
        openPhoneApp(app, sink);
        toast("Escolha o filme no " + app.name + " e toque no Cast "
                + "para "
                + (castName != null ? "\"" + castName + "\""
                                    : "o Chromecast") + ".");
    }

    /** Abre o aplicativo de streaming no celular. */
    private void openPhoneApp(PhoneApps.PhoneApp app, StatusSink sink) {
        try {
            detectPhoneApps();
            String pkg = installedPhonePackages.get(app.name);
            Intent intent = pkg == null ? null
                    : getPackageManager().getLaunchIntentForPackage(pkg);
            if (intent == null) {
                Diag.log("celular", app.name + " não encontrado no celular");
                DeviceContext.Service svc = DeviceContext.find(
                        unifiedServices(), app.name, app.tvAppId);
                if (svc != null) {
                    playStoreOrTv(svc, sink);
                } else {
                    sink.show("Não encontrei o " + app.name
                            + " instalado neste celular.", BAD);
                }
                return;
            }
            Diag.log("celular", "abrindo " + app.name + " (" + pkg + ")");
            startActivity(intent);
            sink.show("Abrindo o " + app.name + " no celular. Escolha o "
                    + "filme, toque no ícone de transmitir (Cast) e "
                    + "selecione "
                    + (castName != null ? "\"" + castName + "\""
                            : "o Chromecast") + ".", OK);
        } catch (Throwable e) {
            Diag.logError("celular", "abrir " + app.name + " falhou", e);
            sink.show("Não consegui abrir o " + app.name
                    + " no celular.", BAD);
        }
    }

    // ---------------- v2.1: versão + buscar filme/série ----------------

    /** Resumo dos aparelhos/contexto (Sobre, compartilhar, diag). */
    private String deviceSummaryText() {
        detectPhoneApps();
        return DeviceSummary.text(castSelected, tvIp, tvModel,
                wsPaired, castIp, castName,
                castClient != null && castClient.isConnected(),
                Build.MANUFACTURER, Build.MODEL,
                Build.VERSION.RELEASE,
                String.valueOf(installedPhonePackages.keySet()))
                + "\nAparelhos salvos: "
                + DeviceList.summaryLine(deviceRegistry,
                        selectedDeviceId) + ".";
    }

    /**
     * Tela "Sobre e versões" (Configurações): versão atual, histórico
     * completo v1.0→atual, resumo dos aparelhos, copiar/compartilhar
     * e verificação de atualização por manifesto configurável.
     */
    private void showAboutScreen() {
        currentRenderer = this::showAboutScreen;
        onSettingsScreen = true;
        onRemoteScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        onDiagScreen = false;
        onAssistirScreen = false;
        LinearLayout root = column();
        root.addView(screenHeader("Sobre e versões",
                "Controle de versões do aplicativo."));
        LinearLayout current = card();
        current.addView(sectionLabel("Versão atual"));
        TextView cur = text(AppInfo.NAME + " "
                + AppVersion.label() + "\nEntrega: "
                + AppVersion.BUILD_DATE + "\n\n" + deviceSummaryText(),
                14, TXT, false);
        cur.setTextIsSelectable(true);
        current.addView(cur);
        current.addView(buttonRow(
                navBtn("📋 Copiar resumo", () -> {
                    try {
                        ClipboardManager cm = (ClipboardManager)
                                getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText(
                                    "versao-castcontrol",
                                    AppVersion.shareText(
                                            deviceSummaryText())));
                            toast("Resumo da versão copiado.");
                        }
                    } catch (Throwable e) {
                        Diag.logError("versao", "copiar falhou", e);
                    }
                }),
                navBtn("📤 Compartilhar", () -> {
                    try {
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(Intent.EXTRA_SUBJECT,
                                AppInfo.NAME + " "
                                        + AppVersion.label());
                        send.putExtra(Intent.EXTRA_TEXT,
                                AppVersion.shareText(
                                        deviceSummaryText()));
                        startActivity(Intent.createChooser(send,
                                "Enviar resumo da versão"));
                    } catch (Throwable e) {
                        Diag.logError("versao", "compartilhar falhou", e);
                        toast("Não consegui abrir o compartilhamento.");
                    }
                })));
        root.addView(current);

        LinearLayout update = card();
        update.addView(sectionLabel("Atualização"));
        update.addView(text("Versão atual: " + AppVersion.label()
                + "\n" + lastCheckText()
                + (updateBadgeText().isEmpty() ? ""
                        : "\n" + updateBadgeText())
                + "\nVerifique e instale em Configurações → "
                + "Atualizações (baixa, confere o SHA-256 e "
                + "instala por cima, sem perder nada).",
                13, MUT, false));
        update.addView(navBtn("⬆️ Abrir Atualizações",
                this::showSettingsScreen));
        root.addView(update);

        LinearLayout history = card();
        history.addView(sectionLabel("Histórico de versões"));
        TextView hist = text(AppVersion.changelogText(), 13, TXT,
                false);
        hist.setTextIsSelectable(true);
        history.addView(hist);
        root.addView(history);

        Button back = button("← Voltar", BTN);
        back.setOnClickListener(v -> showSettingsScreen());
        root.addView(back);
        setScreen(scrollOf(root), "configuracoes", "configuracoes:sobre");
    }


    // ---------------- Atualização automática (v3.1) --------

    private String updateManifestUrl() {
        String url = prefs.getString(
                UpdatePolicy.KEY_MANIFEST_URL, "");
        return url == null ? "" : url.trim();
    }

    private void setUpdateStatus(String msg, int color) {
        lastUpdateStatus = msg;
        lastUpdateStatusColor = color;
        if (updateStatusView != null) {
            updateStatusView.setText(msg);
            updateStatusView.setTextColor(color);
        }
    }

    /** Verificação silenciosa ao abrir (12h, só se configurado). */
    private void maybeAutoCheckUpdate() {
        try {
            boolean auto = prefs.getBoolean(
                    UpdatePolicy.KEY_AUTO_CHECK, true);
            long last = prefs.getLong(
                    UpdatePolicy.KEY_LAST_CHECK_MS, 0);
            if (UpdatePolicy.shouldAutoCheck(auto,
                    updateManifestUrl(), last,
                    System.currentTimeMillis())) {
                checkForUpdate(false);
            }
        } catch (Throwable e) {
            Diag.logError("update", "auto-check falhou", e);
        }
    }

    /**
     * Verifica o manifesto (HTTPS). Manual mostra tudo;
     * automático fica silencioso se não houver novidade/erro
     * e respeita o "Depois" de 24h por versão.
     */
    private void checkForUpdate(boolean manual) {
        try {
            if (updateChecking) return;
            String url = updateManifestUrl();
            if (url.isEmpty()) {
                if (manual) {
                    setUpdateStatus("Atualização automática ainda "
                            + "não configurada. Ative as "
                            + "configurações avançadas e informe "
                            + "seu GitHub (usuário/repositório) — "
                            + "o passo a passo está no UPDATE.md "
                            + "do projeto. Você está na "
                            + AppVersion.label() + ".", MUT);
                }
                return;
            }
            if (!UpdatePolicy.isHttpsUrl(url)) {
                if (manual) {
                    setUpdateStatus("O endereço do manifesto "
                            + "precisa ser https:// válido.", BAD);
                }
                return;
            }
            updateChecking = true;
            if (manual) {
                setUpdateStatus("Verificando atualização…", MUT);
            }
            Diag.log("update", "verificando manifesto "
                    + UpdatePolicy.redactUrl(url));
            new Thread(() -> {
                UpdateManifest manifest = null;
                String error = null;
                try {
                    manifest = UpdateClient.fetchManifest(url);
                } catch (Throwable e) {
                    error = e.getMessage() != null
                            ? e.getMessage()
                            : "não consegui verificar";
                    Diag.logError("update",
                            "manifesto falhou", e);
                }
                final UpdateManifest found = manifest;
                final String finalError = error;
                postUi(() -> {
                    updateChecking = false;
                    prefs.edit().putLong(
                            UpdatePolicy.KEY_LAST_CHECK_MS,
                            System.currentTimeMillis()).apply();
                    if (finalError != null || found == null) {
                        if (manual) {
                            setUpdateStatus("Não consegui "
                                    + "verificar: " + finalError
                                    + ". Toque em Verificar "
                                    + "agora para tentar de novo.",
                                    BAD);
                        }
                        return;
                    }
                    UpdateManifest.Decision decision =
                            found.decide(AppVersion.VERSION_CODE);
                    Diag.log("update", "manifesto "
                            + found.label() + " -> " + decision
                            + " (atual " + AppVersion.label()
                            + ")");
                    if (decision
                            == UpdateManifest.Decision.UP_TO_DATE) {
                        knownUpdate = null;
                        prefs.edit()
                                .remove(UpdatePolicy.KEY_KNOWN_CODE)
                                .remove(UpdatePolicy.KEY_KNOWN_NAME)
                                .apply();
                        if (manual) {
                            setUpdateStatus("Você já está na "
                                    + "versão mais recente ("
                                    + AppVersion.label() + ").",
                                    OK);
                        }
                        return;
                    }
                    knownUpdate = found;
                    prefs.edit()
                            .putInt(UpdatePolicy.KEY_KNOWN_CODE,
                                    found.versionCode)
                            .putString(UpdatePolicy.KEY_KNOWN_NAME,
                                    found.versionName)
                            .apply();
                    boolean snoozed = UpdatePolicy.isSnoozed(
                            found.versionCode,
                            prefs.getInt(
                                    UpdatePolicy.KEY_SNOOZE_CODE,
                                    0),
                            prefs.getLong(
                                    UpdatePolicy.KEY_SNOOZE_UNTIL_MS,
                                    0),
                            System.currentTimeMillis());
                    setUpdateStatus("Nova versão disponível: "
                            + found.label() + ".", OK);
                    if (manual || !snoozed) {
                        showUpdateDialog(found, decision);
                    }
                });
            }, "update-check").start();
        } catch (Throwable e) {
            updateChecking = false;
            Diag.logError("update", "verificar falhou", e);
        }
    }

    private void showUpdateDialog(UpdateManifest manifest,
            UpdateManifest.Decision decision) {
        try {
            StringBuilder body = new StringBuilder();
            body.append("Você está na ").append(AppVersion.label())
                    .append(".\nNova versão: ")
                    .append(manifest.label()).append(".");
            if (manifest.sizeBytes > 0) {
                body.append("\nTamanho: ")
                        .append(String.format(
                                java.util.Locale.ROOT, "%.1f MB",
                                manifest.sizeBytes / 1048576.0));
            }
            if (decision == UpdateManifest.Decision
                    .NEEDS_INTERMEDIATE) {
                body.append("\n\n⚠️ Esta versão pede uma "
                        + "intermediária antes (código mínimo ")
                        .append(manifest.minVersionCode)
                        .append("). Atualize primeiro para a "
                                + "versão intermediária publicada.");
            }
            if (!manifest.notes.isEmpty()) {
                body.append("\n\nNovidades:\n")
                        .append(manifest.notes);
            }
            body.append("\n\nInstala por cima, sem perder "
                    + "pareamento, histórico nem configurações "
                    + "(mesma assinatura).");
            new AlertDialog.Builder(this)
                    .setTitle("Atualização disponível")
                    .setMessage(body.toString())
                    .setPositiveButton("Atualizar agora",
                            (d, w) -> downloadUpdate(manifest))
                    .setNegativeButton("Depois", (d, w) -> {
                        prefs.edit()
                                .putInt(UpdatePolicy
                                        .KEY_SNOOZE_CODE,
                                        manifest.versionCode)
                                .putLong(UpdatePolicy
                                        .KEY_SNOOZE_UNTIL_MS,
                                        System.currentTimeMillis()
                                                + UpdatePolicy
                                                        .SNOOZE_MS)
                                .apply();
                        setUpdateStatus("Nova versão "
                                + manifest.label()
                                + " disponível — lembro de novo "
                                + "amanhã, ou atualize em "
                                + "Configurações → Atualizações.",
                                MUT);
                    })
                    .show();
        } catch (Throwable e) {
            Diag.logError("update", "diálogo falhou", e);
        }
    }

    private void downloadUpdate(UpdateManifest manifest) {
        if (updateDownloading) return;
        updateDownloading = true;
        updateCancelled.set(false);
        ProgressBar bar = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        TextView label = text("Baixando " + manifest.label()
                + "… 0%", 15, TXT, false);
        UiKit.tabular(label);
        LinearLayout box = column();
        box.setPadding(dp(LayoutGrid.SPACE_XL),
                dp(LayoutGrid.SPACE_SM), dp(LayoutGrid.SPACE_XL),
                dp(LayoutGrid.SPACE_XS));
        box.addView(label);
        box.addView(bar);
        AlertDialog dialog = alertBuilder()
                .setTitle("Atualizando")
                .setView(box)
                .setNegativeButton("Cancelar", (d, w) -> {
                    updateCancelled.set(true);
                    setUpdateStatus("Download cancelado.", MUT);
                })
                .setCancelable(false)
                .create();
        dialog.show();
        File dir = new File(getCacheDir(), "updates");
        File dest = new File(dir, AppInfo.APK_FILE_NAME);
        Diag.log("update", "baixando " + manifest.label()
                + " de " + UpdatePolicy.redactUrl(manifest.apkUrl));
        new Thread(() -> {
            String error = null;
            try {
                UpdateClient.downloadApk(manifest, dest,
                        (downloaded, total) -> postUi(() -> {
                            int percent = total > 0
                                    ? (int) (downloaded * 100
                                            / total) : -1;
                            if (percent >= 0) {
                                bar.setProgress(percent);
                                label.setText("Baixando "
                                        + manifest.label() + "… "
                                        + percent + "%");
                            } else {
                                label.setText("Baixando "
                                        + manifest.label() + "… "
                                        + (downloaded / 1024)
                                        + " KB");
                            }
                        }),
                        updateCancelled);
            } catch (Throwable e) {
                error = e.getMessage() != null
                        ? e.getMessage() : "download falhou";
                Diag.logError("update", "download falhou", e);
            }
            final String finalError = error;
            postUi(() -> {
                updateDownloading = false;
                try { dialog.dismiss(); } catch (Throwable ignored) {}
                if (finalError != null) {
                    setUpdateStatus(finalError, BAD);
                    new AlertDialog.Builder(this)
                            .setTitle("Não consegui atualizar")
                            .setMessage(finalError)
                            .setPositiveButton("Tentar de novo",
                                    (d, w) ->
                                            downloadUpdate(manifest))
                            .setNegativeButton("Depois", null)
                            .show();
                    return;
                }
                setUpdateStatus("Download conferido (SHA-256 ✓). "
                        + "Abrindo o instalador…", OK);
                String identityError = UpdateInstaller
                        .verifyArchive(this, dest,
                                manifest.versionCode);
                if (identityError != null) {
                    Diag.log("update", "APK recusado: "
                            + identityError);
                    setUpdateStatus("Atualização recusada: "
                            + identityError + ". Nada foi "
                            + "instalado.", BAD);
                    return;
                }
                prefs.edit().putString(
                        UpdatePolicy.KEY_PENDING_APK,
                        dest.getAbsolutePath())
                        .putInt("update_pending_code",
                                manifest.versionCode)
                        .putString("update_pending_sha",
                                manifest.sha256)
                        .putLong("update_pending_at",
                                System.currentTimeMillis())
                        .apply();
                installDownloadedUpdate(dest);
            });
        }, "update-download").start();
    }

    private void installDownloadedUpdate(File apk) {
        try {
            if (!UpdateInstaller.canInstall(this)) {
                new AlertDialog.Builder(this)
                        .setTitle("Permitir instalar")
                        .setMessage("Para atualizar sozinho, o "
                                + "Android pede sua permissão: "
                                + "na próxima tela, ative "
                                + "\"Permitir desta fonte\" para "
                                + "o " + AppInfo.NAME + " e volte — eu "
                                + "continuo a instalação.")
                        .setPositiveButton("Abrir permissão",
                                (d, w) -> UpdateInstaller
                                        .openInstallPermissionSettings(
                                                this))
                        .setNegativeButton("Depois", null)
                        .show();
                return;
            }
            boolean opened = UpdateInstaller.install(this, apk);
            Diag.log("update", "instalador aberto=" + opened);
            if (!opened) {
                setUpdateStatus("Não consegui abrir o "
                        + "instalador. Toque em Atualizar agora "
                        + "para tentar de novo.", BAD);
            }
        } catch (Throwable e) {
            Diag.logError("update", "instalar falhou", e);
        }
    }

    /** Voltou da tela de permissão: continua se já pode. */
    private void resumePendingInstallIfAllowed() {
        try {
            String path = prefs.getString(
                    UpdatePolicy.KEY_PENDING_APK, "");
            if (path == null || path.isEmpty()) return;
            File apk = new File(path);
            long at = prefs.getLong("update_pending_at", 0);
            boolean fresh = at > 0 && System.currentTimeMillis()
                    - at < 10 * 60_000L;
            File expectedDir = new File(getCacheDir(), "updates");
            boolean inPlace = apk.getCanonicalPath().startsWith(
                    expectedDir.getCanonicalPath());
            if (!apk.isFile() || !fresh || !inPlace) {
                prefs.edit().remove(UpdatePolicy.KEY_PENDING_APK)
                        .remove("update_pending_at").apply();
                return;
            }
            if (UpdateInstaller.canInstall(this)) {
                prefs.edit().remove(UpdatePolicy.KEY_PENDING_APK)
                        .remove("update_pending_at").apply();
                String identityError = UpdateInstaller
                        .verifyArchive(this, apk, prefs.getInt(
                                "update_pending_code", 0));
                if (identityError != null) {
                    setUpdateStatus("Atualização recusada: "
                            + identityError, BAD);
                    return;
                }
                installDownloadedUpdate(apk);
            }
        } catch (Throwable e) {
            Diag.logError("update", "retomar instalação", e);
        }
    }

    private String updateBadgeText() {
        return UpdateText.badge(
                prefs.getInt(UpdatePolicy.KEY_KNOWN_CODE, 0),
                prefs.getString(UpdatePolicy.KEY_KNOWN_NAME, ""),
                AppVersion.VERSION_CODE);
    }

    private String lastCheckText() {
        return UpdateText.lastCheck(prefs.getLong(
                UpdatePolicy.KEY_LAST_CHECK_MS, 0));
    }

    /** Cartão simples: Configurações → Atualizações. */
    private LinearLayout updateCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Atualizações"));
        card.addView(text("Versão atual: " + AppVersion.label()
                + "\n" + lastCheckText(), 14, TXT, false));
        String badge = updateBadgeText();
        if (!badge.isEmpty()) {
            TextView b = text(badge, 14, OK, true);
            b.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            card.addView(b);
        }
        if (updateManifestUrl().isEmpty()) {
            card.addView(text("Atualização automática ainda não "
                    + "configurada: ative as configurações "
                    + "avançadas abaixo e informe seu GitHub. "
                    + "Enquanto isso, versões novas chegam pelo "
                    + "link da Muse (instala por cima).",
                    13, MUT, false));
        }
        CheckBox auto = new CheckBox(this);
        auto.setText("Verificar automaticamente ao abrir "
                + "(no máximo a cada 12 horas)");
        auto.setTextColor(TXT);
        auto.setTextSize(14);
        auto.setChecked(prefs.getBoolean(
                UpdatePolicy.KEY_AUTO_CHECK, true));
        auto.setOnCheckedChangeListener((v, checked) -> {
            prefs.edit().putBoolean(
                    UpdatePolicy.KEY_AUTO_CHECK, checked).apply();
            Diag.log("update", "verificação automática="
                    + checked);
        });
        card.addView(auto);
        Button check = button("🔎 Verificar agora", ACC);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(LayoutGrid.SPACE_MD);
        check.setLayoutParams(lp);
        check.setOnClickListener(v -> checkForUpdate(true));
        card.addView(check);
        updateStatusView = text(lastUpdateStatus, 13,
                lastUpdateStatusColor, false);
        updateStatusView.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        card.addView(updateStatusView);
        return card;
    }

    /** Configuração avançada: GitHub ou manifesto direto. */
    private LinearLayout updateSetupCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Fonte de atualização"));
        card.addView(text("Informe seu GitHub e o app monta o "
                + "endereço do manifesto (update.json na branch "
                + "main) e espera o APK nas Releases. Passo a "
                + "passo completo no UPDATE.md do projeto. "
                + "Também aceita qualquer endereço https de "
                + "manifesto.", 13, MUT, false));
        EditText user = new EditText(this);
        user.setHint("Usuário do GitHub");
        user.setHintTextColor(MUT);
        user.setTextColor(TXT);
        user.setSingleLine(true);
        user.setText(prefs.getString(
                UpdatePolicy.KEY_GITHUB_USER, ""));
        card.addView(user);
        EditText repo = new EditText(this);
        repo.setHint("Repositório (ex.: "
                + AppInfo.REPOSITORY_HINT + ")");
        repo.setHintTextColor(MUT);
        repo.setTextColor(TXT);
        repo.setSingleLine(true);
        repo.setText(prefs.getString(
                UpdatePolicy.KEY_GITHUB_REPO, ""));
        card.addView(repo);
        EditText url = new EditText(this);
        url.setHint("Ou endereço do manifesto (https://…)");
        url.setHintTextColor(MUT);
        url.setTextColor(TXT);
        url.setSingleLine(true);
        url.setText(updateManifestUrl());
        card.addView(url);
        TextView status = text("", 13, MUT, false);
        card.addView(buttonRow(
                navBtn("Usar este GitHub", () -> {
                    String u = user.getText().toString().trim();
                    String r = repo.getText().toString().trim();
                    String derived =
                            UpdatePolicy.githubManifestUrl(u, r);
                    if (derived == null) {
                        status.setText("Usuário/repositório "
                                + "inválidos — use só letras, "
                                + "números, hífen, ponto e _.");
                        status.setTextColor(BAD);
                        return;
                    }
                    prefs.edit()
                            .putString(UpdatePolicy.KEY_GITHUB_USER, u)
                            .putString(UpdatePolicy.KEY_GITHUB_REPO, r)
                            .putString(UpdatePolicy.KEY_MANIFEST_URL,
                                    derived)
                            .apply();
                    url.setText(derived);
                    status.setText("Pronto: manifesto em "
                            + derived + "\nAPK esperado na Release: "
                            + UpdatePolicy.githubReleaseApkUrl(
                                    u, r, "vX.Y.Z"));
                    status.setTextColor(OK);
                    Diag.log("update", "fonte GitHub configurada");
                }),
                navBtn("Salvar endereço", () -> {
                    String value = url.getText().toString().trim();
                    if (!value.isEmpty()
                            && !UpdatePolicy.isHttpsUrl(value)) {
                        status.setText("O endereço precisa ser "
                                + "https:// válido.");
                        status.setTextColor(BAD);
                        return;
                    }
                    prefs.edit().putString(
                            UpdatePolicy.KEY_MANIFEST_URL, value)
                            .apply();
                    status.setText(value.isEmpty()
                            ? "Fonte apagada."
                            : "Endereço salvo: "
                                    + UpdatePolicy.redactUrl(value));
                    status.setTextColor(OK);
                })));
        status.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        card.addView(status);
        return card;
    }

    /**
     * Cartão "Buscar filme/série" (Assistir): título + serviço.
     * Pelo contexto: Samsung abre o serviço na TV; Chromecast abre
     * a busca no aplicativo do celular para transmitir (Cast).
     */
    private LinearLayout contentSearchCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("Buscar filme/série"));
        TextView info = text(castSelected
                ? "Digite o título, escolha o serviço e toque em "
                  + "Buscar: abre a busca dele no celular, já "
                  + "preenchida — escolha o filme e toque no Cast "
                  + "para o Chromecast"
                  + (castName != null ? " \"" + castName + "\"" : "")
                  + ". Ou fale: \"assistir Duna no HBO Max\"."
                : "Digite o título, escolha o serviço e toque em "
                  + "Buscar: abre o serviço na TV Samsung para você "
                  + "procurar o título nele. Ou fale: \"procurar "
                  + "Matrix na Netflix\". Para transmitir do celular, "
                  + "selecione o Chromecast acima.",
                13, MUT, false);
        info.setPadding(0, 0, 0, dp(LayoutGrid.SPACE_MD));
        card.addView(info);
        EditText titleInput = new EditText(this);
        titleInput.setHint("Nome do filme ou da série");
        titleInput.setHintTextColor(MUT);
        titleInput.setTextColor(TXT);
        titleInput.setSingleLine(true);
        titleInput.setText(contentTitleDraft);
        titleInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,
                    int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a,
                    int b, int c) {
                contentTitleDraft = s == null ? "" : s.toString();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        card.addView(titleInput);

        java.util.List<ContentSearch.Service> services =
                ContentSearch.services();
        java.util.List<Button> serviceBtns = new ArrayList<>();
        Button[] gridBtns = new Button[services.size()];
        for (int i = 0; i < services.size(); i++) {
            ContentSearch.Service svc = services.get(i);
            Button b = button(svc.name,
                    svc.name.equals(contentService) ? ACC : BTN);
            b.setTextSize(13);
            b.setOnClickListener(v -> {
                contentService = svc.name;
                prefs.edit().putString("content_service", svc.name)
                        .apply();
                for (Button other : serviceBtns) {
                    setButtonBg(other,
                            other.getText().toString()
                                    .equals(contentService)
                                    ? ACC : BTN);
                }
            });
            serviceBtns.add(b);
            gridBtns[i] = b;
        }
        LinearLayout grid = buttonGrid(4, gridBtns);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(LayoutGrid.SPACE_MD);
        grid.setLayoutParams(glp);
        card.addView(grid);

        Button search = button(castSelected
                ? "🔎 Buscar no celular p/ transmitir"
                : "🔎 Buscar na TV Samsung", ACC);
        search.setOnClickListener(v -> {
            String title = titleInput.getText().toString().trim();
            if (!ContentSearch.isUsableTitle(title)) {
                sink.show("Digite o nome do filme ou da série "
                        + "primeiro.", BAD);
                return;
            }
            executeContentSearch(title, contentService,
                    currentContext(), sink);
        });
        card.addView(search);

        // v2.3: se o serviço abriu sem buscar, ciclar os caminhos
        // e marcar o que funcionou (fica guardado por serviço).
        if (!lastContentTitle.isEmpty()
                && !lastContentService.isEmpty()) {
            TextView lastLabel = text("Última busca: \""
                    + lastContentTitle + "\" no "
                    + lastContentService + " · caminho: "
                    + lastContentVariant
                    + ". Não buscou? Tente outro caminho; quando "
                    + "buscar de verdade, marque \"Esse "
                    + "funcionou\".", 13, MUT, false);
            lastLabel.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_SM));
            card.addView(lastLabel);
            Button nextPath = button("🔁 Tentar outro caminho", ACC);
            nextPath.setOnClickListener(
                    v -> tryNextContentVariant(sink));
            Button worked = button("✓ Esse funcionou", OK);
            worked.setOnClickListener(
                    v -> markContentVariantWorks(sink));
            Button didnt = button("✗ Não buscou", BTN);
            didnt.setOnClickListener(v -> {
                Diag.log("conteudo", "Bruno marcou não buscou: "
                        + lastContentService + " caminho="
                        + lastContentVariant);
                // v3.3: aprende — esse caminho sai da frente
                // nesta versão do app do serviço, e o próximo
                // melhor abre direto.
                ContentSearch.Service svc =
                        ContentSearch.byName(lastContentService);
                if (svc != null && svc.phoneApp() != null) {
                    String pkg = installedPhonePackages.get(
                            svc.phoneApp().name);
                    String stored = ContentSearch
                            .withFailedVariant(prefs.getString(
                                    "content_variant_failed", ""),
                                    svc.name, pkg,
                                    appVersionCode(pkg),
                                    lastContentVariant);
                    prefs.edit().putString(
                            "content_variant_failed", stored)
                            .apply();
                    openContentVariant(svc, lastContentTitle,
                            sink, 0);
                } else {
                    tryNextContentVariant(sink);
                }
            });
            card.addView(buttonGrid(3, nextPath, worked, didnt));
        }

        if (!contentRecents.isEmpty()) {
            TextView recentLabel = text("Buscas recentes de filme/série",
                    12, MUT, true);
            recentLabel.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, dp(LayoutGrid.SPACE_XS));
            card.addView(recentLabel);
            for (ContentSearch.Recent recent : contentRecents) {
                Button row = navBtn("↩ " + recent.label(), () -> {
                    contentTitleDraft = recent.title;
                    if (ContentSearch.byName(recent.serviceName)
                            != null) {
                        contentService = recent.serviceName;
                    }
                    executeContentSearch(recent.title,
                            recent.serviceName, currentContext(), sink);
                });
                row.setTextSize(13);
                LinearLayout.LayoutParams rlp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(LayoutGrid.SPACE_SM);
                row.setLayoutParams(rlp);
                card.addView(row);
            }
        }
        return card;
    }

    /** Recolore um botão compacto mantendo o estilo da casa. */
    private void setButtonBg(Button b, int bgColor) {
        b.setBackground(tactileBg(bgColor,
                Theme.BUTTON_RADIUS_DP));
        b.setTextColor(buttonTextColor(bgColor));
    }

    /**
     * Executa a busca de conteúdo pelo contexto — o mais perto que
     * dá, sem fingir: não existe API pública de Netflix/Prime/Max
     * para escolher e tocar direto no Chromecast (DRM + conta).
     * Samsung: abre o serviço na TV. Chromecast: abre a busca do
     * serviço no celular (deep link) e orienta o Cast.
     *
     * v3.10.1 (diagnóstico real): o pedido é classificado antes
     * (ContentSearch.classify) — nome do serviço nunca vira
     * título ("buscar Prime Video no Prime Video"), ID/link do
     * YouTube vai p/ o YouTube (nunca busca na Netflix) e tudo
     * passa pela fila serial de abrir/buscar (2º pedido executa
     * em ordem, nunca é ignorado em silêncio).
     */
    private void executeContentSearch(String title, String serviceName,
            DeviceContext.Context context, StatusSink sink) {
        try {
            ContentSearch.Request request =
                    ContentSearch.classify(title, serviceName);
            if (request == null) {
                sink.show("Não conheço esse serviço para buscar \""
                        + title + "\".", BAD);
                return;
            }
            vibrate();
            if (request.route == ContentSearch.Route.YOUTUBE) {
                Diag.log("conteudo", "pedido era ID/link do "
                        + "YouTube; roteando p/ o YouTube (não "
                        + "buscar em streaming)");
                sink.show("Isso é um vídeo do YouTube — tocando "
                        + "no YouTube, não buscando em streaming…",
                        MUT);
                boolean targetCast = context
                        == DeviceContext.Context.CHROMECAST;
                playVideo(new YouTubePlay.VideoResult(
                        request.videoId, "Vídeo do YouTube"),
                        targetCast, sink);
                return;
            }
            ContentSearch.Service service = request.service;
            contentService = service.name;
            prefs.edit().putString("content_service", service.name)
                    .apply();
            if (request.route == ContentSearch.Route.OPEN_ONLY) {
                Diag.log("conteudo", "só abrir " + service.name
                        + " (" + request.reason + ")");
                sink.show("Abrindo o " + service.name
                        + " (sem buscar nada dentro dele)…", MUT);
                if (context == DeviceContext.Context.SAMSUNG) {
                    if (tvIp == null) {
                        sink.show("Nenhuma TV Samsung salva. "
                                + "Procure os aparelhos em Início "
                                + "primeiro.", BAD);
                        showHomeScreen();
                        return;
                    }
                    launchTvApp(service.name, service.tvAppId,
                            sink);
                } else {
                    enqueueLaunch("phone:" + service.name,
                            "Abrir " + service.name, sink, () -> {
                                try {
                                    PhoneApps.PhoneApp app =
                                            service.phoneApp();
                                    if (app != null) {
                                        openPhoneApp(app, sink);
                                    } else {
                                        sink.show("Não tenho o app do "
                                                + service.name
                                                + " no celular.",
                                                BAD);
                                    }
                                } finally {
                                    finishLaunchJob();
                                }
                            });
                }
                return;
            }
            String searchTitle = request.title;
            contentTitleDraft = searchTitle;
            contentRecents = ContentSearch.addRecent(contentRecents,
                    searchTitle, service.name);
            prefs.edit()
                    .putString("content_recents",
                            ContentSearch.encodeRecent(contentRecents))
                    .apply();
            Diag.log("conteudo", "buscar \"" + searchTitle
                    + "\" no " + service.name + " contexto="
                    + DeviceContext.label(context));
            recordProfile("busca", service.name, searchTitle, "",
                    context == DeviceContext.Context.CHROMECAST
                            ? "chromecast" : "tv", "digitado");
            copyTitleToClipboard(searchTitle);
            if (context == DeviceContext.Context.SAMSUNG) {
                if (tvIp == null) {
                    sink.show("Nenhuma TV Samsung salva. Procure os "
                            + "aparelhos em Início primeiro.", BAD);
                    showHomeScreen();
                    return;
                }
                // Abrir + buscar = UM trabalho na fila: o 2º
                // pedido espera este terminar (antes a automação
                // rodava solta e o abrir seguinte era ignorado).
                enqueueLaunch("tv-search:" + service.name + ":"
                                + TvApps.normalize(searchTitle),
                        "Buscar \"" + searchTitle + "\" no "
                                + service.name,
                        sink, () -> new Thread(() -> {
                            try {
                                postUi(() -> sink.show("Abrindo o "
                                        + service.name
                                        + " na TV Samsung e buscando "
                                        + "\"" + searchTitle
                                        + "\" nele…", MUT));
                                int code = launchTvAppBlocking(
                                        service.name,
                                        service.tvAppId, sink);
                                if (code >= 200 && code < 300) {
                                    tvContentSearchAutomation(
                                            service, searchTitle,
                                            sink);
                                } else {
                                    showLaunchResult(service.name,
                                            code, sink);
                                }
                            } finally {
                                finishLaunchJob();
                            }
                        }, "tv-content-search").start());
            } else {
                enqueueLaunch("phone-search:" + service.name + ":"
                                + TvApps.normalize(searchTitle),
                        "Buscar \"" + searchTitle + "\" no "
                                + service.name,
                        sink, () -> {
                            try {
                                openContentOnPhone(service,
                                        searchTitle, sink);
                            } finally {
                                finishLaunchJob();
                            }
                        });
            }
        } catch (Throwable e) {
            Diag.logError("conteudo", "buscar falhou", e);
            sink.show("Não consegui buscar \"" + title + "\" ("
                    + WsClient.describe(e) + ").", BAD);
        }
    }

    /**
     * Busca dentro do serviço na Samsung (v2.2, experimental):
     * espera o app abrir, manda KEY_SEARCH, aguarda o teclado da
     * TV (imeStart) e digita o título (SendInputString + End).
     * Roda na thread do trabalho da fila (v3.10.1), depois do
     * abrir confirmar. Se o teclado não abrir, avisa sem travar
     * — o serviço já está aberto na TV.
     */
    private void tvContentSearchAutomation(ContentSearch.Service service,
                                           String title,
                                           StatusSink sink) {
        try {
            sleepQuiet(4500);
            WsClient client = ws;
            if (client == null || !client.isOpen() || !wsPaired) {
                Diag.log("conteudo", "busca na TV sem pareamento "
                        + "ativo; " + service.name + " só abriu");
                postUi(() -> sink.show("Abri o " + service.name
                        + " na TV, mas não estou conectado para "
                        + "digitar a busca. Procure \"" + title
                        + "\" na busca dele com as setas.", MUT));
                return;
            }
            Diag.log("conteudo", "busca na TV: KEY_SEARCH dentro "
                    + "do " + service.name);
            postUi(() -> sendKey("KEY_SEARCH"));
            boolean ime = waitIme(3500);
            Diag.log("conteudo", "busca na TV: teclado aberto="
                    + ime);
            boolean queued = client.sendText(SamsungProtocol
                    .inputStringMessage(title));
            boolean endQueued = queued && client.sendText(
                    SamsungProtocol.inputEndMessage());
            Diag.log("conteudo", "busca na TV: texto \"" + title
                    + "\" enviado=" + queued + " SendInputEnd="
                    + endQueued);
            postUi(() -> sink.show(queued
                    ? "Busquei \"" + title + "\" no "
                      + service.name + " da TV"
                      + (ime ? " ✓ Escolha com as setas + OK."
                             : " (o teclado da TV não confirmou; "
                               + "se não apareceu, abra a lupa "
                               + "dele e digite — o título está "
                               + "copiado no celular).")
                    : "Abri o " + service.name + " na TV, mas "
                      + "não consegui digitar a busca. Procure \""
                      + title + "\" na lupa dele.",
                    queued && ime ? OK : MUT));
        } catch (Throwable e) {
            Diag.logError("conteudo", "busca na TV falhou", e);
        }
    }

    /** Copia o título (reserva se a busca não preencher). */
    private void setSensitiveClip(String label, String value) {
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return;
            ClipData clip = ClipData.newPlainText(label, value);
            if (Build.VERSION.SDK_INT >= 33) {
                android.os.PersistableBundle extras =
                        new android.os.PersistableBundle();
                extras.putBoolean(
                        "android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(extras);
            }
            cm.setPrimaryClip(clip);
        } catch (Throwable e) {
            Diag.logError("clipboard", "copiar falhou", e);
        }
    }

    private void copyTitleToClipboard(String title) {
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(
                            Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData
                        .newPlainText("titulo", title));
                Diag.log("conteudo", "título copiado p/ área de "
                        + "transferência: \"" + title + "\"");
            }
        } catch (Throwable e) {
            Diag.logError("conteudo", "copiar título falhou", e);
        }
    }

    /**
     * Contexto Chromecast (v2.2, pedido do Bruno): abre a busca
     * do serviço no celular AUTOMATICAMENTE, sem diálogo de
     * permissão. Diálogo só se o app não estiver instalado
     * (Play Store ou abrir na Samsung). A orientação do Cast vai
     * em status/toast, e o título vai copiado como reserva.
     */
    private void openContentOnPhone(ContentSearch.Service service,
                                    String title, StatusSink sink) {
        detectPhoneApps();
        PhoneApps.PhoneApp phoneApp = service.phoneApp();
        boolean installed = phoneApp != null
                && installedPhonePackages.containsKey(phoneApp.name);
        if (!installed && phoneApp != null) {
            DeviceContext.Service svc = DeviceContext.find(
                    unifiedServices(), service.name, service.tvAppId);
            if (svc != null) {
                playStoreOrTv(svc, sink);
                return;
            }
        }
        copyTitleToClipboard(title);
        toast("Buscando \"" + title + "\" no " + service.name
                + " — título copiado, cole na busca se não "
                + "preencher. Depois Cast para "
                + (castName != null ? "\"" + castName + "\""
                                    : "o Chromecast") + ".");
        openContentDeepLink(service, title, sink);
    }

    /**
     * Rota de busca (v2.3): tenta as rotas do serviço em ordem
     * (a marcada como "esse funcionou" primeiro), registrando
     * qual abriu. Inclui intents de busca do Android
     * (ACTION_SEARCH etc.) além dos endereços — no teste real os
     * endereços abriram Netflix/Prime na tela inicial, sem
     * buscar. Rota que não resolve cai para a próxima; rota que
     * abre sem buscar, o Bruno cicla com "Tentar outro caminho"
     * no cartão Buscar filme/série (Assistir).
     */
    private void openContentDeepLink(ContentSearch.Service service,
                                     String title, StatusSink sink) {
        openContentVariant(service, title, sink, 0);
    }

    /** Abre a partir do índice dado (ciclo), caindo p/ próximas. */
    private void openContentVariant(ContentSearch.Service service,
            String title, StatusSink sink, int startIndex) {
        String preferred = ContentSearch.preferredVariant(
                prefs.getString("content_variant_pref", ""),
                service.name);
        detectPhoneApps();
        PhoneApps.PhoneApp phoneApp = service.phoneApp();
        String pkg = phoneApp == null ? null
                : installedPhonePackages.get(phoneApp.name);
        // v3.3: rota que já deu ActivityNotFound neste
        // serviço/versão do app é pulada (diagnóstico real:
        // intent-busca e esquema próprio não resolvem;
        // começa direto na https com pacote).
        java.util.Set<String> failed =
                ContentSearch.failedVariants(
                        prefs.getString("content_variant_failed",
                                ""),
                        service.name, pkg, appVersionCode(pkg));
        java.util.List<ContentSearch.DeepLink> variants =
                ContentSearch.orderedVariants(service, title,
                        preferred, failed);
        if (!failed.isEmpty()) {
            Diag.log("conteudo", "pulando rotas que já falharam "
                    + "no " + service.name + ": " + failed);
        }
        if (variants.isEmpty()) {
            sink.show("Não consegui montar a busca do "
                    + service.name + ".", BAD);
            return;
        }
        String cast = castName != null ? "\"" + castName + "\""
                : "o Chromecast";
        int from = Math.max(0, Math.min(startIndex,
                variants.size() - 1));
        for (int i = from; i < variants.size(); i++) {
            ContentSearch.DeepLink variant = variants.get(i);
            if (variant.pinPackage && pkg == null) continue;
            try {
                Intent intent = buildSearchIntent(variant, pkg);
                Diag.log("conteudo", "rota " + service.name
                        + " variante=" + variant.label
                        + " acao=" + variant.action
                        + (variant.url != null
                                ? " url=" + variant.url : "")
                        + (variant.query != null
                                ? " busca=\"" + variant.query + "\""
                                : "")
                        + " pacote="
                        + (variant.pinPackage ? pkg : "(livre)")
                        + " indice=" + i + "/" + variants.size());
                startActivity(intent);
                Diag.log("conteudo", "rota " + variant.label
                        + " abriu no " + service.name
                        + " (resultado da busca só ele vê)");
                lastContentTitle = title;
                lastContentService = service.name;
                lastContentVariant = variant.label;
                lastContentVariantIndex = i;
                contentSearchDirty = true;
                sink.show("Busca por \"" + title + "\" aberta no "
                        + service.name + " (caminho " + variant.label
                        + ", " + (i + 1) + " de " + variants.size()
                        + "). Título copiado — se não buscou, volte "
                        + "aqui em Assistir e toque em \"Tentar "
                        + "outro caminho\", ou cole na lupa dele. "
                        + "Escolha o título e toque no Cast para "
                        + cast + ".", OK);
                return;
            } catch (android.content.ActivityNotFoundException e) {
                // Falha permanente nesta versão do app: guarda
                // p/ pular da próxima vez (v3.3).
                String stored = ContentSearch.withFailedVariant(
                        prefs.getString("content_variant_failed",
                                ""),
                        service.name, pkg, appVersionCode(pkg),
                        variant.label);
                prefs.edit().putString("content_variant_failed",
                        stored).apply();
                Diag.log("conteudo", "variante " + variant.label
                        + " não resolve no " + service.name
                        + " (ActivityNotFound); marcada p/ pular "
                        + "nesta versão do app, tentando a próxima");
            } catch (Throwable routeError) {
                Diag.log("conteudo", "variante " + variant.label
                        + " falhou (" + WsClient.describe(routeError)
                        + "); tentando a próxima");
            }
        }
        Diag.log("conteudo", "nenhuma rota de busca abriu; "
                + "abrindo o app do celular");
        if (phoneApp != null && pkg != null) {
            lastContentTitle = title;
            lastContentService = service.name;
            lastContentVariant = "(abrir app)";
            lastContentVariantIndex = variants.size() - 1;
            contentSearchDirty = true;
            sink.show("Abrindo o " + service.name + " no celular. "
                    + "O título \"" + title + "\" está copiado — "
                    + "cole na busca dele e toque no Cast para "
                    + cast + ".", MUT);
            openPhoneApp(phoneApp, sink);
        } else {
            sink.show("Não consegui abrir a busca do " + service.name
                    + " neste celular. O título está copiado.",
                    BAD);
        }
    }

    /** Monta o intent de uma rota (endereço ou busca Android). */
    private Intent buildSearchIntent(ContentSearch.DeepLink variant,
                                     String pkg) {
        Intent intent;
        switch (variant.action) {
            case "SEARCH":
                intent = new Intent(Intent.ACTION_SEARCH);
                intent.putExtra(android.app.SearchManager.QUERY,
                        variant.query);
                intent.putExtra("query", variant.query);
                break;
            case "WEB_SEARCH":
                intent = new Intent(Intent.ACTION_WEB_SEARCH);
                intent.putExtra(android.app.SearchManager.QUERY,
                        variant.query);
                intent.putExtra("query", variant.query);
                break;
            case "VIDEO_PLAY_FROM_SEARCH":
                intent = new Intent(
                        "android.media.action.VIDEO_PLAY_FROM_SEARCH");
                intent.putExtra(android.app.SearchManager.QUERY,
                        variant.query);
                intent.putExtra("query", variant.query);
                break;
            case "GMS_SEARCH":
                intent = new Intent(
                        "com.google.android.gms.actions.SEARCH_ACTION");
                intent.putExtra("query", variant.query);
                intent.putExtra(android.app.SearchManager.QUERY,
                        variant.query);
                break;
            default:
                intent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse(variant.url));
                break;
        }
        if (variant.pinPackage && pkg != null) {
            intent.setPackage(pkg);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    /** Versão instalada do app do serviço (0 se não souber). */
    private long appVersionCode(String pkg) {
        if (pkg == null) return 0;
        try {
            android.content.pm.PackageInfo info =
                    getPackageManager().getPackageInfo(pkg, 0);
            return Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode()
                    : info.versionCode;
        } catch (Throwable e) {
            return 0;
        }
    }

    /**
     * "Tentar outro caminho" (v2.3): repete a última busca pelo
     * próximo caminho da lista, para o Bruno descobrir qual
     * busca de verdade em cada serviço.
     */
    private void tryNextContentVariant(StatusSink sink) {
        ContentSearch.Service service =
                ContentSearch.byName(lastContentService);
        if (service == null
                || !ContentSearch.isUsableTitle(lastContentTitle)) {
            sink.show("Faça uma busca de filme/série primeiro; "
                    + "depois dá para tentar outro caminho.", MUT);
            return;
        }
        String preferred = ContentSearch.preferredVariant(
                prefs.getString("content_variant_pref", ""),
                service.name);
        detectPhoneApps();
        PhoneApps.PhoneApp phoneApp = service.phoneApp();
        String pkg = phoneApp == null ? null
                : installedPhonePackages.get(phoneApp.name);
        int count = ContentSearch.orderedVariants(service,
                lastContentTitle, preferred,
                ContentSearch.failedVariants(
                        prefs.getString("content_variant_failed",
                                ""),
                        service.name, pkg,
                        appVersionCode(pkg))).size();
        int next = ContentSearch.nextVariantIndex(
                lastContentVariantIndex, count);
        Diag.log("conteudo", "tentar outro caminho: "
                + service.name + " \"" + lastContentTitle
                + "\" do índice " + lastContentVariantIndex
                + " para " + next + " de " + count);
        copyTitleToClipboard(lastContentTitle);
        toast("Tentando outro caminho para buscar \""
                + lastContentTitle + "\" no " + service.name
                + " (" + (next + 1) + " de " + count + ") — "
                + "título copiado.");
        openContentVariant(service, lastContentTitle, sink, next);
    }

    /** "Esse funcionou": fixa a rota atual como preferida. */
    private void markContentVariantWorks(StatusSink sink) {
        if (lastContentService.isEmpty()
                || lastContentVariant.isEmpty()
                || lastContentVariant.startsWith("(")) {
            sink.show("Faça uma busca primeiro; quando um caminho "
                    + "buscar de verdade, toque em \"Esse "
                    + "funcionou\".", MUT);
            return;
        }
        String stored = ContentSearch.withPreferredVariant(
                prefs.getString("content_variant_pref", ""),
                lastContentService, lastContentVariant);
        prefs.edit().putString("content_variant_pref", stored)
                .apply();
        Diag.log("conteudo", "caminho marcado como funcionando: "
                + lastContentService + "=" + lastContentVariant);
        sink.show("Guardado ✓ Nas próximas buscas no "
                + lastContentService + ", uso primeiro o caminho "
                + lastContentVariant + ".", OK);
        toast("Caminho guardado para o " + lastContentService
                + ": " + lastContentVariant);
    }

    // ---------------- Catálogo + perfil + recomendações (v2.5)
    // Ideia do projeto (Bruno): catálogo de cada streaming p/
    // acompanhar novidades; clicou, abre automaticamente no
    // Chromecast ou na televisão — o que identificar primeiro na
    // rede. Metadados/pôsteres via TMDB (chave gratuita dele);
    // reprodução no app oficial (DRM): no Chromecast resta o
    // toque no Cast de dentro dele. Perfil/recomendação são
    // heurística no aparelho: nada sai do celular.

    private String tmdbKey() {
        String key = SecretStore.get(prefs, "tmdb_key");
        return key == null ? "" : key.trim();
    }

    private java.util.List<Profile.Event> profileEvents() {
        return Profile.decode(prefs.getString("profile_events", ""));
    }

    private void recordProfile(String type, String service,
                               String title, String genre,
                               String device, String source) {
        try {
            boolean paused = prefs.getBoolean("profile_paused", false);
            java.util.List<Profile.Event> events = Profile.add(
                    profileEvents(),
                    new Profile.Event(type, service, title, genre,
                            device, source,
                            System.currentTimeMillis()),
                    paused);
            if (!paused) {
                prefs.edit().putString("profile_events",
                        Profile.encode(events)).apply();
            }
            recordUsage(service, title, device);
        } catch (Throwable e) {
            Diag.logError("perfil", "registrar uso falhou", e);
        }
    }

    /** Semeia o perfil do histórico que já existia (1 vez). */
    private void seedProfileFromHistory() {
        try {
            if (!prefs.getString("profile_events", "").isEmpty()
                    || prefs.getBoolean("profile_seeded", false)) {
                return;
            }
            java.util.List<Profile.Event> events = new ArrayList<>();
            for (VideoHistory.Entry e : videoHistory) {
                events.add(new Profile.Event("youtube", "YouTube",
                        e.query.isEmpty() ? e.title : e.query, "",
                        castSelected ? "chromecast" : "tv",
                        "historico", e.whenMs > 0 ? e.whenMs
                                : System.currentTimeMillis()));
            }
            for (ContentSearch.Recent r : contentRecents) {
                events.add(new Profile.Event("busca", r.serviceName,
                        r.title, "", castSelected ? "chromecast"
                                : "tv", "historico",
                        System.currentTimeMillis()));
            }
            prefs.edit()
                    .putString("profile_events", Profile.encode(events))
                    .putBoolean("profile_seeded", true).apply();
            if (!events.isEmpty()) {
                Diag.log("perfil", "perfil semeado do histórico: "
                        + events.size() + " uso(s)");
            }
        } catch (Throwable e) {
            Diag.logError("perfil", "semear perfil falhou", e);
        }
    }

    private java.util.List<String> tastePicks() {
        String stored = prefs.getString("taste_picks", "");
        java.util.List<String> out = new ArrayList<>();
        if (!stored.isEmpty()) {
            for (String g : stored.split(",")) {
                if (!g.trim().isEmpty()) out.add(g.trim());
            }
        }
        return out;
    }

    private Recommender.Taste currentTaste() {
        Recommender.Taste taste = Recommender.learn(
                profileEvents(), tastePicks(),
                System.currentTimeMillis());
        return Recommender.withDeclared(taste, declaredPrefs());
    }

    private int currentYear() {
        return java.util.Calendar.getInstance()
                .get(java.util.Calendar.YEAR);
    }

    /** HTTP GET simples fora da UI; null em falha. Nunca loga URL. */
    private String httpGet(String url) {
        java.net.HttpURLConnection conn = null;
        try {
            conn = (java.net.HttpURLConnection)
                    new java.net.URL(url).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", AppInfo.NAME + "/2.5");
            if (conn.getResponseCode() != 200) return null;
            try (java.io.InputStream in = conn.getInputStream()) {
                java.io.ByteArrayOutputStream out =
                        new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } catch (Throwable e) {
            Diag.log("catalogo", "pedido TMDB falhou ("
                    + WsClient.describe(e) + ")");
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * Fileira do catálogo com cache (12h): abre rápido e funciona
     * offline com a última cópia; Atualizar força buscar de novo.
     */
    private java.util.List<Catalog.Title> catalogRow(
            String cacheKey, String serviceName,
            java.util.function.Supplier<String> urlSupplier,
            boolean force) {
        String stored = prefs.getString("catalog_" + cacheKey, "");
        long savedAt = prefs.getLong("catalog_" + cacheKey + "_at", 0);
        if (!force && Catalog.cacheFresh(savedAt,
                System.currentTimeMillis()) && !stored.isEmpty()) {
            return Catalog.decodeTitles(stored);
        }
        String body = httpGet(urlSupplier.get());
        java.util.List<Catalog.Title> titles =
                Catalog.parseTitles(body, serviceName);
        if (!titles.isEmpty()) {
            prefs.edit()
                    .putString("catalog_" + cacheKey,
                            Catalog.encodeTitles(titles))
                    .putLong("catalog_" + cacheKey + "_at",
                            System.currentTimeMillis()).apply();
            return titles;
        }
        return Catalog.decodeTitles(stored); // offline: última cópia
    }

    private LinearLayout catalogCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("Catálogo dos streamings"));
        boolean hasKey = !tmdbKey().isEmpty();
        card.addView(text(hasKey
                ? "Novidades e em alta de Netflix, Prime Video e "
                  + "HBO Max no Brasil (TMDB), com pôsteres. Toque "
                  + "num título e em Assistir: abre automaticamente "
                  + "no aparelho "
                  + (autoMode ? "que eu identificar primeiro na rede."
                              : "selecionado.")
                : "Catálogo inicial — conecte o TMDB grátis (em Configurações → Avançado "
                  + "→ Catálogo TMDB) para catálogo completo com "
                  + "pôsteres e novidades. Toque num título e em "
                  + "Assistir: abre automaticamente no aparelho "
                  + (autoMode ? "que eu identificar primeiro na rede."
                              : "selecionado."),
                13, MUT, false));
        // Chips de filtro por serviço.
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, dp(LayoutGrid.SPACE_XS));
        String[] filters = {"", "Netflix", "Prime Video", "HBO Max"};
        for (String filter : filters) {
            Button chipBtn = button(filter.isEmpty() ? "Todos" : filter,
                    filter.equals(catalogFilter) ? ACC : BTN);
            chipBtn.setTextSize(13);
            chipBtn.setOnClickListener(v -> {
                catalogFilter = filter;
                rerenderCurrentScreen();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(LayoutGrid.SPACE_SM);
            chipBtn.setLayoutParams(lp);
            chips.addView(chipBtn);
        }
        card.addView(chips);
        // Busca no catálogo.
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText searchInput = new EditText(this);
        searchInput.setHint("Buscar título no catálogo");
        searchInput.setSingleLine(true);
        searchRow.addView(searchInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button searchBtn = button("Buscar", ACC);
        searchBtn.setOnClickListener(v -> {
            String q = searchInput.getText().toString().trim();
            if (q.length() < 2) {
                sink.show("Digite o título para buscar no catálogo.",
                        BAD);
                return;
            }
            searchCatalog(q, sink);
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.leftMargin = dp(LayoutGrid.SPACE_SM);
        searchBtn.setLayoutParams(sbLp);
        searchRow.addView(searchBtn);
        card.addView(searchRow);
        // Sugestões do perfil/histórico.
        java.util.List<String> suggestions =
                Profile.suggestionTerms(profileEvents(), 4);
        if (!suggestions.isEmpty()) {
            LinearLayout sugRow = new LinearLayout(this);
            sugRow.setOrientation(LinearLayout.HORIZONTAL);
            sugRow.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            for (String term : suggestions) {
                Button sug = button(term, BTN);
                sug.setTextSize(12);
                sug.setOnClickListener(v -> searchCatalog(term, sink));
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.rightMargin = dp(LayoutGrid.SPACE_SM);
                sug.setLayoutParams(lp);
                sugRow.addView(sug);
            }
            card.addView(sugRow);
            card.addView(text("Sugestões do seu histórico neste "
                    + "aparelho.", 11, MUT, false));
        }
        Button refresh = button("↻ Atualizar novidades", BTN);
        refresh.setOnClickListener(v -> loadCatalog(sink, true));
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(LayoutGrid.SPACE_MD);
        refresh.setLayoutParams(rLp);
        card.addView(refresh);
        if (!catalogStatus.isEmpty()) {
            TextView st = text(catalogStatus, 12, MUT, false);
            st.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            card.addView(st);
        }
        catalogView = new LinearLayout(this);
        catalogView.setOrientation(LinearLayout.VERTICAL);
        catalogView.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        card.addView(catalogView);
        card.addView(text(Catalog.ATTRIBUTION, 11, MUT, false));
        // Carrega (cache primeiro) sem travar a tela.
        loadCatalog(sink, false);
        return card;
    }

    private void loadCatalog(StatusSink sink, boolean force) {
        final String key = tmdbKey();
        final String filter = catalogFilter;
        new Thread(() -> {
            java.util.Map<String, java.util.List<Catalog.Title>> rows =
                    new java.util.LinkedHashMap<>();
            if (key.isEmpty()) {
                for (Catalog.ServiceInfo svc : Catalog.SERVICES) {
                    if (!filter.isEmpty()
                            && !filter.equals(svc.name)) continue;
                    rows.put("Novidades na " + svc.name
                                    + " (catálogo inicial)",
                            Catalog.curated(svc.name));
                }
            } else {
                rows.put("Em alta hoje", catalogRow("trending", null,
                        () -> Catalog.trendingUrl(key), force));
                for (Catalog.ServiceInfo svc : Catalog.SERVICES) {
                    if (!filter.isEmpty()
                            && !filter.equals(svc.name)) continue;
                    java.util.List<Catalog.Title> movies = catalogRow(
                            "nov_" + svc.providerId + "_movie",
                            svc.name,
                            () -> Catalog.novidadesUrl(svc.name,
                                    false, key), force);
                    java.util.List<Catalog.Title> series = catalogRow(
                            "nov_" + svc.providerId + "_tv", svc.name,
                            () -> Catalog.novidadesUrl(svc.name,
                                    true, key), force);
                    java.util.List<Catalog.Title> merged =
                            new ArrayList<>(movies);
                    merged.addAll(series);
                    rows.put("Novidades na " + svc.name, merged);
                }
            }
            long updatedAt = prefs.getLong("catalog_trending_at", 0);
            postUi(() -> {
                if (catalogView == null || !onAssistirScreen) return;
                catalogStatus = key.isEmpty()
                        ? "Catálogo inicial (sem TMDB). Com a chave "
                          + "gratuita vêm novidades de verdade, "
                          + "pôsteres e busca completa."
                        : "Atualizado "
                          + (updatedAt > 0 ? new java.text
                                  .SimpleDateFormat("dd/MM HH:mm",
                                          new java.util.Locale("pt",
                                                  "BR")).format(
                                          new java.util.Date(updatedAt))
                                  : "agora")
                          + " · guardado neste celular p/ abrir "
                          + "rápido.";
                renderCatalogRows(rows, sink);
            });
        }, "catalog-load").start();
    }

    private void renderCatalogRows(
            java.util.Map<String, java.util.List<Catalog.Title>> rows,
            StatusSink sink) {
        if (catalogView == null) return;
        List<Integer> rowXs = horizontalXs(catalogView);
        catalogView.removeAllViews();
        java.util.List<Profile.Event> events = profileEvents();
        Recommender.Taste taste = currentTaste();
        // Para você: todos os candidatos reordenados pelo perfil.
        java.util.List<Catalog.Title> all = new ArrayList<>();
        for (java.util.List<Catalog.Title> row : rows.values()) {
            all.addAll(row);
        }
        java.util.List<Catalog.Title> forYou = Recommender.rank(
                all, taste, 8, currentYear());
        DeclaredPrefs declared = declaredPrefs();
        forYou.sort((a, b) -> Double.compare(
                declared.score(b), declared.score(a)));
        if (!forYou.isEmpty()) {
            catalogView.addView(catalogRowView(
                    "Para você — pelo seu Perfil (ajustar em Configurações → Perfil)",
                    forYou, sink, true));
        }
        for (java.util.Map.Entry<String,
                java.util.List<Catalog.Title>> row : rows.entrySet()) {
            if (row.getValue().isEmpty()) continue;
            catalogView.addView(catalogRowView(row.getKey(),
                    row.getValue(), sink, false));
            // Sugeridos daquele serviço, pelo perfil.
            String svcName = null;
            for (Catalog.ServiceInfo svc : Catalog.SERVICES) {
                if (row.getKey().contains(svc.name)) svcName = svc.name;
            }
            if (svcName != null) {
                java.util.List<Catalog.Title> suggested =
                        Recommender.rank(row.getValue(), taste, 5,
                                currentYear());
                if (!suggested.isEmpty()) {
                    catalogView.addView(catalogRowView(
                            "Sugeridos para você na " + svcName,
                            suggested, sink, true));
                }
            }
        }
        if (catalogView.getChildCount() == 0) {
            catalogView.addView(text("Não consegui carregar o "
                    + "catálogo agora (rede?). Toque em Atualizar "
                    + "novidades.", 13, BAD, false));
        }
        restoreHorizontals(catalogView, rowXs);
    }

    /** Fileira horizontal de pôsteres/blocos com rolagem. */
    private View catalogRowView(String title,
                                java.util.List<Catalog.Title> titles,
                                StatusSink sink, boolean explain) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        TextView label = text(title, 15, TXT, true);
        UiKit.ellipsize(label, 1);
        label.setPadding(0, dp(LayoutGrid.SPACE_MD), 0,
                dp(LayoutGrid.SPACE_SM));
        wrap.addView(label);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.FILL_VERTICAL);
        java.util.List<Profile.Event> events = profileEvents();
        Recommender.Taste taste = currentTaste();
        int shown = 0;
        for (Catalog.Title t : titles) {
            if (shown++ >= 12) break;
            row.addView(catalogTile(t, sink, explain
                    ? Recommender.explain(t, taste, events,
                            currentYear())
                    : null));
        }
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(row);
        wrap.addView(scroll);
        return wrap;
    }

    private View catalogTile(Catalog.Title title, StatusSink sink,
                             java.util.List<String> reasons) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        // v3.4: tile proporcional à largura, pôster 2:3 fixo,
        // altura igual na fileira (nome/meta alinhados).
        int tileW = LayoutGrid.posterTileWidthDp(contentWidthDp());
        int posterH = LayoutGrid.posterHeightDp(tileW);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                dp(tileW), ViewGroup.LayoutParams.MATCH_PARENT);
        lp.rightMargin = dp(LayoutGrid.GRID_GAP_DP);
        tile.setLayoutParams(lp);
        ImageView poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Catalog.ServiceInfo svc = title.services.isEmpty() ? null
                : Catalog.serviceByName(title.services.get(0));
        poster.setBackground(tactileBg(
                svc != null ? svc.color : ACC,
                Theme.POSTER_RADIUS_DP));
        poster.setLayoutParams(new LinearLayout.LayoutParams(
                dp(tileW), dp(posterH)));
        if (title.posterUrl != null) {
            loadThumbnail(poster, title.posterUrl);
        } else {
            // Sem pôster falso: bloco colorido com a inicial.
            TextView initial = text(title.initial(), 44,
                    svc != null ? Color.WHITE : ON_ACC, true);
            initial.setGravity(Gravity.CENTER);
            initial.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(tileW), dp(posterH)));
            initial.setBackground(tactileBg(
                    svc != null ? svc.color : ACC,
                    Theme.POSTER_RADIUS_DP));
            tile.addView(initial);
        }
        if (title.posterUrl != null) tile.addView(poster);
        TextView name = text(title.name, 13, TXT, true);
        UiKit.ellipsize(name, 2);
        name.setMinLines(2);
        name.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        tile.addView(name);
        String meta = title.metaLine();
        if (!title.services.isEmpty()) {
            meta = (meta.isEmpty() ? "" : meta + " · ")
                    + title.services.get(0);
        }
        if (!meta.isEmpty()) {
            TextView metaView = text(meta, 11, MUT, false);
            UiKit.ellipsize(metaView, 2);
            UiKit.tabular(metaView);
            tile.addView(metaView);
        }
        if (reasons != null) {
            for (String reason : reasons) {
                tile.addView(chip(reason, BTN, ACC));
            }
        }
        tile.setOnClickListener(v -> showCatalogDetail(title, sink));
        return tile;
    }

    private void searchCatalog(String query, StatusSink sink) {
        recordProfile("busca", catalogFilter, query, "",
                autoMode ? "automatico"
                        : castSelected ? "chromecast" : "tv",
                "catalogo");
        String key = tmdbKey();
        if (key.isEmpty()) {
            // Sem TMDB: procura no catálogo inicial; se não achar,
            // cai para a busca do serviço escolhido.
            java.util.List<Catalog.Title> found = new ArrayList<>();
            String q = TvApps.normalize(query);
            for (Catalog.Title t : Catalog.curatedAll()) {
                if (TvApps.normalize(t.name).contains(q)) found.add(t);
            }
            if (!found.isEmpty() && catalogView != null) {
                catalogView.removeAllViews();
                catalogView.addView(catalogRowView(
                        "Resultados no catálogo inicial", found,
                        sink, true));
                sink.show("Achei " + found.size() + " título(s) no "
                        + "catálogo inicial. Com o TMDB a busca é "
                        + "completa, com pôsteres.", OK);
            } else {
                String svc = catalogFilter.isEmpty() ? contentService
                        : catalogFilter;
                sink.show("Não está no catálogo inicial; buscando \""
                        + query + "\" direto no " + svc + "…", MUT);
                executeContentSearch(query, svc, currentContext(),
                        sink);
            }
            return;
        }
        sink.show("Buscando \"" + query + "\" no catálogo (TMDB)…",
                MUT);
        new Thread(() -> {
            String body = httpGet(Catalog.searchUrl(query, key));
            java.util.List<Catalog.Title> found =
                    Catalog.parseTitles(body, null);
            postUi(() -> {
                if (found.isEmpty()) {
                    sink.show("Não achei \"" + query + "\" no TMDB. "
                            + "Tente outro nome.", BAD);
                    return;
                }
                if (catalogView != null) {
                    catalogView.removeAllViews();
                    catalogView.addView(catalogRowView(
                            "Resultados para \"" + query + "\"",
                            found, sink, true));
                }
                sink.show("Achei " + found.size() + " título(s). "
                        + "Toque num deles e em Assistir.", OK);
            });
        }, "catalog-search").start();
    }

    /** Detalhe: pôster, ano, sinopse, serviços, Assistir, feedback. */
    private void showCatalogDetail(Catalog.Title title,
                                   StatusSink sink) {
        currentRenderer = () -> showCatalogDetail(title, sink);
        if (!themeRerender) recordProfile("catalogo",
                title.services.isEmpty() ? "" : title.services.get(0),
                title.name, String.join(",", title.genres),
                autoMode ? "automatico"
                        : castSelected ? "chromecast" : "tv",
                "catalogo");
        LinearLayout root = column();
        Button back = button("← Início", BTN);
        back.setOnClickListener(v -> showHomeScreen(false));
        root.addView(back);
        LinearLayout card = card();
        LinearLayout.LayoutParams cardLp =
                (LinearLayout.LayoutParams) card.getLayoutParams();
        cardLp.topMargin = dp(LayoutGrid.SPACE_MD);
        if (title.posterUrl != null) {
            ImageView poster = new ImageView(this);
            poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            int detailPosterW = Math.min(180,
                    Math.max(120, innerWidthDp() * 55 / 100));
            LinearLayout.LayoutParams posterLp =
                    new LinearLayout.LayoutParams(
                            dp(detailPosterW),
                            dp(LayoutGrid.posterHeightDp(
                                    detailPosterW)));
            posterLp.gravity = Gravity.CENTER_HORIZONTAL;
            poster.setLayoutParams(posterLp);
            poster.setBackground(tactileBg(BTN,
                    Theme.POSTER_RADIUS_DP));
            loadThumbnail(poster, title.posterUrl);
            card.addView(poster);
        }
        TextView name = text(title.name, 24, TXT, true);
        UiKit.ellipsize(name, 3);
        name.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, dp(LayoutGrid.SPACE_XS));
        card.addView(name);
        if (!title.metaLine().isEmpty()) {
            TextView meta = text(title.metaLine(), 14, MUT, false);
            UiKit.tabular(meta);
            UiKit.ellipsize(meta, 2);
            card.addView(meta);
        }
        if (!title.genres.isEmpty()) {
            card.addView(text(String.join(" · ", title.genres),
                    13, ACC, true));
        }
        if (!title.overview.isEmpty()) {
            TextView overview = text(title.overview, 14, TXT, false);
            overview.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, dp(LayoutGrid.SPACE_MD));
            card.addView(overview);
        }
        java.util.List<String> reasons = Recommender.explain(title,
                currentTaste(), profileEvents(), currentYear());
        for (String reason : reasons) {
            card.addView(chip(reason, BTN, ACC));
        }
        LinearLayout servicesView = new LinearLayout(this);
        servicesView.setOrientation(LinearLayout.VERTICAL);
        servicesView.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        card.addView(servicesView);
        root.addView(card);
        setScreen(scrollOf(root), "assistir", "assistir:detalhe");
        // Serviços onde assistir (TMDB BR) ou o da fileira.
        java.util.List<String> services = new ArrayList<>(
                title.services);
        Runnable renderServices = () -> {
            servicesView.removeAllViews();
            if (services.isEmpty()) {
                servicesView.addView(text("Não achei em qual "
                        + "streaming ele está no Brasil agora. "
                        + "Escolha um serviço para buscar nele:",
                        13, MUT, false));
                for (Catalog.ServiceInfo svc : Catalog.SERVICES) {
                    services.add(svc.name);
                }
            }
            for (String svcName : services) {
                Button watch = button("▶ Assistir no " + svcName
                        + (autoMode ? " (automático)" : ""), ACC);
                watch.setOnClickListener(v ->
                        watchCatalogTitle(title, svcName, sink));
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(LayoutGrid.SPACE_SM);
                watch.setLayoutParams(lp);
                servicesView.addView(watch);
            }
            servicesView.addView(text(autoMode
                    ? "Automático: uso o primeiro aparelho que "
                      + "identificar na rede (quem já estiver "
                      + "tocando/ligado ganha). No Chromecast abre "
                      + "o aplicativo do celular buscando o título — "
                      + "aí é só tocar no Cast dele (o vídeo é "
                      + "protegido, DRM). Na Samsung abre o serviço "
                      + "na TV e tenta buscar."
                    : castSelected
                      ? "Chromecast selecionado: abre o aplicativo "
                        + "do celular buscando o título; toque no "
                        + "Cast dele para transmitir."
                      : "Samsung selecionada: abre o serviço na TV "
                        + "e tenta buscar o título nele.",
                    12, MUT, false));
            Button fav = button(favoriteLabel(
                    Favorites.catalog(title)) + " Favorito", BTN);
            fav.setOnClickListener(v -> {
                toggleFavorite(Favorites.catalog(title), sink);
                fav.setText(favoriteLabel(
                        Favorites.catalog(title)) + " Favorito");
            });
            LinearLayout.LayoutParams favLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            favLp.topMargin = dp(LayoutGrid.SPACE_SM);
            fav.setLayoutParams(favLp);
            servicesView.addView(fav);
            // Feedback p/ a heurística aprender na hora.
            LinearLayout feedback = new LinearLayout(this);
            feedback.setOrientation(LinearLayout.HORIZONTAL);
            feedback.setGravity(Gravity.FILL_VERTICAL);
            feedback.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
            String[][] options = {
                    {"👍 Gostei", "gostei"},
                    {"👎 Não é pra mim", "nao_interesse"},
                    {"👁 Já assisti", "ja_assisti"}};
            for (String[] option : options) {
                Button b = button(option[0], BTN);
                b.setTextSize(12);
                b.setOnClickListener(v -> {
                    recordProfile(option[1],
                            title.services.isEmpty() ? ""
                                    : title.services.get(0),
                            title.name,
                            String.join(",", title.genres),
                            autoMode ? "automatico"
                                    : castSelected ? "chromecast"
                                                   : "tv",
                            "catalogo");
                    toast("Anotado ✓ As sugestões já se ajustam ao "
                            + "seu gosto.");
                    Diag.log("perfil", "feedback " + option[1]
                            + " em \"" + title.name + "\"");
                });
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                1f);
                if (!option[1].equals("ja_assisti")) {
                    lp.rightMargin = dp(LayoutGrid.GRID_GAP_DP);
                }
                b.setLayoutParams(lp);
                feedback.addView(b);
            }
            servicesView.addView(feedback);
        };
        if (title.tmdbId > 0 && !tmdbKey().isEmpty()) {
            servicesView.addView(text("Vendo onde assistir no "
                    + "Brasil…", 13, MUT, false));
            new Thread(() -> {
                String body = httpGet(Catalog.providersUrl(title,
                        tmdbKey()));
                java.util.List<String> found =
                        Catalog.parseBrProviders(body);
                postUi(() -> {
                    if (!found.isEmpty()) {
                        services.clear();
                        services.addAll(found);
                    }
                    renderServices.run();
                });
            }, "catalog-providers").start();
        } else {
            renderServices.run();
        }
    }

    /**
     * Assistir do catálogo: manual usa o selecionado; automático
     * sonda Samsung e Chromecast em paralelo e usa o primeiro
     * identificado (ativo ganha; última escolha evita troca-troca).
     */
    private void watchCatalogTitle(Catalog.Title title,
                                   String serviceName,
                                   StatusSink sink) {
        // v3.3: título aberto entra como começado.
        trackContinue(ContinueWatching.catalog(title, serviceName,
                System.currentTimeMillis()));
        if (!autoMode) {
            recordProfile("tocar", serviceName, title.name,
                    String.join(",", title.genres),
                    castSelected ? "chromecast" : "tv", "catalogo");
            executeContentSearch(title.name, serviceName,
                    currentContext(), sink);
            return;
        }
        sink.show("Procurando o primeiro aparelho na rede para \""
                + title.name + "\"…", MUT);
        new Thread(() -> {
            long start = System.currentTimeMillis();
            Catalog.Probe[] probes = new Catalog.Probe[2];
            Thread tvProbe = new Thread(() -> {
                if (tvIp == null) {
                    probes[0] = Catalog.Probe.unavailable(
                            Catalog.Device.SAMSUNG);
                    return;
                }
                SamsungProtocol.TvInfo info =
                        Scanner.fetchTvInfo(tvIp);
                boolean available = info != null;
                boolean active = available && ("on".equalsIgnoreCase(
                        info.powerState) || wsPaired);
                probes[0] = new Catalog.Probe(Catalog.Device.SAMSUNG,
                        available, active,
                        System.currentTimeMillis() - start);
            }, "auto-probe-tv");
            Thread castProbe = new Thread(() -> {
                if (castIp == null) {
                    probes[1] = Catalog.Probe.unavailable(
                            Catalog.Device.CHROMECAST);
                    return;
                }
                ChromecastClient client = ensureCastClient();
                long deadline = System.currentTimeMillis() + 2500;
                while (System.currentTimeMillis() < deadline
                        && (client == null
                                || !client.isConnected())) {
                    try { Thread.sleep(150); }
                    catch (InterruptedException ignored) {}
                    client = castClient;
                }
                boolean available = client != null
                        && client.isConnected();
                boolean active = available
                        && client.mediaStatus() != null
                        && client.mediaStatus().hasSession();
                probes[1] = new Catalog.Probe(
                        Catalog.Device.CHROMECAST, available, active,
                        System.currentTimeMillis() - start);
            }, "auto-probe-cast");
            tvProbe.start();
            castProbe.start();
            try {
                tvProbe.join(3000);
                castProbe.join(3000);
            } catch (InterruptedException ignored) {}
            if (probes[0] == null) {
                probes[0] = Catalog.Probe.unavailable(
                        Catalog.Device.SAMSUNG);
            }
            if (probes[1] == null) {
                probes[1] = Catalog.Probe.unavailable(
                        Catalog.Device.CHROMECAST);
            }
            Catalog.Device choice = Catalog.decideAuto(probes[0],
                    probes[1], lastAutoChoice, lastAutoAtMs,
                    System.currentTimeMillis());
            Diag.log("automatico", "corrida na rede: Samsung "
                    + "disponível=" + probes[0].available + " ativa="
                    + probes[0].active + " em " + probes[0].respondedAtMs
                    + "ms; Chromecast disponível=" + probes[1].available
                    + " ativo=" + probes[1].active + " em "
                    + probes[1].respondedAtMs + "ms -> " + choice);
            postUi(() -> {
                if (choice == Catalog.Device.NONE) {
                    sink.show("Não identifiquei nem a Samsung nem o "
                            + "Chromecast na rede agora. Confira se "
                            + "estão ligados e no mesmo Wi-Fi, ou "
                            + "procure em Início.", BAD);
                    return;
                }
                lastAutoChoice = choice;
                lastAutoAtMs = System.currentTimeMillis();
                boolean useCast = choice == Catalog.Device.CHROMECAST;
                setCastSelected(useCast);
                if (useCast) cancelPendingSamsung();
                String badge = Catalog.autoBadge(choice, tvModel,
                        castName);
                toast(badge);
                sink.show(badge + " — abrindo \"" + title.name
                        + "\" no " + serviceName + "…", OK);
                recordProfile("tocar", serviceName, title.name,
                        String.join(",", title.genres),
                        "automatico", "catalogo");
                if (!useCast && ws == null && tvIp != null) {
                    safeOpenRemote(tvIp, tvMac, tvModel, true);
                }
                executeContentSearch(title.name, serviceName,
                        useCast ? DeviceContext.Context.CHROMECAST
                                : DeviceContext.Context.SAMSUNG,
                        sink);
            });
        }, "auto-device").start();
    }

    /** Cartão TMDB (Configurações avançadas): chave gratuita, guia e atribuição. */
    private LinearLayout tmdbCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Catálogo TMDB (grátis)"));
        boolean hasKey = !tmdbKey().isEmpty();
        card.addView(text(hasKey
                ? "Chave TMDB guardada neste celular ✓ O catálogo "
                  + "em Assistir mostra novidades, em alta, "
                  + "pôsteres e onde assistir no Brasil."
                : "Sem chave, o catálogo é o inicial (títulos "
                  + "populares, sem pôster). Com a chave gratuita "
                  + "do TMDB vêm novidades de verdade.\n\n"
                  + "Como pegar a sua (2 minutos):\n"
                  + "1. Abra themoviedb.org e crie uma conta grátis.\n"
                  + "2. Toque no seu perfil → Configurações → API.\n"
                  + "3. Peça uma chave de desenvolvedor (uso "
                  + "pessoal) e copie a \"API Key (v3 auth)\".\n"
                  + "4. Cole aqui embaixo e toque em Guardar chave.",
                13, MUT, false));
        EditText keyInput = new EditText(this);
        keyInput.setHint("Cole sua chave TMDB aqui");
        keyInput.setSingleLine(true);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (hasKey) keyInput.setText(tmdbKey());
        LinearLayout.LayoutParams kLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        kLp.topMargin = dp(LayoutGrid.SPACE_MD);
        keyInput.setLayoutParams(kLp);
        card.addView(keyInput);
        Button save = button("Guardar chave", ACC);
        save.setOnClickListener(v -> {
            String key = keyInput.getText().toString().trim();
            SecretStore.put(prefs, "tmdb_key", key);
            // Chave nova: força recarregar o catálogo.
            prefs.edit().putLong("catalog_trending_at", 0).apply();
            Diag.log("catalogo", "chave TMDB "
                    + (key.isEmpty() ? "apagada" : "guardada")
                    + " (valor nunca registrado)");
            toast(key.isEmpty() ? "Chave apagada."
                    : "Chave guardada ✓ Abra Assistir para ver o "
                      + "catálogo completo.");
            showSettingsScreen();
        });
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(LayoutGrid.SPACE_SM);
        save.setLayoutParams(sLp);
        card.addView(save);
        card.addView(text("A chave fica só neste celular e nunca "
                + "aparece no diagnóstico. " + Catalog.ATTRIBUTION,
                11, MUT, false));
        return card;
    }

    // ---------------- Meu perfil / relatórios (v2.5)


    // ---- Perfil declarado (v3.1) ----

    private DeclaredPrefs declaredPrefs() {
        DeclaredPrefs prefs = DeclaredPrefs.decode(
                this.prefs.getString(DeclaredPrefs.KEY, ""));
        if (prefs.genres.isEmpty()) {
            // Migra o seletor rápido antigo (taste_picks).
            prefs.genres.addAll(tastePicks());
        }
        return prefs;
    }

    private void saveDeclared(DeclaredPrefs declared) {
        prefs.edit()
                .putString(DeclaredPrefs.KEY, declared.encode())
                .putString("taste_picks",
                        String.join(",", declared.genres))
                .apply();
    }

    /** Chips de escolha múltipla do Perfil. */
    private View chipGroup(String[] options,
                           java.util.Set<String> selected,
                           Runnable onChange) {
        Button[] buttons = new Button[options.length];
        for (int i = 0; i < options.length; i++) {
            String option = options[i];
            Button b = button((selected.contains(option)
                    ? "✓ " : "") + option,
                    selected.contains(option) ? ACC : BTN);
            b.setTextSize(12);
            b.setOnClickListener(v -> {
                DeclaredPrefs.toggle(selected, option);
                onChange.run();
            });
            buttons[i] = b;
        }
        return buttonGrid(3, buttons);
    }

    /** Chips de escolha única (idioma, família, duração). */
    private View singleChipGroup(String[] options, String current,
                                 java.util.function.Consumer<String>
                                         onPick) {
        Button[] buttons = new Button[options.length];
        for (int i = 0; i < options.length; i++) {
            String option = options[i];
            Button b = button((option.equals(current)
                    ? "✓ " : "") + option,
                    option.equals(current) ? ACC : BTN);
            b.setTextSize(12);
            b.setOnClickListener(v -> onPick.accept(
                    option.equals(current) ? "" : option));
            buttons[i] = b;
        }
        return buttonGrid(3, buttons);
    }

    /**
     * Características declaradas: gêneros, tipos de vídeo do
     * YouTube, serviços, idioma, família, duração e temas
     * livres. Vale na hora para Para você e sugestões.
     */
    private LinearLayout declaredPrefsCard(Runnable rerender) {
        DeclaredPrefs declared = declaredPrefs();
        LinearLayout card = card();
        card.addView(sectionLabel("Suas características"));
        card.addView(text("Conte do que você gosta — as "
                + "sugestões \"Para você\", os sugeridos de cada "
                + "serviço e as buscas já se ajustam na hora. "
                + "Fica só neste celular.", 13, MUT, false));
        card.addView(sectionLabel("Gêneros de filme e série"));
        card.addView(chipGroup(Recommender.TASTE_GENRES,
                declared.genres, () -> {
                    saveDeclared(declared);
                    rerender.run();
                }));
        card.addView(sectionLabel("Tipos de vídeo no YouTube"));
        card.addView(chipGroup(DeclaredPrefs.YOUTUBE_TYPES,
                declared.youtubeTypes, () -> {
                    saveDeclared(declared);
                    rerender.run();
                }));
        card.addView(sectionLabel("Serviços preferidos"));
        card.addView(chipGroup(DeclaredPrefs.SERVICES,
                declared.services, () -> {
                    saveDeclared(declared);
                    rerender.run();
                }));
        card.addView(sectionLabel("Idioma"));
        card.addView(singleChipGroup(DeclaredPrefs.LANGUAGES,
                declared.language, value -> {
                    declared.language = value;
                    saveDeclared(declared);
                    rerender.run();
                }));
        card.addView(sectionLabel("Conteúdo"));
        card.addView(singleChipGroup(DeclaredPrefs.AUDIENCES,
                declared.audience, value -> {
                    declared.audience = value;
                    saveDeclared(declared);
                    rerender.run();
                }));
        card.addView(sectionLabel("Duração preferida"));
        card.addView(singleChipGroup(DeclaredPrefs.DURATIONS,
                declared.duration, value -> {
                    declared.duration = value;
                    saveDeclared(declared);
                    rerender.run();
                }));
        card.addView(sectionLabel("Temas que você ama"));
        EditText tags = new EditText(this);
        tags.setHint("ex.: my little pony, futebol, espaço");
        tags.setHintTextColor(MUT);
        tags.setTextColor(TXT);
        tags.setText(declared.tagsText());
        tags.setContentDescription("Temas livres do perfil");
        card.addView(tags);
        card.addView(navBtn("Salvar temas", () -> {
            declared.setTags(tags.getText().toString());
            saveDeclared(declared);
            toast("Perfil atualizado ✓");
            rerender.run();
        }));
        return card;
    }

    /** Resumo no Perfil: favoritos e histórico com atalhos. */
    private LinearLayout profileListsCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("Suas listas"));
        card.addView(text("★ " + favorites.size()
                + " favorito(s) · " + videoHistory.size()
                + " vídeo(s) recentes · "
                + ytSearchRecords.size() + " busca(s) guardada(s) "
                + "· " + ytQueue.size() + " na fila.",
                14, TXT, false));
        card.addView(navBtn("📋 Abrir listas no Assistir",
                this::showAssistirScreen));
        return card;
    }

    /** Entrada do Perfil em Configurações: avatar + nome. */
    private LinearLayout profileCard() {
        LinearLayout card = card();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView avatar = text(userName.isEmpty() ? "?"
                : userName.substring(0, 1).toUpperCase(
                        java.util.Locale.ROOT), 24, ON_ACC, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(tactileBg(ACC, 28));
        avatar.setLayoutParams(new LinearLayout.LayoutParams(
                dp(56), dp(56)));
        top.addView(avatar);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(LayoutGrid.SPACE_LG), 0, 0, 0);
        TextView profileName = text(userName.isEmpty() ? "Perfil"
                : userName, 20, TXT, true);
        UiKit.ellipsize(profileName, 1);
        texts.addView(profileName);
        Recommender.Taste taste = currentTaste();
        java.util.List<String> style = taste.styleLabels(3);
        texts.addView(text(style.isEmpty()
                ? "Suas características, relatórios e gosto."
                : "Seu estilo: " + String.join(", ", style),
                13, MUT, false));
        top.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top);
        Button open = button("👤 Abrir Perfil", ACC);
        open.setOnClickListener(v -> showProfileScreen());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(LayoutGrid.SPACE_MD);
        open.setLayoutParams(lp);
        card.addView(open);
        return card;
    }

    private View barRow(String label, int count, int max, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(LayoutGrid.SPACE_XS), 0,
                dp(LayoutGrid.SPACE_XS));
        TextView name = text(label, 13, TXT, false);
        UiKit.ellipsize(name, 1);
        LinearLayout.LayoutParams nameLp =
                new LinearLayout.LayoutParams(
                        dp(LayoutGrid.barLabelWidthDp(
                                innerWidthDp())),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.rightMargin = dp(LayoutGrid.SPACE_SM);
        row.addView(name, nameLp);
        LinearLayout track = new LinearLayout(this);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(TRACK_BG);
        trackBg.setCornerRadius(dp(4));
        track.setBackground(trackBg);
        View fill = new View(this);
        fill.setBackground(tactileBg(color, 4));
        float fraction = max <= 0 ? 0 : count / (float) max;
        track.addView(fill, new LinearLayout.LayoutParams(
                0, dp(14), Math.max(0.04f, fraction)));
        track.addView(new View(this), new LinearLayout.LayoutParams(
                0, dp(14), Math.max(0.01f, 1f - fraction)));
        row.addView(track, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = text(String.valueOf(count), 13, MUT, true);
        UiKit.tabular(value);
        value.setGravity(Gravity.END);
        LinearLayout.LayoutParams valueLp =
                new LinearLayout.LayoutParams(
                        dp(LayoutGrid.BAR_VALUE_WIDTH_DP),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        valueLp.leftMargin = dp(LayoutGrid.SPACE_SM);
        row.addView(value, valueLp);
        return row;
    }

    private void addTopBars(LinearLayout card, String title,
                            java.util.List<Profile.Count> counts,
                            int color) {
        if (counts.isEmpty()) return;
        card.addView(sectionLabel(title));
        int max = counts.get(0).count;
        for (Profile.Count c : counts) {
            card.addView(barRow(c.label, c.count, max, color));
        }
    }

    private void showProfileScreen() {
        currentRenderer = this::showProfileScreen;
        onSettingsScreen = true;
        onAssistirScreen = false;
        LinearLayout root = column();
        Button back = button("← Configurações", BTN);
        back.setOnClickListener(v -> showSettingsScreen());
        root.addView(back);
        LinearLayout header = screenHeader(
                UserName.profileTitle(userName),
                "Relatórios do seu gosto e do uso do app. Tudo só "
                        + "neste celular — nada sai do aparelho.");
        header.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        root.addView(header);
        root.addView(userNameCard());
        // Período.
        LinearLayout period = new LinearLayout(this);
        period.setOrientation(LinearLayout.HORIZONTAL);
        int[][] periods = {{7, 0}, {30, 1}, {0, 2}};
        String[] periodLabels = {"7 dias", "30 dias", "Tudo"};
        for (int i = 0; i < periods.length; i++) {
            final int days = periods[i][0];
            Button b = button(periodLabels[i],
                    profilePeriodDays == days ? ACC : BTN);
            b.setOnClickListener(v -> {
                profilePeriodDays = days;
                showProfileScreen();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = dp(LayoutGrid.SPACE_SM);
            b.setLayoutParams(lp);
            period.addView(b);
        }
        root.addView(period);
        java.util.List<Profile.Event> events = Profile.inPeriod(
                profileEvents(), profilePeriodDays,
                System.currentTimeMillis());
        Recommender.Taste taste = currentTaste();
        LinearLayout styleCard = card();
        LinearLayout.LayoutParams styleLp =
                (LinearLayout.LayoutParams) styleCard.getLayoutParams();
        styleLp.topMargin = dp(LayoutGrid.SPACE_LG);
        styleCard.addView(sectionLabel("Seu estilo"));
        java.util.List<String> style = taste.styleLabels(5);
        styleCard.addView(text(style.isEmpty()
                ? "Ainda aprendendo: use o catálogo, busque e "
                  + "assista — ou escolha do que você gosta abaixo."
                : String.join(", ", style)
                  + (taste.peakHour >= 0
                          ? "\nHorário em que você mais usa: "
                                  + taste.peakHour + "h."
                          : "")
                  + "\nInteligência heurística no aparelho: "
                  + "aprende com seu uso, nada sai do celular.",
                14, TXT, false));
        // Pesos dos gêneros.
        java.util.List<Profile.Count> genreCounts = new ArrayList<>();
        java.util.List<java.util.Map.Entry<String, Double>> sorted =
                new ArrayList<>(taste.genres.entrySet());
        sorted.removeIf(e -> e.getValue() <= 0);
        sorted.sort((a, b) -> Double.compare(b.getValue(),
                a.getValue()));
        for (java.util.Map.Entry<String, Double> e : sorted) {
            if (genreCounts.size() >= 6) break;
            genreCounts.add(new Profile.Count(e.getKey(),
                    (int) Math.round(e.getValue())));
        }
        addTopBars(styleCard, "Gêneros mais fortes", genreCounts,
                G_GREEN);
        root.addView(styleCard);
        root.addView(declaredPrefsCard(
                this::showProfileScreen));
        root.addView(profileNewsCard(currentSink()));
        root.addView(profileListsCard());
        // Relatórios.
        LinearLayout report = card();
        report.addView(sectionLabel("Relatório — "
                + events.size() + " uso(s) no período"));
        addTopBars(report, "Serviços mais usados",
                Profile.topServices(events, 5), G_BLUE);
        addTopBars(report, "Buscas/títulos mais frequentes",
                Profile.topTitles(events, 8), G_RED);
        addTopBars(report, "Gêneros (quando conhecidos)",
                Profile.topGenres(events, 5), G_GREEN);
        addTopBars(report, "Aparelhos",
                Profile.topDevices(events, 5), ACC);
        // Horários (barras verticais coloridas).
        int[] hours = Profile.byHour(events);
        int maxHour = 0;
        for (int h : hours) maxHour = Math.max(maxHour, h);
        if (maxHour > 0) {
            report.addView(sectionLabel("Horários de uso"));
            LinearLayout hourRow = new LinearLayout(this);
            hourRow.setOrientation(LinearLayout.HORIZONTAL);
            hourRow.setGravity(Gravity.BOTTOM);
            int[] colors = {G_BLUE, G_RED, G_YELLOW, G_GREEN};
            for (int h = 0; h < 24; h++) {
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                View bar = new View(this);
                bar.setBackground(tactileBg(colors[h % 4], 3));
                int height = dp(6) + (int) (dp(54)
                        * (hours[h] / (float) maxHour));
                bar.setLayoutParams(new LinearLayout.LayoutParams(
                        dp(8), height));
                col.addView(bar);
                if (h % 6 == 0) {
                    TextView hourLabel = text(String.valueOf(h),
                            10, MUT, false);
                    UiKit.tabular(hourLabel);
                    hourLabel.setGravity(Gravity.CENTER);
                    col.addView(hourLabel);
                } else {
                    // Espaço da mesma altura: barras alinhadas
                    // na base, com ou sem rótulo embaixo.
                    TextView blank = text(" ", 10, MUT, false);
                    col.addView(blank);
                }
                hourRow.addView(col, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            report.addView(hourRow);
            int[] weekdays = Profile.byWeekday(events);
            StringBuilder wd = new StringBuilder("Dias: ");
            for (int d = 0; d < 7; d++) {
                if (d > 0) wd.append(" · ");
                wd.append(Profile.WEEKDAYS[d]).append(" ")
                        .append(weekdays[d]);
            }
            report.addView(text(wd.toString(), 12, MUT, false));
        }
        root.addView(report);
        // Atividade recente.
        LinearLayout recent = card();
        recent.addView(sectionLabel("Atividade recente"));
        java.util.List<Profile.Event> all = profileEvents();
        if (all.isEmpty()) {
            recent.addView(emptyState("Nada registrado ainda. Busque, "
                    + "abra um aplicativo ou toque num título do "
                    + "catálogo."));
        }
        java.text.SimpleDateFormat fmt = new java.text
                .SimpleDateFormat("dd/MM HH:mm",
                        new java.util.Locale("pt", "BR"));
        for (int i = all.size() - 1, shown = 0;
                i >= 0 && shown < 12; i--, shown++) {
            Profile.Event e = all.get(i);
            TextView recentLine = text(fmt.format(
                    new java.util.Date(e.atMs))
                    + " · " + e.type
                    + (e.service.isEmpty() ? "" : " · " + e.service)
                    + (e.title.isEmpty() ? "" : " · " + e.title)
                    + (e.device.isEmpty() ? ""
                            : " · " + Profile.deviceLabel(e.device)),
                    12, MUT, false);
            UiKit.ellipsize(recentLine, 2);
            UiKit.tabular(recentLine);
            recent.addView(recentLine);
        }
        root.addView(recent);
        // Privacidade e ações.
        LinearLayout privacy = card();
        privacy.addView(sectionLabel("Privacidade"));
        boolean paused = prefs.getBoolean("profile_paused", false);
        privacy.addView(text("O perfil fica só neste celular "
                + "(máximo de " + Profile.MAX_EVENTS + " usos), "
                + "nada é enviado para fora. "
                + (paused ? "Registro PAUSADO agora."
                          : "Registro ativo."), 13, MUT, false));
        privacy.addView(buttonGrid(2,
                navBtn(paused ? "▶ Retomar registro"
                                : "⏸ Pausar registro", () -> {
                    prefs.edit().putBoolean("profile_paused",
                            !paused).apply();
                    showProfileScreen();
                }),
                navBtn("📤 Compartilhar relatório", () -> {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_SUBJECT,
                            UserName.profileTitle(userName) + " — " + AppInfo.NAME);
                    send.putExtra(Intent.EXTRA_TEXT,
                            Profile.reportText(profileEvents(),
                                    profilePeriodDays,
                                    System.currentTimeMillis()));
                    startActivity(Intent.createChooser(send,
                            "Compartilhar relatório"));
                }),
                navBtn("🗑 Apagar histórico", () -> {
                    prefs.edit().remove("profile_events")
                            .putBoolean("profile_seeded", true)
                            .apply();
                    toast("Histórico do perfil apagado.");
                    showProfileScreen();
                }),
                navBtn("↺ Reiniciar perfil", () -> {
                    prefs.edit().remove("profile_events")
                            .remove("taste_picks")
                            .remove(DeclaredPrefs.KEY)
                            .putBoolean("profile_seeded", true)
                            .apply();
                    toast("Perfil reiniciado. Escolha do que você "
                            + "gosta acima para recomeçar.");
                    showProfileScreen();
                })));
        root.addView(privacy);
        setScreen(scrollOf(root), "configuracoes", "configuracoes:perfil");
    }

    // ------------------------------------------- Assistir (v1.7)

    /**
     * Cartão YouTube reutilizável (Assistir e Início-hub v3.1):
     * mesma busca, mesma lista/estado — sem duplicar.
     */
    private LinearLayout youtubeCard(StatusSink sink) {
        // YouTube no TOPO (v2.6): antes o catálogo+perfil
        // empurravam a lista pra baixo da dobra e o Bruno não
        // via os vídeos que estavam rolando.
        LinearLayout ytCard = card();
        assistirYtCardView = ytCard;
        ytCard.addView(sectionLabel("YouTube — vídeos"));
        TextView ytInfo = text("Fale \"quero ver <o que você "
                + "quer>\" e toca na hora no aparelho "
                + "selecionado — a lista de resultados fica "
                + "visível aqui, com o tocando agora destacado, "
                + "para você ir selecionando. Ou digite e toque "
                + "em Buscar. Segure um vídeo para o menu dele.",
                14, TXT, false);
        ytInfo.setPadding(0, 0, 0, dp(LayoutGrid.SPACE_MD));
        ytCard.addView(ytInfo);
        EditText ytInput = new EditText(this);
        assistirYtInput = ytInput;
        ytInput.setHint("O que você quer assistir?");
        ytInput.setHintTextColor(MUT);
        ytInput.setTextColor(TXT);
        ytInput.setSingleLine(true);
        ytCard.addView(ytInput);
        java.util.List<String> suggestions =
                declaredPrefs().searchSuggestions();
        if (!suggestions.isEmpty()) {
            ytCard.addView(text("Sugestões do seu Perfil:",
                    12, MUT, true));
            Button[] chips = new Button[suggestions.size()];
            for (int i = 0; i < suggestions.size(); i++) {
                String suggestion = suggestions.get(i);
                chips[i] = navBtn("🔎 " + suggestion, () -> {
                    ytInput.setText(suggestion);
                    searchVideos(suggestion, true, castSelected,
                            sink, "perfil");
                });
                chips[i].setTextSize(12);
            }
            ytCard.addView(buttonGrid(2, chips));
        }
        Button searchBtn = button("🔎 Buscar vídeos", ACC);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.topMargin = dp(LayoutGrid.SPACE_MD);
        sbp.bottomMargin = dp(LayoutGrid.SPACE_MD);
        searchBtn.setLayoutParams(sbp);
        searchBtn.setOnClickListener(v -> {
            String q = ytInput.getText().toString().trim();
            if (q.isEmpty()) {
                sink.show("Digite o que você quer assistir "
                        + "primeiro.", BAD);
                return;
            }
            sink.show("Procurando \"" + q + "\" no YouTube…",
                    MUT);
            searchVideos(q, false, castSelected,
                    sink, "digitado");
        });
        ytCard.addView(searchBtn);
        if (advancedSettings) {
            ytCard.addView(navBtn("🔁 Outro método (TV)",
                    () -> ytOtherMethod(sink)));
        }
        assistirYtListView = new LinearLayout(this);
        assistirYtListView.setOrientation(LinearLayout.VERTICAL);
        ytCard.addView(assistirYtListView);
        return ytCard;

    }

    /** Cartão Minhas buscas reutilizável (Assistir e Início). */
    private LinearLayout historyCard() {
        LinearLayout historyCard = card();
        assistirHistoryCardView = historyCard;
        historyCard.addView(sectionLabel(
                "Minhas buscas no YouTube"));
        assistirHistoryView = new LinearLayout(this);
        assistirHistoryView.setOrientation(LinearLayout.VERTICAL);
        historyCard.addView(assistirHistoryView);
        return historyCard;

    }


    private String favoriteLabel(Favorites.Item item) {
        return Favorites.contains(favorites, item) ? "★" : "☆";
    }

    private void toggleFavorite(Favorites.Item item,
                                StatusSink sink) {
        boolean added = Favorites.toggle(favorites, item);
        prefs.edit().putString(Favorites.KEY,
                Favorites.encode(favorites)).apply();
        sink.show(added
                ? "★ Favoritado: " + item.title
                        + " (fica no Assistir)."
                : "Removido dos favoritos: " + item.title,
                added ? OK : MUT);
        renderFavorites(sink);
        renderYtResults();
    }

    /** Favoritos (Assistir): vídeos e títulos marcados ★. */
    private LinearLayout favoritesCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("★ Favoritos"));
        favoritesView = new LinearLayout(this);
        favoritesView.setOrientation(LinearLayout.VERTICAL);
        card.addView(favoritesView);
        renderFavoritesInto(sink);
        return card;
    }

    private void renderFavorites(StatusSink sink) {
        if (favoritesView != null && onAssistirScreen) {
            renderFavoritesInto(sink);
        }
    }

    private void renderFavoritesInto(StatusSink sink) {
        favoritesView.removeAllViews();
        if (favorites.isEmpty()) {
            favoritesView.addView(emptyState("Nada favoritado ainda. "
                    + "Toque em ☆ num vídeo ou num título do "
                    + "catálogo e ele fica guardado aqui."));
            return;
        }
        for (Favorites.Item item : favorites) {
            LinearLayout row = card();
            row.setPadding(dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_MD), dp(LayoutGrid.SPACE_SM));
            TextView favTitle = text((item.isVideo() ? "▶ " : "🎬 ")
                    + item.title, 15, TXT, true);
            UiKit.ellipsize(favTitle, 2);
            row.addView(favTitle);
            String sub = item.subtitle;
            if (!item.service.isEmpty()) {
                sub = (sub.isEmpty() ? "" : sub + " · ")
                        + item.service;
            }
            if (!sub.isEmpty()) {
                row.addView(text(sub, 12, MUT, false));
            }
            row.addView(buttonRow(
                    navBtn("▶ Assistir", () -> {
                        if (item.isVideo()) {
                            playVideoSelected(
                                    new YouTubePlay.VideoResult(
                                            item.key, item.title),
                                    sink);
                        } else {
                            Catalog.Title title =
                                    new Catalog.Title();
                            title.name = item.title;
                            if (!item.service.isEmpty()) {
                                title.services.add(item.service);
                            }
                            watchCatalogTitle(title,
                                    item.service.isEmpty()
                                            ? "Netflix"
                                            : item.service, sink);
                        }
                    }),
                    navBtn("★ Remover",
                            () -> toggleFavorite(item, sink))));
            favoritesView.addView(row);
        }
    }

    /** Já assistidos/histórico (Assistir), do perfil local. */
    private LinearLayout watchedCard(StatusSink sink) {
        LinearLayout card = card();
        card.addView(sectionLabel("Histórico — já assistidos"));
        java.util.LinkedHashMap<String, Profile.Event> unique =
                new java.util.LinkedHashMap<>();
        for (Profile.Event e : profileEvents()) {
            if (e.title == null || e.title.isEmpty()) continue;
            if (!("tocar".equals(e.type)
                    || "abrir".equals(e.type)
                    || "ja_assisti".equals(e.type)
                    || "gostei".equals(e.type))) continue;
            unique.putIfAbsent(e.title.toLowerCase(
                    java.util.Locale.ROOT), e);
            if (unique.size() >= 20) break;
        }
        if (unique.isEmpty()) {
            card.addView(emptyState("O que você assistir aparece aqui "
                    + "para repetir com um toque."));
            return card;
        }
        for (Profile.Event e : unique.values()) {
            String label = "↩ " + e.title
                    + (e.service == null || e.service.isEmpty()
                            ? "" : " · " + e.service);
            card.addView(navBtn(label, () -> {
                if (e.service == null || e.service.isEmpty()
                        || "YouTube".equals(e.service)) {
                    searchVideos(e.title, true, castSelected,
                            sink, "historico");
                } else {
                    Catalog.Title title = new Catalog.Title();
                    title.name = e.title;
                    title.services.add(e.service);
                    watchCatalogTitle(title, e.service, sink);
                }
            }));
        }
        return card;
    }

    /**
     * Assistir (v3.9.0, desduplicação): só as listas
     * guardadas — continuar assistindo, fila, favoritos, já
     * assistidos e minhas buscas. Busca/resultados/catálogo
     * moram no Início; barra/controles, só no Controle.
     */
    /** Compat: voz/atalhos antigos caem no Catálogo. */
    private void showAssistirScreen() {
        showCatalogScreen();
    }

    /**
     * Aba Catálogo (v3.11.0): busca, Samsung TV Plus bem
     * visível, YouTube, catálogo (recentes/mais assistidos/
     * novidades/para você), aplicativos do contexto e listas
     * guardadas (continuar/fila/favoritos/já assistidos/
     * histórico) — tudo organizado, sem duplicar, abrindo no
     * aparelho selecionado (discreto no topo).
     */
    private void showCatalogScreen() {
        currentRenderer = this::showCatalogScreen;
        onAssistirScreen = true;
        onRemoteScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        onDiagScreen = false;
        onRemindersScreen = false;
        LinearLayout root = column();
        root.addView(screenHeader("Catálogo",
                "Filmes, vídeos, canais e suas listas — abre "
                        + "no aparelho selecionado."));
        root.addView(deviceChip());
        LinearLayout statusCard = card();
        assistirStatusView = text(lastAssistirStatus.isEmpty()
                        ? "Toque num título para abrir no "
                                + "aparelho selecionado."
                        : lastAssistirStatus, 14,
                lastAssistirStatusColor, false);
        statusCard.addView(assistirStatusView);
        root.addView(statusCard);
        homeHubView = new LinearLayout(this);
        homeHubView.setOrientation(LinearLayout.VERTICAL);
        root.addView(homeHubView);
        root.addView(continueCard(this::setAssistirStatus));
        root.addView(queueCard(this::setAssistirStatus));
        root.addView(favoritesCard(this::setAssistirStatus));
        root.addView(watchedCard(this::setAssistirStatus));
        root.addView(historyCard());
        ScrollView scroll = scrollOf(root);
        assistirScrollView = scroll;
        if (ytScrollPending) {
            scrollState.markExplicit("catalogo");
        }
        setScreen(scroll, "catalogo", "catalogo");
        buildHomeHub(homeDecision());
        renderHistory();
        renderQueue();
        maybeStartHomeSearchOnEnter();
    }

    /** Rola o Assistir até um cartão (atalhos de seção, v2.6). */
    private void scrollAssistirTo(View target) {
        if (assistirScrollView == null || target == null) return;
        explicitScroll();
        assistirScrollView.post(() -> {
            try {
                assistirScrollView.smoothScrollTo(0,
                        Math.max(0, target.getTop() - dp(8)));
            } catch (Throwable ignored) {}
        });
    }

    /**
     * Configurações (v3.0): simples por padrão — tema, perfil,
     * lembretes, propagandas, sobre e o interruptor avançado.
     * Ligado, revela os grupos avançados (rede/pareamento, apps
     * da TV, busca/rotas, TMDB, atualização, diagnóstico,
     * dados do perfil e detalhes do vigia).
     */
    // ------------- Rotinas + Informação (v3.12.0) -------------
    // Lugar canônico: Configurações → Automação e informação.
    // Rotina de TV não aparece/executa no contexto Chromecast
    // e vice-versa; trocar de aparelho é passo explícito.

    private java.util.List<Routines.Routine> loadRoutines() {
        return RoutineScheduler.load(this);
    }

    private void saveRoutines(
            java.util.List<Routines.Routine> routines) {
        RoutineScheduler.save(this, routines);
        for (Routines.Routine routine : routines) {
            if (routine.scheduleMinutes >= 0) {
                RoutineScheduler.schedule(this, routine);
            } else {
                RoutineScheduler.cancel(this, routine.id);
            }
        }
    }

    private Routines.Context routineContext() {
        ContextUi.Context ctx = uiContext();
        return ctx == ContextUi.Context.CHROMECAST
                ? Routines.Context.CHROMECAST
                : ctx == ContextUi.Context.SAMSUNG
                        ? Routines.Context.SAMSUNG
                        : Routines.Context.ANY;
    }

    private LinearLayout routinesCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("🤖 Automação — rotinas"));
        card.addView(text("Sequências suas (ligar TV, abrir "
                + "app/canal, volume, cinema, sleep…) por "
                + "toque, voz pelo nome, horário ou ao abrir "
                + "o app. Só aparecem as do aparelho "
                + "selecionado.", 13, MUT, false));
        java.util.List<Routines.Routine> routines =
                loadRoutines();
        int shown = 0;
        for (Routines.Routine routine : routines) {
            if (!routine.visibleIn(routineContext())) continue;
            shown++;
            card.addView(buttonRow(
                    navBtn("▶ " + routine.describe(), () ->
                            executeRoutine(routine,
                                    msg -> toast(msg))),
                    navBtn("Editar", () ->
                            showRoutineEditor(routine.id))));
        }
        if (shown == 0) {
            card.addView(text("Nenhuma rotina neste aparelho "
                    + "ainda. Crie a primeira — ex.: \"modo "
                    + "filme\": ligar TV, abrir Netflix, "
                    + "volume +3.", 13, MUT, false));
        }
        card.addView(navBtn("➕ Nova rotina", () ->
                showRoutineEditor(-1)));
        return card;
    }

    /** Editor simples: nome, aparelho, passos em ordem. */
    private void showRoutineEditor(long routineId) {
        currentRenderer = () -> showRoutineEditor(routineId);
        java.util.List<Routines.Routine> routines =
                loadRoutines();
        Routines.Routine editing = null;
        for (Routines.Routine r : routines) {
            if (r.id == routineId) editing = r;
        }
        final Routines.Routine routine = editing != null
                ? editing
                : new Routines.Routine(
                        System.currentTimeMillis(), "");
        if (editing == null) {
            routine.context = routineContext();
        }
        LinearLayout root = column();
        root.addView(screenHeader(editing == null
                        ? "Nova rotina" : "Editar rotina",
                "Passos executam em ordem; falha num passo "
                        + "avisa e continua."));
        root.addView(deviceChip());
        LinearLayout card = card();
        EditText nameInput = new EditText(this);
        nameInput.setHint("Nome da rotina (ex.: modo filme)");
        nameInput.setText(routine.name);
        nameInput.setSingleLine(true);
        card.addView(nameInput);
        card.addView(navBtn("Aparelho: "
                + (routine.context == Routines.Context.SAMSUNG
                        ? "TV Samsung"
                        : routine.context
                                == Routines.Context.CHROMECAST
                                ? "Chromecast" : "qualquer")
                + " (tocar p/ trocar)", () -> {
                    routine.name = nameInput.getText()
                            .toString().trim();
                    routine.context = routine.context
                            == Routines.Context.SAMSUNG
                            ? Routines.Context.CHROMECAST
                            : routine.context
                                    == Routines.Context
                                            .CHROMECAST
                                    ? Routines.Context.ANY
                                    : Routines.Context.SAMSUNG;
                    persistRoutineDraft(routines, routine);
                    showRoutineEditor(routine.id);
                }));
        card.addView(sectionLabel("Passos (em ordem)"));
        for (int i = 0; i < routine.steps.size(); i++) {
            final int index = i;
            Routines.Step step = routine.steps.get(i);
            card.addView(buttonRow(
                    navBtn((i + 1) + ". " + step.label(),
                            () -> {}),
                    navBtn("↑", () -> {
                        if (index > 0) {
                            java.util.Collections.swap(
                                    routine.steps, index,
                                    index - 1);
                            routine.name = nameInput.getText()
                                    .toString().trim();
                            persistRoutineDraft(routines,
                                    routine);
                            showRoutineEditor(routine.id);
                        }
                    }),
                    navBtn("✕", () -> {
                        routine.steps.remove(index);
                        routine.name = nameInput.getText()
                                .toString().trim();
                        persistRoutineDraft(routines, routine);
                        showRoutineEditor(routine.id);
                    })));
        }
        if (routine.steps.isEmpty()) {
            card.addView(text("Nenhum passo ainda — adicione "
                    + "abaixo.", 13, MUT, false));
        }
        card.addView(sectionLabel("Adicionar passo"));
        String[][] options = {
                {"Ligar TV", "WAKE_TV", ""},
                {"Selecionar TV", "SELECT_TV", ""},
                {"Selecionar Chromecast", "SELECT_CAST", ""},
                {"Abrir Netflix", "OPEN_APP", "Netflix"},
                {"Abrir Prime Video", "OPEN_APP",
                        "Prime Video"},
                {"Abrir HBO Max", "OPEN_APP", "HBO Max"},
                {"Abrir YouTube", "OPEN_APP", "YouTube"},
                {"TV Plus canal 2042", "TVPLUS_CHANNEL",
                        "2042"},
                {"HDMI 1", "HDMI", "1"},
                {"HDMI 2", "HDMI", "2"},
                {"Volume +3", "VOLUME_UP", "3"},
                {"Volume −3", "VOLUME_DOWN", "3"},
                {"Modo cinema", "CINEMA", ""},
                {"Sleep 30 min", "SLEEP", "30"},
                {"Fechar outros apps", "CLOSE_OTHERS", ""},
                {"Play", "PLAY", ""},
                {"Pausar", "PAUSE", ""},
        };
        Button[] addBtns = new Button[options.length];
        for (int i = 0; i < options.length; i++) {
            final String[] option = options[i];
            addBtns[i] = navBtn("➕ " + option[0], () -> {
                if (routine.steps.size()
                        >= Routines.MAX_STEPS) {
                    toast("Máximo de " + Routines.MAX_STEPS
                            + " passos.");
                    return;
                }
                routine.steps.add(new Routines.Step(
                        Routines.StepType.valueOf(option[1]),
                        option[2]));
                routine.name = nameInput.getText()
                        .toString().trim();
                persistRoutineDraft(routines, routine);
                showRoutineEditor(routine.id);
            });
        }
        card.addView(buttonGrid(2, addBtns));
        card.addView(sectionLabel("Quando executar"));
        card.addView(buttonRow(
                navBtn(routine.scheduleMinutes >= 0
                                ? "⏰ " + String.format(
                                        "%02d:%02d",
                                        routine.scheduleMinutes
                                                / 60,
                                        routine.scheduleMinutes
                                                % 60)
                                        + " "
                                        + Routines.daysLabel(
                                                routine.daysMask)
                                : "⏰ Agendar horário",
                        () -> {
                            int hour = routine
                                    .scheduleMinutes >= 0
                                    ? routine.scheduleMinutes / 60
                                    : 20;
                            int minute = routine
                                    .scheduleMinutes >= 0
                                    ? routine.scheduleMinutes % 60
                                    : 0;
                            new TimePickerDialog(this,
                                    (view, h, m) -> {
                                        routine.scheduleMinutes =
                                                h * 60 + m;
                                        routine.name =
                                                nameInput.getText()
                                                        .toString()
                                                        .trim();
                                        persistRoutineDraft(
                                                routines,
                                                routine);
                                        showRoutineEditor(
                                                routine.id);
                                    }, hour, minute, true)
                                    .show();
                        }),
                navBtn("Dias: " + Routines.daysLabel(
                                routine.daysMask),
                        () -> {
                            routine.daysMask =
                                    routine.daysMask == 0 ? 31
                                    : routine.daysMask == 31
                                            ? 96
                                    : routine.daysMask == 96
                                            ? 127 : 0;
                            routine.name = nameInput.getText()
                                    .toString().trim();
                            persistRoutineDraft(routines,
                                    routine);
                            showRoutineEditor(routine.id);
                        })));
        card.addView(buttonRow(
                navBtn(routine.onOpen
                                ? "Ao abrir o app: ligado"
                                : "Ao abrir o app: desligado",
                        () -> {
                            routine.onOpen = !routine.onOpen;
                            routine.name = nameInput.getText()
                                    .toString().trim();
                            persistRoutineDraft(routines,
                                    routine);
                            showRoutineEditor(routine.id);
                        }),
                navBtn(routine.scheduleMinutes >= 0
                                ? "Remover agendamento"
                                : "Sem agendamento",
                        () -> {
                            routine.scheduleMinutes = -1;
                            routine.name = nameInput.getText()
                                    .toString().trim();
                            persistRoutineDraft(routines,
                                    routine);
                            showRoutineEditor(routine.id);
                        })));
        card.addView(navBtn("💾 Salvar rotina", () -> {
            routine.name = nameInput.getText().toString()
                    .trim();
            if (!routine.valid()) {
                toast("Dê um nome e pelo menos um passo "
                        + "válido (passo de TV não entra em "
                        + "rotina de Chromecast).");
                return;
            }
            persistRoutineDraft(routines, routine);
            toast("Rotina \"" + routine.name + "\" salva ✓ "
                    + "Fale o nome dela no microfone p/ "
                    + "executar.");
            showSettingsScreen();
        }));
        if (editing != null) {
            card.addView(navBtn("🗑️ Apagar rotina", () -> {
                routines.removeIf(r -> r.id == routine.id);
                RoutineScheduler.cancel(this, routine.id);
                saveRoutines(routines);
                showSettingsScreen();
            }));
        }
        card.addView(navBtn("← Voltar", this::showSettingsScreen));
        root.addView(card);
        setScreen(scrollOf(root), "configuracoes",
                "configuracoes:rotina");
    }

    private void persistRoutineDraft(
            java.util.List<Routines.Routine> routines,
            Routines.Routine routine) {
        boolean found = false;
        for (int i = 0; i < routines.size(); i++) {
            if (routines.get(i).id == routine.id) {
                routines.set(i, routine);
                found = true;
            }
        }
        if (!found) routines.add(routine);
        // Rascunho inválido (sem nome/passo) fica só na tela.
        java.util.List<Routines.Routine> valid =
                new ArrayList<>();
        for (Routines.Routine r : routines) {
            if (r.valid()) valid.add(r);
        }
        saveRoutines(valid);
    }

    /**
     * Executa a rotina em ordem (thread própria, passos com
     * pausa curta). Falha num passo: avisa no diagnóstico e
     * continua; resumo honesto no fim.
     */
    private void executeRoutine(Routines.Routine routine,
                                java.util.function.Consumer<String>
                                        notify) {
        if (routine == null) return;
        if (!routine.visibleIn(routineContext())) {
            notify.accept("Rotina \"" + routine.name
                    + "\" é de outro aparelho — selecione "
                    + "ele primeiro.");
            Diag.log("rotina", routine.name
                    + " recusada: contexto errado");
            return;
        }
        Diag.log("rotina", "executando \"" + routine.name
                + "\" (" + routine.steps.size() + " passos)");
        notify.accept("▶ Rotina \"" + routine.name + "\"…");
        StatusSink sink = (msg, color) -> notify.accept(msg);
        new Thread(() -> {
            int ok = 0;
            int failed = 0;
            for (Routines.Step step : routine.steps) {
                try {
                    boolean done = executeRoutineStep(step,
                            sink);
                    if (done) ok++; else failed++;
                    Diag.log("rotina", "passo "
                            + step.label() + " ok=" + done);
                } catch (Throwable e) {
                    failed++;
                    Diag.logError("rotina", "passo "
                            + step.label() + " falhou", e);
                }
                sleepQuiet(900);
            }
            final String summary = "Rotina \"" + routine.name
                    + "\": " + ok + " passo(s) ok"
                    + (failed > 0
                            ? ", " + failed + " falhou(aram) "
                                    + "— veja o diagnóstico"
                            : " ✓");
            Diag.log("rotina", summary);
            postUi(() -> notify.accept(summary));
        }, "routine").start();
    }

    private boolean executeRoutineStep(Routines.Step step,
                                       StatusSink sink) {
        switch (step.type) {
            case WAKE_TV:
                postUi(this::wakeTv);
                return tvIp != null || tvMac != null;
            case SELECT_TV: {
                DeviceList.Entry tv = DeviceList.firstOfKind(
                        deviceRegistry,
                        DeviceList.Kind.SAMSUNG);
                if (tv == null) return false;
                postUi(() -> selectDevice(tv.id, true));
                return true;
            }
            case SELECT_CAST: {
                DeviceList.Entry cast = DeviceList.firstOfKind(
                        deviceRegistry,
                        DeviceList.Kind.CHROMECAST);
                if (cast == null) return false;
                postUi(() -> selectDevice(cast.id, true));
                return true;
            }
            case OPEN_APP: {
                ContentSearch.Service service =
                        ContentSearch.byName(step.param);
                if ("YouTube".equalsIgnoreCase(step.param)) {
                    postUi(() -> {
                        if (castSelected && castIp != null) {
                            castAction("YouTube aberto no "
                                    + "Chromecast", sink,
                                    c -> c.launchApp(
                                            CastProtocol
                                                    .APP_YOUTUBE));
                        } else {
                            launchTvApp("YouTube",
                                    TvApps.YOUTUBE_ID, sink);
                        }
                    });
                    return true;
                }
                if (service == null) return false;
                postUi(() -> executeContentSearch("",
                        service.name, currentContext(), sink));
                return true;
            }
            case TVPLUS_CHANNEL:
                postUi(() -> openTvPlusChannel(
                        step.number(0), sink));
                return tvIp != null;
            case HDMI:
                postUi(() -> {
                    sendKey("KEY_SOURCE");
                    ui.postDelayed(() -> {
                        for (int i = 1; i < step.number(1);
                                i++) {
                            sendKey("KEY_DOWN");
                        }
                        sendKey("KEY_ENTER");
                    }, 1200);
                });
                return true;
            case VOLUME_UP:
            case VOLUME_DOWN: {
                int steps = step.number(1);
                postUi(() -> {
                    if (castSelected && castIp != null) {
                        castVolumeStep(step.type
                                == Routines.StepType.VOLUME_UP
                                ? steps : -steps, sink);
                    } else {
                        for (int i = 0; i < steps; i++) {
                            sendKey(step.type
                                    == Routines.StepType
                                            .VOLUME_UP
                                    ? "KEY_VOLUP"
                                    : "KEY_VOLDOWN");
                        }
                    }
                });
                return true;
            }
            case CINEMA:
                postUi(() -> startCinema(null, sink));
                return true;
            case SLEEP:
                postUi(() -> startSleep(step.number(30),
                        sink));
                return true;
            case CLOSE_OTHERS:
                postUi(this::confirmCloseOthers);
                return true;
            case PLAY:
                postUi(() -> {
                    if (castSelected && castIp != null) {
                        castAction("Continuando", sink,
                                c -> c.play());
                    } else {
                        sendKey("KEY_PLAY");
                    }
                });
                return true;
            case PAUSE:
                postUi(() -> {
                    if (castSelected && castIp != null) {
                        castAction("Pausado", sink,
                                c -> c.pause());
                    } else {
                        sendKey("KEY_PAUSE");
                    }
                });
                return true;
            default:
                return false;
        }
    }

    /** Painel do aparelho + histórico/estatísticas locais. */
    private LinearLayout infoCard() {
        LinearLayout card = card();
        card.addView(sectionLabel("ℹ️ Informação — aparelho "
                + "e uso (só neste celular)"));
        ContextUi.Context ctx = uiContext();
        StringBuilder panel = new StringBuilder();
        if (ctx == ContextUi.Context.SAMSUNG) {
            panel.append(selectedTvName())
                    .append(wsPaired
                            ? " · conectada/pareada ✓"
                            : tvUnreachable
                                    ? " · não respondeu "
                                            + "(desligada?)"
                                    : " · sem conexão agora");
            if (tvDetection != null
                    && tvDetection.hasApp()) {
                panel.append("\nAberto agora: ")
                        .append(tvDetection.appName);
            }
            panel.append("\nRede: ")
                    .append(Format.maskIp(tvIp))
                    .append(" · volume: a TV não informa "
                            + "pela rede local");
        } else if (ctx == ContextUi.Context.CHROMECAST) {
            boolean connected = castClient != null
                    && castClient.isConnected();
            panel.append(castName != null ? castName
                            : "Chromecast")
                    .append(connected ? " · conectado ✓"
                            : " · sem conexão agora");
            if (connected
                    && castClient.receiverStatus() != null) {
                panel.append("\n")
                        .append(castClient.receiverStatus()
                                .describe());
            }
            int volume = castClient != null
                    ? castClient.volumePercent() : -1;
            panel.append("\nRede: ")
                    .append(Format.maskIp(castIp))
                    .append(" · volume: ")
                    .append(volume >= 0 ? volume + "%"
                            : "não informado");
        } else {
            panel.append("Nenhum aparelho selecionado.");
        }
        card.addView(text(panel.toString(), 14, TXT, false));
        java.util.List<UsageHistory.Entry> history =
                UsageHistory.decode(prefs.getString(
                        UsageHistory.KEY_HISTORY, ""));
        card.addView(text(UsageHistory.statsText(history),
                13, MUT, false));
        int shown = 0;
        for (UsageHistory.Entry entry : history) {
            if (shown++ >= 8) break;
            card.addView(text("• " + entry.label(), 13, TXT,
                    false));
        }
        boolean paused = prefs.getBoolean(
                UsageHistory.KEY_PAUSED, false);
        card.addView(buttonRow(
                navBtn(paused
                                ? "Histórico: pausado"
                                : "Histórico: registrando",
                        () -> {
                            prefs.edit().putBoolean(
                                    UsageHistory.KEY_PAUSED,
                                    !paused).apply();
                            showSettingsScreen();
                        }),
                navBtn("Apagar histórico", () -> {
                    prefs.edit().remove(
                            UsageHistory.KEY_HISTORY).apply();
                    toast("Histórico apagado ✓");
                    showSettingsScreen();
                })));
        card.addView(navBtn("👤 Perfil e relatórios "
                + "(gostos)", this::showProfileScreen));
        return card;
    }

    /** Registra abertura no histórico local (se não pausado). */
    private void recordUsage(String app, String title,
                             String device) {
        try {
            boolean paused = prefs.getBoolean(
                    UsageHistory.KEY_PAUSED, false);
            java.util.List<UsageHistory.Entry> history =
                    UsageHistory.add(UsageHistory.decode(
                            prefs.getString(
                                    UsageHistory.KEY_HISTORY,
                                    "")),
                            new UsageHistory.Entry(
                                    System.currentTimeMillis(),
                                    device, app, title),
                            paused);
            if (!paused) {
                prefs.edit().putString(
                        UsageHistory.KEY_HISTORY,
                        UsageHistory.encode(history)).apply();
            }
        } catch (Throwable e) {
            Diag.logError("historico", "registrar falhou", e);
        }
    }


    private void showSettingsScreen() {
        currentRenderer = this::showSettingsScreen;
        onSettingsScreen = true;
        onRemoteScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        onDiagScreen = false;
        LinearLayout root = column();
        root.addView(screenHeader("Configurações",
                advancedSettings
                        ? "Modo avançado ligado."
                        : "Só o necessário. O resto fica no avançado."));
        root.addView(deviceChip());
        root.addView(devicesNetworkCard());
        if (Settings.showScanner(advancedSettings,
                tvIp != null || castIp != null)) {
            startCastDiscovery();
        }
        root.addView(themeCard());
        root.addView(profileCard());
        root.addView(routinesCard());
        root.addView(infoCard());
        LinearLayout reminders = card();
        reminders.addView(sectionLabel("Lembretes"));
        reminders.addView(text("Avise na hora do jogo, do filme "
                + "ou do programa — e abra direto na TV com um "
                + "toque na notificação.", 13, MUT, false));
        Button remBtn = button("⏰ Abrir lembretes", ACC);
        remBtn.setOnClickListener(v -> {
            if (tvIp == null) {
                toast("Conecte na TV Samsung em Início primeiro.");
            } else {
                showRemindersScreen();
            }
        });
        LinearLayout.LayoutParams remLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        remLp.topMargin = dp(LayoutGrid.SPACE_MD);
        remBtn.setLayoutParams(remLp);
        reminders.addView(remBtn);
        root.addView(reminders);
        if (ContextUi.showAdSettings(uiContext())) {
            root.addView(adCard((msg, color) -> toast(msg),
                    true));
        }
        root.addView(updateCard());
        LinearLayout about = card();
        about.addView(sectionLabel("Sobre e versões"));
        about.addView(text(AppInfo.NAME + " "
                + AppVersion.label() + " · entrega "
                + AppVersion.BUILD_DATE, 13, MUT, false));
        Button aboutBtn = button("ℹ️ Sobre e versões", ACC);
        aboutBtn.setOnClickListener(v -> showAboutScreen());
        aboutBtn.setLayoutParams(remLp);
        about.addView(aboutBtn);
        root.addView(about);
        // Interruptor do modo avançado (persistido, padrão desligado).
        LinearLayout advancedCard = card();
        advancedCard.addView(sectionLabel("Avançado"));
        advancedCard.addView(text("Mostra scanner de rede e pareamento em Aparelhos e "
                + "rede, gerenciar apps da TV, teclado, "
                + "rotas de busca, chave TMDB, fonte de atualização, "
                + "diagnóstico e dados do perfil.", 13, MUT, false));
        Button advancedToggle = button(
                Settings.advancedLabel(advancedSettings),
                advancedSettings ? ACC : BTN);
        advancedToggle.setOnClickListener(v -> {
            advancedSettings = !advancedSettings;
            prefs.edit().putBoolean(Settings.KEY_ADVANCED,
                    advancedSettings).apply();
            Diag.log("config", "configurações avançadas="
                    + advancedSettings);
            showSettingsScreen();
        });
        advancedToggle.setLayoutParams(remLp);
        advancedCard.addView(advancedToggle);
        root.addView(advancedCard);
        if (advancedSettings) {
            root.addView(advancedSettingsGroups());
        }
        setScreen(scrollOf(root), "configuracoes", "configuracoes");
    }

    /** Grupos avançados de Configurações (só com o modo ligado). */
    private LinearLayout advancedSettingsGroups() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // v3.7.0: busca automática de aparelhos no Início.
        LinearLayout autoSearchCard = card();
        autoSearchCard.addView(sectionLabel("Busca de aparelhos"));
        autoSearchCard.addView(text("Ao abrir a tela inicial, "
                + "o aplicativo procura sozinho a TV Samsung "
                + "e o Chromecast na rede Wi-Fi (e repete de "
                + "tempos em tempos enquanto você estiver "
                + "nela). O botão \"Buscar aparelhos\" no "
                + "Início força a busca na hora, mesmo com "
                + "isto desligado.", 13, MUT, false));
        Button autoSearchToggle = button(
                AutoDiscovery.toggleLabel(autoSearchHome),
                autoSearchHome ? ACC : BTN);
        LinearLayout.LayoutParams toggleLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleLp.topMargin = dp(LayoutGrid.SPACE_MD);
        autoSearchToggle.setLayoutParams(toggleLp);
        autoSearchToggle.setOnClickListener(v -> {
            autoSearchHome = !autoSearchHome;
            prefs.edit().putBoolean(
                    AutoDiscovery.KEY_AUTO_SEARCH,
                    autoSearchHome).apply();
            Diag.log("config", "busca automática no Início="
                    + autoSearchHome);
            showSettingsScreen();
        });
        autoSearchCard.addView(autoSearchToggle);
        root.addView(autoSearchCard);
        // Touchpad: sensibilidade persistida (v3.10.0).
        LinearLayout touchpadCard = card();
        touchpadCard.addView(sectionLabel("Touchpad do"
                + " Controle"));
        TouchpadGestures.Sensitivity sensitivity =
                TouchpadGestures.Sensitivity.parse(
                        prefs.getString(
                                TouchpadGestures
                                        .KEY_SENSITIVITY, null));
        touchpadCard.addView(text("Deslizar no touchpad do"
                + " Controle Samsung vira setas na TV."
                + " Sensibilidade maior = deslize mais curto"
                + " por passo.", 13, MUT, false));
        Button sensitivityBtn = button("Sensibilidade: "
                + sensitivity.label() + " (tocar p/ trocar)",
                BTN);
        LinearLayout.LayoutParams sensLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sensLp.topMargin = dp(LayoutGrid.SPACE_MD);
        sensitivityBtn.setLayoutParams(sensLp);
        sensitivityBtn.setOnClickListener(v -> {
            TouchpadGestures.Sensitivity next =
                    sensitivity.next();
            prefs.edit().putString(
                    TouchpadGestures.KEY_SENSITIVITY,
                    next.name()).apply();
            Diag.log("touchpad", "sensibilidade=" + next);
            showSettingsScreen();
        });
        touchpadCard.addView(sensitivityBtn);
        if (ContextUi.showTouchpadSettings(uiContext())) {
            root.addView(touchpadCard);
        }
        // Apps da TV.
        LinearLayout tvAppsCard = card();
        tvAppsCard.addView(sectionLabel("Aplicativos da TV"));
        tvAppsCard.addView(buttonGrid(2,
                navBtn("▦ Grade completa de apps", () -> {
                    if (tvIp == null && castIp == null) {
                        toast("Procure os aparelhos primeiro.");
                    } else {
                        showAppsScreen();
                    }
                }),
                navBtn("⬇️ Instalar / desinstalar / teclado",
                        () -> {
                            if (tvIp == null) {
                                toast("Nenhuma TV Samsung salva.");
                            } else {
                                showManageScreen();
                            }
                        }),
                navBtn("🧹 Organizar minha TV",
                        this::showOrganizeScreen)));
        if (Settings.showInstallQueue(
                !loadPendingInstalls().isEmpty())) {
            tvAppsCard.addView(text("Há instalação pendente "
                    + "para verificar na tela de gerenciar apps.",
                    13, WARN, false));
        }
        if (ContextUi.showOrganizeTv(uiContext())) {
            root.addView(tvAppsCard);
        }
        // v3.9.0: buscar filme/série mora no Início
        // (navegar/assistir); aqui fica só a chave TMDB.
        root.addView(tmdbCard());
        // Atualização e diagnóstico.
        LinearLayout diag = card();
        diag.addView(sectionLabel("Atualização e diagnóstico"));
        diag.addView(text("Se algo falhar, abra o diagnóstico "
                + "e envie pelo WhatsApp.", 13, MUT, false));
        diag.addView(buttonGrid(2,
                navBtn("ℹ️ Sobre / atualização",
                        this::showAboutScreen),
                navBtn("🩺 Diagnóstico / exportar", () -> {
                    diagReturn = "configuracoes";
                    showDiagScreen();
                })));
        root.addView(updateSetupCard());
        root.addView(diag);
        return root;
    }

    // ------------------------------------------------- Voz (v1.5)

    private android.speech.SpeechRecognizer speechRecognizer;
    private java.util.List<YouTubePlay.VideoResult> lastYtResults =
            new ArrayList<>();
    private int lastYtIndex;
    private String lastYtQuery = "";
    private int lastYtMethod; // 0 auto, 1 Lounge, 2 DIAL

    private StatusSink currentSink() {
        if (onHomeScreen) return this::setHomeStatus;
        if (onCastScreen) return this::setCastStatus;
        if (onAssistirScreen) return this::setAssistirStatus;
        if (onManageScreen) return this::setManageStatus;
        if (onAppsScreen) return this::setAppsStatus;
        return this::setStatus;
    }

    /**
     * Escuta enorme e tecnológica (v3.1, pedido do Bruno:
     * "um aviso bem grande no centro do celular para mostrar
     * que está ouvindo, algo mais redondo e profissional como
     * o Chrome utilizava o Ok Google"): véu em tela cheia,
     * orbe gigante central com anéis que pulsam com a voz,
     * arcos das quatro cores orbitando, "Ouvindo..." grande,
     * transcrição ao vivo grande, exemplos e Cancelar discreto.
     * Arte original em canvas; estados ouvindo/entendendo/
     * entendi/erro; nunca trava (timeouts existentes).
     */
    private FrameLayout buildVoiceOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        overlay.setBackgroundColor(darkTheme
                ? Color.argb(225, 8, 10, 18)
                : Color.argb(232, 248, 249, 250));
        overlay.setContentDescription(
                "Escutando seu comando de voz");
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        int sidePad = LayoutGrid.pagePaddingDp(screenWidthDp())
                + LayoutGrid.SPACE_SM;
        center.setPadding(dp(sidePad), dp(LayoutGrid.SPACE_XL),
                dp(sidePad), dp(LayoutGrid.SPACE_XL));
        voiceOverlayTitle = text("Ouvindo...", 34, TXT, true);
        voiceOverlayTitle.setGravity(Gravity.CENTER);
        center.addView(voiceOverlayTitle);
        // v3.4: orbe pela menor dimensão — em paisagem não
        // estoura a altura nem empurra título/cancelar p/ fora.
        int orbDp = LayoutGrid.orbDiameterDp(screenWidthDp(),
                screenHeightDp());
        voiceOverlayOrb = new ListeningOrbView(this,
                () -> voiceUi, () -> voiceTick,
                Theme.palette(darkTheme));
        LinearLayout.LayoutParams orbLp =
                new LinearLayout.LayoutParams(dp(orbDp), dp(orbDp));
        orbLp.topMargin = dp(LayoutGrid.SPACE_LG);
        orbLp.gravity = Gravity.CENTER_HORIZONTAL;
        voiceOverlayOrb.setLayoutParams(orbLp);
        center.addView(voiceOverlayOrb);
        voiceOverlayDetail = text("", 22, TXT, false);
        voiceOverlayDetail.setGravity(Gravity.CENTER);
        voiceOverlayDetail.setPadding(dp(LayoutGrid.SPACE_SM),
                dp(LayoutGrid.SPACE_LG), dp(LayoutGrid.SPACE_SM),
                dp(LayoutGrid.SPACE_SM));
        voiceOverlayDetail.setMinLines(2);
        UiKit.ellipsize(voiceOverlayDetail, 3);
        center.addView(voiceOverlayDetail);
        TextView hints = text(userName.isEmpty()
                ? "Experimente: “abrir Netflix” · “coloque My "
                        + "Little Pony no YouTube” · “aumentar "
                        + "o volume”"
                : userName + ", experimente: “abrir Netflix” · "
                        + "“coloque My Little Pony no YouTube”",
                14, MUT, false);
        hints.setGravity(Gravity.CENTER);
        hints.setPadding(dp(LayoutGrid.SPACE_MD),
                dp(LayoutGrid.SPACE_SM), dp(LayoutGrid.SPACE_MD),
                dp(LayoutGrid.SPACE_LG));
        center.addView(hints);
        Button cancel = button("Cancelar", BTN);
        cancel.setContentDescription("Cancelar escuta");
        cancel.setOnClickListener(v -> cancelVoice());
        LinearLayout.LayoutParams clp =
                new LinearLayout.LayoutParams(dp(180),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        cancel.setLayoutParams(clp);
        center.addView(cancel);
        FrameLayout.LayoutParams centerLp =
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER);
        overlay.addView(center, centerLp);
        voiceOverlaySheet = center;
        return overlay;
    }

    private void refreshVoiceOverlay() {
        if (voiceOverlay == null) return;
        boolean visible = voiceUi != null && voiceUi.visible();
        boolean wasVisible =
                voiceOverlay.getVisibility() == View.VISIBLE;
        voiceOverlay.setVisibility(
                visible ? View.VISIBLE : View.GONE);
        if (visible && !wasVisible && voiceOverlaySheet != null) {
            voiceOverlaySheet.setScaleX(0.92f);
            voiceOverlaySheet.setScaleY(0.92f);
            voiceOverlaySheet.setAlpha(0f);
            voiceOverlaySheet.animate().scaleX(1f).scaleY(1f)
                    .alpha(1f).setDuration(220).start();
        }
        if (voiceOverlayTitle != null) {
            voiceOverlayTitle.setText(voiceUi.title());
            voiceOverlayTitle.setTextColor(
                    voiceUi.phase == VoiceUiState.Phase.ERROR
                            ? BAD
                            : voiceUi.phase
                                    == VoiceUiState.Phase.HEARD
                                    ? OK : TXT);
        }
        if (voiceOverlayDetail != null) {
            voiceOverlayDetail.setText(voiceUi.detail());
        }
        if (voiceOverlayOrb != null) voiceOverlayOrb.invalidate();
        if (visible) startVoiceAnimation();
    }

    /** Relógio do orb gigante (~60x/s enquanto visível). */
    private void startVoiceAnimation() {
        if (voiceAnimating) return;
        voiceAnimating = true;
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (destroyed || voiceUi == null || !voiceUi.visible()) {
                    voiceAnimating = false;
                    return;
                }
                voiceTick++;
                if (voiceOverlayOrb != null) {
                    voiceOverlayOrb.invalidate();
                }
                ui.postDelayed(this, 16);
            }
        }, 16);
    }

    private void setVoiceUi(VoiceUiState.State state) {
        voiceUi = state;
        postUi(this::refreshVoiceOverlay);
    }

    private void destroyRecognizer() {
        try {
            if (speechRecognizer != null) {
                speechRecognizer.cancel();
                speechRecognizer.destroy();
                speechRecognizer = null;
            }
        } catch (Throwable ignored) {}
    }

    private void cancelVoice() {
        voiceSession++;
        Diag.log("voz", "escuta cancelada pelo Bruno");
        destroyRecognizer();
        setVoiceUi(VoiceUiState.idle());
        currentSink().show("Escuta cancelada. Toque no microfone "
                + "quando quiser falar.", MUT);
    }

    private void voiceHeardOverlay(String heard) {
        setVoiceUi(VoiceUiState.heard(heard));
        int session = voiceSession;
        ui.postDelayed(() -> {
            if (session == voiceSession
                    && voiceUi.phase == VoiceUiState.Phase.HEARD) {
                setVoiceUi(VoiceUiState.idle());
            }
        }, 1400);
    }

    private void voiceErrorOverlay(String message) {
        setVoiceUi(VoiceUiState.error(message));
        int session = voiceSession;
        ui.postDelayed(() -> {
            if (session == voiceSession
                    && voiceUi.phase == VoiceUiState.Phase.ERROR) {
                setVoiceUi(VoiceUiState.idle());
            }
        }, 3200);
    }

    /**
     * Push-to-talk: toca, fala, executa. Sem escuta contínua. O
     * reconhecimento do Galaxy pode usar serviços do Google/internet.
     */
    private void startVoice() {
        startVoiceAttempt(0);
    }

    private void startVoiceAttempt(int attempt) {
        StatusSink sink = currentSink();
        final int session = ++voiceSession;
        try {
            vibrate();
            // Folha de escuta aparece na hora do toque (v2.5).
            setVoiceUi(VoiceUiState.listening());
            // Nunca fica travada: sem resultado em 15s, fecha.
            ui.postDelayed(() -> {
                if (session == voiceSession && voiceUi.visible()
                        && voiceUi.phase
                                != VoiceUiState.Phase.HEARD) {
                    Diag.log("voz", "escuta expirou sem resultado; "
                            + "fechando folha");
                    destroyRecognizer();
                    voiceErrorOverlay("Não ouvi nada. Toque no "
                            + "microfone e fale logo em seguida.");
                }
            }, 15_000);
            if (!android.speech.SpeechRecognizer
                    .isRecognitionAvailable(this)) {
                Diag.log("voz", "reconhecimento de voz indisponível");
                String msg = "Este celular não tem reconhecimento "
                        + "de voz disponível agora. Use os botões ou "
                        + "digite o que quer assistir.";
                voiceErrorOverlay(msg);
                sink.show(msg, BAD);
                return;
            }
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                String msg = "Para ouvir seu comando, preciso da "
                        + "permissão do microfone. Toque em Permitir "
                        + "e depois no microfone de novo.";
                voiceErrorOverlay(msg);
                sink.show(msg, MUT);
                requestPermissions(new String[]{
                        android.Manifest.permission.RECORD_AUDIO}, 41);
                return;
            }
            destroyRecognizer();
            speechRecognizer = android.speech.SpeechRecognizer
                    .createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(
                    new android.speech.RecognitionListener() {
                @Override public void onReadyForSpeech(android.os.Bundle p) {
                    if (session != voiceSession) return;
                    setVoiceUi(VoiceUiState.listening());
                    sink.show("Ouvindo... pode falar. Ex.: "
                            + "\"My Little Pony\", "
                            + "\"buscar My Little Pony\", "
                            + "\"abrir catálogo da Netflix\".", MUT);
                }
                @Override public void onBeginningOfSpeech() {
                    if (session != voiceSession) return;
                    setVoiceUi(VoiceUiState.rms(voiceUi, 4f));
                }
                @Override public void onRmsChanged(float rms) {
                    if (session != voiceSession) return;
                    voiceUi = VoiceUiState.rms(voiceUi, rms);
                    refreshVoiceOverlay();
                }
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {
                    if (session != voiceSession) return;
                    setVoiceUi(VoiceUiState.processing(voiceUi));
                    sink.show("Entendendo o que você falou…", MUT);
                    ui.postDelayed(() -> {
                        if (session == voiceSession
                                && voiceUi.phase
                                        == VoiceUiState.Phase
                                                .PROCESSING) {
                            Diag.log("voz", "processamento expirou; "
                                    + "fechando folha");
                            destroyRecognizer();
                            voiceErrorOverlay("Demorei para entender. "
                                    + "Toque no microfone e tente "
                                    + "de novo.");
                        }
                    }, 6_000);
                }
                @Override public void onError(int error) {
                    if (session != voiceSession) return;
                    Diag.log("voz", "erro de reconhecimento: " + error
                            + " tentativa=" + attempt);
                    boolean noMatch = error == android.speech
                            .SpeechRecognizer.ERROR_NO_MATCH
                            || error == android.speech.SpeechRecognizer
                                    .ERROR_SPEECH_TIMEOUT
                            || error == android.speech.SpeechRecognizer
                                    .ERROR_RECOGNIZER_BUSY;
                    boolean heardPartial = voiceUi != null
                            && !voiceUi.text.trim().isEmpty();
                    destroyRecognizer();
                    if (noMatch && attempt == 0 && !heardPartial) {
                        // Uma segunda chance automática, recriando o
                        // reconhecedor (erros 7/8/9 não travam mais).
                        Diag.log("voz", "tentando ouvir de novo "
                                + "(1 vez) após erro " + error);
                        sink.show("Não captei — ouvindo de novo, "
                                + "pode falar…", MUT);
                        ui.postDelayed(() -> startVoiceAttempt(1), 350);
                        return;
                    }
                    String msg = VoiceErrorText.message(error);
                    voiceErrorOverlay(msg);
                    sink.show(msg, BAD);
                }
                @Override public void onResults(android.os.Bundle results) {
                    if (session != voiceSession) return;
                    java.util.ArrayList<String> heard = results
                            .getStringArrayList(android.speech
                                    .SpeechRecognizer.RESULTS_RECOGNITION);
                    if (heard == null || heard.isEmpty()) {
                        String msg = "Não entendi. Toque no microfone e "
                                + "fale de novo, perto do celular.";
                        voiceErrorOverlay(msg);
                        sink.show(msg, BAD);
                        return;
                    }
                    voiceHeardOverlay(heard.get(0));
                    handleVoiceText(heard.get(0), sink);
                }
                @Override public void onPartialResults(android.os.Bundle p) {
                    if (session != voiceSession || p == null) return;
                    java.util.ArrayList<String> partial = p
                            .getStringArrayList(android.speech
                                    .SpeechRecognizer.RESULTS_RECOGNITION);
                    if (partial != null && !partial.isEmpty()) {
                        voiceUi = VoiceUiState.partial(voiceUi,
                                partial.get(0));
                        refreshVoiceOverlay();
                    }
                }
                @Override public void onEvent(int t, android.os.Bundle p) {}
            });
            Intent intent = new Intent(
                    android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,
                    "pt-BR");
            intent.putExtra(android.speech.RecognizerIntent
                    .EXTRA_PARTIAL_RESULTS, true);
            Diag.log("voz", "Bruno tocou no microfone (sinal de "
                    + "escuta visível)");
            speechRecognizer.startListening(intent);
        } catch (Throwable e) {
            Diag.logError("voz", "iniciar reconhecimento falhou", e);
            String msg = "Não consegui abrir o microfone ("
                    + WsClient.describe(e) + ").";
            voiceErrorOverlay(msg);
            sink.show(msg, BAD);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0
                && grantResults[0]
                        == android.content.pm.PackageManager.PERMISSION_GRANTED;
        Diag.log("permissao", "pedido " + requestCode
                + " concedido=" + granted);
        if (requestCode == 41) {
            currentSink().show(granted
                    ? "Microfone autorizado ✓ Toque no microfone e fale o comando."
                    : "Sem microfone não dá pra usar a voz. Você pode "
                      + "autorizar depois nas configurações do app.",
                    granted ? OK : BAD);
        } else if (requestCode == 42) {
            currentSink().show(granted
                    ? "Notificações autorizadas ✓ Os lembretes vão avisar "
                      + "neste celular."
                    : "Sem permissão de notificação, o lembrete não "
                      + "consegue avisar. Autorize nas configurações do app.",
                    granted ? OK : BAD);
        }
    }

    /**
     * Com o Chromecast selecionado (tela dele, ou último aparelho
     * aberto — v1.8), volume/pausa/play/parar e "assistir/quero
     * ver X" sem citar aparelho vão para o Chromecast.
     * true = já executou.
     */
    /** Voz de avançar/voltar na TV Samsung (teclas FF/REW). */
    private void tvSeekVoice(VoiceCommands.Command cmd,
                             String prefix, StatusSink sink) {
        String target = cmd.text == null ? "" : cmd.text;
        String key;
        int repeats = 1;
        String what;
        switch (target) {
            case "start":
                key = TvNowPlaying.KEY_REWIND;
                repeats = 4;
                what = "Retrocedendo na TV (a TV não deixa ir"
                        + " direto ao início; aperte de novo se"
                        + " precisar)";
                break;
            case "middle":
            case "end":
                key = TvNowPlaying.KEY_FF;
                repeats = 4;
                what = "Avançando na TV (a TV não informa a"
                        + " posição p/ ir direto ao "
                        + ("middle".equals(target)
                                ? "meio" : "fim")
                        + "; aperte de novo se precisar)";
                break;
            default:
                int secs = 30;
                try { secs = Integer.parseInt(target); }
                catch (NumberFormatException ignored) {}
                key = secs >= 0 ? TvNowPlaying.KEY_FF
                        : TvNowPlaying.KEY_REWIND;
                repeats = Math.max(1, Math.min(6,
                        Math.round(Math.abs(secs) / 30f)));
                what = (secs >= 0 ? "Avançando" : "Voltando")
                        + " na TV";
                break;
        }
        tvLastCommand = key;
        Diag.log("voz", TvNowPlaying.diagLine(tvDetection,
                tvPositionSource, key + " x" + repeats));
        for (int i = 0; i < repeats; i++) sendKey(key);
        sink.show(prefix + what + " ✓", OK);
    }

    private boolean handleCastVoice(VoiceCommands.Command cmd,
                                    String prefix, StatusSink sink) {
        switch (cmd.type) {
            case CAST_SEEK:
                castSeekVoice(cmd, prefix, sink);
                return true;
            case CAST_AD_SPEED:
                executeAdRate(adRate.startManual(
                        System.currentTimeMillis()), sink,
                        "voz: tentar 10x");
                return true;
            case PLAY_YOUTUBE:
                sink.show(prefix + "Procurando \"" + cmd.text
                        + "\" no YouTube para o Chromecast…", MUT);
                playCastYouTubeQuery(cmd.text, sink);
                return true;
            case VOLUME_UP:
                castVolumeStep(cmd.count, sink);
                return true;
            case VOLUME_DOWN:
                castVolumeStep(-cmd.count, sink);
                return true;
            case MUTE:
                castAction("Mudo do Chromecast enviado", sink, c -> {
                    CastProtocol.ReceiverStatus st = c.receiverStatus();
                    return c.setMuted(st == null || !st.muted);
                });
                return true;
            case CLOSE_APP:
            case CLOSE_OTHERS:
                castAction("Chromecast parado (app fechado)", sink,
                        c -> c.stopApp());
                return true;
            case KEY:
                if ("KEY_PAUSE".equals(cmd.key)) {
                    castAction("Chromecast pausado", sink,
                            c -> c.pause());
                    return true;
                }
                if ("KEY_PLAY".equals(cmd.key)) {
                    castAction("Continuando no Chromecast", sink,
                            c -> c.play());
                    return true;
                }
                if ("KEY_STOP".equals(cmd.key)) {
                    castAction("Chromecast parado (app fechado)", sink,
                            c -> c.stopApp());
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    /** Mostra o que ouviu, o comando entendido e executa. */
    private void handleVoiceText(String heard, StatusSink sink) {
        Routines.Routine spoken = Routines.bySpokenName(
                loadRoutines(), heard);
        if (spoken != null) {
            executeRoutine(spoken,
                    msg -> sink.show(msg, OK));
            return;
        }
        try {
            VoiceCommands.Command cmd = VoiceCommands.parse(heard);
            // v2.0: voz pelo contexto — Samsung selecionada executa
            // na televisão; Chromecast selecionado usa o aplicativo
            // do celular. Citar o aparelho na frase vence a seleção.
            DeviceContext.Context explicit =
                    DeviceContext.explicitContext(heard);
            DeviceContext.Context effective =
                    DeviceContext.effectiveContext(heard, currentContext());
            Diag.log("voz", "ouvi: \"" + heard + "\" -> comando: "
                    + cmd.type + " (" + cmd.description + ")"
                    + " contexto=" + DeviceContext.label(effective)
                    + (explicit != null ? " (citado na frase)"
                                        : " (selecionado)"));
            String prefix = "Ouvi: \"" + heard + "\"\n";
            if ((onCastScreen || castSelected)
                    && explicit != DeviceContext.Context.SAMSUNG
                    && handleCastVoice(cmd, prefix, sink)) {
                return;
            }
            switch (cmd.type) {
                case LAUNCH:
                    if (effective == DeviceContext.Context.CHROMECAST) {
                        // Usando o Chromecast: HBO/Netflix abrem no
                        // celular p/ transmitir; YouTube direto nele.
                        DeviceContext.Service svc = DeviceContext.find(
                                unifiedServices(), cmd.appName, cmd.appId);
                        if (svc != null) {
                            sink.show(prefix + "Contexto Chromecast: "
                                    + DeviceContext.subtitle(svc,
                                            effective) + " — "
                                    + svc.name + "…", MUT);
                            // executeService usa o contexto
                            // selecionado; alinha com o citado.
                            if (!castSelected && castIp != null) {
                                setCastSelected(true);
                            }
                            executeService(svc, sink);
                        } else {
                            sink.show(prefix + "Não conheço esse "
                                    + "aplicativo.", BAD);
                        }
                    } else {
                        sink.show(prefix + "Abrindo " + cmd.appName
                                + " na TV…", MUT);
                        launchTvApp(cmd.appName, cmd.appId, sink);
                    }
                    break;
                case CLOSE_APP: {
                    TvApps.TvApp target = findMappedApp(cmd.appId, cmd.appName);
                    sink.show(prefix + "Fechando " + cmd.appName + "…", MUT);
                    closeApps(java.util.Collections.singletonList(target), null);
                    break;
                }
                case CLOSE_OTHERS:
                    voiceCloseOthers(cmd, prefix, sink);
                    break;
                case INSTALL:
                    voiceInstall(cmd, prefix, sink);
                    break;
                case UNINSTALL:
                    sink.show(prefix + "Abrindo o desinstalar guiado"
                            + (cmd.appName != null ? " do " + cmd.appName : "")
                            + ". Lembre: app de fábrica não mostra Excluir.",
                            MUT);
                    showManageScreen(cmd.appName);
                    break;
                case VOLUME_UP:
                    repeatKey("KEY_VOLUP", cmd.count);
                    sink.show(prefix + "Volume +"
                            + (cmd.count > 1 ? " x" + cmd.count : "") + " ✓", OK);
                    break;
                case VOLUME_DOWN:
                    repeatKey("KEY_VOLDOWN", cmd.count);
                    sink.show(prefix + "Volume −"
                            + (cmd.count > 1 ? " x" + cmd.count : "") + " ✓", OK);
                    break;
                case MUTE:
                    sendKey("KEY_MUTE");
                    sink.show(prefix + "Mudo enviado ✓", OK);
                    break;
                case CHANNEL_UP:
                    repeatKey("KEY_CHUP", cmd.count);
                    sink.show(prefix + "Canal + ✓", OK);
                    break;
                case CHANNEL_DOWN:
                    repeatKey("KEY_CHDOWN", cmd.count);
                    sink.show(prefix + "Canal − ✓", OK);
                    break;
                case CHANNEL_NUMBER:
                    if ("Samsung TV Plus".equals(cmd.appName)) {
                        sink.show(prefix + "Abrindo o Samsung"
                                + " TV Plus no canal "
                                + cmd.number + "…", MUT);
                        openTvPlusChannel(cmd.number, sink);
                    } else {
                        for (char digit : String.valueOf(cmd.number).toCharArray()) {
                            sendKey("KEY_" + digit);
                        }
                        sendKey("KEY_ENTER");
                        sink.show(prefix + "Indo para o canal " + cmd.number
                                + " ✓", OK);
                    }
                    break;
                case KEY:
                    sendKey(cmd.key);
                    sink.show(prefix + "Comando enviado ✓", OK);
                    break;
                case POWER_OFF:
                    alertBuilder()
                            .setTitle("Desligar a TV?")
                            .setMessage("Ouvi: \"" + heard
                                    + "\". Desligo a televisão agora?")
                            .setPositiveButton("Desligar", (d, w) -> {
                                sendKey("KEY_POWER");
                                sink.show("TV desligando…", MUT);
                            })
                            .setNegativeButton("Cancelar", null)
                            .show();
                    break;
                case POWER_ON:
                    sink.show(prefix + "Ligando a TV…", MUT);
                    wakeTv();
                    break;
                case SEARCH_TEXT: {
                    // "buscar My Little Pony": no Chromecast é vídeo
                    // do YouTube nele (antes ia pro teclado da TV
                    // desligada); na Samsung conectada, busca na TV;
                    // Samsung selecionada mas desconectada e com
                    // Chromecast salvo, toca no Chromecast.
                    Catalog.ServiceInfo svcSearch =
                            Catalog.serviceByName(cmd.text);
                    if (svcSearch != null
                            && TvApps.normalize(cmd.text).equals(
                                    TvApps.normalize(svcSearch.name))) {
                        catalogFilter = svcSearch.name;
                        showHomeScreen();
                        setHomeStatus(prefix + "Catálogo do "
                                + svcSearch.name + " abaixo — toque "
                                + "num título e em Assistir.", OK);
                    } else if (effective
                            == DeviceContext.Context.CHROMECAST
                            || onCastScreen) {
                        sink.show(prefix + "Buscando \"" + cmd.text
                                + "\" no YouTube para o Chromecast…",
                                MUT);
                        playCastYouTubeQuery(cmd.text, sink);
                    } else if (wsPaired && ws != null && ws.isOpen()) {
                        sink.show(prefix + "Enviando a busca pra TV. "
                                + "Ela só aparece se o campo de busca "
                                + "estiver aberto nela.", MUT);
                        sendTextToTv(cmd.text, sink);
                    } else if (castIp != null) {
                        sink.show(prefix + "A TV Samsung não está "
                                + "conectada agora; buscando \""
                                + cmd.text + "\" no YouTube para o "
                                + "Chromecast…", MUT);
                        setCastSelected(true);
                        cancelPendingSamsung();
                        playCastYouTubeQuery(cmd.text, sink);
                    } else {
                        sink.show(prefix + "Procurando \"" + cmd.text
                                + "\" no YouTube…", MUT);
                        playYouTubeQuery(cmd.text, sink);
                    }
                    break;
                }
                case OPEN_CATALOG:
                    catalogFilter = cmd.appName == null ? ""
                            : cmd.appName;
                    recordProfile("catalogo",
                            catalogFilter, "catálogo", "",
                            autoMode ? "automatico"
                                    : castSelected ? "chromecast"
                                                   : "tv",
                            "voz");
                    showHomeScreen();
                    setHomeStatus(prefix + "Catálogo"
                            + (catalogFilter.isEmpty()
                                    ? " dos streamings"
                                    : " do " + catalogFilter)
                            + " abaixo: novidades, Para você e "
                            + "sugeridos. Toque num título e em "
                            + "Assistir — abre no aparelho "
                            + (autoMode ? "automático (primeiro que "
                                    + "identificar na rede)."
                                    : "selecionado."), OK);
                    break;
                case PLAY_YOUTUBE:
                    sink.show(prefix + "Procurando \"" + cmd.text
                            + "\" no YouTube…", MUT);
                    playYouTubeQuery(cmd.text, sink);
                    break;
                case CINEMA:
                    sink.show(prefix + "🎬 Modo cinema…", MUT);
                    startCinema(cmd.appName, sink);
                    break;
                case SLEEP_TIMER:
                    startSleep(cmd.number, sink);
                    break;
                case REMINDER:
                    voiceReminder(heard, prefix, sink);
                    break;
                case CAST_PLAY_YOUTUBE:
                    sink.show(prefix + "Procurando \"" + cmd.text
                            + "\" no YouTube para o Chromecast…", MUT);
                    playCastYouTubeQuery(cmd.text, sink);
                    break;
                case CAST_LAUNCH_YOUTUBE:
                    sink.show(prefix + "Abrindo o YouTube no "
                            + "Chromecast…", MUT);
                    castAction("YouTube aberto no Chromecast", sink,
                            c -> c.launchApp(CastProtocol.APP_YOUTUBE));
                    break;
                case CAST_PLAY:
                    castAction("Continuando no Chromecast", sink,
                            c -> c.play());
                    break;
                case CAST_PAUSE:
                    castAction("Chromecast pausado", sink,
                            c -> c.pause());
                    break;
                case CAST_STOP:
                    castAction("Chromecast parado (app fechado)", sink,
                            c -> c.stopApp());
                    break;
                case CAST_VOLUME_UP:
                    castVolumeStep(cmd.count, sink);
                    break;
                case CAST_VOLUME_DOWN:
                    castVolumeStep(-cmd.count, sink);
                    break;
                case CAST_SEEK:
                    if (effective == DeviceContext.Context.CHROMECAST) {
                        castSeekVoice(cmd, prefix, sink);
                    } else {
                        // v3.9.0: na Samsung, avançar/voltar
                        // é tecla do controle (a TV não
                        // informa posição p/ seek exato).
                        tvSeekVoice(cmd, prefix, sink);
                    }
                    break;
                case CAST_AD_SPEED:
                    sink.show(prefix + "Tentando acelerar a "
                            + "propaganda 10x no Chromecast…",
                            MUT);
                    executeAdRate(adRate.startManual(
                            System.currentTimeMillis()), sink,
                            "voz: tentar 10x");
                    break;
                case CAST_MUTE:
                    castAction("Mudo do Chromecast enviado", sink,
                            c -> {
                                CastProtocol.ReceiverStatus st =
                                        c.receiverStatus();
                                return c.setMuted(st == null || !st.muted);
                            });
                    break;
                case WHERE_TO_WATCH:
                    // "tem algum lugar para assistir X?": abre o
                    // Buscar filme/série preenchido p/ escolher o
                    // serviço — sem ir pro YouTube.
                    contentTitleDraft = cmd.text;
                    showHomeScreen();
                    setHomeStatus(prefix + "Onde assistir \""
                            + cmd.text + "\"? Escolha o serviço "
                            + "abaixo (Netflix, HBO Max, Prime "
                            + "Video…) e toque em Buscar — abre "
                            + "automaticamente no aparelho "
                            + "selecionado.", MUT);
                    Diag.log("conteudo", "onde assistir \"" + cmd.text
                            + "\": Buscar filme/série preenchido");
                    break;
                case CONTENT_SEARCH:
                    sink.show(prefix + "Buscando \"" + cmd.text
                            + "\" no " + cmd.appName + " ("
                            + DeviceContext.label(effective) + ")…",
                            MUT);
                    executeContentSearch(cmd.text, cmd.appName,
                            effective, sink);
                    break;
                case PHONE_APP: {
                    PhoneApps.PhoneApp phoneApp =
                            PhoneApps.byTvAppId(cmd.appId);
                    if (phoneApp == null) {
                        phoneApp = PhoneApps.byName(cmd.appName);
                    }
                    if (phoneApp == null) {
                        sink.show(prefix + "Não conheço esse aplicativo "
                                + "do celular.", BAD);
                    } else if (effective
                            == DeviceContext.Context.SAMSUNG) {
                        // "assistir filme no HBO Max" usando a
                        // televisão: executa na TV, não no celular.
                        sink.show(prefix + "Contexto TV Samsung: "
                                + "abrindo " + phoneApp.name
                                + " na televisão…", MUT);
                        launchTvApp(phoneApp.name, phoneApp.tvAppId,
                                sink);
                    } else {
                        sink.show(prefix + "Abrindo " + phoneApp.name
                                + " no celular automaticamente. "
                                + "Escolha o filme e toque no Cast "
                                + "para "
                                + (castName != null
                                        ? "\"" + castName + "\""
                                        : "o Chromecast") + ".", MUT);
                        openPhoneApp(phoneApp, sink);
                    }
                    break;
                }
                default:
                    sink.show(prefix + "Não reconheci esse comando.\n"
                            + VoiceCommands.EXAMPLES, BAD);
            }
        } catch (Throwable e) {
            Diag.logError("voz", "executar comando falhou", e);
            sink.show("Ouvi \"" + heard + "\", mas não consegui executar ("
                    + WsClient.describe(e) + ").", BAD);
        }
    }

    private TvApps.TvApp findMappedApp(String appId, String name) {
        for (TvApps.TvApp a : tvApps) {
            if (a.appId != null && a.appId.equals(appId)) return a;
        }
        return new TvApps.TvApp(appId, name);
    }

    private void repeatKey(String key, int count) {
        for (int i = 0; i < Math.max(1, Math.min(count, 10)); i++) {
            sendKey(key);
        }
    }

    private void voiceCloseOthers(VoiceCommands.Command cmd, String prefix,
                                  StatusSink sink) {
        java.util.List<TvApps.TvApp> running = TvApps.runningApps(tvApps);
        if (running.isEmpty()) {
            sink.show(prefix + "Ainda não sei quais apps estão abertos. "
                    + "Abrindo ▦ Apps pra mapear — depois repita o "
                    + "comando.", MUT);
            showAppsScreen();
            return;
        }
        TvApps.TvApp keep = null;
        if (cmd.appId != null) {
            for (TvApps.TvApp a : running) {
                if (cmd.appId.equals(a.appId)) keep = a;
            }
            if (keep == null) {
                sink.show(prefix + "O " + cmd.appName + " não aparece "
                        + "aberto na lista. Atualize em ▦ Apps e "
                        + "repita o comando.", MUT);
                return;
            }
        }
        java.util.List<TvApps.TvApp> toClose =
                TvApps.appsToClose(tvApps, keep == null ? null : keep.appId);
        if (toClose.isEmpty()) {
            sink.show(prefix + "Nada pra fechar — só o "
                    + (keep != null ? keep.displayName() : "atual")
                    + " está aberto ✓", OK);
            return;
        }
        final TvApps.TvApp keepFinal = keep;
        StringBuilder names = new StringBuilder();
        for (TvApps.TvApp a : toClose) {
            if (names.length() > 0) names.append(", ");
            names.append(a.displayName());
        }
        alertBuilder()
                .setTitle("🧹 Fechar apps?")
                .setMessage(prefix + "Vou fechar: " + names + "."
                        + (keepFinal != null
                                ? "\nO " + keepFinal.displayName()
                                  + " continua aberto." : ""))
                .setPositiveButton("Fechar", (d, w) ->
                        closeApps(toClose, keepFinal))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void voiceInstall(VoiceCommands.Command cmd, String prefix,
                              StatusSink sink) {
        for (TvApps.InstallApp app : TvApps.installCatalog()) {
            if (app.appId.equals(cmd.appId)) {
                sink.show(prefix + "Enfileirando a instalação do "
                        + app.name + ". A página dele abre na TV e você "
                        + "confirma Instalar + OK lá.", MUT);
                enqueueInstall(app, sink);
                if (!onManageScreen) showManageScreen();
                return;
            }
        }
        sink.show(prefix + "O " + cmd.appName + " não está na lista de "
                + "instalar direto (o código dele não funciona na sua TV). "
                + "Busque ele na loja da TV em 🧩 Gerenciar apps.", BAD);
        showManageScreen();
    }

    // ------------------------------------- YouTube: assistir X (v1.5)

    /** Voz: busca e já toca o primeiro na TV (+ lista p/ trocar). */
    private void playYouTubeQuery(String query, StatusSink sink) {
        searchVideos(query, true, false, sink);
    }

    private void playYtResult(String ip, YouTubePlay.VideoResult video,
                              int method, StatusSink sink) {
        playYtResult(ip, video, method, sink, 0);
    }

    private void playYtResult(String ip, YouTubePlay.VideoResult video,
                              int method, StatusSink sink,
                              double startSeconds) {
        postUi(() -> sink.show("Achei: " + video.title
                + "\nAbrindo na TV… Se não for esse, escolha outro na "
                + "lista de vídeos (Assistir).", MUT));
        // Garante o app aberto (Lounge precisa do screenId dele).
        Scanner.launchApp(ip, TvApps.YOUTUBE_ID);
        try { Thread.sleep(3500); } catch (InterruptedException ignored) {}
        String used = method == YouTubePlay.METHOD_UI_SEARCH
                ? (youtubeUiSearch(lastYtQuery)
                        ? "busca dentro do YouTube" : null)
                : YouTubePlay.playOnTv(ip, video.videoId, method,
                        videoId -> sendYouTubeDeepLink(videoId),
                        startSeconds);
        Diag.log("youtube", "tocar \"" + video.title + "\" (" + video.videoId
                + ") método pedido=" + method + " aceito=" + used);
        boolean unverified = used != null && (used.contains("deep link")
                || used.contains("busca dentro") || used.contains("metaTag"));
        postUi(() -> sink.show(used != null
                ? "▶ " + (unverified ? "Método enviado" : "Tocando na TV")
                  + ": " + video.title + " (método " + used + "). "
                  + (unverified
                        ? "Confira na TV se tocou; se não tocar, toque em "
                          + "\"Tentar outro método\". "
                        : "Se a TV pedir confirmação, aperte OK. ")
                  + "Não era esse? Escolha outro na lista de vídeos."
                : "Abri o YouTube na TV, mas não consegui mandar tocar \""
                  + video.title + "\" direto. Toque em \"Tentar outro "
                  + "método\"; se ainda não for, busque na TV: já enviei "
                  + "o texto da busca — escolha o vídeo com as setas + OK.",
                used != null ? OK : MUT));
        if (used == null) {
            postUi(() -> sendTextToTv(lastYtQuery, sink));
        }
    }

    /** Deep link Samsung pelo WebSocket pareado (v1.6, experimental). */
    private boolean sendYouTubeDeepLink(String videoId) {
        try {
            WsClient client = ws;
            if (client == null || !client.isOpen() || !wsPaired) {
                Diag.log("youtube", "deep link sem pareamento ativo");
                return false;
            }
            boolean queued = client.sendText(SamsungProtocol
                    .deepLinkLaunchMessage(TvApps.YOUTUBE_ID, "v=" + videoId));
            Diag.log("youtube", "ed.apps.launch DEEP_LINK v=" + videoId
                    + " enfileirado=" + queued);
            return queued;
        } catch (Throwable e) {
            Diag.logError("youtube", "deep link falhou", e);
            return false;
        }
    }

    /**
     * Automação da busca dentro do YouTube (método 5, experimental):
     * KEY_SEARCH, espera o teclado da TV (imeStart), envia a busca e
     * tenta o primeiro resultado com seta+OK. Roda fora da UI.
     */
    private boolean youtubeUiSearch(String query) {
        try {
            Diag.log("youtube", "automação: KEY_SEARCH dentro do YouTube");
            postUi(() -> sendKey("KEY_SEARCH"));
            if (!waitIme(2500)) {
                Diag.log("youtube", "automação: sem imeStart, tentando "
                        + "menu lateral (esquerda, cima, OK)");
                postUi(() -> sendKey("KEY_LEFT"));
                sleepQuiet(700);
                postUi(() -> sendKey("KEY_UP"));
                sleepQuiet(700);
                postUi(() -> sendKey("KEY_ENTER"));
                if (!waitIme(2500)) {
                    Diag.log("youtube", "automação: teclado da TV não abriu");
                    return false;
                }
            }
            Diag.log("youtube", "automação: teclado aberto, enviando busca");
            WsClient client = ws;
            if (client == null || !client.isOpen() || !wsPaired) return false;
            boolean queued = client.sendText(
                    SamsungProtocol.inputStringMessage(query));
            boolean endQueued = queued && client.sendText(
                    SamsungProtocol.inputEndMessage());
            Diag.log("youtube", "automação: busca enviada=" + queued
                    + " SendInputEnd=" + endQueued);
            sleepQuiet(1500);
            postUi(() -> sendKey("KEY_DOWN"));
            sleepQuiet(700);
            postUi(() -> sendKey("KEY_ENTER"));
            Diag.log("youtube", "automação: seta+OK no primeiro resultado");
            return queued;
        } catch (Throwable e) {
            Diag.logError("youtube", "automação de busca falhou", e);
            return false;
        }
    }

    private boolean waitIme(long timeoutMs) {
        long until = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < until) {
            if (imeOpen) return true;
            sleepQuiet(150);
        }
        return imeOpen;
    }

    private static void sleepQuiet(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }


    private void ytOtherMethod(StatusSink sink) {
        if (ytTargetCast) {
            sink.show("Outro método é só para a TV Samsung. No "
                    + "Chromecast, escolha outro vídeo na lista.", MUT);
            return;
        }
        if (lastYtResults.isEmpty()) {
            sink.show("Nenhum vídeo escolhido ainda. Busque primeiro.", MUT);
            return;
        }
        lastYtMethod = YouTubePlay.nextMethod(lastYtMethod);
        YouTubePlay.VideoResult video = lastYtResults.get(lastYtIndex);
        final String ip = tvIp;
        final int method = lastYtMethod;
        sink.show("Tentando o outro método ("
                + YouTubePlay.methodName(method) + ") para \""
                + video.title + "\"…", MUT);
        new Thread(() -> playYtResult(ip, video, method, sink),
                "youtube-method").start();
    }



    // ------------------------------------------------- Lembretes (v1.5)

    private boolean onRemindersScreen;
    private long remWhenMs;
    private int remAdvanceMin = 10;
    private int remActionIndex;
    private String remDevice = "automatico";
    private long remEditingId = -1;
    private TextView remStatusView;
    private String lastRemStatus = "";
    private int lastRemStatusColor = MUT;

    private static final String[][] REM_ACTIONS = {
            {"Abrir Netflix", "APP", TvApps.NETFLIX_ID, "Netflix"},
            {"Abrir YouTube", "APP", TvApps.YOUTUBE_ID, "YouTube"},
            {"Abrir Prime Video", "APP", TvApps.PRIME_VIDEO_ID, "Prime Video"},
            {"Abrir HBO Max", "APP", TvApps.HBO_MAX_ID, "HBO Max"},
            {"Abrir Disney+", "APP", "3201901017640", "Disney+"},
            {"Abrir Spotify", "APP", "3201606009684", "Spotify"},
            {"Ir para um canal (digite o número abaixo)", "CHANNEL", "", "Canal"},
            {"Assistir no YouTube (digite a busca abaixo)", "YOUTUBE", "", "YouTube"},
    };

    private void setRemStatus(String msg, int color) {
        lastRemStatus = msg;
        lastRemStatusColor = color;
        if (remStatusView != null && onRemindersScreen) {
            remStatusView.setText(msg);
            remStatusView.setTextColor(color);
        }
    }

    private void showRemindersScreen() {
        showRemindersScreen(null, null);
    }

    private void showRemindersScreen(String prefillTitle,
                                     Reminders.Draft draft) {
        currentRenderer = () -> showRemindersScreen(prefillTitle,
                draft);
        onRemindersScreen = true;
        onRemoteScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        onDiagScreen = false;
        if (remWhenMs <= System.currentTimeMillis()) {
            remWhenMs = System.currentTimeMillis() + 60 * 60_000L;
        }
        if (draft != null && draft.whenMs > 0) remWhenMs = draft.whenMs;
        if (draft != null) {
            remAdvanceMin = draft.advanceMin;
            remDevice = draft.device;
        }
        LinearLayout root = column();
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("← Controle", BTN);
        back.setOnClickListener(v -> showRemoteScreen());
        header.addView(back);
        TextView remTitle = text("⏰ Lembretes\n"
                + (tvModel != null ? tvModel : "TV Samsung"),
                16, TXT, true);
        UiKit.ellipsize(remTitle, 2);
        LinearLayout.LayoutParams remTitleLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        remTitleLp.leftMargin = dp(LayoutGrid.SPACE_MD);
        header.addView(remTitle, remTitleLp);
        root.addView(header);

        LinearLayout statusCard = card();
        LinearLayout.LayoutParams slp2 = (LinearLayout.LayoutParams)
                statusCard.getLayoutParams();
        slp2.topMargin = dp(LayoutGrid.SPACE_LG);
        remStatusView = text(lastRemStatus.isEmpty()
                ? "Eu aviso neste celular na hora certa, com botão "
                  + "\"▶ Abrir na TV\". (O app não manda mensagem de "
                  + "WhatsApp sozinho; se quiser, peça também pro Muse "
                  + "no WhatsApp te lembrar.)"
                : lastRemStatus, 14,
                lastRemStatus.isEmpty() ? MUT : lastRemStatusColor, false);
        statusCard.addView(remStatusView);
        root.addView(statusCard);

        LinearLayout form = card();
        form.addView(text(remEditingId > 0
                ? "EDITAR LEMBRETE DE JOGO"
                : "NOVO LEMBRETE DE JOGO", 13, MUT, true));
        EditText titleInput = new EditText(this);
        titleInput.setHint("O que você quer assistir? (ex.: Jogo do Brasil)");
        titleInput.setHintTextColor(MUT);
        titleInput.setTextColor(TXT);
        titleInput.setSingleLine(true);
        if (prefillTitle != null) titleInput.setText(prefillTitle);
        else if (draft != null) titleInput.setText(draft.title);
        form.addView(titleInput);

        Button whenBtn = button("📅 " + Format.reminderWhen(remWhenMs), BTN);
        whenBtn.setOnClickListener(v -> pickReminderWhen(whenBtn));
        Button advanceBtn = button(Format.advanceLabel(remAdvanceMin), BTN);
        advanceBtn.setOnClickListener(v -> {
            int[] options = {0, 5, 10, 15, 30, 60};
            int next = 0;
            for (int option : options) {
                if (option > remAdvanceMin) { next = option; break; }
            }
            remAdvanceMin = next;
            advanceBtn.setText(Format.advanceLabel(remAdvanceMin));
        });
        LinearLayout whenRow = buttonRow(whenBtn, advanceBtn);
        whenRow.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
        form.addView(whenRow);

        if (draft != null) {
            for (int i = 0; i < REM_ACTIONS.length; i++) {
                if (REM_ACTIONS[i][2].equals(draft.actionValue)
                        || REM_ACTIONS[i][3].equals(draft.actionLabel)) {
                    remActionIndex = i;
                    break;
                }
            }
        }
        Button actionBtn = button("▶ " + REM_ACTIONS[remActionIndex][0], BTN);
        actionBtn.setOnClickListener(v -> {
            remActionIndex = (remActionIndex + 1) % REM_ACTIONS.length;
            actionBtn.setText("▶ " + REM_ACTIONS[remActionIndex][0]);
        });
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        aclp.topMargin = dp(LayoutGrid.SPACE_SM);
        actionBtn.setLayoutParams(aclp);
        form.addView(actionBtn);
        Button deviceBtn = button("📺 Aparelho: "
                + Format.reminderDeviceLabel(remDevice), BTN);
        deviceBtn.setOnClickListener(v -> {
            remDevice = "automatico".equals(remDevice) ? "tv"
                    : "tv".equals(remDevice) ? "chromecast"
                    : "automatico";
            deviceBtn.setText("📺 Aparelho: " + Format.reminderDeviceLabel(remDevice));
        });
        LinearLayout.LayoutParams devLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        devLp.topMargin = dp(LayoutGrid.SPACE_SM);
        deviceBtn.setLayoutParams(devLp);
        form.addView(deviceBtn);

        EditText valueInput = new EditText(this);
        valueInput.setHint("Canal (ex.: 12) ou busca do YouTube — "
                + "só se escolheu canal/YouTube acima");
        valueInput.setHintTextColor(MUT);
        valueInput.setTextColor(TXT);
        valueInput.setSingleLine(true);
        form.addView(valueInput);

        Button save = button(remEditingId > 0
                ? "⏰ Salvar alterações" : "⏰ Salvar lembrete",
                OK);
        save.setTextSize(15);
        save.setOnClickListener(v -> saveReminder(
                titleInput.getText().toString(),
                valueInput.getText().toString()));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        svlp.topMargin = dp(LayoutGrid.SPACE_SM);
        save.setLayoutParams(svlp);
        form.addView(save);
        TextView voiceTip = text("Por voz: toque no microfone e fale, por exemplo, "
                + "\"me lembra do jogo amanhã às 21h no Prime Video, "
                + "me avisa 15 minutos antes, no Chromecast\".",
                13, MUT, false);
        voiceTip.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        form.addView(voiceTip);
        root.addView(form);

        LinearLayout listCard = card();
        listCard.addView(text("SEUS LEMBRETES", 13, MUT, true));
        java.util.List<Reminders.Reminder> reminders =
                ReminderScheduler.load(this);
        if (reminders.isEmpty()) {
            listCard.addView(emptyState("Nenhum lembrete ainda. "
                    + "Crie um acima — teste com um daqui a 2 "
                    + "minutos para abrir a Netflix."));
        }
        for (Reminders.Reminder r : reminders) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(LayoutGrid.SPACE_SM), 0, 0);
            TextView label = text(r.describe(), 14, TXT, false);
            UiKit.ellipsize(label, 3);
            UiKit.tabular(label);
            LinearLayout.LayoutParams labelLp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelLp.rightMargin = dp(LayoutGrid.SPACE_SM);
            label.setLayoutParams(labelLp);
            row.addView(label);
            Button edit = button("✏️", BTN);
            edit.setMinWidth(dp(LayoutGrid.TOUCH_MIN_DP));
            edit.setContentDescription("Editar lembrete");
            final Reminders.Reminder toEdit = r;
            edit.setOnClickListener(v -> editReminder(toEdit));
            row.addView(edit);
            Button del = button("🗑️", POWER_BG);
            del.setMinWidth(dp(LayoutGrid.TOUCH_MIN_DP));
            del.setContentDescription("Apagar lembrete");
            LinearLayout.LayoutParams delLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            delLp.leftMargin = dp(LayoutGrid.SPACE_SM);
            del.setLayoutParams(delLp);
            final long rid = r.id;
            del.setOnClickListener(v -> deleteReminder(rid));
            row.addView(del);
            listCard.addView(row);
        }
        root.addView(listCard);
        setScreen(scrollOf(root), "configuracoes",
                "configuracoes:lembretes");
        Diag.log("lembrete", "Bruno abriu a tela de lembretes ("
                + reminders.size() + " salvos)");
    }

    private void pickReminderWhen(Button whenBtn) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(remWhenMs);
        new DatePickerDialog(this, dialogThemeRes(), (view, year, month, day) -> {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.setTimeInMillis(remWhenMs);
            c.set(year, month, day);
            remWhenMs = c.getTimeInMillis();
            new TimePickerDialog(this, dialogThemeRes(), (v2, hour, minute) -> {
                java.util.Calendar c2 = java.util.Calendar.getInstance();
                c2.setTimeInMillis(remWhenMs);
                c2.set(java.util.Calendar.HOUR_OF_DAY, hour);
                c2.set(java.util.Calendar.MINUTE, minute);
                c2.set(java.util.Calendar.SECOND, 0);
                remWhenMs = c2.getTimeInMillis();
                whenBtn.setText("📅 " + Format.reminderWhen(remWhenMs));
            }, c.get(java.util.Calendar.HOUR_OF_DAY),
                    c.get(java.util.Calendar.MINUTE), true).show();
        }, cal.get(java.util.Calendar.YEAR),
                cal.get(java.util.Calendar.MONTH),
                cal.get(java.util.Calendar.DAY_OF_MONTH)).show();
    }

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(
                        android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                    android.Manifest.permission.POST_NOTIFICATIONS}, 42);
        }
    }

    private void editReminder(Reminders.Reminder r) {
        remEditingId = r.id;
        remWhenMs = Math.max(r.whenMs,
                System.currentTimeMillis() + 60_000);
        remAdvanceMin = r.advanceMin;
        remDevice = r.device;
        for (int i = 0; i < REM_ACTIONS.length; i++) {
            if (REM_ACTIONS[i][1].equals(r.actionType.name())
                    && (REM_ACTIONS[i][2].equals(r.actionValue)
                            || REM_ACTIONS[i][3].equals(
                                    r.actionLabel))) {
                remActionIndex = i;
                break;
            }
        }
        setRemStatus("Editando \"" + r.title
                + "\" — ajuste e toque em Salvar alterações.",
                MUT);
        showRemindersScreen(r.title, null);
    }

    private void saveReminder(String title, String value) {
        try {
            String cleanTitle = title == null || title.trim().isEmpty()
                    ? "Programa na TV" : title.trim();
            String[] action = REM_ACTIONS[remActionIndex];
            Reminders.ActionType type =
                    Reminders.ActionType.valueOf(action[1]);
            String actionValue = action[2];
            String actionLabel = action[3];
            String cleanValue = value == null ? "" : value.trim();
            if (type == Reminders.ActionType.CHANNEL) {
                if (!cleanValue.matches("\\d{1,4}")) {
                    setRemStatus("Digite o número do canal no campo abaixo "
                            + "da ação (ex.: 12).", BAD);
                    return;
                }
                actionValue = cleanValue;
                actionLabel = "Canal " + cleanValue;
            } else if (type == Reminders.ActionType.YOUTUBE) {
                if (cleanValue.isEmpty()) cleanValue = cleanTitle;
                actionValue = cleanValue;
                actionLabel = "YouTube: " + cleanValue;
            }
            if (remWhenMs <= System.currentTimeMillis()) {
                setRemStatus("Esse horário já passou. Toque na data/hora "
                        + "e escolha um horário futuro.", BAD);
                return;
            }
            if (remWhenMs - remAdvanceMin * 60_000L
                    <= System.currentTimeMillis()) {
                setRemStatus("A antecedência (" + remAdvanceMin
                        + " min) é maior que o tempo até o jogo. "
                        + "Diminua a antecedência ou escolha um "
                        + "horário mais longe.", BAD);
                return;
            }
            long id = remEditingId > 0 ? remEditingId
                    : System.currentTimeMillis();
            Reminders.Reminder r = new Reminders.Reminder(
                    id, cleanTitle, remWhenMs,
                    remAdvanceMin, type, actionValue, actionLabel,
                    false, remDevice);
            remEditingId = -1;
            createReminder(r, this::setRemStatus);
            showRemindersScreen();
        } catch (Throwable e) {
            Diag.logError("lembrete", "salvar lembrete falhou", e);
            setRemStatus("Não consegui salvar o lembrete ("
                    + WsClient.describe(e) + ").", BAD);
        }
    }

    /** Salva + agenda + pede permissão de notificação se faltar. */
    private void createReminder(Reminders.Reminder r, StatusSink sink) {
        java.util.List<Reminders.Reminder> list =
                ReminderScheduler.load(this);
        list.removeIf(old -> old.id == r.id);
        list.add(r);
        ReminderScheduler.save(this, list);
        boolean exact = ReminderScheduler.schedule(this, r);
        ensureNotificationPermission();
        Diag.log("lembrete", "criado: " + r.describe() + " exato=" + exact);
        sink.show("Lembrete salvo ✓ " + r.describe() + "."
                + (exact ? ""
                        : "\n⚠️ O Android não liberou alarme exato para o "
                          + "app, então o aviso pode atrasar alguns "
                          + "minutos. Para liberar: Configurações → Apps "
                          + "→ " + AppInfo.NAME + " → Alarmes e lembretes."),
                OK);
    }

    private void deleteReminder(long id) {
        ReminderScheduler.cancel(this, id);
        java.util.List<Reminders.Reminder> list =
                ReminderScheduler.load(this);
        list.removeIf(r -> r.id == id);
        ReminderScheduler.save(this, list);
        Diag.log("lembrete", "Bruno apagou o lembrete " + id);
        setRemStatus("Lembrete apagado.", MUT);
        showRemindersScreen();
    }

    private void voiceReminder(String heard, String prefix, StatusSink sink) {
        Reminders.Draft draft = Reminders.parseVoice(
                heard, System.currentTimeMillis());
        Diag.log("lembrete", "voz: título=\"" + draft.title + "\" quando="
                + draft.whenMs + " ação=" + draft.actionLabel);
        if (!draft.complete()) {
            sink.show(prefix + "Entendi o lembrete, mas não a hora. "
                    + "Complete no formulário que abri.", MUT);
            showRemindersScreen(draft.title, draft);
            return;
        }
        int advance = draft.whenMs - System.currentTimeMillis()
                > draft.advanceMin * 60_000L
                ? draft.advanceMin : 0;
        Reminders.Reminder r = new Reminders.Reminder(
                System.currentTimeMillis(), draft.title, draft.whenMs,
                advance, draft.actionType, draft.actionValue,
                draft.actionLabel, false, draft.device);
        createReminder(r, sink);
        showRemindersScreen();
    }


    // ------------------------------------------------------------- Diagnóstico

    private String diagnosticsText() {
        DiagnosticsText.State s = new DiagnosticsText.State();
        s.manufacturer = Build.MANUFACTURER;
        s.model = Build.MODEL;
        s.androidRelease = Build.VERSION.RELEASE;
        s.apiLevel = Build.VERSION.SDK_INT;
        s.tvIp = tvIp;
        s.tvModel = tvModel;
        s.tvMacSaved = tvMac != null;
        s.wsPaired = wsPaired;
        s.wsConnecting = wsConnecting;
        s.tokenSaved = tokenSavedForActiveTv();
        s.tokenSource = lastTokenSource;
        s.clientName = Pairing.CLIENT_NAME;
        s.pairingOutcome = lastPairingOutcome;
        s.tvNowPlaying = TvNowPlaying.diagLine(tvDetection,
                tvPositionSource, tvLastCommand);
        s.devicesSummary = DeviceList.summaryLine(
                deviceRegistry, selectedDeviceId);
        s.castName = castName;
        s.castIp = castIp;
        s.castConnected = castClient != null
                && castClient.isConnected();
        s.tvUnreachable = tvUnreachable;
        s.phoneApps = installedPhoneApps == null ? null
                : installedPhonePackages.keySet().toString();
        s.castSelected = castSelected;
        if (castClient != null && castClient.mediaStatus() != null) {
            CastProtocol.MediaStatus ms = castClient.mediaStatus();
            CastProtocol.ReceiverStatus rst =
                    castClient.receiverStatus();
            s.castMediaSummary = ms.diagSummary(rst == null ? null
                    : rst.displayName);
        }
        s.tvAppsCount = tvApps.size();
        s.tvAppsFullList = tvAppsFullList;
        s.crashReport = App.readCrashReport(this);
        s.logSnapshot = Diag.snapshot();
        return DiagnosticsText.build(s);
    }

    private void showDiagScreen() {
        currentRenderer = this::showDiagScreen;
        final String returnTo = diagReturn;
        onDiagScreen = true;
        onRemoteScreen = false;
        onAppsScreen = false;
        onManageScreen = false;
        LinearLayout root = column();
        root.addView(text("🩺 Diagnóstico", 22, TXT, true));
        TextView sub = text("Se algo falhar, toque em Compartilhar e me envie "
                + "este registro pelo WhatsApp.", 14, MUT, false);
        sub.setPadding(0, dp(2), 0, dp(LayoutGrid.SPACE_LG));
        root.addView(sub);

        LinearLayout actions = card();
        Button share = button("📤 Compartilhar diagnóstico", ACC);
        share.setOnClickListener(v -> shareDiagnostics());
        actions.addView(share);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(LayoutGrid.SPACE_MD), 0, 0);
        Button copy = button("Copiar", BTN);
        copy.setOnClickListener(v -> {
            try {
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    setSensitiveClip("diagnostico-castcontrol",
                            diagnosticsText());
                    toast("Diagnóstico copiado.");
                }
            } catch (Throwable e) {
                Diag.logError("diag", "copiar falhou", e);
                toast("Não consegui copiar.");
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = dp(LayoutGrid.SPACE_MD);
        copy.setLayoutParams(clp);
        row.addView(copy);
        Button clear = button("Limpar registro", BTN);
        clear.setOnClickListener(v -> {
            Diag.clear();
            App.clearCrashReport(this);
            Diag.log("diag", "registro limpo pelo Bruno");
            showDiagScreen();
        });
        clear.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(clear);
        actions.addView(row);
        root.addView(actions);

        LinearLayout logCard = card();
        TextView log = text(diagnosticsText(), 12, TXT, false);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        logCard.addView(log);
        root.addView(logCard);

        Button back = button("← Voltar", BTN);
        back.setOnClickListener(v -> {
            if ("configuracoes".equals(returnTo)) showSettingsScreen();
            else if ("manage".equals(returnTo) && tvIp != null) showManageScreen();
            else if ("apps".equals(returnTo) && tvIp != null) showAppsScreen();
            else if ("remote".equals(returnTo) && tvIp != null) showRemoteScreen();
            else showHomeScreen();
        });
        root.addView(back);
        setScreen(scrollOf(root), "configuracoes", "configuracoes:diagnostico");
    }

    private void shareDiagnostics() {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT,
                "Diagnóstico " + AppInfo.NAME);
            send.putExtra(Intent.EXTRA_TEXT, diagnosticsText());
            startActivity(Intent.createChooser(send, "Enviar diagnóstico"));
        } catch (Throwable e) {
            Diag.logError("diag", "compartilhar falhou", e);
            toast("Não consegui abrir o compartilhamento. Use Copiar e cole no WhatsApp.");
        }
    }

    // ------------------------------------------------------------------ Conexão

    private void disconnectWs() {
        wsGeneration++;
        wsOpened = false;
        wsPaired = false;
        wsConnecting = false;
        cancelWatchdog();
        if (ws != null) {
            try { ws.close(); } catch (Throwable ignored) {}
            ws = null;
        }
    }

    private void cancelWatchdog() {
        if (pairingWatchdog != null) {
            ui.removeCallbacks(pairingWatchdog);
            pairingWatchdog = null;
        }
    }

    private void cancelPendingRetries() {
        if (pendingAutoRetry != null) {
            ui.removeCallbacks(pendingAutoRetry);
            pendingAutoRetry = null;
        }
        cancelWatchdog();
    }

    private void connectWs(boolean manual) {
        connectWs(manual, true);
    }

    /** @param tls true = wss/8002 (normal); false = ws/8001 (reserva). */
    private void connectWs(boolean manual, boolean tls) {
        if (manual) {
            cancelPendingRetries();
            autoRetryAttempt = 0;
            triedPlainFallback = false;
            pairingRetriedWithoutToken = false;
        }
        disconnectWs();
        final int gen = wsGeneration;
        final String ip = tvIp;
        final boolean useTls = tls;
        // v3.3 (auditoria): token guardado NUNCA viaja em
        // texto puro — o caminho reserva ws/8001 só serve
        // para firmware antigo sem pareamento ainda.
        // v3.8.0: token por MAC manda (cada TV tem o seu,
        // mesmo se os IPs trocarem no DHCP); token_<ip> é o
        // legado/espelho.
        final String macAtConnect = tvMac;
        // v3.9.0 (pareamento permanente): nome do cliente
        // FIXO (Pairing.CLIENT_NAME) e token lido por MAC
        // normalizado -> espelho IP -> grafia antiga do MAC,
        // regravado nas chaves que faltarem. Token nunca
        // viaja no caminho reserva sem TLS.
        Pairing.Choice choice = Pairing.choose(null, null, null);
        if (useTls) {
            String macKey = Pairing.macKey(macAtConnect);
            String legacyKey =
                    Pairing.legacyMacKey(macAtConnect);
            String ipKey = Pairing.ipKey(ip);
            choice = Pairing.choose(
                    macKey == null ? null
                            : SecretStore.get(prefs, macKey),
                    ipKey == null ? null
                            : SecretStore.get(prefs, ipKey),
                    legacyKey == null ? null
                            : SecretStore.get(prefs, legacyKey));
            if (choice.hasToken()) {
                for (String key : Pairing.writeKeys(
                        macAtConnect, ip)) {
                    if (!SecretStore.has(prefs, key)) {
                        SecretStore.put(prefs, key,
                                choice.token);
                    }
                }
            }
        }
        final String token = choice.hasToken()
                ? choice.token : null;
        final boolean sentToken = token != null;
        lastTokenSource = choice.sourceLabel();
        String pinKey = "pin_tv_" + (tvMac != null ? tvMac : ip);
        String expectedPin = useTls
                ? prefs.getString(pinKey, null) : null;
        wsConnecting = true;
        updateReconnectBtn();
        setStatus(token == null
                ? "Conectando… se a TV mostrar um pedido de autorização, aceite nele."
                : "Conectando à TV…", MUT);
        Diag.log("ws", "tentativa de conexão em "
                + Format.maskIp(ip) + " via "
                + (useTls ? "wss/8002" : "ws/8001 (reserva)")
                + ", cliente=" + Pairing.CLIENT_NAME
                + ", token guardado=" + sentToken
                + " (fonte: " + lastTokenSource + ")");
        final WsClient[] wsRef = new WsClient[1];
        ws = new WsClient(ip, useTls ? 8002 : 8001, useTls,
                SamsungProtocol.remotePath(token), new WsClient.Listener() {
            @Override public void onOpen() {
                postUi(() -> {
                    if (gen != wsGeneration) return;
                    wsOpened = true;
                    // Handshake feito NÃO é pareamento: só ms.channel.connect
                    // confirma. Antes o app dizia "conectado" cedo demais.
                    setStatus("TV respondeu. Confirmando o pareamento… "
                            + "se aparecer um pedido na tela dela, aceite.", MUT);
                });
            }
            @Override public void onMessage(String text) {
                try {
                    String event = SamsungProtocol.channelEvent(text);
                    Diag.log("ws", "evento da TV: " + event);
                    if (SamsungProtocol.isTouchEvent(event)) {
                        tvTouchEnabled =
                                "ms.remote.touchEnable"
                                        .equals(event);
                        Diag.log("mouse", "TV emitiu " + event
                                + " (touch/mouse "
                                + (tvTouchEnabled
                                        ? "habilitado"
                                        : "desabilitado")
                                + " por ela)");
                    }
                    if ("ms.remote.imeStart".equals(event)) {
                        imeOpen = true;
                        Diag.log("teclado", "TV abriu o teclado (imeStart)");
                    } else if ("ms.remote.imeEnd".equals(event)) {
                        imeOpen = false;
                        Diag.log("teclado", "TV fechou o teclado (imeEnd)");
                    }
                    if ("ed.installedApp.get".equals(event)) {
                        onInstalledAppsMessage(text);
                        return;
                    }
                    if ("ms.channel.connect".equals(event)) {
                        String newToken = SamsungProtocol.channelToken(text);
                        postUi(() -> {
                            if (gen != wsGeneration) return;
                            cancelWatchdog();
                            wsPaired = true;
                            wsConnecting = false;
                            tvUnreachable = false;
                            updateTvUnreachableUi();
                            autoRetryAttempt = 0;
                            pairingRetriedWithoutToken = false;
                            lastPairingOutcome = sentToken
                                    ? "TV aceitou o token guardado"
                                            + " (sem novo pedido"
                                            + " esperado)"
                                    : "pareou agora (pedido aceito"
                                            + " na TV)";
                            if (newToken != null
                                    && !newToken.isEmpty()) {
                                for (String key
                                        : Pairing.writeKeys(
                                                macAtConnect, ip)) {
                                    SecretStore.put(prefs, key,
                                            newToken);
                                }
                                Diag.log("ws", "pareado; token"
                                        + " guardado por MAC+IP"
                                        + " (cliente="
                                        + Pairing.CLIENT_NAME
                                        + ")");
                            } else {
                                Diag.log("ws", "pareado sem"
                                        + " token novo; mantendo o"
                                        + " guardado");
                            }
                            // Pin TOFU: grava a identidade da TV
                            // pareada (v3.3).
                            if (wsRef[0] != null
                                    && wsRef[0].seenPin() != null) {
                                prefs.edit().putString(pinKey,
                                        wsRef[0].seenPin()).apply();
                            }
                            tvIdentified = true;
                            persistTv();
                            updateReconnectBtn();
                            setStatus("Conectado à TV ✓ Pode usar os botões.", OK);
                        });
                    } else if ("ms.channel.unauthorized".equals(event)) {
                        postUi(() -> {
                            if (gen != wsGeneration) return;
                            cancelWatchdog();
                            wsPaired = false;
                            wsConnecting = false;
                            Pairing.UnauthorizedAction action =
                                    Pairing.onUnauthorized(
                                            sentToken,
                                            pairingRetriedWithoutToken);
                            if (action == Pairing
                                    .UnauthorizedAction
                                    .DELETE_AND_REPAIR) {
                                // Token recusado/expirado:
                                // apaga só o DESTA TV e
                                // reconecta uma vez sem token
                                // p/ o novo pedido aparecer
                                // na hora.
                                for (String key
                                        : Pairing.writeKeys(
                                                macAtConnect, ip)) {
                                    SecretStore.remove(prefs,
                                            key);
                                }
                                String legacyKey = Pairing
                                        .legacyMacKey(
                                                macAtConnect);
                                if (legacyKey != null) {
                                    SecretStore.remove(prefs,
                                            legacyKey);
                                }
                                pairingRetriedWithoutToken =
                                        true;
                                lastPairingOutcome = "TV"
                                        + " recusou o token"
                                        + " guardado; pedindo"
                                        + " autorização de novo";
                                Diag.log("ws", "TV recusou o"
                                        + " token guardado;"
                                        + " apagado só desta TV e"
                                        + " repareando uma vez");
                                setStatus("A TV recusou a"
                                        + " autorização guardada."
                                        + " Pedindo de novo: aceite"
                                        + " o pedido na tela dela.",
                                        MUT);
                                connectWs(false, true);
                            } else {
                                lastPairingOutcome = sentToken
                                        ? "TV recusou de novo"
                                                + " (sem repetir o"
                                                + " pedido)"
                                        : "pedido de autorização"
                                                + " negado na TV";
                                Diag.log("ws", "pareamento"
                                        + " recusado sem apagar"
                                        + " token (enviado="
                                        + sentToken + ")");
                                updateReconnectBtn();
                                setStatus("A TV não autorizou."
                                        + " Toque em Reconectar e"
                                        + " aceite o pedido na tela"
                                        + " dela. Se ela pede toda"
                                        + " vez, veja Configurações"
                                        + " → Aparelhos e rede →"
                                        + " Autorização permanente.",
                                        BAD);
                            }
                        });
                    }
                } catch (Throwable e) {
                    Diag.logError("ws", "tratar mensagem da TV falhou", e);
                }
            }
            @Override public void onClosed(String reason) {
                postUi(() -> onConnectionLost(gen, useTls, reason, false));
            }
            @Override public void onError(String message) {
                postUi(() -> onConnectionLost(gen, useTls, message, true));
            }
        }, expectedPin);
        wsRef[0] = ws;
        // Watchdog: pareamento que nunca confirma não fica pendurado.
        pairingWatchdog = () -> {
            if (gen != wsGeneration || wsPaired || destroyed) return;
            Diag.log("ws", "watchdog: pareamento não confirmou em 60s");
            disconnectWs();
            updateReconnectBtn();
            setStatus("A TV não confirmou o pareamento em 1 minuto. Confira se ela "
                    + "está ligada, toque em Reconectar e aceite o pedido na tela dela. "
                    + "Se repetir, me envie o Diagnóstico.", BAD);
        };
        ui.postDelayed(pairingWatchdog, PAIRING_WATCHDOG_MS);
        ws.connectAsync();
    }

    /** Queda/falha de conexão: reserva, reconexão limitada ou mensagem calma. */
    private void onConnectionLost(int gen, boolean wasTls, String detail, boolean isError) {
        if (gen != wsGeneration || destroyed) return;
        cancelWatchdog();
        boolean wasPaired = wsPaired;
        boolean hadOpened = wsOpened;
        wsPaired = false;
        wsOpened = false;
        wsConnecting = false;
        Diag.log("ws", (isError ? "erro" : "fechou") + ": " + detail
                + " (pareado=" + wasPaired + ", handshake=" + hadOpened + ")");

        // Caiu no meio do mapeamento de apps: a sondagem do catálogo é
        // HTTP e não depende deste WebSocket, então ela continua; a
        // reconexão segue a lógica normal abaixo (sem loop novo).
        if (onAppsScreen && appsLoading && appsTimeout != null) {
            cancelAppsTimeout();
            Diag.log("apps", "conexão caiu durante o pedido da lista; "
                    + "indo para o catálogo reserva");
            probeCatalogFallback(appsRequestGen,
                    "a conexão com a TV caiu durante o pedido");
        }

        // Firmware antigo pode não aceitar wss/8002: tenta ws/8001 uma vez.
        if (isError && wasTls && !hadOpened && !wasPaired && !triedPlainFallback
                && (onRemoteScreen || onAppsScreen)) {
            triedPlainFallback = true;
            Diag.log("ws", "tentando caminho reserva ws/8001");
            setStatus("O caminho seguro falhou; tentando o caminho reserva da TV…", MUT);
            connectWs(false, false);
            return;
        }

        // Só reconecta sozinho se já estava funcionando, poucas vezes,
        // com espera crescente. Primeira falha nunca vira loop.
        if ((onRemoteScreen || onAppsScreen) && RetryPolicy.shouldAutoRetry(wasPaired, autoRetryAttempt)) {
            long delay = RetryPolicy.delayForAttempt(autoRetryAttempt);
            int attempt = autoRetryAttempt + 1;
            autoRetryAttempt++;
            wsConnecting = true;
            updateReconnectBtn();
            setStatus("A conexão com a TV caiu. Tentando de novo em "
                    + (delay / 1000) + "s (tentativa " + attempt + " de "
                    + RetryPolicy.MAX_AUTO_RETRIES + ")…", MUT);
            pendingAutoRetry = () -> {
                pendingAutoRetry = null;
                if (!destroyed && (onRemoteScreen || onAppsScreen))
                    connectWs(false, wasTls);
            };
            ui.postDelayed(pendingAutoRetry, delay);
            return;
        }

        if (!wasPaired && !hadOpened) {
            // Nem o caminho seguro nem o reserva responderam
            // (EHOSTUNREACH no teste real): TV desligada/standby.
            tvUnreachable = true;
        }
        updateReconnectBtn();
        updateTvUnreachableUi();
        if (wasPaired) {
            setStatus("Desconectado da TV. Confira se ela continua ligada e no mesmo "
                    + "Wi-Fi, e toque em Reconectar.", BAD);
        } else {
            setStatus(tvUnreachableText()
                    + " (Detalhe técnico: " + detail + ")", BAD);
        }
    }

    /**
     * Comando do controle. Nunca fecha o app: qualquer falha vira status.
     * (Na v1.0 isto escrevia no socket na thread da UI e o Android matava
     * o app com NetworkOnMainThreadException a cada botão.)
     */
    private void sendKey(String key) {
        try {
            vibrate();
            WsClient client = ws;
            if (client == null || !client.isOpen()) {
                Diag.log("tecla", key + " não enviada: sem conexão");
                setStatus(wsConnecting
                        ? "Ainda conectando à TV… aguarde o \"Conectado\" e tente de novo."
                        : "Não estou conectado à TV. Toque em Reconectar.", BAD);
                return;
            }
            if (!wsPaired) {
                Diag.log("tecla", key + " não enviada: pareamento pendente");
                setStatus("Quase lá: aguardando a TV confirmar o pareamento. "
                        + "Se ela mostrar um pedido na tela, aceite.", MUT);
                return;
            }
            boolean queued = client.sendText(SamsungProtocol.keyMessage(key));
            Diag.log("tecla", key + (queued ? " enviada" : " FALHOU ao enfileirar"));
            if (!queued) {
                setStatus("Não consegui enviar o comando. Toque em Reconectar.", BAD);
            }
        } catch (Throwable e) {
            Diag.logError("tecla", "enviar " + key + " falhou", e);
            setStatus("O comando falhou (" + WsClient.describe(e)
                    + "), mas o app continua aberto. Toque em Reconectar.", BAD);
        }
    }

    private void wakeTv() {
        wakeTv(this::setStatus);
    }

    /** Wake-on-LAN de uma TV específica da lista (v3.8.0). */
    private void wakeTv(String mac, String name) {
        wakeTv(this::setHomeStatus, mac, name);
    }

    private void wakeTv(StatusSink sink) {
        wakeTv(sink, tvMac, tvModel);
    }

    private void wakeTv(StatusSink sink, String macWanted,
                        String name) {
        try {
            vibrate();
            if (macWanted == null
                    || !NetUtil.isValidMac(macWanted)) {
                sink.show("Ainda não sei o MAC da TV. Faça a procura de aparelhos com a TV "
                        + "ligada uma vez, que eu aprendo e guardo.", BAD);
                return;
            }
            final String mac = macWanted;
            sink.show("Enviando sinal para ligar "
                    + (name != null ? name : "a TV") + "…", MUT);
            Diag.log("wol", "Bruno pediu Wake-on-LAN para "
                    + (name != null ? name : "TV")
                    + " (MAC mascarado)");
            new Thread(() -> {
                Scanner.NetworkInfo net = Scanner.wifiInfo(this);
                boolean sent = Scanner.wakeOnLan(mac,
                        net != null ? net.ip : null, net != null ? net.prefix : 24);
                postUi(() -> {
                    if (sent) {
                        sink.show("Sinal enviado. Aguarde a TV acordar; "
                                + "reconectando em alguns segundos…", MUT);
                        ui.postDelayed(() -> {
                            if (!destroyed && onRemoteScreen) connectWs(true);
                        }, 6000);
                    } else {
                        sink.show("Não consegui enviar o sinal de ligar. "
                                + "Confira o Wi-Fi e tente de novo.", BAD);
                    }
                });
            }, "wol").start();
        } catch (Throwable e) {
            Diag.logError("wol", "Wake-on-LAN falhou", e);
            sink.show("Não consegui enviar o sinal de ligar (" + WsClient.describe(e)
                    + ").", BAD);
        }
    }

    /** Botões físicos de volume do celular viram volume da TV nesta tela. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        try {
            if (onRemoteScreen && event.getAction() == KeyEvent.ACTION_DOWN) {
                int code = event.getKeyCode();
                if (code == KeyEvent.KEYCODE_VOLUME_UP
                        || code == KeyEvent.KEYCODE_VOLUME_DOWN
                        || code == KeyEvent.KEYCODE_VOLUME_MUTE) {
                    long now = System.currentTimeMillis();
                    if (now - lastVolumeKeyAt >= 100) { // segurar não vira metralhadora
                        lastVolumeKeyAt = now;
                        sendKey(code == KeyEvent.KEYCODE_VOLUME_UP ? "KEY_VOLUP"
                                : code == KeyEvent.KEYCODE_VOLUME_DOWN ? "KEY_VOLDOWN"
                                : "KEY_MUTE");
                    }
                    return true;
                }
            }
        } catch (Throwable e) {
            Diag.logError("ui", "tecla de volume falhou", e);
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        if (onDiagScreen) {
            if ("manage".equals(diagReturn) && tvIp != null) showManageScreen();
            else if ("apps".equals(diagReturn) && tvIp != null) showAppsScreen();
            else if (tvIp != null && ws != null) showRemoteScreen();
            else showHomeScreen();
        } else if (onManageScreen) {
            showAppsScreen();
        } else if (onRemindersScreen) {
            showAssistirScreen();
        } else if (!"inicio".equals(currentSection)) {
            showHomeScreen();
        } else {
            super.onBackPressed();
        }
    }
}
