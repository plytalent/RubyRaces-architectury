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
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceManager;
import ruby.ruby_races.race.Races;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Port of RaceSelectorGUI: 54-slot grid, black border, races from slot 10, 7 per row, sorted by name. */
public final class RaceSelectorGui extends ServerGui {
    private static final int SLOT_START = 10;
    private static final int COLUMNS = 7;

    private final Map<Integer, String> slotToRace = new HashMap<>();

    public static Component title() {
        return Component.literal("✦ ").withStyle(ChatFormatting.DARK_PURPLE)
                .append(Component.literal("Select Your Race").withStyle(ChatFormatting.LIGHT_PURPLE))
                .append(Component.literal(" ✦").withStyle(ChatFormatting.DARK_PURPLE));
    }

    public static void open(ServerPlayer player) {
        Compat.openMenu(player, title(), (id, inv, p) -> new RaceSelectorGui(id, inv, (ServerPlayer) p));
    }

    private RaceSelectorGui(int id, Inventory inv, ServerPlayer viewer) {
        super(6, id, inv, new SimpleContainer(54));
        populate(viewer);
    }

    private void populate(ServerPlayer viewer) {
        ItemStack border = Compat.icon(Items.BLACK_STAINED_GLASS_PANE, Component.literal(" "), List.of());
        for (int i = 0; i < 54; i++) {
            int row = i / 9, col = i % 9;
            if (row == 0 || row == rows - 1 || col == 0 || col == 8) box.setItem(i, border.copy());
        }

        box.setItem(49, Compat.icon(Items.BOOK, Component.literal("Race Info").withStyle(ChatFormatting.AQUA),
                List.of(Component.literal("Stats, resistances and passives").withStyle(ChatFormatting.GRAY))));

        PlayerData d = RaceManager.data(viewer);
        String currentId = d == null ? Races.DEFAULT_ID : d.race.id;

        List<Race> races = new ArrayList<>(Races.all());
        races.removeIf(r -> r.hidden);
        races.sort(Comparator.comparing(r -> r.name));

        int placed = 0;
        for (Race race : races) {
            int slot = SLOT_START + (placed / COLUMNS) * 9 + (placed % COLUMNS);
            if (slot >= 54 - 9) break; // keep the bottom border row
            boolean current = race.id.equals(currentId);
            boolean allowed = RaceManager.canUse(viewer, race);
            box.setItem(slot, icon(race, current, allowed));
            slotToRace.put(slot, race.id);
            placed++;
        }
    }

    private static ItemStack icon(Race race, boolean current, boolean allowed) {
        Component name = Component.empty()
                .append(current ? Component.literal("» ").withStyle(ChatFormatting.GREEN) : Component.empty())
                .append(Component.literal(race.name).withStyle(
                        allowed ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY, ChatFormatting.BOLD))
                .append(current ? Component.literal(" «").withStyle(ChatFormatting.GREEN) : Component.empty());

        Component status = current ? Component.literal("★ Current Race").withStyle(ChatFormatting.GREEN)
                : race.requiresCompanion && !allowed ? Component.literal("✗ Requires Companion Mod").withStyle(ChatFormatting.RED)
                : !allowed ? Component.literal("✗ Locked").withStyle(ChatFormatting.RED)
                : Component.literal("Click to select!").withStyle(ChatFormatting.YELLOW);

        return Compat.icon(allowed ? Items.NETHER_STAR : Items.GRAY_STAINED_GLASS_PANE, name, List.of(status));
    }

    @Override
    protected void onTopClick(ServerPlayer player, int slot, int button, ClickType type) {
        if (slot == 49) { RaceInfoGui.open(player, 0); return; }
        String raceId = slotToRace.get(slot);
        if (raceId == null) return;
        Race race = Races.get(raceId);
        if (race == null) {
            player.sendSystemMessage(Component.literal("Race not found!").withStyle(ChatFormatting.RED));
            return;
        }
        if (!RaceManager.canUse(player, race)) {
            if (race.requiresCompanion && (RaceManager.data(player) == null || RaceManager.data(player).companion() == null)) {
                player.sendSystemMessage(Component.literal("✗ This race requires the RubyRaces Companion Mod.")
                        .withStyle(ChatFormatting.RED));
            } else {
                player.sendSystemMessage(Component.literal("✗ You don't have permission to choose that race.")
                        .withStyle(ChatFormatting.RED));
            }
            return;
        }
        PlayerData d = RaceManager.data(player);
        if (d != null && d.race.id.equals(raceId) && !RaceManager.needsSelection(player)) {
            player.sendSystemMessage(Component.literal("You are already a ").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(race.name).withStyle(ChatFormatting.LIGHT_PURPLE))
                    .append(Component.literal("!").withStyle(ChatFormatting.YELLOW)));
            return;
        }
        if (RaceManager.setRace(player, raceId)) {
            player.sendSystemMessage(Component.literal("✔ You are now a ").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(race.name).withStyle(ChatFormatting.LIGHT_PURPLE))
                    .append(Component.literal("!").withStyle(ChatFormatting.GREEN)));
            player.closeContainer();
        }
    }
}
