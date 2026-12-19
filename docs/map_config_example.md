# StarRailExpress 地图配置参考文档

本文档包含地图注册表（第 1 层）与地图实例配置（第 2 层）的完整 JSON5 示例及字段说明。

**请注意**：配置文件格式为JSON，下面的注释仅供提示使用！实际使用时请删除注释！

## 第 1 层：地图注册表
**文件路径：** `<world>/train_vote_maps.json`  
**加载类：** `ServerMapConfig.java`

```json5
{
  "maps": [
    // ===== 随机地图（特殊条目） =====
    {
      "id": "random",                                            // [必填] 特殊 ID
      "displayName": "gui.sre.map_selector.random",              // [必填] 显示名(支持翻译键)
      "maxcount": 100,                                           // [可选] 最大玩家数, -1 表示无限制
      "canSelect": true,                                         // [可选] 是否可选, 默认 true
      "probability": 100.0,                                      // [可选] 选入投票图池的权重, 默认 100.0, 支持一位小数
      "description": "gui.sre.map_selector.random.desc",         // [可选] 描述(支持翻译键)
      "color": "0xFF4CC9F0",                                     // [可选] 颜色, ARGB 格式
      "gameModes": [],                                           // [可选] 模式限制, 空列表 = 所有模式; 写法见下方「关于 gameModes」
      "repair": {}                                               // [可选] 修复模式配置
    },

    // ===== 普通地图条目 =====
    {
      // --- 基础标识 ---
      // [必填] 对应 train_maps/ 下的 JSON 文件名；支持子目录写法（相对路径，不含 .json）
      // 例："areas3"        -> train_maps/areas3.json
      //     "season1/ice"   -> train_maps/season1/ice.json
      "id": "areas3",
      "displayName": "gui.sre.map_selector.pirate_ship",         // [必填] 显示名(翻译键或直)
      "description": "gui.sre.map_selector.pirate_ship.desc",    // [可选] 描述(翻译键或直)

      // --- 人数限制 ---
      "mincount": -1,                                            // [可选] 最少玩家数, -1 表示无限制
      "maxcount": 100,                                           // [可选] 最多玩家数, -1 表示无限制

      // --- 显示 ---
      "canSelect": true,                                         // [可选] 投票界面是否可选, 默认 true
      "probability": 20.5,                                       // [可选] 选入投票图池的权重, 默认 100.0, 支持一位小数
      "color": "0xFFF72585",                                     // [可选] UI 中显示的颜色 (AARRGGBB)

      // --- 模式限制 ---
      "gameModes": ["sre:murder", "wathe:loose_ends"],           // [可选] 模式限制(可写多项), 空列表 = 所有模式

      // --- 修复模式配置(可选) ---
      "repair": {
        // 克隆条目: 从 source 复制到 target，大小为 size
        "cloneEntries": [
          {
            "source": { "x": 0, "y": 100, "z": 0 },
            "target": { "x": 10, "y": 100, "z": 0 },
            "size": { "x": 5, "y": 5, "z": 5 }
          }
        ],

        // 维修站位置列表
        "repairStations": [
          { "x": 100, "y": 64, "z": 200 }
        ],

        // 锁住的门
        "lockedDoors": [
          {
            "pos": { "x": 50, "y": 64, "z": 30 },
            "lockId": "main_gate",                               // 锁 ID
            "requiredItem": "minecraft:iron_ingot",              // 所需物品
            "consume": true                                      // 开门后是否消耗物品
          }
        ],

        // 物资刷新点
        "lootPoints": [
          {
            "pos": { "x": 100, "y": 64, "z": 200 },
            "category": "weapon",                                // 类别
            "guaranteed": true,                                  // 是否必定刷新
            "chance": 0.5,                                       // 概率(非必刷时)
            "pool": ["minecraft:iron_sword"]                     // 物品池
          }
        ],

        // 逃生路线
        "escapeRoutes": [
          {
            "id": "escape_1",
            "displayKey": "gui.repair.escape.gate_a",            // 显示名翻译键
            "pos": { "x": 0, "y": 64, "z": 100 },
            "capacity": 3,                                       // 容量(人数)
            "requiredItems": ["minecraft:lever"]                 // 激活所需物品
          }
        ],

        // 审判台位置
        "trialStands": [
          { "x": 0, "y": 64, "z": 0 }
        ],

        // 猎人出生点
        "hunterSpawns": [
          { "x": -50, "y": 64, "z": -50 }
        ],

        // 幸存者出生点
        "survivorSpawns": [
          { "x": 50, "y": 64, "z": 50 }
        ]
      }
    }
  ]
}
```

