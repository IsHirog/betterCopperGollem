package br.mod.golemorganizador.golem;

import br.mod.golemorganizador.Config;
import br.mod.golemorganizador.GolemOrganizador;
import br.mod.golemorganizador.bau.Baus;
import br.mod.golemorganizador.bau.Colmeia;
import br.mod.golemorganizador.bau.Inserir;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Cerebro do golem. Maquina de estados:
 *  OCIOSO -> acha item no bau de cobre -> INDO -> ESPERANDO -> PEGAR -> DECIDINDO
 *  DECIDINDO -> Pontuador (moldura > empilhar > categoria > parecido > diversos/vazio)
 *            -> (memoria: explora bau desconhecido) -> overflow -> devolve ao bau de cobre
 *  INDO -> ESPERANDO -> GUARDAR -> OCIOSO
 * Regra de ouro: toda saida termina com a mao vazia (guardou, devolveu ou largou). Nunca fica preso.
 */
public final class Controle {
    private static final Map<UUID, EstadoGolem> ESTADOS = new HashMap<>();

    /** Baus que o golem pode considerar agora (candidatos avaliaveis + os que ele ainda nao conhece). */
    public record Cenario(List<Pontuador.Candidato<BlockPos>> candidatos, List<BlockPos> desconhecidos) {}

    private Controle() {}

    // ------------------------------------------------------------------ ciclo de vida

    public static EstadoGolem estado(Mob golem) {
        return ESTADOS.computeIfAbsent(golem.getUUID(), id -> EstadoGolem.carregar(golem));
    }

    public static void remover(Entity e) {
        ESTADOS.remove(e.getUUID());
        if (e.level() instanceof ServerLevel level) Colmeia.liberarTudo(level, e.getUUID());
    }

    /** Ao fechar o mundo: nada de estado estatico vazando para o proximo mundo. */
    public static void limparTudo() {
        ESTADOS.clear();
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
        e.cacheTick = -100000L;
        salvar(golem, e);
    }

    /** Linhas de texto para o graveto no golem. */
    public static List<String> descrever(Mob golem) {
        EstadoGolem e = estado(golem);
        ItemStack mao = AdaptadorGolem.mao(golem);
        List<String> l = new ArrayList<>();
        l.add("Fase: " + e.fase + (e.fase == Fase.OCIOSO ? "" : " (" + e.acao + ")"));
        l.add("Na mao: " + (mao.isEmpty() ? "nada" : mao.getCount() + "x " + idItem(mao)));
        if (e.alvo != null && e.fase != Fase.OCIOSO) {
            l.add("Destino: " + e.alvo.getX() + " " + e.alvo.getY() + " " + e.alvo.getZ());
        }
        l.add("Ultima decisao: " + e.ultimaDecisao);
        l.add("Overflow: " + (e.overflow == null ? "nenhum"
                : e.overflow.getX() + " " + e.overflow.getY() + " " + e.overflow.getZ()));
        l.add("Baus ignorados agora: " + e.bloqueados.size() + " | itens ignorados: " + e.ignorados.size());
        return l;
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

    // ------------------------------------------------------------------ cache de baus

    private static void atualizarCache(ServerLevel level, Mob golem, EstadoGolem e, long agora) {
        if (e.cacheOrigens != null && agora - e.cacheTick < Config.CACHE_VARREDURA_TICKS.get()) return;
        int h = Config.HORIZONTAL_RANGE.get();
        int v = Config.VERTICAL_RANGE.get();
        e.cacheOrigens = Baus.origens(level, golem.blockPosition(), h, v);
        e.cacheDestinos = Baus.destinos(level, golem.blockPosition(), h, v);
        e.cacheTick = agora;
    }

    // ------------------------------------------------------------------ OCIOSO

    private static void ocioso(ServerLevel level, Mob golem, EstadoGolem e) {
        // item na mao (ex.: mundo recarregado no meio do trabalho)
        if (!AdaptadorGolem.mao(golem).isEmpty()) {
            mudar(e, Fase.DECIDINDO);
            return;
        }
        long agora = level.getGameTime();
        if (agora < e.cooldownAte) return;
        e.cooldownAte = agora + Config.INTERVALO_OCIOSO.get();

        e.bloqueados.values().removeIf(t -> t < agora);
        e.ignorados.values().removeIf(t -> t < agora);
        atualizarCache(level, golem, e, agora);

        for (BlockPos o : e.cacheOrigens) {
            if (bloqueado(e, o, agora)) continue;
            Container c = Baus.abrir(level, o);
            if (c == null) {
                Colmeia.remover(level, o);
                continue;
            }
            if (!temItemDisponivel(level, c, e, agora)) continue;
            if (preparar(level, golem, e, o, Acao.PEGAR, ItemStack.EMPTY)) return;
            bloquear(e, o, agora);
        }
    }

    private static boolean temItemDisponivel(ServerLevel level, Container c, EstadoGolem e, long agora) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty() && !ignorado(level, e, s, agora)) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ cenario de decisao

