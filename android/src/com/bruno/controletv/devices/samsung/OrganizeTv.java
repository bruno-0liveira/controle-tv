package com.bruno.controletv.devices.samsung;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * "Organizar minha TV" (v3.9.0): limpar a televisão e
 * instalar só o que o Bruno usa, direto do celular —
 * dentro dos limites oficiais do Tizen, sem promessa falsa:
 *
 * - NÃO existe API de desinstalação de terceiros no Tizen.
 *   Aplicativo baixado só sai pela interface da TV (Apps →
 *   segurar OK → Excluir); o CastControl guia passo a passo
 *   com as teclas remotas e confirma por sondagem se sumiu.
 * - Aplicativo pré-instalado NÃO pode ser removido. O que
 *   dá é tirar o atalho da tela inicial (Home) da TV, se o
 *   modelo permitir — o aplicativo continua instalado.
 * - Instalar abre a página do aplicativo na loja Samsung
 *   (PUT já usado no projeto); confirmar "Instalar" é na
 *   TV e pode exigir conta Samsung logada nela. A fila
 *   guia um por um e confirma por sondagem.
 *
 * Lógica pura, testável na JVM: marcas (uso/remover/
 * ocultar) persistidas, plano de ações, fila guiada com
 * estados, decisão do polling (sumiu/apareceu/timeout) e
 * textos-guia em pt-BR.
 */
public final class OrganizeTv {
    private OrganizeTv() {}

    public static final String KEY_FAVORITES =
            "organize_favorites";
    public static final String KEY_REMOVE = "organize_remove";
    public static final String KEY_HIDDEN = "organize_hidden";
    public static final String KEY_SHOW_ALL =
            "organize_show_all";

    /** Marca do usuário para um aplicativo. */
    public enum Mark { NONE, FAVORITE, REMOVE, HIDE }

    /** Ação planejada para um aplicativo. */
    public enum Action {
        NONE,
        /** Baixado: exclusão guiada na interface da TV. */
        UNINSTALL_GUIDED,
        /** Pré-instalado provável: só tirar atalho da Home. */
        REMOVE_SHORTCUT,
        /** Favorito que falta: instalação guiada pela loja. */
        INSTALL_GUIDED
    }

    public enum ItemState {
        PENDING, ACTIVE, DONE, FAILED, SKIPPED
    }

    /**
     * Pré-instalados prováveis (aviso, não certeza: varia
     * por modelo/região/ano). Netflix/YouTube/Prime/HBO
     * confirmados na BU8000 do Bruno; os demais são os que a
     * Samsung costuma trazer de fábrica.
     */
    private static final String[] LIKELY_PREINSTALLED = {
            "netflix", "youtube", "prime video", "hbo max",
            "samsung tv plus", "internet (navegador)",
            "smartthings", "gallery", "disney+", "apple tv",
            "spotify", "globoplay"
    };

    public static boolean likelyPreinstalled(String appName) {
        if (appName == null) return false;
        String n = TvApps.normalize(appName);
        for (String known : LIKELY_PREINSTALLED) {
            if (n.equals(TvApps.normalize(known))) return true;
        }
        return false;
    }

    /** Aviso honesto sobre pré-instalado (sem afirmar certeza). */
    public static String preinstalledWarning(String appName) {
        return "O " + appName + " provavelmente já veio na TV"
                + " (pré-instalado). A Samsung não permite"
                + " desinstalar aplicativo de fábrica — nem por"
                + " comando de fora, nem no menu dela; por isso"
                + " a opção Excluir pode nem aparecer. O que dá"
                + " para fazer é tirar o atalho dele da tela"
                + " inicial da TV (ele continua instalado, só"
                + " sai da Home), limpar o cache dele no"
                + " gerenciamento de armazenamento quando a"
                + " TV oferece, e ocultá-lo aqui no"
                + " CastControl.";
    }

    // ------------------------------------------------- marcas

    /** Conjuntos de appIds marcados (persistidos em texto). */
    public static final class Marks {
        public final Set<String> favorites =
                new LinkedHashSet<>();
        public final Set<String> remove = new LinkedHashSet<>();
        public final Set<String> hidden = new LinkedHashSet<>();

