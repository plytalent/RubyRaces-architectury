package ruby.ruby_races.race.spell;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;

import java.util.Locale;

/**
 * Route: Overworld -> Dimensional World -> Overworld (it only starts from one of those two; the return always lands in the
 * Overworld, never in the dimension you came from before).
 * Arrival: the column is scanned from the top of the world down and you are placed on top of the first thing with
 * collision (or refused if that is a fluid, fire, magma, a cactus...), then the search moves outward ring by ring.
 *
 * Eldritch spell "Dimensional Travel": opens a temporary one-way portal (see Portals) to the Dimensional World, a
 * datapack dimension shipped inside this mod, and the coordinates are compressed by a random ratio (5:1 to 30:1):
 *
 *   dimensional position = real position / ratio          (real -> Dimensional World)
 *   real position        = dimensional position * ratio   (cast from inside it: portal back to the Overworld)
 *
 * so one block walked in the Dimensional World is 5 to 30 blocks in the real world. The portal appears 2 blocks in
 * front of you and lands on the nearest safe ground (up to 24 blocks from the target) at the other end; anyone can walk
 * through it until it closes. It is ONE-WAY (DIM_TRAVEL_TWO_WAY=false): the arrival has no portal, so the way back is another
 * cast from inside, which lands at dimensional position * a fresh random ratio, not at the spot you left. That way-out cast
 * is free (no mana, ignores the cooldown), so entering with an empty mana bar can never leave you stuck inside. If no safe ground is found the rift never opens and nothing is spent.
 *
 * If the Dimensional World is not loaded (DIM_TRAVEL_DIMENSION missing) it falls back to the same Overworld with
 * position / ratio + DIM_TRAVEL_OFFSET (default 100000) and back, as a shifted region of the real world.
 */
public final class DimensionalTravel extends RaceSpell {
    private static final int SEARCH_RADIUS = 24;
    private static final double PORTAL_DISTANCE = 2.0;

    public DimensionalTravel() { super("dimensional_travel", "Dimensional Travel", "eldritch"); }

    @Override public int manaCost() { return RaceConfig.dimTravelMana; }
    @Override public int cooldownTicks() { return RaceConfig.dimTravelCooldownSeconds * 20; }
    @Override public int castTicks() { return RaceConfig.dimTravelCastSeconds * 20; }

