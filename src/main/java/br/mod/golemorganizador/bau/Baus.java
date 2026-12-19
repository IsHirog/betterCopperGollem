package br.mod.golemorganizador.bau;

import br.mod.golemorganizador.Config;
import br.mod.golemorganizador.GolemOrganizador;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier; // se nao existir, troque por ResourceLocation
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Tudo que envolve achar e abrir recipientes no mundo. */
public final class Baus {
    /** Baus de onde o golem PEGA itens (baus de cobre). Editavel por data pack. */
    public static final TagKey<Block> ORIGEM = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(GolemOrganizador.MOD_ID, "origem"));
    /** Blocos extras aceitos como destino (qualquer bloco que seja container). */
    public static final TagKey<Block> DESTINOS_EXTRA = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(GolemOrganizador.MOD_ID, "destinos_extra"));

    /** Abre o recipiente na posicao (bau duplo vira um container so). Null se nao for recipiente. */
    public static Container abrir(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        if (!(level.getBlockEntity(pos) instanceof Container)) return null;
        return HopperBlockEntity.getContainerAt(level, pos);
    }

    /** Em bau duplo, devolve sempre a mesma metade (a LEFT), para servir de chave. */
    public static BlockPos canonico(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof ChestBlock && s.hasProperty(ChestBlock.TYPE)
                && s.getValue(ChestBlock.TYPE) == ChestType.RIGHT) {
            return pos.relative(ChestBlock.getConnectedDirection(s));
        }
        return pos;
    }

    public static boolean ehOrigem(BlockState s) {
        return s.is(ORIGEM);
    }

    public static boolean destinoPermitido(BlockState s, BlockEntity be) {
        if (s.is(ORIGEM)) return false;
        if (s.is(DESTINOS_EXTRA)) return true;
        Block b = s.getBlock();
        if (b instanceof ChestBlock) return true;
        if (b instanceof BarrelBlock) return Config.BARRIS.get();
        if (b instanceof ShulkerBoxBlock) return Config.SHULKERS.get();
        if (!Config.MODDED.get()) return false;
        return be instanceof BaseContainerBlockEntity
                && !BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("minecraft");
    }

    public static List<BlockPos> origens(ServerLevel level, BlockPos centro, int h, int v) {
        return varrer(level, centro, h, v, true);
    }

    public static List<BlockPos> destinos(ServerLevel level, BlockPos centro, int h, int v) {
        return varrer(level, centro, h, v, false);
    }

    /** Varre os block entities dos chunks carregados (barato, sem olhar bloco por bloco). Mais proximos primeiro. */
    private static List<BlockPos> varrer(ServerLevel level, BlockPos c, int h, int v, boolean origem) {
        List<BlockPos> r = new ArrayList<>();
        int cx0 = (c.getX() - h) >> 4, cx1 = (c.getX() + h) >> 4;
        int cz0 = (c.getZ() - h) >> 4, cz1 = (c.getZ() + h) >> 4;

        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                    BlockPos p = be.getBlockPos();
                    if (Math.abs(p.getX() - c.getX()) > h || Math.abs(p.getZ() - c.getZ()) > h
                            || Math.abs(p.getY() - c.getY()) > v) continue;
                    if (!(be instanceof Container)) continue;
                    BlockState s = be.getBlockState();
                    // bau duplo: conta so uma metade
                    if (s.getBlock() instanceof ChestBlock && s.hasProperty(ChestBlock.TYPE)
                            && s.getValue(ChestBlock.TYPE) == ChestType.RIGHT) continue;
                    if (origem ? !ehOrigem(s) : !destinoPermitido(s, be)) continue;
                    r.add(p.immutable());
                }
            }
        }
        r.sort(Comparator.comparingDouble(p -> p.distSqr(c)));
        return r;
    }

    /**
     * Celulas livres coladas no bau (as duas metades, se for duplo): o golem anda ate uma delas.
     * Usado como alvo da navegacao em vez do bloco do bau (que e solido).
     */
    public static Set<BlockPos> celasDeAcesso(ServerLevel level, BlockPos canon) {
        List<BlockPos> partes = new ArrayList<>();
        partes.add(canon);
        BlockState s = level.getBlockState(canon);
        if (s.getBlock() instanceof ChestBlock && s.hasProperty(ChestBlock.TYPE)
                && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            partes.add(canon.relative(ChestBlock.getConnectedDirection(s)));
        }
        Set<BlockPos> celas = new LinkedHashSet<>();
        for (BlockPos parte : partes) {
            for (Direction d : Direction.values()) {
                BlockPos c = parte.relative(d);
                if (partes.contains(c)) continue;
                if (level.getBlockState(c).getCollisionShape(level, c).isEmpty()) {
                    celas.add(c.immutable());
                }
            }
        }
        return celas;
    }

    private Baus() {}
}