**关于 `probability`（投票权重）**：它是地图被抽入投票图池的权重，不是最终得票率。不填默认为 `100.0`（各图权重相同），支持一位小数；数值越低越不容易出现在投票候选中，填 `0` 则不会被随机抽中。只有在配置 `mapRandomCount >= 0`（即从图池中随机抽取若干张）时才会生效；`mapRandomCount = -1` 时所有可选地图都会进入投票，权重不影响结果。若全部候选权重都是 `0`，会退化为等概率抽取。

**关于 `gameModes`（模式限制）**：这一项决定「这张图在哪些模式下能出现在投票图池里」。

- 空列表（不填、`[]`、或只写了空白字符串）表示**不限制模式**，任何模式下都能被投到。
- 可以写**多项**，多项之间是「或」的关系：任意一项匹配当前模式，这张图就会进图池。
- 每一项推荐写**带命名空间的完整模式 ID**，即模式注册时用的 ID，例如 `sre:murder`、`wathe:loose_ends`、`haiman:role_rotation`、`canyuesama:mob_riot`、`noellesroles:chair_wheel_race`、`noellesroles:echo_freight`。完整 ID 可在 `/tmm:votemap setmode` 的补全列表里看到。
- 为了兼容老配置，只写 path（如 `murder`、`loose_ends`）仍然有效，但对任何命名空间都算匹配；同一个 path 在多个命名空间下都有模式时会有歧义，新配置请写完整 ID。
- 命名空间 `sre` 与 `starrailexpress` 是同一个模组的短/长 ID，按等价处理。
- 投票流程会**先投票确定模式、再抽地图**：模式确定后，`gameModes` 不含该模式的地图不会出现在下一步的地图投票里；投票结果选「随机」时同样只从该模式支持的图里随机。
- 若某个模式的 `gameModes` 把整张图池筛空，服务器会在日志里警告「过滤后没有可投票地图」；`gameModes` 里写了未注册的模式名也会在加载配置时逐条告警。
- 地图实例配置（第 2 层，`<world>/train_maps/<map>.json`）里的同名 `gameModes` 字段用同一套写法，但它是**开局校验**用的：开局时若当前地图没声明支持该模式，`/tmm:start` 会直接拒绝。

## 第 2 层：地图实例配置
**文件路径：** `<world>/train_maps/<mapName>.json`（支持子目录，如 `<world>/train_maps/season1/ice.json`，此时 id 为 `season1/ice`）
**加载类：** `MapManager.java (loadMap)`  
**设置模型：** `AreasSettings.java`

