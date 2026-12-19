# Ruby Races System — Architectury port (all four phases ported; bug-fix pass next)[Outdated]

Targets Minecraft **1.21.1** (Mojang mappings, `ResourceLocation`), Architectury API 13.x, Fabric + NeoForge from one `common` module.
Server-side only by design: no registries, no custom payloads, so vanilla clients can join.
Version-sensitive calls are isolated in `compat/Compat.java`. First real build (on 1.21.1) produced 26 errors, all fixed in this revision.

## Build
1. Fill in `fabric_api_version` and `neoforge_version` in `gradle.properties`.
2. If plugin versions in `build.gradle` don't resolve, generate a template at
   https://generator.architectury.dev (Fabric + NeoForge, Mojang mappings) and copy its plugin block/wrapper.
3. `./gradlew build` -> jars in `fabric/build/libs` and `neoforge/build/libs`.

## Status
| Plugin part | Port |
|---|---|
| Race registry: 22 races (stats + hooks) | done (`race/Races.java`, behaviour in `race/impl/`) |
| Attribute application (hp/speed/scale/step/jump) | done (`RaceManager.applyAttributes`) |
| Persistence (`Players_Races`, Redis) | JSON in world folder; Redis dropped |
| Config | `config/ruby_races.json` |
| Fall damage (now TF2 model, see `event/FallModel`) + energy shield pipeline | done (`event/DamageHandler`) |
| `/races falldamage <coefficient|divisor|safespeed|variance|enable>`, `/races race set` | done |
| Race hooks: Celestial, Dragon, Siren, Wolf, Kitsune, Borisin, Fluffy Neko, Bird/Parrot, Foxians, LifeForm Oven, Castorice, Miss Pink Elf, God Daughter, Artificer | done (phase 2) |
| Race selector GUI (54-slot, forced until a race is picked), `/races select` | done (phase 3a, `gui/RaceSelectorGui`) |
| Race Reset potion + recipe (DDD/ABC/DDD) | done: data-pack recipe + drink detection via `mixin/LivingEntityMixin` |
| Miss Pink Elf void storage (`/races storage`) | done: saved per player in `<world>/ruby_races/void_storage/` |
| Locked-race permissions | done: everything starts locked for everyone, ops included; `/races unlock <player> <key>` (keys: fluffy_neko, hybrid_foxian_borisin, elysian, ruby_character, all). `/races race set` still assigns any race. |
| Alchemy / Cookery / Armory stations, sub-menus, hotbar sync, key items | done (phase 3b, `station/` + `gui/PagedPicker`) |
| Custom race potions (5 concoctions), Foxian 49/49/2 roll | done: created in Alchemy, applied on drink |
| Glide (mid-air jump), firework boost | done (phase 4, `movement/Movement`) |
| Quake movement (Bunny) | done as server-side velocity impulses; companion client can take over |
| Creepers flee from / ignore Neko | done (`ai/CreeperFlee`) |
| Companion channel (hello C2S, state S2C) | done (`net/Companion`) |
| Sidebar scoreboard (Siren oxygen) | not ported: action bar instead (see below) |
| Glide, firework boost, Quake movement, CreeperFleeGoal, scoreboard, companion handshake | phase 4 |

Intentionally not registered: `hsr_demigod` and `hsr_lifeformoven` (their `id` lines are commented out in the plugin, so they were never races) and the nine empty
Chrysos Heirs classes (Anaxagoras, Cifera, Cyrene, Evernight, Helektra, Hyacinthia, Khaslana, Mydeimos, Tribios).

