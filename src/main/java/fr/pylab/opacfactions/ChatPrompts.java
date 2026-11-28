package fr.pylab.opacfactions;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Saisie de texte : le prochain message du joueur dans le chat est capture (et n'est pas envoye aux autres). */
public final class ChatPrompts {

    private static final Map<UUID, Consumer<String>> PENDING = new HashMap<>();

    public static void ask(ServerPlayer p, String question, Consumer<String> onAnswer) {
        p.closeContainer();
        PENDING.put(p.getUUID(), onAnswer);
        p.sendSystemMessage(FactionActions.prefix()
                .append(Component.literal(question + " ").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("(ecris \"cancel\" pour annuler)").withStyle(ChatFormatting.GRAY)));
    }

    @SubscribeEvent
    public void onChat(ServerChatEvent event) {
        ServerPlayer p = event.getPlayer();
        Consumer<String> handler = PENDING.remove(p.getUUID());
        if (handler == null)
            return;
        event.setCanceled(true);
        String text = event.getRawText().trim();
        p.server.execute(() -> {
            if (text.equalsIgnoreCase("cancel") || text.equalsIgnoreCase("annuler")) {
                FactionActions.ok(p, "Annule.");
                return;
            }
            try {
                handler.accept(text);
            } catch (FactionActions.FactionException e) {
                FactionActions.error(p, e.getMessage());
            }
        });
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }
}
