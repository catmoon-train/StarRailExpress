# StarRail Express（SRE）AI 开发规范与快速上手指南

> 本文件是 `StarRailExpress` 核心仓库的**唯一权威 AI 规范入口**。所有文档、注释与代码中的 API 说明如与源码有出入，**一律以实际 Java 源码为准**。

---

## 1. 快速上手与按需文档路由

> ⚠️ **按需只读命中当前任务分支的文档**；不要盲目通读 `docs/*.md` 下的百余篇历史设计稿、单点方案或性能报告。

| 当前任务 | 必读文档（按需打开） |
| --- | --- |
| **了解 SRE 具体玩法与核心类映射** | [`docs/AI必读/项目玩法与架构全景.md`](docs/AI必读/项目玩法与架构全景.md) |
| **Java 新增/重构职业**（模板 + 踩坑清单） | [`docs/AI必读/AI创建新职业攻略.md`](docs/AI必读/AI创建新职业攻略.md) & [`docs/AI必读/角色开发指南.md`](docs/AI必读/角色开发指南.md) |
| **Java 新增自定义方块 / 方块实体** | [`docs/AI必读/新增方块攻略.md`](docs/AI必读/新增方块攻略.md) |
| **制作 3D 职业思索教程（Ponderer）** | [`docs/AI必读/PONDERER_NOTES.md`](docs/AI必读/PONDERER_NOTES.md) & [`docs/AI必读/PONDERER_SCENE_AUTHORING.md`](docs/AI必读/PONDERER_SCENE_AUTHORING.md) |
| **构建独立扩展模组** | [`docs/AI必读/创建模组.md`](docs/AI必读/创建模组.md) & [`CreateExtention.md`](CreateExtention.md) |
| **完整 API 清单**（注意开头过时符号对照表） | [`docs/AI必读/api.md`](docs/AI必读/api.md) |
| **游戏内自定义工具 & 命令速查** | [`docs/AI必读/自定义工具文档.md`](docs/AI必读/自定义工具文档.md) & [`COMMANDS.md`](COMMANDS.md) |
| **新增 / 修改程序化生成的地图（自带地图生成的游戏模式、结算舞台）** | [`docs/程序化地图落点规范.md`](docs/程序化地图落点规范.md) |
| **Git 提交身份与签名红线** | [`docs/AI必读/AI_GITHUB_DEVELOPMENT_RULES.md`](docs/AI必读/AI_GITHUB_DEVELOPMENT_RULES.md) |

---

## 2. 源码包结构地图与构建命令

### 2.1 包边界（`src/main/java/`）
- `io.wifi.starrailexpress.*`：**主模组引擎底座**（`GameMode`、`GameUtils`、`SRERole`、`RoleSkill`、`RoleData`、CCA、网络、地图区域、回放、自定义角色/物品热加载）。**开发业务/职业时只调用其 API，不要擅自改动其源码或直接修改 `SRERole` 类。**
- `org.agmas.noellesroles.*`：**核心玩法内容主开发目录**（绝大多数普通与彩蛋职业、物品、状态效果、独立胜利 `CustomWinnerClass`、副模式如 `echo_freight`、`fourth_room`、HUD 与 UI 界面）。
- `org.agmas.harpymodloader.*`：**职业池权重分配与修饰符框架**（`Harpymodloader`、`SREModifier`、`HMLModifiers`、`WorldModifierComponent`）。
- `pro.fazeclan.river.stupid_express.*` & `net.exmo.sre.*`：**内置衍生修饰符（如恋人/难民）与名签/鹅鸭杀等扩展模块**。

### 2.2 构建与验证
- **日常快速编译检查**：`./gradlew compileJava --offline --console=plain`
- **打成品 JAR**：`./gradlew remapJar --offline --console=plain`（产物 `build/libs/starrailexpress.jar`）
- **禁止运行 `runDatagen`**：datagen provider 已删除，运行会用空产物覆盖已被 Git 跟踪的 `src/main/generated`。

---

## 3. 核心架构与编码红线

