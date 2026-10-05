# Can Hermes use the two Notion skills as they are?

Research for issue #25 (map #22). Checked 2026-10-05 against the Hermes docs, the
`NousResearch/hermes-agent` source on `main` (last push 2026-10-05), and the agentskills.io spec.

## Answer

**Yes, Hermes can load them, but they need small edits.** Both files parse as valid
agentskills.io skills. Hermes offers them on `/v1/chat/completions` requests, and it can reach the
same hosted Notion MCP server. Three things stop them working well unedited:

1. Hermes cuts every description in its skill index to 60 characters, which removes the trigger phrases.
2. The Notion tool name differs in Hermes.
3. The check-in confirmation depends on a timezone that Hermes does not supply by default.

## 1. Skill format and frontmatter

- agentskills.io requires only `name` and `description`. `name` may be up to 64 characters, lowercase letters, digits and hyphens, and "Must match the parent directory name". `description` may be up to 1024 characters. Optional fields are `license`, `compatibility`, `metadata` and `allowed-tools`. Source: <https://agentskills.io/specification>
- Hermes says its skills "are compatible with the agentskills.io open standard". On top of that it adds `version`, `platforms` (host OS), `required_environment_variables`, and `metadata.hermes.*`. The Hermes fields are `tags`, `category`, `requires_toolsets`, `fallback_for_toolsets`, `requires_tools`, `fallback_for_tools` and `config`. Source: <https://hermes-agent.nousresearch.com/docs/user-guide/features/skills>
- Hermes also enforces `MAX_NAME_LENGTH = 64` and `MAX_DESCRIPTION_LENGTH = 1024` in `tools/skills_tool_plugin.py`.
- Both skills have only `name` and `description`. The names match their folders. The descriptions are 888 characters (check-in) and 766 characters (tasks). **The frontmatter is valid as it is.**
- `skill_view` refuses a skill that contains any of these strings: "ignore previous instructions", "you are now", "system prompt:", `<system>` and a few similar ones (`tools/skills_tool_plugin.py:17`, check at `:144`). Neither skill contains any of them.

## 2. Where skills live

- The main directory is `~/.hermes/skills/`, which the docs call "the primary directory and source of truth". Hermes also reads project-local `.hermes/skills/` or `.agents/skills/`, a profile directory, `skills.create_dir`, and `skills.external_dirs`. A project-local skill overrides a profile one, and so on down that list, for skills with the same name. Source: the skills docs page above, and `build_skills_system_prompt` in `agent/prompt_builder.py`.
- The category comes from the folder path (`_build_snapshot_entry`, `agent/prompt_builder.py:1266`). Hermes takes the skill name from the parent folder.
- Install path: `~/.hermes/skills/<category>/notion-quick-checkin-intake/SKILL.md` and `~/.hermes/skills/<category>/notion-tasks-intake/SKILL.md`, for example with `<category>` set to `productivity`. Keep the folder names exactly as they are.

## 3. How Hermes chooses a skill

- **Progressive disclosure:** Hermes puts a compact skill index in the system prompt. The model then calls `skill_view(name)` to load the full `SKILL.md`. `skills_list()` returns the full metadata. Source: the skills docs page.
- The index is rendered by `_render_skills_index` (`agent/prompt_builder.py:1402`), which tells the model:
  > "If a skill matches or is even partially relevant to your task, you MUST load it with skill_view(name) and follow its instructions."
- The model makes the choice from the index alone. Nothing in code matches the incoming message against skills.
- **The index truncates each description to 60 characters** (`agent/skill_utils.py:822`):
  > `SKILL_PROMPT_DESC_LIMIT = 60` … `desc[:SKILL_PROMPT_DESC_LIMIT - 3] + "..."`

  It is a module constant, not a config key. So the model only sees:
  - `notion-quick-checkin-intake: Logs food, drink, symptoms, energy, brain fog, or supplem...`
  - `notion-tasks-intake: Captures a new task into Gaz's Tasks database in Notion a...`

  The trigger phrases "add to my log" and "new task" are cut off, and so are all the voice-garble variants. The model could still guess from the names for "new task …". It is much less reliable for "add to my blog, banana". **This is the main edit.**