    /**
     * Monta a lista de baus candidatos para um item. Usado pelo golem e pelo comando /golemorganizador testar
     * (nesse caso e == null).
     */
    public static Cenario montarCenario(ServerLevel level, List<BlockPos> posicoes, ItemStack item,
                                        Vec3 de, UUID golemId, EstadoGolem e, long agora) {
        List<Pontuador.Candidato<BlockPos>> cands = new ArrayList<>();
        List<BlockPos> desconhecidos = new ArrayList<>();
        boolean lerLonge = e == null || Config.LER_A_DISTANCIA.get();
        int considerados = 0;

        for (BlockPos p : posicoes) {
            if (considerados >= Config.MAX_CHESTS.get()) break;
            if (e != null && (e.falhas.contains(p.asLong()) || bloqueado(e, p, agora) || p.equals(e.overflow))) continue;

            Container c = Baus.abrir(level, p);
            if (c == null) {
                Colmeia.remover(level, p);
                continue;
            }
            considerados++;

            Colmeia.RegistroBau reg = Colmeia.registro(level, p, c, false);
            if (!lerLonge && !reg.visitado && !e.memoria.conhece(p)) {
                desconhecidos.add(p);
                continue;
            }
            PerfilBau perfil = (lerLonge || reg.visitado) ? reg.perfil : e.memoria.perfil(p);
            int livre = Inserir.capacidade(c, item) - Colmeia.reservadoPorOutros(level, p, golemId);
            double dist = de.distanceToSqr(Vec3.atCenterOf(p));
            cands.add(new Pontuador.Candidato<>(p, perfil, reg.molduras.itens(),
                    reg.molduras.diversos(), livre > 0, dist));
        }
        return new Cenario(cands, desconhecidos);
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
            e.ultimaDecisao = "desistiu depois de varias falhas";
            devolver(level, golem, e, true);
            return;
        }

        atualizarCache(level, golem, e, agora);
        Cenario cen = montarCenario(level, e.cacheDestinos, item, golem.position(), golem.getUUID(), e, agora);
        List<Pontuador.Candidato<BlockPos>> cands = new ArrayList<>(cen.candidatos());
        Pontuador.Decisao<BlockPos> d = Pontuador.decidir(item, cands);

        // modo memoria: antes de se contentar com algo fraco, visita um bau desconhecido para aprender
        if (!Config.LER_A_DISTANCIA.get() && !cen.desconhecidos().isEmpty()
                && (d.alvo() == null || d.nivel() == Pontuador.Nivel.VAZIO || d.nivel() == Pontuador.Nivel.DIVERSOS)) {
            for (BlockPos p : cen.desconhecidos()) {
                if (preparar(level, golem, e, p, Acao.INSPECIONAR, ItemStack.EMPTY)) {
                    e.ultimaDecisao = "explorando um bau desconhecido";
                    return;
                }
                bloquear(e, p, agora);
            }
        }

