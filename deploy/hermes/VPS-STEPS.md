# VPS steps: Notion plugin and the check-in skill (GitHub #37)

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

## 4. Copy the plugin and the skill to the VPS

The skill goes in with root ownership in step 8, so stage it in your home folder first.

**PowerShell (laptop)**, from the repo's `deploy\hermes` folder:

```powershell
Set-Location "C:\Users\garrett.reynolds\Projects\Personal\Electronics\Pixel Claude\deploy\hermes"
ssh ubuntu@158.69.214.54 "mkdir -p ~/.hermes/plugins ~/staging-skills"
scp -r plugins\watch_notion ubuntu@158.69.214.54:~/.hermes/plugins/
scp -r skills\productivity\notion-quick-checkin-intake ubuntu@158.69.214.54:~/staging-skills/
```

If this branch has not merged yet, use the worktree path from the top of this file in the
`Set-Location` line.

Check, **SSH (VPS):**

```bash
ls -l ~/.hermes/plugins/watch_notion ~/staging-skills/notion-quick-checkin-intake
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

## 8. Make the skill folder owned by another user and read-only to the Hermes user

The Hermes service user is `ubuntu`. The skill is installed owned by `root`, so the agent
cannot edit its own instructions. Anyone who changes the skill later must use `sudo`.

**SSH (VPS):**

```bash
sudo mkdir -p /home/ubuntu/.hermes/skills/productivity
sudo cp -r ~/staging-skills/notion-quick-checkin-intake /home/ubuntu/.hermes/skills/productivity/
sudo chown -R root:root /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake
sudo chmod -R u=rwX,go=rX /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake
ls -ld /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake
ls -l /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake/SKILL.md
touch /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake/SKILL.md
```

The first `ls` must show owner `root`. The `touch` must fail with `Permission denied`; that
proves the Hermes user cannot write there. The parent folder `productivity/` stays owned by
`ubuntu`, so the Hermes user could still rename or delete the whole skill folder, but not
change what is inside it.

Revert:

```bash
sudo rm -r /home/ubuntu/.hermes/skills/productivity/notion-quick-checkin-intake
```

(Remove the empty `productivity` folder too only if it did not exist before: `rmdir ~/.hermes/skills/productivity`.)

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
afterward in Notion (open the row, `...`, Delete).

**SSH (VPS):** (the exact request depends on how #36 exposes the API server; use the same
call the watch app will use) send the message `add to my log, banana` and expect one reply of
the form `Logged: banana, 3:14pm.` and a new row in Quick Check-in whose `Moment` is the
banana. Then send an obviously bad case: temporarily rename the token in `~/.hermes/.env`
and expect the reply `Not saved: Notion error.`, then put the token back.

Revert: delete the test row in Notion and restore the token line in `~/.hermes/.env`.