- **Slash commands:** `/skill-name` works in the CLI and on messaging platforms. The API-server code (`gateway/platforms/api_server*.py`) never calls the skill-command expansion (`build_skill_invocation_message` is used by `gateway/run_inbound.py` and `webhook.py`). Treat `/notion-tasks-intake …` as **not available** over `/v1/chat/completions` unless a live test shows otherwise.
- **Competing bundled skill:** Hermes ships `skills/productivity/notion` ("Notion API + ntn CLI"). That skill uses the REST API with `NOTION_API_KEY`. Because the index says to load anything "even partially relevant", the model may load it as well and move toward REST and curl. Disable or remove that bundled skill on this install.

## 4. Are skills active on API-server requests?

**Yes.**

- `/v1/chat/completions` builds a full agent with `"platform": "api_server"` and `enabled_toolsets = _get_platform_tools(user_config, "api_server")` (`gateway/platforms/api_server.py:2401-2421`).
- The default toolset for that platform is `hermes-api-server`, defined as `_core_without("text_to_speech", "clarify", "computer_use", ...)` (`toolsets.py:204`).
- The core list includes `"skills_list", "skill_view", "skill_manage"` (`toolsets.py:17`).
- `_get_platform_tools` defaults to `include_default_mcp_servers=True` (`hermes_cli/tools_config.py:564`), so configured MCP servers such as Notion are included on the API server.
- The docs agree:
  > "Your agent keeps all its tools, memory, and skills."

  A client `system` message is "layered on top" of the core prompt and does not replace it (`api_server_openai_routes.py:658`). Source: <https://hermes-agent.nousresearch.com/docs/user-guide/features/api-server>
- API requests do not use the shorter one-shot index. `is_single_query_session()` is only true for the CLI `-q` marker (`agent/oneshot_footprint.py:24`).
- `clarify` is not available on the API server. That does not matter here: the check-in skill's single allowed question ("Didn't catch that — what am I logging?") is plain reply text.
- Chat Completions is stateless. The session ID is derived from the system prompt plus the first user message (`api_server_openai_routes.py:721`). As a result, "fetch the data source before the first write in a conversation" probably runs on **every** watch message. This adds a Notion round-trip of latency but is otherwise correct.

## 5. Dependencies on claude.ai-only features

| Dependency | Where | Works on Hermes? |
|---|---|---|
| Notion tool `notion-create-pages` named literally | tasks skill line 43: "Use `notion-create-pages` with parent …" | **Name differs.** Hermes names MCP tools `mcp__<server>__<tool>` and turns hyphens into underscores. The test `test_hyphens_sanitized_to_underscores` in `tests/tools/test_mcp_tool.py` asserts `mcp__my_server__get_sum`. The docs page still shows the older single-underscore `mcp_<server>_<tool>`. With the server named `notion`, the tool is `mcp__notion__notion_create_pages`. |
| "Fetch the data source" (the Notion MCP fetch tool), `collection://…` URIs, `data_source_id` parent | both skills | **Yes, if Notion is connected through the hosted MCP.** Hermes ships an approved catalog entry `optional-mcps/notion/manifest.yaml` with `url: https://mcp.notion.com/mcp` and `auth: type: oauth`, and you log in with `hermes mcp login notion`. These URIs and parent shapes belong to that MCP server. They will not work through the bundled REST skill. Not yet confirmed: whether the hosted server's tool names match the claude.ai connector's tool names exactly. Check with the tool list after login. |
| Cross-skill reference to `notion-quick-checkin-intake` | tasks skill description and line 15 | **Yes.** It is prose that names a sibling skill, and the name is unchanged as long as both folders keep their names. |
| Current time for "Logged: protein bar, 3:14pm" and "Timezone: America/Toronto" | check-in skill lines 51, 62-65 | **Not by default.** claude.ai supplies the local time. Hermes's prompt says "Current time, date, timezone → use terminal (e.g. date)" (`agent/prompt_builder.py:455`), and `hermes_time.py` falls back to server-local time unless `HERMES_TIMEZONE` or `timezone:` is set in `~/.hermes/config.yaml`. |
| "use the Notion tap form" fallback text | check-in skill line 58 | Yes. It is advice for the user, not a tool call. |

