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
| `customitem:my_gun`、`[customitem:my_gun]`（别名 `custom_item:`） | 自定义列车物品：按该 id 的配置显示图标与名称（没配 displayName 时显示通用的「自定义列车物品」），悬停显示该物品配置的 tooltip 文本；条目已进入 U 键介绍页「物品」分类，点击跳转到该 id 的条目。id 不是 `命名空间:路径`，写配置里的 id 本身（小写）即可 |
| `role:dragon_boy` | 职业阵营图标与职业名 |
| `modifier:lovers`、`mod:lovers` | 修饰符 |
| `skill:dragon_summon` | 按主动或被动技能的注册 ID 找到所属职业，切换到技能页并高亮对应标题 |
| `skill:dragon_boy` | 未匹配到同名技能时，将 ID 当作职业 ID，打开该职业的技能页 |
| `effect:minecraft:speed`、`buff:speed`、`debuff:slowness`、`status:nausea` | 状态效果图标、名称和说明，点击打开效果介绍 |
| `potion_effect:speed`、`potion_effect:minecraft:slowness`、`effect_potion:speed` | 只按药水效果解析：药水瓶图标、效果名与说明，点击打开效果介绍，不受同名药水物品影响 |
| `potion:defense_vial`、`potion:noellesroles:wizard_potion` | 药水物品：显示该药水物品图标与名称，悬停物品说明，点击打开物品介绍 |
| `potion:noellesroles:spellbreaker_potion`、`potion_item:adrenaline` | 仅按药水物品解析：显示该药水物品图标与名称，悬停物品说明，点击打开物品介绍；适合与状态效果重名时强制指定 |
| `potion:speed`、`potion:minecraft:slowness` | 药水效果：显示药水瓶图标与效果名，悬停效果说明，点击打开效果介绍；先匹配药水物品，再匹配药水效果 |
| `enchant:minecraft:riptide`、`enchantment:loyalty` | 附魔书图标与附魔名，悬停显示 `enchantment.<命名空间>.<路径>.desc` 说明；未连接服务器（标题界面、车站入口等）按附魔名称键兜底解析，未知附魔保留原文；没有独立介绍页，不跳转 |
| `entity:minecraft:zombie`、`mob:zombie` | 实体名称与刷怪蛋图标（无刷怪蛋时用标签图标），悬停显示实体名与可选说明；没有独立介绍页，不跳转 |
| `attribute:minecraft:generic.max_health`、`attr:minecraft:generic.movement_speed` | 属性名称（指南针图标），悬停显示属性名与可选说明；没有独立介绍页，不跳转 |
| `block:minecraft:white_bed`、`block:white_bed` | 方块对应的物品图标与名称；悬停/点击打开该方块物品介绍，没有对应物品时不解析 |
| `faction:killer`、`team:killer`、`faction:civilian`、`faction:sheriff`、`faction:neutral` | 阵营彩色标签，悬停显示阵营说明，点击打开专有名词介绍；也支持 `faction:killer_faction` 等词条 ID |
| `term:shield`、`mode:loose_ends`、`gamemode:loose_ends`、`game_mode:loose_ends` | 专有名词全文、游戏模式介绍 |
| `icon:coin`、`icon:heart`、`icon:shield` | 只显示图标，链接到金币、虚拟血量、护盾词条（护盾词条用默认书本图标）；也有 `stamina`、`thirst`、`warmth`、`pollution`、`hunger`；`icon:minigame_coin`（别名 `game_coin`、`minigame_token`）用游戏币图标链接同一个金币词条，不写图标时默认仍是金币图标 |
| `icon:item:revolver`、`icon:role:dragon_boy`、`icon:potion:speed`、`icon:enchant:riptide` | 只显示对应条目的图标，保留悬停和跳转；物品也可简写为 `icon:revolver` |
| `icon:noellesroles:textures/item/riot_shield.png` | 资源包中存在的本地 PNG；纯图片没有对应介绍，悬停显示资源路径，不跳转 |
| `key:skill`、`key:next_skill`、`key:intro`、`key:sneak` | 键帽图标（小方格 + 玩家当前绑定的按键）+ 键位名称，也可写 `key:key.noellesroles.ability`；按键本身不是链接 |
| `key:left_click`、`key:right_click`、`key:middle_click` | Ponder 风格的鼠标图标（左键 / 右键 / 中键高亮）+ 左键 / 右键 / 中键；绑到鼠标上的键位（如 `key:attack`）也会自动画成鼠标 |
| `key:esc`、`key:alt`、`key:r`、`key:enter`、`key:tab`、`key:space` … | 写死在代码里、改不了键的按键：**只画键帽**（`Esc` / `Alt` / `R` …），不跟键位名称；单个字母 `key:r` 自动转大写 |

