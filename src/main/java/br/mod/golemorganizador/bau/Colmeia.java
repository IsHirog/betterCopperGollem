package br.mod.golemorganizador.bau;

import br.mod.golemorganizador.categoria.PerfilBau;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Consciencia em colmeia compartilhada entre todos os golems da mesma dimensao.
 * Mantem o catalogo de baus conhecidos e reservas em tempo real para evitar
 * que dois golems corram atras do mesmo destino ou lotem o mesmo bau.
 */
public final class Colmeia {
    private static final long RESERVA_TTL_TICKS = 200L; // 10 segundos

    public static final class RegistroBau {
        public final BlockPos pos;
        public PerfilBau perfil;
        public Molduras molduras;
        public long ultimoScanTick;
        public boolean cheio;

        public RegistroBau(BlockPos pos, PerfilBau perfil, Molduras molduras, long tick, boolean cheio) {
            this.pos = pos;
            this.perfil = perfil;
            this.molduras = molduras;
            this.ultimoScanTick = tick;
            this.cheio = cheio;
        }
    }

    private static final class Reserva {
        final UUID golem;
        final long expiraTick;

        Reserva(UUID golem, long expiraTick) {
            this.golem = golem;
            this.expiraTick = expiraTick;
        }
    }

    private static final class DadosDimensao {
        final Map<BlockPos, RegistroBau> baus = new HashMap<>();
        final Map<BlockPos, Reserva> reservas = new HashMap<>();
    }

    private static final Map<ResourceKey<Level>, DadosDimensao> POR_DIMENSAO = new HashMap<>();

    private static DadosDimensao dados(ServerLevel level) {
        return POR_DIMENSAO.computeIfAbsent(level.dimension(), k -> new DadosDimensao());
    }

    /** Atualiza (ou cria) o registro de um bau na colmeia. Usa sempre a posicao canonica. */
    public static RegistroBau atualizarBau(ServerLevel level, BlockPos pos, Container container) {
        BlockPos canon = Baus.canonico(level, pos).immutable();
        DadosDimensao d = dados(level);
        long agora = level.getGameTime();

        PerfilBau perfil = PerfilBau.de(container);
        Molduras molduras = Molduras.ler(level, canon);
        boolean cheio = true;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack s = container.getItem(i);
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) {
                cheio = false;
                break;
            }
        }

        RegistroBau reg = d.baus.get(canon);
        if (reg == null) {
            reg = new RegistroBau(canon, perfil, molduras, agora, cheio);
            d.baus.put(canon, reg);
        } else {
            reg.perfil = perfil;
            reg.molduras = molduras;
            reg.ultimoScanTick = agora;
            reg.cheio = cheio;
        }
        return reg;
    }

    /** Remove um bau da colmeia (ex.: se o jogador quebrou). */
    public static void removerBau(ServerLevel level, BlockPos pos) {
        BlockPos canon = Baus.canonico(level, pos);
        DadosDimensao d = dados(level);
        d.baus.remove(canon);
        d.reservas.remove(canon);
    }

    /** Retorna todos os baus conhecidos pela colmeia dentro do raio informado. */
    public static List<RegistroBau> bausProximos(ServerLevel level, BlockPos centro, int raioH, int raioV) {
        DadosDimensao d = dados(level);
        List<RegistroBau> r = new ArrayList<>();
        for (RegistroBau reg : d.baus.values()) {
            BlockPos p = reg.pos;
            if (Math.abs(p.getX() - centro.getX()) <= raioH
                    && Math.abs(p.getZ() - centro.getZ()) <= raioH
                    && Math.abs(p.getY() - centro.getY()) <= raioV) {
                r.add(reg);
            }
        }
        return r;
    }

    /** Reserva um bau para um golem durante RESERVA_TTL_TICKS. */
    public static void reservar(ServerLevel level, BlockPos pos, UUID golemId) {
        BlockPos canon = Baus.canonico(level, pos).immutable();
        DadosDimensao d = dados(level);
        d.reservas.put(canon, new Reserva(golemId, level.getGameTime() + RESERVA_TTL_TICKS));
    }

    /** Libera a reserva feita por um golem (ao chegar ou cancelar). */
    public static void liberar(ServerLevel level, BlockPos pos, UUID golemId) {
        BlockPos canon = Baus.canonico(level, pos);
        DadosDimensao d = dados(level);
        Reserva r = d.reservas.get(canon);
        if (r != null && r.golem.equals(golemId)) {
            d.reservas.remove(canon);
        }
    }

    /** Retorna true se outro golem estiver indo para este bau agora. */
    public static boolean reservadoPorOutro(ServerLevel level, BlockPos pos, UUID golemId) {
        BlockPos canon = Baus.canonico(level, pos);
        DadosDimensao d = dados(level);
        Reserva r = d.reservas.get(canon);
        if (r == null) return false;
        if (r.expiraTick < level.getGameTime()) {
            d.reservas.remove(canon);
            return false;
        }
        return !r.golem.equals(golemId);
    }

    /** Retorna o UUID do golem que reservou o bau (ou null se livre/expirado). */
    public static UUID quemReservou(ServerLevel level, BlockPos pos) {
        BlockPos canon = Baus.canonico(level, pos);
        DadosDimensao d = dados(level);
        Reserva r = d.reservas.get(canon);
        if (r == null) return null;
        if (r.expiraTick < level.getGameTime()) {
            d.reservas.remove(canon);
            return null;
        }
        return r.golem;
    }

    public static RegistroBau buscar(ServerLevel level, BlockPos pos) {
        return dados(level).baus.get(Baus.canonico(level, pos));
    }

    private Colmeia() {}
}