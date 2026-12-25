# FakePlayerNext

Author: 239LAN_ | Version: beta-4 | License: AGPL-3.0-only

---

# Part I — Usage Guide (for server administrators)

## 1. Overview

FakePlayerNext is a Minecraft server plugin that introduces simulated players ("bots") to the server.
Bots are simulated by the server itself and do not require a real client, yet they log in, occupy player
slots, move, attack, mine, use items and sleep in the same manner as real players. To the server they
are ordinary player entities, and the same holds for online-player counts, third-party tools and
external queries.

The plugin is intended for the following use cases:

- Maintaining player counts and keeping chunks active while the server is idle, so that world activity
  does not come to a halt;
- Occupying slots and holding queues before an official event begins;
- Validating the behaviour of permissions, plugins and economy systems under a player load close to
  reality;
- Providing supporting characters for screenshots, promotional material and live streams.

The plugin is limited to the bot feature set. It contains no web panel, performs no automatic update
downloads, connects to no external service, and requires no keys or accounts.

## 2. Feature Scope

Creation and management: create, disconnect, rename, force-kill and clear bots in bulk, and list all
current bots. The number of bots each player may create is capped by an administrator-configurable
limit. Bots that are disconnected or killed retain a record and may be restored in their original state
at any time.

Actions and interaction: attack a designated target, mine a designated block, use the held item, look
at a coordinate or a player, turn, sneak, sprint, jump, swing the arm, and walk in a given direction.
Every action may be stopped mid-way.

Inventory and items: view a bot's inventory and ender chest, switch the held hotbar slot, swap main and
off hand, and drop a single item, a full stack or the entire inventory.

Daily routine: put a bot to sleep in a nearby bed and wake it up, or enable automatic sleeping and
waking, in which case the bot goes to bed and rises according to world time.

Identity and automation: speak on behalf of the owner and execute arbitrary commands on the owner's
behalf. Once a bot has been selected, subsequent commands may omit the name and use -s instead.

Block placement: a bot can place a given item at given coordinates, following the vanilla rules for
replaceability, a supporting block and arm reach, and re-reads the block on the next tick to confirm
the change actually happened.

Scripts: a sequence of actions can be written as a script and executed step by step by a bot, with
waits, repeats, loops and calls between scripts, and a per-step failure policy. Scripts can be built
command by command in game or edited directly in a file; they can also be fetched from an arbitrary
URL (off by default) or from the official script editor by ID (on by default). See FP-SCRIPT-GUIDE.md
in the repository root.

Per-bot settings: every bot has its own set of switches governing entity collision, item pickup,
invulnerability, endless food, automatic restocking, automatic fishing and simulation distance. The
settings are presented as a chest menu; a click applies the change and writes it to the store at once.
From the console, or wherever no graphical interface is available, the same values are printed as a
plain list. Automatic restocking means that when a tool in the hotbar is about to break, or a stack
runs out, a matching item is taken from the backpack. Automatic fishing means that a bot holding a
fishing rod beside water casts, waits and reels in on its own, with catches settled by the vanilla
weight table.

Localisation and administration: built-in Chinese and English message sets, switchable in game;
configuration reload, version query and server TPS query.

Error reporting (telemetry): when the plugin itself throws, or a feature cannot be carried out, a
sanitised report is sent to a receiving endpoint, so that problems which only occur on one particular
server version can be located. It is enabled by default, prints a warning line on startup explaining
how to turn it off, and its scope, sanitising rules and opt-out are described in chapter 7, item 13.

## 3. Supported Platforms and Versions

Since 1.0.6 the three Bukkit-family platforms ship as a single plugin jar: it supports Paper, Spigot
and Folia at once and picks the matching wiring at startup, so there is no longer one package per
platform.

- Paper: 1.18.2, 1.20.1, 1.21.1, 1.21.11 and 26.x (including 26.3, 26.4 and 26.4.1).
- Spigot: 1.21.1, 1.21.11 and 26.x (including 26.3, 26.4 and 26.4.1).
- Folia: 26.3, both the stable and the experimental builds (Lophine and other regionised forks
  included); 26.4 and later will be adapted once upstream ships them.
- Fabric: a single self-contained mod jar for 26.4 / 26.4.1. Only the latest Minecraft version is
  maintained (this one); the older 1.21.1 mod stays in earlier releases and is no longer updated.

Update policy: old versions are kept and receive bug fixes only; feature work goes into the latest
version, and is back-ported only when that is cheap to do. Each server version therefore has a single
build, and no separate branch is cut for older ones.

The merged jar only covers Bukkit-family servers; the Fabric mod only covers Fabric. Do not mix them.

