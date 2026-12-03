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
