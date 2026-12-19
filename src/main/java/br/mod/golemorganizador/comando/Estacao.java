package br.mod.golemorganizador.comando;

import br.mod.golemorganizador.bau.Baus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier; // se nao existir, troque por ResourceLocation
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.List;

/**
 * Central de organizacao pronta, construida na frente do jogador:
 *   [bau de cobre com itens] [um bau por categoria com moldura] [diversos] [barril p/ overflow]
 * Serve de modelo para voce copiar e para estudar como as molduras funcionam.
 */
public final class Estacao {

    private record Setor(String nome, Item icone) {}

    private static final List<Setor> SETORES = List.of(
            new Setor("organico", Items.OAK_LOG),
            new Setor("minerios", Items.IRON_INGOT),
            new Setor("redstone", Items.REDSTONE),
            new Setor("comida", Items.BREAD),
            new Setor("ferramentas", Items.IRON_PICKAXE),
            new Setor("construcao", Items.COBBLESTONE),
            new Setor("farm", Items.WHEAT_SEEDS),
            new Setor("drops_mobs", Items.BONE),
            new Setor("pocoes", Items.GLASS_BOTTLE),
            new Setor("decoracao", Items.PAINTING),
            new Setor("transporte", Items.RAIL));

    /** Itens de exemplo colocados no bau de cobre. */
    private static final List<ItemStack> AMOSTRA = List.of(
            new ItemStack(Items.OAK_LOG, 16), new ItemStack(Items.BIRCH_LEAVES, 12),
            new ItemStack(Items.IRON_INGOT, 12), new ItemStack(Items.RAW_COPPER, 9),
            new ItemStack(Items.REDSTONE, 20), new ItemStack(Items.REPEATER, 4),
            new ItemStack(Items.BREAD, 8), new ItemStack(Items.COOKED_BEEF, 6),
            new ItemStack(Items.IRON_PICKAXE, 1), new ItemStack(Items.COBBLESTONE, 32),
            new ItemStack(Items.OAK_STAIRS, 8), new ItemStack(Items.SPRUCE_STAIRS, 8),
            new ItemStack(Items.WHEAT_SEEDS, 10), new ItemStack(Items.BONE, 6),
            new ItemStack(Items.GLASS_BOTTLE, 5), new ItemStack(Items.RAIL, 8),
            new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.COAL, 10),
            new ItemStack(Items.MUSIC_DISC_CAT, 1));

    public static void construir(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        Direction frente = p.getDirection();            // para onde o jogador olha (horizontal)
        Direction direita = frente.getClockWise();
        Direction paraJogador = frente.getOpposite();   // baus e molduras viram para o jogador
        BlockPos base = p.blockPosition().relative(frente, 3);

        int total = SETORES.size() + 3;                 // cobre + setores + diversos + overflow

        // limpa o espaco e faz o chao
        for (int i = -1; i <= total; i++) {
            for (int k = 0; k <= 3; k++) {
                BlockPos col = base.relative(direita, i).relative(paraJogador, k);
                level.setBlock(col.below(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                if (k <= 2) {
                    for (int y = 0; y <= 2; y++) level.setBlock(col.above(y), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        // 0: bau de cobre (origem) com itens de exemplo
        BlockPos cobre = base;
        level.setBlock(cobre, comFrente(bloco("copper_chest").defaultBlockState(), paraJogador), 3);
        Container origem = Baus.abrir(level, cobre);
        if (origem != null) {
            for (int s = 0; s < AMOSTRA.size() && s < origem.getContainerSize(); s++) {
                origem.setItem(s, AMOSTRA.get(s).copy());
            }
            origem.setChanged();
        }

        // 1..n: um bau por categoria, com moldura
        for (int i = 0; i < SETORES.size(); i++) {
            bauComMoldura(level, base.relative(direita, i + 1), paraJogador, new ItemStack(SETORES.get(i).icone()));
        }
        // diversos (moldura com um bau dentro)
        bauComMoldura(level, base.relative(direita, SETORES.size() + 1), paraJogador, new ItemStack(Items.CHEST));
        // overflow (barril: marque com redstone, veja o livro)
        BlockState barril = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, paraJogador);
        level.setBlock(base.relative(direita, SETORES.size() + 2), barril, 3);

        // golem: bloco de cobre + abobora esculpida no corredor
        BlockPos golem = base.relative(direita, 2).relative(paraJogador, 2);
        level.setBlock(golem, bloco("copper_block").defaultBlockState(), 3);
        level.setBlock(golem.above(), Blocks.CARVED_PUMPKIN.defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, paraJogador), 3);

        p.sendSystemMessage(Component.literal("§aEstação construída§r à sua frente (" + (total + 2) + " blocos de largura)."));
        p.sendSystemMessage(Component.literal("§7• §rBaú de cobre com itens de exemplo à esquerda; um baú por assunto com moldura; diversos; barril de overflow."));
        p.sendSystemMessage(Component.literal("§7• §rSe o golem não nasceu: bloco de cobre + abóbora esculpida no corredor."));
        p.sendSystemMessage(Component.literal("§7• §rUse /golemorganizador testar com um item na mão para ver a nota de cada baú."));
    }

    /** Bloco do vanilla pelo nome (blocos de cobre agora sao colecoes, entao busco no registro). */
    public static Block bloco(String path) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("minecraft", path));
    }

    /** Item do vanilla pelo nome. */
    public static Item item(String path) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft", path));
    }

    private static BlockState comFrente(BlockState estado, Direction direcao) {
        return estado.hasProperty(ChestBlock.FACING) ? estado.setValue(ChestBlock.FACING, direcao) : estado;
    }

    private static void bauComMoldura(ServerLevel level, BlockPos pos, Direction frente, ItemStack icone) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, frente)
                .setValue(ChestBlock.TYPE, ChestType.SINGLE), 3);
        ItemFrame moldura = new ItemFrame(level, pos.relative(frente), frente);
        moldura.setItem(icone);
        level.addFreshEntity(moldura);
    }

    private Estacao() {}
}
