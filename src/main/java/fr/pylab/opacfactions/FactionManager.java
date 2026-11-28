package fr.pylab.opacfactions;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import xaero.pac.common.claims.player.api.IPlayerChunkClaimAPI;
import xaero.pac.common.claims.result.api.ClaimResult;
import xaero.pac.common.server.ServerData;
import xaero.pac.common.server.api.OpenPACServerAPI;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;
import xaero.pac.common.server.claims.player.ServerPlayerClaimInfo;
import xaero.pac.common.server.claims.player.api.IServerPlayerClaimInfoAPI;
import xaero.pac.common.server.expiration.ObjectManagerIOExpirableObject;
import xaero.pac.common.server.player.config.api.v2.IPlayerConfigAPI;
import xaero.pac.common.server.player.config.api.v2.PlayerConfigOptions;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Stockage des factions et toutes les operations sur leurs claims. Tout se passe sur le thread serveur. */
public final class FactionManager {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static FactionManager instance;

    private final MinecraftServer server;
    private final Path file;
    private final Map<String, Faction> byId = new LinkedHashMap<>();
    private final Map<UUID, Faction> byClaimId = new HashMap<>();
    /** joueur invite -> ids des factions qui l'ont invite (en memoire seulement). */
    private final Map<UUID, Set<String>> invites = new HashMap<>();
    /** joueur -> id de la faction pour qui il claim depuis la carte (absent = pour lui-meme). */
    private final Map<String, String> targets = new HashMap<>();

    private static final class SaveFile {
        int version = 2;
        List<Faction> factions = new ArrayList<>();
        Map<String, String> mapTargets = new HashMap<>();
    }

    public record ChunkRef(ResourceLocation dim, int x, int z) {
        String key() {
            return dim + ";" + x + ";" + z;
        }

        static ChunkRef parse(String s) {
            String[] p = s.split(";");
            return new ChunkRef(ResourceLocation.parse(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        }
    }

    private FactionManager(MinecraftServer server) {
        this.server = server;
        this.file = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("opacfactions.json");
    }

    // ------------------------------------------------------------------ cycle de vie

    public static void start(MinecraftServer server) {
        instance = new FactionManager(server);
        instance.load();
    }

    public static void stop() {
        if (instance != null)
            instance.save();
        instance = null;
    }

    /** Peut etre null avant le demarrage du serveur. */
    public static FactionManager get() {
        return instance;
    }

    public MinecraftServer server() {
        return server;
    }

    private void load() {
        byId.clear();
        byClaimId.clear();
        targets.clear();
        if (!Files.exists(file))
            return;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            SaveFile data = GSON.fromJson(r, SaveFile.class);
            if (data != null && data.factions != null)
                for (Faction f : data.factions) {
                    if (f.members == null)
                        f.members = new LinkedHashMap<>();
                    if (f.forced == null)
                        f.forced = new ArrayList<>();
                    f.reindex();
                    index(f);
                }
            if (data != null && data.mapTargets != null)
                targets.putAll(data.mapTargets);
            OpacFactions.LOGGER.info("[OPAC Factions] {} faction(s) chargee(s)", byId.size());
        } catch (Exception e) {
            OpacFactions.LOGGER.error("[OPAC Factions] Impossible de lire " + file, e);
        }
    }

    public void save() {
        SaveFile data = new SaveFile();
        data.factions.addAll(byId.values());
        data.mapTargets.putAll(targets);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling("opacfactions.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            OpacFactions.LOGGER.error("[OPAC Factions] Impossible d'ecrire " + file, e);
        }
    }

    private void index(Faction f) {
        byId.put(f.id, f);
        byClaimId.put(f.claimId(), f);
    }

    // ------------------------------------------------------------------ lecture

    public Collection<Faction> all() {
        return byId.values();
    }

    public Faction byName(String name) {
        return name == null ? null : byId.get(Faction.key(name));
    }

    public Faction byClaimId(UUID claimOwner) {
        return claimOwner == null ? null : byClaimId.get(claimOwner);
    }

    public List<Faction> factionsOf(UUID player) {
        List<Faction> out = new ArrayList<>();
        for (Faction f : byId.values())
            if (f.isMember(player))
                out.add(f);
        return out;
    }

    // ------------------------------------------------------------------ cible des claims faits depuis la carte

    /** La faction pour qui le joueur claim depuis la carte, ou null (pour lui-meme). */
    public Faction mapTarget(UUID player) {
        Faction f = byName(targets.get(player.toString()));
        return f != null && f.isMember(player) ? f : null;
    }

    public void setMapTarget(UUID player, Faction f) {
        if (f == null)
            targets.remove(player.toString());
        else
            targets.put(player.toString(), f.id);
        save();
    }

