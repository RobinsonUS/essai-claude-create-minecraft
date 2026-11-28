package fr.pylab.opacfactions;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import xaero.pac.common.claims.result.api.ClaimResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** Toute la logique des factions, partagee par les commandes, le menu et la carte. */
public final class FactionActions {

    /** Erreur a afficher au joueur. */
    public static final class FactionException extends RuntimeException {
        public FactionException(String msg) {
            super(msg);
        }
    }

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_-]{3,20}$");

    private FactionActions() {
    }

    // ------------------------------------------------------------------ messages

    public static MutableComponent prefix() {
        return Component.literal("[Faction] ").withStyle(ChatFormatting.GOLD);
    }

    public static void ok(ServerPlayer p, String msg) {
        p.sendSystemMessage(prefix().append(Component.literal(msg).withStyle(ChatFormatting.WHITE)));
    }

    public static void error(ServerPlayer p, String msg) {
        p.sendSystemMessage(prefix().append(Component.literal(msg).withStyle(ChatFormatting.RED)));
    }

    public static Component button(String label, String command, ChatFormatting color) {
        return Component.literal(label).withStyle(s -> s.withColor(color).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
    }

    public static void tellMembers(FactionManager m, Faction f, Component msg, UUID except) {
        for (UUID id : f.memberIds()) {
            if (id.equals(except))
                continue;
            ServerPlayer p = m.server().getPlayerList().getPlayer(id);
            if (p != null)
                p.sendSystemMessage(prefix().append(msg));
        }
    }

    public static FactionManager manager() {
        FactionManager m = FactionManager.get();
        if (m == null)
            throw new FactionException("Le serveur n'a pas fini de demarrer.");
        return m;
    }

    /**
     * La faction visee : celle nommee, ou la seule dont le joueur est membre.
     * Si mustLead, le joueur doit en etre le chef.
     */
    public static Faction pick(ServerPlayer p, String name, boolean mustLead) {
        FactionManager m = manager();
        Faction f;
        if (name != null) {
            f = m.byName(name);
            if (f == null)
                throw new FactionException("La faction " + name + " n'existe pas.");
            if (!f.isMember(p.getUUID()))
                throw new FactionException("Tu n'es pas membre de " + f.name + ".");
        } else {
            List<Faction> mine = new ArrayList<>(m.factionsOf(p.getUUID()));
            if (mustLead)
                mine.removeIf(x -> !x.isLeader(p.getUUID()));
            if (mine.isEmpty())
                throw new FactionException(mustLead ? "Tu n'es chef d'aucune faction." : "Tu n'es dans aucune faction.");
            if (mine.size() > 1)
                throw new FactionException("Tu es dans plusieurs factions, precise laquelle a la fin de la commande.");
            f = mine.get(0);
        }
        if (mustLead && !f.isLeader(p.getUUID()))
            throw new FactionException("Seul le chef de " + f.name + " peut faire ca.");
        return f;
    }

    private static void requireLeader(ServerPlayer p, Faction f) {
        if (!f.isLeader(p.getUUID()))
            throw new FactionException("Seul le chef de " + f.name + " peut faire ca.");
    }

    // ------------------------------------------------------------------ factions et membres

    public static Faction create(ServerPlayer p, String name) {
        FactionManager m = manager();
        if (name == null || !NAME.matcher(name).matches())
            throw new FactionException("Nom invalide : 3 a 20 caracteres, lettres, chiffres, _ ou -.");
        if (m.byName(name) != null)
            throw new FactionException("La faction " + name + " existe deja.");
        int max = FactionConfig.MAX_FACTIONS_PER_PLAYER.get();
        if (m.factionsOf(p.getUUID()).size() >= max)
            throw new FactionException("Tu es deja dans " + max + " factions, c'est le maximum.");
        Faction f = m.create(name, p);
        ok(p, "Faction " + f.name + " creee. Ouvre le menu avec /faction pour inviter du monde.");
        return f;
    }

    public static void invite(ServerPlayer p, Faction f, ServerPlayer target) {
        FactionManager m = manager();
        requireLeader(p, f);
        if (f.isMember(target.getUUID()))
            throw new FactionException(target.getGameProfile().getName() + " est deja dans " + f.name + ".");
        m.invite(f, target.getUUID());
        target.sendSystemMessage(prefix()
                .append(Component.literal(p.getGameProfile().getName() + " t'invite dans la faction " + f.name + ". ")
                        .withStyle(ChatFormatting.WHITE))
                .append(button("[Rejoindre]", "/faction join " + f.name, ChatFormatting.GREEN)));
        ok(p, "Invitation envoyee a " + target.getGameProfile().getName() + ".");
    }

    public static void join(ServerPlayer p, Faction f) {
        FactionManager m = manager();
        if (f.isMember(p.getUUID()))
            throw new FactionException("Tu es deja dans " + f.name + ".");
        if (!m.isInvited(f, p.getUUID()))
            throw new FactionException("Tu n'as pas ete invite dans " + f.name + ".");
        int max = FactionConfig.MAX_FACTIONS_PER_PLAYER.get();
        if (m.factionsOf(p.getUUID()).size() >= max)
            throw new FactionException("Tu es deja dans " + max + " factions, c'est le maximum.");
        m.join(f, p);
        tellMembers(m, f, Component.literal(p.getGameProfile().getName() + " a rejoint " + f.name + ".")
                .withStyle(ChatFormatting.WHITE), p.getUUID());
        ok(p, "Tu as rejoint " + f.name + ". Tu as acces a tous ses chunks.");
    }

    public static void leave(ServerPlayer p, Faction f) {
        FactionManager m = manager();
        if (f.isLeader(p.getUUID())) {
            if (f.members.size() > 1)
                throw new FactionException("Tu es le chef : donne le role a quelqu'un d'autre avant de partir.");
            throw new FactionException("Tu es seul dans " + f.name + " : dissous-la plutot.");
        }
        m.removeMember(f, p.getUUID());
        tellMembers(m, f, Component.literal(p.getGameProfile().getName() + " a quitte " + f.name + ".")
                .withStyle(ChatFormatting.WHITE), null);
        ok(p, "Tu as quitte " + f.name + ".");
    }

    public static void kick(ServerPlayer p, Faction f, UUID target) {
        FactionManager m = manager();
        requireLeader(p, f);
        if (target == null || !f.isMember(target))
            throw new FactionException("Ce joueur n'est pas dans " + f.name + ".");
        if (target.equals(p.getUUID()))
            throw new FactionException("Tu ne peux pas t'exclure toi-meme.");
        String name = f.nameOf(target);
        m.removeMember(f, target);
        ServerPlayer tp = m.server().getPlayerList().getPlayer(target);
        if (tp != null)
            error(tp, "Tu as ete exclu de " + f.name + ".");
        tellMembers(m, f, Component.literal(name + " a ete exclu de " + f.name + ".")
                .withStyle(ChatFormatting.WHITE), p.getUUID());
        ok(p, name + " a ete exclu.");
    }

    public static void setLeader(ServerPlayer p, Faction f, UUID target) {
        FactionManager m = manager();
        requireLeader(p, f);
        if (target == null || !f.isMember(target))
            throw new FactionException("Ce joueur n'est pas dans " + f.name + ".");
        if (target.equals(p.getUUID()))
            throw new FactionException("Tu es deja le chef.");
        m.setLeader(f, target);
        tellMembers(m, f, Component.literal(f.nameOf(target) + " est le nouveau chef de " + f.name + ".")
                .withStyle(ChatFormatting.WHITE), null);
    }

    public static void setColor(ServerPlayer p, Faction f, int rgb) {
        requireLeader(p, f);
        manager().setColor(f, rgb);
        ok(p, "Couleur de " + f.name + " changee.");
    }

    public static void disband(ServerPlayer p, Faction f) {
        FactionManager m = manager();
        requireLeader(p, f);
        List<UUID> members = f.memberIds();
        int n = m.disband(f);
        for (UUID id : members) {
            if (id.equals(p.getUUID()))
                continue;
            ServerPlayer mp = m.server().getPlayerList().getPlayer(id);
            if (mp != null)
                error(mp, "La faction " + f.name + " a ete dissoute.");
        }
        ok(p, f.name + " est dissoute, " + n + " chunks liberes.");
    }

    // ------------------------------------------------------------------ claims

    /** Claim le chunk du joueur (et ceux autour si radius > 0) pour la faction. */
    public static void claimHere(ServerPlayer p, Faction f, int radius) {
        FactionManager m = manager();
        int maxR = FactionConfig.MAX_RADIUS.get();
        if (radius > maxR)
            throw new FactionException("Rayon maximum : " + maxR + ".");
        ResourceLocation dim = p.serverLevel().dimension().location();
        ChunkPos at = p.chunkPosition();
        int done = 0, already = 0, failed = 0;
        Component lastError = null;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                ClaimResult.Type t = m.claimFor(f, p, dim, at.x + dx, at.z + dz);
                if (t.success)
                    done++;
                else if (t == ClaimResult.Type.ALREADY_CLAIMED && m.ownerOf(dim, at.x + dx, at.z + dz) == f)
                    already++;
                else {
                    failed++;
                    lastError = t == ClaimResult.Type.CLAIM_LIMIT_REACHED
                            ? Component.literal("limite de la faction atteinte (" + FactionConfig.MAX_CLAIMS.get() + " chunks)")
                            : t.message;
                }
            }
        if (radius == 0 && already == 1)
            throw new FactionException("Ce chunk est deja a " + f.name + ".");
        if (radius == 0 && failed == 1)
            throw new FactionException(lastError.getString());
        StringBuilder sb = new StringBuilder();
        sb.append(done).append(done > 1 ? " chunks claimes" : " chunk claime").append(" pour ").append(f.name);
        if (already > 0)
            sb.append(", ").append(already).append(" deja a la faction");
        if (failed > 0)
            sb.append(", ").append(failed).append(" impossible(s) : ").append(lastError.getString());
        sb.append(". Total : ").append(m.claimCount(f)).append("/").append(FactionConfig.MAX_CLAIMS.get()).append(".");
        ok(p, sb.toString());
    }

    public static boolean canManageChunks(ServerPlayer p, Faction f) {
        return f.isMember(p.getUUID()) && (FactionConfig.MEMBERS_CAN_UNCLAIM.get() || f.isLeader(p.getUUID()));
    }

    /** Unclaim les chunks de faction du joueur autour de lui. */
    public static void unclaimHere(ServerPlayer p, int radius) {
        FactionManager m = manager();
        int maxR = FactionConfig.MAX_RADIUS.get();
        if (radius > maxR)
            throw new FactionException("Rayon maximum : " + maxR + ".");
        ResourceLocation dim = p.serverLevel().dimension().location();
        ChunkPos at = p.chunkPosition();
        int done = 0;
        String refused = null;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                int x = at.x + dx, z = at.z + dz;
                Faction f = m.ownerOf(dim, x, z);
                if (f == null || !f.isMember(p.getUUID()))
                    continue;
                if (!canManageChunks(p, f)) {
                    refused = f.name;
                    continue;
                }
                if (m.unclaimFor(f, p, dim, x, z).success)
                    done++;
            }
        if (done == 0) {
            if (refused != null)
                throw new FactionException("Seul le chef de " + refused + " peut unclaim ses chunks.");
            throw new FactionException(radius == 0 ? "Ce chunk n'appartient a aucune de tes factions."
                    : "Aucun chunk de tes factions dans ce rayon.");
        }
        ok(p, done + (done > 1 ? " chunks liberes." : " chunk libere."));
    }

    /** Active ou coupe le forceload du chunk de faction ou se trouve le joueur. */
    public static void toggleForceloadHere(ServerPlayer p) {
        FactionManager m = manager();
        ResourceLocation dim = p.serverLevel().dimension().location();
        ChunkPos at = p.chunkPosition();
        Faction f = m.ownerOf(dim, at.x, at.z);
        if (f == null || !f.isMember(p.getUUID()))
            throw new FactionException("Ce chunk n'appartient a aucune de tes factions.");
        setForceload(p, f, new FactionManager.ChunkRef(dim, at.x, at.z), !m.isForced(f, new FactionManager.ChunkRef(dim, at.x, at.z)));
    }

    public static void setForceload(ServerPlayer p, Faction f, FactionManager.ChunkRef ref, boolean enable) {
        FactionManager m = manager();
        if (!canManageChunks(p, f))
            throw new FactionException("Seul le chef de " + f.name + " peut gerer le forceload.");
        int max = FactionConfig.MAX_FORCELOADS.get();
        if (!enable) {
            if (!m.isForced(f, ref))
                throw new FactionException("Ce chunk n'est pas forceload.");
            m.setForced(f, ref, false);
            ok(p, "Forceload coupe (" + f.forced.size() + "/" + max + ").");
            return;
        }
        if (m.isForced(f, ref))
            throw new FactionException("Ce chunk est deja forceload.");
        if (f.forced.size() >= max)
            throw new FactionException(f.name + " a deja " + max + " chunks forceload, c'est le maximum.");
        m.setForced(f, ref, true);
        ok(p, "Chunk charge en permanence, meme sans joueur (" + f.forced.size() + "/" + max + ").");
    }

    /** Pour qui le joueur claim depuis la carte. null = pour lui-meme. */
    public static void setMapTarget(ServerPlayer p, Faction f) {
        FactionManager m = manager();
        if (f != null && !f.isMember(p.getUUID()))
            throw new FactionException("Tu n'es pas membre de " + f.name + ".");
        m.setMapTarget(p.getUUID(), f);
        ok(p, f == null ? "Sur la carte, tu claimes maintenant pour toi."
                : "Sur la carte, tu claimes maintenant pour " + f.name + ".");
    }

    // ------------------------------------------------------------------ couleurs

    public static int parseColor(String v) {
        v = v.toLowerCase(Locale.ROOT);
        DyeColor dye = DyeColor.byName(v, null);
        if (dye != null)
            return dye.getTextureDiffuseColor() & 0xFFFFFF;
        String hex = v.startsWith("#") ? v.substring(1) : v;
        if (!hex.matches("[0-9a-f]{6}"))
            throw new FactionException("Couleur inconnue : utilise une couleur de teinture (red, blue, lime...) ou #RRGGBB.");
        return Integer.parseInt(hex, 16);
    }
}
