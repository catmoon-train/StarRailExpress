# 职业思索分镜

这里的 Python 数据只在编写时使用。`python -X utf8 tools/gen_ponder_scenes.py` 将分镜编译为独立可编辑的 Ponderer JSON；旧的按介绍关键词猜动作的生成器已改名为 `tools/gen_ponder_scenes_legacy.py`，只作参考，不再产出新场景。请不要用介绍关键词推断行动、死亡对象或物品。酒保、小丑、召回者保留手调资源，不由脚本写入。

每个分组文件只定义 `STORIES` 字典。键是职业 path，值为一组可独立回放的场景。每个场景是 `(主题, 布景, (简中行号, 英文行号, '动作串'), ... )`。行号从 **0** 开始，取 `assets/role_modifier_intro/lang` 中完整介绍 `splitlines()` 原始行，保留标题计数。繁中默认跟简中行号，若不同则用 `(简中行号, 英文行号, 繁中行号, '动作串')`。行号也可用 `'3+4'` 拼接相邻句，`'s3'` 引用 `.simple` 的第 3 行。若某语言没有对应句可直接传入该语言翻译字符串。每个动作串是一拍，拍之间延续位置、形态等。分镜前写简短中文注释标明核对过的 Java 类/方法。阵营、目标、真实商店另由编译器添加，不要重复。示例：

```python
STORIES = {
    # AthleteRoleData：对比加速前后跑完相同路程的时间。
    'athlete': [
        ('movement', 'carriage', (4, 1, 'walk:a:5,3:32'), (2, 2, 'key walk:a:1,3:12')),
    ],
}
```

主题（也是段落 id，重复时自动编号）：`skill movement rescue vision combat tools trap stealth form bond trade investigation survival objective domain defense support event task control`。布景：`carriage`（车厢）、`room`（包厢）、`graveyard`（墓地）、`water`（水池）、`corridor`（走廊）、`stage`（开阔场地）。坐标均为 `x,z` 或 `x,y,z`，缺省 y=1。逻辑舞台约 7×7，推荐 x=1~5,z=2~4，主角 `a` 默认在 2,3，其他演员需要明确创建。位置使用格子编号，渲染时自动居中。`stage` 允许 x=0~6,z=0~5。其余布景尽量走 z=3 一线，room 避开 1,2 / 1,3 / 2,1 / 5,4 / 5,5，graveyard 避开 5,4，water 只走 x=2~4,z=2~4，corridor 避开 3,2。

动作以空格分开，`:` 分参数。物品/实体/方块/粒子/音效 ID 用 `命名空间/路径`，物品和方块默认 noellesroles，其余默认 minecraft。演员 id 用 a/b/c/d 等，地点 P 可以是坐标或已存在的演员 id（仅 `at`/`add`/`walk` 等落位用坐标）。

- `add:b:5,3` 加演员；`at:a:1,3` 瞬移；`walk:a:3,3:20` 走动，`push:b:5,3:12` 击退，`glide:a:4,2,3:15` 平移/飞行。`face:a:b` 面向目标，`hit:a` 挥手，`wait:10` 等待。`swap:a:b` 同时换位。
- `hold:a:物品` 或 `hold:a:-` 清手；`item:物品:P` 放物品；`throw:a:P:物品` 飞向目标，自动清手；`key` 技能键，`next` 切换键，`instinct` 任务本能键；`right`、`left`、`shiftRight`、`shiftLeft` 鼠标，可加 `:物品`；`select` 打开选人面板；`broadcast` `telegraph` 打开对应专用界面。
- `pose:a:crouching` 姿态 standing/crouching/swimming/sleeping/spin_attack/fall_flying；`size:a:0.5` 缩放；`hide:a`、`show:a` 隐身与恢复；`die:b` 原地留尸，`vanish:b` 无尸死亡，`revive:b` 去尸复活，`remove:b` 移除尸体；`mob:实体:P` 生成实体；`skin:a:b` 复制演员皮肤，或 `skin:a:starrailexpress/textures/...png` 换实际皮肤。
- `patrol:P` 用 `create_entity` 的 SNBT 初始化民警的巡逻警车（`noellesroles:road_vehicle`，车型 `patrol`，200 血量）。和 `mob` 共用序号，按出场顺序用 `clear:mob_1` 等清除；地面物品用 `clear:item_1` 等清除。
- `line:P:P:颜色:刻数` 画白、黑、红、绿、蓝轨迹（`white/black/red/green/blue`）；`shoot:a:P:物品` 直射，`spin:a:刻数` 旋身，`ride:a:b:终点:刻数` 带 b 同步移动，`cable:a:挂点:终点:刻数` 钢索移动。`walk`、`push`、`glide` 也必须填写刻数。
- `outline:b:ff4444` 六位 RGB 描边，`outline:b:off` 取消；`mark:P` 高亮格子，`zone:P:1` 范围，`success:P` 绿点成功提示、`alert:P` 红石警示；`fx:粒子:P`、`sound:音效`（必须有源码证据）；`fog:443366` 环境色；`block:方块:P` 放置或用 minecraft/air 移除；`door:P` 放钢门、`open:P` 开门；`domain:领域id` 使用 PonderDomains 支持的领域。
- `hp:20:8`、`shield:0:5` 虚拟血量/盾（20为满），`mood:100:50` 心情百分比；`money:100` 收入 / `money:-100` 花费，`timer:30` 时限秒数，`count:1:3` 进度。`panel:职业id` 展示身份，`inventory:物品,物品` 展示背包示例。`camera:15` 转镜头。状态、按键、选人、字幕由编译器错峰显示，勿用提示标记代替实质动作；只对真实的技能使用键帽。

## 编译器行为与进度

- `stage` 复用 `role_tutorial_common` 空地，其余布景各自对应同名结构；每个段落都以 `show_structure` 开头，主演员 `a` 固定在段落起点。
- 同一拍里连续的状态动作（`hp`/`shield`/`mood`/`money`/`timer`/`count`/`panel`/`inventory`）合成一张状态面板；新面板出现前自动 `dismiss` 上一张，避免叠在一块儿。
- 字幕跟随主演员落点（含换位、击退和搭乘）。连续按键与鼠标提示会等上一条消失再显示，`select` 会显示 40 刻后收起，状态面板至少保留 26 刻；移动、投掷、挥手、旋身占用时间轴，`line` 不阻塞。
- 有真实商店的职业会在段落末尾自动补一段 `shop`；`items` 取职业初始物品与商店物品。
- 进度：可生成的全部 296 个普通模式职业已按源码重做；原 `part14_01.py` 至 `part14_07.py` 已合并为单一可审查文件 `part14.py`（180 个职业）。`bartender`、`jester`、`recaller` 继续保留手工调整资源。其他模式职业（`setOtherModeRole(true)`）不生成思索场景。
- 收尾检查：`python -X utf8 tools/gen_ponder_scenes.py`、`python -X utf8 tools/verify_ponder_scenes.py`、`python -X utf8 tools/audit_ponder_authoring.py`、`python -X utf8 tools/verify_ponder_structures.py`。`verify` 报出的“正文不是介绍原文”是措辞与原文不完全逐字的警告（不是失败）；`audit` 违规数应为 0。
