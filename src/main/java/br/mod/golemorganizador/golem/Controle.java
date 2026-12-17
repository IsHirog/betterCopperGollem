package br.mod.golemorganizador.golem;

import br.mod.golemorganizador.Config;
import br.mod.golemorganizador.bau.Baus;
import br.mod.golemorganizador.bau.Inserir;
import br.mod.golemorganizador.bau.Molduras;
import br.mod.golemorganizador.categoria.PerfilBau;
import br.mod.golemorganizador.categoria.Pontuador;
import br.mod.golemorganizador.golem.EstadoGolem.Acao;
import br.mod.golemorganizador.golem.EstadoGolem.Fase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Cerebro do golem. Maquina de estados:
 *  OCIOSO -> (acha item no bau de cobre) -> INDO -> ESPERANDO -> PEGAR -> DECIDINDO
 *  DECIDINDO -> escolhe bau (nota) / explora / diversos / overflow / devolve -> INDO -> ESPERANDO -> GUARDAR -> OCIOSO
 * Regra de ouro: toda saida termina com a mao vazia (guardou, devolveu ou largou). Nunca fica preso.
 */
public final class Controle {
    private static final Map<UUID, EstadoGolem> ESTADOS = new HashMap<>();

    private record Destino(BlockPos pos, Container container, Molduras molduras) {}

    private Controle() {}

    // ------------------------------------------------------------------ ciclo de vida

    public static EstadoGolem estado(Mob golem) {
        return ESTADOS.computeIfAbsent(golem.getUUID(), id -> EstadoGolem.carregar(golem));
    }

    public static void remover(Entity e) {
        ESTADOS.remove(e.getUUID());
    }

    public static void aoEntrar(Mob golem) {
        AdaptadorGolem.desativarIaVanilla(golem);
        aplicarAtributos(golem);
    }

    private static void aplicarAtributos(Mob golem) {
        if (Persistencia.lerBool(golem, "go_attr")) return;
        AttributeInstance vel = golem.getAttribute(Attributes.MOVEMENT_SPEED);
        if (vel != null) vel.setBaseValue(vel.getBaseValue() * Config.VELOCIDADE.get());
        AttributeInstance vida = golem.getAttribute(Attributes.MAX_HEALTH);
        if (vida != null) {
            vida.setBaseValue(Config.VIDA_MAXIMA.get());
            golem.setHealth(golem.getMaxHealth());
        }
        Persistencia.gravarBool(golem, "go_attr", true);
    }

    public static void salvar(Mob golem, EstadoGolem e) {
        Persistencia.gravar(golem, "go_memoria", e.memoria.serializar());
        Persistencia.gravar(golem, "go_overflow", e.overflow == null ? "" : String.valueOf(e.overflow.asLong()));
    }

