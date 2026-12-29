STORIES = {
    # ModRolesInitialEventRegister 1774、FortunetellerRoleData.protectPlayer/tryProtect：先付费保人，致死时救被选者。
    'fortuneteller': [
        ('rescue', 'carriage',
         (2, 1, 'add:b:4,3 add:c:5,4 face:a:b key money:-200 timer:120 outline:b:a881ff walk:b:5,3:20'),
         (2, 1, 'hold:c:trainmurdermystery/knife face:c:b hit:c fx:portal:b at:b:3,3 fx:portal:b success:b'),
         (4, 2, 'outline:b:off face:c:5,3 mark:5,3 walk:b:3,4:15 timer:120')),
    ],
    # RoleInitialItems 154、GhostRoleData.startFuranLastStand：撬棍和终幕是两套机制；不沿用旧发光时长。
    'furandoru': [
        ('tools', 'corridor',
         (5, 4, 'door:4,3 hold:a:trainmurdermystery/crowbar walk:a:3,3:14 face:a:4,3 right:trainmurdermystery/crowbar open:4,3 timer:10 walk:a:5,3:24')),
        ('event', 'stage',
         (8, 8, 'add:b:5,2 add:c:5,4 timer:120 outline:a:ffeeaa'),
         ('终幕开始：你会发光，其他玩家各领到风弹。', 'The finale begins: you glow, and everyone else receives wind charges.', '終幕開始：你會發光，其他玩家各領到風彈。', 'hold:b:minecraft/wind_charge hold:c:minecraft/wind_charge fx:flash:a'),
         (3, 2, 'throw:b:a:minecraft/wind_charge fx:gust:a push:a:1,3:12 walk:a:0,3:20 timer:0')),
    ],
    # THMamizouRole.handleSelect/getAdditionalShopEntries：瞄准目标，只复制其普通商品，不更换身份。
    'futatuiwa_mamizou': [
        ('trade', 'carriage',
         (3, 2, 'add:b:4,3 face:a:b key outline:b:e5a962 timer:60 wait:20 inventory:trainmurdermystery/knife,trainmurdermystery/lockpick wait:16 hold:a:trainmurdermystery/lockpick success:a outline:b:off')),
    ],
    # GamblerRoleData.drawNewRole/selectRole、GamblerHandler.onGamblerDeath：主动选牌和被动赌命分开。
    'gambler': [
        ('skill', 'room',
         ('5+11', '2+3', 'timer:120 fx:enchant:a count:1:1 key panel:guard'),
         (12, 4, 'item:trainmurdermystery/revolver:3,3 walk:a:3,3:12 clear:item_1 hold:a:trainmurdermystery/revolver'),
         (6, 5, 'shiftRight:trainmurdermystery/revolver fx:flash:a at:a:4,2 hold:a:- panel:guard success:a')),
        ('survival', 'carriage',
         ('7+8+9', '6+7+8', 'add:b:3,3 hold:b:trainmurdermystery/knife face:b:a hit:b fx:flash:a die:a'),
         (14, 10, 'wait:16 revive:a at:a:1,4 panel:killer fx:enchant:a success:a')),
    ],
    # C4Item.use/plantOnPlayer、C4Detonation.triggerRemoteDetonation/tick：附身自动起爆，落地需遥控，可被钳工拆除。
    'gangsters': [
        ('trap', 'carriage',
         (3, 2, 'add:b:4,3 add:c:5,4 inventory:c4,c4_detonator hold:a:c4 face:a:b'),
         (4, 3, 'right:c4 throw:a:b:c4 outline:b:ef8833 walk:b:4,4:14'),
         (8, 7, 'add:d:5,3 hold:d:trainmurdermystery/knife face:d:b hit:d die:b item:c4:4,4 fx:electric_spark:b timer:5 walk:a:1,2:15'),
         (7, 6, 'clear:item_1 fx:explosion:b die:c die:d')),
        ('defense', 'stage',
         (4, 3, 'add:b:5,4 block:minecraft/stone:5,3 hold:a:c4 face:a:4,3 right:c4 throw:a:4,3:c4 item:c4:4,3'),
         (5, 4, 'hold:a:c4_detonator right:c4_detonator mark:4,3 fx:electric_spark:4,3'),
         (6, 5, 'panel:fitter hold:b:pliers walk:b:4,4:12 face:b:4,3 hit:b clear:item_1 fx:poof:4,3 success:b')),
    ],
    # InstinctAccess、GhostRoleData.tryUseInvisibility/checkLastStand：被动不可见不等同付费隐身。
    'ghost': [
        ('stealth', 'corridor',
         (2, 1, 'add:b:4,4 add:c:5,3 block:minecraft/stone:3,3 face:c:b outline:b:ff4444 outline:a:off mark:a'),
         (5, 3, 'timer:180 key money:-150 fx:poof:a hide:a walk:a:2,4:16 walk:c:3,4:16 face:c:a alert:c'),
         (6, 4, 'die:b timer:120 show:a walk:a:1,4:18')),
    ],
    # GhostEyeRoleData.serverTick/tryCast、GhostEyeDomain：扫描、移动诡域与两任务领枪各自演出。
    'ghost_eye': [
        ('vision', 'corridor',
         (11, 3, 'add:b:4,3 block:minecraft:stone'.replace('minecraft:stone', 'minecraft/stone:3,3') + ' timer:16 fx:sonic_boom:a outline:b:ffffff wait:16 outline:b:off'),
         (9, 1, 'walk:a:2,4:14 count:1:2 walk:a:4,4:16 count:2:2 hold:a:trainmurdermystery/revolver')),
        ('domain', 'stage',
         (2, 4, 'add:b:3,3 add:c:6,5 key timer:6 zone:a:2 fog:762533 outline:b:fff4ed hide:c'),
         (3, 5, 'walk:a:3,2:14 zone:a:2 walk:b:4,3:16'),
         (5, '7+8', 'walk:b:5,4:20 fx:portal:b at:b:3,3'),
         (7, 10, 'mark:6,5 outline:b:off wait:12 show:c fog:ffffff')),
    ],
    # ModRolesInitialEventRegister 2256、GlitchRobotRoleData.serverTick/onKnockOut：夜视仪可拆，停机及死后电场不靠按键。
    'glitch_robot': [
        ('tools', 'room',
         (2, 8, 'add:b:4,3 fog:292842 hold:a:night_vision_glasses key hold:a:- fog:d9e5fa'),
         (12, 9, 'inventory:minecraft/glowstone_dust fx:happy_villager:a success:a'),
         (2, 8, 'key fog:292842 hold:a:night_vision_glasses throw:a:b:night_vision_glasses hold:b:night_vision_glasses')),
        ('control', 'carriage',
         (8, 5, 'walk:a:3,3:12 timer:30 fx:electric_spark:a timer:4 wait:25 walk:a:4,3:10'),
         (9, 6, 'add:b:5,3 hold:b:trainmurdermystery/knife face:b:a hit:b die:a zone:a:1 fx:electric_spark:a walk:b:4,4:38')),
    ],
    # MafiaManager.handleAction/onGodfatherDeath、GodfatherRoleData：瞄准玩家后选家族职位；死亡解散家族。
    'godfather': [
        ('bond', 'carriage',
         (9, 6, 'hold:a:trainmurdermystery/derringer inventory:trainmurdermystery/derringer'),
         (12, 8, 'add:b:4,3 face:a:b key select panel:janitor outline:b:9e642e outline:a:567dff timer:110'),
         (16, 12, 'hold:b:short_shotgun face:b:a hit:b shield:0:0 success:a'),
         (15, 11, 'add:c:3,4 hold:c:trainmurdermystery/knife face:c:a hit:c die:a outline:b:off hold:b:- panel:civilian')),
    ],
    # ShinjukuTechniques、ShinjukuDuel、ShinjukuWeapons：苍赫合成、相撞破域、败者遗体传承分段。
    'gojo': [
        ('combat', 'stage',
         (3, 3, 'add:b:5,3 face:a:b face:b:a panel:sukuna'),
         (19, 21, 'left fx:enchant:4,3 push:b:4,3:10 zone:4,3:1'),
         (24, 27, 'left fx:flame:4,3 fx:dragon_breath:4,3 fx:explosion:4,3 push:b:6,3:12'),
         (27, 31, 'left zone:a:1 face:b:a hit:b fx:flash:3,3 wait:12')),
        ('domain', 'stage',
         (33, 37, 'add:b:4,3 face:a:b key zone:a:2 fog:3c4e86'),
         (35, 39, 'zone:b:2 fx:flash:3,3 timer:14 face:b:a walk:a:3,3:10 hit:b hit:a'),
         (36, 40, 'left fx:dragon_breath:b push:b:5,3:10 zone:a:3 zone:b:1'),
         (39, 43, 'fx:end_rod:b alert:b zone:a:3 wait:20'),
         (41, 45, 'fog:ffffff timer:5 walk:a:4,3:14 hit:a push:b:6,3:10')),
        ('rescue', 'room',
         (44, 48, 'at:a:4,3 door:3,3 open:3,3 die:a'),
         (46, 50, 'add:b:2,2 mark:a walk:b:3,3:18 face:b:a hit:b panel:gojo success:b'),
         (48, 52, 'hold:b:gojo_red fx:enchant:b wait:16')),
    ],
}