## 6. Edits needed

### notion-quick-checkin-intake

1. **Description:** put the trigger in the first ~55 characters, because Hermes cuts at 57 characters plus "...". Example opening: `"'add to my log …' (or 'add to my blog/law/logs') → log to Notion Quick Check-in. …"`. The rest of the description can stay for `skills_list`.
2. **Timezone / time:** state the time from the created page's `Logged at` value in the create result, not from the model's sense of "now". **Or** set `timezone: America/Toronto` in `~/.hermes/config.yaml`, which is a config change, not a skill edit. Doing both is safest.
3. **Tool names (optional but recommended):** add one line saying the Notion tools appear as `mcp__notion__notion_fetch` and `mcp__notion__notion_create_pages` (fill in after checking the tool list). This skill does not name a tool literally, so the edit is only a hint to the model.

### notion-tasks-intake

1. **Description:** put the trigger first, for example `"'new task …' (or 'knew task', 'new ask') → add title-only Inbox row to Notion Tasks. …"`.
2. **Tool name:** change "Use `notion-create-pages`" (line 43) to the Hermes name, `mcp__notion__notion_create_pages` with the MCP server named `notion`, or to a name-neutral "the Notion MCP create-pages tool".

### Hermes config (not skill edits)

- Connect Notion through the hosted MCP (`optional-mcps/notion`, OAuth). Do not use the REST `NOTION_API_KEY` path.
- Disable the bundled `productivity/notion` skill so it does not pull the model toward REST.
- Set `timezone: America/Toronto`.

## 7. Keeping replies very short (watch display)

- **The skills already ask for one line:** "On success, one line back, no more." (check-in) and "`Task added to Inbox: <title>`" (tasks). Keep those lines.
- **Client `system` message:** the watch's bridge can send something like "Reply in one line of at most ~60 characters. No markdown." Hermes layers it on top of its own prompt for every request (`api_server_openai_routes.py:658-667`).
- **Interim messages:** turn off `display.interim_assistant_messages` for `api_server` so mid-turn commentary ("Fetching the data source…") does not reach the watch. The gate is at `gateway/platforms/api_server.py:2404`.
- **No token cap:** `api_server_openai_routes.py` contains no `max_tokens` handling, so a client token cap is not visibly honored. Do not rely on it. Truncate on the watch or bridge side as a last resort.
- **Optional shorter wording:** shorten the success formats in the skills, for example `✓ protein bar 3:14pm`, if the watch face needs it.

## Sources

- agentskills.io specification: <https://agentskills.io/specification>
- Hermes skills docs: <https://hermes-agent.nousresearch.com/docs/user-guide/features/skills>
- Hermes API server docs: <https://hermes-agent.nousresearch.com/docs/user-guide/features/api-server>
- Hermes MCP docs: <https://hermes-agent.nousresearch.com/docs/user-guide/features/mcp>
- Source files in <https://github.com/NousResearch/hermes-agent>, `main` branch:
  - Prompt and skills: `agent/prompt_builder.py`, `agent/skill_utils.py`, `agent/oneshot_footprint.py`, `tools/skills_tool_plugin.py`
  - Toolsets and config: `toolsets.py`, `hermes_cli/tools_config.py`, `hermes_time.py`
  - API server: `gateway/platforms/api_server.py`, `gateway/platforms/api_server_openai_routes.py`
  - Notion and MCP: `optional-mcps/notion/manifest.yaml`, `skills/productivity/notion/SKILL.md`, `tests/tools/test_mcp_tool.py`
