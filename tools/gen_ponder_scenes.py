# -*- coding: utf-8 -*-
"""把 tools/ponder_stories/part*.py 的职业分镜编译成 Ponderer 场景 JSON。

用法：python -X utf8 tools/gen_ponder_scenes.py

分镜只写「谁做什么、配哪句介绍」；阵营首行、胜利关系、胜利目标、真实商店与场景
索引由本脚本补齐。酒保 / 小丑 / 召回者保留手工调整的资源，脚本永不覆盖。

先改工具再改数据：新增动作时在 ``PlotCompiler.verb`` 里落到具体步骤类型，
并同步 tools/ponder_stories/README.md 的动作表。
"""

import glob
import importlib.util
import io
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets")
SCENES_DIR = os.path.join(ASSETS, "starrailexpress", "ponderer", "scenes")
CONTENT = os.path.join(ASSETS, "starrailexpress", "ponderer", "content", "role_tutorials.json")
FACTS = os.path.join(ROOT, "tools", "ponder_role_facts.json")
STORY_DIR = os.path.join(ROOT, "tools", "ponder_stories")

LOCALES = ("zh_cn", "en_us", "zh_tw")

# 手工调整的场景，脚本不写入。
HAND_TUNED = {"bartender", "jester", "recaller"}

# 数据快照没捕获到公共注册方法（DoorKillerRoles.register、BiohazardRoles.configure）
# 及 SpecialGameModeRoles.WHEELCHAIR_ENGINEER 上的 setOtherModeRole(true)。
OTHER_MODE_REGISTRATIONS = {
    'door_rush', 'door_eyes', 'door_figure', 'door_halt', 'door_dupe', 'door_seek',
    'door_hide', 'door_screech', 'bio_armor_hero', 'bio_human', 'bio_infected',
    'bio_ghost_hunter', 'bio_terminator', 'wheelchair_engineer',
}


def eligible_roles(facts):
    return {role for role, data in facts.items() if not data.get('otherMode')} - OTHER_MODE_REGISTRATIONS


# 这些职业通过动态方法、枚举或独立商品表供货，静态物品快照为空；展示仍走实时商店。
EXTRA_SHOPS = {'auto_mechanic', 'chalk_master', 'christmas_goblin', 'christmas_santa',
               'christmas_reindeer', 'investor', 'navigator', 'striker', 'scatterer', 'southern_cockroach',
               # 以下由逐组源码核对补入：getShopEntries / RoleShopHandler 有真实商品，但快照缺条目。
               'watchman', 'wind_yaose', 'witch_maiden', 'writer', 'youlu',
               'oldman', 'pachuri', 'poisoner', 'prankster', 'photographer', 'pumpkin_spirit',
               'morichika_rinnosuke', 'musician_phantom', 'monitor', 'morphling', 'necromancer', 'ninja',
               'net_cop', 'mercenary', 'magician', 'nature_spirit', 'sea_king', 'singer',
               'sheriff', 'spellbreaker', 'shikieiki'}

# 布景 -> 结构 NBT（NBT 都在 assets/starrailexpress/ponder 下）。
SETS = {
    "carriage": "role_tutorial_carriage",
    "room": "role_tutorial_room",
    "graveyard": "role_tutorial_graveyard",
    "water": "role_tutorial_water",
    "corridor": "role_tutorial_corridor",
    "stage": "role_tutorial_common",
    "common": "role_tutorial_common",
}

# 演员默认站位（逻辑格子，x,z）。
ACTOR_SPAWNS = {"a": "2,3", "b": "5,3", "c": "4,4", "d": "5,2", "e": "4,2"}

# 默认皮肤：与手工调好的酒保场景保持一致，避免踩到 slim 模型的差异。
DEFAULT_SKIN = "minecraft:textures/entity/player/wide/steve.png"
SUPPORT_SKINS = {aid: DEFAULT_SKIN.replace('steve.png', name + '.png')
                 for aid, name in zip('bcde', ('alex', 'kai', 'sunny', 'zuri'))}

# 阵营首行关键字 -> 通用胜利目标（没有职业专属目标时兜底）。
GENERIC_GOALS = {
    "civilian": ("击杀所有杀手，或拖到游戏时间耗尽取得胜利",
                 "Kill all the killers, or survive until the match timer runs out",
                 "殺死所有殺手，或拖到遊戲時間耗盡取得勝利"),
    "vigilante": ("协助平民取得胜利", "Help the passengers win the match", "協助平民取得勝利"),
    "killer": ("击杀所有平民取得胜利", "Kill all the passengers to win the match", "殺死所有平民取得勝利"),
}

# 「阵营关系」句的判定词；三种语言分开查，因为介绍段落顺序本来就不一致。
RELATION_WORDS = {
    "zh_cn": ("一同获胜", "独立胜利条件", "无任何胜利条件", "依附", "一同取得胜利", "共同获胜"),
    "zh_tw": ("一同獲勝", "獨立勝利條件", "無任何勝利條件", "依附", "一同取得勝利", "共同獲勝"),
    "en_us": ("win with", "wins together", "win together", "victory alongside", "win alongside",
              "independent win condition", "independent victory condition", "no win condition",
              "no victory condition", "win attached"),
}

