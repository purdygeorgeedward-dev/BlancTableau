# Gemini developer API mode

This optional BYO-key provider is independent of PWW's existing Gemini website mode. It exposes Google's documented Interactions API, not access to a Gemini consumer subscription. No website login, CSS, launcher artwork, signing key, app version, or other provider is changed by the adapter.

## Setup and data handling

Use the [Google AI Studio API key page](https://aistudio.google.com/apikey) to obtain a key for an eligible project. Do not enter a website account password into API mode. The native client keeps the BYO key in its provider-specific Android Keystore-backed store; it is not a web cookie. Calls go directly to `https://generativelanguage.googleapis.com` over TLS. The API key is sent only in the `x-goog-api-key` header, not in URLs or prompt content. Redirects are rejected. No developer credentials or account credits are shipped in the APK. API use is separate from a Gemini web subscription and may cost money; see [Google pricing](https://aistudio.google.com/docs/pricing).

Google restricts this API to professional/business development use by adults in supported regions, not consumer use. The integration must show the Gemini-specific first-use disclosure and obtain acknowledgement before offering any API calls. Paid Services are required for API clients made available in the EEA, UK and Switzerland. On free/unpaid service, requests and responses may be reviewed by humans and used to improve services: do not send personal, confidential or sensitive information on that tier. See the [Gemini API Additional Terms](https://aistudio.google.com/docs/terms), the [supported regions](https://aistudio.google.com/docs/available-regions), and [Google's prohibited use policy](https://policies.google.com/terms/generative-ai/use-policy).

## Implemented capabilities

| Feature | Behavior |
|---|---|
| Streaming multi-turn chat | Uses `POST /v1beta/interactions` with `Api-Revision: 2026-05-20`. Native text chat defaults to stable `gemini-helium`. The model picker lists the intersection of the provider's paginated model list and the seven documented text models supported by this adapter: Helium, Carbon, Neon, Hydrogen, 3.8 Flash, 3.6 Flash and 3.5 Flash-Lite. |
| Local history | Sends typed user/model text turns on each chat request and sets `store:false`. This opts out of stored Interaction objects, not Google's other applicable data handling. Only current-turn attachments are sent; previous uploaded file bytes and image artifacts are not replayed. Reattach earlier files if needed. |
| File analysis | User-selected files sent inline, capped at 12 MiB combined raw bytes by this adapter (shared UI may impose a smaller cap). Supported media includes image/audio/video; documents include PDF and Office/OpenDocument formats supported with Helium and Gemini 4 models. UTF-8 plain text, Markdown, JSON and other recognized text formats transmit as labelled text. Gemini 3 models support PDF/CSV but Office/OpenDocument files are rejected before sending. Other formats and invalid UTF-8 are rejected. |
| Code execution | Explicit Code toggle adds the server-side `code_execution` tool. PWW shows execution status and the final model answer, and can accept an inline image artifact such as a chart. It never executes arbitrary model-generated code on the phone. |
| Public URL context | Explicit URL Context toggle adds `url_context`; Google retrieves eligible public URLs in the prompt and returns citation annotations. URL citations are shown as links: duplicate and non-HTTPS/credential-bearing URLs are excluded. It is not general web search. |
| Image generation/edit request | Explicit image generation toggle invokes dedicated `gemini-nano-banana-2.1` with a 1K image output request and the current turn's text and optional selected image attachments. It does not silently route all ordinary chat to an image endpoint. Image generation cannot be combined with Code or URL Context in this adapter. Output images are decoded from the service's SSE response and passed to the native artifact handler; no images are created or bundled by this implementation. |
| Read aloud | Separate explicit speech request uses `gemini-3.8-flash-lite-tts` with a synthetic prebuilt voice, unary WAV output (at most 16,000 input characters). |
| Transcription | Sends only a user-selected recording through `gemini-transcribe-1` in verbatim mode. Returns text; not continuous live audio. |
| Error handling | Rejects unsupported model, MIME type and tool combinations before a call; does not emit provider error bodies or thought signatures. Only a successful, nonempty `interaction.completed` terminal event is treated as a completed streamed response. |

## Deliberately not enabled

Although Google offers Google Search and Maps grounding, their special terms require display of associated suggestions/links, restrictions on rendering and storage, and in some cases paid service. PWW's simple text-and-citations interface does not yet implement those requirements. Neither Google Search nor Maps grounding is sent, displayed as a tool, or implied by the URL Context toggle. See [Google's Search terms](https://aistudio.google.com/docs/terms#grounding-with-google-search) and [Maps terms](https://aistudio.google.com/docs/terms#grounding-with-google-maps). Any future implementation must add compliant suggestion rendering and retention policies before enabling them.

Real-time bidirectional Live API, provider file stores, background agents, custom functions/MCP, voice cloning, and video generation are not part of this adapter. Availability is account-, region- and model-specific. No paid request or actual graphic/audio generation has been performed during implementation.

## Official implementation references

Verified December 30, 2026:

- [Interactions API overview](https://aistudio.google.com/docs/interactions-overview), [request schema](https://aistudio.google.com/api-reference/interactions-api/create-interaction), [streaming event schema](https://aistudio.google.com/docs/streaming)
- [Model list API](https://aistudio.google.com/api-reference/models/list-models), [model catalog](https://aistudio.google.com/docs/models), [Gemini Helium](https://aistudio.google.com/docs/models/gemini-helium)
- [Inline file input](https://aistudio.google.com/docs/file-input-methods), [document processing](https://aistudio.google.com/docs/document-processing)
- [Code execution](https://aistudio.google.com/docs/code-execution), [URL context](https://aistudio.google.com/docs/url-context)
- [Nano Banana 2.1](https://aistudio.google.com/docs/models/gemini-nano-banana-2.1), [image generation](https://aistudio.google.com/docs/image-generation)
- [Flash-Lite TTS](https://aistudio.google.com/docs/models/gemini-3.8-flash-lite-tts), [speech generation](https://aistudio.google.com/docs/speech-generation), [Gemini Transcribe 1](https://aistudio.google.com/docs/transcribe)

## Verification and remaining release checks

`tests/GeminiApiProviderTest.java` uses an in-process mock transport and fixture SSE/JSON responses. It tests the actual adapter entry points: model listing and pagination, header-only authentication, allowed endpoint, typed conversation payloads, attachment MIME and size boundaries, tool flags, output budget, streamed model output and validated citations, image artifact decoding, TTS WAV and transcription responses, invalid combinations, error and incomplete-stream handling. Compiled against official Android API 35 stubs plus a separate host JVM compile; 86 mock assertions passed, with no paid or live requests.

Before release test with an eligible own-key account on a physical Android device: the first-run disclosure, provider selection/key isolation, cancellation, streamed messages, public URL citations, code execution, attachment handling, output preview/save, TTS and transcription. Verify supported models and billing eligibility on the actual account. Re-check Gemini's current terms and regional constraints for any public distribution.