```json5
{
  // =================================================================
  //  必填字段 (导入时验证)
  // =================================================================

  // 玩家出生点
  // ⚠️ 已废弃：加载时会被忽略，日志提示 "Spawn position is not support anymore! Use /setworldspawn instead!"
  //    新图请用 /setworldspawn 设置世界出生点，这里保留只是为了兼容旧文件
  "spawnPos": {
    "x": 3.0,       // X 坐标
    "y": -2.0,      // Y 坐标
    "z": 34.0,      // Z 坐标
    "yaw": 90.0,    // 水平朝向(度)
    "pitch": 0.0    // 垂直朝向(度)
  },

  // 观战者出生点（这个仍然有效）
  "spectatorSpawnPos": {
    "x": 523.0,
    "y": 80.0,
    "z": 224.0,
    "yaw": -90.0,
    "pitch": 15.0
  },

  // 准备区域 (AABB)
  // ⚠️ 已废弃：加载时会被忽略，日志提示 "Ready area config in map config is not support any more"
  //    现在的准备区来自 <world>/readyArea.json（导入校验仍会检查这个键，所以留着无害）
  "readyArea": {
    "minX": -100, "minY": -10, "minZ": -100,
    "maxX":  100, "maxY":  10, "maxZ":  100
  },

  // 游戏区域偏移 (将模板区域便宜到游戏区域)
  "playAreaOffset": {
    "x": 0, "y": 0, "z": 0
  },

  // 游戏区域 (AABB - 玩家可活动范围)
  "playArea": {
    "minX": 505, "minY": 32,  "minZ": 200,
    "maxX": 540, "maxY": 116, "maxZ": 309
  },

  // 重置模板区域 (AABB - 从源区域复制方块用于重置)
  "resetTemplateArea": {
    "minX": 505, "minY": 32,  "minZ": 0,
    "maxX": 540, "maxY": 116, "maxZ": 109
  },

  // 重置粘贴区域 (AABB - 重置时粘贴到的目标区域)
  "resetPasteArea": {
    "minX": 505, "minY": 32,  "minZ": 200,
    "maxX": 540, "maxY": 116, "maxZ": 309
  },

  // =================================================================
  //  可选字段 (根级)
  // =================================================================

  // 房间数量
  "roomCount": 7,

  // 房间位置 (key 为 "1","2","3"... , value 为 Vec3)
  "roomPositions": {
    "1": { "x": 527.0, "y": 60.0, "z": 255.0 },
    "2": { "x": 518.0, "y": 60.0, "z": 256.0 },
    "3": { "x": 523.0, "y": 60.0, "z": 269.0 }
  },

  // 是否禁用地图重置
  "noReset": false,

  // 是否必须复制(不复用模板)
  "mustCopy": false,

  // 药水效果列表 — 格式: "namespace:id,level"
  "effect": [
    "minecraft:speed,2",
    "minecraft:jump_boost,1"
  ],

  // 是否启用小游戏任务系统
  "minigameQuestEnabled": true,

  // 初始物品 — 格式: "itemId;count"
  "initialItems": [
    "minecraft:diamond;1",
    "minecraft:iron_sword;1"
  ],

  // 支持的游戏模式列表 — 空数组 = 所有模式可用；可写多项，推荐写完整模式 ID（如 "sre:murder"），也兼容只写 path（如 "murder"）
  "gameModes": ["sre:murder", "wathe:loose_ends"],

  // 禁用的任务 / 职业 / 修饰符 ID 列表
  // 已迁移到 "settings"（见下文「职业 / 修饰符 / 任务」）；写在根级仍会被读取，
  // 但两者同时存在时以 "settings" 内的值为准，新保存的地图只写 "settings"。
  "disabledTasks": [
    "sleep",
    "eat"
  ],
  "disabledRoles": [
    "killer",
    "jester"
  ],
  "disabledModifiers": [
    "unstable"
  ],

  // 启用的场景任务列表
  "enableSceneTask": [],

  // =================================================================
  //  场景系统 (二选一: scene 或 sceneArea)
  // =================================================================

  // ----- 方式 A: 场景库引用 -----
  "scene": "my_scene_id",

  // ----- 方式 B: 内置场景区域(当不使用 scene 时) -----
  "sceneArea": {
    "minX": 1504, "minY": 41,  "minZ": 200,
    "maxX": 1790, "maxY": 83,  "maxZ": 245
  },
  "sceneScroll": "NONE",                                       // 滚动轴: "X" | "Y" | "Z" | "NONE"
  "sceneDisplayOffset": { "x": 0, "y": 0, "z": 0 },           // 场景显示偏移

  // 场景资产元数据(可选,用于远程下载场景)
  "sceneAsset": {
    "schema": 1,                                               // 格式版本
    "sha256": "abc123...",                                     // 场景文件 SHA256 hash
    "url": "https://example.com/scene.zip",                    // 远程下载 URL
    "trusted": false                                           // 是否可信
  },

  // =================================================================
  //  设置 (AreasSettings) - 推荐嵌套在 "settings" 内
  // =================================================================
  "settings": {

    // --- 动作类 ---
    "canJump": true,                                           // 是否允许跳跃                        默认: false
    "canInLava": false,                                        // 是否允许触碰岩浆                    默认: true
    "canSwim": false,                                          // 禁用跳跃时是否允许水下空格键        默认: false
    "canSimpleSwim": true,                                     // 简单游泳(需水+水下才死亡)          默认: true
    "canUnderWater": true,                                     // 标准水下检测(眼睛入水即死亡)        默认: true
    "allowInDeepWater": true,                                  // 严格水下检测                        默认: true
    "enableOxygenDrowning": false,                             // 氧气耗尽后5秒死亡                   默认: false

    "gravityModifier": 0.0,                                    // 重力修正值, 最终重力 = 0.08 + modifier
    "fallToDeathHeight": 0,                                    // 摔落死亡高度, 0 = 禁用              默认: 0

    "mapStatusBar": "NONE",                                    // 状态栏类型: "NONE" | "WARMTH" | "THIRST" | "HUNGER" | "POLLUTION"

    // --- 视觉/环境类 ---
    "snowEnabled": false,                                      // 雪花效果                            默认: false
    "sandEnabled": false,                                      // 沙尘暴效果                          默认: false
    "fogEnabled": true,                                        // 雾气效果                            默认: true
    "fogEnd": 200.0,                                           // 雾气可见距离(方块)                  代码默认值: 100.0
    "fogShape": "SPHERE",                                      // 雾气形状: "SPHERE" | "CYLINDER"
    "weather": "clear",                                        // 天气: "clear" | "rain" | "thunder"
    "time": 18000,                                             // 游戏内时间(tick)
    "daylightCycle": false,                                    // 是否启用昼夜循环                    默认: false
    "weatherCycle": false,                                     // 是否启用天气循环                    默认: false

    // --- 药水效果（注意：写在 "settings" 里必须是 mobEffects；根级的 "effect" 是旧版别名） ---
    "mobEffects": [
      "minecraft:speed,2",
      "minecraft:jump_boost,1"
    ],

    // --- 音效类 ---
    "haveOutsideSound": false,                                 // 是否启用外部环境音效                默认: false
    "sceneOutsideSound": "train",                              // 背景音效: "none" | "train" | "wind" | "sand_storm" | "snow_storm" | "circus" | "flower_sea" | "indoor_music" | "unwelcome_school" | "zenrianbanka" | "sakura_moyu" | "custom"

    // --- 会议系统 ---
    "meetingEnabled": false,                                   // 是否启用紧急会议                    默认: false
    "meetingPosition": { "x": 0.5, "y": 100.0, "z": 0.5 },     // 会议点坐标（注意不是 meetingX/Y/Z，那三个字段不存在）
    "meetingChairScanBox": {                                   // 自动搜索椅子的范围(AABB)            默认: -12,-3,-12 → 12,3,12
      "minX": -12.0, "minY": -3.0, "minZ": -12.0,
      "maxX":  12.0, "maxY":  3.0, "maxZ":  12.0
    },
    "meetingDiscussSeconds": 60,                               // 讨论阶段时长(秒)                    默认: 60
    "meetingCooldownSeconds": 90,                              // 会议冷却时间(秒)                    默认: 90

    // --- 摇铃会议系统 (右键原版钟方块召开会议) ---
    "bellMeetingEnabled": true,                                // 是否启用摇铃会议                    默认: false
    "bellMeetingStartCooldown": 120,                           // 开局冷却(秒), 开局后多少秒才能摇铃   默认: 120
    "bellMeetingCooldown": 120,                                // 摇铃冷却(秒), 两次摇铃间隔          默认: 120

    // --- 飞机坠落事件 ---
    "planeCrashEventEnabled": false,                           // 开局飞机坠落+震颤+室内客户端假火     默认: false
    "planeCrashTiltYaw": 0.0,                                  // 震颤时玩家统一倾泻朝向(度)          默认: 0 (南)
    "planeCrashSpawnDistance": 0.0,                            // 刷新距离, 0=按游戏区自动估算
    "planeCrashSpawnHeight": 36.0,                             // 相对游戏区顶的高度

    // --- 职业 / 修饰符 / 任务（禁用优先于强制） ---
    "disabledTasks": ["sleep", "eat"],                          // 禁用的非场景任务名
    "disabledRoles": ["killer", "jester"],                      // 禁用的职业 ID（完整 ID 或 path）
    "disabledModifiers": ["unstable"],                          // 禁用的修饰符 ID
    "enabledRoles": ["sre:detective"],                          // 强制进入选择池：无视概率/人数/地图条件
    "enabledModifiers": [],                                     // 强制进入选择池的修饰符
    "forcedRoles": [],                                          // 强制选择：入池 + 池内权重拉满（最大可能被选中）；人数不满足该职业（含绑定职业）的人数限制时不生效
    "forcedModifiers": []                                       // 强制选择：入池 + 不限制数量（尽可能多分配）
  }
}
```

