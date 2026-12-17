package br.mod.golemorganizador.categoria;

import br.mod.golemorganizador.GolemOrganizador;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier; // se nao existir na sua versao, troque por ResourceLocation
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Categorias = item tags em data/golemorganizador/tags/item/categoria/<nome>.json
 * Para criar uma categoria nova: crie o JSON da tag e adicione o nome em NOMES.
 */
public final class Categorias {
    public static final List<String> NOMES = List.of(
            "organico", "minerios", "redstone", "comida", "ferramentas",
            "construcao", "farm", "drops_mobs", "pocoes");

    public static final List<TagKey<Item>> TODAS = NOMES.stream().map(Categorias::tag).toList();

    public static TagKey<Item> tag(String nome) {
        return TagKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(GolemOrganizador.MOD_ID, "categoria/" + nome));
    }

    public static String nome(TagKey<Item> tag) {
        return tag.location().getPath().replace("categoria/", "");
    }

    /** Todas as categorias a que um item pertence. */
    public static Set<TagKey<Item>> de(ItemStack stack) {
        Set<TagKey<Item>> resultado = new HashSet<>();
        if (stack.isEmpty()) return resultado;
        for (TagKey<Item> cat : TODAS) {
            if (stack.is(cat)) resultado.add(cat);
        }
        return resultado;
    }

    private Categorias() {}
}
