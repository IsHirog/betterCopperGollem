package br.mod.golemorganizador.categoria;

import br.mod.golemorganizador.Config;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Decide qual bau e o mais adequado para um item. */
public final class Pontuador {

    /** Um bau candidato. 'alvo' e o que o golem usa para ir ate la. 'molduras' sao os itens das molduras do bau. */
    public record Candidato<T>(T alvo, PerfilBau perfil, List<ItemStack> molduras) {}

    public static double pontuar(ItemStack item, PerfilBau perfil, List<ItemStack> molduras) {
        double pontos = 0.0;
        Set<TagKey<Item>> catsItem = Categorias.de(item);

        if (perfil.temItemIgual(item)) pontos += Config.PESO_ITEM_IGUAL.get();

        if (Config.INFERENCIA_ATIVA.get()) {
            for (TagKey<Item> cat : catsItem) {
                pontos += perfil.fatia(cat) * Config.PESO_CATEGORIA.get();
            }
        }

        // Moldura: item igual ou categoria em comum com o item da moldura (conta uma vez)
        for (ItemStack f : molduras) {
            boolean casa = ItemStack.isSameItem(f, item);
            if (!casa) {
                for (TagKey<Item> c : Categorias.de(f)) {
                    if (catsItem.contains(c)) { casa = true; break; }
                }
            }
            if (casa) {
                pontos += Config.PESO_FORCADO.get();
                break;
            }
        }
        return pontos;
    }

    /** Escolhe o melhor bau. Vazio = nenhum serve (o controle usa diversos, overflow ou devolve). */
    public static <T> Optional<T> escolher(ItemStack item, List<Candidato<T>> candidatos) {
        Candidato<T> melhor = null;
        double melhorNota = 0.0;

        for (Candidato<T> c : candidatos) {
            double nota = pontuar(item, c.perfil(), c.molduras());
            if (nota > melhorNota) {
                melhorNota = nota;
                melhor = c;
            }
        }

        if (melhor != null && melhorNota >= Config.PONTUACAO_MINIMA.get()) {
            return Optional.of(melhor.alvo());
        }

        if (Config.PERMITIR_BAU_VAZIO.get()) {
            for (Candidato<T> c : candidatos) {
                if (c.perfil().vazio() && c.molduras().isEmpty()) return Optional.of(c.alvo());
            }
        }
        return Optional.empty();
    }

    private Pontuador() {}
}
