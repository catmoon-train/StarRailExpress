# 流量优化 · 60 人规模带宽估算表

> 本表是**静态估算**，用于说明各项优化的相对量级与收益，不替代实测。
> 详细说明见 `docs/traffic-optimization.md`。

## 估算假设

| 项 | 取值 | 说明 |
|---|---|---|
| 玩家数 N | 60 | |
| 带宽上限 | 30 Mbps | = 3,750 KB/s |
| 人均预算 | 62.5 KB/s | 3,750 ÷ 60（按出站为主估算；上行远小于出站） |
| 32 格内玩家数 R32 | 12 | 60 人地图上的典型密度；大厅场景会更密 |
| 64 格内玩家数 R64 | 15 | |
| 原版粒子包 | ≈ 61 B | `ClientboundLevelParticlesPacket` |
| 原版 ActionBar 包 | ≈ 50 B | |
| 自定义载荷 | 20~500 B | 按类型差异很大 |
| 结算快照单片 | ≈ 24,000 B | 24000 字符 JSON |
| 区块包（含光照） | 50~150 KB | `ClientboundLevelChunkWithLightPacket` |

---

## 一、优化前：模组自身产生的流量（Top 热点）

| # | 热点 | 位置 | 频率 | 收件人 | 优化前包/秒 | 优化前 KB/秒 | 占预算 |
|---|---|---|---|---|---|---|---|
| 1 | **结算画面快照** | `settlement/SettlementManager.java:289` | 每 tick × 2 片 | 1（本人） | 2,400 | **57,600** | **153%** |
| 2 | **隐藏效果广播**（8 个同步器合计） | `voice/VoiceEffectSync` 等 | 每 10~20 tick | N−1 = 59 | 最坏 28,000 | 1,708 | 46% |
| 3 | **区块预览突发**（纵火犯剧情） | `ArsonistOverviewChunks.java:174` | 事件触发 | 1（本人） | 512（瞬时） | **51,200**（瞬时） | 136%（瞬时） |
| 4 | 喷火装置火柱 | `FlamethrowerBlockEntity.java:92` | 每 tick × 2 | R32 = 12 | 480 / 个 | 29 | 0.8% |
| 5 | 焚化炉炉火 | `IncineratorBlockEntity.java:61` | 每 tick | R32 = 12 | 240 / 个 | 15 | 0.4% |
| 6 | 老鹰火焰（自定义载荷） | `EagleRole.java:224` | 每 tick | R64 = 15 | 300 | 18 | 0.5% |
| 7 | 冲刺拖尾 | `StrikerRoleData.java:405` | 每 2 tick × 3 | R32 = 12 | 360 | 22 | 0.6% |
| 8 | 糖果光环（7 类） | `AnniversaryCandyManager.java` | 每 2~6 tick | R32 = 12 | ≈ 480 | 29 | 0.8% |
| 9 | 地图重置进度 ActionBar | `ServerTaskInfoClasses.java:232/527` | 每 10 tick | 全体 60 | 120 | 6 | 0.2% |
| 10 | 玩家统计快照 | `PlayerStatsManager.java:277` | 每 5 s × 2 包 | 1（本人） | 24 | 12 | 0.3% |
| 11 | 魔法火焰箭轨迹 | `WizardSpells.java:74` | 事件触发 | R32 | 40（瞬时） | 2.4 | — |
| 12 | 九环火球 | `WizardSpells.java:153` | 事件触发 | R32 | 291（瞬时） | 18 | — |
| 13 | 阴阳剑释放爆发 | `YinYangSwordItem.java:284` | 事件触发 | R32 | 258（瞬时） | 16 | — |

**结论**：模组自身的持续流量里，**结算快照**与**隐藏效果广播**两项就占掉了 30 Mbps 预算的近 200%；
其余持续项（粒子、界面消息、统计）合计在 1%~3% 量级，属于「值得优化但不是瓶颈」。

---

## 二、优化后

