# SRE 专题编码约定

入口：[AGENTS.md](../../AGENTS.md)。仅在修改对应子系统时读取。

## 按键绑定

- 功能相似且不冲突时复用旧按键；新增绑定必须是常量，不动态注册，避开既有和原版按键。冷门功能优先用小键盘等冷门按键。
- 仅用于打开 UI 时，可以用客户端命令，注册位置为 `SREClientCommand.java`。

## 职业数据与测试标记

- 优先 `.setRoleData(RoleData实现类::new)`，不要为单个职业新建玩家 CCA。实现类继承 `SimpleRoleData` 或实现 `RoleData`；每次赋予职业会创建新实例，一般不需手动 `init` / `clear`。读取用 `RoleData.getNullable(类.class, 玩家)` 或 `getOptional(...)`。
- 新职业在构造器内 `TestRoleHelper.markAsTestRole(this)`（`org.agmas.noellesroles.utils.TestRoleHelper`）。它挂 `test_role` flag；U 键可筛选并在简介标签栏展示，选中后顶部职业名前有红色标记及悬停提示，左侧列表不加标记。翻译键为 `screen.roleintroduce.flag.test_role` / `screen.roleintroduce.test_role.tip`；判定用 `TestRoleHelper.isTestRole(SREAbstractInfoClass)`。例：`odm_scout`、`agent47`、`navigator`、`director`、`lead_actor`、`southern_cockroach`、`scatterer`。

## 训练场与玩家房间

训练假人的出生房间锚点是 `TrainingSession.botSpawn` → `TrainingLayout.Area.botSpawn(slot)`，不是房间 1 锚点或死亡位置。统一用 `GameUtils.getPlayerRoomSpawnPos(Player)` 查询，传送用 `teleportBackToRoom` / `teleportToRandomRoom`；不把 `GameUtils.roomToPlayer.get(uuid)` 直接传给 `getSpawnPos(..., int)`，未分房时 `null` 自动拆箱会导致崩溃。

## 粒子与网络

- `ServerLevel.sendParticles(...)` 对 32 格内每名玩家发一个 `ClientboundLevelParticlesPacket`，包内 `count` 整体生成 N 颗。不要循环发 20 个 `count=1` 凑 20 颗。私有包 `sendParticles(ServerPlayer, ...)` 或中心随玩家变化的每人一包不受这条限制。
- 优先 `io.wifi.starrailexpress.util.ParticleFx` 的 `burst` / `sphere` / `segment` / `region`（一次调用只发一包，细节见类注释）；场景方块用 `org.agmas.noellesroles.scene.SceneParticles`。环形/螺旋/柱状退化为中心高斯团是网络和性能取舍，不改回循环发包。
- 环形、螺旋、沿轨迹、跟随实体、多边形等精确形状：服务端发自定义 ID、原点、时长和参数，客户端按 ID 局部 `addParticle`。同一时刻多条用 `ParticleFx.sendCustomBatch(level, center, entries)`。

```java
// 服务端：参数含义由客户端处理器定义。
ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mymod", "shock_wave");
ParticleFx.sendCustom(level, id, pos, 20, 6.0F, 0.5F);

// 客户端只注册一次。
CustomParticleHandlers.register(id, (level, origin, durationTicks, params) -> {
    double radius = params.length > 0 ? params[0] : 1.0D;
    for (int i = 0; i < 64; i++) {
        double a = Math.PI * 2.0 * i / 64;
        level.addParticle(ParticleTypes.END_ROD, origin.x + Math.cos(a) * radius,
                origin.y, origin.z + Math.sin(a) * radius, 0, 0, 0);
    }
});
```

硬约束：每包最多 64 条、每条最多 8 个 `float` 参数（服务端超限截断并告警，客户端超限直接断连），自定义广播半径 64 格。客户端静默忽略未知 ID，重复注册同 ID 抛错。见 [API](../AI必读/api.md)「粒子与特效」。

## 反编译

需复用的反编译结果保存在 `out/<反编译的文件名称>`，如 `out/minecraft-fabric-1.21.1`，避免缓存清理。