        public Mark markOf(String appId) {
            if (appId == null) return Mark.NONE;
            if (favorites.contains(appId)) return Mark.FAVORITE;
            if (remove.contains(appId)) return Mark.REMOVE;
            if (hidden.contains(appId)) return Mark.HIDE;
            return Mark.NONE;
        }

        /** Uma marca por aplicativo (trocar limpa as outras). */
        public void setMark(String appId, Mark mark) {
            if (appId == null) return;
            favorites.remove(appId);
            remove.remove(appId);
            hidden.remove(appId);
            if (mark == Mark.FAVORITE) favorites.add(appId);
            else if (mark == Mark.REMOVE) remove.add(appId);
            else if (mark == Mark.HIDE) hidden.add(appId);
        }
    }

    public static String encodeIds(Set<String> ids) {
        if (ids == null || ids.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String id : ids) {
            if (id == null || id.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id.trim());
        }
        return sb.toString();
    }

    public static Set<String> decodeIds(String stored) {
        Set<String> out = new LinkedHashSet<>();
        if (stored == null) return out;
        for (String part : stored.split(",")) {
            String id = part.trim();
            if (!id.isEmpty()) out.add(id);
        }
        return out;
    }

    /**
     * Grade de aplicativos mostra só favoritos por padrão
     * (quando há favoritos marcados e "mostrar todos"
     * desligado); ocultos somem da grade, mas voltam pelo
     * interruptor — nada fica escondido sem caminho de volta.
     */
    public static boolean showInGrid(String appId, Marks marks,
                                     boolean showAll) {
        if (showAll || marks == null) return true;
        if (appId != null && marks.hidden.contains(appId)) {
            return false;
        }
        return marks.favorites.isEmpty()
                || (appId != null
                        && marks.favorites.contains(appId));
    }

    // -------------------------------------------------- plano

    /** Um aplicativo candidato à organização. */
    public static final class Candidate {
        public final String name;
        public final String appId;
        /** true instalado confirmado; false não detectado. */
        public final boolean installed;

        public Candidate(String name, String appId,
                         boolean installed) {
            this.name = name;
            this.appId = appId;
            this.installed = installed;
        }
    }

    /**
     * Ação para um candidato marcado:
     * remover+instalado+baixado → exclusão guiada;
     * remover/ocultar+pré-instalado provável → atalho;
     * favorito que falta → instalar; resto → nada.
     */
    public static Action planFor(Candidate candidate,
                                 Mark mark) {
        if (candidate == null || mark == null) return Action.NONE;
        boolean preinstalled =
                likelyPreinstalled(candidate.name);
        switch (mark) {
            case REMOVE:
                if (!candidate.installed) return Action.NONE;
                return preinstalled
                        ? Action.REMOVE_SHORTCUT
                        : Action.UNINSTALL_GUIDED;
            case HIDE:
                return candidate.installed && preinstalled
                        ? Action.REMOVE_SHORTCUT : Action.NONE;
            case FAVORITE:
                return candidate.installed
                        ? Action.NONE : Action.INSTALL_GUIDED;
            default:
                return Action.NONE;
        }
    }

    // --------------------------------------------------- fila

    public static final class Item {
        public final Candidate candidate;
        public final Action action;
        public ItemState state = ItemState.PENDING;
        public String resultNote = "";

        Item(Candidate candidate, Action action) {
            this.candidate = candidate;
            this.action = action;
        }
    }

    /**
     * Fila guiada: um item por vez, na ordem remover →
     * atalhos → instalar. Pular/cancelar nunca trava o resto.
     */
    public static final class Queue {
        public final List<Item> items = new ArrayList<>();
        private int activeIndex = -1;