## Bug candidates found in the plugin (fix pass comes after the port)
1. Custom fall damage never runs: `Listener.onPlayerDamage` returns unless the direct entity is a Player. Ported as intended.
2. `BaseRaces.on_respawn` removes the jump modifier using the step-height modifier (masked by a duplicate correct line). Dropped.
3. `onPlayerQuit` never removes `PlayerData`/`FastBoard` (commented out): memory and board leak. Fixed by design.
4. `onPlayerJoin` overwrites `pd.board` without deleting the old board.
5. `config_load` uses `UUID.fromString` unguarded: one bad entry aborts loading everything. Guarded.
6. Config defaults disagree (FALL_VALUE1 300 vs 500, sample window 5 vs 8, Redis port 6379 vs 6380).
7. `NmsPacketBridge` reads `plugin.players` (plain HashMap) from the Netty thread: likely data race.
8. `onJump` says "toggle" but only ever enables glide; the action bar text is always "enabled".
9. Firework boost sets velocity to 3 blocks/tick for 20*(power+1) ticks: probably far too fast.
10. `Current_Tick` is actually seconds.

## Fall damage model (TF2)
damage% of max HP = coefficient * (speed / divisor), speed in Hammer units/s (blocks/tick * 20 / 0.01905).
Defaults are TF2's: coefficient 5, divisor 300, safe speed 650, variance +-20%. Uses the peak downward speed
of the last `MAX_SAMPLE_FALL_VELOCITY` ticks as the impact speed. Config keys changed
(FALL_VALUE1/2 -> FALL_COEFFICIENT/FALL_DIVISOR/FALL_SAFE_SPEED/FALL_VARIANCE); old keys are ignored.

## Phase 2 notes
- Race damage hooks now run for every damage source (`RACE_HOOKS_ALL_DAMAGE`, default true; the plugin only ran them for player melee).
  This is what makes Dragon's fire resistance, Celestial's projectile dodge and wither x2.5 and the arrow multipliers work. Set it to false for the old behaviour.
- Hidden (not in the future selector): Bunny, the three Foxians, Castorice, God Daughter, Artificer.
- Siren's oxygen line and other HUD text go to the action bar until the phase-4 sidebar.
- Miss Pink Elf's void storage, God Daughter / Artificer alchemy, cookery and armory GUIs: phase 3.
- Not ported because the plugin never ran them: Celestial `on_potion_effect`, Dragon burning x0.1 and arrow x2,
  LifeForm Oven arrow x0.25 and `effects_when_eat`, Foxian `TRADEDISCOUNT`.

## More bug candidates (found in phase 2)
11. `Listener.onPlayerDamage` only dispatches race damage hooks when the direct entity is a Player, so arrow, wither, fire and fall hooks never ran.
12. Dragon burning/arrow and LifeForm Oven arrow branches sit inside `directEntity instanceof Player`: unreachable even with the gate removed.
13. LifeForm Oven reads `_DamageDeal_MULTIPLIER` (typo), gets 0, and so deals no damage. Port uses 0.1.
14. `LifeFormOvenBase` checks its own empty `effects_when_eat` array, never the subrace's: the effects never fire.
15. `DemiGodBase.on_respawn` calls `on_tick_start`, so Castorice never received her stat modifiers. Port applies them.
16. `FoxianBase.on_respawn(..., event)` calls itself: stack overflow whenever that overload is dispatched.
17. Bird/Parrot seed eating uses `getActiveItem()`, which is never a seed: dead code. Now right-click.
18. Castorice's cooldown maps are static/shared; per-player now. Armor stands are no longer hit by her aura.
19. Lifesteal healed from the requested damage even when the hit was blocked by invulnerability frames; now uses damage dealt.
20. Dragon's sword list omits netherite (Celestial's includes it), so a netherite sword counts as "other" x0.25.
21. `TheSilent` declares `LIFESTEAL_MULTIPLIER` and `positionOfOppositeForm` but uses neither.

## Phase 3a notes
- GUIs are vanilla chest menus opened by the server (`gui/ServerGui`): vanilla clients can use them. Clicks are
  swallowed and the client is resynced, so nothing can be taken.
- `ENFORCE_RACE_PERMISSIONS` (config, default true): the plugin's check was misspelled so every race was open to
  everyone; set false to keep that legacy behaviour. With it on, locked races stay locked for ops too until unlocked.
