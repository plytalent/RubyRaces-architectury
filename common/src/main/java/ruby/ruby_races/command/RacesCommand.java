package ruby.ruby_races.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import ruby.ruby_races.RaceConfig;
import ruby.ruby_races.compat.Compat;
import net.minecraft.commands.arguments.EntityArgument;
import ruby.ruby_races.debug.PacketLogger;
import ruby.ruby_races.gui.RaceInfoGui;
import ruby.ruby_races.gui.RaceSelectorGui;
import ruby.ruby_races.race.RaceInfo;
import ruby.ruby_races.race.PlayerData;
import ruby.ruby_races.race.Race;
import ruby.ruby_races.race.impl.ruby_character.AbandonedGodDaughter;
import ruby.ruby_races.dreamland.Dreamland;
import ruby.ruby_races.race.impl.ruby_character.CrystalsArtificer;
import ruby.ruby_races.race.impl.Fairy;
import ruby.ruby_races.race.impl.MissPinkElf;
import ruby.ruby_races.station.StationSupport;
import ruby.ruby_races.race.RaceManager;
import ruby.ruby_races.race.Races;

import java.util.stream.Collectors;

/**
 * /races falldamage <coefficient|divisor|safespeed|variance|enable> [value]
 * Everyone: /races fly (Fairy), /races info [race], /races inputcheck, /races storage (Miss Pink Elf), /races amethyst (Ruby, Grand Alchemical Artificer), /races cast [spell], /races station <alchemy|cookery|armory> (race-owned stations).
 * Ops: /races packetlog start|stop <player> [all] | /races select | unlock <player> <key> | lock <player> <key> | race [set <id>] | falldamage ...
 * /races race            (list)
 * /races race set <id>
 */
public final class RacesCommand {
    private RacesCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("races");

        root.then(Commands.literal("falldamage").requires(Compat::isOp)
                .then(tunable("coefficient", () -> RaceConfig.fallCoefficient, v -> RaceConfig.fallCoefficient = v, 0))
                .then(tunable("divisor", () -> RaceConfig.fallDivisor, v -> RaceConfig.fallDivisor = v, 0.0001))
                .then(tunable("safespeed", () -> RaceConfig.fallSafeSpeed, v -> RaceConfig.fallSafeSpeed = v, 0))
                .then(tunable("variance", () -> RaceConfig.fallVariance, v -> RaceConfig.fallVariance = Math.min(1, v), 0))
                .then(Commands.literal("enable")
                        .executes(c -> say(c, "CustomFallDamageEnable: " + RaceConfig.enabledFallDamage))
                        .then(Commands.argument("on", BoolArgumentType.bool())
                                .executes(c -> { RaceConfig.enabledFallDamage = BoolArgumentType.getBool(c, "on"); RaceConfig.save(); return say(c, "CustomFallDamageEnable set"); }))));

