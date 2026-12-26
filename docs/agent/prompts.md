# 可复制提示词（SRE & Minecraft 极速工作台）

把方括号换成需求；可留空无关字段。前缀 `快做 / 许愿 / 实现 / 生模 / 生图 / 模组 / 排障` 会直连对应的本机技能工作流。全局通用模板另见 [`~/.agents/PROMPTS.md`](file:///C:/Users/canyuesama/.agents/PROMPTS.md)。

## 1. 职业商店快修（`sre-fast-ops`）

```text
快做｜局内职业商店｜[模式/职业中文名或完整 ID]｜把[商品/物品 ID]的[基础价/货币/数量/上架状态]从[预期旧值]改成[新值]。
先用 sre_role_shop 或 python -X utf8 tools/sre_agent.py shop 确认职业覆盖、RoleShopHandler、数据包或共享默认中哪条生效。旧值不符、同名职业或共享列表会影响其他职业时先处理隔离或问我。按最小改动验证，汇报源码锚点、旧→新及是否进游戏验证实扣。
```

## 2. 单点行为 / 三语与 U 键介绍快修（`sre-fast-ops` + `rapid-delivery`）

```text
快做｜[职业/界面/技能及模式]｜把[可观察的旧行为或文案]改为[新行为]｜不变量：[不能改变的行为]。
用 tools/sre_agent.py role/item/lang 一步缩小到真实入口；U 键介绍页保留阵营首行与 [key:skill] / [名称](role:id) 组件规范并同步 zh_cn/zh_tw/en_us。不做顺手重构，一次定向编译绿灯即止。
```

## 3. 许愿新职业 / 新道具 / 新玩法（`wish-realizer`）

```text
许愿｜在 SRE [谋杀/爆破/生化/数据包自定义] 中实现：[一句话愿望，例如一个能布置折跃信标并在触发时互换位置的职业或道具]。
复用现有引擎事件、RoleData、MomentManager 与商店/任务体系（不擅改 SRERole.java，不跑 runDatagen）；配齐服务端权威结算、客户端音效粒子反馈、3D 模型或 16x16 像素贴图、三语词条与 U 键介绍页，跑通 compileJava 与核心规则单测，并给出局内测试指令。
```

## 4. 生长载具 / 枪械 / 道具 3D 模型（`model-growth-studio`）

```text
生模｜目标：[车型/枪械/方块道具名称]｜格式：[SRE vehicle 毫米分组网格 / MC Item JSON / GeckoLib .geo.json]｜尺寸与可动件：[包络尺寸、握持点、车门/炮塔/枪栓枢轴]。
用 Python 参数化脚本按五阶模型生长生成几何（载具遵循 +X左+Y上+Z前及 VehiclePart 逆旋转契约），运行 agent_studio.py model-check 生成四视图预览 PNG 校验比例、枢轴与零退化面后写入资源目录。
```

## 5. 生长像素贴图 / 技能图标 / 宣传海报（`image-growth-studio`）

```text
生图｜目标：[16x16 道具图标 / 技能图标 / 方块无缝贴图 / 海报]｜视觉特征：[剪影特征、主色系、发光或金属材质]｜输出路径：[assets/.../textures/...]。
像素资源用 Python 受控色相偏移调色板程序化绘制（左上 45° 光影 + 有色内描边，禁大图模糊缩放），并用 agent_studio.py image-check 输出四合一质检图确认零脏半透明边与 16px 清晰辨识度。
```

## 6. 高级模组机制 / Mixin / 着色器拓展（`mc-modding-advanced`）

```text
模组｜模块：[StarRailExpress / sre-pack-compat / sre-skin 等]｜拓展内容：[自定义 CoreShader / 世界空间 VBO / MixinExtras 注入 / C2S 网络协议]｜兼容：[专用服 + Iris/Sodium/Punchy]。
先用 javap 核实当前 Loom 映射 JAR 真实字节码与栈平衡；方法级精确标注 remap，C2S 严格服务端零信任校验，渲染与 20 TPS 逻辑时钟解耦；若有 ModernGL 着色器或生产 JAR Mixin，跑完离线编译与 JAR 条目自检。
```

## 7. 疑难排障与跨系统大改（`diagnosing-bugs` / `code-craft`）

```text
排障｜[模式/地图]｜复现：[最短步骤]｜实际：[故障现象]｜预期：[正确结果]｜[日志路径]。
先构造能稳定变红的最小单测或无头探针，列 3-5 条可证伪假设单变量排查，锁定根因后补接缝回归测试并清理所有临时日志。
```

```text
实现｜目标：[跨系统新特性]｜范围：[涉及子模块]｜不做：[非目标]｜验收：[正例 + 负例/边界]。
核对事件单次注册、状态生命周期（含断线/换局清理）、双端权威与旧包兼容；指出唯一需我拍板的歧义后按纵向切片推进，每片保持可编译可验证，最后汇总回归结论。
```