- The mixin adds two config entries: `ruby_races.mixins.json` is referenced from `fabric.mod.json` and `neoforge.mods.toml`.
  Verify that Architectury's refmap handling picks it up for the common module (see the Architectury docs on common mixins).
- Race potions (`ruby_race_potion` tag) are already handled on drink; they get created by the alchemy GUI in 3b.
- Stored as item custom data: `ruby_race_reset` marks the reset potion.

## More bug candidates (found in phase 3a)
22. `check_permmission` (double m) is used by the selector and `/races` help, but races define `check_permission`: permission-locked races were open to all.
23. The reset potion only clears the "selected" flag; the selector reopened only on the next unrelated inventory close. Now opens right away.
24. Void storage was kept in the plugin config and never flushed, and `on_respawn` rebuilt it from that stale config: items could vanish. Now saved on close/quit/stop.
25. `on_save` writes void storage under `elysian.<uuid>` while load/save use `elysian_storage.<uuid>`: two different keys.
26. `getGuiTypeFromItem` calls `meta.getDisplayName()` without `hasDisplayName()`: throws on renamed-less items with meta.
27. The selector's `resolveCurrentId` dereferences `players.get(uuid)` without a null check.

## Phase 4 notes
- Input (1.21.1): vanilla clients only send the input packet while riding, so the server cannot see WASD or jump on foot.
  Key state comes from the vanilla input packet or the companion (`ruby_races:input` bitmask, feature `input`).
- Glide (Elytrian): space in mid-air, like vanilla elytra, with no item and no sneak fallback. The jump key comes from the
  vanilla input packet (`mixin/ServerGamePacketListenerImplMixin`, the port of the plugin's Netty tap) or the companion.
  `LivingEntityMixin` skips vanilla's per-tick clear of the glide flag while the glide is active (that clear was being synced to
  the client before any re-assert could, so setting the flag server-side alone never worked). Landing, water or riding end it.
  `/races inputcheck` shows the key-input source. No item is ever given: the earlier "Elytrian Wings" elytra is gone and any left
  over from that build is deleted on join/respawn.
  Rockets are vanilla; `CUSTOM_FIREWORK_BOOST=true` restores the plugin's 3 blocks/tick push.
- Quake: Bunny only (hidden race). Needs WASD from the input packet or the companion: if the companion sends `input` but not
  `quake`, the server applies air-strafe and bunny-hop as velocity packets; if it reports `quake`, the client does it itself.
  Without the companion nothing happens.
- Companion wire format. C2S `ruby_races:hello` = byte[] in the RBRY layout (int 0x52425259, then
  length-prefixed UTF-8 version, modId, int featureCount, features). Known feature: `quake`.
  S2C `ruby_races:state` = bool quake, UTF string raceId. `COMPANION_ENABLED=false` removes both channels.
- Scoreboard: only Siren used the sidebar. A per-player sidebar needs raw scoreboard packets, the most version-fragile
  code in the plugin, so Siren's oxygen stays on the action bar. Say if you want the sidebar anyway.

## More bug candidates (found in phase 4)
28. Quake strafing was inverted: the `left` key used the right-hand vector.
29. `inputs` in QuakeMovementController is never cleaned: after leaving Bunny a player kept being simulated, and the map leaks.
30. Quake integrated its own position with no collision and sent teleport packets, so Bunnies could clip through blocks.
31. The firework boost kept pushing at 3 blocks/tick after landing or leaving glide.
32. `onJump` says "Glide enabled/disabled" but only ever enables, and re-announces on every air press.
33. CompanionHandshake* was never registered on a channel; `PlayerData.companion` was never assigned.

