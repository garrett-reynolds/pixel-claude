# Claude API access for a personal smartwatch chat app (pixel-claude, GitHub issue #4)

All facts below were read from primary Anthropic pages on 2026-10-04 (accessed date for every URL). Quotes are verbatim from the fetched page text; WebFetch returns summarised page text, so quotes should be re-checked on the live page before being relied on in a legal sense.

## Question

For "pixel-claude" (a personal app on a smartwatch that sends short chat questions to Claude): what is needed to call Claude, what it costs (USD and CAD), whether streaming is supported, which models are recommended, whether a Claude.ai Pro/Max subscription can be used instead of an API key, and how to keep an API key safe (key on watch vs relay server).

## Short answer

- You need a Claude Console account and an API key (`sk-ant-...`), created at Settings -> API keys. API usage is billed separately through prepaid credits; a Claude.ai subscription does not include API access.
- Cheapest/fastest current model: Claude Haiku 4.5, `claude-haiku-4-5-20251001` (alias `claude-haiku-4-5`), USD $1 in / $5 out per MTok = CAD $1.42 / CAD $7.12 (at 1.4246). Quality-but-fast: Claude Sonnet 5.5, `claude-sonnet-5-5`, USD $2 / $10 = CAD $2.85 / CAD $14.25.
- Streaming is supported: `"stream": true` on the Messages API returns server-sent events (SSE).
- Using a Pro/Max subscription (OAuth) in your own app is NOT permitted per Anthropic's Claude Code legal page. Developers building products "should use API key authentication through Claude Console". The page does not carve out a "personal, non-commercial app" exception (see section 5 and "Could not verify").
- Key safety: Anthropic's docs say static API keys suit "servers where you control secret storage". Putting a key on a watch is not covered by any Anthropic guidance I found; a small relay server that holds the key is the conventional approach (general engineering reasoning, not sourced). Set a spend limit and a key expiration either way.
- Cost scale: a 200-token question plus a 300-token answer is roughly USD $0.0017 on Haiku 4.5 (CAD $0.0024) or USD $0.0034 on Sonnet 5.5 (CAD $0.0048) (my arithmetic from the published rates, assumed token counts, no tools or thinking).

## 1. What a third-party app needs to call Claude

- Account and key: "API keys for the Claude API (also called Anthropic API keys) live in the Claude Console. To view your existing keys or create a new one, go to Settings -> API keys." Steps: sign in at platform.claude.com, Settings -> API keys, "Create key", name it, choose an expiration, set "Linked account". "The Console shows the full key, which starts with `sk-ant-`, only once, at creation." Source: https://platform.claude.com/docs/en/get-api-key (accessed 2026-10-04).
- Key types: personal key (acts as you), service account key, and "workspace key, a legacy key without an owner"; the docs say "It is preferable to use a personal or service account key". Same source. Authentication page: "Use a personal key for your own development and scripts." and "Workspace API keys still work but should be considered legacy". Source: https://platform.claude.com/docs/en/manage-claude/authentication (accessed 2026-10-04).
- Workspaces: "API keys can be scoped to a single workspace. In this case, they can only access resources within that workspace." Per-workspace monthly spend limits and rate limits can be set (not on the Default Workspace). Source: https://platform.claude.com/docs/en/manage-claude/workspaces (accessed 2026-10-04).
- Request format: `POST https://api.anthropic.com/v1/messages` with `x-api-key` (or `Authorization: Bearer`) and `anthropic-version: 2023-06-01` headers. Source: https://platform.claude.com/docs/en/get-started and the authentication page (accessed 2026-10-04).
- Billing/credits: "Claude API and playground usage is billed through prepaid usage credits. Buy credits before you use the API..." and "If you run out of credits, you can no longer call the API or use the playground until you add more." Auto-reload is available; credits "expire one year from purchase and are non-refundable"; some organizations are invoiced monthly via sales. Source: https://support.claude.com/en/articles/8977456-how-do-i-pay-for-my-api-usage (accessed 2026-10-04). (Pricing page FAQ also says "New users receive a small amount of free credits to test the API"; https://platform.claude.com/docs/en/about-claude/pricing, accessed 2026-10-04. The two pages are not contradictory but I did not verify whether the free credit applies to a new account today.)
- Spend cap: Start tier monthly cap "$500 USD"; you can set your own lower limit under Settings -> Billing. Source: https://platform.claude.com/docs/en/api/rate-limits (accessed 2026-10-04). New orgs "may start in the Evaluation tier, with limits below the standard limits".
- Subscription is separate: "A paid Claude subscription enhances your chat experience but doesn't include access to the Claude API or Console." Source: https://support.claude.com/en/articles/9876003-i-have-a-paid-claude-subscription-pro-max-team-or-enterprise-plans-why-do-i-have-to-pay-separately-to-use-the-claude-api-and-console (accessed 2026-10-04).

