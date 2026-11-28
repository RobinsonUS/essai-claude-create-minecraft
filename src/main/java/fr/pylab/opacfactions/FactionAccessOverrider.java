package fr.pylab.opacfactions;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverride;
import xaero.pac.common.server.claims.protection.override.api.ChunkAccessOverrideType;
import xaero.pac.common.server.claims.protection.override.api.IChunkAccessOverriderAPI;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Donne l'acces complet aux chunks d'une faction a tous ses membres.
 * Pour tous les autres, on ne change rien : OPAC applique ses protections normales.
 */
public final class FactionAccessOverrider implements IChunkAccessOverriderAPI {

    private static final ChunkAccessOverride ALLOW = new ChunkAccessOverride(ChunkAccessOverrideType.ALLOW);

    @Nonnull
    @Override
    public String getName() {
        return "opacfactions";
    }

    @Nonnull
    @Override
    public ChunkAccessOverride overrideChunkAccess(@Nullable ResourceLocation dim, int x, int z,
                                                   @Nonnull IPlayerConfigAPI claimConfig, @Nullable Entity accessor,
                                                   @Nonnull UUID accessorId, @Nonnull MinecraftServer server,
                                                   @Nonnull ChunkAccessOverride currentOverride) {
        FactionManager m = FactionManager.get();
        if (m == null)
            return currentOverride;
        Faction f = m.byClaimId(claimConfig.getPlayerId());
        if (f != null && f.isMember(accessorId))
            return ALLOW;
        return currentOverride;
    }
}
