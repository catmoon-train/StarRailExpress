"""场景交互、职业协作、任务与经济。"""

STORIES = {
    # DirectorRecorderManager、DirectorRole.useRehearse / useOpening。两个镜头分别是银幕区域与手持录像机的视锥。
    'director': [
        ('investigation', 'stage',
         (6, 4, 'at:a:1,3 hold:a:silver_screen inventory:silver_screen,recorder'),
         (7, 5, 'face:a:4,3 right:silver_screen hold:a:- zone:4,3:2 mob:armor_stand:3,2'),
         (9, 7, 'add:b:4,3 add:c:5,3 hold:b:trainmurdermystery/knife face:b:c hit:b die:c mark:3,2 item:film:2,3 timer:4 wait:20 clear:item_1 hold:a:film'),
         (10, 8, 'walk:b:4,2:12 face:b:3,2 hit:b clear:mob_1')),
        ('tools', 'stage',
         (11, 9, 'at:a:1,3 hold:a:recorder face:a:5,3 right:recorder timer:20'),
         (12, 10, 'line:1,1.1,3:6,1.1,1:white:90 line:1,1.1,3:6,1.1,5:white:90 add:b:4,3 add:c:5,3 hold:b:trainmurdermystery/revolver face:b:c hit:b die:c inventory:film')),
        ('skill', 'carriage',
         (13, 11, 'add:b:5,3 add:c:4,4 select wait:24 face:a:b'),
         (5, 3, 'outline:b:edc461'),
         ('14+15', 12, 'key hide:a fog:464469 timer:40 wait:26 show:a'),
         ('16+17', 13, 'next hold:a:film key count:1:2 wait:20 hold:a:film key count:2:2'),
         ('18+19', 14, 'hold:a:- next key face:a:b'),
         (20, 15, 'panel:lead_actor shield:0:2 hold:b:trainmurdermystery/knife'),
         (22, 17, 'timer:0 alert:a alert:b wait:16 die:b die:a')),
    ],
    # DirectorOpeningManager.onAllowPlayerDeathWithKiller / advanceAct：命中产生控制，不能把演绎画成真击杀。
    'lead_actor': [
        ('objective', 'stage',
         (5, 2, 'add:b:1,2 add:c:4,3 add:d:5,4 hold:b:film face:b:a panel:lead_actor shield:0:2'),
         (8, 5, 'hold:a:trainmurdermystery/knife walk:a:3,3:12 face:a:c left:trainmurdermystery/knife hit:a pose:c:crouching count:1:2 timer:10 hold:a:-'),
         (7, 4, 'outline:c:9f87cf wait:24 pose:c:standing outline:c:off walk:c:4,2:12'),
         (3, 8, 'hold:a:trainmurdermystery/revolver face:a:d right:trainmurdermystery/revolver hit:a pose:d:crouching count:2:2 success:b success:a')),
        ('skill', 'carriage',
         ('10+11', 7, 'add:b:5,3 add:c:5,4 hold:b:recorder hold:a:trainmurdermystery/knife key at:a:4,3 timer:30'),
         (12, 'If the Director dies outside a Desperado Moment, your old role and inventory return.', 'hold:c:trainmurdermystery/knife face:c:b hit:c die:b hold:a:master_key panel:conductor inventory:master_key,minecraft/spyglass')),
    ],
    # SantaHandler.chimeSense / deliver / deliverSurprise / lightMiracle。三次心愿、一份盲盒足以到达欢愉上限。
    'christmas_santa': [
        ('support', 'stage',
         (7, 4, 'add:b:5,3 add:c:5,4 face:a:b key line:2,1.2,3:5,1.2,3:green:55 walk:a:4,3:14'),
         (9, 2, 'hold:a:christmas_wish_gift_box face:a:b right:christmas_wish_gift_box throw:a:b:christmas_wish_gift_box hold:b:christmas_wish_gift_box count:30:100'),
         (10, 3, 'block:christmas_tree_log:2,2 walk:a:3,2:18 face:a:2,2 right hold:a:christmas_surprise_gift_box wait:18 face:a:c throw:a:c:christmas_surprise_gift_box hold:c:christmas_surprise_gift_box count:50:100'),
         (5, 5, 'count:100:100 wait:22 face:a:2,2 right success:2,2 hold:a:christmas_bell item:christmas_candy_cane:4,3 item:christmas_candy_cane:3,4')),
    ],
    # GoblinHandler.swap / steal / escape、ChristmasTreeManager.plantTrap：先偷，再换包，最后脱身。
    'christmas_goblin': [
        ('trap', 'stage',
         (12, 7, 'add:b:3,3 hold:b:christmas_hot_cocoa face:a:b pose:a:crouching shiftRight hold:b:- hold:a:christmas_hot_cocoa'),
         (10, 5, 'hold:a:- item:christmas_public_gift_box:2,4 face:a:2,4 shiftRight wait:14 clear:item_1 item:christmas_prank_gift_box:2,4 block:christmas_tree_log:4,2 walk:a:3,2:14 hold:a:christmas_prank_gift_box face:a:4,2 shiftRight:christmas_prank_gift_box hold:a:- alert:4,2'),
         (5, 3, 'pose:a:standing key glide:a:2,2,3:7 glide:a:1,4:8 timer:5')),
    ],
    # ReindeerHandler.disarm / dash：区分地面陷阱和正在拆盒的玩家，转弯不打断冲刺。
    'christmas_reindeer': [
        ('rescue', 'stage',
         (3, 2, 'block:christmas_tree_log:5,2 item:christmas_prank_gift_box:3,3 alert:3,3 alert:5,2'),
         (5, 3, 'face:a:3,3 right clear:item_1 success:3,3 walk:a:4,2:17 face:a:5,2 right success:5,2'),
         (6, 4, 'add:b:4,3 hold:b:christmas_coal_bomb_gift_box alert:b face:a:b right hold:b:- success:b')),
        ('movement', 'stage',
         (8, 6, 'at:a:1,3 face:a:5,3 key pose:a:swimming glide:a:4,3:13'),
         (9, 7, 'face:a:5,4 glide:a:5,4:7 face:a:1,4 glide:a:1,4:15')),
    ],
    # AutoMechanicRole.rightClickEntity / warrantyModuleEntries：改造普通轮椅与从空底盘装配是两条路径。
    'auto_mechanic': [
        ('tools', 'stage',
         (33, 2, 'hold:a:wheelchair inventory:wheelchair,wheelchair_lock'),
         (2, 4, 'face:a:4,3 right:wheelchair hold:a:- mob:noellesroles/wheelchair:4,3 wait:22 right clear:mob_1 mob:noellesroles/modular_wheelchair:4,3 inventory:chair_seat,chair_differential_bearing,chair_wheel,chair_wheel'),
         (9, 11, 'hold:a:wheelchair_lock right:wheelchair_lock mark:4,3 wait:20 shiftRight:wheelchair_lock'),
         (8, 10, 'hold:a:- pose:a:crouching shiftRight clear:mob_2 hold:a:modular_wheelchair')),
        ('tools', 'stage',
         (3, 5, 'mob:noellesroles/modular_wheelchair:4,3 face:a:4,3 hold:a:chair_seat right:chair_seat hit:a wait:18 hold:a:chair_differential_bearing right:chair_differential_bearing hit:a wait:18 hold:a:chair_wheel right:chair_wheel hit:a wait:18 hit:a inventory:chair_seat,chair_differential_bearing,chair_wheel,chair_wheel'),
         (4, 6, 'hold:a:- pose:a:crouching shiftRight wait:18 hold:a:chair_wheel pose:a:standing'),
         (18, 25, 'hold:a:chair_battery right:chair_battery hit:a count:300:300'),
         (19, 27, 'hold:a:chair_motor right:chair_motor hit:a count:299:300'),
         (17, 23, 'hold:a:chair_lamp right:chair_lamp line:4,1.7,3:6,1,2:white:65 line:4,1.7,3:6,1,4:white:65 count:297:300')),
        ('control', 'stage',
         (24, 36, 'at:a:1,3 mob:noellesroles/modular_wheelchair:1,3 add:b:6,3 face:a:b inventory:chair_battery,chair_motor,chair_grapple right:chair_grapple wait:15 left:chair_grapple line:1,2,3:6,2,3:white:70'),
         (27, 39, 'line:1,2,3:6,2,3:white:18 glide:b:2.5,3:18'),
         (28, 41, 'right:chair_shock_gun wait:16 left:chair_shock_gun line:1,2,3:4,2,2:blue:30 line:1,2,3:4,2,4:blue:30 count:200:300'),
         (29, 42, 'outline:b:75ccff timer:8 wait:24 outline:b:off walk:b:4,3:18')),
    ],
    # CivilPoliceRole.arrest / release / policeCarStack：后座必须空闲且目标已经被铐，车型来自 VehicleSpec。
    'civil_police': [
        ('task', 'carriage',
         (2, 2, 'count:1:2 walk:a:4,3:20 count:2:2 hold:a:silenced_revolver'),
         (3, 3, 'add:b:3,4 add:c:2,4 face:a:b hold:b:trainmurdermystery/knife face:b:c hit:b die:c inventory:silenced_revolver,vehicle_card'),
         (11, 10, 'face:b:a walk:b:4,4:14 hit:b die:a item:silenced_revolver:4,3')),
        ('control', 'stage',
         (3, 3, 'at:a:1,3 face:a:4,3 hold:a:vehicle_card right:vehicle_card wait:12 hold:a:- patrol:4,3'),
         (5, 'Arrest: try targeting an uncuffed player first.', 'add:b:2,3 face:a:b key alert:b wait:16 walk:b:2,4:12'),
         (6, 6, 'face:a:b hold:a:handcuffs right:handcuffs hit:a hold:a:- pose:b:crouching wait:18 key at:b:3.57,1.6,3.6 timer:75'),
         ('7+8', 7, 'face:a:4,3 next key at:b:2,4 pose:b:standing hold:a:handcuffs walk:b:1,4:18'),
         (10, 9, 'walk:a:2,3:12 hold:a:fuel_can right:fuel_can success:4,3')),
    ],
    # InvestorRoleData.advanceMarket / buy / sell，InvestorRole.couponUseBlocked。线段是涨跌方向示意，不承诺收益。
    'investor': [
        ('trade', 'stage',
         (8, 2, 'money:300 walk:a:3,3:16 money:75'),
         (4, 4, 'hold:a:stock right:stock count:1:2'),
         (5, 5, 'line:1,1.6,2:2,2.4,2:green:105 wait:14 line:2,2.4,2:3,1.8,2:red:90 wait:14 line:3,1.8,2:4,2.8,2:green:75 count:2:2 timer:10'),
         (10, 3, 'hold:a:starrailexpress/discount_coupon alert:a'),
         (6, 6, 'add:b:5,3 face:a:b throw:a:4,3:starrailexpress/discount_coupon item:starrailexpress/discount_coupon:4,3 walk:b:4,3:10 clear:item_1 hold:b:starrailexpress/discount_coupon')),
    ],
    # PlannerRoleData.recommendTo / onQuestFinished / refreshTasks：同一局分别对队友和空气操作。
    'planner': [
        ('task', 'carriage',
         (2, 2, 'add:b:5,3 face:a:b key money:-25 mark:b'),
         (5, 5, 'walk:b:4,4:12 success:b money:15 mood:55:80'),
         (3, 3, 'face:a:1,3 key money:-25 mark:a'),
         ('6+7', 7, 'hold:a:task_sheet face:a:b right:task_sheet mark:5,3 wait:20 face:a:1,3 right:task_sheet mark:1,3')),
    ],
}