## 2. Pricing per current model

USD as published on https://platform.claude.com/docs/en/about-claude/pricing (accessed 2026-10-04; "All prices are in USD", "All payments are in USD"). Per million tokens (MTok), standard (not batch, not cached).

CAD conversion: USD->CAD = 1.4246, Bank of Canada daily exchange rates, dated 2026-10-02 (latest published as of fetch on 2026-10-04), https://www.bankofcanada.ca/rates/exchange/daily-exchange-rates/ (accessed 2026-10-04). CAD figures are my arithmetic (USD x 1.4246, rounded to cents); card payment may use a different rate and add fees, which I did not check. Billing is in USD.

| Model | API ID | Input USD / MTok | Output USD / MTok | Input CAD / MTok | Output CAD / MTok |
|---|---|---|---|---|---|
| Claude Haiku 4.5 | `claude-haiku-4-5-20251001` (alias `claude-haiku-4-5`) | $1 | $5 | CAD $1.42 | CAD $7.12 |
| Claude Sonnet 5.5 | `claude-sonnet-5-5` | $2 | $10 | CAD $2.85 | CAD $14.25 |
| Claude Sonnet 5 (legacy) | (ID not checked) | $2 | $10 | CAD $2.85 | CAD $14.25 |
| Claude Sonnet 4.6 (legacy) | (ID not checked) | $3 | $15 | CAD $4.27 | CAD $21.37 |
| Claude Opus 5.5 | `claude-opus-5-5` | $4 | $20 | CAD $5.70 | CAD $28.49 |
| Claude Opus 5 (legacy) | (ID not checked) | $5 | $25 | CAD $7.12 | CAD $35.62 |
| Claude Fable 5.1 | `claude-fable-5-1` | $10 | $50 | CAD $14.25 | CAD $71.23 |

Notes from the same pricing page:
- Model IDs for the first, second, fifth and seventh rows are from the models overview (section 4). Legacy rows are listed for context only.
- Claude Mythos 5.1 / 5 are "limited availability" (Project Glasswing invitation only), not listed above.
- "Claude 4.7 and later models ... use a newer tokenizer ... approximately 30% more tokens for the same text." Haiku 4.5 is below 4.7 so uses the older tokenizer; this makes per-token comparisons across models imperfect.
- Prompt-cache reads cost 0.1x base input on Haiku 4.5 and Sonnet 5.5; Batch API is 50% off (not suitable for interactive chat).
- Sonnet 5 footnote: its $2/$10 price "is now the standard price. The previously scheduled increase to $3/$15 ... on September 1, 2026 will not occur."
- Pricing page itself says: "For the most current pricing information, visit claude.com/pricing". I did not fetch claude.com/pricing; the docs page was used.

## 3. Streaming support

- "When creating a Message, you can set `"stream": true` to incrementally stream the response using server-sent events (SSE)." Source: https://platform.claude.com/docs/en/build-with-claude/streaming (accessed 2026-10-04).
- The same page documents official SDK helpers (Python `client.messages.stream(...)`, TypeScript `client.messages.stream(...)`, and a CLI `--stream`). The event-type details (message_start, content_block_delta with `text_delta`, etc.) were not individually checked by me beyond the `text_delta` use seen in the page's CLI example.
- Relevance to a watch: streaming lets the first words appear before the full answer is done; whether a given watch runtime can consume SSE was not researched.

## 4. Recommended models for short chat answers

Source: https://platform.claude.com/docs/en/models/overview and https://platform.claude.com/docs/en/about-claude/models/choosing-a-model (both accessed 2026-10-04).

Overview table (current lineup):
- Claude Haiku 4.5: "The fastest model with near-frontier intelligence"; latency "Fastest"; ID `claude-haiku-4-5-20251001`, alias `claude-haiku-4-5`; 200K context; 64K max output; retirement "Not sooner than October 15, 2026".
- Claude Sonnet 5.5: "The best combination of speed and intelligence"; latency "Fast"; ID `claude-sonnet-5-5`; 1M context; retirement "Not sooner than September 28, 2027".
- Claude Opus 5.5: "For long-running agentic coding and knowledge work"; latency "Moderate"; ID `claude-opus-5-5`.
- Claude Fable 5.1: "For demanding reasoning and long-horizon agentic work"; latency "Slower"; ID `claude-fable-5-1`.

Choosing-a-model guidance: Haiku 4.5 is "The lowest latency and price, with extended thinking" with example uses "Real-time applications, high-volume intelligent processing, cost-sensitive deployments". Sonnet 5.5 is for "Speed and capability for everyday coding, agent, and enterprise workloads". The page's "efficiency-first" option says starting with Claude Haiku 4.5 "is often sufficient for many common applications" and suits "Applications with tight latency requirements" and "Cost-sensitive implementations".

