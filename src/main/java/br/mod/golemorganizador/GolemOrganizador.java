package br.mod.golemorganizador;

import br.mod.golemorganizador.evento.Eventos;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(GolemOrganizador.MOD_ID)
public class GolemOrganizador {
    public static final String MOD_ID = "golemorganizador";
    public static final Logger LOGGER = LogUtils.getLogger();

    public GolemOrganizador(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SYNCED, Config.SPEC);
        NeoForge.EVENT_BUS.register(Eventos.class);
    }
}