- 示例：`[肾上腺素](potion:adrenaline)`、`[速度](potion:speed) 2`、`[黑暗](effect:minecraft:darkness)`、`[杀手阵营](faction:killer)`、`[空床](block:minecraft:white_bed)`、`[激流](enchant:minecraft:riptide) III`、`[僵尸](entity:minecraft:zombie)`。
- `item:revolver`、`[item:revolver]`、`{item:revolver}` 都可用。紧邻英文、数字或其他 ID 时用括号划清边界。`potion:` 先匹配已登记的药水物品，再匹配状态效果；需要强制指定时用 `potion_item:` 或 `potion_effect:`（别名 `effect_potion:`）。`enchant:` / `enchantment:` 缩写先按 `minecraft` 查找，再按路径匹配，缺附魔注册表时按 `enchantment.<命名空间>.<路径>` 名称键兜底；`entity:` / `mob:` 与 `attribute:` / `attr:` 使用注册表 ID 或路径匹配；`team:` 等同于 `faction:`，`gamemode:` / `game_mode:` 等同于 `mode:`。
- `[你的写法](role:evil_dragon)` 自定义显示文字；`![石矛](item:dragon_spear)` 只显示图标。ID 使用小写，重名时写完整 `命名空间:路径`。短物品名依次查找 `noellesroles`、`starrailexpress`、`trainmurdermystery`、`stupid_express`、`wathe`、`minecraft`，再查介绍物品列表和全部已注册物品；方块采用相同命名空间顺序并回退到注册表路径匹配。
- 引用后可用 `|icon:...` 覆盖显示的图标，写法与 `icon:` 引用一致，例如 `[游戏币](term:coins|icon:minigame_coin)`：条目解析、名称、说明与跳转目标仍取冒号前的目标，只有图形改变；图标解析不到时保持条目默认图标。
- 无法识别的引用保留原文。反引号中的内容不解析，也可以在引用前加反斜杠转义；不执行 URL、指令或 HTML。
- **完整 ID 必须用冒号 `命名空间:路径`，不能写成点号 `命名空间.路径`**。写成点号（如 `[画家](role:noellesroles.painter)`）时整段 ID 会被当成「路径」去查（`minecraft` 命名空间 + 路径 `noellesroles.painter`），查不到 → 引用失效 → 页面上直接显示 `[画家](role:noellesroles.painter)` 原文。这也意味着 **失效不会报错，只能靠肉眼看介绍页或跑扫描脚本发现**：
  - 只要出现 `](role:xxx.yyy)` 这种「点号」写法就是坏的，应改成 `role:xxx:yyy`（或直接写短名 `role:yyy`，短名按路径查、不校验命名空间）。
  - 注意不是所有角色都在 `noellesroles` 下：`writer`（作家）、`purple_monster`（紫怪）属于 `bouns`，要写 `role:bouns:writer` / `role:bouns:purple_monster`。
  - 排查命令（在仓库根目录跑）：
    ```python
    # 扫描 lang 里所有「点号写法」的失效引用
    import json, io, os, re
    PAT = re.compile(r'\]\(([a-z_]+):([a-z_]+)\.([a-z0-9_]+)\)')
    for ns in sorted(os.listdir('src/main/resources/assets')):
        for lang in ('zh_cn', 'zh_tw'):
            p = f'src/main/resources/assets/{ns}/lang/{lang}.json'
            if os.path.exists(p):
                d = json.load(io.open(p, encoding='utf-8-sig'))
                for k, v in d.items():
                    for m in PAT.finditer(str(v)):
                        print(ns, lang, k, m.group(0)[:60])
    ```

## 语义映射（别按字面索引）

介绍里有些词看起来像原版/通用词，但在本项目中是**专有名词**，必须索引到专有名词页而不是原版效果页：

| 写法 | 正确索引 | 不要写成 |
| --- | --- | --- |
| 中毒（毒与假毒） | `[中毒](term:poison_fake_poison)` | `effect:minecraft:poison`（原版中毒：持续扣血且生命不低于 1，本项目的毒师 / 毒药 / 蜜蜂家族等走的都是独立毒系统） |
| 解毒 / 下毒 | `[解毒](term:poison_fake_poison)`、`[下毒](term:poison_fake_poison)`（标签可自定，目标都指向「毒与假毒」） | 留成纯文字、或指向物品页 |
| 感染 | `[感染](term:infection)` | 职业技能页（如旧的 `skill:skill.noellesroles.infected.infect`） |
| 隔离 | `[隔离](effect:noellesroles:player_isolation)`（玩家隔离） | 留成纯文字 |
| 裂隙 | **不索引**（只是描述用词） | `item:noellesroles:bio_rift`（裂隙物品） |

- 同一篇介绍里第一次出现索引即可，后面再出现不必重复加（按**每个词**算首次，`中毒` 与 `解毒` 各算一次）。
- 有些词里含「毒 / 感染」但是别的东西，**不要**索引：
  - `感染体`（生化狂潮的感染者职业）走 `[感染体](role:bio_infected)`；
  - `解毒剂`、`解毒药丸`、`解毒药` 这类专有道具名保持原文，不要从中间切开 `[解毒]…剂`。
