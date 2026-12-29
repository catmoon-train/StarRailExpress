"""交接、搭建、救援与范围判定。舞台压缩距离和等待，字幕保留实际限制。"""

STORIES = {
    # BomberRoleData.buyBomb / BombItem.inventoryTick、use、explode；转交复制原计时，ModItems 将炸弹列入隐形物品。
    'bomber': [
        ('skill', 'stage',
         ('按技能键购买炸弹，倒计时从入手时开始。', 'Press the skill key to buy a bomb. Its fuse starts immediately.',
          '按技能鍵購買炸彈，倒計時從入手時開始。',
          'add:b:5,3 add:c:4,1 face:a:b key money:-100 timer:20 inventory:bomb wait:16 hold:a:bomb'),
         (3, 3, 'walk:a:3,3:14 sound:block.note_block.pling right:bomb hit:a hold:a:- sound:entity.snowball.throw timer:14'),
         (4, 4, 'face:c:b walk:b:5,2:14 face:b:c wait:14 sound:block.note_block.pling timer:3'),
         ('没能及时传出，炸弹就在当前持有者身上爆炸。', 'If the fuse runs out, the bomb explodes on its current holder.',
          '沒能及時傳出，炸彈就在目前持有者身上爆炸。',
          'timer:0 sound:entity.generic.explode fx:explosion:b die:b wait:16 money:90')),
    ],
    # BoomManiacRole.swapHeldItem、createBoomFirework / FireworkRocketMixin：直击扣 20；溅射随距离衰减，残血才会被补掉。
    'boom_maniac': [
        ('tools', 'carriage',
         (3, 2, 'hold:a:minecraft/crossbow inventory:minecraft/crossbow'),
         (9, 3, 'hold:a:minecraft/firework_rocket inventory:minecraft/crossbow,minecraft/firework_rocket'),
         (5, 4, 'key hold:a:- wait:54 key hold:a:minecraft/firework_rocket')),
        ('combat', 'stage',
         (5, 4, 'at:a:0,3 add:b:5,3 add:c:5,4 face:a:b hold:a:minecraft/firework_rocket key hold:a:- wait:15 hold:a:minecraft/crossbow'),
         (6, 5, 'right:minecraft/crossbow wait:62 right:minecraft/crossbow shoot:a:b:minecraft/firework_rocket hold:a:minecraft/crossbow fx:firework:b hp:20:0 die:b'),
         (7, 6, 'line:b:c:white:28 alert:c hp:5:0 die:c')),
    ],
    # GKeyRoleSkill / BroadcasterRoleData.stored_message / ModPacketsReciever / NRDeathEvents：付费发送与死亡代发是两条路径。
    # RadioItem.use 切换语音频道，丢弃对讲机不用技能键。
    'broadcaster': [
        ('skill', 'room',
         (6, 1, 'hold:a:radio money:200 inventory:radio'),
         (7, 2, 'key wait:20 broadcast'),
         ('确认发送后扣除 50 金币，草稿随即清空。', 'Sending costs 50 coins and clears the draft.',
          '確認傳送後扣除 50 金幣，草稿隨即清空。',
          'add:b:5,3 face:b:a money:-50 wait:16 line:a:b:green:35 success:b')),
        ('event', 'carriage',
         (7, 2, 'add:b:5,3 add:c:1,3 key wait:18 broadcast'),
         (8, 3, 'hold:c:trainmurdermystery/knife face:c:a hit:c die:a sound:entity.ender_dragon.growl broadcast'),
         (3, 5, 'face:b:a line:a:b:white:35 line:a:c:white:35')),
        ('tools', 'stage',
         (2, 4, 'add:b:4,3 hold:a:radio right:radio success:a wait:18 face:a:b throw:a:b:radio hold:b:radio hit:b walk:b:6,3:24 line:a:b:green:50')),
    ],
    # BuilderRoleData.calculateWallPositions / ClientWallManager：朝东，前一格砌两层砖、顶层蛛网。
    # ProjectileWallBlockMixin 直接丢弃撞墙的弹射物；手动拆除不套用临期的云粒子。
    'builder': [
        ('defense', 'stage',
         (4, 3, 'face:a:5,3 timer:120 wait:18 timer:0 line:3,1.05,2:3,1.05,5:white:55'),
         (2, 1, 'key block:minecraft/bricks:3,2 block:minecraft/bricks:3,3 block:minecraft/bricks:3,4 block:minecraft/bricks:3,5 wait:6 '
                'block:minecraft/bricks:3,2,2 block:minecraft/bricks:3,2,3 block:minecraft/bricks:3,2,4 block:minecraft/bricks:3,2,5 wait:6 '
                'block:minecraft/cobweb:3,3,2 block:minecraft/cobweb:3,3,3 block:minecraft/cobweb:3,3,4 block:minecraft/cobweb:3,3,5 timer:25'),
         (6, 5, 'add:b:6,3 face:b:a hold:b:trainmurdermystery/grenade throw:b:3.55,2,3:trainmurdermystery/grenade alert:3,3'),
         (3, 2, 'next face:a:3,3 mark:3,3'),
         (5, 4, 'key block:minecraft/air:3,3,2 block:minecraft/air:3,3,3 block:minecraft/air:3,3,4 block:minecraft/air:3,3,5 '
                'block:minecraft/air:3,2,2 block:minecraft/air:3,2,3 block:minecraft/air:3,2,4 block:minecraft/air:3,2,5 '
                'block:minecraft/air:3,2 block:minecraft/air:3,3 block:minecraft/air:3,4 block:minecraft/air:3,5 walk:a:4,3:20')),
    ],
    # CakeIngredientsItem.use / CakeMakerRoleData.useSmoker、addIngredient、eat。蛋糕摆放介绍写 40 秒，源码常量为 60 秒；不另画倒计时。
    'cake_maker': [
        ('tools', 'room',
         (5, 2, 'hold:a:cake_ingredients inventory:cake_ingredients,minecraft/bundle wait:20 right:cake_ingredients hold:a:- inventory:minecraft/wheat,minecraft/sugar,cake_egg,cake_milk_bucket'),
         (6, 4, 'hold:a:minecraft/smoker key hold:a:- walk:a:3,3:10 block:minecraft/smoker:2,3 face:a:2,3 timer:40'),
         (8, 6, 'hold:a:cake_egg right:cake_egg alert:2,3'),
         ('先右键放入三份小麦，等炉子响了再继续。', 'Right-click to add three wheat. Wait for the smoker to hiss.',
          '先右鍵放入三份小麥，等爐子響了再繼續。',
          'hold:a:minecraft/wheat right:minecraft/wheat hit:a wait:8 hit:a wait:8 hit:a hold:a:- timer:3 wait:60 sound:block.fire.extinguish'),
         ('接着放鸡蛋和两份糖，再等 3 秒。', 'Add the egg, then two sugar. Wait another 3 seconds.',
          '接著放雞蛋和兩份糖，再等 3 秒。',
          'hold:a:cake_egg right:cake_egg hit:a wait:15 hold:a:minecraft/sugar hit:a wait:8 hit:a hold:a:- timer:3 wait:60 sound:block.fire.extinguish'),
         (7, 5, 'hold:a:cake_milk_bucket right:cake_milk_bucket hit:a wait:8 hit:a wait:8 hit:a hold:a:- timer:5 wait:45 sound:block.fire.extinguish block:minecraft/air:2,3 hold:a:minecraft/cake')),
        ('support', 'stage',
         (9, 7, 'add:b:5,3 hold:a:minecraft/cake key hold:a:- walk:a:2,4:10 block:minecraft/cake:2,3 face:a:2,3'),
         (10, 8, 'walk:b:3,3:22 face:b:2,3 hit:b mood:45:75 timer:12'),
         (2, 9, 'hit:b alert:b timer:30 walk:b:6,3:12 add:c:3,2 face:c:2,3 hit:c success:c count:2:7')),
    ],
    # ModMeetingRoleEvents：只有有来源的击杀才排入 pendingMeetings；40 tick 后由击杀者报告，不演无来源死亡。
    'canada_goose': [
        ('event', 'stage',
         (2, 1, 'add:b:4,3 add:c:1,1 add:d:5,5 face:a:b'),
         (3, 2, 'hold:b:trainmurdermystery/knife walk:b:3,3:12 face:b:a hit:b die:a timer:2 wait:40 hold:b:- outline:b:ffcc44 face:c:b face:d:b line:b:c:white:45 line:b:d:white:45'),
         ('紧急会议的发起人是刚才出手的玩家。', 'The attacker appears as the caller of the emergency meeting.',
          '緊急會議的發起人是剛才出手的玩家。', 'camera:18 mark:b')),
    ],
    # CandleShadeRole.light / CandleShadeRoleData.snuff、extend / LegendRingClientFx 第 8 类火焰；LampOilItem、CandleSnipItem 均为右键。
    'candle_shade': [
        ('skill', 'stage',
         ('用点灯技能照向前方。墙后的目标不会被点亮。', 'Aim the lighting skill forward. A wall shields the player behind it.',
          '用點燈技能照向前方。牆後的目標不會被點亮。',
          'at:a:1,3 add:b:4,2 add:c:4,4 add:d:6,3 block:minecraft/bricks:3,3 block:minecraft/bricks:3,2,3 face:b:6,2 face:c:6,4 face:a:5,3 key outline:b:ffffff outline:c:ffffff timer:8'),
         (3, 2, 'face:b:a outline:b:off sound:block.fire.extinguish fog:111111 wait:20 fog:dddddd'),
         (5, 4, 'hold:a:lamp_oil right:lamp_oil sound:item.bucket.empty line:a:c:white:32'),
         (6, 5, 'hold:a:candle_snip face:a:b right:candle_snip alert:b wait:64 face:a:c right:candle_snip sound:entity.sheep.shear outline:c:off die:c'),
         (4, 3, 'hide:a glide:a:1,5:6 timer:10 wait:30 show:a')),
    ],
    # RiceEventRegister / CandleBearerRoleData / RoleInstinctRegister：必须先点活人，再认同一人的真尸。尸体用蓝线指示。
    # processSuccessSounds 使用 GLOW_DELAY_TICKS，介绍另写 4 秒；只呈现先后关系。
    'candlebearer': [
        ('vision', 'stage',
         (7, 4, 'add:b:4,3 add:c:5,1 instinct outline:b:808080 outline:c:808080 hold:a:minecraft/candle face:a:b'),
         (8, 5, 'right:minecraft/candle hit:a outline:b:ffd278 timer:6'),
         (13, 13, 'face:a:c timer:1.5 wait:30 face:a:b'),
         (11, 8, 'hold:c:trainmurdermystery/knife walk:c:4,2:16 face:c:b hit:c outline:b:off die:b walk:c:6,2:15 walk:a:3,3:14 right:minecraft/candle hit:a line:a:b:blue:60 count:2:5'),
         (14, 12, 'wait:16 sound:block.bell.resonate line:3.5,1.1,3:4.5,1.1,3:blue:55')),
        ('stealth', 'carriage',
         (10, 7, 'add:b:5,3 face:b:a count:1:5'),
         (12, 9, 'key hide:a timer:18 count:0:5 walk:a:4,3:22 wait:16 show:a')),
    ],
    # RevivalSelectionHandler.init / BounsRoles.CAT_KILLER.onPsychoOver：同一替身在尸体原位起身，狂暴终止后才再次倒下。
    'cat_killer': [
        ('form', 'graveyard',
         (3, 2, 'die:a add:b:4,3 face:b:a panel:cat_necromancer walk:b:3,3:14 hit:b sound:item.totem.use revive:a outline:a:ff508c'),
         ('复活即进入狂暴，不需要再按技能键。', 'Rampage starts on revival. No skill input is needed.',
          '復活即進入狂暴，不需要再按技能鍵。', 'panel:cat_killer walk:a:2,4:8 walk:a:4,4:10'),
         (5, 3, 'walk:a:4,3:6 outline:a:off die:a')),
    ],
    # RevivalSelectionHandler：右键真尸直接指定 CAT_KILLER，不弹职业列表；狂暴结束处理在 BounsRoles，不会杀掉召唤者。
    'cat_necromancer': [
        ('rescue', 'stage',
         (4, 2, 'add:b:4,3 die:b face:a:b walk:a:3,3:16 right hit:a sound:item.totem.use revive:b outline:b:ff508c panel:cat_killer'),
         (5, 3, 'walk:b:5,3:6 walk:b:5,1:9 face:a:b wait:26 outline:b:off die:b walk:a:4,3:18')),
    ],
    # SuperPigHorseshoeItem.use / CavalryRoleData.serverTick、onShieldBrokenWhileMounted。猪马留在原位，切换同一骑手的高度。
    # NetheriteSpearItem / SpearCombat.pierce、applyLunge / NRDeathEvents：突进附魔与长按冲锋分开。
    'cavalry': [
        ('defense', 'stage',
         (12, 3, 'hold:a:super_pig_horseshoe face:a:4,3 right:super_pig_horseshoe hold:a:- mob:noellesroles/super_pig_horse:4,3'),
         (7, 8, 'walk:a:3,3:12 right glide:a:4,2.2,3:8 shield:0:1 wait:18 glide:a:3,3:10 shield:1:0 wait:24 glide:a:4,2.2,3:10 shield:0:1'),
         ('骑乘时这层盾被打破，再上马也补不回来。', 'Once this shield breaks while mounted, remounting will not restore it.',
          '騎乘時這層盾被打破，再上馬也補不回來。',
          'add:b:5,3 hold:b:trainmurdermystery/knife face:b:a hit:b shield:1:0 wait:16 glide:a:3,3:10 wait:10 glide:a:4,2.2,3:10 alert:a wait:18 glide:a:3,3:10 clear:mob_1')),
        ('combat', 'stage',
         (4, 5, 'at:a:0,3 add:b:5,3 face:a:b hold:a:netherite_spear right:netherite_spear wait:20 glide:a:3,3:9 hit:a'),
         (5, 6, 'line:a:b:white:24 alert:b walk:b:6,3:14'),
         (6, 7, 'inventory:netherite_spear,minecraft/enchanted_book wait:24 left:netherite_spear hit:a glide:a:4.5,3:6'),
         (8, 9, 'hold:b:trainmurdermystery/knife face:b:a hit:b hold:a:- die:a item:trainmurdermystery/revolver:4,4 wait:28 walk:b:5,4:16 clear:item_1 hold:b:trainmurdermystery/revolver')),
    ],
    # MonitoringTerminalItem.useOn / CentralControlRole.install*、glowPlayersInCone、applyLaserEffect；红线从摄像头而非玩家射出。
    'central_control': [
        ('tools', 'stage',
         (1, 1, 'block:trainmurdermystery/security_monitor:3,3 block:trainmurdermystery/camera:4,3,3 mark:4,3,3'),
         (2, 2, 'face:a:3,3 hold:a:monitoring_terminal right:monitoring_terminal hit:a success:3,3'),
         (3, 3, 'hold:a:- next wait:52 next wait:52 next'),
         (5, 4, 'walk:a:2,2:12 face:a:4,3,3 key sound:block.anvil.use timer:20 wait:18 hold:a:monitoring_terminal right:monitoring_terminal camera:25')),
        ('vision', 'stage',
         (7, 5, 'at:a:1,3 block:trainmurdermystery/camera:3,2,3 add:b:5,1 add:c:5,5 face:a:3,2,3 next wait:52 key sound:block.anvil.use money:-150 timer:90'),
         (11, 8, 'key sound:block.anvil.use hold:a:monitoring_terminal right:monitoring_terminal line:3,2,3:b:green:48 outline:b:ffffff camera:24 outline:b:off line:3,2,3:c:green:48 outline:c:ffffff'),
         (10, 7, 'fog:272b33 outline:c:off alert:3,2,3')),
        ('control', 'stage',
         (3, 3, 'block:trainmurdermystery/camera:3,2,3 add:b:5,3 face:a:3,2,3 next wait:52 next'),
         (9, 6, 'key sound:block.anvil.use money:-200 wait:52 hold:a:monitoring_terminal right:monitoring_terminal wait:20 key line:3,2,3:b:red:36 outline:b:ffffff timer:5 walk:b:5,2:10 walk:b:4,2:13 outline:b:off'),
         ('若命中正在疯狂的玩家，激光会直接中断疯狂模式。', 'Hitting a frenzied player stops the frenzy instead.',
          '若命中正在瘋狂的玩家，雷射會直接中斷瘋狂模式。',
          'timer:120 add:c:6,5 outline:c:ff3333 walk:c:5,4:8 timer:0 key line:3,2,3:c:red:36 outline:c:off success:c')),
    ],
    # PanItem / CookingGameScreen / ModPacketsReciever.ChefCookC2SPacket：两份食材配一份食物，成品由 ChefFoodItem 结算效果。
    # ChefRoleData 默认食物盘，ChefTrayManager.onRightClick 拿取要求空手；两种盘子对应 ModBlocks 的不同方块。
    'chef': [
        ('task', 'stage',
         (10, 3, 'hold:a:foodstuff count:1:2 wait:16 count:2:2 inventory:foodstuff,foodstuff,minecraft/bread'),
         (2, 5, 'hold:a:pan right:pan item:foodstuff:3,4,3 walk:a:3,3:10 clear:item_1 item:foodstuff:3,2,3 wait:8 clear:item_2 success:a'),
         (18, 15, 'item:minecraft/rotten_flesh:3,3,3 walk:a:2,3:10 clear:item_3 item:minecraft/rotten_flesh:3,3 alert:3,3 wait:16 clear:item_4'),
         (8, 11, 'hold:a:cooked_food add:b:4,3 face:a:b throw:a:b:cooked_food hold:b:cooked_food'),
         (15, 12, 'hit:b hold:b:- walk:b:6,3:10'),
         (14, 2, 'face:a:b outline:b:ffffff wait:28 outline:b:off')),
        ('support', 'stage',
         (4, 7, 'key walk:a:3,3:12 block:chef_food_tray:2,3 face:a:2,3 count:1:2'),
         (3, 6, 'next walk:a:4,3:12 key walk:a:4,4:10 block:chef_drink_tray:4,3 count:2:2'),
         (5, 8, 'face:a:4,3 hold:a:lingshi right:lingshi alert:4,3 wait:62 walk:a:2,4:16 face:a:2,3 right:lingshi hold:a:- item:lingshi:2,1.3,3 wait:62 walk:a:4,4:16 face:a:4,3 hold:a:a_bottle_of_water right:a_bottle_of_water hold:a:- item:a_bottle_of_water:4,1.3,3'),
         (6, 9, 'add:b:2,2 face:b:2,3 hit:b hold:b:lingshi timer:30 wait:14 hold:b:- hit:b alert:b add:c:4,2 face:c:4,3 hit:c hold:c:a_bottle_of_water wait:22 clear:item_1 clear:item_2')),
    ],
    # CreeperRoleData.ignite、tryInstantDetonate、onRevolverDeath / NoellesrolesClient 的 DustColorTransitionOptions。
    # 前两段用相同站位比较两种半径；左轮触发单独示范，命中未超过五人不连爆。
    'creeper': [
        ('skill', 'stage',
         (5, 3, 'at:a:0,3 add:b:5,3 add:c:6,3 key sound:entity.creeper.primed money:-300 timer:6 line:a:b:red:60'),
         ('引线燃尽，五格内一起爆炸；六格外侧的玩家留在原地。', 'The fuse burns out. The player five blocks away is caught, while the one at six blocks survives.',
          '引線燃盡，五格內一起爆炸；六格外側的玩家留在原地。',
          'timer:0 sound:entity.generic.explode fx:dust_color_transition:a die:b die:a face:c:b')),
        ('combat', 'stage',
         ('先按技能键引燃，再趁倒计时还在时引爆。', 'Ignite with the skill key, then act before the fuse runs out.',
          '先按技能鍵引燃，再趁倒計時還在時引爆。',
          'at:a:0,3 add:b:5,3 add:c:6,3 key sound:entity.creeper.primed money:-300 timer:6'),
         (6, 4, 'key money:-75 line:a:c:red:38 sound:entity.generic.explode fx:dust_color_transition:a die:b die:c die:a')),
        ('event', 'stage',
         (7, 5, 'at:a:0,3 add:b:6,3 add:c:2,2 face:b:a hold:b:trainmurdermystery/revolver hit:b line:b:a:white:16 die:a sound:entity.generic.explode fx:dust_color_transition:a die:c')),
    ],
}
