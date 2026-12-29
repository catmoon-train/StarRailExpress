STORIES = {
    # TMMRoles.CIVILIAN：无主动能力，用普通走位离开危险走廊。
    'civilian': [
        ('survival', 'corridor',
         (2, 1, 'at:a:1,3 add:b:5,3 hold:b:trainmurdermystery/knife face:b:a walk:b:4,3:15 walk:a:1,4:14 walk:a:4,4:26 success:a')),
    ],
    # ModRolesInitialEventRegister.cleaner_cleanup、H2SO4AcidItem.interactLivingEntity：清扫掉落物和溶尸是两种操作。
    'cleaner': [
        ('tools', 'corridor',
         (2, 2, 'item:minecraft/spyglass:3,3 item:minecraft/clock:4,3 walk:a:3,3:18 zone:a:2 key clear:item_1 clear:item_2 fx:smoke:3,3 fx:smoke:4,3 sound:minecraft/block.fire.extinguish')),
        ('stealth', 'graveyard',
         (4, 1, 'add:b:4,3 die:b walk:a:3,3:18 hold:a:bucket_of_h2so4 face:a:b right:bucket_of_h2so4 remove:b sound:minecraft/block.fire.extinguish')),
    ],
    # ClockmakerRoleData.useSkill / executeTimeReduction、PocketWatchItem：区分世界时间与对局计时。
    'clockmaker': [
        ('tools', 'carriage',
         (7, 8, 'hold:a:minecraft/clock wait:16 hold:a:pocket_watch right:pocket_watch timer:180')),
        ('control', 'stage',
         (2, 2, 'add:b:5,3 timer:180'),
         (9, 3, 'key money:-125 wait:24 timer:135 sound:minecraft/block.note_block.pling'),
         ('4+6', '4+6', 'timer:90 success:a success:b')),
    ],
    # CloneDoctorSessionManager.beginCopy / completeCopy / returnToSelf / createSubstitute：克隆能力，不换皮肤；替身在护盾之后结算。
    'clone_doctor': [
        ('form', 'carriage',
         (3, 2, 'add:b:5,3 face:a:b key wait:20'),
         (5, 4, 'panel:conductor hide:a timer:60 wait:24 show:a'),
         (9, 7, 'hold:a:master_key inventory:master_key,minecraft/spyglass'),
         (8, 6, 'panel:clone_doctor hold:a:- timer:30')),
        ('defense', 'room',
         (13, 10, 'at:a:2,3 add:b:4,3 block:minecraft/red_bed:2,4 inventory:minecraft/player_head money:-100 mob:noellesroles/puppeteer_body:2,4'),
         (15, 12, 'add:c:5,3 hold:c:trainmurdermystery/knife face:c:b shield:5:0 hit:c wait:12 hit:c clear:mob_1 at:b:2,4 pose:b:sleeping success:b')),
    ],
    # CommandBlockCracks.spawnOne / tryShatterWithWeapon、CommandBlockDirector.beginPreview / convertNext / fire：事件本身不分配给玩家。
    'command_block': [
        ('event', 'stage',
         (3, 3, 'at:a:2,3 mark:4,2 mob:noellesroles/command_block_crack:4,3 wait:20'),
         (4, 4, 'walk:a:3,3:15 hold:a:baton face:a:4,3 left:baton hit:a clear:mob_1 fx:poof:4,3 count:1:4'),
         (15, 12, 'add:b:4,3 face:a:b hit:a die:b count:2:4 wait:24 count:4:4 success:a')),
        ('event', 'carriage',
         ('5+6', '5+6', 'add:b:5,3 alert:b panel:abnormal timer:60'),
         (8, 8, 'wait:20 panel:conspirator outline:b:ba3030 alert:b'),
         (12, 9, 'swap:a:b alert:a')),
    ],
    # CommanderHandler.tryActiveAbility / registerChatEvent、CommanderHudRender：频道是消息权限；警长描边是另一项被动。
    'commander': [
        ('control', 'carriage',
         (2, 2, 'add:b:5,3 add:c:4,4 inventory:fake_knife,fake_revolver hold:a:fake_revolver'),
         (3, 3, 'key face:a:b success:b'),
         (4, 4, 'face:b:a success:a key')),
        ('vision', 'corridor',
         (6, 5, 'add:b:4,3 add:c:5,4 block:minecraft/iron_block:3,3 instinct outline:b:508cff wait:22 outline:b:off')),
    ],
    # ConductorRoleData.useSkill / selectDestination、RiceReceiverRegister 的钥匙处理与 LockEntityManager：锁门并不妨碍普通门演示。
    'conductor': [
        ('tools', 'carriage',
         (2, 2, 'add:b:5,3 hold:a:minecraft/spyglass face:a:b right:minecraft/spyglass mark:b'),
         (3, 3, 'door:3,3 hold:a:master_key face:a:3,3 right:master_key open:3,3'),
         (6, 6, 'door:5,4 walk:a:4,4:20 hold:a:screwdriver face:a:5,4 shiftRight:screwdriver success:5,4')),
        ('movement', 'corridor',
         ('7+8', 7, 'door:3,3 door:5,4 face:a:3,3 key money:-125 timer:5 wait:28 mark:5,4 at:a:4,4 face:a:5,4 success:a'),
         (9, 8, 'face:a:5,4 key money:-125 timer:5 alert:a money:125')),
    ],
    # ConspiratorRoleData.makeGuess / serverTick、RiceReceiverRegister：书页消耗，猜中延时死亡且现实现不留实名物证。
    'conspirator': [
        ('investigation', 'carriage',
         (3, 2, 'add:b:5,3 add:c:4,4 hold:a:conspiracy_page right:conspiracy_page select alert:b alert:c'),
         ('猜中后目标进入倒计时；死亡处只有匿名紫色特效。', 'A correct guess starts a countdown; only an anonymous purple effect appears at the death site.', '猜中後目標進入倒計時；死亡處只有匿名紫色特效。',
          'panel:conductor hold:a:- timer:10 walk:b:4,3:16 wait:20 die:b fx:witch:b')),
        ('survival', 'stage',
         (4, 3, 'add:b:5,3 hold:a:conspiracy_page right:conspiracy_page select panel:agent hold:a:- outline:a:ba55d3 alert:a'),
         (6, 5, 'add:c:4,4 hold:a:conspiracy_page right:conspiracy_page select count:1:3 hold:a:conspiracy_page right:conspiracy_page count:2:3 hold:a:conspiracy_page right:conspiracy_page count:3:3 hold:a:- die:a')),
    ],
    # IdentityScannerService.scanPortable、CoronerRoleData、PlayerBodyEntity 的验尸交互：先感知、再检查、最后验明身份。
    'coroner': [
        ('investigation', 'graveyard',
         (5, 3, 'add:b:4,3 hold:b:master_key die:b outline:b:f0f0dd'),
         ('2+4', '1+2', 'walk:a:3,3:18 face:a:b right inventory:master_key,minecraft/spyglass'),
         (8, 5, 'hold:a:portable_identity_scanner right:portable_identity_scanner panel:conductor mark:b')),
    ],
    # CourierMailItem.use、CourierMailSendC2SPacket.handle、PigeonEntity、CourierMailReplyC2SPacket.handle：实际信鸽及分项费用。
    'courier': [
        ('support', 'stage',
         (8, 1, 'add:b:5,3 hold:a:courier_mail right:courier_mail'),
         ('4+5', '2+3', 'select inventory:minecraft/spyglass money:-175 mob:noellesroles/pigeon:3,2,3'),
         (6, 4, 'hold:b:trainmurdermystery/letter hold:a:- fx:happy_villager:b walk:b:5,4:14 mob:noellesroles/pigeon:4,2,4 hold:a:trainmurdermystery/letter success:a timer:120')),
    ],
}
