package ruby.ruby_races.race.impl.hsr.chrysosheirs;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.RaceStats;
import ruby.ruby_races.race.impl.DamageDealRace;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Castorice: a deadly aura. Players within 3.5 blocks get a warning (a sharper one inside 2.5);
 * every living thing within 2.5 blocks takes 10% of its max health as sonic-boom damage every 8 ticks.
 * Changes from the plugin: the cooldown maps are per Castorice (they were static, so two Castorices
 * made every cooldown tick down twice as fast), and armor stands are skipped.
 * Stats now apply on respawn (DemiGodBase.on_respawn never called the base respawn logic).
 */
public final class Castorice extends DamageDealRace {
    private static final String KEY = "castorice.state";

    private static final class State {
        final Map<UUID, Double> warningCd = new HashMap<>();
        final Map<UUID, Double> damageCd = new HashMap<>();
    }

    public Castorice(String id, String name, RaceStats stats) { super(id, name, stats, 1.0); }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        State s = d.state(KEY, State::new);
        tickDown(s.warningCd);
        tickDown(s.damageCd);

        ServerLevel level = Compat.level(p);
        AABB box = new AABB(p.position(), p.position()).inflate(3.5);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != p && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand))) {
            double distance = target.position().distanceTo(p.position());

            if (target instanceof ServerPlayer other && distance <= 3.5) {
                if (s.warningCd.getOrDefault(other.getUUID(), 0d) <= 0) {
                    other.sendSystemMessage(distance <= 2.5 ? danger() : polite());
                    s.warningCd.put(other.getUUID(), 200d);
                }
            }

            if (distance <= 2.5 && s.damageCd.getOrDefault(target.getUUID(), 0d) <= 0) {
                float dmg = (float) (target.getMaxHealth() * 0.1 * damageDeal);
                Compat.hurtWith(target, DamageTypes.SONIC_BOOM, p, dmg);
                s.damageCd.put(target.getUUID(), 8d);
            }
        }
    }

    private static void tickDown(Map<UUID, Double> cooldowns) {
        for (Iterator<Map.Entry<UUID, Double>> it = cooldowns.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            double v = e.getValue() - 1;
            if (v <= 0) it.remove(); else e.setValue(v);
        }
    }

    private static Component polite() {
        return Component.literal("<")
                .append(Component.literal("Castorice").withStyle(ChatFormatting.DARK_PURPLE))
                .append(Component.literal("> Pardon me... could you please "))
                .append(Component.literal("maintain a safe distance?").withStyle(ChatFormatting.BOLD));
    }

    private static Component danger() {
        return Component.literal("GET OUT!").withStyle(ChatFormatting.DARK_RED)
                .append(Component.literal(" You Enter "))
                .append(Component.literal("Shadow of Death Curse").withStyle(ChatFormatting.BOLD, ChatFormatting.AQUA))
                .append(Component.literal(" Presence").withStyle(ChatFormatting.BOLD));
    }
}
