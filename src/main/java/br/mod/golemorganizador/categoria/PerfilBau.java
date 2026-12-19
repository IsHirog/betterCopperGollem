package br.mod.golemorganizador.categoria;

import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Resumo do conteudo de um bau: quanto dele pertence a cada categoria. */
public final class PerfilBau {
    private final Map<TagKey<Item>, Integer> porCategoria = new HashMap<>();
    private final List<ItemStack> amostras = new ArrayList<>();
    private int totalItens = 0;

    public static PerfilBau de(Container container) {
        List<ItemStack> itens = new ArrayList<>();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (!s.isEmpty()) itens.add(s);
        }
        return deLista(itens);
    }

    public static PerfilBau deLista(List<ItemStack> itens) {
        PerfilBau perfil = new PerfilBau();
        for (ItemStack s : itens) {
            if (s.isEmpty()) continue;
            perfil.amostras.add(s.copy());
            perfil.totalItens += s.getCount();
            for (TagKey<Item> cat : Categorias.de(s)) {
                perfil.porCategoria.merge(cat, s.getCount(), Integer::sum);
            }
        }
        return perfil;
    }

    public boolean vazio() {
        return amostras.isEmpty();
    }

    /** Pilhas (copias) que existem no bau. Somente leitura. */
    public List<ItemStack> itens() {
        return Collections.unmodifiableList(amostras);
    }

    /** Fatia (0 a 1) do bau que pertence a categoria. Itens em varias categorias contam em todas. */
    public double fatia(TagKey<Item> categoria) {
        if (totalItens == 0) return 0.0;
        return (double) porCategoria.getOrDefault(categoria, 0) / totalItens;
    }

    public boolean temItemIgual(ItemStack item) {
        for (ItemStack a : amostras) {
            if (ItemStack.isSameItem(a, item)) return true;
        }
        return false;
    }

    /** Quantos itens iguais ao informado existem no bau. */
    public int quantidadeDe(ItemStack item) {
        int n = 0;
        for (ItemStack a : amostras) {
            if (ItemStack.isSameItem(a, item)) n += a.getCount();
        }
        return n;
    }

    /** Texto para depuracao, ex.: "organico 62%, construcao 10%". */
    public String resumo() {
        if (totalItens == 0) return "vazio";
        String partes = porCategoria.entrySet().stream()
                .sorted(Map.Entry.<TagKey<Item>, Integer>comparingByValue().reversed())
                .map(e -> Categorias.nome(e.getKey()) + " " + Math.round(100.0 * e.getValue() / totalItens) + "%")
                .collect(Collectors.joining(", "));
        return partes.isEmpty() ? "itens sem categoria" : partes;
    }
}
