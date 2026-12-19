package br.mod.golemorganizador.bau;

import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;

/** Insercao de itens em containers: completa pilhas antes de usar slot vazio (opcional). */
public final class Inserir {

    private static boolean proibido(Container c, ItemStack s) {
        // shulker dentro de shulker nao pode
        return c instanceof ShulkerBoxBlockEntity
                && s.getItem() instanceof BlockItem bi
                && bi.getBlock() instanceof ShulkerBoxBlock;
    }

    /** Quantos itens do tipo informado ainda cabem no container. */
    public static int capacidade(Container c, ItemStack s) {
        if (s.isEmpty() || proibido(c, s)) return 0;
        int max = Math.min(s.getMaxStackSize(), c.getMaxStackSize());
        int total = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack a = c.getItem(i);
            if (a.isEmpty()) {
                if (c.canPlaceItem(i, s)) total += max;
            } else if (a.getCount() < max && ItemStack.isSameItemSameComponents(a, s)) {
                total += max - a.getCount();
            }
        }
        return total;
    }

    /** Verifica se pelo menos parte do item cabe no container. */
    public static boolean podeReceber(Container c, ItemStack s) {
        if (s.isEmpty() || proibido(c, s)) return false;
        int max = Math.min(s.getMaxStackSize(), c.getMaxStackSize());
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack a = c.getItem(i);
            if (a.isEmpty()) {
                if (c.canPlaceItem(i, s)) return true;
            } else if (a.getCount() < max && ItemStack.isSameItemSameComponents(a, s)) {
                return true;
            }
        }
        return false;
    }

    /** Insere e devolve o que sobrou (vazio se coube tudo). */
    public static ItemStack inserir(Container c, ItemStack original, boolean priorizarExistentes) {
        ItemStack r = original.copy();
        if (r.isEmpty() || proibido(c, r)) return r;
        int max = Math.min(r.getMaxStackSize(), c.getMaxStackSize());

        if (priorizarExistentes) {
            passada(c, r, max, true, false);   // 1o completa pilhas
            passada(c, r, max, false, true);   // depois usa slots vazios
        } else {
            passada(c, r, max, true, true);    // na ordem dos slots, como o vanilla
        }
        c.setChanged();
        return r;
    }

    private static void passada(Container c, ItemStack r, int max, boolean mesclar, boolean vazios) {
        for (int i = 0; i < c.getContainerSize() && !r.isEmpty(); i++) {
            ItemStack a = c.getItem(i);
            if (a.isEmpty()) {
                if (!vazios || !c.canPlaceItem(i, r)) continue;
                int n = Math.min(r.getCount(), max);
                c.setItem(i, r.split(n));
            } else if (mesclar && a.getCount() < max && ItemStack.isSameItemSameComponents(a, r)) {
                int n = Math.min(r.getCount(), max - a.getCount());
                a.grow(n);
                r.shrink(n);
            }
        }
    }

    private Inserir() {}
}
