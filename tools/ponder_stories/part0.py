STORIES = {
    # CommandBlockDirector：异常标记转成临时职业，随后覆写为正式杀手。
    'abnormal': [
        ('event', 'room',
         (6, 3, 'block:minecraft/command_block:4,3 panel:abnormal timer:60'),
         (5, 2, 'walk:a:3,3:16 wait:24'),
         (2, 4, 'timer:0 panel:bandit hold:a:throwing_axe')),
    ],
    # AccountantRoleData 的收支查询及 PassbookItem 的存款、取款与遗赠。
    'accountant': [
        ('investigation', 'carriage',
         (1, 1, 'timer:60 wait:14 money:25'),
         ('3+4', '3+4', 'add:b:4,3 face:a:b key money:-175 mark:b'),
         (2, 2, 'next'),
         (8, 7, 'face:a:b key money:-175 mark:b timer:30 walk:b:5,3:16'),
         (11, 10, 'hold:b:trainmurdermystery/lockpick timer:0 success:b')),
        ('trade', 'room',
         (12, 11, 'hold:a:passbook right:passbook money:-200'),
         (13, 12, 'right:passbook hold:a:- money:200'),
         (15, 14, 'add:b:4,3 hold:a:passbook die:a hold:b:passbook')),
    ],
    # AdmirerRoleData#bindRandomTarget/#updateGazing/#transform：盯住绑定高亮者积累能量。
    'admirer': [
        ('vision', 'corridor',
         (3, 3, 'add:b:5,3 add:c:4,4 outline:b:e6c2ff face:a:b key count:18:90'),
         (3, 3, 'walk:b:4,3:18 face:a:b count:65:90'),
         (4, 4, 'count:90:90 outline:b:off panel:manipulator')),
    ],
    # AdventurerRoleData#useWaypointAbility、GrosellTravelogItem 与 GroselleJourneyManager：标点、放逐与归位。
    'adventurer': [
        ('domain', 'carriage',
         (11, 6, 'add:b:4,3 hold:a:grosell_travelog face:a:b right:grosell_travelog wait:18 hide:b timer:60'),
         (4, 7, 'walk:a:2,4:14 right:grosell_travelog wait:18 show:b success:b')),
        ('movement', 'corridor',
         (2, 4, 'walk:a:4,3:18 key mark:a timer:180'),
         (9, 3, 'block:minecraft/fire:3,3 walk:a:2,3:18 hp:20:20 block:minecraft/air:3,3')),
    ],
    # AgentRoleData#startInspecting/#serverTick、AgentListenStepHandler：盯梢背包、移动断开与潜行听声。
    'agent': [
        ('investigation', 'carriage',
         (2, 1, 'add:b:4,3 hold:b:trainmurdermystery/knife face:a:b key inventory:trainmurdermystery/knife,minecraft/bread'),
         (3, 2, 'walk:b:5,3:14 timer:60'),
         (4, 3, 'pose:a:crouching walk:b:5,4:22 mark:5,4 walk:b:4,4:22 mark:4,4')),
    ],
    # Agent47Role 的委托目标、情报、背后击晕、窃取及睡眠结算。
    'agent47': [
        ('vision', 'carriage',
         (6, 4, 'add:b:4,3 add:c:5,4 add:d:5,2'),
         (9, 7, 'instinct outline:b:ff5555 outline:c:ff5555'),
         (16, 12, 'hold:a:intel right:intel hold:a:- outline:d:ff5555')),
        ('stealth', 'corridor',
         (12, 9, 'add:b:4,3 add:c:5,3 face:b:c face:a:b key timer:10 alert:b wait:14'),
         (14, 10, 'pose:a:crouching key skin:a:b skin:b:starrailexpress/textures/entity/disguise/disguise_skin_1.png wait:10 pose:a:standing')),
        ('objective', 'room',
         (5, 3, 'count:2:3 wait:12 count:3:3 hold:a:silenced_revolver'),
         (10, 8, 'add:b:4,3 face:a:b left:silenced_revolver die:b money:150'),
         (3, 13, 'block:minecraft/red_bed:3,1,2 walk:a:3,2:16 pose:a:sleeping success:a')),
    ],
    # AirForceRole 默认直升机、FuelCanItem 加油及 AIRFORCE_AMR 弹道的爆头判定。
    'air_force': [
        ('tools', 'stage',
         (3, 2, 'hold:a:vehicle_card right:vehicle_card mob:noellesroles/road_vehicle:4,3 hold:a:-'),
         (4, 7, 'walk:a:3,3:14 hold:a:fuel_can mark:4,3 right:fuel_can success:4,3')),
        ('combat', 'stage',
         (9, 5, 'add:b:5,3 face:a:b hold:a:airforce_amr shield:0:1 right:airforce_amr camera:12'),
         (9, 5, 'left:airforce_amr mark:5,2,3 die:b')),
    ],
    # AlchemistRoleData#serverTick/#switchPotion/#craftPotion 及药剂物品：蹲取、切方、制药、解毒。
    'alchemist': [
        ('tools', 'room',
         (1, 1, 'pose:a:crouching timer:20 wait:24 hold:a:alchemy_material pose:a:standing'),
         (2, 2, 'next'),
         (3, 3, 'key money:-100 hold:a:antibiotic count:1:2'),
         (7, 8, 'add:b:4,3 outline:b:65a333 face:a:b right:antibiotic hold:a:- outline:b:off success:b')),
    ],
    # RoleSelectionHandler：右键继承尸体职业；RoleInstinctRegister 注册附近尸体高亮。
    'amnesiac': [
        ('investigation', 'graveyard',
         (3, 2, 'add:b:4,3 die:b instinct outline:b:eee4c8'),
         (4, 4, 'walk:a:3,3:16 face:a:b right panel:athlete'),
         (5, 5, 'outline:b:off walk:a:5,3:10')),
    ],
    # AmonRoleData#plantSeed/#setPossessTarget/#finalizePossession/#tryDeathTransfer/#startFinale。
    'amon': [
        ('form', 'stage',
         (5, 4, 'add:b:4,3 face:a:b key timer:75'),
         (7, 6, 'walk:b:5,3:18 timer:0 instinct outline:b:a889f8'),
         (9, 8, 'count:1:1 mark:b size:a:0.45 hide:a at:a:5,3 walk:b:5,4:22 at:a:5,4'),
         (11, 10, 'timer:60 wait:14 pose:a:crouching key'),
         (12, 11, 'skin:a:b add:c:2,3 die:c vanish:b at:a:5,4 size:a:1 pose:a:standing show:a')),
        ('rescue', 'room',
         (15, 14, 'add:b:4,3 add:c:3,4 instinct outline:b:a889f8 hold:c:trainmurdermystery/knife face:c:a'),
         (15, 14, 'hit:c skin:a:b vanish:b add:d:2,3 die:d at:a:5,3')),
        ('survival', 'stage',
         (16, 15, 'add:b:5,3 add:c:3,4 timer:80 fog:372a54'),
         ('17+18', '16+17', 'outline:a:ffee66 count:1:1 hold:b:trainmurdermystery/revolver hold:a:trainmurdermystery/revolver inventory:minecraft/bundle,trainmurdermystery/revolver'),
         (19, 18, 'face:c:a hit:c count:0:1 at:a:1,4'),
         (3, 19, 'walk:a:1,2:22 timer:0 alert:a die:a')),
    ],
    # AnatmanRoleData#useForHim/#useSelfSacrifice/#useSoulReturn/#onAsatyaDeath。
    'anatman': [
        ('bond', 'room',
         (10, 10, 'add:b:4,3 add:c:5,2 instinct outline:b:ffff55'),
         (6, 5, 'key at:b:3,2 outline:b:off'),
         (11, 11, 'die:b timer:30 fog:663642'),
         (8, 7, 'next next key money:-150 revive:b fog:ffffff')),
        ('skill', 'corridor',
         (7, 6, 'next key die:a')),
    ],
    # AnglerRodItem#tryRide、AnglerCatchHandler#handleRetrieve、AnglerWorldMemory 与 ErrorAnglerEntity。
    'angler': [
        ('tools', 'water',
         (3, 2, 'hold:a:angler_rod'),
         (4, 3, 'right:angler_rod fx:minecraft/fishing:3,4 wait:16 right:angler_rod item:angler_carp:3,3'),
         (6, 4, 'shiftRight:angler_rod glide:a:4,3:20 timer:30')),
        ('event', 'water',
         (8, 5, 'hold:a:angler_rod die:a mob:noellesroles/error_angler:3,4 timer:5'),
         (9, 5, 'add:b:4,3 walk:b:4,4:12 hold:b:error_angler_rod')),
    ],
    # ArsonistRoleData#douse/#ignite/#startMoment/#spray/#failMoment：浇油、焚烧、清场三段。
    'arsonist': [
        ('trap', 'stage',
         (10, 8, 'add:b:3,3 add:c:4,2 add:d:4,3 add:e:4,4 add:f:6,4 hold:a:stupid_express/jerry_can face:a:b right:stupid_express/jerry_can count:1:5'),
         (4, 3, 'instinct outline:b:ff991f outline:c:8a8a8a outline:d:8a8a8a outline:e:8a8a8a outline:f:8a8a8a'),
         (24, 22, 'hold:a:stupid_express/large_oil_can right:stupid_express/large_oil_can throw:a:4,3:stupid_express/large_oil_can zone:4,3:2 outline:c:ff991f outline:d:ff991f outline:e:ff991f count:4:5'),
         ('11+12', '9+11', 'hold:a:stupid_express/lighter right:stupid_express/lighter fx:minecraft/flame:b fx:minecraft/flame:c fx:minecraft/flame:d fx:minecraft/flame:e wait:22 vanish:b vanish:c vanish:d vanish:e timer:80')),
        ('combat', 'stage',
         (13, 13, 'add:b:5,3 timer:80 fog:632d1b hold:a:stupid_express/flamethrower'),
         (14, 14, 'face:a:b right:stupid_express/flamethrower fx:minecraft/flame:3,3 fx:minecraft/flame:4,3 fx:minecraft/flame:b'),
         (15, 15, 'count:100:100 vanish:b'),
         (8, 18, 'success:a')),
    ],
    # AsatyaRoleData#useForHim/#useSelfSacrifice/#useSoulReturn/#onAnatmanDeath。
    'asatya': [
        ('bond', 'room',
         (9, 9, 'add:b:5,3 add:c:4,4 instinct outline:b:ffff55'),
         (5, 4, 'key at:b:3,3'),
         (10, 10, 'die:b shield:0:1'),
         (7, 6, 'next next key money:-150 revive:b success:b')),
        ('skill', 'corridor',
         (6, 5, 'next key die:a')),
    ],
    # AssaultTrooperRole 蓄能、PounceGloveItem 范围眩晕与后撤、GrappleHookItem 地形位移。
    'assault_trooper': [
        ('movement', 'stage',
         (6, 5, 'walk:a:4,3:24 key wait:20'),
         (6, 5, 'key walk:a:1,3:9 timer:60'),
         (7, 6, 'at:a:3,3 add:b:4,3 add:c:4,4 face:a:b hold:a:pounce_glove right:pounce_glove wait:12 zone:4,3:1 alert:b alert:c glide:a:0,3:10 timer:100')),
        ('tools', 'stage',
         (8, 7, 'block:minecraft/stone:5,2,3 hold:a:grapple_hook mark:5,2,3'),
         (10, 9, 'right:grapple_hook throw:a:5,2,3:grapple_hook glide:a:4,2,3:14 glide:a:6,3,3:12 timer:60')),
    ],
    # AthleteRoleData#useAbility/#serverTick：对比同一路段的常速与技能加速。
    'athlete': [
        ('movement', 'carriage',
         (4, 1, 'walk:a:5,3:32'),
         (2, 2, 'key walk:a:2,3:11')),
    ],
    # AttendantHandler#openLight 与专用钥匙的门型校验；手电照向前方，不用技能键。
    'attendant': [
        ('tools', 'corridor',
         (2, 2, 'block:trainmurdermystery/cabin_door:3,3 hold:a:master_key_p right:master_key_p open:3,3'),
         (3, 3, 'walk:a:4,3:16 door:5,3 hold:a:trainmurdermystery/iron_door_key right:trainmurdermystery/iron_door_key open:5,3')),
        ('support', 'carriage',
         (4, 4, 'fog:353447 block:minecraft/redstone_lamp:4,3,3 hold:a:flashlight right:flashlight zone:4,3:1'),
         (6, 6, 'hold:a:- key block:minecraft/glowstone:4,3,3 fog:ffffff')),
    ],
}