    // ------------------------------------------------------------------ factions et membres

    public Faction create(String name, ServerPlayer leader) {
        Faction f = new Faction();
        f.id = Faction.key(name);
        f.name = name;
        f.leader = leader.getUUID().toString();
        f.color = defaultColor(f.id);
        f.addMember(leader.getUUID(), leader.getGameProfile().getName());
        index(f);
        applyClaimLook(f);
        save();
        return f;
    }

    private static int defaultColor(String id) {
        float hue = (id.hashCode() & 0xFFFF) / 65535f;
        return net.minecraft.util.Mth.hsvToRgb(hue, 0.75f, 0.95f) & 0xFFFFFF;
    }

    /**
     * Ce que les joueurs voient en entrant dans le claim et sur la carte.
     * OPAC affiche "<nom du claim> - <proprietaire>'s Claim" : on laisse le nom du claim vide
     * et on donne un nom de proprietaire a l'UUID de la faction, sinon OPAC affiche l'UUID.
     */
    public void applyClaimLook(Faction f) {
        IPlayerConfigAPI cfg = OpenPACServerAPI.get(server).getPlayerConfigManager().getLoadedConfig(f.claimId());
        if (cfg != null) {
            cfg.tryToSet(PlayerConfigOptions.CLAIMS_NAME, "");
            cfg.tryToSet(PlayerConfigOptions.CLAIMS_COLOR, f.color);
        }
        try {
            IServerPlayerClaimInfoAPI info = claims().getPlayerInfo(f.claimId());
            if (info instanceof ServerPlayerClaimInfo si)
                si.setPlayerUsername("Faction " + f.name);
        } catch (LinkageError | RuntimeException e) {
            OpacFactions.LOGGER.warn("[OPAC Factions] Impossible de nommer la faction {} dans OPAC : {}", f.name, e.toString());
        }
    }

    public void invite(Faction f, UUID player) {
        invites.computeIfAbsent(player, k -> new HashSet<>()).add(f.id);
    }

    public boolean isInvited(Faction f, UUID player) {
        Set<String> s = invites.get(player);
        return s != null && s.contains(f.id);
    }

    public List<Faction> invitesOf(UUID player) {
        List<Faction> out = new ArrayList<>();
        Set<String> s = invites.get(player);
        if (s != null)
            for (String id : s) {
                Faction f = byId.get(id);
                if (f != null && !f.isMember(player))
                    out.add(f);
            }
        return out;
    }

    public void join(Faction f, ServerPlayer player) {
        Set<String> s = invites.get(player.getUUID());
        if (s != null)
            s.remove(f.id);
        f.addMember(player.getUUID(), player.getGameProfile().getName());
        save();
    }

    public void removeMember(Faction f, UUID player) {
        f.removeMember(player);
        if (f.id.equals(targets.get(player.toString())))
            targets.remove(player.toString());
        save();
    }

    public void setLeader(Faction f, UUID player) {
        f.leader = player.toString();
        save();
    }

    public void setColor(Faction f, int color) {
        f.color = color;
        applyClaimLook(f);
        save();
    }

    /** Unclaim tout, retire les forceloads et supprime la faction. Renvoie le nombre de chunks liberes. */
    public int disband(Faction f) {
        for (String k : new ArrayList<>(f.forced))
            setForced(f, ChunkRef.parse(k), false);
        int n = 0;
        IServerClaimsManagerAPI cm = claims();
        for (ChunkRef c : claimedChunks(f)) {
            var res = cm.tryToUnclaim(c.dim(), f.claimId(), c.dim(), c.x(), c.z(), c.x(), c.z(), true);
            if (res.getResultType().success)
                n++;
        }
        byId.remove(f.id);
        byClaimId.remove(f.claimId());
        for (Set<String> s : invites.values())
            s.remove(f.id);
        targets.values().removeIf(id -> id.equals(f.id));
        save();
        return n;
    }

    /** Met a jour les pseudos stockes a la connexion d'un joueur. */
    public void onLogin(ServerPlayer p) {
        boolean changed = false;
        for (Faction f : factionsOf(p.getUUID())) {
            String n = p.getGameProfile().getName();
            if (!n.equals(f.members.get(p.getUUID().toString()))) {
                f.members.put(p.getUUID().toString(), n);
                changed = true;
            }
            registerActivity(f);
        }
        if (changed)
            save();
    }

    // ------------------------------------------------------------------ claims

    public IServerClaimsManagerAPI claims() {
        return OpenPACServerAPI.get(server).getServerClaimsManager();
    }

    public int claimCount(Faction f) {
        return claims().getPlayerInfo(f.claimId()).getClaimCount();
    }

