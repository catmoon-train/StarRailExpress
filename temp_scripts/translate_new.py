"""Translate only the newly-added catalog keys (not yet in cache)."""
import json, os, re, time, urllib.request, urllib.parse
from concurrent.futures import ThreadPoolExecutor

ROOT = r"d:\gengxin\StarRailExpress"
CAT = os.path.join(ROOT, "temp_scripts", "i18n_catalog.json")
CACHE = os.path.join(ROOT, "temp_scripts", "translation_cache.json")
SEP = " ||SRESEP|| "

data = json.load(open(CAT, encoding="utf-8"))
unique = data["unique"]
cache = json.load(open(CACHE, encoding="utf-8")) if os.path.exists(CACHE) else {}

COLOR = re.compile(r'§[0-9a-fk-orA-FK-OR]')
PH = re.compile(r'%[-+#0-9.$]*[a-zA-Z]')

def protect(text):
    tokens = []
    def sub(m):
        tok = f"ZSREX{len(tokens)}Q"
        tokens.append((tok, m.group(0)))
        return tok
    out = COLOR.sub(sub, text)
    out = PH.sub(sub, out)
    return out.replace("\n", " ZSRETNLQ ").replace("\r", ""), tokens

def restore(text, tokens):
    out = text
    for tok, val in sorted(tokens, key=lambda kv: -len(kv[0])):
        out = out.replace(tok, val)
    return re.sub(r'[ \t]+\n', '\n', out.replace("ZSRETNLQ", "\n"))

def api(texts, target):
    params = urllib.parse.urlencode({"client": "gtx", "sl": "zh-CN", "tl": target,
                                     "dt": "t", "q": SEP.join(texts)})
    url = "https://translate.googleapis.com/translate_a/single?" + params
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
    for attempt in range(5):
        try:
            raw = urllib.request.urlopen(req, timeout=30).read().decode("utf-8")
            obj = json.loads(raw)
            res = "".join(p[0] for p in obj[0] if p and p[0])
            parts = res.split(SEP)
            if len(parts) != len(texts):
                raise ValueError("alignment")
            return parts
        except urllib.error.HTTPError as e:
            if e.code == 429:
                time.sleep(5 + attempt * 5)
                continue
            time.sleep(1 + attempt)
        except Exception:
            time.sleep(1 + attempt)
    raise RuntimeError("translate failed")

todo = [(k, t) for k, t in unique.items()
        if f"en_us::{t}" not in cache or f"zh_tw::{t}" not in cache]
print(f"todo={len(todo)}", flush=True)

def job(pair):
    k, t = pair
    p, toks = protect(t)
    res = {}
    for target, tag in [("en", "en_us"), ("zh-TW", "zh_tw")]:
        if f"{tag}::{t}" in cache:
            continue
        try:
            o = api([p], target)[0]
        except Exception:
            o = t
        res[f"{tag}::{t}"] = restore(o, toks)
    return res

with ThreadPoolExecutor(max_workers=3) as ex:
    for n, res in enumerate(ex.map(job, todo), 1):
        cache.update(res)
        if n % 10 == 0:
            json.dump(cache, open(CACHE, "w", encoding="utf-8"), ensure_ascii=False)
            print(f"progress {n}/{len(todo)}", flush=True)

json.dump(cache, open(CACHE, "w", encoding="utf-8"), ensure_ascii=False)
print("done", len(cache), flush=True)