## 附录 A：旧版兼容格式（根级直接写 Settings 字段）
以下字段可直接置于根级，无需 `settings` 嵌套，系统会自动映射到 `AreasSettings`。
（其中 `spawnPos` 与 `readyArea` 已废弃、加载时会被忽略：出生点用 `/setworldspawn`，准备区用 `<world>/readyArea.json`；`canSwim` 映射到 `canSimpleSwim`。另：`effect` 只在根级有效，写在 `settings` 里必须叫 `mobEffects`。）

```json5
{
  "spawnPos": { "x": 3, "y": -2, "z": 34, "yaw": 90.0, "pitch": 0.0 },
  "spectatorSpawnPos": { "x": 523, "y": 80, "z": 224, "yaw": -90.0, "pitch": 15.0 },
  "readyArea": { "minX": -100, "minY": -10, "minZ": -100, "maxX": 100, "maxY": 10, "maxZ": 100 },
  "playAreaOffset": { "x": 0, "y": 0, "z": 0 },
  "playArea": { "minX": 505, "minY": 32, "minZ": 200, "maxX": 540, "maxY": 116, "maxZ": 309 },
  "resetTemplateArea": { "minX": 505, "minY": 32, "minZ": 0, "maxX": 540, "maxY": 116, "maxZ": 109 },
  "resetPasteArea": { "minX": 505, "minY": 32, "minZ": 200, "maxX": 540, "maxY": 116, "maxZ": 309 },

  // --- 旧版根级 Settings 字段 (自动映射) ---
  "canJump": true,
  "canSwim": true,                     // ⚠️ 根级的 canSwim 别名实际映射到 canSimpleSwim（不是 settings.canSwim）
  "gravity": 0.02,                     // 等价于 gravityModifier = 0.02 - 0.08 = -0.06
  "snowEnabled": false,
  "sandEnabled": true,
  "fogEnabled": true,
  "fogEnd": 115.0,
  "fogShape": "CYLINDER",
  "weather": "thunder",
  "time": 6000,
  "daylightCycle": true,
  "weatherCycle": true,
  "haveOutsideSound": true,
  "sceneOutsideSound": "sand_storm",
  "mapStatusBar": "THIRST",
  "enableOxygenDrowning": true,
  "bellMeetingEnabled": true,
  "bellMeetingStartCooldown": 120,
  "bellMeetingCooldown": 120,
  "effect": ["minecraft:speed,2", "minecraft:jump_boost,1"],
  "roomCount": 7,
  "roomPositions": {
    "1": { "x": 527.0, "y": 60.0, "z": 255.0 }
  }
}
```

