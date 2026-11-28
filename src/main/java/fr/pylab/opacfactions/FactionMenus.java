package fr.pylab.opacfactions;

import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Les menus graphiques (/faction sans argument). */
public final class FactionMenus {

    private FactionMenus() {
    }

    // ------------------------------------------------------------------ objets

    private static ItemStack item(Item item, Component name, String... lore) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME, name.copy().withStyle(st -> st.withItalic(false)));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String l : lore)
                lines.add(Component.literal(l).withStyle(Style.EMPTY.withItalic(false).withColor(ChatFormatting.GRAY)));
            s.set(DataComponents.LORE, new ItemLore(lines));
        }
        s.set(DataComponents.HIDE_ADDITIONAL_TOOLTIP, Unit.INSTANCE);
        return s;
    }

    private static ItemStack item(Item item, String name, ChatFormatting color, String... lore) {
        return item(item, Component.literal(name).withStyle(color), lore);
    }

    private static ItemStack glow(ItemStack s) {
        s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }

    private static ItemStack head(UUID id, String name, Component title, String... lore) {
        ItemStack s = item(Items.PLAYER_HEAD, title, lore);
        s.set(DataComponents.PROFILE, new ResolvableProfile(new GameProfile(id, name)));
        return s;
    }

    private static ItemStack head(ServerPlayer p, Component title, String... lore) {
        ItemStack s = item(Items.PLAYER_HEAD, title, lore);
        s.set(DataComponents.PROFILE, new ResolvableProfile(p.getGameProfile()));
        return s;
    }

    private static DyeColor nearestDye(int rgb) {
        DyeColor best = DyeColor.WHITE;
        long bestD = Long.MAX_VALUE;
        for (DyeColor d : DyeColor.values()) {
            int c = d.getTextureDiffuseColor();
            long dr = ((c >> 16) & 255) - ((rgb >> 16) & 255);
            long dg = ((c >> 8) & 255) - ((rgb >> 8) & 255);
            long db = (c & 255) - (rgb & 255);
            long dist = dr * dr + dg * dg + db * db;
            if (dist < bestD) {
                bestD = dist;
                best = d;
            }
        }
        return best;
    }

    private static Item wool(DyeColor d) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(d.getName() + "_wool"));
    }

    private static MutableComponent factionName(Faction f) {
        return Component.literal(f.name).withStyle(st -> st.withColor(f.color).withBold(true));
    }

    // ------------------------------------------------------------------ menu principal

    public static void openMain(ServerPlayer p) {
        FactionManager m = FactionActions.manager();
        List<Faction> mine = m.factionsOf(p.getUUID());
        Faction target = m.mapTarget(p.getUUID());
        ButtonMenu.Builder b = new ButtonMenu.Builder(3);

        b.set(4, glow(item(Items.FILLED_MAP, "Claim depuis la carte : " + (target == null ? "pour toi" : "pour " + target.name),
                ChatFormatting.AQUA,
                "Quand tu fais clic droit > Claim sur la carte,",
                "le chunk va a cette cible.",
                "",
                "Clic : changer")), pl -> {
            List<Faction> list = FactionActions.manager().factionsOf(pl.getUUID());
            Faction cur = FactionActions.manager().mapTarget(pl.getUUID());
            int i = cur == null ? -1 : list.indexOf(cur);
            Faction next = i + 1 < list.size() ? list.get(i + 1) : null;
            FactionActions.setMapTarget(pl, next);
            openMain(pl);
        });

        if (mine.isEmpty())
            b.set(13, item(Items.BOOK, "Tu n'es dans aucune faction", ChatFormatting.GRAY,
                    "Cree la tienne ci-dessous,", "ou accepte une invitation."));
        for (int i = 0; i < mine.size() && i < 7; i++) {
            Faction f = mine.get(i);
            b.set(10 + i, item(wool(nearestDye(f.color)), factionName(f),
                    "Chef : " + f.nameOf(f.leaderId()),
                    f.members.size() + " membre(s), " + m.claimCount(f) + " chunks",
                    "",
                    "Clic : ouvrir"), pl -> openFaction(pl, f));
        }

        List<Faction> inv = m.invitesOf(p.getUUID());
        for (int i = 0; i < inv.size() && i < 4; i++) {
            Faction f = inv.get(i);
            b.set(18 + i, glow(item(Items.PAPER, Component.literal("Invitation : ").withStyle(ChatFormatting.GREEN).append(factionName(f)),
                    "Clic : rejoindre")), pl -> {
                FactionActions.join(pl, f);
                openFaction(pl, f);
            });
        }

        b.set(22, item(Items.EMERALD, "Creer une faction", ChatFormatting.GREEN,
                "Tu choisis le nom dans le chat."), pl -> ChatPrompts.ask(pl, "Ecris le nom de la nouvelle faction dans le chat.",
                text -> openFaction(pl, FactionActions.create(pl, text))));
        b.set(26, item(Items.BARRIER, "Fermer", ChatFormatting.RED), ServerPlayer::closeContainer);
        b.open(p, Component.literal("Factions"));
    }

    // ------------------------------------------------------------------ une faction

    public static void openFaction(ServerPlayer p, Faction f) {
        FactionManager m = FactionActions.manager();
        if (m.byName(f.name) != f || !f.isMember(p.getUUID())) {
            openMain(p);
            return;
        }
        boolean leader = f.isLeader(p.getUUID());
        ButtonMenu.Builder b = new ButtonMenu.Builder(5);

        b.set(4, item(wool(nearestDye(f.color)), factionName(f),
                "Chef : " + f.nameOf(f.leaderId()),
                "Membres : " + f.members.size(),
                "Chunks : " + m.claimCount(f) + "/" + FactionConfig.MAX_CLAIMS.get(),
                "Forceload : " + f.forced.size() + "/" + FactionConfig.MAX_FORCELOADS.get()));

        int slot = 9;
        for (UUID id : f.memberIds()) {
            if (slot > 26)
                break;
            String n = f.nameOf(id);
            boolean isLeader = f.isLeader(id);
            Component title = Component.literal(n).withStyle(isLeader ? ChatFormatting.GOLD : ChatFormatting.WHITE);
            if (leader && !id.equals(p.getUUID()))
                b.set(slot, head(id, n, title, isLeader ? "Chef" : "Membre", "", "Clic : gerer"), pl -> openMember(pl, f, id));
            else
                b.set(slot, head(id, n, title, isLeader ? "Chef" : "Membre"));
            slot++;
        }

        String chefOnly = "Reserve au chef";
        b.set(36, item(Items.WRITABLE_BOOK, "Inviter un joueur", leader ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY,
                leader ? "Choisis parmi les joueurs connectes" : chefOnly), pl -> {
            if (f.isLeader(pl.getUUID()))
                openInvite(pl, f);
        });
        b.set(37, item(wool(nearestDye(f.color)), "Couleur sur la carte", leader ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY,
                leader ? "Clic : choisir" : chefOnly), pl -> {
            if (f.isLeader(pl.getUUID()))
                openColors(pl, f);
        });

        boolean isTarget = m.mapTarget(p.getUUID()) == f;
        ItemStack targetItem = item(Items.FILLED_MAP, isTarget ? "Tes claims sur la carte vont a " + f.name : "Claimer pour " + f.name + " depuis la carte",
                ChatFormatting.AQUA,
                isTarget ? "Clic : claimer pour toi a la place" : "Clic : activer",
                "Ensuite, clic droit > Claim sur la carte");
        b.set(38, isTarget ? glow(targetItem) : targetItem, pl -> {
            FactionActions.setMapTarget(pl, FactionActions.manager().mapTarget(pl.getUUID()) == f ? null : f);
            openFaction(pl, f);
        });

        b.set(39, item(Items.GRASS_BLOCK, "Claim le chunk ou je suis", ChatFormatting.GREEN), pl -> {
            FactionActions.claimHere(pl, f, 0);
            openFaction(pl, f);
        });
        b.set(40, item(Items.DEAD_BUSH, "Unclaim le chunk ou je suis", ChatFormatting.RED), pl -> {
            FactionActions.unclaimHere(pl, 0);
            openFaction(pl, f);
        });
        b.set(41, item(Items.ENDER_EYE, "Forceload le chunk ou je suis", ChatFormatting.LIGHT_PURPLE,
                "Le chunk reste charge meme sans joueur.", "Clic : activer / couper"), pl -> {
            ChunkPos at = pl.chunkPosition();
            FactionManager.ChunkRef ref = new FactionManager.ChunkRef(pl.serverLevel().dimension().location(), at.x, at.z);
            if (FactionActions.manager().ownerOf(ref.dim(), ref.x(), ref.z()) != f)
                throw new FactionActions.FactionException("Ce chunk n'appartient pas a " + f.name + ".");
            FactionActions.setForceload(pl, f, ref, !FactionActions.manager().isForced(f, ref));
            openFaction(pl, f);
        });

        if (leader)
            b.set(43, item(Items.TNT, "Dissoudre la faction", ChatFormatting.RED, "Libere tous ses chunks"), pl -> openDisbandConfirm(pl, f));
        else
            b.set(43, item(Items.IRON_DOOR, "Quitter la faction", ChatFormatting.RED), pl -> openConfirm(pl,
                    "Quitter " + f.name + " ?", x -> {
                        FactionActions.leave(x, f);
                        openMain(x);
                    }, x -> openFaction(x, f)));
        b.set(44, item(Items.ARROW, "Retour", ChatFormatting.GRAY), FactionMenus::openMain);
        b.open(p, Component.literal("Faction " + f.name));
    }

    private static void openMember(ServerPlayer p, Faction f, UUID target) {
        String n = f.nameOf(target);
        ButtonMenu.Builder b = new ButtonMenu.Builder(3);
        b.set(4, head(target, n, Component.literal(n).withStyle(ChatFormatting.WHITE)));
        b.set(11, item(Items.GOLDEN_HELMET, "Nommer chef", ChatFormatting.GOLD, "Tu deviens simple membre."), pl -> openConfirm(pl,
                "Donner le role de chef a " + n + " ?", x -> {
                    FactionActions.setLeader(x, f, target);
                    openFaction(x, f);
                }, x -> openMember(x, f, target)));
        b.set(15, item(Items.IRON_SWORD, "Exclure", ChatFormatting.RED), pl -> openConfirm(pl,
                "Exclure " + n + " ?", x -> {
                    FactionActions.kick(x, f, target);
                    openFaction(x, f);
                }, x -> openMember(x, f, target)));
        b.set(22, item(Items.ARROW, "Retour", ChatFormatting.GRAY), pl -> openFaction(pl, f));
        b.open(p, Component.literal(n));
    }

    private static void openInvite(ServerPlayer p, Faction f) {
        ButtonMenu.Builder b = new ButtonMenu.Builder(6);
        int slot = 0;
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            if (f.isMember(other.getUUID()))
                continue;
            if (slot > 44)
                break;
            b.set(slot++, head(other, Component.literal(other.getGameProfile().getName()).withStyle(ChatFormatting.WHITE),
                    "Clic : inviter"), pl -> {
                ServerPlayer t = pl.server.getPlayerList().getPlayer(other.getUUID());
                if (t == null)
                    throw new FactionActions.FactionException("Ce joueur n'est plus connecte.");
                FactionActions.invite(pl, f, t);
                openFaction(pl, f);
            });
        }
        if (slot == 0)
            b.set(22, item(Items.BOOK, "Personne a inviter", ChatFormatting.GRAY, "Tous les joueurs connectes", "sont deja dans la faction."));
        b.set(49, item(Items.ARROW, "Retour", ChatFormatting.GRAY), pl -> openFaction(pl, f));
        b.open(p, Component.literal("Inviter dans " + f.name));
    }

    private static void openColors(ServerPlayer p, Faction f) {
        ButtonMenu.Builder b = new ButtonMenu.Builder(3);
        DyeColor[] dyes = DyeColor.values();
        for (int i = 0; i < dyes.length; i++) {
            DyeColor d = dyes[i];
            int rgb = d.getTextureDiffuseColor() & 0xFFFFFF;
            ItemStack s = item(wool(d), Component.literal(d.getName()).withStyle(st -> st.withColor(rgb)), "Clic : choisir");
            if (nearestDye(f.color) == d)
                glow(s);
            b.set(i < 8 ? i : i + 1, s, pl -> {
                FactionActions.setColor(pl, f, rgb);
                openFaction(pl, f);
            });
        }
        b.set(22, item(Items.ARROW, "Retour", ChatFormatting.GRAY), pl -> openFaction(pl, f));
        b.open(p, Component.literal("Couleur de " + f.name));
    }

    public static void openDisbandConfirm(ServerPlayer p, Faction f) {
        int n = FactionActions.manager().claimCount(f);
        openConfirm(p, "Dissoudre " + f.name + " (" + n + " chunks) ?", x -> {
            FactionActions.disband(x, f);
            openMain(x);
        }, x -> openFaction(x, f));
    }

    private static void openConfirm(ServerPlayer p, String question, java.util.function.Consumer<ServerPlayer> yes,
                                    java.util.function.Consumer<ServerPlayer> no) {
        ButtonMenu.Builder b = new ButtonMenu.Builder(3);
        b.set(4, item(Items.PAPER, question, ChatFormatting.YELLOW));
        b.set(11, item(Items.LIME_WOOL, "Confirmer", ChatFormatting.GREEN), yes);
        b.set(15, item(Items.RED_WOOL, "Annuler", ChatFormatting.RED), no);
        b.open(p, Component.literal(question.length() > 32 ? question.substring(0, 32) : question));
    }
}
