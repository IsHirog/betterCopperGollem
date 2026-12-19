package br.mod.golemorganizador.comando;

import br.mod.golemorganizador.Config;
import br.mod.golemorganizador.bau.Baus;
import br.mod.golemorganizador.bau.Colmeia;
import br.mod.golemorganizador.categoria.Categorias;
import br.mod.golemorganizador.categoria.Pontuador;
import br.mod.golemorganizador.golem.Controle;
import br.mod.golemorganizador.livro.Livro;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;

/** /golemorganizador livro | testar | categorias | colmeia | kit | estacao */
public final class Comandos {

    public static void registrar(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("golemorganizador")
                .executes(ctx -> ajuda(ctx.getSource()))
                .then(Commands.literal("ajuda").executes(ctx -> ajuda(ctx.getSource())))
                .then(Commands.literal("livro").executes(ctx -> livro(ctx.getSource())))
                .then(Commands.literal("testar").executes(ctx -> testar(ctx.getSource())))
                .then(Commands.literal("categorias").executes(ctx -> categorias(ctx.getSource())))
                .then(Commands.literal("colmeia").executes(ctx -> colmeia(ctx.getSource())))
                .then(Commands.literal("kit").executes(ctx -> kit(ctx.getSource())))
                .then(Commands.literal("estacao").executes(ctx -> estacao(ctx.getSource()))));
    }

    private static void msg(ServerPlayer p, String texto) {
        p.sendSystemMessage(Component.literal(texto));
    }

    private static int ajuda(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        msg(p, "§2§lGolem Organizador§r");
        msg(p, "§7/golemorganizador livro§r – o guia no jogo");
        msg(p, "§7/golemorganizador testar§r – segure um item e veja a nota de cada baú");
        msg(p, "§7/golemorganizador categorias§r – categorias detectadas");
        msg(p, "§7/golemorganizador colmeia§r – estado compartilhado dos golens");
        msg(p, "§7/golemorganizador kit§r – itens para começar (criativo)");
        msg(p, "§7/golemorganizador estacao§r – constrói uma central pronta (criativo)");
        return 1;
    }

    private static int livro(CommandSourceStack src) throws CommandSyntaxException {
        Livro.dar(src.getPlayerOrException());
        return 1;
    }

    // ------------------------------------------------------------------ testar

    private static int testar(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ItemStack item = p.getMainHandItem();
        if (item.isEmpty()) {
            msg(p, "Segure um item na mão para testar.");
            return 0;
        }
        ServerLevel level = src.getLevel();
        List<BlockPos> posicoes = Baus.destinos(level, p.blockPosition(),
                Config.HORIZONTAL_RANGE.get(), Config.VERTICAL_RANGE.get());
        Controle.Cenario cen = Controle.montarCenario(level, posicoes, item, p.position(), null, null, level.getGameTime());

        Set<TagKey<Item>> cats = Categorias.de(item);
        StringBuilder nomes = new StringBuilder();
        for (TagKey<Item> t : cats) {
            if (nomes.length() > 0) nomes.append(", ");
            nomes.append(Categorias.nome(t));
        }
        String id = BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
        msg(p, "§2§lTeste§r " + id + " §7| categorias: §r" + (cats.isEmpty() ? "nenhuma" : nomes));

        if (cen.candidatos().isEmpty()) {
            msg(p, "Nenhum baú de destino no alcance.");
            return 1;
        }
        List<Pontuador.Linha<BlockPos>> ranking = Pontuador.ranking(item, cen.candidatos());
        Pontuador.Decisao<BlockPos> dec = Pontuador.decidir(item, cen.candidatos());

        int i = 0;
        for (Pontuador.Linha<BlockPos> l : ranking) {
            if (i++ >= 8) break;
            boolean escolhido = dec.alvo() != null && dec.alvo().equals(l.alvo());
            BlockPos b = l.alvo();
            msg(p, (escolhido ? "§a→ " : "§7  ") + "[" + l.nivel() + "]§r " + b.getX() + " " + b.getY() + " " + b.getZ()
                    + " – " + l.motivo() + " (" + Math.round(l.nota()) + ")" + (l.cabe() ? "" : " §c[SEM ESPAÇO]"));
        }
        if (dec.alvo() == null) {
            msg(p, "§eDecisão:§r nenhum baú serve – " + dec.motivo() + ". Iria para o overflow ou voltaria ao baú de cobre.");
        } else {
            msg(p, "§eDecisão:§r " + dec.nivel() + " – " + dec.motivo());
        }
        return 1;
    }

    // ------------------------------------------------------------------ categorias / colmeia

    private static int categorias(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        msg(p, "§2§lCategorias detectadas§r");
        for (TagKey<Item> t : Categorias.todas()) {
            int n = 0;
            for (Item item : BuiltInRegistries.ITEM) {
                if (new ItemStack(item).is(t)) n++;
            }
            msg(p, "§7• §r" + Categorias.nome(t) + " §7(" + n + " itens)");
        }
        return 1;
    }

    private static int colmeia(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        msg(p, "§2§lColmeia§r " + Colmeia.estatisticas(src.getLevel()));
        return 1;
    }

    // ------------------------------------------------------------------ kit / estacao (criativo)

    private static boolean soCriativo(ServerPlayer p) {
        if (p.isCreative()) return true;
        msg(p, "Este comando só funciona no modo criativo (/gamemode creative).");
        return false;
    }

    private static int kit(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (!soCriativo(p)) return 0;
        Livro.entregar(p, new ItemStack(Estacao.item("copper_chest"), 1));
        Livro.entregar(p, new ItemStack(Items.CHEST, 8));
        Livro.entregar(p, new ItemStack(Items.BARREL, 2));
        Livro.entregar(p, new ItemStack(Items.ITEM_FRAME, 12));
        Livro.entregar(p, new ItemStack(Items.REDSTONE, 8));
        Livro.entregar(p, new ItemStack(Items.STICK, 1));
        Livro.entregar(p, new ItemStack(Estacao.item("copper_block"), 2));
        Livro.entregar(p, new ItemStack(Items.CARVED_PUMPKIN, 2));
        Livro.dar(p);
        msg(p, "§aKit entregue.§r Copper block + abóbora esculpida = golem. Graveto agachado mostra o que o golem pensa.");
        return 1;
    }

    private static int estacao(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (!soCriativo(p)) return 0;
        Estacao.construir(p);
        return 1;
    }

    private Comandos() {}
}
