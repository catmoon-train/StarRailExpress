# 圣诞节活动

仅在谋杀模式地图启用。地图 `settings` 中设置 `"christmasEventEnabled": true`；默认关闭。世界根目录首次开局自动生成 `christmas.json`，每局重新读取。

打开这个开关的地图就**自带 `CHRISTMAS` 地图特征标签**（与「小游戏任务地图」同理，由 `SRERole#getMapFeatures` 从
`christmasEventEnabled` 派生），因此：

- 圣诞爷爷、捣蛋地精、驯鹿信使**只在这类地图刷新**（三者都声明了 `setSpecialMapRole(CHRISTMAS)`）；
- 活动运行时与三个职业的刷新条件共用 `ChristmasRuntime.isChristmasMap(mapId, settings)`，
  不会出现「活动在跑但职业没刷」的半残状态；
- 地图作者**不需要**再手动勾选「地图特征标签 → 圣诞地图」（手动加也 harmless，重复判定不会出错）。

## 地图布置

在配置中填写地图已有圣诞树的交互方块坐标（不是自动建造树），以及可选的礼盒生成坐标（需要有可站立的地面及空方块）。例如：

```json
{
  "maps": {
    "station": {
      "treePositions": [{"x": 10, "y": 65, "z": 10}],
      "giftPositions": [{"x": 11, "y": 65, "z": 10}]
    }
  }
}
```

地图名称用实际地图 ID；未单独配置时使用顶层 `treePositions` / `giftPositions`。礼盒点位未配置时尝试在玩家附近合法位置生成。开局人数≤16、17–27、≥28 分别使用 `small`、`medium`、`large` 三档。

## 交互

- 手持挂饰右键树节点；圣诞爷爷空手右键树打包心愿礼盒。
- 圣诞爷爷或驯鹿手持心愿礼盒右键指定玩家完成投递。
- 地精潜行右键真礼盒开始掉包；潜行空手右键附近非杀手玩家偷取道具。地精可手持假礼盒点击地面放置。
- 驯鹿右键拆除假礼盒，空手右键倒计时中的玩家开始拆弹，使用现有职业技能键冲刺。

## 局外雪花铃铛

`config/christmas-online.json` 默认禁用数据库同步，启用 `enabled` 并配置现有 MySQL 连接池后使用共享表前缀加 `christmas_earnings`，独立于万圣节账本。世界 `christmas-online` 目录保存待确认收益。网站端读取该表需独立接入。

## 胜负判定

圣诞爷爷是**特殊中立**（`RoleTeam.NEUTRAL_SPECIAL`），不是独立胜利中立。特殊中立不绑定具体阵营，
**依附任意一方**（本局谁赢就跟谁），且不会影响对局的最终结果。

- `SantaRole#checkWin` 恒返回 `NOT_MODIFY`，不会触发 `WinStatus.CUSTOM`，**不能自己宣布赢下这局**；
  `CustomWinnerClass` 里也没有圣诞节的分支。
- 胜负由 `SantaRole#didPlayerWin` 决定：本局已经分出胜负（`WinStatus` 不是 `NONE` / `NOT_MODIFY`）时，
  只要愿望清单上的礼物全部送达，就算他获胜，**依附本局的胜方（杀手方或平民方都可以）**；
  本局没人获胜或清单没送完则不获胜。死亡后依然按已完成的进度计算。
- 因此介绍文案写「依附任意一方获胜」，不要写「拥有独立胜利条件」，
  也不要用「与杀手一同获胜」/「与平民一同获胜」——那是杀手方中立 / 偏好中立才用的说法。
- 阵营首句格式见 `AGENT.md`；四种中立细分的区别见
  `docs/AI必读/AI创建新职业攻略.md` §2.6「中立阵营的四种细分」。

心情图标沿用阵营通用旗帜（特殊中立 → `mood_neu_special`），不单独制作专属旗帜。
