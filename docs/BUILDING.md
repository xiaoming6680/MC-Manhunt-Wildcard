# Building / 构建

## English

The mod version is defined once in the root `gradle.properties`. Minecraft 1.21.x uses Yarn mappings and Java 21; Minecraft 26.x uses the unobfuscated game and Java 25. The wrapper pins Gradle 9.5.1 and verifies its download checksum.

| Minecraft | Project | Java | Fabric API |
| --- | --- | --- | --- |
| 1.21.1 | versions/1.21 | 21 | 0.116.17+1.21.1 |
| 1.21.2 | versions/1.21.2 | 21 | 0.106.1+1.21.2 |
| 1.21.3 | versions/1.21.2 | 21 | 0.114.1+1.21.3 |
| 1.21.4 | versions/1.21.4 | 21 | 0.119.4+1.21.4 |
| 1.21.5 | versions/1.21.5 | 21 | 0.128.2+1.21.5 |
| 1.21.6 | versions/1.21.6 | 21 | 0.128.2+1.21.6 |
| 1.21.7 | versions/1.21.6 | 21 | 0.129.0+1.21.7 |
| 1.21.8 | versions/1.21.6 | 21 | 0.136.1+1.21.8 |
| 1.21.9 | versions/1.21.9 | 21 | 0.134.1+1.21.9 |
| 1.21.10 | versions/1.21.9 | 21 | 0.138.4+1.21.10 |
| 1.21.11 | . | 21 | 0.141.4+1.21.11 |
| 26.1 | versions/26.1 | 25 | 0.145.1+26.1 |
| 26.1.1 | versions/26.1 | 25 | 0.145.4+26.1.1 |
| 26.1.2 | versions/26.1 | 25 | 0.155.3+26.1.2 |
| 26.2 | versions/26.2 | 25 | 0.160.0+26.2 |

Set `JAVA_HOME` to the matching JDK and select one exact target:

```sh
./gradlew -p versions/1.21 '-Pminecraft_version=1.21.1' build
./gradlew -p versions/1.21.4 '-Pminecraft_version=1.21.4' build
./gradlew -p versions/1.21.6 '-Pminecraft_version=1.21.8' build
./gradlew -p versions/1.21.9 '-Pminecraft_version=1.21.10' build
./gradlew build
./gradlew -p versions/26.1 '-Pminecraft_version=26.1.2' build
./gradlew -p versions/26.2 build
```

On Windows use `gradlew.bat`. The 1.21.2, 1.21.4, 1.21.5, 1.21.6 and 1.21.9 projects place JARs in `build/<minecraft>/libs/`; the other projects use `build/libs/`. Install the regular mod JAR; `-sources.jar` is for developers. All fifteen exact targets are listed in `scripts/minecraft-targets.json` and compiled by GitHub Actions.

The 1.21.1 source tree lives in `versions/1.21`. The 1.21.2 and 1.21.4 projects share that tree with explicit API transformations and overrides. Later API families have separate source trees in `versions/1.21.5`, `versions/1.21.6`, `versions/1.21.9` and `versions/26.1`. The 26.2 build adapts the 26.1 tree and overrides changed collision behavior. Edit checked-in source files and Gradle transformations, never generated sources. Language files, textures, sounds and most data are shared from the root.

