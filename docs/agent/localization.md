# 三语与职业 / 物品介绍规范

入口：[AGENTS.md](../../AGENTS.md)。改文案先查完整键：`python -X utf8 tools/sre_agent.py lang 'announcement.star.role.warlock'`（或 `sre_lang_key`）。先补简体，再同步繁体和英语，保持机制、数值和组件一致。新增职业另同步 `src/main/resources/data/starrailexpress/role_pools.json` 的对应投票池。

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
- 统一用「修饰符」，不用「标记 / mark」代称；不写真心情/假心情等隐藏类型；避免 HUD、粒子、附身、spectate 等开发侧用语。
- 不写固定刷新概率和生成人数阈值，U 键会按当前配置显示。避免机械罗列；尊重用户给出的概括示例，同时保留关键机制、数值和约束。每个完整句子用 JSON `\n` 单独成行。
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

`info.screen.roleid.<id>.simple` 是操作版，通常 6–12 行：阵营与胜利关系 → `## 胜利条件` → 适用场景或出现方式（不写固定刷新概率或人数阈值）→ 每个技能的按键、目标、效果、冷却、充能 → 关键机制与数值 → 商店与道具 → 风险。可参考 `eagle`、`roulette_devil`、`warlock`、`blood_feudist`。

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
