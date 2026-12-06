# Changelog

English | [Simplified Chinese](CHANGELOG.zh-CN.md)

## 2.0.0 (unreleased)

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
- **Interface text.** The mod's text is shorter and more consistent: short lines no longer end in a full stop and no line uses an exclamation mark. Notice cards in the feed, the rows of the shop's pick list and the notes on the enlarged card wrap onto more lines instead of being cut, and item descriptions in tooltips wrap at a fixed width, so they stay on a narrow screen. The shop lays its items out on wider cards whose names and situation lines wrap, and the description of the item under the mouse wraps onto up to three lines. Lines that strung pieces of information together with middle dots now read as sentences. On the console, a side's goal on the Match page takes a second line when it does not fit on one, the Rules page's segmented buttons give each option room for its whole label and the Display page's switches are narrower so their names show whole; the points shop switch on the Rules page shows only its state, and several English buttons and options have shorter names. Wildcard faces on the Wildcards page and in the lobby are as wide as the language's longest card name needs, a name breaking onto a second line where it has to, so that every name shows whole. In an 854 by 480 window the Rules page shows every text whole: the preset buttons take widths that fit their names, the item drops, the wildcard pace and the draft line take short labels or a short sentence where the full ones do not fit, the switches at the bottom leave out their icons, and limited hunter respawns show the lives as a small number with arrows. In the same window the Display page widens its settings column and shrinks the preview where a setting's name would not fit, and the Result page leaves out the MVP card where a player's name or the Bought heading would not fit, so that the player table takes the whole width. On the Wildcards page the enlarged copy of the card under the pointer shows above the draft bar, so that the draft bar's buttons no longer cover a long description. In the lobby, the English line and host hint of every step are shorter, a narrow format list shows the description of the format in focus under its rows instead of cutting each one, the settings' tiers take widths that fit their labels, their rows stand closer when there are many and the window is low, and still lower each setting takes one line with its votes as ticks along the tiers' bottom edges; the summary lists as many banned cards as fit and how many more there are, and one row per setting, or a single row saying how many were changed when they do not fit; its other lines take the room they need first, the rows stand closer when space is short and the ban list falls back to a count, so the sides line shows whole in an 854 by 480 window too, as do the English line and host hint of the ready step.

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

## 1.4.6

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

## 1.4.5

- Add separate Fabric builds for Minecraft 1.21.11, 26.1, 26.1.1, 26.1.2 and 26.2; Java 21 for 1.21.11 and Java 25 for 26.x.
- Redesign the match, rules and wildcard menus with searchable cards, editable drafts, save-conflict handling, item selection and local display preferences.
- Update English-first documentation, Modrinth project copy, screenshots and release packaging.


- Eliminated players start in free spectator mode. Z / X visits any other online player's position across teams while retaining free movement; players waiting to respawn still follow teammates.
- Fix death spectator cameras stalling during target switches and long-distance or dimension teleports. Wait for position confirmation and entity tracking, coalesce rapid switches, and avoid old-world following and sneak-triggered teleport loops.
- Fix World Tilt swimming steering and diving using the vertical world axis. Preserve vanilla sprint swimming, Depth Strider, Dolphin's Grace and Slow Falling movement.
- Accept full-width digits and colons and the Chinese seconds suffix in time inputs. Raising only the minimum extends the previous maximum on save; explicitly reversed bounds show a clear error.
- Defer pending server refreshes until input dispatch is complete, preventing widgets from being replaced during a click.

- Rename Blood Rage to Last Stand, including its messages, while preserving the effect and configuration ID.

- Fix the Portals wildcard sending players above the Nether bedrock roof. Validate footing, headroom and hazards, and recheck the exit before travel.

- Respawn in the Overworld after Nether or End deaths, including random placement and returning from teammate cameras.
- Mark Pearl Frenzy grants by source and reclaim unused grants when the event ends, preserving ordinary pearls. Transferred, dropped and later-retrieved expired grants are also cleaned up.
- Add an optional 0–100% blaze rod drop chance with saving, synchronization and live adjustment. Disabled by default to retain vanilla behavior.
- Fix raw duration translation strings appearing after respawning players in team lists.
- Move configuration traffic to protocol v3; both sides need the same new JAR.

- Automatically spectate living teammates while waiting to respawn. Cycle with rebindable Z / X keys; invalid targets are replaced automatically, with free spectator flight when no teammates remain.
- Replace the black death cover with a compact transparent panel. Preserve respawn timers, lives, hunter penalties, and respawn placement; the camera location never becomes the respawn location.

- Reset advancement progress for all online players, including spectators, whenever a new round successfully enters preparation. Completed advancements and partial criteria are cleared, synced, and saved.

- Fix the preparation countdown ignoring the hunter and runner death-inventory settings. Each side's toggle now also applies during preparation, preserving inventory, armor, and offhand items through respawn.
- Hide the objective, status, and wildcard introduction panels during the draw animation, then restore them when it finishes.
- Center the objective panel vertically on the left edge. Keep the original event-card width and font/icon sizes while reducing card height from 76 to 60.

## 1.4.1

