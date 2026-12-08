# 圣诞节活动

仅在谋杀模式地图启用。地图 `settings` 中设置 `"christmasEventEnabled": true`；默认关闭。世界根目录首次开局自动生成 `christmas.json`，每局重新读取。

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

## 心情旗帜

圣诞爷爷使用专属心情旗帜，贴图位于 `assets/noellesroles/textures/gui/sprites/hud/mood_christmas_santa.png`（14×17），
美术规范沿用 `docs/独立胜利中立心情旗帜.md`：以 `mood_neu.png` 为底板逐像素照抄轮廓，侧边蓝灰色阶替换为
职业主题色 `0xD83939` 派生的色阶，脸部为白色帽檐 + 红色眼睛 + 白色胡子。

圣诞爷爷属于特殊中立（`RoleTeam.NEUTRAL_SPECIAL`），不在「独立胜利中立」白名单内，因此走
`SRERole#setCustomMoodFlag("noellesroles:hud/mood_christmas_santa")` 接入（见该文档 §3.2.1）。
U 键职业介绍页会使用这面旗帜；圣诞爷爷的心情类型为 `MoodType.NONE`，局内左上角不显示心情图标。