# 键位说明：介绍里的 [key:xxx] 在字幕里换成可读的键名。
KEY_LABELS = {
    "skill": ("技能键", "Skill key", "技能鍵"),
    "ability": ("技能键", "Skill key", "技能鍵"),
    "next_skill": ("技能切换键", "Skill-switch key", "技能切換鍵"),
    "right_click": ("右键", "Right-click", "右鍵"),
    "left_click": ("左键", "Left-click", "左鍵"),
    "middle_click": ("中键", "Middle-click", "中鍵"),
    "sneak": ("潜行键", "Sneak key", "潛行鍵"),
    "sprint": ("疾跑键", "Sprint key", "疾跑鍵"),
    "drop": ("丢弃键", "Drop key", "丟棄鍵"),
    "jump": ("跳跃键", "Jump key", "跳躍鍵"),
    "attack": ("攻击键", "Attack key", "攻擊鍵"),
    "use": ("使用键", "Use key", "使用鍵"),
    "forward": ("前进键", "Forward key", "前進鍵"),
    "left": ("左移键", "Strafe-left key", "左移鍵"),
    "esc": ("Esc", "Esc", "Esc"),
    "fool_prayer": ("愚者祈祷键", "Fool prayer key", "愚者祈禱鍵"),
    "chair": ("就座键", "Sit key", "就座鍵"),
    "chair_follow": ("跟随就座键", "Follow-sit key", "跟隨就座鍵"),
    "r": ("R 键", "R key", "R 鍵"),
}

COLOR_RE = re.compile(r"§[0-9a-fk-orA-FK-OR]")
LINK_RE = re.compile(r"\[([^\[\]]*)\]\(([^()\s]*)\)")
KEY_RE = re.compile(r"\[key:([A-Za-z0-9_]+)\]")
ICON_RE = re.compile(r"\[icon:[A-Za-z0-9_]+\]")
PREFIX_RE = re.compile(r"^\s*(?:#{1,6}\s*|[-*+]\s+|\d+[.)、]\s*)")

# 状态类动作：同一拍里先攒着，凑成一张状态面板再画出来。
STATE_VERBS = {"hp", "shield", "mood", "money", "timer", "count", "panel", "inventory"}

LABEL_ITEMS = "ponder.starrailexpress.label.items"
LABEL_VITALS = "ponder.starrailexpress.label.vitals"
LABEL_SHIELD = "ponder.starrailexpress.label.shield"
LABEL_SANITY = "ponder.starrailexpress.label.sanity"

warnings = []


def warn(where, message):
    line = "%s: %s" % (where, message)
    if line not in warnings:
        warnings.append(line)


def load_json(path):
    with io.open(path, encoding="utf-8-sig") as f:
        return json.load(f)


# ---------------------------------------------------------------- 文本

def key_label(name, loc):
    labels = KEY_LABELS.get(name)
    if labels is None:
        return name.upper() if len(name) <= 3 else name
    return dict(zip(LOCALES, labels))[loc]


def plain(text, loc="zh_cn"):
    """把介绍原文清成字幕：去掉富文本标记、列表序号与颜色码。"""
    if not text:
        return ""
    text = COLOR_RE.sub("", text)
    text = LINK_RE.sub(lambda m: m.group(1), text)
    text = KEY_RE.sub(lambda m: key_label(m.group(1), loc), text)
    text = ICON_RE.sub("", text)
    text = text.replace("%%", "%")
    text = text.replace('**', '').removeprefix('> ').strip()
    text = PREFIX_RE.sub("", text)
    return text.strip()


def trilingual(zh, en, tw=None):
    return {"zh_cn": zh or en or "",
            "en_us": en or zh or "",
            "zh_tw": tw or zh or en or ""}


def text_duration(text):
    length = max(len(value) for value in text.values()) if text else 0
    return max(55, min(190, 40 + int(length * 1.8)))


class Texts:
    """介绍原文、角色名、目标、物品名的三语查询。"""

    def __init__(self):
        self.intro = {}
        self.simple = {}
        for loc in LOCALES:
            data = load_json(os.path.join(ASSETS, "role_modifier_intro", "lang", loc + ".json"))
            self.intro[loc] = data
            self.simple[loc] = {k: v for k, v in data.items() if k.endswith(".simple")}
        self.facts = load_json(FACTS)["roles"]
        self.item_names = {loc: {} for loc in LOCALES}
        self.item_by_path = {}
        # 词表：源码里出现过的字符串，用来提醒拼错的物品 id（一次读完再拼，避免反复拷贝大字符串）。
        chunks = []
        for java in glob.glob(os.path.join(ROOT, "src", "main", "java", "**", "*.java"),
                               recursive=True):
            try:
                with io.open(java, encoding="utf-8", errors="ignore") as f:
                    chunks.append(f.read())
            except OSError:
                continue
        self.java_corpus = "\n".join(chunks)
        for ns_dir in sorted(glob.glob(os.path.join(ASSETS, "*"))):
            ns = os.path.basename(ns_dir)
            for loc in LOCALES:
                path = os.path.join(ns_dir, "lang", loc + ".json")
                if not os.path.exists(path):
                    continue
                for key, value in load_json(path).items():
                    if not key.startswith("item."):
                        continue
                    rest = key[len("item."):]
                    item_ns, _, item_path = rest.partition(".")
                    if not item_ns or not item_path:
                        continue
                    # 物品名以翻译键声明的命名空间为准；资产目录名不一定是实际注册命名空间
                    # （如 halloween/lang 中的 item.noellesroles.halloween_*）。
                    full = item_ns + ":" + item_path
                    self.item_names[loc].setdefault(full, value)
                    self.item_by_path.setdefault(item_path, set()).add(full)

    def lines(self, role, loc):
        return (self.intro[loc].get("info.screen.roleid." + role) or "").splitlines()

    def simple_lines(self, role, loc):
        key = "info.screen.roleid.%s.simple" % role
        return (self.intro[loc].get(key) or "").splitlines()

    def role_name(self, role, loc=None):
        facts = self.facts.get(role) or {}
        name = facts.get("name") or {}
        if loc is not None:
            value = name.get(loc) or name.get("zh_cn") or role
            return value or role
        return trilingual(name.get("zh_cn") or role, name.get("en_us") or name.get("zh_cn") or role,
                          name.get("zh_tw") or name.get("zh_cn") or role)

    def role_goal(self, role):
        facts = self.facts.get(role) or {}
        goal = facts.get("goal") or {}
        zh = goal.get("zh_cn") or ""
        en = goal.get("en_us") or zh
        tw = goal.get("zh_tw") or zh
        if not zh and not en:
            return None
        return trilingual(zh, en, tw)

    def item_name(self, full_id, loc):
        value = self.item_names.get(loc, {}).get(full_id)
        if value:
            return value
        ns, _, path = full_id.partition(":")
        value = self.item_names.get("zh_cn", {}).get(full_id)
        if value:
            return value
        return path.replace("_", " ")

    def resolve(self, ref, loc):
        """分镜里的行号引用 -> 该语言原文；支持 3 / '3+4' / 's3' / 直接写文本。"""
        if isinstance(ref, int):
            lines = self.lines(self.current_role, loc)
            if 0 <= ref < len(lines):
                return plain(lines[ref], loc)
            warn(self.current_role, "%s 行号越界：%r（共 %d 行）" % (loc, ref, len(lines)))
            return ""
        raw = str(ref).strip()
        if re.fullmatch(r"\d+(?:\+\d+)*", raw):
            lines = self.lines(self.current_role, loc)
            parts = []
            for piece in raw.split("+"):
                index = int(piece)
                if 0 <= index < len(lines):
                    parts.append(plain(lines[index], loc))
                else:
                    warn(self.current_role, "%s 行号越界：%s" % (loc, piece))
            return " ".join(part for part in parts if part)
        if re.fullmatch(r"s\d+(?:\+s?\d+)*", raw):
            lines = self.simple_lines(self.current_role, loc)
            parts = []
            for piece in raw.replace("+s", "+").lstrip("s").split("+"):
                index = int(piece)
                if 0 <= index < len(lines):
                    parts.append(plain(lines[index], loc))
                else:
                    warn(self.current_role, "%s .simple 行号越界：%s" % (loc, piece))
            return " ".join(part for part in parts if part)
        return plain(raw, loc)