- **重要提示词**：代码文件内的 AI 提示词与注释不可忽视。
- **严禁直接修改 `SRERole` 类**：如需修改请先询问用户许可。
- **事件注册**：不要动态注册，也不要给每个实例注册事件。应注册统一事件，在其中调用当前局内存在职业的回调（例如不要在 `SRERole` 中为每个实例注册开局事件）。
- **时刻统一走 `MomentManager`**：新增任何「时刻」必须在 `MomentType` 登记，用 `MomentManager.trigger/end` 管起止、用 `MomentManager.progress` 计时、用 `MomentManager.isPaused` 判亡命徒暂停；禁止在职业/模式里自写倒计时、一局一次守卫或循环音乐。详见 [`docs/AI必读/api.md`](docs/AI必读/api.md)「时刻系统」。
- **依赖与版本号**：尽量不引入新依赖（确需引入时使用在线资源下载，勿直接丢 JAR 文件）；**不要擅自修改模组版本号**，版本号由人工手动更改。
- **编码与 Javadoc**：一律使用 **`UTF8 without BOM`** 编码；Javadoc 与代码注释使用**简体中文**（开发者均为简体中文使用者）。
- **反编译存放**：需要反编译且后续可能复用时，保存在 `out/<反编译的文件名称>`（例如 `out/minecraft-fabric-1.21.1`），避免被缓存清除。
- **测试节奏**：完成一个功能块后再一次性进行测试。
- **Git 提交合规**：严禁伪造 Git Author 或绕过/关闭提交签名，详见 [`docs/AI必读/AI_GITHUB_DEVELOPMENT_RULES.md`](docs/AI必读/AI_GITHUB_DEVELOPMENT_RULES.md)。

---

## 4. 按键绑定原则

- 优先复用旧按键（功能类似且不冲突时），不要随意新增按键绑定。
- 按键绑定注册必须是常量，不应动态注册，并避免与现有按键及 MC 原版按键冲突。
- 冷门功能优先使用小键盘等冷门按键；**UI 打开不一定需要按键绑定**，也可编写客户端命令打开（客户端命令注册位置：`SREClientCommand.java`）。

---

## 5. 玩家职业数据（`RoleData` 优先于 CCA）

使用 `SRERole` 链式注册 `.setRoleData(RoleData实例类::new)`：
- `RoleData` 实现类可 `extends SimpleRoleData` 或 `implements RoleData`；每次赋予职业都会创建新实例，理论上无需手动 `init` 与 `clear`。
- 获取实例：`RoleData.getNullable(类.class, 玩家)` 或 `RoleData.getOptional(类.class, 玩家)`。
- **尽量使用 `RoleData` API，不要为单个职业新建玩家 CCA。**

---

## 6. 回自己房间 / 训练场假人出生点房间

- **规定**：训练场假人的「出生点房间」就是它的初始点位（`TrainingSession.botSpawn` → `TrainingLayout.Area.botSpawn(slot)`），不是房间 1 锚点，也不是死亡位置。
- 所有「传送回房间 / 取自己房间坐标」的逻辑统一走 `GameUtils.getPlayerRoomSpawnPos(Player)`（传送用 `GameUtils.teleportBackToRoom` / `teleportToRandomRoom`）。
- **禁止**直接把 `GameUtils.roomToPlayer.get(uuid)` 传给 `getSpawnPos(..., int)`：未分配房间时 `Map.get` 返回 `null`，自动拆箱会抛 NPE 并导致服务器崩溃。

---

## 7. 测试中职业标记（`TestRoleHelper`）

**所有新加入的职业均应当在构造器里标记为测试中职业**（`org.agmas.noellesroles.utils.TestRoleHelper`）：

```java
public XxxRole(ResourceLocation id, ...) {
    super(id, ...);
    // Xxx 是新加入的职业，标记为测试中职业
    TestRoleHelper.markAsTestRole(this);
}
```

标记后自动获得两处表现：
1. **「测试中职业」标签**（flag `test_role`，显示名 `screen.roleintroduce.flag.test_role`）：U 键职业介绍页可按其筛选，简介页「标签」栏也会列出。
2. **U 键介绍页顶部红色标记**：选中职业后，顶部职业名左侧自动显示红色的 `(测试中职业)`，悬停显示提醒文案（`screen.roleintroduce.test_role.tip`）；左侧列表里的职业名**不**加该标记。

| 常用方法 | 说明 |
| --- | --- |
| `TestRoleHelper.markAsTestRole(SRERole)` | 把职业标记为测试中职业（自动挂上 `test_role` 标签），返回传入职业 |
| `TestRoleHelper.isTestRole(SREAbstractInfoClass)` | 判断职业 / 修饰符是否为测试中职业 |

> 已标记示例职业：`odm_scout`、`agent47`、`navigator`、`director`、`lead_actor`、`southern_cockroach`、`scatterer`。

---

## 8. 服务端粒子发包与自定义形状粒子

