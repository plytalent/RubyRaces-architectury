package ruby.ruby_races.station;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.gui.PagedPicker;
import ruby.ruby_races.gui.StationGui;

import java.util.List;

/**
 * Port of AlchemyGUI. Each row designs one potion: container type, effect (any vanilla effect or a
 * custom race concoction), duration (1-5000 ticks) and amplifier (levels 1-256).
 * Columns: 0 container, 1 effect, 2 duration, 3 amplifier, 4 create (refresh), 5 result.
 */
public final class Alchemy extends Station {
    private static final Item[] CONTAINERS = {Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION};
    private static final int MAX_DURATION = 5000;
    private static final int MAX_LEVEL = 256;

    private static final class Row {
        Item container = Items.POTION;
        EffectOption effect = EffectOption.regeneration();
        int amplifier = 1;    // raw amplifier; the plugin's default was 1 (= level II)
        int duration = 100;   // ticks
    }

    private final Row[] state;

    public Alchemy(int rows) {
        super("alchemy", rows);
        state = new Row[rows];
        for (int i = 0; i < rows; i++) state[i] = new Row();
    }

    @Override public Component title() { return Component.literal("Alchemy"); }
    @Override public Item keyItem() { return Items.BREWING_STAND; }
    @Override public String keyName() { return "Open Alchemy UI"; }

    @Override
    public void layout(ServerPlayer p, Container box) {
        fillPanes(box);
        for (int r = 0; r < rows; r++) {
            Row s = state[r];
            int b = r * 9;
            box.setItem(b, button(Items.GLASS_BOTTLE, "Container Type", "Now: " + s.container.getDescriptionId()));
            box.setItem(b + 1, button(Items.PAPER, "Effect Type", "Now: " + s.effect.name()));
            box.setItem(b + 2, button(Items.REDSTONE, "Duration", "Now: " + s.duration + " ticks (" + s.duration / 20 + "s)"));
            box.setItem(b + 3, button(Items.GLOWSTONE_DUST, "Amplifier", "Now: level " + (s.amplifier + 1)));
            box.setItem(b + 4, button(Items.GREEN_STAINED_GLASS_PANE, "Create", "Refresh the preview"));
            box.setItem(b + 5, result(p, r));
        }
    }

    @Override
    public void click(ServerPlayer p, int r, int col) {
        Row s = state[r];
        switch (col) {
            case 0 -> PagedPicker.open(p, Component.literal("Potion Type"), CONTAINERS.length,
                    i -> Compat.named(new ItemStack(CONTAINERS[i]), Component.literal(CONTAINERS[i].getDescriptionId())),
                    0, (pl, i, pg) -> { s.container = CONTAINERS[i]; StationGui.open(pl, this); },
                    pl -> StationGui.open(pl, this));
            case 1 -> {
                List<EffectOption> all = EffectOption.all();
                PagedPicker.open(p, Component.literal("Effect Types"), all.size(),
                        i -> Compat.named(new ItemStack(Items.PAPER), Component.literal(all.get(i).name())),
                        0, (pl, i, pg) -> { s.effect = all.get(i); StationGui.open(pl, this); },
                        pl -> StationGui.open(pl, this));
            }
            case 2 -> PagedPicker.open(p, Component.literal("Duration (ticks)"), MAX_DURATION,
                    i -> Compat.named(new ItemStack(Items.REDSTONE, Math.min(i + 1, 64)),
                            Component.literal((i + 1) + " ticks (" + String.format("%.1f", (i + 1) / 20.0) + "s)")),
                    0, (pl, i, pg) -> { s.duration = i + 1; StationGui.open(pl, this); },
                    pl -> StationGui.open(pl, this));
            case 3 -> PagedPicker.open(p, Component.literal("Amplifier"), MAX_LEVEL,
                    i -> Compat.named(new ItemStack(Items.GLOWSTONE_DUST, Math.min(i + 1, 64)),
                            Component.literal("Level " + (i + 1))),
                    0, (pl, i, pg) -> { s.amplifier = i; StationGui.open(pl, this); },
                    pl -> StationGui.open(pl, this));
            default -> { /* column 4 "Create" and the result slot just refresh the layout */ }
        }
    }

    @Override
    public ItemStack result(ServerPlayer p, int r) {
        Row s = state[r];
        ItemStack out = new ItemStack(s.container);
        if (s.effect.isCustom()) {
            Compat.tag(out, "ruby_race_potion", s.effect.customKey());
            Compat.named(out, Component.literal(s.effect.name()).withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            int ticks = Compat.isInstant(s.effect.vanilla()) ? 1 : s.duration;
            Compat.setPotionEffect(out, s.effect.vanilla(), ticks, s.amplifier);
            Compat.named(out, Component.literal("Alchemy Result").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        return synced(out);
    }
}
