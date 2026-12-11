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
 * Port of CookeryGUI: a food item that grants a status effect when eaten (the plugin tagged the food
 * but never applied the effect; RaceManager.onFinishUsing now does).
 * Columns: 0 food, 1 effect, 2 duration, 3 create (refresh), 4 result. Race concoctions can't be baked into food.
 */
public final class Cookery extends Station {
    private static final Item[] FOODS = {
            Items.BREAD, Items.COOKIE, Items.COOKED_COD, Items.COOKED_SALMON, Items.COOKED_BEEF,
            Items.COOKED_CHICKEN, Items.COOKED_MUTTON, Items.COOKED_RABBIT, Items.COOKED_PORKCHOP,
            Items.MUSHROOM_STEW, Items.RABBIT_STEW, Items.BEETROOT_SOUP, Items.SUSPICIOUS_STEW,
            Items.PUMPKIN_PIE, Items.BAKED_POTATO
    };
    private static final int MAX_DURATION = 6000;

    private static final class Row {
        Item food = Items.COOKIE;
        EffectOption effect = EffectOption.regeneration();
        int duration = 300;
    }

    private final Row[] state;

    public Cookery(int rows) {
        super("cookery", rows);
        state = new Row[rows];
        for (int i = 0; i < rows; i++) state[i] = new Row();
    }

    @Override public Component title() { return Component.literal("Cookery"); }
    @Override public Item keyItem() { return Items.COOKIE; }
    @Override public String keyName() { return "Open Cookery UI"; }

    @Override
    public void layout(ServerPlayer p, Container box) {
        fillPanes(box);
        for (int r = 0; r < rows; r++) {
            Row s = state[r];
            int b = r * 9;
            box.setItem(b, button(Items.COOKED_BEEF, "Food Type", "Now: " + s.food.getDescriptionId()));
            box.setItem(b + 1, button(Items.PAPER, "Effect Type", "Now: " + s.effect.name()));
            box.setItem(b + 2, button(Items.REDSTONE, "Duration", "Now: " + s.duration + " ticks (" + s.duration / 20 + "s)"));
            box.setItem(b + 3, button(Items.GREEN_STAINED_GLASS_PANE, "Create", "Refresh the preview"));
            box.setItem(b + 4, result(p, r));
        }
    }

    @Override
    public void click(ServerPlayer p, int r, int col) {
        Row s = state[r];
        switch (col) {
            case 0 -> PagedPicker.open(p, Component.literal("Food"), FOODS.length,
                    i -> Compat.named(new ItemStack(FOODS[i]), Component.literal(FOODS[i].getDescriptionId())),
                    0, (pl, i, pg) -> { s.food = FOODS[i]; StationGui.open(pl, this); },
                    pl -> StationGui.open(pl, this));
            case 1 -> {
                List<EffectOption> vanilla = EffectOption.all().stream().filter(o -> !o.isCustom()).toList();
                PagedPicker.open(p, Component.literal("Effect Types"), vanilla.size(),
                        i -> Compat.named(new ItemStack(Items.PAPER), Component.literal(vanilla.get(i).name())),
                        0, (pl, i, pg) -> { s.effect = vanilla.get(i); StationGui.open(pl, this); },
                        pl -> StationGui.open(pl, this));
            }
            case 2 -> PagedPicker.open(p, Component.literal("Duration (ticks)"), MAX_DURATION,
                    i -> Compat.named(new ItemStack(Items.REDSTONE, Math.min(i + 1, 64)),
                            Component.literal((i + 1) + " ticks (" + String.format("%.1f", (i + 1) / 20.0) + "s)")),
                    0, (pl, i, pg) -> { s.duration = i + 1; StationGui.open(pl, this); },
                    pl -> StationGui.open(pl, this));
            default -> { }
        }
    }

    @Override
    public ItemStack result(ServerPlayer p, int r) {
        Row s = state[r];
        ItemStack out = new ItemStack(s.food);
        int ticks = Compat.isInstant(s.effect.vanilla()) ? 1 : s.duration;
        Compat.tag(out, "ruby_food_effect", Compat.shortName(s.effect.vanilla()));
        Compat.tag(out, "ruby_food_duration", ticks);
        Compat.named(out, Component.literal("Alchemy Enchanted Snack").withStyle(ChatFormatting.LIGHT_PURPLE));
        return synced(out);
    }
}
