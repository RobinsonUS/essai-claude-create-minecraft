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
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /faction (alias /f). Sans argument : ouvre le menu. */
public final class FactionCommands {

    private FactionCommands() {
    }

    @FunctionalInterface
    private interface Action {
        void run(ServerPlayer p, CommandContext<CommandSourceStack> c) throws CommandSyntaxException;
    }

    /** Execute une action joueur et transforme les FactionException en erreur de commande. */
    private static int run(CommandContext<CommandSourceStack> c, Action a) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        try {
            a.run(p, c);
        } catch (FactionActions.FactionException e) {
            throw new SimpleCommandExceptionType(Component.literal(e.getMessage())).create();
        }
        return 1;
    }

    private static String str(CommandContext<CommandSourceStack> c, String name) {
        return StringArgumentType.getString(c, name);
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

    private static final SuggestionProvider<CommandSourceStack> TARGETS = (c, b) -> {
        FactionManager m = FactionManager.get();
        List<String> names = new ArrayList<>();
        names.add("me");
        if (m != null && c.getSource().getEntity() instanceof ServerPlayer p)
            m.factionsOf(p.getUUID()).forEach(f -> names.add(f.name));
        return SharedSuggestionProvider.suggest(names, b);
    };

    private static final SuggestionProvider<CommandSourceStack> INVITES = (c, b) -> {
        FactionManager m = FactionManager.get();
        List<String> names = new ArrayList<>();
        if (m != null && c.getSource().getEntity() instanceof ServerPlayer p)
            m.invitesOf(p.getUUID()).forEach(f -> names.add(f.name));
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

    private static final SuggestionProvider<CommandSourceStack> COLORS = (c, b) -> {
        List<String> names = new ArrayList<>();
        for (DyeColor d : DyeColor.values())
            names.add(d.getName());
        return SharedSuggestionProvider.suggest(names, b);
    };

    // ------------------------------------------------------------------ arbre

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralCommandNode<CommandSourceStack> root = d.register(literal("faction")
                .executes(c -> run(c, (p, x) -> FactionMenus.openMain(p)))
                .then(literal("menu").executes(c -> run(c, (p, x) -> FactionMenus.openMain(p))))
                .then(literal("help").executes(FactionCommands::help))
                .then(literal("create")
                        .then(argument("name", StringArgumentType.word())
                                .executes(c -> run(c, (p, x) -> FactionActions.create(p, str(x, "name"))))))
                .then(literal("invite")
                        .then(argument("player", EntityArgument.player())
                                .executes(c -> run(c, (p, x) -> FactionActions.invite(p,
                                        FactionActions.pick(p, null, true), EntityArgument.getPlayer(x, "player"))))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> run(c, (p, x) -> FactionActions.invite(p,
                                                FactionActions.pick(p, str(x, "faction"), true), EntityArgument.getPlayer(x, "player")))))))
                .then(literal("join")
                        .then(argument("faction", StringArgumentType.word()).suggests(INVITES)
                                .executes(c -> run(c, (p, x) -> FactionActions.join(p, existing(str(x, "faction")))))))
                .then(literal("leave")
                        .executes(c -> run(c, (p, x) -> FactionActions.leave(p, FactionActions.pick(p, null, false))))
                        .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                .executes(c -> run(c, (p, x) -> FactionActions.leave(p, FactionActions.pick(p, str(x, "faction"), false))))))
                .then(literal("kick")
                        .then(argument("player", StringArgumentType.word()).suggests(MEMBERS)
                                .executes(c -> run(c, (p, x) -> {
                                    Faction f = FactionActions.pick(p, null, true);
                                    FactionActions.kick(p, f, f.memberByName(str(x, "player")));
                                }))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> run(c, (p, x) -> {
                                            Faction f = FactionActions.pick(p, str(x, "faction"), true);
                                            FactionActions.kick(p, f, f.memberByName(str(x, "player")));
                                        })))))
                .then(literal("leader")
                        .then(argument("player", StringArgumentType.word()).suggests(MEMBERS)
                                .executes(c -> run(c, (p, x) -> {
                                    Faction f = FactionActions.pick(p, null, true);
                                    FactionActions.setLeader(p, f, f.memberByName(str(x, "player")));
                                }))
                                .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                        .executes(c -> run(c, (p, x) -> {
                                            Faction f = FactionActions.pick(p, str(x, "faction"), true);
                                            FactionActions.setLeader(p, f, f.memberByName(str(x, "player")));
                                        })))))
                .then(literal("claim")
                        .executes(c -> run(c, (p, x) -> FactionActions.claimHere(p, FactionActions.pick(p, null, false), 0)))
                        .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                .executes(c -> run(c, (p, x) -> FactionActions.claimHere(p, FactionActions.pick(p, str(x, "faction"), false), 0)))
                                .then(argument("radius", IntegerArgumentType.integer(0, 5))
                                        .executes(c -> run(c, (p, x) -> FactionActions.claimHere(p,
                                                FactionActions.pick(p, str(x, "faction"), false), IntegerArgumentType.getInteger(x, "radius")))))))
                .then(literal("unclaim")
                        .executes(c -> run(c, (p, x) -> FactionActions.unclaimHere(p, 0)))
                        .then(argument("radius", IntegerArgumentType.integer(0, 5))
                                .executes(c -> run(c, (p, x) -> FactionActions.unclaimHere(p, IntegerArgumentType.getInteger(x, "radius"))))))
                .then(literal("forceload").executes(c -> run(c, (p, x) -> FactionActions.toggleForceloadHere(p))))
                .then(literal("target")
                        .then(argument("faction", StringArgumentType.word()).suggests(TARGETS)
                                .executes(c -> run(c, (p, x) -> {
                                    String n = str(x, "faction");
                                    FactionActions.setMapTarget(p, n.equalsIgnoreCase("me") ? null : FactionActions.pick(p, n, false));
                                }))))
                .then(literal("color")
                        .then(argument("color", StringArgumentType.greedyString()).suggests(COLORS)
                                .executes(c -> run(c, (p, x) -> {
                                    String[] parts = str(x, "color").trim().split("\\s+");
                                    Faction f = FactionActions.pick(p, parts.length > 1 ? parts[1] : null, true);
                                    FactionActions.setColor(p, f, FactionActions.parseColor(parts[0]));
                                }))))
                .then(literal("disband")
                        .then(argument("faction", StringArgumentType.word()).suggests(MINE)
                                .executes(c -> run(c, (p, x) -> FactionMenus.openDisbandConfirm(p, FactionActions.pick(p, str(x, "faction"), true))))
                                .then(literal("confirm")
                                        .executes(c -> run(c, (p, x) -> FactionActions.disband(p, FactionActions.pick(p, str(x, "faction"), true)))))))
                .then(literal("info")
                        .executes(c -> info(c, null))
                        .then(argument("faction", StringArgumentType.word()).suggests(ALL)
                                .executes(c -> info(c, str(c, "faction")))))
                .then(literal("list").executes(FactionCommands::list)));
        d.register(literal("f").executes(c -> run(c, (p, x) -> FactionMenus.openMain(p))).redirect(root));
    }

    private static Faction existing(String name) {
        Faction f = FactionActions.manager().byName(name);
        if (f == null)
            throw new FactionActions.FactionException("La faction " + name + " n'existe pas.");
        return f;
    }

    // ------------------------------------------------------------------ commandes sans joueur obligatoire

    private static int help(CommandContext<CommandSourceStack> c) {
        CommandSourceStack s = c.getSource();
        String[] lines = {
                "/faction : ouvre le menu (tout se fait aussi depuis la)",
                "/faction create <name>",
                "/faction invite <player> [faction]   (chef)",
                "/faction join <faction>",
                "/faction leave [faction]",
                "/faction kick <player> [faction]   (chef)",
                "/faction leader <player> [faction]   (chef)",
                "/faction claim [faction] [radius]   : claim le chunk ou tu es",
                "/faction unclaim [radius]",
                "/faction forceload   : bascule le forceload du chunk ou tu es",
                "/faction target <faction|me>   : pour qui tu claimes depuis la carte",
                "/faction color <color|#RRGGBB> [faction]   (chef)",
                "/faction disband <faction>   (chef)",
                "/faction info [faction], /faction list",
                "[faction] est optionnel si tu n'es que dans une faction. /f marche aussi."
        };
        s.sendSuccess(() -> FactionActions.prefix().append(Component.literal("Commandes").withStyle(ChatFormatting.YELLOW)), false);
        for (String l : lines)
            s.sendSuccess(() -> Component.literal(l).withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int info(CommandContext<CommandSourceStack> c, String factionName) throws CommandSyntaxException {
        try {
            FactionManager m = FactionActions.manager();
            Faction f = factionName != null ? existing(factionName)
                    : FactionActions.pick(c.getSource().getPlayerOrException(), null, false);
            List<String> names = new ArrayList<>();
            for (UUID id : f.memberIds())
                names.add(f.nameOf(id) + (f.isLeader(id) ? " (chef)" : ""));
            CommandSourceStack s = c.getSource();
            String hex = String.format("#%06X", f.color);
            s.sendSuccess(() -> FactionActions.prefix().append(Component.literal(f.name)
                    .withStyle(st -> st.withColor(f.color).withBold(true))), false);
            s.sendSuccess(() -> Component.literal("Membres : " + String.join(", ", names)).withStyle(ChatFormatting.GRAY), false);
            s.sendSuccess(() -> Component.literal("Chunks : " + m.claimCount(f) + "/" + FactionConfig.MAX_CLAIMS.get()
                    + "  Forceload : " + f.forced.size() + "/" + FactionConfig.MAX_FORCELOADS.get()
                    + "  Couleur : " + hex).withStyle(ChatFormatting.GRAY), false);
            return 1;
        } catch (FactionActions.FactionException e) {
            throw new SimpleCommandExceptionType(Component.literal(e.getMessage())).create();
        }
    }

    private static int list(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        try {
            FactionManager m = FactionActions.manager();
            CommandSourceStack s = c.getSource();
            if (m.all().isEmpty()) {
                s.sendSuccess(() -> FactionActions.prefix().append(Component.literal("Aucune faction pour l'instant.")
                        .withStyle(ChatFormatting.WHITE)), false);
                return 0;
            }
            s.sendSuccess(() -> FactionActions.prefix().append(Component.literal(m.all().size() + " faction(s)")
                    .withStyle(ChatFormatting.YELLOW)), false);
            for (Faction f : m.all()) {
                String line = f.name + " : " + f.members.size() + " membre(s), " + m.claimCount(f) + " chunks, chef " + f.nameOf(f.leaderId());
                s.sendSuccess(() -> Component.literal(line).withStyle(st -> st.withColor(f.color)), false);
            }
            return m.all().size();
        } catch (FactionActions.FactionException e) {
            throw new SimpleCommandExceptionType(Component.literal(e.getMessage())).create();
        }
    }
}
