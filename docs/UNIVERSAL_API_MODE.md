# Universal API mode — development checkpoint

This cumulative branch starts from the previously delivered PWW Preview 4/build 11 and isolated DeepSeek integration. ChatGPT native API mode is the first implementation; Gemini, Claude, Grok and Perplexity extend its common client. No provider web flow, artwork, app identity, signing or released version is replaced. Claude Duet remains web-only.

## Entry and privacy
- Long-press each native provider launcher → Settings → API Chat. DeepSeek uses its existing separate optional client.
- Each native provider has a separate Android Keystore AES-GCM key store, separate local history and settings, exact HTTPS API hostname allowlist, no redirected credential-bearing requests, and no remote WebView bridge.
- No shared API key, paid call on startup, or consumer subscription access. Models button requests provider model list; selected capabilities are off by default. Explicit media/tool requests may incur additional fees. Output token limit is not a monetary spending cap.
- Each native API conversation is one local text thread, exportable as text. Citations and artifacts are available in the active session, not persisted with the chat. Selected files are current-turn only; reattach for follow-up context. Generated artifacts must be saved explicitly.
- The app sends prompt and selected files to the named service; provider-specific disclosures describe separate charges, retention and applicable conditions. Native offline read-aloud uses an installed offline voice. Provider AI narration is an explicit, separately billed saveable file where supported, not live duplex voice.
- Google Gemini API mode is limited to authorized professional/business users 18+, subject to its region and paid-service rules. Google Search/Maps grounding requires exact search-suggestion display and retention treatment; it remains deliberately disabled. No fabricated equivalent.
- Perplexity Code uses its hosted sandbox, may invoke external services and additional billed tools; stored responses are requested only when code is selected to retrieve produced artifacts. Ordinary mode asks for store:false, not zero retention. Grok uploads request a 24-hour expiration; Claude dataset files request a one-hour expiration. These requests do not override provider retention obligations.

## Provider-specific details
- [ChatGPT / OpenAI](NATIVE_API_MODE.md)
- [Gemini](GEMINI_API.md)
- [Claude](CLAUDE_API_MODE.md)
- [Grok](GROK_API_MODE.md)
- [Perplexity](PERPLEXITY_API.md)
- [DeepSeek](DEEPSEEK_API_MODE.md)

## Verification and release gate
CI contains host fixture checks of each documented API protocol and entrypoint/credential isolation, plus existing web, auth, visual style and launcher checks. Fixture tests simulate providers; they are not proof of live entitlement, rates, tool availability or device behavior. User-authorized signed APK build, physical-device QA and live account smoke tests (with an eligible, funded user key) are separate steps. No service credentials or billing account are included.
