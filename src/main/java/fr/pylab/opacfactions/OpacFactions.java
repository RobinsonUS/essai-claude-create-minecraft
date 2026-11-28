package fr.pylab.opacfactions;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import xaero.pac.common.event.api.v2.OPACServerAddonRegisterEvent;

@Mod(OpacFactions.MOD_ID)
public final class OpacFactions {

    public static final String MOD_ID = "opacfactions";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final TicketController TICKETS =
            new TicketController(ResourceLocation.fromNamespaceAndPath(MOD_ID, "faction_forceload"));

    private int tickCounter;

    public OpacFactions(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, FactionConfig.SPEC);
        modBus.addListener(this::onRegisterTickets);
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(new ChatPrompts());
    }

    private void onRegisterTickets(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    @SubscribeEvent
    public void onOpacAddonRegister(OPACServerAddonRegisterEvent event) {
        event.getContext().getChunkAccessOverriderManagerAPI().register(new FactionAccessOverrider());
        LOGGER.info("[OPAC Factions] Addon enregistre aupres d'OPAC");
    }

    @SubscribeEvent
    public void onServerAboutToStart(ServerAboutToStartEvent event) {
        FactionManager.start(event.getServer());
    }

    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        FactionManager m = FactionManager.get();
        if (m == null)
            return;
        m.restoreForceloads();
        try {
            m.all().forEach(m::applyClaimLook);
        } catch (RuntimeException e) {
            LOGGER.warn("[OPAC Factions] Impossible d'appliquer le nom et la couleur des claims : {}", e.toString());
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        FactionManager.stop();
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        FactionCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        FactionManager m = FactionManager.get();
        if (m != null && event.getEntity() instanceof ServerPlayer p)
            m.onLogin(p);
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        if (++tickCounter < 6000)
            return;
        tickCounter = 0;
        FactionManager m = FactionManager.get();
        if (m != null)
            m.periodic();
    }
}
