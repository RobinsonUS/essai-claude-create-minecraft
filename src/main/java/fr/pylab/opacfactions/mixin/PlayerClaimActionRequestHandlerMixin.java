package fr.pylab.opacfactions.mixin;

import fr.pylab.opacfactions.MapClaimBridge;
import fr.pylab.opacfactions.OpacFactions;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.pac.common.claims.action.request.ClaimActionRequest;
import xaero.pac.common.server.claims.ServerClaimsManager;
import xaero.pac.common.server.claims.player.request.PlayerClaimActionRequestHandler;

/**
 * Les clics "Claim / Unclaim / Forceload" de la carte arrivent ici (paquet envoye par le client OPAC).
 * On redirige ceux qui concernent une faction ; le reste continue dans OPAC sans changement.
 */
@Mixin(value = PlayerClaimActionRequestHandler.class, remap = false)
public abstract class PlayerClaimActionRequestHandlerMixin {

    @Shadow
    @Final
    private ServerClaimsManager manager;

    @Inject(method = "onReceive", at = @At("HEAD"), cancellable = true)
    private void opacfactions$onReceive(ServerPlayer player, ClaimActionRequest request, CallbackInfo ci) {
        try {
            if (MapClaimBridge.handle(player, request, manager))
                ci.cancel();
        } catch (RuntimeException | LinkageError e) {
            OpacFactions.LOGGER.error("[OPAC Factions] Erreur sur une action de la carte", e);
        }
    }
}
