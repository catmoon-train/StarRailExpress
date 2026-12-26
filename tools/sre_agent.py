"""SRE 源码定位：同一组只读函数供 CLI 与 MCP stdio 使用。"""

import argparse
import json
import re
import sys
from functools import lru_cache
from pathlib import Path
from time import perf_counter

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src/main/java"
RES = ROOT / "src/main/resources"
ENGINE = JAVA / "io/wifi/starrailexpress"
CONTENT = JAVA / "org/agmas/noellesroles"
HANDLER = CONTENT / "init/RoleShopHandler.java"
ROLE_KEY = "announcement.star.role."
ROLE_ID = re.compile(r"(?:(?P<namespace>[a-z0-9_.-]+):)?(?P<path>[a-z0-9_./-]+)")
JSON_PAIR = re.compile(r'("(?:[^"\\]|\\.)+")\s*:\s*("(?:[^"\\]|\\.)*")')
LANGUAGES = ("zh_cn", "zh_tw", "en_us")


@lru_cache(maxsize=128)
def _read(path, mtime_ns, size):
    return path.read_text(encoding="utf-8-sig")


def source(path):
    stat = path.stat()
    return _read(path, stat.st_mtime_ns, stat.st_size)


def anchor(path, text, offset):
    line = text.count("\n", 0, offset) + 1
    start = text.rfind("\n", 0, offset) + 1
    end = text.find("\n", offset)
    return {"path": path.relative_to(ROOT).as_posix(), "line": line,
            "text": text[start:None if end < 0 else end].strip()[:240]}


@lru_cache(maxsize=64)
def lang_entries(text):
    return tuple((json.loads(match[1]), json.loads(match[2]), match.start())
                 for match in JSON_PAIR.finditer(text))

def lang_key(key):
    hits = []
    for locale in LANGUAGES:
        for path in sorted((RES / "assets").glob(f"*/lang/{locale}.json")):
            text = source(path)
            if key not in text:
                continue
            hits.extend({"locale": locale, "value": value, **anchor(path, text, offset)}
                        for candidate, value, offset in lang_entries(text) if candidate == key)
    return {"key": key, "matches": hits,
            "missing_locales": [locale for locale in LANGUAGES if not any(h["locale"] == locale for h in hits)]}


def names_for(name):
    found = set()
    for locale in LANGUAGES:
        text = source(RES / f"assets/role_name_goals/lang/{locale}.json")
        for key, value, _ in lang_entries(text):
            if key.startswith(ROLE_KEY) and value.strip().casefold() == name.casefold():
                # 短键与历史命名空间键可能同时存在；真实命名空间交给注册或数据包确认。
                found.add(key[len(ROLE_KEY):].rsplit(".", 1)[-1])
    return found


def registrations(role_path, namespace):
    candidates = sorted((CONTENT / "role").rglob("*Roles.java")) + [
        ENGINE / "api/TMMRoles.java", ENGINE / "game/roles/SpecialGameModeRoles.java",
        JAVA / "pro/fazeclan/river/stupid_express/constants/SERoles.java",
    ]
    pattern = re.compile(r'\bResourceLocation\s+(\w+)\s*=\s*([^;]*?"' + re.escape(role_path) + r'"[^;]*);')
    for path in candidates:
        if not path.is_file():
            continue
        text = source(path)
        for match in pattern.finditer(text):
            symbol, value = match.groups()
            if re.search(r'\bNoellesroles\.id\s*\(', value):
                ns = "noellesroles"
            elif re.search(r'\bBounsRoles\.id\s*\(', value):
                ns = "bouns"
            elif explicit := re.search(r'fromNamespaceAndPath\(\s*"([^"]+)"\s*,', value):
                ns = explicit[1]
            else:
                ns = None
            if ns is None and re.match(r'id\s*\(', value):
                declared = re.search(r'\bNAMESPACE\s*=\s*"([^"]+)"', text)
                ns = declared[1] if declared else None
            if namespace and ns != namespace:
                continue
            yield ns, path, text, match, symbol


