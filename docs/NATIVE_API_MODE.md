# Native provider API mode

## Scope

Add a separate, optional, native Android API chat. Keep all seven supplied launcher icons, original browser/WebView modes, visual controls, authentication guard, package identity, version and signing configuration. The DeepSeek API implementation is separate and unchanged.

**Entry:** long-press PWW ChatGPT > Settings > API Chat. Web mode returns to the original launcher view. Continue through the provider-specific disclosure, then enter your own API key. The Models button explicitly requests the model inventory. You can type an exact model ID as an alternative. Tool switches are off initially, are explicit opt-ins in Options, and can lead to additional charges. The output limit is user-configurable (64–16,000 tokens; default 2,048), not an account spending cap.

## OpenAI adapter

- Default GPT-6 Luna (`gpt-6-luna`), with low reasoning effort. Official model documentation on 2026-12-30 lists $0.10 per million standard uncached input tokens and $0.50 per million output tokens, with web search, image generation and code interpreter support. Account tiers, usage and tool fees differ; pricing is not a guaranteed budget.
- `GET /v1/models` lists candidate GPT text models; the user can type another ID. A listed model is not guaranteed to support every selected tool.
- `POST /v1/responses` streams text/refusal deltas through SSE. Partial text is provisional until the completion event; failed or interrupted responses do not become saved turns. `store:false` requests non-persistence of the response object; this does not alter provider retention policies. Prior completed text is supplied in later prompts. A random stable installation/provider identifier is used for `safety_identifier`.
- Current-turn attachments are sent as documented input file parts and image data URLs; pick at most four files and 8 MiB total. Images are not altered. PDF and accepted document/spreadsheet processing depends on model/API support, not arbitrary file formats. Prior attachment bytes are not replayed; reattach when needed.
- Web search tool results include clickable HTTPS citations. Citation sources are deduplicated. Optionally enable web search, code interpreter, and image generation, capped at three hosted tool calls per request. Image generation uses GPT Image 2.5 Flare and decodes the returned image. Code interpreter file citations are resolved at the documented container file-content endpoint, with a strict identifier check and size limit. Images/files are session-only previews or save buttons, not stored chat assets.
- Selected audio file (up to 12 MiB locally) can be transcribed through `POST /v1/audio/transcriptions` with current `gpt-transcribe` model, only after confirming potential charges. The resulting text goes into the composer for review, not automatic sending.
- Options > Read aloud (device) selects a locally installed offline Android TTS voice. It is not the OpenAI realtime voice service. No deprecated speech endpoint or live voice integration has been added. No microphone recording is used by this native OpenAI mode.
- One current local text history per provider, exported as plain text on demand. New chat clears it after confirmation. Citation links/media/attachments and incomplete turns are not persisted. Save generated artifacts before leaving. Current text history is replayed; previous attachments, code containers and image tool state are not replayed. No web chat history import or synchronization.
- All generated output uses provider APIs, and no artwork was generated or substituted while implementing this app feature.

## Common native provider contract

`ApiProvider` contains stable provider ID, label, default model, key page, exact HTTPS hosts, capability flags and methods for inventory and streaming. Optional speech/transcription endpoints are supported only by adapters explicitly advertising those capabilities. `Request` includes typed text turns, locally chosen attachment byte arrays, selected tools, a provider-specific opaque identifier and output limit. `Listener` reports text/status/citations/artifacts/completion. Provider-specific retention restrictions can override `retainReply` (default true) and can alter the first-use disclosure.

`ApiChatActivity` is non-exported and resolves only registered provider IDs via `ApiProviders.find`. It displays provider-only options and isolates histories, API keys and settings. `ApiKeyStore` uses non-exportable AES-GCM Android Keystore encryption with a separate alias/preferences per provider; keys are never put in URLs, logs, chat files, or JavaScript. Web mode cannot read them. No provider API is called at startup.

`ApiHttp` validates exact HTTPS hostname/no userinfo/default port/no fragment, blocks credential query parameters and refuses redirects. Provider adapters alone construct endpoints and headers. It supports bounded JSON, byte and SSE reads, multipart with sanitized filenames, cancellation, and generic safe errors without exposing provider response bodies. Generated artifacts are bounded, shown without executable HTML, saved only through the Android system file picker. Responses remain independent of any website account. All API traffic is direct to provider; no PWW server or common key.

## Developer verification

Official docs:
- [Model information](https://developers.openai.com/api/docs/models/gpt-6-luna)
- [Streaming Responses](https://developers.openai.com/api/docs/guides/streaming-responses)
- [Responses file inputs](https://developers.openai.com/api/docs/guides/file-inputs)
- [Web search](https://developers.openai.com/api/docs/guides/tools-web-search)
- [Code interpreter](https://developers.openai.com/api/docs/guides/tools-code-interpreter)
- [Image tool](https://developers.openai.com/api/docs/guides/tools-image-generation)
- [File transcription](https://developers.openai.com/api/docs/guides/speech-to-text)
- [Voice endpoint migration](https://developers.openai.com/api/docs/guides/text-to-speech)

`OpenAiProviderTest` uses local in-process fixture JSON, mock transport and exact route/header/request assertions. No API key or billable request is used. Checks cover model selection, history replay, attachment encoding, tool options, streamed output, citations, images, generated files, completion/failure/interruption, transcription, host restrictions, SSE event framing and bounded reads. Existing launcher branding/auth/visual style/start page/DeepSeek policy checks remain in CI.

Java sources were compiled against Android API 35 and the existing AndroidX Browser library. Actual signed APK assembly, installation, keyboard/layout behavior on a physical phone, encrypted-key persistence, model availability and paid provider features require a subsequent authorized build and a user-owned API account. Before public release, test the exact APK and account using low limits; validate web launcher behavior and no credentials sent to third-party endpoints. No live API tests have been performed.
