# 三语与职业 / 物品介绍规范

入口：[AGENTS.md](../../AGENTS.md)。改文案先查完整键：`python -X utf8 tools/sre_agent.py lang 'announcement.star.role.warlock'`（或 `sre_lang_key`）。先补简体，再同步繁体和英语，保持机制、数值和组件一致。新增职业另同步 `src/main/resources/data/starrailexpress/role_pools.json` 的对应投票池。

## ⚠️ 硬规则：职业介绍（`info.screen.roleid.*`）四条铁律

> **改职业介绍（详细介绍与 `.simple`）前必须先逐条对照，违反任意一条即属于改错，需要返工。**
> 这四条是用户反复强调的硬性约束，与下文其它写法冲突时以本节为准。

1. **禁止写生成人数门槛**——不得出现「在 N 人以上的对局中生成」「仅 N 人及以上出现」「超过 N 人对局」这类写死人数的出现条件（人数阈值会随配置浮动，写死必错）。U 键介绍页会按当前配置自动生成最少人数行（`screen.roleintroduce.role.min_players`）与刷新概率行（`screen.roleintroduce.spawn.chance*`）。出现条件只写地图 / 模式 / 与谁绑定生成；队伍划分、按人数计算的胜利目标等「玩法机制里的具体人数」不在此列。**职业与修饰符都不写刷新概率，也不写最大生成数量**（「最多生成 N 个」「只会有一个」这类都不写，U 键按 `spawnInfo.enableChance` / `maxSpawn` 自动显示）；`canBeRandomedByOtherRoles = false` 的职业同样不要写「不会被其它职业随机到」，U 键会自动显示「不可被其他职业随机」行（`screen.roleintroduce.role.cant_be_randomed`）。
2. **禁止写商店商品价格**——介绍（详细介绍与 `.simple` 都算）里介绍商店的部分，**不允许出现任何具体数值的商品价格**（金币 / 游戏币 / 尸体残骸等任何货币的标价、售价、涨价数值、价格列表都算），统一写成「可以购买 XX」开头。U 键「商店」页签会自动列出该职业的商品与实时价格（`screen.roleintroduce.shop.price`），写死必然与配置脱节。**唯一例外**：技能耗费的价格（释放技能、用技能调取物品所花的钱）可以照写。
3. **简单介绍（`.simple`）不写具体数值**——冷却时间、伤害 / 血量数值一律不写进 `.simple`：能省略就省略，需要描述时用「较长 / 更长」「较短 / 更短」；用武器打连招扣血的，只概括连招，不写扣多少血。**例外**：距离 / 范围格数可以直接写（「4 格内」「半径 5 格」）。耐久点数、金币数额（技能花费与击杀奖励）、百分比、心情值 / 魔力 / 体力 / 能量等其它数值不在此条限制内。详细介绍不受此条限制。
4. **开头必须照抄统一格式，一个字都不许改，也不许漏写**——正文任何内容之前，第一行写阵营索引句：`[杀手阵营](term:killer_faction)` / `[平民阵营](term:civilian_faction)` / `[警长阵营](term:sheriff_faction)` / `[中立阵营](term:neutral_faction)`（「乘客阵营」写「平民阵营」）；第二行按阵营写胜利关系（`拥有独立胜利条件` / `依附任意一方获胜` / `与杀手一同获胜` / `与平民一同获胜` / `与好人一同获胜` / `无任何胜利条件` 等，见下文阵营表）；命令方块事件职业第二行固定 `仅由[命令方块](role:command_block)[事件](term:event)产生。`。**这两行只能原样保留或原样补齐，不允许改写、换词、改索引写法，也不允许省略。** 动手前先看 2～3 个已有职业的介绍格式与索引写法，再落笔。

## 语言文件分流

下列路径位于 `src/main/resources/`，每个 `lang/` 下均为 `{zh_cn,zh_tw,en_us}.json`。