def project_packs(query):
    roots = [RES / "data", *sorted((ROOT / "examples").glob("*/data"))]
    for data in roots:
        for path in sorted(data.glob("*/sre_roles/**/*.json")):
            text = source(path)
            try:
                raw = json.loads(text)
            except json.JSONDecodeError:
                continue  # 正在编辑的无效 JSON 不能作为可靠身份来源。
            if not isinstance(raw, dict):
                continue
            entries = raw["roles"] if isinstance(raw.get("roles"), list) else [raw]
            for entry in entries:
                if not isinstance(entry, dict):
                    continue
                role_path = entry.get("englishId")
                if not isinstance(role_path, str) or not role_path.strip():
                    role_path = path.stem
                role_id = f"customrole:{role_path}"
                if query.casefold() not in {role_path, role_id, str(entry.get("displayName", "")).casefold()}:
                    continue
                # 集合文件的条目不一定相邻，集合返回文件入口而不是猜行号。
                match = re.search(r'"shopEntries"\s*:', text) if len(entries) == 1 else None
                yield role_id, {**anchor(path, text, match.start() if match else 0),
                                "has_shop_entries": "shopEntries" in entry, "example": data != RES / "data"}


def implementation(text, class_name):
    if "." in class_name:
        return [JAVA / (class_name.replace(".", "/") + ".java")]
    imported = re.search(r"\bimport\s+([\w.]+\." + re.escape(class_name) + r");", text)
    if imported:
        return [JAVA / (imported[1].replace(".", "/") + ".java")]
    return sorted(JAVA.rglob(class_name + ".java"))


def shop_sources(path, text, match, symbol, role_path):
    result = {"registration": [anchor(path, text, match.start())], "role_override": [], "handler": []}
    name = re.escape(symbol)
    # 注册可能换行、使用全限定类名，或直接构造 SRERole。命中不足时仍保留 ID 声明作跳转线索。
    for constructor in re.finditer(r"\bnew\s+([\w.]*Role)\s*\(\s*" + name + r"\b", text):
        result["registration"].append(anchor(path, text, constructor.start()))
        if constructor[1].rsplit(".", 1)[-1] == "SRERole":
            continue
        for java in implementation(text, constructor[1]):
            if java.is_file():
                body = source(java)
                result["role_override"].extend(anchor(java, body, found.start()) for found in re.finditer(
                    r"\b(?:public|protected)\s+List<ShopEntry>\s+getShopEntries\s*\(", body))
    handler = source(HANDLER)
    role_symbol = re.escape(path.stem) + r"\." + re.escape(symbol.removesuffix("_ID")) + r"(?:_ID)?\b"
    topics = [role_symbol, '"' + re.escape(role_path) + '"']
    # 将注册引用所在行和同一 shop 列表的组装位置一起返回。
    for registered in re.finditer(r"\bcustomEntries\.put\s*\(\s*" + role_symbol +
                                 r"(?:\.getIdentifier\(\))?\s*,\s*(\w+)\b", handler):
        variable = registered[1]
        result["handler"].append(anchor(HANDLER, handler, registered.start()))
        if variable.isupper() or variable.lower() not in {"shop", "entries", "shopentries"}:
            topics.append(r"\b" + re.escape(variable) + r"\b")
        else:
            # 通用变量名仅在同一注册附近给出候选，不跨职业检索整个文件。
            start = max(0, handler.rfind("\n        {", 0, registered.start()))
            for item in re.finditer(r"\b" + re.escape(variable) + r"\.(?:add|addAll)\s*\(",
                                    handler[max(start, registered.start() - 3000):registered.start()]):
                result["handler"].append(anchor(HANDLER, handler, max(start, registered.start() - 3000) + item.start()))
    result["handler"].extend(anchor(HANDLER, handler, found.start())
                             for found in re.finditer("|".join(topics), handler))
    for key, entries in result.items():
        result[key] = list({(a["path"], a["line"]): a for a in entries}.values())[:18]
    return result


def role_shop(query):
    raw = query.strip()
    literal = ROLE_ID.fullmatch(raw)
    namespace = literal["namespace"] if literal else None
    # 不把用户输入解释为任意磁盘路径。
    if literal and any(x in {"", ".", ".."} for x in literal["path"].split("/")):
        raise ValueError("职业 ID 的路径段无效")
    paths = ({literal["path"]} if literal else set()) | (set() if namespace else names_for(raw))
    roles = {}
    for role_path in sorted(paths):
        for ns, path, text, match, symbol in registrations(role_path, namespace):
            key = f"{ns}:{role_path}" if ns else f"?:{role_path}"
            entry = roles.setdefault(key, {"id": key, "registration": [], "role_override": [],
                                           "handler": [], "datapack": []})
            for kind, hits in shop_sources(path, text, match, symbol, role_path).items():
                entry[kind].extend(hits)
    for key, hit in project_packs(raw):
        paths.add(key.split(":", 1)[1])
        roles.setdefault(key, {"id": key, "registration": [], "role_override": [],
                               "handler": [], "datapack": []})["datapack"].append(hit)
    return {
        "query": query, "status": "ambiguous" if len(roles) > 1 else "found" if roles else "not_found",
        "role_paths": sorted(paths), "candidates": list(roles.values()),
        "guide": "docs/agent/role-shop.md",
        "note": "仅为源码候选：未运行 Java，不解析继承、扩展模组或服务器配置；示例数据包不代表已启用。",
    }