Client regressions require a graphical environment. For 1.21.1–1.21.8 run `runLegacyTest`; these projects provide a test-only harness that starts a real Minecraft client and integrated server. For 1.21.9 and newer run `runClientGameTest`, using Fabric's client test API. Both run spectator, preparation/inventory, protocol/loot and HUD/wildcard suites. Set `HW_WATER_INPUT_TEST_ONLY=1` for the focused swimming and time-input suite. Other selection flags are `HW_SPECTATE_TEST_ONLY`, `HW_INVENTORY_TEST_ONLY` and `HW_NETWORK_TEST_ONLY`; on 26.x, `HW_VISUAL_TEST_ONLY` runs only the preparation fence checks (rising, standing on uneven ground, reacting near the edge, the pulse on touching it while the server still pulls the hunter back, sinking at the end) and the fence, rift gate, supply drop, World Tilt camera and world effect screenshots (teleport bursts, the Drop Bomb fuse ring, the Last Stand aura and the glow reasons), with the checks that a client without the mod gets the vanilla particles instead and that card cues reach only their own player, `HW_CONSOLE_TEST_ONLY` runs only the console, shop and compass radar screenshots (in Chinese) and the check that every wildcard has its name, short description and console description in both languages, with the short description shown whole in the wildcard reveal and on the current card, and `HW_DUEL_TEST_ONLY` runs only the Duel wildcard round trip with a stand-in hunter (arena, countdown, loss, respawn at the pre-duel spot, kept items, lost life and points), and `HW_RULES_TEST_ONLY` runs only the wildcard detail checks (Chain Mining tool wear, world border and broken tools; World Tilt knockback and cobweb slowdown; Drop Bomb arming and blast targets), and `HW_CARDS_TEST_ONLY` runs only the checks of Rubber Band, Airdrop, Signpost, Loaner Gear, Safety Net, Underdog, Deadline and Harvest and of the weighted draw (with the warned runner's airdrop countdown, and the airdrop landing mark, the deadline task chip and the rules page switch as screenshots), together with the checks of the retuned cards (Weapon Overheat counting hits on players only, Hunter Radar speed and compass exit, Chain Mining veins, Supply Drop loot and parachute, the Duel kit, runner reward and kept advancements, Last Stand from four hearts, lethal on mobs but not on the Ender Dragon, Stay Away! with five strikes, Sharpness on mobs and plain damage on the Ender Dragon, Shadow Step blinking 6 to 16 blocks, Still Glow speeding up the hunters), and `HW_SHOP_TEST_ONLY` runs only the points shop checks (the smaller side's bonus and the hunter kill decay, potions, the Supply Flare, Signal Jammer, Rift Tracker and wildcard items, a config reload of prices and categories, and the result page's purchases), and `HW_DEBUG_TEST_ONLY` runs only the debug page checks (every category screenshotted, the category bar and the preview buttons clicked, each preview starting on this client and ending on time, the borrowed third-person view returning, the sound list matching `sounds.json`, and the console opening on the debug page again), and `HW_MUSIC_TEST_ONLY` runs only the music checks (a build without the private music stays silent and leaves the game's own music alone; a build with it plays the title music and lets it go in a world, hands one track over to the next with the first beat on a bar line of the first to within 5 ms, plays the result track of the own side and ends it with the result, fades the defeat track over its last bar without starting it again, stops when the music switch is turned off, and fades the title loop in again on the title screen), and `HW_LOBBY_TEST_ONLY` runs only the lobby checks (with stand-in players as members: a host without operator rights hands the lobby to the operator online, a member who is no operator cannot cancel it while the host can and the rules stay as they were, the screen pops up and stays closed after the member closes it until the countdown, a late joiner is in the next snapshot, votes and decisions on every step reach the client, a member's ban votes stop at three, a start without runners goes back to the sides step, sides lock during the countdown, the decisions are in the config when the round starts and the bans hold for that round only, and the lobby, countdown and hunter waiting music follow one another; every step is screenshotted coming in and settled, some also in an 854 by 480 window). Set only one at a time. Together with `HW_CONSOLE_TEST_ONLY=1`, `HW_README_SHOTS=1` also takes the README pictures: the console pages, the shop, the compass radar and the result page in both Chinese and English, plus the HUD of a made-up running round, the compass rail without the wildcard card, status card and kill feed, the wildcard reveal, the Space Shift transition and the revive (file names start with `readme-zh-` or `readme-en-`). The 26.1 and 26.2 projects use separate run directories, so both suites can run at the same time; start the second once the first has joined its first test world, because two clients loading resources at the same moment once left one of them hung. Tests, worlds and logs are excluded from release JARs and Git.

The world effect textures and sounds on 26.x (`textures/effect/fx_soft.png`, `textures/effect/fx_dot.png` and `sounds/fx/*.ogg`) are synthesised by `python -I scripts/make_fx_assets.py <ffmpeg.exe>`, which needs numpy, scipy and Pillow; the generated files are committed, so a build does not run it. The title screen logo on 26.x (`assets/minecraft/textures/gui/title/minecraft.png`, `minceraft.png` and `edition.png`, which replace the vanilla title and edition strip), the mod icon `icon.png`, and the README logo and Modrinth cover in `brand/` are drawn by `python -I scripts/make_title_assets.py`, which needs numpy and Pillow; these files are committed as well.

