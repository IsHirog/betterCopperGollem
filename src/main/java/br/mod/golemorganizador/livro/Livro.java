package br.mod.golemorganizador.livro;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.List;

/**
 * Livro de ajuda em portugues, com indice clicavel e rodape "voltar ao indice" em cada pagina.
 * Entregue no primeiro login e por /golemorganizador livro.
 */
public final class Livro {
    // numeros das paginas (comecam em 1) - o indice aponta para eles
    private static final int P_INDICE = 2;
    private static final int P_FUNCIONA = 3;
    private static final int P_CATEGORIAS = 4;
    private static final int P_CONTEXTO = 5;
    private static final int P_MOLDURAS = 6;
    private static final int P_DIVERSOS = 8;
    private static final int P_OVERFLOW = 9;
    private static final int P_ORDEM = 10;
    private static final int P_COLMEIA = 12;
    private static final int P_DEPURACAO = 13;
    private static final int P_COMANDOS = 14;
    private static final int P_CRIAR = 15;
    private static final int P_AJUSTES = 16;
    private static final int P_PROBLEMAS = 17;

    private static MutableComponent link(String texto, int pagina) {
        return Component.literal(texto).withStyle(Style.EMPTY
                .withColor(ChatFormatting.DARK_BLUE)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent.ChangePage(pagina)));
    }

    private static MutableComponent titulo(String texto) {
        return Component.literal(texto).withStyle(ChatFormatting.DARK_GREEN, ChatFormatting.BOLD);
    }

    /** Pagina padrao: titulo, texto e rodape para voltar ao indice. */
    private static Component pagina(String titulo, String corpo) {
        return Component.empty()
                .append(titulo(titulo))
                .append(Component.literal("\n\n" + corpo + "\n\n"))
                .append(link("◂ índice", P_INDICE));
    }

    private static List<Component> paginas() {
        List<Component> p = new ArrayList<>();

        // 1 - capa
        p.add(Component.empty()
                .append(titulo("GOLEM\nORGANIZADOR"))
                .append(Component.literal("\n\nO golem de cobre que lê os baús, entende o assunto de cada um e guarda cada coisa no lugar certo.\n\n"))
                .append(Component.literal("Nunca mais item preso na mão.\n\n").withStyle(ChatFormatting.DARK_GRAY))
                .append(link("abrir o índice ▸", P_INDICE)));

        // 2 - indice
        p.add(Component.empty()
                .append(titulo("Índice\n\n"))
                .append(link("Como funciona", P_FUNCIONA)).append("\n")
                .append(link("Categorias", P_CATEGORIAS)).append("\n")
                .append(link("Contexto do baú", P_CONTEXTO)).append("\n")
                .append(link("Molduras", P_MOLDURAS)).append("\n")
                .append(link("Baú diversos", P_DIVERSOS)).append("\n")
                .append(link("Overflow", P_OVERFLOW)).append("\n")
                .append(link("Ordem de decisão", P_ORDEM)).append("\n")
                .append(link("Vários golens", P_COLMEIA)).append("\n")
                .append(link("Depuração", P_DEPURACAO)).append("\n")
                .append(link("Comandos", P_COMANDOS)).append("\n")
                .append(link("Criar categorias", P_CRIAR)).append("\n")
                .append(link("Ajustes", P_AJUSTES)).append("\n")
                .append(link("Problemas comuns", P_PROBLEMAS)));

        // 3
        p.add(pagina("Como funciona",
                "1. Pega itens no baú de cobre (junta pilhas do mesmo item até encher a carga).\n"
                        + "2. Olha os baús ao redor.\n"
                        + "3. Escolhe o melhor pela ordem do capítulo 'Ordem de decisão'.\n"
                        + "4. Guarda lá.\n\n"
                        + "Nunca fica com item preso na mão."));

        // 4
        p.add(pagina("Categorias",
                "Cada item pertence a categorias: orgânico, minérios, redstone, comida, ferramentas, construção, farm, drops de mobs, poções, decoração e transporte.\n\n"
                        + "São tags de data pack: você pode criar as suas."));

        // 5
        p.add(pagina("Contexto do baú",
                "O golem soma o que já está dentro do baú.\n\n"
                        + "Grama e folhas dentro = baú orgânico: toras, mudas, gravetos e folhas secas também entram lá.\n\n"
                        + "Quanto maior a fatia de um assunto, mais o baú \"é\" daquele assunto."));

        // 6
        p.add(pagina("Molduras (1/2)",
                "Pendure uma moldura no baú e ponha um item dentro: o baú vira dedicado àquele assunto.\n\n"
                        + "Ex.: moldura com diamante = baú de minérios. Qualquer minério entra, mesmo os que ele nunca viu."));

        // 7
        p.add(pagina("Molduras (2/2)",
                "• Vale em qualquer lado do baú\n"
                        + "• Baú duplo: vale a moldura das duas metades\n"
                        + "• Várias molduras = vários assuntos\n"
                        + "• Baú com moldura só recebe o que combina com ela"));

        // 8
        p.add(pagina("Baú diversos",
                "Moldura com um baú (ou barril) dentro marca o baú como diversos: ele recebe o que ninguém mais quis.\n\n"
                        + "Item sem categoria vai para o diversos antes de gastar um baú vazio."));

        // 9
        p.add(pagina("Overflow",
                "Agache e clique no golem com redstone (dá para marcar vários). Depois clique com redstone num baú ou barril em até 30 s.\n\n"
                        + "O que não couber em lugar nenhum vai para lá."));

        // 10
        p.add(pagina("Ordem (1/2)",
                "1. Baú com moldura que combina\n"
                        + "2. Baú sem moldura que já tem o mesmo item\n"
                        + "3. Baú do mesmo assunto\n"
                        + "4. Baú com itens parecidos (mesmo tipo: escadas de qualquer madeira, lã de qualquer cor)"));

        // 11
        p.add(pagina("Ordem (2/2)",
                "5. Item com categoria: baú vazio, depois diversos. Item sem categoria: diversos, depois vazio\n"
                        + "6. Overflow\n"
                        + "7. Volta ao baú de cobre (e ninguém tenta de novo por 60 s)\n\n"
                        + "Baú cheio ou reservado cai para o próximo."));

        // 12
        p.add(pagina("Vários golens",
                "Os golens da dimensão compartilham o que sabem dos baús.\n\n"
                        + "Antes de ir, cada um reserva espaço no baú: ninguém lota o mesmo baú ao mesmo tempo, e o baú certo continua sendo o certo para todos.\n\n"
                        + "Vários golens podem esvaziar o mesmo baú de cobre."));

        // 13
        p.add(pagina("Depuração",
                "Agache + graveto num baú: assunto, molduras, espaço e reservas.\n\n"
                        + "Agache + graveto num golem: o que ele faz e por que escolheu o último destino.\n\n"
                        + "/golemorganizador testar: segure um item e veja a nota de cada baú."));

        // 14
        p.add(pagina("Comandos",
                "/golemorganizador\n"
                        + " livro\n testar\n categorias\n colmeia\n kit (criativo)\n estacao (criativo)\n\n"
                        + "A estação constrói uma central pronta para você estudar e copiar."));

        // 15
        p.add(pagina("Criar categorias",
                "Uma categoria é uma tag de itens:\n"
                        + "data/golemorganizador/tags/item/categoria/NOME.json\n\n"
                        + "Coloque num data pack e use /reload. Confira com /golemorganizador categorias. Não precisa mexer no mod."));

        // 16
        p.add(pagina("Ajustes",
                "Arquivo golemorganizador-*.toml (pasta config ou serverconfig do mundo).\n\n"
                        + "Alcance, velocidade, vida, tempo no baú, modo estrito, pesos, semelhança e depuração no log.\n\n"
                        + "Velocidade e vida valem só para golens novos."));

        // 17
        p.add(pagina("Problemas comuns",
                "• Golem parado: há item no baú de cobre? Os baús estão ao alcance?\n"
                        + "• Item no baú errado: veja assunto e molduras com o graveto\n"
                        + "• Item voltou ao cobre: nada serviu; crie um baú diversos"));

        return p;
    }

    public static ItemStack criar() {
        ItemStack livro = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> paginas = new ArrayList<>();
        for (Component c : paginas()) {
            paginas.add(Filterable.<Component>passThrough(c));
        }
        livro.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Guia do Golem Organizador"),
                "Golem Organizador", 0, paginas, true));
        return livro;
    }

    /** Entrega qualquer item ao jogador (se o inventario estiver cheio, solta no chao). */
    public static void entregar(ServerPlayer jogador, ItemStack stack) {
        if (!jogador.getInventory().add(stack)) {
            ItemEntity drop = new ItemEntity(
                    jogador.level(),
                    jogador.getX(),
                    jogador.getY(),
                    jogador.getZ(),
                    stack
            );
            drop.setNoPickUpDelay();
            jogador.level().addFreshEntity(drop);
        }
    }

    public static void dar(ServerPlayer jogador) {
        entregar(jogador, criar());
    }

    private Livro() {}
}
