# 职业商店快线

只适用于**局内职业商店**。售货机、彩票机、车站票务和小游戏兑换若不是同一商品入口，按对应商店追踪，别套职业商店改法。

## 1. 定位职业与来源

用 `sre_role_shop`，或在主仓库执行：

```bash
python -X utf8 tools/sre_agent.py shop '咒术师'
python -X utf8 tools/sre_agent.py shop 'noellesroles:eagle'
```

- `registration` 是 ID 和构造点，`role_override` 是职业类的 `getShopEntries` 候选，`handler` 是 `RoleShopHandler` 中的注册和装配候选，`datapack` 是项目资源/示例中的 JSON 入口。路径相对主仓库，行号从 1 开始。
- `ambiguous` 先确认完整 ID；`not_found` 或没有商品锚点不代表没有商店。对照注册类、继承和玩家分支，或请用户提供运行世界/数据包。例：`bouns:writer` 与历史翻译键中的前缀不一定一致。
- 静态工具不扫运行目录，也不加载游戏。数据包的文件命名空间与运行时 `customrole:<englishId>` 不同；示例不一定已启用。自定义职业先查实际启用的数据包和世界覆盖，再用 function-editer 校验。

## 2. 只改生效入口

[ShopContent](../../src/main/java/io/wifi/starrailexpress/game/ShopContent.java) 的顺序：职业 `getShopEntries(player)`（非 `null`，空列表也会截断后备）→ `customEntries`（常见注册点是 [RoleShopHandler](../../src/main/java/org/agmas/noellesroles/init/RoleShopHandler.java)）→ 有杀手能力才用默认条目。最后统一过 `ShopEvents.MODIFY_ENTRIES`。自定义职业走自身条目，字段见 [CustomRoleData](../../src/main/java/io/wifi/starrailexpress/customrole/CustomRoleData.java) 的 `ShopEntryData`。

- 单职业调价只改该职业条目的基础价，先区分构造器参数、配置价和倍率。若商品来自共享列表或共享条目，先确认改动不会影响其他职业；必要时改职业专属入口，而不是直接改共享默认值。
- 增删/换货先确认 ID、货币、数量、排序及条件。保留未指定的 `canDisplay`、`canBuy`、`onBuy` 和购买次数/冷却；同一物品不同条件出现多次时，先确认目标条目。
- 若反馈是“UI 价格不对”或“扣错钱”，对照 [显示端](../../src/main/java/io/wifi/starrailexpress/client/gui/screen/ingame/LimitedInventoryScreen.java)、[价格同步](../../src/main/java/io/wifi/starrailexpress/shop/ShopPriceTable.java)、[动态价](../../src/main/java/io/wifi/starrailexpress/cca/DynamicShopComponent.java) 和 [服务端购买](../../src/main/java/io/wifi/starrailexpress/cca/SREPlayerShopComponent.java)；折扣券、动态折扣及货币不能当成基础价。

## 3. 验收

Java 改动在主仓库跑一次 `./gradlew compileJava --offline --console=plain`。如果介绍明确写了旧价格或旧库存，按[三语规范](localization.md)只同步相关词条；没写就别改文案。数据包走 schema 校验，用户要求热更时才对目标世界局部重载。若有运行环境，检查该职业、一个不应受影响的职业、显示价与实际扣费；只编译时明确未进游戏实测。

[商店 API 细节](../AI必读/api.md#商店系统--shop-system) · [可复制任务提示词](prompts.md#职业商店)
