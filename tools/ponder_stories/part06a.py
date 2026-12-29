"""快递到疫使。舞台缩短距离、压缩等待，计时以三语介绍为准。"""

STORIES = {
    # DeliveryBoxItem.use 打开双人窗口；PostmanScreenHandler.TradeSlot.mayPlace 允许收纳袋。NewspaperItem.use 打开报纸。
    'hatate': [
        ('trade', 'carriage',
         (2, 1, 'add:b:5,3 hold:a:delivery_box face:a:1,3 right:delivery_box alert:1,3 wait:60 face:a:b walk:a:3,3:16 right:delivery_box face:b:a inventory:minecraft/bundle'),
         (4, 3, 'hold:a:minecraft/bundle wait:14 hold:a:- item:minecraft/bundle:4,3 wait:20 clear:item_1 hold:b:minecraft/bundle success:b')),
        ('tools', 'room',
         (3, 2, 'add:b:5,3 hold:a:newspaper right:newspaper wait:24 hit:a wait:16 hold:a:- item:newspaper:3,3 walk:b:3.7,3:18 clear:item_1 hold:b:newspaper face:b:a')),
    ],
    # HengXingTiRole.triggerSkill / serverTick / teleportPlayerToRound：半径一格绕行、PORTAL、限时盾。实现上限 12，介绍为 8，仅取两人。
    # BounsHandlers 的 OnKillPlayerTriggered 在意外坠落时先传回房间并拦截死亡。
    'heng_xing_ti': [
        ('control', 'stage',
         (7, 4, 'at:a:3,3 outline:a:ffffff add:b:0,3 add:c:6,3 hold:b:trainmurdermystery/revolver key fx:portal:a shield:0:2 timer:15 at:b:2,3 at:c:4,3 glide:b:3,2:12 glide:c:3,4:12'),
         (8, 5, 'face:b:c alert:b glide:b:4,3:12 glide:c:2,3:12 fx:portal:a glide:b:3,4:12 glide:c:3,2:12 shield:2:0 timer:240 walk:c:5,2:18')),
        ('rescue', 'room',
         (9, 6, 'outline:a:ffffff add:b:3,3 fx:portal:a glide:b:3,4:14 block:minecraft/air:4,0,4 glide:b:4,0.1,4:10 wait:8 at:b:4,2 face:a:b success:b')),
    ],
    # HimRole.registerSkill；HimCombat.castVoidBlink / castSpearVolley / detonateMark。HimClientFx 自绘雷枪，白线分别画本体三发和虚影两发。
    # toggleVanish / resolveMeteor / tickDomain：隐身不攻击，陨石分内外圈，领域追击两人。仅用通用演员作虚影。
    'him': [
        ('movement', 'stage',
         (3, 2, 'at:a:1,3 add:b:1,2 add:c:5,4 face:b:a outline:b:ffffff face:a:5,3'),
         (6, 5, 'key line:1,2,3:5,2,3:white:24 at:a:5,3 add:d:1,3 skin:d:a outline:d:ccccff sound:entity.enderman.teleport timer:10'),
         (7, 6, 'push:b:1,1:8 push:c:5,5:8 outline:c:ffffff wait:24 hide:d timer:12')),
        ('combat', 'stage',
         (11, 10, 'at:a:1,2 add:b:5,3 hold:a:him_sword face:a:1,4 count:7:7'),
         (12, 11, 'key at:a:1,4 add:c:1,2 skin:c:a face:c:b face:a:b right:him_sword sound:item.trident.throw line:1,3,3.3:5,2,3:white:25 line:1,3.6,4:5,2,3:white:25 line:1,3,4.7:5,2,3:white:25 line:1,3,1.5:5,2,3:blue:25 line:1,3,2.5:5,2,3:blue:25 wait:12 push:b:5.6,3:7'),
         (13, 12, 'hide:c count:6:7 timer:6')),
        ('stealth', 'corridor',
         (5, 4, 'at:a:1,3 hold:a:him_sword add:b:5,3 face:a:b next'),
         (8, 7, 'key sound:entity.enderman.teleport hide:a at:a:4,3 mark:4,3'),
         (9, 8, 'face:b:4,3 alert:4,3 walk:a:3,3:12'),
         (10, 9, 'key show:a sound:entity.enderman.teleport timer:8')),
        ('tools', 'stage',
         (15, 14, 'at:a:1,2 add:b:5,3 add:c:2,5 face:c:a outline:c:ffffff hold:a:him_fireball face:a:b right:him_fireball hold:a:- line:5,6,3:5,1,3:red:20 wait:16 sound:entity.generic.explode'),
         (16, 15, 'zone:5,3:1 hp:20:12 push:b:6,3:9 push:c:1,5:9'),
         (4, 3, 'line:1,5,5:c:white:24 sound:entity.lightning_bolt.thunder outline:c:off')),
        ('domain', 'stage',
         (17, 16, 'at:a:3,3 add:b:2,2 add:c:5,4 hold:a:him_domain right:him_domain hold:a:- fog:231b35 zone:a:2 timer:10'),
         (18, 17, 'outline:b:ffffff outline:c:ffffff walk:b:1,2:26 line:1,5,2:b:blue:28 line:5,5,4:c:blue:28 sound:entity.lightning_bolt.thunder'),
         (19, 18, 'walk:a:4,2:8 hold:a:him_sword face:a:c right:him_sword line:4,3,2:5,2,4:white:20 line:3.4,2.5,2:5,2,4:white:20 line:4.6,2.5,2:5,2,4:white:20 timer:3')),
    ],
    # ScarletPerceptionSwordItem.onTryHurt 要求蓄满攻击并检查枪械冷却；TouhouHandlers 的死亡提醒排除凶手本人。
    'hinanawi_tenshi': [
        ('combat', 'stage',
         (5, 3, 'add:b:3,3 add:c:3,5 hold:a:scarlet_perception_sword face:a:b wait:16 left:scarlet_perception_sword hit:a sound:block.amethyst_block.break die:b face:a:c wait:12 hit:a alert:c walk:c:5,5:20')),
        ('vision', 'carriage',
         (6, 4, 'add:b:5,3 add:c:4,3 hold:b:trainmurdermystery/knife face:b:c hit:b die:c wait:10 alert:a face:a:c timer:30')),
    ],
    # AbilityHandler 漂浮可提前关；HoanMeirinFistPunchHandler.onEntityDamaged / applyShockwave 与 HoanMeirinRoleData.serverTick 独立计数。
    'hoan_meirin': [
        ('movement', 'stage',
         (3, 3, 'add:b:4,3 key timer:10 glide:a:2,3.5,3:28'),
         (4, 4, 'key glide:a:2,3:14 timer:60'),
         (10, 10, 'at:a:0,3 walk:b:6,3:18 timer:60 alert:a wait:30 timer:0 die:a')),
        ('combat', 'carriage',
         (5, 5, 'add:b:4,3 face:a:b walk:a:3,3:12 left hit:a count:1:5 wait:12 hit:a count:2:5'),
         (6, 6, 'hit:a count:3:5 wait:12 hit:a count:4:5 wait:12 hit:a count:5:5 die:b')),
        ('defense', 'stage',
         (7, 7, 'at:a:3,3 add:b:2,3 add:c:4,4 shield:0:1'),
         (8, 8, 'hold:b:trainmurdermystery/knife face:b:a hit:b shield:1:0 zone:a:1 push:b:0,3:10 push:c:5,5:10')),
    ],
    # KokoaRole.handleSkill 给原版面包写入随机食物效果；onDropItem 允许分食，serverTick 仅在咖啡师三格内刷新增益。
    'hoto_kokoa': [
        ('tools', 'carriage',
         (2, 1, 'at:a:1,3 add:b:5,3 key hold:a:minecraft/bread inventory:minecraft/bread'),
         (4, 2, 'face:a:b hold:a:- item:minecraft/bread:2,3 walk:b:2.6,3:24 clear:item_1 hold:b:minecraft/bread wait:12 hold:b:- timer:10 walk:b:5,3:10')),
        ('bond', 'stage',
         (5, 3, 'at:a:0,3 add:b:5,2 hold:b:chino_coffee face:a:b walk:a:2.5,3:30 mood:90:80 panel:kafu_chino walk:a:5,3:16 mood:80:75')),
    ],
    # InvisbleHandItem 替换旁观者看到的手持物；KnifeStabPayload.getKnifeCooldown / THHoujuuNueRole.onKill / HoujuuNueRoleData.addEffects、removeOneLayer。
    'houjuu_nue': [
        ('stealth', 'room',
         (3, 2, 'add:b:4,3 face:b:a inventory:trainmurdermystery/knife hold:a:trainmurdermystery/revolver wait:30 inventory:trainmurdermystery/revolver hold:a:trainmurdermystery/knife wait:30 inventory:trainmurdermystery/lockpick hold:a:master_key')),
        ('combat', 'stage',
         (5, 3, 'at:a:1,2 add:b:2,2 add:c:3,3 add:d:4,4 hold:a:trainmurdermystery/knife face:a:b right:trainmurdermystery/knife wait:12 hit:a die:b count:1:3'),
         (6, 4, 'walk:a:2,3:15 face:a:c right:trainmurdermystery/knife wait:12 hit:a die:c count:2:3'),
         (7, 5, 'walk:a:3,4:22 face:a:d right:trainmurdermystery/knife wait:12 hit:a die:d count:3:3 outline:a:ffffff'),
         (8, 6, 'timer:30 walk:a:2,4:24 wait:12 outline:a:off count:2:3 walk:a:1,4:17')),
    ],
    # TouhouHandlers 绑定双方；THKaguyaRole.onDeath 在非杀手击杀且伴侣存活时触发 DefibrillatorComponent。实现排除存活数 ≤5，避开临界值。
    'houraisan_kaguya': [
        ('bond', 'stage',
         (3, 3, 'add:b:4,4 face:a:b face:b:a line:a:b:red:65 panel:huziwara_no_mokou'),
         (4, 4, 'add:c:5,2 hold:c:trainmurdermystery/revolver face:c:a hit:c line:5,2,2:2,2,3:white:16 die:a mark:2,3 timer:30'),
         (7, 7, 'money:50 walk:b:3,4:16 wait:24 revive:a line:a:b:red:50')),
    ],
    # RoleInitialItems / RoleShopHandler：弓与剧毒药箭。HunterRoleData.onKill 的 400 tick 与介绍 5 秒不一致；冷却只引用介绍。
    # NRDeathEvents.handleHunterDeath 实际发给队友随机马蹄铁，不在原地生成马。
    'hunter': [
        ('combat', 'stage',
         (8, 2, 'at:a:1,3 add:b:5,3 hold:a:minecraft/bow face:a:b inventory:minecraft/bow,minecraft/tipped_arrow'),
         (4, 3, 'right:minecraft/bow wait:20 shoot:a:b:minecraft/tipped_arrow hold:a:minecraft/bow die:b count:1:3 alert:a'),
         (6, 4, 'add:c:5,1 add:d:5,5 face:a:c wait:20 shoot:a:c:minecraft/tipped_arrow hold:a:minecraft/bow die:c count:2:3 wait:24 face:a:d wait:20 shoot:a:d:minecraft/tipped_arrow hold:a:minecraft/bow die:d count:3:3 inventory:minecraft/tipped_arrow')),
        ('support', 'stage',
         (11, 7, 'add:b:4,4 add:c:5,2 add:d:1,3 hold:a:minecraft/bow hold:d:trainmurdermystery/bat face:d:a hit:d die:a wait:16 hold:b:rainbow_horseshoe hold:c:super_pig_horseshoe success:b success:c')),
    ],
    # THLostForestRoles 的本能与 THMokouRole.onDeath：换成杀手持刀袭击，伴侣守在复活点。避免按胜利句演死亡。
    'huziwara_no_mokou': [
        ('vision', 'stage',
         (2, 2, 'at:a:1,3 add:b:5,3 block:minecraft/stone_bricks:3,3 block:minecraft/stone_bricks:3,2,3 face:a:b outline:b:ffffff walk:b:5,4:18'),
         (9, 9, 'outline:b:off inventory:fake_revolver,once_revolver hold:a:fake_revolver wait:24 hold:a:once_revolver')),
        ('survival', 'carriage',
         (3, 3, 'add:b:5,3 face:a:b line:a:b:red:50 panel:houraisan_kaguya'),
         (4, 4, 'add:c:1,3 hold:c:trainmurdermystery/knife face:c:a hit:c die:a timer:30 walk:c:1,4:14'),
         (8, 8, 'money:50 mark:2,3 walk:b:3,3:22 wait:20 revive:a face:a:b')),
    ],
    # THIbarakiKasenRole.buyWolf / registerEvents / setWolfTarget：狼先待命，击杀发生后才追凶；逐格替换同一只狼的站位。
    'ibaraki_kasen': [
        ('defense', 'stage',
         ('1+2', 1, 'at:a:1,3 inventory:minecraft/wolf_spawn_egg walk:a:1,4:10 mob:wolf:1,3 timer:30 add:b:5,3 add:c:5,2'),
         (3, 2, 'hold:b:trainmurdermystery/knife face:b:c hit:b die:c wait:10 line:1,1.4,3:5,1.4,3:red:40 clear:mob_1 mob:wolf:2.5,3 wait:10 clear:mob_2 mob:wolf:4,3 alert:b'),
         (4, 3, 'walk:b:6,3:12 clear:mob_3 mob:wolf:5,3 wait:18 clear:mob_4 walk:b:6,4:12')),
    ],
    # THSuikaRole.serverTick / handleSkillBig / handleSkillSmall / onDrink。冲撞击退实现 5 秒、介绍 10 秒；只演击杀冷却内的第二撞。
    # TouhouHandlers 中缩小为 shifted 技能；酒需为 CocktailItem。冲撞的 EXPLOSION_EMITTER 只在发生击退时发送。
    'ibuki_suika': [
        ('combat', 'stage',
         (4, 4, 'at:a:1,2 add:b:3,2 add:c:5,4 key size:a:2 walk:a:2,2:22'),
         (3, 3, 'face:a:b walk:a:2.2,2:5 die:b timer:30 wait:24 walk:a:3,4:20 face:a:c walk:a:4.2,4:10 fx:explosion_emitter:5,2,4 push:c:6,4:10')),
        ('form', 'carriage',
         (5, 5, 'at:a:1,3 pose:a:crouching key size:a:0.67 pose:a:standing timer:10 walk:a:3,3:16'),
         (2, 2, 'hold:a:trainmurdermystery/mojito right:trainmurdermystery/mojito wait:28 hold:a:- timer:5 walk:a:5,3:10 wait:24 size:a:1')),
    ],
    # ImitatorRoleData.tryCopyAbility / completeEat / markCorpse / switchSlot：临时三次，永久三槽，尸体保留。高亮格代指发光尸体。
    # ImitatorSkillRegistry.executeSinger / executeGlitchRobot / executeAlchemist / executeAccountant；缓慢云粒子为 EFFECT。
    'imitator': [
        ('skill', 'stage',
         (1, 1, 'add:b:4,3 face:a:b key line:b:a:green:30 panel:singer count:3:3 timer:60'),
         ('10+11', 9, 'face:a:2,2 walk:b:4,4:10 key sound:block.note_block.bell zone:a:2 count:2:3 wait:40 walk:b:5,4:10'),
         (7, 6, 'timer:90 key alert:a walk:b:6,4:10')),
        ('tools', 'graveyard',
         (2, 2, 'add:b:3,3 add:c:5,3 hold:c:trainmurdermystery/revolver face:c:b hit:c die:b face:a:b right wait:60 mark:3,3 panel:alchemist'),
         (3, 3, 'count:1:3 face:a:2,4'),
         (4, 4, 'next panel:alchemist'),
         ('14+15', 11, 'key hold:a:hedinghong inventory:hedinghong')),
        ('control', 'stage',
         ('12+13', 10, 'at:a:3,3 add:b:1,3 face:a:3,2 key fx:effect:a zone:a:2 walk:b:2,3:30 timer:5'),
         ('16+17', 12, 'next panel:accountant wait:24 key sound:block.bell.use money:100')),
    ],
    # ModRolesInitialEventRegister、InfectedPlayerComponent.spreadVirus、RoleInstinctRegister（Color.ORANGE）、CatalystItem.use。
    # InfectedWinChecker.startMoment 刷新冷却并加速传播，技能实现 10 秒而介绍 3 秒；这里只演刷新与传播，不用胜利条件制造死亡。
    'infected': [
        ('skill', 'stage',
         (9, 5, 'at:a:1,3 add:b:3,3 add:c:5,2 add:d:5,4 face:a:b key sound:noellesroles/noellesroles.syringe_stab'),
         (5, 4, 'outline:b:ffc800 outline:c:42b500 outline:d:42b500 timer:240'),
         (13, 13, 'sound:noellesroles/noellesroles.cough pose:b:crouching wait:12 pose:b:standing'),
         (11, 7, 'timer:50 zone:b:2 wait:18 line:b:c:green:24 sound:entity.panda.sneeze outline:c:ffc800')),
        ('tools', 'carriage',
         (12, 8, 'add:b:4,3 add:c:5,4 outline:b:ffc800 hold:c:trainmurdermystery/knife face:a:c key outline:c:ffc800 panel:killer'),
         (16, 11, 'hold:a:catalyst right:catalyst hold:a:- outline:b:off die:b outline:c:off walk:c:3,4:18')),
        ('event', 'stage',
         (4, 3, 'at:a:1,3 add:b:3,3 add:c:5,3 face:a:b alert:a'),
         (7, 9, 'key sound:noellesroles/noellesroles.syringe_stab outline:b:ffc800 timer:10 wait:18 sound:entity.panda.sneeze outline:c:ffc800 wait:10 die:b die:c outline:b:off outline:c:off')),
    ],
}
