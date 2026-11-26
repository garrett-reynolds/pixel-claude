# VPS steps: turn on the Hermes API server behind Caddy (GitHub #34)

You (Gaz) do these by hand. Do them **before** `VPS-STEPS.md` (#37, #38). Host: `ubuntu@158.69.214.54`.
Hermes v0.21.5 (`6590f13`) runs there as the user service `hermes-gateway.service`; Hermes home is
`~/.hermes`. Source facts below were checked against Hermes commit `6590f13`.

Shells: **PowerShell (laptop)** runs on your Windows laptop. **SSH (VPS)** runs after
`ssh ubuntu@158.69.214.54`, in bash.

The order matters: lock the `api_server` tool set down first, check it, and only then make it
public through Caddy.

**The key never goes into chat.** Run every step that makes, moves or reads the key in your own
terminal, not with `!` in Claude Code.

Record each change in `C:\Users\garrett.reynolds\.claude\machine-ledger.md` (date, exact files,
reason, checks, revert command) in the same session.

## 1. Add the DNS record (you, in the DNS panel for brainbutbetter.com)

Add an **A** record: `hermy.brainbutbetter.com` → `158.69.214.54`. Do this first so it can spread
while you do the rest. Caddy cannot get a certificate until the name resolves.

Check, **PowerShell (laptop)**:

```powershell
Resolve-DnsName hermy.brainbutbetter.com -Type A
```

Expect `158.69.214.54`. Revert: delete the record.

## 2. Back up the Hermes config and env

**SSH (VPS):**

```bash
cp ~/.hermes/config.yaml ~/.hermes/config.yaml.before-api-server
cp ~/.hermes/.env ~/.hermes/.env.before-api-server
```

Revert (undoes steps 3 to 5 at once):

```bash
cp ~/.hermes/config.yaml.before-api-server ~/.hermes/config.yaml
cp ~/.hermes/.env.before-api-server ~/.hermes/.env
systemctl --user restart hermes-gateway.service
```

## 3. Lock down what watch requests can do (config.yaml)

**SSH (VPS):** look at what is there now, then edit.

```bash
grep -n -E '^(platform_toolsets|display|timezone|skills):' -A8 ~/.hermes/config.yaml
nano ~/.hermes/config.yaml
```

Set these. Merge into existing top-level keys; do not add a second `display:` or `skills:` block.

```yaml
platform_toolsets:
  api_server:
    - skills
    - web
    - no_mcp

display:
  platforms:
    api_server:
      interim_assistant_messages: false

timezone: America/Toronto

skills:
  write_approval: true
  guard_agent_created: true
```

Why each line:

- `platform_toolsets.api_server`: watch requests get skills and web only. `no_mcp` turns MCP off.
  `watch_tasks` is added later, in `BRAIN-WRANGLER-STEPS.md` (it replaced `watch_notion` on 2026-11-25).
- `display.platforms.api_server.interim_assistant_messages`: Hermes reads
  `display.platforms.<platform>.<key>` first (`gateway/display_config.py:3`), and the API server
  checks this exact setting (`gateway/platforms/api_server.py:2404`). Off means no "Fetching…" lines
  reach the watch.
- `timezone`: the gateway copies it to `HERMES_TIMEZONE` (`gateway/run.py:2119`).
- `skills.write_approval` and `skills.guard_agent_created`: the API server exposes `skills` to the
  internet from today. These stop a leaked watch key from planting a skill that Telegram Hermes
  would run (DECISIONS.md, 2026-10-05). They also appear in `VPS-STEPS.md` step 7; there they will
  already be set.

Set them with `hermes config set` rather than `nano` (`hermes_cli/config.py:3579`; it parses the
`[...]` list literal):

```bash
hermes config set platform_toolsets.api_server '[skills, web, no_mcp]'
hermes config set display.platforms.api_server.interim_assistant_messages false
hermes config set timezone America/Toronto
hermes config set skills.write_approval true
hermes config set skills.guard_agent_created true
grep -n -E '^  api_server:|interim_assistant_messages: false|^timezone:|write_approval:|guard_agent_created:' ~/.hermes/config.yaml
```

Do not use the `hermes tools` picker for `api_server`: a save drops `no_mcp`.

Then set the watch's reply rule and skill routing (added 2026-10-05, after the watch test). The
watch app sends no system message: Hermes appends a client system message after its skill index,
where it overrides the skills. Hermes also shows only the first 57 characters of each skill
description (`agent/skill_utils.py:822`), so the routing is stated here. No quotes or colons in the
text: `config set` parses the value as YAML.

```bash
hermes config set platform_hints.api_server.append 'Every reply shows on a small watch screen. For a normal question, answer in 1 to 3 short sentences and at most 50 words, even when the topic is broad. Never use lists or numbered steps. A message that contains new task, or a voice variant of it, means load the watch-tasks-intake skill and follow it. A message that contains add to my log, or starts with log, and holds no new task, means reply with the one sentence Check-ins are off for now. Never ask a question before you load the skill. When a skill applies, follow its reply format exactly.'
grep -n -A2 '^platform_hints:' ~/.hermes/config.yaml
```

## 4. Make the key and put it in both places (your own PowerShell, not Claude Code)

**PowerShell (laptop)**, in your own terminal window. This makes the key, writes the watch's
git-ignored config file, and appends the key to the VPS `.env`. Nothing prints the key.

```powershell
$repo = "C:\Users\garrett.reynolds\Projects\Personal\Electronics\pixel-claude-wt\hermes-app"
$key = (& "C:\Program Files\Git\usr\bin\openssl.exe" rand -hex 32).Trim()
"hermes.baseUrl=https://hermy.brainbutbetter.com`nhermes.apiKey=$key`n" | Set-Content -NoNewline -Encoding ascii "$repo\config\hermes.local.properties"
$key | ssh ubuntu@158.69.214.54 'f=~/.hermes/.env; grep -q ^API_SERVER_ $f && echo STOP-already-set && exit 1; read -r k; k=$(echo $k | tr -dc 0-9a-f); [ ${#k} -eq 64 ] || { echo STOP-bad-key; exit 1; }; echo API_SERVER_ENABLED=true >> $f; echo API_SERVER_HOST=127.0.0.1 >> $f; echo API_SERVER_PORT=8642 >> $f; echo API_SERVER_KEY=$k >> $f; echo appended'
Remove-Variable key
git -C $repo check-ignore config/hermes.local.properties
```

Expect `appended`, then `config/hermes.local.properties` (proof git ignores it). After the merge to
`main`, copy that file to
`C:\Users\garrett.reynolds\Projects\Personal\Electronics\Pixel Claude\config\hermes.local.properties`.

A key shorter than 16 characters makes Hermes silently skip the API server
(`gateway/config.py:545`); 64 hex characters is fine.

Revert: the step 2 restore; delete the `.local.properties` file.

## 5. Restart and check, still private

**SSH (VPS):**

```bash
systemctl --user restart hermes-gateway.service
sleep 5
systemctl --user is-active hermes-gateway.service
ss -ltn | grep 8642
hermes tools list --platform api_server
grep -n -A5 '^  api_server:' ~/.hermes/config.yaml
```

Look for:

1. `active`.
2. The `ss` line shows `127.0.0.1:8642`. **Not** `0.0.0.0` or `*`. If it does, stop.
3. `tools list` shows only `skills` and `web` as `enabled`. No terminal, file, code_execution,
   memory, or any plugin toolset. If a plugin toolset shows `enabled`, fix it with
   `VPS-STEPS.md` step 9 (the `known_plugin_toolsets` block) before going on.
4. The `grep` shows `- no_mcp`.
5. Message Hermes on Telegram. It still answers.

## 6. Add the Caddy subdomain

Caddy's config on the VPS is rebuilt from the vault repo by `~/vault/deploy/install.sh`. A hand
edit of `/etc/caddy/Caddyfile` is wiped by the next install, so the block goes in the vault repo:
`C:\Users\garrett.reynolds\Vaults\Second Brain\deploy\Caddyfile`. Add under the existing block:

```
hermy.{$DOMAIN} {
	reverse_proxy 127.0.0.1:8642 {
		flush_interval -1
	}
}
```

`flush_interval -1` sends each stream piece at once. Do not add `encode`: compression can hold the
stream back.

Commit and push in the vault repo, then **PowerShell (laptop)**:

```powershell
ssh ubuntu@158.69.214.54 'bash ~/vault/deploy/install.sh'
```

Expect the last line `cockpit: active · caddy: active · https://brainbutbetter.com`.

Revert: remove the block from the vault `deploy/Caddyfile`, commit, push, run `install.sh` again.

## 7. Test from the laptop

**PowerShell (laptop)**, in your own terminal (it reads the key from the file and does not print
it):

```powershell
$repo = "C:\Users\garrett.reynolds\Projects\Personal\Electronics\pixel-claude-wt\hermes-app"
$key = ((Get-Content "$repo\config\hermes.local.properties") -match '^hermes.apiKey=' -replace '^hermes.apiKey=','')
$body = "$env:TEMP\hermy-body.json"
'{"model":"hermes-agent","stream":true,"messages":[{"role":"user","content":"Say hi in three words."}]}' | Set-Content -NoNewline -Encoding ascii $body
curl.exe -sS -N https://hermy.brainbutbetter.com/v1/chat/completions -H "Authorization: Bearer $key" -H "Content-Type: application/json" -d "@$body"
Remove-Variable key
curl.exe -sS -o NUL -w "%{http_code}`n" https://hermy.brainbutbetter.com/v1/models
```

Expect:

1. The first `curl` prints `data:` lines one after another, then `data: [DONE]`.
2. The second `curl` (no key) prints `401`.
3. Telegram Hermes still answers.

Then tick the boxes on #34 and add the machine ledger entry.
