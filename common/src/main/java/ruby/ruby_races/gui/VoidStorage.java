package ruby.ruby_races.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.storage.LevelResource;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.compat.Compat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Miss Pink Elf's 54-slot Elysian Void Storage. One container per player, saved to
 * <world>/ruby_races/void_storage/<uuid>.dat on every close, on quit and on shutdown.
 * (The plugin only wrote to the in-memory config and rebuilt the inventory from that config
 * on respawn, so items could be lost.)
 */
public final class VoidStorage {
    private static final Map<UUID, SimpleContainer> STORAGE = new HashMap<>();

    private VoidStorage() {}

    private static Path file(MinecraftServer server, UUID id) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ruby_races").resolve("void_storage").resolve(id + ".dat");
    }

    private static SimpleContainer get(ServerPlayer p) {
        return STORAGE.computeIfAbsent(p.getUUID(), id -> {
            SimpleContainer c = new SimpleContainer(54);
            try { Compat.loadContainer(p.level().getServer(), c, file(p.level().getServer(), id)); }
            catch (Exception e) { RubyRaces.LOG.warn("Could not load void storage for {}: {}", id, e.toString()); }
            return c;
        });
    }

    public static void save(MinecraftServer server, UUID id) {
        SimpleContainer c = STORAGE.get(id);
        if (c == null) return;
        try { Compat.saveContainer(server, c, file(server, id)); }
        catch (IOException e) { RubyRaces.LOG.warn("Could not save void storage for {}: {}", id, e.toString()); }
    }

    public static void saveAll(MinecraftServer server) { STORAGE.keySet().forEach(id -> save(server, id)); }

    /** Drop the cached container after saving (on quit) so memory doesn't grow. */
    public static void release(MinecraftServer server, UUID id) {
        save(server, id);
        STORAGE.remove(id);
    }

    public static void open(ServerPlayer player) {
        SimpleContainer c = get(player);
        Compat.openMenu(player, Component.literal("Elysian Void Storage"), (id, inv, p) -> new Menu(id, inv, c));
    }

    /** Normal, fully interactive chest menu over the shared container. */
    private static final class Menu extends ChestMenu {
        Menu(int id, Inventory inv, SimpleContainer c) { super(Compat.chestType(6), id, inv, c, 6); }

        @Override
        public void removed(Player player) {
            super.removed(player);
            if (player instanceof ServerPlayer sp) save(sp.level().getServer(), sp.getUUID());
        }
    }
}