    private static ResourceKey<Level> dimensionKey() {
        try {
            return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(RaceConfig.dimTravelDimension));
        } catch (Exception e) {
            return null;
        }
    }

    /** Inside the Dimensional World (or the shifted fallback region) the cast is the way out: free, ignores the cooldown. */
    @Override
    public boolean free(ServerPlayer p) {
        ResourceKey<Level> key = dimensionKey();
        ServerLevel lvl = Compat.level(p);
        MinecraftServer server = p.getServer();
        if (key != null && server != null && server.getLevel(key) != null) return lvl.dimension() == key;
        double off = RaceConfig.dimTravelOffset;
        return lvl.dimension() == Level.OVERWORLD && p.getX() >= off * 0.5 && p.getZ() >= off * 0.5;
    }

    @Override
    public boolean cast(ServerPlayer p, PlayerData d) {
        MinecraftServer server = p.getServer();
        if (server == null) return false;
        ServerLevel from = Compat.level(p);

        ResourceKey<Level> dwKey = dimensionKey();
        ServerLevel dw = dwKey == null ? null : server.getLevel(dwKey);

        double lo = Math.max(1.0, Math.min(RaceConfig.dimTravelRatioMin, RaceConfig.dimTravelRatioMax));
        double hi = Math.max(lo, RaceConfig.dimTravelRatioMax);
        double ratio = lo + p.getRandom().nextDouble() * (hi - lo);

        ServerLevel to;
        double tx, tz;
        String where;
        if (dw != null) {
            if (from == dw) {
                to = server.overworld();
                tx = p.getX() * ratio;
                tz = p.getZ() * ratio;
                where = "Dimensional World -> Overworld";
            } else if (from.dimension() == Level.OVERWORLD) {
                to = dw;
                tx = p.getX() / ratio;
                tz = p.getZ() / ratio;
                where = "Overworld -> Dimensional World";
            } else {
                return fail(p, "Dimensional Travel only runs Overworld <-> Dimensional World. Return to the Overworld first.");
            }
        } else {
            if (from.dimension() != Level.OVERWORLD) return fail(p, "Dimensional Travel needs the Overworld here (the Dimensional World is not loaded).");
            double off = RaceConfig.dimTravelOffset;
            to = from;
            if (p.getX() >= off * 0.5 && p.getZ() >= off * 0.5) { // already in the shifted region: portal back
                tx = (p.getX() - off) * ratio;
                tz = (p.getZ() - off) * ratio;
                where = "shifted region -> real Overworld";
            } else {
                tx = p.getX() / ratio + off;
                tz = p.getZ() / ratio + off;
                where = "-> shifted region";
            }
        }

        var border = to.getWorldBorder();
        tx = Math.max(border.getMinX() + 2, Math.min(border.getMaxX() - 2, Math.max(-29_999_000, Math.min(29_999_000, tx))));
        tz = Math.max(border.getMinZ() + 2, Math.min(border.getMaxZ() - 2, Math.max(-29_999_000, Math.min(29_999_000, tz))));

        String label = String.format(Locale.ROOT, "%.1f:1", ratio);
        Vec3 spot = findSafe(to, (int) Math.floor(tx), (int) Math.floor(tz));
        if (spot == null) {
            return fail(p, "Dimensional Travel (" + label + "): no stable ground near " + (int) tx + ", " + (int) tz + ". The rift closes.");
        }

        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        Vec3 here = new Vec3(p.getX() + look.x * PORTAL_DISTANCE, p.getY(), p.getZ() + look.z * PORTAL_DISTANCE);
        Portals.open(from, here, p.getYRot(), to, spot, p.getYRot(), RaceConfig.dimTravelTwoWay, RaceConfig.dimTravelPortalSeconds * 20);

        p.displayClientMessage(Component.literal("Dimensional Travel " + label + ": " + (RaceConfig.dimTravelTwoWay ? "" : "one-way ") + "portal open for "
                        + RaceConfig.dimTravelPortalSeconds + "s (" + where + ", " + (int) spot.x + ", " + (int) spot.z + ")")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }

    private static boolean fail(ServerPlayer p, String msg) {
        p.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.RED), true);
        return false;
    }

    // ---- safe arrival -----------------------------------------------------------------------------------------

    private static Vec3 findSafe(ServerLevel lvl, int cx, int cz) {
        for (int r = 0; r <= SEARCH_RADIUS; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int x = cx + dx, z = cz + dz;
                    if (!lvl.getWorldBorder().isWithinBounds(x, z)) continue;
                    int y = topY(lvl, x, z);
                    if (y != Integer.MIN_VALUE) return new Vec3(x + 0.5, y, z + 0.5);
                }
            }
        }
        return null;
    }

    /**
     * Collision check from above: walk down from the top of the column until something has collision (or is a fluid) and
     * stand on top of it. Plants, snow dust, torches and other no-collision blocks are passed through. Returns the feet
     * Y, or Integer.MIN_VALUE if the top of the column is a fluid or a hazard, or there is no room for the player.
     */
    private static int topY(ServerLevel lvl, int x, int z) {
        int top = Math.min(lvl.getMaxBuildHeight() - 1, lvl.getHeight(Heightmap.Types.WORLD_SURFACE, x, z)); // skips the empty sky quickly
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        for (int y = top; y >= lvl.getMinBuildHeight(); y--) {
            pos.setY(y);
            BlockState s = lvl.getBlockState(pos);
            if (s.isAir()) continue;
            if (!s.getFluidState().isEmpty()) return Integer.MIN_VALUE;      // water / lava on top
            if (s.getCollisionShape(lvl, pos).isEmpty() && !hazard(s)) continue; // grass, flowers, ...: not a floor
            if (!floor(lvl, pos)) return Integer.MIN_VALUE;                  // magma, cactus, fire, ...
            if (!body(lvl, pos.setY(y + 1)) || !body(lvl, pos.setY(y + 2))) return Integer.MIN_VALUE;
            return y + 1;
        }
        return Integer.MIN_VALUE;
    }

    /** Solid ground that does not hurt. */
    private static boolean floor(ServerLevel lvl, BlockPos pos) {
        BlockState s = lvl.getBlockState(pos);
        return !s.getCollisionShape(lvl, pos).isEmpty() && s.getFluidState().isEmpty() && !hazard(s);
    }

    /** Free space to stand in. */
    private static boolean body(ServerLevel lvl, BlockPos pos) {
        BlockState s = lvl.getBlockState(pos);
        return s.getCollisionShape(lvl, pos).isEmpty() && s.getFluidState().isEmpty() && !hazard(s);
    }

    private static boolean hazard(BlockState s) {
        return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS)
                || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE)
                || s.is(Blocks.COBWEB) || s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY);
    }
}
