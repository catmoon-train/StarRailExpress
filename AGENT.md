# 注意事项
在你写代码之前，请阅读 `docs/AI必读/*.md` 与 `docs/*.md`

`docs/AI必读/*.md` 与 `docs/*.md` 中的 API 可能已过时。以实际为准。

如果写职业，请先看 `docs/AI必读/AI创建新职业攻略.md` (./docs/AI必读/AI创建新职业攻略.md)：里面是可直接抄的模板、真实文件路径、翻译键位置对照表与踩坑清单（原则：职业逻辑集中在 SRERole 子类与 RoleData 里，便于维护且更节省token）。

如果写方块，请先看 `docs/AI必读/新增方块攻略.md`：注册 / 方块状态 / 资源 / 语言 / 创造分页的模板与真实文件路径，外加踩坑清单（不可见方块、区域效果方块、中键保留状态等）。

文件中的AI提示词与注释十分重要，你不能忽视。

按键绑定原则：优先不使用新的按键绑定，复用旧的（功能类似且不冲突时）。

按键绑定注册是常量，不应该动态注册。

避免与当前的和MC的按键冲突。

冷门按键绑定应该使用冷门的按键，比如小键盘上的按键。

UI打开不一定必须要按键绑定，也可以写客户端命令打开。客户端命令注册位置：`SREClientCommand.java`

功能类似或相同的尽量使用同一按键。

# 有关依赖

尽量不引入新依赖。引入的新依赖请不要直接丢文件。而是使用在线资源下载。

# 版本号

不要随便改模组版本号。版本号应当由人工手动更改。

# 有关玩家职业数据

你可以使用SRERole中的 
```java
.setRoleData(RoleData实例类::new)
```

RoleData实例类：可以extends SimpleRoleData，或是 implements RoleData
因为每次实例都是创建新的，理论上你不需要init和clear。
获取此实例类方法是 `RoleData.getNullable(类.class, 玩家)`
或者 `RoleData.getOptional(类.class, 玩家);`

！！！尽量使用此API，不要使用CCA！！！

# 语言文件
遵循使用翻译键，优先补全 `zh_cn.json`。

## 语言文件分工（不要写错文件）

| 键 | 放哪个文件 |
| --- | --- |
| 职业名 `announcement.star.role.*`、职业目标 `announcement.star.goals.*`、胜利标语 `announcement.star.win.*` / `game.win.star.*` | `assets/role_name_goals/lang/{zh_cn,zh_tw,en_us}.json` |
| 职业详细介绍 `info.screen.roleid.*` | `assets/role_modifier_intro/lang/{zh_cn,zh_tw,en_us}.json` |
| 技能介绍 `skill.noellesroles.*.desc` | `assets/skill_intro/lang/{zh_cn,zh_tw,en_us}.json` |
| 物品介绍 `item.*.desc` | `assets/item_intro/lang/{zh_cn,zh_tw,en_us}.json` |
| 物品名、界面文本、运行时提示 `message.*`、技能名 `skill.*` | `assets/noellesroles/lang/{zh_cn,zh_tw,en_us}.json` |

> 职业名 / 目标 / 胜利标语**一律**写在 `role_name_goals/lang`，不要写在 `noellesroles/lang`：
> `tools/ponder_*.py`、`tools/extract_ponder_role_facts.py` 等脚本只从 `role_name_goals/lang` 读取职业名与目标。

## 职业 / 物品介绍文案规则
面向玩家的介绍文案（如 `src/main/resources/assets/role_modifier_intro/lang/*.json` 的 `info.screen.roleid.*`，以及 `noellesroles` 的语言键）遵循以下原则：