- Fix `custom_payload` decoding failures caused by different builds reusing the same packet channels. All mod packets now use versioned protocol channels so legacy data cannot enter current decoders.
- Incompatible peers receive a clear prompt to install the same mod JAR on the client and server. Update both sides and remove the old JAR; this release does not decode legacy configuration packets.

## 1.4.0

### Fixes

- Backrooms: the server crashed (integrated servers simply closed) when a whole side left the maze. The wildcard stopped itself synchronously from its own tick, nulling the active rule while the manager was still using it; the stop is now applied after the tick.
- Death drops: the mod now owns vanilla `keepInventory` during a round (records it at start, forces it off and re-checks every second, restores it afterwards), so a host toggling the vanilla rule no longer disables the per-side drop settings.
- Menu key screen: empty or invalid text fields no longer block page switching, scrolling or closing; they revert to the last valid value with a toast. Scrolling and server syncs no longer lose the text being typed or the focus, and ESC always closes.

### Wildcard rework

- 12 new wildcards: Backstab, Vampire, Flash, Shadow Step, Hurt Teleport, Space Shift, Portals, Still Glow, Sneak Freeze, World Tilt, Drop Bomb, Chain Mining.
- Removed the pure-buff cards: Speed Rush, Featherweight, Glowing, Night Hunt, Compass Chaos, Disabled.
- Reworked: Supply Drop now lands at the midpoint between the sides, one chest per runner, coordinates broadcast 20 s ahead; Hunter Radar now makes runners glow for the whole card and warns them when a hunter closes in (range configurable); Blood Rage makes every hit lethal below three hearts; Hunger Chase is just 10 s of Speed VI per meal; the Weapon Overheat bar is bigger and labelled.
- Backrooms: every 20 s both sides glow for 5 s, hunters red and runners blue (all glow effects are team-coloured).
- Players glow in their team colour while picking sides in the lobby.
- A respawned runner sees the hunter who killed them glow for 10 s, with their name, so they know which way to run.
- The kill feedback card is back to its normal size; the status card hides while a draw animation plays.
- Backrooms ambience is half as loud.
- Kill credit gained a "Count environment deaths" toggle (Rules > Kill credit); off means pure environment deaths never add to the hunters' kill count.
- Drop Bomb: fused items no longer merge with nearby drops, which used to make some of them vanish without exploding.
- World Tilt: gravity really turns sideways (no vertical gravity, a horizontal pull); mouse look, movement, jumping, standing on walls and the player model all follow the new gravity frame with a 3-second transition. Hitboxes stay upright, a vanilla limitation.
- Wildcard interval and duration can each be fixed or random (min-max); cards drawn earlier this round are weighted down by 1/(1+draws) so fresh ones come up first.
- Menu: wildcard toggles are grouped into Combat / Mobility / Vision / World & Items cards, each with all-on/all-off; the home page puts team picking and Start at the top; scrolling no longer rebuilds widgets (fixes inputs and dropdowns that sometimes would not react), server syncs wait while a dropdown is open, leaving a wildcard's settings returns to the previous scroll position, and the settings header no longer shows a format error.
- Config: toggles moved to an `enabledWildcards` map (old `enableXxx` keys migrate automatically), radar interval became `hunterRadarWarningDistance`, and `spaceShiftIntervalSeconds` plus the timing-mode fields were added.

### Gameplay

- Tracking compass: sneak + right-click cycles "nearest runner → runner A → runner B → …", right-click opens a selection menu; the item name shows the current target and distance ("Tracking Compass → Steve (137 blocks)").
- Kill credit rework: any runner death within 15 s (configurable) of being hit by a hunter counts as that hunter's kill; pure environment deaths (falls, mobs, suicide) are counted separately and every N of them (default 1, configurable) count as one hunter kill, closing the free-teleport-by-suicide loophole. Environment kills show as "Environment" in the kill feedback. Every runner death now gets a top-right card (including environment-death progress); kill cards are larger with a red flash and heavier sound.
- Death wait: the screen is fully black while waiting to respawn, showing only the countdown, cause of death and lives left; the player is held in place, so spectator scouting is gone.
- Respawn point: by default you respawn at a random surface spot X to 2X blocks from where you died (runners from 150 blocks and at least 150 blocks from every hunter where possible, hunters from 50 blocks); hunters no longer get a free trip back to spawn by dying. Can be disabled; distances are configurable. Hunters also respawn at least 200 blocks from every runner (configurable) and wait 5 s longer per death (configurable, 60 s cap), so a death is not an instant re-engage.
- Survive-time mode: a square world border centred on spawn (radius 500 blocks by default, configurable, can be disabled) so runners cannot win by kiting forever.
- Players who did not join a side spectate for the round and are restored when it ends.
- Some rules can be changed mid-round (speeds, damage multiplier, victory target values, wildcard toggles and parameters, respawn timing and placement, kill credit, drops); saving broadcasts "Rules updated".
- Backrooms: the large exit clearing is gone; exits are now rare scattered 4×4 false-floor cells (about one per 500 cells) that only appear inside corridor cells, never under a wall.

