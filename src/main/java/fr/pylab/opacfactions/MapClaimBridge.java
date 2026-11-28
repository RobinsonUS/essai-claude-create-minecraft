package fr.pylab.opacfactions;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import xaero.pac.common.claims.action.api.ClaimingAction;
import xaero.pac.common.claims.action.request.ClaimActionRequest;
import xaero.pac.common.claims.player.mode.ClaimingMode;
import xaero.pac.common.claims.result.api.AreaClaimResult;
import xaero.pac.common.claims.result.api.ClaimResult;
import xaero.pac.common.server.claims.ServerClaimsManager;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;
import xaero.pac.common.server.player.data.ServerPlayerData;
import xaero.pac.common.server.player.data.api.ServerPlayerDataAPI;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Actions de la carte (claim, unclaim, forceload) pour les factions.
 * - Claim : va a la faction choisie comme cible (/faction target ou le menu), sinon OPAC normal.
 * - Unclaim / forceload : si la zone touche un chunk d'une de tes factions, on gere toute la zone ici.
 * Renvoie true si l'action a ete traitee (OPAC ne fait alors rien).
 */
public final class MapClaimBridge {

    private static final int MAX_AREA = 256;

    private MapClaimBridge() {
    }

    public static boolean handle(ServerPlayer player, ClaimActionRequest req, ServerClaimsManager opac) {
        FactionManager m = FactionManager.get();
        if (m == null)
            return false;
        ClaimingAction action = req.getAction();
        if (action != ClaimingAction.CLAIM && action != ClaimingAction.UNCLAIM
                && action != ClaimingAction.FORCELOAD && action != ClaimingAction.UNFORCELOAD)
            return false;
        ServerPlayerData pd = (ServerPlayerData) ServerPlayerDataAPI.from(player);
        if (pd.isClaimsAdminMode())
            return false;
        ClaimingMode mode = req.getMode() != null ? req.getMode() : pd.getClaimingMode();
        if (mode == null || !"player".equals(mode.getId()))
            return false;
        if (pd.getClaimsImpersonationInfo() != null && pd.getClaimsImpersonationInfo().getPlayerId() != null)
            return false;

        UUID me = player.getUUID();
        ResourceLocation dim = req.getDimension();
        int left = Math.min(req.getLeft(), req.getRight()), right = Math.max(req.getLeft(), req.getRight());
        int top = Math.min(req.getTop(), req.getBottom()), bottom = Math.max(req.getTop(), req.getBottom());
        long count = (long) (right - left + 1) * (bottom - top + 1);
        Set<ClaimResult.Type> results = new HashSet<>();

        if (action == ClaimingAction.CLAIM) {
            Faction target = m.mapTarget(me);
            if (target == null)
                return false;
            if (count > MAX_AREA) {
                results.add(ClaimResult.Type.TOO_MANY_CHUNKS);
            } else {
                int done = 0;
                for (int x = left; x <= right; x++)
                    for (int z = top; z <= bottom; z++) {
                        ClaimResult.Type t = m.claimFor(target, player, dim, x, z);
                        results.add(t);
                        if (t.success)
                            done++;
                    }
                if (done > 0)
                    FactionActions.ok(player, done + (done > 1 ? " chunks claimes" : " chunk claime") + " pour " + target.name
                            + ". (Pour claimer pour toi : /faction target me)");
            }
            send(opac, player, results, dim, left, top, right, bottom);
            return true;
        }

        // Unclaim / forceload : seulement si la zone contient un chunk d'une de mes factions
        boolean touchesFaction = false;
        if (count <= MAX_AREA)
            for (int x = left; x <= right && !touchesFaction; x++)
                for (int z = top; z <= bottom; z++) {
                    Faction f = m.ownerOf(dim, x, z);
                    if (f != null && f.isMember(me)) {
                        touchesFaction = true;
                        break;
                    }
                }
        if (!touchesFaction)
            return false;

        IServerClaimsManagerAPI cm = m.claims();
        ResourceLocation fromDim = player.serverLevel().dimension().location();
        int fx = player.chunkPosition().x, fz = player.chunkPosition().z;
        int max = FactionConfig.MAX_FORCELOADS.get();
        for (int x = left; x <= right; x++)
            for (int z = top; z <= bottom; z++) {
                Faction f = m.ownerOf(dim, x, z);
                if (f == null || !f.isMember(me)) {
                    // chunk perso (ou autre) : traitement OPAC normal pour ce joueur
                    if (action == ClaimingAction.UNCLAIM)
                        results.add(cm.tryToUnclaim(dim, me, fromDim, fx, fz, x, z, false).getResultType());
                    else
                        results.add(cm.tryToForceload(dim, me, fromDim, fx, fz, x, z,
                                action == ClaimingAction.FORCELOAD, false).getResultType());
                    continue;
                }
                if (!FactionActions.canManageChunks(player, f)) {
                    results.add(ClaimResult.Type.NOT_CLAIMED_BY_USER);
                    continue;
                }
                FactionManager.ChunkRef ref = new FactionManager.ChunkRef(dim, x, z);
                switch (action) {
                    case UNCLAIM -> results.add(m.unclaimFor(f, player, dim, x, z));
                    case FORCELOAD -> {
                        if (m.isForced(f, ref))
                            results.add(ClaimResult.Type.ALREADY_FORCELOADABLE);
                        else if (f.forced.size() >= max)
                            results.add(ClaimResult.Type.FORCELOAD_LIMIT_REACHED);
                        else {
                            m.setForced(f, ref, true);
                            results.add(ClaimResult.Type.SUCCESSFUL_FORCELOAD);
                        }
                    }
                    case UNFORCELOAD -> {
                        if (!m.isForced(f, ref))
                            results.add(ClaimResult.Type.ALREADY_UNFORCELOADED);
                        else {
                            m.setForced(f, ref, false);
                            results.add(ClaimResult.Type.SUCCESSFUL_UNFORCELOAD);
                        }
                    }
                    default -> {
                    }
                }
            }
        send(opac, player, results, dim, left, top, right, bottom);
        return true;
    }

    private static void send(ServerClaimsManager opac, ServerPlayer player, Set<ClaimResult.Type> results,
                             ResourceLocation dim, int left, int top, int right, int bottom) {
        opac.getClaimsManagerSynchronizer().syncToPlayerClaimActionResult(
                new AreaClaimResult(results, new HashSet<>(), dim, left, top, right, bottom), player);
    }
}
