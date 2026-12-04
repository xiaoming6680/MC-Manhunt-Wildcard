# Manhunt Wildcard

English · [简体中文](README.zh-CN.md) · [Modrinth](https://modrinth.com/mod/manhunt-wildcard) · [Changelog](CHANGELOG.md)

**Hunt, escape, and adapt to random rules that change the chase.**

Minecraft `26.1–26.2` (2.0) · `1.21.1–1.21.11` (1.4.6) · Fabric · 30 wildcards · Points shop · English / Chinese

![Manhunt Wildcard](brand/logo.png)

Hunters chase, runners run, and every few minutes a wildcard rewrites the rules mid-round: Speed X for everyone, gravity turned sideways, the whole server dropped into the Backrooms, or two random players pulled into an arena for a one-on-one.

[Getting started](#getting-started) · [Console](#console) · [In-game HUD](#in-game-hud) · [Points shop](#points-shop) · [Duel](#duel) · [Wildcards](#wildcards) · [Installation](#installation) · [Keys and commands](#keys-and-commands)

![In-game HUD](screenshot/2.0/en/hud.webp)

## Getting started

1. An operator presses **M** to open the console and clicks **Open lobby**. The lobby pops up for everyone in the world.
2. Step by step, everyone picks the red hunters or the blue runners and votes on the format, the wildcards to ban for this round and a few key settings. The host, the operator who opened the lobby, decides each step.
3. Once everyone is ready, the host clicks **Start round**, and the round begins after a short countdown. Every participant is teleported to where the host stands and their items are cleared; during the preparation, hunters stay inside one fence around that spot. Hunters track runners with a compass; runners win by completing the round's goal.

Players without a side spectate. While waiting to respawn you watch a living teammate; press **Z / X** to switch.

The first time you enter a world with the mod, a short opening animation plays, followed by a five-step tutorial you play rather than read: pick a side, catch a runner (or escape a hunter), draw a wildcard, press the three keys, and see how a round starts. **Esc** skips it at any time; **Replay tutorial** on the Display page shows it again.

## Console

Press **M**. The left navigation switches between five pages and **Tab** moves to the next one; everyone can look, operators can change things.

### Match

A face-off board: hunters on the left, runners on the right, one row per member with their state and lives. The large clock shows the current phase, with a ruler under it that fills as time passes.

![Match page](screenshot/2.0/en/console-match.webp)

### Rules

Each side's column first states in large type how that side wins, then lists lives, respawns and death drops; the wildcard pace can be Relaxed, Standard, Intense, Off or Custom. Changes stay a draft until **Apply**, and operators editing at the same time do not overwrite each other.

![Rules page](screenshot/2.0/en/console-rules.webp)

| Preset | Runners' goal | Lives and wildcards |
| --- | --- | --- |
| Classic | Defeat the Ender Dragon | Runners 1 life, hunters respawn without limit; no wildcards, no shop |
| Dragon Run | Defeat the Ender Dragon | Runners 3 lives; Standard pace |
| Survival | Survive 15 minutes | Runners 3 lives; world border radius 500 blocks |
| Collection | Collect 16 diamonds | Runners 3 lives |

### Wildcards

A deck: click a card to flip it on or off. The lean bar above shows how the deck leans (hunter, neutral, runner), cards can be filtered by category or lean, and hovering a card opens an enlarged copy right beside it with the full description.

![Wildcards page](screenshot/2.0/en/console-wild.webp)

### Display and result

The Display page only affects your own client: HUD scale, background opacity, screen margin, kill feedback time, and switches for interface motion, flash effects, the status card, the teammate outline and the mod's title screen, with a live preview. After a round the Result page plays back a timeline of wildcards, kills and eliminations, with the round's best player on the left.

| Display | Result |
| --- | --- |
| ![Display page](screenshot/2.0/en/console-display.webp) | ![Result page](screenshot/2.0/en/console-result.webp) |

## In-game HUD

| | |
| --- | --- |
| ![Wildcard reveal](screenshot/2.0/en/reveal.webp) | **Wildcard reveal**: the card drops in and flips over to show its name, lean and effect, then shrinks to the top left with the time left. |
| ![Rail and chips](screenshot/2.0/en/rail.webp) | **Compass rail**: marks supply drops, airdrop landing spots and the reach-location goal, as well as your teammates (face and distance) and the portals your side went through or opened (both ends of a nether portal and end portals, with their distance). Hunters also see the tracked runner's direction on it, marked by the runner's face; like the compass itself, it shows no name or distance. The tracking compass may be anywhere in the inventory; it need not be held or kept in the hotbar. While the runner is in another dimension or no runner can be tracked, the hint chip says so. During Deadline the hint chip shows the task; in the last 10 seconds before a wildcard, or while hunters are held during preparation, the hint chip turns into an alert. |
| ![Space Shift](screenshot/2.0/en/swap.webp) | **Swap**: the moment Space Shift swaps everyone, a lightning-like white flash hides the cut; the new spot then shows through, pulled toward the centre with streaks and colour fringes, while two rings sweep out to the corners and the view shakes. It is over in about half a second, and the HUD stays sharp throughout. |
| ![Spectating a teammate](screenshot/2.0/spectate.webp) | **Waiting to respawn**: the band opens from a magenta line, shows the countdown and lives left, and a fuse along its bottom burns in from both ends; the camera follows a living teammate, or flies free when nobody is left. |
| ![Respawn](screenshot/2.0/en/revive.webp) | **Respawn**: a lime slab opens from the middle with "Respawned", chevrons rise at both sides, then the band folds away. When the last life is gone, "ELIMINATED" is stamped in; after 4 seconds it moves up under the compass rail and stays there until the round ends. |

The kill feed and point tickets appear at the top right (the attacker's name on a team-colored slab, the victim's struck through); the status card on the left states both sides' goals (**H** shows or hides it). During a round, teammates show an outline in their side's colour, also through blocks; it is not shown while Who Are You? is active. Killing an opponent strikes the killer's view like lightning: it flashes white twice and leaves a lime afterglow, while the view pushes in, shakes and darkens at the edges; the HUD is not affected. With "Flash effects" turned off on the Display page, the white and the lime are left out.

## Points shop

Press **B**. Points are earned during a round and reset with it; click an item, then click it again within 3 seconds to buy. Each item has a per-round limit, and the two items that help the whole side are sold once per side. Runners' items help them get away or stay in the round, hunters' items help them find and reach the runners. The shop sells no weapons or armor, and bought ender pearls make no Eye of Ender, so the way to the End still has to be found.

![Points shop](screenshot/2.0/en/shop.webp)

Every item says when it helps. The items that fit the player's situation right now (being hit, glowing, on the last life, a teammate out or waiting to respawn, the compass finding no one or pointing into another dimension) come first in the shop, marked "Fits". When one of them is affordable and no channel is running, a hint with its name, price and when it helps shows above the hotbar for 8 seconds: hold **B** to buy it on the spot, or tap **B** to open the shop with it selected. While a hunter waits to respawn, Instant Respawn is offered the same way under the respawn band. "Shop hints" on the Display page turns the hints off.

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
| Decoy Signal | Runners | 10 | 3 | For 3 minutes every hunter's compass and compass rail place the user where it was put down; it ends once a hunter comes within 10 blocks of it. |
| Flashbang | Runners | 8 | 3 | Thrown; hunters within 8 blocks of where it lands are blinded for 8 seconds. |
| Cloak | Runners | 15 | 2 | Invisible for 3 minutes, armor and held items included; no compass or Locator Pulse finds the user. Attacking anyone ends it. |
| Emergency Evac | Runners | 25 | 1 | After 2 seconds of channelling, lands the user on safe ground 300 to 500 blocks away in the same dimension, away from the hunters. |
| Extra Life | Runners | 15 | 1 | With limited lives, the user's lives go up by 1 at once. |
| Team Life | Runners | 28 | 1 per side | With limited lives, every runner still in the field gains 1 life. |
| Recall | Runners | 25 | 2 | After 3 seconds of channelling, a teammate who is out comes back next to the user with 1 life; each runner can be recalled once per round. |
| Locator Pulse | Hunters | 10 | 3 | Every runner who is not cloaked glows for 30 seconds and every hunter gets their coordinates; the hunters' next Pulse is ready 3 minutes later. |
| Slowing Splash ×2 | Hunters | 6 | 3 | Thrown; runners within 4 blocks of where it lands get Slowness II for 6 seconds. |
| Chase Swiftness Potion | Hunters | 8 | 2 | Speed III and Jump Boost II for 2 minutes. |
| Raid | Hunters | 25 | 1 | Pick a runner in the user's dimension; they are warned 5 seconds ahead, then the user lands about 60 blocks from them. |
| Instant Respawn | Hunters | 4 | 5 | The user, or the teammate who has waited longest, respawns at once with Speed II and Strength for 20 seconds. |
| Rift Tracker | Hunters | 15 | 1 per side | For every hunter, for the rest of the round: while the tracked runner is in another dimension, the compass points to where they left (usually the portal they took). |
| Wildcard Pick | Both | 20 | 1 | While no wildcard is in play, pick one of the round's drawable wildcards from a list; it starts at once. |
| Ender pearls ×4 | Both | 6 | 2 | Bought pearls make no Eye of Ender. |
| Golden apples ×2 | Both | 8 | 3 | |
| Supply Flare | Both | 15 | 1 | Calls one supply drop near the user; every player learns where it lands 20 seconds ahead. The chest holds no blaze rods, ender pearls or obsidian. |

</details>

The shop's own items are used with right-click; the Flashbang and the Slowing Splash are thrown. They only work in the round they were bought in, and everything bought in a round, pearls and apples included, is removed when the next round starts. Damage breaks a channel (Emergency Evac, Recall), and the item is kept. Running effects show as bars on the left of the HUD (Cloak, Decoy Signal, the Pulse's glow and cooldown, Chase Swiftness, being slowed); a channel or the Raid's countdown shows as a bar in the middle; a runner targeted by a Raid sees a warning across the screen; a Flashbang whites out the screen of every hunter it hits (grey with "Flash effects" off).

Prices and categories can be changed in `config/hunterwildcard.json`: `shopPrices` lists the price of every item (delete an entry to restore its default price), and `shopCategories` switches whole categories off (gadget, life, potion, supply, wildcard). Run `/hw config reload` before a round starts to apply them. The "Purchases" column of the result page lists what each player bought in the round.

## Duel

The Duel! wildcard picks a random hunter and a random runner and takes them to a floating arena:

- A 5-second countdown with each fighter on their own start pad, then up to 90 seconds of fighting; time running out is a draw.
- The arena floor collapses ring by ring, and falling off loses the duel.
- The loser loses one life but keeps their items and respawns where they stood before the duel; the winner returns to their spot.
- Everyone else can press **V** to watch from the stands and press it again to go back.

| Countdown | Fight |
| --- | --- |
| ![Duel countdown](screenshot/2.0/duel-countdown.webp) | ![Duel fight](screenshot/2.0/duel-fight.webp) |

## Against stalling

- **Stalemate duel**: when the nearest hunter and runner stay within 200 blocks of each other in the Overworld or the Nether for 180 seconds without hurting each other (a runner circling in a boat, for example), the two go to a duel under the rules above; both are warned 30 seconds before. The count starts again when they fight, when they are more than 200 blocks apart or when someone is in the End; while a wildcard is being revealed or runs, the duel waits until it ends.
- **Late stage**: 45 minutes into a round, the round enters its late stage until it ends: blazes and endermen killed by runners always drop a blaze rod or an ender pearl, the hunters' tracking compasses update every second, and wildcards come twice as often.

The seconds, blocks and minutes can be changed in `config/hunterwildcard.json` (`stalemateDuelSeconds`, `stalemateDuelBlocks`, `lateGameMinutes`); 0 seconds or 0 minutes switches that part off.

## Death drops and disconnects

- **Death drops**: the Rules page sets Drop, Partial or Keep for each side; both start at Drop. With Partial, half of the slots holding items (armour and offhand included) drop, picked at random, and the rest stays with the player after respawning. Runners always keep blaze rods, blaze powder, ender pearls and eyes of ender, and the hunters' tracking compass never drops.
- **Held seats**: a participant who loses the connection keeps their seat for 5 minutes. Side, lives left, the respawn wait and the items kept from a death stay as they were, and reconnecting within that time puts them back on their side. While a seat is held, a side whose members are all offline does not lose; once the time runs out, the player leaves their side. A runner who disconnects within 15 seconds of a hunter's hit counts as dead, and the kill goes to that hunter. While the seat is held, the console's Match page lists the player with the time left and their teammates' status card counts it down; losing the connection, reconnecting and the release of the seat each show a card at the top right.

The share that drops, the items always kept and the grace time can be changed in `config/hunterwildcard.json` (`deathDropPartialPercent`, `runnerDeathKeepItems`, `hunterDeathKeepItems`, `reconnectGraceSeconds`); a grace time of 0 holds no seats.

## Wildcards

2.0 has 30 wildcards in four categories: combat, mobility, vision, and world & items. World Tilt, Backrooms! and Duel! are big events: they are drawn less often, at most once per round, and never while someone is in the End.

Each wildcard is drawn at most once per cycle; once every drawable wildcard has come, a new cycle starts.

**Adaptive draw** on the rules page is on by default. While the nearest hunter and runner are more than 64 blocks apart or in different dimensions, melee cards (Last Stand, Weapon Overheat, Stay Away!, Shadow Step, Sneak Freeze, Drop Bomb, Who Are You?, Wind Charge Brawl) are not drawn. Runners count as behind when their lives are below half or a runner died in the last 3 minutes; hunters count as behind when no runner died for 5 minutes and the sides are more than 500 blocks apart, or when a runner is in the End. When exactly one side is behind, cards leaning towards it weigh 3 times as much and cards leaning towards the other side a quarter. Once the wildcards drawn in the round lean towards one side 2 cards more than towards the other, that side's cards weigh a quarter until the count is level again.

| World Tilt | Backrooms! |
| --- | --- |
| ![World Tilt](screenshot/2.0/world-tilt.webp) | ![Backrooms](screenshot/2.0/backrooms.webp) |
| **Supply Drop** | **Portals** |
| ![Supply Drop](screenshot/2.0/supply-drop.webp) | ![Rift gate](screenshot/2.0/rift-gate.webp) |
| **Tiny Players** | **Stay Away!** |
| ![Tiny Players](screenshot/2.0/tiny-players.webp) | ![Stay Away](screenshot/2.0/stay-away.webp) |

<details>
<summary>All 30 wildcards</summary>

| Category | Wildcard | Lean | Effect |
| --- | --- | --- | --- |
| Combat | Last Stand | Neutral | At 4 hearts or less from an enemy player, your melee hits kill enemy players and mobs in one blow (not the Ender Dragon) and you glow; a lethal mark shows under the wildcard card |
| Combat | Weapon Overheat | Neutral | Attacking players in a row builds heat; at full heat you must cool down. Heat shows under the wildcard card |
| Combat | Stay Away! | Runner | Runners get a Sharpness 255 golden sword good for 5 one-blow kills on hunters, then a plain sword. The Sharpness works on players and mobs; the Ender Dragon takes plain golden sword damage. Holding it makes you glow, and it cannot be dropped or picked up by hunters. The kills left show under the wildcard card |
| Combat | Duel! | Neutral | A random hunter and runner fight one-on-one in the arena with the same kit (full iron armour, iron sword, shield, bow and 16 arrows, 8 steak); their own items return when they leave the arena. The loser loses a life, and a winning runner gains one (big event) |
| Combat | Loaner Gear | Neutral | Armour below diamond is swapped for temporary diamond armour, and everyone gets a Sharpness III diamond sword; the original gear returns when the card ends or the player leaves |
| Combat | Underdog | Neutral | On each side, the player with the most deaths gets double max health plus Resistance II, Strength II and Speed II until the card ends |
| Mobility | Flash | Runner | Everyone gets Speed X |
| Mobility | Shadow Step | Runner | Dodges a hit and blinks to a safe spot 6–16 blocks away; 3 dodges each, one back every 20 seconds. Dodges left and the time to the next one show under the wildcard card |
| Mobility | Space Shift | Hunter | At intervals, everyone in a dimension swaps to another player's position, always onto safe ground. The time to the next swap shows under the wildcard card |
| Mobility | Portals | Hunter | Hunters and runners are paired first; a single-use rift gate near each leads to the other |
| Mobility | Pearl Frenzy | Runner | A temporary Ender Pearl every 20 seconds, up to 8, with possible side effects; unused grants are taken back at the end, your own pearls stay |
| Mobility | Wind Charge Brawl | Neutral | Wind Charges at intervals, with stronger blasts |
| Mobility | Hunger Chase | Runner | Eating any food grants Speed X for 15 seconds |
| Mobility | Rubber Band | Hunter | The farther hunters are from the nearest runner, the faster they run: Speed III, VI and X from 100, 300 and 800 blocks; runners get Speed V when a hunter comes within 32 blocks |
| Mobility | Airdrop | Hunter | While the nearest runner is more than 200 blocks away, hunters get an Airdrop Beacon every 45 seconds; 3 seconds after use it lands them 40–70 blocks from that runner. The landing spot shows on the compass rail in advance, and the runner is warned. The hunter and the warned runners see the time to landing under the wildcard card |
| Vision | Still Glow | Hunter | Standing still for over 1 second makes you glow until 5 seconds after you move; every second a runner stands still gives all hunters 2 more seconds of Speed V, up to 30 seconds |
| Vision | Sneak Freeze | Runner | Sneaking makes you invisible and invulnerable but unable to move; up to 5 seconds, then a 15-second cooldown. The freeze and the cooldown show under the wildcard card |
| Vision | Hunter Radar | Hunter | Runners glow; a runner a hunter comes within 64 blocks of is warned and gets Speed II. Hunter compasses update every second and, while the runner is in another dimension, point to where the runner left the hunter's dimension |
| Vision | Who Are You? | Runner | Everyone shows the default skin, no name tag, and the name "Player" |
| Vision | Tiny Players | Neutral | Everyone shrinks to about one block tall |
| Vision | World Tilt | Neutral | After 30 seconds gravity turns sideways; view and controls turn with it. The countdown shows under the wildcard card (big event) |
| World & items | Supply Drop | Neutral | A chest lands between the sides, glows gold through walls, and the HUD lists its best items; the loot leans towards speedrun items (Blaze Rods, Ender Pearls, Obsidian, Flint and Steel) and gear. During the 20-second warning, every player in the drop's dimension gets a Parachute that moves them 30 blocks above the drop with Slow Falling |
| World & items | Drop Bomb | Neutral | Items you throw explode after 2 seconds with the force of a creeper, hurting players and mobs but no blocks |
| World & items | Chain Mining | Runner | Mining an ore breaks its whole connected vein (up to 64 blocks), iron, gold and copper dropping as ingots; other blocks also break the harvestable 3×3×3 ahead. Each block wears the tool |
| World & items | Block Decay | Hunter | Newly placed blocks vanish after 5 seconds |
| World & items | Backrooms! | Neutral | Everyone drops into a yellow maze; a false floor takes you back to the Overworld. Every 20 seconds both sides are revealed for 5 seconds, with a countdown under the wildcard card (big event) |
| World & items | Signpost | Neutral | Everyone gets a Guiding Eye: runners travel to within 64 blocks of the next structure on their route (Nether Fortress, Bastion Remnant or Stronghold), hunters land 100–150 blocks from a runner's target structure |
| World & items | Safety Net | Runner | Deaths not caused by an opponent (falls, lava, drowning and the like) do not count: the player returns to where they stood about 5 seconds earlier with 5 seconds of Resistance V. Kills by opponents count as usual |
| World & items | Deadline | Neutral | Drawn only in Defeat the Ender Dragon rounds. Each runner gets a 180-second task fitting their progress: finishing it grants a life and 30 seconds of Speed V; failing it makes the runner glow for 60 seconds and drops the hunters nearby |
| World & items | Harvest | Runner | Blazes drop 2–4 Blaze Rods, endermen 2 Ender Pearls, piglins barter 4–8 Ender Pearls half the time, and ores drop 3 times their loot |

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

Minecraft `26.1–26.2`（2.0）· `1.21.1–1.21.11`（1.4.6）· Fabric · 30 张外卡 · 积分商城 · 中英双语

![Manhunt Wildcard](brand/logo.png)

猎人追，逃亡者跑；每隔几分钟抽一张外卡，规则在对局中途突然改变：全员速度 X、重力转向侧面、所有人掉进后室，或者随机两人被拉进擂台单挑。

[三步开局](#三步开局) · [控制台](#控制台) · [游戏内-hud](#游戏内-hud) · [积分商城](#积分商城) · [决斗](#决斗) · [外卡](#外卡) · [安装](#安装) · [按键与命令](#按键与命令)

![游戏内 HUD](screenshot/2.0/zh/hud.webp)

## 三步开局

1. 管理员按 **M** 打开控制台，点 **发起开局**，世界里所有人同时弹出开局大厅。
2. 大家一步步选红色猎人或蓝色逃亡者，再对赛制、本局禁用的外卡和几项关键参数投票，每一步由房主（发起开局的管理员）拍板。
3. 全员就绪后房主点 **开始对局**，倒计时结束就开局。开局时所有参赛者传送到房主所在位置，物品清空；准备阶段猎人须留在以该位置为中心的围栏内。猎人用指南针追踪逃亡者，逃亡者完成本局目标即获胜。

没有加入阵营的玩家自动旁观。死亡后等待复活期间自动观察存活队友，按 **Z / X** 切换。

## 控制台

按 **M** 打开。左侧导航切换五个页面，**Tab** 切到下一页；普通玩家可以查看，管理员可以修改。

### 对局

对阵台：猎人在左、逃亡者在右，每一行是一名成员的状态与剩余生命。上方大字是当前阶段的计时，下面的刻度尺随时间推进。

![对局页](screenshot/2.0/zh/console-match.webp)

### 规则

赛制编排台：每一栏先用大字写出这一方怎样获胜，下面才是生命、复活、死亡掉落等调整项；外卡节奏可选舒缓、标准、密集、关闭或自定义。修改先存为草稿，点 **应用** 才生效；多名管理员同时修改时不会互相覆盖。

![规则页](screenshot/2.0/zh/console-rules.webp)

| 赛制 | 逃亡者目标 | 生命与外卡 |
| --- | --- | --- |
| 经典玩法 | 击败末影龙 | 逃亡者 1 条命，猎人无限复活；不抽外卡、关闭商城 |
| 经典追龙 | 击败末影龙 | 逃亡者 3 条命；外卡节奏为标准 |
| 限时生存 | 存活 15 分钟 | 逃亡者 3 条命；世界边界半径 500 格 |
| 收集竞赛 | 收集 16 颗钻石 | 逃亡者 3 条命 |

### 外卡

卡组：点卡牌翻面即开关。上方倾向条按「利猎人 / 中立 / 利逃亡者」显示整副牌的偏向，可按分类或倾向筛选；鼠标悬停时，放大的牌面贴在该卡旁边，写明完整说明。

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
| ![罗盘条与提示条](screenshot/2.0/zh/rail.webp) | **罗盘条**：标出补给空投、空降落点与「到达指定地点」的目标点，以及本方队友（头像与距离）和本方经过或激活的传送门（下界传送门的两端与末地传送门，附距离）。猎人另可在罗盘条上看到追踪目标的方向，以其头像标出，与指南针一样不显示名字与距离；追踪指南针放在背包任意位置即可，无须拿在手上或放在快捷栏。目标位于其他维度或当前没有可追踪的逃亡者时，由提示条说明。限时任务期间，提示条显示任务内容；下一张外卡最后 10 秒、猎人准备阶段被限制时，提示条变为警示样式。 |
| ![空间波动](screenshot/2.0/zh/swap.webp) | **换位**：「空间波动」交换位置的瞬间，画面像被闪电劈中一样闪白，遮住传送的切换；随后新位置显现，画面向中心收拢并带着残影与色边，两圈波纹从中心扫向四角，同时震动，约半秒后恢复。HUD 始终保持清晰。 |
| ![观察队友](screenshot/2.0/spectate.webp) | **复活等待**：横幅从一条品红线展开，中间显示倒计时与剩余生命，底边引线从两端烧向中间；镜头跟随存活队友，没有队友时自由观察。 |
| ![复活](screenshot/2.0/zh/revive.webp) | **复活**：青柠色斜块从中间展开写出「已复活」，两侧箭头上升，随后横幅折起。生命用尽时「已出局」盖章落下，4 秒后收到罗盘条下方，保留至本局结束。 |

右上角是击杀播报（攻击者名放在阵营色斜块上，被击败者名被划去）与积分票根；左侧状态卡写明双方目标（按 **H** 显示或隐藏）。对局中队友以本方颜色显示轮廓，隔着方块亦可看见；「你是谁？」生效期间不显示。击败对手时，击杀者的世界画面像闪电劈下一样连闪两次白光并留下青柠色余光，同时推近、震动、四周压暗，HUD 不受影响；在「显示」页关闭「闪光效果」后不再闪白与变色。

## 积分商城

按 **B** 打开。积分在对局中获得、随对局清零；同一件商品单击后 3 秒内再次单击即购买。每件商品每局有购买上限，其中两件对全队生效的商品每队每局限购 1 次。逃亡者的商品用于脱身与保命，猎人的商品用于定位与追击。商城不出售武器与护甲，购买的末影珍珠不能合成末影之眼，通往末地的材料仍须自行获取。

![积分商城](screenshot/2.0/zh/shop.webp)

每件商品均写明适用时机。当前适用的商品（受到攻击、发光、只剩 1 条命、有队友出局或等待复活、指南针找不到目标或目标位于其他维度等）在商城中排在最前，并标注「适用」。其中有积分足以购买的商品、且没有正在进行的引导时，快捷栏上方显示提示，写明商品名称、价格与适用时机，持续 8 秒：长按 **B** 直接购买，短按 **B** 打开商城并选中该商品。猎人等待复活时，「立即复活」以同样方式显示在等待复活横幅下方。在「显示」页关闭「商店提示」后不再提示。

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
| 假信号 | 逃亡者 | 10 | 3 | 3 分钟内，全体猎人的追踪指南针与罗盘条将使用者定位于放置处；有猎人进入其 10 格内即失效。 |
| 闪光弹 | 逃亡者 | 8 | 3 | 投掷使用，落点 8 格内的猎人失明 8 秒。 |
| 隐匿 | 逃亡者 | 15 | 2 | 完全隐身 3 分钟，盔甲与手持物品一并隐藏，指南针与定位脉冲均无法找到使用者；攻击他人即现形。 |
| 紧急撤离 | 逃亡者 | 25 | 1 | 引导 2 秒后，传送至同一维度 300 至 500 格外远离猎人的安全地面。 |
| 个人续命 | 逃亡者 | 15 | 1 | 命数有限时，使用者的命数立即加 1。 |
| 全队续命 | 逃亡者 | 28 | 每队 1 | 命数有限时，场上每名逃亡者的命数各加 1。 |
| 召回队友 | 逃亡者 | 25 | 2 | 引导 3 秒后，一名已出局的队友带 1 条命回到使用者身边；每名逃亡者每局只能被召回 1 次。 |
| 定位脉冲 | 猎人 | 10 | 3 | 未隐匿的逃亡者全部发光 30 秒，其坐标发送给全体猎人；猎人方 3 分钟后方可再次使用。 |
| 减速药水 ×2 | 猎人 | 6 | 3 | 投掷使用，落点 4 格内的逃亡者获得缓慢 II，持续 6 秒。 |
| 追击迅捷药水 | 猎人 | 8 | 2 | 速度 III 与跳跃提升 II，持续 2 分钟。 |
| 突袭 | 猎人 | 25 | 1 | 选择一名同一维度的逃亡者，对方提前 5 秒收到预警，随后使用者传送至其约 60 格外。 |
| 立即复活 | 猎人 | 4 | 5 | 使用者或等待最久的队友立即复活，并获得速度 II 与力量 I 各 20 秒。 |
| 跨维度追踪器 | 猎人 | 15 | 每队 1 | 本局剩余时间内对全体猎人生效：目标逃亡者位于其他维度时，指南针指向其离开的位置（通常为所经过的传送门）。 |
| 指定外卡 | 双方 | 20 | 1 | 没有外卡生效时，从本局可抽取的外卡中任选一张，立即触发。 |
| 末影珍珠 ×4 | 双方 | 6 | 2 | 购买的末影珍珠不能合成末影之眼。 |
| 金苹果 ×2 | 双方 | 8 | 3 | |
| 空投信号弹 | 双方 | 15 | 1 | 在使用者附近呼叫一只补给空投，全体玩家提前 20 秒得知落点；箱内不含烈焰棒、末影珍珠与黑曜石。 |

</details>

专属道具右键使用，闪光弹与减速药水为投掷使用。道具只在购买它的那一局有效；下一局开始时，上一局购买的全部物品（含末影珍珠与金苹果）自动删除。引导（紧急撤离、召回队友）期间受到伤害即中断，道具保留。持续中的效果在 HUD 左侧以计时条显示（隐匿、假信号、定位脉冲的发光与冷却、追击迅捷药水、被减速）；引导与突袭倒计时在屏幕中央显示进度条；被突袭的逃亡者在屏幕中央收到预警；被闪光弹击中的猎人屏幕闪白（关闭「闪光效果」后改为灰色）。

价格与分类可在 `config/hunterwildcard.json` 中调整：`shopPrices` 记录每件商品的价格（删除某一项即恢复默认价格），`shopCategories` 可关闭整个分类（gadget、life、potion、supply、wildcard）。修改后在对局开始前执行 `/hw config reload` 生效。结算页的「本局购买」一栏列出每名玩家本局购买的商品。

## 决斗

外卡「决斗！」随机选出一名猎人和一名逃亡者，送进悬浮擂台单挑：

- 5 秒倒计时，两人各站一侧出生台；随后最多交战 90 秒，超时为平局。
- 擂台地面逐圈塌落，掉下去即判负。
- 败者失去 1 条命但保留背包，从决斗前站的位置复活；胜者回到原处。
- 其他玩家按 **V** 进看台观战，再按一次返回。

| 倒计时 | 交战 |
| --- | --- |
| ![决斗倒计时](screenshot/2.0/duel-countdown.webp) | ![决斗交战](screenshot/2.0/duel-fight.webp) |

## 防止拖延

- **僵持决斗**：最近的猎人与逃亡者在主世界或下界相距 200 格以内、连续 180 秒互不造成伤害时（例如逃亡者乘船绕圈），二人进入决斗，规则同上；结束前 30 秒双方收到提醒。双方交手、相距超过 200 格或有人进入末地时重新计时；有外卡正在揭晓或生效时，决斗推迟到其结束后。
- **收束阶段**：对局进行 45 分钟后进入收束阶段，持续至本局结束：逃亡者击杀的烈焰人必定掉落烈焰棒、末影人必定掉落末影珍珠，猎人的追踪指南针每秒刷新，外卡间隔减半。

秒数、距离与分钟数可在 `config/hunterwildcard.json` 中调整（`stalemateDuelSeconds`、`stalemateDuelBlocks`、`lateGameMinutes`），秒数或分钟数设为 0 即关闭该项。

## 死亡掉落与掉线

- **死亡掉落**：规则页可为双方分别设置「掉落」「部分」「保留」，默认为「掉落」。选择「部分」时，从有物品的格子（含盔甲栏与副手）中随机选取一半掉落，其余物品复活后仍在身上；逃亡者的烈焰棒、烈焰粉、末影珍珠与末影之眼始终保留，猎人的追踪指南针不会掉落。
- **掉线保留席位**：参战玩家断开连接后，席位保留 5 分钟，阵营、剩余生命、复活等待与死亡时保留的物品均不变，期间重新连接即回到原阵营继续对局。保留期间，一方成员全部离线不判负；超过保留时间仍未重新连接的，移出所在阵营。逃亡者在受到猎人攻击后 15 秒内断开连接的，按死亡处理，击杀记给该猎人。保留期间，控制台对局页列出该玩家及剩余保留时间，同阵营玩家的状态卡显示倒计时；断开连接、重新连接与席位释放时，右上角均有提示。

掉落比例、始终保留的物品与保留时间可在 `config/hunterwildcard.json` 中调整（`deathDropPartialPercent`、`runnerDeathKeepItems`、`hunterDeathKeepItems`、`reconnectGraceSeconds`），保留时间设为 0 即不保留席位。

## 外卡

2.0 共 30 张外卡，分战斗、机动、视野、环境与道具四类。「地动山摇」「后室！」「决斗！」为大事件：抽中概率较低，每局最多一次，有人在末地时不会抽出。

每张外卡在一轮中只抽出一次，所有可抽的外卡都抽过后开始新一轮。

规则页的「按局势抽卡」默认开启。最近的猎人与逃亡者相距 64 格以上或不在同一维度时，不抽近战类外卡（背水一战、武器过热、别过来！、移形换影、潜行冻结、掉落物炸弹、你是谁？、风弹乱斗）。逃亡者剩余生命不足一半或 3 分钟内有逃亡者阵亡时，视为逃亡者落后；5 分钟内无逃亡者阵亡且双方相距 500 格以上，或有逃亡者进入末地时，视为猎人落后。只有一方落后时，利于该方的外卡抽中权重乘 3，利于另一方的乘 0.25。本局已抽出的外卡中，利于某一方的比利于另一方的多 2 张时，该方外卡的权重乘 0.25，直至双方张数持平。

| 地动山摇 | 后室！ |
| --- | --- |
| ![地动山摇](screenshot/2.0/world-tilt.webp) | ![后室](screenshot/2.0/backrooms.webp) |
| **补给空投** | **传送门** |
| ![补给空投](screenshot/2.0/supply-drop.webp) | ![裂隙门](screenshot/2.0/rift-gate.webp) |
| **全体变小** | **别过来！** |
| ![全体变小](screenshot/2.0/tiny-players.webp) | ![别过来](screenshot/2.0/stay-away.webp) |

<details>
<summary>全部 30 张外卡</summary>

| 分类 | 外卡 | 倾向 | 效果 |
| --- | --- | --- | --- |
| 战斗 | 背水一战 | 中立 | 被敌方玩家打到 4 颗心及以下后，近战攻击敌方玩家与其他生物一击必杀（末影龙除外），同时持续发光；外卡卡片下方显示「一击必杀」标记 |
| 战斗 | 武器过热 | 中立 | 连续攻击玩家积累热量，满后须冷却；外卡卡片下方显示热度 |
| 战斗 | 别过来！ | 利逃亡者 | 逃亡者获得锋利 255 的金剑，可一击必杀猎人 5 次，用尽后变为普通金剑；锋利对玩家与怪物生效，打末影龙按普通金剑计算；手持时发光，不可丢弃，猎人无法拾取；外卡卡片下方显示剩余次数 |
| 战斗 | 决斗！ | 中立 | 随机一名猎人与一名逃亡者换上同一套装备（全套铁甲、铁剑、盾、弓与 16 支箭、8 块牛排）进擂台单挑，原物品在离开擂台时归还；败方失去 1 条生命，逃亡者获胜时增加 1 条生命（大事件） |
| 战斗 | 临时装备 | 中立 | 低于钻石的盔甲换为临时钻石盔甲，全员获得一把锋利 III 钻石剑；外卡结束或玩家退出时归还原装备 |
| 战斗 | 不屈 | 中立 | 双方各自死亡次数最多的玩家生命上限翻倍，并获得抗性提升 II、力量 II 与速度 II，直至外卡结束 |
| 机动 | 闪电侠 | 利逃亡者 | 全体玩家速度 X |
| 机动 | 移形换影 | 利逃亡者 | 受到伤害时闪避该次伤害，并传送到 6～16 格外的安全位置；每人 3 次，每 20 秒恢复 1 次；外卡卡片下方显示剩余次数与恢复倒计时 |
| 机动 | 空间波动 | 利猎人 | 定期随机交换同一维度内所有玩家的位置，只落在安全地点；外卡卡片下方显示下次交换的倒计时 |
| 机动 | 传送门 | 利猎人 | 猎人与逃亡者优先两两配对，各自附近出现一次性裂隙门，通往同组另一人 |
| 机动 | 珍珠狂潮 | 利逃亡者 | 每 20 秒发放一颗临时末影珍珠，最多 8 颗，投掷可能有副作用；结束时收回未用的赠送珍珠，自有珍珠保留 |
| 机动 | 风弹乱斗 | 中立 | 定期发放风弹，爆炸更强 |
| 机动 | 饥饿追逐 | 利逃亡者 | 吃任意食物获得 15 秒速度 X |
| 机动 | 橡皮筋 | 利猎人 | 猎人离最近的逃亡者越远速度越高：100、300、800 格以上分别为速度 III、VI、X；有猎人进入 32 格内时，逃亡者获得速度 V |
| 机动 | 空降 | 利猎人 | 最近的逃亡者在 200 格外时，猎人每 45 秒获得一枚空降信标，使用后 3 秒落在该逃亡者 40～70 格处；落点提前标在罗盘条上，该逃亡者收到预警；猎人与收到预警的逃亡者在外卡卡片下方看到降落倒计时 |
| 视野 | 静止发光 | 利猎人 | 原地不动超过 1 秒就发光，重新移动后仍持续 5 秒；逃亡者每静止 1 秒，所有猎人获得 2 秒速度 V，最多累积 30 秒 |
| 视野 | 潜行冻结 | 利逃亡者 | 潜行时隐身且无敌但不能移动，每次最多 5 秒，之后冷却 15 秒；外卡卡片下方显示冻结与冷却时间 |
| 视野 | 猎人雷达 | 利猎人 | 逃亡者持续发光；猎人进入 64 格内时，逃亡者收到警告并获得速度 II；猎人罗盘每秒刷新，逃亡者在其他维度时指向其离开猎人所在维度的位置 |
| 视野 | 你是谁？ | 利逃亡者 | 全员默认皮肤、隐藏名牌，名字统一显示为「玩家」 |
| 视野 | 全体变小 | 中立 | 所有玩家缩小到约一格高 |
| 视野 | 地动山摇 | 中立 | 30 秒后重力转向随机水平方向，视角与操作随之翻转；外卡卡片下方显示倒计时（大事件） |
| 环境与道具 | 补给空投 | 中立 | 补给箱落在双方之间，金色发光、隔墙可见，HUD 显示箱内高价值物资；物资以通关物品（烈焰棒、末影珍珠、黑曜石、打火石）与装备为主。落地前 20 秒的预告期间，空投所在维度的每名玩家获得一个跳伞，使用后传送到落点上方 30 格并缓降 |
| 环境与道具 | 掉落物炸弹 | 中立 | 主动丢出的物品 2 秒后爆炸，威力与苦力怕相当，只伤及玩家与生物，不破坏方块 |
| 环境与道具 | 连锁挖矿 | 利逃亡者 | 挖矿石时整条相连的同种矿脉一并破坏（最多 64 块），铁、金、铜矿直接掉落锭；挖其他方块时前方 3×3×3 内可采集的方块一并破坏；每块消耗耐久 |
| 环境与道具 | 方块腐化 | 利猎人 | 新放置的方块 5 秒后消失 |
| 环境与道具 | 后室！ | 中立 | 全员掉进黄色迷宫，踩中假地板回到主世界；每 20 秒双方位置暴露 5 秒，外卡卡片下方显示倒计时（大事件） |
| 环境与道具 | 路标 | 中立 | 每人获得一枚指路之眼：逃亡者传送到路线上下一处结构（下界要塞、堡垒遗迹或要塞）64 格内，猎人落在逃亡者目标结构 100～150 格外 |
| 环境与道具 | 意外保险 | 利逃亡者 | 摔落、岩浆、溺水等非对手造成的死亡不生效，玩家回到约 5 秒前的位置并获得 5 秒抗性提升 V；被对手击杀照常结算 |
| 环境与道具 | 限时任务 | 中立 | 只在「击败末影龙」的对局中抽出。每名逃亡者按通关进度领到一项 180 秒的任务：完成获得 1 条生命与 30 秒速度 V；未完成则发光 60 秒，猎人空降到其附近 |
| 环境与道具 | 丰收 | 利逃亡者 | 烈焰人掉落 2～4 根烈焰棒，末影人掉落 2 颗末影珍珠，猪灵交易有一半概率给出 4～8 颗末影珍珠，矿石掉落变为 3 倍 |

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