Intermediate versions within a supported range (for example 1.19.x, 1.20.4 and 1.21.3) have not been
verified individually. Such versions generally work, but the startup log and actual test results should
be treated as authoritative.

## 4. Installation

1. Place the package for the target platform into the server's plugins directory. Place exactly one.
2. Restart the server. The startup log should report that the plugin has been enabled, together with
   the name of the version variant that was selected.
3. Enter /bot help in game to display the command list.

The configuration file is plugins/FakePlayerNext/config.yml and is generated automatically on first
startup. After editing, run /bot reload for the changes to take effect; a restart is not required.

## 5. Common Commands

The main command is /bot; there are no other aliases (the old /fp and /fakeplayer were removed in
beta-1).

/bot spawn <name>            Create a bot
/bot list                    List all bots
/bot status <name>           Show health, coordinates, latency and similar state
/bot attack <name> <target>  Attack the target
/bot mine <name> <coords>    Mine a block
/bot place <name> <coords> <item>  Place a block at the given coordinates
/bot invsee <name>           View the inventory
/bot move <name> <dir> <n>   Walk in a straight line
/bot goto <name> <coords>    Pathfind to the given position
/bot ride <name> <entity>    Ride the given entity (stop to dismount)
/bot skin <name> <player>    Copy the skin of an online player (a texture value is also accepted;
                            reset restores the default)
/bot setping <name> <ms>     Spoof latency (off restores the real value)
/bot menu <name>              Open the settings menu of a bot (the console prints a plain list)
/bot set <name> <key> <val>  Change a runtime property (invincible, collide, glow, invisible, fly,
                            pickup, food, restock, fish, simdistance, speed; list shows current values)
/bot config [player]         Show a player's bot defaults (set <key> <value> to change, reset to clear)
/bot run <name> <script>     Run a script on a bot
/bot script ...              Create, edit, inspect and control scripts (see FP-SCRIPT-GUIDE.md)
/bot sleep <name>            Sleep in the nearest bed
/bot kickall                 Remove all bots
/bot tps                     Show server TPS
/bot telemetry ...           Inspect or toggle error reporting

The complete list is defined by the output of /bot help; script syntax and all subcommands are in
FP-SCRIPT-GUIDE.md.

## 6. Permissions

Permission nodes follow the pattern fakeplayer.command.<command> and correspond one-to-one with the
commands; Fabric has no permission nodes and uses OP level 2 instead. Above the nodes sits a three-tier
admission policy (all / admin / deny), set per command or per "command subcommand" in the permissions
section of config.yml. The order is fixed: deny first, then all, then platform permission, so an entry
written as deny cannot be bypassed even by an administrator.

Commands open by default are spawn, kick, list, status, distance, tps, version and the read-only
script subcommands (script get, show, list, validate); kicking someone else's bot is governed separately
by kick-others and is administrator-only by default. All other commands (attack, mine, inventory,
clearing, command execution and every script write) are administrator-only by default. Error reporting
is likewise administrator-only (fakeplayer.command.telemetry).

## 7. Cautions and Known Limitations

First, this is a beta release; interfaces and command behaviour may still change. Servers of
importance should be validated in a test environment first.

Second, the two packages are not interchangeable: Paper, Spigot and Folia share one merged Bukkit jar,
while Fabric needs its own mod jar. Installing the wrong one fails at startup instead of degrading
silently.

Third, on Folia the three commands for viewing the inventory, viewing the ender chest and dropping
items return "not supported on this platform". The limitation arises because Folia's region threads do
not permit cross-region data access; a callback-based implementation is planned for a later release.

Fourth, current verification is dominated by single-bot, minute-scale tests. Preliminary data exists
for dozens of concurrent bots (approximately 0.2 ms per bot per tick), but long-running high-load
stress testing has not been completed. Set the per-player limit conservatively, in line with the
server's actual capacity.

Fifth, bot behaviour is simulated by the server and differs from that of a real client. Features
involving client-side prediction, skin rendering and complex interface interaction are not fully
equivalent to those of a real player, and anti-cheat systems may treat bots differently. Evaluate the
plugin together with the anti-cheat configuration before enabling it.

Sixth, bot movement is performed by the plugin through waypoint placement and does not go through
server-side physics simulation. The advantage is controllable and explainable movement; the cost is
that gravity, knockback and piston pushes do not affect bots. Pathfinding will not enter water, break
blocks or place blocks, and reports that no path was found when the target is enclosed. On Folia,
cross-region block reads are unavailable, so long-distance pathfinding fails more readily; a smaller
path-max-distance is recommended there.

