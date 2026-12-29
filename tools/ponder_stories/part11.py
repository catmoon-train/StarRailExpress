"""目标、位移与形态。场景内距离按小舞台缩放，时长和伤害以字幕为准。"""

STORIES = {
    # SerialKillerRoleData.isValidTarget / chooseTarget / onPlayerDeath，TARGET_COLOR 不是通用蓝。
    'serial_killer': [
        ('vision', 'carriage',
         (2, 1, 'add:b:5,3 add:c:4,4 face:a:b outline:b:2f6bff'),
         (4, 2, 'hide:b outline:b:off wait:14 face:a:c outline:c:2f6bff show:b'),
         (6, 3, 'hold:a:trainmurdermystery/knife walk:a:3,4:14 face:a:c hit:a die:c money:50 wait:18 outline:b:2f6bff')),
    ],
    # SpiritWalkerRoleData.startSoulOut / pinBodyEntity / returnToBody：本体用实际傀儡实体，离体不生成尸体。
    'spirit_walker': [
        ('skill', 'stage',
         (2, 1, 'at:a:1,3 block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 key mob:noellesroles/puppeteer_body:1,3 outline:a:8beaff glide:a:2,1.5,3:15'),
         (3, 2, 'face:a:5,3 glide:a:4,1.5,3:22 glide:a:5,2,3:14'),
         (4, 3, 'add:b:5,4 face:a:b add:c:4,2 outline:c:a48bfa'),
         (5, 4, 'face:b:1,3 outline:a:off wait:18 key glide:a:1,3:18 clear:mob_1')),
    ],
    # StrikerRoleData.checkBypassPlayers / findBlindSpotMarkTarget / applyShotMark；MatchBallEntity 的直接命中和滚地回收分开。
    'striker': [
        ('movement', 'stage',
         (2, 1, 'at:a:1,3 add:b:3,3 add:c:5,3 face:c:b key timer:8 walk:a:2,3:14'),
         (5, 3, 'line:2,1.45,3:4,1.45,3:white:55 walk:a:4,3:15 timer:9.5'),
         (7, 5, 'face:a:c key line:4,1.45,3:5.5,1.45,3:white:45 glide:a:5.5,3:6'),
         (8, 6, 'face:a:c outline:c:ffcc33 fx:crit:c'),
         (9, 7, 'push:c:3,3:12 pose:c:swimming timer:5 wait:40 outline:c:off')),
        ('tools', 'stage',
         (10, 9, 'at:a:1,3 add:b:4,3 hold:a:match_ball face:a:b right:match_ball throw:a:b:match_ball push:b:5,3:10 hp:20:14'),
         (11, 10, 'face:a:4,4 hold:a:match_ball right:match_ball throw:a:4,4:match_ball item:match_ball:4,4 timer:5'),
         (12, 11, 'walk:a:4,4:24 clear:item_1 money:50')),
    ],
    # OdmScoutPhysics.PLAYER_SCALE，OdmScoutRoleData.startGrapple / activateSurge / startBladeDance。
    'odm_scout': [
        ('movement', 'stage',
         (1, 1, 'at:a:1,3 hold:a:odm_switch block:minecraft/iron_block:3,4,3'),
         (2, '2+3', 'right:odm_switch size:a:0.65 wait:5 size:a:0.25 timer:20'),
         (4, 5, 'hold:a:odm_blades inventory:odm_gear,odm_blades'),
         (5, 6, 'face:a:3,4,3 right:odm_blades cable:a:3,4,3:2,1.75,3:10 cable:a:3,4,3:3.5,2.2,3:10 cable:a:3,4,3:5,3,3:10 pose:a:crouching glide:a:5,3:13'),
         (3, 4, 'pose:a:standing hold:a:odm_switch right:odm_switch size:a:1 timer:40')),
        ('combat', 'stage',
         (7, 8, 'add:b:4,3 size:a:0.25 hold:a:odm_blades walk:a:3,3:10 shiftLeft:odm_blades spin:a:8 hp:12:10 spin:a:8 hp:10:8'),
         (8, 9, 'glide:a:1,3:10 face:a:b key glide:a:3.5,1.8,3:6 left:odm_blades hit:a hp:8:4 timer:8'),
         (6, 7, 'glide:a:3,3:8 left:odm_blades hit:a hp:4:2 wait:16 hit:a hp:2:0 die:b timer:10'),
         (9, 10, 'size:a:1 add:c:5,3 face:a:c glide:a:4,3:8 left:odm_blades hit:a hit:a hit:a push:c:6,3:10')),
    ],
    # ScattererRoleData.requestForm / doReform / tickEcho。伪尸是姿态而不是一次死亡，重组只命中最近者。
    'scatterer': [
        ('form', 'stage',
         (3, 2, 'add:b:5,3 hide:a mob:rabbit:2,3 wait:26 clear:mob_1 show:a'),
         (4, 3, 'pose:a:sleeping walk:b:3,3:20 face:b:a wait:18 hit:b pose:a:standing'),
         (2, 1, 'hold:a:trainmurdermystery/knife face:a:b hit:a die:b wait:18 skin:a:b'),
         (5, 4, 'hold:a:minecraft/spyglass right:minecraft/spyglass')),
        ('skill', 'stage',
         (6, 5, 'at:a:1,3 add:b:5,3 add:c:5,5 block:minecraft/iron_bars:3,3 block:minecraft/iron_bars:3,2,3 key size:a:0.25 outline:a:9ba9b8 glide:a:3,1.3,3:15 glide:a:4,3:10'),
         (17, 7, 'face:a:b key mark:4.6,3 alert:b wait:12 at:a:4.6,3 size:a:1 outline:a:off hit:a die:b'),
         (8, 8, 'size:a:0.25 glide:a:3.5,3:12'),
         (9, 9, 'key size:a:1 face:a:c')),
        ('stealth', 'carriage',
         (12, 12, 'at:a:1,3 add:b:5,4 next key walk:a:4,3:30 wait:30 add:c:1,3 skin:c:b walk:c:4,3:30 timer:10'),
         (13, 13, 'walk:a:5,3:12 face:c:b hit:c wait:16 hide:c')),
    ],
    # CockroachRole.usePounce / CockroachRoleData.addGrowthCoin / CockroachEgg；近景放大虫体，卵使用同款嗅探兽蛋方块。
    'southern_cockroach': [
        ('skill', 'stage',
         (12, 2, 'at:a:1,3 size:a:0.16 pose:a:swimming add:b:4,3 inventory:minecraft/elytra'),
         (5, 6, 'face:a:b key pose:a:fall_flying glide:a:3,2.4,3:10 glide:a:3.65,1.7,3:7 timer:10'),
         (14, 9, 'money:1 wait:20 glide:a:3.65,2.1,3:10 money:1'),
         (13, '4+5', 'size:a:0.28 glide:a:3,3:12 pose:a:swimming'),
         (8, 10, 'size:a:0.45 add:c:2,4 next key zone:a:2 walk:b:6,3:12 walk:c:0,4:12')),
        ('survival', 'stage',
         (9, 11, 'size:a:0.36 pose:a:swimming next next key block:minecraft/sniffer_egg:1,3 timer:120 glide:a:4,3:20'),
         (10, 12, 'add:b:5,3 hold:b:trainmurdermystery/knife face:b:a hit:b die:a wait:18 mark:1,3 block:minecraft/air:1,3 at:a:1,3 size:a:0.16 revive:a count:0:1')),
    ],
    # EagleRole.requiredCharges / inFlame 允许穿墙。EagleFlameClientFx 的火焰和烟同时出现。
    'eagle': [
        ('skill', 'stage',
         (8, 4, 'line:2,5,3:2,1,3:red:30 count:1:2 wait:24 outline:a:ffb238'),
         (9, 5, 'line:2,5,3:2,1,3:red:30 count:2:2 success:a'),
         (11, 7, 'add:b:5,3 add:c:5,5 block:minecraft/stone_bricks:3,3 face:a:b key line:2,2.4,3:5,1.7,2:red:44 line:2,2.4,3:5,1.7,4:red:44 fx:flame:3,2,3 fx:flame:4,2,3 fx:smoke:5,2,3'),
         (12, 8, 'fx:flame:b wait:20 die:b key outline:a:off')),
    ],
    # ChalkType / ChalkMarkServerManager.applySpecialChalkEffect：先解锁，再换色，禁止线和加速线两次走位作对比。
    'chalk_master': [
        ('tools', 'stage',
         (2, 1, 'hold:a:chalk_normal'),
         (3, 2, 'face:a:3,3 right:chalk_normal line:3,1.04,2:3,1.04,4:white:90'),
         (5, 3, 'key count:2:8 timer:60'),
         (6, 4, 'pose:a:crouching shiftRight:chalk_normal wait:14 pose:a:standing line:3,1.04,2:3,1.04,4:red:75')),
        ('control', 'stage',
         (7, 5, 'at:a:1,3 hold:a:chalk_forbid face:a:3,3'),
         (9, 6, 'right:chalk_forbid line:3,1.05,2:3,1.05,4:red:70 walk:a:2.5,3:15 alert:3,3 wait:56 walk:a:4,3:12'),
         (10, 7, 'add:b:1,3 hold:a:chalk_speed face:a:3,3 right:chalk_speed line:3,1.05,2:3,1.05,4:blue:95 walk:a:4,4:10 walk:b:3,3:25 walk:b:5,3:12'),
         (13, 10, 'hold:a:chalk_dash right:chalk_dash line:3,1.05,2:3,1.05,4:black:85 walk:b:3,3:18 glide:b:0,3:5')),
    ],
}
