package fr.pylab.opacfactions;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Une faction. Ses claims appartiennent, dans OPAC, a un UUID propre a la faction
 * (jamais un vrai joueur). Les membres recoivent l'acces complet via FactionAccessOverrider.
 */
public final class Faction {

    /** Nom en minuscules, sert de cle. */
    public String id;
    /** Nom affiche (casse d'origine). */
    public String name;
    /** UUID du chef. */
    public String leader;
    /** UUID -> dernier pseudo connu, dans l'ordre d'arrivee. */
    public LinkedHashMap<String, String> members = new LinkedHashMap<>();
    /** Couleur des claims (0xRRGGBB). */
    public int color;
    /** Chunks forceload par la faction : "dimension;x;z". */
    public ArrayList<String> forced = new ArrayList<>();

    private transient UUID claimId;
    private transient Set<UUID> memberIds;

    public static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    public static UUID claimIdFor(String id) {
        return UUID.nameUUIDFromBytes(("opacfactions:" + id).getBytes(StandardCharsets.UTF_8));
    }

    public UUID claimId() {
        if (claimId == null)
            claimId = claimIdFor(id);
        return claimId;
    }

    public UUID leaderId() {
        return UUID.fromString(leader);
    }

    public boolean isLeader(UUID player) {
        return leader.equals(player.toString());
    }

    public boolean isMember(UUID player) {
        if (memberIds == null)
            reindex();
        return memberIds.contains(player);
    }

    public void addMember(UUID player, String playerName) {
        members.put(player.toString(), playerName);
        reindex();
    }

    public void removeMember(UUID player) {
        members.remove(player.toString());
        reindex();
    }

    public List<UUID> memberIds() {
        List<UUID> out = new ArrayList<>();
        for (String s : members.keySet())
            out.add(UUID.fromString(s));
        return out;
    }

    public String nameOf(UUID player) {
        String n = members.get(player.toString());
        return n == null ? player.toString() : n;
    }

    /** Cherche un membre par pseudo (insensible a la casse). */
    public UUID memberByName(String playerName) {
        for (Map.Entry<String, String> e : members.entrySet())
            if (e.getValue().equalsIgnoreCase(playerName))
                return UUID.fromString(e.getKey());
        return null;
    }

    public void reindex() {
        Set<UUID> s = new HashSet<>();
        for (String k : members.keySet())
            s.add(UUID.fromString(k));
        memberIds = s;
    }
}
