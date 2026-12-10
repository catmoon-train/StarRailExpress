# 流量优化（Traffic Optimization）

## 一、这是什么

「启动流量优化」是服务端管理员用来治理**服务器出站带宽**的一组开关。

模组自身会产生大量出站流量（自定义载荷、原版粒子包、界面消息、组件同步、区块预览）。
玩家数量一多，这些流量会线性放大，把 30 Mbps 的带宽打满，进而让服务器卡顿。
打开总开关后，模组会按下面几类手段收敛自己的出站流量。

**总开关关闭时，所有子项一律不生效，服务器行为与优化前逐字节一致。**
所有子项的默认值也全部等于「优化前」的现状值，方便只调想调的那一项。

---

## 二、配置项一览

配置文件：`config/starrailexpress.json` → `network` 分类（配置界面里叫「流量优化」）。

| 配置项 | 默认值 | 含义 | 关掉总开关时 |
|---|---|---|---|
| `trafficOptimizationEnabled` | `false` | **总开关** | — |
| `trafficBroadcastRange` | `64` | 模组邻近广播（技能提示、场景特效同步）半径，单位格 | 64 |
| `trafficParticleRange` | `64` | 自定义形状粒子的广播半径，单位格 | 64 |
| `trafficParticleSendRange` | `0` | 原版粒子包的接收者裁剪半径；0 = 不裁剪 | 0（不裁剪） |
| `trafficParticleFrequencyDivisor` | `1` | 高频粒子频率除数；2 = 频率减半，4 = 降到四分之一 | 1（不改频率） |
| `trafficActionBarIntervalTicks` | `0` | ActionBar 最小发送间隔；0 = 不限 | 0 |
| `trafficTitleIntervalTicks` | `0` | 标题最小发送间隔；0 = 不限 | 0 |
| `trafficSubtitleIntervalTicks` | `0` | 字幕最小发送间隔；0 = 不限 | 0 |
| `trafficCcaSyncIntervalTicks` | `0` | CCA 组件同步最小间隔；0 = 不限 | 0 |
| `trafficStatsSyncIntervalTicks` | `0` | 玩家统计快照最小下发间隔；0 = 不限 | 0 |
| `trafficEffectSyncIntervalTicks` | `10` | 隐藏药水效果跨玩家同步的刷新间隔 | 10 |
| `trafficVoiceEffectIntervalTicks` | `10` | 语音药水效果跨玩家同步的刷新间隔 | 10 |
| `trafficSettlementFragmentsPerTick` | `2` | 结算画面快照每 tick 每观众下发片数 | 2 |
| `trafficChunkPreviewLimit` | `128` | 只读区块预览（纵火犯剧情）单玩家区块数上限 | 128 |
| `trafficViewDistance` | `0` | 服务端视距（区块）；0 = 完全不干预 | 0 |
| `trafficSimulationDistance` | `0` | 服务端模拟距离（区块）；0 = 完全不干预 | 0 |
| `trafficBandwidthBudgetKbps` | `0` | 出站带宽预算（Kbps）；0 = 不限制 | 0 |

> 30 Mbps 上限可填 `30000`。

---

## 三、各子项到底做了什么

### 1. 广播半径收敛
`NetworkHandler.sendToNearBy` 原本硬编码 64 格。现在读配置，调小即可直接减少每个邻近广播的收件人数。
`ParticleFx` 的自定义形状粒子广播半径同理。

### 2. 原版粒子裁剪
原版 `ServerLevel#sendParticles` 已经有 32 格的内置裁剪。`trafficParticleSendRange` 在这之上再加一道
**更严格**的闸门（小于 32 时才生效），让更远的玩家完全收不到那个包。
判定语义与原版一致（按玩家所在方块中心到发射点算距离），只是半径更小；
`overrideLimiter=true` 的单玩家路径（职业「只给自己看」的特效）不受影响。

### 3. 高频粒子频率除数
粒子包是原版包，服务端没法「少发一点字节」——`count` 塞在同一个包里，缩放它只影响客户端渲染，
一点带宽都不省。唯一有效的手段是**降低发送频率**。
`trafficParticleFrequencyDivisor` 把「每 tick 发」的持续特效改成「每 N tick 发」。
只影响场景方块实体与职业技能的**持续**特效，不影响一次性爆发特效。

### 4. 界面消息降频
`SRENetworkMessageUtils` 的 ActionBar / 标题 / 字幕出口按「目标玩家 + 频道」施加最小发送间隔。
地图重置进度条额外做了 **diff**：百分比数值没变化就不再重复推送。
收尾的「100%」消息永远必发。

### 5. CCA 组件同步间隔
CCA 的组件同步包写的是组件的**当前完整状态**（不是增量），所以跳过中间的几次同步不会丢信息，
客户端最终会拿到最新状态，最多滞后一个间隔。
`trafficCcaSyncIntervalTicks` 默认 0 = 不限，行为与优化前一致。

