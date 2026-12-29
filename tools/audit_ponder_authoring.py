# -*- coding: utf-8 -*-
"""Audit generated Ponder scenes against docs/PONDERER_SCENE_AUTHORING.md."""

import glob
import json
import math
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCENES = os.path.join(ROOT, "src", "main", "resources", "assets", "starrailexpress",
                      "ponderer", "scenes")
EXCLUDED = {"role_tutorial_bartender.json", "role_tutorial_jester.json",
            "role_tutorial_recaller.json"}
LOCALES = ("en_us", "zh_cn", "zh_tw")
BLOCKING = {"rotate_camera_y", "show_interface"}
VISUAL = {"spawn_particles", "highlight_section", "create_item_entity",
          "create_entity", "show_controls", "indicate_success",
          "indicate_redstone", "set_block"}
PARTICLE_WORDS = ("粒子", "释放", "投掷", "喷洒", "喷出", "泼洒")
# 只有明确讲技能/按键介绍时才允许放技能键帽；纯道具右键、冷却时长不算。
SKILL_INTRO_WORDS = ("技能", "按下", "施放", "释放", "按键", "主动技能", "被動技能",
                     "切换键", "切換鍵", "技能切换", "技能切換")
# 这些角色的技能键由明确的职业实现注册；介绍中的技能标题不含“技能”关键词时仍允许键帽。
# 逐条核对：Anatman/AsatyaRoleData.useForHim/useSoulReturn、GKeyRoleSkill.BROADCASTER、
# ModRolesInitialEventRegister 的指挥官与疫使技能、DreadlordRole、Dream 制酒、EntityNullRole、
# Error404Role、HimRole、KokoaRole、THSuikaRole、CockroachRole。
ABILITY_KEY_SOURCES = {
    "anatman", "asatya", "broadcaster", "commander", "dreadlord", "dream",
    "entity_null", "error_404", "him", "hoto_kokoa", "ibuki_suika", "infected",
    "southern_cockroach",
}
DEATH_WORDS = ("死亡", "死去", "致死", "杀死", "击杀", "击倒", "阵亡", "去世", "丧生", "自尽", "殉")
IMMUNE_DEATH_WORDS = ("免疫死亡", "不会死亡", "不死亡", "防止死亡", "免除死亡", "抵挡死亡",
                      "阻止死亡", "避免死亡", "无法死亡", "不会因", "不会致死", "免于死亡",
                      "无法击杀", "不能杀死", "无法致死", "不能致死", "死亡标记",
                      "不会让你轻易死亡", "从死亡的边缘", "无法被击杀", "非强制死亡",
                      # 明确取消死亡或仅引用历史/胜利目标的文字不代表本段发生死亡。
                      "抵消这次死亡", "取消这次死亡", "击杀过", "击杀目标")

