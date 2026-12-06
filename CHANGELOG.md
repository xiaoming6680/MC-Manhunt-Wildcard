# Changelog / 更新日志

English first · [English history](CHANGELOG.en.md) · [中文历史记录](CHANGELOG.zh-CN.md)

## 2.0.0 (unreleased)

## English

For Minecraft **26.1–26.2** only; 1.21.x stays on 1.4.6.

2.0 rebuilds the menus and HUD and adds a match lobby, a tutorial and a points shop. The wildcards are split into two decks, 22 cards in all: situation cards, drawn on a timer, and encounter cards, drawn when a fight breaks out.

### Starting a round

- **Match lobby.** An operator clicks **Open lobby** on the console's Match page, or runs `/hw lobby open`, and the lobby opens for everyone in the world, including players who join while it is open. It runs in five steps: sides, format, wildcard bans, key settings (preparation time, runner lives, wildcard pace and card duration, plus the world border's radius in timed-survival rounds) and a ready check. Members vote; the host, the operator who opened the lobby, decides each step and can take the option with the most votes. If the host leaves, another online operator takes over; with no operator online, the lobby closes.
- Each member can vote to ban up to five wildcards, and the host can ban any number. Wildcards banned in the lobby stay out of that round only and return in the next one. `/hw start` still starts a round without the lobby.
- When the lobby opens, a short entrance animation plays first: a band unfolds from the centre line, both sides' colours slide in, then the screen parts along the middle and the lobby is built behind it. A click skips to the parting. On the wildcard step, hovering a card shows its full description, and a lean bar shows how the remaining deck leans. The host neither votes nor counts towards the ready check, so once every member is ready, **Start round** starts the countdown at once.
- **Countdown screen.** The countdown has its own screen over the lobby: both sides' slabs fly in with their members, the number counts down in the middle, and the format, banned wildcards and settings are listed below it. **Stop countdown** returns to the lobby. When the round starts, the screen shows **Round start** and closes towards the middle.
- **Start point.** A round starts where the host stands, or where the player who ran `/hw start` stands. Every participant is teleported there facing the same way, and their inventory, armour, offhand, crafting grid and cursor are cleared, and food and saturation are reset to a new player's 20 and 5; Ender Chests are untouched. If that spot is unsafe (in the air, riding, in lava or powder snow, inside blocks or in spectator mode), the nearest safe ground in the same column is used. The round starts from the ground at the Overworld spawn instead, and everyone is told, when it is started from the server console or a command block, the host has left, the host is in the Backrooms or the duel arena, or no safe ground is found.
- **Preparation fence.** During preparation all hunters share one fence around the start point, which replaces the particle ring: red posts, a striped band and a light curtain rise from the ground, brighten as a hunter nears the edge and flash where one touches it, then sink when preparation ends. Hunters who join during preparation are held by the same fence. Players without the mod still see the particle ring.
- **Tutorial.** The first time a player enters a world with the mod, a short opening animation plays, followed by a five-step tutorial played rather than read: pick a side, play a short chase, draw a wildcard, press the three keys, and see how a round starts. It does not open during a round. **Esc** skips it at any time, and **Replay tutorial** on the Display page shows it again.

### Console and HUD