        // tenta o melhor; se nao der para chegar la, bloqueia e tenta o proximo
        for (int tentativa = 0; tentativa < 6 && d.alvo() != null; tentativa++) {
            BlockPos alvo = d.alvo();
            if (preparar(level, golem, e, alvo, Acao.GUARDAR, item)) {
                e.ultimaDecisao = d.nivel() + ": " + d.motivo();
                depurar(golem, item, e.ultimaDecisao, alvo);
                return;
            }
            bloquear(e, alvo, agora);
            cands.removeIf(c -> c.alvo().equals(alvo));
            d = Pontuador.decidir(item, cands);
        }

        // overflow
        if (e.overflow != null && !e.falhas.contains(e.overflow.asLong()) && !bloqueado(e, e.overflow, agora)) {
            Container c = Baus.abrir(level, e.overflow);
            if (c == null) {                      // bau quebrado: remove o overflow
                Colmeia.remover(level, e.overflow);
                e.overflow = null;
                salvar(golem, e);
            } else if (Inserir.capacidade(c, item) > 0) {
                if (preparar(level, golem, e, e.overflow, Acao.GUARDAR, item)) {
                    e.ultimaDecisao = "OVERFLOW: " + d.motivo();
                    depurar(golem, item, e.ultimaDecisao, e.overflow);
                    return;
                }
                bloquear(e, e.overflow, agora);
            }
        }

