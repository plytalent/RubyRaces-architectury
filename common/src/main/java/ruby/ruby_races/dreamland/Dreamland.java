package ruby.ruby_races.dreamland;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceManager;
import ruby.ruby_races.race.impl.ruby_character.CrystalsArtificer;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Dreamland: a pocket dimension (datapack dimension ruby_races:dreamland, flat void, always noon) where every Artificer
 * owns one tiny plot of 3x3 chunks.
 *
 *   - Plots are force-loaded, so they keep loading and ticking (machines, crops, furnaces) with nobody inside
 *     (RaceConfig.dreamlandAlwaysLoaded; when false they are only forced while the owner is online).
 *   - The plot is a free 3x3 build area plus a strip of three dedicated chunks on its north side (build is locked there):
 *     OUTPUT (west, pink), LOBBY (middle, yellow, where you arrive, with the route controller lectern: right-click it to list
 *     your routes) and INPUT (east, green). The OUTPUT and INPUT chunks each hold up to 20 double chests, one per channel id.
 *   - A channel is an id ("main", "ore", ...). OUTPUT channel: items put in its chest are exported to the container the owner
 *     linked to that id (/races dreamland link output <id>), or into the owner's inventory while online when unlinked.
 *     INPUT channel: the container linked to that id is drained into its chest; /races dreamland send [id] hands items over by GUI.
 *   - The chunk of every linked container is force-loaded too (RaceConfig.dreamlandForceLinked), so exchange keeps working
 *     when nobody is near the linked chest; unlinking releases it again unless another link shares the chunk.
 *   - Every plot starts with the channels "main" (one output, one input). More are made with add / link.
 *   - Transfers move at most RaceConfig.dreamlandTransferItems items per channel every dreamlandTransferTicks ticks.
 *
 * Plots are stored in the world folder (ruby_races_dreamland.json). Server thread only.
 */
public final class Dreamland {
    private Dreamland() {}

    /** Plot size in chunks (3x3) and the distance between two plot origins (3 chunks of void between plots). */
    private static final int PLOT_CHUNKS = 3;
    private static final int SPACING = 6;
    private static final int GRID_WIDTH = 256;
    /** Y of the top floor block; players stand on FLOOR_Y + 1. */
    public static final int FLOOR_Y = 63;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** A container somewhere in the world the plot exchanges items with. */
    public static final class Link {
        public String dim;
        public int x, y, z;
        /** True when this link is what force-loaded its chunk (so unlinking may release it). */
        public boolean forced;
        Link() {}
        Link(String dim, BlockPos pos) { this.dim = dim; this.x = pos.getX(); this.y = pos.getY(); this.z = pos.getZ(); }
        BlockPos pos() { return new BlockPos(x, y, z); }
        @Override public String toString() { return dim + " " + x + ", " + y + ", " + z; }
    }

    /** One id-named exchange point: a chest in a corner chunk plus the overworld-side container it is linked to (or null). */
    public static final class Channel {
        public String id;
        public int slot;
        public Link link;
        Channel() {}
        Channel(String id, int slot) { this.id = id; this.slot = slot; }
    }

    public static final class Plot {
        public int index;
        public boolean built;
        /** 3 = gate strip north of the build area. Older plots (0 single chests, 2 corner chests) are migrated on next use. */
        public int layout;
        public java.util.List<Channel> outs = new java.util.ArrayList<>();
        public java.util.List<Channel> ins = new java.util.ArrayList<>();
        /** Legacy single links of the first layout, migrated into the "main" channels. */
        public Link in, out;
        /** Where /races dreamland leave (or the key) brings the owner back to. */
        public String retDim;
        public double rx, ry, rz;
        public float ryaw;

        int chunkX() { return (index % GRID_WIDTH) * SPACING; }
        int chunkZ() { return (index / GRID_WIDTH) * SPACING; }
        public int minX() { return chunkX() * 16; }
        public int minZ() { return chunkZ() * 16; }
        int maxX() { return minX() + PLOT_CHUNKS * 16 - 1; }
        int maxZ() { return minZ() + PLOT_CHUNKS * 16 - 1; }

