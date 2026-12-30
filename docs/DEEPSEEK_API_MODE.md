# DeepSeek API mode / PWW

## Scope and base

Cumulative from Preview 4 / build 11 (a7c63e38acf3efdc66dcef36dba68206b9a74357).
No launcher artwork, web filter, signing configuration, default browser modes,
application ID or current release is changed. The new mode is an opt-in separate
internal Activity reached through DeepSeek's existing Settings. No new launcher.

## Upstream and build

MIT-licensed DeepSeek official chat-demo, revision
[cdf9617c5f265d58e0e1805635b2c10a3d41284d](https://github.com/deepseek-ai/chat-demo/tree/cdf9617c5f265d58e0e1805635b2c10a3d41284d),
version 0.1.4. Gradle preBuild calls tools/build_deepseek_api.sh; it fetches exactly
that SHA, applies anchor-checked source changes, installs the frozen lockfile,
type-checks and bundles frontend assets. Build prerequisites: Node 24, pnpm
11.25.0, Python 3, Git, network for dependency install. The Android CI installs
the prerequisites. MIT license and dependency licenses/notices are packaged
with the static assets. No remote JavaScript is loaded at app runtime.

## Protocol and features

Uses official Anthropic-compatible Messages and Files with deepseek-flash:
- POST https://api.deepseek.com/anthropic/v1/messages: streamed replies, thinking,
  web search, page reading and citations, multi-turn sessions and title.
- Files endpoints for user-selected document and image attachments.
- GET /models for key validation (no token charge).
- ASR and TTS at /v1/tools/asr and /v1/tools/tts.
- Local IndexedDB chats, imported/exported upstream ZIP format; non-image
  attachment originals are not included in upstream export.
- Markdown, code, math and diagrams from upstream UI.
- Light mode initial default with user-controlled theme.
- Original upstream visual controls; no new or substituted PWW launcher graphics.

## Privacy and security

Only the client Activity serves packaged code from a virtual HTTPS origin.
The native bridge is not installed on any online web wrapper. Content security
policy allows scripts only from bundled assets and API connections only to
api.deepseek.com. The icon CDN may supply result icons. Foreign documents,
frames, mixed content, file access and non-HTTP(S) links are rejected; external
citation links use the device browser after a gesture. API fetch disallows
redirects and does not send web session cookies. API key is AES-GCM encrypted
with a non-exportable Android Keystore key; no localStorage key or shared
service credentials. No logs contain the key. App backup remains disabled.
Forget key removes it without deleting chats. API request contents, selected
attachments and optional audio are sent to DeepSeek, billed by DeepSeek.
Voice permission is requested only for local API mode voice capture, not online
wrappers; camera access is not requested. Page visibility change cancels voice
recording. Export uses Android's document picker and user-selected destination,
with a bounded, app-private temporary archive removed on completion/cancel.

## Verification requirements

Run tests/launcher_branding_test.py, tests/deepseek_api_integration_test.py,
DeepSeekApiPolicyTest.java plus all prior regression tests. The frontend
build verifies frozen dependency install and typechecking. Local verified: all Android Java compiled against official API 35 stubs;
41 isolation assertions; 17 document-auth checks; 44 browser policy checks;
38 auth guards; 840 visual-style assertions; all start-page and branding
checks. The exact pinned JS frontend built and typechecked. Headless browser
mock validated API-key verification, streaming response, DeepThink/search/URL
tools and absence of plaintext key in localStorage. The mock aborts all
non-fixture network traffic. CORS preflight for the real model endpoint
accepted the isolated origin without a credential. No live billed API call
was made. To repeat the mocked UI test, install Playwright/Chromium in a test
environment, then run `node tests/deepseek_api_mock_ui.cjs` with generated
frontend assets present (optional PLAYWRIGHT_MODULE/CHROMIUM_EXECUTABLE).
Full signed Android APK build and physical-device verification are separate. No live API key is required for
source checks; do not include a secret in source, mocks, tests, CI or screenshots.

Physical-device checklist (Galaxy A26 Android 17/One UI 9):
1. Install signed build over Preview 4 and verify the same seven launchers,
   web login sessions, existing settings, normal keyboard behavior.
2. Open DeepSeek Settings → Open DeepSeek API Chat. Test plain white mode,
   rotation, keyboard, Back and Web mode. Confirm web sign-in is unchanged.
3. User creates a key at platform.deepseek.com and funds their own account.
   Enter valid key and verify; ensure invalid key errors and missing balance
   are understandable. Test chat, streaming, stop and multi-turn; enable
   search and open a citation, paste a URL, upload a PDF and image.
4. Test permission denial/grant, microphone recording and cancellation on
   backgrounding, read-aloud, text entry after rotation.
5. Export ZIP to selected Downloads folder; import with trusted test history.
   Forget key, reopen, confirm credential removed and local history kept.
6. Compare actual usage and provider charges. Never use the user's key to
   incur costs without their direction. Nothing is published until authorized.