# 源码里确认过的粒子。按职业分组，未列出的职业不应在场景里发射粒子。
# 依据：TMMParticles.java、各 role_data/*.java、stupid_express 客户端特效注册。
SOURCE_PARTICLES = {
    "alchemist": {"wathe:poison"},
    "arsonist": {"stupid_express:arsonist_flame", "stupid_express:arsonist_kill",
                 "stupid_express:arsonist_shot", "minecraft:flame", "minecraft:smoke"},
    "conspirator": {"minecraft:witch", "minecraft:portal", "minecraft:dragon_breath"},
    "delayer": {"minecraft:enchant"},
    "diviner": {"minecraft:soul_fire_flame", "minecraft:enchant"},
    "doctor": {"minecraft:heart"},
    "dreadlord": {"minecraft:squid_ink"},
    "dream": {"minecraft:dust"},
    "executioner": {"minecraft:flame", "minecraft:soul_fire_flame",
                    "minecraft:totem_of_undying", "minecraft:portal"},
    "ghost_eye": {"minecraft:sculk_soul"},
    "glitch_robot": {"minecraft:effect"},
    "great_detective": {"minecraft:smoke", "minecraft:enchant"},
    "ibuki_suika": {"minecraft:explosion_emitter"},
    "leather_pig": {"minecraft:cloud"},
    "loose_end": {"minecraft:portal"},
    "magician": {"minecraft:flame", "minecraft:soul_fire_flame"},
    "magic_apprentice": {"minecraft:flame", "minecraft:snowflake", "minecraft:cloud"},
    # EagleFlameClientFx:43（SMOKE/FLAME）与 EagleRole:231 的火焰特效。
    "eagle": {"minecraft:flame", "minecraft:smoke"},
    # Entity303Role:103 换脸时发送 WITCH。
    "entity_303": {"minecraft:witch"},
    # EntityNullRoleData:125/302（自爆、抹除）与 VoidStepItem:57（虚空步）。
    "entity_null": {"minecraft:soul_fire_flame", "minecraft:explosion_emitter", "minecraft:portal"},
    # Error404Client:116/118 与 Error404Role:251/459/546（烟、墨、空间、爆炸）。
    "error_404": {"minecraft:smoke", "minecraft:squid_ink", "minecraft:reverse_portal",
                  "minecraft:explosion_emitter"},
    # HengXingTiRole:68 技能传送。ImitatorSkillRegistry:475 缓慢云使用 EFFECT。
    "heng_xing_ti": {"minecraft:portal"},
    "imitator": {"minecraft:effect"},
    # StrikerRoleData:494 射门标记使用 CRIT。
    "striker": {"minecraft:crit"},
    # BloodBottleItem -> BloodMain.BLOOD_PARTICLE = noellesroles:deathblood
    "mortician_bodymaker": {"noellesroles:deathblood"},
    "musician_phantom": {"minecraft:portal"},
    "nostalgist": {"minecraft:reverse_portal", "minecraft:portal"},
    "nurse": {"minecraft:heart"},
    "paper_doll": {"minecraft:cloud"},
    "pooler": {"minecraft:splash", "minecraft:bubble", "minecraft:end_rod"},
    "return_traveler": {"minecraft:reverse_portal", "minecraft:portal", "minecraft:soul"},
    "roulette_devil": {"wathe:black_smoke"},
    "star_gatherer": {"minecraft:end_rod", "minecraft:electric_spark", "minecraft:portal"},
    "tailor": {"minecraft:end_rod"},
    "trapper": {"minecraft:wax_on", "minecraft:electric_spark"},
    "undead_lord": {"minecraft:witch"},
    "warlock": {"minecraft:soul"},
    "wizard": {"minecraft:enchant", "minecraft:snowflake", "minecraft:smoke",
               "minecraft:large_smoke", "minecraft:witch", "minecraft:lava"},
    "wraith_assassin": {"minecraft:soul_fire_flame", "minecraft:smoke", "minecraft:dust"},
    "zhang_angel": {"minecraft:electric_spark"},
}

# 物品使用真实发射的粒子，按物品来源允许出现在任何用到该物品的职业里。
# 依据：BloodBottleItem / PurifyBombEntity / ChlorineBombEntity / SmokeGrenadeEntity / BombItem。
ITEM_EFFECT_PARTICLES = {
    "noellesroles:deathblood", "minecraft:dripping_water", "minecraft:sneeze",
    "minecraft:campfire_cosy_smoke", "minecraft:explosion",
    # CreeperRoleData:240 / NoellesrolesClient:691-730 的彩虹爆炸粒子。
    "minecraft:dust_color_transition",
    # BoomManiacRole:84-99 商店发射的是真实烟花火箭，原版爆炸产生 FIREWORK 粒子。
    "minecraft:firework",
}