def role_overview(query):
    shop = role_shop(query)
    overviews = []
    for cand in shop["candidates"]:
        role_id = cand["id"]
        short_id = role_id.split(":", 1)[-1]
        role_files = []
        for hit in cand["registration"]:
            reg_file = ROOT / hit["path"]
            if reg_file.is_file():
                txt = source(reg_file)
                for m in re.finditer(r"\bnew\s+([\w.]*Role)\s*\(", txt):
                    cls_name = m[1].rsplit(".", 1)[-1]
                    if cls_name != "SRERole":
                        for jf in implementation(txt, m[1]):
                            if jf.is_file() and short_id.replace("_", "") in jf.stem.casefold().replace("_", ""):
                                role_files.append(jf.relative_to(ROOT).as_posix())
        if not role_files:
            role_files = [p.relative_to(ROOT).as_posix() for p in sorted(CONTENT.rglob("*.java"))
                          if p.stem.casefold().replace("_", "") in {short_id.replace("_", ""), short_id.replace("_", "") + "role"}][:6]
        lang_hits = []
        for key_candidate in (f"announcement.star.role.{short_id}", f"roleid.{short_id}"):
            lk = lang_key(key_candidate)
            if lk["matches"]:
                lang_hits.append(lk)
        overviews.append({
            "id": role_id,
            "registration": cand["registration"],
            "role_classes": sorted(set(role_files)),
            "shop_override": cand["role_override"],
            "shop_handler": cand["handler"][:6],
            "datapack": cand["datapack"],
            "locales": lang_hits,
        })
    return {"query": query, "status": shop["status"], "roles": overviews}


def item_lookup(query):
    raw = query.strip()
    literal = ROLE_ID.fullmatch(raw)
    if literal and any(x in {"", ".", ".."} for x in literal["path"].split("/")):
        raise ValueError("物品 ID 的路径段无效")
    target_id = literal["path"] if literal else None
    matched_ids = {target_id} if target_id else set()
    lang_matches = []
    for locale in LANGUAGES:
        for path in sorted((RES / "assets").glob(f"*/lang/{locale}.json")):
            txt = source(path)
            if raw not in txt and (not target_id or target_id not in txt):
                continue
            for k, v, off in lang_entries(txt):
                if (target_id and k.endswith(f".{target_id}") and k.startswith("item.")) or v.strip().casefold() == raw.casefold():
                    lang_matches.append({"locale": locale, "key": k, "value": v, **anchor(path, txt, off)})
                    if k.startswith("item."):
                        parts = k.split(".")
                        if len(parts) >= 3:
                            matched_ids.add(parts[2])
    models, textures, java_regs = [], [], []
    for iid in sorted(matched_ids):
        for mp in sorted((RES / "assets").glob(f"*/models/item/{iid}.json")):
            models.append(mp.relative_to(ROOT).as_posix())
        for tp in sorted((RES / "assets").glob(f"*/textures/item/{iid}.png")):
            textures.append(tp.relative_to(ROOT).as_posix())
        pat = re.compile(r'"' + re.escape(iid) + r'"')
        for jp in sorted(JAVA.rglob("*Items.java")):
            txt = source(jp)
            for m in pat.finditer(txt):
                java_regs.append(anchor(jp, txt, m.start()))
    return {
        "query": query,
        "item_ids": sorted(matched_ids),
        "registrations": java_regs[:12],
        "models": models,
        "textures": textures,
        "locales": lang_matches[:18],
    }


TOOLS = {
    "sre_role_shop": (role_shop, "query", "按职业中文/英文显示名、短 ID 或完整 ID 定位商店源码和数据包候选。"),
    "sre_lang_key": (lang_key, "key", "按完整本地化键查简中、繁中、英语文件和行号；同时返回缺失语言。"),
    "sre_role_overview": (role_overview, "query", "按职业名或 ID 一次定位注册位置、Role 实现类、商店与三语词条。"),
    "sre_item_lookup": (item_lookup, "query", "按物品 ID 或显示名一次定位 *Items 注册、models/item、textures/item 与三语词条。"),
}
PROTOCOLS = ("2025-11-25", "2025-06-18", "2025-03-26", "2024-11-05")