Seventh, changing a skin modifies only the server-side game profile and the player-list update packet.
The plugin never contacts Mojang to validate or download textures. On unsupported server versions the
command explicitly returns "skins are not supported on this server version" rather than failing
silently.

Eighth, latency spoofing changes the latency value recorded by the server, which affects client
display and statistics plugins alike; the bot performs no real round trip, so the value is presentational
only and reflects no real network quality. Skins, spoofed latency and the properties applied through
fp set are all written to the store under the plugin directory (data/bots.dat) and are restored after a
bot is recreated (including through respawn) and after a server restart, with no need to set them again.

Ninth, by default the plugin restores, approximately five seconds after startup, the bots that were
online when the server last shut down. Bots that were manually disconnected are not brought back
automatically, but their properties remain in the store and are reused when a bot of the same name is
recreated. To disable automatic restoration, set restore-on-start to false in config.yml. Note that
when upgrading from an older version, an existing config.yml is not amended with this key; add it
manually, or delete the file so that it is regenerated.

Tenth, the plugin uses no database and stores no third-party credentials. Apart from the error
reporting described in item 13, nothing is sent to any external service. Operational data resides
within the plugin directory, consisting of config.yml plus the text files under data/, which may be
backed up and migrated directly.

Thirteenth, error reporting (telemetry) is enabled by default. When the plugin throws, fails to start,
detects that the previous run ended uncleanly (i.e. a crash), or sees a single tick exceed 50 ms, it
sends a sanitised report to http://162.14.119.232:7801/report. Only whitelisted fields are included:
plugin version, platform and MC version, Java version, exception class and message, the stack frames
belonging to this plugin, the triggering command name, the bot count, and the last two hundred lines
of this plugin's own log. It never collects: player names (always masked as P1, P2), UUIDs, chat
contents, IP addresses, server address or name, MOTD, world names or coordinates, file paths (only the
file name is kept), the installed plugin list, or configuration contents. Every field is scrubbed a
second time and self-checked before sending; a report that fails the check is dropped whole.

There are three ways to disable it: set telemetry.enabled to false in config.yml and restart; run
/bot telemetry off at runtime; or remove the section and fall back to the default (enabled). To see
exactly what would be sent, run /bot telemetry preview, which prints content produced by the real
assembly path without sending it. Every report that is actually sent also leaves an identical copy
under data/telemetry/reports for auditing. A given problem is reported once per version, later
occurrences are only counted and summarised at shutdown; each server sends at most three per hour and
twenty per session. The Fabric build uses config/fakeplayernext/telemetry.properties with the same
keys.

Be aware that this feature uploads fragments of this plugin's own log to an external host. If your
server has compliance requirements, turn it off before deployment, or point telemetry.endpoint at a
receiver you operate yourself (the protocol and fields are documented in the appendix).

Eleventh, the connection of a bot is a stub, so the server never dispatches the vanilla player tick for
it and the vanilla item pickup path never runs by itself. Pickup is therefore implemented in the core:
each second the plugin scans for dropped items within 1.5 blocks of the bot and moves them into the
inventory, leaving whatever does not fit on the ground. With pickup disabled the scan stops and
platform-level pickup events are cancelled as well. For the same reason, mechanics that depend on the
player tick, such as natural hunger and natural regeneration, never applied to bots in the first place;
endless food therefore writes the hunger and saturation values full every second rather than speeding
up the vanilla food bar.

Twelfth, simulation distance is implemented through the per-player simulation distance on Paper and
Folia, and the value actually applied is clamped to the server view distance (with view-distance 4, a
request for 6 reads back as 4). The Spigot family has no notion of a per-player simulation distance, so
the command reports that the server does not support it. The bite in vanilla fishing is decided by the
client, and a bot has no client; the waiting period and the catch are therefore simulated with vanilla
weights, while casting and reeling are genuine item uses, so a real bobber entity does appear in the
world.

## 8. License and Acknowledgements

This project is released under the AGPL-3.0-only license. Use, modification and redistribution are
subject to its terms; the full text is provided in the LICENSE file at the repository root.

The feature design refers to public documentation of comparable plugins such as FakePlayer-CE, with
independent engineering decisions throughout. This project contains no code from those projects.

---

# Part II — Technical Documentation (for developers)

## 1. Project Structure

The project is a multi-module Gradle build organised into three tiers: the common layer, the version
adaptation layer and the platform layer. Distribution packages cover Paper, Spigot and Folia, plus a
separate Fabric mod. Each package carries all bytecode it requires and depends at runtime only on the server
itself.

Modules and responsibilities:

