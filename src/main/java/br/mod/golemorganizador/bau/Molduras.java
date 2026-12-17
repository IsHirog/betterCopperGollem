package br.mod.golemorganizador.bau;

import br.mod.golemorganizador.GolemOrganizador;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier; // se nao existir, troque por ResourceLocation
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * Le as molduras penduradas num bau. O item da moldura "marca" o bau:
 *  - item normal  -> o bau passa a aceitar aquele item e a categoria dele (peso_forcado);
 *  - item da tag golemorganizador:marcador_diversos (padrao: bau/barril) -> bau "diversos".
 */
public record Molduras(List<ItemStack> itens, boolean diversos) {

    public static final TagKey<Item> MARCADOR_DIVERSOS = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath(GolemOrganizador.MOD_ID, "marcador_diversos"));

    public static Molduras ler(ServerLevel level, BlockPos pos) {
        List<BlockPos> blocos = new ArrayList<>();
        blocos.add(pos);
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof ChestBlock && s.hasProperty(ChestBlock.TYPE)
                && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            blocos.add(pos.relative(ChestBlock.getConnectedDirection(s)));   // a outra metade
        }

        List<ItemStack> itens = new ArrayList<>();
        boolean diversos = false;
        for (BlockPos b : blocos) {
            for (ItemFrame f : level.getEntitiesOfClass(ItemFrame.class, new AABB(b).inflate(1.0))) {
                // bloco em que a moldura esta presa
                BlockPos preso = f.blockPosition().relative(f.getDirection().getOpposite());
                if (!preso.equals(b)) continue;
                ItemStack it = f.getItem();
                if (it.isEmpty()) continue;
                if (it.is(MARCADOR_DIVERSOS)) diversos = true;
                else itens.add(it.copy());
            }
        }
        return new Molduras(itens, diversos);
    }
}
