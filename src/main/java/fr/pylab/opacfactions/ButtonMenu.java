package fr.pylab.opacfactions;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Menu "coffre" en lecture seule : chaque case peut porter une action.
 * Rien ne peut etre pris ou depose. Marche avec un client Minecraft sans mod.
 */
public final class ButtonMenu extends ChestMenu {

    /** Construit le contenu d'un menu avant de l'ouvrir. */
    public static final class Builder {
        private final int rows;
        private final SimpleContainer container;
        private final Map<Integer, Consumer<ServerPlayer>> actions = new HashMap<>();

        public Builder(int rows) {
            this.rows = rows;
            this.container = new SimpleContainer(rows * 9);
        }

        public Builder set(int slot, ItemStack stack) {
            container.setItem(slot, stack);
            return this;
        }

        public Builder set(int slot, ItemStack stack, Consumer<ServerPlayer> action) {
            container.setItem(slot, stack);
            actions.put(slot, action);
            return this;
        }

        public void open(ServerPlayer p, Component title) {
            p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ButtonMenu(id, inv, this), title));
        }
    }

    private final Map<Integer, Consumer<ServerPlayer>> actions;
    private final int size;

    private ButtonMenu(int id, Inventory inv, Builder b) {
        super(type(b.rows), id, inv, b.container, b.rows);
        this.actions = b.actions;
        this.size = b.rows * 9;
    }

    private static MenuType<?> type(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    @Override
    public void clicked(int slot, int button, ClickType clickType, Player player) {
        // on n'appelle jamais super : aucun objet ne bouge
        setCarried(ItemStack.EMPTY);
        broadcastFullState();
        if (!(player instanceof ServerPlayer sp) || slot < 0 || slot >= size)
            return;
        if (clickType != ClickType.PICKUP && clickType != ClickType.QUICK_MOVE)
            return;
        Consumer<ServerPlayer> action = actions.get(slot);
        if (action == null)
            return;
        // differe : l'action peut ouvrir un autre menu
        sp.server.execute(() -> {
            try {
                action.accept(sp);
            } catch (FactionActions.FactionException e) {
                FactionActions.error(sp, e.getMessage());
            }
        });
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
