package ruby.ruby_races.station;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.gui.StationGui;
import ruby.ruby_races.race.PlayerData;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Shared plumbing for the races that own stations (port of GuiBasedRace): per-player station state, opening a
 * station by command, and mirroring station output into hotbar slots.
 * Differences from the plugin: no "Open ... UI" items (use /races station <type>), only items carrying our
 * "ruby_synced" mark are refreshed in the hotbar (the plugin overwrote any potion there), and the output is
 * removed again when the race is left.
 */
public final class StationSupport {
    public record Sync(int hotbarSlot, String stationType, int row) {}

    private final Map<String, Supplier<Station>> factories = new LinkedHashMap<>();
    private final Sync[] syncs;

    public StationSupport(Map<String, Supplier<Station>> factories, Sync... syncs) {
        this.factories.putAll(factories);
        this.syncs = syncs;
    }

    public Station station(PlayerData d, String type) {
        Supplier<Station> make = factories.get(type);
        if (make == null) return null;
        return d.state("station." + type, make);
    }

    public boolean has(String type) { return factories.containsKey(type); }

    public void open(ServerPlayer p, PlayerData d, String type) {
        Station s = station(d, type);
        if (s != null) StationGui.open(p, s);
    }

    /** Stations are opened with /races station <type>; the old "Open ... UI" key items are removed on sight. */
    public static void removeLegacyKeys(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && Compat.hasTag(s, "ruby_gui_key")) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    /** Output mirrored into the hotbar by a station race; removed for everyone who is not (or no longer) one. */
    public static void removeSynced(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && Compat.hasTag(s, "ruby_synced")) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    public void removeEverything(ServerPlayer p) {
        removeLegacyKeys(p);
        removeSynced(p);
    }

    /** Every tick: refresh the mirrored hotbar slots that are empty, bottles/panes, or our own output. */
    public void syncHotbar(ServerPlayer p, PlayerData d) {
        Inventory inv = p.getInventory();
        for (Sync sync : syncs) {
            ItemStack current = inv.getItem(sync.hotbarSlot());
            boolean ready = current.isEmpty() || current.is(Items.GLASS_BOTTLE)
                    || current.is(Items.BLACK_STAINED_GLASS_PANE) || Compat.hasTag(current, "ruby_synced");
            if (!ready) continue;
            Station s = station(d, sync.stationType());
            if (s == null) continue;
            ItemStack wanted = s.result(p, sync.row());
            if (!ItemStack.isSameItemSameComponents(current, wanted)) inv.setItem(sync.hotbarSlot(), wanted);
        }
    }
}