# ---------------------------------------------------------------- 资源 id

def split_ref(raw, default_ns):
    raw = (raw or "").strip()
    if not raw:
        return ""
    if "/" in raw:
        ns, _, path = raw.partition("/")
        return ns + ":" + path
    if ":" in raw:
        return raw
    return default_ns + ":" + raw


def yaw_toward(origin, target):
    dx = target[0] - origin[0]
    dz = target[2] - origin[2]
    if abs(dx) < 1.0e-4 and abs(dz) < 1.0e-4:
        return 180.0
    import math
    return round(math.degrees(math.atan2(-dx, dz)), 2)


def cell(raw, y_default=1.0):
    """逻辑格子 -> 世界坐标；``x,z`` 缺省 y=1。模型站在方块正中。"""
    parts = [piece.strip() for piece in str(raw).split(",")]
    if len(parts) == 2:
        x, z = parts
        y = str(y_default)
    elif len(parts) == 3:
        x, y, z = parts
    else:
        raise ValueError("坐标写法不对：%r" % raw)
    return [round(float(x) + 0.5, 3), round(float(y), 3), round(float(z) + 0.5, 3)]


def block_pos(raw):
    parts = [piece.strip() for piece in str(raw).split(",")]
    if len(parts) == 2:
        x, z = parts
        y = "1"
    else:
        x, y, z = parts
    return [int(float(x)), int(float(y)), int(float(z))]


def argb_signed(rgb_hex):
    value = (0xFF000000 | int(rgb_hex, 16)) & 0xFFFFFFFF
    return value - 0x100000000 if value >= 0x80000000 else value


def hex_color(rgb_hex):
    return "0x%06X" % (int(rgb_hex, 16) & 0xFFFFFF)


# ---------------------------------------------------------------- 单个场景