- **Title screen.** Minecraft's title screen takes the mod's look. When the game starts, the Mojang logo of the loading screen breaks apart over three beats of the music and its pieces gather into the mod logo, which lands; the view then punches in on every beat while the button outlines are traced, and when the song proper starts the buttons drop in, one row every half beat. A click or key press skips to the end; later visits start from the buttons dropping in. The landing and the start of the song each show one inverted frame, left out with Flash effects off. The button under the mouse is highlighted. The game's own buttons and keyboard navigation work as before. Turn off **Mod title screen** on the Display page to use the game's own title screen; with Interface motion off, the title screen appears complete at once.
- The title logo becomes a MANHUNT block title with a WILDCARD card, and the mod icon is redrawn to match.
- **Console.** Press **M** to open the new console, which replaces the previous match, rules and wildcard menus. Its five pages are switched from the left or with **Tab**; everyone can look, and operators can change things.
- The **Match** page sets the hunters against the runners, one row per member with state and lives, under a large phase clock. The **Rules** page first states how each side wins, then lists lives, respawns and death drops; it offers the Classic, Dragon Run, Survival and Collection presets and a wildcard pace of Relaxed, Standard, Intense, Off or Custom. Changes stay a draft until **Apply**, and operators editing at the same time do not overwrite each other.
- **More settings.** The **Rules** page has a **More settings** link at the right end of its header. It lists the numbers that could only be changed in the config file before, in three groups: wildcard timing (time between cards and card duration, plus the own lengths of Bounty, Deadline, Backrooms, encounters and duels), borders and ranges (the timed-survival world border, the hunters' preparation boundary, the reach radius, the random respawn spot and its distances) and respawn and round pace (both sides' respawn waits, a hunter's extra wait per death, the seat hold, the partial drop share, the stalemate duel, the late game and the compass update). Hovering a name explains it. Changing the time between cards or the card duration makes the pace Custom; both are locked while wildcards are off. Every default is the previous value; the world border and the preparation boundary are set up when a round starts and cannot change during one, and everything else takes effect at once mid-round. The duel lasted a fixed 90 seconds and can now be set (`duelFightSeconds` in the config file). The server keeps values outside the allowed range within it.
- The **Wildcards** page is a deck: click a card to turn it on or off. A lean bar shows how the deck leans, cards can be filtered by deck (situation or encounter) or lean, and hovering a card shows an enlarged copy with the full description. The **Display** page only affects your own client: HUD scale, panel opacity, screen margin, kill feed time, and switches for interface motion, flash effects, the status card, the teammate outline and the mod title screen, with a live preview. After a round, the **Result** page plays back a timeline of wildcards, kills and eliminations and shows the round's best player and each player's purchases.
- **Debug page.** After `/hw debug true`, operators get a Debug page in five categories. Besides testing a wildcard on themselves or starting the duel, they can preview screen effects, HUD prompts, world effects and sounds; previews play on their own client only.
- **HUD.** A compass rail along the top marks supply drops, Airdrop landing spots, the reach-location goal and the positions marked by Exposure, Bounty and Regroup, as well as your teammates (face and distance) and the portals your side went through or opened (both ends of a nether portal and end portals, with their distance); when a teammate opens an end portal, the side is also told in chat. A drawn wildcard drops in and flips over to show its name, lean and effect, then shrinks to the top left with its time left. Meters for Shadow Step, Sneak Vanish, Last Stand and Weapon Overheat, and countdowns for World Tilt, Backrooms and Airdrop, appear under that card, or in its place when no situation card is active. The status card on the left states both sides' goals (**H** shows or hides it); with a reach-location goal, the runners' line shows a runner their own distance to the target and shows hunters and spectators the nearest runner's distance. The kill feed and point tickets sit at the top right. Waiting to respawn, respawning and elimination each have their own band; the elimination band moves up under the compass rail after 4 seconds and stays there until the round ends.
- **Teammate outline.** During a round, teammates show an outline in their side's colour, also through blocks; it is not shown for a teammate in a Who Are You? fight. It can be turned off on the Display page.
- **Tracking on the compass rail.** Hunters see the tracked runner's direction on the compass rail, marked by the runner's face only; like the compass itself, the rail shows no name or distance. The tracking compass works from anywhere in the inventory. While Silence is active, the runner is in another dimension or no runner can be tracked, the hint chip says so. The tracking compass's name and the target screen opened with a right click show no distance either; the target screen lists the runners nearest first, with their direction.
- **Skin faces.** Online players appear with their own skin's face in the lobby, the console, the result page, the compass rail and target selection. Names without a matching player, including the placeholder names during Who Are You?, keep a face generated from the name.
- **Screen effects.** A kill flashes the killer's view white twice and leaves a lime afterglow. The HUD stays sharp throughout. Turning off **Flash effects** on the Display page, or turning on Minecraft's Hide Lightning Flashes, leaves out the white and the colour.
- **Wildcard reveal.** A rising sound builds under the five-second countdown to a wildcard. When the drawn card turns face up, the world punches in, red and blue trade places for two frames and shards fly off the card; the reveal still lasts under 2 seconds and does not block play. In a narrow window, where the description would cover a panel on the left, it wraps narrower and stays centred under the card, so the kill feed at the top right still fits beside it; only in an even narrower window does it show just right of that panel. With **Flash effects** off, the white and the colour swap are left out; with Interface motion off, the world does not move and no shards fly.
- **Turning points.** The big moments of a round get a band across the upper part of the screen in the style of the round-start band, with a short impact sound: the late stage, the stalemate warning (for the two players concerned), a runner eliminated (seen by everyone, with the number of runners left), the last runner left, the first runner in the Nether, an end portal opened (the side that opened it is told it is marked on the compass rail) and the first runner in the End. The late stage, an elimination, the last runner and the End also punch the world in briefly, without a white flash. A band waits while another band, a wildcard's countdown or reveal, an encounter card's reveal or a drop alert is on screen; one that has waited 15 seconds is left out. When one of these comes in over a band, the band folds at once, and one that had only just come in shows again once the screen is free. The bands keep clear of the duel bar, the encounter strip and the out notice at the top of the screen. Where the wildcard card or the objectives panel on the left reaches the band's height, as in a small window, the band starts to their right. A wildcard's reveal holds the screen from the first frame of its card back: a band on screen and the round-start slam "The hunt begins" go at once, without folding. A drop alert shows below a wildcard's countdown or reveal that is on screen.
- **World effects.** Teleports from Shadow Step and wildcard landings, Drop Bomb fuses, the Last Stand heartbeat and the reason a player glows (a wildcard name or "Killer") are drawn by the mod in the world. Players without the mod still get the previous particles and sounds.
- **Interface text.** The mod's text is shorter and more consistent: short lines no longer end in a full stop and no line uses an exclamation mark. Notice cards in the feed, the rows of the shop's pick list and the notes on the enlarged card wrap onto more lines instead of being cut, and item descriptions in tooltips wrap at a fixed width, so they stay on a narrow screen. The shop lays its items out on wider cards whose names and situation lines wrap, and the description of the item under the mouse wraps onto up to three lines. Lines that strung pieces of information together with middle dots now read as sentences. On the console, a side's goal on the Match page takes a second line when it does not fit on one, the Rules page's segmented buttons give each option room for its whole label and the Display page's switches are narrower so their names show whole; the points shop switch on the Rules page shows only its state, and several English buttons and options have shorter names. Wildcard faces on the Wildcards page and in the lobby are as wide as the language's longest card name needs, a name breaking onto a second line where it has to, so that every name shows whole. In an 854 by 480 window the Rules page shows every text whole: the preset buttons take widths that fit their names, the item drops, the wildcard pace and the draft line take short labels or a short sentence where the full ones do not fit, the switches at the bottom leave out their icons, and limited hunter respawns show the lives as a small number with arrows. In the lobby, the English line and host hint of every step are shorter, a narrow format list shows the description of the format in focus under its rows instead of cutting each one, the settings' tiers take widths that fit their labels, their rows stand closer when there are many and the window is low, and still lower each setting takes one line with its votes as ticks along the tiers' bottom edges; the summary lists as many banned cards as fit and how many more there are, and one row per setting, or a single row saying how many were changed when they do not fit; its other lines take the room they need first, the rows stand closer when space is short and the ban list falls back to a count, so the sides line shows whole in an 854 by 480 window too, as do the English line and host hint of the ready step.

### Points shop

- **Points shop.** Press **B** to spend points earned during the round from kills (5 for a runner, 3 for a hunter, and 2 for every other hunter when a runner dies), advancements, opened supply drops and duels; runners earn 2 points for every 5 minutes alive and hunters 2 for every 5 minutes in the field. Advancement progress is cleared again when the round begins after preparation, so advancements completed during preparation can be completed again for points. A hunter's runner kills pay 5, 4, then 3 points, and the side with fewer players earns 1.5 times the points. The shop sells no weapons or armour, and bought ender pearls make no Eye of Ender. Its 17 items are sold by side: runners get the Decoy Signal, Flashbang, Cloak, Emergency Evac, Extra Life, Team Life and Recall; hunters get the Locator Pulse, Slowing Splash, Chase Swiftness, Raid, Instant Respawn and Rift Tracker; both sides get Wildcard Pick, ender pearls, golden apples and the Supply Flare. Wildcard Pick plays a situation card of the buyer's choice at once; encounter cards are not offered. Every item has a per-round limit, Team Life and the Rift Tracker are sold once per side, and the shop's own items only work in the round they were bought in. Every item says when it helps, and the items that fit the player's situation come first; when one of them is affordable, a hint above the hotbar offers it with what it does and the points the player holds: hold **B** to buy it on the spot, or tap **B** to open the shop with it selected. "Shop hints" on the Display page turns the hints off. Running effects, channels, the Raid warning and the Flashbang's white-out have their own HUD, and every item has its own particles and sounds. Prices and categories can be changed in `config/hunterwildcard.json` and applied with `/hw config reload`.

### Against stalling

- **Stalemate duel.** When the nearest hunter and runner stay within 200 blocks of each other in the Overworld or the Nether for 180 seconds without hurting each other, the two get the same kit (full iron armour, iron sword, shield, bow with 16 arrows and 8 steak) and go to a duel in a floating arena; both are warned 30 seconds before. The count starts again when they fight, when they are more than 200 blocks apart or when someone is in the End; while a situation card is being revealed or runs, the duel waits until it ends.
- In the duel, the two count down for 5 seconds on start pads at opposite sides, then fight for up to 90 seconds; time running out is a draw. While the countdown band shows, the top-left wildcard card folds to its title bar and unfolds once the fight starts. The floor collapses ring by ring, and falling off loses the duel. The loser loses a life but keeps their items and respawns where they stood before the duel; a winning runner gains a life. Both get their own items back when they leave the arena. Everyone else can press **V** to watch from the stands. A win pays 5 points and a loss 2. The duel belongs to neither deck and is never drawn.
- **Late stage.** 45 minutes into a round, the round enters its late stage until it ends: blazes and endermen killed by runners always drop a blaze rod or an ender pearl, the hunters' tracking compasses update every second, and wildcards come twice as often.
- The seconds, blocks and minutes can be changed in `config/hunterwildcard.json` (`stalemateDuelSeconds`, `stalemateDuelBlocks`, `lateGameMinutes`); 0 seconds or 0 minutes switches that part off.

### Death drops and disconnects

- **Three death drop settings.** Death drops on the Rules page now offer Drop, Partial and Keep instead of Drop and Keep, set for each side; both start at Drop. With Partial, half of the slots holding items (armour and offhand included) drop, picked at random, and the rest stays with the player after respawning. Runners always keep blaze rods, blaze powder, ender pearls and eyes of ender; a hunter's ender pearls may drop, the tracking compass never does. The share and the items always kept can be changed in `config/hunterwildcard.json` (`deathDropPartialPercent`, `runnerDeathKeepItems`, `hunterDeathKeepItems`); Keep and Drop from older config files carry over.
- **Held seats.** A participant who loses the connection no longer leaves their side at once: the seat is held for 5 minutes, with side, lives left, the respawn wait, the items kept from a death and the kill record as they were, and reconnecting within that time puts them back on their side. While a seat is held, a side whose members are all offline does not lose; once the time runs out, the player leaves their side and the win conditions are checked again. A runner who disconnects within 15 seconds of a hunter's hit counts as dead, and the kill goes to that hunter. While the seat is held, the console's Match page lists the player with the time left and their teammates' status card counts it down; losing the connection, reconnecting and the release of the seat each show a card at the top right. The grace time can be changed in `config/hunterwildcard.json` (`reconnectGraceSeconds`); 0 holds no seats.

### Wildcards

- **Two decks.** The wildcards come in two decks, 22 cards in all. The 12 situation cards are drawn on the wildcard pace and apply to every player; the 10 encounter cards are drawn on the spot when a hunter and a runner see each other within the trigger distance or trade hits, and apply only to the players of that fight. The Rules page has a new **Encounters** switch, on by default; with it off, only situation cards are drawn. The arrows on the switch set the trigger distance. Encounter cards are tagged on the Wildcards page and in the lobby, and their hover description states whom they apply to.
- Compared with 1.4.6, Backstab, Vampire, Fragile, Explosive Death, Key Scramble, Light Load, Stay Away!, Space Shift, Tiny Players, Flash, Hunger Chase, Still Glow, Block Decay and Portals are removed; Hurt Teleport is folded into Shadow Step and Chain Mining into Harvest, Hunter Radar becomes Exposure and Pearl Frenzy becomes Breakaway. New are Rubber Band, Airdrop, Signpost, Deadline, Harvest, Regroup, Bounty, Silence, Loaner Gear and Underdog.
- Situation cards: Supply Drop, Airdrop, Signpost, Deadline, Harvest, Rubber Band, Exposure, Regroup, Bounty, Silence and the big events World Tilt and Backrooms. Encounter cards: Wind Charge Brawl, Who Are You?, Sneak Vanish, Drop Bomb, Loaner Gear, Last Stand, Shadow Step, Weapon Overheat, Underdog and Breakaway.
- **Fights.** When a hunter and a runner see each other within the trigger distance (24 blocks by default), or one hurts the other from any distance, a fight starts and an encounter card is drawn. Seeing each other is checked once a second; blocks in the way or an Invisibility effect count as not seeing. Its members are the two players involved and every participant within 32 blocks of either of them at the start; a participant who later sees a member of the other side within the trigger distance or trades hits with one joins midway, and a member more than 64 blocks from every member of the other side leaves the fight, and the items and effects the card gave them are taken back at once. The fight ends when the sides have neither hurt nor seen each other within the trigger distance for 20 seconds, are more than 64 blocks apart, one side has nobody left in the field, or it has lasted 90 seconds; no new fight starts for 90 seconds afterwards. No fight starts while a stalemate duel is being revealed or fought, and a duel that begins ends the running fight. Only one fight runs at a time; the same encounter card is never drawn twice in a row, and the more often a card has come up in the round, the less weight it has. The blocks and seconds can be changed in `config/hunterwildcard.json` (`encounterTriggerBlocks`, `encounterCalmSeconds`, `encounterSeparationBlocks`, `encounterJoinRadiusBlocks`, `encounterCooldownSeconds`, `encounterMaxSeconds`); the trigger distance can also be set on the Rules page and never exceeds the join distance.
- **Fight prompts.** When a player joins a fight, a magenta slab with the encounter card's name slides in across the upper part of the screen, below a situation card that is being revealed at the same time. A player waiting to respawn does not get it. In a narrow window, the slab lands just right of the panels on the left instead of covering them. During the fight, a strip under the compass rail shows the card's name, both sides' faces (hunters in red frames, runners in blue ones, yourself in white) and the time until the fight ends; the fuse under it shrinks over time, turns magenta in its last 5 seconds, fills again at every exchange of hits and stays full while the sides see each other within the trigger distance. While Underdog boosts your side, a line under the strip says so. When the fight ends, the strip briefly shows why. Players outside the fight only get a chat line; the result page's timeline records the card drawn for each fight.
- **Exposure.** Replaces Hunter Radar. When the card starts and every 30 seconds after, the runners are scanned: each runner's real position at that moment, whatever Decoy Signal they placed, is marked on the hunters' compass rail with a hollow blue diamond and the runner's name until the next scan, and a sweep of light crosses the rail at every scan. A scanned runner sees magenta brackets flash in the corners of the screen, their own marked position in magenta on their compass rail and the time to the next scan in the hint chip; runners in another dimension appear as a count in the hunters' hint chip. While the card is in effect no runner can use a Cloak (the item is kept), and a runner cloaked when it starts becomes visible at once.
- **Regroup.** 5 seconds after the card starts, the runners are teleported to the runner furthest along the route, and the hunters to the hunter nearest a runner. The meeting point is marked on the side's compass rail beforehand with a lime square and the name of the player to meet, and the hint chip counts down to the teleport. A side with fewer than 2 players in the field is not moved; players already within 8 blocks of the meeting point or in an arena stay where they are.
- **Bounty.** A random runner has a bounty on them for 120 seconds: their live position is marked on every other player's compass rail with their face in a magenta frame, their name and distance, and a magenta border pulses around the edges of their own screen. If they survive the bounty they gain an extra life; if they die during it, the bounty is claimed and the card ends at once. The runner with the bounty cannot use a Cloak while it lasts (the item is kept), and is visible at once if cloaked when it starts.
- **Silence.** While the card runs, the hunters' tracking compasses stop pointing at runners, the compass rail shows no tracked target and fills with noise, the hint chip shows **Silenced** and hunters cannot choose a target; the compasses do not point at a runner's Decoy Signal either, and no Decoy Signal can be placed (the item is kept); everything returns as soon as the card ends.
- **Encounter card scope.** Encounter cards apply only to the members of the fight; when a member leaves or the fight ends, the items handed out are taken back and the effects cleared. Underdog now sums the health (absorption included) of each side's players in the fight; the side 4 or more points behind gets Resistance II and Strength II until it draws level. Breakaway replaces Pearl Frenzy: every runner in the fight, including those who join midway, gets 2 temporary ender pearls, taken back when the fight ends; they cannot be stored in containers or crafted into eyes of ender. Loaner Gear swaps members' armour below diamond for temporary diamond armour, adds a Sharpness III diamond sword and gives the original gear back on leaving the fight.
- **Adaptive draw** on the Rules page is on by default. When exactly one side is behind, cards leaning towards it weigh 3 times as much and cards leaning towards the other side a quarter, in both decks. Once the situation cards drawn in the round lean towards one side 2 cards more than towards the other, that side's situation cards weigh a quarter until the count is level again. World Tilt and Backrooms are big events: they are drawn less often, at most once per round, and never while someone is in the End.
- Each situation card is drawn at most once per cycle; once every drawable situation card has come, a new cycle starts.
- Rebalanced: Shadow Step dodges a hit and blinks 6–16 blocks away, with 3 dodges each and one back every 20 seconds. Last Stand starts once an enemy player brings you to 4 hearts or less and makes you glow; it no longer kills in one blow but doubles your melee damage on enemy players and mobs (configurable), not on the Ender Dragon. Sneak Freeze is renamed Sneak Vanish and lets you move while sneaking; it lasts up to 5 seconds with a 15-second cooldown. Weapon Overheat only builds heat when attacking players.
- Supply Drop chests glow gold through walls and list their best items on the HUD; the loot leans towards speedrun items and gear, and every player in the drop's dimension gets a Parachute during the warning. During Harvest, mining an ore also breaks the connected ore of the same kind (diagonal neighbours included, up to 64 blocks), and iron, gold and copper ore drop ingots, with Fortune applying as usual. Every block wears the tool and mining stops when the tool breaks; blocks within spawn protection or beyond the world border are skipped, and the extra blocks drop enchanted loot and experience as normal mining does.
- The Airdrop Beacon, the Guiding Eye and the Parachute are now the mod's own items, each with its own texture and a tooltip that says what it does; the Guiding Eye no longer behaves like a vanilla Eye of Ender.
- **Fixes.** Drop Bomb arms only items thrown with **Q** or dragged out of the inventory, so overflow from a full inventory no longer explodes, and its blasts no longer destroy item frames, paintings, armour stands or minecarts. World Tilt knockback follows the player's own tilted frame. Wildcard sounds meant for one player now reach that player instead of only the players around them. Items handed out by wildcards no longer complete item advancements or earn points for them, and the recipe book neither counts nor moves them.
- With a full inventory, hunters no longer get a new tracking compass dropped at their feet on every refresh; only one is kept nearby. When no runner can be tracked, the compass clears its target and spins instead of pointing at the last position.

### Updating

Install the 2.0 file for your exact Minecraft version on both the client and the server, plus matching **Fabric API** and **Fabric Loader 0.19.3+**; 26.x requires **Java 25**. 2.0 uses network protocol 10 and cannot be mixed with 1.4.6 or earlier: update every client and the server together and remove older copies of this mod. Existing rule values are kept and new fields receive defaults; the settings of removed wildcards are no longer used.

## 简体中文

仅适用于 Minecraft **26.1–26.2**；1.21.x 保持 1.4.6。

2.0 重做菜单与 HUD，新增开局大厅、新手引导与积分商城；外卡拆为定时抽取的局势卡与交战时抽取的交战卡两套，共 22 张。

### 开局

- **开局大厅**：管理员在控制台「对局」页单击「发起开局」，或执行 `/hw lobby open` 后，世界中所有玩家同时进入开局大厅，大厅开启期间加入的玩家同样进入。大厅分五步：选阵营、赛制、禁用外卡、关键参数（准备时间、逃亡者生命、外卡节奏与外卡时长，限时生存赛制另有世界边界半径）与就绪确认。成员投票仅供参考，由发起开局的管理员（房主）逐步决定，房主也可直接采用票数最多的选项。房主离线时由另一位在线管理员接管；没有在线管理员时，大厅关闭。
- 每名成员至多投票禁用 5 张外卡，房主禁用不限张数。大厅中禁用的外卡只在本局不出现，下一局恢复。`/hw start` 仍可跳过大厅直接开局。
- 大厅开启后先播放进入动画：中线展开为色带，两侧阵营色块滑入，随后画面沿中线上下分开，大厅在其后搭建；单击可直接跳到分开阶段。禁用外卡步骤中，鼠标悬停在外卡上时显示完整说明，倾向条显示剩余外卡的整体倾向。房主不参与投票，也不计入就绪人数；成员全部就绪后，单击「开始对局」即开始倒计时。
- **开局画面**：倒计时由独立的开局画面覆盖大厅：两侧阵营斜板飞入并列出成员，中间显示倒计时数字，下方列出赛制、禁用外卡与各项参数。单击「中止倒计时」返回大厅。开局时画面显示「对局开始」，随后向中线收拢关闭。
- **开局起点**：对局以发起者所在位置为起点，发起者为大厅的房主或执行 `/hw start` 的玩家。全体参赛者传送到起点并朝向一致，背包、盔甲栏、副手、合成格与光标上的物品全部清空，饥饿值与饱和度恢复为新玩家的 20 与 5，末影箱不受影响。发起者在空中、骑乘、处于岩浆或细雪中、卡在方块内或处于旁观模式时，取其所在列最近的安全地面。从服务器控制台或命令方块发起、房主已离开、发起者位于后室或决斗擂台、所在列没有安全地面时，以主世界出生点的地面为起点，并向全体玩家提示。
- **准备阶段围栏**：准备阶段全体猎人共用一个以起点为中心的围栏，取代原来的粒子圈：红色立柱、警示斜纹带与光幕自地面升起，猎人靠近边缘时附近光幕升高变亮，触边时触点泛白，准备结束时依次沉下。准备阶段中途加入的猎人受同一围栏约束；未安装本模组的玩家仍看到原粒子圈。
- **新手引导**：玩家第一次进入装有本模组的世界时，先播放一段开场动画，再进入五步动手引导：选阵营、完成一段追逐小游戏、抽一张外卡、按下三个按键、了解如何开局。对局进行中不打开。随时可按 **Esc** 跳过；在「显示」页单击「重看新手引导」可再看一遍。

### 控制台与 HUD

- **主界面**：Minecraft 主界面改用模组样式。游戏启动时，加载画面的 Mojang 标志随音乐分三拍碎开，碎块聚成模组标志并落地；随后画面逐拍推近，按钮轮廓依次描出，音乐正式开始时按钮每半拍落下一行。单击或按任意键可直接跳到最终画面；之后再回到主界面时从按钮落下开始。标志落地与音乐正式开始时各有一帧反白画面，关闭「闪光效果」后不显示。鼠标所指的按钮整块高亮。原版按钮与键盘操作保持不变。在「显示」页关闭「模组主界面」可恢复原版主界面；关闭「界面动效」时，主界面直接显示最终画面。
- 标题标志改为 MANHUNT 方块立体字与 WILDCARD 卡片，模组图标随之重绘。
- **控制台**：按 **M** 打开新控制台，取代原来的对局、规则与外卡菜单。五个页面可在左侧导航或按 **Tab** 切换；所有玩家均可查看，管理员可以修改。
- 「对局」页为对阵台：猎人在左、逃亡者在右，每行显示一名成员的状态与剩余生命，上方大字为当前阶段的计时。「规则」页每一栏先写明该方的获胜条件，再列出生命、复活与死亡掉落等设置；提供经典玩法、经典追龙、限时生存与收集竞赛四种赛制，外卡节奏可选舒缓、标准、密集、关闭或自定义。修改先存为草稿，单击「应用」后生效；多名管理员同时修改时不会互相覆盖。
- **更多设置**：「规则」页标题栏右侧新增「更多设置」，列出原先只能在配置文件中修改的数值，分为三组：外卡时长（抽卡间隔、外卡持续时间，以及悬赏、限时任务、后室、交战与决斗各自的时长）、边界与范围（限时生存的世界边界、猎人准备边界、到达判定半径、随机复活位置与距离）、复活与对局节奏（双方复活等待、猎人每次死亡追加的等待、掉线保留席位、部分掉落比例、僵持决斗、收束阶段、追踪指南针刷新）。鼠标悬停于名称时显示说明。修改抽卡间隔或外卡持续时间后，外卡节奏变为自定义；外卡关闭时这两项不可修改。各项默认值与原先相同；世界边界与猎人准备边界在开局时设置，对局进行中不可修改，其余各项在对局中修改后即时生效。决斗时长原为固定的 90 秒，现可调整（配置文件中为 `duelFightSeconds`）。超出允许范围的数值由服务器限制在范围内。
- 「外卡」页为卡组，单击卡牌即可启用或停用。倾向条显示整副牌的倾向，可按牌组（局势卡、交战卡）或倾向筛选，鼠标悬停时在旁显示放大的牌面与完整说明。「显示」页只影响本机，包括 HUD 缩放、背景透明度、屏幕边距、反馈停留时间，以及界面动效、闪光效果、状态卡、队友轮廓与模组主界面开关，右侧实时预览。对局结束后，「结算」页以时间轴回放外卡、击杀与出局，并显示本局最佳玩家与每名玩家的本局购买。
- **调试页**：执行 `/hw debug true` 后，管理员的控制台出现「调试」页，分为五类：除对自己测试外卡或直接开始决斗外，还可预览画面效果、界面提示、世界特效与音效。预览只在本机播放。
- **HUD**：屏幕顶部的罗盘条标出补给空投、空降落点、「到达指定地点」的目标点与「暴露」「悬赏」「会师」标出的位置，以及本方队友（头像与距离）和本方经过或激活的传送门（下界传送门的两端与末地传送门，附距离）；队友激活末地传送门时，本方玩家另收到聊天提示。抽中的外卡先落下并翻面，写明名称、倾向与效果，生效后缩到左上角并显示剩余时间。「移形换影」「潜行隐身」「背水一战」「武器过热」的读条，以及「地动山摇」「后室」「空降」的倒计时条显示在该卡片下方；没有局势卡生效时，显示在卡片的位置。左侧状态卡写明双方目标（按 **H** 显示或隐藏）；胜利条件为「到达指定地点」时，逃亡者一行对逃亡者显示其本人与目标点的距离，对猎人与旁观者显示离目标点最近的逃亡者的距离。右上角为击杀播报与积分票根。复活等待、复活与出局各有专用横幅；「已出局」横幅显示 4 秒后收到罗盘条下方，保留至本局结束。
- **队友轮廓**：对局中队友以本方颜色显示轮廓，隔着方块亦可看见；处于「你是谁？」交战中的队友不显示轮廓。可在「显示」页关闭。
- **罗盘条追踪**：猎人可在罗盘条上看到追踪目标的方向，只以其头像标出；与指南针一样，不显示名字与距离。追踪指南针放在背包任意位置即可生效。「静默」生效、目标位于其他维度或当前没有可追踪的逃亡者时，由提示条说明。追踪指南针的名称与右键打开的目标选择界面同样不显示距离，目标选择界面按远近顺序列出逃亡者及其方向。
- **皮肤头像**：大厅、控制台、结算页、罗盘条与目标选择界面中的在线玩家显示其皮肤头像。找不到对应玩家的名字，包括「你是谁？」期间的占位名字，仍显示按名字生成的头像。
- **画面效果**：击败对手时，击杀者的画面连闪两次白光并留下青柠色余光。HUD 始终保持清晰。在「显示」页关闭「闪光效果」，或开启原版「隐藏闪电闪烁」时，不再闪白与变色。
- **外卡揭示**：抽卡前 5 秒的倒计时期间加入逐渐升高的铺垫音。卡牌翻到正面时，世界画面向内冲击，红蓝两色互换两帧，卡片碎片向外飞散；揭示全程仍不超过 2 秒，不影响操作。画面较窄、说明框会遮挡左侧面板时，说明框收窄并保持在卡牌正下方，右上角的击杀播报仍可在其右侧显示；画面更窄时，说明框改在左侧面板右侧显示。关闭「闪光效果」时不再闪白与互换颜色；关闭「界面动效」时画面不再冲击，也不飞出碎片。
- **重大节点**：对局中的重大节点以横贯画面上部的横幅提示，样式沿用开局横幅，并配有短促的音效：进入收束阶段、僵持警告（仅提示相关的两名玩家）、逃亡者出局（全场可见，并显示剩余逃亡者人数）、仅剩最后一名逃亡者、首名逃亡者进入下界、末地传送门激活（激活的一方另获提示：位置已标注在罗盘条上）、首名逃亡者进入末地。进入收束阶段、逃亡者出局、仅剩最后一名逃亡者与进入末地时，世界画面另向内冲击，不闪白。其他横幅、外卡倒计时与揭示、交战卡揭示或空投提示占据画面时，节点横幅依次等待，等待超过 15 秒的不再显示；节点横幅显示期间出现上述内容时，节点横幅随即收起，刚出现不久的在画面空出后重新显示一次。节点横幅不遮挡屏幕顶部的决斗计时条、交战条与出局提示。左侧的外卡卡片或目标面板与横幅位于同一高度时（例如小窗口下），横幅自其右侧开始。外卡揭示自卡背落下的第一帧起即占据画面，正在显示的节点横幅与开局的「追猎开始」字样随即撤下，不播放收起动画。空投提示出现时，若外卡倒计时或揭示正在显示，空投提示排在其下方。
- **世界特效**：「移形换影」与外卡落点传送的光效、「掉落物炸弹」的引信、「背水一战」的心跳脉冲，以及玩家发光的原因（外卡名称或「击杀者」）改由模组在世界中绘制。未安装本模组的玩家仍收到原来的粒子与声音。
- **界面文字**：精简全模组文案并统一用词：界面短句句末不加句号，不再使用感叹号；命数统一写作「生命」「N 条生命」，血量统一写作「生命值」。右侧通知卡片、商城选择界面的各行与放大卡牌中的说明过长时换行显示，不再截断；物品提示框中的说明按固定宽度换行，窄屏下不再超出屏幕。商城的商品卡片加宽，商品名与适用时机过长时换行显示；鼠标所指商品的说明至多分三行显示。以「·」拼接多项信息的文案改为完整的句子。控制台对局页的阵营目标一行放不下时分两行显示，规则页的分段按钮按各选项文字长度分配宽度，显示页的开关控件收窄、开关名称完整显示；规则页积分商城开关只显示启用状态，英文界面中部分按钮与选项改用较短的名称。外卡页与开局大厅的卡面按当前语言最长的卡名加宽，卡名过长时分两行显示，各卡名均完整显示。规则页在 854×480 窗口中，赛制按钮按名称长度分配宽度，背包三档、外卡节奏与草稿栏放不下时改用短标签或短句，底部开关省去图标，猎人有限复活的次数改用小号数字，各项文字均完整显示。同一窗口中，显示页的设置名称放不下时设置栏加宽、预览缩小；结算页的玩家名称或「本局购买」列标题放不下时不显示「最佳」卡片，玩家表格占用整行宽度。外卡页鼠标所指卡牌的放大卡面显示在草稿栏之上，说明较长时不再被草稿栏的按钮遮挡。开局大厅英文各步骤的说明与房主提示改用较短的说法；赛制列表较窄时，各行不再显示截断的说明，改为在列表下方完整显示所指赛制的说明；参数档位按文字长度分配宽度，参数较多而窗口较低时各行收窄，仍放不下时每项参数改为单行显示，票数以档位底边的刻度表示；就绪步骤的总结列出容得下的禁用外卡，并注明其余张数，各项参数逐行列出，放不下时合并为一行，写明已调整的项数；总结其余各行优先获得所需行数，空间不足时行距收窄、禁用外卡改为只写张数，854×480 窗口中阵营人数与英文就绪步骤的说明、房主提示亦完整显示。

### 积分商城

- **积分商城**：按 **B** 打开。积分在对局中通过击杀（击杀逃亡者 5 分、击杀猎人 3 分，逃亡者死亡时其余猎人各得 2 分）、完成进度、开启补给空投与决斗获得；逃亡者每存活 5 分钟、猎人每在场 5 分钟各得 2 分。准备阶段结束、对局正式开始时再次清空成就进度，准备阶段完成的成就可在对局中重新完成并获得积分。同一名猎人在一局内击杀逃亡者，所得积分依次为 5、4、3；人数较少的一方获得的积分乘以 1.5。商城不出售武器与护甲，购买的末影珍珠不能合成末影之眼。17 件商品按阵营出售：逃亡者可购买假信号、闪光弹、隐匿、紧急撤离、个人续命、全队续命与召回队友；猎人可购买定位脉冲、减速药水、追击迅捷药水、突袭、立即复活与跨维度追踪器；双方均可购买指定外卡、末影珍珠、金苹果与空投信号弹。指定外卡从可抽取的局势卡中任选一张立即触发，交战卡不在可选之列。每件商品每局有购买上限，全队续命与跨维度追踪器每队限购一次，专属道具只在购买当局有效。每件商品均写明适用时机，符合当前处境的商品排在前列；其中有积分足以购买的商品时，快捷栏上方显示提示并列出其效果与当前持有的积分：长按 **B** 直接购买，短按 **B** 打开商城并选中该商品。在「显示」页关闭「商店提示」后不再提示。生效中的效果、引导、突袭预警与闪光弹致盲均有专属 HUD，每件道具使用时有对应的粒子与音效。价格与分类可在 `config/hunterwildcard.json` 中修改，执行 `/hw config reload` 后生效。

### 防止拖延

- **僵持决斗**：最近的猎人与逃亡者在主世界或下界相距 200 格以内、连续 180 秒互不造成伤害时，二人换上同一套装备（全套铁甲、铁剑、盾、弓与 16 支箭、8 块牛排）进入悬浮擂台决斗；计时结束前 30 秒双方收到提醒。双方交手、相距超过 200 格或有人进入末地时重新计时；有局势卡正在揭晓或生效时，决斗推迟到其结束后。
- 决斗中，两人在两侧出生台上倒计时 5 秒，随后最多交战 90 秒，超时为平局。倒计时横幅显示期间，左上外卡卡片收起说明、只留标题栏，开打后重新展开。擂台地面逐圈塌落，掉下即判负。败者失去 1 条生命，但保留物品并在决斗前的位置复活；逃亡者获胜时增加 1 条生命。离开擂台时两人取回原有物品。其他玩家可按 **V** 进入看台观战。胜者得 5 分，败者得 2 分。决斗不属于任何一套外卡，不会被抽出。
- **收束阶段**：对局进行 45 分钟后进入收束阶段，持续至本局结束：逃亡者击杀的烈焰人必定掉落烈焰棒、末影人必定掉落末影珍珠，猎人的追踪指南针每秒刷新，外卡间隔减半。
- 秒数、距离与分钟数可在 `config/hunterwildcard.json` 中调整（`stalemateDuelSeconds`、`stalemateDuelBlocks`、`lateGameMinutes`），秒数或分钟数设为 0 即关闭该项。

### 死亡掉落与掉线

- **死亡掉落三档**：规则页的死亡掉落由「掉落」「保留」两档改为「掉落」「部分」「保留」三档，双方分别设置，默认均为「掉落」。选择「部分」时，从有物品的格子（含盔甲栏与副手）中随机选取一半掉落，其余物品复活后仍在身上；逃亡者的烈焰棒、烈焰粉、末影珍珠与末影之眼始终保留，猎人的末影珍珠可能掉落，追踪指南针不会掉落。掉落比例与始终保留的物品可在 `config/hunterwildcard.json` 中调整（`deathDropPartialPercent`、`runnerDeathKeepItems`、`hunterDeathKeepItems`）；旧配置中的「保留」与「掉落」原样沿用。
- **掉线保留席位**：参战玩家断开连接后不再立即移出阵营，席位保留 5 分钟，阵营、剩余生命、复活等待、死亡时保留的物品与击杀记录均不变，期间重新连接即回到原阵营继续对局。保留期间，一方成员全部离线不判负；超过保留时间仍未重新连接的，移出所在阵营，再按胜负条件判定。逃亡者在受到猎人攻击后 15 秒内断开连接的，按死亡处理，击杀记给该猎人。保留期间，控制台对局页列出该玩家及剩余保留时间，同阵营玩家的状态卡显示倒计时；断开连接、重新连接与席位释放时，右上角均有提示。保留时间可在 `config/hunterwildcard.json` 中调整（`reconnectGraceSeconds`），设为 0 即不保留席位。

### 外卡

- **两套外卡**：外卡分为局势卡与交战卡两套，共 22 张。局势卡 12 张，按外卡节奏定时抽取，对全体玩家生效；交战卡 10 张，在猎人与逃亡者于触发距离内互相看见或交手时当场抽取，只对这场交战的玩家生效。规则页新增「交战卡」开关，默认开启；关闭后只抽局势卡；开关上的箭头可调整触发距离。外卡页与开局大厅的牌面标出交战卡，悬停说明写明其生效范围。
- 与 1.4.6 相比，删除回头杀、吸血鬼、小心翼翼、死亡爆炸、受伤乱键、轻装上阵、别过来！、空间波动、全体变小、闪电侠、饥饿追逐、静止发光、方块腐化与传送门；受伤瞬移并入移形换影，连锁挖矿并入丰收，猎人雷达改为暴露，珍珠狂潮改为脱身。新增橡皮筋、空降、路标、限时任务、丰收、会师、悬赏、静默、临时装备与不屈。
- 局势卡：补给空投、空降、路标、限时任务、丰收、橡皮筋、暴露、会师、悬赏、静默，以及大事件「地动山摇」「后室」。交战卡：风弹乱斗、你是谁？、潜行隐身、掉落物炸弹、临时装备、背水一战、移形换影、武器过热、不屈、脱身。
- **交战**：猎人与逃亡者在触发距离内互相看见（默认 24 格），或一方在任意距离对另一方造成伤害时，开始一场交战并抽取一张交战卡。是否互相看见每秒检查一次，方块遮挡视线或带有隐身效果时不算看见。交战成员为双方当事人，以及开始时距其中一人 32 格以内的参赛者；此后在触发距离内与对方成员互相看见或互相造成伤害的参赛者中途加入，与对方全部成员相距超过 64 格的成员离开交战，交战卡发给该成员的物品与效果随即收回。双方连续 20 秒既未互相造成伤害、也未在触发距离内互相看见，或双方已相距超过 64 格、一方已无在场玩家、交战满 90 秒时，交战结束，此后 90 秒内不会开始新的交战。僵持决斗揭示或进行期间不会开始交战，决斗开始时正在进行的交战随即结束。同一时间只进行一场交战；同一张交战卡不会连续抽出，本局抽出次数越多的交战卡抽中权重越低。距离与秒数可在 `config/hunterwildcard.json` 中调整（`encounterTriggerBlocks`、`encounterCalmSeconds`、`encounterSeparationBlocks`、`encounterJoinRadiusBlocks`、`encounterCooldownSeconds`、`encounterMaxSeconds`）；触发距离亦可在规则页调整，不得超过加入交战的距离。
- **交战提示**：玩家加入交战时，画面上部滑入品红色的交战卡揭示条，写明卡名；局势卡正在揭示时，揭示条显示在其下方；等待复活的玩家不显示该揭示条。画面较窄时，揭示条改在左侧面板右侧显示，不遮挡面板。交战期间，罗盘条下方显示交战条：卡名、双方头像（猎人红框、逃亡者蓝框、本人白框）与距交战结束的倒计时；其下的引线随时间缩短，最后 5 秒变为品红，每次交手重新充满，双方在触发距离内互相看见期间保持充满。「不屈」为本方生效时，交战条下方另显示一行提示。交战结束时，交战条处短暂显示结束原因。交战以外的玩家只收到聊天提示；结算页时间轴记录每次交战抽中的卡。
- **暴露**：取代猎人雷达。外卡开始时及此后每 30 秒扫描一次，各逃亡者当时的真实位置（不受假信号影响）以蓝色空心菱形与名字标在猎人的罗盘条上，保留至下一次扫描，每次扫描时罗盘条上扫过一道光。被扫描的逃亡者屏幕四角闪现品红色括号，其罗盘条以品红色标出自己被标记的位置，提示条显示距下次扫描的时间；位于其他维度的逃亡者以人数显示在猎人的提示条中。外卡生效期间逃亡者不可使用隐匿（道具保留），外卡开始时正在隐匿的逃亡者随即现形。
- **会师**：外卡开始 5 秒后，逃亡者传送至路线进度最快的逃亡者身边，猎人传送至距逃亡者最近的猎人身边。集合点提前以青柠色方块与集合对象的名字标在本方罗盘条上，提示条显示传送倒计时。在场不足 2 人的一方不予传送；已在集合点 8 格内或位于擂台的玩家不予传送。
- **悬赏**：随机一名逃亡者被悬赏 120 秒，其实时位置以品红框头像、名字与距离标在其他所有玩家的罗盘条上；被悬赏的逃亡者屏幕四周显示品红色边框，周期性闪亮。该逃亡者存活至悬赏结束时获得 1 条额外生命；期间阵亡则悬赏被领取，外卡立即结束。被悬赏的逃亡者在悬赏期间不可使用隐匿（道具保留），悬赏开始时正在隐匿的随即现形。
- **静默**：外卡持续期间，猎人的追踪指南针不再指向逃亡者，罗盘条不再显示追踪目标并出现噪点，提示条显示「静默」，猎人不能选择追踪目标，指南针也不指向逃亡者放置的假信号，期间也不可放置假信号（道具保留）；外卡结束后立即恢复。
- **交战卡的生效范围**：交战卡只对交战成员生效；成员离开交战或交战结束时，发放的物品收回，效果清除。「不屈」改为交战双方分别计算在场玩家的生命值总和（含伤害吸收），落后 4 点及以上的一方获得抗性提升 II 与力量 II，追平后移除。「脱身」取代珍珠狂潮：交战中的逃亡者各获得 2 枚临时末影珍珠，中途加入的逃亡者同样获得，交战结束后收回；临时珍珠不得存入容器，亦不得用于合成末影之眼。「临时装备」将交战成员低于钻石级的护甲换为临时钻石护甲，另发一把锋利 III 钻石剑，离开交战时归还原装备。
- **按局势抽卡**：规则页新增此开关，默认开启。只有一方落后时，利于该方的外卡抽中权重乘 3，利于另一方的乘 0.25，局势卡与交战卡均按此计算。本局已抽出的局势卡中，利于某一方的比利于另一方的多 2 张时，该方局势卡的权重乘 0.25，直至双方张数持平。「地动山摇」「后室」为大事件：抽中概率较低，每局最多一次，有人在末地时不会抽出。
- 每张局势卡在一轮中只抽出一次，所有可抽的局势卡都抽过后开始新一轮。
- 数值与规则调整：「移形换影」改为受到伤害时闪避并传送到 6～16 格外，每人 3 次，每 20 秒恢复 1 次。「背水一战」在被敌方玩家打到 4 颗心及以下时触发并持续发光；不再一击必杀，改为近战攻击敌方玩家与其他生物的伤害提高至 2 倍（可配置），对末影龙无效。「潜行冻结」更名为「潜行隐身」，潜行期间可移动；每次最多 5 秒，冷却 15 秒。「武器过热」只在攻击玩家时积累热量。
- 「补给空投」的箱子金色发光、隔墙可见，HUD 显示箱内高价值物资；物资以通关物品与装备为主，预告期间空投所在维度的每名玩家获得一个跳伞。「丰收」期间挖掘矿石时，相连的同种矿石一并破坏（斜向相连亦计入，最多 64 块），铁、金、铜矿直接掉落锭，时运照常生效；每块消耗工具耐久，工具损坏即停止，跳过出生点保护范围与世界边界外的方块，额外破坏的方块与正常挖掘一样计算附魔掉落与经验。
- 空降信标、指路之眼与跳伞改为模组专用物品，各有独立贴图与说明效果的物品提示；指路之眼不再具有原版末影之眼的行为。
- **修复**：「掉落物炸弹」只武装按 **Q** 键或拖出界面丢出的物品，背包已满时溢出的物品不再爆炸，爆炸不再炸毁展示框、画、盔甲架与矿车。「地动山摇」期间的击退改按玩家自身倾斜后的方向计算。外卡发给单个玩家的提示音改为由本人听到，不再只有周围玩家听到。外卡发放的物品不再完成「获得物品」类进度，也不再因此获得积分；合成书不再计入或移动外卡发放的物品。
- 背包已满时，猎人脚边不再随每次刷新掉落新的追踪指南针，只保留一个。没有可追踪的逃亡者时，指南针清除目标并转动，不再指向最后的位置。

### 更新

客户端与服务器都安装对应精确 Minecraft 版本的 2.0 模组包，同时安装匹配的 **Fabric API** 和 **Fabric Loader 0.19.3+**；26.x 使用 **Java 25**。2.0 的网络协议为第 10 版，不能与 1.4.6 及更早版本混用：所有客户端与服务器须同时更新，并移除旧模组包。已有规则值保留，新增项使用默认值；已删除外卡的设置项不再使用。

## 1.4.6

## English

Manhunt Wildcard now supports every stable Minecraft release from **1.21.1 through 26.2** on **Fabric**: 1.21.1–1.21.11, 26.1, 26.1.1, 26.1.2 and 26.2. Each Minecraft version has its own download.

- Add ten backports for Minecraft **1.21.1–1.21.10**, retaining the 28 wildcards, team objectives, preparation rules, configurable loot, bilingual menu and HUD.
- Adapt networking, inventory components, advancement resets, respawning, spectator cameras, world generation, rendering and input to each supported API family.
- Preserve safe Nether portal destinations, Overworld respawns after Nether/End deaths, temporary-pearl cleanup and configurable blaze rod drops.
- Preserve teammate spectating while waiting to respawn and free spectator flight after elimination, with **Z / X** target switching.
- Backport rotated gravity, collision, jumping, swimming and diving for World Tilt, alongside the editable time fields and menu fixes.
- Correct background blur ordering on 1.21.1–1.21.5 so menu text and panels remain sharp.
- Fix legacy keybinding conflicts so spectator switching still works when Minecraft's default creative-toolbar shortcuts share the same key.
- Hide the vanilla locator-bar setting before Minecraft 1.21.6, where that feature does not exist. Supply drops use a trident instead of the diamond spear on versions before 1.21.11; copper equipment is only considered where Minecraft includes it.
- Expand the build matrix, release packaging and English-first documentation to all fifteen targets.

**Installation:** use the file for your exact Minecraft version on both the client and server, plus matching **Fabric API** and **Fabric Loader 0.19.3+**. Minecraft 1.21.x requires **Java 21**; 26.x requires **Java 25**. Remove older copies of this mod. These downloads do not allow clients and servers on different Minecraft versions to join each other.

## 简体中文

Manhunt Wildcard 现已支持 **1.21.1 至 26.2 的全部正式版本**，加载器为 **Fabric**：1.21.1–1.21.11、26.1、26.1.1、26.1.2、26.2。每个游戏版本提供独立下载包。

- 新增 **1.21.1–1.21.10** 十个向下兼容构建，保留 28 张外卡、阵营目标、准备阶段规则、可配置掉落、双语菜单与 HUD。
- 分别适配各版本的网络、物品组件、成就重置、复活、观战相机、世界生成、渲染和输入 API。
- 保留地狱传送门安全落点、地狱/末地死亡回主世界、临时珍珠回收和烈焰棒掉落概率设置。
- 保留等待复活时跟随队友、出局后自由观察，以及 **Z / X** 切换目标。
- 将地动山摇的旋转重力、碰撞、跳跃、游泳和下潜，以及时间输入和菜单修复移植到旧版。
- 修正 1.21.1–1.21.5 的背景模糊顺序，保持菜单文字和面板清晰。
- 修复旧版按键冲突：观战切换与原版创造模式工具栏快捷键使用相同按键时仍可触发。
- 1.21.6 之前没有原版定位栏，因此隐藏对应设置；1.21.11 之前补给中的钻石矛改用三叉戟，仅在原版存在铜装备的版本计算铜装备。
- 构建矩阵、发布打包、英文在前的文档同步扩展至十五个目标。

**安装**：客户端与服务器都安装对应精确 Minecraft 版本的同一份模组包，同时安装匹配的 **Fabric API** 和 **Fabric Loader 0.19.3+**。1.21.x 使用 **Java 21**，26.x 使用 **Java 25**，并移除旧模组包。向下兼容构建不代表不同 Minecraft 版本的客户端和服务器可以互相连接。

## 1.4.5

## English

**Fabric builds:** Minecraft 1.21.11, 26.1, 26.1.1, 26.1.2 and 26.2. Each game version has a separate download.

This update brings the current Manhunt Wildcard experience to players upgrading from the Modrinth 1.2.0 release: 28 wildcards, a redesigned in-game menu, configurable match rules, and major fixes to movement, portals, respawning and spectator cameras.

### Gameplay and wildcards

- Expand the lineup to 28 events, including Backrooms!, World Tilt, Key Scramble, Portals, Space Shift, Backstab, Vampire and Chain Mining. The Classic Manhunt preset remains available without wildcards.
- World Tilt rotates gravity, player collision, movement, camera and jumping. Fix swimming and diving to follow the rotated frame while preserving vanilla movement effects.
- Rename Blood Rage to **Last Stand** while preserving its configuration ID and effect.
- Validate portal exits and keep Nether destinations below the bedrock roof. Recheck the destination immediately before teleporting.
- Pearl Frenzy reclaims only its own temporary pearl grants. Ordinary pearls are preserved, including when granted pearls are dropped, transferred or retrieved from storage after the event.
- Add an optional **0–100% blaze rod drop chance**, alongside the piglin pearl trade settings. The blaze override is disabled by default.
- Improve Backrooms exits, team glow and ambience; fix a crash when an entire team leaves the maze. Fused Drop Bomb items no longer merge away.

### Death, respawn and spectating

- Automatically spectate living teammates while waiting to respawn; **Z / X** switches targets. With no living teammates, use free spectator flight.
- Eliminated players start in **free spectator mode**. **Z / X** visits any other online player's location, including opponents and players in other dimensions. Free flight remains available after each jump.
- Fix spectator stalls during rapid switches, long-distance teleports and dimension changes, including pending teleport confirmations and target tracking.
- Respawn in the **Overworld** after Nether or End deaths. Spectator travel never changes the saved respawn destination or the existing timer and life rules.
- Apply each team's death-inventory setting during preparation too. Reset complete and partial advancement progress for all online players whenever a round successfully starts.
- Improve kill credit, environment-death settings, random respawn spacing and team-colored feedback.

### Menu and HUD

- Redesign the match, rules and wildcard menus with team cards, presets, categorized settings, a searchable wildcard matrix, item selection and configurable local display preferences.
- Keep edits in a draft until Apply. Preserve drafts on save conflicts and report validation and persistence errors clearly.
- Fix time-field focus and editing; accept seconds, `m:ss`, full-width digits/colons and the Chinese seconds suffix. Raising only the minimum can extend the previous maximum; explicitly reversed bounds remain invalid.
- Place the objective panel at the left center and hide overlapping panels during the card draw. Reduce the top-right information card's height while retaining its width.
- Replace the black death cover with a compact transparent status panel and fix untranslated respawn-duration strings.

### Updating

Install the download for your Minecraft version with the corresponding Fabric API. **Update every client and the server together and remove old mod JARs.** Configuration traffic uses protocol v3; older builds cannot be mixed with this release. Existing rule values are retained and new fields receive defaults.

Minecraft 1.21.11 requires Java 21; 26.x requires Java 25. Use the supported game versions on the individual download entry.

---

## 简体中文

**Fabric 适配**：Minecraft 1.21.11、26.1、26.1.1、26.1.2、26.2，每个游戏版本提供独立安装包。

本次更新面向从 Modrinth 初版 1.2.0 升级的玩家，带来当前完整玩法：28 张外卡、重做的游戏内菜单、可配置的对局规则，以及移动、传送门、复活和观战视角的重要修复。

### 玩法与外卡

- 外卡扩充至 28 张，包含后室、地动山摇、按键错乱、传送门、空间错位、背刺、吸血鬼和连锁挖掘等；经典追逃预设仍可关闭所有外卡。
- 地动山摇旋转重力、人物碰撞、移动、镜头和跳跃；修复水中游泳与下潜方向，保留原版相关移动效果。
- “血怒时刻”更名为**背水一战**，保留效果及配置 ID。
- 传送门检查出口安全，将地狱落点限制在基岩顶层以下，并在传送前再次验证落点。
- 珍珠狂潮仅回收自身发放的临时珍珠，保留玩家原有珍珠；支持丢弃、转交和外卡结束后从容器取回时的过期处理。
- 在猪灵珍珠交易设置之外，新增可选的 **0–100% 烈焰棒掉落概率**，默认关闭覆盖，沿用原版。
- 改进后室出口、阵营发光和环境音，修复整队离开迷宫时的崩溃；掉落物炸弹点燃后不再合并消失。

### 死亡、复活与观战

- 等待复活时自动观察存活队友，**Z / X** 切换目标；没有存活队友时自由观察。
- 已出局玩家默认进入**自由观察者模式**，**Z / X** 可前往全场其他在线玩家的位置，包括敌方与其他维度的玩家，跳转后仍可自由飞行。
- 修复连续切换、远距离传送和跨维度时观战卡死，正确处理传送确认与目标追踪。
- 地狱或末地死亡后回**主世界**复活；观战移动不会改变保存的复活位置、计时和生命规则。
- 准备阶段也遵守各阵营死亡物品保留设置；成功开局时清空所有在线玩家完整与部分成就进度。
- 改进击杀归属、环境死亡设置、随机复活间距及阵营颜色反馈。

### 菜单与 HUD

- 重做对局、规则与外卡菜单，加入阵营卡片、预设、分类规则、可搜索外卡矩阵、物品选择及本地显示设置。
- 修改先保留为草稿，点击应用后保存；冲突时保留修改，明确提示校验及保存错误。
- 修复时间输入焦点和编辑问题，支持秒数、`分:秒`、全角数字/冒号和“秒”后缀；单独提高最小值时可同步扩展原最大值，明确输入反向区间仍会提示错误。
- 目标面板置于屏幕左中，抽卡时隐藏重叠信息；右上信息卡降低高度、保留横向长度。
- 死亡黑屏改为紧凑透明状态面板，修复复活时间显示内部翻译键的问题。

### 升级方式

选择与游戏版本匹配的文件，并安装对应 Fabric API。**客户端与服务端必须一起更新，并移除旧 JAR。** 配置通信使用 v3 协议，不能与旧构建混用。已有规则值保留，新字段采用默认值。

Minecraft 1.21.11 使用 Java 21，26.x 使用 Java 25。具体支持的游戏版本以下载条目为准。
