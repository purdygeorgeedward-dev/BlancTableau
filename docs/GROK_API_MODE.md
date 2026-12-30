# Grok native API Mode

This optional native client uses the user's own Grok API key with the provider's official HTTPS API. It does not sign in to Grok's consumer web site, share its history, or include a shared key. Web Mode is unchanged. API credits, separate from a consumer subscription, and model/tool access are controlled by the user's provider account.

## Implemented capabilities

- Discover accessible chat/vision models from the language-models endpoint; default `grok-4.7`; enter an available model ID.
- Stream assistant text with the Responses API, including normal conversation context, configured output length, cancellation via the shared HTTP transport, and explicit error handling. PWW requests `store:false` to avoid storing retrievable Responses API conversations at the provider.
- Web search and X search are separately selectable, not automatically enabled. Built-in Python code execution uses Grok's server-side sandbox; nothing runs on the device. Structured URL citations are deduplicated for display. Citation links never become API destinations.
- Selected local images (JPEG, PNG, WebP, ICO) use inline encoded image input. Chosen documents upload privately to the Files API; they are referenced by file ID, with a requested 24-hour expiry. Attachment search is activated by Grok and may incur separate costs. The model can analyze uploaded data with code execution.
- User-enabled image generation uses the Responses API built-in tool. A completed output's base64 image is decoded to a bounded JPEG or PNG artifact with a controlled filename. No arbitrary artifact URLs are downloaded automatically or executed. Artifact generation is not activated in normal text-chat requests unless the user enables it.
- Read-aloud sends explicit text to the TTS endpoint and plays MP3 returned by the provider. Speech-to-text sends selected audio to the STT endpoint (default `grok-voice-transcribe-2.0`) with the multipart file last; it does not automatically transcribe the microphone in the background.

## Scope and limits

Native API calls are limited to exact HTTPS host `api.grok.com`; key is passed only as an Authorization Bearer header, never in the request body or URL. API errors are summarized without exposing the provider's raw response body. Chat attachments are limited to 24 MiB combined in this adapter (the shared UI may enforce a smaller cap). Private documents may be stored by Grok for their requested 24-hour lifetime even though PWW does not ask Grok to store chat responses; its provider policy still applies. Documents and generated images are attached to a specific request and are not retained as provider-native reusable IDs for future turns; reattach as needed. PWW supplies ordinary text history rather than replaying the complete encrypted Responses reasoning / tool-item chain, so it does not recreate Grok's full multi-turn agent state or image edit state. Select models that support your chosen tools; current tool support and billing depend on model and account.

Video generation uses a separate asynchronous video endpoint and real-time duplex voice requires a different WebSocket flow; neither is claimed in this native chat mode. No custom voice cloning, MCP, public file publishing or third-party tools are enabled.

See current [Grok pricing](https://docs.grok.com/developers/pricing). Search, code execution, image generation, attachment processing and speech can separately add costs. The output token limit is not a dollar cap (Grok reasoning/tools can incur additional usage).

## Verified contract sources (December 30, 2026)

- [Tools and exact Responses endpoint](https://docs.grok.com/developers/tools/overview)
- [Model list endpoint](https://docs.grok.com/developers/rest-api-reference/inference/models), [model catalog](https://docs.grok.com/developers/models)
- [Responses API](https://docs.grok.com/developers/rest-api-reference/inference/responses), [streaming](https://docs.grok.com/developers/tools/streaming-and-sync)
- [Web search](https://docs.grok.com/developers/tools/web-search), [X search](https://docs.grok.com/developers/tools/x-search), [code execution](https://docs.grok.com/developers/tools/code-execution), [citations](https://docs.grok.com/developers/tools/citations)
- [Image understanding](https://docs.grok.com/developers/model-capabilities/images/understanding), [image generation tool](https://docs.grok.com/developers/tools/image-generation)
- [Chat with files](https://docs.grok.com/developers/model-capabilities/files/chat-with-files), [file management and expiry](https://docs.grok.com/developers/files/managing-files)
- [Text to speech](https://docs.grok.com/developers/model-capabilities/audio/text-to-speech), [speech to text](https://docs.grok.com/developers/model-capabilities/audio/speech-to-text)

## Verification

`GrokApiProviderTest` uses simulated HTTP/SSE fixtures with no account credentials or paid network requests. It covers exact domains, authentication, model listing, private file upload and image encoding, optional tools, incremental text/citations, generated-image artifact deduplication and bytes, fail/truncation behavior, speech and transcription, and validation before upload. Java compilation against Android API 35 stubs is separate from an installed APK or an authenticated endpoint test. Real-account testing remains required.
