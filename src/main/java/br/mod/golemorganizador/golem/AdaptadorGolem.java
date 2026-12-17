package br.mod.golemorganizador.golem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * UNICO arquivo que conhece detalhes do golem de cobre do vanilla.
 * Se uma versao do Minecraft mudar algo, o conserto fica aqui.
 */
public final class AdaptadorGolem {

    /** Identifica o golem de cobre pelo id da entidade (nao depende da classe CopperGolem). */
    public static boolean ehGolemDeCobre(Entity e) {
        if (!(e instanceof Mob)) return false;
        var chave = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        return chave != null && chave.getNamespace().equals("minecraft") && chave.getPath().equals("copper_golem");
    }

    public static ItemStack mao(Mob golem) {
        return golem.getMainHandItem();
    }

    public static void definirMao(Mob golem, ItemStack stack) {
        golem.setItemSlot(EquipmentSlot.MAINHAND, stack);
    }

    /** Remove os comportamentos do cerebro vanilla para nao brigarem com o nosso controle. */
    public static void desativarIaVanilla(Mob golem) {
        golem.getBrain().removeAllBehaviors();
    }

    private AdaptadorGolem() {}
}
