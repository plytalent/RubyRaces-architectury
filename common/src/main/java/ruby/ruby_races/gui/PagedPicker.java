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

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * Paged chooser used by every station sub-menu (potion type, effect, duration, amplifier, food,
 * weapon, enchantment). Replaces SelectionGUI / ItemCountGUI / EffectTypesGUI / EnchantmentTypesGUI,
 * which identified entries by stack size (so anything above 64 collapsed to 64) and by display name.
 * Entries fill slots 0-44; 45 = previous page, 49 = back, 53 = next page.
 */
public final class PagedPicker extends ServerGui {
    public static final int PAGE_SIZE = 45;

    @FunctionalInterface
    public interface Pick { void pick(ServerPlayer player, int index, int page); }

    private final int total;
    private final int page;
    private final Pick pick;
    private final Consumer<ServerPlayer> back;
    private final IntFunction<ItemStack> iconAt;
    private final Component title;

    public static void open(ServerPlayer p, Component title, int total, IntFunction<ItemStack> iconAt,
                            int page, Pick pick, Consumer<ServerPlayer> back) {
        int lastPage = Math.max(0, (total - 1) / PAGE_SIZE);
        int safePage = Math.max(0, Math.min(page, lastPage));
        Compat.openMenu(p, title.copy().append(Component.literal(" (" + (safePage + 1) + "/" + (lastPage + 1) + ")")),
                (id, inv, pl) -> new PagedPicker(id, inv, title, total, iconAt, safePage, pick, back));
    }

    public static void open(ServerPlayer p, Component title, List<ItemStack> icons, int page, Pick pick,
                            Consumer<ServerPlayer> back) {
        open(p, title, icons.size(), icons::get, page, pick, back);
    }

    private PagedPicker(int id, Inventory inv, Component title, int total, IntFunction<ItemStack> iconAt,
                        int page, Pick pick, Consumer<ServerPlayer> back) {
        super(6, id, inv, new SimpleContainer(54));
        this.title = title; this.total = total; this.iconAt = iconAt; this.page = page; this.pick = pick; this.back = back;

        ItemStack pane = Compat.icon(Items.BLACK_STAINED_GLASS_PANE, Component.literal(" "), List.of());
        for (int i = 45; i < 54; i++) box.setItem(i, pane.copy());
        for (int slot = 0; slot < PAGE_SIZE; slot++) {
            int index = page * PAGE_SIZE + slot;
            if (index >= total) break;
            box.setItem(slot, iconAt.apply(index));
        }
        int lastPage = Math.max(0, (total - 1) / PAGE_SIZE);
        if (page > 0) box.setItem(45, Compat.icon(Items.ARROW, Component.literal("Previous Page"), List.of()));
        box.setItem(49, Compat.icon(Items.BARRIER, Component.literal("Back").withStyle(ChatFormatting.RED), List.of()));
        if (page < lastPage) box.setItem(53, Compat.icon(Items.ARROW, Component.literal("Next Page"), List.of()));
    }

    @Override
    protected void onTopClick(ServerPlayer p, int slot, int button, ClickType type) {
        if (slot == 45 && page > 0) { open(p, title, total, iconAt, page - 1, pick, back); return; }
        if (slot == 53 && page < (total - 1) / PAGE_SIZE) { open(p, title, total, iconAt, page + 1, pick, back); return; }
        if (slot == 49) { back.accept(p); return; }
        if (slot < PAGE_SIZE) {
            int index = page * PAGE_SIZE + slot;
            if (index < total) pick.pick(p, index, page);
        }
    }
}