    /** Agachar + mao vazia: esquece memoria, overflow e tudo mais. */
    public static void esquecer(Mob golem) {
        EstadoGolem e = estado(golem);
        e.memoria = new MemoriaGolem();
        e.overflow = null;
        e.ignorados.clear();
        e.bloqueados.clear();
        e.falhas.clear();
        salvar(golem, e);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(Mob golem) {
        if (!Config.ATIVO.get() || !golem.isAlive()) return;
        if (!(golem.level() instanceof ServerLevel level)) return;
        EstadoGolem e = estado(golem);
        e.ticksFase++;
        switch (e.fase) {
            case OCIOSO -> ocioso(level, golem, e);
            case DECIDINDO -> decidir(level, golem, e);
            case INDO -> indo(level, golem, e);
            case ESPERANDO -> esperando(level, golem, e);
        }
    }

    private static void mudar(EstadoGolem e, Fase f) {
        e.fase = f;
        e.ticksFase = 0;
        e.retentativas = 0;
    }

    // ------------------------------------------------------------------ OCIOSO

    private static void ocioso(ServerLevel level, Mob golem, EstadoGolem e) {
        // item na mao (ex.: mundo recarregado no meio do trabalho)
        if (!AdaptadorGolem.mao(golem).isEmpty()) {
            mudar(e, Fase.DECIDINDO);
            return;
        }
        int intervalo = Config.INTERVALO_OCIOSO.get();
        long agora = level.getGameTime();
        if (agora % intervalo != Math.floorMod(golem.getId(), intervalo)) return;

        e.bloqueados.values().removeIf(t -> t < agora);
        e.ignorados.values().removeIf(t -> t < agora);

        for (BlockPos o : Baus.origens(level, golem.blockPosition(),
                Config.HORIZONTAL_RANGE.get(), Config.VERTICAL_RANGE.get())) {
            if (bloqueado(e, o, agora)) continue;
            Container c = Baus.abrir(level, o);
            if (c == null || !temItemDisponivel(c, e, agora)) continue;
            if (preparar(golem, e, o, Acao.PEGAR)) return;
            bloquear(e, o, agora);
        }
    }

    private static boolean temItemDisponivel(Container c, EstadoGolem e, long agora) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty() && !ignorado(e, s, agora)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ DECIDINDO

    private static void decidir(ServerLevel level, Mob golem, EstadoGolem e) {
        ItemStack item = AdaptadorGolem.mao(golem);
        if (item.isEmpty()) {
            mudar(e, Fase.OCIOSO);
            return;
        }
        long agora = level.getGameTime();
        if (e.redecisoes > 6) {          // trava anti-preso
            devolver(level, golem, e);
            return;
        }

        // 1) junta os baus candidatos (mais proximos primeiro)
        List<Destino> destinos = new ArrayList<>();
        for (BlockPos p : Baus.destinos(level, golem.blockPosition(),
                Config.HORIZONTAL_RANGE.get(), Config.VERTICAL_RANGE.get())) {
            if (e.falhas.contains(p.asLong()) || bloqueado(e, p, agora)) continue;
            Container c = Baus.abrir(level, p);
            if (c == null) continue;
            destinos.add(new Destino(p, c, Molduras.ler(level, p)));
            if (destinos.size() >= Config.MAX_CHESTS.get()) break;
        }

        // 2) baus "normais" entram na pontuacao; diversos e overflow ficam de reserva
        List<Pontuador.Candidato<Destino>> candidatos = new ArrayList<>();
        for (Destino d : destinos) {
            if (d.molduras().diversos() || d.pos().equals(e.overflow)) continue;
            if (!Inserir.podeReceber(d.container(), item)) continue;
            PerfilBau perfil;
            if (Config.LER_A_DISTANCIA.get()) {
                perfil = PerfilBau.de(d.container());
            } else if (e.memoria.conhece(d.pos())) {
                perfil = e.memoria.perfil(d.pos());
            } else {
                continue;               // desconhecido: sera explorado abaixo
            }
            candidatos.add(new Pontuador.Candidato<>(d, perfil, d.molduras().itens()));
        }

        for (int tentativa = 0; tentativa < 8; tentativa++) {
            Optional<Destino> melhor = Pontuador.escolher(item, candidatos);
            if (melhor.isEmpty()) break;
            Destino d = melhor.get();
            if (preparar(golem, e, d.pos(), Acao.GUARDAR)) return;
            bloquear(e, d.pos(), agora);
            candidatos.removeIf(c -> c.alvo() == d);
        }

        // 3) modo memoria: visita um bau ainda desconhecido para aprender o conteudo
        if (!Config.LER_A_DISTANCIA.get()) {
            for (Destino d : destinos) {
                if (e.memoria.conhece(d.pos()) || d.molduras().diversos() || d.pos().equals(e.overflow)) continue;
                if (preparar(golem, e, d.pos(), Acao.INSPECIONAR)) return;
                bloquear(e, d.pos(), agora);
            }
        }

        // 4) bau "diversos" (moldura com bau/barril)
        for (Destino d : destinos) {
            if (!d.molduras().diversos() || !Inserir.podeReceber(d.container(), item)) continue;
            if (preparar(golem, e, d.pos(), Acao.GUARDAR)) return;
            bloquear(e, d.pos(), agora);
        }

        // 5) overflow
        if (e.overflow != null && !e.falhas.contains(e.overflow.asLong()) && !bloqueado(e, e.overflow, agora)) {
            Container c = Baus.abrir(level, e.overflow);
            if (c == null) {                      // bau quebrado: remove o overflow
                e.overflow = null;
                salvar(golem, e);
            } else if (Inserir.podeReceber(c, item)) {
                if (preparar(golem, e, e.overflow, Acao.GUARDAR)) return;
                bloquear(e, e.overflow, agora);
            }
        }

        // 6) nada serve: volta ao bau de cobre
        devolver(level, golem, e);
    }

    private static void devolver(ServerLevel level, Mob golem, EstadoGolem e) {
        BlockPos o = e.origem;
        if (o == null || Baus.abrir(level, o) == null) {
            List<BlockPos> lista = Baus.origens(level, golem.blockPosition(),
                    Config.HORIZONTAL_RANGE.get(), Config.VERTICAL_RANGE.get());
            o = lista.isEmpty() ? null : lista.get(0);
        }
        if (o != null && preparar(golem, e, o, Acao.DEVOLVER)) {
            e.origem = o;
            return;
        }
        largar(level, golem, e);   // sem origem alcancavel: larga o item no chao, nunca fica preso
    }

    /** Larga o que sobrou no chao e ignora o item por um tempo. */
    private static void largar(ServerLevel level, Mob golem, EstadoGolem e) {
        ItemStack mao = AdaptadorGolem.mao(golem);
        if (!mao.isEmpty()) {
            ignorar(e, mao, level.getGameTime());
            Containers.dropItemStack(level, golem.getX(), golem.getY(), golem.getZ(), mao.copy());
            AdaptadorGolem.definirMao(golem, ItemStack.EMPTY);
        }
        mudar(e, Fase.OCIOSO);
    }

    // ------------------------------------------------------------------ INDO / ESPERANDO

    private static double alcance() {
        return 1.2 + Config.ALCANCE_INTERACAO.get();
    }

    private static boolean perto(Mob golem, BlockPos alvo) {
        double a = alcance();
        return golem.position().distanceToSqr(Vec3.atCenterOf(alvo)) <= a * a;
    }

    /** Caminho ate o bau, se existir e terminar dentro do alcance. */
    private static Path caminho(Mob golem, BlockPos alvo) {
        Path p = golem.getNavigation().createPath(alvo, 1);
        if (p == null) return null;
        Node fim = p.getEndNode();
        if (fim == null) return null;
        double a = alcance();
        double d = Vec3.atCenterOf(alvo).distanceToSqr(fim.x + 0.5, fim.y + 0.5, fim.z + 0.5);
        return d <= a * a ? p : null;
    }

    /** Define o alvo e comeca a andar. False se o bau nao e alcancavel. */
    private static boolean preparar(Mob golem, EstadoGolem e, BlockPos alvo, Acao acao) {
        if (!perto(golem, alvo)) {
            Path p = caminho(golem, alvo);
            if (p == null) return false;
            golem.getNavigation().moveTo(p, 1.0);
        }
        e.alvo = alvo;
        e.acao = acao;
        mudar(e, Fase.INDO);
        return true;
    }

    private static void indo(ServerLevel level, Mob golem, EstadoGolem e) {
        if (e.alvo == null) {
            mudar(e, AdaptadorGolem.mao(golem).isEmpty() ? Fase.OCIOSO : Fase.DECIDINDO);
            return;
        }
        if (perto(golem, e.alvo)) {
            golem.getNavigation().stop();
            e.espera = Config.TEMPO_INTERACAO.get();
            mudar(e, Fase.ESPERANDO);
            return;
        }
        if (e.ticksFase > Config.TEMPO_LIMITE.get()) {
            falhaDeCaminho(level, golem, e);
            return;
        }
        if (golem.getNavigation().isDone()) {
            if (++e.retentativas > 3) {
                falhaDeCaminho(level, golem, e);
                return;
            }
            Path p = caminho(golem, e.alvo);
            if (p == null) {
                falhaDeCaminho(level, golem, e);
                return;
            }
            golem.getNavigation().moveTo(p, 1.0);
        }
        golem.getLookControl().setLookAt(Vec3.atCenterOf(e.alvo));
    }

    private static void falhaDeCaminho(ServerLevel level, Mob golem, EstadoGolem e) {
        golem.getNavigation().stop();
        if (e.alvo != null) bloquear(e, e.alvo, level.getGameTime());
        switch (e.acao) {
            case PEGAR -> mudar(e, Fase.OCIOSO);
            case DEVOLVER -> largar(level, golem, e);
            default -> {
                if (e.alvo != null) e.falhas.add(e.alvo.asLong());
                e.redecisoes++;
                mudar(e, Fase.DECIDINDO);
            }
        }
    }

    private static void esperando(ServerLevel level, Mob golem, EstadoGolem e) {
        if (e.alvo != null) golem.getLookControl().setLookAt(Vec3.atCenterOf(e.alvo));
        if (--e.espera > 0) return;
        executar(level, golem, e);
    }

    // ------------------------------------------------------------------ acoes

    private static void executar(ServerLevel level, Mob golem, EstadoGolem e) {
        long agora = level.getGameTime();
        Container c = e.alvo == null ? null : Baus.abrir(level, e.alvo);

        switch (e.acao) {
            case PEGAR -> {
                if (c == null) { mudar(e, Fase.OCIOSO); return; }
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack s = c.getItem(i);
                    if (s.isEmpty() || ignorado(e, s, agora)) continue;
                    int n = Math.min(Math.min(s.getCount(), Config.CARRY_SIZE.get()), s.getMaxStackSize());
                    ItemStack tirado = c.removeItem(i, n);
                    c.setChanged();
                    AdaptadorGolem.definirMao(golem, tirado);
                    e.origem = e.alvo;
                    e.falhas.clear();
                    e.redecisoes = 0;
                    mudar(e, Fase.DECIDINDO);
                    return;
                }
                mudar(e, Fase.OCIOSO);
            }
            case INSPECIONAR -> {
                if (c != null) {
                    e.memoria.registrar(e.alvo, c);
                    salvar(golem, e);
                } else if (e.alvo != null) {
                    e.falhas.add(e.alvo.asLong());
                }
                mudar(e, Fase.DECIDINDO);
            }
            case GUARDAR -> {
                ItemStack mao = AdaptadorGolem.mao(golem);
                if (c == null || mao.isEmpty()) {
                    if (e.alvo != null) e.falhas.add(e.alvo.asLong());
                    mudar(e, Fase.DECIDINDO);
                    return;
                }
                ItemStack resto = Inserir.inserir(c, mao, Config.PRIORIZAR_PILHAS.get());
                c.setChanged();
                AdaptadorGolem.definirMao(golem, resto.isEmpty() ? ItemStack.EMPTY : resto);
                e.memoria.registrar(e.alvo, c);
                salvar(golem, e);
                if (resto.isEmpty()) {
                    mudar(e, Fase.OCIOSO);
                } else {
                    e.falhas.add(e.alvo.asLong());
                    mudar(e, Fase.DECIDINDO);
                }
            }
            case DEVOLVER -> {
                ItemStack mao = AdaptadorGolem.mao(golem);
                if (mao.isEmpty()) { mudar(e, Fase.OCIOSO); return; }
                ignorar(e, mao, agora);
                if (c != null) {
                    ItemStack resto = Inserir.inserir(c, mao, false);
                    c.setChanged();
                    AdaptadorGolem.definirMao(golem, resto.isEmpty() ? ItemStack.EMPTY : resto);
                }
                largar(level, golem, e);   // se sobrou algo, larga no chao; senao so volta ao ocioso
            }
        }
    }

    // ------------------------------------------------------------------ utilidades

    private static String idItem(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    private static boolean ignorado(EstadoGolem e, ItemStack s, long agora) {
        Long ate = e.ignorados.get(idItem(s));
        return ate != null && ate > agora;
    }

    private static void ignorar(EstadoGolem e, ItemStack s, long agora) {
        e.ignorados.put(idItem(s), agora + Config.IGNORAR_DURACAO_TICKS.get());
    }

    private static boolean bloqueado(EstadoGolem e, BlockPos p, long agora) {
        Long ate = e.bloqueados.get(p.asLong());
        return ate != null && ate > agora;
    }

    private static void bloquear(EstadoGolem e, BlockPos p, long agora) {
        e.bloqueados.put(p.asLong(), agora + Config.BLOQUEIO_TICKS.get());
    }
}
