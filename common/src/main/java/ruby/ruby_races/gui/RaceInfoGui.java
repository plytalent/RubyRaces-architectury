package ruby.ruby_races.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceInfo;
import ruby.ruby_races.race.Races;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The description page: every selectable race with its stats, damage resistances and passives. */
public final class RaceInfoGui {
    private RaceInfoGui() {}

    public static List<Race> selectable() {
        List<Race> races = new ArrayList<>(Races.all());
        races.removeIf(r -> r.hidden);
        races.sort(Comparator.comparing(r -> r.name));
        return races;
    }

    public static void open(ServerPlayer p, int page) {
        List<Race> races = selectable();
        PagedPicker.open(p, Component.literal("Race Info"), races.size(), i -> {
            Race r = races.get(i);
            return Compat.icon(Items.WRITABLE_BOOK,
                    Component.literal(r.name).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD),
                    RaceInfo.lines(r));
        }, page, (pl, i, pg) -> { /* read-only page */ }, RaceSelectorGui::open);
    }
}
