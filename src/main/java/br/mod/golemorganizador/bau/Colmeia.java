package br.mod.golemorganizador.bau;

import br.mod.golemorganizador.Config;
import br.mod.golemorganizador.categoria.PerfilBau;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Consciencia em colmeia: tudo que os golens da MESMA dimensao compartilham.
 *  - catalogo de baus (perfil e molduras em cache, para nao reler o bau a cada decisao)
 *  - reservas de ESPACO: o golem reserva "N itens" num bau; ninguem e proibido de ir ao mesmo bau,
 *    mas o espaco reservado por outros e descontado (assim o bau certo continua sendo o certo
 *    para todos, ate encher)
 *  - itens "sem destino" compartilhados (se um golem descobriu que nada serve, os outros nao tentam de novo)
 */
public final class Colmeia {
    private static final long PERFIL_TTL = 20L;     // ticks
    private static final long MOLDURA_TTL = 60L;    // ticks

    public static final class RegistroBau {
        public final BlockPos pos;
        public PerfilBau perfil;
        public Molduras molduras;
        public long perfilTick = -100000L;
        public long molduraTick = -100000L;
        public boolean cheio;
        public boolean visitado;

        RegistroBau(BlockPos pos) {
            this.pos = pos;
        }
    }

    private static final class Reserva {
        final UUID golem;
        final long expira;
        final String item;
        final int quantidade;

        Reserva(UUID golem, long expira, String item, int quantidade) {
            this.golem = golem;
            this.expira = expira;
            this.item = item;
            this.quantidade = quantidade;
        }
    }

    private static final class DadosDimensao {
        final Map<BlockPos, RegistroBau> baus = new HashMap<>();
        final Map<BlockPos, List<Reserva>> reservas = new HashMap<>();
        final Map<String, Long> semDestino = new HashMap<>();
    }

    private static final Map<ResourceKey<Level>, DadosDimensao> POR_DIMENSAO = new HashMap<>();

    private Colmeia() {}

    private static DadosDimensao dados(ServerLevel level) {
        return POR_DIMENSAO.computeIfAbsent(level.dimension(), k -> new DadosDimensao());
    }

    private static String idItem(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    // ------------------------------------------------------------------ catalogo

    /** Registro do bau (posicao canonica). Perfil e molduras vem de cache, salvo se 'forcar'. */
    public static RegistroBau registro(ServerLevel level, BlockPos pos, Container c, boolean forcar) {
        BlockPos canon = Baus.canonico(level, pos).immutable();
        DadosDimensao d = dados(level);
        long agora = level.getGameTime();

        RegistroBau reg = d.baus.computeIfAbsent(canon, RegistroBau::new);
        if (forcar || reg.perfil == null || agora - reg.perfilTick >= PERFIL_TTL) {
            reg.perfil = PerfilBau.de(c);
            reg.cheio = calcularCheio(c);
            reg.perfilTick = agora;
        }
        if (forcar || reg.molduras == null || agora - reg.molduraTick >= MOLDURA_TTL) {
            reg.molduras = Molduras.ler(level, canon);
            reg.molduraTick = agora;
        }
        return reg;
    }

    private static boolean calcularCheio(Container c) {
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty() || s.getCount() < s.getMaxStackSize()) return false;
        }
        return true;
    }

    public static void marcarVisitado(ServerLevel level, BlockPos pos) {
        RegistroBau reg = dados(level).baus.get(Baus.canonico(level, pos));
        if (reg != null) reg.visitado = true;
    }

    public static void remover(ServerLevel level, BlockPos pos) {
        BlockPos canon = Baus.canonico(level, pos);
        DadosDimensao d = dados(level);
        d.baus.remove(canon);
        d.reservas.remove(canon);
    }

    // ------------------------------------------------------------------ reservas de espaco

    /** Reserva espaco para 'carga' no bau. Uma reserva por golem e por bau (a nova substitui a antiga). */
    public static void reservar(ServerLevel level, BlockPos pos, UUID golemId, ItemStack carga) {
        if (carga.isEmpty()) return;
        BlockPos canon = Baus.canonico(level, pos).immutable();
        List<Reserva> lista = dados(level).reservas.computeIfAbsent(canon, k -> new ArrayList<>());
        lista.removeIf(r -> r.golem.equals(golemId));
        lista.add(new Reserva(golemId, level.getGameTime() + Config.RESERVA_TTL_TICKS.get(),
                idItem(carga), carga.getCount()));
    }

    /** Libera todas as reservas de um golem (ao chegar, falhar, largar ou sair do mundo). */
    public static void liberarTudo(ServerLevel level, UUID golemId) {
        Iterator<Map.Entry<BlockPos, List<Reserva>>> it = dados(level).reservas.entrySet().iterator();
        while (it.hasNext()) {
            List<Reserva> lista = it.next().getValue();
            lista.removeIf(r -> r.golem.equals(golemId));
            if (lista.isEmpty()) it.remove();
        }
    }

    /** Quantos itens OUTROS golens ja reservaram neste bau (golemId null = conta todos). */
    public static int reservadoPorOutros(ServerLevel level, BlockPos pos, UUID golemId) {
        BlockPos canon = Baus.canonico(level, pos);
        List<Reserva> lista = dados(level).reservas.get(canon);
        if (lista == null) return 0;
        long agora = level.getGameTime();
        lista.removeIf(r -> r.expira < agora);
        int total = 0;
        for (Reserva r : lista) {
            if (golemId == null || !r.golem.equals(golemId)) total += r.quantidade;
        }
        return total;
    }

    /** Texto para depuracao: quem reservou o que neste bau. */
    public static String descreverReservas(ServerLevel level, BlockPos pos) {
        BlockPos canon = Baus.canonico(level, pos);
        List<Reserva> lista = dados(level).reservas.get(canon);
        if (lista == null) return "livre";
        long agora = level.getGameTime();
        lista.removeIf(r -> r.expira < agora);
        if (lista.isEmpty()) return "livre";
        int total = 0;
        for (Reserva r : lista) total += r.quantidade;
        return lista.size() + " golem(s) a caminho com " + total + " item(ns)";
    }

    // ------------------------------------------------------------------ itens sem destino (compartilhado)

    public static boolean semDestino(ServerLevel level, String itemId) {
        if (!Config.COMPARTILHAR_IGNORADOS.get()) return false;
        Long ate = dados(level).semDestino.get(itemId);
        return ate != null && ate > level.getGameTime();
    }

    public static void marcarSemDestino(ServerLevel level, String itemId, long ate) {
        dados(level).semDestino.put(itemId, ate);
    }

    // ------------------------------------------------------------------ diagnostico

    public static String estatisticas(ServerLevel level) {
        DadosDimensao d = dados(level);
        long agora = level.getGameTime();
        int reservas = 0;
        for (List<Reserva> l : d.reservas.values()) {
            for (Reserva r : l) if (r.expira >= agora) reservas++;
        }
        d.semDestino.values().removeIf(t -> t < agora);
        return "baus catalogados: " + d.baus.size() + " | reservas ativas: " + reservas
                + " | itens sem destino agora: " + d.semDestino.size();
    }

    /** Esquece tudo (ao fechar o mundo). */
    public static void limparTudo() {
        POR_DIMENSAO.clear();
    }
}