## Phase 3b notes
- Stations (`station/`): Alchemy, Cookery, Armory. Each player gets their own instance (state lives in `PlayerData`, so it resets
  on relog, like the plugin's resetting on restart). Sub-menus are `gui/PagedPicker` (45 per page, Back button at slot 49).
- God Daughter: Alchemy with 6 recipe rows; rows 0-2 feed hotbar slots 6-8. Artificer: Alchemy (1 row) -> hotbar 8,
  Cookery -> hotbar 7, Armory -> hotbar 0. Same slots as the plugin.
- Stations open with `/races station <alchemy|cookery|armory>` (any player whose race owns that station; no op needed).
  The old "Open ... UI" key items are gone and are deleted from inventories on join/respawn/race switch.
- Hotbar sync only refreshes empty slots, glass bottles/panes, and items marked `ruby_synced` (its own output).
  Synced output is removed when the player switches to another race.
- Cookery food now applies its effect when eaten (`ruby_food_effect` / `ruby_food_duration` custom data).
- Armory enchantments are applied at their maximum level; "Apply Effect On Hit" is not ported (it needed the external
  RubyCustomEnchantment plugin).
- Race concoctions: only `hsr_foxian` maps to registered races. `hsr_lifeform_oven`, `hsr_iron_cavalry`, `hsr_vidyadhara`
  and `hsr_halovian` have no matching race id in this codebase, so drinking them shows "Switched To New Race Failed" (as in the plugin).

## More bug candidates (found in phase 3b)
34. Duration/amplifier pickers read the clicked stack's size, which is capped at 64: every duration was effectively <= 64 ticks.
35. Amplifier choices started at 1, so level I could never be chosen (and the default 1 meant level II).
36. Armory buttons were named "Weapon Selection" / "Enchantments Selection" but the click handler matched "Weapon Type" /
    "Enchantments" / "On Hit Effect": none of the Armory buttons did anything.
37. Cookery tagged food with EFFECT/DURATION keys that nothing ever read.
38. `GuiManager.createKeyItems` iterates a HashMap (random slot order) and `setupPlayerGuis` overwrote inventory slots 9+.
39. Hotbar sync overwrote any potion in the synced slots, not just generated ones.
40. Four of five custom race potion keys name races that don't exist.
41. `AlchemyGUI.updatePreview` uses `return` where `continue` was meant when a row has no effect, skipping the other rows.
42. A failed race-potion drink was cancelled with `e.setCancelled(true)`; here the drink can't be cancelled from the mixin (message only).
43. Click handling logs several `getLogger().info` lines per click (debug noise left in).

## Retarget to 1.21.1 (what changed from the 1.21.11 draft)
`Identifier`->`ResourceLocation`; `hurtOrSimulate`->`hurt`; `isBrightOutside`->`isDay`; NBT `get*Or` helpers -> `getString/getInt/getList/getCompound`;
`PotionContents` 3-arg constructor; `Registry.holders()`; creeper goal selectors via `mixin/MobAccessor`; goal predicates are `Predicate<LivingEntity>`;
recipe ingredients as `{"item": ...}`; Architectury 13.x; dependency ranges in both loader manifests. `getLastClientInput` does not exist before 1.21.2.

44. (1.21.1) The input packet is only sent while riding, so any feature that needs keys on foot needs the companion.

## Changes after the first Paper-server test
- Elytrian glides as a fake glider: no real item on the player (see Phase 4 notes).
- `/races station` and `/races storage` work for any player; admin subcommands are individually op-gated.
- Locked races are locked for ops as well until `/races unlock`.

45. Setting the glide flag server-side each tick cannot work: LivingEntity.updateFallFlying resets it before the entity data is synced.

46. I claimed 1.21.1 clients only send the input packet while riding. That came from memory of the client code, not a test, and the
    plugin's Netty tap suggested otherwise; the tap is now ported and `/races inputcheck` shows what a client really sends.

## Resistance model (blunt / pierce / slash)
Each race has a `DamageProfile`: the multiplier it takes from blunt, pierce and slash hits (1.0 = normal). It is a **3-point budget**:
blunt + pierce + slash = 3.0, baseline 1 / 1 / 1. Lowering one class frees points that must go to the others, e.g.
`DamageProfile.balanced(0.5, null, null)` gives 0.5 / 1.25 / 1.25 (the leftover 0.5 is split over the unspecified classes).
A fully specified profile that does not add up to 3.0 is scaled to 3.0 and a warning is logged. `DamageProfile.flat(x)` is the
explicit exception (all classes x, budget ignored) and is labelled "flat reduction" on the info page.
Current profiles (blunt/pierce/slash): Dragon 0.25/2/0.75, Celestial 0.5/1.25/1.25, LifeForm Oven 0.75/0.25/2 (the plugin's weapon tables
already summed to 3). Fluffy Neko and Miss Pink Elf are flat 0.5 (the plugin's x0.5 from everything).
Classification (`event/DamageClassifier`): sword (any, netherite included) = slash, trident = pierce, any other melee = blunt, arrows and
tridents in flight = pierce, other projectiles and explosions = blunt, cactus/berry bush/sting/stalagmite = pierce, anvil/falling block/
fly-into-wall = blunt. Fire, magic, wither, drowning, fall and the like are outside the system (passives and the fall model handle them).
Applies to any attacker (armed mobs go by their main-hand item), not just players.

## Race info page and packet logger
- `/races info` opens the description page (also reachable from the Race Info book in `/races select`): every selectable race with health,
  speed, size, fall damage, blunt/pierce/slash multipliers, damage dealt, and its passives (fire resistance, creepers flee from Neko...).
  `/races info <id>` prints the same in chat, hidden races included. Passive texts live next to each race in `Races.registerAll()`.
- `/races packetlog start <player> [all]` / `stop <player>` (op): logs the serverbound packets of one player to
  `<game dir>/ruby_races/packet_logs/` and prints a summary with a VERDICT line on whether the input packet arrives on foot. Movement and
  keep-alive packets are counted only, unless `all`. It is a mixin on `Connection.channelRead0` with `require = 0` and does nothing when no
  session is running.

47. The plugin's Dragon and LifeForm Oven did not count netherite swords as swords; Celestial did. One shared rule now.
48. Race hooks only ran for player melee in the plugin, so Dragon fire, arrow multipliers, Celestial wither/dodge never fired.


## Dreamland (Artificer pocket dimension)

`ruby_races:dreamland` is a flat void dimension that is always noon. Every Ruby, Grand Alchemical Artificer gets a plot of 3x3 chunks
in it, built on first entry. Plots are force-loaded, so machines keep ticking while the owner is away (`DREAMLAND_ALWAYS_LOADED`).

- Enter / leave: **sneak + V** (companion ability slot 4; V alone is still the Eternal Amethyst) or `/races dreamland`
  (`enter`, `leave`, `info`, `send`, `add`, `link`, `unlink`, `remove`).
- A plot is a free 3x3 chunk build area plus a strip of three dedicated chunks on its north side (build is locked there): **pink = OUTPUT** (west), **yellow = lobby** (middle, where you arrive; right-click the lectern, the route controller, to list your routes), **green = INPUT** (east). Output and input hold up to `DREAMLAND_MAX_CHANNELS` (10, max 20) protected double chests, one per channel id. Every plot starts with `main` for both.
- `/races dreamland add|link|unlink|remove <input|output> <id>`: `link` binds the container you are looking at to that id (and creates the channel if new), so one plot can run many exchange points. `remove` needs an empty chest.
- Export: an OUTPUT chest -> the container linked to its id, otherwise your inventory while you are online.
- Import: the container linked to an INPUT id is drained into that chest; `/races dreamland send [id]` opens a GUI whose contents go to it (default `main`).
- Speed: at most `DREAMLAND_TRANSFER_ITEMS` (64) items per channel every `DREAMLAND_TRANSFER_TICKS` (20) ticks. The chunk of every linked container is force-loaded (`DREAMLAND_FORCE_LINKED`, default true) so exchange works with nobody nearby; unlinking or removing the channel releases it (a chunk you `/forceload`ed yourself is left alone).
- Plot data: `<world>/ruby_races_dreamland.json`. Players are confined to their plot and can only build inside it (ops are exempt).
