package ruby.ruby_races.gui;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import ruby.ruby_races.compat.Compat;

/**
 * Read-only chest menu driven entirely by the server, so vanilla clients can open it.
 * Every click is swallowed (nothing can be taken or inserted) and forwarded to onTopClick;
 * the client is then resynced so it never shows a phantom item.
 */
public abstract class ServerGui extends ChestMenu {
    protected final int rows;
    protected final SimpleContainer box;

    protected ServerGui(int rows, int containerId, Inventory playerInventory, SimpleContainer box) {
        super(Compat.chestType(rows), containerId, playerInventory, box, rows);
        this.rows = rows;
        this.box = box;
    }

    protected abstract void onTopClick(ServerPlayer player, int slot, int button, ClickType type);

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < rows * 9 && player instanceof ServerPlayer sp) {
            onTopClick(sp, slotId, button, clickType);
        }
        sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