        /** The gate strip is one chunk row north of the build area: output (west), lobby (middle), input (east). */
        int stripZ() { return minZ() - 16; }
        int gateX(boolean input) { return input ? minX() + 32 : minX(); }
        int gateZ(boolean input) { return stripZ(); }

        /** The 3x3 build area. */
        boolean inMain(BlockPos p) { return p.getX() >= minX() && p.getX() <= maxX() && p.getZ() >= minZ() && p.getZ() <= maxZ(); }

        /** Route controller lectern in the lobby chunk. */
        BlockPos controller() { return new BlockPos(minX() + 24, FLOOR_Y + 1, stripZ() + 4); }

        /** Where the corner chests of the previous layout (2) were; only used to move their items. */
        BlockPos oldChestLeft(boolean input, int slot) {
            int gx = input ? minX() + 32 : minX(), gz = input ? minZ() + 32 : minZ();
            return new BlockPos(gx + 2 + 3 * (slot % 5), FLOOR_Y + 1, gz + 3 + 3 * (slot / 5));
        }

        /** Left half of the slot's double chest; the partner sits one block west. 5 columns x 4 rows per corner chunk. */
        BlockPos chestLeft(boolean input, int slot) {
            return new BlockPos(gateX(input) + 2 + 3 * (slot % 5), FLOOR_Y + 1, gateZ(input) + 3 + 3 * (slot / 5));
        }

        java.util.List<Channel> list(boolean input) { return input ? ins : outs; }

        Channel find(boolean input, String id) {
            for (Channel c : list(input)) if (c.id.equals(id)) return c;
            return null;
        }

        double spawnX() { return minX() + 24.5; }
        double spawnZ() { return stripZ() + 10.5; }
    }

    private static final Map<UUID, Plot> PLOTS = new LinkedHashMap<>();
    private static final Map<UUID, Integer> LAST_USE = new HashMap<>();
    private static Path file;

    // ---- persistence ---------------------------------------------------------------------------

    public static void load(MinecraftServer server) {
        PLOTS.clear();
        LAST_USE.clear();
        file = server.getWorldPath(LevelResource.ROOT).resolve("ruby_races_dreamland.json");
        if (!Files.exists(file)) return;
        try (Reader r = Files.newBufferedReader(file)) {
            Map<String, Plot> raw = GSON.fromJson(r, new TypeToken<Map<String, Plot>>() {}.getType());
            if (raw == null) return;
            for (var e : raw.entrySet()) {
                try { PLOTS.put(UUID.fromString(e.getKey()), e.getValue()); }
                catch (IllegalArgumentException bad) { RubyRaces.LOG.warn("Dreamland: skipping bad uuid '{}'", e.getKey()); }
            }
        } catch (Exception e) {
            RubyRaces.LOG.warn("Could not read Dreamland data: {}", e.toString());
        }
    }

    public static void save() {
        if (file == null) return;
        Map<String, Plot> raw = new LinkedHashMap<>();
        PLOTS.forEach((k, v) -> raw.put(k.toString(), v));
        try (Writer w = Files.newBufferedWriter(file)) { GSON.toJson(raw, w); }
        catch (IOException e) { RubyRaces.LOG.warn("Could not write Dreamland data: {}", e.toString()); }
    }

    // ---- lookup --------------------------------------------------------------------------------