        public static Queue build(List<Candidate> candidates,
                                  Marks marks) {
            Queue queue = new Queue();
            if (candidates == null || marks == null) {
                return queue;
            }
            Action[] order = {Action.UNINSTALL_GUIDED,
                    Action.REMOVE_SHORTCUT,
                    Action.INSTALL_GUIDED};
            for (Action action : order) {
                for (Candidate c : candidates) {
                    if (planFor(c, marks.markOf(c.appId))
                            == action) {
                        queue.items.add(new Item(c, action));
                    }
                }
            }
            return queue;
        }

        public Item active() {
            return activeIndex >= 0
                    && activeIndex < items.size()
                    ? items.get(activeIndex) : null;
        }

        /** Avança para o próximo pendente; null = terminou. */
        public Item next() {
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).state == ItemState.PENDING) {
                    items.get(i).state = ItemState.ACTIVE;
                    activeIndex = i;
                    return items.get(i);
                }
            }
            activeIndex = -1;
            return null;
        }

        public void finishActive(ItemState state, String note) {
            Item item = active();
            if (item == null) return;
            item.state = state;
            item.resultNote = note == null ? "" : note;
            activeIndex = -1;
        }

        public boolean isEmpty() { return items.isEmpty(); }

        public int count(ItemState state) {
            int n = 0;
            for (Item item : items) {
                if (item.state == state) n++;
            }
            return n;
        }

        public String summary() {
            if (items.isEmpty()) {
                return "Nada para organizar: marque o que você"
                        + " usa (★), o que quer remover e o que"
                        + " quer ocultar, e toque em Começar.";
            }
            return "Organização: " + count(ItemState.DONE)
                    + " concluído(s), "
                    + count(ItemState.FAILED) + " não"
                    + " confirmado(s), "
                    + count(ItemState.SKIPPED) + " pulado(s), "
                    + count(ItemState.PENDING) + " aguardando"
                    + (active() != null
                            ? ", agora: "
                                    + active().candidate.name
                            : "")
                    + ".";
        }
    }

    // --------------------------------------- polling de status

    /** Decisão da sondagem de um appId. */
    public enum PollDecision {
        /** Desinstalou: TV responde 404 p/ o appId. */
        GONE,
        /** Instalou: TV responde 200 p/ o appId. */
        PRESENT,
        /** Ainda não mudou; continuar sondando. */
        WAITING,
        /** Tempo esgotado sem mudança confirmada. */
        TIMEOUT
    }

    /**
     * Sondagem pós-exclusão: 404 = sumiu (sucesso); 200 =
     * ainda instalado; sem resposta (-1) = não dá para saber
     * ainda. Timeout honesto em vez de loop infinito.
     */
    public static PollDecision decideUninstall(int httpCode,
                                               long elapsedMs,
                                               long timeoutMs) {
        if (httpCode == 404) return PollDecision.GONE;
        if (elapsedMs >= timeoutMs) return PollDecision.TIMEOUT;
        return PollDecision.WAITING;
    }

    /** Sondagem pós-instalação: 200 = apareceu. */
    public static PollDecision decideInstall(int httpCode,
                                             long elapsedMs,
                                             long timeoutMs) {
        if (httpCode == 200) return PollDecision.PRESENT;
        if (elapsedMs >= timeoutMs) return PollDecision.TIMEOUT;
        return PollDecision.WAITING;
    }

    public static String uninstallTimeoutText(String appName) {
        return "O " + appName + " ainda aparece instalado —"
                + " verifique se você confirmou o Excluir na TV"
                + " (e se a opção Excluir apareceu; se não"
                + " apareceu, ele provavelmente veio de fábrica"
                + " e a Samsung não deixa remover). Toque em"
                + " Verificar de novo ou Pular.";
    }

    public static String installTimeoutText(String appName) {
        return "Ainda não confirmei o " + appName
                + " instalado. Veja na TV se a página da loja"
                + " está aberta e confirme Instalar + OK"
                + " (pode pedir login da conta Samsung)."
                + " Toque em Verificar de novo ou Pular.";
    }

    // -------------------------------------------------- guias

    public static String guideFor(Item item) {
        if (item == null) return "";
        String name = item.candidate.name;
        switch (item.action) {
            case UNINSTALL_GUIDED:
                return "Excluir o " + name + " (baixado) pelo"
                        + " gerenciamento de armazenamento —"
                        + " caminho confirmado na BU8000:\n"
                        + "1. Na TV: Configurações → Suporte"
                        + " (ou Geral) → Gerenciamento de"
                        + " dispositivo → Gerenciar"
                        + " armazenamento (nomes variam por"
                        + " modelo). Use as setas/mouse daqui"
                        + " p/ navegar.\n"
                        + "2. Na lista de aplicativos, vá até o "
                        + name + " e aperte OK.\n"
                        + "3. Escolha Excluir/Desinstalar e"
                        + " confirme. (Alternativa: tela Apps,"
                        + " segurar OK sobre o app → Excluir.)\n"
                        + "4. Toque em \"Já confirmei —"
                        + " verificar\": eu confiro na TV se o"
                        + " " + name + " sumiu de verdade.";
            case REMOVE_SHORTCUT:
                return preinstalledWarning(name) + "\n\n"
                        + "Tirar o atalho da Home da TV:\n"
                        + "1. Toque em \"Abrir Início na TV\""
                        + " abaixo.\n"
                        + "2. Com as setas, vá até o atalho do "
                        + name + " na fileira de aplicativos.\n"
                        + "3. Toque em \"Segurar OK\" e escolha"
                        + " Remover/Excluir da tela inicial"
                        + " (o nome varia por modelo; em alguns"
                        + " é Editar → Remover).\n"
                        + "4. Confirme. Ele sai da Home, mas"
                        + " continua instalado — e some da grade"
                        + " aqui do CastControl (dá para voltar"
                        + " em Mostrar todos).";
            case INSTALL_GUIDED:
                return "Instalar o " + name + ":\n"
                        + "1. Toque em \"Abrir página na loja\""
                        + " abaixo — a página do " + name
                        + " abre na TV.\n"
                        + "2. Com as setas aqui do celular,"
                        + " selecione Instalar na tela da TV e"
                        + " aperte OK (pode pedir login da conta"
                        + " Samsung na TV).\n"
                        + "3. Toque em \"Já confirmei —"
                        + " verificar\": eu confiro se o " + name
                        + " apareceu instalado e avanço para o"
                        + " próximo da fila."
                        + ("Jellyfin".equals(name)
                                ? "\n\nJellyfin: a TV é só o"
                                        + " cliente — precisa de um"
                                        + " servidor Jellyfin"
                                        + " rodando em outro"
                                        + " aparelho da rede"
                                        + " (computador/NAS/"
                                        + "servidor). Depois de"
                                        + " instalar, abra o"
                                        + " Jellyfin na TV e digite"
                                        + " o endereço do servidor:"
                                        + " http://IP-do-servidor"
                                        + ":8096 (login é lá na TV;"
                                        + " o CastControl não pede"
                                        + " sua senha). Se a loja"
                                        + " responder que não"
                                        + " encontrou, ele pode não"
                                        + " estar disponível na sua"
                                        + " região/modelo: busque"
                                        + " \"Jellyfin\" manualmente"
                                        + " na loja da TV."
                                : "");
            default:
                return "";
        }
    }

    /** Rótulo curto da ação p/ lista/resumo/diagnóstico. */
    public static String actionLabel(Action action) {
        switch (action) {
            case UNINSTALL_GUIDED: return "remover (guiado)";
            case REMOVE_SHORTCUT: return "tirar atalho da Home";
            case INSTALL_GUIDED: return "instalar (guiado)";
            default: return "nada";
        }
    }

    public static String markLabel(Mark mark) {
        switch (mark) {
            case FAVORITE: return "★ uso";
            case REMOVE: return "remover";
            case HIDE: return "ocultar";
            default: return "sem marca";
        }
    }

    /** Linha de diagnóstico do fluxo (sem token/IP). */
    public static String diagLine(String event, Item item) {
        return "organizar TV: " + event
                + (item == null ? ""
                        : " · " + item.candidate.name
                                + " (" + actionLabel(item.action)
                                + ") estado="
                                + item.state.name()
                                        .toLowerCase(Locale.ROOT));
    }
}