### 6. 隐藏药水效果同步间隔
模组有 8 个「隐藏效果广播器」（语音特效、里世界描边、隐身脚步、换维度特效、伪装、真皮同步等），
它们把只作信息载体的隐藏药水效果广播给**除自己以外的所有玩家**。
这是全项目最大的包数放大源——60 人时最坏每 10 tick 数千个包。

优化手段是在发送层统一节流「续期包」：同一个（实体, 效果）在间隔内只放行一个。
配套地把下发给客户端的效果时长从 40/60 tick 拉长到 240 tick，保证两次续期之间客户端效果不会到期，
**功能完全不受影响**（唯一可感知的差异是「效果消失后广播移除包」的延迟从 0.5 秒变成最多 2 秒）。

### 7. 结算画面下发片数
结算快照单片约 24000 字符，是全服最大的单点持续流量。
`trafficSettlementFragmentsPerTick` 控制每 tick 每观众下发几片（默认 2）。
调小会让结算画面出现得慢一点，但能显著压低结算瞬间的突发。

### 8. 区块预览限量
纵火犯的只读区块预览，单个 `ClientboundLevelChunkWithLightPacket` 约 50~150 KB，
一次预览原本最多 512 个 → **25~75 MB 的瞬时突发**，是模组代码内最大的单点突发。
`trafficChunkPreviewLimit` 控制单玩家上限（默认 128）。区块按「距中心由近及远」排序，
被截断时保留的是玩家最需要看清的近处区块。

### 9. 视距 / 模拟距离
用原版公开 API（`PlayerList#setViewDistance` / `setSimulationDistance`）在**服务器启动时**覆盖，
不改动原版追踪与区块算法，只改参数。`0` 表示完全不干预，沿用 `server.properties`。
需要**重启服务器**才生效。

### 10. 带宽预算兜底
持续统计服务器出站速率（自定义载荷按真实 codec 编码长度计量，原版包按包数 × 估算字节），
与 `trafficBandwidthBudgetKbps` 比对：

| 速率 | 降级动作 |
|---|---|
| < 80% 预算 | 一切正常 |
| ≥ 80% 预算 | 装饰性消息（粒子、进度条）开始降频 |
| ≥ 100% 预算 | 装饰性消息直接暂停；重要信息（外观、语音同步）降频；**游戏状态类消息永不丢弃** |

降级信号是全局的（不看单个玩家），避免「部分玩家收不到进度条、部分玩家能收到」的不一致体验。
每次降级会打一条 WARN 日志，同一条原因最多每 30 秒一次。

> 注意：计量只覆盖模组自身发出的包，是**近似值**，仅用于辅助决策。

---

## 四、推荐的 60 人 / 30 Mbps 配置

```
trafficOptimizationEnabled = true
trafficBroadcastRange = 48
trafficParticleSendRange = 16
trafficParticleFrequencyDivisor = 2
trafficActionBarIntervalTicks = 10
trafficTitleIntervalTicks = 10
trafficSubtitleIntervalTicks = 10
trafficEffectSyncIntervalTicks = 40
trafficSettlementFragmentsPerTick = 1
trafficChunkPreviewLimit = 64
trafficBandwidthBudgetKbps = 28000
```

视距 / 模拟距离建议单独评估：它们影响的是**原版**区块与实体同步（模组层管不到），
收益最大但也最影响观感。若玩家抱怨视野太窄，把 `trafficViewDistance` 留 0 即可。

---

## 五、回退方式

| 想要回退 | 怎么做 |
|---|---|
| 完全恢复优化前 | 把 `trafficOptimizationEnabled` 设为 `false`，重启或 `/sre:reload` |
| 只回退某一项 | 把该项改回默认值（见第二节表格） |
| 紧急止血 | 直接把 `trafficBandwidthBudgetKbps` 设成当前带宽上限，超预算时自动降级 |

配置改完执行一次 `/sre:reload`（或重启服务器）即可生效——视距 / 模拟距离除外，它们需要重启。

---

## 六、已知的边界

本方案只治理**模组自身发出的包**。以下部分不在范围内：

- **原版实体位置/旋转同步**（`ClientboundMoveEntityPacket` 等）：由原版 tracker 决定，
  模组只能通过减少实体数量来间接影响。
- **原版区块加载/卸载**：由 `ChunkMap` / `PlayerChunkSender` 决定，只能靠 `trafficViewDistance` 间接影响。
- **原版声音广播**：距离衰减由原版控制。
- **玩家上行流量**（移动包、交互包）：本方案只管下行。

诚实结论：在「只改模组代码」的约束下，模组可控流量大致是总流量的 20%~40%，
逐项优化可压掉其中 40%~70%。要进一步逼近 30 Mbps 上限下的 60 人承载，
需要配合 `server.properties` 里的 `view-distance` / `simulation-distance`。

---

## 七、相关文档

- `performance-reports/traffic-optimization-estimate.md` —— 60 人规模下的包数与带宽估算表
- `docs/AI必读/api.md` 的「网络发包 / Sync policy」一节 —— 各场景的常态发包次数与包体字节
- `AGENT.md` 的「粒子发包（服务端）」—— 「一次一包、count=N」的强制约定
  
