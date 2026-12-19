package br.mod.golemorganizador.categoria;

import br.mod.golemorganizador.Config;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Decide qual bau e o mais adequado para um item, em cascata de prioridades:
 *   1) MOLDURA    bau com moldura que combina com o item (categoria ou item igual)
 *   2) EMPILHAR   bau sem moldura que ja tem o mesmo item
 *   3) CATEGORIA  bau sem moldura cujo conteudo e do mesmo assunto
 *   4) SEMELHANCA bau sem moldura com itens parecidos (mesmo tipo)
 *   5) item COM categoria: VAZIO depois DIVERSOS | item SEM categoria: DIVERSOS depois VAZIO
 * Bau com moldura de outro assunto (DEDICADO) nunca recebe o item.
 * Se existe bau de moldura que combina mas esta cheio e MOLDURA_ESTRITA esta ligada,
 * o item so pode ir para um bau DIVERSOS (depois o controle usa overflow ou devolve).
 */
public final class Pontuador {

    public enum Nivel { MOLDURA, EMPILHAR, CATEGORIA, SEMELHANCA, VAZIO, DIVERSOS, DEDICADO, NENHUM }

    /** Um bau candidato. 'cabe' = ainda tem espaco (descontadas as reservas de outros golens). */
    public record Candidato<T>(T alvo, PerfilBau perfil, List<ItemStack> molduras,
                               boolean diversos, boolean cabe, double distancia) {}

    /** Como um bau se encaixa para um item (usado na decisao e no comando /golemorganizador testar). */
    public record Linha<T>(T alvo, Nivel nivel, double nota, String motivo, boolean cabe, double distancia) {}

    public record Decisao<T>(T alvo, Nivel nivel, double nota, String motivo) {}

    /** Verifica se alguma moldura representa a categoria (ou o item) do stack. */
    public static boolean molduraCombina(ItemStack item, Set<TagKey<Item>> catsItem, List<ItemStack> molduras) {
        for (ItemStack f : molduras) {
            if (ItemStack.isSameItem(f, item)) return true;
            for (TagKey<Item> c : Categorias.de(f)) {
                if (catsItem.contains(c)) return true;
            }
        }
        return false;
    }

    public static <T> Linha<T> avaliar(ItemStack item, Set<TagKey<Item>> cats, Candidato<T> c) {
        PerfilBau p = c.perfil();

        if (c.diversos()) {
            return new Linha<>(c.alvo(), Nivel.DIVERSOS, 0, "bau diversos", c.cabe(), c.distancia());
        }

        if (!c.molduras().isEmpty()) {
            if (molduraCombina(item, cats, c.molduras())) {
                double nota = 1000.0 + (p.temItemIgual(item) ? 100.0 : 0.0);
                for (TagKey<Item> cat : cats) nota += p.fatia(cat) * 10.0;
                return new Linha<>(c.alvo(), Nivel.MOLDURA, nota, "moldura combina com o item", c.cabe(), c.distancia());
            }
            return new Linha<>(c.alvo(), Nivel.DEDICADO, 0, "moldura de outro assunto", c.cabe(), c.distancia());
        }

        if (p.vazio()) {
            if (Config.PERMITIR_BAU_VAZIO.get()) {
                return new Linha<>(c.alvo(), Nivel.VAZIO, 0, "bau vazio", c.cabe(), c.distancia());
            }
            return new Linha<>(c.alvo(), Nivel.NENHUM, 0, "bau vazio (nao permitido na config)", c.cabe(), c.distancia());
        }

        if (p.temItemIgual(item)) {
            double nota = 100.0 + Math.min(p.quantidadeDe(item), 1000) / 10.0;
            return new Linha<>(c.alvo(), Nivel.EMPILHAR, nota,
                    "ja tem o mesmo item (" + p.quantidadeDe(item) + ")", c.cabe(), c.distancia());
        }

        if (Config.INFERENCIA_ATIVA.get()) {
            double nota = 0.0;
            String melhorCat = "";
            double melhorParte = 0.0;
            for (TagKey<Item> cat : cats) {
                double parte = p.fatia(cat) * Config.PESO_CATEGORIA.get();
                nota += parte;
                if (parte > melhorParte) {
                    melhorParte = parte;
                    melhorCat = Categorias.nome(cat) + " " + Math.round(p.fatia(cat) * 100) + "%";
                }
            }
            if (nota >= Config.PONTUACAO_MINIMA.get()) {
                return new Linha<>(c.alvo(), Nivel.CATEGORIA, nota,
                        "conteudo e do mesmo assunto (" + melhorCat + ")", c.cabe(), c.distancia());
            }
        }

        if (Config.SEMELHANCA_ATIVA.get()) {
            double s = Semelhanca.melhor(item, p);
            if (s >= Config.SEMELHANCA_MINIMA.get()) {
                return new Linha<>(c.alvo(), Nivel.SEMELHANCA, s * 100.0,
                        "tem itens parecidos (" + Math.round(s * 100) + "%)", c.cabe(), c.distancia());
            }
        }

        return new Linha<>(c.alvo(), Nivel.NENHUM, 0, "conteudo nao combina", c.cabe(), c.distancia());
    }

