package br.mod.golemorganizador.golem;

import br.mod.golemorganizador.categoria.PerfilBau;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier; // se nao existir, troque por ResourceLocation
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** O que o golem lembra do conteudo dos baus que visitou. Salvo como texto compacto. */
public final class MemoriaGolem {
    private static final int MAX_BAUS = 64;
    private static final int MAX_ITENS = 24;

    private final Map<Long, List<ItemStack>> baus = new LinkedHashMap<>();

    public boolean conhece(BlockPos p) {
        return baus.containsKey(p.asLong());
    }

    public PerfilBau perfil(BlockPos p) {
        return PerfilBau.deLista(baus.getOrDefault(p.asLong(), List.of()));
    }

    /** Tira uma "foto" do bau (os itens mais numerosos). */
    public void registrar(BlockPos p, Container c) {
        Map<Item, Integer> soma = new LinkedHashMap<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty()) soma.merge(s.getItem(), s.getCount(), Integer::sum);
        }
        List<ItemStack> lista = new ArrayList<>();
        soma.entrySet().stream()
                .sorted(Map.Entry.<Item, Integer>comparingByValue().reversed())
                .limit(MAX_ITENS)
                .forEach(e -> lista.add(new ItemStack(e.getKey(), e.getValue())));

        baus.remove(p.asLong());
        baus.put(p.asLong(), lista);
        while (baus.size() > MAX_BAUS) {
            Long primeiro = baus.keySet().iterator().next();
            baus.remove(primeiro);
        }
    }

    public String serializar() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Long, List<ItemStack>> en : baus.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(en.getKey()).append('#');
            boolean primeiro = true;
            for (ItemStack s : en.getValue()) {
                if (!primeiro) sb.append(',');
                primeiro = false;
                sb.append(BuiltInRegistries.ITEM.getKey(s.getItem())).append('=').append(s.getCount());
            }
        }
        return sb.toString();
    }

    public static MemoriaGolem ler(String texto) {
        MemoriaGolem m = new MemoriaGolem();
        if (texto == null || texto.isEmpty()) return m;
        for (String bloco : texto.split(";")) {
            int h = bloco.indexOf('#');
            if (h < 0) continue;
            try {
                long pos = Long.parseLong(bloco.substring(0, h));
                List<ItemStack> itens = new ArrayList<>();
                String resto = bloco.substring(h + 1);
                if (!resto.isEmpty()) {
                    for (String par : resto.split(",")) {
                        int eq = par.indexOf('=');
                        if (eq < 0) continue;
                        var id = Identifier.tryParse(par.substring(0, eq));
                        if (id == null) continue;
                        Item item = BuiltInRegistries.ITEM.getValue(id);
                        if (item == Items.AIR) continue;
                        itens.add(new ItemStack(item, Integer.parseInt(par.substring(eq + 1))));
                    }
                }
                m.baus.put(pos, itens);
            } catch (NumberFormatException ignorado) {
                // entrada corrompida: pula
            }
        }
        return m;
    }
}