    public List<ChunkRef> claimedChunks(Faction f) {
        List<ChunkRef> out = new ArrayList<>();
        IServerPlayerClaimInfoAPI info = claims().getPlayerInfo(f.claimId());
        info.getStream().forEach(e -> {
            ResourceLocation dim = e.getKey();
            e.getValue().getStream().forEach(list -> list.getStream().forEach(
                    pos -> out.add(new ChunkRef(dim, pos.x, pos.z))));
        });
        return out;
    }

    /** La faction qui possede ce chunk, ou null. */
    public Faction ownerOf(ResourceLocation dim, int x, int z) {
        IPlayerChunkClaimAPI claim = claims().get(dim, x, z);
        return claim == null ? null : byClaimId(claim.getPlayerId());
    }

    /** Claim un chunk pour la faction, en partant de la position du joueur (distance max d'OPAC). */
    public ClaimResult.Type claimFor(Faction f, ServerPlayer from, ResourceLocation dim, int x, int z) {
        if (ownerOf(dim, x, z) == f)
            return ClaimResult.Type.ALREADY_CLAIMED;
        if (claimCount(f) >= FactionConfig.MAX_CLAIMS.get())
            return ClaimResult.Type.CLAIM_LIMIT_REACHED;
        return claims().tryToClaim(dim, f.claimId(), -1, from.serverLevel().dimension().location(),
                from.chunkPosition().x, from.chunkPosition().z, x, z, false).getResultType();
    }

    /** Unclaim un chunk de la faction (retire aussi son forceload). */
    public ClaimResult.Type unclaimFor(Faction f, ServerPlayer from, ResourceLocation dim, int x, int z) {
        ChunkRef ref = new ChunkRef(dim, x, z);
        if (isForced(f, ref))
            setForced(f, ref, false);
        return claims().tryToUnclaim(dim, f.claimId(), from.serverLevel().dimension().location(),
                from.chunkPosition().x, from.chunkPosition().z, x, z, false).getResultType();
    }

    // ------------------------------------------------------------------ forceload (tickets NeoForge, independants d'OPAC)

    public boolean isForced(Faction f, ChunkRef c) {
        return f.forced.contains(c.key());
    }

    public boolean setForced(Faction f, ChunkRef c, boolean enable) {
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, c.dim()));
        if (level != null)
            OpacFactions.TICKETS.forceChunk(level, f.claimId(), c.x(), c.z(), enable, true);
        boolean changed = enable ? !f.forced.contains(c.key()) && f.forced.add(c.key()) : f.forced.remove(c.key());
        if (changed)
            save();
        return changed;
    }

    /** Remet les tickets au demarrage (sans effet s'ils existent deja). */
    public void restoreForceloads() {
        for (Faction f : byId.values())
            for (String k : f.forced) {
                ChunkRef c = ChunkRef.parse(k);
                ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, c.dim()));
                if (level != null)
                    OpacFactions.TICKETS.forceChunk(level, f.claimId(), c.x(), c.z(), true, true);
            }
    }

    // ------------------------------------------------------------------ taches periodiques

    /** Toutes les 5 minutes. */
    public void periodic() {
        boolean changed = false;
        for (Faction f : byId.values()) {
            // un forceload dont le chunk n'est plus a la faction (unclaim par un admin, etc.) est retire
            Iterator<String> it = f.forced.iterator();
            while (it.hasNext()) {
                ChunkRef c = ChunkRef.parse(it.next());
                if (ownerOf(c.dim(), c.x(), c.z()) != f) {
                    ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, c.dim()));
                    if (level != null)
                        OpacFactions.TICKETS.forceChunk(level, f.claimId(), c.x(), c.z(), false, true);
                    it.remove();
                    changed = true;
                }
            }
            for (UUID m : f.memberIds())
                if (server.getPlayerList().getPlayer(m) != null) {
                    registerActivity(f);
                    break;
                }
        }
        if (changed)
            save();
    }

    /**
     * OPAC fait expirer les claims d'un "joueur" inactif (playerClaimsExpirationTime, 1 an par defaut).
     * L'UUID d'une faction ne se connecte jamais : on compte l'activite de ses membres a la place.
     */
    private void registerActivity(Faction f) {
        try {
            IServerPlayerClaimInfoAPI info = claims().getPlayerInfo(f.claimId());
            if (info instanceof ObjectManagerIOExpirableObject exp)
                exp.registerActivity(ServerData.from(server).getServerInfo());
        } catch (LinkageError | RuntimeException e) {
            OpacFactions.LOGGER.warn("[OPAC Factions] Impossible de marquer l'activite de la faction {} : {}", f.name, e.toString());
        }
    }
}