class PlotCompiler:
    """把一条分镜编译成一个可独立回放的 Ponderer 段落。"""

    def __init__(self, texts, role, set_name, structure):
        self.texts = texts
        self.role = role
        self.set_name = set_name
        self.structure = structure
        self.steps = []
        self.actors = {}
        self.overlay_active = False
        self.text_count = 0
        self.input_ticks = 0
        self.panel_ticks = 0
        self.texts_since_visual = 0
        self.item_seq = 0
        self.mob_seq = 0
        self.timer_max = 0
        self.timer_value = None
        self.count_value = None

    # ---- 基础步骤 ----
    def add(self, step):
        kind = step.get('type')
        params = step.get('parameters', {})
        if kind in ('show_controls', 'starrailexpress:role_key'):
            # 键帽和鼠标都走 showControls；上一条没结束时不能在同一位置再画一条。
            self.idle(self.input_ticks)
            self.input_ticks = step.get('duration', params.get('duration', 60))
        elif kind in ('rotate_camera_y', 'show_interface'):
            self.elapse(step['duration'])
        elif kind in ('starrailexpress:role_walk', 'starrailexpress:role_knockback') or (
                kind == 'starrailexpress:role_action' and params.get('action') in ('glide', 'swing', 'spin', 'throw')):
            # 这些自定义步骤内部每帧调用一次 scene.idle(1)。轨迹线等非阻塞效果不计入。
            self.elapse(params['duration'])
        self.steps.append(step)
        if step.get("type") not in ("idle", "text"):
            self.texts_since_visual = 0

    def elapse(self, ticks):
        self.input_ticks = max(0, self.input_ticks - ticks)
        self.panel_ticks = max(0, self.panel_ticks - ticks)

    def idle(self, ticks):
        if ticks > 0:
            self.elapse(ticks)
            self.steps.append({"type": "idle", "duration": int(ticks)})

    def structure_step(self):
        self.add({"type": "show_structure", "structure": "starrailexpress:" + self.structure,
                  "scale": 1.0, "attachKeyFrame": True})

    # ---- 演员 ----
    def create_actor(self, aid, pos):
        skin = SUPPORT_SKINS.get(aid, DEFAULT_SKIN)
        self.actors[aid] = {"pos": list(pos), "skin": skin, "hidden": False, "dead": False, "scale": 1.0}
        self.add({"type": "starrailexpress:role_player", "attachKeyFrame": True,
                  "parameters": {"pos": list(pos), "yaw": 180.0, "linkId": aid, "skin": skin}})

    def actor(self, aid):
        if aid not in self.actors:
            spawn = ACTOR_SPAWNS.get(aid, "4,3")
            warn(self.role, "动作先于出场引用了演员 %s，已按默认站位补上" % aid)
            self.create_actor(aid, cell(spawn))
        return self.actors[aid]

    def point_of(self, ref):
        """演员 id 或逻辑格子 -> 世界坐标。"""
        if ref in self.actors:
            return list(self.actors[ref]["pos"])
        if "," in str(ref):
            return cell(ref)
        warn(self.role, "动作引用了未知坐标 %r，按主演员站位处理" % ref)
        return list(self.actor("a")["pos"])

    def block_of(self, ref):
        pos = self.point_of(ref)
        return [int(pos[0] // 1), int(pos[1]), int(pos[2] // 1)]

    def role_action(self, **params):
        self.add({"type": "starrailexpress:role_action", "attachKeyFrame": True,
                  "parameters": params})

    # ---- 覆盖层 ----
    def dismiss(self, force=False):
        if not self.overlay_active and not force:
            return
        self.idle(self.panel_ticks)
        self.role_action(action="dismiss")
        self.overlay_active = False

    # ---- 文本 ----
    def text_point(self):
        """注释点：始终贴在主演员 2.6 格内，同段互不重复。"""
        base = self.actor('a')['pos']
        ring, level = min(self.text_count // 5, 4), self.text_count % 5
        return [round(base[0] + 0.14 * ring, 2),
                round(base[1] + 0.95 + 0.22 * level, 2),
                round(base[2] - 0.14 * ring, 2)]

    def say(self, text):
        if not text or not any(text.values()):
            return
        duration = text_duration(text)
        if self.texts_since_visual >= 2:
            # 连续第三条纯文字之前补一个视觉提示，别让画面只剩字幕在翻。
            base = self.actor("a")["pos"]
            self.add({"type": "indicate_success",
                      "blockPos": [int(base[0]), 0, int(base[2])], "attachKeyFrame": True})
        self.steps.append({"type": "text", "duration": duration, "text": text,
                           "point": self.text_point(), "placeNearTarget": True,
                           "attachKeyFrame": True})
        self.texts_since_visual += 1
        self.text_count += 1
        self.idle(duration + 10)

    def finish(self):
        if self.steps:
            degree = 14.0 if self.text_count % 2 else -14.0
            self.add({"type": "rotate_camera_y", "degrees": degree, "duration": 40,
                      "attachKeyFrame": True})

    # ---- 状态面板 ----
    def state_verb(self, verb, arg, pending):
        if verb in ("hp", "shield"):
            before, after = arg.split(":")
            pending[verb] = (min(20.0, max(0.0, float(before))) / 20.0,
                             min(20.0, max(0.0, float(after))) / 20.0)
        elif verb == "mood":
            before, after = arg.split(":")
            pending["mood"] = (min(100.0, max(0.0, float(before))) / 100.0,
                               min(100.0, max(0.0, float(after))) / 100.0)
        elif verb == "money":
            pending["money"] = pending.get("money", 0) + int(arg)
        elif verb == "timer":
            value = float(arg)
            self.timer_max = max(self.timer_max, value)
            top = self.timer_max or 1.0
            previous = value if self.timer_value is None else self.timer_value
            pending["timer"] = (previous / top, value / top)
            pending['seconds'] = value
            self.timer_value = value
        elif verb == "count":
            current, total = arg.split(":")
            total = float(total) or 1.0
            current = float(current)
            previous = 0.0 if self.count_value is None else self.count_value
            pending["count"] = (previous / total, current / total)
            self.count_value = current
            pending['fraction'] = (current, total)
        elif verb == "panel":
            pending["panel"] = arg
        elif verb == "inventory":
            pending["inventory"] = [piece for piece in arg.split(",") if piece]

    def flush_state(self, pending):
        if not pending:
            return
        params = {}
        kind = None
        if "panel" in pending:
            params["title"] = self.texts.role_name(pending["panel"])
            kind = "starrailexpress:role_panel"
        bars = []
        if "hp" in pending:
            before, after = pending["hp"]
            bars.append({"label": LABEL_VITALS, "before": round(before, 4),
                         "after": round(after, 4), "color": -65536})
        if "shield" in pending:
            before, after = pending["shield"]
            bars.append({"label": LABEL_SHIELD, "before": round(before, 4),
                         "after": round(after, 4), "color": -16776961})
        if "mood" in pending:
            before, after = pending["mood"]
            bars.append({"label": LABEL_SANITY, "before": round(before, 4),
                         "after": round(after, 4), "color": -16711936})
        if bars:
            params["bars"] = bars
        progress = pending.get("timer") or pending.get("count")
        if progress:
            params["progress"] = {"before": round(progress[0], 4), "after": round(progress[1], 4)}
        lines = []
        if 'seconds' in pending:
            seconds = '%g' % pending['seconds']
            lines.append(trilingual(seconds + ' 秒', seconds + ' s', seconds + ' 秒'))
        if 'fraction' in pending:
            ratio = '%g / %g' % pending['fraction']
            lines.append(trilingual(ratio, ratio, ratio))
        if pending.get("money"):
            delta = pending["money"]
            sign = "+" if delta >= 0 else ""
            lines.append(trilingual("%s%d 金币" % (sign, delta),
                                    "%s%d coins" % (sign, delta),
                                    "%s%d 金幣" % (sign, delta)))
        for ref in pending.get("inventory") or []:
            item = self.item_id(ref)
            lines.append(trilingual(self.texts.item_name(item, "zh_cn"),
                                    self.texts.item_name(item, "en_us"),
                                    self.texts.item_name(item, "zh_tw")))
        if lines:
            params["lines"] = lines
        if kind is None:
            if bars:
                kind = "starrailexpress:role_vitals"
            elif progress:
                if 'fraction' in pending and 'seconds' not in pending:
                    params['title'] = 'ponder.starrailexpress.label.progress'
                kind = "starrailexpress:role_timer"
            else:
                kind = 'starrailexpress:role_currency' if pending.get('money') else 'starrailexpress:role_panel'
                if pending.get('inventory'):
                    params['title'] = LABEL_ITEMS
        self.dismiss()
        self.add({"type": kind, "attachKeyFrame": True, "parameters": params})
        self.overlay_active = True
        self.panel_ticks = 26

    # ---- 资源解析 ----
    def item_id(self, ref):
        full = split_ref(ref, "noellesroles")
        ns, _, path = full.partition(":")
        if "/" not in ref and ":" not in ref:
            candidates = self.texts.item_by_path.get(path)
            if candidates and full not in candidates:
                if "noellesroles:" + path in candidates:
                    full = "noellesroles:" + path
                elif len(candidates) == 1:
                    full = next(iter(candidates))
        named = any(self.texts.item_names[loc].get(full) for loc in LOCALES)
        if not named and ns != "minecraft" and path not in self.texts.java_corpus:
            # 没有语言键、源码里也搜不到：多半是拼错的物品 id。
            warn(self.role, "物品 id 既没有语言键也没在源码里出现：%s（来自 %r）" % (full, ref))
        return full

    def block_id(self, ref):
        full = split_ref(ref, "noellesroles")
        if "/" not in ref and ":" not in ref:
            candidates = self.texts.item_by_path.get(ref)
            if candidates and "noellesroles:" + ref not in candidates and len(candidates) == 1:
                full = next(iter(candidates))
        return full

    def skin_id(self, ref):
        full = split_ref(ref, "minecraft")
        ns, _, path = full.partition(":")
        if not path.startswith("textures/"):
            path = "textures/" + path
        if not path.endswith(".png"):
            path = path + ".png"
        texture = os.path.join(ASSETS, ns, path)
        if not os.path.exists(texture):
            warn(self.role, "皮肤贴图不存在：%s:%s" % (ns, path))
        return ns + ":" + path

    # ---- 一拍 ----
    def beat(self, actions, text):
        pending = {}
        tokens = actions.split() if actions else []
        for token in tokens:
            verb, _, arg = token.partition(":")
            try:
                if verb in STATE_VERBS:
                    self.state_verb(verb, arg, pending)
                    continue
                self.flush_state(pending)
                pending = {}
                self.verb(verb, arg, text)
            except Exception as error:  # noqa: BLE001 - 一处写错不影响其它分镜
                raise ValueError("动作 %r 编译失败：%s" % (token, error))
        self.flush_state(pending)
        self.say(text)

    # ---- 动作 ----
    def verb(self, verb, arg, beat_text):
        if verb in ("add", "at"):
            aid, _, where = arg.partition(":")
            pos = cell(where)
            if aid in self.actors:
                self.add({"type": "starrailexpress:role_teleport", "attachKeyFrame": True,
                          "parameters": {"linkId": aid, "pos": pos}})
                self.actors[aid]["pos"] = pos
            else:
                self.create_actor(aid, pos)
            return

        if verb == 'line':
            start, end, color, ticks = arg.split(':')
            if color not in ('white', 'black', 'red', 'green', 'blue'):
                raise ValueError('不支持的轨迹颜色 ' + color)
            self.role_action(action='line', color=color.upper(), duration=int(ticks),
                             **{'from': self.point_of(start)}, to=self.point_of(end))
            return

        if verb == 'spin':
            aid, ticks = arg.split(':')
            self.actor(aid)
            self.role_action(action='spin', linkId=aid, yaw=180, duration=int(ticks))
            return

        if verb == 'clear':
            if arg.startswith('item_') and 1 <= int(arg[5:]) <= self.item_seq:
                kind = 'clear_item_entities'
            elif arg.startswith('mob_') and 1 <= int(arg[4:]) <= self.mob_seq:
                kind = 'clear_entities'
            else:
                raise ValueError('没有可清除的道具或实体：' + arg)
            self.add({'type': kind, 'linkId': arg})
            return

        if verb == 'walk':
            aid, where, ticks = arg.split(":")
            self.actor(aid)
            pos = cell(where)
            self.add({"type": "starrailexpress:role_walk", "attachKeyFrame": True,
                      "parameters": {"linkId": aid, "to": pos, "duration": int(ticks)}})
            self.actors[aid]["pos"] = pos
            return

        if verb == "push":
            aid, where, ticks = arg.split(":")
            self.actor(aid)
            pos = cell(where)
            self.add({"type": "starrailexpress:role_knockback", "attachKeyFrame": True,
                      "parameters": {"linkId": aid, "to": pos, "duration": int(ticks)}})
            self.actors[aid]["pos"] = pos
            return

        if verb in ('glide', 'ride', 'cable'):
            aid, *extra, where, ticks = arg.split(':')
            actor = self.actor(aid)
            target = cell(where)
            params = {'from': list(actor['pos'])}
            if verb == 'ride':
                rider = self.actor(extra[0])
                offset = [round(r - a, 3) for r, a in zip(rider['pos'], actor['pos'])]
                params.update(rider=extra[0], offset=offset)
                rider['pos'] = [round(x + d, 3) for x, d in zip(target, offset)]
            elif verb == 'cable':
                params['anchor'] = cell(extra[0])
            self.role_action(action='glide', linkId=aid, to=target, duration=int(ticks), **params)
            actor["pos"] = target
            return

        if verb == "swap":
            left, right = arg.split(":")
            a_pos, b_pos = list(self.actor(left)["pos"]), list(self.actor(right)["pos"])
            for aid, pos in ((left, b_pos), (right, a_pos)):
                self.add({"type": "starrailexpress:role_teleport", "attachKeyFrame": True,
                          "parameters": {"linkId": aid, "pos": pos}})
                self.actors[aid]["pos"] = pos
            return

        if verb == "face":
            aid, target = arg.split(":")
            actor = self.actor(aid)
            self.role_action(action="face", linkId=aid,
                             yaw=yaw_toward(actor["pos"], self.point_of(target)))
            return

        if verb == "hit":
            self.actor(arg)
            self.role_action(action="swing", linkId=arg, duration=6)
            return

        if verb == "wait":
            self.idle(int(arg))
            return

        if verb == "hold":
            aid, item = arg.split(":")
            self.actor(aid)
            params = {"linkId": aid}
            if item != "-":
                params["item"] = self.item_id(item)
            self.add({"type": "starrailexpress:role_hold", "attachKeyFrame": True,
                      "parameters": params})
            return

        if verb == "item":
            item, where = arg.split(":")
            self.item_seq += 1
            pos = self.point_of(where)
            self.add({"type": "create_item_entity", "attachKeyFrame": True,
                      "pos": pos, "motion": [0.0, 0.0, 0.0], "count": 1,
                      "item": self.item_id(item), "linkId": "item_%d" % self.item_seq})
            return

        if verb in ('throw', 'shoot'):
            aid, target, item = arg.split(":")
            actor = self.actor(aid)
            start, end = list(actor['pos']), self.point_of(target)
            start[1] += actor['scale'] * 1.1
            if target in self.actors:
                end[1] += self.actors[target]['scale'] * 0.9
            self.role_action(action='throw', linkId=aid, item=self.item_id(item),
                             **{'from': start}, to=end, arc=0.0 if verb == 'shoot' else 0.45, duration=12)
            return

        if verb in ("key", "next", "instinct"):
            key_bind = {"key": "ability", "next": "next_ability", "instinct": "task_instinct"}[verb]
            caption = {"key": "ponder.starrailexpress.ponder.press_skill",
                       "next": "ponder.starrailexpress.ponder.press_next_ability",
                       "instinct": "ponder.starrailexpress.ponder.press_instinct"}[verb]
            base = self.actor("a")["pos"]
            self.add({"type": "starrailexpress:role_key", "attachKeyFrame": True,
                      "parameters": {"keyBind": key_bind, "text": caption,
                                     "point": [base[0] - 0.35, base[1] + 1.55, base[2]],
                                     "direction": "down", "duration": 50}})
            return

        if verb in ("right", "left", "shiftRight", "shiftLeft"):
            base = self.actor("a")["pos"]
            action = "right" if verb.endswith("Right") or verb == "right" else "left"
            params = {"type": "show_controls", "action": action,
                      "point": [base[0] + 0.45, base[1] + 0.9, base[2]], "direction": "down",
                      "duration": 60, "attachKeyFrame": True}
            if arg:
                params["item"] = self.item_id(arg)
            if verb.startswith("shift"):
                params["whileSneaking"] = True
            self.add(params)
            return

        if verb == "select":
            self.dismiss()
            self.add({"type": "starrailexpress:role_screen", "attachKeyFrame": True,
                      "parameters": {"title": "ponder.starrailexpress.screen.select_player",
                                     "hint": "ponder.starrailexpress.screen.pick_hint",
                                     "columns": 6}})
            self.overlay_active = True
            # 选人列表不像原版提示那样会到期；收起后再让目标做出反应。
            self.panel_ticks = 40
            self.dismiss()
            return

        if verb == "broadcast":
            self.dismiss()
            params = {"duration": 70}
            if beat_text:
                params["lines"] = [beat_text]
            self.add({"type": "starrailexpress:role_broadcast", "attachKeyFrame": True,
                      "parameters": params})
            return

        if verb == "telegraph":
            self.dismiss()
            params = {"duration": 70}
            if beat_text:
                params["message"] = beat_text
            self.add({"type": "starrailexpress:role_telegraph", "attachKeyFrame": True,
                      "parameters": params})
            return

        if verb == "pose":
            aid, pose = arg.split(":")
            self.actor(aid)
            self.add({"type": "starrailexpress:role_pose", "attachKeyFrame": True,
                      "parameters": {"linkId": aid, "pose": pose}})
            return

        if verb == "size":
            aid, scale = arg.split(":")
            self.actor(aid)['scale'] = float(scale)
            self.add({"type": "starrailexpress:role_scale", "attachKeyFrame": True,
                      "parameters": {"linkId": aid, "scale": float(scale)}})
            return

        if verb in ("hide", "show"):
            actor = self.actor(arg)
            actor["hidden"] = verb == "hide"
            self.add({"type": "starrailexpress:role_hide", "attachKeyFrame": True,
                      "parameters": {"linkId": arg, "visible": verb == "show"}})
            return

        if verb in ("die", "vanish"):
            actor = self.actor(arg)
            params = {"linkId": arg, "pos": list(actor["pos"])}
            if verb == "vanish":
                params["corpse"] = False
            actor["dead"] = True
            self.add({"type": "starrailexpress:role_death", "attachKeyFrame": True,
                      "parameters": params})
            return

        if verb in ("revive", "remove"):
            actor = self.actor(arg)
            self.add({"type": "clear_entities", "linkId": arg + "_body"})
            if verb == "revive":
                actor["dead"] = False
                actor["hidden"] = False
                self.add({"type": "starrailexpress:role_hide", "attachKeyFrame": True,
                          "parameters": {"linkId": arg, "visible": True}})
            return

        if verb in ('mob', 'patrol'):
            if verb == 'patrol':
                entity, where = 'noellesroles/road_vehicle', arg
            else:
                entity, where = arg.split(':')
            self.mob_seq += 1
            step = {'type': 'create_entity', 'entity': split_ref(entity, 'minecraft'),
                    'pos': self.point_of(where), 'yaw': 180.0,
                    'linkId': 'mob_%d' % self.mob_seq, 'attachKeyFrame': True}
            if verb == 'patrol':
                # CivilPoliceRole.policeCarStack、VehicleEntity.readAdditionalSaveData：
                # PonderActions 将 SNBT 合并到整车存档，车型与上限放在 Spec，当前血量在根节点。
                step['nbt'] = '{Spec:{model:"patrol",health:200},HP:200.0f}'
            self.add(step)
            return

        if verb == "skin":
            aid, target = arg.split(":")
            actor = self.actor(aid)
            if target in self.actors:
                skin = self.actors[target]["skin"]
            else:
                skin = self.skin_id(target)
            params = {"action": "skin", "linkId": aid}
            if skin:
                params["skin"] = skin
            actor["skin"] = skin
            self.role_action(**params)
            return

        if verb == "outline":
            aid, color = arg.split(":")
            self.actor(aid)
            value = "off" if color.lower() in ("off", "none") else hex_color(color)
            self.role_action(action="outline", linkId=aid, color=value)
            return

        if verb == "mark":
            pos = self.block_of(arg)
            self.add({"type": "highlight_section", "blockPos": pos, "blockPos2": pos,
                      "duration": 60, "color": "green", "attachKeyFrame": True})
            return

        if verb == "zone":
            where, _, radius = arg.partition(":")
            pos = self.block_of(where)
            reach = max(1, int(radius or 1))
            self.add({"type": "highlight_section",
                      "blockPos": [pos[0] - reach, pos[1] - 1, pos[2] - reach],
                      "blockPos2": [pos[0] + reach, pos[1], pos[2] + reach],
                      "duration": 90, "color": "green", "attachKeyFrame": True})
            return

        if verb == "success":
            pos = self.block_of(arg)
            self.add({"type": "indicate_success", "blockPos": [pos[0], 0, pos[2]],
                      "attachKeyFrame": True})
            return

        if verb == "alert":
            pos = self.block_of(arg)
            self.add({"type": "indicate_redstone", "blockPos": [pos[0], 0, pos[2]],
                      "attachKeyFrame": True})
            return

        if verb == "fx":
            particle, _, where = arg.partition(":")
            self.add({"type": "spawn_particles", "particle": split_ref(particle, "minecraft"),
                      "pos": self.point_of(where or "a"), "distribution": "box",
                      "spread": [0.35, 0.6, 0.35], "count": 8, "duration": 60,
                      "motion": [0.0, 0.04, 0.0]})
            return

        if verb == "sound":
            self.add({"type": "play_sound", "sound": split_ref(arg, "minecraft"),
                      "soundVolume": 1.0, "pitch": 1.0, "source": "master"})
            return

        if verb == "fog":
            self.add({"type": "starrailexpress:role_ambience", "attachKeyFrame": True,
                      "parameters": {"color": argb_signed(arg), "alpha": 0.45, "mode": "fog"}})
            return

        if verb == "block":
            block, _, where = arg.partition(":")
            self.place_block(self.block_id(block), block_pos(where), {})
            return

        if verb == "door":
            self.place_door(block_pos(arg), open_state=False)
            return

        if verb == "open":
            self.place_door(block_pos(arg), open_state=True)
            return

        if verb == "domain":
            self.add({"type": "starrailexpress:role_domain", "attachKeyFrame": True,
                      "parameters": {"domain": arg, "pos": [0, 0, 0]}})
            return

        if verb == "camera":
            self.add({"type": "rotate_camera_y", "degrees": float(arg), "duration": 40,
                      "attachKeyFrame": True})
            return

        raise ValueError("未知动作：%s" % verb)

    # ---- 方块 ----
    def place_block(self, block, pos, properties):
        if block == "minecraft:air":
            self.add({"type": "set_block", "block": "minecraft:air", "blockPos": pos,
                      "attachKeyFrame": True})
            return
        step = {"type": "set_block", "block": block, "blockPos": pos, "attachKeyFrame": True}
        if properties:
            step["blockProperties"] = properties
        self.add(step)

    def place_door(self, pos, open_state):
        """放 / 开一扇门：下半与上半各写一次，状态合法才能看到门扇转动。"""
        opened = "true" if open_state else "false"
        lower = {"half": "lower", "facing": "north", "open": opened, "hinge": "left"}
        upper = {"half": "upper", "facing": "north", "open": opened, "hinge": "left"}
        self.place_block("starrailexpress:light_blue_oak_door", pos, lower)
        self.place_block("starrailexpress:light_blue_oak_door",
                         [pos[0], pos[1] + 1, pos[2]], upper)


# ---------------------------------------------------------------- 场景组装

def find_relation_index(texts, role):
    """每种语言各自找「阵营关系」句的行号（只看第 2、3 行）。"""
    result = {}
    for loc in LOCALES:
        lines = texts.lines(role, loc)
        index = None
        for candidate in range(1, min(len(lines), 3)):
            value = plain(lines[candidate], loc).lower()
            if any(word.lower() in value for word in RELATION_WORDS[loc]):
                index = candidate
                break
        result[loc] = index
    return result


def faction_of(texts, role):
    zh = plain((texts.lines(role, "zh_cn") or [""])[0], "zh_cn")
    if "警长" in zh or "警長" in zh:
        return "vigilante"
    if "杀手" in zh or "殺手" in zh:
        return "killer"
    if "平民" in zh or "乘客" in zh:
        return "civilian"
    return None


def build_faction_scene(texts, role, title, set_name, structure):
    compiler = PlotCompiler(texts, role, set_name, structure)
    compiler.structure_step()
    compiler.create_actor("a", cell(ACTOR_SPAWNS["a"]))
    compiler.idle(20)

    faction_line = trilingual(*[plain((texts.lines(role, loc) or [""])[0], loc) for loc in LOCALES])
    compiler.say(faction_line)

    relation = find_relation_index(texts, role)
    if relation["zh_cn"] is not None:
        compiler.say(trilingual(*[
            plain(texts.lines(role, loc)[relation[loc]], loc) if relation[loc] is not None else ""
            for loc in LOCALES]))

    goal = texts.role_goal(role)
    if goal is None:
        kind = faction_of(texts, role)
        if kind in GENERIC_GOALS:
            goal = trilingual(*GENERIC_GOALS[kind])
    if goal is not None:
        compiler.say(goal)

    compiler.finish()
    return {"id": "faction", "title": title, "steps": compiler.steps}


def build_shop_scene(texts, role, title, set_name, structure):
    compiler = PlotCompiler(texts, role, set_name, structure)
    compiler.structure_step()
    compiler.create_actor("a", cell(ACTOR_SPAWNS["a"]))
    compiler.idle(20)
    compiler.add({"type": "starrailexpress:role_shop", "attachKeyFrame": True,
                  "parameters": {"role": role, "columns": 4}})
    compiler.overlay_active = True
    compiler.idle(80)
    compiler.dismiss()
    compiler.finish()
    return {"id": "shop", "title": title, "steps": compiler.steps}


def compile_item_list(texts, role):
    facts = texts.facts.get(role) or {}
    items = []
    for item in list(facts.get("initialItems") or []) + list(facts.get("shopItems") or []):
        if item and item not in items:
            items.append(item)
    if not items:
        items.append("starrailexpress:role_ponder_" + role)
    return items


def build_scene(role, stories, texts):
    title = texts.role_name(role)
    segments = []
    structures = []

    def remember(structure):
        if structure not in structures:
            structures.append(structure)

    # 第一段：阵营、胜利关系与目标。布景沿用第一段分镜的布景。
    first_set = stories[0][1] if stories else "room"
    first_structure = SETS.get(first_set)
    if first_structure is None:
        warn(role, "未知布景 %r，改用 room" % first_set)
        first_structure = SETS["room"]
    remember(first_structure)
    segments.append(build_faction_scene(texts, role, title, first_set, first_structure))

    used_ids = {"faction"}
    for plot in stories:
        theme, set_name, beats = plot[0], plot[1], plot[2:]
        structure = SETS.get(set_name)
        if structure is None:
            warn(role, "未知布景 %r，改用 room" % set_name)
            set_name, structure = "room", SETS["room"]
        remember(structure)
        compiler = PlotCompiler(texts, role, set_name, structure)
        compiler.structure_step()
        compiler.create_actor("a", cell(ACTOR_SPAWNS["a"]))
        for beat in beats:
            if len(beat) == 3:
                zh_ref, en_ref, actions = beat
                tw_ref = zh_ref
            elif len(beat) == 4:
                zh_ref, en_ref, tw_ref, actions = beat
            else:
                raise ValueError("%s 的分镜拍格式不对：%r" % (role, beat))
            texts.current_role = role
            zh = texts.resolve(zh_ref, "zh_cn")
            en = texts.resolve(en_ref, "en_us")
            tw = texts.resolve(tw_ref, "zh_tw")
            compiler.beat(actions, trilingual(zh, en, tw))
        compiler.finish()
        scene_id = theme
        suffix = 2
        while scene_id in used_ids:
            scene_id = "%s_%d" % (theme, suffix)
            suffix += 1
        used_ids.add(scene_id)
        segments.append({"id": scene_id, "title": title, "steps": compiler.steps})

    if role in EXTRA_SHOPS or (texts.facts.get(role) or {}).get("shopItems"):
        segments.append(build_shop_scene(texts, role, title, first_set, first_structure))

    scene = {
        "formatVersion": 1,
        "id": "starrailexpress:role_tutorial." + role,
        "items": compile_item_list(texts, role),
        "title": title,
        "structures": ["starrailexpress:" + name for name in structures],
        "tags": [],
        "customTags": {},
        "scenes": segments,
    }
    return scene


# ---------------------------------------------------------------- 主流程

def load_stories():
    stories = {}
    for path in sorted(glob.glob(os.path.join(STORY_DIR, "part*.py"))):
        spec = importlib.util.spec_from_file_location("ponder_" + os.path.basename(path)[:-3], path)
        module = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(module)
        for role, plots in getattr(module, "STORIES", {}).items():
            if role in HAND_TUNED:
                warn(role, "手工调整的场景不能被分镜覆盖，已跳过")
                continue
            if role in stories:
                warn(role, "分镜在多个 part 里重复出现，保留先读到的那份")
                continue
            stories[role] = plots
    return stories


def update_content():
    content = load_json(CONTENT)
    existing = []
    for entry in content.get("scenes", []):
        if "/" in entry and ":" not in entry:
            namespace, _, rest = entry.partition("/")
            entry = namespace + ":" + rest
        if entry not in existing:
            existing.append(entry)
    for path in sorted(glob.glob(os.path.join(SCENES_DIR, "role_tutorial_*.json"))):
        rel = "starrailexpress:ponderer/scenes/" + os.path.basename(path)
        if rel not in existing:
            existing.append(rel)
    existing.sort()
    content["scenes"] = existing
    with io.open(CONTENT, "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(content, ensure_ascii=False, indent=2))
        f.write("\n")
    return len(existing)


def main():
    texts = Texts()
    texts.current_role = ""
    stories = load_stories()
    written = []
    permitted = eligible_roles(texts.facts)
    for role in sorted(stories):
        if role not in permitted:
            warn(role, '未注册或属于其他模式，跳过')
            continue
        scene = build_scene(role, stories[role], texts)
        path = os.path.join(SCENES_DIR, "role_tutorial_%s.json" % role)
        with io.open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(json.dumps(scene, ensure_ascii=False, indent=2))
            f.write("\n")
        written.append(role)
    count = update_content()
    print("scenes written:", len(written))
    print("content entries:", count)
    print("warnings:", len(warnings))
    for item in warnings[:60]:
        print("  WARN", item)
    if len(warnings) > 60:
        print("  ... 其余 %d 条省略" % (len(warnings) - 60))


if __name__ == "__main__":
    main()