- fp-common: all platform-independent logic, including the bot model and registry, the action queue
  and per-tick budget, the command framework and dispatcher, configuration, the message catalogue, the
  core lifecycle and TPS sampling. Bytecode targets Java 8 so that lower version tiers can load it
  directly.
- fp-nms-mojmap: the 26.x adaptation layer, compiled against the paperweight dev bundle with full type
  information and using Mojang mapping symbols directly, with no reflection on hot paths.
- fp-nms-mc1182 / mc1201 / mc1211 / mc12111: four modern adaptation layers for 1.18.2 through 1.21.11,
  each written against its own dev bundle with signatures checked through javap; no implementation is
  shared between them.
- fp-nms-spigot: the Spigot 26.x adaptation layer, compiled against the Spigot server jar with full
  type information. Spigot 1.21.1 and 1.21.11 have separate modules because their servers use Spigot
  mappings and carry a version suffix in class names.
- fp-platform-paper / folia / spigot: platform entry points and Bukkit-side adaptation, including the
  plugin main class, command registration, schedulers, the executor abstraction and the platform
  implementations of BotExtras.

The common layer carries a build-time guard task. If any symbol from org.bukkit, io.papermc, dev.folia,
net.minecraft or net.fabricmc appears in fp-common, the build fails immediately. The guard has been
verified through a negative test.

## 2. Version Variant Mechanism

Multiple version implementations coexist within a single jar and are selected at startup through the
variants.txt manifest:

- The manifest is located at /fakeplayer/variants.txt inside the jar, one entry per line in the form
  "id=fully.qualified.ClassName"; the order defines precedence.
- At startup the server version is read, and each variant is loaded through Class.forName and queried
  through accepts(version); the first to return true wins.
- Variant classes that are not selected are never linked, so co-packaging is safe. Class loading occurs
  once during assembly; hot paths involve no reflection.
- The manifest is deliberately ordered from the lowest to the highest bytecode version, so that a
  lower-version server does not load a newer variant first and emit a meaningless
  UnsupportedClassVersionError.
- The 26.x variant is Java 25 bytecode. Placed flat at the jar root it would make the PluginRemapper of
  Paper 1.20.5 through 1.21.x fail for the whole package, so it is packaged as a nested jar
  (fakeplayer/embedded/mc263.jar), recorded in the manifest as "nested jar#class name" and defined on
  demand by a dedicated minimal class loader.
- When the version is unsupported, a single severe-level log entry states the current version and the
  supported range, after which the plugin is disabled gracefully without a cascade of
  NoSuchMethodErrors.

Range allocation: mc1182 covers [1.18, 1.20), mc1201 covers [1.20, 1.21), mc1211 covers
[1.21, 1.21.11), mc12111 covers [1.21.11, 1.26) and mojmap covers 26 and above. Intermediate versions
within a range have not been tested individually, and startup-time symbol self-checks together with
"insufficiently verified" annotations are not yet implemented; this is a known technical debt.

## 3. Build Requirements

The build machine must provide three JDKs, listed explicitly through
org.gradle.java.installations.paths in gradle.properties: 17 for the paperweight preprocessing of 1.18.2
and 1.20.1, 21 for 1.21.x, and 25 for 26.x and Java 25 bytecode.

Key build constraints:

- The 1.18.2, 1.20.1 and 1.21.1 tiers must enable reobf (REOBF_PRODUCTION). Otherwise the Mojang and
  Spigot mappings diverge at runtime and produce NoClassDefFoundError.
- 26.x and 1.21.11 require no reobf.
- The Paper platform layer compiles against paper-api 1.20.1 with Java 17 bytecode, so that one code
  base covers 1.18.2 through 26.x. Because 1.18.2 lacks the global region scheduler API, the repeating
  method of the Scheduler interface and the LegacyPaperScheduler implementation are used instead.
- The platform layer must not call server APIs introduced in newer versions directly; any method that
  differs between versions is moved down into a variant or a scheduler implementation.

Build commands (module level):

    gradle --no-daemon --console=plain :guard :fp-common:build
    gradle --no-daemon --console=plain :fp-platform-paper:build :fp-platform-spigot:build :fp-platform-folia:build

Artifacts are written to each module's build/libs directory. The two released files are named
FakePlayerNext-bukkit-beta-4.jar (merged Bukkit jar) and FakePlayerNext-fabric-beta-4+26.4.1.jar
(Fabric mod).

## 4. Configuration

The configuration file is plugins/FakePlayerNext/config.yml. Key names are unchanged from earlier
versions so that existing configurations remain usable.

- i18n.locale: language, zh_CN by default, en_US also available.
- player-limit: maximum number of bots each player may create; 0 means unlimited; default 10.
- attack-interval: interval between attack actions in ticks; default 12, close to the real player
  attack cooldown.