# tools/ponder_stories 里逐条对照职业源码挑出的粒子：常量都能在源码里找到
# （minecraft:gust 是原版风弹 WindChargeEntity 的爆炸粒子，见愚蠢快车风弹道具）。
STORY_PARTICLES = {
    "angler": {"minecraft:fishing"},
    "cleaner": {"minecraft:smoke"},
    "command_block": {"minecraft:poof"},
    "courier": {"minecraft:happy_villager"},
    "fortuneteller": {"minecraft:portal"},
    "furandoru": {"minecraft:flash", "minecraft:gust"},
    "gambler": {"minecraft:enchant", "minecraft:flash"},
    "gangsters": {"minecraft:electric_spark", "minecraft:poof"},
    "ghost": {"minecraft:poof"},
    "ghost_eye": {"minecraft:portal", "minecraft:sonic_boom"},
    "glitch_robot": {"minecraft:electric_spark", "minecraft:happy_villager"},
    "gojo": {"minecraft:dragon_breath", "minecraft:enchant", "minecraft:end_rod",
             "minecraft:flame", "minecraft:flash"},
}
for _role, _particles in STORY_PARTICLES.items():
    SOURCE_PARTICLES.setdefault(_role, set()).update(_particles)

violations = []


def add(where, message):
    violations.append((where, message))