| 键 | 路径 |
| --- | --- |
| 职业名 `announcement.star.role.*`、目标 `announcement.star.goals.*`、胜利 `announcement.star.win.*` / `game.win.star.*` | `assets/role_name_goals/lang/` |
| 职业详细介绍 `info.screen.roleid.*` | `assets/role_modifier_intro/lang/` |
| 技能介绍 `skill.noellesroles.*.desc` | `assets/skill_intro/lang/` |
| 物品介绍 `item.*.desc` | `assets/item_intro/lang/` |
| 物品名、界面、运行提示 `message.*`、技能名 `skill.*` | `assets/noellesroles/lang/` |

职业名、目标和胜利标语不放进 `noellesroles/lang/`；`tools/ponder_*.py`、`tools/extract_ponder_role_facts.py` 等只从 `role_name_goals/lang/` 读名称和目标。

## 面向玩家的写法

- 写玩家能操作和据此决策的规则，不写过场、镜头、技能演出、动画、音效、发光、粒子等表现实现；例如写“每完成一次演绎后 10 秒分配下一件武器”，不描述发光效果。
- 统一用「修饰符」，不用「标记 / mark」代称；不写真心情/假心情等隐藏类型；**杀手阵营与中立阵营职业的假心情、无限体力、能否看到计分板都不用写进介绍**（属于系统自动显示的状态）；避免 HUD、粒子、附身、spectate 等开发侧用语。
- 不写固定刷新概率和生成人数阈值，不写商店商品价格，`.simple` 不写冷却 / 伤害 / 血量数值——见文首「硬规则：职业介绍四条铁律」。避免机械罗列；尊重用户给出的概括示例，同时保留关键机制、数值和约束。每个完整句子用 JSON `\n` 单独成行。
- 胜利条件只讲怎么获胜，不写「未达成则不会获胜 / 会失败」这类反向说明。

## 阵营、胜利与 `.simple`

第一句只写 `xx阵营`（「乘客阵营」用「平民阵营」）。普通平民或杀手第二句直接写机制，不再写同阵营胜利。命令方块事件职业用 `xx阵营\n仅由命令方块事件产生。`。

| 中立分类 | 第二句 |
| --- | --- |
| `NEUTRAL_KILLER` / `setNeutralForKiller(true)` | `与杀手一同获胜` |
| `NEUTRAL_INNOCENT` / `setNeutralForInnocent(true)` | `与平民一同获胜` |
| `NEUTRAL_SPECIAL` / `setSpecialNeutral(true)`，`checkWin` 不返回 `CUSTOM` | `依附任意一方获胜`，另用 `## 胜利条件` 写清依附方式与达成条件（如放贷人「存活到最后依附任意一方获胜」、蟑螂「在达到一定体型后依附任意一方获胜」、雇佣兵「累计击杀满足人数的雇佣目标后」、骷髅「跟随召唤者获胜」） |
| `NEUTRAL_INDEPENDENT_WIN`，`checkWin` 返回 `WinStatus.CUSTOM` 或用 `RoleUtils.customWinnerWin(...)` | `拥有独立胜利条件`，另用 `## 胜利条件` 写目标 |

中立第一句均为 `中立阵营`；U 键独胜分类用 `RoleTeam.NEUTRAL_INDEPENDENT_WIN.matches(role)`，判定入口 `SRERole#isIndependentWinNeutral()`，见 [新职业攻略](../AI必读/AI创建新职业攻略.md)。事件中立里只有[紫怪](role:bouns:purple_monster)按这套写（`## 胜利条件` 写清达成条件，例如「成功同化足够数量的玩家后依附获胜阵营获胜」），其余事件中立维持原样。杀手方中立（`与杀手一同获胜`）与好人方中立（`与平民一同获胜` / `与好人一同获胜`）不适用这套，不主动加 `## 胜利条件`。特殊模式占位职业（如 `discovery_civilian`）例外，按现状直接写「无任何胜利条件」。仅作「成为杀手前空壳」的 `abnormal` 用 `## 胜利条件` 写清一分钟后改写为随机杀手职业、按新职业结算。

