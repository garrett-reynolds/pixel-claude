# How Hermes reaches Notion

Research for issue #24 (map #22). Checked 2026-10-05.

**Question.** A self-hosted Hermes Agent (Nous Research) needs to write to two Notion databases:

- the **Quick Check-in** database under the "Gut Health" page (database `4dcb7d4e-de48-4fbf-85d3-5eea0df08314`, data source `7b9f1bff-cf01-4fb1-8835-97e60bfc7954`)
- the **Tasks** database (data source `963795ad-3ce8-4e79-a189-917e244ea5ff`)

Two routes are compared:

- **(a)** Notion's hosted remote MCP server, which uses OAuth.
- **(b)** A Notion internal integration token, used through either a local Notion MCP server or the REST API directly.

## Recommendation

Use **(b) with an internal integration token and direct REST calls**. Hermes's bundled `notion` skill already works this way. Do not use the local `notion-mcp-server`, because it is unmaintained.

- **Scope.** The token can reach only the pages you connect to it. You can limit its capabilities to Insert content plus Read content.
- **Headless operation.** The token is static, so the server never needs a browser login.
- **Notion's own guidance.** Notion's docs say the hosted MCP server requires interactive OAuth. They also say non-interactive authorization for automated workflows is not supported yet.
- **Cost.** Both intake skills must be rewritten. Today they call the hosted-MCP tool `notion-create-pages`. Under (b) they would call `POST /v1/pages` with a `data_source_id` parent.

Keep (a) as the fallback if a person can re-run `hermes mcp login notion` whenever the grant lapses.

## What the skills use today

The skills run on claude.ai through its Notion connector, which is the hosted Notion MCP server.

- `notion-tasks-intake/SKILL.md:43` calls `notion-create-pages` with parent `{"type": "data_source_id", "data_source_id": "963795ad-…"}`. It sets only `Task` and `Status` (line 12).
- `notion-quick-checkin-intake/SKILL.md:19` uses data source `collection://7b9f1bff-cf01-4fb1-8835-97e60bfc7954` as the create parent.

Both skills only create pages. Neither needs search, update or delete access.

## Hermes MCP client facts