| # | 热点 | 优化手段 | 优化后包/秒 | 优化后 KB/秒 | 占预算 | 收益 |
|---|---|---|---|---|---|---|
| 1 | 结算画面快照 | `trafficSettlementFragmentsPerTick` 2 → 1 | 1,200 | 28,800 | 77% | **−50%** |
| 2 | 隐藏效果广播 | `trafficEffectSyncIntervalTicks` 10 → 40 | ≈ 7,000 | 427 | 11% | **−75%** |
| 3 | 区块预览突发 | `trafficChunkPreviewLimit` 512 → 64 | 64（瞬时） | 6,400（瞬时） | 17%（瞬时） | **−87%** |
| 4 | 喷火装置火柱 | `trafficParticleFrequencyDivisor` = 2 | 240 / 个 | 15 | 0.4% | −50% |
| 5 | 焚化炉炉火 | 同上 | 120 / 个 | 7 | 0.2% | −50% |
| 6 | 老鹰火焰 | 同上（时长联动，无闪断） | 150 | 9 | 0.2% | −50% |
| 7 | 冲刺拖尾 | 同上 + 3 包合并为 1 包 | 60 | 4 | 0.1% | **−83%** |
| 8 | 糖果光环 | **常驻改造**：服务端只发一次包，客户端本地渲染 | 0（一次性） | 0 | 0% | **−100%** |
| 9 | 地图重置进度 | `trafficActionBarIntervalTicks` = 10 + 数值未变则跳过 | ≈ 6 | 0.3 | ~0% | −95% |
| 10 | 玩家统计快照 | `trafficStatsSyncIntervalTicks` | 24 | 12 | 0.3% | 按需 |
| 11 | 魔法火焰箭轨迹 | **一次一包、count=N** | 2（瞬时） | 0.1 | — | **−95%** |
| 12 | 九环火球 | **一次一包、count=N** | 2（瞬时） | 0.1 | — | **−99%** |
| 13 | 阴阳剑释放爆发 | **一次一包、count=N** | 3（瞬时） | 0.2 | — | **−99%** |

---

## 三、总体账

| 口径 | 优化前 | 优化后 | 变化 |
|---|---|---|---|
| 模组持续流量（不含结算） | ≈ 1,770 KB/s | ≈ 480 KB/s | **−73%** |
| 模组持续流量（含结算） | ≈ 59,370 KB/s | ≈ 29,280 KB/s | **−51%** |
| 结算瞬时峰值（60 观众） | 57,600 KB/s | 28,800 KB/s | −50% |
| 区块预览瞬时峰值（每观众） | 51,200 KB/s | 6,400 KB/s | −87% |

**60 人 / 30 Mbps 下的判断**：

- 模组自身的**持续**流量在优化后落在 480 KB/s 左右（不含结算），
  相对 3,750 KB/s 的预算约占 **13%**，加上原版必需的实体/区块同步后仍有充足余量。
- **结算**是唯一仍可能独占预算的场景（77%）。若该场景高频出现，
  建议把 `trafficSettlementFragmentsPerTick` 降到 1 并把 `trafficChunkPreviewLimit` 调到 32，
  同时启用 `trafficBandwidthBudgetKbps` 让守护在超限时自动暂停装饰性消息。
- 剩余的大头是**原版**实体追踪与区块发送，模组层管不到；
  若仍超预算，请配合 `server.properties` 的 `view-distance` / `simulation-distance`。

---

## 四、变更清单（对照审计）

| 类别 | 改造前 | 改造后 | 文件 |
|---|---|---|---|
| 结算快照 | 每 tick 2 片 | 可配（默认 2） | `settlement/SettlementManager.java` |
| 隐藏效果广播 | 8 个同步器各自每 10~20 tick 续期 | 发送层统一节流 + 时长 40→240 | `mixin/network/HiddenEffectSyncMixin.java` + 7 个同步器 |
| 区块预览 | 512 个区块一次性灌入 | 单玩家上限可配（默认 128） | `role/arsonist/ArsonistOverviewChunks.java` |
| 糖果光环 | 每 2~6 tick 广播原版粒子 | 服务端发一次 + 客户端渲染 | `content/anniversary/AnniversaryCandyManager.java` + `client/particle/CustomParticleHandlers.PersistentRenderer` |
| 一次性爆发粒子 | 逐点循环发包（40~291 个/次） | 一次一包、count=N | `WizardSpells` / `YinYangSwordItem` / `RivalBladeFx` |
| 持续场景粒子 | 每 tick 广播 | 频率除数门控 | `FlamethrowerBlockEntity` / `IncineratorBlockEntity` / `StrikerRoleData` / `EagleRole` |
| 原版粒子 | 32 格内全发 | 额外可配闸门 | `mixin/world/ServerLevelParticleMixin.java` |
| 界面消息 | 无节流 | 按频道最小间隔 + 数值 diff | `util/SRENetworkMessageUtils.java` / `game/ServerTaskInfoClasses.java` |
| CCA 同步 | 变更即发 | 可配最小间隔 | `mixin/cca/CCASyncSatMixin.java` |
| 统计快照 | 每 5 s 两份 | 可配最小间隔 | `stats/PlayerStatsManager.java` |
| 邻近广播半径 | 硬编码 64 格 | 可配 | `network/NetworkHandler.java` / `util/ParticleFx.java` |
| 视距 / 模拟距离 | 跟随 server.properties | 启动时可配覆盖 | `register/SREEventRegister.java` |
  