- **不写过场与技能演出**：不要写镜头拉近、画面演出、粒子特效演出等玩家不可见、不关心的“过场”描述。
- **不写代码里的表现方式**：切换动画、发光、播放音效、粒子特效这类“代码怎么表现”的内容**不是职业特性**，不要写进介绍。
  只写玩家能操作、能据此决策的规则（例如“使用开关可在正常人形与小型立体机动模式之间切换”，而不是“使用开关会播放切换动画”）。
  同理，「每完成一次演绎会使其发光5秒」这类纯视觉反馈也不写，只保留“每完成一次演绎后10秒分配下一件武器”这类会影响操作的规则。
- **术语统一**：项目里的「修饰符」一律写「修饰符」（如「迷途修饰符」），不要写成「标记 / mark」——修饰符是 `NRModifiers` / `HMLModifiers` 里注册的真实玩法对象，职业介绍里提到它时必须用同一个词。
- **不写心情类型**：真心情 / 假心情（伪装心情）属于系统内部状态，介绍里不写（中立与杀手阵营都默认不写）。
- **面向玩家，避免专业 / 技术术语**：不用 HUD、粒子、附身、spectate 等开发侧或技术词汇，改用玩家能直接理解的说法。
- **不要一组一组地罗列**：避免“X、Y、Z 均计入”“A、B、C 均不可”这种罗列式，改写成通顺连贯的句子。
- **概括实现细节**：部分规则可以概括，不必逐条描述具体实现（如诡物的计数方式、绑定范围、各种中断条件的逐条罗列，可概括成一句话表达核心约束）。
- **给定概括示例必须照做**：当用户给出具体的概括示例时，严格按示例改写，不要自作主张把被要求概括掉的内容（如“可转交”“真实好人（含警长）”等）又加回去。
- **不要漏字漏词**：润色时一个词语都不要少字漏字，不得因润色而丢失关键功能信息——所有机制、数值、约束都要保留。
- **语言通顺连贯**：句子读起来通顺，不要把一句话硬拆成两半（半句 + 半句），也不要有生硬拗口的表述。
- **多语言同步**：`zh_cn.json` 修改后，对应的 `en_us.json` 等语言文件要同步更新，保持内容一致。

- **阵营首句格式**：介绍正文第一句话必须是且只能是“xx阵营”，换行后写明阵营关系：
  - 杀手方中立（只依附杀手）：`中立阵营` 换行 `与杀手一同获胜`
  - 偏好中立 / 好人方中立（只依附平民）：`中立阵营` 换行 `与平民一同获胜`
  - 特殊中立（不绑定具体阵营，依附任意一方）：`中立阵营` 换行 `依附任意一方获胜`
  - 独立胜利中立（有自己的独立胜利条件）：`中立阵营` 换行 `拥有独立胜利条件`
  - 命令方块事件职业：`xx阵营` 换行 `仅由命令方块事件产生。`
  - 文案中的“乘客阵营”统一写作“平民阵营”。
  - **普通杀手阵营 / 平民阵营职业不写阵营关系行**：`与杀手一同获胜` 这句话只属于**杀手方中立**（`setNeutralForKiller(true)`）。
    杀手阵营（如散相客）第一行写 `杀手阵营` 后，第二行直接写本职业的机制内容，不要写“与杀手一同获胜”。

- **先分清四种中立再写文案**（写错会让玩家误判自己的胜负）：
  - **杀手方中立**（`RoleTeam.NEUTRAL_KILLER` → `setNeutralForKiller(true)`）：**只**依附杀手一方获胜，文案写“与杀手一同获胜”。
  - **偏好中立 / 好人方中立**（`RoleTeam.NEUTRAL_INNOCENT` → `setNeutralForInnocent(true)`）：**只**依附平民一方获胜，文案写“与平民一同获胜”。
  - **特殊中立**（`RoleTeam.NEUTRAL_SPECIAL` → `setSpecialNeutral(true)`）：**不绑定具体阵营**，依附任意一方（本局谁赢就跟谁，通常还要叠加自己的条件）；
    它**不会影响对局最终结果**（`checkWin` 不返回 `CUSTOM`，`CustomWinnerClass` 里也没有它的分支）。文案写“依附任意一方获胜”，**不要**写“拥有独立胜利条件”。
  - **独立胜利中立**（`RoleTeam.NEUTRAL_INDEPENDENT_WIN`）：**有自己独立的胜利条件**，可以改写对局结果
    （`checkWin` 返回 `WinStatus.CUSTOM` / `RoleUtils.customWinnerWin(...)`）。文案写“拥有独立胜利条件”。
  - 判定入口：`SRERole#isIndependentWinNeutral()`；U 键分类只看 `RoleTeam.NEUTRAL_INDEPENDENT_WIN.matches(role)`，
    与文案无关。详见 `docs/AI必读/AI创建新职业攻略.md` 的「中立阵营的四种细分」。

