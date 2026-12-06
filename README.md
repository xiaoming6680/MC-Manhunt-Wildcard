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
| `/hw debug true` / `/hw debug false` | Show / hide the debug page (operators): test wildcards, and preview screen effects, HUD, world effects and sounds on your own client |

</details>

## Inspiration and license

Inspired by Minecraft Manhunt and the temporary rule changes of the APEX Legends wildcard events.

[MIT License](LICENSE)

---

# 简体中文

[English](README.en.md) · 简体中文 · [Modrinth](https://modrinth.com/mod/manhunt-wildcard) · [更新日志](CHANGELOG.md)

**追击、逃亡，以及随时改变战局的随机外卡。**

Minecraft `26.1–26.2`（2.0）· `1.21.1–1.21.11`（1.4.6）· Fabric · 22 张外卡 · 积分商城 · 中英双语

![Manhunt Wildcard](brand/logo.png)

猎人追，逃亡者跑；每隔几分钟抽一张局势卡，规则在对局中途突然改变：重力转向侧面、所有人掉进后室、逃亡者的位置被扫上猎人的罗盘条。猎人与逃亡者在触发距离内互相看见或一交手，再当场抽一张只对这场交战生效的交战卡。

[三步开局](#三步开局) · [控制台](#控制台) · [游戏内-hud](#游戏内-hud) · [积分商城](#积分商城) · [决斗](#决斗) · [外卡](#外卡) · [安装](#安装) · [按键与命令](#按键与命令)

![游戏内 HUD](screenshot/2.0/zh/hud.webp)

## 三步开局

1. 管理员按 **M** 打开控制台，点 **发起开局**，世界里所有人同时弹出开局大厅。
2. 大家一步步选红色猎人或蓝色逃亡者，再对赛制、本局禁用的外卡和几项关键参数投票，每一步由房主（发起开局的管理员）拍板。
3. 全员就绪后房主点 **开始对局**，倒计时结束就开局。开局时所有参赛者传送到房主所在位置，物品清空，饥饿值与饱和度恢复为初始值；准备阶段猎人须留在以该位置为中心的围栏内。猎人用指南针追踪逃亡者，逃亡者完成本局目标即获胜。

没有加入阵营的玩家自动旁观。死亡后等待复活期间自动观察存活队友，按 **Z / X** 切换。

## 控制台

按 **M** 打开。左侧导航切换五个页面，**Tab** 切到下一页；普通玩家可以查看，管理员可以修改。

### 对局

对阵台：猎人在左、逃亡者在右，每一行是一名成员的状态与剩余生命。上方大字是当前阶段的计时，下面的刻度尺随时间推进。

![对局页](screenshot/2.0/zh/console-match.webp)

### 规则

赛制编排台：每一栏先用大字写出这一方怎样获胜，下面才是生命、复活、死亡掉落等调整项；外卡节奏可选舒缓、标准、密集、关闭或自定义。修改先存为草稿，点 **应用** 才生效；多名管理员同时修改时不会互相覆盖。

标题栏右侧的 **更多设置** 列出其余数值，分为外卡时长（抽卡间隔、外卡持续时间，以及悬赏、限时任务、后室、交战与决斗各自的时长）、边界与范围（限时生存的世界边界、猎人准备边界、到达判定半径、随机复活距离）、复活与对局节奏（复活等待、掉线保留席位、部分掉落比例、僵持决斗、收束阶段、追踪指南针刷新）三组，悬停名称可看说明。默认值与以往相同；世界边界与准备边界在开局时设置，对局中不可修改。

![规则页](screenshot/2.0/zh/console-rules.webp)

| 赛制 | 逃亡者目标 | 生命与外卡 |
| --- | --- | --- |
| 经典玩法 | 击败末影龙 | 逃亡者 1 条生命，猎人无限复活；不抽外卡、关闭商城 |
| 经典追龙 | 击败末影龙 | 逃亡者 3 条生命；外卡节奏为标准 |
| 限时生存 | 存活 15 分钟 | 逃亡者 3 条生命；世界边界半径 500 格 |
| 收集竞赛 | 收集 16 颗钻石 | 逃亡者 3 条生命 |

### 外卡

卡组：点卡牌翻面即开关。上方倾向条按「利猎人 / 中立 / 利逃亡者」显示整副牌的偏向，可按牌组（局势卡 / 交战卡）或倾向筛选；交战卡的牌面另有标记；鼠标悬停时，放大的牌面贴在该卡旁边，写明完整说明。

![外卡页](screenshot/2.0/zh/console-wild.webp)

### 显示与结算

「显示」页只影响本机：HUD 缩放、透明度、边距、反馈停留时间，以及动效、闪光、状态卡、队友轮廓与模组主界面开关，右侧实时预览。对局结束后进入「结算」页：时间轴逐个弹出外卡、击杀与出局，左侧是本局最佳玩家。

| 显示 | 结算 |
| --- | --- |
| ![显示页](screenshot/2.0/zh/console-display.webp) | ![结算页](screenshot/2.0/zh/console-result.webp) |

## 游戏内 HUD

| | |
| --- | --- |
| ![外卡揭晓](screenshot/2.0/zh/reveal.webp) | **外卡揭晓**：卡牌落下、翻面，写明名称、倾向与效果；生效后缩到左上角，显示剩余时间。 |
| ![罗盘条与提示条](screenshot/2.0/zh/rail.webp) | **罗盘条**：标出补给空投、空降落点、「到达指定地点」的目标点与「暴露」「悬赏」「会师」标出的位置，以及本方队友（头像与距离）和本方经过或激活的传送门（下界传送门的两端与末地传送门，附距离）。猎人另可在罗盘条上看到追踪目标的方向，以其头像标出，与指南针一样不显示名字与距离；追踪指南针放在背包任意位置即可，无须拿在手上或放在快捷栏。「静默」生效、目标位于其他维度或当前没有可追踪的逃亡者时，由提示条说明。限时任务期间，提示条显示任务内容；下一张外卡最后 10 秒、猎人准备阶段被限制时，提示条变为警示样式。 |
| ![观察队友](screenshot/2.0/spectate.webp) | **复活等待**：横幅从一条品红线展开，中间显示倒计时与剩余生命，底边引线从两端烧向中间；镜头跟随存活队友，没有队友时自由观察。 |
| ![复活](screenshot/2.0/zh/revive.webp) | **复活**：青柠色斜块从中间展开写出「已复活」，两侧箭头上升，随后横幅折起。生命用尽时「已出局」盖章落下，4 秒后收到罗盘条下方，保留至本局结束。 |

**交战条**：加入交战时，画面上部滑入品红色的交战卡揭示条；交战期间，罗盘条下方显示卡名、双方头像（猎人红框、逃亡者蓝框、自己白框）与距交战结束的倒计时，下方引线随时间缩短，每次交手重新充满，双方在触发距离内互相看见期间保持充满。交战结束时，此处短暂显示结束原因。

右上角是击杀播报（攻击者名放在阵营色斜块上，被击败者名被划去）与积分票根；左侧状态卡写明双方目标（按 **H** 显示或隐藏）。对局中队友以本方颜色显示轮廓，隔着方块亦可看见；处于「你是谁？」交战中的队友不显示轮廓。击败对手时，击杀者的世界画面像闪电劈下一样连闪两次白光并留下青柠色余光，同时推近、震动、四周压暗，HUD 不受影响；在「显示」页关闭「闪光效果」后不再闪白与变色。

## 积分商城

按 **B** 打开。积分在对局中获得、随对局清零；同一件商品单击后 3 秒内再次单击即购买。每件商品每局有购买上限，其中两件对全队生效的商品每队每局限购 1 次。逃亡者的商品用于脱身与保命，猎人的商品用于定位与追击。商城不出售武器与护甲，购买的末影珍珠不能合成末影之眼，通往末地的材料仍须自行获取。

![积分商城](screenshot/2.0/zh/shop.webp)

每件商品均写明适用时机。当前适用的商品（受到攻击、发光、只剩 1 条生命、有队友出局或等待复活、指南针找不到目标或目标位于其他维度等）在商城中排在最前，并标注「适用」。其中有积分足以购买的商品、且没有正在进行的引导时，快捷栏上方显示提示，写明商品名称、价格、效果与当前持有的积分，持续 8 秒：长按 **B** 直接购买，短按 **B** 打开商城并选中该商品。猎人等待复活时，「立即复活」以同样方式显示在等待复活横幅下方。在「显示」页关闭「商店提示」后不再提示。

| 获得积分 | 积分 |
| --- | --- |
| 击杀逃亡者 / 击杀猎人 | 5 / 3 |
| 逃亡者死亡（其余每名猎人） | 2 |
| 完成进度 | 1 |
| 开启补给空投 | 5 |
| 决斗获胜 / 决斗落败 | 5 / 2 |
| 逃亡者每存活 5 分钟 / 猎人每在场 5 分钟 | 2 / 2 |

同一名猎人在一局内击杀逃亡者，所得积分依次为 5、4、3，此后每次 3 分。人数较少的一方获得的积分乘以 1.5（四舍五入）。

<details>
<summary>商品列表</summary>

| 商品 | 阵营 | 价格 | 每局上限 | 效果 |
| --- | --- | --- | --- | --- |
| 假信号 | 逃亡者 | 10 | 3 | 3 分钟内，全体猎人的追踪指南针与罗盘条将使用者定位于放置处；有猎人进入其 10 格内即失效。「静默」期间不可使用。 |
| 闪光弹 | 逃亡者 | 8 | 3 | 投掷使用，落点 8 格内的猎人失明 8 秒。 |
| 隐匿 | 逃亡者 | 15 | 2 | 完全隐身 3 分钟，盔甲与手持物品一并隐藏，指南针与定位脉冲均无法找到使用者；攻击他人即现形。外卡加在使用者身上的发光与标记（如「背水一战」）对猎人同样隐藏。「暴露」生效期间及被「悬赏」期间不可使用；外卡生效时正在隐匿的使用者随即现形。 |
| 紧急撤离 | 逃亡者 | 25 | 1 | 引导 2 秒后，传送至同一维度 300 至 500 格外远离猎人的安全地面。 |
| 个人续命 | 逃亡者 | 15 | 1 | 生命有限时，使用者立即增加 1 条生命。 |
| 全队续命 | 逃亡者 | 28 | 每队 1 | 生命有限时，场上每名逃亡者各增加 1 条生命。 |
| 召回队友 | 逃亡者 | 25 | 2 | 引导 3 秒后，一名已出局的队友带 1 条生命回到使用者身边；每名逃亡者每局只能被召回 1 次。 |
| 定位脉冲 | 猎人 | 10 | 3 | 未隐匿的逃亡者全部发光 30 秒，其坐标发送给全体猎人；猎人方 3 分钟后方可再次使用。 |
| 减速药水 ×2 | 猎人 | 6 | 3 | 投掷使用，落点 4 格内的逃亡者获得缓慢 II，持续 6 秒。 |
| 追击迅捷药水 | 猎人 | 8 | 2 | 速度 III 与跳跃提升 II，持续 2 分钟。 |
| 突袭 | 猎人 | 25 | 1 | 选择一名同一维度的逃亡者，对方提前 5 秒收到预警，随后使用者传送至其约 60 格外。 |
| 立即复活 | 猎人 | 4 | 5 | 使用者或等待最久的队友立即复活，并获得速度 II 与力量 I 各 20 秒。 |
| 跨维度追踪器 | 猎人 | 15 | 每队 1 | 本局剩余时间内对全体猎人生效：目标逃亡者位于其他维度时，指南针指向其离开的位置（通常为所经过的传送门）。 |
| 指定外卡 | 双方 | 20 | 1 | 没有局势卡或决斗进行时，从本局可抽取的局势卡中任选一张，立即触发；交战卡不在可选之列。 |
| 末影珍珠 ×4 | 双方 | 6 | 2 | 购买的末影珍珠不能合成末影之眼。 |
| 金苹果 ×2 | 双方 | 8 | 3 | |
| 空投信号弹 | 双方 | 15 | 1 | 在使用者附近呼叫一只补给空投，全体玩家提前 20 秒得知落点；箱内不含烈焰棒、末影珍珠与黑曜石。 |

</details>

专属道具右键使用，闪光弹与减速药水为投掷使用。道具只在购买它的那一局有效；下一局开始时，上一局购买的全部物品（含末影珍珠与金苹果）自动删除。引导（紧急撤离、召回队友）期间受到伤害即中断，道具保留。持续中的效果在 HUD 左侧以计时条显示（隐匿、假信号、定位脉冲的发光与冷却、追击迅捷药水、被减速）；引导与突袭倒计时在屏幕中央显示进度条；被突袭的逃亡者在屏幕中央收到预警；被闪光弹击中的猎人屏幕闪白（关闭「闪光效果」后改为灰色）。

价格与分类可在 `config/hunterwildcard.json` 中调整：`shopPrices` 记录每件商品的价格（删除某一项即恢复默认价格），`shopCategories` 可关闭整个分类（gadget、life、potion、supply、wildcard）。修改后在对局开始前执行 `/hw config reload` 生效。结算页的「本局购买」一栏列出每名玩家本局购买的商品。

## 决斗

猎人与逃亡者僵持太久时（见下文「僵持决斗」），二人换上同一套装备（全套铁甲、铁剑、盾、弓与 16 支箭、8 块牛排），被送进悬浮擂台单挑：

- 5 秒倒计时，两人各站一侧出生台；随后最多交战 90 秒，超时为平局。
- 擂台地面逐圈塌落，掉下去即判负。
- 败者失去 1 条生命但保留背包，从决斗前站的位置复活；逃亡者获胜时增加 1 条生命。离开擂台时两人取回原有物品。
- 其他玩家按 **V** 进看台观战，再按一次返回。

| 倒计时 | 交战 |
| --- | --- |
| ![决斗倒计时](screenshot/2.0/duel-countdown.webp) | ![决斗交战](screenshot/2.0/duel-fight.webp) |

## 防止拖延

- **僵持决斗**：最近的猎人与逃亡者在主世界或下界相距 200 格以内、连续 180 秒互不造成伤害时（例如逃亡者乘船绕圈），二人进入决斗；结束前 30 秒双方收到提醒。双方交手、相距超过 200 格或有人进入末地时重新计时；有局势卡正在揭晓或生效时，决斗推迟到其结束后。
- **收束阶段**：对局进行 45 分钟后进入收束阶段，持续至本局结束：逃亡者击杀的烈焰人必定掉落烈焰棒、末影人必定掉落末影珍珠，猎人的追踪指南针每秒刷新，外卡间隔减半。

秒数、距离与分钟数可在 `config/hunterwildcard.json` 中调整（`stalemateDuelSeconds`、`stalemateDuelBlocks`、`lateGameMinutes`），秒数或分钟数设为 0 即关闭该项。

## 死亡掉落与掉线

- **死亡掉落**：规则页可为双方分别设置「掉落」「部分」「保留」，默认为「掉落」。选择「部分」时，从有物品的格子（含盔甲栏与副手）中随机选取一半掉落，其余物品复活后仍在身上；逃亡者的烈焰棒、烈焰粉、末影珍珠与末影之眼始终保留，猎人的追踪指南针不会掉落。
- **掉线保留席位**：参战玩家断开连接后，席位保留 5 分钟，阵营、剩余生命、复活等待与死亡时保留的物品均不变，期间重新连接即回到原阵营继续对局。保留期间，一方成员全部离线不判负；超过保留时间仍未重新连接的，移出所在阵营。逃亡者在受到猎人攻击后 15 秒内断开连接的，按死亡处理，击杀记给该猎人。保留期间，控制台对局页列出该玩家及剩余保留时间，同阵营玩家的状态卡显示倒计时；断开连接、重新连接与席位释放时，右上角均有提示。

掉落比例、始终保留的物品与保留时间可在 `config/hunterwildcard.json` 中调整（`deathDropPartialPercent`、`runnerDeathKeepItems`、`hunterDeathKeepItems`、`reconnectGraceSeconds`），保留时间设为 0 即不保留席位。

## 外卡

2.0 共 22 张外卡，分两套：

- **局势卡**（12 张）：按外卡节奏每隔几分钟抽一张，对全体玩家生效。「地动山摇」「后室」为大事件：抽中概率较低，每局最多一次，有人在末地时不会抽出。每张局势卡在一轮中只抽出一次，所有可抽的局势卡都抽过后开始新一轮。
- **交战卡**（10 张）：猎人与逃亡者在触发距离内互相看见（默认 24 格），或一方在任意距离对另一方造成伤害时，当场抽一张，只对这场交战的玩家生效。是否互相看见每秒检查一次，方块遮挡视线或带有隐身效果时不算看见。开始时距当事人 32 格以内的参赛者一起加入，之后在触发距离内与对方成员互相看见或交手的玩家中途加入；双方连续 20 秒既没有互相造成伤害、也没有在触发距离内互相看见，或相距超过 64 格、一方没有在场玩家、交战满 90 秒时结束，此后 90 秒内不开始新的交战。僵持决斗揭示或进行期间不开始交战，决斗开始时正在进行的交战随即结束。成员离开交战或交战结束时，交战卡发的物品收回、效果清除。同一张交战卡不会连续抽出。规则页的「交战卡」开关默认开启，关闭后只抽局势卡；开关上的箭头可调整触发距离，不得超过加入交战的距离（默认 32 格）。

规则页的「按局势抽卡」默认开启。逃亡者剩余生命不足一半或 3 分钟内有逃亡者阵亡时，视为逃亡者落后；5 分钟内无逃亡者阵亡且双方相距 500 格以上，或有逃亡者进入末地时，视为猎人落后。只有一方落后时，利于该方的外卡抽中权重乘 3，利于另一方的乘 0.25，两套牌都按此计算。本局已抽出的局势卡中，利于某一方的比利于另一方的多 2 张时，该方局势卡的权重乘 0.25，直至双方张数持平。

外卡发放的空降信标、指路之眼与跳伞均为模组专用物品，物品说明写明效果，外卡结束时收回。

| 地动山摇 | 后室 | 补给空投 |
| --- | --- | --- |
| ![地动山摇](screenshot/2.0/world-tilt.webp) | ![后室](screenshot/2.0/backrooms.webp) | ![补给空投](screenshot/2.0/supply-drop.webp) |

<details>
<summary>全部 22 张外卡</summary>

| 牌组 | 外卡 | 倾向 | 效果 |
| --- | --- | --- | --- |
| 局势卡 | 补给空投 | 中立 | 补给箱落在双方之间，金色发光、隔墙可见，HUD 显示箱内高价值物资；物资以通关物品（烈焰棒、末影珍珠、黑曜石、打火石）与装备为主。落地前 20 秒的预告期间，空投所在维度的每名玩家获得一个跳伞，使用后传送到落点上方 30 格并缓降 |
| 局势卡 | 空降 | 利猎人 | 最近的逃亡者在 200 格外时，猎人每 45 秒获得一枚空降信标，使用后 3 秒落在该逃亡者 40～70 格处；落点提前标在罗盘条上，该逃亡者收到预警；猎人与收到预警的逃亡者在外卡卡片下方看到降落倒计时 |
| 局势卡 | 路标 | 中立 | 每人获得一枚指路之眼：逃亡者传送到路线上下一处结构（下界要塞、堡垒遗迹或要塞）64 格内，猎人落在逃亡者目标结构 100～150 格外 |
| 局势卡 | 限时任务 | 利逃亡者 | 只在「击败末影龙」的对局中抽出。每名逃亡者按通关进度领到一项 180 秒的任务：完成获得 1 条生命与 30 秒速度 V；未完成则发光 60 秒，猎人空降到其附近 |
| 局势卡 | 丰收 | 利逃亡者 | 烈焰人掉落 2～4 根烈焰棒，末影人掉落 2 颗末影珍珠，猪灵交易有一半概率给出 4～8 颗末影珍珠；挖矿石时相连的同种矿石一并破坏（斜向相连亦计入，最多 64 块），铁、金、铜矿直接掉落锭，每块消耗工具耐久 |
| 局势卡 | 橡皮筋 | 利猎人 | 猎人离最近的逃亡者越远速度越高：100、300、800 格以上分别为速度 III、VI、X；有猎人进入 32 格内时，逃亡者获得速度 V |
| 局势卡 | 暴露 | 利猎人 | 开始时与此后每 30 秒扫描一次逃亡者的真实位置（不受假信号影响），以蓝色空心菱形与名字标在猎人的罗盘条上，保留到下一次扫描；被扫描的逃亡者屏幕四角闪现品红色括号，罗盘条标出自己被标记的位置 |
| 局势卡 | 会师 | 中立 | 5 秒后逃亡者传送到路线进度最快的队友身边，猎人传送到距逃亡者最近的队友身边；集合点提前以青柠色方块标在本方罗盘条上。在场不足 2 人的一方不传送 |
| 局势卡 | 悬赏 | 中立 | 随机一名逃亡者被悬赏 120 秒，其实时位置以品红框头像标在其他所有玩家的罗盘条上，本人屏幕四周显示品红色边框；存活到悬赏结束获得 1 条额外生命，期间阵亡则外卡立即结束 |
| 局势卡 | 静默 | 利逃亡者 | 猎人的追踪指南针不再指向逃亡者，罗盘条不显示追踪目标并出现噪点，猎人不能选择追踪目标，指南针也不指向逃亡者放置的假信号，期间也不可放置假信号（道具保留）；外卡结束后立即恢复 |
| 局势卡 | 地动山摇 | 中立 | 30 秒后重力转向随机水平方向，视角与操作随之翻转；外卡卡片下方显示倒计时（大事件） |
| 局势卡 | 后室 | 中立 | 全员掉进黄色迷宫，踩中假地板回到主世界；每 20 秒双方位置暴露 5 秒，外卡卡片下方显示倒计时（大事件） |
| 交战卡 | 风弹乱斗 | 中立 | 交战成员定期获得风弹，爆炸更强 |
| 交战卡 | 你是谁？ | 利逃亡者 | 交战成员显示为默认皮肤、隐藏名牌，名字统一显示为「玩家」 |
| 交战卡 | 潜行隐身 | 利逃亡者 | 潜行时隐身且无敌，可照常潜行移动，但不能攻击，每次最多 5 秒，之后冷却 15 秒；外卡卡片下方显示隐身与冷却时间 |
| 交战卡 | 掉落物炸弹 | 中立 | 主动丢出的物品 2 秒后爆炸，威力与苦力怕相当，只伤及玩家与生物，不破坏方块 |
| 交战卡 | 临时装备 | 中立 | 低于钻石的盔甲换为临时钻石盔甲，并获得一把锋利 III 钻石剑；离开交战时归还原装备 |
| 交战卡 | 背水一战 | 中立 | 被敌方玩家打到 4 颗心及以下后，近战攻击敌方玩家与其他生物的伤害提高至 2 倍（可配置，末影龙除外），同时持续发光；外卡卡片下方显示「伤害提高」标记 |
| 交战卡 | 移形换影 | 利逃亡者 | 受到伤害时闪避该次伤害，并传送到 6～16 格外的安全位置；每人 3 次，每 20 秒恢复 1 次；外卡卡片下方显示剩余次数与恢复倒计时 |
| 交战卡 | 武器过热 | 中立 | 连续攻击玩家积累热量，满后须冷却；外卡卡片下方显示热度 |
| 交战卡 | 不屈 | 中立 | 双方分别计算在场成员的生命值总和，落后 4 点及以上的一方获得抗性提升 II 与力量 II，追平后移除；交战条下方显示提示 |
| 交战卡 | 脱身 | 利逃亡者 | 交战中的逃亡者各获得 2 枚临时末影珍珠，中途加入的同样获得，交战结束后收回 |

</details>

## 安装

客户端和服务端安装同一份模组与对应版本的 [Fabric API](https://modrinth.com/mod/fabric-api)，建议 Fabric Loader `0.19.3` 或更新版本。

| Minecraft | Java | 模组版本 |
| --- | --- | --- |
| 26.1 / 26.1.1 / 26.1.2 / 26.2 | 25+ | 2.0（即将发布；当前发布版为 1.4.6） |
| 1.21.1–1.21.11 | 21+ | 1.4.6（旧版界面与 28 张外卡） |

从 [Modrinth](https://modrinth.com/mod/manhunt-wildcard/versions) 或 [GitHub Releases](https://github.com/xiaoming6680/MC-Manhunt-Wildcard/releases) 下载与游戏版本对应的文件，两端须为同一版本。源码构建见[构建文档](docs/BUILDING.md)。

## 按键与命令

| 按键 | 作用 |
| --- | --- |
| **M** | 控制台 |
| **B** | 积分商城 |
| **V** | 观战决斗 / 返回 |
| **H** | 显示或隐藏状态卡 |
| **Z / X** | 等待复活时切换观察的队友 |

按键均可在「控制」设置中修改。服务器规则保存在 `config/hunterwildcard.json`，本机显示偏好保存在 `config/hunterwildcard-ui.json`。

<details>
<summary>命令</summary>

| 命令 | 说明 |
| --- | --- |
| `/hw join hunter` / `/hw join runner` | 加入猎人 / 逃亡者 |
| `/hw leave` | 离开阵营 |
| `/hw status` | 查看对局状态 |
| `/hw wildcard list` | 查看外卡启用状态 |
| `/hw lobby open` / `/hw lobby cancel` | 发起 / 取消开局大厅（管理员） |
| `/hw start` / `/hw stop` | 跳过大厅直接开始（以执行者所在位置为起点，从服务器控制台执行时以世界出生点为起点） / 停止对局（管理员） |
| `/hw wildcard roll` / `/hw wildcard stop` | 立即抽卡 / 停止当前外卡（管理员） |
| `/hw wildcard test <id>` | 测试指定外卡（管理员） |
| `/hw config reload` / `/hw config save` | 重新加载 / 保存配置（管理员） |
| `/hw debug true` / `/hw debug false` | 开启 / 关闭调试页（管理员）：测试外卡，并在本机预览画面效果、界面提示、世界特效与音效 |

</details>

## 灵感与许可

玩法结合 Minecraft Manhunt 与 APEX Legends 外卡活动的临时规则变化。

[MIT License](LICENSE)