    private static ResourceKey<Level> key() {
        try {
            return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(RaceConfig.dreamlandDimension));
        } catch (Exception e) {
            return null;
        }
    }

    public static ServerLevel level(MinecraftServer server) {
        ResourceKey<Level> k = key();
        return k == null || server == null ? null : server.getLevel(k);
    }

    public static boolean isInside(ServerPlayer p) {
        ResourceKey<Level> k = key();
        return k != null && Compat.level(p).dimension() == k;
    }

    public static Plot plotOf(UUID id) { return PLOTS.get(id); }

    private static boolean isDreamland(Level level) {
        ResourceKey<Level> k = key();
        return k != null && level.dimension() == k;
    }

    private static void say(ServerPlayer p, String msg, ChatFormatting color) {
        p.displayClientMessage(Component.literal(msg).withStyle(color), true);
    }

    // ---- plots ---------------------------------------------------------------------------------

    private static Plot ensurePlot(ServerLevel dl, UUID id) {
        Plot pl = PLOTS.get(id);
        if (pl == null) {
            pl = new Plot();
            int next = 0;
            for (Plot o : PLOTS.values()) next = Math.max(next, o.index + 1);
            pl.index = next;
            PLOTS.put(id, pl);
        }
        boolean fromCorners = pl.layout == 2 && pl.built;
        if (pl.layout < 2) { // new plot, or one from the first single-chest layout: start with the "main" channels
            if (pl.outs.isEmpty()) { Channel c = new Channel("main", 0); c.link = pl.out; pl.outs.add(c); }
            if (pl.ins.isEmpty()) { Channel c = new Channel("main", 0); c.link = pl.in; pl.ins.add(c); }
            pl.in = null;
            pl.out = null;
        }
        if (pl.layout < 3) { pl.layout = 3; pl.built = false; }
        if (!pl.built) {
            loadChunks(dl, pl, true);
            build(dl, pl);
            if (fromCorners) moveOldChests(dl, pl);
            pl.built = true;
            save();
        }
        return pl;
    }

    /** Layout 2 kept its chests in two corners of the build area: move their items to the new chests and remove the old ones. */
    private static void moveOldChests(ServerLevel dl, Plot pl) {
        for (boolean input : new boolean[] {false, true}) {
            for (Channel c : pl.list(input)) {
                BlockPos oldLeft = pl.oldChestLeft(input, c.slot);
                Container from = HopperBlockEntity.getContainerAt(dl, oldLeft);
                Container to = HopperBlockEntity.getContainerAt(dl, pl.chestLeft(input, c.slot));
                if (from == null || to == null) continue;
                boolean allMoved = true;
                for (int i = 0; i < from.getContainerSize(); i++) {
                    ItemStack st = from.removeItemNoUpdate(i);
                    if (st.isEmpty()) continue;
                    ItemStack rem = HopperBlockEntity.addItem(null, to, st, Direction.UP);
                    if (!rem.isEmpty()) { from.setItem(i, rem); allMoved = false; }
                }
                if (allMoved) {
                    dl.setBlock(oldLeft, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    dl.setBlock(oldLeft.west(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }

    /** Loads (and optionally force-loads) the twelve chunks of the plot: the gate strip (row -1) and the 3x3 build area. */
    private static void loadChunks(ServerLevel dl, Plot pl, boolean forced) {
        for (int dx = 0; dx < PLOT_CHUNKS; dx++) {
            for (int dz = -1; dz < PLOT_CHUNKS; dz++) {
                int cx = pl.chunkX() + dx, cz = pl.chunkZ() + dz;
                if (forced) dl.setChunkForced(cx, cz, true);
                dl.getChunk(cx, cz);
            }
        }
    }

    private static void setForced(ServerLevel dl, Plot pl, boolean forced) {
        for (int dx = 0; dx < PLOT_CHUNKS; dx++) {
            for (int dz = -1; dz < PLOT_CHUNKS; dz++) dl.setChunkForced(pl.chunkX() + dx, pl.chunkZ() + dz, forced);
        }
    }

    /** Forces every plot's chunks on (always loaded) or only those of players who are online. */
    public static void syncForced(MinecraftServer server) {
        ServerLevel dl = level(server);
        if (dl == null) return;
        for (var e : PLOTS.entrySet()) {
            Plot pl = e.getValue();
            if (!pl.built) continue;
            boolean want = RaceConfig.dreamlandAlwaysLoaded || server.getPlayerList().getPlayer(e.getKey()) != null;
            setForced(dl, pl, want);
        }
    }

    private static void set(ServerLevel lvl, int x, int y, int z, BlockState s) {
        lvl.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS);
    }

    private static void build(ServerLevel lvl, Plot pl) {
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState outPad = Blocks.PINK_CONCRETE.defaultBlockState();
        BlockState lobbyPad = Blocks.YELLOW_CONCRETE.defaultBlockState();
        BlockState inPad = Blocks.LIME_CONCRETE.defaultBlockState();
        int size = PLOT_CHUNKS * 16;
        for (int x = 0; x < size; x++) {
            for (int z = -16; z < size; z++) {
                int wx = pl.minX() + x, wz = pl.minZ() + z;
                set(lvl, wx, FLOOR_Y - 3, wz, bedrock);
                set(lvl, wx, FLOOR_Y - 2, wz, dirt);
                set(lvl, wx, FLOOR_Y - 1, wz, dirt);
                BlockState top = z >= 0 ? grass : x < 16 ? outPad : x < 32 ? lobbyPad : inPad;
                set(lvl, wx, FLOOR_Y, wz, top);
            }
        }
        lvl.setBlock(pl.controller(), Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        for (boolean input : new boolean[] {false, true}) {
            for (Channel c : pl.list(input)) placeDoubleChest(lvl, pl.chestLeft(input, c.slot), Direction.SOUTH);
        }
    }

    /** facing.getClockWise() of the LEFT half is where the RIGHT half goes (see ChestBlock.getConnectedDirection). */
    private static void placeDoubleChest(ServerLevel lvl, BlockPos left, Direction facing) {
        BlockPos right = left.relative(facing.getClockWise());
        BlockState base = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing);
        lvl.setBlock(left, base.setValue(ChestBlock.TYPE, ChestType.LEFT), Block.UPDATE_ALL);
        lvl.setBlock(right, base.setValue(ChestBlock.TYPE, ChestType.RIGHT), Block.UPDATE_ALL);
    }

    // ---- enter / leave -------------------------------------------------------------------------

    public static boolean toggle(ServerPlayer p) {
        return isInside(p) ? leave(p) : enter(p);
    }

    public static boolean enter(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        if (server == null) return false;
        if (!RaceConfig.dreamlandEnabled) { say(p, "The Dreamland is disabled on this server.", ChatFormatting.RED); return false; }
        ServerLevel dl = level(server);
        if (dl == null) { say(p, "The Dreamland dimension is not loaded.", ChatFormatting.RED); return false; }
        if (!cooldownOk(server, p)) return false;

        Plot pl = ensurePlot(dl, p.getUUID());
        if (!isInside(p)) {
            pl.retDim = Compat.level(p).dimension().location().toString();
            pl.rx = p.getX(); pl.ry = p.getY(); pl.rz = p.getZ(); pl.ryaw = p.getYRot();
            save();
        }
        Compat.teleportTo(p, dl, pl.spawnX(), FLOOR_Y + 1, pl.spawnZ(), 180f);
        say(p, "Dreamland", ChatFormatting.LIGHT_PURPLE);
        return true;
    }

    public static boolean leave(ServerPlayer p) { return leave(p, true); }

    /** Leaves without the cooldown (used when the player stops being an Artificer while inside). */
    public static boolean leaveNow(ServerPlayer p) { return leave(p, false); }

    private static boolean leave(ServerPlayer p, boolean checkCooldown) {
        MinecraftServer server = p.getServer();
        if (server == null) return false;
        if (!isInside(p)) { say(p, "You are not in the Dreamland.", ChatFormatting.RED); return false; }
        if (checkCooldown && !cooldownOk(server, p)) return false;

        Plot pl = PLOTS.get(p.getUUID());
        ServerLevel target = null;
        if (pl != null && pl.retDim != null) {
            try { target = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(pl.retDim))); }
            catch (Exception ignored) { /* falls back to the Overworld */ }
        }
        if (target != null && target != Dreamland.level(server)) {
            Compat.teleportTo(p, target, pl.rx, pl.ry, pl.rz, pl.ryaw);
        } else {
            ServerLevel ow = server.overworld();
            BlockPos sp = ow.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ow.getSharedSpawnPos());
            Compat.teleportTo(p, ow, sp.getX() + 0.5, sp.getY(), sp.getZ() + 0.5);
        }
        say(p, "You wake up.", ChatFormatting.LIGHT_PURPLE);
        return true;
    }

    private static boolean cooldownOk(MinecraftServer server, ServerPlayer p) {
        int now = server.getTickCount();
        Integer last = LAST_USE.get(p.getUUID());
        int wait = RaceConfig.dreamlandCooldownSeconds * 20;
        if (last != null && now - last < wait) {
            say(p, "Dreamland is still settling (" + ((wait - (now - last) + 19) / 20) + "s).", ChatFormatting.RED);
            return false;
        }
        LAST_USE.put(p.getUUID(), now);
        return true;
    }

    // ---- channels & links ----------------------------------------------------------------------

    /** Highest channel count per side: what fits in a corner chunk (5 x 4), capped by the config. */
    private static int maxChannels() { return Math.max(1, Math.min(20, RaceConfig.dreamlandMaxChannels)); }

    private static String badId(String id) {
        return id != null && id.matches("[a-z0-9_-]{1,16}") ? null : "Channel ids are 1-16 characters: lowercase letters, digits, - and _.";
    }

    private static String side(boolean input) { return input ? "input" : "output"; }

    private static Plot plotReady(ServerPlayer p) {
        MinecraftServer server = p.getServer();
        ServerLevel dl = server == null ? null : level(server);
        return dl == null ? null : ensurePlot(dl, p.getUUID());
    }

    public static java.util.List<String> ids(ServerPlayer p, boolean input) {
        Plot pl = PLOTS.get(p.getUUID());
        java.util.List<String> out = new java.util.ArrayList<>();
        if (pl != null) for (Channel c : pl.list(input)) out.add(c.id);
        return out;
    }

    private static Channel addChannel(ServerLevel dl, Plot pl, boolean input, String id) {
        java.util.List<Channel> list = pl.list(input);
        int slot = 0;
        outer:
        while (true) {
            for (Channel c : list) if (c.slot == slot) { slot++; continue outer; }
            break;
        }
        Channel c = new Channel(id, slot);
        list.add(c);
        loadChunks(dl, pl, false);
        placeDoubleChest(dl, pl.chestLeft(input, slot), Direction.SOUTH);
        save();
        return c;
    }

    /** Makes a new, unlinked channel. Returns an error or null. */
    public static String add(ServerPlayer p, boolean input, String id) {
        String bad = badId(id);
        if (bad != null) return bad;
        if (!RaceConfig.dreamlandEnabled) return "The Dreamland is disabled on this server.";
        Plot pl = plotReady(p);
        if (pl == null) return "The Dreamland dimension is not loaded.";
        if (pl.find(input, id) != null) return "The " + side(input) + " channel '" + id + "' already exists.";
        if (pl.list(input).size() >= maxChannels()) return "You already have " + maxChannels() + " " + side(input) + " channels.";
        addChannel(level(p.getServer()), pl, input, id);
        return null;
    }

    /** Links the container at pos (in the player's current level) to the channel, creating the channel if needed. Returns an error or null. */
    public static String link(ServerPlayer p, BlockPos pos, boolean input, String id) {
        String bad = badId(id);
        if (bad != null) return bad;
        ServerLevel lvl = Compat.level(p);
        if (isDreamland(lvl)) return "Link a container outside the Dreamland.";
        if (HopperBlockEntity.getContainerAt(lvl, pos) == null) return "That block is not a container.";
        Plot pl = plotReady(p);
        if (pl == null) return "The Dreamland dimension is not loaded.";
        Channel c = pl.find(input, id);
        if (c == null) {
            if (pl.list(input).size() >= maxChannels()) return "You already have " + maxChannels() + " " + side(input) + " channels.";
            c = addChannel(level(p.getServer()), pl, input, id);
        }
        MinecraftServer srv = p.getServer();
        unforceLink(srv, c.link);
        c.link = new Link(lvl.dimension().location().toString(), pos);
        forceLink(srv, c.link);
        save();
        return null;
    }

    /** Clears a channel's link (the chest stays; an output then delivers to your inventory). Returns an error or null. */
    public static String unlink(ServerPlayer p, boolean input, String id) {
        Plot pl = PLOTS.get(p.getUUID());
        Channel c = pl == null ? null : pl.find(input, id);
        if (c == null) return "No " + side(input) + " channel '" + id + "'.";
        if (c.link == null) return "That channel has no link.";
        Link old = c.link;
        c.link = null;
        unforceLink(p.getServer(), old);
        save();
        return null;
    }

    /** Deletes a channel and its chest; the chest must be empty. Returns an error or null. */
    public static String remove(ServerPlayer p, boolean input, String id) {
        MinecraftServer server = p.getServer();
        ServerLevel dl = server == null ? null : level(server);
        Plot pl = PLOTS.get(p.getUUID());
        Channel c = pl == null ? null : pl.find(input, id);
        if (dl == null || c == null) return "No " + side(input) + " channel '" + id + "'.";
        loadChunks(dl, pl, false);
        BlockPos left = pl.chestLeft(input, c.slot);
        Container chest = HopperBlockEntity.getContainerAt(dl, left);
        if (chest != null) {
            for (int i = 0; i < chest.getContainerSize(); i++) if (!chest.getItem(i).isEmpty()) return "Empty the chest first.";
        }
        dl.setBlock(left, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        dl.setBlock(left.west(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        unforceLink(server, c.link);
        pl.list(input).remove(c);
        save();
        return null;
    }

    public static String describe(ServerPlayer p) {
        Plot pl = PLOTS.get(p.getUUID());
        if (pl == null) return "No Dreamland plot yet: enter once to create it.";
        StringBuilder sb = new StringBuilder("Plot #" + pl.index + " (chunks " + pl.chunkX() + ", " + pl.chunkZ() + " to "
                + (pl.chunkX() + 2) + ", " + (pl.chunkZ() + 2) + "). North strip: pink = output, yellow = lobby, green = input.");
        for (boolean input : new boolean[] {false, true}) {
            for (Channel c : pl.list(input)) {
                sb.append("\n").append(input ? "in  " : "out ").append(c.id).append(input ? " <- " : " -> ")
                        .append(c.link != null ? c.link.toString() : input ? "nothing linked (use /races dreamland send " + c.id + ")" : "your inventory (while online)");
            }
        }
        return sb.toString();
    }

    // ---- always-loaded linked chunks -----------------------------------------------------------

    private static ServerLevel linkLevel(MinecraftServer server, Link l) {
        try {
            return server == null || l == null ? null
                    : server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(l.dim)));
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean sameChunk(Link a, Link b) {
        return a.dim.equals(b.dim) && (a.x >> 4) == (b.x >> 4) && (a.z >> 4) == (b.z >> 4);
    }

    /** Another link (any plot) in the same chunk as l, or null. */
    private static Link otherInChunk(Link l) {
        for (Plot pl : PLOTS.values()) {
            for (boolean input : new boolean[] {false, true}) {
                for (Channel c : pl.list(input)) if (c.link != null && c.link != l && sameChunk(c.link, l)) return c.link;
            }
        }
        return null;
    }

    /** Force-loads the chunk of a linked container (unless something else already forces it, e.g. /forceload). */
    private static void forceLink(MinecraftServer server, Link l) {
        if (l == null || !RaceConfig.dreamlandForceLinked) return;
        ServerLevel lvl = linkLevel(server, l);
        if (lvl == null) return;
        int cx = l.x >> 4, cz = l.z >> 4;
        if (lvl.getForcedChunks().contains(ChunkPos.asLong(cx, cz))) return; // already forced: by us earlier (flag persisted) or by someone else
        lvl.setChunkForced(cx, cz, true);
        l.forced = true;
    }

    /** Releases the chunk if this link forced it and no other link still needs it (ownership moves to that link instead). */
    private static void unforceLink(MinecraftServer server, Link l) {
        if (l == null || !l.forced) return;
        l.forced = false;
        Link other = otherInChunk(l);
        if (other != null) { other.forced = true; return; }
        ServerLevel lvl = linkLevel(server, l);
        if (lvl != null) lvl.setChunkForced(l.x >> 4, l.z >> 4, false);
    }

    private static void syncLinkedForced(MinecraftServer server) {
        for (Plot pl : PLOTS.values()) {
            for (boolean input : new boolean[] {false, true}) {
                for (Channel c : pl.list(input)) {
                    if (RaceConfig.dreamlandForceLinked) forceLink(server, c.link); else unforceLink(server, c.link);
                }
            }
        }
        save();
    }

    private static Container resolve(MinecraftServer server, Link l) {
        if (l == null) return null;
        try {
            ServerLevel lvl = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(l.dim)));
            if (lvl == null) return null;
            BlockPos pos = l.pos();
            if (!lvl.hasChunkAt(pos)) return null; // loaded by the link's own forceload; never loaded on demand here
            return HopperBlockEntity.getContainerAt(lvl, pos);
        } catch (Exception e) {
            return null;
        }
    }

    // ---- manual import GUI ---------------------------------------------------------------------

    /** Opens a small chest GUI; whatever is left in it when it closes is delivered to the INPUT channel's chest. */
    public static boolean openSend(ServerPlayer p, String id) {
        MinecraftServer server = p.getServer();
        ServerLevel dl = server == null ? null : level(server);
        if (dl == null || !RaceConfig.dreamlandEnabled) { say(p, "The Dreamland is not available.", ChatFormatting.RED); return false; }
        Plot pl = ensurePlot(dl, p.getUUID());
        if (pl.find(true, id) == null) { say(p, "No input channel '" + id + "'. Make it with /races dreamland add input " + id, ChatFormatting.RED); return false; }
        SimpleContainer box = new SimpleContainer(27);
        Compat.openMenu(p, Component.literal("Send to Dreamland: " + id), (cid, inv, player) -> new ChestMenu(MenuType.GENERIC_9x3, cid, inv, box, 3) {
            @Override
            public void removed(Player who) {
                super.removed(who);
                if (who instanceof ServerPlayer sp) deliverIn(sp, id, box);
            }
        });
        return true;
    }

    private static void deliverIn(ServerPlayer p, String id, SimpleContainer box) {
        MinecraftServer server = p.getServer();
        ServerLevel dl = server == null ? null : level(server);
        Plot pl = PLOTS.get(p.getUUID());
        Channel ch = pl == null ? null : pl.find(true, id);
        Container in = null;
        if (dl != null && ch != null) {
            loadChunks(dl, pl, false);
            in = HopperBlockEntity.getContainerAt(dl, pl.chestLeft(true, ch.slot));
        }
        int sent = 0;
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack s = box.removeItemNoUpdate(i);
            if (s.isEmpty()) continue;
            int n = s.getCount();
            ItemStack rem = in == null ? s : HopperBlockEntity.addItem(null, in, s, Direction.UP);
            sent += n - rem.getCount();
            if (!rem.isEmpty()) p.getInventory().placeItemBackInInventory(rem);
        }
        if (sent > 0) say(p, "Sent " + sent + " item" + (sent == 1 ? "" : "s") + " to the Dreamland (" + id + ").", ChatFormatting.LIGHT_PURPLE);
    }

    // ---- per-tick work -------------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        if (!RaceConfig.dreamlandEnabled) return;
        ServerLevel dl = level(server);
        if (dl == null) return;

        for (ServerPlayer p : dl.players()) confine(server, dl, p);

        int every = Math.max(1, RaceConfig.dreamlandTransferTicks);
        if (server.getTickCount() % every != 0) return;
        for (var e : PLOTS.entrySet()) {
            Plot pl = e.getValue();
            if (pl.built) transfer(server, dl, e.getKey(), pl);
        }
    }

    /** Keeps the owner inside the plot (and out of the void); anyone without a plot is sent home unless they are an op. */
    private static void confine(MinecraftServer server, ServerLevel dl, ServerPlayer p) {
        Plot pl = PLOTS.get(p.getUUID());
        PlayerData data = RaceManager.data(p);
        boolean artificer = data != null && data.race instanceof CrystalsArtificer;
        if (pl == null || !artificer) {
            if (!p.hasPermissions(2)) {
                ServerLevel ow = server.overworld();
                BlockPos sp = ow.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ow.getSharedSpawnPos());
                Compat.teleportTo(p, ow, sp.getX() + 0.5, sp.getY(), sp.getZ() + 0.5);
            }
            return;
        }
        if (p.getY() < FLOOR_Y - 12) {
            Compat.teleportTo(p, dl, pl.spawnX(), FLOOR_Y + 1, pl.spawnZ());
            return;
        }
        double margin = 0.35;
        double x = Math.max(pl.minX() + margin, Math.min(pl.maxX() + 1 - margin, p.getX()));
        double z = Math.max(pl.stripZ() + margin, Math.min(pl.maxZ() + 1 - margin, p.getZ()));
        if (x != p.getX() || z != p.getZ()) {
            p.teleportTo(dl, x, p.getY(), z, p.getYRot(), p.getXRot());
            p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
            p.hurtMarked = true;
        }
    }

    private static void transfer(MinecraftServer server, ServerLevel dl, UUID owner, Plot pl) {
        if (pl.layout < 3) return;
        int budget = Math.max(1, RaceConfig.dreamlandTransferItems);

        // export: each OUTPUT chest -> its linked container, or the owner's inventory
        for (Channel ch : pl.outs) {
            BlockPos left = pl.chestLeft(false, ch.slot);
            if (!dl.hasChunkAt(left)) continue; // not loaded (only possible when not always loaded)
            Container out = HopperBlockEntity.getContainerAt(dl, left);
            if (out == null) continue;
            UnaryOperator<ItemStack> deliver;
            if (ch.link != null) {
                Container dest = resolve(server, ch.link);
                deliver = dest == null ? null : s -> HopperBlockEntity.addItem(null, dest, s, Direction.UP);
            } else {
                ServerPlayer o = server.getPlayerList().getPlayer(owner);
                deliver = o == null ? null : s -> { o.getInventory().add(s); return s; };
            }
            if (deliver != null) drain(out, budget, deliver);
        }

        // import: each linked container -> its INPUT chest
        for (Channel ch : pl.ins) {
            if (ch.link == null) continue;
            BlockPos left = pl.chestLeft(true, ch.slot);
            if (!dl.hasChunkAt(left)) continue;
            Container src = resolve(server, ch.link);
            Container in = HopperBlockEntity.getContainerAt(dl, left);
            if (src != null && in != null) pull(src, in, budget);
        }
    }

    /** Offers up to budget items of src to deliver (which returns the part it could not take) and removes what was taken. */
    private static void drain(Container src, int budget, UnaryOperator<ItemStack> deliver) {
        boolean changed = false;
        for (int i = 0; i < src.getContainerSize() && budget > 0; i++) {
            ItemStack s = src.getItem(i);
            if (s.isEmpty()) continue;
            int n = Math.min(s.getCount(), budget);
            ItemStack rem = deliver.apply(s.copyWithCount(n));
            int moved = n - rem.getCount();
            if (moved > 0) {
                src.removeItem(i, moved);
                budget -= moved;
                changed = true;
            }
        }
        if (changed) src.setChanged();
    }

    private static void pull(Container src, Container dest, int budget) {
        boolean changed = false;
        for (int i = 0; i < src.getContainerSize() && budget > 0; i++) {
            ItemStack s = src.getItem(i);
            if (s.isEmpty()) continue;
            if (src instanceof WorldlyContainer w && !w.canTakeItemThroughFace(i, s, Direction.DOWN)) continue;
            int n = Math.min(s.getCount(), budget);
            ItemStack rem = HopperBlockEntity.addItem(null, dest, s.copyWithCount(n), Direction.UP);
            int moved = n - rem.getCount();
            if (moved > 0) {
                src.removeItem(i, moved);
                budget -= moved;
                changed = true;
            }
        }
        if (changed) src.setChanged();
    }

    // ---- protection ----------------------------------------------------------------------------

    /** False when the player may not place or break at pos: only the 3x3 build area of their own plot is editable. Ops are exempt. */
    public static boolean allowEdit(Level level, BlockPos pos, ServerPlayer p) {
        if (!isDreamland(level) || p.hasPermissions(2)) return true;
        Plot pl = PLOTS.get(p.getUUID());
        return pl != null && pl.inMain(pos);
    }

    /** Right-click on the lobby's route controller lectern lists the owner's routes. Returns true when it handled the click. */
    public static boolean onUseBlock(ServerPlayer p, BlockPos pos) {
        if (!isInside(p)) return false;
        Plot pl = PLOTS.get(p.getUUID());
        if (pl == null || !pos.equals(pl.controller())) return false;
        for (String line : describe(p).split("\n")) p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.LIGHT_PURPLE));
        p.sendSystemMessage(Component.literal("Change routes: /races dreamland add|link|unlink|remove <input|output> <id>").withStyle(ChatFormatting.GRAY));
        return true;
    }

    public static void onServerStarted(MinecraftServer server) {
        load(server);
        ServerLevel dl = level(server);
        if (dl != null) {
            for (var e : new java.util.ArrayList<>(PLOTS.entrySet())) {
                if (e.getValue().built && e.getValue().layout < 3) ensurePlot(dl, e.getKey()); // move old corner chests to the gate strip
            }
        }
        syncForced(server);
        syncLinkedForced(server);
    }
}
