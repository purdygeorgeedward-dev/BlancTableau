# Perplexity API mode

Perplexity's native PWW provider uses a **user-supplied API key** in a separate API conversation, not the browser's login session. The existing Perplexity WebView remains unchanged. Existing web chats and subscriptions do not provide API credentials or import web history.

## Supported in this integration

- Streaming Agent API chat with a dynamically fetched model list, including Perplexity-hosted models from other model providers. The default is the documented economical `openai/gpt-6-luna`; choosing a different model changes both capabilities and pricing.
- Separate Web Search and URL Context options. Web Search uses the documented lower-cost fast-search option. URL Context permits the model to retrieve publicly accessible links. Results and citations are accumulated from every search batch, not just the first. Links are displayed from provider-returned metadata, with no automatic client-side requests to citation websites.
- Document and image attachments to the current turn using the Agent API's inline file and image-part formats. Recognized formats: PDF, DOC, DOCX, TXT, RTF and PNG, JPEG, WEBP, GIF. Model-specific restrictions can be narrower. The app adapter additionally limits combined attachment bytes to 16 MiB, below the provider's 50 MiB combined document / 72 MiB JSON limits and 20 MB individual image limit. Prior **text** messages are replayed; prior attached bytes are not retained or automatically replayed, so reattach originals for follow-up analysis if needed.
- Optional cloud code execution (`sandbox`), with generated files when the model actually shares them. The app downloads at most four generated artifacts, with a 16 MiB combined cap, using fixed provider endpoints; files are never executed or automatically opened locally. The code sandbox has Internet access and can invoke additional provider tools. This option may cost extra even when web search is off.
- Request output-token limit from shared PWW configuration, bounded research step count (10 for code, 5 for search/fetch, 1 otherwise), no fallback to more expensive models without user selection. The provider chooses which enabled tools to invoke. Where provided, total USD cost is returned through the status callback.
- No browser automation, MCP connectors, arbitrary custom tool invocation, paid background jobs, or account operations are enabled.

## Billing and data handling

Get a dedicated project API key at https://console.perplexity.ai/project/keys. Usage is billed to that project separately from Perplexity's web-app subscription. See https://docs.perplexity.ai/docs/getting-started/pricing before adding funds. For example, the official published rates on 2026-12-30 were $0.10 input/$0.50 output per million tokens for `openai/gpt-6-luna` at normal context, $1 per thousand fast Web Search tool invocations plus tokens, and $0.03 per initiated 20-minute cloud sandbox block plus model/tool charges. Prices can change. PWW never initiates model generation to test credentials.

Prompt, text history and selected attachments are sent to Perplexity; if you select a third-party model they may be processed by it. The adapter requests `store:false` for ordinary chat; Perplexity calls out that this prevents later response retrieval, not necessarily provider persistence or retention. Sandbox requests use `store:true` to support retrieving generated files. Zero Data Retention projects may therefore reject the code option. PWW does not silently retry with changed privacy settings or another model. Review the provider's data handling/privacy documentation and pricing.

## Deliberate exclusions

Perplexity Agent supports research and code execution. Its separate Orchestrator API offers some image/video generation services, but is not the same endpoint/contract and is **not** advertised by this adapter. The Agent API does not expose native speech or transcription in this integration. Model access, document support and actual account rates are provider-controlled.

## Official references checked 2026-12-30

- https://docs.perplexity.ai/docs/agent-api/quickstart
- https://docs.perplexity.ai/api-reference/agent-post
- https://docs.perplexity.ai/api-reference/models-get
- https://docs.perplexity.ai/docs/agent-api/models
- https://docs.perplexity.ai/docs/agent-api/output-control
- https://docs.perplexity.ai/docs/cookbook/articles/streaming-citations/README
- https://docs.perplexity.ai/docs/agent-api/conversation-state
- https://docs.perplexity.ai/docs/agent-api/working-with-files
- https://docs.perplexity.ai/docs/agent-api/image-attachments
- https://docs.perplexity.ai/docs/agent-api/tools/web-search
- https://docs.perplexity.ai/docs/agent-api/tools/fetch-url-content
- https://docs.perplexity.ai/docs/agent-api/tools/sandbox
- https://docs.perplexity.ai/api-reference/agent-files-get
- https://docs.perplexity.ai/api-reference/agent-file-content-get

## Verification

`PerplexityApiProviderTest` exercises the actual adapter through a fixture-only ApiHttp transport, including the shared SSE parser: model discovery, credential routing, request shapes, explicit tool options, supported document/image data parts, citations from multiple search events, terminal output fallback, safe citation URLs, no false success on incomplete/failed streams, and bounded artifact download. No live paid calls, real credentials, APK build, or physical-device test was performed. Verify live provider/account support, attachments, tool behavior and output-save UI on-device with a user's funded API key before describing it as release-ready.