- tick-budget-ms: total per-tick time budget shared by all bots; default 2 ms. Actions exceeding the
  budget are deferred automatically to subsequent ticks.
- spawn-protection-ticks: spawn protection duration in ticks, during which external disconnection is
  refused; default 20.
- move-speed: movement speed in blocks per tick; default 0.2, approximately four blocks per second and
  comparable to vanilla walking.
- path-max-nodes: node limit for a single pathfinding search; default 4000. Reaching the limit is
  treated as no path found, so that a single command cannot occupy a region thread for long.
- path-max-distance: horizontal radius of a single search, which is also the maximum distance of a
  single goto; default 48 blocks.
- restore-on-start: whether, approximately five seconds after startup, the bots that were online at the
  last shutdown are restored from the store; default true. When set to false the store is still
  written, but no automatic restoration occurs.
- messages: message override table in key-value form; empty entries fall back to the built-in text.
- telemetry.enabled: whether error reports are sent; default true.
- telemetry.endpoint: receiving endpoint; default http://162.14.119.232:7801/report.
- telemetry.key: anti-abuse token shipped with the jar. It is not a secret; it only keeps casual
  scripted flooding out and plays no part in sanitising.
- telemetry.hourly-limit: reports per hour, default 3.
- telemetry.session-limit: reports per session, default 20.
- telemetry.include-log-tail: whether to attach the last two hundred lines of this plugin's log;
  default true.

## 5. Commands and Permission Nodes

Permission nodes follow the pattern fakeplayer.command.<command>; list, status, distance, tps and
version are open by default. The three-tier admission policy in the permissions section (see Part I,
chapter 6) sits above the nodes and only gates the admin tier. The spawn node additionally carries a
create child node for compatibility with older configurations.

There are fifty-four command entry points, grouped by function below.

- Creation and disconnection: spawn (aliases create, add), kick (aliases delete, del, remove), kickall,
  kill, killall, respawn, rename, select (alias selection).
- Queries: list, status, distance, tps, version, reload.
- Actions: attack, mine, use, look, turn, stop, sneak, sprint, jump, tp, tphere, say, cmd.
- Movement: move, goto, gotostop (alias gstop), ride.
- Inventory: invsee, enderchest, drop, dropstack, dropinv, swap, hold.
- Routine and scheduling: sleep, wakeup, autosleep, tick.
- Appearance and latency: skin, setping.
- Runtime properties and defaults: set, config.
- Settings menu: menu (aliases settings, gui).
- Localisation: lang.
- Placement: place (place a block at the given coordinates).
- Scripts: run, script (subcommands new / create / add / insert / set / remove / show / get / validate /
  list / reload / delete / stop / saveurl / saveid), runurl, runid; see FP-SCRIPT-GUIDE.md.

The tick command pauses or resumes the reasoning and action scheduling of a single bot; with tick off
the bot remains online but consumes no action budget. autosleep depends on the platform exposing world
time and returns unsupported when the value cannot be read.

The direction argument of move accepts north, south, east, west, ne, nw, se, sw, up, down, as well as
forward, back, left, right and their initial letters; the relative directions are computed from the
bot's current facing.

goto uses grid-based A* pathfinding over standable cells only: a one-block step up and a three-block
drop are permitted, while swimming, block breaking and block placing are not. When no route exists the
command explicitly reports that no path was found and never detours beyond the radius. gotostop stops
the bot mid-route.

The target of ride may be any entity name, including custom names; stop dismounts the bot.

If the second argument of skin is an online player name, that player's skin properties are copied; if it
is a Base64 texture value, the value is used directly and may be followed by a signature argument;
reset restores the default skin. The change is delivered to nearby clients by rebuilding the player's
entry in the player list, so clients observe a brief flicker of the bot, which is expected.

setping changes the latency field of the connection to the given number of milliseconds (0 to 3000) and
pushes the new latency to nearby clients; the core layer writes the value back every 500 ms to prevent
it from being overwritten by server-side recalculation. off disables spoofing.

The property names accepted by set are fixed as invincible, collide, glow, invisible, fly and speed,
with on or off as values; speed ranges from 0.05 to 1.0 (vanilla walking is 0.2). set <name> list
prints the current value of all six properties.

The keys accepted by config are autosleep, tick, invincible, invisible and speed. They apply to bots
created or respawned by that player afterwards and do not retroactively modify running bots. Without
arguments the command shows the caller's own defaults.

## 6. Persistence and Restoration