`ServerLevel.sendParticles(...)` 每次调用都会构造**一个** `ClientboundLevelParticlesPacket`，发给 32 格内**每个**玩家；包内 `count` 参数才是“生成几颗粒子”，不额外增加包体积。

**禁止在循环里反复调用 `sendParticles` 来凑粒子数**，需要 N 颗就传 `count = N`：

```java
// 错误：N 个包 × 玩家数
for (int i = 0; i < 20; i++) level.sendParticles(P, x, y, z, 1, 0.3, 0.3, 0.3, 0.0);

// 正确：1 个包
level.sendParticles(P, x, y, z, 20, 0.3, 0.3, 0.3, 0.0);
```

- 服务端发粒子优先用 `io.wifi.starrailexpress.util.ParticleFx`（`burst` / `sphere` / `segment` / `region`，一次调用只发一个包，语义见类注释）；场景方块用 `org.agmas.noellesroles.scene.SceneParticles`。环形/螺旋/柱状退化成中心高斯团是网络与性能优先下的预期取舍，不要改回循环。
- 面向单个玩家的私有包 `sendParticles(ServerPlayer, ...)` 以及位置随玩家变化的“每玩家一包”不适用本条。

### 自定义形状粒子（服务端发 ID，客户端渲染）
环形、螺旋、沿轨迹、跟随实体、多边形范围提示等形状，约定**服务端只发一个包（id + 原点 + 时长 + 参数），形状由客户端按 id 本地 `addParticle` 生成**：

```java
// 服务端：
ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mymod", "shock_wave");
ParticleFx.sendCustom(level, id, pos, 20, 6.0F, 0.5F);        // 单条，参数含义由客户端处理器定义
ParticleFx.sendCustomBatch(level, center, entries);           // 同一时刻多条合并成一个包

// 客户端（注册一次）：
CustomParticleHandlers.register(id, (level, origin, durationTicks, params) -> {
    double radius = params.length > 0 ? params[0] : 1.0D;
    for (int i = 0; i < 64; i++) {
        double a = Math.PI * 2.0 * i / 64;
        level.addParticle(ParticleTypes.END_ROD,
                origin.x + Math.cos(a) * radius, origin.y, origin.z + Math.sin(a) * radius, 0, 0, 0);
    }
});
```

- **硬约束**：单包最多 64 条、每条最多 8 个 `float` 参数（服务端超限截断并告警，客户端超限直接断连）；广播半径 64 格；**未知 id 客户端静默忽略**（支持服务端先上新特效）；同 id 客户端重复注册立刻抛错。详见 [`docs/AI必读/api.md`](docs/AI必读/api.md)「粒子与特效」。

---

## 9. 语言文件分工与职业/物品介绍文案规范

优先补全 `zh_cn.json`，修改后同步更新 `en_us.json`（及 `zh_tw.json`），保持内容一致。新增职业须同步加入 `src/main/resources/data/starrailexpress/role_pools.json` 对应投票池。

### 9.1 语言文件分流（不要写错文件）

| 键 | 放哪个文件 |
| --- | --- |
| 职业名 `announcement.star.role.*`、职业目标 `announcement.star.goals.*`、胜利标语 `announcement.star.win.*` / `game.win.star.*` | `assets/role_name_goals/lang/{zh_cn,zh_tw,en_us}.json` |
| 职业详细介绍 `info.screen.roleid.*` | `assets/role_modifier_intro/lang/{zh_cn,zh_tw,en_us}.json` |
| 技能介绍 `skill.noellesroles.*.desc` | `assets/skill_intro/lang/{zh_cn,zh_tw,en_us}.json` |
| 物品介绍 `item.*.desc` | `assets/item_intro/lang/{zh_cn,zh_tw,en_us}.json` |
| 物品名、界面文本、运行时提示 `message.*`、技能名 `skill.*` | `assets/noellesroles/lang/{zh_cn,zh_tw,en_us}.json` |

> 职业名 / 目标 / 胜利标语**一律**写在 `role_name_goals/lang`，不要写在 `noellesroles/lang`：`tools/ponder_*.py`、`tools/extract_ponder_role_facts.py` 等脚本只从 `role_name_goals/lang` 读取职业名与目标。