        // nada serve: volta ao bau de cobre
        e.ultimaDecisao = "DEVOLVER: " + d.motivo();
        depurar(golem, item, e.ultimaDecisao, null);
        devolver(level, golem, e, true);
    }

    private static void devolver(ServerLevel level, Mob golem, EstadoGolem e, boolean semDestino) {
        ItemStack mao = AdaptadorGolem.mao(golem);
        if (semDestino && !mao.isEmpty() && Config.COMPARTILHAR_IGNORADOS.get()) {
            Colmeia.marcarSemDestino(level, idItem(mao), level.getGameTime() + Config.IGNORAR_DURACAO_TICKS.get());
        }
        BlockPos o = e.origem;
        if (o == null || Baus.abrir(level, o) == null) {
            atualizarCache(level, golem, e, level.getGameTime());
            o = e.cacheOrigens.isEmpty() ? null : e.cacheOrigens.get(0);
        }
        if (o != null && preparar(level, golem, e, o, Acao.DEVOLVER, ItemStack.EMPTY)) {
            e.origem = o;
            return;
        }
        largar(level, golem, e);   // sem origem alcancavel: larga o item no chao, nunca fica preso
    }

    /** Larga o que sobrou no chao e ignora o item por um tempo. */
    private static void largar(ServerLevel level, Mob golem, EstadoGolem e) {
        Colmeia.liberarTudo(level, golem.getUUID());
        ItemStack mao = AdaptadorGolem.mao(golem);
        if (!mao.isEmpty()) {
            ignorar(e, mao, level.getGameTime());
            Containers.dropItemStack(level, golem.getX(), golem.getY(), golem.getZ(), mao.copy());
            AdaptadorGolem.definirMao(golem, ItemStack.EMPTY);
        }
        mudar(e, Fase.OCIOSO);
    }

    private static void depurar(Mob golem, ItemStack item, String motivo, BlockPos alvo) {
        if (!Config.DEPURACAO.get()) return;
        GolemOrganizador.LOGGER.info("[golem {}] {}x {} -> {} ({})", golem.getId(), item.getCount(),
                idItem(item), alvo == null ? "-" : alvo.toShortString(), motivo);
    }

    // ------------------------------------------------------------------ navegacao

    private static double alcance() {
        return Config.ALCANCE_INTERACAO.get();
    }

    /** Distancia entre a caixa do golem e a superficie do bloco (0 = encostado/dentro). */
    private static double lacuna(Mob golem, BlockPos b) {
        AABB g = golem.getBoundingBox();
        double dx = Math.max(Math.max(b.getX() - g.maxX, g.minX - (b.getX() + 1)), 0.0);
        double dy = Math.max(Math.max(b.getY() - g.maxY, g.minY - (b.getY() + 1)), 0.0);
        double dz = Math.max(Math.max(b.getZ() - g.maxZ, g.minZ - (b.getZ() + 1)), 0.0);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static boolean perto(Mob golem, BlockPos alvo) {
        return lacuna(golem, alvo) <= alcance();
    }

    /** Caminho ate uma celula colada no bau (ou, se nao der, ate perto dele). Null se inalcancavel. */
    private static Path caminho(ServerLevel level, Mob golem, BlockPos alvo) {
        Set<BlockPos> celas = Baus.celasDeAcesso(level, alvo);
        Path p = celas.isEmpty()
                ? golem.getNavigation().createPath(alvo, 1)
                : golem.getNavigation().createPath(celas, 1);
        if (p == null) return null;
        if (p.canReach()) return p;
        Node fim = p.getEndNode();
        if (fim == null) return null;
        double d = Vec3.atCenterOf(alvo).distanceTo(new Vec3(fim.x + 0.5, fim.y + 0.5, fim.z + 0.5));
        return d <= 1.6 + alcance() ? p : null;
    }

    private static boolean refazerCaminho(ServerLevel level, Mob golem, EstadoGolem e) {
        if (e.alvo == null) return false;
        Path p = caminho(level, golem, e.alvo);
        if (p == null) return false;
        golem.getNavigation().moveTo(p, 1.0);
        return true;
    }

    /** Define o alvo e comeca a andar. False se o bau nao e alcancavel. */
    private static boolean preparar(ServerLevel level, Mob golem, EstadoGolem e, BlockPos alvo, Acao acao, ItemStack carga) {
        if (!perto(golem, alvo)) {
            Path p = caminho(level, golem, alvo);
            if (p == null) return false;
            golem.getNavigation().moveTo(p, 1.0);
        }
        Colmeia.liberarTudo(level, golem.getUUID());
        if (acao == Acao.GUARDAR) Colmeia.reservar(level, alvo, golem.getUUID(), carga);
        e.alvo = alvo;
        e.acao = acao;
        e.ultimaPos = null;
        e.semProgresso = 0;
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

        // reserva viva enquanto anda
        if (e.acao == Acao.GUARDAR && e.ticksFase % 200 == 0) {
            Colmeia.reservar(level, e.alvo, golem.getUUID(), AdaptadorGolem.mao(golem));
        }

        // travado no lugar? (checa a cada 1 s)
        if (e.ticksFase % 20 == 0) {
            Vec3 pos = golem.position();
            if (e.ultimaPos != null && pos.distanceToSqr(e.ultimaPos) < 0.04) e.semProgresso++;
            else e.semProgresso = 0;
            e.ultimaPos = pos;
            if (e.semProgresso >= 3) {
                e.semProgresso = 0;
                if (++e.retentativas > 3 || !refazerCaminho(level, golem, e)) {
                    falhaDeCaminho(level, golem, e);
                    return;
                }
            }
        }

        if (golem.getNavigation().isDone()) {
            if (++e.retentativas > 3 || !refazerCaminho(level, golem, e)) {
                falhaDeCaminho(level, golem, e);
                return;
            }
        }
        golem.getLookControl().setLookAt(Vec3.atCenterOf(e.alvo));
    }

    private static void falhaDeCaminho(ServerLevel level, Mob golem, EstadoGolem e) {
        golem.getNavigation().stop();
        Colmeia.liberarTudo(level, golem.getUUID());
        BlockPos alvo = e.alvo;
        if (alvo != null) bloquear(e, alvo, level.getGameTime());
        switch (e.acao) {
            case PEGAR -> mudar(e, Fase.OCIOSO);
            case DEVOLVER -> largar(level, golem, e);
            default -> {
                if (alvo != null) e.falhas.add(alvo.asLong());
                e.redecisoes++;
                mudar(e, Fase.DECIDINDO);
            }
        }
    }

    private static void esperando(ServerLevel level, Mob golem, EstadoGolem e) {
        if (e.alvo == null) {
            mudar(e, AdaptadorGolem.mao(golem).isEmpty() ? Fase.OCIOSO : Fase.DECIDINDO);
            return;
        }
        // empurrado para longe do bau durante a espera: volta a andar
        if (!perto(golem, e.alvo)) {
            if (++e.retentativas > 4 || !refazerCaminho(level, golem, e)) {
                falhaDeCaminho(level, golem, e);
                return;
            }
            e.fase = Fase.INDO;
            e.ticksFase = 0;
            return;
        }
        golem.getLookControl().setLookAt(Vec3.atCenterOf(e.alvo));
        if (--e.espera > 0) return;
        executar(level, golem, e);
    }

    // ------------------------------------------------------------------ acoes

    private static void executar(ServerLevel level, Mob golem, EstadoGolem e) {
        long agora = level.getGameTime();
        Container c = e.alvo == null ? null : Baus.abrir(level, e.alvo);

        switch (e.acao) {
            case PEGAR -> {
                if (c == null) {
                    mudar(e, Fase.OCIOSO);
                    return;
                }
                ItemStack carga = ItemStack.EMPTY;
                int limite = Config.CARRY_SIZE.get();
                for (int i = 0; i < c.getContainerSize(); i++) {
                    ItemStack s = c.getItem(i);
                    if (s.isEmpty() || ignorado(level, e, s, agora)) continue;
                    if (carga.isEmpty()) {
                        limite = Math.min(limite, s.getMaxStackSize());
                        carga = c.removeItem(i, Math.min(s.getCount(), limite));
                        if (!Config.LOTE_ATIVO.get() || carga.getCount() >= limite) break;
                    } else if (ItemStack.isSameItemSameComponents(s, carga) && carga.getCount() < limite) {
                        int n = Math.min(s.getCount(), limite - carga.getCount());
                        ItemStack extra = c.removeItem(i, n);
                        carga.grow(extra.getCount());
                        if (carga.getCount() >= limite) break;
                    }
                }
                if (carga.isEmpty()) {
                    mudar(e, Fase.OCIOSO);
                    return;
                }
                c.setChanged();
                AdaptadorGolem.definirMao(golem, carga);
                e.origem = e.alvo;
                e.falhas.clear();
                e.redecisoes = 0;
                mudar(e, Fase.DECIDINDO);
            }
            case INSPECIONAR -> {
                if (c != null) {
                    e.memoria.registrar(e.alvo, c);
                    Colmeia.registro(level, e.alvo, c, true);
                    Colmeia.marcarVisitado(level, e.alvo);
                    salvar(golem, e);
                } else if (e.alvo != null) {
                    e.falhas.add(e.alvo.asLong());
                }
                mudar(e, Fase.DECIDINDO);
            }
            case GUARDAR -> {
                ItemStack mao = AdaptadorGolem.mao(golem);
                Colmeia.liberarTudo(level, golem.getUUID());
                if (c == null || mao.isEmpty()) {
                    if (e.alvo != null) e.falhas.add(e.alvo.asLong());
                    mudar(e, mao.isEmpty() ? Fase.OCIOSO : Fase.DECIDINDO);
                    return;
                }
                ItemStack resto = Inserir.inserir(c, mao, Config.PRIORIZAR_PILHAS.get());
                c.setChanged();
                AdaptadorGolem.definirMao(golem, resto.isEmpty() ? ItemStack.EMPTY : resto);
                e.memoria.registrar(e.alvo, c);
                Colmeia.registro(level, e.alvo, c, true);
                Colmeia.marcarVisitado(level, e.alvo);
                salvar(golem, e);
                if (resto.isEmpty()) {
                    e.cooldownAte = 0;           // ja procura o proximo trabalho
                    mudar(e, Fase.OCIOSO);
                } else {
                    e.falhas.add(e.alvo.asLong());
                    mudar(e, Fase.DECIDINDO);
                }
            }
            case DEVOLVER -> {
                ItemStack mao = AdaptadorGolem.mao(golem);
                if (mao.isEmpty()) {
                    mudar(e, Fase.OCIOSO);
                    return;
                }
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

    private static boolean ignorado(ServerLevel level, EstadoGolem e, ItemStack s, long agora) {
        Long ate = e.ignorados.get(idItem(s));
        if (ate != null && ate > agora) return true;
        return Colmeia.semDestino(level, idItem(s));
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
