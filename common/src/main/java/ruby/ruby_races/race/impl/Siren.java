package ruby.ruby_races.race.impl;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.compat.Compat;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.RaceStats;

/**
 * Siren: thrives underwater (Dolphin's Grace II + Conduit Power, air refills) and suffocates on land
 * (Slowness II, Mining Fatigue II, air drains, 1 damage roughly every second once air hits -20,
 * halved per level of Respiration).
 * The "Oxygen [|||]" line goes to the action bar until phase 4 brings the sidebar.
 */
public final class Siren extends Race {
    private static final int BASE_MAX_AIR = 200;
    private static final String KEY = "siren.state";

    private static final class State {
        int air = BASE_MAX_AIR;
        int drownCooldown = 0;
    }

    public Siren(String id, String name, RaceStats stats) { super(id, name, stats); }

    @Override
    public void onRespawn(ServerPlayer p, PlayerData d) {
        State s = d.state(KEY, State::new);
        s.air = BASE_MAX_AIR;
        s.drownCooldown = 0;
    }

    @Override
    public void onTickEnd(ServerPlayer p, PlayerData d) {
        State s = d.state(KEY, State::new);

        int respiration = Compat.oxygenBonus(p); // plugin read the helmet's Respiration level
        int effectiveMaxAir = BASE_MAX_AIR + respiration * 300;

        boolean underwater = p.isInWater() || p.isUnderWater();
        if (underwater) {
            Compat.addEffect(p, "dolphins_grace", 25, 1);
            Compat.addEffect(p, "conduit_power", 25, 0);
            Compat.removeEffect(p, "slowness");
            Compat.removeEffect(p, "mining_fatigue");
            s.air = Math.min(effectiveMaxAir, s.air + 2);
        } else {
            Compat.addEffect(p, "slowness", 25, 1);
            Compat.addEffect(p, "mining_fatigue", 25, 1);
            s.air--;

            if (s.air <= -20) {
                if (s.drownCooldown <= 0) {
                    double chance = 1.0 / (respiration + 1);
                    if (p.getRandom().nextDouble() < chance) Compat.hurtGeneric(p, 1f);
                    s.drownCooldown = 20;
                }
                s.drownCooldown--;
            }
        }

        p.setAirSupply(Math.max(0, s.air));

        int bars = (int) (((double) s.air / effectiveMaxAir) * 10);
        d.hud = "Oxygen [" + "|".repeat(Math.max(0, bars)) + "]";
        if (p.tickCount % 5 == 0) p.displayClientMessage(Component.literal(d.hud), true);
    }
}
