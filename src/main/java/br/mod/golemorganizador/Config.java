package br.mod.golemorganizador;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Todas as configuracoes. Arquivo gerado em config/golemorganizador-common.toml */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    // --- geral ---
    public static final ModConfigSpec.BooleanValue ATIVO;
    public static final ModConfigSpec.IntValue CARRY_SIZE;
    public static final ModConfigSpec.IntValue HORIZONTAL_RANGE;
    public static final ModConfigSpec.IntValue VERTICAL_RANGE;
    public static final ModConfigSpec.IntValue MAX_CHESTS;
    public static final ModConfigSpec.IntValue TEMPO_INTERACAO;
    public static final ModConfigSpec.DoubleValue ALCANCE_INTERACAO;
    public static final ModConfigSpec.IntValue INTERVALO_OCIOSO;
    public static final ModConfigSpec.DoubleValue VELOCIDADE;
    public static final ModConfigSpec.DoubleValue VIDA_MAXIMA;

    // --- recipientes ---
    public static final ModConfigSpec.BooleanValue BARRIS;
    public static final ModConfigSpec.BooleanValue SHULKERS;
    public static final ModConfigSpec.BooleanValue MODDED;

    // --- decisao ---
    public static final ModConfigSpec.BooleanValue INFERENCIA_ATIVA;
    public static final ModConfigSpec.BooleanValue LER_A_DISTANCIA;
    public static final ModConfigSpec.BooleanValue PRIORIZAR_PILHAS;
    public static final ModConfigSpec.BooleanValue PERMITIR_BAU_VAZIO;
    public static final ModConfigSpec.DoubleValue PESO_ITEM_IGUAL;
    public static final ModConfigSpec.DoubleValue PESO_CATEGORIA;
    public static final ModConfigSpec.DoubleValue PESO_FORCADO;
    public static final ModConfigSpec.DoubleValue PONTUACAO_MINIMA;

    // --- trava anti-preso ---
    public static final ModConfigSpec.IntValue IGNORAR_DURACAO_TICKS;
    public static final ModConfigSpec.IntValue TEMPO_LIMITE;
    public static final ModConfigSpec.IntValue BLOQUEIO_TICKS;

    static {
        B.push("geral");
        ATIVO = B.comment("Liga/desliga o mod (golens ja carregados so voltam ao normal ao recarregar o mundo)")
                .define("ativo", true);
        CARRY_SIZE = B.comment("Quantos itens o golem carrega de uma vez")
                .defineInRange("carry_size", 16, 1, 64);
        HORIZONTAL_RANGE = B.comment("Alcance horizontal de busca por baus, em blocos")
                .defineInRange("horizontal_range", 64, 4, 256);
        VERTICAL_RANGE = B.comment("Alcance vertical de busca por baus, em blocos")
                .defineInRange("vertical_range", 16, 2, 128);
        MAX_CHESTS = B.comment("Quantos baus (os mais proximos) o golem considera por decisao")
                .defineInRange("max_chests", 24, 1, 500);
        TEMPO_INTERACAO = B.comment("Tempo parado diante de um bau, em ticks (20 = 1 s)")
                .defineInRange("tempo_interacao", 40, 1, 300);
        ALCANCE_INTERACAO = B.comment("Alcance do golem em blocos. Acima de 1 ele alcanca baus atras de paredes finas")
                .defineInRange("alcance_interacao", 1.0, 0.5, 8.0);
        INTERVALO_OCIOSO = B.comment("De quantos em quantos ticks o golem parado procura trabalho")
                .defineInRange("intervalo_ocioso", 20, 5, 200);
        VELOCIDADE = B.comment("Multiplicador de velocidade, aplicado so a golens novos")
                .defineInRange("velocidade", 1.0, 0.5, 5.0);
        VIDA_MAXIMA = B.comment("Vida maxima, aplicada so a golens novos")
                .defineInRange("vida_maxima", 12.0, 6.0, 64.0);
        B.pop();

        B.push("recipientes");
        BARRIS = B.comment("Golens guardam em barris").define("barris", true);
        SHULKERS = B.comment("Golens guardam em caixas shulker").define("shulkers", true);
        MODDED = B.comment("Golens guardam em recipientes de outros mods (blocos que sao container)")
                .define("modded", true);
        B.pop();

        B.push("decisao");
        INFERENCIA_ATIVA = B.comment("Inferir a categoria do bau pelo conteudo dele")
                .define("inferencia_ativa", true);
        LER_A_DISTANCIA = B.comment("true: o golem sabe o conteudo de todos os baus no alcance. false: so conhece os que visitou (memoria) e explora os novos")
                .define("ler_a_distancia", true);
        PRIORIZAR_PILHAS = B.comment("Completar pilhas existentes antes de usar slot vazio")
                .define("priorizar_pilhas", true);
        PERMITIR_BAU_VAZIO = B.comment("Se nenhum bau for adequado, usar um bau vazio")
                .define("permitir_bau_vazio", true);
        PESO_ITEM_IGUAL = B.comment("Pontos quando o bau ja tem o mesmo item")
                .defineInRange("peso_item_igual", 100.0, 0.0, 1000.0);
        PESO_CATEGORIA = B.comment("Pontos maximos por categoria em comum (vezes a fatia da categoria no bau, de 0 a 1)")
                .defineInRange("peso_categoria", 60.0, 0.0, 1000.0);
        PESO_FORCADO = B.comment("Pontos extras quando uma moldura do bau combina com o item")
                .defineInRange("peso_forcado", 200.0, 0.0, 1000.0);
        PONTUACAO_MINIMA = B.comment("Abaixo disso o bau nao e considerado adequado")
                .defineInRange("pontuacao_minima", 15.0, 0.0, 1000.0);
        B.pop();

        B.push("anti_preso");
        IGNORAR_DURACAO_TICKS = B.comment("Quanto tempo um item devolvido e ignorado (1200 = 60 s)")
                .defineInRange("ignorar_duracao_ticks", 1200, 100, 24000);
        TEMPO_LIMITE = B.comment("Tempo maximo andando ate um bau antes de desistir, em ticks")
                .defineInRange("tempo_limite", 900, 100, 6000);
        BLOQUEIO_TICKS = B.comment("Por quanto tempo um bau inalcancavel e esquecido, em ticks")
                .defineInRange("bloqueio_ticks", 2400, 100, 72000);
        B.pop();
    }

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}
}
