package br.mod.golemorganizador.livro;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.ArrayList;
import java.util.List;

/** Livro de ajuda, em portugues, entregue no primeiro login e pelo comando /golemorganizador livro. */
public final class Livro {
    private static final String N = "\u00a7l";   // negrito
    private static final String R = "\u00a7r";   // normal

    private static final List<String> PAGINAS = List.of(
            N + "Golem Organizador" + R + "\n\nO golem de cobre agora le o que ha nos baus e guarda cada item no lugar certo.\n\nNunca mais item preso na mao.",

            N + "Como ele trabalha" + R + "\n\n1. Pega itens no bau de cobre.\n2. Olha os baus no alcance.\n3. Da uma nota a cada um.\n4. Guarda no melhor.\n\nNada serve? Vai para o bau diversos, depois para o overflow.",

            N + "Categorias" + R + "\n\norganico, minerios, redstone, comida, ferramentas, construcao, farm, drops de mobs e pocoes.\n\nVoce edita tudo num data pack, em data/golemorganizador/tags/item/categoria/",

            N + "Contexto do bau" + R + "\n\nO golem soma o que ja existe dentro do bau. Bau com grama e folhas vira bau organico: toras, mudas, gravetos e folhas secas tambem entram la.",

            N + "A nota" + R + "\n\nItem igual no bau: +100\nCategoria em comum: ate +60\nMoldura: +200\n\nNota minima: 15. Abaixo disso o bau nao serve. (valores padrao, ajustaveis na config)",

            N + "MOLDURA (1/2)" + R + "\n\nPendure uma moldura em qualquer lado do bau e coloque um item dentro.\n\nO bau passa a aceitar esse item e a categoria dele, com prioridade sobre o conteudo.",

            N + "MOLDURA (2/2)" + R + "\n\nEx.: moldura com diamante = bau de minerios.\n\nBau duplo: vale a moldura de qualquer metade.\n\nVarias molduras = varias categorias no mesmo bau.",

            N + "Bau diversos" + R + "\n\nMoldura com um bau (item) dentro marca o bau como diversos: ele recebe o que nenhum outro bau quis.",

            N + "Overflow" + R + "\n\nAgache e clique no golem com redstone (da para marcar varios). Depois clique com redstone num bau ou barril em ate 30 s.\n\nO que nao couber em lugar nenhum vai para la.",

            N + "Esquecer" + R + "\n\nAgache e clique no golem com a mao vazia: ele esquece a memoria e o overflow.\n\n" + N + "Depurar" + R + "\n\nAgache e clique num bau com um graveto: mostra o que o golem enxerga ali.",

            N + "Sem lugar?" + R + "\n\nO item volta ao bau de cobre e e ignorado por 60 s. O golem nunca fica com ele preso na mao.",

            N + "Ajustes" + R + "\n\nArquivo:\nconfig/golemorganizador-common.toml\n\nAlcance, velocidade, vida, tempo no bau, pesos da nota e mais.\n\n/golemorganizador livro devolve este guia."
    );

    public static ItemStack criar() {
        ItemStack livro = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> paginas = new ArrayList<>();
        for (String texto : PAGINAS) {
            paginas.add(Filterable.<Component>passThrough(Component.literal(texto)));
        }
        livro.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Guia do Golem Organizador"),
                "Golem Organizador", 0, paginas, true));
        return livro;
    }

    public static void dar(ServerPlayer jogador) {
        ItemStack livro = criar();
        if (!jogador.getInventory().add(livro)) {
            ItemEntity drop = new ItemEntity(
                    jogador.level(),
                    jogador.getX(),
                    jogador.getY(),
                    jogador.getZ(),
                    livro
            );
            drop.setNoPickUpDelay();
            jogador.level().addFreshEntity(drop);
        }
    }

    private Livro() {}
}