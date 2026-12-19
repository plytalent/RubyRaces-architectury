package ruby.ruby_races.compat;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import ruby.ruby_races.ai.goal.FlyingAvoidEntityGoal;
import ruby.ruby_races.mixin.MobAccessor;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.Vec3;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;
import java.util.Optional;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.LightLayer;
import ruby.ruby_races.RubyRaces;
import ruby.ruby_races.mixin.NearestAttackableTargetGoalAccessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every call that is likely to break between Minecraft versions lives here,
 * so a compile error after a version bump has exactly one place to be fixed.
 */
public final class Compat {
    private Compat() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(RubyRaces.MOD_ID, path);
    }

    /** 1.21.11 reworked permissions; if this stops compiling, swap in the new permission check. */
    public static boolean isOp(CommandSourceStack src) {
        return src.hasPermission(2);
    }

    // ---- damage ----------------------------------------------------------------------

    /** Server-side hurt that goes through the normal damage pipeline. */
    public static void hurt(LivingEntity e, DamageSource src, float amount) {
        e.hurt(src, amount);
    }

    public static boolean isFall(DamageSource src) {
        return src.is(DamageTypes.FALL);
    }

    public static ServerLevel level(Entity e) {
        return (ServerLevel) e.level();
    }

    /** DamageSource of an arbitrary vanilla type with explicit direct/causing entities. */
    public static DamageSource source(ServerLevel level, ResourceKey<DamageType> key, Entity direct, Entity causing) {
        Holder<DamageType> type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(key);
        return new DamageSource(type, direct, causing);
    }

    public static void hurtWith(LivingEntity target, ResourceKey<DamageType> key, Entity attacker, float amount) {
        hurt(target, source(level(target), key, attacker, attacker), amount);
    }

    public static void hurtGeneric(LivingEntity e, float amount) {
        hurt(e, e.damageSources().generic(), amount);
    }

    /** Same (non-null) scoreboard team: this mod's notion of "party". */
    public static boolean sameTeam(Entity a, Entity b) {
        return a.getTeam() != null && a.getTeam() == b.getTeam();
    }

    // ---- effects ---------------------------------------------------------------------

    private static final Map<String, Holder<MobEffect>> EFFECTS = new HashMap<>();

    private static Holder<MobEffect> effect(String path) {
        return EFFECTS.computeIfAbsent(path,
                k -> BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.withDefaultNamespace(k)).orElseThrow());
    }

    /** Ambient, no particles: the same flags the plugin used (ambient=true, particles=false). */
    public static void addEffect(LivingEntity e, String path, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect(path), ticks, amplifier, true, false));
    }

    public static void removeEffect(LivingEntity e, String path) {
        e.removeEffect(effect(path));
    }

    // ---- world / player queries --------------------------------------------------------

    /** Bukkit's !world.isDayTime(). */
    public static boolean isNight(ServerLevel level) {
        return !level.isDay();
    }

    public static boolean isSolid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    public static int blockLight(ServerLevel level, BlockPos pos) { return level.getBrightness(LightLayer.BLOCK, pos); }
    public static int skyLight(ServerLevel level, BlockPos pos) { return level.getBrightness(LightLayer.SKY, pos); }

    /** Respiration is an oxygen_bonus attribute in 1.21 (1 per level). */
    public static int oxygenBonus(LivingEntity e) {
        return (int) e.getAttributeValue(Attributes.OXYGEN_BONUS);
    }

    public static void addSaturation(ServerPlayer p, float amount) {
        FoodData food = p.getFoodData();
        food.setSaturation(Math.min(food.getFoodLevel(), food.getSaturationLevel() + amount));
    }

    /** Teleport keeping the player's rotation. */
    public static void teleport(ServerPlayer p, double x, double y, double z) {
        p.teleportTo(x, y, z);
    }

    /** Teleport across dimensions, facing the given yaw. */
    public static void teleportTo(ServerPlayer p, net.minecraft.server.level.ServerLevel level, double x, double y, double z, float yaw) {
        p.teleportTo(level, x, y, z, yaw, p.getXRot());
        p.resetFallDistance();
    }

    /** Teleport across dimensions, keeping the player's rotation. */
    public static void teleportTo(ServerPlayer p, net.minecraft.server.level.ServerLevel level, double x, double y, double z) {
        p.teleportTo(level, x, y, z, p.getYRot(), p.getXRot());
        p.resetFallDistance();
    }

    // ---- menus & items -----------------------------------------------------------------

    public static void openMenu(ServerPlayer p, Component title, MenuConstructor ctor) {
        p.openMenu(new SimpleMenuProvider(ctor, title));
    }

    public static MenuType<?> chestType(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    /** Named icon with optional lore; italics switched off like the plugin's coloured names. */
    public static ItemStack icon(Item item, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, name.copy().withStyle(st -> st.withItalic(false)));
        if (!lore.isEmpty()) {
            stack.set(DataComponents.LORE, new ItemLore(lore.stream()
                    .map(c -> (Component) c.copy().withStyle(st -> st.withItalic(false))).toList()));
        }
        return stack;
    }

    // ---- custom item tags (CUSTOM_DATA is the mod-side version of the plugin's PDC) -----------

    public static boolean hasTag(ItemStack stack, String key) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(key);
    }

    public static String stringTag(ItemStack stack, String key) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(key);
    }

    // ---- item persistence (replaces Bukkit's Base64 serialisation) -----------------------------

    public static void saveContainer(MinecraftServer server, Container c, Path file) throws IOException {
        RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ListTag list = new ListTag();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (s.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", i);
            entry.put("Item", ItemStack.CODEC.encodeStart(ops, s).getOrThrow());
            list.add(entry);
        }
        CompoundTag root = new CompoundTag();
        root.put("Items", list);
        Files.createDirectories(file.getParent());
        NbtIo.writeCompressed(root, file);
    }

    public static void loadContainer(MinecraftServer server, Container c, Path file) throws IOException {
        if (!Files.exists(file)) return;
        RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        ListTag list = root.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.contains("Slot") ? entry.getInt("Slot") : -1;
            Tag item = entry.get("Item");
            if (slot < 0 || slot >= c.getContainerSize() || item == null) continue;
            ItemStack.CODEC.parse(ops, item).result().ifPresent(st -> c.setItem(slot, st));
        }
    }

    // ---- movement / glide / firework ---------------------------------------------------------

    /** Keys reported by the optional companion client (vanilla 1.21.1 only sends input while riding). */
    public record PlayerInput(boolean forward, boolean backward, boolean left, boolean right,
                              boolean jump, boolean shift, boolean sprint) {
        public static final PlayerInput NONE = new PlayerInput(false, false, false, false, false, false, false);
    }

    /** Sets the player's velocity and forces a motion packet so the (client-authoritative) player follows it. */
    public static void setVelocity(ServerPlayer p, Vec3 v) {
        p.setDeltaMovement(v);
        p.hurtMarked = true;
    }

    public static void startGliding(ServerPlayer p) { p.startFallFlying(); }
    public static void stopGliding(ServerPlayer p) { p.stopFallFlying(); }

    /** Flight duration of a firework rocket stack (its "power"). */
    public static int fireworkPower(ItemStack stack) {
        Fireworks f = stack.get(DataComponents.FIREWORKS);
        return f == null ? 1 : f.flightDuration();
    }

    /** The visual burst of a rocket at the player's feet; no entity is left behind. */
    public static void fireworkBurst(ServerPlayer p, ItemStack stack) {
        ServerLevel level = level(p);
        FireworkRocketEntity rocket = new FireworkRocketEntity(level, p.getX(), p.getY(), p.getZ(), stack.copyWithCount(1));
        level.addFreshEntity(rocket);
        level.broadcastEntityEvent(rocket, (byte) 17); // FireworkRocketEntity.explode client event
        rocket.discard();
    }

    // ---- creeper AI (Neko is ignored and avoided) --------------------------------------------------

    public static void ignorePlayersMatchingOLD(Creeper creeper, Predicate<LivingEntity> ignore) {
        GoalSelector targets = ((MobAccessor) creeper).ruby$targetSelector();
        targets.removeAllGoals(g -> g instanceof NearestAttackableTargetGoal<?>);
        targets.addGoal(1, new NearestAttackableTargetGoal<Player>(
                creeper, Player.class, 10, true, false, target -> !ignore.test(target)));
    }

    public static void avoidPlayersMatchingOLD(Creeper creeper, Predicate<LivingEntity> avoid,
                                            float radius, double walk, double sprint, int priority) {
        GoalSelector goals = ((MobAccessor) creeper).ruby$goalSelector();
        goals.addGoal(priority, new AvoidEntityGoal<Player>(creeper, Player.class, avoid, radius, walk, sprint, avoid));
    }

    public static void ignorePlayersMatching(
            Mob mob,
            Predicate<LivingEntity> ignore
    ) {
        GoalSelector targets = ((MobAccessor) mob).ruby$targetSelector();

        boolean hasScarePlayer = mob.level().players().stream()
                .filter(Player::isAlive)
                .anyMatch(ignore);

        if (!hasScarePlayer) {
            return;
        }

        targets.removeAllGoals(goal -> {
            if (!(goal instanceof NearestAttackableTargetGoal<?> targetGoal)) {
                return false;
            }

            Class<?> type =
                    ((NearestAttackableTargetGoalAccessor) targetGoal)
                            .ruby$targetType();

            return Player.class.isAssignableFrom(type);
        });

        targets.addGoal(
                1,
                new NearestAttackableTargetGoal<>(
                        mob,
                        Player.class,
                        10,
                        true,
                        false,
                        target -> !ignore.test(target)
                )
        );
    }

    public static void avoidPlayersMatching(Mob mob, Predicate<LivingEntity> avoid,
                                            float radius, double walk, double sprint, int priority) {
        GoalSelector goals = ((MobAccessor) mob).ruby$goalSelector();
        Goal newGoal = null;
        if (mob instanceof PathfinderMob groundMob) {
            new AvoidEntityGoal<Player>(groundMob, Player.class, avoid, radius, walk, sprint, avoid);
        } else if (mob instanceof FlyingMob flyMob) {
            new FlyingAvoidEntityGoal<Player>(flyMob, Player.class, avoid, radius, walk, sprint);
        }
        if (newGoal != null){
            goals.addGoal(priority, newGoal);
        }
    }

    // ---- tags, names, potions, enchantments (phase 3b) -------------------------------------------

    public static void tag(ItemStack stack, String key, String value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putString(key, value));
    }

    public static void tag(ItemStack stack, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(key, value));
    }

    public static int intTag(ItemStack stack, String key) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(key);
    }

    public static ItemStack named(ItemStack stack, Component name) {
        stack.set(DataComponents.CUSTOM_NAME, name.copy().withStyle(st -> st.withItalic(false)));
        return stack;
    }

    /** Potion with exactly one custom effect, like PotionMeta.addCustomEffect. */
    public static void setPotionEffect(ItemStack stack, Holder<MobEffect> effect, int ticks, int amplifier) {
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.empty(),
                List.of(new MobEffectInstance(effect, ticks, amplifier))));
    }

    public static List<Holder<MobEffect>> allEffects() {
        return BuiltInRegistries.MOB_EFFECT.holders().<Holder<MobEffect>>map(h -> h).toList();
    }

    public static boolean isInstant(Holder<MobEffect> e) { return e.value().isInstantenous(); }

    public static void addEffect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, false));
    }

    /** "minecraft:fire_aspect" -> "fire_aspect" */
    public static String shortName(Holder<?> h) {
        String s = h.getRegisteredName();
        int i = s.indexOf(':');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    public static List<Holder<Enchantment>> enchantments(ServerPlayer p) {
        return level(p).registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements()
                .<Holder<Enchantment>>map(h -> h).toList();
    }

    public static void enchantMax(ItemStack stack, Holder<Enchantment> e) {
        stack.enchant(e, e.value().getMaxLevel());
    }

    // ---- cleanup of the old "Elytrian Wings" item (no glider item is created any more) -------------

    public static boolean isGlider(ItemStack s) { return !s.isEmpty() && hasTag(s, "ruby_glider"); }
    public static ItemStack chest(ServerPlayer p) { return p.getItemBySlot(EquipmentSlot.CHEST); }
    public static void setChest(ServerPlayer p, ItemStack s) { p.setItemSlot(EquipmentSlot.CHEST, s); }
}
