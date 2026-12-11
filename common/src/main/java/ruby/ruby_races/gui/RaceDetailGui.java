package ruby.ruby_races.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceInfo;
import ruby.ruby_races.race.RaceManager;
import ruby.ruby_races.race.Races;

import java.util.List;

/** Full per-race information page. Nothing is changed until the player confirms. */
public final class RaceDetailGui extends ServerGui {
    private final String raceId;

    public static void open(ServerPlayer player, String raceId) {
        Race race = Races.get(raceId);
        if (race == null) {
            player.sendSystemMessage(Component.literal("Race not found!").withStyle(ChatFormatting.RED));
            return;
        }
        Compat.openMenu(player, title(race),
                (id, inv, p) -> new RaceDetailGui(id, inv, (ServerPlayer) p, raceId));
    }

    private static Component title(Race race) {
        return Component.literal("✦ ").withStyle(ChatFormatting.DARK_PURPLE)
                .append(Component.literal(race.name).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD))
                .append(Component.literal(" ✦").withStyle(ChatFormatting.DARK_PURPLE));
    }

    private RaceDetailGui(int id, Inventory inv, ServerPlayer viewer, String raceId) {
        super(6, id, inv, new SimpleContainer(54));
        this.raceId = raceId;
        populate(viewer);
    }

    private void populate(ServerPlayer viewer) {
        Race race = Races.get(raceId);
        if (race == null) return;

        ItemStack border = Compat.icon(Items.BLACK_STAINED_GLASS_PANE, Component.literal(" "), List.of());
        for (int i = 45; i < 54; i++) box.setItem(i, border.copy());

        List<Component> lines = RaceInfo.lines(race);
        // One entry per line makes the complete stat/passive list directly visible in the menu.
        int slot = 0;
        for (Component line : lines) {
            if (slot >= 45) break;
            box.setItem(slot++, Compat.icon(Items.PAPER, line, List.of()));
        }

        boolean allowed = RaceManager.canUse(viewer, race);
        PlayerDataState state = state(viewer, race);
        if (allowed && !state.alreadySelected) {
            box.setItem(48, Compat.icon(Items.LIME_CONCRETE,
                    Component.literal("Confirm Race").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    List.of(Component.literal("Choose " + race.name).withStyle(ChatFormatting.WHITE),
                            Component.literal("You will be asked to confirm.").withStyle(ChatFormatting.GRAY))));
        } else if (!allowed) {
            box.setItem(48, Compat.icon(Items.RED_CONCRETE,
                    Component.literal("Locked").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    List.of(Component.literal("You don't have permission to choose this race.").withStyle(ChatFormatting.GRAY))));
        } else {
            box.setItem(48, Compat.icon(Items.BARRIER,
                    Component.literal("Already Selected").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD),
                    List.of()));
        }

        box.setItem(50, Compat.icon(Items.ARROW,
                Component.literal("Back to Race Selection").withStyle(ChatFormatting.YELLOW), List.of()));
    }

    private record PlayerDataState(boolean alreadySelected) {}

    private static PlayerDataState state(ServerPlayer player, Race race) {
        var d = RaceManager.data(player);
        return new PlayerDataState(d != null && d.race.id.equals(race.id) && !RaceManager.needsSelection(player));
    }

    @Override
    protected void onTopClick(ServerPlayer player, int slot, int button, ClickType type) {
        Race race = Races.get(raceId);
        if (race == null) return;

        if (slot == 48 && RaceManager.canUse(player, race)) {
            var d = RaceManager.data(player);
            if (d != null && d.race.id.equals(raceId) && !RaceManager.needsSelection(player)) return;
            RaceConfirmGui.open(player, raceId);
            return;
        }
        if (slot == 50) {
            RaceSelectorGui.open(player);
        }
    }
}
