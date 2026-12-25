# SRE 枪械模型与 UV 工作台

以下命令在 `StarRailExpress/` 下执行。使用 Python 3.10+、Pillow（预览用 Pillow 10.1+ 和 NumPy），无需启动游戏即可改稿。只重做默认模型，不替换玩家装备的独立皮肤。

## 静态模型：先看再写

```bash
# 预览工作副本中的设计，不写资源；型号可以换成任意 FINISH 键
python -B -X utf8 tools/weapon_studio.py --only sheriff_revolver short_shotgun sniper_rifle --preview build/preview/guns.png
python -B -X utf8 tools/weapon_studio.py --only rpg niaoshoushou_missile --angle rear --preview build/preview/launcher-rear.png
python -B -X utf8 tools/weapon_studio.py --only rpg_flight niaoshoushou_flight --angle top --preview build/preview/flight.png
# 确认后只写点名的枪，不带 --only 则处理全部静态枪
python -B -X utf8 tools/weapon_studio.py --only sheriff_revolver --write
python -B -X utf8 tools/weapon_studio.py --check --preview build/preview/armory.png
```

`--angle` 可用 `iso / side / rear / top`。预览按各自包围盒缩放，仅用于检查形体和 UV，不代表同屏比例或真实持姿。`--check` 会按生成器重新计算，再比对磁盘；仅预览不读取手工修改过的 PNG。修改前先看 Git 差异，`--write` 会覆盖选中资产。不要运行 `runDatagen`。

- [普通枪造型](../../tools/weapon_models.py)：`FINISH` 每行依次是机匣、装饰、握片和镜片的十六进制色。`pistol / long_gun / module` 分管轮廓，`grip` 共用握点。枪口沿 -Z，模块沿 +Z。假左轮共用真左轮的模型，勿添加泄露身份的差异。基础左轮、制式左轮和德林加会联动 `trainmurdermystery` 的父模型引用。
- [肩扛与弹体](../../tools/road_launcher_models.py)：`hardware` 保留握点与瞄准通道。`rpg` 在 `empty_count` 前定义空筒，后面追加装填可见部分，必须一次打包同一图集。`guided` 是手持发射器；`flight` 的头朝 +Z。`tank_shell` 无模型编号时仍是载具炮弹，编号 1/2 分别为 RPG 和巡飞弹。改发射器配色也要选中对应的 `_flight`。直接运行旧入口 `road_launcher_models.py` 会写这两组。
- [图集](../../tools/weapon_atlas.py)：`Model.box` 坐标相对 `[8,8,8]`，东西面用深×高、南北面用宽×高、顶底面用宽×深。默认每模型单位 6 像素，取整且不低于 1 像素；同尺寸同材质可复用，岛外扩色 3 像素。新增徽章在 `paint` 画图并在 [生成入口](../../tools/weapon_studio.py) 映射型号；`faces=sides('badge')` 仅贴两侧，镜片用 `faces={'south':'lens'}`。不要把贴花画到所有面，也不要在压缩后的 JSON 里手改 UV。

## 动态枪模：生化、棱界和空军

这 31 把枪使用 `bio_gun_base` 和客户端网格，不走静态 JSON 生成器。改 [FINISHES](../../tools/generate_bio_gun_art.py) 的外甲、撞色、灯色三列；键与顺序对应 `BiohazardGunSpec`，空军保留 `airforce_` 前缀。几何修改入口是 [BioGunModel](../../src/main/java/org/agmas/noellesroles/game/modes/biohazard/client/BioGunModel.java) 的 `silhouette / chassis / optics`。不要把旧补给箱调色板当枪械图集。预览需要 `java` 指向 JDK 21，可直接读取 Java 几何，不播放动画。

```bash
# 只读核对 31 张图及模型引用，同时烘焙几何预览、检查法线与 UV
python -B -X utf8 tools/generate_bio_gun_art.py --check --preview build/preview/bio.png
# 改好配色后运行下行，重建全部动态枪 PNG；另加 --models 才重建 JSON 引用
python -B -X utf8 tools/generate_bio_gun_art.py
```

## 可复制提示词

**改轮廓**

> 只重做 SRE 的【物品 ID】默认 3D 模型。先追踪注册、parent、overrides、皮肤与自定义渲染路径。以【两项易识别结构】作为剪影，低饱和【主材质】占大面，辅材【颜色】区分运动件，只在【位置】给高亮。先看侧面与 32px 缩略图，再细化连接处；别靠堆螺丝和随机噪点撑细节。保留主副手握点、枪口、瞄准线和动画分组。改源生成器，不改数值。先出带贴图的侧面、斜前、斜后预览，再定向写入并复查。

**只修 UV**

> 保留【物品 ID】的几何、坐标、动画和配色。找出拉伸最明显的三个面，按局部轴和实际长宽重新分 UV；长条金属使用纵向高光，握把用断续防滑纹，圆形镜片与标识居中且保持原比例。侧面徽记不能复制到顶面；小于 3px 的细面不画花纹。检查越界、串色、共面闪烁和背面朝向；交付图集、同角度预览与可复跑命令。

**发射器整套换装**

> 同时调整【rpg + rpg_flight 或 niaoshoushou_missile + niaoshoushou_flight】。以【色板】组织大面，筒身只设一个焦点徽记，端面与筒壁分离。检查 RPG 满装和空筒的握点、UV 与冷却切换，巡飞弹检查展开翼和尾部的正交顶视图。勿把发射筒当作飞行弹体，勿替换普通载具炮弹。保留开镜通道和服务端逻辑。

**动态枪械**

> 针对【bio_* 或 airforce_* ID】先查 BiohazardGunSpec、BioGunModel 与实际纹理绑定。保留原始枪口、瞄点、支撑手与弹匣锚点。用【轮廓语言】重做外壳和辨识件，分别处理横长、竖长和近方面，避免六面拉同一方格。不要改补给箱材质、换弹运动链或热量灯条件。检查腰射、瞄准、检视与换弹时的遮挡，未启动客户端就明确列为待验。

## 进游戏验收

资源更新后用 F3+T；Java 渲染或弹体编号变动需重启相应客户端／服务端。先取消自定义皮肤，看背包、双手持姿、掉落和展示框，再切换一款皮肤。检查发射器抵肩、冷却、第三人称弹体朝向和巡飞视角，确认普通坦克炮弹没有换装。最后检查日志中有无缺失模型、纹理和模型烘焙警告。