Mapping to this app (my reading, not an Anthropic statement): cheap/fast = `claude-haiku-4-5` (alias; the dated `claude-haiku-4-5-20251001` is the pinned form shown in the table); better answers = `claude-sonnet-5-5`. Haiku 4.5's retirement date ("not sooner than October 15, 2026") is 11 days after today, so check the deprecations page (https://platform.claude.com/docs/en/about-claude/model-deprecations) before committing to it; I did not fetch that page. Sonnet 5.5 is the safer long-lived choice per the published dates.

## 5. Using a Claude.ai Pro/Max subscription instead of an API key

Short verdict: Anthropic's published position is that subscription (OAuth) credentials are for Claude Code and native Anthropic apps, and developers building their own products should use an API key. A personal app that sends requests with your Pro/Max credentials falls under that restriction as written.

Quotes, from https://code.claude.com/docs/en/legal-and-compliance ("Authentication and credential use", accessed 2026-10-04):
- "OAuth authentication is intended exclusively for purchasers of Claude Free, Pro, Max, Team, and Enterprise subscription plans and is designed to support ordinary use of Claude Code and other native Anthropic applications."
- "Developers building products or services that interact with Claude's capabilities, including those using the Agent SDK, should use API key authentication through Claude Console or a supported cloud provider. Anthropic does not permit third-party developers to offer Claude.ai login into their own applications, or to route requests through Free, Pro, or Max plan credentials on behalf of their users. Moreover, developers may not collect, store, or intermediate Claude.ai credentials or session tokens - sign-in to a Claude account must complete through Anthropic's own flow."
- "Anthropic reserves the right to take measures to enforce these restrictions and may do so without prior notice."
- Also: "Advertised usage limits for Pro and Max plans assume ordinary, individual usage of Claude Code and the Agent SDK."
- Carve-out that is NOT an app-use permission: the page says the restriction "does not prevent an end user from signing in to the unmodified Claude Code binary with their own Claude subscription". That is about running Claude Code itself, not a custom app.