Persistence is handled by the BotStore interface in fp-common. The current implementation, FileBotStore,
writes the data as two text files under data/ in the plugin directory: bots.dat, one line per bot, and
prefs.dat, one line per player's defaults. The format is "key + tab + k=v&k=v", with keys and values URL
encoded so that non-ASCII names and Base64 texture values cannot break the delimiters. Writes use a
temporary file followed by an atomic replacement, so a terminated process cannot leave a partial file
behind.

A file backend was chosen over SQLite because the common layer carries no serialisation or database
dependency: a single bot consists of a dozen short strings, and the cost of rewriting the whole file is
far below that of introducing a driver. Replacing the backend requires only an implementation of
BotStore (loadBots, saveBot, removeBot, loadPrefs, savePrefs and flush); neither the core layer nor the
command layer needs to change.

Each bot record contains the name, creator, world, coordinates and rotation, skin texture value and
signature, spoofed latency, reasoning toggle, automatic sleep toggle, the six runtime properties, and a
restore flag. The restore flag indicates whether the bot is to be brought back at the next startup: it
is written as 1 on a graceful shutdown and as 0 on manual disconnection or death. Disconnected bots
therefore do not return after a restart, while their properties remain available to a bot of the same
name that is created later.

Restoration proceeds as follows: on enable, the platform reads the store and, if restore-on-start is
true and records exist, registers a countdown with the core layer. The heartbeat decrements each tick;
once due, each bot is submitted to the scheduling thread that owns the target chunk and created there.
Submission rather than direct creation is required because on regionised servers world writes must occur
on the thread that owns the target region. A failed attempt is retried after five seconds, up to five
rounds: on Folia the target region may not yet be ticking during the first seconds after startup, so a
first-round failure is expected and the retry succeeds.

## 7. Performance Design

The per-tick cost is bounded by a shared Budget: the actions of all bots draw on a single time budget,
and cursor rotation ensures that every bot receives scheduling, so that an increase in population does
not raise MSPT linearly. Measured on Paper 26.3 with fifty bots, the five-second average MSPT is
approximately 11.0 ms against an empty-server baseline of 0.4 ms, or roughly 0.2 ms per bot per tick,
the greater part of which originates from the server's own player ticking; the common-layer cost stays
within the budget.

TPS sampling records tick timestamps in the core layer rather than reading a server API, because that
API is provided only by Paper-derived servers and is absent on Spigot. Sampling capacity covers fifteen
minutes at full tick rate, approximately 144 KB resident. The statistics windows are 1, 5 and 15
minutes, computed as the number of ticks in the window divided by the elapsed time of the window;
insufficient samples yield -1 rather than an inflated value.

Threading model: command execution and entity operations occur on the threads the platform permits.
Spigot and Paper use the main thread, Folia uses region threads. Command aliases are normalised to the
canonical name at the routing entry point, preventing an alias from bypassing thread routing and
operating on entities from the global thread; this fault was corrected in round eleven.

## 8. Extension Points

BotExtras is the platform capability interface. Every method carries a default implementation whose
behaviour is to report "not supported on this platform" or to return an empty result. To add a platform
capability, first add the method to BotExtras with a default implementation, then override it in the
platform layers that support it; existing platforms and variants therefore continue to compile without
the implementation.

NmsVariant is the variant interface. It uses JDK types only (Host, Scheduler, BotBridge) and contains no
net.minecraft symbols, so adding a version tier requires only a new module and a manifest line.

## 9. Verification Status

The following combinations have been verified on real servers: Paper 1.18.2-388, 1.20.1-196, 1.21.1-133,
1.21.11-132, 26.3-273, 26.4-71 and 26.4.1-90; Spigot 1.21.1, 1.21.11, 26.3, 26.4-4678 and 26.4.1-4680;
Folia 26.3-30 (stable) and 26.3-6 (experimental), including concurrency at six and twenty bots and a
kickall reset to zero; Fabric 26.3, 26.4 and 26.4.1 (loader 0.20.1).

The baseline verification above covers the main paths of creation, listing, mining, attacking and
disconnection. Features added after round ten (status queries, tombstone revival, inventory and item
dropping, poses, selection, automatic sleep, locale switching and TPS) have been asserted item by item
on Paper 26.3, Spigot 26.3 and Folia 26.3. Movement and pathfinding added in round thirteen (move, goto,
gotostop and ride) were likewise measured on all three 26.3 platforms, with dedicated wall-avoidance,
pit-avoidance, out-of-range and mid-route cancellation tests on Paper; a single pathfinding search
completed within 60 ms, with no visible drop in TPS. Skins and spoofed latency added in round fourteen
(skin and setping) were asserted item by item on all three 26.3 platforms: on Paper and Spigot the
round trip of writing the profile and reading the same texture value back from the bot itself was
verified, together with latency renewal; on Folia the console log confirmed that all operations ran on
region threads; the exception log contained no lines on any platform.

