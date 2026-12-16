package com.bruno.controletv.devices.samsung;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * "Otimizar TV" (v3.9.0): deixar a Samsung limpa e ágil
 * guiando pelo celular — com honestidade sobre o limite:
 * a API local NÃO altera configurações da TV (imagem,
 * energia, anúncios, atualização). O CastControl faz direto
 * o que dá (fechar aplicativos abertos não usados, abrir a
 * tela certa na TV por tecla remota, conferir aplicativos
 * por sondagem) e guia o resto passo a passo na tela da TV,
 * com as teclas remotas aqui do celular.
 *
 * Sem root, sem modo serviço, sem códigos secretos, sem
 * alterar imagem/energia automaticamente. Caminhos de menu
 * são os típicos da BU8000 (Tizen 6.5) e variam por
 * modelo/firmware — o texto avisa.
 *
 * Lógica pura, testável na JVM: itens, progresso
 * persistido (feito/pulado), próximo pendente e resumo.
 */
public final class OptimizeTv {
    private OptimizeTv() {}

    public static final String KEY_DONE = "optimize_done";
    public static final String KEY_SKIPPED =
            "optimize_skipped";

    public static final class Item {
        public final String id;
        public final String title;
        /** Caminho de menu típico na TV (pode variar). */
        public final String menuPath;
        /** Tecla que abre a tela certa, ou null. */
        public final String routeKey;
        public final String routeLabel;
        public final String note;

        Item(String id, String title, String menuPath,
             String routeKey, String routeLabel, String note) {
            this.id = id;
            this.title = title;
            this.menuPath = menuPath;
            this.routeKey = routeKey;
            this.routeLabel = routeLabel;
            this.note = note;
        }
    }

    public static List<Item> items() {
        List<Item> items = new ArrayList<>();
        items.add(new Item("fechar-apps",
                "Fechar aplicativos abertos que não usa",
                "Direto daqui: botão \"Fechar abertos que não"
                        + " uso\" no Organizar minha TV",
                null, null,
                "Aplicativo aberto em segundo plano consome"
                        + " memória. O CastControl fecha os que"
                        + " não são favoritos nem o que está"
                        + " tocando, pela API oficial."));
        items.add(new Item("atualizar-software",
                "Atualizar o software da TV",
                "Configurações → Suporte → Atualização de"
                        + " software → Atualizar agora",
                "KEY_MENU", "Abrir Menu/Configurações na TV",
                "Firmware novo corrige travamentos. Se disser"
                        + " que já está atualizado, marque feito."));
        items.add(new Item("smart-hub-automatico",
                "Desativar abertura automática ao ligar",
                "Configurações → Geral → Recursos inteligentes"
                        + " → Executar Smart Hub automaticamente"
                        + " (desligar) e/ou \"Continuar aplicativos"
                        + " ao ligar\"",
                "KEY_MENU", "Abrir Menu/Configurações na TV",
                "A TV liga direto no último canal/entrada, sem"
                        + " abrir aplicativo sozinha."));
        items.add(new Item("atalhos-home",
                "Remover atalhos desnecessários da Home",
                "Tela inicial → fileira de aplicativos →"
                        + " segurar OK no atalho → Remover"
                        + " (guiado no Organizar minha TV)",
                "KEY_HOME", "Abrir Início na TV",
                "Pré-instalado não desinstala, mas o atalho sai"
                        + " da Home e a tela inicial fica leve."));
        items.add(new Item("recomendacoes-anuncios",
                "Desativar recomendações/anúncios da Home",
                "Configurações → Geral → Recursos inteligentes"
                        + " / Privacidade → desativar conteúdo"
                        + " patrocinado e recomendações, se houver"
                        + " a opção no seu modelo",
                "KEY_MENU", "Abrir Menu/Configurações na TV",
                "Nem todo modelo/região oferece desligar;"
                        + " se não houver a opção, pule o item."));
        items.add(new Item("modo-imagem",
                "Modo de imagem adequado",
                "Configurações → Imagem → Modo de imagem →"
                        + " Filme ou Standard (evitar Dinâmico se"
                        + " achar a imagem artificial)",
                "KEY_TOOLS", "Abrir Opções/Ferramentas na TV",
                "Só orientação: o CastControl não altera a"
                        + " imagem por você. Escolha o que seus"
                        + " olhos preferirem."));
        items.add(new Item("economia-energia",
                "Economia de energia/sensor que escurece",
                "Configurações → Geral → Solução Eco →"
                        + " desativar sensor de luz/detecção de"
                        + " movimento se a tela escurece sozinha",
                "KEY_MENU", "Abrir Menu/Configurações na TV",
                "Só orientação: nada é alterado"
                        + " automaticamente."));
        items.add(new Item("cache-apps",
                "Limpar cache de aplicativos baixados",
                "Configurações → Suporte → Cuidados com o"
                        + " dispositivo (ou Gerenciar"
                        + " armazenamento) → limpar cache, se a"
                        + " TV oferecer",
                "KEY_MENU", "Abrir Menu/Configurações na TV",
                "Só onde a TV oferece; aplicativo"
                        + " pré-instalado continua instalado."));
        items.add(new Item("reiniciar",
                "Reiniciar a TV se estiver travada (dica)",
                "Segurar o botão Power do controle físico por"
                        + " ~5 segundos até a TV reiniciar"
                        + " (não é desligar na tomada)",
                null, null,
                "Dica para travamento; não precisa fazer se a"
                        + " TV está respondendo bem — pode pular."));
        return items;
    }

