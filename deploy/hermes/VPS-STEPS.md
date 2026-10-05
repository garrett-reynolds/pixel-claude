# VPS steps: Notion plugin, the check-in skill and the tasks skill (GitHub #37, #38)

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
```

Each must still print a match: `register_tool(self, name, toolset, schema, handler, ...`, the
`plugins.enabled` skip message, and the `skills.disabled` read.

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
read -rsp 'Notion token: ' T; echo
printf 'NOTION_API_KEY=%s\n' "$T" >> ~/.hermes/.env
unset T
chmod 600 ~/.hermes/.env
grep -c '^NOTION_API_KEY=' ~/.hermes/.env
```

The last command must print `1`. If it prints `2` or more, the key was already there: run the
revert, then do this step again.

Revert:

```bash
sed -i '/^NOTION_API_KEY=/d' ~/.hermes/.env
```

## 4. Copy the plugin and the skills to the VPS

The skills go in with root ownership in step 8, so stage it in your home folder first.

**PowerShell (laptop)**, from the repo's `deploy\hermes` folder:

```powershell
Set-Location "C:\Users\garrett.reynolds\Projects\Personal\Electronics\Pixel Claude\deploy\hermes"
ssh ubuntu@158.69.214.54 "mkdir -p ~/.hermes/plugins ~/staging-skills"
scp -r plugins\watch_notion ubuntu@158.69.214.54:~/.hermes/plugins/
scp -r skills\productivity\notion-quick-checkin-intake ubuntu@158.69.214.54:~/staging-skills/
scp -r skills\productivity\notion-tasks-intake ubuntu@158.69.214.54:~/staging-skills/
```

If this branch has not merged yet, use the worktree path from the top of this file in the
`Set-Location` line.

Check, **SSH (VPS):**

```bash
ls -l ~/.hermes/plugins/watch_notion ~/staging-skills/notion-quick-checkin-intake ~/staging-skills/notion-tasks-intake
```

Revert, **SSH (VPS):**

```bash
rm -r ~/.hermes/plugins/watch_notion ~/staging-skills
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

Revert: put the previous `api_server` list (from the `grep` above) back, or restore the
step 1 backup.

## 7. Disable the bundled `notion` skill

Hermes ships a `notion` skill that uses the same `NOTION_API_KEY` and could reach the whole
workspace through `curl`. Turn it off so the plugin is the only Notion path. The config key
is `skills.disabled`, a list of skill names (read at `agent/skill_utils.py:286` and
`hermes_cli/skills_config.py:35`; the bundled skill's name is `notion`,
`skills/productivity/notion/SKILL.md` line 2).

**SSH (VPS):**

```bash
nano ~/.hermes/config.yaml
```

Add to `skills:` (create the `skills:` block if there is none; if `disabled:` already exists,
append `notion` to it):

```yaml
skills:
  disabled:
    - notion
```

Revert: remove `- notion` from `skills.disabled`, or restore the step 1 backup.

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
use `sudo`. Hermes's own bundled-skill sync must not need to write in `productivity/`; if
step 9 logs a permission error from it, tell the agent.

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
sudo -u ubuntu rm -r $S/notion-quick-checkin-intake
sudo -u ubuntu rm -r $S/notion-tasks-intake
sudo -u ubuntu touch $S/notion-quick-checkin-intake/SKILL.md
sudo -u ubuntu touch $S/notion-tasks-intake/SKILL.md
sudo -u ubuntu cat $S/notion-quick-checkin-intake/SKILL.md | head -3
sudo -u ubuntu cat $S/notion-tasks-intake/SKILL.md | head -3
```

The `ls` must show owner `root` on all three. The last two commands must succeed (the Hermes user
can still read the skill).

Revert (removes both skills, then gives `productivity/` back to the Hermes user):

```bash
sudo rm -r /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake /home/ubuntu/.hermes/skills/productivity/notion-tasks-intake
sudo chown -R ubuntu:ubuntu /home/ubuntu/.hermes/skills/productivity
```

Residual gap: `~/.hermes/skills/` itself stays owned by `ubuntu`, so the Hermes user could
rename `productivity/` there and create a new one. The `api_server` toolset has no terminal,
so the risk is low.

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
```

Look for: service `active (running)`, `watch_notion` listed as enabled, and no `Failed to
parse` or `not loaded` line for it in the journal.

Revert (puts the VPS back to before this task; run the reverts of steps 8, 7, 6, 5, 3, 4 in
that order, then):

```bash
systemctl --user restart hermes-gateway.service
```

## 10. Smoke test

Do this only after step 9 looks right. It writes one real row to Notion; delete it by hand
afterward in Notion (open the row, `...`, Delete). The API server listens on
`http://127.0.0.1:8642` (`gateway/platforms/api_server.py:203-204, 214`; port from
`API_SERVER_PORT`, `:217`), and it expects `Authorization: Bearer <API_SERVER_KEY>`
(`:1176, 1398, 1429`). The commands run on the VPS and do not use the public subdomain.

**SSH (VPS):** success case.

```bash
KEY=$(grep '^API_SERVER_KEY=' ~/.hermes/.env | cut -d= -f2-)
curl -sS http://127.0.0.1:8642/v1/chat/completions   -H "Authorization: Bearer $KEY" -H "Content-Type: application/json"   -d '{"model":"hermes-agent","messages":[{"role":"user","content":"add to my log, banana"}]}'
```

Expect JSON whose reply text is like `Logged: banana, 3:14pm.`, and a new Quick Check-in row with
`Moment` about the banana. (If the server rejects the `model` value, list valid names with
`curl -sS -H "Authorization: Bearer $KEY" http://127.0.0.1:8642/v1/models`.)

**SSH (VPS):** failure case. Hermes reloads `~/.hermes/.env` each turn but only adds or
overrides keys, so a renamed key stays loaded until the gateway restarts
(`gateway/run.py:1565-1574`, `hermes_cli/env_loader.py:61-87`). Restart after renaming and
again after restoring.

```bash
KEY=$(grep '^API_SERVER_KEY=' ~/.hermes/.env | cut -d= -f2-)
sed -i 's/^NOTION_API_KEY=/NOTION_API_KEY_DISABLED=/' ~/.hermes/.env
systemctl --user restart hermes-gateway.service
sleep 5
curl -sS http://127.0.0.1:8642/v1/chat/completions   -H "Authorization: Bearer $KEY" -H "Content-Type: application/json"   -d '{"model":"hermes-agent","messages":[{"role":"user","content":"add to my log, apple"}]}'
sed -i 's/^NOTION_API_KEY_DISABLED=/NOTION_API_KEY=/' ~/.hermes/.env
systemctl --user restart hermes-gateway.service
grep -c '^NOTION_API_KEY=' ~/.hermes/.env
```

Expect the reply `Not saved: Notion error.` and no new row. The last command must print `1`.

Revert: delete the test row in Notion, then make sure the token line is restored and the
gateway restarted:

```bash
sed -i 's/^NOTION_API_KEY_DISABLED=/NOTION_API_KEY=/' ~/.hermes/.env
systemctl --user restart hermes-gateway.service
```
