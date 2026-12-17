package br.mod.golemorganizador.evento;

import br.mod.golemorganizador.Config;
import br.mod.golemorganizador.bau.Baus;
import br.mod.golemorganizador.bau.Colmeia;
import br.mod.golemorganizador.bau.Molduras;
import br.mod.golemorganizador.categoria.PerfilBau;
import br.mod.golemorganizador.golem.AdaptadorGolem;
import br.mod.golemorganizador.golem.Controle;
import br.mod.golemorganizador.golem.EstadoGolem;
import br.mod.golemorganizador.livro.Livro;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Todos os eventos do mod (registrado em GolemOrganizador). */
public final class Eventos {
    private static final int SELECAO_TICKS = 600;   // 30 s

    private static final class Selecao {
        final Set<UUID> golems = new HashSet<>();
        long expira;
    }

    private static final Map<UUID, Selecao> SELECOES = new HashMap<>();

    private Eventos() {}

    // ------------------------------------------------------------------ golem

    @SubscribeEvent
    public static void aoEntrar(EntityJoinLevelEvent ev) {
        if (ev.getLevel().isClientSide()) return;
        if (!Config.ATIVO.get()) return;
        if (ev.getEntity() instanceof Mob m && AdaptadorGolem.ehGolemDeCobre(m)) {
            Controle.aoEntrar(m);
        }
    }

    @SubscribeEvent
    public static void aoSair(EntityLeaveLevelEvent ev) {
        if (ev.getLevel().isClientSide()) return;
        if (AdaptadorGolem.ehGolemDeCobre(ev.getEntity())) Controle.remover(ev.getEntity());
    }

    @SubscribeEvent
    public static void aoTick(EntityTickEvent.Post ev) {
        Entity e = ev.getEntity();
        if (e.level().isClientSide()) return;
        if (e instanceof Mob m && AdaptadorGolem.ehGolemDeCobre(m)) Controle.tick(m);
    }

    // ------------------------------------------------------------------ interacao com o golem

    /** Agachar + mao vazia = esquecer. Agachar + redstone = selecionar para overflow. */
    @SubscribeEvent
    public static void aoInteragirEntidade(PlayerInteractEvent.EntityInteract ev) {
        if (ev.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(ev.getTarget() instanceof Mob golem) || !AdaptadorGolem.ehGolemDeCobre(golem)) return;
        Player p = ev.getEntity();
        if (!p.isShiftKeyDown()) return;
        ItemStack mao = p.getMainHandItem();
        boolean vazia = mao.isEmpty();
        boolean redstone = mao.is(Items.REDSTONE);
        if (!vazia && !redstone) return;

        ev.setCancellationResult(InteractionResult.SUCCESS);
        ev.setCanceled(true);
        if (ev.getLevel().isClientSide()) return;
        ServerLevel level = (ServerLevel) ev.getLevel();

        if (vazia) {
            Controle.esquecer(golem);
            p.sendSystemMessage(Component.literal("Golem: memoria e overflow apagados."));
            return;
        }

        long agora = level.getGameTime();
        Selecao s = SELECOES.get(p.getUUID());
        if (s == null || s.expira < agora) {
            s = new Selecao();
            SELECOES.put(p.getUUID(), s);
        }
        s.expira = agora + SELECAO_TICKS;
        s.golems.add(golem.getUUID());

        BlockPos of = Controle.estado(golem).overflow;
        String atual = of == null ? "sem bau de overflow ainda"
                : "overflow atual em " + of.getX() + " " + of.getY() + " " + of.getZ();
        p.sendSystemMessage(Component.literal("Golem selecionado (" + s.golems.size() + "), " + atual
                + ". Clique com redstone num bau ou barril em ate 30 s."));
    }

    // ------------------------------------------------------------------ cliques em blocos

    @SubscribeEvent
    public static void aoClicarBloco(PlayerInteractEvent.RightClickBlock ev) {
        if (ev.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(ev.getLevel() instanceof ServerLevel level)) return;
        Player p = ev.getEntity();
        ItemStack mao = p.getMainHandItem();
        BlockPos pos = ev.getPos();

        // --- definir overflow
        if (mao.is(Items.REDSTONE)) {
            Selecao s = SELECOES.get(p.getUUID());
            if (s == null || s.expira < level.getGameTime()) return;

            cancelar(ev);
            BlockState estado = level.getBlockState(pos);
            Container c = Baus.abrir(level, pos);
            if (c == null || Baus.ehOrigem(estado)) {
                p.sendSystemMessage(Component.literal("Isso nao serve como overflow (use um bau, barril ou shulker)."));
                return;
            }
            BlockPos canon = Baus.canonico(level, pos);
            int n = 0;
            for (UUID id : s.golems) {
                Entity g = level.getEntity(id);
                if (g instanceof Mob m && AdaptadorGolem.ehGolemDeCobre(m)) {
                    EstadoGolem e = Controle.estado(m);
                    e.overflow = canon;
                    Controle.salvar(m, e);
                    n++;
                }
            }
            SELECOES.remove(p.getUUID());
            p.sendSystemMessage(Component.literal("Overflow definido para " + n + " golem(s)."));
            return;
        }

        // --- depuracao: agachar + graveto no bau
        if (mao.is(Items.STICK) && p.isShiftKeyDown()) {
            Container c = Baus.abrir(level, pos);
            if (c == null) return;
            cancelar(ev);
            BlockPos canon = Baus.canonico(level, pos);
            PerfilBau perfil = PerfilBau.de(c);
            Molduras m = Molduras.ler(level, canon);
            Colmeia.RegistroBau reg = Colmeia.atualizarBau(level, canon, c);
            UUID reserva = Colmeia.quemReservou(level, canon);

            p.sendSystemMessage(Component.literal("Categorias deste bau: " + perfil.resumo()));
            p.sendSystemMessage(Component.literal("Molduras: " + m.itens().size() + " item(ns)"
                    + (m.diversos() ? ", marcado como DIVERSOS" : "")));
            p.sendSystemMessage(Component.literal("Colmeia: pos canonica " + canon.getX() + " " + canon.getY() + " " + canon.getZ()
                    + (reg.cheio ? " [CHEIO]" : " [COM ESPACO]")
                    + (reserva != null ? " | Reservado por golem" : " | Livre")));
        }
    }

    private static void cancelar(PlayerInteractEvent.RightClickBlock ev) {
        ev.setCancellationResult(InteractionResult.SUCCESS);
        ev.setCanceled(true);
    }

    // ------------------------------------------------------------------ livro e comando

    @SubscribeEvent
    public static void aoLogar(PlayerEvent.PlayerLoggedInEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer sp)) return;
        CompoundTag dados = sp.getPersistentData();
        if (dados.getBooleanOr("golemorg_livro", false)) return;
        dados.putBoolean("golemorg_livro", true);
        Livro.dar(sp);
    }

    @SubscribeEvent
    public static void aoRegistrarComandos(RegisterCommandsEvent ev) {
        ev.getDispatcher().register(Commands.literal("golemorganizador")
                .then(Commands.literal("livro").executes(ctx -> {
                    ServerPlayer jogador = ctx.getSource().getPlayerOrException();
                    Livro.dar(jogador);
                    return 1;
                })));
    }
}