### 9.2 面向玩家的介绍文案规则
- **不写过场与技能演出**：不写镜头拉近、画面演出、粒子特效演出等过场描述。
- **不写代码表现方式**：切换动画、发光、播放音效、粒子特效等实现手段不是职业特性，只写玩家能操作、能据此决策的规则（如写“使用开关可在正常人形与小型立体机动模式之间切换”，不写“会播放切换动画”；不写“每完成一次演绎会使其发光 5 秒”，只保留“每完成一次演绎后 10 秒分配下一件武器”）。
- **术语统一**：项目里的「修饰符」一律写「修饰符」（如「迷途修饰符」），不要写成「标记 / mark」。
- **不写心情类型**：真心情 / 假心情属于系统内部状态，介绍里不写（中立与杀手阵营均不写）。
- **面向玩家，去技术术语**：不用 HUD、粒子、附身、spectate 等开发侧词汇，改用玩家直觉理解的说法。
 - **不写刷新概率与生成人数门槛**：介绍里不要为职业 / 修饰符写具体的刷新概率（如「20% 概率出现」），也不要写「至少需要多少人数才会生成」这类人数门槛；这些数值会按当前设置自动生成并显示在 U 键介绍页的对应栏位，写进固定文案只会与配置脱节。
- **不罗列、概括实现、遵循示例**：避免“X、Y、Z 均计入”式罗列，改写为通顺连贯的句子；部分繁琐计数/中断条件可概括为一句话；当用户给出概括示例时严格照做，不擅自加回被概括掉的内容；润色时不得丢失关键机制、数值与约束。
- **逐句换行**：每句语义完整的句子用 `\n` 单独成行，不要靠逗号把多句话挤在同一行。

### 9.3 阵营首句格式与四种中立区分
- 介绍正文第一句话必须是且只能是 `xx阵营`（“乘客阵营”统一写作 `平民阵营`），**普通平民/杀手阵营第二行直接写机制内容，不要写“与杀手/平民一同获胜”**。
- **中立阵营第二行**必须严格对应四种细分（U 键独立胜利分类看 `RoleTeam.NEUTRAL_INDEPENDENT_WIN.matches(role)`，判定入口 `SRERole#isIndependentWinNeutral()`，详见 [`docs/AI必读/AI创建新职业攻略.md`](docs/AI必读/AI创建新职业攻略.md)）：
  - 杀手方中立（`RoleTeam.NEUTRAL_KILLER` / `setNeutralForKiller(true)`）：`中立阵营\n与杀手一同获胜`
  - 偏好中立 / 好人方中立（`RoleTeam.NEUTRAL_INNOCENT` / `setNeutralForInnocent(true)`）：`中立阵营\n与平民一同获胜`
  - 特殊中立（`RoleTeam.NEUTRAL_SPECIAL` / `setSpecialNeutral(true)`，不改写结算，`checkWin` 不返回 `CUSTOM`）：`中立阵营\n依附任意一方获胜`
  - 独立胜利中立（`RoleTeam.NEUTRAL_INDEPENDENT_WIN`，`checkWin` 返回 `WinStatus.CUSTOM` / `RoleUtils.customWinnerWin(...)`）：`中立阵营\n拥有独立胜利条件`；**并且必须单独用一个 `## 胜利条件` 标题写清中立胜利目标**，与现有独立胜利中立职业介绍保持一致。
- 命令方块事件职业：`xx阵营\n仅由命令方块事件产生。`

### 9.4 `.simple` 简短版规范（操作版，非概括版）
`info.screen.roleid.<id>.simple` 须保留重点操作内容（参考 `eagle` / `roulette_devil` / `warlock` / `blood_feudist`），通常 6～12 行，依次覆盖：① 阵营首句与胜利关系 → ② 刷新/出现条件 → ③ **每个技能怎么用**（按键、目标、效果、冷却、充能） → ④ 关键机制与数值（尺寸、时限、次数、金币） → ⑤ 商店与专属道具 → ⑥ 胜利条件 → ⑦ 风险与注意事项。禁止只写一句功能概述。

### 9.5 按键与索引写法（U 键介绍页）
- **按键一律写 `[key:...]`**：介绍里所有对按键的引用都写成 `[key:...]`，页面会渲染成「键帽图标 + 键位名称」（鼠标键渲染成 Ponder 风格的鼠标图标 + 左键/右键/中键），不要再写「按 G 键」「按技能键」「右键」这类纯文字。
  - 常用写法：`[key:skill]`（技能键）、`[key:next_skill]`（技能切换键）、`[key:intro]`（职业介绍）、`[key:left_click]` / `[key:right_click]` / `[key:middle_click]`（鼠标左键 / 右键 / 中键）。
  - 原版键位直接写键位名：`[key:sneak]`、`[key:jump]`、`[key:drop]`、`[key:forward]`、`[key:left]`、`[key:right]`、`[key:sprint]`；模组键位写完整键位名：`[key:fool_prayer]`、`[key:sniper_reload]`。
  - 键位名必须能在 `key.*` 翻译里查到，否则会退回原文显示；不要写「（默认Y键）」这类默认键说明，键帽会自动显示玩家当前绑定的按键。
