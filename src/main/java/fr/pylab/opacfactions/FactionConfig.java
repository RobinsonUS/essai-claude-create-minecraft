package fr.pylab.opacfactions;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Config serveur : world/serverconfig/opacfactions-server.toml */
public final class FactionConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue MAX_CLAIMS;
    public static final ModConfigSpec.IntValue MAX_FORCELOADS;
    public static final ModConfigSpec.IntValue MAX_FACTIONS_PER_PLAYER;
    public static final ModConfigSpec.IntValue MAX_RADIUS;
    public static final ModConfigSpec.BooleanValue MEMBERS_CAN_UNCLAIM;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        MAX_CLAIMS = b.comment("Nombre maximum de chunks claimes par faction.")
                .defineInRange("maxClaimsPerFaction", 200, 0, 100000);
        MAX_FORCELOADS = b.comment("Nombre maximum de chunks forceload par faction. Ils restent charges meme quand personne n'est connecte.")
                .defineInRange("maxForceloadsPerFaction", 10, 0, 10000);
        MAX_FACTIONS_PER_PLAYER = b.comment("Nombre maximum de factions dont un joueur peut etre membre.")
                .defineInRange("maxFactionsPerPlayer", 5, 1, 100);
        MAX_RADIUS = b.comment("Rayon maximum pour /faction claim <faction> <rayon> (1 = carre de 3x3 chunks).")
                .defineInRange("maxClaimRadius", 2, 0, 5);
        MEMBERS_CAN_UNCLAIM = b.comment("Si false, seul le chef peut unclaim et forceload les chunks de la faction.")
                .define("membersCanUnclaim", true);
        SPEC = b.build();
    }

    private FactionConfig() {
    }
}