        root.then(Commands.literal("race").requires(Compat::isOp)
                .executes(c -> say(c, "/races race set <" + Races.all().stream().map(r -> r.id).collect(Collectors.joining(" | ")) + ">"))
                .then(Commands.literal("set")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Races.all().stream().map(r -> r.id), b))
                                .executes(RacesCommand::setRace))));

        root.then(Commands.literal("select").requires(Compat::isOp).executes(c -> {
            ServerPlayer p = c.getSource().getPlayer();
            if (p == null) return fail(c, "Players only.");
            RaceSelectorGui.open(p);
            return 1;
        }));

        root.then(Commands.literal("info")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayer();
                    if (p == null) return fail(c, "Players only.");
                    RaceInfoGui.open(p, 0);
                    return 1;
                })
                .then(Commands.argument("id", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Races.all().stream().map(r -> r.id), b))
                        .executes(c -> {
                            Race race = Races.get(StringArgumentType.getString(c, "id"));
                            if (race == null) return fail(c, "Race not found!");
                            c.getSource().sendSuccess(() -> Component.literal(race.name).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE, net.minecraft.ChatFormatting.BOLD), false);
                            for (Component line : RaceInfo.lines(race)) c.getSource().sendSuccess(() -> line, false);
                            return 1;
                        })));

        root.then(Commands.literal("packetlog").requires(Compat::isOp)
                .then(Commands.literal("start")
                        .then(Commands.argument("player", EntityArgument.player())
                                .executes(c -> startLog(c, false))
                                .then(Commands.literal("all").executes(c -> startLog(c, true)))))
                .then(Commands.literal("stop")
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                            ServerPlayer target = EntityArgument.getPlayer(c, "player");
                            var summary = PacketLogger.stop(target.getUUID());
                            if (summary == null) return fail(c, "No packet log is running for " + target.getName().getString());
                            for (String line : summary) c.getSource().sendSuccess(() -> Component.literal(line), false);
                            return 1;
                        }))));

        root.then(Commands.literal("inputcheck").executes(c -> {
            ServerPlayer p = c.getSource().getPlayer();
            if (p == null) return fail(c, "Players only.");
            PlayerData d = RaceManager.data(p);
            if (d == null) return fail(c, "No race data yet.");
            String src = d.input != null ? "companion mod" : "Minecraft 1.21.1 player input fields";
            return say(c, "Key input source: " + src + " | " + ruby.ruby_races.movement.Movement.rawInputDebug(p, d));
        }));

        root.then(Commands.literal("fly").executes(c -> {
            ServerPlayer p = c.getSource().getPlayer();
            if (p == null) return fail(c, "Players only.");
            PlayerData d = RaceManager.data(p);
            if (d == null || !(d.race instanceof Fairy fairy)) return fail(c, "Only Fairies have wings.");
            fairy.toggleFlight(p, d);
            return 1;
        }));

        root.then(Commands.literal("cast")
                .executes(c -> castSpell(c, null))
                .then(Commands.argument("spell", StringArgumentType.word())
                        .suggests((c, b) -> {
                            ServerPlayer p = c.getSource().getPlayer();
                            PlayerData d = p == null ? null : RaceManager.data(p);
                            return SharedSuggestionProvider.suggest(d == null ? java.util.List.<String>of()
                                    : d.race.raceSpells.stream().map(s -> s.id()).toList(), b);
                        })
                        .executes(c -> castSpell(c, StringArgumentType.getString(c, "spell")))));

        root.then(Commands.literal("amethyst").executes(c -> {
            ServerPlayer p = c.getSource().getPlayer();
            if (p == null) return fail(c, "Players only.");
            PlayerData d = RaceManager.data(p);
            if (d == null || !(d.race instanceof CrystalsArtificer a)) return fail(c, "Only Ruby, Grand Alchemical Artificer wields the Eternal Amethyst.");
            a.amethyst().toggle(p, d);
            return 1;
        }));

        var dream = Commands.literal("dreamland")
                .executes(c -> dreamland(c, "toggle", false, null))
                .then(Commands.literal("enter").executes(c -> dreamland(c, "enter", false, null)))
                .then(Commands.literal("leave").executes(c -> dreamland(c, "leave", false, null)))
                .then(Commands.literal("info").executes(c -> dreamland(c, "info", false, null)))
                .then(Commands.literal("send")
                        .executes(c -> dreamland(c, "send", true, "main"))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> dreamlandIds(c, b, true))
                                .executes(c -> dreamland(c, "send", true, StringArgumentType.getString(c, "id")))));
        for (String action : new String[] {"add", "link", "unlink", "remove"}) {
            var act = Commands.literal(action);
            for (boolean input : new boolean[] {true, false}) {
                act.then(Commands.literal(input ? "input" : "output")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((c, b) -> action.equals("add") ? b.buildFuture() : dreamlandIds(c, b, input))
                                .executes(c -> dreamland(c, action, input, StringArgumentType.getString(c, "id")))));
            }
            dream.then(act);
        }
        root.then(dream);

        root.then(Commands.literal("storage").executes(c -> {
            ServerPlayer p = c.getSource().getPlayer();
            if (p == null) return fail(c, "Players only.");
            PlayerData d = RaceManager.data(p);
            if (d == null || !(d.race instanceof MissPinkElf elf)) return fail(c, "Only Miss Pink Elf has void storage.");
            elf.openStorage(p, d);
            return 1;
        }));

        root.then(Commands.literal("station")
                .then(Commands.argument("type", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[] {"alchemy", "cookery", "armory"}, b))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayer();
                            if (p == null) return fail(c, "Players only.");
                            PlayerData d = RaceManager.data(p);
                            StationSupport ss = d == null ? null
                                    : d.race instanceof CrystalsArtificer a ? a.stations()
                                    : d.race instanceof AbandonedGodDaughter g ? g.stations() : null;
                            String type = StringArgumentType.getString(c, "type");
                            if (ss == null || !ss.has(type)) return fail(c, "Your race has no " + type + " station.");
                            ss.open(p, d, type);
                            return 1;
                        })));

        for (boolean unlock : new boolean[] {true, false}) {
            root.then(Commands.literal(unlock ? "unlock" : "lock").requires(Compat::isOp)
                    .then(Commands.argument("player", EntityArgument.player())
                            .then(Commands.argument("key", StringArgumentType.word())
                                    .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                            new String[] {"all", "fluffy_neko", "hybrid_foxian_borisin", "elysian", "ruby_character"}, b))
                                    .executes(c -> {
                                        ServerPlayer target = EntityArgument.getPlayer(c, "player");
                                        String key = StringArgumentType.getString(c, "key");
                                        RaceManager.setUnlocked(target.getUUID(), key, unlock);
                                        return say(c, (unlock ? "Unlocked " : "Locked ") + key + " for " + target.getName().getString());
                                    }))));
        }

        dispatcher.register(root);
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> tunable(
            String name, java.util.function.DoubleSupplier get, java.util.function.DoubleConsumer set, double min) {
        return Commands.literal(name)
                .executes(c -> say(c, name + ": " + get.getAsDouble()))
                .then(Commands.argument("v", DoubleArgumentType.doubleArg(min))
                        .executes(c -> {
                            set.accept(DoubleArgumentType.getDouble(c, "v"));
                            RaceConfig.save();
                            return say(c, name + " set to " + get.getAsDouble());
                        }));
    }

    private static int startLog(CommandContext<CommandSourceStack> c, boolean all) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(c, "player");
        var file = PacketLogger.start(target, all);
        if (file == null) return fail(c, "Could not start (already running, or the log file could not be created).");
        return say(c, "Logging packets from " + target.getName().getString() + " to " + file
                + ". Have them walk, jump in mid-air, sneak; then /races packetlog stop " + target.getName().getString());
    }

    private static int setRace(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) { c.getSource().sendFailure(Component.literal("Players only.")); return 0; }
        String id = StringArgumentType.getString(c, "id");
        Race race = Races.get(id);
        if (race == null || !RaceManager.setRace(p, id)) {
            c.getSource().sendFailure(Component.literal("Switch Failed — Race Not Found!"));
            return 0;
        }
        return say(c, "Switched to " + race.name);
    }

    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> dreamlandIds(
            CommandContext<CommandSourceStack> c, com.mojang.brigadier.suggestion.SuggestionsBuilder b, boolean input) {
        ServerPlayer p = c.getSource().getPlayer();
        return SharedSuggestionProvider.suggest(p == null ? java.util.List.<String>of() : Dreamland.ids(p, input), b);
    }

    /**
     * /races dreamland [enter|leave|info|send [id]|add|link|unlink|remove <input|output> <id>].
     * Artificer only, except that anyone inside can always leave.
     */
    private static int dreamland(CommandContext<CommandSourceStack> c, String action, boolean input, String id) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) return fail(c, "Players only.");
        PlayerData d = RaceManager.data(p);
        boolean artificer = d != null && d.race instanceof CrystalsArtificer;
        boolean leaving = action.equals("leave") || (action.equals("toggle") && Dreamland.isInside(p));
        if (!artificer && !leaving) return fail(c, "Only Ruby, Grand Alchemical Artificer can enter the Dreamland.");
        String side = input ? "input" : "output";
        switch (action) {
            case "toggle" -> { return Dreamland.toggle(p) ? 1 : 0; }
            case "enter" -> { return Dreamland.enter(p) ? 1 : 0; }
            case "leave" -> { return Dreamland.leave(p) ? 1 : 0; }
            case "send" -> { return Dreamland.openSend(p, id) ? 1 : 0; }
            case "info" -> { return say(c, Dreamland.describe(p)); }
            case "add" -> {
                String err = Dreamland.add(p, input, id);
                return err != null ? fail(c, err) : say(c, "Made the " + side + " channel '" + id + "' (a chest in the " + (input ? "green input" : "pink output") + " chunk).");
            }
            case "unlink" -> {
                String err = Dreamland.unlink(p, input, id);
                return err != null ? fail(c, err) : say(c, "Unlinked the " + side + " channel '" + id + "'.");
            }
            case "remove" -> {
                String err = Dreamland.remove(p, input, id);
                return err != null ? fail(c, err) : say(c, "Removed the " + side + " channel '" + id + "'.");
            }
            default -> { // link
                net.minecraft.world.phys.HitResult hit = p.pick(6.0, 1.0f, false);
                if (!(hit instanceof net.minecraft.world.phys.BlockHitResult bhr) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK)
                    return fail(c, "Look at a chest or other container within 6 blocks.");
                String err = Dreamland.link(p, bhr.getBlockPos(), input, id);
                if (err != null) return fail(c, err);
                return say(c, "Linked the " + side + " channel '" + id + "' to the container at " + bhr.getBlockPos().toShortString()
                        + (input ? " (it is drained into the Dreamland chest)." : " (it receives the Dreamland chest's items)."));
            }
        }
    }

    private static int castSpell(CommandContext<CommandSourceStack> c, String id) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) return fail(c, "Players only.");
        PlayerData d = RaceManager.data(p);
        if (d == null) return fail(c, "No race data.");
        return ruby.ruby_races.race.spell.SpellCasting.cast(p, d, id) ? 1 : 0;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Component.literal(msg));
        return 0;
    }

    private static int say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }
}