Consumer Terms (https://www.anthropic.com/legal/consumer-terms, Section 3, accessed 2026-10-04), as returned by the fetch:
- Prohibits "Except when you are accessing our Services via an Anthropic API Key or where we otherwise explicitly permit it, to access the Services through automated or non-human means, whether through a bot, script, or otherwise."
- "You may not share your Account login information, Anthropic API key, or Account credentials with anyone else. You also may not make your Account available to anyone else."
- Reading (mine): an automated app on a watch is "automated or non-human" access, allowed only via an API key or explicit permission.

Commercial Terms (https://www.anthropic.com/legal/commercial-terms, accessed 2026-10-04) are the terms that govern API-key use via the Console: "Customer is responsible for all activity under its account." Customers may use the Services "to power products and services Customer makes available to its own customers and end users". A personal app for yourself is within that, but I did not read the full document or check whether a personal (non-business) Console account is under Commercial Terms or Consumer Terms.

Support article: "A paid Claude subscription enhances your chat experience but doesn't include access to the Claude API or Console." (https://support.claude.com/en/articles/9876003-i-have-a-paid-claude-subscription-pro-max-team-or-enterprise-plans-why-do-i-have-to-pay-separately-to-use-the-claude-api-and-console, accessed 2026-10-04).

Usage Policy (https://www.anthropic.com/legal/aup): not fetched; it governs acceptable content, not authentication, and is referenced from the Claude Code legal page.

Agent SDK docs: the only statement I read is the one on the Claude Code legal page above, which names the Agent SDK. I did not open the Agent SDK pages themselves.

Practical conclusion: use a Console API key (prepaid credits). Cost for short chat is small (see section 2).

## 6. Keeping the API key safe: key on the watch vs a relay server

Anthropic guidance found (cited):
- API key best practices (https://support.claude.com/en/articles/9767949-api-key-best-practices-keeping-your-keys-safe-and-secure, accessed 2026-10-04, summarised by the fetch): keep keys confidential and never share them; inject via environment variables rather than hardcoding; use encrypted secret storage in production; monitor usage and set auto-reload or spend thresholds; rotate regularly (e.g. every 90 days); use separate keys per environment; enable secret scanning; Anthropic "partners with GitHub to automatically deactivate exposed keys detected in public repositories".
- Authentication page (https://platform.claude.com/docs/en/manage-claude/authentication, accessed 2026-10-04): API keys are "Best for: Local development, prototyping, scripts, and servers where you control secret storage". "Store API keys in a secrets manager, rotate them periodically, and disable or delete any key you suspect has leaked." Keys can have expiration presets of 3 hours, 1 day, 7 days, 30 days, custom, or Never; "Expiration limits the lifetime of a leaked credential, but it is not a substitute for secret hygiene."
- Anthropic's own client-side option exists only for Apple platforms: App Attest is "for iOS and macOS apps distributed to end users, where the app calls the Claude API directly with no back end or proxy", with short-lived tokens that "authorize only Messages API calls". Not applicable to a Wear OS or other non-Apple watch as far as the page states. (I did not check what the user's watch OS is; "Pixel" in the project name suggests Pixel Watch, unverified.)
- Spend controls: monthly spend limit per organization (Settings -> Billing) and per workspace (https://platform.claude.com/docs/en/api/rate-limits and https://platform.claude.com/docs/en/manage-claude/workspaces, accessed 2026-10-04). With prepaid credits, running out of credits stops API calls, which bounds the loss from a leaked key to the credit balance (inference from the support article quoted in section 1).
- I found no Anthropic page that explicitly says "do not embed an API key in a mobile/wearable app" or that recommends a backend proxy in those words; the closest sourced signal is the "servers where you control secret storage" wording above.

General engineering reasoning (NOT sourced from Anthropic):
- Key on the watch: anyone who can extract the app package or intercept traffic can recover the key; a leaked key can be used from anywhere until you revoke it. Mitigations: dedicated workspace with a low spend limit, small prepaid balance, short key expiry, ability to rotate quickly. Simplest to build, highest exposure.
- Relay server (your own small backend holding the key): the watch holds only a revocable token for your relay; the Anthropic key never leaves the server; the relay can enforce a model whitelist, `max_tokens` cap, per-device rate limits and logging, and can forward the SSE stream. Costs: you must host and secure it (HTTPS, auth on the relay, its own secret storage), and an extra network hop adds latency. The relay's auth token on the watch is itself a secret, but a leak is bounded by the relay's limits and does not expose the Anthropic key.
- For a one-user personal app, the pragmatic order is: relay if you are willing to host one; otherwise key on device in a dedicated low-limit workspace with a small credit balance.

## Could not verify

- Whether Anthropic permits a personal, non-commercial app owned by the subscriber to use that subscriber's own Pro/Max OAuth credentials. The legal page forbids routing requests "through Free, Pro, or Max plan credentials on behalf of their users" and says developers "should use API key authentication"; it has no explicit exception for a single-user personal app, and I found none. Contact route named by Anthropic on that page: contact sales (https://www.anthropic.com/contact-sales).
- The full text of the Consumer Terms, Commercial Terms and Usage Policy; I used targeted fetches (summarised by the tool), not full reads. The Usage Policy was not fetched at all. Which terms apply to a personal Console account was not checked.
- Agent SDK documentation pages (only the Claude Code legal page was read).
- Whether new Console accounts currently get free credits (pricing FAQ says "a small amount of free credits"; the payment support article says to buy credits first), and the minimum credit purchase amount.
- claude.com/pricing (the pricing page says it is the most current); the docs pricing page was used.
- Model deprecation page, and IDs for legacy models (Sonnet 5, Sonnet 4.6, Opus 5).
- Whether the exchange rate used (Bank of Canada 1.4246 on 2026-10-02) matches what a card issuer will charge; Anthropic bills in USD.
- Streaming event schema details beyond the one-line `stream: true` / SSE statement; whether the target watch runtime can consume SSE.
- Whether the watch can reach the API directly (network-stack limits on the watch) and what OS the watch runs.
- Anthropic's own recommendation on embedding keys in client apps: no such page found.

## Sources (all accessed 2026-10-04)

- https://platform.claude.com/docs/en/get-api-key
- https://platform.claude.com/docs/en/get-started
- https://platform.claude.com/docs/en/manage-claude/authentication
- https://platform.claude.com/docs/en/manage-claude/workspaces
- https://platform.claude.com/docs/en/about-claude/pricing
- https://platform.claude.com/docs/en/models/overview
- https://platform.claude.com/docs/en/about-claude/models/choosing-a-model
- https://platform.claude.com/docs/en/build-with-claude/streaming
- https://platform.claude.com/docs/en/api/rate-limits
- https://code.claude.com/docs/en/legal-and-compliance
- https://www.anthropic.com/legal/consumer-terms
- https://www.anthropic.com/legal/commercial-terms
- https://support.claude.com/en/articles/9767949-api-key-best-practices-keeping-your-keys-safe-and-secure
- https://support.claude.com/en/articles/9876003-i-have-a-paid-claude-subscription-pro-max-team-or-enterprise-plans-why-do-i-have-to-pay-separately-to-use-the-claude-api-and-console
- https://support.claude.com/en/articles/8977456-how-do-i-pay-for-my-api-usage
- https://www.bankofcanada.ca/rates/exchange/daily-exchange-rates/ (USD/CAD 1.4246, dated 2026-10-02)

Note: a web search also returned secondary write-ups (yage.ai, gigazine, alternativeto, etc.) about the subscription policy; they were not used as sources.
