package ruby.ruby_races.gui;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.station.Station;

/** The main panel of a station: a read-only chest menu whose rows are recipe slots. */
public final class StationGui extends ServerGui {
    private final Station station;

    public static void open(ServerPlayer p, Station station) {
        Compat.openMenu(p, station.title(), (id, inv, pl) -> new StationGui(id, inv, station, (ServerPlayer) pl));
    }

    private StationGui(int id, Inventory inv, Station station, ServerPlayer viewer) {
        super(station.guiRows(), id, inv, new SimpleContainer(station.guiRows() * 9));
        this.station = station;
        station.layout(viewer, box);
    }

    @Override
    protected void onTopClick(ServerPlayer p, int slot, int button, ClickType type) {
        int row = slot / 9;
        if (row >= station.rows) return;
        station.click(p, row, slot % 9);
        station.layout(p, box); // refresh previews if the click only changed state
    }
}
