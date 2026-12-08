---
name: modular-wheelchair
description: 在 StarRailExpress 中开发和排查模块化轮椅。适用于新增模块、修改底盘与嵌套挂点、接入拆装小游戏、调整驱动或工作灯，以及排查创造编辑器、世界模型与点击命中错位。
---

# 模块化轮椅开发

从[模块化轮椅开发指南](../../docs/模块化轮椅开发指南.md)找到与任务对应的小节。新增模块可直接读“完整开发例：从电机 JSON 到实际驱动”，其中列出了物品注册、数据组件、模型、翻译和行为提交点。下列类均位于 [wheelchair 包](../../src/main/java/org/agmas/noellesroles/wheelchair)，除非另有说明。

## 选择改动入口

| 任务 | 先看哪里 | 实现要点 |
| --- | --- | --- |
| 新增模块或改数值 | [模块定义](../../src/main/resources/data/noellesroles/wheelchair/modules)、`ChairCatalog`、`ChairData.ModuleDefinition` | 同行为的数值变体优先复用已有 `behavior`。新增独立物品时对齐模块 ID、`ModItems` 注册名、`icon`、物品模型和中英文译名。被动效果参考电机；需要玩家持续输入的主动效果参考 `ChairCannon`。 |
| 改底盘、扩展坞或承重 | [默认底盘](../../src/main/resources/data/noellesroles/wheelchair/chassis/default.json)、`SocketModule.attachSlots`、`canInstall`、`replaceModule`、`updateSlot` | 通过模块定义的 `slots` 添加子槽。`body/left/port_a` 这类路径决定归属。安装时校验每一级承重；修改父挂点时检查后代坐标和继承的 allow、deny。 |
| 增加拆装条件 | `ModuleInteractionCondition.Registry`、`interactSlot`、`advance`、`conditionInput` | 在槽位的 `install` 或 `remove` 指定条件。按任务隔离进度，处理完成和取消；由服务端在提交时复核手持物、目标与装配。 |
| 改 GUI 或修复点击 | `ChairManagement`、`client/ChairScreen`、`client/ChairPreview`、`WheelchairModuleEntity.worldAnchor`、`client/ChairModuleRenderer` | 服务端用当前底盘姿态定位交互实体，客户端用同帧插值后的底盘姿态绘制模块，两者共用挂点变换。用仅左侧安装模块的新车分别检查静止点选与行驶转弯时的外观。 |
| 调整驱动或光照 | `ModularWheelchairEntity.tick`、`getRiddenSpeed`、`tickRidden`；[工作灯光源入口](../../src/main/java/org/agmas/noellesroles/client/DynamiclightsEntry.java) | 轮子与履带按接地状态分侧贡献速度，均值决定推进、差值决定偏转。只调工作灯范围时优先检查 `WORK_LAMP_RADIUS` 和 `WORK_LAMP_DEPTH`。 |
| 改乘坐、驾驶或击杀归属 | [乘坐、驾驶与击杀归属](../../docs/模块化轮椅开发指南.md)；`WheelchairEntity.seatCapacity`、`ModularWheelchairEntity.getControllingPassenger`、`ChairCannon` | 可乘坐数量按已安装的座位模块计算；驾驶者为首位上车者或车锁持有者；轮椅武器造成的死亡记在开火者名下。 |

## 保持装配行为一致

- `ModuleDefinition` 存类型参数，`ModuleInstance` 存每件模块的电量、货物、开关和自定义挂点，`WheelchairAssembly` 存整车装配。世界子实体可由车体重建。新增持久字段时，沿“模块物品 → 安装 → 修改 → 拆下”和“整车收起 → 放置 → 读档”两条路径检查 Codec、旧数据默认值和状态恢复。
- 创造模式可编辑，旁观模式只读，生存和冒险通过世界实体交互。创造编辑请求和世界拆装最终都走服务端装配校验。为模块增加功能时保留普通轮椅的原有行为。
- 新车无预装配件，底部轴承槽连接行走机构。底板属于底盘，靠背与扶手属于座位。乘坐依赖已安装的座位；拆父模块前先拆已装子模块；整车收起时保留装配树。

## 交付验证

本项目的轮椅开发按用户约定默认只做静态验证，实机验证由用户进行。根据改动核对调用路径、组件往返、资源 JSON、注册 ID 和模型引用。除非用户另行要求，跳过 Gradle 编译、测试和游戏启动。交付时写明已核对的内容，以及最能区分修复是否生效的实机场景。
