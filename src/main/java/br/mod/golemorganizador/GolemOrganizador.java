package br.mod.golemorganizador;

import br.mod.golemorganizador.evento.Eventos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(GolemOrganizador.MOD_ID)
public class GolemOrganizador {
    public static final String MOD_ID = "golemorganizador";

    public GolemOrganizador(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        NeoForge.EVENT_BUS.register(Eventos.class);
    }
}
