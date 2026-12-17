package br.mod.golemorganizador.golem;

import net.minecraft.world.entity.Entity;

/** Guarda textos simples nos dados persistentes da entidade (salvos junto com o mundo). */
public final class Persistencia {

    public static String ler(Entity e, String chave) {
        return e.getPersistentData().getStringOr(chave, "");
    }

    public static void gravar(Entity e, String chave, String valor) {
        e.getPersistentData().putString(chave, valor);
    }

    public static boolean lerBool(Entity e, String chave) {
        return e.getPersistentData().getBooleanOr(chave, false);
    }

    public static void gravarBool(Entity e, String chave, boolean valor) {
        e.getPersistentData().putBoolean(chave, valor);
    }

    private Persistencia() {}
}