Background music on 26.x is private: the tracks are third-party and are never committed or released. `python -I scripts/make_music_assets.py <ffmpeg.exe> <source folder>` (needs numpy) converts the source tracks, matched by the number after `BGM` in their file names, into `private/bgm/` (ignored by Git): streamed Vorbis files and `sounds.json` under the separate `hunterwildcard_bgm` namespace, plus a beat grid and energy envelopes per track that the menus follow. When that folder exists, the 26.1 and 26.2 builds include it; pass `-PnoBgm` to build without it. Without it the music slots stay silent and the menus move at a steady pace.

After building every target, run `powershell -File scripts/package-release.ps1`. The script validates embedded mod ID, version and exact Minecraft dependency before staging the fifteen JARs, SHA-256 checksums and bilingual release notes in `dist/<version>/`.

## 简体中文

模组版本统一定义在根目录 `gradle.properties`。Minecraft 1.21.x 使用 Yarn 映射和 Java 21；26.x 使用原版非混淆命名和 Java 25。Wrapper 固定 Gradle 9.5.1，并校验下载文件。

上表列出全部十五个正式目标及其项目目录。设置对应 JDK 的 `JAVA_HOME`，然后使用上方命令选择具体游戏版本；Windows 使用 `gradlew.bat`。1.21.2、1.21.4、1.21.5、1.21.6、1.21.9 项目的产物在 `build/<游戏版本>/libs/`，其余项目在 `build/libs/`。安装普通模组 JAR，`-sources.jar` 仅供开发。

`versions/1.21` 保存 1.21.1 源码，1.21.2 和 1.21.4 项目在此基础上转换 API 并覆盖差异类。1.21.5、1.21.6、1.21.9 和 26.1 分别维护对应 API 的源码；26.2 复用 26.1 并适配碰撞变化。请修改受 Git 管理的源文件或 Gradle 转换规则，不要编辑生成目录。中英语言文件、纹理、声音和多数数据与根目录共用。