for path in sorted(glob.glob(os.path.join(SCENES, "*.json"))):
    filename = os.path.basename(path)
    if filename in EXCLUDED:
        continue
    rid = filename[len("role_tutorial_"):-len(".json")]
    with open(path, encoding="utf-8-sig") as handle:
        scene = json.load(handle)

    if not scene["id"].startswith("starrailexpress:role_tutorial."):
        add(filename, "bad scene id prefix")
    expected = "role_tutorial_" + scene["id"].split(".")[-1] + ".json"
    if expected != filename:
        add(filename, "scene id does not match filename")
    for locale in LOCALES:
        if not scene["title"].get(locale):
            add(filename, "title missing " + locale)

    segment_ids = set()
    segment_texts = {}
    for segment in scene["scenes"]:
        sid = segment["id"]
        where = filename + "#" + sid
        if sid in segment_ids:
            add(where, "duplicate segment id")
        segment_ids.add(sid)
        for locale in LOCALES:
            if not segment["title"].get(locale):
                add(where, "segment title missing " + locale)

        steps = segment["steps"]
        if not steps or steps[0]["type"] != "show_structure":
            add(where, "first step is not show_structure")

        now = 0
        texts = []
        texts_since_visual = 0
        links = [s['parameters']['linkId'] for s in steps if s['type'] == 'starrailexpress:role_player']
        main_id = next((link for link in links if link.endswith('_main')), links[0] if links else None)
        reference_player = None
        controls_end = 0
        for step in steps:
            kind = step['type']
            params = step.get('parameters', {})
            if main_id and params.get('linkId') == main_id:
                if kind in ('starrailexpress:role_player', 'starrailexpress:role_teleport'):
                    reference_player = params['pos']
                elif kind in ('starrailexpress:role_walk', 'starrailexpress:role_knockback'):
                    reference_player = params['to']
                elif kind == 'starrailexpress:role_action' and params['action'] == 'glide':
                    reference_player = params['to']
            if main_id and params.get('rider') == main_id:
                reference_player = [x + d for x, d in zip(params['to'], params['offset'])]
            if kind in ('starrailexpress:role_walk', 'starrailexpress:role_knockback') or (
                    kind == 'starrailexpress:role_action' and params['action'] in ('glide', 'swing', 'spin', 'throw')):
                now += int(params['duration'])
            if kind in ('show_controls', 'starrailexpress:role_key'):
                if now < controls_end:
                    add(where, 'overlapping input prompts')
                controls_end = now + int(step.get('duration', params.get('duration', 60)))
            if kind == "idle":
                now += int(step.get("duration", 0))
            elif kind in BLOCKING:
                now += int(step.get("duration", 0) or 0)
            elif kind == "text":
                duration = int(step.get("duration", 60))
                for locale in LOCALES:
                    if not step.get("text", {}).get(locale):
                        add(where, "text missing " + locale)
                point = step.get("point")
                if not point:
                    add(where, "text missing point")
                elif reference_player and math.dist(point, reference_player) > 2.6:
                    add(where, "text point too far from player model")
                texts.append((now, duration))
                texts_since_visual += 1
                if texts_since_visual >= 3:
                    add(where, "three consecutive text blocks without visual action")
            elif kind in VISUAL or (isinstance(kind, str) and kind.startswith("starrailexpress:")):
                texts_since_visual = 0

            if kind == "create_item_entity" and step.get("motion") != [0, 0, 0]:
                add(where, "create_item_entity motion is not [0,0,0]")
            if kind == "show_controls" and "action" in step and step["action"] not in ("left", "right"):
                add(where, "show_controls action is not left/right")

        for previous, following in zip(texts, texts[1:]):
            if following[0] < previous[0] + previous[1] + 10:
                add(where, "text gap shorter than 10 ticks")
        if texts:
            last_start, last_duration = texts[-1]
            if now < last_start + last_duration:
                add(where, "idle after last text is insufficient")

        body = "".join(step.get("text", {}).get("zh_cn", "")
                       for step in steps if step["type"] == "text")
        segment_texts[sid] = {step.get("text", {}).get("zh_cn", "") for step in steps
                              if step["type"] == "text" and step.get("text", {}).get("zh_cn")}
        ability_key = any(step["type"] == "starrailexpress:role_key"
                          and step.get("parameters", {}).get("keyBind") in ("ability", "next_ability")
                          for step in steps)
        if (sid != "skill" and ability_key and rid not in ABILITY_KEY_SOURCES
                and not any(word in body for word in SKILL_INTRO_WORDS)):
            add(where, "role_key without skill introduction")
        death_texts = [step.get("text", {}).get("zh_cn", "") for step in steps
                       if step["type"] == "text"
                       and any(w in step.get("text", {}).get("zh_cn", "") for w in DEATH_WORDS)
                       and not any(w in step.get("text", {}).get("zh_cn", "")
                                   for w in IMMUNE_DEATH_WORDS)]
        # faction 段由生成器从胜利目标/背景说明自动拼接，不是本段实际发生的动作。
        if sid != "faction" and death_texts and not any(step["type"] == "starrailexpress:role_death"
                                                       for step in steps):
            add(where, "death line without death animation")
        mentions_switch = any(
            "切换键" in step.get("text", {}).get("zh_cn", "")
            or "切換鍵" in step.get("text", {}).get("zh_cn", "")
            or "技能切换" in step.get("text", {}).get("zh_cn", "")
            or "技能切換" in step.get("text", {}).get("zh_cn", "")
            for step in steps if step["type"] == "text")
        if mentions_switch and not any(
                step["type"] == "starrailexpress:role_key"
                and step.get("parameters", {}).get("keyBind") == "next_ability"
                for step in steps):
            add(where, "skill switch line without next_ability key cap")
        used_particles = [step.get("particle") for step in steps
                          if step["type"] == "spawn_particles"]
        allowed = SOURCE_PARTICLES.get(rid, set()) | ITEM_EFFECT_PARTICLES
        for particle in used_particles:
            if particle not in allowed:
                add(where, "particle not backed by source: " + str(particle))
        if (any(word in body for word in PARTICLE_WORDS)
                and SOURCE_PARTICLES.get(rid, set()) and not used_particles):
            add(where, "source has particle but scene emitted none")

    segment_names = list(segment_texts)
    for index, left in enumerate(segment_names):
        for right in segment_names[index + 1:]:
            shared = segment_texts[left] & segment_texts[right]
            if len(shared) >= 2:
                add(filename + "#" + left, "duplicate content with segment " + right)
                add(filename + "#" + right, "duplicate content with segment " + left)

print("audited scenes:", len([p for p in glob.glob(os.path.join(SCENES, "*.json"))
                              if os.path.basename(p) not in EXCLUDED]))
print("violations:", len(violations))
from collections import Counter
for message, count in Counter(message for _, message in violations).most_common():
    print("  %4d  %s" % (count, message))
for where, message in violations[:200]:
    print(" ", where, "-", message)
