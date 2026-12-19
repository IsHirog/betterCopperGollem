package br.mod.golemorganizador.categoria;

import br.mod.golemorganizador.GolemOrganizador;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier; // se nao existir na sua versao, troque por ResourceLocation
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Categorias = item tags em data/golemorganizador/tags/item/categoria/<nome>.json
 * Elas sao DESCOBERTAS sozinhas quando as tags carregam: para criar uma categoria nova basta
 * criar o JSON (num data pack ou no mod). Nao precisa mexer no codigo.
 */
public final class Categorias {
    /** Usada so como reserva, antes das tags carregarem. */
    public static final List<String> NOMES = List.of(
            "organico", "minerios", "redstone", "comida", "ferramentas",
            "construcao", "farm", "drops_mobs", "pocoes", "decoracao", "transporte");

    private static final Map<Item, Set<TagKey<Item>>> CACHE = new ConcurrentHashMap<>();
    private static volatile List<TagKey<Item>> todas = padrao();

    public static TagKey<Item> tag(String nome) {
        return TagKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(GolemOrganizador.MOD_ID, "categoria/" + nome));
    }

    private static List<TagKey<Item>> padrao() {
        return NOMES.stream().map(Categorias::tag).toList();
    }

    public static List<TagKey<Item>> todas() {
        return todas;
    }

    /** Chamado quando as tags (re)carregam: descobre todas as categorias do mod. */
    public static void recarregar() {
        List<TagKey<Item>> achadas = new ArrayList<>();
        BuiltInRegistries.ITEM.getTags().map(HolderSet.Named::key).forEach(k -> {
            if (k.location().getNamespace().equals(GolemOrganizador.MOD_ID)
                    && k.location().getPath().startsWith("categoria/")) {
                achadas.add(k);
            }
        });
        achadas.sort(Comparator.comparing(k -> k.location().getPath()));
        todas = achadas.isEmpty() ? padrao() : List.copyOf(achadas);
        CACHE.clear();
    }

    public static String nome(TagKey<Item> tag) {
        return tag.location().getPath().replace("categoria/", "");
    }

    /** Todas as categorias a que um item pertence (cache por item). Nao modifique o resultado. */
    public static Set<TagKey<Item>> de(ItemStack stack) {
        if (stack.isEmpty()) return Set.of();
        return CACHE.computeIfAbsent(stack.getItem(), Categorias::calcular);
    }

    private static Set<TagKey<Item>> calcular(Item item) {
        ItemStack amostra = new ItemStack(item);
        Set<TagKey<Item>> r = new HashSet<>();
        for (TagKey<Item> t : todas) {
            if (amostra.is(t)) r.add(t);
        }
        return Set.copyOf(r);
    }

    private Categorias() {}
}
