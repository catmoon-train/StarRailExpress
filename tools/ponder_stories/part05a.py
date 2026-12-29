"""分组 B 上半：缩放场地与等待时间；只用通用演员，连线表示视线、选取或行动路线。"""

STORIES = {
    # THDoremyRole.onKill、AbilityHandler 的选人分支、DoremyRoleData.tryDream / restoreSmoothly、DoremyGhostItem。
    'doremy_sweet': [
        ('skill', 'carriage',
         (2, 2, 'add:b:5,3 face:a:b select wait:26 mark:b money:-180 timer:15'),
         (3, 3, 'walk:b:3,3:26 face:b:a wait:12 walk:b:3,4:12'),
         (4, 4, 'timer:0 line:b:5,3:blue:32 glide:b:5,3:20 success:b')),
        ('tools', 'stage',
         (6, 7, 'add:b:3,3 add:c:5,4 hold:a:trainmurdermystery/knife face:a:b hit:a die:b money:-60 inventory:doremy_ghost'),
         (8, 9, 'hold:a:doremy_ghost face:a:c throw:a:4,4:doremy_ghost item:doremy_ghost:4,4 walk:c:4,4:14 clear:item_1 hold:c:doremy_ghost'),
         (7, 8, 'mark:c wait:14 hold:c:- timer:5 walk:c:2,4:20 wait:16 glide:c:4,4:14')),
        ('survival', 'corridor',
         (7, 8, 'hold:a:doremy_ghost right:doremy_ghost wait:24 hold:a:- mark:a timer:5 walk:a:4,3:20 wait:18 glide:a:2,3:16')),
    ],
    # DreadlordRole.registerSkill、DreadlordRoleData.tickGaze / tickDark / enterKilling、ReaperScytheItem.swing。
    'dreadlord': [
        ('vision', 'stage',
         (9, 2, 'add:b:5,3 add:c:4,5 face:a:b line:2,2.5,3:5,2.5,3:white:60 wait:60 face:b:c face:c:b add:d:0,5 hide:d skin:d:b skin:b:c skin:c:d money:20 timer:10'),
         (5, 5, 'walk:c:3,4:18 face:c:a hit:c alert:a timer:3 wait:18')),
        ('movement', 'corridor',
         (4, 4, 'at:a:1,3 add:b:5,3 next wait:12 key hide:a fx:squid_ink:a line:a:4,3:white:26 glide:a:4,3:12 fx:squid_ink:a alert:b timer:1 wait:20 key show:a walk:b:5,4:12')),
        ('combat', 'stage',
         (11, 3, 'add:b:4,2 add:c:4,4 add:d:0,3 face:a:4,3 key size:a:1.5 fx:squid_ink:2,2,3 money:-100 timer:22.5'),
         (6, 6, 'hold:a:reaper_scythe right:reaper_scythe wait:20 hit:a line:4,2,2:4.6,2,3:red:24 line:4.6,2,3:4,2,4:red:24 wait:5 die:b die:c face:d:a timer:8.5')),
    ],
    # DreamAxeItem.onServerAttack、DreamRoleData.onKillFeedback / tickFearAura / tickBoat、DreamWineItem、DreamPickaxeItem。
    # 商店注册用 dream_pickaxe；英文原介绍含旧标价，改用不带标价的对应操作句。
    'dream': [
        ('combat', 'stage',
         (2, 1, 'add:b:3,3 hold:a:dream_axe face:a:b wait:20 left:dream_axe hit:a push:b:4,3:9 hp:20:11'),
         (8, 'Wait for a full charge. A normal hit deals 9 damage. Right-click to jump, then strike on the way down for 12.', 'walk:a:3,3:12 right:dream_axe glide:a:3,2.4,3:9 glide:a:3,1.6,3:5 left:dream_axe hit:a hp:11:0 glide:a:3,3:4'),
         (6, 3, 'die:b fx:dust:4,2,3 sound:entity.player.hurt_sweet_berry_bush')),
        ('stealth', 'carriage',
         (4, 2, 'add:b:5,3 face:b:a key sound:block.brewing_stand.brew hold:a:dream_wine wait:18 right:dream_wine wait:30 hold:a:- hide:a timer:5 walk:a:4,3:20 hit:b wait:22 show:a')),
        ('form', 'stage',
         (9, 'Buying the mask starts Rampage with a shield. Only observers with a clear view suffer fear. A falling axe strike now deals 20 damage.', 'add:b:4,3 add:c:4,5 block:minecraft/stone_bricks:3,4 block:minecraft/stone_bricks:3,2,4 face:b:a face:c:a inventory:dream_mask fx:dust:2,2,3 shield:0:1 line:b:a:red:32 line:c:3,4:white:32 alert:b hold:a:dream_axe right:dream_axe glide:a:2,2.4,3:9 glide:a:2,1.6,3:6 left:dream_axe hit:a glide:a:2,3:5 hp:20:0 die:b fx:dust:4,2,3 sound:entity.player.hurt_sweet_berry_bush')),
        ('tools', 'stage',
         (10, 'Right-click a locked door to unlock it. Sneak and right-click to pry even a reinforced door open, making a loud noise.', 'door:2,2 door:4,2 hold:a:dream_pickaxe face:a:2,2 right:dream_pickaxe open:2,2 wait:20 walk:a:4,3:20 face:a:4,2 pose:a:crouching shiftRight:dream_pickaxe sound:block.anvil.land open:4,2 pose:a:standing timer:50'),
         (11, 'Place the boat to pull nearby players aboard. They cannot dismount until it disappears after 10 seconds.', 'add:b:1,4 hold:a:dream_boat face:a:3,4 right:dream_boat mob:boat:3,4 glide:b:3,1.45,4:12 pose:b:crouching timer:10 wait:38 clear:mob_1 pose:b:standing at:b:3,4 walk:b:1,4:18'),
         (12, 'Buying Area Lights Out immediately cuts the lights within 30 blocks.', 'zone:a:2 fog:161830')),
    ],
    # ModMeetingRoles.DUMMY_BIRD、FakeKnifeItem / FakeRevolverItem.use、ModMeetingRoleEvents 的收票倍率；两票折三票。
    'dummy_bird': [
        ('stealth', 'carriage',
         (10, 6, 'add:b:5,3 inventory:fake_knife,fake_revolver face:a:b hold:a:fake_knife right:fake_knife wait:22 hold:a:fake_revolver right:fake_revolver walk:b:4,3:16'),
         (7, 4, 'hold:a:- instinct walk:b:4,4:12 face:a:b'),
         (8, 5, 'face:b:a walk:a:1,3:16')),
        ('event', 'stage',
         (11, 7, 'add:b:4,2 add:c:4,4 face:b:a face:c:a line:b:a:blue:54 wait:20 line:c:a:blue:34 wait:18 count:3:3')),
    ],
    # EchoListenerRoleData.revealNoisyPlayers / spreadFear / useSonicWave / serverTick；声波用真实音效，不生造粒子。
    'echo_listener': [
        ('vision', 'stage',
         (3, 2, 'fog:111426 add:b:5,3 add:c:5,5 hide:c hide:b wait:14 show:b walk:b:4,3:12 line:b:a:white:30 outline:b:ffffff face:a:b'),
         (7, 4, 'walk:b:3,3:35 face:b:a mood:90:75'),
         (5, 3, 'key sound:entity.warden.sonic_boom line:2,2.3,3:3,2.3,3:blue:32 money:-50 timer:12 walk:b:4,3:40 outline:b:off')),
        ('survival', 'room',
         (8, 5, 'walk:a:4,3:24 timer:5 wait:18 money:5'),
         (9, 6, 'add:b:5,3 hold:b:trainmurdermystery/knife face:b:a hit:b die:a timer:60 wait:34 at:a:2,3 revive:a walk:a:3,3:14')),
    ],
    # ArrowMixin.onHitEntity / 命中方块分支、NRDeathEvents 的弓弩掉落。介绍写半径六格，代码用 inflate(8)，不按舞台格数标范围。
    'elf': [
        ('vision', 'stage',
         (4, 1, 'at:a:1,3 hold:a:minecraft/bow add:b:5,3 add:c:5,5'),
         (6, 2, 'inventory:minecraft/crossbow,minecraft/tipped_arrow,minecraft/spectral_arrow block:minecraft/stone_bricks:4,4 block:minecraft/stone_bricks:4,2,4'),
         (9, 4, 'face:a:b right:minecraft/bow wait:20 shoot:a:b:minecraft/spectral_arrow hold:a:minecraft/bow outline:b:ffffff wait:22 face:a:4,4 right:minecraft/bow wait:20 shoot:a:4,2,4:minecraft/spectral_arrow hold:a:minecraft/bow zone:4,4:1 count:3:3')),
        ('combat', 'carriage',
         (8, 3, 'add:b:5,3 hold:a:minecraft/bow face:a:b right:minecraft/bow wait:22 shoot:a:b:minecraft/tipped_arrow hold:a:minecraft/bow die:b'),
         (2, 7, 'timer:1 inventory:minecraft/bow,minecraft/crossbow wait:20 hold:a:minecraft/crossbow')),
        ('survival', 'stage',
         (10, 5, 'add:b:5,3 hold:a:minecraft/bow face:a:b right:minecraft/bow wait:20 shoot:a:b:minecraft/tipped_arrow die:b wait:10 die:a'),
         (11, 6, 'item:trainmurdermystery/revolver:2,4 mark:2,4 wait:32 clear:item_1')),
    ],
    # EmbalmerRoleData.triggerMasquerade、EmbalmerPaletteManager.activate、EmbalmerVoiceSwapManager.swap。
    # 隐藏的替身仅暂存通用外观；描边代替染色，语音互换只连线、不交换位置。英文旧介绍缺后两项。
    'embalmer': [
        ('stealth', 'stage',
         (2, 2, 'add:b:4,2 add:c:4,4 instinct face:a:b'),
         (4, 3, 'add:d:0,5 hide:d skin:d:a key skin:a:b skin:b:c skin:c:d timer:30 walk:b:5,2:14 walk:c:3,4:12 wait:20 skin:d:a skin:a:c skin:c:b skin:b:d')),
        ('skill', 'stage',
         (9, 'Switch to the Palette with the skill-switch key.', 'add:b:3,4 add:c:1,2 add:d:6,3 next face:a:b'),
         (6, 'Activate Palette to tint players and bodies within 8 blocks in random colors for 3 minutes. Cooldown: 60 seconds.', 'key zone:a:2 outline:a:ca2d99 outline:b:16bc88 outline:c:c78615 timer:180 walk:b:4,4:16')),
        ('bond', 'room',
         (8, 'In your inventory, click two portraits in turn to swap their voices for 120 seconds. Cooldown: 60 seconds.', 'add:b:4,2 add:c:4,4 select wait:20 mark:b wait:16 mark:c wait:15 timer:120 line:4,2.4,2:4,2.4,4:blue:50 line:4,2,4:4,2,2:green:50 face:b:c face:c:b')),
    ],
    # ReinforcementItem.useOn / consumeReinforcement、AlarmTrapItem.triggerAlarmTrap、LockItem.useOn；隐形工具仅画操作图标。
    'engineer': [
        ('defense', 'stage',
         (5, 4, 'door:2,2 add:b:2,1 face:a:2,2 right:reinforcement mark:2,2 hold:b:trainmurdermystery/crowbar face:b:2,2 wait:16 hit:b alert:2,2 wait:22 hit:b open:2,2'),
         (6, 5, 'door:4,2 walk:a:4,3:18 face:a:4,2 right:alarm_trap sound:block.tripwire.attach walk:b:4,1:20 face:b:4,2 hit:b open:4,2 sound:block.bell.use sound:block.note_block.bell alert:4,2')),
        ('tools', 'stage',
         (7, 6, 'door:2,2 add:b:2,1 face:a:2,2 hold:a:lock right:lock hold:a:- mark:2,2 hold:b:trainmurdermystery/lockpick face:b:2,2 hit:b wait:24 alert:b'),
         (8, 7, 'pose:a:crouching shiftRight:reinforcement wait:16 inventory:lock pose:a:standing'),
         (3, 3, 'hold:a:master_key_p right:master_key_p open:2,2')),
    ],
    # Entity303Role.stealFace / rejectsHarm、Entity303RoleData.shatter / endDisguise、PeelBladeItem.use。先认脸，后验伤。
    'entity_303': [
        ('stealth', 'stage',
         (3, 2, 'add:b:5,3 add:f:0,5 hide:f hold:a:peel_blade hold:b:trainmurdermystery/revolver face:b:6,3 face:a:b key fx:witch:2,2,3 skin:a:b hold:a:trainmurdermystery/revolver timer:18'),
         (5, 4, 'face:b:a line:5,2.5,3:2,2.5,3:red:28 wait:12 skin:a:f hold:a:peel_blade outline:a:ffffff timer:12')),
        ('combat', 'stage',
         (6, 5, 'add:b:4,3 face:b:5,3 face:a:b hold:a:peel_blade right:peel_blade alert:b walk:b:4,4:12'),
         (3, 2, 'add:f:0,5 hide:f face:a:b key fx:witch:2,2,3 skin:a:b hold:a:- timer:18 wait:32 skin:a:f hold:a:peel_blade'),
         (7, 6, 'walk:a:3,4:15 face:a:b right:peel_blade hit:a die:b outline:a:ffffff timer:15')),
    ],
    # EntityNullRole.registerSkill、EntityNullRoleData.finishErase / pay / selfErase、NullItemEraserItem、VoidStepItem。
    # 普通抹除经 CommandBlockCombat.tryKill 留尸，自爆才是无尸清除。锁定期间以魂火标记。
    'entity_null': [
        ('skill', 'stage',
         ('蓄力时目标绕到墙后，抹除失败。', 'If the target breaks line of sight during the wind-up, Erase fails.', '蓄力時目標繞到牆後，抹除失敗。', 'add:b:5,3 block:minecraft/stone_bricks:4,4 block:minecraft/stone_bricks:4,2,4 face:a:b key fx:soul_fire_flame:b walk:b:5,5:21 line:a:4,4:red:28 count:2:2'),
         (3, 3, 'walk:b:5,3:25 hold:a:trainmurdermystery/lockpick face:a:b key fx:soul_fire_flame:5,2,3 wait:25 sound:entity.wither.shoot die:b hold:a:- count:1:2')),
        ('movement', 'corridor',
         (2, 2, 'at:a:1,3 item:trainmurdermystery/revolver:2,3 walk:a:3,3:42'),
         (4, 4, 'next wait:12 key fog:171927 timer:6 walk:a:5,3:12 clear:item_1')),
        ('tools', 'stage',
         (7, 'Right-click the eraser to delete the nearest dropped stack within 8 blocks. A miss keeps the eraser.', 'hold:a:null_item_eraser right:null_item_eraser alert:a wait:20 item:trainmurdermystery/knife:3,4 item:trainmurdermystery/revolver:5,4 face:a:3,4 right:null_item_eraser clear:item_1 hold:a:- wait:24 clear:item_2'),
         (8, 7, 'hold:a:void_step face:a:5,3 right:void_step at:a:5,3 fx:portal:5,2,3 fog:15141e timer:3')),
        ('combat', 'stage',
         (5, 5, 'add:b:3,3 add:c:6,5 item:trainmurdermystery/knife:2,4 next wait:14 next wait:16 face:b:a hit:b wait:4 key zone:a:1 fx:explosion_emitter:2,2,3 clear:item_1 vanish:b vanish:a walk:c:5,5:12')),
    ],
    # Error404Role.tickAim / finishAssimilation / handleAction / remoteDetonate / tickZones、Error404Client 的烟墨和僵尸声。
    # 原地转换用真实实体；终端小地图用通用演员演路线。追击仅跟随，不攻击。按服务端逻辑直接付费引爆。
    'error_404': [
        ('skill', 'stage',
         (4, 2, 'add:b:5,3 face:a:b line:2,2.5,3:5,2.5,3:white:100 timer:5 wait:100 fx:reverse_portal:5,2,3 face:a:1,4 timer:15'),
         (5, 3, 'count:1:2 fx:reverse_portal:b'),
         (18, 4, 'vanish:b mob:noellesroles/error404_puppet:5,3'),
         (14, 13, 'fx:smoke:5,2,3 fx:squid_ink:5,2,3 sound:entity.zombie.ambient wait:42 clear:mob_1')),
        ('control', 'stage',
         (6, 5, 'at:a:1,2 add:b:2,4 add:c:6,2 block:minecraft/stone_bricks:3,4 block:minecraft/stone_bricks:3,2,4 key wait:20 mark:a hold:a:error_terminal timer:20'),
         (7, 6, 'fx:smoke:b mark:b right line:b:5,4:blue:40 glide:b:5,4:24 left line:b:c:white:38 walk:c:5,2:12 glide:b:5,3:12 face:b:c'),
         (8, 7, 'right:error_terminal wait:12 mark:b fx:squid_ink:b')),
        ('domain', 'stage',
         (6, 5, 'at:a:1,3 key wait:20 hold:a:error_terminal add:b:4,3 add:c:5,4 add:d:3,4 block:minecraft/stone_bricks:4,2 fx:smoke:b'),
         (13, 12, 'mark:b money:-50 wait:14 hide:b fx:explosion_emitter:4,2,3 sound:entity.generic.explode zone:4,3:1'),
         (10, 9, 'fx:reverse_portal:4,3 walk:d:1,4:12 wait:8 block:minecraft/air:4,2 vanish:c'),
         (12, 10, 'timer:30 wait:32 block:minecraft/stone_bricks:4,2 success:4,2')),
    ],
    # AbilityHandler 两个入口、ModPacketsReciever 强制答题结算、ModItems.ExamplerPsychoItemStack。
    # 全员冷却介绍写 240 秒，服务端设 180 秒；保留介绍，不另画数值。答题失败先计能量再检查抵扣，演示无钱的第三次失败。
    'exampler': [
        ('skill', 'room',
         (2, 3, 'add:b:4,3 face:a:b select wait:26 money:-100 mark:a mark:b face:b:a'),
         (3, 4, 'alert:b wait:16 money:-100 walk:b:4,4:12'),
         (6, 9, 'timer:90 alert:a')),
        ('event', 'stage',
         (5, 7, 'add:b:5,2 add:c:5,4 add:d:2,5 key money:-300 mark:a mark:b mark:c mark:d'),
         (7, 10, 'count:2:3 wait:20 alert:c die:c count:3:3'),
         (8, 11, 'hold:a:trainmurdermystery/psycho_mode count:0:3'),
         (9, 12, 'inventory:trainmurdermystery/psycho_mode wait:20 hold:a:- panel:exampler')),
    ],
    # ExecutionerRoleData.assignRandomTarget / registerBackfireEvent / startFrenzy / registerFrenzyCooldownEvent、InstinctManager。
    'executioner': [
        ('combat', 'stage',
         (3, 3, 'add:b:5,2 add:c:5,4 hold:a:trainmurdermystery/revolver outline:b:0000ff face:a:b'),
         (4, 4, 'face:a:c right:trainmurdermystery/revolver line:2,2.3,3:5,2,4:white:20 walk:c:4,4:14 face:a:b'),
         (2, 2, 'right:trainmurdermystery/revolver line:2,2.3,3:5,2,2:red:20 outline:b:off die:b wait:16 outline:c:0000ff face:a:c')),
        ('trap', 'stage',
         (5, 5, 'add:b:5,2 add:c:5,4 outline:b:0000ff hold:a:trainmurdermystery/grenade face:a:5,3 right:trainmurdermystery/grenade throw:a:5,3:trainmurdermystery/grenade wait:18 zone:5,3:1 outline:b:off die:b walk:c:3,4:20 outline:c:0000ff')),
        ('form', 'carriage',
         (8, 6, 'add:b:5,3 add:c:4,4 outline:b:0000ff hold:a:trainmurdermystery/revolver fx:flame:a fx:soul_fire_flame:a face:a:c right:trainmurdermystery/revolver line:a:c:red:24 die:c fx:totem_of_undying:a fx:portal:a wait:22 face:a:b right:trainmurdermystery/revolver line:a:b:red:24 outline:b:off die:b')),
    ],
    # FakeSteveApparitionLifecycle.tick、FakeSteveDirector.replace / tickInfections / tryReviveDeadPlayer。
    # 以通用替身表示幻影，身份变化只用面板和同色描边，不套人物皮肤；感染原地复活与概率回房分开。
    'fake_steve': [
        ('event', 'graveyard',
         (12, 3, 'add:b:4,3 die:b walk:a:3,3:14 mood:70:25 face:a:b'),
         (6, 2, 'timer:120 add:c:5,2 face:a:c line:a:c:white:30 wait:30 face:a:1,3 hide:c panel:fake_steve'),
         (7, 4, 'outline:a:ae554e walk:a:1,3:24 face:a:3,3')),
        ('form', 'stage',
         (7, 4, 'add:b:5,3 outline:a:ae554e face:a:b walk:a:4,3:20'),
         (8, 5, 'hit:a die:b wait:8 revive:b outline:b:ae554e walk:b:5,5:16')),
        ('survival', 'room',
         (9, 7, 'at:a:4,3 add:b:5,3 face:b:a hold:b:trainmurdermystery/knife hit:b die:a timer:35 wait:36 at:a:2,3 revive:a panel:fake_steve outline:a:ae554e')),
    ],
}