- 覆盖面：职业介绍（`role_modifier_intro` 的 `info.screen.roleid.*` 与 `info.screen.modifier.*`）、技能介绍（`skill_intro`）、物品介绍（`item_intro` 的 `.desc`）都已按此规则补过一遍。
- 自查：`grep -c "effect:minecraft:poison" src/main/resources/assets/*/lang/zh_cn.json` 应为 0；`grep -c "\[感染\](term:infection)体" …` 也应为 0。

## 排版

- `# 标题`、`## 分区`、`### 小标题`（四至六级同小标题），`---` 分割线，`> 提示` 引用块。
- 列表统一显示金色圆点，折行对齐正文。新文案用 `- 条目`；兼容 `* 条目`、`+ 条目`、`1. 条目`、`2) 条目`、`· 条目` 等旧写法。需要保留顺序时写「第 1 步：」等正文。
- `> [!TIP] 按 [key:skill] 召唤`、`> [!WARNING] 注意误杀`、`> [!GOAL] 完成任务` 分别显示绿色技巧、红色警告、金色目标框。每个框占一个逻辑行，内文支持链接、按键及样式。普通 `> 引用` 保留蓝色。
- `[stat:75 秒]`、`[stat:600 RPM]` 将短数值与单位作为一个高亮标签，标签内不嵌套标记。紧凑提示保留数值和提示符，不显示语法。
- `**粗体**`、`*斜体*`、`***粗斜体***`、`~~删除~~`、`==重点==`、单反引号行内代码、三反引号围栏代码块。这里只支持介绍页常用的 Markdown 子集。

## 写在哪里

沿用 `src/main/resources/assets/<目录>/lang/{zh_cn,zh_tw,en_us}.json` 的原键。职业和修饰符用 `role_modifier_intro`，物品用 `item_intro`，技能用 `skill_intro`，效果、术语、模式分别用 `effect_intro`、`term_intro`、`gamemode_intro`。故事、设定、职业目标、已有自定义职业介绍和地图词典里的方块与机制说明也使用相同写法。

物品简介优先 `.desc.simple`，没有就沿用 `.desc`、`.tooltip`、物品名；存在短版时，正文 `.desc` 放在详细介绍，扩展介绍 `ex.item.desc.<命名空间>.<路径>` 仍保留。技能正文可写 `skill.intro.role.<职业路径>` 或 `<技能名键>.desc`，技能名、冷却、充能继续读注册信息。

在介绍页悬停看摘要，左键打开，右键点击右侧面板、鼠标后退键或「返回」标签回到原条目和阅读位置。地图词典跳到 U 键页后按 ESC 返回地图。背包、选角、观战和物品提示等紧凑界面显示可读文字，不接管原来的点击操作。

## 远程图片与 B 站视频（WebView2）

支持在任意使用 `IntroMarkup` / `IntroDocument` 的界面（职业/修饰符/物品/效果/名词/模式/故事/设定介绍页、地图词典、背包卡片）中插入远程图片与 B 站视频，并可通过通用类 `io.wifi.starrailexpress.client.media.WebViewMediaScreen` 与 `WebView2Panel` 在任意 SRE `Screen` 中调用。

| 写法 | 显示与交互 |
| --- | --- |
| `![说明](https://example.com/a.png)` | 在文档流中异步下载并展示远程图片；点击查看大图（支持原生纹理与 WebView2 切换） |
| `![技能演示|240x135](https://example.com/a.png)` | 可在标签末尾用 `|宽x高` 或 `|高` 指定显示尺寸 |
| `[img:https://example.com/a.png]`、`[说明](image:https://...)` | 等价远程图片语法 |
| `[bilibili:BV1xx411c7mD]`、`[bili:av170001]`、`[video:BV1xx411c7mD?p=2&t=30]` | 展示 16:9 视频封面卡片（自动拉取标题/封面/时长），左键用 WebView2 播放 |
| `![教学视频](https://www.bilibili.com/video/BV1xx411c7mD?p=2&t=30)`、`[标题](https://b23.tv/xxxxxx)` | 等价 B 站视频语法；`bilibili.com/opus/...` 等非视频链接保持原文不变 |

- **零内置二进制**：仅通过 JNA 动态调用 Windows 系统已安装的 Edge WebView2 运行时（`EmbeddedBrowserWebView.dll`），不向模组内打包任何 DLL 或浏览器内核。
- **降级与兼容**：非 Windows 系统或未安装 WebView2 运行时自动提示改用系统浏览器打开；全屏模式下提示切换窗口模式（提供「窗口播放」按钮）或用浏览器打开；WebP / AVIF / SVG 图片在原版纹理无法解码时自动切换 WebView2 渲染；仅允许公网 `http/https` 地址，拦截 `localhost`/内网 IP 与非 HTTP 协议。
- **紧凑视图与代码保护**：反引号、围栏代码块和反斜杠转义内的语法不会解析；选角/提示等纯文本视图降级为 `[图片]` 或 `[▶ B站视频: ...]`。
- **「俺寻思」按钮**：职业没有非空 Ponderer 教学场景时，右上角不再显示该按钮，对应区域点击也不再触发。
