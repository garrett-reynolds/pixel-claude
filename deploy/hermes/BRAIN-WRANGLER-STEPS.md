# Switch the watch from Notion to the Brain Wrangler (2026-11-25)

Notion was turned off on 2026-11-18. Watch tasks now go to the Brain Wrangler
(`https://tasks.brainbutbetter.com`). Check-ins are off for now (DECISIONS.md, 2026-11-25).

What changes:

| Before | After |
| --- | --- |
| plugin `watch_notion`, 2 tools | plugin `watch_tasks`, 1 tool `watch_tasks_add` |
| skills `notion-tasks-intake`, `notion-quick-checkin-intake` | skill `watch-tasks-intake` |
| `NOTION_API_KEY` in `~/.hermes/.env` | `BRAIN_WRANGLER_WATCH_KEY` in `~/.hermes/.env` |
| reply `Not saved: Notion error.` | reply `Not saved: task list error.` |
| check-ins saved | reply `Check-ins are off for now.` |

The watch app does not change.

Hosts: the Brain Wrangler runs on `gs-home-lab`. Hermes runs on the VPS `ovh-vps`
(`ubuntu@158.69.214.54`). Hermes home is `~/.hermes`. Repo files are in this folder,
`deploy/hermes/`.

Record each VPS change in `C:\Users\garrett.reynolds\.claude\machine-ledger.md`.

## 1. Brain Wrangler: deploy the watch route

The route is `POST /api/watch/task`, on Brain Wrangler branch `watch/task-route`. It goes to the
host through the normal `bw-update` path, after it is merged into the branch the host runs.

Check from any machine. Before the deploy this prints `404`; after it, `401`:

```bash
curl -s -o /dev/null -w '%{http_code}\n' -X POST https://tasks.brainbutbetter.com/api/watch/task
```

## 2. Make the watch key (you, in the browser)

1. Open `https://tasks.brainbutbetter.com/oauth/clients`.
2. Press **Make watch key**. The key is shown once. Do not paste it into chat or the repo.
3. A new watch key replaces the old watch key only. The triage key and the job key keep working.

Revert: on the same page, press **Revoke access** under **Pixel Watch**.

## 3. Back up the Hermes config and env (VPS)

```bash
cp ~/.hermes/config.yaml ~/.hermes/config.yaml.before-brain-wrangler
cp ~/.hermes/.env ~/.hermes/.env.before-brain-wrangler
chmod 600 ~/.hermes/.env.before-brain-wrangler
```

Revert (undoes steps 4 to 7 config and env edits at once):

```bash
cp ~/.hermes/config.yaml.before-brain-wrangler ~/.hermes/config.yaml
cp ~/.hermes/.env.before-brain-wrangler ~/.hermes/.env
```

## 4. Swap the key in `~/.hermes/.env` (VPS)

The prompt hides what you type, so the key stays out of shell history.

```bash
[ -s ~/.hermes/.env ] && [ -n "$(tail -c1 ~/.hermes/.env)" ] && echo >> ~/.hermes/.env
read -rsp 'Watch key: ' T; echo
printf 'BRAIN_WRANGLER_WATCH_KEY=%s\n' "$T" >> ~/.hermes/.env
unset T
sed -i '/^NOTION_API_KEY=/d' ~/.hermes/.env
chmod 600 ~/.hermes/.env
grep -c '^BRAIN_WRANGLER_WATCH_KEY=' ~/.hermes/.env
grep -c '^NOTION_API_KEY=' ~/.hermes/.env
```

The first count must print `1`, the second `0`.

## 5. Swap the plugin and the skill (laptop, then VPS)

**PowerShell (laptop)**, from this folder:

```powershell
ssh ovh-vps "mkdir -p ~/.hermes/plugins/watch_tasks ~/staging-skills"
scp plugins\watch_tasks\__init__.py plugins\watch_tasks\plugin.yaml ovh-vps:~/.hermes/plugins/watch_tasks/
scp -r skills\productivity\watch-tasks-intake ovh-vps:~/staging-skills/
```

**VPS.** The skill folder stays root-owned and read-only to the Hermes user (see
`VPS-STEPS.md` step 8 for why).

```bash
S=/home/ubuntu/.hermes/skills/productivity
sudo cp -r ~/staging-skills/watch-tasks-intake $S/
sudo chown -R root:root $S/watch-tasks-intake
sudo find $S/watch-tasks-intake -type d -exec chmod 755 {} +
sudo find $S/watch-tasks-intake -type f -exec chmod 644 {} +
sudo rm -r $S/notion-tasks-intake $S/notion-quick-checkin-intake
rm -r ~/staging-skills
ls -l $S/watch-tasks-intake ~/.hermes/plugins
```

Revert: copy the old skills and plugin back from git history (`git show <commit>:<path>`),
the commit before this switch.

## 6. Swap the plugin in the config (VPS)

```bash
hermes plugins disable watch_notion
hermes plugins enable watch_tasks
grep -n -E '^\s*- watch_' ~/.hermes/config.yaml
grep -n -A5 '^  api_server:' ~/.hermes/config.yaml | tail -6
```

`plugins.enabled` must list `watch_tasks` and not `watch_notion`. The `platform_toolsets`
`api_server:` list must be exactly `skills`, `web`, `watch_tasks`, `no_mcp`. If `no_mcp` is
gone or `watch_tasks` is missing there, fix the list with `nano ~/.hermes/config.yaml`.
Do not use the `hermes tools` picker: a save drops `no_mcp`.

When both lists are right, remove the old plugin folder:

```bash
rm -r ~/.hermes/plugins/watch_notion
```

## 7. Change the watch reply rule (VPS)

Run the `hermes config set platform_hints.api_server.append ...` line from
`API-SERVER-STEPS.md` step 3. It now names `watch-tasks-intake` and answers a check-in with
`Check-ins are off for now.`

## 8. Restart and test

```bash
systemctl --user restart hermes-gateway.service
sleep 5; systemctl --user is-active hermes-gateway.service
journalctl --user -u hermes-gateway.service --since '2 min ago' | grep -i -E 'watch_tasks|error' | tail -20
```

Then on the watch:

1. Say "new task test from the watch".
   What must happen: the watch shows `Task added: Test from the watch`, and the task shows in the
   Brain Wrangler, Unsorted, origin **Pixel Watch**.
2. Say "add to my log banana".
   What must happen: the watch shows `Check-ins are off for now.`

Delete the test task in the Brain Wrangler afterwards.
