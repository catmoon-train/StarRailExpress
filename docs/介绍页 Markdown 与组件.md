# 介绍页 Markdown 与组件

在原有介绍字符串里直接写，不需要新增字段或开启开关。普通文本、逐句换行、空行、`§` 格式码、原版 `Component` 样式和翻译参数仍可使用；旧式 `【小标题】` 可以与新语法混排。职业文案仍按项目约定从阵营首句开始。

```md
杀手阵营
## 相认与召唤
与 [role:evil_dragon] 相认后，按 [key:skill] 使用 [skill:dragon_summon]。
- 冷却 **75 秒**。
- 商店出售 [石矛](item:noellesroles:dragon_spear)，每支 [icon:coin] 60 金币。
> 受击前后 ==1 秒内==召唤，恶龙会替你承受这次伤害。
```

语言 JSON 里用 `\n` 表示换行。例如：

```json
{
  "example": "## 使用方法\n按 [key:skill] 使用 [skill:dragon_summon]。\n> 冷却 **75 秒**。"
}
```

## 组件

| 写法 | 显示与去向 |
| --- | --- |
| `item:revolver`、`[item:minecraft:apple]` | 物品模型与名称，点击打开物品介绍 |
| `role:dragon_boy` | 职业阵营图标与职业名 |
| `modifier:lovers`、`mod:lovers` | 修饰符 |
| `skill:dragon_summon` | 按主动或被动技能的注册 ID 找到所属职业，切换到技能页并高亮对应标题 |
| `skill:dragon_boy` | 未匹配到同名技能时，将 ID 当作职业 ID，打开该职业的技能页 |
| `effect:minecraft:speed`、`buff:speed`、`debuff:slowness`、`status:nausea` | 状态效果图标、名称和说明，点击打开效果介绍 |
| `potion_effect:speed`、`potion_effect:minecraft:slowness`、`effect_potion:speed` | 只按药水效果解析：药水瓶图标、效果名与说明，点击打开效果介绍，不受同名药水物品影响 |
| `potion:defense_vial`、`potion:noellesroles:wizard_potion` | 药水物品：显示该药水物品图标与名称，悬停物品说明，点击打开物品介绍 |
| `potion:noellesroles:spellbreaker_potion`、`potion_item:adrenaline` | 仅按药水物品解析：显示该药水物品图标与名称，悬停物品说明，点击打开物品介绍；适合与状态效果重名时强制指定 |
| `potion:speed`、`potion:minecraft:slowness` | 药水效果：显示药水瓶图标与效果名，悬停效果说明，点击打开效果介绍；先匹配药水物品，再匹配药水效果 |
| `enchant:minecraft:riptide`、`enchantment:loyalty` | 附魔书图标与附魔名，悬停显示原版附魔说明；没有独立介绍页，不跳转 |
| `entity:minecraft:zombie`、`mob:zombie` | 实体名称与刷怪蛋图标（无刷怪蛋时用标签图标），悬停显示实体名与可选说明；没有独立介绍页，不跳转 |
| `attribute:minecraft:generic.max_health`、`attr:minecraft:generic.movement_speed` | 属性名称（指南针图标），悬停显示属性名与可选说明；没有独立介绍页，不跳转 |
| `block:minecraft:white_bed`、`block:white_bed` | 方块对应的物品图标与名称；悬停/点击打开该方块物品介绍，没有对应物品时不解析 |
| `faction:killer`、`team:killer`、`faction:civilian`、`faction:sheriff`、`faction:neutral` | 阵营彩色标签，悬停显示阵营说明，点击打开专有名词介绍；也支持 `faction:killer_faction` 等词条 ID |
| `term:shield`、`mode:loose_ends`、`gamemode:loose_ends`、`game_mode:loose_ends` | 专有名词全文、游戏模式介绍 |
| `icon:coin`、`icon:heart`、`icon:shield` | 只显示图标，链接到金币、虚拟血量、护盾词条；也有 `stamina`、`thirst`、`warmth`、`pollution` |
| `icon:item:revolver`、`icon:role:dragon_boy`、`icon:potion:speed`、`icon:enchant:riptide` | 只显示对应条目的图标，保留悬停和跳转；物品也可简写为 `icon:revolver` |
| `icon:noellesroles:textures/item/riot_shield.png` | 资源包中存在的本地 PNG；纯图片没有对应介绍，悬停显示资源路径，不跳转 |
| `key:skill`、`key:next_skill`、`key:intro`、`key:sneak` | 键帽图标（小方格 + 玩家当前绑定的按键）+ 键位名称，也可写 `key:key.noellesroles.ability`；按键本身不是链接 |
| `key:left_click`、`key:right_click`、`key:middle_click` | Ponder 风格的鼠标图标（左键 / 右键 / 中键高亮）+ 左键 / 右键 / 中键；绑到鼠标上的键位（如 `key:attack`）也会自动画成鼠标 |