- **逐句换行**：介绍文案中每句话之间用 `\n` 换行分隔，即每句话单独成行（一个语义完整的句子占一行，不要靠逗号把多句话挤在同一行）。

- **`.simple` 简短版是「操作版」，不是「概括版」**：`info.screen.roleid.<id>.simple` 要保留重点操作内容，不能只写一句概述。
  参考已有职业（如 `eagle` / `roulette_devil` / `warlock` / `blood_feudist`）的写法，通常 6～12 行，依次覆盖：
  ① 阵营首句与胜利关系 → ② 刷新 / 出现条件 → ③ **每个技能怎么用**（按键、对着谁、效果、冷却、充能）→
  ④ 关键机制与数值（尺寸、时限、次数、金币） → ⑤ 商店与专属道具 → ⑥ 胜利条件 → ⑦ 风险与注意事项。
  禁止出现「功能简介式」的一句话概括（例如只写「扑倒吸取金币长大，产卵后可在死亡时复活」这种没有操作细节的句子）。



# 测试中职业

**所有新加入的职业均应当使用此方法将其标记为测试中职业。**

在职业类的构造器里写一句即可（`org.agmas.noellesroles.utils.TestRoleHelper`）：

```java
public XxxRole(ResourceLocation id, ...) {
    super(id, ...);
    // Xxx 是新加入的职业，标记为测试中职业
    TestRoleHelper.markAsTestRole(this);
}
```

标记之后自动获得两处表现：

- **「测试中职业」标签**（flag `test_role`，显示名走 `screen.roleintroduce.flag.test_role`）：U 键职业介绍页的分类筛选可以按它过滤，职业简介页的「标签」栏里也会列出它；
- **U 键介绍页顶部的红色标记**：选中职业后，顶部（显示职业名的那一行）职业名左侧自动显示红色的「(测试中职业)」，鼠标悬停在它上面会显示提醒文案（翻译键 `screen.roleintroduce.test_role.tip`）。左侧列表里的职业名**不**加这个标记。

常用方法：

| 方法 | 说明 |
| --- | --- |
| `TestRoleHelper.markAsTestRole(SRERole)` | 把职业标记为测试中职业（自动挂上 `test_role` 标签），返回传入的职业 |
| `TestRoleHelper.isTestRole(SREAbstractInfoClass)` | 判断该职业 / 修饰符是否为测试中职业 |

> 已经标记的职业：`odm_scout`、`agent47`、`navigator`、`director`、`lead_actor`、`southern_cockroach`、`scatterer`。

# 粒子发包（服务端）

`ServerLevel.sendParticles(...)` 每次调用都会构造**一个** `ClientboundLevelParticlesPacket`，发给 32 格内**每个**玩家；包里的 `count` 参数才是"这次生成几颗粒子"，不额外增加包体积。

**禁止在循环里反复调用 `sendParticles` 来凑粒子数**，需要 N 颗就传 `count = N`：

```java
// 错误：N 个包 × 玩家数
for (int i = 0; i < 20; i++) level.sendParticles(P, x, y, z, 1, 0.3, 0.3, 0.3, 0.0);

// 正确：1 个包
level.sendParticles(P, x, y, z, 20, 0.3, 0.3, 0.3, 0.0);
```