客户端测试需要图形环境。1.21.1–1.21.8 使用 `runLegacyTest`，测试专用程序会启动真实客户端与内置服务器；1.21.9 及更新版本使用 Fabric 的 `runClientGameTest`。默认覆盖观战、准备阶段物品、协议与掉落、HUD 与外卡。水中移动和时间输入专项设置 `HW_WATER_INPUT_TEST_ONLY=1`；26.x 设置 `HW_VISUAL_TEST_ONLY=1` 只运行准备阶段围栏检查（升起、贴合起伏地面、靠近边缘时的反应、触边时的脉冲且服务端仍拉回猎人、结束时沉下）以及围栏、裂隙门、补给空投、地动山摇镜头与世界效果截图（瞬移闪现、掉落物炸弹计时圈、背水一战光环与发光原因标记），并检查未安装模组的客户端改收原版粒子、外卡提示音只发给本人，设置 `HW_CONSOLE_TEST_ONLY=1` 只运行控制台、商城与追踪雷达的中文截图，以及每张外卡在中英文中均有名称、简短说明与控制台说明、且简短说明在抽卡揭示与左上外卡卡片中完整显示的检查，设置 `HW_DUEL_TEST_ONLY=1` 只运行「决斗！」外卡的完整流程（以替身玩家作为猎人，覆盖竞技场、倒计时、落败、在决斗前位置复活、保留物品、扣除生命与积分），设置 `HW_RULES_TEST_ONLY=1` 只运行外卡细节检查（连锁挖矿的工具耐久、世界边界与工具损坏，地动山摇下的击退与蛛网减速，掉落物炸弹的武装条件与爆炸对象），设置 `HW_CARDS_TEST_ONLY=1` 只运行橡皮筋、空降、路标、临时装备、意外保险、不屈、限时任务、丰收与抽卡加权的检查（另检查被预警逃亡者的空降倒计时，并截取空降落点标记、限时任务提示与规则页开关），同时运行既有外卡调整的检查（武器过热只计对玩家的攻击、猎人雷达的速度与罗盘出口、连锁挖矿整条矿脉、补给空投物资与跳伞、决斗装备与逃亡者奖励、外卡物品不计成就、背水一战的 4 颗心阈值与对生物一击必杀而对末影龙无效、别过来！的 5 次一击必杀、锋利对生物生效与对末影龙的普通伤害、移形换影 6～16 格的瞬移距离、静止发光给猎人的速度 V），设置 `HW_SHOP_TEST_ONLY=1` 只运行积分商城检查（人少一方的积分加成与猎人击杀递减、药水、空投信号弹、信号干扰器、跨维度追踪器与外卡道具、重新加载配置后的价格与分类，以及结算页的本局购买），设置 `HW_DEBUG_TEST_ONLY=1` 只运行调试页检查（截取各分类页面，点击分类栏与预览按钮，检查每项预览在本机开始并按时结束、借用的第三人称视角恢复、音效列表与 `sounds.json` 一致，以及控制台再次打开时回到调试页），设置 `HW_MUSIC_TEST_ONLY=1` 只运行音乐检查（不含私有音乐的构建保持静默且不影响原版音乐；含私有音乐的构建在主界面播放主界面音乐、进入世界后停止，切换曲目时后一首的首拍落在前一首的小节线上、误差不超过 5 毫秒，按本方胜负播放结算曲并随结算结束淡出，落败曲在最后一小节淡出且不重新播放，关闭音乐开关后停止，回到主界面后主界面循环曲重新淡入），设置 `HW_LOBBY_TEST_ONLY=1` 只运行开局大厅检查（以替身玩家作为成员：没有管理员权限的房主由在线管理员接替，非管理员成员不得取消大厅，房主取消后规则保持不变，界面在大厅开启时弹出，成员关闭后在倒计时开始前保持关闭，中途加入的玩家出现在下一份快照中，各步的投票与房主决定均送达客户端，每人至多投票禁用 3 张外卡，缺少逃亡者时开始对局会退回阵营步骤，倒计时期间阵营锁定，开局后各项决定写入配置且禁用的外卡只在本局生效，大厅曲、倒计时曲与猎人等待曲依次衔接；各步截取进入时与稳定后的画面，部分另截取 854×480 窗口）；其他筛选标记见英文说明，一次只设置一个。与 `HW_CONSOLE_TEST_ONLY=1` 同时设置 `HW_README_SHOTS=1` 时，另外拍摄 README 用图：中英文各一套控制台各页、商城、追踪雷达与结算页，以及伪造的进行中对局的 HUD、去掉左上角外卡、状态卡与击杀播报后的罗盘条、外卡揭晓、「空间波动」换位转场与复活（文件名以 `readme-zh-` 或 `readme-en-` 开头）。26.1 与 26.2 使用各自的运行目录，两套测试可以同时运行；应在前一个进入第一个测试世界后再启动后一个，两个客户端同时加载资源时曾有一个卡死。测试程序、世界和日志不会进入发布包或 Git。

26.x 世界效果的贴图与音效（`textures/effect/fx_soft.png`、`textures/effect/fx_dot.png` 与 `sounds/fx/*.ogg`）由 `python -I scripts/make_fx_assets.py <ffmpeg.exe>` 合成，须安装 numpy、scipy 与 Pillow；生成的文件随仓库提交，构建时不运行该脚本。26.x 标题画面的标题与版本条（`assets/minecraft/textures/gui/title/` 下的 `minecraft.png`、`minceraft.png` 与 `edition.png`，替换原版标题与版本条）、模组图标 `icon.png`，以及 `brand/` 下的 README 标题图与 Modrinth 封面，由 `python -I scripts/make_title_assets.py` 绘制，须安装 numpy 与 Pillow；这些文件同样随仓库提交。

26.x 的背景音乐为私有内容：曲目属于第三方，不提交到仓库，也不进入发布包。`python -I scripts/make_music_assets.py <ffmpeg.exe> <源文件夹>`（须安装 numpy）按文件名中 `BGM` 后的编号识别源曲目，输出到 `private/bgm/`（Git 已忽略）：独立命名空间 `hunterwildcard_bgm` 下的流式 Vorbis 文件与 `sounds.json`，以及每首曲目的节拍网格与能量包络，供菜单动效跟随。该文件夹存在时，26.1 与 26.2 构建会将其打包；传入 `-PnoBgm` 可不打包。缺少该文件夹时，音乐位置保持静音，菜单动效按匀速运行。

全部构建完成后，执行 `powershell -File scripts/package-release.ps1`。脚本先验证 JAR 内模组 ID、版本号和精确 Minecraft 依赖，再将十五个发布包、SHA-256 校验值和双语更新说明整理到 `dist/<版本>/`。