- **专有名词、物品、职业、药水效果都要索引**：介绍里出现的专有名词（心情值、本能透视、体力、护盾、虚拟血量、xx阵营……）、非原版物品、职业名、药水效果（原版与模组都算）都要用组件语法索引到对应页面，例如 `[护盾](term:shield)`、`[左轮手枪](item:revolver)`、`[护士](role:nurse)`、`[速度](effect:minecraft:speed)`。同一篇介绍里同一个词索引第一次出现即可，不要通篇重复索引。
  - 歧义词按语境选：`傀儡` 一般指玩家傀儡或中文语境下的「傀儡」本身，只有 `mustard`（芥末）/ `mustard_puppet`（傀儡）自己的介绍里才索引到 `role:mustard_puppet`；`骷髅` 一般索引到 `term:corpse`（尸体），只有「骸骨之书」的介绍里才索引到 `role:skeleton`。
  - **不要把更长的词切开来索引**：先确认它是独立名词还是长词的一部分。「标记者」（标记 + 者）与 `role:awesome_binglus`（记者）无关；「保险箱」里的「保险」也不是 `item:noellesroles:insurance`；「烟花弩」是弩装烟花火箭的用法，本身不是物品。拿不准就查源码，或保持纯文本。
  - **「中毒」不是原版中毒效果**：本项目的「中毒 / 假毒」是独立的毒系统，介绍里写 **`[中毒](term:poison_fake_poison)`（专有名词「毒与假毒」）**，不要写 `effect:minecraft:poison`（那是原版中毒：持续扣血且生命不低于 1，只在讲原版药水/原版效果本身时才用）。**「解毒」「下毒」等同一套毒系统的说法也一样索引到 `term:poison_fake_poison`**（如 `[解毒](term:poison_fake_poison)`、`[下毒](term:poison_fake_poison)`）；但 `解毒剂` / `解毒药丸` / `解毒药` 是专有道具名，不要切开索引。
  - **「感染」是专有名词「感染」**：写 **`[感染](term:infection)`**，不要写成某个职业的技能页（如旧的 `skill:skill.noellesroles.infected.infect`）；`[感染体](role:bio_infected)` 是生化狂潮的职业，不要写成 `[感染]…体`。
  - 太泛的词（「技能」「阵营」「杀手」「平民」）不要索引。
- **关联物品**：职业 / 修饰符可以在代码里用 `relatedItems.add(ModItems.XXX)` 挂上关联物品，U 键介绍「关联内容」页会多出「关联物品」分组（例：骷髅 → 骸骨之书）。
- **自定义列车物品写 `customitem:物品id`**（别名 `custom_item:`）：所有自定义列车物品共用同一个注册物品，只有配置里的 id 不同，所以必须用 `customitem:` 而不是 `item:` 来索引，例如 `[疾风刃](customitem:gale_blade)`。id 不是 `命名空间:路径`（写配置里的小写 id 本身）；图标与名称取该 id 的配置，悬停描述默认是该物品配置的 tooltip。
- **完整 ID 必须写 `命名空间:路径`（冒号），写成 `命名空间.路径`（点号）就是失效索引**：例如 `[画家](role:noellesroles.painter)` 解析不到（整串被当成路径去查），页面会原样显示 `[画家](role:noellesroles.painter)` 这段标记，**而且不会报错**。改法是写对冒号：`role:noellesroles:painter`、`item:noellesroles:drawing_board`；或只写短名（`role:painter` 走路径匹配，不校验命名空间）。
  - 命名空间别猜：`writer`（作家）、`purple_monster`（紫怪）在 `bouns` 下，要写 `role:bouns:writer` / `role:bouns:purple_monster`；其余职业、物品、修饰符在 `noellesroles`，特效多为 `noellesroles` / `minecraft`。
  - 写完后自查：`grep -nE "\]\([a-z_]+:[a-z_]+\.[a-z0-9_]+\)" src/main/resources/assets/*/lang/zh_cn.json` 命中 0 条才算干净（详细说明与脚本见 [`docs/介绍页 Markdown 与组件.md`](docs/介绍页%20Markdown%20与组件.md)）。
