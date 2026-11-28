package fr.pylab.opacfactions;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import xaero.pac.common.server.claims.api.IServerClaimsManagerAPI;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class FactionCommands {

    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_-]{3,20}$");

    private static final Map<String, Integer> COLORS = new LinkedHashMap<>();

    static {
        COLORS.put("rouge", 0xE53935);
        COLORS.put("orange", 0xFB8C00);
        COLORS.put("jaune", 0xFDD835);
        COLORS.put("vert", 0x43A047);
        COLORS.put("cyan", 0x00ACC1);
        COLORS.put("bleu", 0x1E88E5);
        COLORS.put("violet", 0x8E24AA);
        COLORS.put("rose", 0xEC407A);
        COLORS.put("marron", 0x6D4C41);
        COLORS.put("blanc", 0xF5F5F5);
        COLORS.put("gris", 0x9E9E9E);
        COLORS.put("noir", 0x212121);
    }

    private FactionCommands() {
    }

    // ------------------------------------------------------------------ suggestions

    private static final SuggestionProvider<CommandSourceStack> ALL = (c, b) -> {
        FactionManager m = FactionManager.get();
        List<String> names = new ArrayList<>();
        if (m != null)
            m.all().forEach(f -> names.add(f.name));
        return SharedSuggestionProvider.suggest(names, b);
    };

    private static final SuggestionProvider<CommandSourceStack> MINE = (c, b) -> {
        FactionManager m = FactionManager.get();
        List<String> names = new ArrayList<>();
        if (m != null && c.getSource().getEntity() instanceof ServerPlayer p)
            m.factionsOf(p.getUUID()).forEach(f -> names.add(f.name));
        return SharedSuggestionProvider.suggest(names, b);
    };

    private static final SuggestionProvider<CommandSourceStack> INVITES = (c, b) -> {
        FactionManager m = FactionManager.get();
        List<String> names = new ArrayList<>();
        if (m != null && c.getSource().getEntity() instanceof ServerPlayer p)
            for (String id : m.invitesOf(p.getUUID())) {
                Faction f = m.byName(id);
                if (f != null)
                    names.add(f.name);
            }
        return SharedSuggestionProvider.suggest(names, b);
    };

    private static final SuggestionProvider<CommandSourceStack> MEMBERS = (c, b) -> {
        FactionManager m = FactionManager.get();
        List<String> names = new ArrayList<>();
        if (m != null && c.getSource().getEntity() instanceof ServerPlayer p)
            for (Faction f : m.factionsOf(p.getUUID()))
                if (f.isLeader(p.getUUID()))
                    for (UUID id : f.memberIds())
                        if (!id.equals(p.getUUID()))
                            names.add(f.nameOf(id));
        return SharedSuggestionProvider.suggest(names, b);
    };

    private static final SuggestionProvider<CommandSourceStack> COLOR_NAMES =
            (c, b) -> SharedSuggestionProvider.suggest(COLORS.keySet(), b);

    // ------------------------------------------------------------------ arbre de commandes

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralCommandNode<CommandSourceStack> root = d.register(literal("faction")
                .executes(FactionCommands::help)
                .then(literal("aide").executes(FactionCommands::help))
                .then(literal("creer")
                        .then(argument("nom", StringArgumentType.word())
                                .executes(FactionCommands::create)))
                .then(literal("inviter")
                        .then(argument("joueur", EntityArgument.player())
                                .executes(c -> invite(c, null))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> invite(c, StringArgumentType.getString(c, "faction"))))))
                .then(literal("rejoindre")
                        .then(argument("faction", StringArgumentType.word()).suggests(INVITES)
                                .executes(FactionCommands::join)))
                .then(literal("quitter")
                        .executes(c -> leave(c, null))
                        .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                .executes(c -> leave(c, StringArgumentType.getString(c, "faction")))))
                .then(literal("exclure")
                        .then(argument("joueur", StringArgumentType.word()).suggests(MEMBERS)
                                .executes(c -> kick(c, null))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> kick(c, StringArgumentType.getString(c, "faction"))))))
                .then(literal("chef")
                        .then(argument("joueur", StringArgumentType.word()).suggests(MEMBERS)
                                .executes(c -> lead(c, null))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> lead(c, StringArgumentType.getString(c, "faction"))))))
                .then(literal("claim")
                        .executes(c -> claim(c, null, 0))
                        .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                .executes(c -> claim(c, StringArgumentType.getString(c, "faction"), 0))
                                .then(argument("rayon", IntegerArgumentType.integer(0, 5))
                                        .executes(c -> claim(c, StringArgumentType.getString(c, "faction"),
                                                IntegerArgumentType.getInteger(c, "rayon"))))))
                .then(literal("unclaim")
                        .executes(c -> unclaim(c, 0))
                        .then(argument("rayon", IntegerArgumentType.integer(0, 5))
                                .executes(c -> unclaim(c, IntegerArgumentType.getInteger(c, "rayon")))))
                .then(literal("forceload").executes(FactionCommands::forceload))
                .then(literal("couleur")
                        .then(argument("couleur", StringArgumentType.word()).suggests(COLOR_NAMES)
                                .executes(c -> color(c, null))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> color(c, StringArgumentType.getString(c, "faction"))))))
                .then(literal("dissoudre")
                        .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                .executes(c -> disband(c, false))
                                .then(literal("confirmer").executes(c -> disband(c, true)))))
                .then(literal("info")
                        .executes(c -> info(c, null))
                        .then(argument("faction", StringArgumentType.word()).suggests(ALL)
                                .executes(c -> info(c, StringArgumentType.getString(c, "faction")))))
                .then(literal("liste").executes(FactionCommands::list)));
        d.register(literal("f").executes(FactionCommands::help).redirect(root));
    }

    // ------------------------------------------------------------------ outils

    private static CommandSyntaxException fail(String msg) {
        return new SimpleCommandExceptionType(Component.literal(msg)).create();
    }

    private static MutableComponent prefix() {
        return Component.literal("[Faction] ").withStyle(ChatFormatting.GOLD);
    }

    private static void ok(CommandSourceStack src, String msg) {
        src.sendSuccess(() -> prefix().append(Component.literal(msg).withStyle(ChatFormatting.WHITE)), false);
    }

    private static FactionManager manager() throws CommandSyntaxException {
        FactionManager m = FactionManager.get();
        if (m == null)
            throw fail("Le serveur n'a pas fini de demarrer.");
        return m;
    }

    private static void tell(FactionManager m, Faction f, Component msg, UUID except) {
        for (UUID id : f.memberIds()) {
            if (id.equals(except))
                continue;
            ServerPlayer p = m.server().getPlayerList().getPlayer(id);
            if (p != null)
                p.sendSystemMessage(prefix().append(msg));
        }
    }

    private static Component run(String label, String command, ChatFormatting color) {
        return Component.literal(label).withStyle(s -> s.withColor(color).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
    }

    /**
     * Trouve la faction visee : celle nommee, ou la seule dont le joueur est membre.
     * Si mustLead, le joueur doit en etre le chef.
     */
    private static Faction pick(FactionManager m, ServerPlayer p, String name, boolean mustLead) throws CommandSyntaxException {
        Faction f;
        if (name != null) {
            f = m.byName(name);
            if (f == null)
                throw fail("La faction " + name + " n'existe pas.");
            if (!f.isMember(p.getUUID()))
                throw fail("Tu n'es pas membre de " + f.name + ".");
        } else {
            List<Faction> mine = new ArrayList<>(m.factionsOf(p.getUUID()));
            if (mustLead)
                mine.removeIf(x -> !x.isLeader(p.getUUID()));
            if (mine.isEmpty())
                throw fail(mustLead ? "Tu n'es chef d'aucune faction." : "Tu n'es dans aucune faction.");
            if (mine.size() > 1)
                throw fail("Tu es dans plusieurs factions, precise laquelle a la fin de la commande.");
            f = mine.get(0);
        }
        if (mustLead && !f.isLeader(p.getUUID()))
            throw fail("Seul le chef de " + f.name + " peut faire ca.");
        return f;
    }

    // ------------------------------------------------------------------ commandes

    private static int help(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        String[] lines = {
                "/faction creer <nom> : cree une faction (tu en es le chef)",
                "/faction inviter <joueur> [faction] : invite un joueur",
                "/faction rejoindre <faction> : accepte une invitation",
                "/faction quitter [faction] : quitte une faction",
                "/faction exclure <joueur> [faction] : exclut un membre (chef)",
                "/faction chef <joueur> [faction] : donne le role de chef (chef)",
                "/faction claim [faction] [rayon] : claim le chunk ou tu es au nom de la faction",
                "/faction unclaim [rayon] : unclaim les chunks de tes factions autour de toi",
                "/faction forceload : active/coupe le forceload du chunk de faction ou tu es",
                "/faction couleur <couleur ou #RRGGBB> [faction] : couleur des claims (chef)",
                "/faction dissoudre <faction> confirmer : supprime la faction et ses claims (chef)",
                "/faction info [faction], /faction liste",
                "[faction] est optionnel si tu n'es que dans une faction. /f marche aussi."
        };
        s.sendSuccess(() -> prefix().append(Component.literal("Commandes").withStyle(ChatFormatting.YELLOW)), false);
        for (String l : lines)
            s.sendSuccess(() -> Component.literal(l).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int create(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        String name = StringArgumentType.getString(c, "nom");
        if (!NAME.matcher(name).matches())
            throw fail("Nom invalide : 3 a 20 caracteres, lettres, chiffres, _ ou -.");
        if (m.byName(name) != null)
            throw fail("La faction " + name + " existe deja.");
        if (m.factionsOf(p.getUUID()).size() >= FactionConfig.MAX_FACTIONS_PER_PLAYER.get())
            throw fail("Tu es deja dans " + FactionConfig.MAX_FACTIONS_PER_PLAYER.get() + " factions, c'est le maximum.");
        Faction f = m.create(name, p);
        ok(c.getSource(), "Faction " + f.name + " creee. Invite du monde avec /faction inviter <joueur>.");
        return 1;
    }

    private static int invite(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
        FactionManager m = manager();
        Faction f = pick(m, p, factionName, true);
        if (f.isMember(target.getUUID()))
            throw fail(target.getGameProfile().getName() + " est deja dans " + f.name + ".");
        m.invite(f, target.getUUID());
        target.sendSystemMessage(prefix()
                .append(Component.literal(p.getGameProfile().getName() + " t'invite dans la faction " + f.name + ". ")
                        .withStyle(ChatFormatting.WHITE))
                .append(run("[Rejoindre]", "/faction rejoindre " + f.name, ChatFormatting.GREEN)));
        ok(c.getSource(), "Invitation envoyee a " + target.getGameProfile().getName() + ".");
        return 1;
    }

    private static int join(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        String name = StringArgumentType.getString(c, "faction");
        Faction f = m.byName(name);
        if (f == null)
            throw fail("La faction " + name + " n'existe pas.");
        if (f.isMember(p.getUUID()))
            throw fail("Tu es deja dans " + f.name + ".");
        if (!m.isInvited(f, p.getUUID()))
            throw fail("Tu n'as pas ete invite dans " + f.name + ".");
        if (m.factionsOf(p.getUUID()).size() >= FactionConfig.MAX_FACTIONS_PER_PLAYER.get())
            throw fail("Tu es deja dans " + FactionConfig.MAX_FACTIONS_PER_PLAYER.get() + " factions, c'est le maximum.");
        m.join(f, p);
        tell(m, f, Component.literal(p.getGameProfile().getName() + " a rejoint " + f.name + ".").withStyle(ChatFormatting.WHITE), p.getUUID());
        ok(c.getSource(), "Tu as rejoint " + f.name + ". Tu as acces a tous ses chunks.");
        return 1;
    }

    private static int leave(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        Faction f = pick(m, p, factionName, false);
        if (f.isLeader(p.getUUID())) {
            if (f.members.size() > 1)
                throw fail("Tu es le chef : passe le role a quelqu'un avec /faction chef <joueur> avant de partir.");
            throw fail("Tu es seul dans " + f.name + " : supprime-la avec /faction dissoudre " + f.name + " confirmer.");
        }
        m.removeMember(f, p.getUUID());
        tell(m, f, Component.literal(p.getGameProfile().getName() + " a quitte " + f.name + ".").withStyle(ChatFormatting.WHITE), null);
        ok(c.getSource(), "Tu as quitte " + f.name + ".");
        return 1;
    }

    private static int kick(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        Faction f = pick(m, p, factionName, true);
        String targetName = StringArgumentType.getString(c, "joueur");
        UUID target = f.memberByName(targetName);
        if (target == null)
            throw fail(targetName + " n'est pas dans " + f.name + ".");
        if (target.equals(p.getUUID()))
            throw fail("Tu ne peux pas t'exclure toi-meme.");
        String realName = f.nameOf(target);
        m.removeMember(f, target);
        ServerPlayer tp = m.server().getPlayerList().getPlayer(target);
        if (tp != null)
            tp.sendSystemMessage(prefix().append(Component.literal("Tu as ete exclu de " + f.name + ".").withStyle(ChatFormatting.RED)));
        tell(m, f, Component.literal(realName + " a ete exclu de " + f.name + ".").withStyle(ChatFormatting.WHITE), p.getUUID());
        ok(c.getSource(), realName + " a ete exclu.");
        return 1;
    }

    private static int lead(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        Faction f = pick(m, p, factionName, true);
        String targetName = StringArgumentType.getString(c, "joueur");
        UUID target = f.memberByName(targetName);
        if (target == null)
            throw fail(targetName + " n'est pas dans " + f.name + ".");
        if (target.equals(p.getUUID()))
            throw fail("Tu es deja le chef.");
        m.setLeader(f, target);
        tell(m, f, Component.literal(f.nameOf(target) + " est le nouveau chef de " + f.name + ".").withStyle(ChatFormatting.WHITE), null);
        return 1;
    }

    private static int claim(CommandContext<CommandSourceStack> c, String factionName, int radius) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        Faction f = pick(m, p, factionName, false);
        int maxR = FactionConfig.MAX_RADIUS.get();
        if (radius > maxR)
            throw fail("Rayon maximum : " + maxR + ".");
        int max = FactionConfig.MAX_CLAIMS.get();
        IServerClaimsManagerAPI cm = m.claims();
        ResourceLocation dim = p.serverLevel().dimension().location();
        ChunkPos at = p.chunkPosition();
        int done = 0, already = 0, failed = 0;
        Component lastError = null;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                int x = at.x + dx, z = at.z + dz;
                if (m.ownerOf(dim, x, z) == f) {
                    already++;
                    continue;
                }
                if (m.claimCount(f) >= max) {
                    failed++;
                    lastError = Component.literal("Limite de la faction atteinte (" + max + " chunks).");
                    continue;
                }
                var res = cm.tryToClaim(dim, f.claimId(), -1, dim, at.x, at.z, x, z, false);
                if (res.getResultType().success)
                    done++;
                else {
                    failed++;
                    lastError = res.getMessage();
                }
            }
        if (radius == 0 && done == 0 && already == 0 && lastError != null)
            throw new SimpleCommandExceptionType(lastError).create();
        if (radius == 0 && already == 1)
            throw fail("Ce chunk est deja a " + f.name + ".");
        StringBuilder sb = new StringBuilder();
        sb.append(done).append(done > 1 ? " chunks claimes" : " chunk claime").append(" pour ").append(f.name);
        if (already > 0)
            sb.append(", ").append(already).append(" deja a la faction");
        if (failed > 0)
            sb.append(", ").append(failed).append(" impossible(s)");
        sb.append(". Total : ").append(m.claimCount(f)).append("/").append(max).append(".");
        final String text = sb.toString();
        final Component err = failed > 0 ? lastError : null;
        c.getSource().sendSuccess(() -> {
            MutableComponent msg = prefix().append(Component.literal(text).withStyle(ChatFormatting.WHITE));
            if (err != null)
                msg.append(Component.literal(" Raison : ").withStyle(ChatFormatting.GRAY)).append(err);
            return msg;
        }, false);
        return Math.max(done, 1);
    }

    private static int unclaim(CommandContext<CommandSourceStack> c, int radius) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        int maxR = FactionConfig.MAX_RADIUS.get();
        if (radius > maxR)
            throw fail("Rayon maximum : " + maxR + ".");
        IServerClaimsManagerAPI cm = m.claims();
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
                if (!FactionConfig.MEMBERS_CAN_UNCLAIM.get() && !f.isLeader(p.getUUID())) {
                    refused = f.name;
                    continue;
                }
                FactionManager.ChunkRef ref = new FactionManager.ChunkRef(dim, x, z);
                if (m.isForced(f, ref))
                    m.setForced(f, ref, false);
                var res = cm.tryToUnclaim(dim, f.claimId(), dim, at.x, at.z, x, z, false);
                if (res.getResultType().success)
                    done++;
            }
        if (done == 0) {
            if (refused != null)
                throw fail("Seul le chef de " + refused + " peut unclaim ses chunks.");
            throw fail(radius == 0 ? "Ce chunk n'appartient a aucune de tes factions." : "Aucun chunk de tes factions dans ce rayon.");
        }
        ok(c.getSource(), done + (done > 1 ? " chunks liberes." : " chunk libere."));
        return done;
    }

    private static int forceload(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        ResourceLocation dim = p.serverLevel().dimension().location();
        ChunkPos at = p.chunkPosition();
        Faction f = m.ownerOf(dim, at.x, at.z);
        if (f == null || !f.isMember(p.getUUID()))
            throw fail("Ce chunk n'appartient a aucune de tes factions.");
        if (!FactionConfig.MEMBERS_CAN_UNCLAIM.get() && !f.isLeader(p.getUUID()))
            throw fail("Seul le chef de " + f.name + " peut gerer le forceload.");
        FactionManager.ChunkRef ref = new FactionManager.ChunkRef(dim, at.x, at.z);
        if (m.isForced(f, ref)) {
            m.setForced(f, ref, false);
            ok(c.getSource(), "Forceload coupe sur ce chunk (" + f.forced.size() + "/" + FactionConfig.MAX_FORCELOADS.get() + ").");
            return 1;
        }
        int max = FactionConfig.MAX_FORCELOADS.get();
        if (f.forced.size() >= max)
            throw fail(f.name + " a deja " + max + " chunks forceload, c'est le maximum.");
        m.setForced(f, ref, true);
        ok(c.getSource(), "Ce chunk reste charge en permanence, meme sans joueur (" + f.forced.size() + "/" + max + ").");
        return 1;
    }

    private static int color(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        Faction f = pick(m, p, factionName, true);
        String v = StringArgumentType.getString(c, "couleur").toLowerCase(Locale.ROOT);
        Integer rgb = COLORS.get(v);
        if (rgb == null) {
            String hex = v.startsWith("#") ? v.substring(1) : v;
            if (!hex.matches("[0-9a-f]{6}"))
                throw fail("Couleur inconnue. Choix : " + String.join(", ", COLORS.keySet()) + ", ou #RRGGBB.");
            rgb = Integer.parseInt(hex, 16);
        }
        m.setColor(f, rgb);
        ok(c.getSource(), "Couleur de " + f.name + " changee.");
        return 1;
    }

    private static int disband(CommandContext<CommandSourceStack> c, boolean confirmed) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        FactionManager m = manager();
        Faction f = pick(m, p, StringArgumentType.getString(c, "faction"), true);
        if (!confirmed) {
            int n = m.claimCount(f);
            c.getSource().sendSuccess(() -> prefix()
                    .append(Component.literal("Ca supprime " + f.name + " et libere ses " + n + " chunks. ").withStyle(ChatFormatting.RED))
                    .append(run("[Confirmer]", "/faction dissoudre " + f.name + " confirmer", ChatFormatting.RED)), false);
            return 1;
        }
        int n = m.disband(f);
        tell(m, f, Component.literal("La faction " + f.name + " a ete dissoute.").withStyle(ChatFormatting.RED), p.getUUID());
        ok(c.getSource(), f.name + " est dissoute, " + n + " chunks liberes.");
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        FactionManager m = manager();
        Faction f;
        if (factionName != null) {
            f = m.byName(factionName);
            if (f == null)
                throw fail("La faction " + factionName + " n'existe pas.");
        } else
            f = pick(m, c.getSource().getPlayerOrException(), null, false);
        List<String> names = new ArrayList<>();
        for (UUID id : f.memberIds())
            names.add(f.nameOf(id) + (f.isLeader(id) ? " (chef)" : ""));
        CommandSourceStack s = c.getSource();
        String hex = String.format("#%06X", f.color);
        s.sendSuccess(() -> prefix().append(Component.literal(f.name)
                .withStyle(st -> st.withColor(f.color).withBold(true))), false);
        s.sendSuccess(() -> Component.literal("Membres : " + String.join(", ", names)).withStyle(ChatFormatting.GRAY), false);
        s.sendSuccess(() -> Component.literal("Chunks : " + m.claimCount(f) + "/" + FactionConfig.MAX_CLAIMS.get()
                + "  Forceload : " + f.forced.size() + "/" + FactionConfig.MAX_FORCELOADS.get()
                + "  Couleur : " + hex).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        FactionManager m = manager();
        CommandSourceStack s = c.getSource();
        if (m.all().isEmpty()) {
            s.sendSuccess(() -> prefix().append(Component.literal("Aucune faction pour l'instant.").withStyle(ChatFormatting.WHITE)), false);
            return 0;
        }
        s.sendSuccess(() -> prefix().append(Component.literal(m.all().size() + " faction(s)").withStyle(ChatFormatting.YELLOW)), false);
        for (Faction f : m.all()) {
            String line = f.name + " : " + f.members.size() + " membre(s), " + m.claimCount(f) + " chunks, chef " + f.nameOf(f.leaderId());
            s.sendSuccess(() -> Component.literal(line).withStyle(st -> st.withColor(f.color)), false);
        }
        return m.all().size();
    }
}