`info.screen.roleid.<id>.simple` 是操作版，通常 6–12 行：阵营与胜利关系 → `## 胜利条件` → 适用场景或出现方式（不写固定刷新概率或人数阈值）→ 每个技能的按键、目标、效果、充能 → 关键机制（**不写冷却 / 伤害 / 血量数值，见文首铁律 3**）→ 商店与道具（**只写「可以购买 XX」，不写价格，见铁律 2**）→ 风险。可参考 `eagle`、`roulette_devil`、`warlock`、`blood_feudist`。

### 胜利条件章节

- 只适用于独立胜利中立与特殊中立（以及紫怪）；这两类的详细介绍与 `.simple` **都必须有** `## 胜利条件`，位置统一放在最首位：阵营首句、胜利关系句（`拥有独立胜利条件` / `依附任意一方获胜` 等）与出现条件之后，任何正文之前。介绍里有 `## 出现与关联` 时，胜利条件紧跟在它后面。
- `## 出现与关联` 只写出现 / 地图 / 生成条件，通常就一句话；技能、被动、体型之类的内容挪到正文标题下，不要留在出现章节里。`.simple` 同理：阵营句 → 胜利关系句 → 出现条件条目 → `## 胜利条件` → 其余正文（放在下一个标题下）。
- 标题下只放胜利条件；正文（核心机制、技能、被动、商店、注意事项等）必须落在自己的标题下，靠下一个标题与 `## 胜利条件` 隔开，不能和胜利条件混在同一节。
- 一句话概括胜利目标，不拆成多行条件清单。
- 已经写过的胜利目标沿用原句，只调整位置，不改写；确实没写过时才补写，并且只讲怎么获胜（不写「未达成则不会获胜 / 会失败」）。

## U 键按键与索引

- 按键一律用 `[key:...]`，例如 `[key:skill]`、`[key:next_skill]`、`[key:intro]`、`[key:left_click]`、`[key:right_click]`、`[key:middle_click]`。原版键用 `sneak` / `jump` / `drop` / `forward` / `left` / `right` / `sprint` 等，模组键用完整键位名如 `fool_prayer`、`sniper_reload`。先确认 `key.*` 翻译存在，不写「默认 Y 键」，页面显示用户当前绑定。
- 专有术语、非原版物品、职业名、原版及模组效果，第一次出现时索引：`[护盾](term:shield)`、`[左轮手枪](item:revolver)`、`[护士](role:nurse)`、`[速度](effect:minecraft:speed)`。泛称技能、阵营、杀手、平民不做索引；不拆长词里的「保险」「记者」等片段，也不把烟花弩当作物品。无法确定时核对源码，或保持纯文本。
- 金币与游戏币共用 `term:coins` 词条：文本是「游戏币」时写 `[游戏币](term:coins|icon:minigame_coin)`，只把显示图标换成游戏币素材，仍跳到金币词条；不写 `|icon:` 就是默认的金币图标；「金币/游戏币」这类合并写法保持默认图标。
- 「傀儡」一般不指职业，仅 `mustard` / `mustard_puppet` 自身介绍按语义链接 `role:mustard_puppet`；「骷髅」通常是 `term:corpse`，骸骨之书指职业时是 `role:skeleton`。项目的中毒/假毒、下毒、解毒用 `term:poison_fake_poison`，不是 `effect:minecraft:poison`；解毒剂、解毒药丸、解毒药是道具名，不拆开。「感染」用 `term:infection`，生化职业「感染体」用 `role:bio_infected`，不拆成「感染」加「体」。
- 完整 ID 用冒号：`role:noellesroles:painter`、`item:noellesroles:drawing_board`，或仅用短 ID `role:painter`。不要写成带点的 `role:noellesroles.painter`，错误链接可能原样显示而不报错。命名空间查注册，例 `bouns:writer`、`bouns:purple_monster`，不能从翻译键猜。职业/修饰符的关联物品可用 `relatedItems.add(ModItems.XXX)`，如骷髅 → 骸骨之书。

```bash
rg -n '\]\([a-z_]+:[a-z_]+\.[a-z0-9_]+\)' --glob zh_cn.json src/main/resources/assets
```

新文案不应引入该模式的命中；更多格式见 [介绍页 Markdown 与组件](../介绍页%20Markdown%20与组件.md)。