- 示例：`[肾上腺素](potion:adrenaline)`、`[速度](potion:speed) 2`、`[黑暗](effect:minecraft:darkness)`、`[杀手阵营](faction:killer)`、`[空床](block:minecraft:white_bed)`、`[激流](enchant:minecraft:riptide) III`、`[僵尸](entity:minecraft:zombie)`。
- `item:revolver`、`[item:revolver]`、`{item:revolver}` 都可用。紧邻英文、数字或其他 ID 时用括号划清边界。`potion:` 先匹配已登记的药水物品，再匹配状态效果；需要强制指定时用 `potion_item:` 或 `potion_effect:`（别名 `effect_potion:`）。`enchant:` / `enchantment:` 缩写先按 `minecraft` 查找，再按路径匹配；`entity:` / `mob:` 与 `attribute:` / `attr:` 使用注册表 ID 或路径匹配；`team:` 等同于 `faction:`，`gamemode:` / `game_mode:` 等同于 `mode:`。
- `[你的写法](role:evil_dragon)` 自定义显示文字；`![石矛](item:dragon_spear)` 只显示图标。ID 使用小写，重名时写完整 `命名空间:路径`。短物品名依次查找 `noellesroles`、`starrailexpress`、`trainmurdermystery`、`stupid_express`、`wathe`、`minecraft`，再查介绍物品列表和全部已注册物品；方块采用相同命名空间顺序并回退到注册表路径匹配。
- 无法识别的引用保留原文。反引号中的内容不解析，也可以在引用前加反斜杠转义；不执行 URL、指令或 HTML。

## 排版

- `# 标题`、`## 分区`、`### 小标题`（四至六级同小标题），`---` 分割线，`> 提示` 引用块。
- `- 条目`、`* 条目`、`+ 条目`、`1. 步骤`、`2) 步骤`；折行时正文与第一行对齐。
- `**粗体**`、`*斜体*`、`***粗斜体***`、`~~删除~~`、`==重点==`、单反引号行内代码、三反引号围栏代码块。这里只支持介绍页常用的 Markdown 子集。

## 写在哪里

沿用 `src/main/resources/assets/<目录>/lang/{zh_cn,zh_tw,en_us}.json` 的原键。职业和修饰符用 `role_modifier_intro`，物品用 `item_intro`，技能用 `skill_intro`，效果、术语、模式分别用 `effect_intro`、`term_intro`、`gamemode_intro`。故事、设定、职业目标、已有自定义职业介绍和地图词典里的方块与机制说明也使用相同写法。

物品简介优先 `.desc.simple`，没有就沿用 `.desc`、`.tooltip`、物品名；存在短版时，正文 `.desc` 放在详细介绍，扩展介绍 `ex.item.desc.<命名空间>.<路径>` 仍保留。技能正文可写 `skill.intro.role.<职业路径>` 或 `<技能名键>.desc`，技能名、冷却、充能继续读注册信息。

在介绍页悬停看摘要，左键打开，右键点击右侧面板、鼠标后退键或「返回」标签回到原条目和阅读位置。地图词典跳到 U 键页后按 ESC 返回地图。背包、选角、观战和物品提示等紧凑界面显示可读文字，不接管原来的点击操作。