### UI and HUD

- Leaner status HUD: the lobby panel drops the hunter respawn and prep-time rows, the in-game panel only shows phase, role and current wildcard; the role action bar only runs for the first 15 s.
- Hunter names are red and runner names blue (tab list, chat, name tags, locator bar) via scoreboard teams that are removed when the round ends.
- The vanilla locator bar stays on during a round but only shows players of your own side (can be disabled).
- The objective panel gained a hunter progress line: "Hunter kills 3/10" in kill-count mode, "Runners alive 2/3 · 4 lives" in elimination mode.
- The menu key screen is reduced to three pages (Game / Rules / Wildcards, plus Debug), with Rules split into sub-pages (Timing & boundary / Victory / Respawn & death / Kill credit / Balance). Team joining moved to the Game page, the round status HUD is toggled from a button there, and ending time, compass refresh, action-bar interval and boundary warning distance are no longer in the UI (still in the config file).

## 1.3.1

- Fixed the Backrooms ambience never playing: the loop fades in from volume 0 and the sound engine skips silent sounds, so it is now flagged always-play; the sound event is registered during main init, the loop starts one second after entering and restarts itself if the dimension switch killed it, and the volume goes from 0.08 to 0.2. The client test now asserts the ambience is playing.

## 1.3.0

### New Wildcards

- Key Scramble: every hit shuffles forward, back, left, right, jump, sneak and sprint; a new top-right HUD shows the current layout. Original keys are restored when the wildcard ends or the client disconnects.
- Tiny Players: all participants shrink to half size (about one block tall), with camera and hitbox to match.
- Fragile: everyone's max health drops to three hearts; health is scaled back when the wildcard ends.
- Who Are You?: everyone gets the Steve skin, name tags are hidden, and tab list and chat show every name as "Player".
- Stay Away!: runners get an unbreakable Sharpness 255 golden sword that cannot be dropped or picked up by hunters; it is removed when the wildcard ends.
- Backrooms!: new `hunterwildcard:backrooms` dimension (ported from The Fourth Frequency's unrendered layer, textures and ambience included). Everyone sinks through the floor behind a blackout and lands spread out in the maze; hunters glow red for one second every 20 s, runners hide, hunters chase with the compass. No mobs, no block breaking, placed blocks vanish after 10 s. Falling through a false floor drops you back over your entry point with no fall damage (caves / Nether / End return in place). Once a whole side is out or time runs out, everyone returns. Deaths inside keep the inventory, reconnects are sent home, view distance is locked to 6 chunks, and the duration is configured separately (240 s by default).

### New Settings

- Piglin bartering: toggle and set the overall chance that a gold ingot barter yields ender pearls. Enabled by default at 40% (vanilla is about 2%). Found on the Basic page of the config screen.
- Role balance: hunter-to-runner damage multiplier plus hunter and runner movement speed multipliers (100% = vanilla).

### UI and HUD

- Default menu key changed from `H` to `M`.
- A "Round Setup" HUD is shown at the top left while a game is being set up so every player can see win conditions, respawn rules, and wildcard settings.
- Once the round starts, non-operators press `M` to toggle a "Round Status" panel; the server syncs status every second.
- Fixed clipped config cards: status pills wrap instead of truncating, labels that do not fit beside a control move above it, and partially scrolled wildcard tiles now draw their icon and name.
- README rewritten with screenshots produced by the automated client test (`./gradlew runClientGameTest`).
- While "Who Are You?" is active, hunter radar, kill / respawn feedback and death messages also show "Player" instead of real names.

## 1.2.0 - Modrinth Initial Release

This is the first Manhunt Wildcard version published on Modrinth. It is not an update from an older Modrinth release; it is the initial public release with the core gameplay experience included.

### Initial Features

- Adds the hunter vs runner Manhunt game framework.
- Supports `/hw` commands for operators to start and stop games, manage teams, and test wildcards.
- Adds a preparation phase to reduce chaotic starts and give players time to join teams and position themselves.
- Provides hunters with a tracking compass, with targets refreshed according to server configuration.
- Periodically triggers random wildcard events, shown through the HUD, BossBar, and chat messages.
- Supports multiple runner and hunter win conditions.
- Supports configurable respawn modes, lives, death drops, preparation boundary, wildcard interval, and wildcard duration.
- Provides an in-game config screen where OP players can adjust major rules while the game is waiting.
- Includes English and Simplified Chinese language files using Minecraft's native language system.

### Wildcards

This version includes 16 wildcards:

- Speed Rush
- Featherweight
- Glowing
- Night Hunt
- Explosive Death
- Supply Drop
- Hunter Radar
- Compass Chaos
- Hunger Chase
- Weapon Overheat
- Light Load
- Block Decay
- Pearl Frenzy
- Wind Charge Brawl
- Blood Rage
- Disabled Wildcard

### Compatibility

- Minecraft `1.21.11`
- Fabric Loader `0.16.0+`
- Fabric API
- Java `21`

Installing the mod on both client and server is recommended. The server runs the game logic; the client provides the config screen, HUD, and local language display.
