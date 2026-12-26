# SRE：MCP 接入和工具选型

## 默认：本地只读源码定位

要求 Python 3.10+，无 pip 依赖，不连接服务器，也不需要启动 Minecraft。命令在 `StarRailExpress/` 执行：

```bash
python -X utf8 tools/sre_agent.py config
```

复制输出的 `mcpServers` JSON，在 PI-Desktop **设置 → MCP → 当前项目 → 导入 JSON** 中导入。若版本不显示导入按钮，手动添加 stdio 服务，填输出里的 `command` 和 `args`（逐项填）；不要给单项额外加引号。点测试连接，确认有 `sre_role_shop` 和 `sre_lang_key`，再在当前会话授权。换机器或移动项目后重新生成。配置无需凭据，不要把含机器绝对路径的生成结果提交到 Git。

| 工具 | 示例参数 | 返回 |
| --- | --- | --- |
| `sre_role_shop` | `{"query":"咒术师"}` | ID、职业覆盖、全局注册、数据包的候选路径/行号 |
| `sre_lang_key` | `{"key":"announcement.star.role.warlock"}` | 文件、原文、行号、缺失语言 |
| `sre_role_overview` | `{"query":"咒术师"}` | 职业注册、Role 实现类、商店覆盖与三语词条全景 |
| `sre_item_lookup` | `{"query":"crowbar"}` | `*Items` 注册、`models/item`、`textures/item` 与三语词条 |

没有配置 MCP 时，CLI 做同一件事：`python -X utf8 tools/sre_agent.py shop "咒术师"` / `lang "announcement.star.role.warlock"` / `role "咒术师"` / `item "crowbar"`。返回以主仓库为相对根；查到候选后读原文件，不能把静态命中当成运行时真值。`elapsed_ms` 是定位时间，不包括 Python 启动、模型推理或 Gradle。回归测试：`python -B -X utf8 tools/test_sre_agent.py`。

## 按任务加，不要全部常开


只想额外导入 Context7 时，用 `python -X utf8 tools/sre_agent.py config --context7` 生成带远程地址的配置；导入后仍需按宿主提示完成认证与会话授权。

| 工具 | 何时打开 | 如何接入 |
| --- | --- | --- |
| [Serena](https://github.com/oraios/serena) | 多包 Java 符号查找、重构前查引用；单点改先用本地工具 | 按[安装说明](https://github.com/oraios/serena/blob/main/docs/02-usage/010_installation.md)安装 Serena；stdio `command=serena`，参数 `start-mcp-server`、`--project`、主仓库绝对路径。按[配置说明](https://github.com/oraios/serena/blob/main/docs/02-usage/050_configuration.md)将项目设为 `read_only: true`，会话只授权需要的符号查询工具；首次 Java 索引不计入快修耗时。 |
| [Context7](https://github.com/upstash/context7) | 查 Fabric、Gradle 等公开依赖文档；结果与项目中的 MC 1.21.1、映射、实际依赖版本交叉核对 | Streamable HTTP：`https://mcp.context7.com/mcp`，按[官方客户端指南](https://github.com/upstash/context7/blob/master/docs/resources/all-clients.mdx)配置认证。只发送公开库名/版本/问题，不发私有项目源码或世界数据。 |
| [GitHub 官方 MCP](https://github.com/github/github-mcp-server) | 查历史 Issue、PR、发布；纯本地问题不用开 | 安装[官方发行二进制](https://github.com/github/github-mcp-server/releases)后用 stdio，参数 `stdio`、`--read-only`、`--toolsets=repos,issues,pull_requests`；凭据用宿主的秘密配置提供 `GITHUB_PERSONAL_ACCESS_TOKEN`，只授所需仓库的读取权限。见[官方服务器配置](https://github.com/github/github-mcp-server/blob/main/docs/server-configuration.md)。 |
| Function-Editer（项目已有） | 需要查实际运行中的自定义职业、数据包 schema，或执行已授权的热更新 | Streamable HTTP：`http://127.0.0.1:25589/mcp`；先在已进入目标世界的 OP 客户端检查 `http://127.0.0.1:25589/health`。源码快线不依赖它；授权局部重载前先确认连接的是目标世界。 |

Function-Editer 的详细操作见集成工作区 `AGENTS.md` 的 `sre-datapack-content` 入口；单独克隆主仓库时可改读 [API](../AI必读/api.md) 和 function-editer 模块源码。PI-Desktop 操作见[使用指南](https://pi-desktop.app/docs/)。不要为了提速再装全量文件系统、Git 或 shell MCP：本地工具已覆盖，重复工具增加选择成本。第三方服务的安装、认证和试连不属于默认快修路径。
