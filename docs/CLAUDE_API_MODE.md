# Claude API mode

This adapter is intended for the existing **PWW Claude** launcher, through its
optional API chat entry. The ordinary Claude web wrapper, Claude Duet web
wrapper, and DeepSeek API implementation remain separate. It uses the shared
native API screen and credential store, not any website cookies or scripts.

## Supported

- Bring your own Anthropic API key. Create one in the [Claude
  Platform](https://platform.claude.com/settings/keys). API charges are separate
  from the Claude web subscription. PWW does not supply a shared key.
- Model discovery through `GET /v1/models`; default
  `claude-sonnet-5-6`. The returned catalog determines the models accessible to
  the user's account; no guaranteed access to Fable, Opus or a specialty model.
- Native streaming conversation with visible text and real source links.
  Anthropic API header version `2026-10-21`.
- Web search (`web_search_20250305`) and URL reading
  (`web_fetch_20250910`), independently selectable. Search also permits
  fetching retrieved webpages. Each tool has a three-use cap per turn. Web
  fetching enables document citations and limits fetched text to approximately
  12,000 tokens per result (not a PDF token cap).
- Image (JPEG, PNG, GIF, WebP), PDF and UTF-8 text inputs inline in the request.
  Unsupported binary files need the explicitly enabled Code tool.
- Code execution (`code_execution_20250825`) runs on Anthropic's isolated
  servers, not the phone; it supports selected dataset uploads through the
  stable Files API and sandbox file outputs. The upload requests a one-hour
  expiry; that is not a guarantee of immediate permanent deletion. Uploaded
  files and any generated outputs remain subject to Anthropic's retention.
- Returned downloadable code-output files are read from the official API only,
  with verified filenames, MIME and lengths. Maximum four artifacts and 16 MiB
  total per chat request; saving them uses the existing native output workflow.
- Long server turns may return `pause_turn`. The adapter preserves ordered
  response blocks, opaque signed thinking/citation fields, and container ID for
  the immediate continuation; caps at three streamed segments with one shared
  output-token budget. No tool commands run locally. Incomplete/error streams
  are not marked complete.

## Limits and privacy

Only the exact HTTPS host `api.anthropic.com` receives the supplied key; HTTPS
redirects are disabled by the common HTTP transport. The key is passed in
`x-api-key`, never in a query parameter. The shared client stores it in the
Android Keystore-backed encrypted store. Only files explicitly chosen for the
message are sent; attachment limits are eight files, 8 MiB maximum each and
12 MiB total, or any smaller limit enforced by the common UI. Search and code
charges may apply in addition to model tokens. Search/fetch can consume input
tokens and unusual requests may still cost more than expected; consult the
[provider's pricing](https://platform.claude.com/docs/en/about-claude/pricing).
The current token setting is a maximum model output, not a whole account spend
limit. The local transcript preserves prior chat text, but raw server context
and uploaded files are not carried across separate send operations. Reattach a
previous file for follow-up analysis. Same-turn server continuations keep their
full context.

Claude's Messages API does not offer standalone native image generation or
speech generation/transcription. These buttons are not advertised by this
adapter. Code can create charts and files in its sandbox. No Claude web login,
Claude consumer history or account settings are imported.

## Evidence and tests

Provider documentation checked:
- [Current model catalog](https://platform.claude.com/docs/en/models/overview)
- [Model listing](https://platform.claude.com/docs/en/api/models/list)
- [Messages](https://platform.claude.com/docs/en/api/messages) and [streaming](https://platform.claude.com/docs/en/build-with-claude/streaming)
- [Citations](https://platform.claude.com/docs/en/build-with-claude/citations)
- [Server tool continuation](https://platform.claude.com/docs/en/agents-and-tools/tool-use/server-tools)
- [Web search](https://platform.claude.com/docs/en/agents-and-tools/tool-use/web-search-tool)
- [Web fetch](https://platform.claude.com/docs/en/agents-and-tools/tool-use/web-fetch-tool)
- [Code execution](https://platform.claude.com/docs/en/agents-and-tools/tool-use/code-execution-tool)
- [Files API](https://platform.claude.com/docs/en/build-with-claude/files)

`tests/ClaudeApiProviderTest.java` drives the actual adapter and common SSE
parser with synthetic, offline HTTP responses. Verifies current model
listing/pagination, headers, chat, opt-in tools, file conversion/upload,
signed continuation reconstruction, source links, bounded artifact download,
and interrupted, error and runaway continuation paths. No real API key,
credit use, authenticated calls or device tests were performed. Device test
with a funded key should check model discovery, two-turn conversation, search,
URL reading, an image/text/PDF, a spreadsheet with Code and saving a generated
file. Recheck actual model availability and provider tool enablement before
declaring live support.