Source: [Hermes MCP feature docs](https://hermes-agent.nousresearch.com/docs/user-guide/features/mcp) and the [MCP config reference](https://hermes-agent.nousresearch.com/docs/reference/mcp-config-reference).

| Topic | Finding |
| --- | --- |
| Config location | `~/.hermes/config.yaml`, under the `mcp_servers:` key. |
| Transports | Stdio servers use `command`, `args` and `env`. Remote servers use `url` and `headers`, and the docs cover both HTTP and SSE remotes. No separate transport key is documented. |
| Environment | A stdio server receives only the `env` you configure plus a safe baseline, not the full shell environment. `${VAR}` substitution is supported. |
| OAuth | Setting `auth: oauth` makes Hermes handle discovery, client registration, PKCE, token exchange, refresh and step-up auth through the MCP Python SDK. Optional keys are `oauth.client_id`, `client_secret`, `redirect_host`, `redirect_port`, `redirect_uri`, `flow: device`, `timeout` and `client_name`. |
| Token storage | `~/.hermes/mcp-tokens/<server>.json`, with file permissions 0600. A refresh token is dropped if the issuer changes. |
| Headless OAuth | There are four documented options. (1) Paste-back: paste the redirect URL, or a bare `?code=…&state=…` string, into the prompt. (2) An SSH port forward: `ssh -N -L <port>:127.0.0.1:<port> user@host`. (3) Device flow: `hermes mcp login <server> --flow device`. (4) The optional `mcp-oauth-remote-gateway` skill. Run `hermes mcp login <server>` from a fresh terminal. Editing the config inside a running session gives the auth flow only a 30 s reload timeout ([OAuth over SSH guide](https://hermes-agent.nousresearch.com/docs/guides/oauth-over-ssh)). |
| Tool filtering | `tools.include` (allowlist) and `tools.exclude` (blocklist) take fnmatch globs. When both are set, `include` wins. `tools.resources: false` and `tools.prompts: false` turn off the utility wrappers. |
| Tool naming | MCP tools are exposed as `mcp__<server>__<tool>`. Hyphens and other non-alphanumeric characters become underscores. So `notion-create-pages` would become `mcp__notion__notion_create_pages`, and the skill text would need edits even under (a). |
| Built-in Notion skill | [`skills/productivity/notion/SKILL.md`](https://github.com/NousResearch/hermes-agent/blob/main/skills/productivity/notion/SKILL.md) is bundled, version 2.0.0. It needs the env var `NOTION_API_KEY`, stored in `${HERMES_HOME:-~/.hermes}/.env`, and uses an internal integration token through either the `ntn` CLI or curl. It sends `Notion-Version: 2025-09-03` and queries data sources. `ntn` is macOS/Linux only. Its docs note that the token "works headlessly, no browser needed". |

## Option (a): hosted Notion MCP with OAuth

Sources: [Connect to Notion MCP](https://developers.notion.com/guides/mcp/get-started-with-mcp), [Build an MCP client for Notion](https://developers.notion.com/guides/mcp/build-mcp-client), and the live metadata at `https://mcp.notion.com/.well-known/oauth-authorization-server`.

- **Endpoints.** `https://mcp.notion.com/mcp` uses Streamable HTTP, which Notion recommends. `https://mcp.notion.com/sse` uses SSE.
- **Authentication.** Notion's docs say: "Notion MCP currently requires you to complete the OAuth authorization flow." Bearer tokens and integration tokens are not accepted. Notion adds: "We're working on support for non-interactive authorization for automated workflows."
- **Client registration.** The server supports dynamic client registration (`registration_endpoint` is `https://mcp.notion.com/register`), so `auth: oauth` should work without a pre-registered client ID.
- **No device flow.** The metadata lists only these grant types: `authorization_code`, `refresh_token` and `urn:ietf:params:oauth:grant-type:jwt-bearer`. There is no `device_authorization_endpoint`, so `--flow device` will not work. On a headless host the usable options are paste-back and the SSH port forward.
- **Access.** Access is delegated from the user: the server "can read and update content that you can access in the selected Notion workspace." Hermes's `tools.include` can limit which tools the agent calls, for example `include: [notion-create-pages, notion-fetch]`. It does not narrow the grant itself.
- **Token lifetime.** Access tokens expire and are refreshed. Refresh tokens may rotate. If a refresh fails, Hermes loses access until a person logs in again.

Setup:

1. Add this to `~/.hermes/config.yaml`:
   ```yaml
   mcp_servers:
     notion:
       url: "https://mcp.notion.com/mcp"
       auth: oauth
       tools:
         include: [notion-create-pages, notion-fetch]
   ```
2. On the server, from a fresh terminal, run `hermes mcp login notion`. Then either paste the redirect URL back into the prompt, or first open an SSH tunnel to the callback port from a machine that has a browser.
3. Approve the request in Notion, choosing the workspace.
4. Rename the tool calls in the intake skills to the `mcp__notion__…` form.

## Option (b): internal integration token

Sources: [Notion Authorization](https://developers.notion.com/docs/authorization), [Create a page](https://developers.notion.com/reference/post-page), [Versioning](https://developers.notion.com/reference/versioning), and [makenotion/notion-mcp-server](https://github.com/makenotion/notion-mcp-server).

- **What the token is.** The internal integration token is "a static credential" tied to one workspace. The integration can reach a page only after "the page must be manually shared with the connection". Capabilities such as Read, Update and Insert content are set in the integration's Configuration tab.
- **Creating a page.** Send `POST /v1/pages` with `Authorization: Bearer <token>` and a `Notion-Version` header. Parent types are `page_id`, `database_id`, `data_source_id` and `workspace`. Data sources, and the `data_source_id` parent, arrived in API version `2025-09-03`. The latest version is `2026-03-11`. The integration needs Insert content capability on the parent.
- **Local MCP server.** The repository says it is "no longer actively maintained or supported" and recommends the remote server instead. Version 2.0.0 does support `NOTION_TOKEN`, stdio or Streamable HTTP, and API `2025-09-03` data sources. It still works, but you would be building on an abandoned dependency. **Prefer direct REST through the Hermes skill.**

Setup:

1. Create an internal integration at `https://www.notion.so/profile/integrations` in the workspace that holds both databases.
2. Set its capabilities to **Insert content**, plus **Read content** if the agent must fetch schemas. Leave **Update content** off. Set no user-information access.
3. Connect the integration to both databases. The Quick Check-in database is under "Gut Health": connect either that database or the parent page. The Tasks database is the second one. Use the database's `…` menu, then **Connect to**, then the integration. The intake skills only set `Task` and `Status`, so the Projects relation database does not need to be connected. If a later skill writes the Project relation, connect Projects as well.
4. On the Hermes host, put `NOTION_API_KEY=ntn_…` in `~/.hermes/.env`. The bundled `notion` skill reads it.
5. Rewrite the two intake skills to call `POST /v1/pages` with parent `{"type":"data_source_id","data_source_id":"<id>"}` and a `Notion-Version` of `2025-09-03` or later. They can use curl, or `ntn api v1/pages …` on Linux.

## Risks

| Risk | (a) Hosted MCP + OAuth | (b) Internal token |
| --- | --- | --- |
| Scope if leaked | Everything the user can read or update in the workspace | Only the connected pages, with only the capabilities you chose |
| Headless operation | Needs one interactive login, then works only while refresh succeeds. There is no device flow. | Fully headless |
| Revocation | Disconnect it in Notion's connected apps | Revoke or regenerate the token in the integration settings |
| Secret storage | `~/.hermes/mcp-tokens/notion.json` (0600) | `~/.hermes/.env`. Keep this file at 0600 and out of git. |
| Maintenance | Supported by Notion | REST API supported by Notion; the local MCP server is unmaintained, so avoid it |
| Skill porting | Rename tools to `mcp__notion__notion_create_pages` | Rewrite the skills as REST calls |
| Prompt injection | The agent's reach is the user's whole workspace | The agent's reach is two databases |

## Open points

- Notion does not document how long the hosted MCP's refresh tokens last. This was not tested.
- No end-to-end write was run from a Hermes host. The first check is one `POST /v1/pages` to each data source.
