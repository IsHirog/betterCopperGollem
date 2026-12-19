package br.mod.golemorganizador.golem;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Estado de trabalho de um golem. Vive na memoria; so memoria e overflow sao salvos no mundo. */
public final class EstadoGolem {
    public enum Fase { OCIOSO, DECIDINDO, INDO, ESPERANDO }
    public enum Acao { PEGAR, INSPECIONAR, GUARDAR, DEVOLVER }

    public Fase fase = Fase.OCIOSO;
    public Acao acao = Acao.PEGAR;
    public BlockPos alvo;
    public BlockPos origem;
    public BlockPos overflow;

    public int ticksFase;
    public int espera;
    public int retentativas;
    public int redecisoes;
    public long cooldownAte;

    /** Anti-travamento: posicao de ha 1 s e quantas vezes seguidas nao saiu do lugar. */
    public Vec3 ultimaPos;
    public int semProgresso;

    /** Cache da varredura de baus (cada golem refaz de tempos em tempos). */
    public List<BlockPos> cacheOrigens;
    public List<BlockPos> cacheDestinos;
    public long cacheTick = -100000L;

    /** Por que o golem escolheu o ultimo destino (aparece ao agachar + graveto no golem). */
    public String ultimaDecisao = "(ainda nao decidiu nada)";

    /** Baus que ja falharam para o item atual. */
    public final Set<Long> falhas = new HashSet<>();
    /** Baus inalcancaveis, esquecidos ate o tick indicado. */
    public final Map<Long, Long> bloqueados = new HashMap<>();
    /** Itens devolvidos, ignorados ate o tick indicado. */
    public final Map<String, Long> ignorados = new HashMap<>();

    public MemoriaGolem memoria = new MemoriaGolem();

    public static EstadoGolem carregar(Mob golem) {
        EstadoGolem e = new EstadoGolem();
        e.memoria = MemoriaGolem.ler(Persistencia.ler(golem, "go_memoria"));
        String of = Persistencia.ler(golem, "go_overflow");
        if (!of.isEmpty()) {
            try {
                e.overflow = BlockPos.of(Long.parseLong(of));
            } catch (NumberFormatException ignorado) {
                e.overflow = null;
            }
        }
        return e;
    }
}
