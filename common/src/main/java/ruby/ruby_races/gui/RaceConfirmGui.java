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

import java.util.ArrayList;
import java.util.List;

/** Final confirmation screen. The actual race switch only happens on Confirm. */
public final class RaceConfirmGui extends ServerGui {
    private final String raceId;

    public static void open(ServerPlayer player, String raceId) {
        Race race = Races.get(raceId);
        if (race == null) return;
        Compat.openMenu(player,
                Component.literal("Confirm Race").withStyle(ChatFormatting.DARK_PURPLE),
                (id, inv, p) -> new RaceConfirmGui(id, inv, (ServerPlayer) p, raceId));
    }

    private RaceConfirmGui(int id, Inventory inv, ServerPlayer player, String raceId) {
        super(3, id, inv, new SimpleContainer(27));
        this.raceId = raceId;
        populate(player);
    }

    private void populate(ServerPlayer player) {
        Race race = Races.get(raceId);
        if (race == null) return;

        ItemStack pane = Compat.icon(Items.BLACK_STAINED_GLASS_PANE, Component.literal(" "), List.of());
        for (int i = 0; i < 27; i++) box.setItem(i, pane.copy());

        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal("Are you sure you want to choose this race?").withStyle(ChatFormatting.YELLOW));
        lore.add(Component.literal(" ").withStyle(ChatFormatting.GRAY));
        lore.addAll(RaceInfo.lines(race));

        box.setItem(13, Compat.icon(Items.NETHER_STAR,
                Component.literal(race.name).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD), lore));
        box.setItem(11, Compat.icon(Items.LIME_CONCRETE,
                Component.literal("CONFIRM").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                List.of(Component.literal("Choose " + race.name).withStyle(ChatFormatting.WHITE))));
        box.setItem(15, Compat.icon(Items.RED_CONCRETE,
                Component.literal("CANCEL").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                List.of(Component.literal("Return to race information").withStyle(ChatFormatting.GRAY))));
    }

    @Override
    protected void onTopClick(ServerPlayer player, int slot, int button, ClickType type) {
        Race race = Races.get(raceId);
        if (race == null) return;

        if (slot == 11) {
            if (!RaceManager.canUse(player, race)) {
                player.sendSystemMessage(Component.literal("✗ You don't have permission to choose that race.")
                        .withStyle(ChatFormatting.RED));
                RaceDetailGui.open(player, raceId);
                return;
            }
            if (RaceManager.setRace(player, raceId)) {
                player.sendSystemMessage(Component.literal("✔ You are now a ").withStyle(ChatFormatting.GREEN)
                        .append(Component.literal(race.name).withStyle(ChatFormatting.LIGHT_PURPLE))
                        .append(Component.literal("!").withStyle(ChatFormatting.GREEN)));
                player.closeContainer();
            }
            return;
        }
        if (slot == 15) RaceDetailGui.open(player, raceId);
    }
}
