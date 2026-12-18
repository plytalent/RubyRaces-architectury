package ruby.ruby_races;

import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ruby.ruby_races.ai.CreeperFlee;
import ruby.ruby_races.command.RacesCommand;
import ruby.ruby_races.net.Companion;
import ruby.ruby_races.event.DamageHandler;
import ruby.ruby_races.gui.VoidStorage;
import ruby.ruby_races.payload.CelestialSyncPayload;
import ruby.ruby_races.station.Armory;
import ruby.ruby_races.util.Scheduler;
import ruby.ruby_races.race.RaceManager;
import ruby.ruby_races.race.Races;
import ruby.ruby_races.race.impl.ruby_character.EternalAmethyst;

/** Loader-independent entry point. Called from the Fabric and NeoForge entrypoints. */
public final class RubyRaces {
    public static final String MOD_ID = "ruby_races";
    public static Boolean ironsSpellIntergation = false;
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    private RubyRaces() {}

    public static void init() {
        if (Platform.isModLoaded("irons_spellbooks")) {
            LOG.info("Iron's Spellbooks Got Loaded Enable Iron's Spell intergation");
            ironsSpellIntergation = true;
        }
        Races.registerAll();
        RaceConfig.load(); // companion channels are registered at startup, so the config is needed now
        Companion.init();
        CreeperFlee.init();
        LOG.info("Registered {} races", Races.all().size());

        LifecycleEvent.SERVER_STARTED.register(server -> {
            RaceConfig.load();
            RaceManager.load(server);
            Companion.advertiseServer(server);
        });
        LifecycleEvent.SERVER_STOPPING.register(server -> {
            Races.all().forEach(r -> r.onSave());
            VoidStorage.saveAll(server);
            Scheduler.clear();
            RaceManager.save();
            RaceConfig.save();
        });

        PlayerEvent.PLAYER_JOIN.register(RaceManager::onJoin);
        PlayerEvent.PLAYER_QUIT.register(RaceManager::onQuit);
        PlayerEvent.PLAYER_RESPAWN.register((player, conqueredEnd, reason) -> RaceManager.onRespawn(player));

        TickEvent.SERVER_POST.register(server -> {
            Scheduler.tick();
            ruby.ruby_races.race.spell.Portals.tick(server);
            for (var player : server.getPlayerList().getPlayers()) RaceManager.tick(player);
        });

        InteractionEvent.RIGHT_CLICK_ITEM.register(RaceManager::onUseItem);
        EntityEvent.LIVING_HURT.register(DamageHandler::onHurt);
        EntityEvent.LIVING_DEATH.register((entity, source) -> {
            if (entity instanceof net.minecraft.server.level.ServerPlayer dead) EternalAmethyst.onPlayerDeath(dead);
            return dev.architectury.event.EventResult.pass();
        });
        CommandRegistrationEvent.EVENT.register((dispatcher, registry, selection) -> RacesCommand.register(dispatcher));

        NetworkManager.registerS2CPayloadType(CelestialSyncPayload.TYPE, CelestialSyncPayload.CODEC);
    }
}
