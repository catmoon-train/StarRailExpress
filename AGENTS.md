# StarRail Express — Agent 开发入口

Fabric 1.21.1 / Java 21。当前目录是主仓库和 Gradle 聚合根；兄弟模块的拓扑见上一级工作区导航（集成工作区可用）。示例/API 与实现冲突时，以当前源码和测试为准。

## 先选路线

| 当前任务 | 第一站 |
| --- | --- |
| 改职业商店的价格、商品或购买条件 | 先用 `sre_role_shop` 或 `python -X utf8 tools/sre_agent.py shop '<职业名或ID>'`；看[商店快线](docs/agent/role-shop.md)，不要先扫全仓 |
| 改语言键、U 键介绍或物品文案 | 有键就用 `sre_lang_key` 或 `python -X utf8 tools/sre_agent.py lang '<完整键>'`；按[三语与介绍规范](docs/agent/localization.md)改 |
| 快修、排障、跨系统大改怎么描述和验收 | [可复制提示词](docs/agent/prompts.md)；单点改只读命中的实现，大改先明确不变量与回归边界，再按可验证切片实施 |
| 连接源码定位、数据包热更或第三方 MCP | [MCP 接入](docs/agent/mcp.md)，区分源码定位与运行世界 |
| 按键、RoleData、新职业测试标记、训练场房间或粒子发包 | [专题编码约定](docs/agent/coding-reference.md) |
| 玩法结构、新职业/方块、Ponderer、地图、模式、指令和完整 API | [专题资料索引](docs/AI必读/README.md)，只打开命中的条目 |

完整入口：[Agent 工作台](docs/agent/README.md)。源码导航：`io.wifi.starrailexpress` 为引擎底座；内容和大部分模式在 `org.agmas.noellesroles`；职业池与修饰符框架在 `org.agmas.harpymodloader`；衍生修饰符与扩展查 `pro.fazeclan.river.stupid_express` / `net.exmo.sre`。

## 构建和红线

- Java 改完一个功能块后跑 `./gradlew compileJava --offline --console=plain`；需要成品才跑 `./gradlew remapJar --offline --console=plain`（`build/libs/starrailexpress.jar`）。仅文档/工具改动对其自身做检查。**禁止 `runDatagen`**：provider 已删除，会覆盖已跟踪的 `src/main/generated`。
- 业务/职业优先调用现有引擎 API；未经用户许可不修改 `SRERole.java`。依赖、模组版本号不擅自改；需要依赖使用正常仓库，不直接丢 JAR，也不修改代理或写绕过脚本。Git 身份与签名见[开发红线](docs/AI必读/AI_GITHUB_DEVELOPMENT_RULES.md)。
- 看待改代码里的 AI 注释和约束；提交文本用 UTF-8 无 BOM，Javadoc 和代码注释用简体中文。
- 事件统一注册一次，回调路由到当前局内职业；不动态注册，不为每实例注册。
- 新增「时刻」在 `MomentType` 登记；由 `MomentManager.trigger/end` 管起止、`progress` 计时、`isPaused` 判亡命徒暂停，不在职业/模式自写倒计时、一局一次守卫或循环音乐。见 [API 的时刻系统](docs/AI必读/api.md)。