The set, config, per-player defaults and BotStore persistence of round fifteen were verified item by
item on all three 26.3 platforms: properties, skins and latency were written to the store together and
restored item by item after a bot of the same name was recreated; per-player defaults took effect on
newly created and respawned bots; after a graceful shutdown and restart, the scripts asserted that
online bots returned and disconnected bots did not, with properties identical to those before the
shutdown; with restore-on-start set to false no automatic restoration occurred. On Folia, writing
properties on region threads and restoring from the store were also verified.

The per-bot settings menu and six automation switches of round sixteen (menu, plus the pickup, food,
restock, fish and simdistance keys of set) were verified item by item on all three 26.3 platforms. The
assertions are most complete on Paper 26.3: with pickup disabled a diamond dropped at the bot's feet
remained on the ground after three seconds and the inventory stayed empty, and once enabled the same
diamond and a subsequently dropped emerald were both collected; with endless food enabled the saturation
value read 20.0; for automatic restocking a diamond pickaxe with a single point of durability left in
hotbar slot 0 and a fresh pickaxe in slot 9 were swapped within three seconds, the worn tool moving to
slot 9 with NBT reading minecraft:damage=1561; automatic fishing produced cod, pufferfish and salmon
within 45 seconds; a simulation distance request of 6 read back as 4 (that test server runs
view-distance 4, so the value is clamped by the server), off returned to the world default and 99 was
rejected with the range message; the run contained no exception lines and TPS was 20.0/19.9/19.9. On
Spigot 26.3 pickup, food, restocking and fishing (cod and leather) passed as well, while simulation
distance returned "this server has no per-player simulation distance" exactly as implemented; the four
Mojang service timeouts in that log are unrelated to the plugin. On Folia 26.3 pickup (dropped items
collected into the inventory), automatic fishing (tropical fish caught) and simulation distance all
passed; the readback there lags by one call (request 6 reads back 10, the following request 10 reads
back 6), consistent with its asynchronous region threads. Vanilla commands such as /item and /data run
from the console fail on Folia because the entity does not belong to the current region, so those
checks were performed through dropped items and plugin commands instead.

Round 18 back-ported the features added since round 3 to the legacy variants and closed two gaps that
only surfaced there. First, the 1.18.2 bot used to be creatable yet never entered the player list: on
that Paper generation placeNewPlayer defers the actual join into
ServerGamePacketListenerImpl#playerJoinReady, a Runnable that is only consumed by the connection tick,
and a bot with no real network card never gets ticked, so it stayed in pendingPlayers forever. The
bridge now consumes that callback on the bot's behalf once per tick without driving the rest of the
connection (keep-alive, timeouts), so the bot both joins the list and is never timed out. On Paper
1.18.2 invsee, status, the settings menu, pickup, infinite food, restocking, automatic fishing (a cod
within 45 seconds) and skin changes all passed with zero exception lines. Second, changing a skin on
Spigot threw IllegalAccessError: the code compiles against the Paper dev bundle, where the profile
field is widened to public, while on a real Spigot runtime it is private and the two sides live in
different class loaders. Reads now go through the public getGameProfile(); the whole-profile swap that
1.21.11 requires (its property map is immutable) now looks the field up by type via reflection and
calls setAccessible. Skin set and reset both succeeded on Spigot 1.21.1 and 1.21.11 with zero exception
lines. Per-player simulation distance remains unavailable on 1.18.2: CraftPlayer#setSimulationDistance
there depends on PlayerChunkLoader registration data that only the normal login path produces, so the
call throws "Player is not attached to world"; the reason is now logged and the message no longer
blames Spigot for what is a 1.18.2 Paper limitation. A shortened regression (create, list, menu, pickup
toggle, food, restock, simulation distance, skin, kick) was also run on Paper 1.20.1 and Spigot 1.21.1;
both passed with zero exception lines.

Still without a regression run against those feature batches: Paper 1.21.1 and 1.21.11 (whose code
paths were untouched this round) and Folia 26.3-6.

It should further be noted that no real client participated in any of these rounds. Conclusions such as
"the client renders the new skin", "the latency observed by the client is indeed 250 ms" and "other
players can pass through the bot once collision is disabled" are therefore verified only as far as the
packets sent by the server and the values recorded by it, without client-side confirmation. On Folia,
command replies remain intermittent owing to asynchronous region threads; assertions there rely on the
store files, the console log and list/status polling.