    /** Progresso persistido: feitos e pulados por id. */
    public static final class Progress {
        public final Set<String> done = new LinkedHashSet<>();
        public final Set<String> skipped =
                new LinkedHashSet<>();

        public void markDone(String id) {
            if (id == null) return;
            skipped.remove(id);
            done.add(id);
        }

        public void markSkipped(String id) {
            if (id == null) return;
            done.remove(id);
            skipped.add(id);
        }

        public boolean isDone(String id) {
            return done.contains(id);
        }

        public boolean isSkipped(String id) {
            return skipped.contains(id);
        }

        public boolean isResolved(String id) {
            return isDone(id) || isSkipped(id);
        }
    }

    public static Item nextPending(List<Item> items,
                                   Progress progress) {
        if (items == null || progress == null) return null;
        for (Item item : items) {
            if (!progress.isResolved(item.id)) return item;
        }
        return null;
    }

    public static String summary(List<Item> items,
                                 Progress progress) {
        int total = items == null ? 0 : items.size();
        int done = 0;
        int skipped = 0;
        if (items != null && progress != null) {
            for (Item item : items) {
                if (progress.isDone(item.id)) done++;
                else if (progress.isSkipped(item.id)) skipped++;
            }
        }
        int pending = total - done - skipped;
        if (pending <= 0 && total > 0) {
            return "Otimização concluída: " + done
                    + " item(ns) feito(s), " + skipped
                    + " pulado(s). A TV deve estar mais limpa"
                    + " e ágil; o progresso fica guardado para"
                    + " rever quando quiser.";
        }
        return "Otimizar TV: " + done + " feito(s), "
                + skipped + " pulado(s), " + pending
                + " pendente(s) de " + total
                + ". Dá para parar e retomar depois — o"
                + " progresso fica guardado.";
    }

    public static final String LIMITS_TEXT =
            "O CastControl não altera configurações da TV por"
            + " comando (a Samsung não expõe isso): ele abre a"
            + " tela certa na TV, empresta as teclas remotas"
            + " aqui do celular e guia cada item. Os caminhos"
            + " de menu são os típicos da BU8000 (Tizen 6.5) e"
            + " podem variar por modelo/firmware.";
}
