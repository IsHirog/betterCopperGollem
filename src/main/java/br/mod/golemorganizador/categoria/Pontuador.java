package br.mod.golemorganizador.categoria;

import br.mod.golemorganizador.Config;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Decide qual bau e o mais adequado para um item usando cascata semantica estrita. */
public final class Pontuador {

    /** Um bau candidato. 'alvo' e o que o golem usa para ir ate la. 'molduras' sao os itens das molduras do bau. */
    public record Candidato<T>(T alvo, PerfilBau perfil, List<ItemStack> molduras) {}

    /** Verifica se uma moldura representa a categoria (ou item) do stack. */
    public static boolean molduraCombina(ItemStack item, Set<TagKey<Item>> catsItem, List<ItemStack> molduras) {
        for (ItemStack f : molduras) {
            if (ItemStack.isSameItem(f, item)) return true;
            for (TagKey<Item> c : Categorias.de(f)) {
                if (catsItem.contains(c)) return true;
            }
        }
        return false;
    }

    /** Pontuacao de desempate (mantida publica para compatibilidade). */
    public static double pontuar(ItemStack item, PerfilBau perfil, List<ItemStack> molduras) {
        double pontos = 0.0;
        Set<TagKey<Item>> catsItem = Categorias.de(item);

        if (perfil.temItemIgual(item)) pontos += Config.PESO_ITEM_IGUAL.get();

        if (Config.INFERENCIA_ATIVA.get()) {
            for (TagKey<Item> cat : catsItem) {
                pontos += perfil.fatia(cat) * Config.PESO_CATEGORIA.get();
            }
        }

        if (molduraCombina(item, catsItem, molduras)) {
            pontos += Config.PESO_FORCADO.get();
        }
        return pontos;
    }

    /**
     * Escolhe o melhor bau em cascata estrita:
     *  1) Bau COM moldura cuja categoria semantica bate com o item (desempate: item igual + fatia da categoria)
     *  2) Bau SEM moldura que ja contem o mesmo item (empilhamento)
     *  3) Bau SEM moldura com afinidade de categoria (inferencia)
     *  4) Bau vazio SEM moldura (se PERMITIR_BAU_VAZIO)
     * Vazio = nenhum serve (o controle usa diversos, overflow ou devolve).
     */
    public static <T> Optional<T> escolher(ItemStack item, List<Candidato<T>> candidatos) {
        Set<TagKey<Item>> catsItem = Categorias.de(item);

        // --- Nivel 1: Baus com moldura compativel (categoria semantica)
        List<Candidato<T>> comMolduraCompat = new ArrayList<>();
        List<Candidato<T>> semMoldura = new ArrayList<>();
        for (Candidato<T> c : candidatos) {
            if (!c.molduras().isEmpty()) {
                if (molduraCombina(item, catsItem, c.molduras())) {
                    comMolduraCompat.add(c);
                }
            } else {
                semMoldura.add(c);
            }
        }

        if (!comMolduraCompat.isEmpty()) {
            Candidato<T> melhor = null;
            double melhorSubNota = -1.0;
            for (Candidato<T> c : comMolduraCompat) {
                double sub = 0.0;
                if (c.perfil().temItemIgual(item)) sub += 100.0;
                for (TagKey<Item> cat : catsItem) {
                    sub += c.perfil().fatia(cat) * 10.0;
                }
                if (sub > melhorSubNota) {
                    melhorSubNota = sub;
                    melhor = c;
                }
            }
            return Optional.of(melhor.alvo());
        }

        // --- Nivel 2: Empilhamento em bau sem moldura
        for (Candidato<T> c : semMoldura) {
            if (c.perfil().temItemIgual(item)) {
                return Optional.of(c.alvo());
            }
        }

        // --- Nivel 3: Afinidade por conteudo em bau sem moldura
        if (Config.INFERENCIA_ATIVA.get()) {
            Candidato<T> melhor = null;
            double melhorFatia = 0.0;
            for (Candidato<T> c : semMoldura) {
                double nota = 0.0;
                for (TagKey<Item> cat : catsItem) {
                    nota += c.perfil().fatia(cat) * Config.PESO_CATEGORIA.get();
                }
                if (nota > melhorFatia && nota >= Config.PONTUACAO_MINIMA.get()) {
                    melhorFatia = nota;
                    melhor = c;
                }
            }
            if (melhor != null) return Optional.of(melhor.alvo());
        }

        // --- Nivel 4: Bau vazio sem moldura
        if (Config.PERMITIR_BAU_VAZIO.get()) {
            for (Candidato<T> c : semMoldura) {
                if (c.perfil().vazio()) return Optional.of(c.alvo());
            }
        }

        return Optional.empty();
    }

    private Pontuador() {}
}