Round 20 adds a second Fabric module for Minecraft 26.3. Starting with 26.x, Mojang ships the game jar
unobfuscated: there are no official mappings, Fabric has no yarn for it, and intermediary sits at 0.0.0.
The module therefore feeds Loom an empty tiny file as an identity mapping, so class names are identical
at compile time and at runtime and Mixin needs no remapping. It is a separate module because Loom can
only bind one Minecraft version per project, and because 26.x renamed a number of APIs. Every difference
was checked against javap rather than guessed: permissions moved to PermissionSet, authlib 10 turned
GameProfile into a record (name()/properties()), Inventory#selected became private (getSelectedSlot /
setSelectedSlot), teleportTo and drop gained parameters (Set<Relative>, Prediction), getMinBuildHeight /
getMaxBuildHeight became getMinY / getMaxY, setInvulnerable was removed in favour of
abilities.invulnerable, FoodData lost setExhaustion, and ChatFormatting lost isFormat(). On a real 26.3
server with loader 0.20.1 the five core paths passed (create, drive, attack, mine, despawn) plus the
invincible / pickup / food / fly switches, inventory pickup on and off, the text fallback of the menu,
TPS sampling and store-based restore after a restart, all with zero exception lines.

Other known technical debt: inventory reads on Folia are cross-region accesses and require a
callback-based implementation; intermediate versions lack symbol self-checks and verification-status
annotations; concurrency and long-running stress testing remain incomplete; on Fabric the settings menu
falls back to a text list, and simulation distance and the collision switch report "unsupported"
exactly as vanilla servers cannot provide them.

### Beta rounds (Rounds 23 to 26)

Round 23 (beta-1) narrowed the root command to /bot and dropped the /fp and /fakeplayer aliases, and
reworked the permission model: config.yml gained a permissions section giving every command or
"command subcommand" one of three tiers (all / admin / deny), decided in the order deny, all, platform
permission. Open by default are spawn, kick, list, status, distance, tps, version and the read-only
script subcommands; kicking someone else's bot is controlled separately by kick-others. The same round
added place (block placement) and the script engine (JSON steps, waits, repeats, containers and call, a
5000-step expansion cap, cycle detection, validation and execution control). On Paper 1.21.11: every
/bot subcommand worked, /fp and /fakeplayer reported unknown commands, the three tiers and the kick
ownership rule held; the four place outcomes (ok, rejected, failed, unverified) were each exercised;
script creation, editing, inspection, validation, truncation errors, 30-round containers and cycle
detection all passed with zero exception lines. The remaining eight tiers were covered by an eleven-tier
smoke run (load, version, create and stop all normal) in the following round.

Round 24 (beta-2) fixed the misaligned arguments in the place.ok message (coordinates were shown where
the bot name belonged). Round 25 (beta-3) added remote scripts: an arbitrary URL is off by default,
the official script ID is on by default, and fetched content passes the same full validation as a local
script. On Paper 1.21.11 it was checked that the default is off, that loopback and private addresses
are blocked, that content is fetched and stored once private access is allowed, that 560 KB trips the
size cap, that 404 and ftp are reported, and that runurl executes. Paper 1.18.2, Spigot 1.21.11,
Folia 26.3 and Fabric 26.3 confirmed loading and default switches. Asynchronous replies to RCON
issuers are lost, a known pre-existing limitation; the official editor fpscript.cxmc.net is not online
yet, so the successful ID path was acted out with a local HTTP server.

Round 26 (beta-4) moved the Paper and Spigot 26.x variants and the Fabric mod to 26.4.1. On Paper the
dev bundle moved to 26.4.1 and on Spigot the code was compiled against Spigot 26.4.1, with zero code
changes on either side; the 26.x variants match on a >= 26 version range, so the same Bukkit jar keeps
working on 26.3. Fabric 26.4 rewrote the command system, which brought three pitfalls: Commands builds
its parse structure from the command tree at construction time, so nodes registered later exist but can
never match; argument types must be SerializableArgument (Brigadier's greedyString makes tree building
throw); and a node permission predicate must be a PermissionProviderCheck. A CommandsMixin was added to
hook Commands at construction and register the /bot commands into the parse tree. Smoke runs passed on
Paper 26.4.1-90, Spigot 26.4.1-4680, Fabric 26.4.1 and Fabric 26.4 (loader 0.20.1) with zero exception
lines, and the same Bukkit jar also passed regression on Paper 26.3-273 and Spigot 26.3. Folia stays on
26.3 (upstream has not shipped 26.4); the Fabric 1.21.1 mod has not been published since beta-4 and
remains only in earlier releases.
