package br.mod.golemorganizador.categoria;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Semelhanca entre itens pelo NOME (funciona ate com itens de outros mods):
 * o ultimo pedaco do nome e o "tipo" (oak_stairs -> stairs, red_wool -> wool, iron_sword -> sword).
 * Mesmo tipo = 0.5. Cada pedaco em comum alem do tipo soma 0.25 (ate 2).
 */
public final class Semelhanca {
    private static final Set<String> GENERICOS = Set.of("block", "item", "of", "the", "and");
    private static final Map<Item, Tokens> CACHE = new ConcurrentHashMap<>();

    private record Tokens(String tipo, Set<String> todos) {}

    private static Tokens tokens(Item item) {
        return CACHE.computeIfAbsent(item, i -> {
            String path = BuiltInRegistries.ITEM.getKey(i).getPath();
            List<String> partes = new ArrayList<>();
            for (String t : path.split("[_/]")) {
                if (!t.isEmpty() && !GENERICOS.contains(t)) partes.add(t);
            }
            if (partes.isEmpty()) return new Tokens(path, Set.of(path));
            return new Tokens(partes.get(partes.size() - 1), new HashSet<>(partes));
        });
    }

    public static double entre(Item a, Item b) {
        if (a == b) return 1.0;
        Tokens ta = tokens(a);
        Tokens tb = tokens(b);
        boolean tipoIgual = ta.tipo().equals(tb.tipo());
        int comuns = 0;
        for (String t : ta.todos()) {
            if (tb.todos().contains(t)) comuns++;
        }
        if (tipoIgual) comuns = Math.max(0, comuns - 1);
        return (tipoIgual ? 0.5 : 0.0) + 0.25 * Math.min(2, comuns);
    }

    /** Maior semelhanca entre o item e qualquer item que ja esta no bau. */
    public static double melhor(ItemStack item, PerfilBau perfil) {
        double m = 0.0;
        for (ItemStack a : perfil.itens()) {
            m = Math.max(m, entre(item.getItem(), a.getItem()));
        }
        return m;
    }

    private Semelhanca() {}
}
