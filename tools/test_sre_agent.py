"""定向回归：真实源码锚点、合成数据包边界及 MCP stdio 子进程。"""

import json
import subprocess
import sys
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

import sre_agent as agent


class LocatorTest(unittest.TestCase):
    def role(self, query, expected_id):
        result = agent.role_shop(query)
        self.assertEqual(result["status"], "found", result)
        self.assertEqual([r["id"] for r in result["candidates"]], [expected_id])
        role = result["candidates"][0]
        for kind in ("handler", "role_override", "registration", "datapack"):
            for hit in role[kind]:
                path = agent.ROOT / hit["path"]
                self.assertEqual(agent.source(path).split("\n")[hit["line"] - 1].strip()[:240], hit["text"])
        return role

    def test_handler_includes_item_definition_not_just_registration(self):
        role = self.role("咒术师", "noellesroles:warlock")
        self.assertTrue(any("CROWBAR" in hit["text"] for hit in role["handler"]))

    def test_override_and_namespace(self):
        role = self.role("noellesroles:eagle", "noellesroles:eagle")
        self.assertTrue(any(hit["path"].endswith("EagleRole.java") for hit in role["role_override"]))
        self.role("作家", "bouns:writer")
        self.assertEqual(agent.role_shop("noellesroles:writer")["status"], "not_found")

    def test_data_pack_uses_runtime_id_and_preserves_ambiguity(self):
        with TemporaryDirectory() as scratch:
            root = Path(scratch)
            res = root / "resources"
            path = res / "data/demo/sre_roles/sample.json"
            path.parent.mkdir(parents=True)
            path.write_text('{"englishId":"warlock","displayName":"检票员","shopEntries":[]}', encoding="utf-8")
            with patch.multiple(agent, ROOT=root, RES=res), patch.object(agent, "names_for", return_value=set()), \
                    patch.object(agent, "registrations", return_value=iter([(None, None, None, None, None)])), \
                    patch.object(agent, "shop_sources", return_value={}):
                self.assertEqual(agent.role_shop("warlock")["status"], "ambiguous")
            with patch.multiple(agent, ROOT=root, RES=res), patch.object(agent, "names_for", return_value=set()):
                role = self.role("检票员", "customrole:warlock")
                self.assertTrue(role["datapack"][0]["has_shop_entries"])
                path.with_name("fallback.json").write_text('{"roles":[{"displayName":"回退职业"}]}', encoding="utf-8")
                self.role("回退职业", "customrole:fallback")
                self.assertEqual(agent.role_shop("demo:warlock")["status"], "not_found")

    def test_language_exact_key(self):
        result = agent.lang_key("announcement.star.role.warlock")
        self.assertEqual({h["locale"] for h in result["matches"]}, set(agent.LANGUAGES))
        self.assertEqual(result["missing_locales"], [])
        self.assertEqual(agent.lang_key("announcement.star.role.warloc")["missing_locales"], list(agent.LANGUAGES))

    def test_warm_cache_sees_changes(self):
        with TemporaryDirectory() as scratch:
            path = Path(scratch) / "test.json"
            path.write_text('{"test":"原文"}', encoding="utf-8")
            self.assertEqual(agent.lang_entries(agent.source(path))[0][1], "原文")
            path.write_text('{"test":"修改后"}', encoding="utf-8")
            self.assertEqual(agent.lang_entries(agent.source(path))[0][1], "修改后")

    def test_role_overview_and_item_lookup(self):
        ov = agent.role_overview("咒术师")
        self.assertEqual(ov["status"], "found")
        self.assertEqual(ov["roles"][0]["id"], "noellesroles:warlock")
        self.assertTrue(ov["roles"][0]["locales"])
        it = agent.item_lookup("crowbar")
        self.assertIn("crowbar", it["item_ids"])
        self.assertTrue(it["models"] or it["registrations"])
        with self.assertRaises(ValueError):
            agent.item_lookup("../secret")



class McpTest(unittest.TestCase):
    def test_generated_config_runs_from_another_directory(self):
        script = agent.ROOT / "tools/sre_agent.py"
        cfg = json.loads(subprocess.check_output([sys.executable, "-X", "utf8", str(script), "config"]))
        server = cfg["mcpServers"]["sre-agent"]
        def request(method, id=None, **params):
            req = {"jsonrpc": "2.0", "method": method, "params": params}
            if id is not None:
                req["id"] = id
            return json.dumps(req, ensure_ascii=False).encode("utf-8")
        wire = b"\n".join([
            request("initialize", 1, protocolVersion="2025-06-18"),
            request("notifications/initialized"), request("tools/list", 2),
            request("tools/call", 3, name="sre_role_shop", arguments={"query": "咒术师"}),
            request("tools/call", 4, name="sre_lang_key", arguments={"key": "announcement.star.role.warlock"}),
            request("tools/call", 5, name="sre_role_shop", arguments={"query": "../outside"}),
            request("tools/call", 6, name="sre_lang_key", arguments={"key": []}),
            b"{invalid", request("ping", 7), b"",
        ])
        run = subprocess.run([server["command"], *server["args"]], cwd=script.parent.parent.parent,
                             input=wire, capture_output=True, check=True, timeout=10)
        self.assertEqual(run.stderr, b"")
        replies = {r["id"]: r for r in map(json.loads, run.stdout.splitlines())}
        self.assertEqual(list(replies), [1, 2, 3, 4, 5, 6, None, 7])
        self.assertEqual(replies[1]["result"]["protocolVersion"], "2025-06-18")
        self.assertEqual({t["name"] for t in replies[2]["result"]["tools"]}, set(agent.TOOLS))
        self.assertEqual(json.loads(replies[3]["result"]["content"][0]["text"])["candidates"][0]["id"], "noellesroles:warlock")
        self.assertEqual(len(json.loads(replies[4]["result"]["content"][0]["text"])["matches"]), 3)
        self.assertTrue(replies[5]["result"]["isError"])
        self.assertTrue(replies[6]["result"]["isError"])
        self.assertEqual(replies[None]["error"]["code"], -32700)
        self.assertEqual(replies[7]["result"], {})


if __name__ == "__main__":
    unittest.main()
