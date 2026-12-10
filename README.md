# Procedural Dungeons · 随机地牢

Procedural Dungeons 为 Minecraft 加入可反复挑战的随机单人地牢。带着钥匙开本，逐间清理战斗房、开宝箱，通关后选择继续深入或撤离。安装 Cobblemon 后，可以用自己的宝可梦队伍挑战野生宝可梦和训练家，并在楼层结束时选择招式奖励。

## 推荐配合的整合包

[方可梦大乱斗（B 站介绍）](https://www.bilibili.com/video/BV1h2kHzzEYp)

## 安装与进入地牢

- **环境**　Minecraft Java 版 **1.21.1**、**NeoForge 21.1.x**、**Java 21**。在 [Releases](https://github.com/yanshushu666a/procedural-dungeons/releases) 下载模组 JAR，放入实例的 `mods` 目录。连接专用服务器时，客户端和服务器均需安装。
- **地牢钥匙**　用 **1 个铁锭、1 个末影珍珠、1 个紫水晶碎片**无序合成。创造模式可在物品栏获取，也可执行 `/give @s procedural_dungeons:dungeon_key`。
- **入场和撤离**　右键钥匙进入个人副本。逐间清完敌人后继续前进，通关后右键终点的磁石进入下一层。想撤离时右键返程钥匙确认，也可使用 `/dungeon leave`。

## 主要玩法

| 玩法 | 地牢里会发生什么 |
| --- | --- |
| 普通怪物模式 | 可以独立运行。走廊连接不同战斗房，清怪开门，部分房间清理后生成奖励箱。楼层按需生成，越往后战斗房越多，受配置上限约束。 |
| 宝可梦模式 | 安装 Cobblemon 后默认启用。战斗房使用野生宝可梦或训练家对战。敌方等级随地牢进度递增，并受队伍等级范围约束。每层入口可恢复一次队伍的 HP、PP 和异常状态。 |
| 楼层奖励 | 通关后在终点房互动紫水晶方块，默认每轮 **六选三**。奖励卡显示学习对象，可以查看招式的属性、分类、威力和 PP。未领取的奖励会保存，默认在终点房领取。 |
| 普通宝箱 | 清房后默认有 **20%** 概率生成奖励箱。普通物资按 27 格独立判定，每格默认 **25%** 计入生成数量，随后随机分布。原版宝藏、携带道具等额外奖励按箱独立判定。 |
| 道馆支线 | 联动 CobbleBash 后，每个宝可梦楼层默认有 **50%** 概率出现一间事件房。与其中的方块互动进入道馆，依次挑战两名训练家和馆主。打赢馆主或队伍战败后回到事件房。 |
| 道馆结算 | 通关后出现 **两个宝箱**，并获得至少一轮额外招式奖励 **六选一**。道馆内赢两场双打累计两轮，三场都以双打获胜累计三轮。道馆连战默认启用 PP 继承，可用 `gymPreservePp` 配置。 |
| 存档进度 | 各玩家拥有独立副本。最高通关层数和未领取的招式奖励按玩家保存在当前世界。再次入场从最后通关层的下一层开始，未通关的楼层会重新挑战。 |

## 可选依赖与联动

| 模组 | 在 Procedural Dungeons 中的用途 |
| --- | --- |
| [Cobblemon](https://modrinth.com/mod/cobblemon) | 启用宝可梦地牢，包括野生宝可梦、训练家、队伍恢复和招式奖励。想玩宝可梦模式可以先安装这一项。 |
| [CobbleBash](https://modrinth.com/project/cobblebash) | 提供可进入的属性道馆和三连战。地牢负责事件房、传送返回和通关奖励。 |
| Cobblemon Rumble Core | 接入实时训练家竞技场，并让支持的地牢训练家与道馆 NPC 在对话里提供单打和双打。双打时对手是两名训练家，各带两只宝可梦，玩家一次仍操控一只。普通双打训练家获胜后额外给一轮六选一。 |
| Real Time Cobblemon | 接入野生宝可梦房的实时操控。玩家进入实时操控后，野生对手由实时战斗逻辑接管追击和出招。 |
| [CobbleSafari](https://modrinth.com/mod/cobblesafari) | 为主题房间提供更多地形、装饰、陷阱和部分战利品。缺少扩展装饰时，房间可以使用原版方块。 |
| [Cobblemon Smartphone](https://modrinth.com/mod/cobblemon-smartphone) | 安装后，默认在地牢、训练家竞技场和道馆支线内限制手机使用。可用 `disableSmartphones` 调整。 |

安装可选模组时，也要满足它们各自的前置要求。只玩普通怪物地牢时，安装 NeoForge 和本模组即可。

## 详细规则

- 无序合成：1 铁锭、1 末影珍珠、1 紫水晶碎片。创造模式中也可以从工具与实用物品栏取钥匙，或执行 `/give @s procedural_dungeons:dungeon_key`。
- 右键钥匙进入单人副本。消耗的入场钥匙会换为本次地牢专用的返程钥匙，右键确认撤离，交战中或落败后也可以退出。无法操作钥匙时可用 /dungeon leave。沿走廊清怪开门，训练家房间右键训练家发起对战。终点房清完后，右键标有「前往下一层」的磁石换层。普通怪物模式需要简单、普通或困难难度。
- 蓝色门标记当前房间的入口，绿色门标记出口并显示下一间房的编号。每间战斗房清完后独立判定是否生成奖励箱，默认概率 20%。终点的磁石和招式奖励方块在该层通关后出现。已刷出的奖励箱请在换层前领取。
- 用钥匙开始一趟地牢时恢复玩家生命值。宝可梦模式下，每层入口的绿宝石方块可恢复一次队伍的 HP、PP 和异常状态。通关每层时获得一轮楼层招式奖励，默认六选三。右键终点房的紫水晶方块领取，未领取的奖励会保留。启用 `moveRewardsAtStart` 后也能在入口房领取积存奖励。
- 新楼层按需生成，旧楼层在成功转移后清理。没有固定的楼层上限，清完一层可以停留。普通战斗房从 18 种属性主题中抽取，采用参考 CobbleSafari 的三种成片地面材质，默认在房间四个区域随机放置共 16 处对应地物，兼顾偏中间与外围，例如磁晶、冰锥、墓碑和空气珊瑚。安装 CobbleSafari 时支持草地群系染色，缺少对应群系或装饰方块时使用原版方块近似。战斗房内净宽 23×23 格，每间随机生成 5–6 处掩体，门口和中央通道留空。
- 安装 CobbleSafari 后，普通战斗房独立抽陷阱档位。默认 1% 放 50 个、10% 放 20 个、30% 放 10 个。陷阱默认隐藏，开启 showTrapMarkers 可显示橙色地砖。流星坑、泥浆堆、污泥堆、喷火坑和热间歇泉按对应属性单独抽取。
- 在 [dungeon.terrainFeatures] 下用 themedTrap / trapRoomCount、manyTrapsChance / manyTrapsCount、massTrapsChance / massTrapsCount 配置三档。概率为 0–100，数量为 1–100。meteorCrater、mudPile、sludgePile、lavaCrater 和 hotGeyser 可分别调整危险地物概率。匹配属性房抽中时默认放 8 处，由 hazardsPerRoom 调整，独立于 decorationsPerRoom 和陷阱档位。
- 服务器可以同时运行多个隔离的单人副本。离线、死亡或服务端重启会终止当前挑战。重新登录或复活后返回开本位置。死亡时按原版规则处理物品，副本清理会移除留在其中的掉落。
- 生存开本会消耗钥匙。副本内临时使用冒险模式，退回时恢复开本前的模式。若开启后配置中的怪物都无法刷出，会退还消耗的钥匙。
- 已通关的最高楼层和未领取的招式奖励按玩家保存在当前世界。重新用钥匙入场从最后通关层的下一层开始，途中退出的楼层从入口重开。
- 指南针加红石可合成地牢进度重置器。在地牢外蹲下右键，清空存档中的通关层数和待领取的招式奖励。
- 安装 Rumble Core 时，右键地牢或 CobbleBash 道馆训练家，在对话中选择单打或双打。双打中两名对手各带两只宝可梦，玩家一次仍控制一只。击败普通地牢双打训练家获得一轮六选一。

## 配置物品合成

首次启动后，在实例或专用服务器的 `config/procedural_dungeons-crafting.toml` 中可以分别调整以下开关。两项默认开启。单人游戏在客户端修改，专用服务器在服务端修改，修改后完整重启游戏或服务端。

```toml
allowKeyCrafting = true
allowResetCrafting = true
```

将 `allowKeyCrafting` 或 `allowResetCrafting` 设为 `false` 后，对应的内置合成配方将从工作台和配方书移除。已有物品仍可使用，创造模式和 `/give` 仍可获取物品。

## 配置怪物和奖励

启动后，找到实例或专用服务器的 `config/procedural_dungeons-server.toml`。要只覆盖一个存档，可把它复制到该存档的 `serverconfig/` 下再修改。改完重启服务端或重新进入单人世界，配置用于新开的副本。

```toml
[dungeon]
rooms = 5
combatRoomGrowthEveryFloors = 2
maxCombatRoomsPerFloor = 16
baseMonstersPerRoom = 3
extraMonstersPerRoom = 1
timeLimitSeconds = 0
disableSmartphones = true
gymEventChance = 50
gymPreservePp = true
moveRewardsAtStart = false
encounters = "AUTO"
pokemonPool = "ALL_IMPLEMENTED"
trainerRooms = [4, 8, 12, 16]
moveRewardRounds = 1
moveRewardPicks = 3
moveRewardOptions = 6
moveRewardRestrictLearnset = false
trainerTeamSize = 3
pokemonMinRooms = 3
pokemonMaxRooms = 8
pokemonLevelsPerExtraRoom = 20
hostilePokemon = true
hostilePokemonRange = 6
rewardLootTables = []
rewardSupplementTables = []
rewardTierFloors = 5
roomRewardChance = 20
allowHealingRewards = false
rewardHeldItemRolls = 1
rewardHeldItemTag = "procedural_dungeons:rewards/cobblemon_held_items"
rewardBonusItems = []
rewardExtraItems = []
pokemonSpecies = ["rattata", "pidgey", "sandshrew", "shinx", "machop", "haunter", "growlithe", "riolu", "eevee"]
monsters = ["minecraft:zombie|6", "minecraft:skeleton|3", "minecraft:spider|2", "minecraft:husk|2"]
rewardItem = "minecraft:emerald"
rewardCount = 6
```

- `rooms` 是普通怪物模式的基础战斗房数量，入口另算。宝可梦模式每生成一层就读取一次队伍。最高和最低等级相差超过 20 时，将计算用的最低等级调整为最高等级减 20。默认基础房间数是 3 加计算用的等级中点每满 20 级所加的 1 间，最多 8 间。两种模式都按 `combatRoomGrowthEveryFloors` 增长，默认第 3 层开始每两层多一间，最多 `maxCombatRoomsPerFloor` 间。敌方等级第一间从计算用的最低等级起步，每清一间加 1，可跨楼层继续增加。进入新层重读队伍后，把当前进度限制到新的等级范围内。达到最高等级后保持该等级。训练家队伍按所在房间等级生成。普通怪物每房目标数量是基础值加上已通过房数乘以额外值，最多 24 只。根据空间和可用怪物，实际刷出数量可能更少。
- `encounters` 默认 `AUTO`，加载 Cobblemon 后每个战斗房刷一只不可捕捉的宝可梦。用整合包本身的操作挑起对战。默认从完整的已实装物种池按轮抽取，一轮内同一物种只抽一次。将 `pokemonPool` 设为 `CONFIGURED` 后使用 `pokemonSpecies` 名单。设为 `MOBS` 则使用普通怪物池。
- `disableSmartphones` 默认开启，覆盖地牢、地牢训练家竞技场和道馆支线。设为 `false` 可恢复手机使用。
- `gymEventChance` 默认 50%。安装 CobbleBash 后，每层宝可梦地牢最多出现一间道馆事件房。击败馆主后返回事件房并生成两个奖励箱，通关至少给一轮六选一。赢两场双打给两轮，三场全胜双打给三轮。战败会返回事件房。设为 0 可关闭。
- `gymPreservePp` 默认开启，将地牢道馆战后剩余 PP 写回队伍。后续道馆战和返回地牢都使用该数值。设为 `false` 使用原本的道馆战斗结算。
- `monsters` 支持 `命名空间:实体ID|权重`。可省略权重，默认 1。也可填已安装模组的怪物 ID。建议使用能装进房间并可正常击杀的怪物。
- `trainerRooms` 从第 1 个战斗房开始计数，不包含入口。空列表关闭训练家。方可梦大乱斗使用 Rumble 的实时竞技场，普通 Cobblemon 使用训练家 NPC 的原生对战。
- rewardLootTables 用于按楼层追加自定义战利品表，默认空列表。每 rewardTierFloors 层切换一张表，最后一张表循环使用。
- `roomRewardChance` 默认 20%。每箱按 27 格分别以 25% 判定普通物资数量，物品随机分布。额外奖励池按箱判定，新配置的 `vanillaTreasureChance` 默认 75%，携带道具默认 10%。增强药每箱最多一种。
- 精灵球池默认每箱 65%。起源球和大师球各为常规球单种权重的 1/20，棱镜球和织梦棱镜球排除出奖励箱。
- 抽中经验糖果池后，XS、S、M、L、XL 的权重依次为 50、29、15、5、1，各尺寸一次 1–3 个。招式奖励界面支持预览说明、属性、分类、威力与 PP，选中后点击「确认学习」。
- `hostilePokemon` 控制野生宝可梦是否追击。默认在相距 6 格以内且能看到目标时开始追击。玩家手动进入 Real Time Cobblemon 的精灵操控后，由该模组接管野生敌人的追击和出招，目标是玩家操控的精灵。玩家以训练家本体活动时，野生精灵使用地牢原有的近身追击。训练家通过右键挑战。
- rewardBonusItems 和 rewardExtraItems 可追加自定义物品，格式为 物品ID|百分比|数量，默认空列表。相同 ID 以 rewardBonusItems 为准。
- rewardSupplementTables 可为每个奖励箱追加原版或数据包战利品表，默认空列表。内置道具池使用可扩展的 procedural_dungeons:rewards/* 物品标签，缺少模组时跳过未注册的条目。
- `rewardItem` 可填原版或已安装模组的物品 ID。未使用有效基础表时，按 `rewardCount` 的数量放入刷出的奖励箱。

## 构建

使用 Java 21，在项目目录执行 Windows 的 `gradlew.bat build`，或 macOS/Linux 的 `sh gradlew build`。首次构建需要访问 Gradle 与 NeoForge 依赖仓库。JAR 产出于 `build/libs/`，客户端和专用服务器均需安装。
