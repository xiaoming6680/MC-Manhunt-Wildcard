# Manhunt Wildcard

English · [简体中文](README.zh-CN.md) · [Modrinth](https://modrinth.com/mod/manhunt-wildcard) · [Changelog](CHANGELOG.md)

**Hunt, escape, and adapt to random rules that change the chase.**

Minecraft `26.1–26.2` (2.0) · `1.21.1–1.21.11` (1.4.6) · Fabric · 22 wildcards · Points shop · English / Chinese

![Manhunt Wildcard](Manhunt-Wildcard.jpg)

Hunters chase, runners run, and every few minutes a wildcard rewrites the rules mid-round: Speed X for everyone, gravity turned sideways, the whole server dropped into the Backrooms, or two random players pulled into an arena for a one-on-one.

[Getting started](#getting-started) · [Console](#console) · [In-game HUD](#in-game-hud) · [Points shop](#points-shop) · [Duel](#duel) · [Wildcards](#wildcards) · [Installation](#installation) · [Keys and commands](#keys-and-commands)

![In-game HUD](screenshot/2.0/en/hud.webp)

## Getting started

1. Join a world and press **M** to open the console, then join the red hunters or the blue runners.
2. An operator picks a preset on the Rules page, adjusts it if needed and clicks **Apply**.
3. Once both sides have players, click **Start round**. Hunters track runners with a compass; runners win by completing the round's goal.

Players without a side spectate. While waiting to respawn you watch a living teammate; press **Z / X** to switch.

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

The Display page only affects your own client: HUD scale, background opacity, screen margin, kill feedback time, and switches for interface motion, flash effects and the status card, with a live preview. After a round the Result page plays back a timeline of wildcards, kills and eliminations, with the round's best player on the left.

| Display | Result |
| --- | --- |
| ![Display page](screenshot/2.0/en/console-display.webp) | ![Result page](screenshot/2.0/en/console-result.webp) |

## In-game HUD

| | |
| --- | --- |
| ![Wildcard reveal](screenshot/2.0/en/reveal.webp) | **Wildcard reveal**: the card drops in and flips over to show its name, lean and effect, then shrinks to the top left with the time left. |
| ![Rail and chips](screenshot/2.0/en/rail.webp) | **Compass rail**: marks supply drops, the tracked runner and the reach-location goal. In the last 10 seconds before a wildcard, or while hunters are held during preparation, the hint chip turns into an alert. |
| ![Space Shift](screenshot/2.0/en/swap.webp) | **Swap**: the moment Space Shift swaps everyone, a lightning-like white flash hides the cut; the new spot then shows through, pulled toward the centre with streaks and colour fringes, while two rings sweep out to the corners and the view shakes. It is over in about half a second, and the HUD stays sharp throughout. |
| ![Spectating a teammate](screenshot/2.0/spectate.webp) | **Waiting to respawn**: the band opens from a magenta line, shows the countdown and lives left, and a fuse along its bottom burns in from both ends; the camera follows a living teammate, or flies free when nobody is left. |
| ![Respawn](screenshot/2.0/en/revive.webp) | **Respawn**: a lime slab opens from the middle with "Respawned", chevrons rise at both sides, then the band folds away. When the last life is gone, "ELIMINATED" is stamped in. |

The kill feed and point tickets appear at the top right (the attacker's name on a team-colored slab, the victim's struck through); the status card on the left states both sides' goals (**H** shows or hides it). Killing an opponent strikes the killer's view like lightning: it flashes white twice and leaves a lime afterglow, while the view pushes in, shakes and darkens at the edges; the HUD is not affected. With "Flash effects" turned off on the Display page, the white and the lime are left out.

## Points shop

Press **B**. Points are earned during a round and reset with it; click an item, then click it again within 3 seconds to buy. Each item has a per-round limit. The shop adds choices, not shortcuts: weapons and armor stop at iron, so diamonds still have to be found; runner items help them get away, hunter items help them catch up.

![Points shop](screenshot/2.0/en/shop.webp)

| Earn points | Points |
| --- | --- |
| Kill a runner / Kill a hunter | 5 / 3 |
| Complete an advancement | 1 |
| Open a supply drop | 5 |
| Win a duel / Lose a duel | 5 / 2 |
| Runners, every 5 minutes alive | 2 |

A hunter's runner kills in one round pay 5, 4, then 3 points for every further kill. The side with fewer players earns 1.5 times the points (rounded half up).

<details>
<summary>Items</summary>

| Item | Price | Per round |
| --- | --- | --- |
| Bread ×16 / Cooked beef ×16 | 2 / 4 | 4 each |
| Golden apple | 8 | 3 |
| Ender pearls ×2 | 6 | 3 |
| Arrows ×16 / Bow | 4 / 10 | 3 / 1 |
| Iron sword | 6 | 1 |
| Iron helmet / chestplate / leggings / boots | 6 / 10 / 9 / 7 | 1 each |
| Escape Swiftness Potion (runners only, Speed I, 3 min) | 8 | 2 |
| Escape Invisibility Potion (runners only, 1 min) | 12 | 1 |
| Chase Swiftness Potion (hunters only, Speed II, 90 s) | 10 | 2 |
| Chase Fire Resistance Potion (hunters only, 3 min) | 8 | 2 |
| Supply Flare | 20 | 1 |
| Signal Jammer (runners only) | 15 | 2 |
| Rift Tracker (hunters only) | 15 | 1 |
| Wildcard Foresight (runners only) | 10 | 2 |
| Wildcard Reroll | 30 | 1 |
| Wildcard Hasten | 20 | 1 |
| Totem of Undying (runners only) | 40 | 1 |

</details>

The shop's own items are used with right-click. They only work in the round they were bought in and are removed when the next round starts:

| Item | Effect |
| --- | --- |
| Supply Flare | Calls one supply drop near the user; every player learns where it lands 20 seconds ahead. |
| Signal Jammer | Every hunter's tracking compass loses its target and spins for 30 seconds; another jammer adds 30 seconds. The hunters' compass rail shows the time left. |
| Rift Tracker | For the rest of the round, while the tracked runner is in another dimension, the compass points to where they left the hunter's dimension (usually the portal they took). |
| Wildcard Foresight | Tells the user which wildcard comes next; that card is then the next one drawn. |
| Wildcard Reroll | Used within 5 seconds of a reveal, replaces the card with another; each card can be rerolled at most once per round on the whole server. |
| Wildcard Hasten | Used while no wildcard is in play, the next card starts at once. |

Prices and categories can be changed in `config/hunterwildcard.json`: `shopPrices` lists the price of every item (delete an entry to restore its default price), and `shopCategories` switches whole categories off (food, weapon, armor, consumable, potion, gadget, wildcard, rare). Run `/hw config reload` before a round starts to apply them. The "Purchases" column of the result page lists what each player bought in the round.

## Duel

The Duel! wildcard picks a random hunter and a random runner and takes them to a floating arena:

- A 5-second countdown with each fighter on their own start pad, then up to 90 seconds of fighting; time running out is a draw.
- The arena floor collapses ring by ring, and falling off loses the duel.
- The loser loses one life but keeps their items and respawns where they stood before the duel; the winner returns to their spot.
- Everyone else can press **V** to watch from the stands and press it again to go back.

| Countdown | Fight |
| --- | --- |
| ![Duel countdown](screenshot/2.0/duel-countdown.webp) | ![Duel fight](screenshot/2.0/duel-fight.webp) |

## Wildcards

2.0 has 22 wildcards in four categories: combat, mobility, vision, and world & items. World Tilt, Backrooms! and Duel! are big events: they are drawn less often, at most once per round, and never while someone is in the End.

| World Tilt | Backrooms! |
| --- | --- |
| ![World Tilt](screenshot/2.0/world-tilt.webp) | ![Backrooms](screenshot/2.0/backrooms.webp) |
| **Supply Drop** | **Portals** |
| ![Supply Drop](screenshot/2.0/supply-drop.webp) | ![Rift gate](screenshot/2.0/rift-gate.webp) |
| **Tiny Players** | **Stay Away!** |
| ![Tiny Players](screenshot/2.0/tiny-players.webp) | ![Stay Away](screenshot/2.0/stay-away.webp) |

<details>
<summary>All 22 wildcards</summary>

| Category | Wildcard | Lean | Effect |
| --- | --- | --- | --- |
| Combat | Last Stand | Neutral | Below 3 hearts from an enemy player, your melee hits kill players in one blow and you glow; a lethal mark shows under the crosshair |
| Combat | Weapon Overheat | Neutral | Attacking in a row builds heat; at full heat you must cool down. Heat shows under the crosshair |
| Combat | Stay Away! | Runner | Runners get a Sharpness 255 golden sword good for 3 one-blow kills on hunters, then a plain sword; holding it makes you glow, and it cannot be dropped or picked up by hunters. The kills left show under the crosshair |
| Combat | Duel! | Neutral | A random hunter and runner fight one-on-one in the arena (big event) |
| Mobility | Flash | Runner | Everyone gets Speed X |
| Mobility | Shadow Step | Runner | Dodges a hit and blinks to a safe spot 2–8 blocks away; 3 dodges each, one back every 20 seconds. Dodges left and the time to the next one show under the crosshair |
| Mobility | Space Shift | Neutral | At intervals, everyone in a dimension swaps to another player's position, always onto safe ground |
| Mobility | Portals | Neutral | Players are paired; a single-use rift gate near each leads to the other |
| Mobility | Pearl Frenzy | Runner | Temporary Ender Pearls at intervals, with possible side effects; taken back at the end |
| Mobility | Wind Charge Brawl | Neutral | Wind Charges at intervals, with stronger blasts |
| Mobility | Hunger Chase | Runner | Eating any food grants Speed VI for 10 seconds |
| Vision | Still Glow | Hunter | Standing still for over 1 second makes you glow until 5 seconds after you move |
| Vision | Sneak Freeze | Runner | Sneaking makes you invisible and invulnerable but unable to move; up to 5 seconds, then a 15-second cooldown. The freeze and the cooldown show under the crosshair |
| Vision | Hunter Radar | Hunter | Runners glow and are warned when a hunter comes close |
| Vision | Who Are You? | Runner | Everyone shows the default skin, no name tag, and the name "Player" |
| Vision | Tiny Players | Neutral | Everyone shrinks to about one block tall |
| Vision | World Tilt | Neutral | After 30 seconds gravity turns sideways; view and controls turn with it (big event) |
| World & items | Supply Drop | Neutral | A chest lands between the sides, glows gold through walls, and the HUD lists its best items |
| World & items | Drop Bomb | Neutral | Items you throw explode after 2 seconds, hurting players and mobs but no blocks |
| World & items | Chain Mining | Runner | Mining also breaks the harvestable 3×3×3 ahead, each block wearing the tool |
| World & items | Block Decay | Hunter | Newly placed blocks vanish after a delay |
| World & items | Backrooms! | Neutral | Everyone drops into a yellow maze; a false floor takes you back to the Overworld (big event) |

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
| `/hw start` / `/hw stop` | Start / stop the round (operators) |
| `/hw wildcard roll` / `/hw wildcard stop` | Draw a wildcard now / stop the current one (operators) |
| `/hw wildcard test <id>` | Test a wildcard (operators) |
| `/hw config reload` / `/hw config save` | Reload / save the configuration (operators) |
| `/hw debug true` / `/hw debug false` | Show / hide the debug page (operators) |

</details>

## Inspiration and license

Inspired by Minecraft Manhunt and the temporary rule changes of the APEX Legends wildcard events.

[MIT License](LICENSE)

---

# 简体中文

[English](README.en.md) · 简体中文 · [Modrinth](https://modrinth.com/mod/manhunt-wildcard) · [更新日志](CHANGELOG.md)

**追击、逃亡，以及随时改变战局的随机外卡。**

Minecraft `26.1–26.2`（2.0）· `1.21.1–1.21.11`（1.4.6）· Fabric · 22 张外卡 · 积分商城 · 中英双语

![Manhunt Wildcard](Manhunt-Wildcard.jpg)

猎人追，逃亡者跑；每隔几分钟抽一张外卡，规则在对局中途突然改变：全员速度 X、重力转向侧面、所有人掉进后室，或者随机两人被拉进擂台单挑。

[三步开局](#三步开局) · [控制台](#控制台) · [游戏内-hud](#游戏内-hud) · [积分商城](#积分商城) · [决斗](#决斗) · [外卡](#外卡) · [安装](#安装) · [按键与命令](#按键与命令)

![游戏内 HUD](screenshot/2.0/zh/hud.webp)

## 三步开局

1. 进入世界按 **M** 打开控制台，加入红色猎人或蓝色逃亡者。
2. 管理员在「规则」页选一种赛制，按需调整后点 **应用**。
3. 双方都有人后点 **开始对局**。猎人用指南针追踪逃亡者，逃亡者完成本局目标即获胜。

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

「显示」页只影响本机：HUD 缩放、透明度、边距、反馈停留时间，以及动效、闪光与状态卡开关，右侧实时预览。对局结束后进入「结算」页：时间轴逐个弹出外卡、击杀与出局，左侧是本局最佳玩家。

| 显示 | 结算 |
| --- | --- |
| ![显示页](screenshot/2.0/zh/console-display.webp) | ![结算页](screenshot/2.0/zh/console-result.webp) |

## 游戏内 HUD

| | |
| --- | --- |
| ![外卡揭晓](screenshot/2.0/zh/reveal.webp) | **外卡揭晓**：卡牌落下、翻面，写明名称、倾向与效果；生效后缩到左上角，显示剩余时间。 |
| ![罗盘条与提示条](screenshot/2.0/zh/rail.webp) | **罗盘条**：标出补给空投、追踪目标与「到达指定地点」的目标点。下一张外卡最后 10 秒、猎人准备阶段被限制时，提示条变为警示样式。 |
| ![空间波动](screenshot/2.0/zh/swap.webp) | **换位**：「空间波动」交换位置的瞬间，画面像被闪电劈中一样闪白，遮住传送的切换；随后新位置显现，画面向中心收拢并带着残影与色边，两圈波纹从中心扫向四角，同时震动，约半秒后恢复。HUD 始终保持清晰。 |
| ![观察队友](screenshot/2.0/spectate.webp) | **复活等待**：横幅从一条品红线展开，中间显示倒计时与剩余生命，底边引线从两端烧向中间；镜头跟随存活队友，没有队友时自由观察。 |
| ![复活](screenshot/2.0/zh/revive.webp) | **复活**：青柠色斜块从中间展开写出「已复活」，两侧箭头上升，随后横幅折起。生命用尽时「已出局」盖章落下。 |

右上角是击杀播报（攻击者名放在阵营色斜块上，被击败者名被划去）与积分票根；左侧状态卡写明双方目标（按 **H** 显示或隐藏）。击败对手时，击杀者的世界画面像闪电劈下一样连闪两次白光并留下青柠色余光，同时推近、震动、四周压暗，HUD 不受影响；在「显示」页关闭「闪光效果」后不再闪白与变色。

## 积分商城

按 **B** 打开。积分在对局中获得、随对局清零；同一件商品单击后 3 秒内再次单击即购买，每局有购买上限。商城只增加选择，不提供捷径：武器与护甲最高为铁制，钻石须自行获取；逃亡者的商品用于脱身，猎人的商品用于追击。

![积分商城](screenshot/2.0/zh/shop.webp)

| 获得积分 | 积分 |
| --- | --- |
| 击杀逃亡者 / 击杀猎人 | 5 / 3 |
| 完成进度 | 1 |
| 开启补给空投 | 5 |
| 决斗获胜 / 决斗落败 | 5 / 2 |
| 逃亡者每存活 5 分钟 | 2 |

同一名猎人在一局内击杀逃亡者，所得积分依次为 5、4、3，此后每次 3 分。人数较少的一方获得的积分乘以 1.5（四舍五入）。

<details>
<summary>商品列表</summary>

| 商品 | 价格 | 每局上限 |
| --- | --- | --- |
| 面包 ×16 / 熟牛肉 ×16 | 2 / 4 | 各 4 |
| 金苹果 | 8 | 3 |
| 末影珍珠 ×2 | 6 | 3 |
| 箭 ×16 / 弓 | 4 / 10 | 3 / 1 |
| 铁剑 | 6 | 1 |
| 铁头盔 / 胸甲 / 护腿 / 靴子 | 6 / 10 / 9 / 7 | 各 1 |
| 逃脱迅捷药水（仅逃亡者，速度 I，3 分钟） | 8 | 2 |
| 逃脱隐身药水（仅逃亡者，隐身，1 分钟） | 12 | 1 |
| 追击迅捷药水（仅猎人，速度 II，90 秒） | 10 | 2 |
| 追击抗火药水（仅猎人，抗火，3 分钟） | 8 | 2 |
| 空投信号弹 | 20 | 1 |
| 信号干扰器（仅逃亡者） | 15 | 2 |
| 跨维度追踪器（仅猎人） | 15 | 1 |
| 预知外卡（仅逃亡者） | 10 | 2 |
| 重抽外卡 | 30 | 1 |
| 提前触发外卡 | 20 | 1 |
| 不死图腾（仅逃亡者） | 40 | 1 |

</details>

专属道具右键使用，只在购买它的那一局有效，下一局开始时自动删除：

| 道具 | 效果 |
| --- | --- |
| 空投信号弹 | 在使用者附近呼叫一只补给空投，全体玩家提前 20 秒得知落点。 |
| 信号干扰器 | 所有猎人的追踪指南针失去目标并旋转 30 秒，再次使用延长 30 秒；猎人的罗盘条显示剩余时间。 |
| 跨维度追踪器 | 本局剩余时间内，目标逃亡者位于其他维度时，指南针指向其离开本维度的位置（通常为所经过的传送门）。 |
| 预知外卡 | 告知使用者下一张外卡，该外卡随后必定被抽出。 |
| 重抽外卡 | 外卡揭晓后 5 秒内使用，将其更换为另一张；每张外卡每局在全服至多被重抽一次。 |
| 提前触发外卡 | 没有外卡生效时使用，下一张外卡立即开始。 |

价格与分类可在 `config/hunterwildcard.json` 中调整：`shopPrices` 记录每件商品的价格（删除某一项即恢复默认价格），`shopCategories` 可关闭整个分类（food、weapon、armor、consumable、potion、gadget、wildcard、rare）。修改后在对局开始前执行 `/hw config reload` 生效。结算页的「本局购买」一栏列出每名玩家本局购买的商品。

## 决斗

外卡「决斗！」随机选出一名猎人和一名逃亡者，送进悬浮擂台单挑：

- 5 秒倒计时，两人各站一侧出生台；随后最多交战 90 秒，超时为平局。
- 擂台地面逐圈塌落，掉下去即判负。
- 败者失去 1 条命但保留背包，从决斗前站的位置复活；胜者回到原处。
- 其他玩家按 **V** 进看台观战，再按一次返回。

| 倒计时 | 交战 |
| --- | --- |
| ![决斗倒计时](screenshot/2.0/duel-countdown.webp) | ![决斗交战](screenshot/2.0/duel-fight.webp) |

## 外卡

2.0 共 22 张外卡，分战斗、机动、视野、环境与道具四类。「地动山摇」「后室！」「决斗！」为大事件：抽中概率较低，每局最多一次，有人在末地时不会抽出。

| 地动山摇 | 后室！ |
| --- | --- |
| ![地动山摇](screenshot/2.0/world-tilt.webp) | ![后室](screenshot/2.0/backrooms.webp) |
| **补给空投** | **传送门** |
| ![补给空投](screenshot/2.0/supply-drop.webp) | ![裂隙门](screenshot/2.0/rift-gate.webp) |
| **全体变小** | **别过来！** |
| ![全体变小](screenshot/2.0/tiny-players.webp) | ![别过来](screenshot/2.0/stay-away.webp) |

<details>
<summary>全部 22 张外卡</summary>

| 分类 | 外卡 | 倾向 | 效果 |
| --- | --- | --- | --- |
| 战斗 | 背水一战 | 中立 | 被敌方玩家打到 3 颗心以下后，近战攻击玩家一击必杀，同时持续发光；准星下方显示「一击必杀」标记 |
| 战斗 | 武器过热 | 中立 | 连续攻击积累热量，满后须冷却；准星下方显示热度 |
| 战斗 | 别过来！ | 利逃亡者 | 逃亡者获得锋利 255 的金剑，可一击必杀猎人 3 次，用尽后变为普通金剑；手持时发光，不可丢弃，猎人无法拾取；准星下方显示剩余次数 |
| 战斗 | 决斗！ | 中立 | 随机一名猎人与一名逃亡者进擂台单挑（大事件） |
| 机动 | 闪电侠 | 利逃亡者 | 全体玩家速度 X |
| 机动 | 移形换影 | 利逃亡者 | 受到伤害时闪避该次伤害，并传送到 2～8 格外的安全位置；每人 3 次，每 20 秒恢复 1 次；准星下方显示剩余次数与恢复倒计时 |
| 机动 | 空间波动 | 中立 | 定期随机交换同一维度内所有玩家的位置，只落在安全地点 |
| 机动 | 传送门 | 中立 | 玩家两两分组，各自附近出现一次性裂隙门，通往同组另一人 |
| 机动 | 珍珠狂潮 | 利逃亡者 | 定期发放临时末影珍珠，投掷可能有副作用；结束时收回 |
| 机动 | 风弹乱斗 | 中立 | 定期发放风弹，爆炸更强 |
| 机动 | 饥饿追逐 | 利逃亡者 | 吃任意食物获得 10 秒速度 VI |
| 视野 | 静止发光 | 利猎人 | 原地不动超过 1 秒就发光，重新移动后仍持续 5 秒 |
| 视野 | 潜行冻结 | 利逃亡者 | 潜行时隐身且无敌但不能移动，每次最多 5 秒，之后冷却 15 秒；准星下方显示冻结与冷却时间 |
| 视野 | 猎人雷达 | 利猎人 | 逃亡者持续发光；猎人靠近时逃亡者收到提示 |
| 视野 | 你是谁？ | 利逃亡者 | 全员默认皮肤、隐藏名牌，名字统一显示为「玩家」 |
| 视野 | 全体变小 | 中立 | 所有玩家缩小到约一格高 |
| 视野 | 地动山摇 | 中立 | 30 秒后重力转向随机水平方向，视角与操作随之翻转（大事件） |
| 环境与道具 | 补给空投 | 中立 | 补给箱落在双方之间，金色发光、隔墙可见，HUD 显示箱内高价值物资 |
| 环境与道具 | 掉落物炸弹 | 中立 | 主动丢出的物品 2 秒后爆炸，只伤及玩家与生物，不破坏方块 |
| 环境与道具 | 连锁挖矿 | 利逃亡者 | 挖方块时前方 3×3×3 内可采集的方块一并破坏，每块消耗耐久 |
| 环境与道具 | 方块腐化 | 利猎人 | 新放置的方块延迟后消失 |
| 环境与道具 | 后室！ | 中立 | 全员掉进黄色迷宫，踩中假地板回到主世界（大事件） |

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
| `/hw start` / `/hw stop` | 开始 / 停止对局（管理员） |
| `/hw wildcard roll` / `/hw wildcard stop` | 立即抽卡 / 停止当前外卡（管理员） |
| `/hw wildcard test <id>` | 测试指定外卡（管理员） |
| `/hw config reload` / `/hw config save` | 重新加载 / 保存配置（管理员） |
| `/hw debug true` / `/hw debug false` | 开启 / 关闭调试页（管理员） |

</details>

## 灵感与许可

玩法结合 Minecraft Manhunt 与 APEX Legends 外卡活动的临时规则变化。

[MIT License](LICENSE)
