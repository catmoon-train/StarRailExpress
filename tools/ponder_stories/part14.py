# -*- coding: utf-8 -*-
"""全部新增 180 个普通模式职业的思索分镜（合并自原 part14_01..07）。

每个职业条目上方保留核对的 Java 类/方法及行为说明。动作 DSL 与介绍行号约定见 README；
hand-tuned 的酒保 / 小丑 / 召回者不包含在本文件中。
"""

STORIES = {

    # ==================== 原 part14_01.py ====================
    # CuckooRoleData.placeEgg（技能键下蛋、10 格内不能再下、最多超出目标 2 颗）、
    # CuckooEggHandler.tick（他人蹲下 3 格内看向蛋累计破坏进度，布谷鸟自己的蛋不可破坏）；
    # 蛋是 BlockDisplay 套嗅探兽蛋，画成 minecraft/sniffer_egg 方块。
    'cuckoo': [
        ('skill', 'room',
         (7, 4, 'key wait:10 block:minecraft/sniffer_egg:2,3 count:1:4 timer:20'),
         (8, 5, 'walk:a:3,3:16 key wait:10 alert:a'),
         (9, 6, 'add:b:5,3 walk:b:3,4:20 face:b:2,3 pose:b:crouching wait:24 block:minecraft/air:2,3 success:b')),
        ('vision', 'stage',
         (3, 3, 'instinct add:b:5,3 add:c:5,5 hide:b hide:c block:minecraft/sniffer_egg:2,4 mark:2,4 wait:20'),
         (7, 4, 'show:b show:c key wait:10 block:minecraft/sniffer_egg:4,4 count:2:4')),
        ('objective', 'corridor',
         (5, 7, 'block:minecraft/sniffer_egg:1,3 walk:a:4,3:20 block:minecraft/sniffer_egg:5,3 count:3:4 timer:0'),
         (5, 7, 'count:4:4 success:a')),
    ],
    # CupidRoleData.handleArrowHit / tryMarkOrLink / bindLovers：再生药水箭命中先挂丘比特标记，
    # 再命中另一名可链接玩家才缔结恋人；已有恋人者不再被标记；RoleInstinctRegister 的透视配色。
    'cupid': [
        ('skill', 'stage',
         (2, 2, 'add:b:5,3 hold:a:minecraft/bow inventory:minecraft/bow,minecraft/tipped_arrow face:a:b'),
         (5, 4, 'right:minecraft/bow wait:20 shoot:a:b:minecraft/tipped_arrow hold:a:minecraft/bow outline:b:ff69b4'),
         (5, 4, 'add:c:4,4 face:a:c right:minecraft/bow wait:20 shoot:a:c:minecraft/tipped_arrow '
                 'hold:a:minecraft/bow outline:b:ffa500 outline:c:ffa500')),
        ('bond', 'stage',
         (6, 5, 'add:b:5,3 add:c:4,4 outline:b:ffa500 outline:c:ffa500 face:a:b right:minecraft/bow wait:20 '
                 'shoot:a:b:minecraft/tipped_arrow hold:a:minecraft/bow alert:b'),
         (6, 5, 'add:d:5,2 face:a:d right:minecraft/bow wait:20 shoot:a:d:minecraft/tipped_arrow '
                 'hold:a:minecraft/bow outline:d:ff69b4'),
         (6, 5, 'add:e:4,5 hold:e:trainmurdermystery/knife face:e:d hit:e die:d outline:d:off'),
         (7, 6, 'outline:b:ffa500 outline:c:ffa500 outline:e:ff69b4 outline:a:ff69b4')),
    ],
    # 大妖精不吃心情、在雾区里自由移动（介绍行 4、5）。
    'daiyousei': [
        ('skill', 'room',
         (2, 3, 'add:b:4,3 face:a:b select wait:26 mark:b key success:b timer:60'),
         (2, 3, 'add:c:5,2 select wait:26 mark:c key alert:a')),
        ('survival', 'stage',
         (4, 1, 'walk:a:3,3:16 mood:45:45'),
         (4, 1, 'add:b:5,3 mood:80:30 alert:b')),
        ('movement', 'corridor',
         (5, 2, 'fog:7f95a3 walk:a:1,3:26 walk:a:4,3:26')),
    ],
    # DaywalkerRoleData：每完成任务存 20 秒逐日时刻、每两个任务 2.5 秒后放 ELDER_GUARDIAN_CURSE 音效、
    # 只差 1 个任务时全场广播并发光；技能键消耗全部逐日时刻快进局内时间，≤5 秒且任务未达标即死亡。
    'daywalker': [
        ('objective', 'stage',
         (7, 5, 'add:b:4,3 timer:120 count:1:6'),
         (13, 10, 'count:2:6 sound:entity.elder_guardian.curse'),
         (5, 11, 'broadcast count:6:6 outline:a:ffff00')),
        ('skill', 'corridor',
         (10, 7, 'timer:120 key timer:120 timer:60'),
         (11, 8, 'timer:60 timer:5'),
         (12, 9, 'timer:5 wait:20 die:a')),
        ('survival', 'stage',
         (14, 12, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a timer:90 hit:b die:a timer:120'),
         (6, 3, 'add:c:5,2 hide:c line:c:a:white:30 walk:c:3,3:20')),
    ],
    # DecreeMageRole.skill / cast、Decree（各律令花费与 140/220 tick 时长）、Decree.contains（半径 15 格球形领域）：
    # 技能键打开词库不扣费不冷却，成功颁布才扣金币并进入 65 秒冷却。
    'decree_mage': [
        ('skill', 'stage',
         (1, 1, 'add:b:4,3 key wait:20'),
         (5, 7, 'zone:a:2 money:-300 timer:11'),
         (5, 7, 'add:c:5,2 zone:a:2 alert:c die:c'),
         (7, 11, 'line:a:b:white:30 alert:b timer:11')),
        ('domain', 'corridor',
         (3, 4, 'add:b:4,3 zone:a:2 walk:a:5,3:20 zone:a:2'),
         (3, 4, 'walk:b:1,3:24 success:b')),
        ('control', 'stage',
         (7, 11, 'add:b:5,3 add:c:5,2 hide:b hide:c key zone:a:2 outline:b:ffffff outline:c:ffffff')),
    ],
    # DelayerRoleData：任务透视看摄像头；CameraShearsItem 右键失灵摄像头 90 秒、自身冷却 30 秒；
    # 技能键花 75 金币锚定（AMETHYST_BLOCK_CHIME），锚定期记录路径并倒序回溯（GLASS_BREAK），
    # 被击中则强制回溯并趴倒 30 秒（PLAYER_ATTACK_SWEEP）。
    'delayer': [
        ('skill', 'corridor',
         (1, 1, 'instinct block:trainmurdermystery/camera:4,2,3 mark:4,2,3'),
         (2, 2, 'hold:a:camera_shears face:a:4,2,3 right:camera_shears wait:20 mark:4,2,3 timer:90'),
         (6, 4, 'money:-75 key sound:block.amethyst_block.chime wait:20'),
         (8, 6, 'walk:a:4,3:20 walk:a:5,3:20 line:5,3:2,3:white:30'),
         (7, 5, 'glide:a:2,3:20 money:75 sound:block.glass.break')),
        ('combat', 'stage',
         (6, 4, 'add:b:5,3 face:b:a money:-75 key sound:block.amethyst_block.chime wait:20'),
         (11, 8, 'walk:a:4,3:16 hit:b glide:a:2,3:14 pose:a:sleeping timer:30'),
         (9, 7, 'fog:bbbbbb wait:20 fog:ffffff sound:block.glass.break timer:120 pose:a:standing')),
    ],
    # DictatorRole：独裁之书猜职业（猜中劈闪电处决，无论对错都消耗）、
    # JudgmentSwordItem 对尸体右键选死因与凶手；死亡额外掉一把左轮（共两把）；本能透视仅 8 格。
    'dictator': [
        ('skill', 'stage',
         (9, 6, 'add:b:4,3 add:c:4,4 hold:a:dictator_book face:a:b right:dictator_book wait:20 mark:b'),
         (9, 6, 'sound:entity.lightning_bolt.thunder die:b hold:a:- success:b'),
         (9, 6, 'hold:a:dictator_book right:dictator_book wait:20 mark:c alert:c hold:a:-'),
         (4, 4, 'instinct add:b:4,3 add:c:1,3 hide:b hide:c outline:b:ffffff outline:c:ffffff')),
        ('investigation', 'graveyard',
         (12, 5, 'add:b:4,3 die:b hold:a:judgment_sword face:a:b right:judgment_sword wait:20 mark:b'),
         (12, 5, 'add:c:5,2 sound:entity.lightning_bolt.thunder die:c hold:a:- success:b')),
        ('combat', 'corridor',
         (10, 7, 'add:c:4,3 hold:c:knife hit:c die:a item:trainmurdermystery/revolver:2,3 '
                 'item:trainmurdermystery/revolver:2,4'),
         (7, 3, 'inventory:trainmurdermystery/revolver'),
         (6, 2, 'mood:100:100 timer:300')),
    ],
    # DIORoleData.feedOnCorpse（3 格内吸食尸体，GENERIC_EAT）、TIME_STOP 解锁阈值与 FINAL_CARNIVAL_THRESHOLD=8、
    # 时停期间其他玩家无法移动与用物品；ThrowingKnife 右键蓄力投掷；商店含 road_roller。
    'dio': [
        ('tools', 'stage',
         (3, 2, 'inventory:throwing_knife,starrailexpress/blackout,noellesroles/lockpick,noellesroles/road_roller '
                'hold:a:starrailexpress/blackout right:starrailexpress/blackout fog:1c1c22 wait:20 '
                'fog:ffffff hold:a:-'),
         (4, 3, 'add:b:5,3 hold:a:throwing_knife face:a:b right:throwing_knife wait:12 '
                'throw:a:b:throwing_knife die:b')),
        ('skill', 'stage',
         (6, 4, 'add:b:4,3 die:b face:a:b right wait:20 sound:entity.generic.eat'),
         (6, 4, 'key timer:10'),
         (7, 5, 'add:c:5,2 walk:c:4,2:16 alert:c timer:10'),
         (8, 6, 'add:d:5,4 outline:d:00ffff walk:d:4,4:20 success:d')),
        ('form', 'stage',
         (11, 11, 'add:b:4,3 die:b face:a:b right wait:20 sound:entity.generic.eat count:8:8'),
         (12, 12, 'add:c:4,4 hold:c:trainmurdermystery/knife face:c:a hit:c shield:0:6 timer:30 success:a'),
         (13, 13, 'hit:c hp:20:0 die:a'),
         (14, 14, 'add:d:5,4 die:d face:a:d right wait:20 sound:entity.generic.eat shield:0:6 timer:30'),
         (15, 15, 'walk:a:4,3:12 walk:a:1,3:12')),
    ],
    # DisabledPatientRoleData：INTERVAL_TICKS=70 秒、COIN_REWARD=100，同一症状不重复；
    # 商店一次性手枪 / 弱效护盾试剂 / 劣质开锁器。
    'disabled_patient': [
        ('event', 'room',
         (1, 1, 'timer:70 wait:20 money:100 alert:a'),
         (1, 1, 'timer:70 wait:20 money:100 fog:0b0b0b')),
        ('vision', 'corridor',
         (3, 2, 'fog:0b0b0b alert:a walk:a:1,3:26 walk:a:4,3:26')),
        ('tools', 'stage',
         (5, 3, 'add:b:5,3 hold:a:once_revolver inventory:once_revolver,inferior_lockpick,weak_defense_vial '
                'face:a:b right:once_revolver wait:20 shoot:a:b:once_revolver hold:a:-'),
         (5, 3, 'hold:a:weak_defense_vial right:weak_defense_vial shield:0:5'),
         (5, 3, 'hold:a:inferior_lockpick right:inferior_lockpick')),
    ],
    # RoleShopHandler 的唱片师商店：便携音响 80 金币开面板；19 张唱片各 50 金币，
    # DiscMasterRoleData.playDisc 在购买时原地播放（RECORDS 音源）并让全部唱片进入 2 分钟冷却。
    'disc_master': [
        ('tools', 'stage',
         (4, 2, 'inventory:speaker,minecraft/music_disc_cat hold:a:speaker right:speaker wait:20'),
         (4, 2, 'hold:a:minecraft/music_disc_cat right:minecraft/music_disc_cat sound:music_disc.cat '
                'money:-50 timer:120'),
         (4, 2, 'add:b:5,3 face:b:a hold:a:minecraft/music_disc_13 right:minecraft/music_disc_13 alert:a')),
    ],
    # DiverRoleData / ModRolesInitialEventRegister 的 diver_remove_gear：技能键把头盔与靴子收回背包，
    # 同时移除水下呼吸与海豚的恩惠；潜水头盔可丢给其他玩家。
    'diver': [
        ('movement', 'water',
         (3, 3, 'inventory:diving_helmet,diving_boots hold:a:diving_helmet pose:a:swimming '
                'glide:a:3,2,3:20 glide:a:3,1,3:20'),
         (2, 2, 'pose:a:swimming walk:a:4,2:16 walk:a:2,2:16')),
        ('skill', 'water',
         (7, 7, 'key hold:a:- inventory:diving_helmet,diving_boots'),
         (7, 7, 'pose:a:swimming glide:a:3,2,3:16 alert:a')),
        ('support', 'water',
         (5, 5, 'add:b:2,2 hold:a:diving_helmet face:a:b throw:a:b:diving_helmet hold:b:diving_helmet'),
         (6, 6, 'hold:a:diving_boots right:diving_boots walk:a:4,2:20')),
    ],
    # DivinerRoleData：背包点头像选目标、右键尸体 3 秒占卜（SOUL_FIRE_FLAME + AMETHYST_BLOCK_RESONATE）后传送，
    # 4 秒内可回传、超时进入 50 秒冷却；DivinerDeathHandler 让 5 格内玩家发光 8 秒。
    'diviner': [
        ('skill', 'room',
         (2, 1, 'add:b:4,3 select wait:26 mark:b hold:a:crystal_ball'),
         (4, 2, 'add:c:5,2 die:c face:a:c right:crystal_ball wait:20 fx:soul_fire_flame:a '
                'sound:block.amethyst_block.resonate'),
         (5, 3, 'at:a:5,3 success:a')),
        ('movement', 'corridor',
         (6, 4, 'hold:a:crystal_ball right:crystal_ball wait:20 at:a:2,3 success:a'),
         (7, 5, 'timer:50 alert:a')),
        ('rescue', 'stage',
         (10, 8, 'add:b:4,3 add:c:4,4 add:d:5,3 die:a outline:b:ffffff outline:c:ffffff outline:d:ffffff '
                 'timer:8')),
    ],
    # DefibrillatorItem（一次性、120 秒内死亡 30 秒后复活）、AntidoteItem、PillItem、PurifyBombEntity
    # （GUARDIAN_ATTACK + DRIPPING_WATER，3 格半径）、AntidoteReagentItem 验毒。
    'doctor': [
        ('rescue', 'stage',
         (12, 4, 'add:b:4,3 hold:a:defibrillator face:a:b right:defibrillator wait:20 success:b'),
         (6, 5, 'add:c:5,3 hold:c:trainmurdermystery/knife face:c:b hit:c die:b timer:30'),
         (6, 5, 'timer:0 revive:b fx:heart:b success:a hold:a:-')),
        ('support', 'stage',
         (7, 6, 'add:b:4,3 hold:a:antidote face:a:b right:antidote wait:20 fx:heart:b success:b'),
         (8, 7, 'hold:a:pill right:pill wait:10 hold:a:- success:a'),
         (9, 8, 'add:c:4,4 add:d:5,4 hold:a:purify_bomb face:a:4,4 throw:a:4,4:purify_bomb '
                'sound:entity.guardian.attack fx:dripping_water:4,2,3 zone:4,4:1 success:c')),
        ('vision', 'stage',
         (3, 2, 'add:b:5,3 alert:a'),
         (10, 10, 'add:c:5,2 hold:c:trainmurdermystery/knife hit:c die:a timer:45 alert:c'),
         (13, 9, 'hold:a:antidote_reagent face:a:b right:antidote_reagent wait:20 success:b')),
    ],
    # DoomedSinnerRoleData：新死因推进进度并随机发假道具、随机房间与皮肤复活、同死因第三次彻底死亡；
    # 命运的启示（4 格内技能键，40 秒冷却）与重启（潜行 + 技能键，RESPAWN_ANCHOR_CHARGE，短暂无敌）。
    'doomed_sinner': [
        ('survival', 'graveyard',
         (7, 5, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a hit:b die:a count:1:4'),
         (7, 5, 'revive:a skin:a:b walk:a:3,3:16'),
         (6, 4, 'count:2:4 inventory:fake_knife,minecraft/bundle'),
         (8, 6, 'add:c:4,4 hold:c:trainmurdermystery/knife face:c:a hit:c die:a')),
        ('skill', 'stage',
         (12, 9, 'add:b:4,3 face:a:b key wait:20 mark:b timer:40'),
         (14, 10, 'pose:a:crouching key die:a revive:a at:a:2,3 shield:0:5 timer:75'),
         (5, 2, 'inventory:minecraft/bundle walk:a:3,3:16')),
        ('vision', 'stage',
         (10, 8, 'add:b:5,3 add:c:5,5 outline:b:ffffff outline:c:ffffff'),
         (3, 3, 'add:d:4,4 hold:d:trainmurdermystery/knife hit:d die:d count:3:4'),
         (9, 7, 'add:e:5,2 hold:e:trainmurdermystery/knife hit:e die:e timer:0')),
    ],
    # FarlandsRole.swap（视线 16 格内换位，换后 4 秒眩晕、2 秒禁用物品、5 秒打不出近战，对方 2 秒速度）、
    # FarlandsRiftItem（身前 3 格开裂隙，RIFT_DELAY=30 tick 后 RIFT_RADIUS=2.2 内连自己一起吞掉）。
    'farlands': [
        ('skill', 'stage',
         (3, 2, 'add:b:5,3 face:a:b line:a:b:white:30 key swap:a:b alert:a'),
         (3, 2, 'hold:a:trainmurdermystery/knife alert:a success:b')),
        ('trap', 'stage',
         (4, 3, 'hold:a:farlands_rift face:a:5,3 right:farlands_rift wait:15 sound:block.amethyst_block.chime '
                'mark:5,3 timer:1.5'),
         (4, 3, 'add:b:5,3 alert:b sound:entity.generic.explode die:b timer:0'),
         (4, 3, 'add:c:5,3 face:a:5,3 hold:a:farlands_rift right:farlands_rift walk:a:5,3:14 '
                'sound:entity.generic.explode die:c die:a')),
        ('event', 'stage',
         (1, 1, 'block:minecraft/command_block:5,2,3 walk:a:4,3:16')),
    ],
    # FatFishRole.triggerSong（8 格内 MOVE_BANED + USED_BANED 2 秒、减速 5 秒，WARDEN_SONIC_BOOM）、
    # triggerTailDash（正前方 2.4 格撞飞）、feed（GENERIC_EAT，消化 15 秒内不能再喂）、
    # 浑水鱼与圆滚滚被动、免疫阴谋家猜测。
    'fat_fish': [
        ('skill', 'stage',
         (5, 4, 'add:b:5,3 add:c:5,5 key sound:entity.warden.sonic_boom zone:a:1 alert:b alert:c timer:60'),
         (7, 5, 'next key glide:a:4,3:12 push:b:6,3:12 timer:25')),
        ('support', 'stage',
         (13, 8, 'add:b:4,3 hold:b:minecraft/bread face:b:a right:minecraft/bread sound:entity.generic.eat '
                 'success:a timer:15'),
         (14, 9, 'right:minecraft/bread alert:b timer:15')),
        ('movement', 'water',
         (9, 6, 'pose:a:swimming glide:a:3,2,3:20 glide:a:3,1,3:20 success:a'),
         (11, 7, 'add:b:3,3 walk:a:4,3:16 push:b:5,3:12')),
        ('event', 'stage',
         (17, 11, 'add:b:4,3 face:b:a select wait:26 alert:b')),
    ],
    # BoxerRoleData.useAbility（INVULNERABILITY_DURATION=50 tick 无敌，被刀/棍棒打时反制给攻击者缓慢 IV 并让刀进冷却）、
    # BoxingGloveItem（右键蓄力 0.4 秒命中 3.5 格内玩家：SHIELD_BLOCK、击退、缓慢、全身物品 1.5 秒冷却）。
    'fighter': [
        ('skill', 'stage',
         (2, 1, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a key shield:0:5 timer:2.5'),
         (2, 1, 'hit:b alert:b walk:b:5,3:16')),
        ('combat', 'stage',
         (3, 2, 'add:b:4,3 hold:a:boxing_glove face:a:b right:boxing_glove wait:12 sound:entity.shield.block '
                'push:b:6,3:12 alert:b hp:20:19')),
    ],
    # FireAxeItem（潜行 + 右键撬门扣 1 点耐久；剩余 ≥3 才能举斧刀人并扣 3 点）、
    # ExtinguisherItem（前方 5 格圆锥给缓慢与失明、清除汽油与点燃并 5 秒免疫，燃烧值每秒 -20）。
    'firefighter': [
        ('tools', 'stage',
         (7, 4, 'door:4,2 hold:a:fire_axe pose:a:crouching face:a:4,2 shiftRight:fire_axe open:4,2 '
                'pose:a:standing'),
         (5, 3, 'hold:a:fire_axe inventory:fire_axe,extinguisher')),
        ('combat', 'stage',
         (9, 6, 'add:b:4,3 hold:a:fire_axe face:a:b right:fire_axe wait:30 hit:a die:b'),
         (8, 5, 'hold:a:fire_axe right:fire_axe wait:20 alert:a')),
        ('defense', 'stage',
         (10, 7, 'add:b:4,3 add:c:5,3 hold:a:extinguisher face:a:b right:extinguisher wait:20 timer:60'),
         (11, 8, 'alert:b alert:c'),
         (12, 9, 'success:b walk:b:4,4:16')),
    ],
    # PliersItem / PliersDefuseManager（右键 C4 一次开始 60 tick 拆除，钳工必定成功；
    # 对玩家右键直接拆掉粘性雷 TRIPWIRE_CLICK_OFF）、RoleShopHandler 的开灯与监控恢复。
    'fitter': [
        ('tools', 'stage',
         (3, 2, 'inventory:pliers hold:a:pliers item:c4:4,3 face:a:4,3 right:pliers '
                'sound:block.tripwire.attach wait:60 clear:item_1 sound:block.lever.click success:4,3'),
         (4, 3, 'item:c4:4,3 face:a:4,3 right:pliers wait:20 sound:block.tripwire.attach wait:60 '
                'clear:item_2 sound:block.lever.click success:4,3')),
        ('support', 'stage',
         (5, 4, 'add:b:4,3 item:starrailexpress/sticky_grenade:4,3 hold:a:pliers face:a:b right:pliers '
                'sound:block.tripwire.click_off success:b'),
         (10, 8, 'add:c:5,3 hold:c:trainmurdermystery/knife face:c:a hit:c die:a item:pliers:2,4'),
         (11, 9, 'walk:c:2,4:16 clear:item_2 hold:c:pliers alert:c')),
        ('defense', 'stage',
         (8, 6, 'hold:a:lightup right:lightup fog:ffffff success:a'),
         (9, 7, 'block:trainmurdermystery/camera:4,2,3 hold:a:monitor_recovery right:monitor_recovery '
                'success:4,2,3')),
    ],
    # FogGuestRole（雾起 22 秒、半径 15 高 5 的雾区，80 秒冷却；雾隐需在雾内，隐身 5 秒，10 秒冷却）、
    # FogBladeItem（只能杀雾区内或被雾铃遮眼的 4 格内玩家，落空不进冷却）、FogBellItem（BELL_BLOCK）。
    'fog_guest': [
        ('skill', 'stage',
         (2, 2, 'key fog:9aa7ad zone:a:2 timer:22'),
         (3, 3, 'pose:a:crouching key hide:a timer:5 walk:a:4,3:20 show:a')),
        ('stealth', 'stage',
         (3, 3, 'key alert:a'),
         (3, 3, 'fog:9aa7ad pose:a:crouching key hide:a timer:5 walk:a:1,3:20 show:a fog:ffffff')),
        ('combat', 'stage',
         (4, 4, 'add:b:4,3 fog:9aa7ad hold:a:fog_blade face:a:b right:fog_blade '
                'sound:entity.player.attack.sweep die:b'),
         (4, 4, 'add:c:5,3 fog:ffffff right:fog_blade alert:a')),
        ('tools', 'stage',
         (6, 5, 'add:b:4,3 hold:a:fog_bell right:fog_bell sound:block.bell.use alert:b'),
         (6, 5, 'hold:a:fog_blade face:a:b right:fog_blade sound:entity.player.attack.sweep die:b')),
    ],
    # ScoutRole 的攀爬与 registerPoseSkills：空手右键贴墙开始攀爬、移动消耗体力、拿物品自动松手；
    # 站立 / 匍匐两个姿态用技能切换键（next_ability）+ 技能键切换。
    'forest_mushroom_zombie': [
        ('movement', 'corridor',
         (4, 4, 'block:minecraft/stone_bricks:3,2,3 block:minecraft/stone_bricks:3,3,3 '
                'block:minecraft/stone_bricks:3,4,3 face:a:3,3 right glide:a:3,1,3:16 glide:a:3,2,3:16 '
                'glide:a:3,3,3:16'),
         (4, 4, 'hold:a:trainmurdermystery/knife glide:a:3,1,3:12 alert:a')),
        ('skill', 'corridor',
         (8, 6, 'next key pose:a:crouching'),
         (8, 6, 'next key pose:a:standing')),
        ('objective', 'stage',
         (2, 2, 'add:b:4,3 outline:b:ffffff'),
         (6, 5, 'inventory:trainmurdermystery/knife,starrailexpress/revolver,trainmurdermystery/grenade')),
    ],
    # GreatDetectiveRoleData.tryStartChannel / playChannelStartFx（SMOKE + BOOK_PAGE_TURN）与
    # playCompleteFx（ENCHANT + ENCHANTMENT_TABLE_USE）：静止 4 秒勘察、移动即中断且不进冷却；
    # 线索 ≥3 条才可查明方位或生死；亡语杀手的假尸会被立刻揭穿。
    'great_detective': [
        ('investigation', 'stage',
         (2, 1, 'add:b:4,3 die:b hold:a:deduction_book face:a:b right:deduction_book wait:20'),
         (3, 2, 'right:deduction_book wait:10 fx:smoke:a sound:item.book.page_turn wait:80 fx:enchant:a '
                'sound:block.enchantment_table.use count:1:3 timer:28'),
         (4, 3, 'right:deduction_book fx:smoke:a sound:item.book.page_turn walk:a:3,3:20 alert:a')),
        ('control', 'stage',
         (5, 4, 'add:b:4,3 hold:a:deduction_book right:deduction_book wait:20 count:1:3'),
         (6, 5, 'count:3:3 mark:b outline:b:ffffff'),
         (7, 6, 'add:c:5,3 die:c outline:c:ff0000')),
    ],
    # GuardPlayerHandler.useSkill（技能键在主手/背包与副手间搬运防暴盾）、防暴盾挡一次正面伤害即消失、
    # 警棍 4 点耐久两击四秒内击杀、持警棍捡不起左轮、死亡时警棍掉成左轮、监控终端绑定。
    'guard': [
        ('defense', 'stage',
         (3, 3, 'add:b:4,3 hold:b:trainmurdermystery/revolver face:b:a inventory:riot_shield,baton '
                'key shield:0:5'),
         (4, 4, 'shoot:b:a:trainmurdermystery/revolver alert:b shield:5:0'),
         (4, 4, 'shoot:b:a:trainmurdermystery/revolver hp:20:12 alert:a')),
        ('combat', 'stage',
         (5, 5, 'add:b:4,3 hold:a:baton face:a:b hit:a push:b:5,3:10 timer:4'),
         (5, 5, 'hit:a die:b')),
        ('tools', 'corridor',
         (2, 2, 'block:trainmurdermystery/security_monitor:4,2,3 hold:a:monitoring_terminal face:a:4,2,3 '
                'right:monitoring_terminal success:4,2,3'),
         (6, 6, 'item:trainmurdermystery/revolver:4,3 hold:a:baton alert:a')),
        ('event', 'stage',
         (7, 7, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a hit:b die:a '
                'item:trainmurdermystery/revolver:2,4')),
    ],
    # GhostRelicService.use：右键净雨（AMETHYST_BLOCK_CHIME，10 格内好人回 20 心情，45 秒冷却、免费）、
    # 潜行 + 右键镇魂印（TOTEM_USE，关闭 20 格内领域并收 175 金币，60 秒冷却，失败不扣费）；
    # 法器死亡掉落且只给平民，背包/副手持有者独自看到开领域布袋鬼的红色轮廓。
    'guest_ghost': [
        ('rescue', 'stage',
         (2, 1, 'inventory:trainmurdermystery/revolver,ghost_ward_relic money:100'),
         (4, 4, 'add:b:4,3 hold:a:ghost_ward_relic right:ghost_ward_relic mood:40:60 '
                'sound:block.amethyst_block.chime zone:a:1 timer:45')),
        ('domain', 'stage',
         (6, 7, 'add:b:4,3 outline:b:ff0000 pose:a:crouching shiftRight:ghost_ward_relic money:-175 '
                'sound:item.totem.use outline:b:off'),
         (6, 7, 'pose:a:standing alert:a')),
        ('vision', 'stage',
         (9, 11, 'add:b:4,3 outline:b:ff0000 hold:a:- inventory:ghost_ward_relic'),
         (8, 10, 'add:c:5,3 hold:c:trainmurdermystery/knife face:c:a hit:c die:a '
                 'item:ghost_ward_relic:2,4'),
         (8, 10, 'walk:c:2,4:16 clear:item_1 hold:c:ghost_ward_relic success:c')),
    ],
    # TouhouHandlers 的 reimu_flying：可飞行地图技能键飞行 5 秒（FLY_COOLDOWN 120 秒），
    # 不可飞行地图改为前冲；GoheiItem 蓄力 10 tick 借御币发射（消耗弹幕）比 DanmukuItem 的 16 tick 更快；
    # 御币不会摔死（介绍行 2）。
    'hakurei_reimu': [
        ('movement', 'stage',
         (4, 2, 'key glide:a:3,2.4,3:20 glide:a:4,1.2,3:20 glide:a:3,3:10 timer:5'),
         (2, 1, 'glide:a:1,3,5:20 glide:a:1,1,5:12 success:a')),
        ('combat', 'stage',
         (6, 3, 'add:b:5,3 hold:a:reimu_gohei inventory:reimu_gohei,danmuku face:a:b '
                'right:reimu_gohei wait:10 shoot:a:b:danmuku die:b'),
         (6, 3, 'add:c:5,2 hold:a:danmuku right:danmuku wait:16 shoot:a:c:danmuku die:c'),
         (7, 4, 'add:d:6,5 face:a:d line:a:d:white:40 hold:a:danmuku right:danmuku wait:16 '
                'shoot:a:d:danmuku die:d')),
        ('skill', 'corridor',
         (4, 2, 'add:b:5,3 key glide:a:4,3:8 alert:b')),
    ],
    # HalloweenVillage.knock（潜行空手右键小门，ZOMBIE_ATTACK_WOODEN_DOOR；60% 南瓜 / 30% 亡灵 / 10% 糖果袋）、
    # HalloweenCombatState.tryIssueContract（每 3 个真实任务 20% 得魂契）、
    # HalloweenVillage.openShop（残月右键商店，南瓜 + 金币兑换）与献血锯子的锁定音效。
    'halloween_event': [
        ('event', 'stage',
         (6, 3, 'door:4,3 pose:a:crouching shiftRight sound:entity.zombie.attack_wooden_door open:4,3 '
                'pose:a:standing inventory:noellesroles/halloween_pumpkin'),
         (10, 3, 'add:b:5,3 hold:b:trainmurdermystery/revolver face:b:a '
                 'shoot:b:a:trainmurdermystery/revolver die:a')),
        ('support', 'stage',
         (8, 3, 'count:3:3 hold:a:noellesroles/halloween_soul_contract success:a'),
         (12, 3, 'item:noellesroles/halloween_soul_contract:4,3 face:a:4,3 '
                 'right:noellesroles/halloween_soul_contract clear:item_1 success:a'),
         (9, 3, 'count:1:3 inventory:noellesroles/halloween_pumpkin,noellesroles/halloween_candy_bag'),
         (8, 3, 'add:c:4,4 hold:c:trainmurdermystery/knife face:c:a hit:c die:a revive:a outline:a:a780d9')),
        ('tools', 'stage',
         (13, 3, 'add:b:4,3 hold:a:noellesroles/halloween_blood_saw '
                 'inventory:noellesroles/halloween_blood_saw,noellesroles/halloween_fright_gun '
                 'face:a:b right:noellesroles/halloween_blood_saw sound:ui.stonecutter.take_result wait:12')),
    ],
    # HalloweenPactRole：由魂契复活而成（全局仅一人），无法说话打字、不能攻击与用物品，始终发光；
    # 只有空手近战，3 格内每 2 秒尝试一次击杀，护盾与免死仍然生效。
    'halloween_pact': [
        ('form', 'stage',
         (4, 2, 'die:a timer:60'),
         (4, 2, 'revive:a outline:a:a780d9 success:a')),
        ('combat', 'stage',
         (6, 2, 'add:b:4,3 face:a:b hit:a timer:2'),
         (6, 2, 'shield:0:5 hit:a alert:a'),
         (5, 1, 'walk:a:4,3:16 alert:a'),
         (7, 2, 'outline:a:a780d9 walk:a:4,4:20')),
    ],
    # THHatanokokoroRole.registerSkills：喜 / 怒 / 哀 / 乐四个面具按注册顺序排在同职业的技能列表里，
    # 用技能切换键（next_ability）换面具、技能键戴上；喜 +30% 金币并封商店 45 秒、怒加速度 II 与急迫 II
    # 但失去杀手透视 30 秒、哀给一层临时护盾并失去体力 30 秒、乐刷新物品与商店冷却。
    'hata_no_kokoro': [
        ('skill', 'stage',
         (2, 1, 'key wait:20'),
         (7, 4, 'money:100'),
         (7, 4, 'key money:30 timer:45'),
         (8, 5, 'next key timer:30 alert:a'),
         (5, 6, 'next key shield:0:5 timer:30'),
         (9, 7, 'next key key success:a')),
        ('stealth', 'stage',
         (3, 2, 'add:b:4,3 face:b:a walk:a:4,4:16 outline:a:off'),
         (4, 3, 'add:c:5,3 count:1:1 alert:a')),
    ],

    # ==================== 原 part14_02.py ====================
    # InitiateRole / SERoles.INITIATE_SHOP（刀 200 金币）、RoleInstinctRegister:317-325（持刀后才透视另一名初学者，颜色 0xffd154）、
    # SEInitiateEventHandler（handleInitiateKillInitiate 变随机杀手、handleInitiateKillWrongPlayers 考核失败令自己死亡）、
    # InitiateUtils.InitiateChange（场上只剩一位初学者时每 5 秒检查，变失忆患者并播 conduit 音效）。
    'initiate': [
        ('objective', 'stage',
         (2, 2, 'at:a:2,3 add:b:5,3 face:a:b'),
         (6, 3, 'money:-200 hold:a:trainmurdermystery/knife inventory:trainmurdermystery/knife outline:b:ffd154'),
         (7, 4, 'face:a:b walk:a:3,3:14 hit:a hold:a:- die:b count:1:2'),
         (12, 8, 'panel:killer success:a')),
        ('combat', 'stage',
         (8, 5, 'at:a:2,3 add:b:5,3 add:c:1,2 face:c:a hold:a:trainmurdermystery/knife walk:a:2,2:12 face:a:c hit:a hold:a:- die:a alert:c')),
        ('survival', 'stage',
         (13, 9, 'at:a:2,3 add:b:5,3 face:a:b die:b sound:block.conduit.attack.target panel:amnesiac timer:5')),
        ('vision', 'stage',
         (11, 7, 'at:a:2,3 item:trainmurdermystery/revolver:3,3 face:a:3,3 walk:a:3,3:14 alert:3,3 wait:20 clear:item_1')),
    ],
    # InsuranceItem.use / sign / activate / isFoil（生效才显示附魔光束，激活扣 25 金币）、InsuranceRoleHandler.allowDeath（对应死因挡下并返还 25 金币，播 ravager 叫声）、
    # AllowPlayerDeath 中强制死亡与 SHOT_INNOCENT 直接放行。
    'insurance': [
        ('tools', 'room',
         (8, 4, 'at:a:2,3 hold:a:insurance inventory:insurance right:insurance wait:22 money:-25 success:a'),
         (3, 3, 'add:b:5,3 face:a:b hold:a:insurance right:insurance alert:a wait:16 throw:a:b:insurance hold:b:insurance')),
        ('objective', 'stage',
         (2, 2, 'at:a:2,3 add:b:4,3 add:c:6,3 face:a:b hold:a:insurance right:insurance wait:24 outline:b:ffc04d hold:b:insurance'),
         (5, 6, 'face:c:b hold:c:trainmurdermystery/knife walk:c:5,3:12 hit:c success:b money:25 sound:entity.ravager.roar'),
         (10, 5, 'die:b alert:a')),
    ],
    # JadeGeneralRoleData.useSkill / serverTick / performKick / kickOpenNearbyDoors：冲刺约 5 格并踹开房门、击退 2 格、
    # 撞墙眩晕 4 秒否则 2 秒、永久缓慢概率 1%→8%（叠加至 III）、每次清空体力、冷却 35 秒。
    'jade_general': [
        ('skill', 'stage',
         ('1+2', 1, 'at:a:1,3 add:b:5,3 face:a:5,3 door:3,3 key sound:entity.player.attack.sweep glide:a:4,3:10 open:3,3 timer:35'),
         (3, 2, 'face:a:b block:minecraft/bricks:6,4 hit:a push:b:5,4:12 alert:b timer:4'),
         (4, 3, 'add:c:4,2 face:a:c hit:a push:c:5,2:10 outline:c:9be15d timer:2'),
         (5, 4, 'key alert:a walk:a:3,3:14 timer:35')),
        ('combat', 'stage',
         ('s2', 's2', 'at:a:1,3 add:b:3,3 block:minecraft/bricks:5,3 face:a:b push:b:4,3:12 alert:b timer:4'),
         ('s3', 's3', 'add:c:4,4 face:a:c push:c:5,4:10 outline:c:9be15d timer:2')),
    ],
    # MafiaRole / ModRoles.JANITOR（maxSprintTime 双倍、setKillExtraCoinAwards(75)）、MafiaManager:79-87（家族成员互不可伤，抛下列车除外）、
    # RoleInstinctRegister:1003-1030（家族透视：教父蓝、成员棕）。
    'janitor': [
        ('objective', 'stage',
         (3, 6, 'at:a:2,3 add:b:4,3 face:a:b outline:b:3b82f6 panel:godfather'),
         (5, 2, 'face:b:a panel:janitor success:a')),
        ('vision', 'stage',
         (8, 5, 'at:a:2,3 add:b:4,3 add:c:6,3 face:a:c outline:b:8b5a2b outline:c:3b82f6')),
        ('combat', 'stage',
         (6, 3, 'at:a:2,3 add:b:3,3 add:c:6,3 face:a:b hold:a:trainmurdermystery/knife hit:a outline:b:8b5a2b alert:b'),
         (9, 7, 'walk:a:4,3:14 face:a:c hold:a:trainmurdermystery/knife walk:a:5,2:10 hit:a die:c money:75'),
         (7, 4, 'hold:a:- walk:a:3,3:16 walk:a:1,3:12 success:a')),
    ],
    # RoleSkill.register(ModRoles.JOJO...)（时停 5s、冷却 240s）、TimeStopEffect（时停中击杀也进入时停）、NRCombatEvents（枪冷却加倍）、
    # NRDeathEvents:997（死亡掉落左轮）、BowenBadgeItem + OraPunchManager（RUSH_TICKS=6*20、PUNCHES_TO_KILL=20、FAIL_COOLDOWN 减半、右键车门可开）。
    'jojo': [
        ('skill', 'stage',
         ('s3', 's2', 'at:a:1,3 add:b:5,3 face:a:b key timer:5 wait:90'),
         (4, 3, 'add:b:4,3 face:a:b hold:a:trainmurdermystery/knife walk:a:2,2:12 hit:a die:b timer:5')),
        ('tools', 'stage',
         (7, 5, 'at:a:1,3 add:b:4,4 face:a:b hold:a:bowen_badge inventory:bowen_badge door:4,3 right:bowen_badge open:4,3 wait:20 face:a:b right:bowen_badge hit:a outline:b:ffd35c'),
         ('s6', 's4', 'face:a:b right:bowen_badge hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a hit:a die:b count:20:20')),
        ('event', 'stage',
         (11, 8, 'at:a:2,3 add:b:5,3 face:b:a hold:b:trainmurdermystery/knife walk:b:3,3:14 hit:b die:a item:trainmurdermystery/revolver:2,3 clear:item_1')),
    ],
    # THKaenbyouRinRole.collectBody（右键尸体、COLLECT_COOLDOWN 200 tick、enderman 传送音效、掉落改名骨头：杀手 2 中立 3 好人 1）
    # / KaenbyouRinShopEntry（用残骸骨头计价，倍率 max(1, 开局人数/9)）。
    'kaenbyou_rin': [
        ('tools', 'stage',
         (2, 1, 'at:a:2,3 add:b:4,3 add:c:6,3 face:c:b hold:c:trainmurdermystery/knife walk:c:5,3:12 hit:c die:b walk:a:3,3:14 face:a:b right sound:entity.enderman.teleport hold:a:minecraft/bone'),
         ('s1', 's1', 'add:d:5,4 add:e:2,2 face:e:d hold:e:trainmurdermystery/knife walk:e:4,2:12 hit:e die:d face:a:d right walk:a:4,3:14 hold:a:minecraft/bone outline:d:808080')),
        ('trade', 'stage',
         (4, 2, 'at:a:2,3 hold:a:minecraft/bone inventory:minecraft/bone face:a:4,3 wait:20 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver success:a'),
         ('s2', 's2', 'at:a:2,3 face:a:5,3 hold:a:minecraft/bone walk:a:4,3:16 success:a')),
    ],
    # ChinoRole.rightClickEntity -> ChinoHeadRideManager.tryMount / isRideableTarget、ChinoRole.handleRelease（技能键放下）、
    # ChinoRoleData.rideCooldownEnd（抱起 75s 冷却、被提前放下缩到 10s）、ChinoRole.getShopEntries（chino_coffee 150 金币，蓝山/热可可/卡布奇诺三种效果）。
    'kafu_chino': [
        ('tools', 'room',
         (1, 1, 'at:a:2,3 hold:a:chino_coffee inventory:chino_coffee face:a:4,3 wait:20 right:chino_coffee mood:60:85 success:a'),
         (6, 6, 'at:a:2,3 hold:a:chino_coffee face:a:4,3 throw:a:4,3:chino_coffee')),
        ('support', 'room',
         (3, 3, 'at:a:2,3 hold:a:chino_coffee right:chino_coffee mood:55:80 timer:15 outline:a:9be15d'),
         (4, 4, 'hold:a:chino_coffee right:chino_coffee mood:55:60 timer:30'),
         (5, 5, 'hold:a:chino_coffee right:chino_coffee outline:a:9be15d timer:10')),
        ('bond', 'room',
         (7, 7, 'at:a:2,3 add:b:4,3 face:b:a hold:b:trainmurdermystery/knife hit:b alert:a success:a'),
         (8, 8, 'add:c:3,3 panel:hoto_kokoa walk:c:2,4:12 success:a')),
        ('skill', 'stage',
         (9, 9, 'at:a:2,3 add:b:5,3 face:a:b right walk:b:4,3:12 at:b:2,2.95,3 pose:b:crouching walk:b:4,3:10 pose:b:standing timer:10'),
         ('s3', 's3', 'at:b:2,2.95,3 key at:b:4,3 pose:b:standing timer:75')),
    ],
    # THKyoukoRole.getShopEntries（符卡买后立刻使用：邻格发光 5s、邻格 7s 发光且禁移动/禁道具、邻格 3s 发光+缓慢）
    # 与 AgentListenStepHandler:89/121（isCrouching 时山彦可见脚步）。
    'kasodani_kyouko': [
        ('vision', 'stage',
         (2, 1, 'at:a:2,3 add:b:5,3 add:c:6,2 pose:a:crouching face:a:b walk:b:4,3:24 line:a:b:white:66 wait:20 walk:b:6,3:22 line:a:b:white:50')),
        ('tools', 'stage',
         (4, 2, 'at:a:2,3 add:b:4,3 add:c:5,4 face:a:b hold:a:minecraft/paper right:minecraft/paper outline:b:ffe066 outline:c:ffe066 timer:5 wait:20 hold:a:minecraft/map right:minecraft/map alert:c timer:7 walk:c:4,2:14')),
    ],
    # TouhouHandlers:508-552 nitori_exchange（需手持物品、目标余额≥200、目标 -200 自己 +200、冷却 30s、需选人）；THMountainRoles.NITORI_SHOP（dealer_package 100 金币）；
    # ModItems.DEALER_PACKAGE 被列入 INVISIBLE_ITEMS，DealerPackageItem 右键开随机道具。
    'kawashiro_nitori': [
        ('tools', 'stage',
         (5, 3, 'at:a:2,3 hold:a:dealer_package inventory:dealer_package'),
         (6, 4, 'face:a:4,3 right:dealer_package hold:a:trainmurdermystery/knife inventory:trainmurdermystery/knife'),
         (7, 5, 'hold:a:- item:trainmurdermystery/knife:3,3 clear:item_1 success:3,3')),
        ('trade', 'stage',
         (8, 6, 'at:a:2,3 add:b:4,3 add:c:6,3 face:a:b hold:a:trainmurdermystery/knife select key money:200 hold:b:trainmurdermystery/knife hold:a:- success:b'),
         ('s6', 's4', 'face:a:c hold:a:dealer_package select key money:200 hold:c:dealer_package hold:a:- success:c')),
        ('support', 'stage',
         (4, 2, 'at:a:2,3 add:b:4,3 add:c:5,4 face:a:b hold:a:dealer_package throw:a:b:dealer_package hold:b:dealer_package walk:a:4,3:12 face:a:c right:dealer_package success:c')),
    ],
    # TouhouHandlers:333-351 kijin_seija_upside_down：半径 8 格内、除自己、UPSIDE_DOWN + MOVE_UPSIDE_DOWN + MOUSE_UPSIDE_DOWN 共 15s（300 tick）、冷却 90s。
    'kijin_seija': [
        ('skill', 'stage',
         (2, 1, 'at:a:3,2 add:b:1,2 add:c:6,3 face:a:b key zone:a:2 outline:b:ff6b6b outline:c:ff6b6b timer:15'),
         ('s1', 's1', 'key alert:a timer:90')),
        ('control', 'stage',
         ('s2', 's2', 'at:a:3,2 add:b:2,2 add:c:6,3 face:a:b outline:b:ff6b6b outline:c:ff6b6b walk:b:1,3:14 left alert:b face:a:c walk:c:6,2:14 alert:c')),
    ],
    # TMMRoles.KILLER（OriginalRole，初始物品 TMMItems.KNIFE）与 RoleInitialItems；最基础杀手，仅默认杀手商店，目标杀光平民。
    'killer': [
        ('combat', 'stage',
         (2, 1, 'at:a:2,3 add:b:4,3 face:a:b hold:a:trainmurdermystery/knife inventory:trainmurdermystery/knife walk:a:3,3:12 hit:a die:b'),
         (5, 3, 'add:b:4,3 face:a:b walk:a:4,4:12 hit:a die:b')),
        ('tools', 'stage',
         (4, 2, 'at:a:2,3 add:b:5,3 face:a:b hold:a:trainmurdermystery/knife wait:20 success:a'),
         ('s1', 's1', 'walk:a:3,3:14 panel:killer')),
    ],
    # TouhouHandlers:374-386 marisa_magic（6 格内着火 5s 与缓慢 II，冷却 60s）；THMarisaRole 透视乐园巫女飞行、
    # 缓降 II/跳跃提升 I 与高度限制免摔死；FunnyItems/ModItems mini_bagualu 判断善恶。
    'kirisame_marisa': [
        ('skill', 'stage',
         (4, 4, 'at:a:2,3 add:b:4,3 add:c:5,3 face:a:b key zone:a:2 outline:b:ff7a33 outline:c:ff7a33 timer:5'),
         ('s5', 's4', 'face:b:a walk:b:4,4:26 alert:b face:c:a walk:c:5,4:26 alert:c')),
        ('tools', 'stage',
         (6, 5, 'at:a:2,3 add:b:4,3 add:c:5,4 face:a:b hold:a:mini_bagualu inventory:mini_bagualu right:mini_bagualu outline:b:9be15d wait:20 face:a:c right:mini_bagualu outline:c:ff6b6b')),
        ('vision', 'stage',
         (2, 2, 'at:a:2,3 timer:75 success:a'),
         (8, 6, 'at:a:2,3 add:b:5,3 face:b:a glide:b:5,2,3:14 outline:b:ffb3c6')),
        ('movement', 'stage',
         (1, 1, 'at:a:2,4,3 glide:a:2,2,3:14 success:a'),
         (3, 3, 'at:a:2,4,3 glide:a:2,1,3:12 success:a')),
    ],
    # TouhouHandlers:409-425 koakuma（需要 target，设定 abilityCCA.targetUUID，冷却 120s）；仅存活有效；标记者死亡后帕秋莉预言到小恶魔。
    'koakuma': [
        ('skill', 'stage',
         ('3+4', 3, 'at:a:2,3 add:b:4,3 add:c:5,4 face:a:b select key outline:b:ffd24a wait:18 success:b'),
         (5, 4, 'face:a:c select key outline:b:off outline:c:ffd24a')),
        ('bond', 'stage',
         (7, 6, 'at:a:2,3 add:b:4,3 add:c:4,4 face:c:b hold:c:trainmurdermystery/knife hit:c die:b outline:c:ffd24a success:c'),
         (6, 5, 'key alert:a die:a outline:c:off')),
    ],
    # TouhouHandlers:352-360 konpaku_youmu（enterGhost 冷却 60s、shifted leaveGhost）、THKonpakuYoumuRole：幽灵状态只见隐身者、不能被杀手看到、
    # 不能使用物品与背包但可被杀；隐身 30s 手动关闭；持 youmu_sword 显示双刀。
    'konpaku_youmu': [
        ('skill', 'stage',
         (2, 1, 'at:a:2,3 add:b:5,3 face:a:b key hide:a timer:30'),
         (4, 3, 'key show:a timer:60 walk:a:2,2:14'),
         (3, 2, 'at:a:2,3 add:b:5,3 hide:b add:c:6,2 hide:c add:d:4,4 hold:d:trainmurdermystery/knife face:a:c outline:c:ffffff right alert:a walk:d:3,3:12 face:d:a hit:d die:a')),
        ('tools', 'stage',
         (5, 4, 'at:a:2,3 add:b:4,3 face:a:b hold:a:youmu_sword inventory:youmu_sword wait:20 success:a')),
    ],
    # THKotiyaSanaeRole：COST=175、cooldown 90s、七种天气等概率（放晴/骤雨/狂风/沙尘/雷闪/雾霾/飞雪）；御币 100、弹幕 300。
    'kotiya_sanae': [
        ('skill', 'stage',
         ('2+3', '2+3', 'at:a:2,3 add:b:5,3 face:a:b key money:-175 timer:10'),
         (4, 4, 'outline:a:ffe066 outline:b:ffe066 mood:60:85 timer:10'),
         (5, 5, 'shield:0:1 timer:10'),
         (6, 6, 'walk:a:4,3:8 walk:b:4,3:8 timer:10')),
        ('vision', 'stage',
         (7, 7, 'at:a:2,3 add:b:5,3 face:a:b alert:b timer:10'),
         (8, 8, 'outline:a:ffe066 outline:b:ffe066 timer:10'),
         (9, 9, 'right:minecraft/paper alert:a timer:10'),
         (10, 10, 'face:a:b walk:b:3,3:22 alert:b timer:10')),
        ('tools', 'stage',
         (1, 1, 'at:a:2,3 hold:a:reimu_gohei inventory:reimu_gohei,danmuku wait:20 hold:a:danmuku right:danmuku success:a')),
    ],
    # BounsHandlers:84-125 lao_da_zhouji（8 格正前扇形 push 1.4、眩晕 1 秒、WARDEN_SONIC_BOOM 音效、冷却 60s）、
    # BounsRoles.LAO_DA（冰块红茶 200 金币、onDeath 广播并播 ROLES_LAODA_SEE_YOU_AGAIN）。
    'lao_da': [
        ('tools', 'stage',
         (1, 1, 'at:a:2,3 hold:a:ice_red_tea inventory:ice_red_tea right:ice_red_tea mood:60:82 success:a')),
        ('skill', 'stage',
         (3, 2, 'at:a:2,3 add:b:5,3 add:c:4,2 face:a:b key sound:entity.warden.sonic_boom push:b:6,3:12 push:c:5,2:10 alert:b alert:c wait:20 face:a:c key push:c:6,2:10 timer:10')),
        ('event', 'stage',
         (4, 3, 'at:a:2,3 add:b:5,3 face:b:a hold:b:trainmurdermystery/knife walk:b:3,3:12 hit:b die:a broadcast')),
    ],
    # LeaderEventHandler:90-103 leader_recruit（withTarget、charges(1) 全局一次）、LeaderFollowerEffects（不同追随者效果）、
    # 200 秒内未释放技能因「犹豫」死亡（安全时间不计入）。
    'leader': [
        ('objective', 'stage',
         ('3+5', 7, 'at:a:2,3 add:b:5,3 face:a:b timer:200')),
        ('skill', 'stage',
         (9, 6, 'at:a:2,3 add:b:5,3 add:c:5,4 face:a:b select key outline:b:3b82f6 success:b'),
         (12, 10, 'add:c:5,4 panel:dummy_bird shield:0:1 hold:a:trainmurdermystery/knife'),
         (24, 22, 'add:d:4,2 panel:doomed_sinner die:d hold:a:trainmurdermystery/knife hold:a:once_revolver inventory:once_revolver'),
         (40, 37, 'add:e:5,2 panel:lender money:300 inventory:defense_vial'),
         (46, 44, 'add:b:5,3 add:c:4,4 panel:agent47 mark:b hold:a:trainmurdermystery/knife hold:c:trainmurdermystery/knife success:b')),
        ('vision', 'stage',
         (6, 4, 'at:a:2,3 add:b:5,3 add:c:5,4 face:a:b outline:b:ffe066 outline:c:3b82f6 wait:20'),
         (7, 5, 'add:c:3,3 face:a:c panel:lender success:c')),
        ('survival', 'stage',
         (5, 7, 'at:a:2,3 timer:200 wait:60 timer:0 die:a alert:a')),
    ],
    # LeatherPigRoleData.useSkill / serverTick / pushPlayersOnPath：FRENZY_COST=150、FRENZY_TICKS=30*20、冷却 45s、
    # INSTINCT_RANGE=40、速度 III（amplifier 2）、ELDER_GUARDIAN_CURSE 与 WARDEN_HEARTBEAT 音效、ParticleTypes.CLOUD。
    'leather_pig': [
        ('form', 'stage',
         (2, 1, 'at:a:2,3 size:a:0.6 pose:a:standing walk:a:3,3:14 success:a'),
         ('s1', 's1', 'pose:a:standing size:a:0.55 walk:a:4,3:14')),
        ('skill', 'stage',
         (4, 2, 'at:a:2,3 add:b:5,3 add:c:5,4 face:a:b key money:-150 fx:cloud:a sound:entity.elder_guardian.curse outline:b:ffcc44 outline:c:ffcc44 timer:30'),
         ('s2', 's2', 'walk:a:4,3:14 push:b:5,3:10 push:c:5,2:10 outline:c:ffd24a fx:cloud:a sound:entity.warden.heartbeat'),
         (5, 3, 'key alert:a timer:45')),
    ],
    # LenderRoleHandler（SKILL_ID=lender_request、冷却 80s、MAX_PRINCIPAL=175、FOLLOWER_MAX_PRINCIPAL=300、INTEREST_STEP=25、
    # INTEREST_INTERVAL 45s、DUE_TICKS=210s、REQUEST_TICKS=10s 右键放贷人接受、LoanContractItem 还款与 forcePayment 卸肢体）。
    'lender': [
        ('skill', 'stage',
         (4, 3, 'at:a:2,3 add:b:5,3 face:a:b select key success:a mark:b'),
         (19, 4, 'face:b:a right:b walk:b:4,3:12 hold:b:loan_contract inventory:loan_contract money:100'),
         (20, 5, 'money:-100 hold:a:- alert:b')),
        ('trade', 'stage',
         (5, 6, 'at:a:2,3 add:b:4,3 face:b:a hold:b:loan_contract timer:45 money:25'),
         (6, 7, 'right:loan_contract hold:b:- money:125 success:a')),
        ('survival', 'stage',
         (7, 8, 'at:a:2,3 add:b:4,3 face:b:a hold:b:loan_contract timer:210 wait:60 timer:0 alert:b'),
         (8, 9, 'money:0 right:loan_contract outline:b:ff5555 alert:b')),
        ('event', 'stage',
         (9, 11, 'at:a:2,3 add:b:4,3 face:b:a alert:b'),
         (10, 12, 'add:c:4,3 die:c alert:c'),
         (13, 15, 'add:d:5,2 face:d:a walk:d:4,2:24')),
    ],
    # VoodooDeathHandler:37-62（LENGXIAO 被他人击杀时目标同样以 GOD_COMMAND 死亡，非强制死亡）、VoodooRoleData.target、
    # LengxiaoRoleScreenExtension（背包界面玩家列表选人绑定）、BounsRoles.LENGXIAO。
    'lengxiao': [
        ('skill', 'stage',
         (2, 1, 'at:a:2,3 add:b:5,3 face:a:b select outline:b:ff5555 success:b'),
         ('s1', 's1', 'add:c:6,3 face:c:a hold:c:trainmurdermystery/knife walk:c:4,3:14 hit:c die:a die:b outline:b:off')),
        ('defense', 'stage',
         (4, 2, 'at:a:2,3 add:b:4,3 add:c:3,4 shield:0:1 face:c:a hold:c:trainmurdermystery/knife walk:c:2,4:12 hit:c success:a'),
         ('s2', 's2', 'at:a:2,3 add:b:4,3 shield:0:1 outline:b:1e90ff face:a:b alert:a')),
    ],
    # LeonRoleData.serverTick（平民人数阈值发放蓝/红草药各一次）、LeonBlueHerbItem（右键立刻刷新格斗体术）、LeonRedHerbItem（长按右键护盾）、
    # 完成两个任务给左轮（ModRoles.LEON）、靴踢击退减速 2.5 秒。
    'leon': [
        ('task', 'stage',
         (1, 1, 'at:a:2,3 count:1:2 walk:a:3,3:12 count:2:2 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver success:a')),
        ('skill', 'stage',
         (2, 2, 'at:a:1,3 add:b:4,3 face:a:b key push:b:6,3:12 alert:b timer:2.5'),
         ('s2', 's2', 'face:a:b key push:b:5,3:10 alert:b timer:2.5')),
        ('support', 'stage',
         (4, 3, 'at:a:2,3 add:b:4,3 face:a:b hold:a:leon_blue_herb inventory:leon_blue_herb right:leon_blue_herb success:a'),
         (5, 4, 'hold:a:leon_red_herb inventory:leon_red_herb right:leon_red_herb shield:0:1')),
        ('event', 'stage',
         (6, 5, 'at:a:2,3 add:b:5,3 face:b:a hold:b:trainmurdermystery/knife walk:b:3,3:12 hit:b die:a item:trainmurdermystery/revolver:2,3 clear:item_1')),
    ],
    # LicensedVillainRoleData（MOMENT_ALIVE_PERCENT=40、MOMENT_DURATION_TICKS=3*60*20、目标阵营取最多者、误杀他人悔恨自尽、
    # 时间耗尽死于「到达不了那个地方」）、BounsRoles.LICENSED_VILLAIN、完成 2 任务得制式左轮与手铐。
    'licensed_villain': [
        ('objective', 'stage',
         (3, 6, 'at:a:2,3 add:b:4,3 add:c:5,4 face:a:b outline:b:ff3b3b hold:a:derringer inventory:derringer timer:180'),
         (11, 5, 'face:a:c outline:c:ff3b3b hold:a:derringer'),
         (5, 7, 'timer:0 die:a alert:a')),
        ('combat', 'stage',
         (3, 6, 'at:a:2,3 add:b:4,3 add:c:6,3 face:a:c hold:a:derringer right:derringer hit:a die:c die:a alert:a')),
        ('tools', 'stage',
         (7, 2, 'at:a:2,3 count:1:2 walk:a:3,3:12 count:2:2 hold:a:standard_revolver inventory:standard_revolver success:a'),
         (8, 3, 'add:b:4,3 face:a:b pose:b:crouching right hit:a pose:b:standing success:b'),
         (6, 8, 'add:c:5,4 face:a:c panel:lender outline:c:ff3b3b success:c')),
    ],
    # LinFamilyRoleData：开局玩家数*300 金币、花光即独立胜利、护盾 400 金币且已有不可再买、售货机/抽奖机 60s 一次、
    # ModRolesInitialEventRegister:615-640 lin_family_generosity(45s、withTarget、杀手 3 耐久刀 150 / 哑火枪 300、好人 200、拒绝返还) 与 lin_family_collector(shifted、400 金币、90s)、
    # 金钱禁锢 10s 冷却、被攻击隐身 20s。
    'lin_family': [
        ('objective', 'stage',
         (3, 3, 'at:a:2,3 money:3600'),
         ('s3', 's2', 'walk:a:3,3:12 money:-400 success:a')),
        ('trade', 'stage',
         ('12+13', 9, 'at:a:2,3 add:b:5,3 face:a:b outline:b:9fd8ff select key money:-150'),
         (14, 9, 'face:a:b alert:b money:150 success:a'),
         ('15+16', 10, 'pose:a:crouching select key money:-400 wait:20 pose:a:standing inventory:crowbar')),
        ('vision', 'stage',
         (10, 7, 'at:a:2,3 add:b:5,3 add:c:5,4 add:d:6,3 face:a:b outline:b:99e6ff hold:d:trainmurdermystery/knife outline:c:808080')),
        ('combat', 'stage',
         (11, 8, 'at:a:2,3 add:b:4,3 face:a:b hold:a:minecraft/bat hit:a outline:b:ffd24a pose:b:crouching timer:5'),
         ('s7', 's7', 'add:c:5,3 face:c:a hold:c:trainmurdermystery/knife walk:c:4,3:12 hit:c hide:a timer:20')),
        ('defense', 'stage',
         (6, 5, 'at:a:2,3 shield:0:1 money:-400 success:a'),
         (7, 5, 'shield:0:1 alert:a'),
         (8, 6, 'add:b:4,3 face:b:a walk:b:3,3:12 success:b')),
    ],
    # LocksmithInspirationRoleData（MAX_POINTS=18、OBSERVE_TICKS_REQUIRED=10s、LOCKSMITH_OBSERVE_DISTANCE=4.0）、
    # 螺丝刀 crouch+右键重置门、钥胚配钥小游戏（容错 5、灵感消耗 2/3/4/7/8/9、必耗 1 钥胚）、回形针一次性开门、巧匠钥匙无视反锁、死亡传递开锁器与巧匠钥匙。
    'locksmith': [
        ('bond', 'stage',
         (1, 1, 'at:a:2,3 add:b:4,3 face:a:b panel:engineer success:b')),
        ('vision', 'stage',
         (4, 3, 'at:a:2,3 door:3,3 face:a:3,3 timer:10 wait:70 count:1:18')),
        ('tools', 'stage',
         (2, 2, 'at:a:2,3 hold:a:screwdriver inventory:screwdriver,noell_key_blank,noell_paperclip'),
         (5, 4, 'face:a:3,3 door:3,3 right:screwdriver success:3,3'),
         (6, 5, 'pose:a:crouching shiftRight:screwdriver success:3,3 pose:a:standing alert:3,3'),
         (7, 6, 'hold:a:noell_key_blank face:a:3,3 right:noell_key_blank count:2:9 wait:30 count:9:9 hold:a:noell_artisan_key inventory:noell_artisan_key count:0:9'),
         (8, 7, 'inventory:master_key_p,iron_door_key,crowbar,master_key,lockpick,noell_artisan_key mark:3,3'),
         (9, 8, 'hold:a:noell_key_blank right:noell_key_blank alert:a')),
        ('control', 'stage',
         (10, 9, 'at:a:2,3 door:3,3 hold:a:noell_paperclip face:a:3,3 right:noell_paperclip open:3,3 wait:18 throw:a:4,3:noell_paperclip'),
         (11, 10, 'hold:a:noell_artisan_key face:a:3,3 right:noell_artisan_key open:3,3 success:3,3'),
         (12, 11, 'add:b:5,3 face:b:a hold:a:noell_artisan_key hold:a:lockpick die:a hold:b:lockpick hold:b:noell_artisan_key success:b')),
    ],
    # TMMRoles.LOOSE_END / LooseEndRole（速度 II、水下呼吸、海豚恩惠）、RefugeeComponent（护甲 clamp(人数/6,1,3)、triggerBlackout、
    # 五星发光）、DesperadoKnife 蓄满右键短距冲刺、DesperadoGun 射击后周围缓慢 V。
    'loose_end': [
        ('objective', 'stage',
         (3, 9, 'at:a:2,3 add:b:4,3 add:c:6,3 face:a:b hold:a:desperado_knife right:desperado_knife wait:20 hit:a die:b'),
         (5, 2, 'inventory:desperado_knife,desperado_gun,trainmurdermystery/crowbar hold:a:desperado_gun'),
         (13, 4, 'shield:0:2 success:a'),
         (6, 3, 'add:d:6,2 outline:d:ffe066')),
        ('stealth', 'water',
         (8, 5, 'at:a:2,3 fx:portal:a fog:111111 timer:300 outline:a:ffe066'),
         (9, 6, 'pose:a:swimming glide:a:3,3:12 success:a')),
        ('combat', 'stage',
         (10, 7, 'at:a:2,3 add:b:4,3 face:a:b hold:a:desperado_knife right:desperado_knife glide:a:3,3:9 hit:a die:b alert:b'),
         (11, 8, 'add:c:3,4 face:a:b hold:a:desperado_gun right:desperado_gun alert:b alert:c walk:c:3,2:24')),
    ],
    # ModRoles.LOST_KILLER（NormalRole，与 MAGICIAN 双向对立，不占杀手位）、RoleInitialItems（初始左轮）、
    # InstinctManager:392（其它杀手透视里迷失杀手为绿框）、ModRoles:3107 无任何额外能力。
    'lost_killer': [
        ('vision', 'stage',
         (4, 4, 'at:a:2,3 add:b:5,3 face:a:b instinct alert:a'),
         (5, 5, 'add:c:5,4 face:c:a instinct outline:a:35e06a'),
         (9, 6, 'add:c:5,4 face:c:a panel:lost_killer alert:c success:c')),
        ('objective', 'stage',
         ('2+3', '2+3', 'at:a:2,3 add:b:4,3 face:a:b panel:magician alert:b'),
         (11, 7, 'hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver success:a')),
    ],
    # SackGhostRole / ModRolesInitialEventRegister:1619-1627 sack_ghost_draw(G) 与 sack_ghost_realm(sneak+G)、
    # SackGhostItems:147-154（ghost_art_veil/push/shroud/effigy/echo/wail/parasite/seize）、GhostArtItem、SackGhostActions（veil/root/slow、mark 只由近战削至 0 产生）。
    'ma_chen_xu': [
        ('objective', 'stage',
         (2, 1, 'at:a:2,3 count:1:2 die:a panel:discovery_civilian')),
        ('skill', 'stage',
         (16, 19, 'at:a:2,3 key inventory:ghost_art_veil,ghost_art_push success:a'),
         (19, 22, 'key alert:a timer:20'),
         (21, 24, 'inventory:ghost_art_veil,ghost_art_push,ghost_art_effigy,ghost_art_echo hold:a:ghost_art_veil'),
         (24, 27, 'face:a:6,5 right:ghost_art_veil alert:a')),
        ('combat', 'stage',
         ('29+30', 33, 'at:a:2,3 add:b:5,3 add:c:5,4 face:a:c hold:a:ghost_art_veil right:ghost_art_veil outline:b:808080 outline:c:808080 mood:70:28 mark:c'),
         ('31+32', 34, 'face:a:b hold:a:ghost_art_push right:ghost_art_push push:b:6,3:12 push:c:6,4:12 alert:c mood:60:34'),
         ('36+37', '39+40+41', 'face:a:b hold:a:ghost_art_effigy right:ghost_art_effigy outline:b:ff8c5a walk:b:4,3:18 alert:b mood:40:1 wait:20 pose:b:crouching pose:b:standing'),
         ('54+55', '54+55', 'face:a:b hold:a:ghost_art_seize right:ghost_art_seize glide:b:3,3:12 mood:20:1 pose:b:crouching timer:2'),
         (70, 75, 'mark:b face:a:b hit:a die:b')),
        ('survival', 'stage',
         (11, 12, 'at:a:2,3 add:b:4,3 face:b:a hold:b:trainmurdermystery/knife walk:b:3,3:12 hit:b hp:20:0 success:a outline:a:8b8b8b timer:12'),
         (12, 13, 'face:a:b hit:a alert:a'),
         (13, 15, 'add:c:6,3 hold:c:trainmurdermystery/revolver alert:a face:a:c success:a')),
        ('form', 'stage',
         ('59+60', '61+62', 'at:a:2,3 add:b:5,3 block:minecraft/white_bed:2,2 pose:a:sleeping key timer:30 fog:221133'),
         (62, 64, 'at:a:2,2.4,2 pose:a:sleeping hide:a add:d:3,3 outline:d:9be15d'),
         (63, '65+66', 'outline:b:808080 walk:d:4,3:14 alert:b fog:221133')),
    ],
    # MafiaRole / ModRoles.MAFIOSO（maxSprintTime 双倍、setKillExtraCoinAwards(75)、商店刀与左轮）、MafiaManager（家族成员互不可伤）、
    # RoleInstinctRegister 家族透视：家族棕、教父蓝。
    'mafioso': [
        ('objective', 'stage',
         (3, 6, 'at:a:2,3 add:b:4,3 face:a:b outline:b:3b82f6 panel:godfather walk:b:5,3:12'),
         (5, 2, 'panel:mafioso face:a:b success:a')),
        ('vision', 'stage',
         (8, 5, 'at:a:2,3 add:b:4,3 add:c:6,3 outline:b:8b5a2b outline:c:3b82f6 hold:a:trainmurdermystery/revolver')),
        ('combat', 'stage',
         (6, 3, 'at:a:2,3 add:b:3,3 face:a:b hold:a:trainmurdermystery/knife hit:a outline:b:8b5a2b alert:a'),
         (9, 7, 'add:d:6,3 face:a:d walk:a:4,3:14 hold:a:trainmurdermystery/revolver right:trainmurdermystery/revolver die:d money:75'),
         (7, 4, 'hold:a:- walk:a:3,3:16 walk:a:2,3:12 success:a')),
    ],

    # ==================== 原 part14_03.py ====================
    # MagicApprenticeRoleData.castSelectedSpell / castFireball / castFrostball / castPoison / castKnockback / castField、
    # ApprenticeWandItem.releaseUsing（蓄力 6 刻、冷却 240 刻）、NRDeathEvents.dropRoleSpecificItems。
    'magic_apprentice': [
        ('combat', 'stage',
         (2, 2, 'add:b:5,3 hold:a:apprentice_wand inventory:apprentice_wand face:a:b right:apprentice_wand wait:6 fx:flame:a timer:12'),
         (7, 4, 'face:a:b right:apprentice_wand wait:6 line:a:b:red:20 fx:flame:b die:b')),
        ('skill', 'stage',
         (8, 5, 'at:a:1,3 add:b:5,1 hold:a:apprentice_wand face:a:b right:apprentice_wand wait:6 line:a:b:white:36 fx:snowflake:b outline:b:99ccff wait:20 outline:b:off'),
         (9, 6, 'at:a:1,3 add:b:5,3 block:minecraft/stone_bricks:3,3 face:a:b hold:a:apprentice_wand right:apprentice_wand wait:6 line:a:b:green:28 outline:b:33aa55'),
         (10, 7, 'at:a:1,3 add:b:5,2 add:c:5,4 face:a:5,3 hold:a:apprentice_wand right:apprentice_wand wait:6 fx:cloud:a line:a:5,3:white:18 push:b:6,2:10 push:c:6,4:10'),
         (11, 8, 'at:a:1,3 add:b:4,3 face:a:b hold:a:apprentice_wand right:apprentice_wand wait:6 fx:flame:4,3 zone:4,3:1 timer:5 wait:60 die:b'),
         (12, 9, 'at:a:1,3 add:c:4,3 face:a:c hold:a:apprentice_wand right:apprentice_wand wait:6 fx:snowflake:4,3 zone:4,3:1 outline:c:99ccff'),
         (13, 10, 'hold:a:apprentice_wand inventory:apprentice_wand next wait:14')),
        ('tools', 'carriage',
         (14, 11, 'at:a:2,3 hold:a:apprentice_wand die:a item:trainmurdermystery/revolver:2,3 clear:item_1')),
    ],
    # MagicianRoleData.startDisguiseFromMagicianPool / startFrenzy、MagicianShop.PRICE_MULTIPLIER、
    # GameUtilityRoleHooks.magicianGunOnly、ModRoles.MAGICIAN.setCanBeXiaonao(true)。
    'magician': [
        ('form', 'stage',
         (2, 1, 'add:b:5,3 face:a:b panel:stalker hold:a:trainmurdermystery/knife inventory:trainmurdermystery/knife'),
         (9, 7, 'panel:stalker inventory:trainmurdermystery/knife,trainmurdermystery/revolver money:-100 outline:a:ffa500')),
        ('combat', 'stage',
         (10, 8, 'at:a:1,3 add:b:4,3 add:c:5,4 face:a:b hold:a:trainmurdermystery/knife hit:a alert:b hold:a:trainmurdermystery/revolver face:a:b right:trainmurdermystery/revolver die:b')),
        ('event', 'stage',
         (4, 2, 'at:a:1,3 add:b:4,3 face:a:b hold:a:trainmurdermystery/revolver right:trainmurdermystery/revolver die:b die:a')),
    ],
    # ModRolesInitialEventRegister 第 1802 行 RoleSkill maid_sakuya_timestop；TimeStopEffect.triggerStart / canMovePlayers；
    # ShisiyeItem 饮用获得速度 10；TaskWeaponRewards：首任务 50%%、次任务必得、120 秒保底。
    'maid_sakuya': [
        ('skill', 'stage',
         (2, 4, 'at:a:2,3 add:b:5,3 face:a:b key fog:cfcfdf timer:5 wait:20 walk:a:4,3:12 hold:a:trainmurdermystery/revolver right:trainmurdermystery/revolver die:b timer:0 fog:dddddd')),
        ('tools', 'stage',
         (6, 2, 'at:a:2,3 add:b:5,3 hold:a:shisiye inventory:shisiye face:a:b right:shisiye timer:20 outline:a:99ccff walk:a:5,3:12 outline:a:off')),
        ('task', 'carriage',
         (4, 1, 'at:a:2,3 count:1:2 alert:a wait:14 count:2:2 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver')),
    ],
    # ManipulatorRoleData.setTarget / applyPuppetWander 与 ModEffects.PUPPET_WANDER、BLACK_MONITOR；
    # ManipulatorRoleScreenExtension 背包选人；时长与冷却来自 NoellesRolesConfig 默认 30/80 秒。
    'manipulator': [
        ('control', 'stage',
         (2, 1, 'add:b:5,3 add:c:4,4 face:a:b select wait:26 mark:b wait:12'),
         (3, 2, 'fog:000000 walk:b:4,3:14 walk:b:3,2:14 walk:b:5,4:14 walk:b:4,2:14 timer:30 outline:b:000000'),
         (5, 3, 'face:a:b timer:80 wait:30 fog:dddddd outline:b:off')),
    ],
    # NunchuckItem.use / getKnockbackDirection、ServerPlayerEntityMixin.attack、NunchuckHitPayload.onHurt：
    # 左键向左击退、右键向右击退、潜行左键拉近、潜行右键推开；HIT 记录 140 刻内有效，第 4 次命中致死、第 4 次挥击进冷却。
    # NRDeathEvents.dropRoleSpecificItems、RoleInitialItems、ModRoles.MARTIAL_ARTS_INSTRUCTOR（2.5 倍体力、不能捡左轮）。
    'martial_arts_instructor': [
        ('combat', 'stage',
         (2, 2, 'at:a:1,3 add:b:4,3 face:a:b hold:a:trainmurdermystery/nunchuck left:trainmurdermystery/nunchuck hit:a push:b:4,2:9 wait:14'),
         (3, 3, 'face:a:b pose:a:crouching shiftLeft:trainmurdermystery/nunchuck hit:a push:b:3,3:9 face:a:b shiftRight:trainmurdermystery/nunchuck hit:a push:b:6,3:9 pose:a:standing'),
         (13, 7, 'face:a:b left:trainmurdermystery/nunchuck hit:a outline:b:888888 wait:30 walk:b:5,4:20 outline:b:off')),
        ('trap', 'stage',
         (11, 5, 'at:a:1,3 add:b:4,3 block:minecraft/stone_bricks:4,4 face:a:b hold:a:trainmurdermystery/nunchuck left:trainmurdermystery/nunchuck hit:a wait:14 left:trainmurdermystery/nunchuck hit:a die:b'),
         (12, 6, 'at:a:1,3 add:c:4,3 face:a:c hold:a:trainmurdermystery/nunchuck left:trainmurdermystery/nunchuck hit:a wait:10 left:trainmurdermystery/nunchuck hit:a wait:10 left:trainmurdermystery/nunchuck hit:a wait:10 left:trainmurdermystery/nunchuck hit:a die:c'),
         (4, 4, 'at:a:1,3 add:d:4,3 face:a:d hold:a:trainmurdermystery/nunchuck left:trainmurdermystery/nunchuck hit:a push:d:4,2:9 wait:10 left:trainmurdermystery/nunchuck hit:a alert:a')),
        ('tools', 'stage',
         (9, 1, 'at:a:2,3 hold:a:trainmurdermystery/nunchuck inventory:trainmurdermystery/nunchuck item:trainmurdermystery/revolver:4,2 mark:4,2 walk:a:4,3:12 wait:12'),
         (7, 10, 'at:a:2,3 die:a item:trainmurdermystery/revolver:2,3')),
    ],
    # MeatballRoleData.addBounty / collectBounty 与 MeatballRole.onFinishQuest / onDeath；
    # NRDeathEvents 肉汁独处保护（4 格内好人、门框 1.5 格 SmallDoorBlock 例外、炸弹/毒/感染/点燃/亡命徒例外）；SREClientEvents 深蓝透视框。
    'meatball': [
        ('survival', 'stage',
         (3, 2, 'at:a:2,3 add:b:4,3 add:c:4,4 hold:b:trainmurdermystery/knife face:b:a hit:b wait:10 walk:c:6,3:16 face:b:a hit:b die:a')),
        ('trap', 'stage',
         (5, 4, 'at:a:2,3 door:3,3 add:b:4,3 add:c:4,4 hold:b:trainmurdermystery/knife face:b:a hit:b die:a')),
        ('trade', 'stage',
         (9, 8, 'at:a:2,3 add:b:4,3 count:1:2 wait:14 count:2:2 face:a:b'),
         (7, 6, 'add:b:4,3 face:b:a outline:a:00008b panel:meatball wait:16 outline:a:off'),
         (10, 9, 'face:b:a hold:b:trainmurdermystery/knife hit:b die:a money:80')),
    ],
    # MediumRoleData.tryStartSeance / bindSpiritToCorpse / onAnswer / endSeance、ModRolesInitialEventRegister 第 1188 行技能注册、
    # MediumAnswerScreen 四选项（是/不是/不知道/是或不是）、MeetingStartEvent 结束所有通灵。
    'medium': [
        ('skill', 'stage',
         (2, 1, 'at:a:2,3 add:b:4,3 die:b face:a:b key money:-150 timer:20 outline:b:bbbbff'),
         (3, 2, 'at:b:4,3 outline:b:ffffff wait:16 line:a:b:white:24'),
         (4, 3, 'line:b:a:green:28 success:a wait:16 outline:b:off timer:0'),
         (2, 1, 'at:a:2,3 add:c:4,4 die:c face:a:c key alert:a wait:16')),
    ],
    # MercenaryContractItem.use、MercenaryRoleData.startContract / enterContractState / enterIdleState /
    # onContractTargetKilled / onBoughtShieldLayer、GameUtilityRoleHooks.mercenaryConfirm、NRDeathEvents 破盾强制目标。
    'mercenary': [
        ('trade', 'stage',
         (15, 8, 'at:a:2,3 add:b:4,3 add:c:5,3 hold:c:mercenary_contract face:c:a right:mercenary_contract select wait:26 mark:b money:-175'),
         (7, 9, 'throw:c:a:mercenary_contract hold:a:mercenary_contract face:a:b right:mercenary_contract money:175 outline:b:ff0000 alert:b shield:2:0 outline:a:off')),
        ('combat', 'stage',
         (11, 6, 'at:a:1,3 add:b:4,3 add:c:5,4 face:a:b hold:a:trainmurdermystery/revolver right:trainmurdermystery/revolver alert:b outline:b:ffffff wait:14 outline:b:off face:a:c outline:c:ff0000 right:trainmurdermystery/revolver die:c')),
        ('defense', 'stage',
         (13, 3, 'at:a:2,3 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver outline:a:ffff00 shield:0:2'),
         (9, 4, 'add:b:4,3 face:a:b throw:a:b:mercenary_contract hold:b:mercenary_contract right:mercenary_contract outline:a:off shield:2:0 wait:16 hold:a:trainmurdermystery/revolver face:a:b right:trainmurdermystery/revolver die:b shield:0:2 outline:a:ffff00'),
         (16, 10, 'shield:0:1 wait:20 shield:1:0')),
        ('tools', 'carriage',
         (14, 7, 'at:a:2,3 inventory:mercenary_contract,minecraft/shield,derringer,lockpick hold:a:mercenary_contract')),
    ],
    # MetalMonsterRole.toggleRoll / tickRoll / hitPlayers / tryOpenDoorsAround / activateLethal；
    # MetalMonsterRoleData、SREArmorPlayerComponent.addArmor(1,false)。
    'metal_monster': [
        ('skill', 'stage',
         (5, 3, 'at:a:1,3 add:b:5,3 face:a:5,3 next wait:12'),
         (6, 4, 'key pose:a:spin_attack glide:a:3,3:14 glide:a:5,3:16 timer:12'),
         (8, 6, 'add:b:5,3 key glide:a:4,3:16 hp:20:10 push:b:6,3:8 outline:b:ffffff wait:12 outline:b:off'),
         (9, 7, 'door:5,3 key glide:a:4,3:14 open:5,3 face:a:5,3'),
         (10, 8, 'key pose:a:standing timer:30 wait:20'),
         (11, 9, 'add:c:5,3 next key glide:a:4,3:12 die:c timer:2.5'),
         (12, 10, 'timer:120 wait:20'),
         (14, 2, 'shield:0:1')),
    ],
    # MissionaryRoleData.convert / canUse / clear（恢复旧目标权重）、MissionaryPlayerWidget 背包头像点击、
    # MeetingManager.addVoterWeight（+1 或存活 >24 时 +2）。
    'missionary': [
        ('skill', 'room',
         (2, 1, 'at:a:2,3 add:b:4,3 face:a:b panel:missionary wait:12'),
         (4, 2, 'select wait:26 mark:b timer:80 outline:b:ffcc00 success:b'),
         (5, 3, 'outline:b:ffaa00 wait:18'),
         (6, 4, 'add:c:5,4 face:a:c select wait:26 mark:c outline:b:off outline:c:ffcc00 success:c')),
    ],
    # MonitorRoleData.markTarget / serverTick（目标死亡清除标记、60 秒冷却）、MonitorMarkC2SPacket、
    # RoleInstinctRegister.OBSERVER_HIGHLIGHT_EVENT（青色描边）、FlareItem 右键照亮落点 10 秒；被动阵亡察觉仅见介绍与商店显示项。
    'monitor': [
        ('skill', 'stage',
         (2, 1, 'at:a:2,3 add:b:5,3 face:a:b key mark:b outline:b:00ffff timer:60 wait:16'),
         (3, 2, 'add:c:4,4 die:c alert:a wait:26 outline:b:off timer:60')),
        ('tools', 'stage',
         (6, 4, 'at:a:2,3 add:b:4,3 hold:a:flare face:a:5,3 right:flare throw:a:5,3:flare zone:5,3:1 timer:10 wait:20')),
    ],
    # MonokumaEventHandler 命中触发（屏蔽 SHOT_INNOCENT 等）、MonokumaRoleData.onHitTriggered / onKillPlayer / transformToMonokuma /
    # applyAuraEffects / registerFrenzyVictim、YinYangSwordItem.use / releaseAOE / performDashAttack、MonokumaRole.didPlayerWin。
    'monokuma': [
        ('skill', 'stage',
         (9, 3, 'at:a:2,3 add:b:5,3 face:a:b panel:vigilante hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver'),
         (10, 5, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a hit:b timer:35 shield:0:1 hold:a:yinyang_sword outline:a:ffffff wait:16 outline:a:off'),
         (12, 7, 'add:b:4,3 add:c:4,4 face:a:4,3 hold:a:yinyang_sword right:yinyang_sword pose:a:crouching wait:20 pose:a:standing glide:a:3,3:8 die:b die:c'),
         (13, 8, 'add:d:4,3 add:e:4,4 add:f:5,2 hold:a:yinyang_sword right:yinyang_sword wait:20 die:d die:e die:f count:3:3 hide:a hold:a:- panel:monokuma timer:0')),
        ('support', 'stage',
         (17, 13, 'at:a:2,3 add:b:4,3 add:c:4,4 hide:a panel:monokuma money:8 outline:b:99ccff outline:c:99ccff wait:40 outline:b:off outline:c:off item:trainmurdermystery/revolver:2,3 mark:2,3 wait:12 clear:item_1 show:a outline:a:off'),
         (22, 16, 'face:a:b key size:a:1.35 pose:a:crouching wait:30 pose:a:standing size:a:1 outline:b:999999 timer:60 wait:16 outline:b:off')),
        ('event', 'stage',
         (21, 12, 'at:a:2,3 add:b:5,3 panel:loose_end hold:b:trainmurdermystery/knife face:b:a hit:b die:a')),
    ],
    # THRinnosukeRole.onDropItem（仅拦截信件/钥匙/炸弹/热土豆/托盘）与 THHumanVillageRoles.RINNOSUKE 的
    # setServerGameTickEvent（每 60 秒 +50 金币）、THRinnosukeRole.SHOP 静态豪华商店。
    'morichika_rinnosuke': [
        ('trade', 'stage',
         (5, 3, 'at:a:2,3 inventory:radio,master_key_p,lockpick,flare hold:a:radio'),
         (6, 4, 'face:a:4,3 hold:a:radio hold:a:- item:radio:3,3 wait:20 clear:item_1'),
         (7, 5, 'timer:60 wait:24 money:50')),
        ('support', 'stage',
         (4, 2, 'at:a:2,3 add:b:4,3 panel:mercenary face:a:b line:a:b:green:24 success:b')),
    ],
    # MorphlingRoleData.startMorph / stopMorph、MorphlingRoleScreenExtension / MorphlingPlayerWidget 背包选人变皮肤；
    # ModRolesInitialEventRegister 第 2209 行 morphling_dummy 技能、MorphlingKnifeDummyEntity.tick / burstIntoFlash；
    # HallucinationBottleItem.use（20 格迷雾、失明、视角偏移 3 秒、耐久 2）。
    'morphling': [
        ('form', 'stage',
         (2, 1, 'at:a:2,3 add:b:5,3 face:a:b select wait:26 mark:b skin:a:b timer:35 wait:20 outline:b:ffffff outline:a:ffffff'),
         (5, 2, 'add:b:4,3 add:c:4,4 hold:a:hallucination_bottle inventory:hallucination_bottle right:hallucination_bottle fog:343447 wait:20 outline:b:777777 outline:c:777777 fog:dddddd outline:b:off outline:c:off')),
        ('trick', 'stage',
         (3, 3, 'at:a:2,3 add:b:5,3 face:a:b key mob:noellesroles/morphling_knife_dummy:3.5,3 wait:14 face:b:3.5,3 hold:b:trainmurdermystery/knife hit:b clear:mob_1 mob:noellesroles/flash_grenade:3.5,3 wait:20 clear:mob_2')),
    ],
    # MorticianRole.canSeeBodyItems / canGetBodyContent / canTakePlayerBodyItem（最多 1 个、禁德林加/命令方块、
    # 已有枪械禁再拿左轮/巡警手枪）、MorticianRoleData.onCorpseOpened（120 秒冷却）。
    'mortician': [
        ('vision', 'stage',
         (2, 1, 'at:a:2,3 add:b:5,3 die:b item:trainmurdermystery/knife:4,3 mark:4,3 line:a:4,3:white:32')),
        ('tools', 'stage',
         (3, 2, 'at:a:2,3 add:b:4,3 die:b face:a:b right inventory:trainmurdermystery/knife hold:a:trainmurdermystery/knife timer:120'),
         (4, 3, 'add:c:4,3 die:c face:a:c right inventory:trainmurdermystery/derringer alert:a wait:14'),
         (5, 4, 'add:d:4,3 die:d hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver,patroller_revolver face:a:d right alert:a'),
         (7, 5, 'timer:120 wait:16')),
    ],
    # MorticianBodyMakerRoleData.toggleMode / useDragAbility / useFuneralAbility / useCleanAbility / createBody /
    # serverTick 松手；ClearBloodParticlesS2CPacket、BloodBottleItem 与 BloodMain.BLOOD_PARTICLE（deathblood）；
    # Passive 引渡在 killer 死亡时广播。
    'mortician_bodymaker': [
        ('skill', 'stage',
         (3, 3, 'at:a:2,3 add:b:4,3 die:b face:a:b next wait:14 outline:b:8080ff'),
         (4, 4, 'face:a:b key wait:16 walk:a:3,3:14 key timer:45 outline:b:8080ff'),
         (5, 5, 'add:c:4,3 add:d:4,4 face:a:c key sound:block.bell.use timer:60 outline:c:ffffff outline:d:ffffff wait:16 outline:c:off outline:d:off'),
         (6, 6, 'key sound:entity.generic.splash zone:a:2'),
         (7, 7, 'select wait:26 mob:trainmurdermystery/player_body:3,3 timer:180 clear:mob_1')),
        ('event', 'stage',
         (10, 9, 'at:a:2,3 add:b:5,3 die:b broadcast wait:16'),
         (13, 11, 'add:c:4,3 die:c hold:a:blood_bottle face:a:c right:blood_bottle fx:noellesroles/deathblood:4,3')),
    ],
    # MushroomScholarRole.tryOpenCultivation / handleCultivationResult / convertHeldMushroom / canCultivate（3 格床）、
    # MushroomFoodItem.finishUsingItem（20 秒抗性/故障+缓慢+3 秒失控）、MushroomEssenceEntity.onHit（3 格半径）。
    'mushroom_scholar': [
        ('skill', 'stage',
         (2, 3, 'at:a:2,3 block:minecraft/white_bed:2,2 hold:a:mushroom_sample face:a:2,2 key count:1:3 wait:12 count:2:3 wait:12 count:3:3'),
         (3, 4, 'hold:a:safe_mushroom inventory:safe_mushroom,poisonous_mushroom hold:a:poisonous_mushroom hold:a:- item:safe_mushroom:3,4')),
        ('support', 'stage',
         (4, 5, 'at:a:2,3 add:b:4,3 hold:a:safe_mushroom face:a:b right:safe_mushroom outline:a:99ccff hold:a:-'),
         (5, 6, 'hold:a:poisonous_mushroom right:poisonous_mushroom outline:a:ff4444 timer:3 walk:a:4,3:14 walk:a:2,4:14 outline:a:off hold:a:-'),
         (6, 7, 'hold:a:safe_mushroom next wait:12 key hold:a:mushroom_essence inventory:mushroom_essence timer:90')),
        ('tools', 'stage',
         (7, 8, 'at:a:2,3 add:b:5,3 add:c:5,4 hold:a:mushroom_essence face:a:b throw:a:b:mushroom_essence wait:16 outline:b:99ccff outline:c:99ccff'),
         (11, 2, 'hold:a:mushroom_sample inventory:mushroom_sample')),
    ],
    # PhantomMusicianRoleData.useTeleport / playTeleportEffects、RoleShopHandler PHANTOM_MUSICIAN_SHOP 音效条目
    # （knife/revolver/crowbar 为 TMMSounds：starrailexpress 命名空间；stalker 为 SoundEvents.WITHER_SPAWN）。
    'musician_phantom': [
        ('skill', 'stage',
         ('3+4', 3, 'at:a:2,3 add:b:5,4 face:a:b key money:-100 fx:portal:a at:a:5,3 fx:portal:a sound:entity.enderman.teleport timer:120')),
        ('tools', 'carriage',
         (6, 5, 'at:a:2,3 money:-50 sound:starrailexpress/item.knife.stab timer:30'),
         (7, 6, 'money:-75 sound:starrailexpress/item.revolver.shoot timer:30'),
         (8, 7, 'add:b:5,3 face:a:b money:-100 sound:entity.wither.spawn timer:120 outline:b:ffffff'),
         (9, 8, 'money:-450 sound:starrailexpress/ambient.psycho_drone timer:300 outline:b:ff4444 wait:20 outline:b:off'),
         (10, 9, 'money:-75 sound:starrailexpress/item.crowbar.pry timer:60'),
         (11, 10, 'money:-50 inventory:minecraft/music_disc_relic timer:40 wait:16')),
    ],
    # MustardRole.useCore（尸体复活为 MUSTARD_PUPPET 铁傀儡、对己方傀儡升级、距离 4 格且需视线）、
    # recall / takeGuard / redirectNativeDamage、MustardRules 常量、MustardRoleData.guardUntil。
    'mustard': [
        ('skill', 'stage',
         (2, 2, 'at:a:2,3 add:b:4,3 die:b face:a:b hold:a:puppet_core right:puppet_core revive:b hold:a:- panel:mustard_puppet'),
         ('3+4', '4+5', 'add:c:3,3 add:d:5,3 hold:d:trainmurdermystery/revolver face:d:a key timer:30 wait:16 face:d:a right:trainmurdermystery/revolver die:c alert:a'),
         (5, 5, 'add:e:5,4 key wait:20 die:e outline:a:ffffff wait:14 outline:a:off')),
        ('combat', 'stage',
         (7, 8, 'at:a:2,3 add:b:4,3 add:c:5,4 add:d:5,2 hold:b:puppet_hand face:b:c hit:b hp:20:15 wait:14 hp:15:5 pose:c:crouching wait:20 pose:c:standing face:d:a hold:d:trainmurdermystery/knife hit:d die:a die:b')),
        ('trade', 'stage',
         (9, 'Puppet Hand: while held, each melee hit deals 5 virtual-health damage.', 'at:a:2,3 add:b:4,3 hold:a:puppet_hand face:a:b hit:a hp:20:15')),
    ],
    # MustardRole.puppets / recall / takeGuard、MustardPuppetRoleData.owner / upgrades、MustardRole.endPuppet；
    # 傀儡 5 点虚拟伤害、升级 +5 与 1 秒僵直、芥末死亡连坐。
    'mustard_puppet': [
        ('skill', 'stage',
         (4, 2, 'at:a:2,3 add:b:4,3 hold:a:puppet_hand face:a:b hit:a hp:20:15 wait:16 hp:15:10 hold:b:trainmurdermystery/knife alert:b')),
        ('bond', 'stage',
         (5, 3, 'at:a:2,3 add:b:2,3 add:c:5,3 add:d:5,4 pose:b:standing at:a:3,3 timer:30 hold:c:trainmurdermystery/revolver face:c:b right:trainmurdermystery/revolver hp:20:15 hold:d:trainmurdermystery/knife face:d:b hit:d die:b die:a')),
        ('task', 'stage',
         (2, 1, 'at:a:2,3 add:b:4,3 face:b:a panel:mustard_puppet inventory:puppet_hand')),
    ],
    # TouhouHandlers.handleMystiaResult / registerSkills（90 秒冷却音游）、RestItem.use（半径 5 格、
    # NO_INSTINCT + BLINDNESS + DARKNESS 10 秒）、CookedHaimanItem.finishUsingItem（8 秒 1 级夜视）。
    'mystia_lorelei': [
        ('skill', 'stage',
         (2, 1, 'at:a:2,3 add:b:4,3 face:a:b key wait:20'),
         (6, 2, 'wait:20 camera:12'),
         (7, 3, 'money:25 mood:50:90 count:0:2')),
        ('tools', 'stage',
         (3, 6, 'at:a:2,3 add:b:4,3 face:a:b hold:a:rest right:rest fog:111111 outline:b:999999 wait:20 fog:dddddd outline:b:off'),
         (4, 7, 'glide:a:5,3:8 outline:a:99ccff wait:20 outline:a:off'),
         (9, 5, 'hold:a:cooked_haiman inventory:cooked_haiman right:cooked_haiman outline:a:ffffff wait:14 outline:a:off')),
    ],
    # NatureSpiritRole.triggerSkill / disguiseAsFloorBlock / canCamouflageAs、BambooSpearItem.use 与
    # BambooSpearEntity（10 格击杀、耐久 3）、ThrownBambooItem.releaseUsing / ThrownBambooEntity（最多钉 2 人）、
    # ShopEntry 自然疯魔（320 金币、冷却 120 秒）、BambooFrenzy.serverTick / resolve、BambooStrike.damage（10/8）。
    'nature_spirit': [
        ('skill', 'stage',
         (3, '2+3', 'at:a:2,3 block:minecraft/stone_bricks:2,3 hold:a:bamboo_spear key hide:a wait:16 key block:minecraft/air:2,3 show:a timer:60')),
        ('combat', 'stage',
         (4, 'Buy a Bamboo Spear and right-click to kill the first target within 10 blocks.',
          'at:a:1,3 add:b:5,3 face:a:b hold:a:bamboo_spear right:bamboo_spear wait:10 die:b line:a:b:green:30'),
         (5, 'Buy Bamboo, Area Blackout or a Lockpick; with Bamboo, hold right-click for 0.5s then release to pin up to 2 players.',
          'at:a:1,3 add:c:4,3 add:d:4,4 face:a:c hold:a:bamboo right:bamboo wait:10 throw:a:c:bamboo wait:16 line:a:c:white:24 line:a:d:white:24'),
         (7, '6+7', 'money:-320 timer:120 wait:16'),
         (8, 9, 'zone:a:2 timer:15 wait:20 line:2,3:5,3:red:18 wait:20 line:5,3:2,4:red:18 wait:20 timer:0'),
         (9, 10, 'add:e:4,3 hp:20:10 outline:e:ffffff wait:16 outline:e:off hp:10:10')),
        ('event', 'stage',
         (1, 1, 'at:a:2,3 add:b:4,3 face:a:b broadcast wait:16')),
    ],
    # RevivalSelectionHandler（右键尸体复活普通杀手、冷却 180 秒、图腾音效 TOTEM_USE、全服消息；
    # 假尸体/不可交互尸体/杀手名额上限/技能不可用/无复活次数分支）、NecromancerComponent 死亡计数、
    # StupidEventRegister 第 123 行杀手阵亡 +1 次、RoleShopHandler NECROMANCER_SHOP 仅开锁器。
    'necromancer': [
        ('rescue', 'stage',
         (3, 2, 'at:a:2,3 add:b:5,3 panel:killer die:b wait:16'),
         (4, 3, 'face:a:b right revive:b panel:killer timer:180'),
         (5, 5, 'sound:item.totem.use broadcast wait:16'),
         (4, 3, 'face:a:b right wait:12 alert:a')),
        ('tools', 'stage',
         (7, 4, 'at:a:2,3 add:b:4,3 hide:b inventory:trainmurdermystery/lockpick hold:a:trainmurdermystery/lockpick line:a:b:white:28')),
    ],
    # NetCopRoleData.grantTokenOnNormalTask / grantBonusTokenAfterMinigame / restoreSanityAfterMinigame /
    # isNetCopDreamWeapon（Dream 三武器击杀 20 秒物品冷却）、ModRolesInitialEventRegister 第 489 行换手技能、
    # FireworkRocketMixin（精确命中 20 虚血、非杀手溅射 hurtWithoutKilling、弩 12 秒冷却）、NRDeathEvents 掉落左轮。
    'net_cop': [
        ('skill', 'stage',
         (4, 8, 'at:a:2,3 hold:a:dream_axe inventory:dream_axe key wait:16 hold:a:- key hold:a:dream_axe')),
        ('combat', 'stage',
         (5, 9, 'at:a:1,3 add:b:4,3 add:c:5,4 hold:a:dream_axe face:a:b hit:a die:b timer:20 hold:a:minecraft/crossbow face:a:c right:minecraft/crossbow wait:20 shoot:a:c:minecraft/firework_rocket hp:20:0 die:c timer:12'),
         (6, 10, 'at:a:1,3 add:d:4,3 add:e:3,3 hold:a:minecraft/crossbow face:a:d right:minecraft/crossbow wait:20 shoot:a:d:minecraft/firework_rocket hp:20:0 die:d outline:e:ffffff wait:14 hp:20:15 outline:e:off'),
         (8, 12, 'add:f:4,3 hold:a:dream_mace face:a:f hit:a hp:20:12 shield:3:3')),
        ('task', 'stage',
         (12, 4, 'at:a:2,3 count:1:2 wait:12'),
         (13, 5, 'mood:50:80 count:2:2'),
         (7, 11, 'hold:a:dream_axe die:a item:trainmurdermystery/revolver:2,3 clear:item_1')),
        ('tools', 'stage',
         (16, 7, 'at:a:2,3 inventory:dream_axe,dream_diamond_sword,dream_mace,minecraft/crossbow,minecraft/firework_rocket,minecraft/wind_charge hold:a:dream_mace'),
         (14, 6, 'item:trainmurdermystery/revolver:4,3 mark:4,3 walk:a:4,3:12 wait:12 clear:item_1')),
    ],
    # NianShouRoleData.onTaskCompleted / checkDarkness（一局一次防御药剂、速度 II 与夜视）/ checkFirecrackers
    # （5 格半径 x/z、y±1、ceil(2/3 总人数) 后 nianshou_firecrackers 死亡）/ checkGongXiFaCai（剩余 5 分钟）、
    # ModRolesInitialEventRegister 第 1739 行红包技能、ConfigWorldComponent 延迟 15 秒发 100 金币。
    'nianshou': [
        ('survival', 'stage',
         (9, 4, 'at:a:2,3 mob:trainmurdermystery/firecracker:2,2 mob:trainmurdermystery/firecracker:2,4 mob:trainmurdermystery/firecracker:3,3 mob:trainmurdermystery/firecracker:1,3 wait:20 die:a')),
        ('skill', 'stage',
         (11, 5, 'at:a:2,3 add:b:5,3 face:a:b count:1:2 wait:12 count:2:2 key timer:15 wait:60 money:100 success:b')),
        ('support', 'stage',
         (7, 3, 'fog:101010 inventory:trainmurdermystery/defense_vial outline:a:99ccff wait:16 outline:a:off fog:dddddd'),
         (13, 6, 'timer:300 wait:20 money:100 mood:50:100')),
    ],
    # NiaoshoushouRoleData.serverTick（冲刺 5 秒获速度 I）、burnBody（尸体点燃 5 秒消失）、useCoverAbility /
    # calculateCoverPositions（3×2 墙、20 秒、60 秒充能最多 2）、formFamily / tryReviveFamily（每成员获另两人 30% 金币、
    # 全灭后随机房间复活并给速度 II 与燃烧弹）、ShopItems：NiaoshoushouMissileItem/Entity（蓄力发射、爆炸并 scheduleFireKill）、
    # NiaoshoushouIncendiaryGrenadeItem 45 秒冷却、AreaBlackoutItem。
    'niaoshoushou': [
        ('skill', 'stage',
         ('11+12', 9, 'at:a:2,3 add:b:5,3 face:a:5,3 key block:minecraft/bricks:3,2 block:minecraft/bricks:3,3 block:minecraft/bricks:3,4 block:minecraft/cobweb:3,2,2 block:minecraft/cobweb:3,2,3 block:minecraft/cobweb:3,2,4 timer:20 wait:40 block:minecraft/air:3,2 block:minecraft/air:3,3 block:minecraft/air:3,4 block:minecraft/air:3,2,2 block:minecraft/air:3,2,3 block:minecraft/air:3,2,4 count:1:2')),
        ('combat', 'stage',
         (2, 1, 'at:a:1,3 walk:a:4,3:25 walk:a:1,3:25 walk:a:4,3:25 walk:a:1,3:25 timer:5 outline:a:99ccff wait:12 outline:a:off'),
         (4, 2, 'add:b:4,3 hold:a:noellesroles/niaoshoushou_knife face:a:b hit:a die:b outline:b:ff6600 wait:20 remove:b timer:0'),
         (6, 4, 'at:a:2,3 add:c:5,3 door:5,4 hold:a:noellesroles/niaoshoushou_knife face:a:c hit:a die:c face:a:5,4 right:noellesroles/niaoshoushou_knife open:5,4'),
         (7, 5, 'at:a:2,3 add:d:5,3 hold:a:noellesroles/niaoshoushou_incendiary_grenade face:a:d right:noellesroles/niaoshoushou_incendiary_grenade wait:10 throw:a:d:noellesroles/niaoshoushou_incendiary_grenade timer:45 outline:d:ff6600 wait:20 outline:d:off')),
        ('event', 'stage',
         (8, 6, 'at:a:2,3 add:b:4,3 add:c:5,4 hold:a:noellesroles/niaoshoushou_family_photo face:a:b right:noellesroles/niaoshoushou_family_photo face:a:c right:noellesroles/niaoshoushou_family_photo wait:12 add:d:5,2 hold:d:trainmurdermystery/knife face:d:a hit:d die:a die:b die:c revive:a at:a:2,4 outline:a:99ccff hold:a:noellesroles/niaoshoushou_incendiary_grenade'),
         (9, 7, 'at:a:2,3 add:e:5,3 hold:a:noellesroles/niaoshoushou_missile face:a:e right:noellesroles/niaoshoushou_missile wait:10 throw:a:e:noellesroles/niaoshoushou_missile wait:30 die:e sound:entity.generic.explode timer:60'),
         (10, 8, 'hold:a:noellesroles/area_blackout face:a:5,3 right:noellesroles/area_blackout zone:a:2 fog:000000 timer:120 wait:20 fog:dddddd')),
    ],
    # NightEvent.prepare / start / equip / tick / onDeath：灯全关、时间锁午夜、手电筒（use 切换、初始点亮）、
    # 死亡遗体清除并生成 noellesroles:undead（UndeadEntity 非领主只警戒攻击 12 格内玩家）。
    'night_event': [
        ('event', 'stage',
         ('2+3', 1, 'at:a:2,3 add:b:4,3 fog:050510 wait:16')),
        ('vision', 'stage',
         (5, 2, 'add:b:6,5 add:c:1,2 face:a:b fog:050510 line:a:b:white:16 line:a:c:white:16')),
        ('tools', 'stage',
         (7, 3, 'at:a:2,3 add:b:4,3 hold:a:flashlight inventory:flashlight right:flashlight wait:20')),
        ('rescue', 'stage',
         (8, 4, 'at:a:2,3 add:b:4,3 vanish:b mob:noellesroles/undead:4,3 line:4,3:2,3:blue:30 wait:20 alert:a clear:mob_1')),
    ],
    # NinjaRoleData.useAbility / tryBlockDamage / serverTick（2.5 秒单次格挡，结束后 300 秒冷却）、
    # OnPlayerKilledPlayer 黑暗 100 金币、RoleShopHandler NINJA_SHOP（关灯 useBlackoutWithMultiplier(0.4)、
    # 冷却 = max(全局, 原冷却/5)）、NinjaKnifeItem.use（30 秒冷却、一次性）、NinjaShurikenItem 蓄力 4 刻投掷。
    'ninja': [
        ('skill', 'stage',
         (3, 7, 'at:a:2,3 add:b:4,3 key shield:0:1 timer:2.5 wait:20 face:b:a hold:b:trainmurdermystery/knife hit:b wait:16 shield:1:0 timer:0 alert:a')),
        ('combat', 'stage',
         (5, 6, 'at:a:2,3 add:b:4,3 fog:000000 hold:a:trainmurdermystery/knife face:a:b hit:a die:b money:100 wait:12 fog:dddddd')),
        ('tools', 'stage',
         (2, 3, 'fog:000000 wait:16 fog:dddddd'),
         (8, 2, 'at:a:2,3 inventory:ninja_knife,ninja_shuriken,trainmurdermystery/blackout hold:a:ninja_knife'),
         (9, 4, 'add:b:4,3 face:a:b hold:a:ninja_knife right:ninja_knife die:b hold:a:- timer:30'),
         (10, 5, 'add:c:5,3 face:a:c hold:a:ninja_shuriken right:ninja_shuriken wait:8 throw:a:c:ninja_shuriken die:c hold:a:-'),
         (7, 1, 'hold:a:trainmurdermystery/lockpick inventory:trainmurdermystery/lockpick')),
    ],

    # ==================== 原 part14_04.py ====================
    # NoiseMakerRoleData.useAbility / ModRoles.NOISEMAKER.onDeathWithBody：技能给本人与 15 格内玩家发光，
    # 正前方 ±72° 扇形内击退并施加定身+禁背包+禁使用；死亡时尸体发光并在尸体处播 wither_death。
    'noisemaker': [
        ('skill', 'stage',
         # zh 2（说话范围×4）对 en 3（quadruples）；zh 3（正面击退+15格发光）对 en 4
         (2, 3, 'add:b:3,3 add:c:4,4 add:d:1,4 face:a:b key sound:block.note_block.harp'),
         (3, 4, 'push:b:5,3:10 sound:entity.warden.sonic_boom outline:b:ffffff outline:c:ffffff '
                'outline:d:ffffff wait:22 outline:b:off outline:c:off outline:d:off')),
        ('tools', 'carriage',
         # zh 5（对讲机右键进广播员频道）对 en 1；zh 6（说话传播与死亡尸体）对 en 2，需真死亡
         (5, 1, 'hold:a:radio inventory:radio,minecraft/candle right:radio'),
         (6, 2, 'add:b:5,3 hold:b:trainmurdermystery/knife face:b:a walk:b:4,3:14 hit:b '
                'die:a sound:entity.wither.death outline:a:ffffff camera:18')),
    ],
    # NostalgistRoleData.serverTick / applyBackWorldEffects / tryManualCollapse、collapseBackWorld：
    # 里世界隐身且不可被击杀、不可击杀、无法拾取；退出要 1.5 秒前摇（reverse_portal 粒子），崩塌播 portal 粒子并 +100 金币。
    'nostalgist': [
        ('stealth', 'stage',
         # zh/en 行号对齐：1 里世界、3 隐身不可见、6 无法击杀只能潜行、7 每分钟 50 金币
         (1, 1, 'add:b:4,3 add:c:5,4 hide:a fog:a6a6a6'),
         (3, 3, 'walk:b:4,4:12 walk:a:4,3:18 walk:c:3,4:12 hit:c'),
         (6, 6, 'face:a:b hold:a:trainmurdermystery/knife hit:a wait:14 walk:b:5,3:12'),
         (7, 7, 'money:50 timer:60')),
        ('collapse', 'room',
         # zh 9（按下技能键崩塌）对 en 9，句中含「按下」可挂键帽；zh 10 离场 +100 金币
         (9, 9, 'add:b:4,3 add:c:5,4 hide:a fog:a6a6a6 key sound:block.portal.trigger '
               'fx:reverse_portal:a timer:1.5 wait:26'),
         (10, 10, 'show:a fog:ffffff sound:block.portal.travel fx:portal:a money:100')),
    ],
    # NurseRoleData.addGlowBody、RecoveryPillItem.finishUsingItem、RecoveryReagentEntity.onHit（半径 4 格）：
    # 透视只针对虚拟血量不满的玩家；归零致死的尸体 30 秒内可透视；满血时吃药无效→药丸只在残血演示。
    'nurse': [
        ('vision', 'stage',
         (3, 2, 'add:b:4,3 add:c:5,4 hp:20:11 shield:0:2'),
         (4, 3, 'block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 face:a:b outline:b:ffffff'),
         (5, 4, 'hp:11:0 die:b outline:b:ffffff timer:30 wait:22 outline:b:off')),
        ('support', 'stage',
         (11, 5, 'add:b:4,3 add:c:5,4 inventory:recovery_reagent'),
         (7, 7, 'hold:a:recovery_pill right:recovery_pill hp:8:20 sound:block.honey_block.place'),
         (9, 8, 'face:a:b throw:a:4,3:recovery_reagent zone:4,3:1 sound:block.glass.break '
                'fx:heart:b fx:heart:c timer:30')),
    ],
    # MafiaManager.recruit / 家族透视与互不可伤：家族成员棕色描边、教父蓝色描边（隔着墙也可见）；
    # 营养师击杀 +75 金币、保护伞击杀 +50 金币（各自实例化文案不同）。
    'nutritionist': [
        ('bond', 'stage',
         (5, 2, 'add:b:4,3 outline:b:8b5a2b add:c:5,4 outline:c:1e5aff'),
         (8, 5, 'block:minecraft/stone_bricks:3,3 face:a:b line:a:b:white:24 line:a:c:white:24 wait:18'),
         (6, 3, 'hold:a:trainmurdermystery/knife face:a:b right:trainmurdermystery/knife hit:a alert:b wait:16'),
         (7, 4, 'walk:a:4,3:12 walk:a:2,3:12 walk:a:4,3:12 walk:a:2,3:12'),
         (9, 7, 'add:d:5,4 face:a:d hold:a:trainmurdermystery/knife walk:a:4,4:14 hit:a die:d money:75')),
    ],
    # FamilyShopEntry（营养师：防御/毒药瓶/喷溅速度3/禁移/无碰撞/无限体力）与 RoleShopHandler 的商店差异只走商店段。
    'parasol': [
        ('bond', 'stage',
         (5, 2, 'add:b:4,3 outline:b:8b5a2b add:c:5,4 outline:c:1e5aff'),
         (8, 5, 'block:minecraft/stone_bricks:3,3 face:a:b line:a:b:white:24 line:a:c:white:24 wait:18'),
         (6, 3, 'hold:a:trainmurdermystery/grenade face:a:b throw:a:b:trainmurdermystery/grenade '
                'sound:entity.generic.explode fx:explosion:b wait:20'),
         (9, 7, 'add:d:5,4 face:a:d throw:a:d:trainmurdermystery/grenade sound:entity.generic.explode '
                'fx:explosion:d die:d money:50')),
    ],
    # RoleShopHandler 老人商店（轮椅 100 金币、20% 彩蛋改发不可破坏胡萝卜钓竿）、WheelchairItem.use、
    # WheelchairEntity（耐久按 tick 递减，乘坐撞击沿朝向击退）、AbilityHandler OLDMAN 回收、NRInteractionEvents 彩蛋猪。
    'oldman': [
        ('tools', 'stage',
         (9, 2, 'hold:a:wheelchair inventory:wheelchair right:wheelchair mob:noellesroles/wheelchair:2,3 '
                'pose:a:crouching wait:24'),
         (4, 6, 'add:b:4,3 face:a:b glide:a:4,3:12 push:b:5,3:9 clear:mob_1'),
         (5, 7, 'key hold:a:wheelchair success:a')),
        ('movement', 'stage',
         (2, 4, 'hold:a:minecraft/carrot_on_a_stick face:a:3,3 right:minecraft/carrot_on_a_stick '
                'mob:minecraft/pig:2,3 wait:20 glide:a:4,3:14'),
         (7, 1, 'walk:a:3,3:32 success:a'),
         (3, 5, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a walk:b:3,3:14 hit:b die:a '
                'clear:mob_1 item:minecraft/carrot_on_a_stick:2,4')),
        ('trade', 'stage',
         (10, 3, 'money:-100 hold:a:minecraft/carrot_on_a_stick inventory:minecraft/carrot_on_a_stick')),
    ],
    # TouhouHandlers.KOMACHI 两个技能：komachi_rush（60s，前突并击退身边）与 komachi_pull（90s，12 格视线内拉至身前）；
    # kill 结算：本人击杀得花费 100% + 余额 50%（上限 500），他人死亡只得花费 10%（上限 300），且无基础 100。
    'onozuka_komachi': [
        ('skill', 'stage',
         # zh 5 技能2 突进并击退身旁玩家 对 en 5；zh 4 技能1 拉人 对 en 4（key=技能1，next=技能2）
         (5, 5, 'add:b:4,3 face:a:b key glide:a:6,3:10 push:b:6,3:9'),
         (4, 4, 'at:b:5,3 face:b:a next wait:50 line:a:b:white:30 glide:b:3,3:14')),
        ('payoff', 'stage',
         (1, 1, 'add:b:4,3 face:a:b hold:a:trainmurdermystery/knife walk:a:3,3:12 hit:a die:b'),
         (2, 2, 'add:c:5,4 add:d:4,4 money:-150 face:d:c hold:d:trainmurdermystery/knife hit:d die:c money:15'),
         (3, 3, 'add:e:5,2 face:a:e hold:a:trainmurdermystery/knife walk:a:4,2:14 hit:a die:e money:500')),
    ],
    # RoleShopHandler PACHURI 商店：125 金币购买报纸，写入随机一名存活玩家职业，并给被得知者发通知。
    'pachuri': [
        ('investigation', 'stage',
         (2, 1, 'add:b:4,3 add:c:5,4 money:-125 inventory:newspaper'),
         (3, 2, 'add:c:5,4 die:c hold:a:newspaper right:newspaper outline:b:ffffff alert:b wait:22 '
                'outline:b:off')),
    ],
    # PainterRoleData / ModRoles.PAINTER：画板右键作画，识别出物品才扣 1 块；同一物品第二次不被识别；
    # 额外画板来源：捡照片、捡左轮/巡警手枪、坐 40 秒、每 4 分钟、与作家同场各得一块。
    'painter': [
        ('tools', 'stage',
         (1, 1, 'hold:a:starrailexpress/drawing_board inventory:starrailexpress/drawing_board'),
         (12, 10, 'right:starrailexpress/drawing_board wait:20 hold:a:trainmurdermystery/knife success:a'),
         (2, 2, 'right:starrailexpress/drawing_board wait:18 alert:a')),
        ('inspiration', 'stage',
         (4, 4, 'inventory:starrailexpress/drawing_board'),
         (5, 5, 'item:exposure/photograph:3,3 walk:a:3,3:14 clear:item_1 hold:a:starrailexpress/drawing_board'),
         (6, 6, 'item:trainmurdermystery/revolver:4,3 walk:a:4,3:14 clear:item_2 hold:a:starrailexpress/drawing_board'),
         (7, 7, 'pose:a:crouching timer:40 wait:50 pose:a:standing hold:a:starrailexpress/drawing_board'),
         (9, 8, 'timer:240 wait:30 hold:a:starrailexpress/drawing_board'),
         (11, 9, 'add:b:4,3 hold:a:starrailexpress/drawing_board hold:b:starrailexpress/drawing_board')),
    ],
    # PaperDollRole.arm / turn、PaperDollRoleData（反应窗 10 tick、击退刷 4 格、虚弱 3s 发光 2s、cloud 粒子）、
    # PaperCutItem.releaseUsing（蓄力 1 tick、5 格、仅背面、命中才进 12s 冷却）。
    'paper_doll': [
        ('skill', 'stage',
         # zh 3 对 en 2：替身免除一次受击并后闪，强制死亡仍会带走（die:a 满足死亡字幕）
         (3, 2, 'add:b:4,3 face:b:a hold:b:trainmurdermystery/knife walk:b:3,3:14 hit:b alert:a '
                'key fx:cloud:a sound:entity.enderman.teleport glide:a:1,3:8 outline:a:ffff66 '
                'wait:20 alert:a die:a outline:a:off'),
         # zh 4 对 en 3：成功后虚弱/发光与冷却；没有受击就按替身会失败（alert）
         (4, 3, 'add:c:5,4 face:a:c key alert:a wait:16 hold:c:trainmurdermystery/knife '
                'face:c:a walk:c:4,3:14 hit:c fx:cloud:a sound:block.note_block.pling '
                'sound:entity.enderman.teleport glide:a:1,3:8 outline:a:ffff66 wait:28 outline:a:off')),
        ('control', 'stage',
         (7, 5, 'add:b:4,3 face:b:5,3 face:a:b next wait:50'),
         (6, 4, 'key wait:20 face:b:5,3 camera:18 block:minecraft/stone_bricks:3,3 face:a:4,3 key alert:a')),
        ('combat', 'stage',
         # zh 8 对 en 6：纸刃背后命中冷却 12s；正面或隔墙失败不进冷却
         (8, 6, 'add:b:4,3 face:b:5,3 outline:b:ffffff hold:a:paper_cut right:paper_cut wait:20 hit:a '
                'die:b sound:entity.player.attack.sweep timer:12 outline:b:off '
                'add:c:5,4 face:c:a block:minecraft/stone_bricks:4,4 hold:a:paper_cut '
                'right:paper_cut alert:a wait:24 block:minecraft/air:4,4')),
    ],
    # PartyRoleData / PartyKillerC2SPacket：点头像给目标氦气变声 4 分钟、冷却 35 秒，6 秒后在施放处播派对音效；
    # triggerPartyTime：所有人头顶烟花、清空杀手方冷却、其余杀手 +60、派对狂 +125。
    'party_killer': [
        ('skill', 'stage',
         (2, 1, 'add:b:4,3 add:c:5,4 select wait:18 mark:b outline:b:ffffff wait:18 outline:b:off count:1:3'),
         (3, 2, 'select wait:18 timer:6 wait:30'),
         (4, 3, 'timer:240 wait:22 timer:35'),
         (5, 4, 'count:2:3 wait:16 count:3:3 face:a:b'),
         (6, 5, 'sound:entity.firework_rocket.launch outline:b:ffffff outline:c:ffffff wait:22 '
                'outline:b:off outline:c:off'),
         (8, 6, 'money:125 mark:c')),
    ],
    # NRDeathEvents（OnPlayerDeathWithKiller）→ PatrollerRoleData.onNearbyDeath：视野内有人死亡才发枪和钥匙，且一局只发一次；
    # PatrollerRevolverItem.use 独立冷却，AbilityHandler/门交互里的乘务员钥匙可用 5 次。
    'patroller': [
        ('event', 'stage',
         (4, 1, 'add:b:4,4 add:c:5,4 face:b:c hold:b:trainmurdermystery/knife hit:b die:c camera:18 '
                'outline:a:ffffff'),
         (7, 3, 'hold:a:patroller_revolver inventory:patroller_revolver,trainmurdermystery/revolver,master_key_p'),
         (8, 4, 'right:patroller_revolver wait:20 '
                'hold:a:trainmurdermystery/revolver right:trainmurdermystery/revolver wait:24 '
                'hold:a:patroller_revolver'),
         (2, 5, 'door:2,2 walk:a:2,2:10 face:a:2,2 hold:a:master_key_p right:master_key_p open:2,2')),
    ],
    # ModPacketsReciever.PelicanEatC2SPacket（2.15 格内有视线最近存活玩家）、PelicanReleaseC2SPacket、PelicanManager：
    # 肚子里的玩家隐身蹲藏，死亡吐出全部；亡命时刻与票出分别吐出；透视被吞者橙色边框。
    'pelican': [
        ('skill', 'stage',
         (9, 5, 'add:b:3,3 add:c:4,4 face:a:b key'),
         (7, 4, 'hide:b outline:b:ffa500 face:a:c line:a:c:white:18'),
         (11, 6, 'pose:a:crouching key show:b at:b:3,3 pose:a:standing count:1:9')),
        ('bond', 'stage',
         (13, 9, 'add:b:4,3 add:c:5,4 hide:b hide:c line:a:b:blue:44 line:a:c:blue:44 line:b:c:blue:44'),
         (12, 7, 'add:d:4,3 face:d:a hold:d:trainmurdermystery/knife walk:d:3,3:12 hit:d die:a '
                'show:b show:c outline:b:ffa500'),
         (15, 11, 'add:e:4,3 hide:e timer:10 wait:24 show:e at:e:4,3 success:e')),
        ('event', 'stage',
         (16, 12, 'add:b:4,3 hide:b broadcast die:b')),
    ],
    # PendulumRole.toggleClock / mark / onMinuteHit：定钟 24s 无敌，受击禁锢 1s 并扣减回溯；定摆 4s 后摆回并禁锢 8s；
    # second_needle 只在摆回后 6s 的窗口内击杀 3.5 格内目标；钟锤让定钟时长永久 +5s。
    'pendulum': [
        ('skill', 'stage',
         (1, 1, 'add:b:4,3 face:b:a key timer:24 walk:a:5,3:16 walk:b:5,4:12 face:b:a '
                'hold:b:trainmurdermystery/knife hit:b alert:a wait:16 glide:a:2,3:10 timer:0'),
         (2, 2, 'add:c:4,3 face:a:c next wait:50 mark:c outline:c:ffffff walk:c:5,4:16 wait:16 '
                'glide:c:3,3:14 alert:c timer:8 outline:c:off'),
         (3, 3, 'face:a:c hold:a:second_needle right:second_needle wait:16 hit:a die:c timer:5'),
         (5, 4, 'hold:a:minute_needle right:minute_needle wait:16 throw:a:b:minute_needle alert:b '
                'hold:a:clock_hammer right:clock_hammer timer:29')),
    ],
    # ModRolesInitialEventRegister 的 RoleSkill.register(ModRoles.PHANTOM, phantom_invisibility, toggleable)：
    # 再按一次可提前解除隐形；隐身不隐藏手持物品且仍有碰撞箱，贴身照样会被挡住。
    # 隐身不隐藏手持物品且仍有碰撞箱，所以贴身后照样会挤撞。
    'phantom': [
        ('skill', 'stage',
         (2, 1, 'add:b:4,3 hold:a:trainmurdermystery/knife face:b:a key hide:a walk:a:3,4:16 '
                'glide:a:4,3:12 alert:b wait:16')),
    ],
    # PhantomSpiritRoleData.useSkill / showSkill / onHostKilled、InstinctAccess：悬浮 1.2 格、按跳跃升到 4 格后缓沉；
    # 与玩家不挤撞；技能停头顶 20 秒（宿主获速度 I，本人仍可用物品），再按让双方透视 10 格 2 秒；宿主隐身解除、宿主被击杀时替其死亡。
    'phantom_spirit': [
        ('movement', 'stage',
         # zh 4 悬浮 对 en 4；zh 5 升空/缓沉 对 en 5；zh 3 悦灵不挤撞 对 en 3；zh 8 语音 对 en 8
         (4, 4, 'glide:a:2,2.2,3:10'),
         (5, 5, 'glide:a:2,4.2,3:14 wait:20 glide:a:2,2.2,3:12'),
         (3, 3, 'add:b:4,3 face:a:b walk:a:4,3:14 wait:16 walk:a:5,3:14 walk:b:1,3:14'),
         (8, 8, 'add:c:1,4 add:d:6,4 face:a:d line:a:d:white:30 alert:d walk:a:2,4:16')),
        ('skill', 'stage',
         # zh 10 骑头 对 en 9（行号错位 -1）；zh 11 用物品+宿主加速 对 en 10；zh 13 透视 对 en 12；
         # zh 12 隐身宿主 对 en 11；zh 14 宿主的击杀由你代替死亡 对 en 13
         (10, 9, 'add:b:4,3 add:c:5,4 add:d:3,4 face:a:b key glide:a:4,2.2,3:10 timer:20'),
         (11, 10, 'ride:b:a:5,3:16 hold:a:minecraft/crossbow outline:b:ffffff wait:20 outline:b:off'),
         (13, 12, 'key zone:a:1 line:a:b:white:26 outline:c:ffffff wait:22 outline:c:off'),
         (12, 11, 'hide:b at:a:5,3 alert:a wait:20 show:b'),
         (14, 13, 'add:e:5,4 hold:e:trainmurdermystery/knife face:e:a walk:e:5,3:12 hit:e die:a '
                'outline:b:ffffff')),
    ],
    # NoellesRolesConfig（相框至多 2 个、致盲 3 秒、传送 3 秒冷却、每框 8 次）、PhotographerMixin（快门致盲面前玩家并显形隐身）、
    # PhotographerFrameEvents（右键含照片画框传送到拍摄地）、Exposure 相机/相纸/相框商店物品。
    'photographer': [
        ('tools', 'stage',
         # zh 5 装填相纸 对 en 5；zh 6 快门 对 en 6；zh 11 快门致盲+显形 对 en 2；zh 7 丢弃照片 对 en 7；zh 8 死亡掉落 对 en 8
         (5, 5, 'hold:a:exposure_polaroid/instant_camera inventory:exposure_polaroid/instant_camera,'
                'exposure_polaroid/instant_color_slide right:exposure_polaroid/instant_color_slide'),
         (6, 6, 'add:b:4,3 shiftRight:exposure_polaroid/instant_camera right:exposure_polaroid/instant_camera '
                'camera:16'),
         (11, 2, 'add:c:3,4 hide:c show:c outline:c:ffffff timer:3 alert:b wait:24 outline:c:off outline:b:off'),
         (7, 7, 'add:d:5,2 face:a:d throw:a:d:exposure/photograph hold:d:exposure/photograph'),
         (8, 8, 'add:e:4,3 face:e:a hold:e:trainmurdermystery/knife walk:e:3,3:12 hit:e die:a '
                'item:exposure/photograph:2,4')),
        ('control', 'stage',
         # zh 2 画框规则 对 en 3；zh 4 致盲 3 秒与传送冷却 对 en 4
         (2, 3, 'item:exposure/photograph_frame:4,3 face:a:4,3 hold:a:exposure/photograph '
                'right:exposure/photograph_frame wait:20 clear:item_1'),
         (4, 4, 'add:c:3,4 walk:c:4,3:14 right:exposure/photograph_frame wait:20 at:c:1,3 '
                'outline:c:ffffff timer:3 count:1:8 wait:20 outline:c:off')),
    ],
    # JetpackItem.tickJetpackEffect（潜行激活、60 点耐久、飞行员漂浮 4 级其余 1 级、影隼例外）、
    # PilotRoleData.removeJetpackAndElytra（技能键脱下喷气背包与鞘翅）。
    'pilot': [
        ('movement', 'stage',
         # zh 5 潜行起飞/耐久 对 en 4；zh 6 漂浮等级差 对 en 5
         (5, 4, 'hold:a:jetpack pose:a:crouching glide:a:4,3:12 glide:a:4,2.4,3:10 wait:16 '
                'glide:a:4,3:8 timer:60 pose:a:standing'),
         (6, 5, 'add:b:4,3 hold:b:jetpack pose:b:crouching glide:b:4,2.4,3:10 pose:b:standing')),
        ('tools', 'stage',
         # zh 8 技能键脱下 对 en 3；zh 2 与影隼绑定 对 en 1
         (8, 3, 'hold:a:jetpack key hold:a:- wait:16 hold:a:minecraft/elytra key hold:a:- success:a'),
         (2, 1, 'add:b:5,3 outline:b:ff0000 face:a:b wait:18 outline:b:off')),
    ],
    # ToxinItem（15 格、蓄力 0.25s、命中后 30 秒毒发）、CatalystItem（所有中毒者立即致死）、
    # PoisonGasTankItem（半径烟雾 60 秒）、ChlorineBombEntity（3 格中毒）、ToiletPoisonItem（马桶）。
    'poisoner': [
        ('tools', 'stage',
         # zh 9 毒针 对 en 3；zh 8 免毒+透视 对 en 2；zh 10 假药丸 对 en 8；zh 13 催化剂 对 en 4
         (9, 3, 'add:b:4,3 face:a:b hold:a:toxin right:toxin wait:16 line:a:b:white:24 timer:30 wait:20 die:b'),
         (8, 2, 'add:c:3,4 outline:c:00aa00 face:a:c line:a:c:white:18'),
         (10, 8, 'face:a:b throw:a:b:pill hold:b:pill wait:18 hold:b:- outline:b:00aa00'),
         (13, 4, 'hold:a:catalyst right:catalyst die:b')),
        ('trap', 'room',
         # zh 4 毒液试剂涂马桶 对 en 7；zh 5 毒气瓶 对 en 10；zh 6 毒气加速毒素 对 en 11；
         # zh 11 氯气弹 对 en 9；zh 14 毒药放餐盘 对 en 5；zh 15 蝎子放床 对 en 6
         (4, 7, 'add:b:4,3 hold:a:toilet_poison right:toilet_poison alert:4,3 walk:b:4,3:14 face:b:4,3 '
                'hit:b outline:b:00aa00 timer:60'),
         (5, 10, 'hold:a:poison_gas_tank throw:a:3,3:poison_gas_tank zone:3,3:1 timer:60 add:c:3,4 '
                'walk:c:3,3:20 outline:c:00aa00 wait:20'),
         (6, 11, 'add:d:5,4 walk:d:4,4:14 outline:d:00aa00 timer:8 wait:26 timer:30 wait:24 die:d'),
         (11, 9, 'add:e:5,2 hold:a:chlorine_bomb throw:a:5,2:chlorine_bomb zone:5,2:1 '
                'sound:block.fire.extinguish fx:sneeze:5,2 outline:e:00aa00'),
         (14, 5, 'block:chef_food_tray:3,2 hold:a:trainmurdermystery/poison_vial '
                'right:trainmurdermystery/poison_vial add:f:4,2 walk:f:3,2:14 hit:f outline:f:00aa00'),
         (15, 6, 'block:minecraft/white_bed:5,3 hold:a:trainmurdermystery/scorpion '
                'right:trainmurdermystery/scorpion add:g:5,4 face:g:5,3 hit:g outline:g:00aa00')),
    ],
    # ModMeetingRoleEvents：MeetingVoteOutEvent 直接取消政客出局；开局按存活 >24 设票权 3 否则 2；
    # MeetingVoteEndEvent 里得票 ≥ 存活人数/4 时补发一把左轮；ModMeetingRoles 限定只在会议投票地图刷新。
    'politician': [
        ('event', 'stage',
         (2, 1, 'wait:18 add:b:4,3 add:c:5,4 face:a:b'),
         (3, 2, 'count:2:3 wait:20 success:a'),
         (4, 3, 'line:a:b:green:26 line:a:c:green:26 wait:20'),
         (5, 4, 'hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver success:a')),
    ],
    # PoolerRoleData（四个技能 next 循环；tide 切激流/忠诚 III，splash/bubble 粒子；moon 拉人 30 秒；aquarium 水缸内击杀不进冷却；
    # praise 给全体杀手海豚恩惠+水下呼吸 20 秒；psycho 击杀冷却 5 秒）、moon_blessing 右键 15 秒。
    'pooler': [
        ('skill', 'stage',
         (5, 3, 'hold:a:moon_blessing right:moon_blessing hold:a:minecraft/trident '
                'inventory:minecraft/trident,moon_blessing sound:block.amethyst_block.chime '
                'fx:end_rod:a glide:a:4,3:12 timer:15'),
         (7, 5, 'next key fx:splash:a fx:bubble:a sound:item.trident.riptide_3 key fx:bubble:a')),
        ('control', 'stage',
         (6, 4, 'next wait:40 add:b:4,3 add:c:5,4'),
         (8, 6, 'key fx:end_rod:a sound:block.conduit.activate zone:a:2 glide:b:3,1.6,3:14 '
                'glide:c:3,1.6,4:14 alert:b alert:c timer:30 wait:20 glide:b:4,3:12 glide:c:5,4:12'),
         (9, 7, 'next key fx:splash:a fx:bubble:a sound:block.conduit.activate zone:a:1 '
                'line:a:b:blue:30 line:a:c:blue:30 outline:b:4477ff outline:c:4477ff wait:20 '
                'hold:a:minecraft/trident hit:a die:b outline:b:off'),
         (10, 8, 'next key fx:end_rod:a fx:end_rod:b sound:block.conduit.activate outline:b:44ff88 '
                 'timer:20 wait:20 outline:b:off'),
         (11, 9, 'next key hold:a:minecraft/trident timer:5 hit:a die:c')),
    ],
    # BlankCartridgeItem.interactLivingEntity（目标手上枪进 30 秒冷却、ITEM_BREAK 音效）、
    # SmokeGrenadeItem/SmokeGrenadeEntity（烟雾失明、砸中清空心情）、捣蛋鬼商店（撬锁器、关灯与杀手同效）。
    'prankster': [
        ('tools', 'stage',
         (2, 2, 'money:50 timer:10 wait:20 money:50'),
         (4, 3, 'add:b:4,3 hold:b:trainmurdermystery/revolver face:a:b hold:a:blank_cartridge '
                'right:blank_cartridge alert:b sound:entity.item.break wait:20'),
         (6, 4, 'hold:a:smoke_grenade face:a:3,3 right:smoke_grenade throw:a:3,3:smoke_grenade '
                'fog:555555 add:c:4,3 walk:c:3,3:16 alert:c mood:80:55 wait:18 fog:ffffff'),
         (7, 5, 'door:2,2 face:a:2,2 hold:a:trainmurdermystery/lockpick right:trainmurdermystery/lockpick '
                'open:2,2'),
         (8, 6, 'fog:111111 zone:a:2 wait:20 fog:eeeeee')),
    ],
    # PriestHeavenManager.tryTransform / transform（只剩持「神的使命」钟表匠+一名平民）、applyMobility、beginChant（25 秒）、
    # PriestLyrics（15 句台词，介绍写十四句）、咏诵期间无人击杀则时间加速到游戏时间归零。
    'priest': [
        ('form', 'stage',
         (2, 1, 'add:b:4,3 outline:a:ffffff panel:clockmaker'),
         (3, 2, 'face:a:b wait:20 panel:priest outline:a:off timer:5'),
         (5, 3, 'door:3,3 walk:a:4,3:14 glide:a:5,3:8 glide:a:6,3:6')),
        ('chant', 'stage',
         (6, 4, 'broadcast timer:25 wait:30'),
         (7, 5, 'timer:30 wait:10 timer:15 wait:10 add:b:4,3 hold:b:trainmurdermystery/knife '
                'face:b:a walk:b:3,3:12 hit:b die:a timer:0')),
    ],
    # ProgrammerRole：终端右键开界面，TERMINAL_COOLDOWN_SECONDS=120（输错 10 秒），/help 仅程序员可见，
    # 空手右键可拆下被铐玩家的手铐（终端本身商店可买，其它人捡到也能用）。
    'programmer': [
        ('tools', 'stage',
         # zh 4 开终端 对 en 3；zh 5 指令生成物品 对 en 4；zh 6 送房间/杀自己 对 en 5；zh 8 冷却 对 en 7
         (4, 3, 'hold:a:terminal inventory:terminal right:terminal wait:20'),
         (5, 4, 'right:terminal wait:20 inventory:trainmurdermystery/revolver,trainmurdermystery/knife,handcuffs'),
         (6, 5, 'at:a:4,3 right:terminal wait:16 at:a:2,3 right:terminal alert:a wait:12 die:a success:a'),
         (8, 7, 'timer:120 wait:24')),
        ('support', 'stage',
         # zh 7 /help 只给程序员 对 en 6；zh 9 空手拆手铐 对 en 8
         (7, 6, 'add:b:4,3 hold:a:terminal right:terminal wait:16 hold:b:terminal right:terminal alert:b'),
         (9, 8, 'add:c:4,3 pose:c:crouching face:a:c hold:a:- right wait:20 success:c pose:c:standing '
                'hold:a:handcuffs')),
    ],
    # PsychologistRoleData（心情≥70、目标 5 格内、位移 <0.1 才算静止、10 秒后回满并治愈一条随机负面修饰符；
    # 光环 4 格 5 秒）、薄荷糖回 35% 心情、维生素右键随机 6 种增益且可丢弃键丢出。
    'psychologist': [
        ('skill', 'stage',
         (1, 1, 'add:b:4,3 add:c:5,4 face:a:b key wait:40 walk:c:4,4:14 alert:c mood:40:100 '
                'outline:b:ffffff wait:20 outline:b:off'),
         ('2+3', 2, 'add:b:4,3 face:a:b key wait:40 outline:b:ff88ff wait:20 outline:b:off success:b')),
        ('support', 'stage',
         # zh 8 薄荷糖 对 en 5；zh 9 维生素右键 对 en 6；zh 16 维生素可丢出 对 en 13；zh 5 光环 对 en 3
         (8, 5, 'hold:a:mint_candies inventory:mint_candies,alchemist_buff_potion mood:45:80 '
                'right:mint_candies'),
         (9, 6, 'add:b:4,3 face:a:b hold:a:alchemist_buff_potion right:alchemist_buff_potion '
                'outline:b:88ff88 wait:20 outline:b:off success:b'),
         (16, 13, 'add:c:5,4 face:a:c throw:a:c:alchemist_buff_potion hold:c:alchemist_buff_potion'),
         (5, 3, 'add:d:4,3 zone:a:1 outline:d:88ff88 timer:5 wait:20 outline:d:off')),
    ],
    # PumpkinSpiritHandler（AttackEntityCallback 3 格戴 15 秒南瓜头、角色技能变蝙蝠 15 秒冷却 30 秒、
    # 每 64 个南瓜换 1 枚硬币、10 个给糖果袋、8 格内他人完成任务或最终死亡给 1 个、敲门 50% 复活并给敲门者戴头、
    # 存活亡命徒立即压制致死不复活）、PumpkinSpiritRole 只卖糖果。
    'pumpkin_spirit': [
        ('skill', 'stage',
         (8, 7, 'key size:a:0.2 pose:a:swimming glide:a:4,2.4,3:14 glide:a:3,2.8,3:10 wait:20 '
                'pose:a:standing size:a:1 timer:30'),
         (7, 6, 'add:b:4,3 face:a:b hit:a outline:b:ff8800 timer:15 wait:22 outline:b:off')),
        ('task', 'stage',
         # zh 16 缩小 80% 且无法击杀 对 en 1；zh 12 任务 60 金币 对 en 5；zh 13 8 格内收益 对 en 5
         (16, 1, 'add:b:4,3 size:a:0.2 glide:a:4,3:12 hold:a:trainmurdermystery/knife hit:a alert:b'),
         (12, 5, 'add:b:4,3 success:b money:60 count:1:64'),
         (13, 5, 'add:c:5,4 hold:c:trainmurdermystery/knife face:c:b walk:c:4,4:12 hit:c die:b count:2:64')),
        ('rescue', 'stage',
         # zh 9 死后敲门 50% 复活并戴头 对 en 8；zh 22 亡命徒压制 对 en 9；zh 11 糖果袋 对 en 4；zh 17 兑换硬币 对 en 1
         (9, 8, 'die:a add:b:4,3 walk:b:1,3:16 face:b:3,3 hit:b revive:a at:a:1,4 outline:b:ff8800 '
                'wait:20 outline:b:off'),
         (22, 9, 'add:c:5,4 outline:c:ff0000 alert:c die:a timer:20 wait:26'),
         (11, 4, 'count:10:10 success:a'),
         (17, 1, 'count:64:64 inventory:halloween_pumpkin,halloween_pumpkin_coin')),
    ],
    # PuppeteerPlayerComponent.collectCorpse / usePuppetAbility / stopPuppet：一阶段右键回收尸体（每次消失），
    # 攒够 总人数/6 转杀手阵营（COLLECT_COOLDOWN 3s）；二阶段不能回收，技能放出本体留原地并由假人随机杀手职业操控（80 秒回本体）；
    # 傀儡死回本体、本体死则傀儡清除并不再回来；独立物品栏、制造有冷却。
    'puppeteer': [
        ('form', 'stage',
         (5, 5, 'add:b:4,3 add:c:5,4 die:b die:c face:a:b right hit:a remove:b'),
         (7, 6, 'right hit:a count:1:2 wait:16 right hit:a count:2:2 remove:c panel:killer outline:a:ff3333'),
         (11, 11, 'add:d:4,3 face:a:d panel:killer alert:d')),
        ('control', 'stage',
         (10, 10, 'key mob:noellesroles/puppeteer_body:4,3 at:a:4,3 timer:80'),
         (14, 14, 'outline:a:ff3333 panel:killer'),
         (12, 12, 'add:c:5,4 hold:c:trainmurdermystery/knife face:c:a walk:c:3,3:12 hit:c die:a wait:20 '
                  'revive:a at:a:2,3 panel:puppeteer outline:a:off'),
         (13, 13, 'add:d:5,2 hold:d:trainmurdermystery/knife face:d:a walk:d:3,3:12 hit:d die:a alert:a '
                  'clear:mob_1'),
         (15, 15, 'timer:80 wait:30 timer:0'),
         (16, 16, 'panel:puppeteer'),
         (17, 17, 'hold:a:minecraft/trident inventory:minecraft/trident'),
         (18, 18, 'key alert:a wait:18')),
    ],
    # PurpleMonsterRole（开局人数 >18、非无限心情且心情 <40% 每 20 秒 5% 触发；OBSERVE 6 秒控制并锁视角且无敌；
    # QUESTION 5 秒选复仇对象同化致死；SELECT 15 秒后目标被同化；同化者 3 层护盾、8 格对视 5 秒同化致死、紫色尸体；
    # 同化 开局人数/15 向下取整 后依附获胜）。
    'purple_monster': [
        ('trigger', 'stage',
         # zh 4 心情 <40% 每 20 秒 5% 对 en 5；zh 3 特殊事件转变 对 en 3；zh 2 仅实验室地图 对 en 2
         (2, 2, 'fog:412a5e wait:16'),
         (4, 5, 'add:b:4,3 mood:80:35 timer:20 wait:30'),
         (3, 3, 'panel:purple_monster camera:18')),
        ('form', 'stage',
         # zh 9 一阶段伪装与 6 秒对视 对 en 8；zh 11 二阶段询问与同化致死 对 en 9；zh 12 三阶段同化 对 en 10；
         # zh 13 护盾与 8 格对视 5 秒 对 en 11；zh 14 紫色尸体 对 en 13；zh 6 达成同化数 对 en 12
         (9, 8, 'add:b:4,3 add:c:5,4 skin:a:b face:c:a timer:6 wait:24 glide:c:4,4:12 alert:c '
                'outline:c:6666ff wait:20'),
         (11, 9, 'add:d:5,2 face:c:d camera:16 die:d outline:d:800080'),
         (12, 10, 'panel:purple_monster outline:c:800080'),
         (13, 11, 'add:e:4,2 shield:0:3 shield:0:3 face:e:c face:c:e timer:5 wait:24 die:e'),
         (14, 13, 'outline:e:800080'),
         (6, 12, 'panel:purple_monster success:a')),
    ],

    # ==================== 原 part14_05.py ====================
    # RabbitWansuiRole.registerEvents（rabbit_wansui/target、self）、onDeath、tickLockGlow：
    # 目标技能花 25 金币且不可再选兔兔/同类；自己可随时变兔兔；本体死亡后全场兔兔恢复原状。
    'rabbit_wansui': [
        ('skill', 'stage',
         # 花 25 金币把瞄准的玩家变为兔兔，目标 5 秒无法行动、30 秒无法说话；全部变成兔兔即胜利。
         (11, 2, 'at:a:2,3 add:b:4,3 add:c:5,3 face:a:b key money:-25 outline:b:ffb347 size:b:0.6 timer:5 wait:12 alert:b'),
         (9, 4, 'pose:b:crouching alert:b timer:30 wait:24 pose:b:standing'),
         (3, 3, 'face:a:c key money:-25 outline:c:ffb347 size:c:0.6 count:2:2 wait:20 outline:a:ffb347 outline:b:ffff00 outline:c:ffff00 success:a'),
         # 对已经是兔兔的目标再按技能键会被 displayNoTargetMessage 拒绝。
         (11, 2, 'face:a:b key alert:a wait:16')),
        ('form', 'stage',
         # 技能切换键选 rabbit_wansui/self，2 秒冷却把自己变成兔兔；锁局时兔兔万岁和兔兔一起发光。
         (5, 6, 'at:a:2,3 add:b:4,3 face:a:b next wait:16 key size:a:0.6 outline:a:ffb347'),
         (6, 7, 'key money:-25 outline:b:ffb347 size:b:0.6 outline:a:ffff00 outline:b:ffff00 wait:16')),
        ('survival', 'stage',
         # 先变出一个兔兔，再由第三人击杀兔兔万岁：onDeath 把所有兔兔恢复原状。
         (11, 2, 'at:a:2,3 add:b:4,3 add:c:5,3 face:a:b key money:-25 outline:b:ffb347 size:b:0.6'),
         (8, 5, 'hold:c:trainmurdermystery/knife walk:c:3,3:12 face:c:a hit:c die:a size:b:1 outline:b:off success:c')),
    ],
    # RavenRoleData.serverTick / observeNearbyMood / addChargeProgress / useAbility / onTargetKilled /
    # returnFromHunt / endHunt、onBodyDeath、onLastStand：傀儡本体留在原地，狩猎态有刀与开锁器。
    'raven': [
        ('skill', 'stage',
         # 非狩猎期间本能透视只覆盖 10 格；附近 8 格恢复心情、完成任务都积累充能。
         (3, 2, 'at:a:1,3 add:b:3,3 add:c:4,3 face:a:b instinct outline:b:808080 outline:c:808080'),
         (7, 3, 'walk:b:4,3:12 mood:60:80 wait:16')),
        ('combat', 'stage',
         # 按技能键消耗充能，留下可被击杀的 puppet body，获得刀/开锁器、黑色伪装与全场透视。
         (9, 4, 'at:a:1,3 add:b:5,3 add:c:4,3 add:d:3,2 face:a:b mob:noellesroles/puppeteer_body:1,3 key outline:a:222222 hold:a:trainmurdermystery/knife inventory:trainmurdermystery/knife,trainmurdermystery/lockpick timer:120'),
         (12, 7, 'walk:a:4,3:14 outline:b:ff3344 face:a:b'),
         # 误杀非目标职业：目标不会死，猎杀立即结束并返回本体，清刀与开锁器；随后本体被杀则渡鸦立刻死亡。
         (13, 8, 'face:a:c hit:a line:a:c:red:20 alert:c hold:a:- at:a:1,3 clear:mob_1'),
         (14, 9, 'wait:16 timer:60'),
         (16, 10, 'mob:noellesroles/puppeteer_body:1,3 key outline:a:222222'),
         (16, 10, 'add:d:4,2 hold:d:trainmurdermystery/knife walk:d:2,3:12 face:d:1,3 hit:d die:a clear:mob_2 sound:entity.breeze.death')),
        ('event', 'stage',
         # 击杀正确目标加充能并胜利计数；狩猎中可主动返回；亡命时刻强制回本体并退还一次充能。
         (5, 11, 'at:a:1,3 add:b:5,3 add:c:4,3 face:a:b mob:noellesroles/puppeteer_body:1,3 key hold:a:trainmurdermystery/knife outline:a:222222 count:1:2 timer:120'),
         (8, 3, 'face:a:b hit:a line:a:b:red:24 die:b count:3:5 sound:entity.breeze.death'),
         (10, 5, 'key at:a:1,3 clear:mob_1 hold:a:- timer:21 wait:16'),
         (11, 6, 'mob:noellesroles/puppeteer_body:1,3 key outline:a:222222 wait:16 at:a:1,3 clear:mob_2 hold:a:- count:4:5')),
    ],
    # ReasonerRoleData.serverTick / giveCompass / submitAnswer（35*20 罗盘冷却）、checkWin、KILLER_QUESTION_TICKS：
    # 开局 2 分钟发罗盘；答错也进冷却且不记已答；五题全对独立胜利。
    'reasoner': [
        ('skill', 'stage',
         # 两分钟后拿到罗盘；右键打开五题界面，答错不记进度但同样触发 35 秒冷却，全对即可胜利。
         (6, 3, 'at:a:2,3 timer:120 wait:16 timer:0 hold:a:reasoner_compass inventory:reasoner_compass'),
         (8, 4, 'add:b:5,3 add:c:4,4 face:a:b right:reasoner_compass wait:60 mark:b count:1:5'),
         (9, 5, 'wait:24 alert:a timer:35 count:1:5'),
         (9, 5, 'wait:24 right:reasoner_compass count:4:5'),
         (3, 5, 'wait:20 right:reasoner_compass count:5:5 success:a'),
         (13, 7, 'wait:20 timer:180 wait:20 timer:0')),
        ('vision', 'stage',
         # 杀手透视只给夜视、看不到玩家轮廓；本能同样穿不透任何玩家。
         (5, 2, 'at:a:2,3 add:b:5,3 add:c:4,4 face:a:b outline:b:112233 outline:c:112233 wait:16 outline:b:off outline:c:off'),
         (10, 6, 'face:a:c wait:16')),
    ],
    # RecorderRoleData.addGuess / checkWinCondition（MAX_WRONG_GUESSES=8 → recorder_mistake 击杀）、
    # ModPacketsReciever 的 RecorderC2SPacket、RoleInstinctRegister 20 格透视、WrittenNoteItem 隐形笔记。
    'recorder': [
        ('vision', 'stage',
         # 记录员透视限 20 格；记录笔记对他人不可见，只用于猜测身份。
         (3, 3, 'at:a:2,3 add:b:5,3 add:c:4,4 face:a:b outline:b:808080 outline:c:808080'),
         (5, 5, 'hold:a:written_note inventory:written_note,minecraft/candle wait:16')),
        ('tools', 'stage',
         # 打开记录笔记猜身份：猜对累计进度；猜错累计错误次数，达到 8 次由 GameUtils.killPlayer 处死自己。
         (4, 4, 'at:a:2,3 add:b:5,3 face:a:b hold:a:written_note right:written_note wait:60 mark:b count:1:5 success:b'),
         (9, 7, 'right:written_note wait:60 count:2:5 success:b wait:20 right:written_note wait:60 count:5:5 success:a'),
         (7, 8, 'face:a:3,4 add:c:4,4 right:written_note wait:60 alert:a wait:24 right:written_note wait:60 alert:a wait:24 right:written_note wait:60 alert:a die:a')),
    ],
    # THUtsuhoRole.skillHandler（半径 4、最多 6 人、排除同类、自己与命中者发光 15s）、
    # serverTick（饮水/淋浴头解除或到时以 RADIATION 击杀）、playerDrink / onDrink。
    'reiuji_utsuho': [
        ('skill', 'stage',
         # 五格外的目标不在半径 4 内；命中者 15 秒内喝水或被淋浴头冲掉高亮，否则辐射致死。
         (1, 1, 'at:a:0,3 add:b:1,3 add:c:2,3 add:e:5,3 face:a:5,3 key outline:a:ff9a00 outline:b:ff9a00 outline:c:ff9a00 timer:15 sound:noellesroles/noellesroles.c4_beep'),
         (1, 1, 'hold:b:a_bottle_of_water right:a_bottle_of_water hold:b:- outline:b:off success:b'),
         (1, 1, 'timer:0 outline:c:off die:c outline:e:off')),
        ('combat', 'stage',
         # 同一技能：命中的目标若不补水，15 秒后死亡；技能冷却 120 秒。
         (1, 1, 'at:a:0,3 add:b:1,3 add:e:5,3 face:a:b key outline:a:ff9a00 outline:b:ff9a00 outline:e:off timer:15 wait:16 timer:0 outline:b:off die:b timer:120')),
    ],
    # THRemiliaRole.rightClickEntity（随机改尸体死因/职业信息）、TouhouHandlers OnPlayerDeathWithKiller.FINAL_EVENT
    # （击杀转成 REMILIA_BLOOD_SERVANT 并在 30×20 tick 后复活）、THRemiliaRole.COOLDOWN_TICKS=120s。
    'remilia': [
        ('investigation', 'stage',
         # 主动：对普通尸体右键可随机改写其死因与职业信息。
         (2, 1, 'at:a:1,3 add:b:4,3 die:b face:a:b right wait:16 mark:b outline:b:edc461')),
        ('combat', 'stage',
         # 杀死玩家后目标变成大小姐的仆从：尸体 30 秒后原地复活为血仆，技能进入 120 秒冷却。
         (4, 2, 'at:a:1,3 add:b:5,3 hold:a:trainmurdermystery/knife face:a:b left:trainmurdermystery/knife hit:a line:a:b:red:20 die:b timer:120'),
         (5, 3, 'wait:20 revive:b panel:remilia_blood_servant outline:b:edc461 timer:180')),
    ],
    # THRemiliaServantRole.canIncreaseSurvivingKillers / getShopEntries、RemiliaBloodServantRoleData.serverTick /
    # envCheck（水/雨缓慢+USED_BANED；强光缓慢）、TouhouHandlers AllowPlayerDeathWithKiller（不能杀蕾米莉亚）。
    'remilia_blood_servant': [
        ('skill', 'stage',
         # 仆从的杀手透视只分得出吸血鬼大小姐与其他人。
         (5, 4, 'at:a:2,3 add:b:3,3 add:c:4,3 face:a:b instinct outline:b:ff3355 outline:c:808080 wait:16')),
        ('survival', 'water',
         # 水/雨中行动缓慢且无法使用武器与道具；灯火或阳光过亮也会异常缓慢；存活时视为杀手存活。
         (7, 5, 'at:a:2,2 add:b:4,4 pose:a:swimming walk:a:3,3:20 alert:a'),
         (8, 6, 'pose:a:standing outline:a:ffffcc walk:a:2,2:24 alert:a'),
         (10, 8, 'panel:remilia_blood_servant count:1:1 wait:16')),
        ('combat', 'stage',
         # 由大小姐击杀转化而来；仆从不能杀死吸血鬼大小姐（AllowPlayerDeathWithKiller 返回 false）。
         (3, 2, 'at:a:2,3 add:b:4,3 die:a panel:remilia_blood_servant face:b:a hit:b revive:a outline:a:edc461'),
         (4, 3, 'add:b:4,3 panel:remilia hold:a:trainmurdermystery/knife face:a:b hit:a alert:b wait:16')),
    ],
    # RopeItem.use / findTargetedPlayerInView / pullPlayer（12 格瞄准、3s 冷却、成功 5s 冷却+耗 1 耐久、
    # 2 耐久、目标 10s 免疫）、BodyBagItem.interactLivingEntity（清除尸体并消耗道具）。
    'rescuer': [
        ('tools', 'stage',
         # 绳索有 2 点耐久：拉人成功耗 1 点、5 秒冷却；空放 3 秒冷却；耐久耗尽拒绝使用。
         (2, 2, 'at:a:2,3 add:b:6,3 add:c:4,4 face:a:b hold:a:rope inventory:rope right:rope line:a:b:white:20 wait:12 glide:b:3.4,3:10 sound:entity.fishing_bobber.retrieve success:b timer:5 count:1:2'),
         (2, 2, 'face:a:c hold:a:rope right:rope wait:12 glide:c:3,4:10 hold:a:rope count:2:2 success:c'),
         (2, 2, 'face:a:1,3 hold:a:rope right:rope alert:a timer:3 wait:60 right:rope alert:a')),
        ('rescue', 'stage',
         # 裹尸袋：对玩家尸体使用可将其清除，道具消耗 1 个。
         (3, 3, 'at:a:3,3 add:b:4,3 die:b face:a:b hold:a:trainmurdermystery/body_bag right:trainmurdermystery/body_bag wait:16 sound:item.bundle.insert remove:b hold:a:- success:b')),
    ],
    # ReturnTravelerRoleData.toggleMode / useOldFerry / useLastTrain / startLastTrainBackworld / snapshotTargets：
    # 旧日渡口只锁 4 格内最近 2 人并 10s 里世界、结束后自身隐匿 15s；末班车库内全部 12 格目标 30s 后转平民。
    'return_traveler': [
        ('skill', 'stage',
         # 两技能可切换；旧日渡口 2 秒前摇后把自己和最近 2 人拉入里世界 10 秒，结束后自身隐匿 15 秒。
         (1, 1, 'at:a:1,3 add:b:2,3 add:c:3,3 add:d:6,2 face:a:b next next wait:16'),
         (4, 2, 'key wait:8 sound:block.portal.trigger fx:reverse_portal:a fx:reverse_portal:b fx:reverse_portal:c timer:10 wait:16'),
         (7, 4, 'outline:b:9f87ff outline:c:9f87ff outline:d:off wait:16'),
         (4, 2, 'timer:0 sound:entity.generic.explode hide:a timer:15 wait:20 show:a timer:80')),
        ('form', 'stage',
         # 末班车一局限一次：12 格内除自己外全部拉入里世界 30 秒，随后自己变成平民；再按无效。
         (1, 1, 'at:a:2,3 add:b:4,3 add:c:5,3 add:d:6,2 face:a:b next wait:16'),
         (6, 3, 'key wait:12 sound:block.portal.trigger fx:reverse_portal:b fx:reverse_portal:c fx:reverse_portal:d timer:30 wait:16'),
         (6, 3, 'timer:0 sound:entity.generic.explode fx:reverse_portal:b fx:reverse_portal:c fx:reverse_portal:d panel:civilian wait:16'),
         (6, 3, 'next key alert:a wait:16')),
        ('event', 'stage',
         # 旧日渡口 4 格内没有合法目标时直接失败、不进冷却。
         (1, 1, 'at:a:1,3 add:d:6,2 face:a:d key alert:a wait:16')),
    ],
    # RiftWalkerRoleData.useSkill / serverTick / enterRift / cancelWindup：125 金币、2 秒前摇，
    # 前摇被杀不生效并退费；进入裂隙 15 秒获隔离、隐身、无敌、速度 10，冷却 90 秒。
    'rift_walker': [
        ('skill', 'stage',
         # 2 秒前摇后进入裂隙：隐身、无敌、速度 10，持续 15 秒；前摇期间被杀死则技能不生效。
         (2, 1, 'at:a:1,3 key money:-125 timer:2 wait:8 sound:block.portal.trigger'),
         (3, 2, 'hide:a glide:a:4,3:14 timer:15 wait:16 sound:entity.enderman.teleport'),
         (2, 1, 'show:a at:a:1,3 money:-125 wait:4 add:b:4,3 hold:b:trainmurdermystery/knife face:b:a walk:b:3,3:10 hit:b die:a alert:a')),
        ('movement', 'stage',
         # 裂隙中的高速移动与冷却 90 秒：隐身状态下快速转移。
         (3, 2, 'at:a:1,3 hide:a glide:a:5,3:10 glide:a:2,4:12 timer:15 wait:16 show:a timer:90')),
    ],
    # RouletteDevilRole.register（seed/manifest/duel）、plant / tick / declareVictory、RouletteDevilRules、
    # RouletteDevilSessions.settle / applyLoserDisability：常态无敌、低心情或成熟种子可挑战、败局扣免死。
    'roulette_devil': [
        ('skill', 'stage',
         # 技能一恶魔种子：8 格内可见玩家种下，30 秒成熟时双方收到提示；已有种子再按失败。
         (12, 8, 'at:a:2,3 add:b:4,3 face:a:b key fx:wathe/black_smoke:a timer:30 wait:16'),
         (12, 8, 'wait:16 alert:b sound:entity.wither.spawn outline:b:aa66ff'),
         (12, 8, 'face:a:b key alert:a wait:16'),
         # 技能二欲望显现：20 秒内所有玩家看见你，面向你且视线无遮挡的玩家每秒掉 2.5% 心情上限。
         (14, 11, 'next wait:16 key fx:wathe/black_smoke:a timer:20 wait:16'),
         (14, 11, 'add:c:5,3 face:c:a mood:100:50 outline:b:aa66ff wait:16')),
        ('control', 'stage',
         # 技能三：背包点低心情/成熟种子头像拉入黑室对局；每步 17 秒超时朝自己开枪；
         # 败局先扣免死次数并返回列车，耗尽后再输才真正死亡；败者获 3 分钟残疾症状。
         (16, 14, 'at:a:2,3 add:b:4,3 face:a:b select wait:24 fog:140c1c pose:a:crouching pose:b:crouching fx:wathe/black_smoke:a fx:wathe/black_smoke:b timer:17'),
         (20, 17, 'wait:16 timer:0 alert:a wait:16'),
         (23, 17, 'fog:ffffff pose:b:standing outline:b:ffaa00 timer:180 wait:16'),
         (22, 17, 'at:a:2,3 outline:a:off wait:16'),
         (22, 17, 'at:a:2,3 wait:16 die:a')),
        ('vision', 'stage',
         # 本能透视把所有玩家画成同一蓝轮廓，只有低心情可挑战；平时是黑烟；不能捡地面物品。
         (6, 2, 'at:a:2,3 add:b:4,3 add:c:5,3 face:a:b outline:b:2f6bff outline:c:2f6bff mood:100:20 wait:16'),
         (7, 2, 'fx:wathe/black_smoke:a outline:a:222222 wait:16'),
         (8, 2, 'item:trainmurdermystery/knife:3,3 walk:a:3,3:12 alert:a clear:item_1 outline:c:off wait:16')),
    ],
    # THYuyukoRole.registerEvents（yuyuko/eat_body 15s 冷却、yuyuko/eat_player 90s 冷却）、
    # THYuyukoRoleData.tryEat / resolvePendingEat / endEat / calcWinnerCount：挂机需满 10 秒，被挡下会退还冷却。
    'saigyouji_yuyuko': [
        ('skill', 'stage',
         # 吞噬尸体与挂机 10 秒以上的玩家；未挂机的玩家失败；累计吞噬数量达标即独立胜利。
         (5, 2, 'at:a:2,3 add:b:4,3 die:b face:a:b key wait:16 remove:b sound:entity.player.burp count:1:3'),
         (5, 2, 'add:c:5,3 face:a:c wait:20 key wait:16 vanish:c sound:entity.player.burp count:2:3'),
         (5, 2, 'add:d:3,2 face:a:d key alert:a wait:16'),
         (3, 3, 'count:3:3 success:a')),
        ('vision', 'stage',
         # 吃掉食物或饮用饮料后获得 5 秒透视，普通状态没有透视。
         (6, 4, 'at:a:2,3 add:b:5,3 face:a:b hold:a:minecraft/bread right:minecraft/bread hold:a:- inventory:minecraft/bread outline:b:808080 timer:5 wait:16 outline:b:off'),
         (6, 4, 'hold:a:a_bottle_of_water right:a_bottle_of_water hold:a:- outline:b:808080 timer:5 wait:16 outline:b:off')),
    ],
    # SaltedFishRoleData.useSkill（ACTIVE_TICKS=80s、COOLDOWN_TICKS=40s、SIDE_INTERVAL=20s 翻身、FLIP_TICKS=20）、
    # spawnFakeBody / discardFakeBody（SaltedFishBodyEntity 假尸体）、applyRestraints、startFlip/finishActive 音效。
    'salted_fish': [
        ('skill', 'stage',
         # 按技能键面朝太阳躺下：生成假尸体、期间不能移动/使用物品/开背包；每 20 秒翻身，最多 80 秒。
         (2, 1, 'at:a:2,3 add:b:5,3 face:a:b key pose:a:sleeping mob:noellesroles/salted_fish_body:2,3 sound:block.wool.place timer:80 wait:16 alert:a'),
         (3, 2, 'spin:a:20 wait:12 sound:block.slime_block.step spin:a:20 wait:12 sound:block.slime_block.step spin:a:20 wait:12 sound:block.slime_block.step spin:a:20 wait:12 sound:block.slime_block.step'),
         (4, 3, 'wait:16 pose:a:standing clear:mob_1 sound:block.wool.break timer:40')),
        ('movement', 'stage',
         # 躺着时再按技能键会提前站起并立刻开始 40 秒冷却，假尸体同时消失。
         (2, 1, 'at:a:2,3 add:b:5,3 face:a:b key pose:a:sleeping mob:noellesroles/salted_fish_body:2,3 wait:16 key pose:a:standing clear:mob_1 timer:40 sound:block.wool.break')),
    ],
    # ScoutRole.startClimb/tickClimb/climbDrain（向上 1.3、左右 1.0、悬挂/下降 0.5）、GRAB_SOUND/RELEASE_SOUND、
    # registerPoseSkills / setPose（站立 / 匍匐）、ClimbPoseRoleData（STANDING / SWIMMING）。
    'scout': [
        ('movement', 'stage',
         # 空手右键紧贴的墙开始攀爬；向上消耗最多体力；手上拿物品会自动松手。
         (5, 5, 'at:a:2,3 block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 block:minecraft/stone_bricks:3,3,3 face:a:3,3 right sound:item.armor.equip_generic'),
         (7, 6, 'pose:a:swimming glide:a:3,2,3:10 glide:a:3,3,3:12'),
         (8, 7, 'hold:a:trainmurdermystery/knife pose:a:standing glide:a:3,3:10 sound:entity.player.small_fall hold:a:-')),
        ('form', 'stage',
         # 体力为平民 2 倍；技能可切换站立 / 匍匐姿态（匍匐对应 SWIMMING）。
         (4, 4, 'at:a:2,3 block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 face:a:3,3 right glide:a:3,2,3:10 pose:a:swimming'),
         (10, 8, 'pose:a:swimming wait:16 pose:a:standing glide:a:3,3:10')),
    ],
    # ScoutCaptainRole.STAMINA_MULTIPLIER=3、onEat（恢复 50 体力）、ScoutCaptainEatMixin、ScoutRole 攀爬与姿态、
    # RoleInitialItems/TaskWeaponRewards 两任务保底左轮：与童子军共用攀爬系统。
    'scout_captain': [
        ('movement', 'stage',
         # 体力上限为平民 3 倍；攀爬方式与童子军相同；吃一份食物额外恢复 50 体力；技能切站立/匍匐。
         (3, 3, 'at:a:2,3 block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 face:a:3,3 right sound:item.armor.equip_generic glide:a:3,2,3:10'),
         (4, 4, 'glide:a:3,3,3:10 hold:a:minecraft/bread pose:a:standing glide:a:3,3:10 sound:entity.player.small_fall hold:a:-'),
         (5, 5, 'hold:a:minecraft/bread right:minecraft/bread hold:a:- wait:16'),
         (8, 7, 'pose:a:swimming wait:16 pose:a:standing')),
        ('task', 'stage',
         # 完成两个任务后必定获得一把左轮手枪（单局一次）。
         (6, 6, 'at:a:2,3 add:b:5,3 face:a:b count:1:2 walk:a:3,3:10 count:2:2 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver'),
         (6, 6, 'right:trainmurdermystery/revolver shoot:a:b:trainmurdermystery/revolver die:b')),
    ],
    # SeaKingRole / ModRoles.SEA_KING（水呼吸、无限体力、不可拾左轮、可三叉戟杀人）、
    # ModRolesInitialEventRegister sea_king_aoe（20 格球形、仅水中、5s 三种封印+发光、空放仍进冷却）、
    # TridentMixin/RiptideTridentMixin（命中玩家击杀、命中方块丢弃、忠诚 III、死亡掉左轮）。
    'sea_king': [
        ('skill', 'water',
         # 半径 20 格球形内、处于水中的其他玩家 5 秒移动/按键/转向封印并发光；自己不受影响。
         (8, 7, 'at:a:2,2 add:b:3,2 add:c:4,4 add:d:4,2 face:a:3,2 key sound:item.trident.return outline:b:ffcc00 outline:c:ffcc00 outline:d:ffcc00 timer:5 wait:16 outline:b:off outline:c:off outline:d:off'),
         (8, 7, 'key sound:item.trident.return timer:5 wait:16')),
        ('support', 'stage',
         # 没有水中目标：技能提示无目标但仍进入 60 秒冷却。
         (8, 7, 'at:a:2,3 add:b:5,3 face:a:b key sound:item.trident.return alert:a timer:60 wait:16')),
        ('tools', 'stage',
         # 三叉戟命中玩家造成死亡并可回收；命中方块会消失。
         (5, 5, 'at:a:2,3 add:b:4,3 face:a:b hold:a:minecraft/trident right:minecraft/trident wait:20 throw:a:b:minecraft/trident die:b hold:a:minecraft/trident'),
         (5, 5, 'face:a:4,2 hold:a:minecraft/trident right:minecraft/trident wait:16 throw:a:4,2:minecraft/trident alert:4,2 hold:a:-')),
        ('event', 'stage',
         # 海王死亡时，身上与已投出的三叉戟都会变成左轮手枪掉落。
         (10, 9, 'at:a:1,3 add:b:4,3 hold:b:trainmurdermystery/knife walk:b:2,3:12 face:b:a hit:b die:a item:trainmurdermystery/revolver:1,3 mark:1,3 wait:16 clear:item_1 hold:b:trainmurdermystery/revolver')),
        ('task', 'water',
         # 两任务保底忠诚 III 三叉戟；不能捡左轮；自带水下呼吸，入水自动获得海豚的恩惠。
         (3, 3, 'at:a:2,2 count:1:2 count:2:2 hold:a:minecraft/trident inventory:minecraft/trident'),
         (4, 4, 'item:trainmurdermystery/revolver:3,2 face:a:3,2 alert:a wait:16 clear:item_1'),
         (6, 6, 'pose:a:swimming walk:a:3,3:12 success:a')),
    ],
    # ShadowFalconRoleData.useAbility（WEAKNESS、创造飞行、SKILL_DURATION=400、临时护盾 only in air）、
    # serverTick 着陆清盾且不补、endPredation（护盾清空、240s 冷却）、removeJetpack、
    # onDeathGiveJetpacks、ModRolesInitialEventRegister shadow_falcon_predation（开局 60s 冷却）。
    'shadow_falcon': [
        ('skill', 'stage',
         # 开局 60 秒冷却；掠食开启创造飞行，浮空获得 1 层临时护盾，着陆即消失且重新起飞不补盾。
         (5, 5, 'at:a:1,3 add:b:5,3 face:a:b key alert:a timer:60 wait:16'),
         (6, 6, 'key glide:a:2,2.2,3:12 pose:a:fall_flying shield:0:1 timer:20 wait:16'),
         (6, 6, 'glide:a:2,3:10 pose:a:standing shield:1:0 alert:a glide:a:2,2.4,3:10 pose:a:fall_flying shield:0:0'),
         # 技能结束护盾清空并进入 240 秒冷却。
         (7, 7, 'timer:0 pose:a:standing wait:16'),
         (7, 7, 'timer:240 wait:16')),
        ('movement', 'stage',
         # 初始喷气背包不耗耐久且推力更强；潜行+技能键脱下喷气背包/鞘翅，没有背包时提示。
         (3, 3, 'at:a:2,3 add:b:5,3 inventory:jetpack pose:a:fall_flying glide:a:2,2.4,3:10 glide:a:2,3:6'),
         (4, 4, 'pose:a:crouching key wait:16 pose:a:standing inventory:jetpack'),
         (4, 4, 'key alert:a wait:16')),
        ('event', 'stage',
         # 与飞行员绑定生成；影隼死亡时所有存活杀手获得一个喷气背包。
         (1, 1, 'at:a:2,3 add:b:4,3 face:b:a hold:b:trainmurdermystery/knife panel:pilot outline:b:ff3355'),
         (9, 10, 'walk:b:2,3:12 face:b:a hit:b die:a inventory:jetpack success:b')),
    ],
    # HandCuffsItem.use/interactLivingEntity/inventoryTick、CuffEscapeRule.durabilityDamagePerSecond、
    # RoleShopHandler 警卫手铐 150、TaskWeaponRewards.SHERIFF 两任务左轮、ModRoles.SHERIFF.onDeath（误杀平民自死）。
    'sheriff': [
        ('tools', 'stage',
         # 商店购入并右键铐住其他玩家：被铐者持续缓慢且无法左键交互；按住潜行可挣脱。
         (7, 2, 'at:a:2,3 add:b:4,3 face:a:b money:-150 hold:a:handcuffs inventory:handcuffs'),
         (2, 4, 'hold:a:handcuffs right:handcuffs hold:a:- pose:b:crouching alert:b'),
         (2, 4, 'hold:b:trainmurdermystery/knife left:trainmurdermystery/knife alert:b wait:16'),
         (3, 5, 'pose:b:crouching wait:60 pose:b:standing success:b')),
        ('task', 'stage',
         # 完成两个任务必得左轮手枪（单局一次），用于击毙杀手。
         (5, 1, 'at:a:2,3 add:b:5,3 face:a:b count:1:2 walk:a:3,3:10 count:2:2 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver'),
         (5, 1, 'right:trainmurdermystery/revolver shoot:a:b:trainmurdermystery/revolver die:b')),
        ('event', 'stage',
         # 误杀平民：自己立刻以 shot_innocent 死亡。
         (8, 3, 'at:a:2,3 add:b:4,3 face:a:b hold:a:trainmurdermystery/revolver right:trainmurdermystery/revolver shoot:a:b:trainmurdermystery/revolver die:b die:a alert:a')),
    ],
    # THMiscRoles.SHIKIEIKI / THShikieikiRole.getDefaultItems（derringer）、TouhouHandlers shikieiki 技能
    # （45s 内击杀判定、成功透视 60s 且对方不能杀死你、失败仍进 45s 冷却）、TouhouInstincts 6 格武器橙描边、
    # NRDeathEvents.dropRoleSpecificItems（德林加死亡掉左轮）。
    'shikieiki': [
        ('skill', 'stage',
         # 点击背包存活玩家头像判定 45 秒内是否杀过人：成功透视 60 秒（青色），期间不会被其杀死；失败仍进 45 秒冷却。
         (2, 4, 'at:a:1,3 add:d:3,2 die:d add:b:4,3 hold:b:trainmurdermystery/knife face:a:b select wait:24 mark:b outline:b:00ffff timer:60'),
         (2, 4, 'add:c:5,3 select wait:24 alert:a timer:45 wait:16')),
        ('vision', 'stage',
         # 可以透视 6 格内持刀/弓/弩/枪/球棍的玩家（橙色）；无法捡左轮但可在售货机购买一次性手枪。
         (7, 3, 'at:a:2,3 add:b:4,3 add:c:5,3 hold:b:trainmurdermystery/knife hold:c:minecraft/bow outline:b:ff8800 outline:c:ff8800 face:a:4,3 wait:16 outline:b:off outline:c:off'),
         (6, 2, 'item:trainmurdermystery/revolver:3,3 walk:a:2,3:12 alert:a wait:16 clear:item_1 hold:a:once_revolver inventory:once_revolver')),
        ('combat', 'stage',
         # 德林加手枪只可击杀被自己透视的玩家；对未被透视者开枪无效。
         (4, 1, 'at:a:2,3 add:b:4,3 add:c:5,3 face:a:b select wait:24 outline:b:00ffff timer:60 hold:a:trainmurdermystery/derringer face:a:b right:trainmurdermystery/derringer shoot:a:b:trainmurdermystery/derringer die:b'),
         (4, 1, 'face:a:c hold:a:trainmurdermystery/derringer right:trainmurdermystery/derringer line:a:c:white:16 alert:c wait:16')),
    ],
    # SiegeRole.getShopEntries（破墙弹 200 / 粘液弹 140）、WallBreakGrenadeItem/Entity（BREAK_RADIUS=3）、
    # WallBreakManager.breakWalls/restore（5 秒恢复，带 NBT 方块不拆）、SlimeGrenadeEntity（面积 4、持续 160 tick）。
    'siege': [
        ('defense', 'stage',
         # 破墙弹蓄力掷出后拆掉半径内方块，5 秒后自动恢复原样。
         (2, 1, 'at:a:1,3 add:b:5,3 block:minecraft/stone_bricks:4,3 block:minecraft/stone_bricks:4,2,3 block:minecraft/stone_bricks:4,4 block:minecraft/stone_bricks:4,2,4'),
         (4, 3, 'face:a:4,3 hold:a:wall_break_grenade right:wall_break_grenade wait:16 throw:a:4,2,3:wall_break_grenade wait:12 sound:entity.generic.explode zone:4,3:2 block:minecraft/air:4,3 block:minecraft/air:4,2,3 block:minecraft/air:4,4 block:minecraft/air:4,2,4 timer:5'),
         (4, 3, 'wait:40 block:minecraft/stone_bricks:4,3 block:minecraft/stone_bricks:4,2,3 block:minecraft/stone_bricks:4,4 block:minecraft/stone_bricks:4,2,4 success:4,3')),
        ('trap', 'stage',
         # 粘液弹在落点形成粘液区域，范围内的玩家持续获得缓慢。
         (5, 4, 'at:a:2,3 add:b:4,3 face:a:4,3 hold:a:slime_grenade right:slime_grenade wait:16 throw:a:4,3:slime_grenade wait:12 sound:block.slime_block.place zone:4,3:2 timer:8'),
         (5, 4, 'walk:b:4,4:12 alert:b wait:16 walk:b:4,3:12 alert:b zone:4,3:2')),
    ],
    # SilencerRoleData（PHASE1_DURATION=45s、PHASE2_DURATION=30s、SKILL_COOLDOWN=130s、INITIAL_COOLDOWN=155s、
    # PHASE1_REDUCED_DURATION=40s）、SilencerC2SPacket（技能页面点头像）、SilencerHelpMixin/helpTarget、
    # enterPunishmentPhase（WARDEN_DEATH 全场音效、清空真实心情与体力、所有静语者 +120 金币）。
    'silencer': [
        ('skill', 'stage',
         # 在技能页面点玩家头像释放：禁言 45 秒；求助阶段 30 秒内需他人右键解咒；无人求助则全场音效并清空心情/体力。
         (1, 1, 'at:a:2,3 add:b:4,3 face:a:b select wait:24'),
         (3, 2, 'pose:b:crouching outline:b:666666 timer:45 wait:16'),
         (5, 3, 'pose:b:standing timer:30 wait:16'),
         (5, 3, 'add:c:5,3 face:c:b walk:c:3,4:12 hit:c line:c:b:white:20 success:b outline:b:off'),
         # 另一个未获求助的目标进入惩罚阶段：静语者拿 120 金币，目标心情清空。
         (5, 3, 'add:d:5,3 select wait:24 pose:d:crouching timer:45 wait:16 pose:d:standing timer:30 wait:24'),
         (7, 4, 'timer:0 sound:entity.warden.death mood:100:0 money:120 alert:d outline:d:ff4444')),
        ('event', 'stage',
         # 场上只剩 ≤2 名平民时跳过求助与惩罚阶段，只走缩短的禁言；技能冷却 130 秒，开局 155 秒。
         (8, 5, 'at:a:2,3 add:b:4,3 select wait:24 pose:b:crouching outline:b:666666 timer:40 wait:16 timer:0 pose:b:standing success:b outline:b:off'),
         (9, 6, 'timer:155 wait:16 timer:130 wait:16')),
    ],
    # ModRolesInitialEventRegister silent_killer/kill（余额 <5 才生效，nearest 5 人 2.5 格，包括杀手；
    # PLAYER_LEVELUP + TOTEM_OF_UNDYING）、silent_killer/all_money（清空金币）、开局 60 秒冷却。
    'silent_killer': [
        ('skill', 'stage',
         # 一技能华丽登场：余额小于 5 才能发动，杀死 2.5 格内最多 5 人（包括杀手阵营）；余额过多则失败。
         (3, 1, 'at:a:2,3 add:b:4,3 add:c:4,4 add:d:3,3 add:e:5,4 face:a:b key sound:entity.player.levelup die:b die:c die:d alert:e wait:16'),
         (3, 1, 'add:e:5,4 face:a:e key alert:e wait:16')),
        ('form', 'stage',
         # 技能切换键选二技能：释放后清空自己的全部金币。
         (1, 1, 'at:a:2,3 add:b:4,3 face:a:b next wait:16'),
         (5, 'Drain all your coins', 'key money:-50 alert:a wait:16')),
    ],
    # SilverWingRules（EMP_COOLDOWN 50s、EMP_MAX_OWNED 1、EMP_USE_COOLDOWN 15s、BIRD_LIFETIME 25s、
    # BIRD_DASH_EXPLODE 3s、BIRD_AURA 4 格失明、boom 2.5 格效果）、SilverWingEffects.applyEmp /
    # applyBirdAura / applyBirdExplosion、MechanicalBirdItem / MechanicalBirdEntity、EmpBombItem / Entity。
    'silver_wing': [
        ('skill', 'stage',
         # 技能（50 秒冷却）获得一枚电磁脉冲炸弹，最多同时持有一枚；右键掷出命中玩家 4 秒不能使用物品并缓慢 III。
         (4, 3, 'at:a:2,3 add:b:5,3 face:a:b key hold:a:emp_bomb inventory:emp_bomb timer:50'),
         (4, 3, 'key alert:a wait:16'),
         (4, 3, 'right:emp_bomb wait:16 throw:a:b:emp_bomb line:a:b:white:20 wait:12 alert:b outline:b:ffff00 timer:4')),
        ('tools', 'stage',
         # 机械小鸟由你控制飞行 25 秒，靠近的目标持续失明；潜行可冲刺，爆炸后按半径 2.5 结算。
         (6, 4, 'at:a:2,3 add:b:5,3 face:a:b hold:a:mechanical_bird right:mechanical_bird wait:16 mob:noellesroles/mechanical_bird:4,3 timer:25 sound:entity.parrot.fly'),
         (6, 4, 'pose:a:crouching wait:12 sound:entity.firework_rocket.launch alert:b outline:b:444444'),
         (7, 5, 'sound:entity.generic.explode clear:mob_1 alert:b outline:b:ff4444 mood:100:70 money:-25 shield:1:0 timer:3')),
        ('support', 'stage',
         # 存活时每 5 秒自动获得 5 金币。
         (2, 2, 'at:a:2,3 wait:20 money:5 wait:20 money:5 wait:20 money:5')),
    ],
    # RoleShopHandler 歌手商店（1~4 号 100、5 号 500）、SingerRoleData.buyDisc / applySpeedEffectToNearbyPlayers：
    # SPEED_EFFECT_RANGE=16、MUSIC_DURATION=60s、音乐类型 1 加速 I / 2 每秒 +1% 心情 / 3 缓慢 I /
    # 4 挖掘疲劳 V / 5 4 格内禁止移动（不对自己）。NRSounds.MUSIC_DISC_*。
    'singer': [
        ('support', 'stage',
         # 商店买唱片后为周围玩家提供增益：加速 I、每秒恢复 1% 心情；同一张唱片持续 60 秒。
         (1, 1, 'at:a:2,3 add:b:4,3 add:c:5,4 face:a:4,3 money:-100 sound:noellesroles/music_disc.pigstep_cut outline:b:55ff55 outline:c:55ff55 timer:60 wait:16'),
         (2, 2, 'money:-100 sound:noellesroles/music_disc.lava_chicken_cut mood:50:80 wait:16'),
         (4, 3, 'money:-100 sound:noellesroles/music_disc.pigstep_cut outline:b:55ff55 timer:60 walk:b:4,4:12'),
         (5, 4, 'money:-100 sound:noellesroles/music_disc.lava_chicken_cut mood:50:90 wait:16')),
        ('control', 'stage',
         # 负面唱片：缓慢 I、挖掘疲劳 V（杀手狂暴时很有用）、Lupinus 在 4 格内禁止移动且不影响自己。
         (6, 5, 'at:a:2,3 add:b:4,3 add:c:6,4 face:a:4,3 money:-100 sound:noellesroles/music_disc.creator_cut outline:b:8888ff alert:b timer:60 wait:16'),
         (7, 6, 'money:-100 sound:noellesroles/music_disc.broken_moon alert:b timer:60 wait:16'),
         (8, 7, 'money:-500 sound:noellesroles/music_disc.lupinus add:b:3,3 face:a:b outline:b:ff4444 alert:b outline:c:off timer:60 wait:16')),
    ],
    # BoneBookItem.registerEvents/use、SkeletonRole.reviveWithBoneBook（1 秒蓄力、全服 TOTEM_USE、目标必须是旁观死者、
    # 无尸体/假尸/未死失败）、onAttackEntity（空手左键 1 点虚拟伤害、BARRIER 10 tick 冷却、持物无效）、
    # onFallOnGround（FALL_DEATH_HEIGHT=6）、AllowPlayerPunching、角色伪装与速度。
    'skeleton': [
        ('event', 'stage',
         # 骸骨之书对尸体蓄力 1 秒把死亡玩家复活为骷髅；没有瞄准尸体时不消耗道具。
         (2, 3, 'at:a:2,3 add:b:4,3 die:b face:a:b hold:a:bone_book right wait:20 sound:item.totem.use revive:b panel:skeleton outline:b:ffffff'),
         (4, 2, 'line:a:b:blue:30 success:a'),
         (2, 3, 'face:a:6,3 hold:a:bone_book right wait:16 alert:a')),
        ('combat', 'stage',
         # 空手左键攻击玩家造成 1 点虚拟伤害；手上拿着物品时不触发单挑伤害。
         (9, 7, 'at:a:2,3 add:b:4,3 face:a:b hold:a:- left hit:a hp:20:19 wait:12 left hit:a hp:19:18'),
         (9, 7, 'hold:a:trainmurdermystery/knife left:trainmurdermystery/knife alert:b wait:16')),
        ('movement', 'stage',
         # 速度 1、不能说话；抓墙必须空手；下落超过 6 格直接摔死（舞台把高度压缩到墙顶）。
         (6, 4, 'at:a:2,3 walk:a:4,3:12'),
         (7, 5, 'block:minecraft/stone_bricks:5,3 block:minecraft/stone_bricks:5,2,3 block:minecraft/stone_bricks:5,3,3 block:minecraft/stone_bricks:5,4,3 face:a:5,3 right sound:item.armor.equip_generic glide:a:5,2,3:10 glide:a:5,4,3:10'),
         (8, 6, 'pose:a:fall_flying glide:a:5,1,3:2 die:a')),
    ],
    # ModPacketsReciever.SkincrawlerC2SPacket（3 格内普通尸体、偷皮 60 秒冷却、ARMOR_EQUIP_LEATHER）、
    # NRDeathEvents.handleSkincrawlerDeath（仅 REVOLVER 死亡可抵挡一次、MOVE_BANED 100 tick、随后耗尽）。
    'skincrawler': [
        ('skill', 'stage',
         # 按技能键瞄准 3 格内尸体窃取皮肤并替换外观，冷却 60 秒；周围没有尸体时报错。
         (2, 1, 'at:a:2,3 add:b:4,3 die:b face:a:b key wait:16 skin:a:b outline:a:ffffff sound:item.armor.equip_leather timer:60'),
         (2, 1, 'add:c:5,3 face:a:c key alert:a wait:16')),
        ('combat', 'stage',
         # 身上有偷来的皮肤时，被左轮击中先消耗一次抵挡次数免疫死亡并禁止移动 5 秒；同一局第二次中枪死亡。
         (3, 2, 'at:a:2,3 add:c:3,2 die:c skin:a:c add:b:5,3 face:b:a hold:b:trainmurdermystery/revolver'),
         (3, 2, 'shoot:b:a:trainmurdermystery/revolver alert:a timer:5 outline:a:ffffff wait:16'),
         (3, 2, 'shoot:b:a:trainmurdermystery/revolver die:a alert:b')),
    ],
    # SnowGolemRole（MELT_INTERVAL=20、STOVE_RANGE=3、SNOW_STEP_DISTANCE=4、SNOW_BREAK、SNOWBALL_THROW、
    # launchSnowball 无雪球返回 false 不进冷却）、SnowballRollEntity、SnowGolemRoleData（雪上累计距离、点燃归属）、
    # applySnowGolemDisguise / keepWarmthFull（保暖值锁定满值）。
    'snow_golem': [
        ('survival', 'stage',
         # 伪装成雪傀儡、保暖值恒满可站细雪；靠近点燃炉灶或着火时每秒掉 1 点虚拟血量，归零融化而死。
         (3, 2, 'at:a:2,3 block:minecraft/powder_snow:3,3 walk:a:3,3:14 success:a'),
         (5, 3, 'at:a:2,3 block:minecraft/fire:3,3 face:a:3,3 hp:20:10 wait:20 hp:10:0 die:a sound:block.snow.break')),
        ('movement', 'stage',
         # 在雪块上每移动 4 格推出一颗大雪球；离开雪/冰后每 3 秒缩小，小于 0.5 消失；被玩家撞击也会缩小。
         (7, 4, 'at:a:2,3 block:minecraft/snow_block:3,3 block:minecraft/snow_block:4,3 block:minecraft/snow_block:5,3 block:minecraft/snow_block:6,3 walk:a:3,3:12 walk:a:4,3:12 walk:a:5,3:12 mob:noellesroles/snowball_roll:5,3'),
         (8, 5, 'walk:a:6,4:14 wait:40 clear:mob_1'),
         (12, 8, 'block:minecraft/snow_block:4,3 mob:noellesroles/snowball_roll:4,3 add:b:5,3 face:b:4,3 hit:b walk:b:4,3:8 alert:b'),
         (13, 9, 'walk:b:4,4:12 alert:b')),
        ('skill', 'stage',
         # 没有正在推的雪球时按技能键失败且不进冷却；推出后命中玩家按尺寸结算虚拟伤害、击退与缓慢。
         (10, 6, 'at:a:2,3 key alert:a wait:16'),
         (10, 6, 'add:b:5,3 block:minecraft/snow_block:4,3 block:minecraft/stone_bricks:4,2,3 mob:noellesroles/snowball_roll:4,3 face:a:b key sound:entity.snowball.throw line:4,3:5,3:white:20 wait:12'),
         (11, 7, 'hp:20:7 alert:b outline:b:ccddff push:b:6,3:10 wait:16 hp:7:0 die:b')),
    ],
    # SpellbreakerRoleData.useAbility（50 格 30 秒 SKILL_BANED/INVENTORY_BANED/ROLE_ITEM_BANED/DREAMCORE_FILTER、
    # ENCHANTMENT_TABLE_USE、130 秒冷却）、giveTotem / canThrowTotem / totem_exists、SilenceTotemEntity（8 格、
    # 30 秒、缓慢 II + 失明 I、离场约 3 秒消退）、consumePendingSkillFail（GLASS_BREAK）、SpellbreakerPotionItem。
    'spellbreaker': [
        ('skill', 'stage',
         # 破法领域：50 格内非杀手阵营 30 秒无法用技能/职业物品/开背包；冷却 130 秒。
         (2, 1, 'at:a:1,3 add:b:5,3 add:c:4,2 face:a:b key sound:block.enchantment_table.use outline:b:aa44ff outline:c:aa44ff timer:30 wait:16'),
         (3, 3, 'key alert:a timer:130 wait:16')),
        ('tools', 'stage',
         # 用技能切换键选沉默图腾：获得一枚可蓄力掷出的隐形图腾（90 秒冷却）；已有可用图腾时不能再领。
         (5, 4, 'at:a:2,3 add:b:4,3 add:c:5,3 next wait:16 key hold:a:silence_totem inventory:silence_totem timer:90'),
         (5, 4, 'next key alert:a wait:16'),
         # 掷出后落地：8 格内非杀手持续缓慢 II 与失明 I，最多存在 30 秒。
         (6, 6, 'face:a:4,3 hold:a:silence_totem right:silence_totem wait:16 throw:a:4,3:silence_totem mob:noellesroles/silence_totem:4,3 hold:a:- zone:4,3:2 timer:30 wait:16 outline:b:555555 alert:b'),
         (6, 6, 'wait:40 timer:0 clear:mob_1 outline:b:off alert:b')),
        ('combat', 'stage',
         # 破法药剂在商店购买；命中后目标 80 秒内首次尝试用技能会失败，被封禁技能并减速 20 秒；空瞄提示无目标。
         (8, 8, 'at:a:2,3 add:b:4,3 face:a:b hold:a:spellbreaker_potion right:spellbreaker_potion hold:a:- wait:16 alert:b timer:80'),
         (8, 8, 'face:a:1,3 hold:a:spellbreaker_potion right:spellbreaker_potion hold:a:- alert:a wait:16'),
         (9, 9, 'sound:block.glass.break alert:b outline:b:aa44ff timer:20 wait:16')),
    ],

    # ==================== 原 part14_06.py ====================
    # StalkerRoleData.gaze（48 格 80 度扇形每 tick 每名可见玩家 +1 能量）与 checkPhaseAdvance（一阶段 500 能量）；
    # StalkerKnifeItem 蓄力/冲刺、StalkerRoleData.activateAssassinForm（疯狂模式 30 秒、冷却 150 秒、最多命中 2 人）。
    'stalker': [
        ('skill', 'stage',
         (2, 2, 'add:b:5,3 add:c:4,2 add:d:5,4 face:a:b shield:0:1 walk:a:3,3:12'),
         (3, 3, 'key line:2,2.4,3:5,3:white:45 line:2,2.4,3:4,2:white:45 count:500:500')),
        ('combat', 'stage',
         (5, 6, 'add:b:4,3 hold:a:trainmurdermystery/knife inventory:trainmurdermystery/knife face:a:b'),
         (6, 7, 'left:trainmurdermystery/knife hit:a glide:a:3,3:8 wait:16 right:trainmurdermystery/knife wait:30 face:a:b hit:a die:b'),
         (7, 8, 'walk:a:2,3:18')),
        ('form', 'stage',
         (9, 11, 'at:a:1,3 add:b:4,3 add:c:5,5 hold:a:trainmurdermystery/knife inventory:trainmurdermystery/psycho_mode money:-400 timer:30 face:a:b right:trainmurdermystery/knife wait:40 glide:a:4,3:14 hit:a die:b'),
         (10, 12, 'face:a:c glide:a:4,4:10 hit:a die:c pose:a:crouching glide:a:2,2.4,4:8 pose:a:standing'),
         (11, 13, 'walk:a:3,4:14')),
    ],
    # SuperStarRoleData.useAbility（15 格内玩家被转向并提示，明星自身 GLOWING 40 tick，每人 10 金币上限 150，PLAYER_LEVELUP）；
    # SignedPaperItem.inventoryTick（16 格视野内看到明星持续给速度 I）与 NRDeathEvents 的生死状（由明星替持状者死亡、消耗状纸）。
    'star': [
        ('skill', 'stage',
         (2, 1, 'add:b:5,3 add:c:4,2 add:d:5,4 face:a:b key face:b:a face:c:a face:d:a outline:a:ffff00 sound:entity.player.levelup wait:40 outline:a:off'),
         (7, 3, 'money:150 success:a walk:a:3,3:12')),
        ('bond', 'stage',
         (9, 4, 'add:b:5,3 add:c:4,2 hold:a:signed_paper right:signed_paper wait:24'),
         (10, 5, 'face:b:a line:a:b:blue:48 outline:b:ffffff wait:26 outline:b:off'),
         (11, 6, 'hold:b:signed_paper face:b:a outline:b:00ff00 wait:28 outline:b:off'),
         (4, 7, 'add:c:5,4 face:a:c pose:a:crouching shiftRight wait:24 pose:a:standing hold:a:life_and_death_shape'),
         (5, 8, 'add:d:5,2 hold:d:trainmurdermystery/knife face:d:b hit:d die:a outline:b:ffffff hold:a:- wait:24 outline:b:off')),
    ],
    # StarGathererRoleData（光环半径 6、庇护 10 格 30 秒；三技能 ENHANCE/GRAVITY/ALMS）；
    # StarScepterItem.tickPendingStars（35 格锁定 2 秒后星光落下，END_ROD 粒子由 StarProjectileEntity 发送）。
    'star_gatherer': [
        ('support', 'stage',
         (3, 3, 'item:trainmurdermystery/revolver:4,3 mark:4,3 hold:a:minecraft/trident wait:22 clear:item_1'),
         (2, 2, 'add:b:5,3 face:a:b outline:a:00ffaa outline:b:00ffaa zone:a:1 wait:24'),
         (6, 5, 'add:c:5,5 outline:c:ffcc44 line:c:b:red:40 wait:24 outline:c:off'),
         (5, 4, 'face:b:c die:a outline:b:off outline:a:off zone:a:1 wait:24')),
        ('skill', 'stage',
         (9, 8, 'at:a:1,3 add:b:5,3 hold:b:trainmurdermystery/knife next wait:20 next wait:20 next'),
         (10, 10, 'key zone:a:2 timer:30'),
         (11, 11, 'next key line:2,2.4,3:5,3:white:50 wait:50 fx:portal:b hold:b:- count:1:2'),
         (12, 12, 'next key hold:a:trainmurdermystery/knife face:a:b hold:a:- hold:b:trainmurdermystery/knife'),
         (7, 6, 'face:a:b hold:a:star_scepter right:star_scepter wait:40 fx:end_rod:b die:b')),
    ],
    # SteveMiner（铁镐 32 次每次 1 秒、30% 空挖；钻石镐 128 次 0.5 秒）、SteveBuilder（墙体 25 秒、冷却 45 秒）、
    # SteveGoldenAppleItem 弱效护盾。虚拟材料不占背包，由 SteveMaterialsHud 显示。
    'steve': [
        ('tools', 'stage',
         (3, 2, 'hold:a:steve_pickaxe face:a:3,3 left:steve_pickaxe hit:a wait:16 hit:a count:32:32'),
         (5, 3, 'inventory:steve_boat,steve_diamond_pickaxe,steve_minecart,minecraft/oak_planks,minecraft/iron_ingot,minecraft/gold_ingot,steve_golden_apple,steve_piston,dream_diamond_sword'),
         (6, 4, 'hold:a:steve_diamond_pickaxe face:a:3,3 left:steve_diamond_pickaxe hit:a hit:a wait:14 count:128:128')),
        ('combat', 'stage',
         (7, 5, 'add:b:4,3 hold:a:dream_diamond_sword face:a:b left:dream_diamond_sword hit:a die:b'),
         (8, 6, 'key block:minecraft/bricks:3,2 block:minecraft/bricks:3,3 timer:25 wait:24 block:minecraft/air:3,2 block:minecraft/air:3,3'),
         (9, 7, 'hold:a:steve_golden_apple face:a:b right:steve_golden_apple hold:a:- shield:0:1 timer:20')),
    ],
    # StoneManRole 开局石枪；CommandBlockCombat 的免死与 StoneManRole 击杀成长（体型 +5%、移速 -5%）。
    # 石枪为蓄力投掷后回手，不虚构命中特效。
    'stone_man': [
        ('defense', 'stage',
         (4, 2, 'add:b:4,3 hold:b:trainmurdermystery/knife face:b:a hit:b outline:a:ffffff timer:15 wait:20 hit:b'),
         (5, 3, 'add:b:4,3 add:c:5,4 hold:a:stone_spear face:a:b hit:a die:b size:a:1.05 walk:a:3,3:16')),
        ('combat', 'stage',
         (6, 4, 'at:a:1,3 add:b:5,3 hold:a:stone_spear face:a:b right:stone_spear wait:36 throw:a:b:stone_spear hold:a:- alert:b wait:20 hold:a:stone_spear')),
    ],
    # StringerRoleData.mark（15 格发光 + 缓慢 II 10 秒、冷却 35 秒）、link（60 秒内不得相距 10 格）、
    # 线轴拉近被缠丝玩家、丝刃仅杀 3.5 格内被缠丝/牵线玩家；丝线团投掷禁锢 2 秒并缠丝 15 秒。
    'stringer': [
        ('skill', 'stage',
         (2, 2, 'add:b:4,3 add:c:5,4 face:a:b key outline:b:ffff00 outline:c:ffff00 wait:36 outline:b:off outline:c:off'),
         (3, 3, 'select wait:26 mark:b mark:c line:b:c:white:40 wait:20 walk:c:6,3:26 line:b:c:red:28'),
         (6, 5, 'hold:a:thread_ball face:a:b throw:a:b:thread_ball hold:a:- alert:b timer:15 wait:20'),
         (4, 4, 'at:a:1,3 add:b:4,3 face:a:b hold:a:thread_spool right:thread_spool glide:b:3,3:10 hold:a:thread_blade right:thread_blade hit:a die:b')),
    ],
    # SwapperRoleData（换位冷却 20 秒、倒计时 swapTimer=50 tick 期间不能移动）、
    # ModPacketsReciever.SWAP_PACKET 与 SwapperFrontSwapC2SPacket（正前方目标交换、下落中失败）。
    'swapper': [
        ('skill', 'stage',
         (2, 1, 'add:b:4,3 add:c:5,4 select wait:26 mark:b mark:c swap:b:c wait:20 success:b success:c'),
         (4, 2, 'at:a:1,3 add:b:4,3 face:a:b key wait:50'),
         (5, 3, 'swap:a:b wait:20 alert:b'),
         (6, 4, 'pose:a:fall_flying key wait:36 pose:a:standing'),
         (7, 5, 'alert:b walk:b:5,4:16')),
    ],
    # SniperShootPayload（50 格以上先清空护盾再击杀、误杀好人反噬）、SniperRifleItem 装弹/瞄准镜冷却、
    # SwastTickHandler（5 格内无其他存活玩家时补回心情值）。独占狙击枪与马格南子弹。
    'swast': [
        ('skill', 'stage',
         (11, 1, 'hold:a:trainmurdermystery/sniper_rifle inventory:trainmurdermystery/sniper_rifle,trainmurdermystery/magnum_bullet'),
         (5, 9, 'add:b:5,3 face:a:b left:trainmurdermystery/sniper_rifle wait:20 outline:b:ffffff wait:40 outline:b:off'),
         (6, 10, 'right:trainmurdermystery/sniper_rifle wait:40 right:trainmurdermystery/sniper_rifle wait:24'),
         (4, 5, 'fog:1b2430 right:trainmurdermystery/sniper_rifle wait:20 fog:93a9c4')),
        ('combat', 'stage',
         (8, 12, 'at:a:0,3 add:b:5,3 shield:0:1 hold:a:trainmurdermystery/sniper_rifle face:a:b right:trainmurdermystery/sniper_rifle wait:24 left:trainmurdermystery/sniper_rifle die:b'),
         (9, 13, 'die:a item:trainmurdermystery/revolver:2,3 mark:2,3 wait:24 clear:item_1'),
         (12, 2, 'item:trainmurdermystery/revolver:3,3 mark:3,3 wait:36 clear:item_1'),
         (14, 4, 'fog:2a3140 walk:a:2,3:20 fog:a8b4c0'),
         (15, 6, 'face:a:5,3 mood:60:60')),
    ],
    # SwordsmanRole（连招 6/7/7、格挡与耐久、QUXUE 15 秒/冷却 40 秒/伤害 x2/护盾补到 20）；
    # SwordsmanRoleData.serverTick 续速度 II 与急迫 II，虚拟护盾优先承伤。
    'swordsman': [
        ('skill', 'stage',
         (4, 5, 'at:a:1,3 add:b:4,3 add:c:5,4 hold:a:katana face:a:b left:katana hit:a hp:20:14'),
         (5, 6, 'face:a:b left:katana hit:a glide:a:3,3:8 hp:14:7'),
         (8, 8, 'face:a:b left:katana hit:a die:b'),
         (13, 14, 'add:c:4,3 face:a:c key hp:20:10 shield:0:20 timer:15'),
         (14, 15, 'face:a:c left:katana hit:a die:c')),
        ('defense', 'carriage',
         (9, 9, 'add:b:5,3 hold:b:trainmurdermystery/knife face:b:a right:katana wait:60 outline:a:ffffff hit:b outline:a:off'),
         (10, 10, 'left:katana hit:a right:katana wait:20 face:b:a hit:b wait:40'),
         (11, 11, 'hit:b outline:a:ffff00 wait:20 outline:a:off die:b'),
         (16, 'Virtual health damage is taken from the virtual shield first.', 'shield:20:10 hp:20:20')),
    ],
    # TailorRoleData（编织发送 END_ROD 粒子）、TailorClothesHandler（5% 概率挡伤害并破损、攻击者主手 +100 tick 冷却）、
    # YarnBallItem 右键投掷使目标 8 秒腿瘸。
    'tailor': [
        ('support', 'stage',
         (1, 1, 'hold:a:sewing_needle inventory:sewing_needle,yarn_ball'),
         (2, 3, 'add:b:4,3 face:a:b right:sewing_needle wait:60 fx:end_rod:b hold:b:minecraft/leather_chestplate'),
         (3, 4, 'hold:a:- inventory:sewing_needle,minecraft/leather_chestplate'),
         (7, 10, 'at:a:1,3 add:c:4,3 hold:a:yarn_ball face:a:c right:yarn_ball throw:a:c:yarn_ball hold:a:- alert:c timer:8')),
        ('defense', 'room',
         (5, 7, 'add:b:4,3 face:a:b walk:a:3,3:14'),
         (6, 8, 'add:c:5,3 hold:c:trainmurdermystery/knife face:c:b hit:c outline:b:ffffff wait:24 outline:b:off')),
    ],
    # RoleShopHandler.TAMER_SHOP：100 金币买马 spawn egg（随机给彩虹马蹄铁/残月萨马蹄铁）、
    # 200 金币的前人留下的马铠与超级猪马蹄铁；与猎人绑定生成。
    'tamer': [
        ('trade', 'stage',
         (2, 1, 'add:b:5,3 face:a:b'),
         (4, 2, 'money:-100 hold:a:minecraft/horse_spawn_egg inventory:minecraft/horse_spawn_egg'),
         (5, 3, 'money:-200 hold:a:predecessor_horse_armor inventory:predecessor_horse_armor'),
         (6, 4, 'money:-200 hold:a:super_pig_horseshoe inventory:super_pig_horseshoe')),
    ],
    # TartagliaRole：开局弓；技能只认手持弓/弩，冲刺击杀路径上最多 2 人（SKILL_KILL_THRESHOLD）；
    # 商店毒箭 120、弩 300 且各限购 2；毒箭命中后弓/弩与毒箭购买同时冷却 15 秒。
    'tartaglia': [
        ('skill', 'stage',
         (1, 1, 'add:b:4,3 add:c:5,4 hold:a:minecraft/bow inventory:minecraft/bow'),
         (3, 2, 'face:a:b key glide:a:4,3:10 die:b die:c'),
         (4, 3, 'add:d:5,2 hold:a:minecraft/bow face:a:d right:minecraft/bow wait:20 shoot:a:d:minecraft/tipped_arrow hold:a:minecraft/bow'),
         (5, 4, 'face:a:d shoot:a:d:minecraft/tipped_arrow alert:d timer:15'),
         (6, 5, 'inventory:minecraft/crossbow,minecraft/tipped_arrow,minecraft/spectral_arrow')),
    ],
    # TelegrapherRoleData（MAX_USES=6，发送后对所有存活玩家发 Title 并语音播报）；
    # TelegrapherC2SPacket 打开 TelegrapherScreen，按技能键进入。
    'telegrapher': [
        ('skill', 'stage',
         (4, 2, 'add:b:5,3 face:a:b key wait:20 broadcast'),
         (6, 4, 'outline:b:ffffff face:b:a wait:30 outline:b:off'),
         (5, 3, 'count:5:6 key wait:20 broadcast count:6:6')),
    ],
    # FoolRoleData（塔罗会 60 秒、存活 6 分钟/死亡 8 分钟冷却、异端锁定、一次性手枪、灵性斗篷 5 秒无敌）、
    # FoolRole 处刑者手枪只对当前异端生效，尊名纸条供他人按愚者祈祷键祷告入会。
    'the_fool': [
        ('skill', 'stage',
         (12, 1, 'hold:a:executioner_gun inventory:executioner_gun'),
         (14, 2, 'add:b:4,3 hold:a:honored_note face:a:3,4 right:honored_note hold:a:- mark:3,4 wait:24'),
         (2, 3, 'face:b:3,4 wait:20 outline:b:ffff00 wait:20 outline:b:off success:3,4'),
         (10, 11, 'hold:a:spirit_cloak right:spirit_cloak hold:a:- shield:0:1 timer:5 wait:20')),
        ('meeting', 'stage',
         (3, 4, 'add:b:4,3 add:c:5,4 face:a:b key wait:20 broadcast'),
         (4, 5, 'timer:60 key wait:30 select wait:26 mark:b mark:c'),
         (5, 6, 'face:b:a face:c:a timer:0 wait:24'),
         (6, 7, 'line:b:c:blue:40 wait:20'),
         (7, 8, 'add:d:5,2 die:d hold:a:once_revolver inventory:once_revolver'),
         (8, 9, 'face:a:b outline:b:ff4444 outline:a:ffff00 timer:15 wait:24 outline:a:off'),
         (9, 10, 'hold:a:executioner_gun face:a:c right:executioner_gun alert:a wait:20')),
    ],
    # InsaneKillerRoleData：可见死者频道；技能假扮尸体（验尸官可察觉、期间不无敌）；
    # 首次死亡进入假死，爬到另一具尸体上复活（每局一次）。
    'the_insane_damned_paranoid_killer': [
        ('stealth', 'graveyard',
         (2, 1, 'add:b:4,3 add:c:5,2 face:a:b instinct wait:20'),
         (4, 2, 'key pose:a:sleeping hide:a wait:30'),
         (5, 3, 'add:c:5,2 face:c:a outline:c:ffffff wait:24 outline:c:off show:a pose:a:standing')),
        ('form', 'graveyard',
         (6, 4, 'add:b:4,3 add:c:5,2 hold:c:trainmurdermystery/knife face:c:a hit:c die:a wait:20'),
         (7, 5, 'add:d:3,3 die:d walk:a:3,3:24 revive:a outline:a:ffffff wait:16 outline:a:off')),
    ],
    # ThiefRoleData：三模式切换、30 秒冷却、偷钱取 40% 最低 100（不足 100 失败）、偷物品排除金锭等、卖物品 50；
    # 金币达开局人数×55 每秒自动转金锭；击杀 +200；手持金锭睡觉才触发独立胜利（checkWin）。
    'thief': [
        ('skill', 'stage',
         (5, 2, 'add:b:4,3 hold:b:trainmurdermystery/knife face:a:b next wait:20 key wait:20 alert:b'),
         (7, 4, 'face:a:b money:100 alert:b'),
         (8, 5, 'next key wait:20 hold:a:trainmurdermystery/knife hold:b:- alert:b'),
         (9, 6, 'next key wait:20 money:50 hold:a:-'),
         (10, 7, 'add:c:5,4 hold:c:trainmurdermystery/knife face:c:b hit:c die:b money:200')),
        ('survival', 'room',
         (6, 3, 'money:-550 hold:a:minecraft/gold_ingot inventory:minecraft/gold_ingot'),
         (3, 8, 'face:a:4,3 pose:a:sleeping hold:a:minecraft/gold_ingot wait:40 pose:a:standing success:a')),
    ],
    # TomatoHeadRoleData（技能 100 金币、30 秒西红柿形态、踩到绊倒 3 秒；金币不足失败）、
    # TomatoItem/TomatoProjectileEntity（死亡掉落西红柿、投掷 20 秒冷却、落地绊倒 2 秒并捡起、命中糊屏 3 秒）。
    'tomato_head': [
        ('skill', 'stage',
         (1, 1, 'add:c:4,3 hold:c:trainmurdermystery/knife face:c:a hit:c push:a:3,3:12'),
         (2, 2, 'face:a:c key money:-100 wait:20'),
         (3, 2, 'hide:a size:a:0.5 pose:a:swimming timer:30'),
         (4, 3, 'add:b:4,2 walk:b:3,3:20 pose:b:swimming timer:3 wait:20 pose:b:standing'),
         (5, 4, 'timer:0 show:a size:a:1 pose:a:standing die:a item:tomato:3,3 wait:20'),
         (6, 5, 'add:b:4,3 face:b:c hold:b:tomato throw:b:c:tomato hold:b:- alert:c timer:20 wait:20 clear:item_1')),
    ],
    # TraitorAndModifiers.TRAITOR：只能由 REBEL（起义军）修饰符转变；初始短管霰弹枪与手雷，无杀手商店。
    'traitor': [
        ('form', 'stage',
         (2, 1, 'add:b:4,3 face:a:b'),
         (3, 2, 'hold:a:short_shotgun inventory:short_shotgun,trainmurdermystery/grenade right:short_shotgun wait:20 hit:a'),
         (5, 3, 'hold:a:trainmurdermystery/grenade face:a:b throw:a:b:trainmurdermystery/grenade right:trainmurdermystery/grenade hold:a:-')),
    ],
    # TrapperRoleData（35 秒独立冷却、前摇 20 tick、绊线上限 4 总数 5、泥沼 25 金币、捕网枪 130 金币 150 秒冷却）；
    # WAX_ON 与 ELECTRIC_SPARK 粒子分别来自 TrapperRoleData 放绊线与触发；捕网禁锢半径 5 格 8 秒。
    'trapper': [
        ('skill', 'stage',
         (1, 1, 'at:a:1,3 add:b:5,3 face:a:4,3 key fx:wax_on:4,3 wait:20 mark:4,3 next wait:20'),
         (4, 4, 'walk:b:4,3:24 alert:b timer:4'),
         (2, 2, 'pose:a:crouching face:a:4,3 key pose:a:standing wait:20'),
         (5, 5, 'face:a:4,2 mark:4,2 wait:20')),
        ('trap', 'stage',
         (7, 7, 'at:a:1,3 add:b:4,3 face:a:4,3 money:-25 fx:electric_spark:4,3 wait:20 walk:b:4,3:18 alert:b timer:6'),
         (9, 9, 'hold:a:trapper_net_gun inventory:trapper_net_gun money:-130 face:a:4,3 right:trapper_net_gun wait:30 alert:b timer:8')),
    ],
    # UndeadLordRoleData（魂 2/上限 6、击杀 +1 魂、尸体复苏 3 格消耗 1 魂冷却 20 秒、亡灵上限 4）；
    # UndeadLordRole.commandSkill/summonSkill（技能键号令 24 格目标 8 秒、Shift+技能键招魂 60 秒）、
    # UndeadLordHandler 右键真尸复苏与 WITCH 粒子（UndeadLordRoleData:498）。
    'undead_lord': [
        ('form', 'stage',
         (2, 1, 'add:b:4,3 hold:a:bone_staff face:a:b hit:b die:b count:3:6'),
         (4, 2, 'add:b:4,3 face:a:b right wait:20 mob:noellesroles/undead:4,3 count:2:6')),
        ('skill', 'stage',
         (6, 3, 'add:b:5,3 face:a:b key line:a:b:red:40 wait:20 outline:b:ffffff wait:16 outline:b:off'),
         (8, 4, 'key wait:20 mark:a mob:noellesroles/undead:3,4 timer:60'),
         (10, 5, 'at:a:2,3 mob:noellesroles/undead:5,4 wait:20')),
        ('skill', 'stage',
         (12, 6, 'add:b:4,3 hold:a:bone_staff face:a:b left:bone_staff hit:b wait:20'),
         (14, 6, 'face:a:b left:bone_staff hit:b wait:20 die:b'),
         (17, 'Every 5 successful infection injections (Bone Staff or Wraith hit) grant you 25 coins.',
          'money:25 count:5:5'),
         (20, 8, 'money:-120 fx:witch:a timer:15 wait:30'),
         (21, 9, 'money:-200 mark:a mob:noellesroles/undead:3,3 mob:noellesroles/undead:4,3 timer:45')),
    ],
    # VeteranKnifeHandler（14 格内他人持武器每局一次发军刀）、VeteranDashC2SPacket（持刀位移约 2 格、冷却 60 秒）、
    # VeteranKnifeLeftClickMixin（不能左键击退、触发小丑疯狂模式不消耗次数）。
    'veteran': [
        ('skill', 'stage',
         (6, 4, 'at:a:1,3 hold:a:sp_knife inventory:sp_knife'),
         (2, 2, 'face:a:5,3 key glide:a:3,3:10'),
         (3, 3, 'add:c:4,3 face:a:c left:sp_knife hit:a alert:c wait:20'),
         (4, 6, 'left:sp_knife hit:c wait:20')),
    ],
    # TMMRoles.VIGILANTE：开局左轮手枪；误杀平民由引擎反噬致死。
    'vigilante': [
        ('combat', 'stage',
         (2, 1, 'add:b:5,3 hold:a:trainmurdermystery/revolver inventory:trainmurdermystery/revolver face:a:b'),
         (3, 2, 'face:a:b right:trainmurdermystery/revolver line:a:b:white:24 die:b die:a')),
    ],
    # VoiceChangerRoleData（准星标记 20 秒冷却可叠加多人、对全部标记施加变声 60 秒冷却 60 秒、
    # 切换种类与等级上限 5 级）；被施加者收到广播通知。
    'voice_changer': [
        ('skill', 'stage',
         (2, 2, 'instinct add:b:5,3 add:c:4,4 outline:b:ffffff outline:c:ffffff wait:20'),
         (4, 3, 'face:a:b key wait:20 face:a:c key wait:20'),
         (6, 4, 'key outline:b:ff66aa outline:c:ff66aa wait:30 broadcast'),
         (8, 5, 'next wait:20 next wait:20')),
    ],
    # VoodooDeathHandler（被带击杀标记死亡时强制杀死绑定者，无视护盾/无敌）、
    # ModPacketsReciever 的巫毒选人包（角色界面选人绑定，共享技能冷却 15 秒）。
    'voodoo': [
        ('skill', 'stage',
         (2, 1, 'add:b:5,3 add:c:4,4 select wait:26 mark:b outline:b:8800ff hold:c:trainmurdermystery/knife face:c:a'),
         (2, 1, 'hit:c die:a line:a:b:red:30 die:b wait:20 outline:b:off'),
         (3, 2, 'walk:c:3,4:16')),
        ('defense', 'stage',
         (4, 3, 'add:b:5,3 add:c:4,4 select wait:26 mark:b shield:0:1 hold:c:trainmurdermystery/knife face:c:a hit:c outline:a:ffffff wait:20 outline:a:off')),
    ],
    # ModPacketsReciever.VULTURE_PACKET：技能键吃 10 格内真实尸体（待复活尸体拒绝）、每次 +40 tick 缓慢 II、
    # 达到数量后随机转职杀手并把金币改成 40%+150（HOGLIN 转化音效；panel 仅示意随机杀手）。
    'vulture': [
        ('skill', 'stage',
         (3, 2, 'add:b:5,3 die:b face:a:b key count:1:2 wait:30 outline:b:ffffff wait:16 outline:b:off'),
         (4, 3, 'instinct wait:20'),
         (5, 4, 'mood:70:60 wait:20'),
         (6, 5, 'add:c:4,4 die:c key count:2:2 panel:stalker'),
         (8, 6, 'money:150 walk:a:3,3:16')),
    ],
    # WaiterRole（托盘识别真假毒、单次最多拿 3 份、强制喂食并完成吃喝任务、祛毒试剂清真假毒不动护盾、
    # 弱效护盾试剂给食用者 20 秒弱效护盾）。
    'waiter': [
        ('support', 'stage',
         (4, 1, 'add:b:4,3 hold:a:lingshi face:a:b right:lingshi hold:a:- success:b'),
         (5, 2, 'inventory:lingshi,lingshi,lingshi'),
         (7, 3, 'add:b:4,3 hold:a:lingshi face:a:b right:lingshi hold:a:- wait:20'),
         (8, 4, 'hold:a:- success:b wait:20'),
         (9, 6, 'hold:a:tray_purifying_reagent face:a:b right:tray_purifying_reagent hold:a:- alert:b wait:20'),
         (2, 7, 'hold:a:trainmurdermystery/weak_defense_vial face:a:b right:trainmurdermystery/weak_defense_vial hold:a:- shield:0:1 timer:20')),
    ],
    # WarlockRoleData（窃取发肤 8 格、整局每人一次并发送 SOUL 粒子；蚀骨之咒 45 秒、隔离/缓慢/扣 30% 心情、
    # 目标在诅咒期间死亡给 40 金币；领域展开 60 秒冷却 25 秒、被拉入者杀死施术者即刻破界）。
    'warlock': [
        ('skill', 'stage',
         (1, 1, 'add:b:4,3 face:a:b key wait:20'),
         (2, 1, 'face:a:b key fx:soul:b alert:b wait:30'),
         (4, 2, 'next wait:20 key face:a:b mood:80:50 alert:b add:c:4,4 die:c money:40')),
        ('domain', 'stage',
         (6, 3, 'add:b:5,3 face:a:b select wait:26 mark:b fog:6b6f76 line:a:b:white:30 timer:25'),
         (7, 4, 'add:c:4,4 hold:b:trainmurdermystery/knife face:b:a hit:b die:a fog:ffffff')),
    ],
    # WatcherRoleData（宁静姿态自带一次性护盾、切换姿态 30 秒冷却、愤怒失去护盾并解锁杀手能力）；
    # 持枪好人打破宁静护盾时掉落其左轮；宁静姿态亲手杀人立刻死亡。
    'watcher': [
        ('skill', 'stage',
         (10, 1, 'shield:0:1 add:b:5,3 face:a:b inventory:trainmurdermystery/lockpick'),
         (2, 3, 'add:c:4,4 hold:c:trainmurdermystery/revolver face:c:a shield:1:0 item:trainmurdermystery/revolver:4,4 mark:4,4 hold:c:- wait:24 clear:item_1'),
         (3, 4, 'outline:a:ffffff wait:20 outline:a:off'),
         (4, 5, 'key wait:20'),
         (5, 6, 'glide:a:4,3:14'),
         (6, 7, 'add:b:4,3 hold:a:trainmurdermystery/knife face:a:b left:trainmurdermystery/knife hit:a die:b die:a')),
        ('task', 'stage',
         (8, 2, 'add:b:4,3 hold:a:trainmurdermystery/knife right:trainmurdermystery/knife wait:20 money:25 success:a')),
    ],

    # ==================== 原 part14_07.py ====================
    # WatchmanRoleData.ringBell、useGong/useBang/strikeBang/serverTick；WatchmanRole.getShopEntries（SteppedPriceShopEntry，+25）。
    # GongItem/BangItem 都是右键一次性道具；ModEffects.ENTER_DREAM。
    'watchman': [
        ('skill', 'carriage',
         ('2+3', 2, 'add:b:4,3 add:c:4,4 face:a:b key sound:block.bell.use timer:15 wait:16 outline:b:ffffff outline:c:ffffff wait:16 outline:b:off outline:c:off timer:0')),
        ('tools', 'stage',
         ('4+5', '4+5', 'add:b:4,3 add:c:5,4 face:a:b hold:a:gong inventory:gong right:gong hold:a:- sound:block.bell.resonate alert:b success:c timer:10 wait:16 timer:0'),
         (6, 6, 'add:d:5,3 face:a:b hold:a:bang right:bang hold:a:- sound:block.note_block.basedrum timer:10 wait:20 sound:block.bell.use wait:20 sound:block.bell.use wait:20 sound:block.bell.use wait:20 sound:block.bell.use wait:20 sound:block.bell.use timer:0')),
        ('trade', 'stage',
         (7, 7, 'money:-100 inventory:gong wait:16 money:-125 inventory:gong')),
        ('support', 'room',
         (8, 9, 'add:b:4,3 face:b:a pose:b:sleeping mood:45:95 wait:16 pose:b:standing walk:b:5,3:8 success:b')),
    ],

    # WaterGhostRoleData.useSkill/serverTick/isInWater/buyRain；RiptideTridentMixin.noellesroles$resolveRiptideHits（击杀与30秒冷却）。
    # NRDeathEvents.registerDeathEvents（三叉戟掉为左轮）；RoleShopHandler.initializeWaterGhostShop（开锁器、下雨）。
    'water_ghost': [
        ('movement', 'water',
         ('2+3', '1+2', 'pose:a:swimming glide:a:3,3:12'),
         (4, 3, 'hold:a:minecraft/trident inventory:minecraft/trident')),
        ('skill', 'water',
         (7, 5, 'key sound:entity.dolphin.play timer:10 glide:a:3,4:8 wait:16 timer:0')),
        ('combat', 'water',
         (5, 4, 'add:b:4,3 add:c:4,2 face:a:c hold:a:trainmurdermystery/knife hit:a wait:8 hold:a:minecraft/trident face:a:b right:minecraft/trident glide:a:4,3:8 die:b alert:c throw:a:c:minecraft/trident die:c'),
         (9, 6, 'timer:30 wait:20 timer:0')),
        ('survival', 'room',
         (12, 8, 'walk:a:3,3:16 timer:35 wait:30 timer:0 die:a')),
        ('event', 'stage',
         (13, 9, 'hold:a:minecraft/trident die:a item:trainmurdermystery/revolver:2,3 wait:16 clear:item_1 add:b:4,3 walk:b:2,3:14 face:b:2,3 hold:b:trainmurdermystery/revolver')),
        ('tools', 'stage',
         (10, 7, 'hold:a:trainmurdermystery/lockpick door:4,2 face:a:4,2 right:trainmurdermystery/lockpick open:4,2 hold:a:- success:4,2')),
    ],

    # WayfarerRoleData.startFindKiller/startPhaseTwo/startPhaseThree/registerEvents；AfterShieldAllowPlayerDeath、OnPlayerKilledPlayer、UseEntityCallback。
    # 阶段二 startPhaseThree 生成假尸并传回原位；错误目标 killPlayer(killer, wayfarer_error)。
    'wayfarer': [
        ('tools', 'stage',
         (5, 2, 'inventory:fake_knife,fake_revolver hold:a:fake_knife'),
         (6, 3, 'add:b:4,3 die:b face:a:b right:fake_knife hold:a:trainmurdermystery/knife inventory:trainmurdermystery/key,trainmurdermystery/letter success:b hold:a:-')),
        ('objective', 'stage',
         (3, 6, 'block:minecraft/white_bed:4,3 walk:a:3,3:12 face:a:4,3 pose:a:sleeping wait:20 success:a')),
        ('combat', 'stage',
         (8, 4, 'add:b:4,3 face:a:b hold:a:trainmurdermystery/knife hit:a die:b')),
        ('survival', 'stage',
         (8, 4, 'add:c:5,3 face:a:c hold:a:trainmurdermystery/knife hit:a die:c die:a')),
        ('defense', 'stage',
         (8, 4, 'add:c:5,3 face:a:c hold:a:trainmurdermystery/knife shield:0:1 hit:a die:c shield:1:0')),
        ('form', 'stage',
         (10, 5, 'add:b:4,3 die:b face:a:4,3 hold:a:trainmurdermystery/knife hit:a die:a sound:block.end_portal.spawn'),
         (11, 7, 'remove:b at:a:4,3 revive:a hold:a:fake_knife inventory:fake_knife,fake_revolver')),
    ],

    # WhiteEyesRole.registerSkill/flash（GazeRays.lookingAt）、WhiteEyesRoleData.serverTick（12秒自发光）；EyeNeedleItem.use（GazeRays.playersAlong + 失明检查）。
    'white_eyes': [
        ('skill', 'stage',
         (3, 2, 'add:b:4,3 add:c:4,5 face:b:a face:c:5,5 key sound:block.beacon.activate outline:b:ffffff fog:111111 wait:20 fog:dddddd timer:30 wait:16 timer:0')),
        ('stealth', 'carriage',
         (4, 3, 'add:b:5,3 face:b:a timer:12 wait:24 outline:a:ffffff timer:2 wait:20 outline:a:off timer:0')),
        ('combat', 'stage',
         (5, 4, 'add:b:4,3 add:c:4,5 outline:b:ffffff hold:a:eye_needle face:a:b right:eye_needle die:b sound:entity.player.attack.crit face:a:c right:eye_needle alert:c')),
        ('event', 'stage',
         (1, 1, 'block:minecraft/command_block:4,3 panel:white_eyes success:4,3')),
    ],

    # ModRolesInitialEventRegister WIND_YAOSE 技能（30格内 PlayerVolumeComponent.setVolume(600, 0.05f)，CD 120s）。
    # ModRoles 注册的 ExtraEffectRole 常驻隐身；EntityMixin 静步与无冲刺粒子；WindChargeMixin.explode + RoleShopHandler 风弹。
    'wind_yaose': [
        ('stealth', 'carriage',
         ('2+3', '2+3', 'hide:a add:b:5,3 face:b:a walk:b:4,3:14 face:b:5,3 walk:b:5,3:10')),
        ('skill', 'stage',
         ('4+5', 4, 'add:b:4,3 add:c:5,4 face:a:b face:b:a key wait:20 outline:b:ffffff outline:c:ffffff wait:16 outline:b:off outline:c:off')),
        ('tools', 'stage',
         (6, 5, 'add:b:4,3 face:a:b hold:a:minecraft/wind_charge inventory:minecraft/wind_charge right:minecraft/wind_charge throw:a:4,3:minecraft/wind_charge sound:entity.wind_charge.burst push:b:6,3:12')),
    ],

    # WitchMaidenRole.getDefaultItems/getShopEntries（DEALER_PACKAGE 改名灵社抽签，100金币，90s CD，5%/10%/40%/20%/15%）。
    # GoheiItem.use/releaseUsing（需背包有弹幕）；ModItems.DANMUKU/REIMU_GOHEI。
    'witch_maiden': [
        ('tools', 'stage',
         (3, 3, 'hold:a:reimu_gohei inventory:reimu_gohei money:-100 timer:90 wait:10 timer:0')),
        ('support', 'stage',
         (5, 5, 'hold:a:danmuku inventory:danmuku'),
         (6, 6, 'add:b:4,3 hold:a:trainmurdermystery/weak_defense_vial inventory:trainmurdermystery/weak_defense_vial')),
        ('survival', 'stage',
         (7, 7, 'glide:a:4,3:8 timer:12 wait:16 timer:0'),
         (8, 8, 'walk:a:3,3:24 timer:12 wait:16 timer:0'),
         (9, 9, 'outline:a:ff4444 alert:a timer:8 wait:20 timer:0 outline:a:off')),
    ],

    # WizardRoleData.serverTick/cycleSpell/castSelectedSpell/castStaff/onFireArrowHit/tickFireArrowMarks/usePotion/onPotionShieldBroken。
    # grantShieldTo、castFrost、castShadow、castExplosion、castBlink；WizardSpells.castFireArrow/castNineRingFireball/explode；
    # WizardStaffItem.use/releaseUsing/onServerAttack；WizardPotionItem.use；WizardShieldWidget 背包头像点击。
    'wizard': [
        ('tools', 'stage',
         (1, 1, 'inventory:wizard_staff,wizard_potion count:120:500'),
         (6, 4, 'add:b:4,3 add:c:5,5 face:a:b hold:a:wizard_staff right:wizard_staff wait:14 fx:smoke:b right:wizard_staff wait:14 fx:smoke:b right:wizard_staff wait:14 fx:smoke:b sound:entity.blaze.shoot timer:3 wait:60 timer:0 die:b'),
         (3, 2, 'count:220:500'),
         (7, 5, 'face:a:c left:wizard_staff hit:a push:c:6,5:9 sound:entity.player.attack.knockback'),
         (8, 6, 'hold:a:wizard_potion right:wizard_potion hold:a:- shield:0:1 fx:witch:a sound:block.brewing_stand.brew timer:160 wait:16'),
         (9, 7, 'walk:c:4,5:12 face:c:a hold:c:trainmurdermystery/knife hit:c hold:c:- shield:1:0 alert:a')),
        ('trade', 'stage',
         (4, 3, 'count:500:500')),
        ('skill', 'stage',
         (16, 13, 'block:minecraft/stone_bricks:4,3 block:minecraft/stone_bricks:4,2,3 next next next next key glide:a:3,3:8 fx:large_smoke:a fx:witch:3,3 sound:entity.enderman.teleport')),
        ('movement', 'stage',
         (11, 8, 'next next next next wait:10'),
         (16, 13, 'key glide:a:5,3:8 fx:large_smoke:a fx:witch:5,3 sound:entity.enderman.teleport')),
        ('domain', 'stage',
         (12, 9, 'add:b:4,3 add:c:5,4 add:d:5,2 add:e:0,5 face:a:b count:150:500 key alert:a wait:12 count:400:500 key wait:16 select wait:24 shield:0:1 success:b timer:120 wait:16 timer:0'),
         (13, 10, 'next key sound:block.glass.break fx:snowflake:b fx:snowflake:c outline:b:9fdcff outline:c:9fdcff walk:a:3,3:10 alert:b alert:c'),
         (14, 11, 'next key alert:a fog:101020 wait:12 key sound:entity.wither.ambient fx:smoke:a outline:b:333333 outline:c:333333 wait:16 fog:dddddd outline:b:off outline:c:off'),
         (15, 12, 'block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 next count:400:500 key sound:item.firecharge.use fx:lava:a wait:12 count:60:500 hold:a:wizard_staff face:a:b right:wizard_staff wait:14 line:2,2.3,3:4,2.3,3:white:24 fx:smoke:b sound:entity.generic.explode die:b die:c die:d alert:e')),
    ],

    # WraithAssassinRoleData.serverTick/tickPassiveDrain/applyLowSanNearbyPressure/applyVisibleParticles/useAssault/useWail/useManifest/buyDrain。
    # WraithAssassinRole.onPickUpItem；WraithAssassinRoleData.registerEvents（AttackEntityCallback/AllowPlayerDeathWithKiller）；RoleInstinctRegister 蓝黄框。
    'wraith_assassin': [
        ('stealth', 'carriage',
         (1, 1, 'hide:a add:b:5,3 add:c:4,4 face:b:a face:c:a item:trainmurdermystery/knife:3,4 walk:c:2,3:18 wait:8 face:c:5,3 walk:c:4,4:12')),
        ('combat', 'stage',
         (7, 4, 'add:b:4,3 add:c:3,3 face:a:b face:b:a face:c:a key glide:a:4,3:10 sound:entity.warden.sonic_boom outline:b:ff3333 wait:20 fx:dust:b alert:c timer:2 wait:40 timer:0 fx:dust:b sound:entity.warden.death die:b')),
        ('control', 'stage',
         (9, 5, 'add:b:5,3 add:c:5,4 face:a:b next wait:12 key sound:entity.warden.roar fx:dust:a outline:b:000000 outline:c:000000 sound:entity.warden.heartbeat timer:8 wait:20 timer:0 outline:b:off outline:c:off')),
        ('skill', 'stage',
         (11, 6, 'hide:a add:b:4,3 face:a:b next wait:12 next wait:12 key show:a timer:15 outline:a:ff6666 sound:entity.wither.spawn wait:20 timer:0 outline:a:off')),
        ('support', 'stage',
         (3, 2, 'add:b:4,3 face:b:a timer:10 wait:16 timer:0 fx:dust:a count:6:1000')),
        ('trade', 'stage',
         (5, 3, 'money:-60 count:25:1000 hold:a:inferior_lockpick door:4,2 face:a:4,2 right:inferior_lockpick open:4,2 timer:15 wait:16')),
        ('control', 'stage',
         (5, 3, 'add:b:4,3 add:c:5,4 face:a:b face:a:c money:-90 count:25:1000 sound:entity.warden.nearby_closest outline:b:000000 outline:c:000000 timer:30 wait:16')),
        ('vision', 'stage',
         (13, 8, 'add:b:4,3 add:c:5,3 add:d:5,4 outline:b:2c8dff outline:c:ffd84a fx:dust:a wait:20 outline:b:off outline:c:off')),
        ('survival', 'stage',
         (12, 7, 'add:b:4,3 add:c:5,3 hide:a face:c:a hold:c:trainmurdermystery/knife hit:c alert:c wait:16 show:a hit:c success:c')),
    ],

    # BounsRoles.WRITER（EggRole，专属商店 WRITER_SHOP = Items.WRITABLE_BOOK 100金币）。
    # WrittenBookMixin.use（ReadBookTask.setTimer(0)）；NRRulePredicateEvents 可丢 minecraft:written_book；NRDeathEvents.registerShouldDropOnDeath 仅 WRITTEN_BOOK。
    # PainterRoleData 检测作家在场并发画板（starrailexpress:drawing_board）。
    'writer': [
        ('tools', 'stage',
         (8, 2, 'money:-100 hold:a:minecraft/writable_book inventory:minecraft/writable_book wait:16')),
        ('support', 'stage',
         (4, 3, 'add:b:4,3 face:a:b hold:a:minecraft/written_book throw:a:b:minecraft/written_book hold:b:minecraft/written_book wait:16 success:b')),
        ('event', 'stage',
         (5, 4, 'inventory:minecraft/writable_book,minecraft/written_book hold:a:minecraft/written_book die:a item:minecraft/written_book:2,3 wait:20 clear:item_1')),
        ('bond', 'stage',
         (6, 5, 'add:b:4,3 panel:painter face:b:a success:a hold:a:starrailexpress/drawing_board inventory:starrailexpress/drawing_board')),
    ],

    # THYukariRole.registerSkills（place/break/pos1/pos2，锚点必须在空位 checkPortalPos）与 THYukariPortalManager.serverTick/createPortal/enterPortal。
    # 传送门 30s；每玩家穿越冷却 8s；PORTAL_TRAVEL；环境伤害保护 30s；仅杀手与独立中立可见（辅助仅画标记）。
    'yakumo_yukari': [
        ('skill', 'stage',
         (4, 2, 'walk:a:3,3:14 next wait:12 next wait:12 key next walk:a:5,3:18 key next key at:a:3,3 sound:block.portal.travel walk:a:2,3:12 mark:3,3 mark:5,3 timer:30 success:a'),
         (5, 3, 'wait:16 next key alert:3,3 alert:5,3 timer:0')),
        ('control', 'stage',
         (4, 2, 'add:b:2,4 walk:a:3,3:14 next wait:12 next wait:12 key next walk:a:5,3:18 key next key at:a:3,3 sound:block.portal.travel walk:a:2,3:12 mark:3,3 mark:5,3 timer:30 success:a'),
         (6, 4, 'face:b:3,3 walk:b:3,3:14 at:b:5,3 sound:block.portal.travel success:b'),
         (7, 5, 'timer:30 wait:16 timer:0'),
         (8, 6, 'add:c:4,3 face:c:5,3 walk:c:5,3:12 at:c:3,3 sound:block.portal.travel timer:8 wait:16 timer:0'),
         (9, 7, 'face:b:3,3 walk:b:4,3:12 mark:3,3 mark:5,3')),
    ],

    # YouluAnchorItem.use/scheduleWindupVFX/executeSkill（锚点 30s CD，ITEM 消耗）；YouluSmokeItem.use + YouluSmokeWaveEntity.tick（noPhysics 穿墙，4格半径 8s 失明+黑暗，总12格）。
    # YouluRoleData.useCamSkill/exitFreeCam + YouluSmokeBallEntity（20 秒、半径 7、冷却 60 秒）与 YouluRoleData.serverTick。
    'youlu': [
        ('tools', 'stage',
         (2, 1, 'hold:a:youlu_anchor inventory:youlu_anchor face:a:5,3 right:youlu_anchor line:a:4,3:blue:40 wait:12 right:youlu_anchor at:a:4,3 sound:entity.enderman.teleport hold:a:- timer:30 wait:16')),
        ('control', 'stage',
         (4, 2, 'block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 add:b:4,3 add:c:5,4 add:d:6,3 face:a:b hold:a:youlu_smoke right:youlu_smoke hold:a:- sound:block.fire.extinguish line:a:6,3:white:40 outline:b:000000 outline:c:000000 outline:d:000000 fog:000000 timer:8 wait:20 timer:0 fog:dddddd outline:b:off outline:c:off outline:d:off')),
        ('skill', 'stage',
         (7, 3, 'add:b:4,3 face:a:4,3 key wait:12 line:a:4,3:blue:20 mark:4,3 key sound:block.fire.extinguish fog:000000 zone:4,3:2 outline:b:000000 timer:20 wait:20 timer:0 fog:dddddd outline:b:off')),
        ('trade', 'stage',
         (8, 4, 'inventory:zero_one_five_gun,trainmurdermystery/knife,area_blackout,trainmurdermystery/timed_grenade,trainmurdermystery/psycho_mode,trainmurdermystery/lockpick')),
    ],

    # ZhangAngelRoleData.serverTick/tickSwallow/swallowElectricity/flickerNearbyLights/spawnSwallowFx/tickDarknessStealth/useLightning/strikeLightning。
    # useMergeElectricity/handleManualLampToggle/applyManualToggleCharge/exitLampMerge；isLampBlock；TMMSounds.BLOCK_LIGHT_TOGGLE；ParticleTypes.ELECTRIC_SPARK。
    'zhang_angel': [
        ('support', 'stage',
         (3, 2, 'add:b:4,3 add:c:5,4 count:1:10 wait:16 count:10:10 fx:electric_spark:a sound:block.amethyst_block.chime timer:10 wait:16 timer:0')),
        ('stealth', 'corridor',
         (5, 3, 'add:b:5,3 fog:000000 hide:a walk:a:4,3:8 die:b timer:8 wait:16 fog:dddddd show:a')),
        ('skill', 'stage',
         (7, 4, 'add:b:4,3 face:a:b count:10:10 money:-100 key sound:entity.lightning_bolt.thunder fx:electric_spark:b outline:b:ffcc44 wait:12 walk:b:5,3:20 outline:b:off')),
        ('form', 'stage',
         (9, 5, 'block:minecraft/redstone_lamp:4,2,3 face:a:4,2,3 key hide:a timer:15 wait:16 left wait:8 right wait:8 fx:electric_spark:4,2,3 sound:starrailexpress/block.light.toggle success:4,2,3 count:1:10 wait:16 timer:0 show:a')),
    ],
}
