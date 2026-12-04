# Manhunt Wildcard

**Hunt, escape, and adapt to random rules that change the chase.**

[English](#english) · [简体中文](#简体中文)

![Manhunt Wildcard](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/brand/logo.png)

## English

Manhunt Wildcard turns Minecraft Manhunt into a configurable multiplayer game. Hunters track the runners with a compass; runners win by defeating the Ender Dragon, surviving a time limit or completing a collection goal. Every few minutes a wildcard rewrites the rules mid-round: Speed X for everyone, gravity turned sideways, the whole server dropped into the Backrooms, or a random hunter and runner pulled into an arena for a one-on-one.

| Minecraft | Mod version |
| --- | --- |
| 26.1 / 26.1.1 / 26.1.2 / 26.2 | **2.0**: new console and HUD, 30 wildcards, points shop and duels |
| 1.21.1–1.21.11 | 1.4.6: previous interface and 28 wildcards |

The rest of this page describes 2.0.

![In-game HUD](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/en/hud.webp)

### 30 wildcards

Wildcards come in four categories, and each one leans towards the hunters, the runners or neither side. World Tilt, Backrooms! and Duel! are big events: they are drawn less often, at most once per round, and never while someone is in the End.

- **Combat:** Last Stand, Weapon Overheat, Stay Away!, Duel!, Loaner Gear, Underdog
- **Mobility:** Flash, Shadow Step, Space Shift, Portals, Pearl Frenzy, Wind Charge Brawl, Hunger Chase, Rubber Band, Airdrop
- **Vision:** Still Glow, Sneak Freeze, Hunter Radar, Who Are You?, Tiny Players, World Tilt
- **World & items:** Supply Drop, Drop Bomb, Chain Mining, Block Decay, Backrooms!, Signpost, Safety Net, Deadline, Harvest

**Adaptive draw** is on by default. While the nearest hunter and runner are more than 300 blocks apart or in different dimensions, melee cards are not drawn; when one side falls behind, cards leaning towards that side come up more often. Operators set the pace (Relaxed, Standard, Intense, Off or Custom) and switch individual cards on or off in the deck.

![Wildcards page](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/en/console-wild.webp)

### Points shop

Press **B**. Points come from kills, a runner's death for the other hunters, advancements, supply drops, duels and time in the field; they reset every round. The shop sells no weapons or armor, and bought ender pearls make no Eye of Ender, so the way to the End still has to be found. Every item says when it helps, the items that fit the situation come first, and when one is affordable a hint shows above the hotbar: hold **B** to buy it on the spot.

- **Runners:** Decoy Signal (the hunters' compasses point at a spot left behind), Flashbang, Cloak (invisible and off every compass), Emergency Evac (300 to 500 blocks away), Extra Life, Team Life and Recall (brings back a teammate who is out).
- **Hunters:** Locator Pulse (every runner glows and is located), Slowing Splash, Chase Swiftness Potion, Raid (lands about 60 blocks from a chosen runner, who is warned), Instant Respawn and Rift Tracker.
- **Both sides:** Wildcard Pick (choose the next wildcard), ender pearls, golden apples and the Supply Flare.

Each item has its own effects and HUD: running times, channel bars that damage breaks, a Raid warning, and a white-out for a Flashbang's victims. Prices and categories can be changed in the configuration.

![Points shop](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/en/shop.webp)

### Duel

Duel! takes a random hunter and a random runner to a floating arena with the same kit. After a 5-second countdown they fight for up to 90 seconds while the floor collapses ring by ring. The loser loses one life but keeps their items, and a winning runner gains a life. Everyone else can press **V** to watch from the stands.

![Duel](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/duel-fight.webp)

### Console and HUD

Press **M** to open the console. Everyone can look; operators change the rules.

- **Match:** both sides with each member's state and lives, and the clock of the current phase.
- **Rules:** four presets (Classic, Dragon Run, Survival, Collection), lives, respawns, death drops and the wildcard pace. Classic turns wildcards and the shop off. Changes stay a draft until **Apply**, and operators editing at the same time do not overwrite each other.
- **Wildcards:** the deck, filterable by category or lean.
- **Display:** HUD scale, opacity, margins and effects, for your own client only.
- **Result:** a timeline of wildcards, kills and eliminations after the round.

In game, the wildcard reveal, the compass rail, the kill feed and the respawn band keep everyone informed. While waiting to respawn you watch a living teammate; eliminated players can visit any other online player. Deaths in the Nether or the End respawn in the Overworld.

### Installation

1. Download the file for your Minecraft version and install the matching **Fabric Loader** (0.19.3 or newer) and **Fabric API**. 2.0 needs **Java 25**; 1.4.6 for 1.21.x needs Java 21.
2. Install the **same file on every client and the server**, and remove old copies when updating. Single-player works too.
3. Join a world, press **M** and join the hunters or the runners.
4. An operator picks a preset, clicks **Apply**, and starts the round once both sides have players.

### Keys and configuration

| Key | Action |
| --- | --- |
| **M** | Console |
| **B** | Points shop |
| **V** | Watch a duel / go back |
| **H** | Show or hide the status card |
| **Z / X** | Switch the player you watch |
| Right-click the compass (hunters) | Pick the runner to track; sneak and right-click to cycle |

All keys can be rebound in Controls. Server rules live in `config/hunterwildcard.json`, and your own display preferences in `config/hunterwildcard-ui.json`. Operators can also use `/hw start`, `/hw stop`, `/hw config reload` and `/hw wildcard test <id>`.

Each successful round start resets advancement progress for **all online players**, including spectators.

[Full guide and wildcard effects](https://github.com/xiaoming6680/MC-Manhunt-Wildcard/blob/main/README.en.md) · [Report an issue](https://github.com/xiaoming6680/MC-Manhunt-Wildcard/issues)

---

## 简体中文

**追击、逃亡，以及随时改变战局的随机外卡。**

Manhunt Wildcard 将 Minecraft 猎人追逃变为可配置的多人游戏。猎人用指南针追踪逃亡者；逃亡者以击败末影龙、坚持指定时间或完成物品收集取胜。每隔几分钟抽取一张外卡，在对局中途改变规则：全员速度 X、重力转向侧面、全服掉进后室，或随机一名猎人与一名逃亡者被送进擂台单挑。

| Minecraft | 模组版本 |
| --- | --- |
| 26.1 / 26.1.1 / 26.1.2 / 26.2 | **2.0**：全新控制台与 HUD、30 张外卡、积分商城与决斗 |
| 1.21.1–1.21.11 | 1.4.6：旧版界面与 28 张外卡 |

以下内容介绍 2.0。

![游戏内 HUD](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/zh/hud.webp)

### 30 张外卡

外卡分为四类，每张分别利于猎人、利于逃亡者或保持中立。「地动山摇」「后室！」「决斗！」为大事件：抽中概率较低，每局最多一次，有人在末地时不会抽出。

- **战斗**：背水一战、武器过热、别过来！、决斗！、临时装备、不屈
- **机动**：闪电侠、移形换影、空间波动、传送门、珍珠狂潮、风弹乱斗、饥饿追逐、橡皮筋、空降
- **视野**：静止发光、潜行冻结、猎人雷达、你是谁？、全体变小、地动山摇
- **环境与道具**：补给空投、掉落物炸弹、连锁挖矿、方块腐化、后室！、路标、意外保险、限时任务、丰收

**按局势抽卡**默认开启。最近的猎人与逃亡者相距 300 格以上或不在同一维度时，不抽近战类外卡；一方落后时，利于该方的外卡更容易抽中。管理员可设置外卡节奏（舒缓、标准、密集、关闭或自定义），并在卡组中单独开关每张外卡。

![外卡页](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/zh/console-wild.webp)

### 积分商城

按 **B** 打开。击杀、逃亡者死亡时其余猎人、完成进度、开启补给空投、决斗与在场时长均可获得积分；积分随对局清零。商城不出售武器与护甲，购买的末影珍珠不能合成末影之眼，通往末地的材料仍须自行获取。每件商品均写明适用时机，当前适用的商品排在最前；积分足以购买时，快捷栏上方显示提示，长按 **B** 即可直接购买。

- **逃亡者**：假信号（猎人的指南针指向留下的位置）、闪光弹、隐匿（隐身且不被指南针找到）、紧急撤离（传送至 300 至 500 格外）、个人续命、全队续命、召回队友（使已出局的队友回到身边）。
- **猎人**：定位脉冲（全体逃亡者发光并公开坐标）、减速药水、追击迅捷药水、突袭（传送至所选逃亡者约 60 格外，对方提前收到预警）、立即复活、跨维度追踪器。
- **双方**：指定外卡（任选下一张外卡）、末影珍珠、金苹果、空投信号弹。

每件道具均有对应的效果与 HUD：持续时间、受到伤害即中断的引导进度条、突袭预警，以及被闪光弹击中时的闪白。价格与分类可在配置文件中调整。

![积分商城](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/zh/shop.webp)

### 决斗

外卡「决斗！」随机选出一名猎人和一名逃亡者，以相同装备送进悬浮擂台。5 秒倒计时后最多交战 90 秒，期间地面逐圈塌落。败者失去 1 条命但保留背包，逃亡者获胜时增加 1 条命。其他玩家可按 **V** 进入看台观战。

![决斗](https://raw.githubusercontent.com/xiaoming6680/MC-Manhunt-Wildcard/main/screenshot/2.0/duel-fight.webp)

### 控制台与 HUD

按 **M** 打开控制台。所有玩家均可查看，管理员可修改规则。

- **对局**：双方成员的状态与剩余生命，以及当前阶段的计时。
- **规则**：四种赛制（经典玩法、经典追龙、限时生存、收集竞赛），以及生命、复活、死亡掉落与外卡节奏。经典玩法不抽外卡并关闭商城。修改先存为草稿，点击**应用**后生效；多名管理员同时修改时不会互相覆盖。
- **外卡**：卡组，可按分类或倾向筛选。
- **显示**：HUD 缩放、透明度、边距与效果，只影响本机。
- **结算**：对局结束后以时间轴回顾外卡、击杀与出局。

游戏中，外卡揭晓、罗盘条、击杀播报与复活横幅持续提示战况。等待复活时自动观察存活队友；已出局玩家可前往其他任一在线玩家的位置观战。在下界或末地死亡后回到主世界复活。

### 安装与开局

1. 下载与 Minecraft 版本对应的文件，并安装对应版本的 **Fabric Loader**（0.19.3 或更新版本）与 **Fabric API**。2.0 须使用 **Java 25**；1.21.x 的 1.4.6 须使用 Java 21。
2. **所有客户端与服务端须安装同一文件**，更新时移除旧文件。也支持单人游戏。
3. 进入世界按 **M**，加入猎人或逃亡者。
4. 管理员选择赛制、点击**应用**，双方均有玩家后开始对局。

### 按键与配置

| 按键 | 作用 |
| --- | --- |
| **M** | 控制台 |
| **B** | 积分商城 |
| **V** | 观战决斗 / 返回 |
| **H** | 显示或隐藏状态卡 |
| **Z / X** | 切换观察的玩家 |
| 右键指南针（猎人） | 选择追踪的逃亡者；潜行时右键循环切换 |

按键均可在「控制」设置中修改。服务器规则保存在 `config/hunterwildcard.json`，本机显示偏好保存在 `config/hunterwildcard-ui.json`。管理员还可使用 `/hw start`、`/hw stop`、`/hw config reload` 与 `/hw wildcard test <id>`。

每次成功开局都会重置**全部在线玩家**的成就进度，包括旁观者。

[完整说明与外卡效果](https://github.com/xiaoming6680/MC-Manhunt-Wildcard/blob/main/README.zh-CN.md) · [反馈问题](https://github.com/xiaoming6680/MC-Manhunt-Wildcard/issues)

---

Inspired by Minecraft Manhunt and the temporary rule changes of the APEX Legends wildcard events. / 玩法结合 Minecraft Manhunt 与 APEX Legends 外卡活动的临时规则变化。

MIT License. Not an official Minecraft product; not approved by or associated with Mojang or Microsoft.
