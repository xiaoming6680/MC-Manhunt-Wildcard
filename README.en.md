# Manhunt Wildcard

English · [简体中文](README.zh-CN.md) · [Modrinth](https://modrinth.com/mod/manhunt-wildcard) · [Changelog](CHANGELOG.md)

**Hunt, escape, and adapt to random rules that change the chase.**

Minecraft `26.1–26.2` (2.0) · `1.21.1–1.21.11` (1.4.6) · Fabric · 22 wildcards · Points shop · English / Chinese

![Manhunt Wildcard](brand/logo.png)

Hunters chase, runners run, and every few minutes a situation card rewrites the rules mid-round: gravity turned sideways, the whole server dropped into the Backrooms, or the runners' positions scanned onto the hunters' compass rail. The moment a hunter and a runner see each other within the trigger distance or trade hits, an encounter card is drawn on the spot for that fight alone.

[Getting started](#getting-started) · [Console](#console) · [In-game HUD](#in-game-hud) · [Points shop](#points-shop) · [Duel](#duel) · [Wildcards](#wildcards) · [Installation](#installation) · [Keys and commands](#keys-and-commands)

![In-game HUD](screenshot/2.0/en/hud.webp)

## Getting started

1. An operator presses **M** to open the console and clicks **Open lobby**. The lobby pops up for everyone in the world.
2. Step by step, everyone picks the red hunters or the blue runners and votes on the format, the wildcards to ban for this round and a few key settings. The host, the operator who opened the lobby, decides each step.
3. Once everyone is ready, the host clicks **Start round**, and the round begins after a short countdown. Every participant is teleported to where the host stands, their items are cleared and their hunger and saturation are reset; during the preparation, hunters stay inside one fence around that spot. Hunters track runners with a compass; runners win by completing the round's goal.

Players without a side spectate. While waiting to respawn you watch a living teammate; press **Z / X** to switch.

The first time you enter a world with the mod, a short opening animation plays, followed by a five-step tutorial you play rather than read: pick a side, catch a runner (or escape a hunter), draw a wildcard, press the three keys, and see how a round starts. **Esc** skips it at any time; **Replay tutorial** on the Display page shows it again.

## Console

Press **M**. The left navigation switches between five pages and **Tab** moves to the next one; everyone can look, operators can change things.

### Match

A face-off board: hunters on the left, runners on the right, one row per member with their state and lives. The large clock shows the current phase, with a ruler under it that fills as time passes.

![Match page](screenshot/2.0/en/console-match.webp)

### Rules

Each side's column first states in large type how that side wins, then lists lives, respawns and death drops; the wildcard pace can be Relaxed, Standard, Intense, Off or Custom. Changes stay a draft until **Apply**, and operators editing at the same time do not overwrite each other.

**More settings** at the right end of the header lists the other numbers in three groups: wildcard timing (time between cards, card duration and the own lengths of Bounty, Deadline, Backrooms, encounters and duels), borders and ranges (the timed-survival world border, the hunters' preparation boundary, the reach radius, random respawn distances) and respawn and round pace (respawn waits, the seat hold, the partial drop share, the stalemate duel, the late game, the compass update). Hover a name for what it does. The defaults are the previous values; the world border and the preparation boundary are set up when a round starts and cannot change during one.

![Rules page](screenshot/2.0/en/console-rules.webp)

| Preset | Runners' goal | Lives and wildcards |
| --- | --- | --- |
| Classic | Defeat the Ender Dragon | Runners 1 life, hunters respawn without limit; no wildcards, no shop |
| Dragon Run | Defeat the Ender Dragon | Runners 3 lives; Standard pace |
| Survival | Survive 15 minutes | Runners 3 lives; world border radius 500 blocks |
| Collection | Collect 16 diamonds | Runners 3 lives |

### Wildcards

A deck: click a card to flip it on or off. The lean bar above shows how the deck leans (hunter, neutral, runner), cards can be filtered by deck (situation or encounter) or lean, encounter cards carry a tag, and hovering a card opens an enlarged copy right beside it with the full description.

![Wildcards page](screenshot/2.0/en/console-wild.webp)

### Display and result

The Display page only affects your own client: HUD scale, panel opacity, screen margin, kill feed time, and switches for interface motion, flash effects, the status card, the teammate outline and the mod's title screen, with a live preview. After a round the Result page plays back a timeline of wildcards, kills and eliminations, with the round's best player on the left.

| Display | Result |
| --- | --- |
| ![Display page](screenshot/2.0/en/console-display.webp) | ![Result page](screenshot/2.0/en/console-result.webp) |

## In-game HUD

| | |
| --- | --- |
| ![Wildcard reveal](screenshot/2.0/en/reveal.webp) | **Wildcard reveal**: the card drops in and flips over to show its name, lean and effect, then shrinks to the top left with the time left. |
| ![Rail and chips](screenshot/2.0/en/rail.webp) | **Compass rail**: marks supply drops, airdrop landing spots, the reach-location goal and the positions marked by Exposure, Bounty and Regroup, as well as your teammates (face and distance) and the portals your side went through or opened (both ends of a nether portal and end portals, with their distance). Hunters also see the tracked runner's direction on it, marked by the runner's face; like the compass itself, it shows no name or distance. The tracking compass may be anywhere in the inventory; it need not be held or kept in the hotbar. While Silence is active, the runner is in another dimension or no runner can be tracked, the hint chip says so. During Deadline the hint chip shows the task; in the last 10 seconds before a wildcard, or while hunters are held during preparation, the hint chip turns into an alert. |
| ![Spectating a teammate](screenshot/2.0/spectate.webp) | **Waiting to respawn**: the band opens from a magenta line, shows the countdown and lives left, and a fuse along its bottom burns in from both ends; the camera follows a living teammate, or flies free when nobody is left. |
| ![Respawn](screenshot/2.0/en/revive.webp) | **Respawn**: a lime slab opens from the middle with "Respawned", chevrons rise at both sides, then the band folds away. When the last life is gone, "ELIMINATED" is stamped in; after 4 seconds it moves up under the compass rail and stays there until the round ends. |

**Fight strip**: when you join a fight, a magenta slab with the encounter card's name slides in across the upper part of the screen. During the fight, a strip under the compass rail shows the card's name, both sides' faces (hunters in red frames, runners in blue ones, yourself in white) and the time until the fight ends; the fuse under it shrinks over time, fills again at every exchange of hits and stays full while the sides see each other within the trigger distance. When the fight ends, the strip briefly shows why.

The kill feed and point tickets appear at the top right (the attacker's name on a team-colored slab, the victim's struck through); the status card on the left states both sides' goals (**H** shows or hides it). During a round, teammates show an outline in their side's colour, also through blocks; it is not shown for a teammate in a Who Are You? fight. Killing an opponent strikes the killer's view like lightning: it flashes white twice and leaves a lime afterglow, while the view pushes in, shakes and darkens at the edges; the HUD is not affected. With "Flash effects" turned off on the Display page, the white and the lime are left out.

## Points shop

Press **B**. Points are earned during a round and reset with it; click an item, then click it again within 3 seconds to buy. Each item has a per-round limit, and the two items that help the whole side are sold once per side. Runners' items help them get away or stay in the round, hunters' items help them find and reach the runners. The shop sells no weapons or armor, and bought ender pearls make no Eye of Ender, so the way to the End still has to be found.

![Points shop](screenshot/2.0/en/shop.webp)

Every item says when it helps. The items that fit the player's situation right now (being hit, glowing, on the last life, a teammate out or waiting to respawn, the compass finding no one or pointing into another dimension) come first in the shop, marked "Fits". When one of them is affordable and no channel is running, a hint with its name, price, what it does and the points the player holds shows above the hotbar for 8 seconds: hold **B** to buy it on the spot, or tap **B** to open the shop with it selected. While a hunter waits to respawn, Instant Respawn is offered the same way under the respawn band. "Shop hints" on the Display page turns the hints off.

| Earn points | Points |
| --- | --- |
| Kill a runner / Kill a hunter | 5 / 3 |
| A runner dies (every other hunter) | 2 |
| Complete an advancement | 1 |
| Open a supply drop | 5 |
| Win a duel / Lose a duel | 5 / 2 |
| Runners, every 5 minutes alive / Hunters, every 5 minutes in the field | 2 / 2 |

A hunter's runner kills in one round pay 5, 4, then 3 points for every further kill. The side with fewer players earns 1.5 times the points (rounded half up).

<details>
<summary>Items</summary>

| Item | Side | Price | Per round | Effect |
| --- | --- | --- | --- | --- |
| Decoy Signal | Runners | 10 | 3 | For 3 minutes every hunter's compass and compass rail place the user where it was put down; it ends once a hunter comes within 10 blocks of it. It cannot be used during Silence. |
| Flashbang | Runners | 8 | 3 | Thrown; hunters within 8 blocks of where it lands are blinded for 8 seconds. |
| Cloak | Runners | 15 | 2 | Invisible for 3 minutes, armor and held items included; no compass or Locator Pulse finds the user. Attacking anyone ends it. A wildcard's glow and marks on the user (such as Last Stand's) are hidden from the hunters as well. It cannot be used during Exposure or while the user carries a bounty; a Cloak running when either card takes effect ends at once. |
| Emergency Evac | Runners | 25 | 1 | After 2 seconds of channelling, lands the user on safe ground 300 to 500 blocks away in the same dimension, away from the hunters. |
| Extra Life | Runners | 15 | 1 | With limited lives, the user's lives go up by 1 at once. |
| Team Life | Runners | 28 | 1 per side | With limited lives, every runner still in the field gains 1 life. |
| Recall | Runners | 25 | 2 | After 3 seconds of channelling, a teammate who is out comes back next to the user with 1 life; each runner can be recalled once per round. |
| Locator Pulse | Hunters | 10 | 3 | Every runner who is not cloaked glows for 30 seconds and every hunter gets their coordinates; the hunters' next Pulse is ready 3 minutes later. |
| Slowing Splash ×2 | Hunters | 6 | 3 | Thrown; runners within 4 blocks of where it lands get Slowness II for 6 seconds. |
| Chase Swiftness | Hunters | 8 | 2 | Speed III and Jump Boost II for 2 minutes. |
| Raid | Hunters | 25 | 1 | Pick a runner in the user's dimension; they are warned 5 seconds ahead, then the user lands about 60 blocks from them. |
| Instant Respawn | Hunters | 4 | 5 | The user, or the teammate who has waited longest, respawns at once with Speed II and Strength for 20 seconds. |
| Rift Tracker | Hunters | 15 | 1 per side | For every hunter, for the rest of the round: while the tracked runner is in another dimension, the compass points to where they left (usually the portal they took). |
| Wildcard Pick | Both | 20 | 1 | While no situation card or duel is in play, pick one of the round's drawable situation cards from a list; it starts at once. Encounter cards are not offered. |
| Ender pearls ×4 | Both | 6 | 2 | Bought pearls make no Eye of Ender. |
| Golden apples ×2 | Both | 8 | 3 | |
| Supply Flare | Both | 15 | 1 | Calls one supply drop near the user; every player learns where it lands 20 seconds ahead. The chest holds no blaze rods, ender pearls or obsidian. |

</details>

The shop's own items are used with right-click; the Flashbang and the Slowing Splash are thrown. They only work in the round they were bought in, and everything bought in a round, pearls and apples included, is removed when the next round starts. Damage breaks a channel (Emergency Evac, Recall), and the item is kept. Running effects show as bars on the left of the HUD (Cloak, Decoy Signal, the Pulse's glow and cooldown, Chase Swiftness, being slowed); a channel or the Raid's countdown shows as a bar in the middle; a runner targeted by a Raid sees a warning across the screen; a Flashbang whites out the screen of every hunter it hits (grey with "Flash effects" off).

Prices and categories can be changed in `config/hunterwildcard.json`: `shopPrices` lists the price of every item (delete an entry to restore its default price), and `shopCategories` switches whole categories off (gadget, life, potion, supply, wildcard). Run `/hw config reload` before a round starts to apply them. The "Bought" column of the result page lists what each player bought in the round.

## Duel

When a hunter and a runner stall for too long (see Stalemate duel below), the two get the same kit (full iron armour, iron sword, shield, bow with 16 arrows and 8 steak) and are taken to a floating arena:

- A 5-second countdown with each fighter on their own start pad, then up to 90 seconds of fighting; time running out is a draw.
- The arena floor collapses ring by ring, and falling off loses the duel.
- The loser loses one life but keeps their items and respawns where they stood before the duel; a winning runner gains a life. Both get their own items back when they leave the arena.
- Everyone else can press **V** to watch from the stands and press it again to go back.

| Countdown | Fight |
| --- | --- |
| ![Duel countdown](screenshot/2.0/duel-countdown.webp) | ![Duel fight](screenshot/2.0/duel-fight.webp) |

## Against stalling

- **Stalemate duel**: when the nearest hunter and runner stay within 200 blocks of each other in the Overworld or the Nether for 180 seconds without hurting each other (a runner circling in a boat, for example), the two go to a duel; both are warned 30 seconds before. The count starts again when they fight, when they are more than 200 blocks apart or when someone is in the End; while a situation card is being revealed or runs, the duel waits until it ends.
- **Late stage**: 45 minutes into a round, the round enters its late stage until it ends: blazes and endermen killed by runners always drop a blaze rod or an ender pearl, the hunters' tracking compasses update every second, and wildcards come twice as often.

The seconds, blocks and minutes can be changed in `config/hunterwildcard.json` (`stalemateDuelSeconds`, `stalemateDuelBlocks`, `lateGameMinutes`); 0 seconds or 0 minutes switches that part off.

## Death drops and disconnects

- **Death drops**: the Rules page sets Drop, Partial or Keep for each side; both start at Drop. With Partial, half of the slots holding items (armour and offhand included) drop, picked at random, and the rest stays with the player after respawning. Runners always keep blaze rods, blaze powder, ender pearls and eyes of ender, and the hunters' tracking compass never drops.
- **Held seats**: a participant who loses the connection keeps their seat for 5 minutes. Side, lives left, the respawn wait and the items kept from a death stay as they were, and reconnecting within that time puts them back on their side. While a seat is held, a side whose members are all offline does not lose; once the time runs out, the player leaves their side. A runner who disconnects within 15 seconds of a hunter's hit counts as dead, and the kill goes to that hunter. While the seat is held, the console's Match page lists the player with the time left and their teammates' status card counts it down; losing the connection, reconnecting and the release of the seat each show a card at the top right.

The share that drops, the items always kept and the grace time can be changed in `config/hunterwildcard.json` (`deathDropPartialPercent`, `runnerDeathKeepItems`, `hunterDeathKeepItems`, `reconnectGraceSeconds`); a grace time of 0 holds no seats.

## Wildcards

2.0 has 22 wildcards in two decks:

- **Situation cards** (12): one is drawn every few minutes on the wildcard pace and applies to every player. World Tilt and Backrooms are big events: they are drawn less often, at most once per round, and never while someone is in the End. Each situation card is drawn at most once per cycle; once every drawable situation card has come, a new cycle starts.
- **Encounter cards** (10): one is drawn on the spot when a hunter and a runner see each other within the trigger distance (24 blocks by default) or one hurts the other from any distance, and applies only to the players of that fight. Seeing each other is checked once a second; blocks in the way or an Invisibility effect count as not seeing. Participants within 32 blocks of the two at the start join it, and anyone who later sees a member of the other side within the trigger distance or trades hits with one joins midway. The fight ends when the sides have neither hurt nor seen each other within the trigger distance for 20 seconds, are more than 64 blocks apart, one side has nobody left in the field, or it has lasted 90 seconds; no new fight starts for 90 seconds afterwards. No fight starts while a stalemate duel is being revealed or fought, and a duel that begins ends the running fight. When a member leaves or the fight ends, the card's items are taken back and its effects cleared. The same encounter card is never drawn twice in a row. The **Encounters** switch on the Rules page is on by default; with it off, only situation cards are drawn. The arrows on the switch set the trigger distance, at most the join distance (32 blocks by default).

**Adaptive draw** on the rules page is on by default. Runners count as behind when their lives are below half or a runner died in the last 3 minutes; hunters count as behind when no runner died for 5 minutes and the sides are more than 500 blocks apart, or when a runner is in the End. When exactly one side is behind, cards leaning towards it weigh 3 times as much and cards leaning towards the other side a quarter, in both decks. Once the situation cards drawn in the round lean towards one side 2 cards more than towards the other, that side's situation cards weigh a quarter until the count is level again.

The Airdrop Beacon, Guiding Eye and Parachute that wildcards hand out are the mod's own items; their tooltip says what they do, and they are taken back when the card ends.

| World Tilt | Backrooms | Supply Drop |
| --- | --- | --- |
| ![World Tilt](screenshot/2.0/world-tilt.webp) | ![Backrooms](screenshot/2.0/backrooms.webp) | ![Supply Drop](screenshot/2.0/supply-drop.webp) |

<details>
<summary>All 22 wildcards</summary>

| Deck | Wildcard | Lean | Effect |
| --- | --- | --- | --- |
| Situation | Supply Drop | Neutral | A chest lands between the sides, glows gold through walls, and the HUD lists its best items; the loot leans towards speedrun items (Blaze Rods, Ender Pearls, Obsidian, Flint and Steel) and gear. During the 20-second warning, every player in the drop's dimension gets a Parachute that moves them 30 blocks above the drop with Slow Falling |
| Situation | Airdrop | Hunter | While the nearest runner is more than 200 blocks away, hunters get an Airdrop Beacon every 45 seconds; 3 seconds after use it lands them 40–70 blocks from that runner. The landing spot shows on the compass rail in advance, and the runner is warned. The hunter and the warned runners see the time to landing under the wildcard card |
| Situation | Signpost | Neutral | Everyone gets a Guiding Eye: runners travel to within 64 blocks of the next structure on their route (Nether Fortress, Bastion Remnant or Stronghold), hunters land 100–150 blocks from a runner's target structure |
| Situation | Deadline | Runner | Drawn only in Defeat the Ender Dragon rounds. Each runner gets a 180-second task fitting their progress: finishing it grants a life and 30 seconds of Speed V; failing it makes the runner glow for 60 seconds and drops the hunters nearby |
| Situation | Harvest | Runner | Blazes drop 2–4 Blaze Rods, endermen 2 Ender Pearls and piglins barter 4–8 Ender Pearls half the time; mining an ore also breaks the connected ore of the same kind (diagonals included, up to 64 blocks), iron, gold and copper dropping as ingots. Each block wears the tool |
| Situation | Rubber Band | Hunter | The farther hunters are from the nearest runner, the faster they run: Speed III, VI and X from 100, 300 and 800 blocks; runners get Speed V when a hunter comes within 32 blocks |
| Situation | Exposure | Hunter | When the card starts and every 30 seconds after, each runner's real position (a Decoy Signal does not move it) is marked on the hunters' compass rail with a hollow blue diamond and the runner's name until the next scan; a scanned runner sees magenta brackets flash in the screen corners and their own marked position on their rail |
| Situation | Regroup | Neutral | After 5 seconds, runners are teleported to the teammate furthest along the route and hunters to the teammate nearest a runner; the meeting point shows on the side's compass rail beforehand as a lime square. A side with fewer than 2 players in the field is not moved |
| Situation | Bounty | Neutral | A random runner has a bounty on them for 120 seconds: their live position shows on every other player's compass rail as their face in a magenta frame, and a magenta border runs around their own screen. Surviving it grants an extra life; dying during it ends the card at once |
| Situation | Silence | Runner | Hunters' tracking compasses stop pointing at runners, the compass rail shows no tracked target and fills with noise, and hunters cannot choose a target; the compasses do not point at a runner's Decoy Signal either, and no Decoy Signal can be placed (the item is kept); everything returns as soon as the card ends |
| Situation | World Tilt | Neutral | After 30 seconds gravity turns sideways; view and controls turn with it. The countdown shows under the wildcard card (big event) |
| Situation | Backrooms | Neutral | Everyone drops into a yellow maze; a false floor takes you back to the Overworld. Every 20 seconds both sides are revealed for 5 seconds, with a countdown under the wildcard card (big event) |
| Encounter | Wind Charge Brawl | Neutral | Members get Wind Charges at intervals, with stronger blasts |
| Encounter | Who Are You? | Runner | Members show the default skin, no name tag, and the name "Player" |
| Encounter | Sneak Vanish | Runner | Sneaking makes you invisible and invulnerable; you still move at sneaking speed but cannot attack; up to 5 seconds, then a 15-second cooldown. The vanish and the cooldown show under the wildcard card |
| Encounter | Drop Bomb | Neutral | Items you throw explode after 2 seconds with the force of a creeper, hurting players and mobs but no blocks |
| Encounter | Loaner Gear | Neutral | Armour below diamond is swapped for temporary diamond armour, and you get a Sharpness III diamond sword; the original gear returns when you leave the fight |
| Encounter | Last Stand | Neutral | At 4 hearts or less from an enemy player, your melee hits on enemy players and mobs deal double damage (configurable; not the Ender Dragon) and you glow; a damage mark shows under the wildcard card |
| Encounter | Shadow Step | Runner | Dodges a hit and blinks to a safe spot 6–16 blocks away; 3 dodges each, one back every 20 seconds. Dodges left and the time to the next one show under the wildcard card |
| Encounter | Weapon Overheat | Neutral | Attacking players in a row builds heat; at full heat you must cool down. Heat shows under the wildcard card |
| Encounter | Underdog | Neutral | Each side's health in the fight is summed; the side 4 or more points behind gets Resistance II and Strength II until it draws level, and a line under the fight strip says so |
| Encounter | Breakaway | Runner | Every runner in the fight, including those who join midway, gets 2 temporary Ender Pearls, taken back when the fight ends |

</details>

## Installation

Install the same mod file and the matching [Fabric API](https://modrinth.com/mod/fabric-api) on both client and server. Fabric Loader `0.19.3` or newer is recommended.

| Minecraft | Java | Mod version |
| --- | --- | --- |
| 26.1 / 26.1.1 / 26.1.2 / 26.2 | 25+ | 2.0 (coming soon; current release is 1.4.6) |
| 1.21.1–1.21.11 | 21+ | 1.4.6 (previous interface and 28 wildcards) |

Download the file for your game version from [Modrinth](https://modrinth.com/mod/manhunt-wildcard/versions) or [GitHub Releases](https://github.com/xiaoming6680/MC-Manhunt-Wildcard/releases); client and server must use the same version. See the [build guide](docs/BUILDING.md) to build from source.

## Keys and commands

| Key | Action |
| --- | --- |
| **M** | Console |
| **B** | Points shop |
| **V** | Watch a duel / go back |
| **H** | Show or hide the status card |
| **Z / X** | Switch the teammate you watch while waiting to respawn |

All keys can be changed in Controls. Server rules live in `config/hunterwildcard.json`; your own display preferences live in `config/hunterwildcard-ui.json`.

<details>
<summary>Commands</summary>

| Command | Description |
| --- | --- |
| `/hw join hunter` / `/hw join runner` | Join the hunters / runners |
| `/hw leave` | Leave your side |
| `/hw status` | Show the round status |
| `/hw wildcard list` | List enabled wildcards |
| `/hw lobby open` / `/hw lobby cancel` | Open / cancel the lobby (operators) |
| `/hw start` / `/hw stop` | Start the round without the lobby, from where you stand (from the world spawn when run from the server console) / stop it (operators) |
| `/hw wildcard roll` / `/hw wildcard stop` | Draw a wildcard now / stop the current one (operators) |
| `/hw wildcard test <id>` | Test a wildcard (operators) |
| `/hw config reload` / `/hw config save` | Reload / save the configuration (operators) |
| `/hw debug true` / `/hw debug false` | Show / hide the debug page (operators) |

</details>

## Inspiration and license

Inspired by Minecraft Manhunt and the temporary rule changes of the APEX Legends wildcard events.

[MIT License](LICENSE)