## 附录 B：数据类型速查

- **Vec3**：`{ "x": 0.0, "y": 0.0, "z": 0.0 }`
- **PosWithOrientation**：`{ "x": 0.0, "y": 0.0, "z": 0.0, "yaw": 0.0, "pitch": 0.0 }`
- **AABB**：`{ "minX": 0, "minY": 0, "minZ": 0, "maxX": 10, "maxY": 10, "maxZ": 10 }`

## 附录 C：枚举值完整汇总

| 字段 | 有效值 |
| :--- | :--- |
| `fogShape` | `"SPHERE"`, `"CYLINDER"` |
| `weather` | `"clear"`, `"rain"`, `"thunder"` |
| `sceneOutsideSound` | `"train"`, `"wind"`, `"sand_storm"`, `"snow_storm"`, `"circus"` |
| `mapStatusBar` | `"NONE"`, `"WARMTH"`, `"THIRST"`, `"HUNGER"` |
| `sceneScroll` | `"X"`, `"Y"`, `"Z"`, `"NONE"` |

## 附录 D：游戏内时间参考值 (tick)

- `0` / `24000` = 日出
- `1000` = 白天
- `6000` = 正午
- `12000` = 日落
- `13000` = 夜晚开始
- `18000` = 午夜
- `23000` = 黎明前夕

## 附录 E：地图背景图 / 缩略图

投票页（`MapVoteScreen`）与轮换页按地图 id 自动查找贴图，id 里的 `/` 会保留为目录层级：

| 用途 | 资源路径 | 说明 |
| --- | --- | --- |
| 全屏背景（优先） | `assets/starrailexpress/textures/gui/maps/background/<id>.png` | 找不到时退回缩略图 |
| 缩略图 | `assets/starrailexpress/textures/gui/maps/<id>.png` | 找不到时画程序化占位图 |

例：id 为 `season1/ice` 时，依次查找 `.../maps/background/season1/ice.png` 与 `.../maps/season1/ice.png`。

- 内置贴图由 **sre-resources**（必装依赖，mod id `sre_resource`）提供，与 `panorama` 等同仓库资源放在一起。
- 贴图通过客户端 `ResourceManager` 实时查询，因此**任意已启用的资源包都可以覆盖或新增**地图背景，F3+T 重载后生效；服务端不做校验（`VERIFY_RESOURCE_PACK_HASHES` 默认关闭）。
- 资源路径只允许 `a-z 0-9 / _ - .`，大写或空格会被归一化（小写化 + 非法字符替换为 `_`）后再查找一次，例如 id `My Maps/Map A` 会去查 `my_maps/map_a.png`。
