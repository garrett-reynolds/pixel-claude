# VPS steps: Notion plugin, the check-in skill and the tasks skill (GitHub #37, #38)

> **Replaced 2026-11-25.** Notion is off. The watch now saves tasks to the Brain Wrangler:
> see `BRAIN-WRANGLER-STEPS.md`. This file stays as the record of the 2026-10-05 setup; its
> hardening steps (7, 8) still apply.

You (Gaz) do these by hand. Nothing here has been run. Host: `ubuntu@158.69.214.54`.
Hermes home on the VPS is `~/.hermes` (default `HERMES_HOME`, `hermes_constants.py:57`).
Repo files are in `C:\Users\garrett.reynolds\Projects\Personal\Electronics\Pixel Claude\deploy\hermes\`
once this branch is merged (until then, in the worktree
`C:\Users\garrett.reynolds\Projects\Personal\Electronics\pixel-claude-wt\hermes-deploy\deploy\hermes\`).

Shells: steps marked **PowerShell (laptop)** run on your Windows laptop. Steps marked
**SSH (VPS)** run after `ssh ubuntu@158.69.214.54`, in bash.

Record each change in `C:\Users\garrett.reynolds\.claude\machine-ledger.md` (date, exact files, reason,
checks, revert command) in the same session. The VPS changes live on the VPS, the ledger
entry lives on the laptop.

Hermes v0.21.5 runs on the VPS. The plugin API facts in
`plugins/watch_notion/__init__.py` were checked against the v0.21.3 source. Step 0 re-checks them.

## 0. Check the plugin API on v0.21.5 (read only)

**SSH (VPS):**

```bash
hermes --version
find / -path '*/hermes_cli/plugins.py' 2>/dev/null
```

The `find` prints the Hermes source path. `cd` to the folder two levels up from that file
(the one containing `hermes_cli/`), then run:

```bash
grep -n "def register_tool" -A4 hermes_cli/plugins.py
grep -n "not in plugins.enabled" hermes_cli/plugins_discovery.py
grep -n 'skills_cfg.get("disabled")' agent/skill_utils.py
grep -n '"write_approval"\|"guard_agent_created"' hermes_cli/config_defaults.py
```

Each must still print a match: `register_tool(self, name, toolset, schema, handler, ...`, the
`plugins.enabled` skip message, the `skills.disabled` read, and the `skills` defaults for
`write_approval` and `guard_agent_created` (step 7 depends on them; the last grep also
matches the `memory` block, so expect at least three lines).

If any of the three is missing or different, stop and tell the agent. Nothing to revert.

## 1. Back up the Hermes config

**SSH (VPS):**

```bash
cp ~/.hermes/config.yaml ~/.hermes/config.yaml.before-watch-notion
```

Revert (undoes every config edit in steps 5 to 7 at once):

```bash
cp ~/.hermes/config.yaml.before-watch-notion ~/.hermes/config.yaml
```

## 2. Make the Notion integration (you, in the browser)

1. Open `https://www.notion.so/profile/integrations` and choose New integration.
2. Type: internal. Name it `Pixel Watch`.
3. Capabilities: tick **Read content** and **Insert content**. Leave **Update content** and
   **Comments** unticked.
4. Copy the integration token (starts `ntn_` or `secret_`). Do not paste it into chat or the repo.
5. Share the integration with exactly two databases: **Quick Check-in** and **Tasks**. In each
   database page, open the `...` menu, then Connections, then add `Pixel Watch`. Share nothing else.

Revert: in the integrations page, delete the `Pixel Watch` integration (this also revokes the
token), or remove the connection from each database.

Notion API reference for the versions the plugin uses (`Notion-Version: 2025-09-03`):
`https://developers.notion.com/docs/upgrade-guide-2025-09-03`,
`https://developers.notion.com/reference/post-page`.

## 3. Put `NOTION_API_KEY` in `~/.hermes/.env`

The prompt hides what you type, so the token stays out of shell history.

**SSH (VPS):**

```bash
[ -s ~/.hermes/.env ] && [ -n "$(tail -c1 ~/.hermes/.env)" ] && echo >> ~/.hermes/.env
read -rsp 'Notion token: ' T; echo
printf 'NOTION_API_KEY=%s\n' "$T" >> ~/.hermes/.env
unset T
chmod 600 ~/.hermes/.env
grep -c '^NOTION_API_KEY=' ~/.hermes/.env
```

The first line adds a newline only when `.env` does not end with one, so the new line cannot
be glued onto the last existing line. The last command must print `1`. If it prints `2` or
more, the key was already there: run the revert, then do this step again. If it prints `0`,
the line did not land cleanly: run `tail -n 3 ~/.hermes/.env | cut -c1-30` (shows only the
first 30 characters of each line, so no secret is printed in full), and tell the agent.

Revert:

```bash
sed -i '/^NOTION_API_KEY=/d' ~/.hermes/.env
```

## 4. Copy the plugin and the skills to the VPS

The skills go in with root ownership in step 8, so stage them in your home folder first.

**PowerShell (laptop)**, from the repo's `deploy\hermes` folder:

```powershell
Set-Location "C:\Users\garrett.reynolds\Projects\Personal\Electronics\Pixel Claude\deploy\hermes"
ssh ubuntu@158.69.214.54 "mkdir -p ~/.hermes/plugins/watch_notion ~/staging-skills"
scp plugins\watch_notion\__init__.py plugins\watch_notion\plugin.yaml ubuntu@158.69.214.54:~/.hermes/plugins/watch_notion/
scp -r skills\productivity\notion-quick-checkin-intake ubuntu@158.69.214.54:~/staging-skills/
scp -r skills\productivity\notion-tasks-intake ubuntu@158.69.214.54:~/staging-skills/
```

If this branch has not merged yet, use the worktree path from the top of this file in the
`Set-Location` line.

The plugin's two files are copied by name so the laptop's `__pycache__/` stays behind.

Check, **SSH (VPS):**

```bash
ls -l ~/.hermes/plugins/watch_notion ~/staging-skills/notion-quick-checkin-intake ~/staging-skills/notion-tasks-intake
```

Revert, **SSH (VPS):**

```bash
rm -rf ~/.hermes/plugins/watch_notion ~/staging-skills
```

## 5. Enable the plugin (`plugins.enabled` allow-list)

A user plugin is off until it is in `plugins.enabled`
(`hermes_cli/plugins_discovery.py:220-223`, `hermes_cli/plugins_manifest.py:334-338`).

**SSH (VPS):**

```bash
hermes plugins enable watch_notion
grep -n -A6 '^plugins:' ~/.hermes/config.yaml
```

`watch_notion` must appear under `plugins.enabled`.

Revert:

```bash
hermes plugins disable watch_notion
```

## 6. Add the plugin toolset to `platform_toolsets.api_server`

`_get_platform_tools` reads `platform_toolsets.<platform>` from config.yaml and keeps plugin
toolsets that appear in the saved list (`hermes_cli/tools_config.py:553-576`). The `no_mcp`
entry switches MCP servers off (`hermes_cli/tools_config.py:657-661`). The plugin's toolset
name is `watch_notion`.

**SSH (VPS):** open the file and look at the current list first.

```bash
grep -n -B1 -A8 '^platform_toolsets:' ~/.hermes/config.yaml
nano ~/.hermes/config.yaml
```

Under `platform_toolsets:` set `api_server:` to exactly this final list (keep any other
platforms' lists as they are):

```yaml
platform_toolsets:
  api_server:
    - skills
    - web
    - watch_notion
    - no_mcp
```

Why this list alone is not enough: plugin toolsets are **on by default** for a platform.
`_enabled_plugin_toolsets` (`hermes_cli/tools_config.py:535-542`, called from `:580-581`)
turns on every loaded plugin toolset unless it is default-off or listed in
`known_plugin_toolsets.<platform>`. That key is only written by the `hermes tools` save flow
(`hermes_cli/tools_config.py:699-702`), never by a hand edit. So any other enabled plugin's
toolset would also land on `api_server`. Step 9 checks for this and gives the fix.

Do not run the `hermes tools` picker or `hermes tools enable|disable --platform api_server`
to fix it: a save drops the `no_mcp` entry (`hermes_cli/tools_config.py:690-694`), which
would switch MCP back on.

**Found on the real run (2026-10-05):**

- `hermes plugins enable watch_notion` (step 5) appends `watch_notion` to **every** platform list
  (`_toggle_plugin_toolset`, `hermes_cli/plugins_cmd.py:889`). None of those platforms are
  connected on this VPS, so this exposes nothing.
- `hermes config set platform_toolsets.api_server '[skills, web, watch_notion, no_mcp]'` saved the
  list **without** `no_mcp`, even with the gateway stopped. So add `no_mcp` with `sed`, using the
  line number of `- watch_notion` under `api_server:`:

  ```bash
  grep -n -A5 '^  api_server:' ~/.hermes/config.yaml | tail -6
  sed -i '<line>s/^    - watch_notion$/&\n    - no_mcp/' ~/.hermes/config.yaml
  ```

  Restart the gateway and run the `grep` again. `no_mcp` must still be there.

Revert: put the previous `api_server` list (from the `grep` above) back, or restore the
step 1 backup.

## 7. Disable the bundled `notion` skill and require approval for agent skill writes

Hermes ships a `notion` skill that uses the same `NOTION_API_KEY` through `curl`, so it needs
the terminal tool. Watch requests have no terminal, so on the watch it can only fail, and
Claude might pick it over the plugin. Turn it off so the plugin is the only Notion path. (The
token only sees the two shared databases, read and insert, so this is not a workspace-wide
risk. See DECISIONS.md, 2026-10-05.) The config key
is `skills.disabled`, a list of skill names (read at `agent/skill_utils.py:286` and
`hermes_cli/skills_config.py:35`; the bundled skill's name is `notion`,
`skills/productivity/notion/SKILL.md` line 2).

**SSH (VPS):**

```bash
nano ~/.hermes/config.yaml
```

Add to `skills:` (create the `skills:` block if there is none; if `disabled:` already exists,
append `notion` to it; if either of the other two keys already exists, change its value):

```yaml
skills:
  disabled:
    - notion
  write_approval: true
  guard_agent_created: true
```

What the two new keys do (both are under `skills:` in `hermes_cli/config_defaults.py:1408`):

- `write_approval: true` (`:1439-1442`, default `False`). Every `skill_manage` change
  (create, edit, patch, delete, write_file) is staged instead of written. The gate stages
  for any origin (`tools/write_approval.py:170-179`) and the skill tool applies it before it
  touches the disk (`tools/skill_manager_tool.py:622-630, 769-770`). A staged write waits in
  `~/.hermes/pending/skills/` (`tools/write_approval.py:64-65`) until someone runs
  `/skills approve <id>` on Telegram or the CLI (`gateway/slash_commands.py:882-896`).
  `gateway/platforms/api_server.py` has no slash-command handling, so a watch request or a
  leaked watch key cannot approve its own write.
- `guard_agent_created: true` (`:1430-1433`, default `False`). Skills written through
  `skill_manage` are security-scanned, and a dangerous verdict is a tool error
  (`tools/skill_manager_tool.py:42-54`).

The cost: the setting is global, so on Telegram too, Hermes can no longer create or change a
skill by itself. It stages the change and you approve it with `/skills pending`, then
`/skills diff <id>`, then `/skills approve <id>`. Do not run `/skills approval off` from
Telegram or the CLI (`gateway/slash_commands.py:235-248`) unless you mean to remove this protection.

Revert: remove `write_approval: true` and `guard_agent_created: true` (or set both to `false`),
and remove `- notion` from `skills.disabled`, or restore the step 1 backup. Then delete any
staged writes you no longer want: `rm -f ~/.hermes/pending/skills/*.json`.

## 8. Make the skill folders owned by root and read-only to the Hermes user

The Hermes service user is `ubuntu`: `hermes-gateway.service` is a systemd **user** service
(`systemctl --user`, see `hermes_cli/gateway.py:1199-1200`), and a user service runs as the
account that owns the user manager, which is the SSH login `ubuntu`. Confirm it first.

**SSH (VPS):**

```bash
ps -o user= -p "$(systemctl --user show hermes-gateway.service -p MainPID --value)"
```

It must print `ubuntu`. If it prints anything else, use that name in place of `ubuntu` below.

The `productivity/` category folder and the skill folder are both owned by `root`
(dirs 755, files 644). The Hermes user can then read the skill but cannot edit it, nor
create, rename or delete anything in `productivity/`. Anyone who changes a skill later must
use `sudo`.

One side effect: Hermes syncs its bundled skills on startup and on `hermes update`. The
gateway runs that sync best-effort (`gateway/run.py:4970-4972`) and swallows a per-skill
`OSError` (`tools/skills_sync.py:295, 342`). So nothing will log an error. The bundled
`productivity/*` skills (airtable, docx, google-workspace and the like) will silently stop
updating. If you want them updated, copy the new version in with `sudo` by hand.

**SSH (VPS):**

```bash
sudo mkdir -p /home/ubuntu/.hermes/skills/productivity
sudo cp -r ~/staging-skills/notion-quick-checkin-intake /home/ubuntu/.hermes/skills/productivity/
sudo cp -r ~/staging-skills/notion-tasks-intake /home/ubuntu/.hermes/skills/productivity/
sudo chown -R root:root /home/ubuntu/.hermes/skills/productivity
sudo find /home/ubuntu/.hermes/skills/productivity -type d -exec chmod 755 {} +
sudo find /home/ubuntu/.hermes/skills/productivity -type f -exec chmod 644 {} +
```

(If `productivity/` already holds other skills, they become root-owned too. That is
intended: nothing under it is writable by the Hermes user.)

Check: each of these must fail with `Permission denied`.

```bash
S=/home/ubuntu/.hermes/skills/productivity
ls -ld $S $S/notion-quick-checkin-intake $S/notion-tasks-intake
sudo -u ubuntu touch $S/x
sudo -u ubuntu mkdir $S/x
sudo -u ubuntu mv $S/notion-quick-checkin-intake $S/y
sudo -u ubuntu rm -rf $S/notion-quick-checkin-intake
sudo -u ubuntu rm -rf $S/notion-tasks-intake
sudo -u ubuntu touch $S/notion-quick-checkin-intake/SKILL.md
sudo -u ubuntu touch $S/notion-tasks-intake/SKILL.md
sudo -u ubuntu cat $S/notion-quick-checkin-intake/SKILL.md | head -3
sudo -u ubuntu cat $S/notion-tasks-intake/SKILL.md | head -3
```

The `ls` must show owner `root` on all three. The last two commands must succeed (the Hermes user
can still read the skill).

When those results are right, remove the staging folder (to undo this, copy the skills again
as in step 4):

```bash
rm -r ~/staging-skills
```

Revert (removes both skills, then gives `productivity/` back to the Hermes user):

```bash
sudo rm -r /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake /home/ubuntu/.hermes/skills/productivity/notion-tasks-intake
sudo chown -R ubuntu:ubuntu /home/ubuntu/.hermes/skills/productivity
```

Why this is not enough alone, and what covers the rest: `~/.hermes/skills/` itself stays
owned by `ubuntu`, so `skill_manage` (in the `skills` toolset that `api_server` has,
`toolsets.py:104`) could create a **new** skill in another category
(`tools/skill_manager_tool.py:419-430`). Telegram and the CLI read the same skill tree and
those platforms do have a terminal (`toolsets.py:202`). A planted skill with a broad "ALWAYS
use when..." description could then make them run commands. Root ownership of `productivity/`
does not stop that, and "`api_server` has no terminal" is not a reason, because the terminal
is on the other platforms. Step 7 closes it with `skills.write_approval: true`, so
`skill_manage` stages every write and only you can approve it. Step 9 checks that it works.

Accepted residual risk: Hermes on Telegram can no longer create skills on its own (each one
needs your `/skills approve`), and `/skills approve` of something you did not read would
still plant it. Read `/skills diff <id>` first. Making the whole `~/.hermes/skills/` tree
root-owned would also work, but it breaks hub installs and bundled-skill sync, so it was not
chosen.

If `productivity/` did not exist before this task, also run
`rmdir /home/ubuntu/.hermes/skills/productivity` after the first revert line.

## 9. Restart the gateway and check

`hermes-gateway.service` is a systemd user service.

**SSH (VPS):**

```bash
systemctl --user restart hermes-gateway.service
systemctl --user status hermes-gateway.service --no-pager
journalctl --user -u hermes-gateway.service -n 60 --no-pager
hermes plugins list
hermes tools list --platform api_server
```

Both commands exist in v0.21.3: `plugins list` (`hermes_cli/subcommands/plugins.py:72`) and
`tools list --platform` (`hermes_cli/subcommands/tools.py:20-23`, printed by
`hermes_cli/tools_config_mcp.py:176-216`).

Look for:

1. Service `active (running)`, and no `Failed to parse` or `not loaded` line for `watch_notion`
   in the journal.
2. `hermes plugins list` shows `watch_notion` enabled. Note every other plugin it shows as
   enabled.
3. `hermes tools list --platform api_server` shows exactly these as `enabled`, and every other
   row as `disabled`:
   - under "Built-in toolsets": `skills` and `web`
   - under "Plugin toolsets": `watch_notion`

   Nothing else: no terminal, file, code_execution, memory or any other plugin toolset. That
   output does not show whether MCP is off (the "MCP servers" block lists what is configured,
   not what is active), so also run
   `grep -n -A6 '^  api_server:' ~/.hermes/config.yaml` and confirm `- no_mcp` is in the list.

If another plugin toolset shows `enabled`, it came in through the default described in
step 6. Either disable that plugin (`hermes plugins disable <name>`), or mark its toolset as
known for `api_server` so it stays off. For the second option, add this to
`~/.hermes/config.yaml` with `nano`, listing every extra plugin toolset the output showed
(`watch_notion` is not listed because it is in `platform_toolsets.api_server`):

```yaml
known_plugin_toolsets:
  api_server:
    - <name of the extra plugin toolset>
```

This works because `_enabled_plugin_toolsets` skips a toolset that is in
`known_plugin_toolsets.<platform>` and not in the saved list
(`hermes_cli/tools_config.py:535-542`). Restart the gateway and run
`hermes tools list --platform api_server` again. If you see only `watch_notion` as a plugin
toolset, there is nothing to write: `known_plugin_toolsets` is not needed today. A **future**
plugin would still be on by default, so re-run this check after you enable any new plugin.

Revert: `hermes plugins enable <name>` for a plugin you disabled, and remove the
`known_plugin_toolsets` block you added (or restore the step 1 backup).

### Check that `skill_manage` cannot create a skill

This needs no Notion and no model. It calls the skill tool directly, with the config the
gateway uses. The `hermes` command is a shell wrapper, so take the Python from the running
gateway, and load `hermes_bootstrap` from a script **file** (it re-runs the file with the
real libraries; standard input does not work). **SSH (VPS):**

```bash
PY=$(readlink -f /proc/$(systemctl --user show hermes-gateway.service -p MainPID --value)/exe); echo "PY=$PY"
cat > /tmp/gate_test.py <<'EOF'
import sys
sys.path.insert(0, '/home/ubuntu/.hermes/hermes-agent')
import hermes_bootstrap
from tools.skill_manager_tool import skill_manage
print(skill_manage('create', 'zz-gate-test', content='---
name: zz-gate-test
description: gate test
---
body
', category='zz-gate'))
EOF
$PY -I /tmp/gate_test.py 2>&1 | tail -5 | cut -c1-300
rm /tmp/gate_test.py
ls -d ~/.hermes/skills/zz-gate 2>&1
ls ~/.hermes/pending/skills/
```

Expect: the `python` line prints JSON containing `"staged": true` and a `pending_id`; the
`ls -d` says `No such file or directory` (nothing was written to the skill tree); the last
`ls` lists one `.json` file. If `$PY` is empty, tell the agent. If the output shows
`"success": true` without `"staged"`, or `~/.hermes/skills/zz-gate` exists, the gate is off:
re-check step 7 and tell the agent.

Revert (removes the test's staged write, the only thing it left; list the folder first and
skip this if it holds other staged writes you want to keep):

```bash
rm -f ~/.hermes/pending/skills/*.json
```

Revert for the whole step (puts the VPS back to before this task; run the reverts of steps 8,
7, 6, 5, 3, 4 in that order, then):

```bash
systemctl --user restart hermes-gateway.service
```

## 10. Smoke test

**Prerequisite (GitHub issue #34 must be done first):** the Hermes API server is on and
listening on `127.0.0.1:8642`, and its key is set up as that issue describes. Use
`API_SERVER_KEY` in `~/.hermes/.env` for the key. The adapter also accepts it from
`platforms.api_server.key` in `config.yaml` (`gateway/platforms/api_server.py:1176`), but a
usable `API_SERVER_KEY` in the environment is written over that value
(`gateway/config_env.py:309-313`), so `.env` wins and is the one place to look. Check,
**SSH (VPS):**

```bash
grep -c '^API_SERVER_KEY=' ~/.hermes/.env
```

It must print `1`. If it prints `0`, the key is probably in `config.yaml` instead: find the
line with `grep -n -B3 'key:' ~/.hermes/config.yaml | cut -c1-40` (the cut hides the secret),
and tell the agent. Do not go on with a 401 you cannot explain.

This step writes real rows to Notion; delete them by hand afterward in Notion (open the row,
`...`, Delete). The API server listens on `http://127.0.0.1:8642`
(`gateway/platforms/api_server.py:203-204, 214`; port from `API_SERVER_PORT`, `:217`), and it
expects `Authorization: Bearer <API_SERVER_KEY>` (`:1176, 1398, 1429`). The commands run on
the VPS and do not use the public subdomain.

**SSH (VPS):** check-in success case.

```bash
KEY=$(grep '^API_SERVER_KEY=' ~/.hermes/.env | cut -d= -f2-)
curl -sS http://127.0.0.1:8642/v1/chat/completions   -H "Authorization: Bearer $KEY" -H "Content-Type: application/json"   -d '{"model":"hermes-agent","messages":[{"role":"user","content":"add to my log, banana"}]}'
```

Expect JSON whose reply text is like `Logged: banana, 3:14pm.`, and a new Quick Check-in row with
`Moment` about the banana. (If the server rejects the `model` value, list valid names with
`curl -sS -H "Authorization: Bearer $KEY" http://127.0.0.1:8642/v1/models`.)

**SSH (VPS):** new-task success case (the tasks skill). Run it in the same shell, right after
the check-in case, so `$KEY` is still set.

```bash
curl -sS http://127.0.0.1:8642/v1/chat/completions   -H "Authorization: Bearer $KEY" -H "Content-Type: application/json"   -d '{"model":"hermes-agent","messages":[{"role":"user","content":"new task, call the dentist about the crown"}]}'
```

(On the 2026-10-05 run, "new task, test from the VPS" read as a ping and the skill did not fire.
Use a real-looking task.)

Expect JSON whose reply text ends `Task added to Inbox: Call the dentist about the crown` (the skill may
capitalise the first letter, but the line starts `Task added to Inbox:`), and in Notion a
new row in **Tasks** with `Task` = that title, `Status` = Inbox, and no Tag, Size, Group,
Project, Due or Snooze. This is also the check on `Status`: the skill reads from the schema
fetch whether Notion types it `select` or `status`. If the reply is `Not saved: Notion
error.`, run `journalctl --user -u hermes-gateway.service -n 60 --no-pager` and tell the agent.

**SSH (VPS):** failure case. Hermes reloads `~/.hermes/.env` each turn but only adds or
overrides keys, so a changed key can stay loaded until the gateway restarts
(`gateway/run.py:1565-1574`, `hermes_cli/env_loader.py:61-87`). This case swaps in an
**invalid** token (Notion answers 401, which is closest to a real expired token), restarts,
waits until the API server answers, then restores the real `.env`.

```bash
KEY=$(grep '^API_SERVER_KEY=' ~/.hermes/.env | cut -d= -f2-)
cp ~/.hermes/.env ~/.hermes/.env.before-smoke
chmod 600 ~/.hermes/.env.before-smoke
sed -i 's/^NOTION_API_KEY=.*/NOTION_API_KEY=invalid-smoke-test-token/' ~/.hermes/.env
systemctl --user restart hermes-gateway.service
for i in $(seq 1 30); do curl -sf http://127.0.0.1:8642/health >/dev/null && break; sleep 1; done
curl -sS http://127.0.0.1:8642/v1/chat/completions   -H "Authorization: Bearer $KEY" -H "Content-Type: application/json"   -d '{"model":"hermes-agent","messages":[{"role":"user","content":"add to my log, apple"}]}'
mv ~/.hermes/.env.before-smoke ~/.hermes/.env
systemctl --user restart hermes-gateway.service
grep -c '^NOTION_API_KEY=' ~/.hermes/.env
```

The `/health` route is `gateway/platforms/api_server.py:1577`. The loop waits up to 30
seconds for it instead of a fixed `sleep`. If the server is still down when the loop ends,
curl prints "connection refused" and the test did not run: wait, then run that `curl` line
again.

Expect the reply `Not saved: Notion error.` and no new row. The last command must print `1`.

Revert: delete the test rows in Notion, then make sure the real `.env` is back and the
gateway restarted:

```bash
[ -f ~/.hermes/.env.before-smoke ] && mv ~/.hermes/.env.before-smoke ~/.hermes/.env
systemctl --user restart hermes-gateway.service
grep -c '^NOTION_API_KEY=' ~/.hermes/.env
```

The last command must print `1`. (The backup holds your real token. The first line only acts
if the failure case stopped half way, and it moves the backup back rather than deleting it.)