def encode(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":"))


def invoke(name, arguments):
    if name not in TOOLS:
        raise ValueError("未知工具")
    function, field, _ = TOOLS[name]
    if not isinstance(arguments, dict) or set(arguments) != {field}:
        raise ValueError(f"需要且只接受参数 {field}")
    value = arguments[field]
    if not isinstance(value, str) or not value.strip() or len(value) > 200:
        raise ValueError(f"{field} 必须是 1–200 字符的非空字符串")
    return function(value.strip())


def tool_definitions():
    for name, (_, field, description) in TOOLS.items():
        yield {"name": name, "description": description, "annotations": {"readOnlyHint": True, "openWorldHint": False},
               "inputSchema": {"type": "object", "properties": {field: {"type": "string", "minLength": 1, "maxLength": 200}},
                               "required": [field], "additionalProperties": False}}


def handle(message):
    def error(code, text):
        return {"jsonrpc": "2.0", "id": request_id, "error": {"code": code, "message": text}}

    request_id = message.get("id") if isinstance(message, dict) else None
    if not isinstance(message, dict) or message.get("jsonrpc") != "2.0" or not isinstance(message.get("method"), str):
        return error(-32600, "Invalid request")
    if "id" not in message:
        return None
    method = message["method"]
    params = message.get("params", {})
    if not isinstance(params, dict):
        return error(-32602, "Invalid params")
    if method == "initialize":
        protocol = params.get("protocolVersion")
        result = {"protocolVersion": protocol if protocol in PROTOCOLS else PROTOCOLS[0],
                  "capabilities": {"tools": {}}, "serverInfo": {"name": "sre-agent", "version": "1.0.0"}}
    elif method == "ping":
        result = {}
    elif method == "tools/list":
        result = {"tools": list(tool_definitions())}
    elif method == "tools/call":
        if not isinstance(params.get("name"), str) or params["name"] not in TOOLS:
            return error(-32602, "Unknown tool")
        try:
            content = encode(invoke(params["name"], params.get("arguments", {})))
            result = {"content": [{"type": "text", "text": content}]}
        except (ValueError, OSError) as exc:
            result = {"content": [{"type": "text", "text": str(exc)}], "isError": True}
    else:
        return error(-32601, "Method not found")
    return {"jsonrpc": "2.0", "id": request_id, "result": result}


def serve():
    for line in sys.stdin.buffer:
        try:
            reply = handle(json.loads(line))
        except (ValueError, UnicodeError):
            reply = {"jsonrpc": "2.0", "id": None, "error": {"code": -32700, "message": "Parse error"}}
        if reply is not None:
            sys.stdout.buffer.write((encode(reply) + "\n").encode("utf-8"))
            sys.stdout.buffer.flush()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("shop", help="定位职业商店").add_argument("query")
    commands.add_parser("lang", help="定位三语词条").add_argument("key")
    commands.add_parser("role", help="定位职业注册、实现类、商店与词条全景").add_argument("query")
    commands.add_parser("item", help="定位物品注册、模型、贴图与词条").add_argument("query")
    commands.add_parser("mcp", help="启动只读 MCP stdio 服务")
    config = commands.add_parser("config", help="输出当前项目可导入的 MCP JSON")
    config.add_argument("--context7", action="store_true", help="额外包含 Context7 远程 MCP")
    args = parser.parse_args()
    if args.command == "config":
        servers = {"sre-agent": {
            "command": Path(sys.executable).as_posix(),
            "args": ["-X", "utf8", (ROOT / "tools/sre_agent.py").as_posix(), "mcp"],
        }}
        if args.context7:
            servers["context7"] = {"type": "http", "url": "https://mcp.context7.com/mcp"}
        print(json.dumps({"mcpServers": servers}, ensure_ascii=False, indent=2))
        return
    if args.command == "mcp":
        serve()
        return
    started = perf_counter()
    cmd_to_tool = {
        "shop": "sre_role_shop",
        "lang": "sre_lang_key",
        "role": "sre_role_overview",
        "item": "sre_item_lookup",
    }
    try:
        name = cmd_to_tool[args.command]
        field = TOOLS[name][1]
        result = invoke(name, {field: getattr(args, field)})
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    result["elapsed_ms"] = round((perf_counter() - started) * 1000, 2)
    print(json.dumps(result, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
