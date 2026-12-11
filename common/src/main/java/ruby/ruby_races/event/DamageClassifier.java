package ruby.ruby_races.event;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import ruby.ruby_races.race.DamageClass;
import ruby.ruby_races.race.Weapons;

/**
 * Sorts a damage source into blunt / pierce / slash, or null when it is outside the resistance system
 * (fire, magic, wither, drowning, void...). Melee goes by the attacker's main-hand item, which keeps the
 * plugin's table: any sword = slash, trident = pierce, everything else (fists, axes, tools) = blunt.
 * Netherite swords now count as swords for every race (the plugin's Dragon and Oven ignored them).
 */
public final class DamageClassifier {
    private DamageClassifier() {}

    public static DamageClass of(DamageSource src) {
        if (src.is(DamageTypeTags.IS_FIRE)) return null;

        Entity direct = src.getDirectEntity();
        if (direct instanceof AbstractArrow) return DamageClass.PIERCE;           // arrows and tridents in flight
        if (direct instanceof Projectile) return DamageClass.BLUNT;               // snowballs, skulls, spit...
        if (src.is(DamageTypes.ARROW) || src.is(DamageTypes.TRIDENT)) return DamageClass.PIERCE;

        if (src.is(DamageTypeTags.IS_EXPLOSION)) return DamageClass.BLUNT;
        if (src.is(DamageTypes.FALLING_ANVIL) || src.is(DamageTypes.FALLING_BLOCK) || src.is(DamageTypes.FLY_INTO_WALL)) {
            return DamageClass.BLUNT;
        }
        if (src.is(DamageTypes.CACTUS) || src.is(DamageTypes.SWEET_BERRY_BUSH) || src.is(DamageTypes.STING)
                || src.is(DamageTypes.STALAGMITE) || src.is(DamageTypes.FALLING_STALACTITE)) {
            return DamageClass.PIERCE;
        }

        // Melee: the attacker hit directly. Armed mobs count by what they hold.
        if (src.getEntity() instanceof LivingEntity attacker && direct == attacker) {
            var weapon = attacker.getMainHandItem();
            if (Weapons.isSword(weapon, true)) return DamageClass.SLASH;
            if (Weapons.isTrident(weapon)) return DamageClass.PIERCE;
            return DamageClass.BLUNT;
        }
        return null;
    }
}