服务端写粒子优先用 `io.wifi.starrailexpress.util.ParticleFx`（`burst` / `sphere` / `segment` / `region`），它保证一次调用只发一个包，语义见其类注释。场景方块用 `org.agmas.noellesroles.scene.SceneParticles`。

代价是环形/螺旋/柱状这类"按形状摆点"的效果会退化成中心高斯团——网络与性能优先时接受这一取舍；反之也不要为了形状再写回循环。

面向单个玩家的私有包 `sendParticles(ServerPlayer, ...)`、以及位置随玩家变化的"每玩家一包"不适用本条。

## 自定义形状粒子：服务端发 id，客户端渲染

环形、螺旋、沿轨迹、跟随实体、多边形范围提示等形状，**用原版包表达不了**（原版只能"在一个点按高斯散布"），而为了摆形状在服务端循环里逐点发包又会把包数放大成百上千倍。

约定：**服务端只发一个包（id + 原点 + 时长 + 参数），形状由客户端按 id 生成**（客户端逐点 `addParticle` 不进网络，形状可以任意复杂）。

服务端（一个包，可携带多条）：

```java
ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mymod", "shock_wave");
ParticleFx.sendCustom(level, id, pos, 20, 6.0F, 0.5F);        // 一条，参数含义由客户端处理器定义
ParticleFx.sendCustomBatch(level, center, entries);           // 同一时刻多条：合并成一个包
```

客户端（注册一次，按 id 生成形状）：

```java
CustomParticleHandlers.register(id, (level, origin, durationTicks, params) -> {
    double radius = params.length > 0 ? params[0] : 1.0D;
    for (int i = 0; i < 64; i++) {
        double a = Math.PI * 2.0 * i / 64;
        level.addParticle(ParticleTypes.END_ROD,
                origin.x + Math.cos(a) * radius, origin.y, origin.z + Math.sin(a) * radius, 0, 0, 0);
    }
});
```

约束与行为：单包最多 64 条、每条最多 8 个 float 参数（服务端超限会截断并告警，客户端超限直接断开连接）；广播半径 64 格；**未知 id 客户端静默忽略**，所以服务端可以先上新特效、客户端后续版本再补处理器；同一个 id 客户端重复注册会立刻抛错。

文档：[`docs/AI必读/api.md`](docs/AI必读/api.md) 的「粒子与特效」章节。

# 测试/调试
必须完成一个功能块再一次性进行test

# 编码
请使用 `UTF8 without BOM` 编码

# 反编译
如果你需要反编译，且该反编译后续可能会被用到（即使是其他任务），建议保存在在此项目目录的 `out/<反编译的文件名称（比如minecraft-fabric-1.21.1）>` 中，方便后续使用，且不会被缓存清除。

# 事件注册
请不要动态注册，也不要给每个实例注册事件。考虑注册一个通用事件来调用子实例。
例如：请**不要**在SRERole中给每个SRERole实例注册一个开局事件，而是在**统一事件**里调用当前局内存在的职业的事件。

# SRERole 类
禁止AI直接修改，如需修改请询问用户许可。

# Javadoc 语言
请使用中文而不是英文。开发者均为简体中文使用者。

# 回自己房间 / 训练场假人出生点房间

**规定**：训练场假人的「出生点房间」就是它的初始点位（`TrainingSession.botSpawn` → `TrainingLayout.Area.botSpawn(slot)`），不是房间 1 锚点，也不是死亡位置。

所有「传送回房间 / 取自己房间坐标」的逻辑统一走 `GameUtils.getPlayerRoomSpawnPos(Player)`（传送用 `GameUtils.teleportBackToRoom` / `teleportToRandomRoom`）。**禁止**直接把 `GameUtils.roomToPlayer.get(uuid)` 传给 `getSpawnPos(..., int)`：未分配房间时 `Map.get` 返回 null，自动拆箱会抛 NPE 并让服务器崩溃。