    private static int prioridade(Nivel n, boolean temCategoria) {
        return switch (n) {
            case MOLDURA -> 0;
            case EMPILHAR -> 1;
            case CATEGORIA -> 2;
            case SEMELHANCA -> 3;
            case VAZIO -> temCategoria ? 4 : 5;
            case DIVERSOS -> temCategoria ? 5 : 4;
            case DEDICADO -> 8;
            case NENHUM -> 9;
        };
    }

    private static <T> int comparar(Linha<T> a, Linha<T> b, boolean temCat) {
        int c = Integer.compare(prioridade(a.nivel(), temCat), prioridade(b.nivel(), temCat));
        if (c != 0) return c;
        c = Boolean.compare(!a.cabe(), !b.cabe());     // quem cabe vem primeiro
        if (c != 0) return c;
        c = Double.compare(b.nota(), a.nota());        // maior nota primeiro
        if (c != 0) return c;
        return Double.compare(a.distancia(), b.distancia());   // mais perto primeiro
    }

    /** Todos os baus, do mais ao menos indicado. */
    public static <T> List<Linha<T>> ranking(ItemStack item, List<Candidato<T>> candidatos) {
        Set<TagKey<Item>> cats = Categorias.de(item);
        boolean temCat = !cats.isEmpty();
        List<Linha<T>> r = new ArrayList<>();
        for (Candidato<T> c : candidatos) r.add(avaliar(item, cats, c));
        r.sort((a, b) -> comparar(a, b, temCat));
        return r;
    }

    /** Escolhe o destino. Decisao.alvo() == null significa que nenhum bau serve (usar overflow ou devolver). */
    public static <T> Decisao<T> decidir(ItemStack item, List<Candidato<T>> candidatos) {
        if (candidatos.isEmpty()) {
            return new Decisao<>(null, Nivel.NENHUM, 0, "nenhum bau no alcance");
        }
        List<Linha<T>> r = ranking(item, candidatos);
        boolean molduraExiste = false;
        for (Linha<T> l : r) {
            if (l.nivel() == Nivel.MOLDURA) { molduraExiste = true; break; }
        }

        for (Linha<T> l : r) {
            if (l.nivel() == Nivel.DEDICADO || l.nivel() == Nivel.NENHUM) continue;
            if (!l.cabe()) continue;
            boolean estrito = molduraExiste && Config.MOLDURA_ESTRITA.get();
            if (estrito && l.nivel() != Nivel.MOLDURA && l.nivel() != Nivel.DIVERSOS) continue;
            return new Decisao<>(l.alvo(), l.nivel(), l.nota(), l.motivo());
        }

        String motivo = molduraExiste && Config.MOLDURA_ESTRITA.get()
                ? "o bau da moldura que combina esta cheio ou reservado"
                : "nenhum bau serve para este item";
        return new Decisao<>(null, Nivel.NENHUM, 0, motivo);
    }

    private Pontuador() {}
}
