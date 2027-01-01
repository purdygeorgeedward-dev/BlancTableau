<p align="center">
  <img src="docs/artwork/logo-wide.png" alt="Plain White Wrapper" width="740">
</p>

# Plain White Wrapper

A plain, customizable Android wrapper and optional direct API client for your favorite AI services. One app, separate launcher icons and direct website entry points.

## Browsing Mode

Long-press any PWW launcher icon, choose **Settings → Browsing Mode**. Each launcher remembers its own choice.

- **Customizable WebView** (existing default): retains current visual styles, start page, browser storage and login session unchanged.
- **Browser-backed sign-in**: opens the complete site in a compatible installed browser's Custom Tab, so the same browser handles both login and chat. PWW does not customize or inject scripts into the tab, obtain its cookies, capture credentials, copy authorization callbacks or bypass provider restrictions. Browser sessions and WebView sessions remain separate.

Save a mode and reopen the launcher icon to switch. If a selected browser-backed tab is closed, Open site and Settings are available. Custom Tabs rely on the installed browser and each provider's supported authentication methods.

### Pinch zoom

In Customizable WebView mode, pinch with two fingers to enlarge or reduce the whole page. This is separate from the existing Text size preference. Floating zoom buttons are hidden. The bundled DeepSeek API WebView also enables native pinch gestures. Browser-backed mode follows the installed browser's behavior; the other native API clients are separate. Actual zoom range and gesture handling depend on the WebView and page.

## API Chat (optional)

Long-press **PWW ChatGPT, Claude, Gemini, Grok or Perplexity → Settings → API Chat**. Each connects directly using your own API key, independent from the provider's website and subscription. The Android-native client supports streaming responses, model selection, local chat history, selected-file input, and provider-specific optional tools. Each key is encrypted separately on your device. Choose Web mode at any time to return to the existing website session.

| API | Available capabilities (model/account dependent) |
|---|---|
| [ChatGPT](docs/NATIVE_API_MODE.md) | Web search, citations, hosted code, image generation, attachments, transcription; offline read-aloud |
| [Claude](docs/CLAUDE_API_MODE.md) | Web search, URL reading, citations, code execution, documents and images |
| [Gemini](docs/GEMINI_API.md) | Public URL context, code, multimodal files, image generation, AI narration and transcription; professional use only, 18+ |
| [Grok](docs/GROK_API_MODE.md) | Web and X search, citations, code, image generation, files, AI narration and transcription |
| [Perplexity](docs/PERPLEXITY_API.md) | Web search, URL reading, citations, cloud code, files and model choice across providers |

The API mode uses your provider's billing account; tools are off by default, and calls are made only when requested. Gemini's Google Search and Maps tools are not enabled in the native client. Claude Duet remains a separate web launcher. See [API architecture and usage notes](docs/UNIVERSAL_API_MODE.md).

## DeepSeek API Chat (optional)

Long-press **PWW DeepSeek → Settings → Open DeepSeek API Chat**. The independent client uses your own key from the [DeepSeek API platform](https://platform.deepseek.com/). It supports Flash conversations, thinking and web search, link reading and citations, document/image uploads, voice input, read-aloud, and local history import/export. The API is billed separately by [DeepSeek](https://api-docs.deepseek.com/quick_start/pricing/). No PWW server or shared API key is required.

The original DeepSeek web launcher is unchanged. Tap **Web mode** to return, or **Forget key** to remove the encrypted key stored on this device. API chat history is local and independent of website chats. Based on the official [MIT-licensed chat demo](https://github.com/deepseek-ai/chat-demo); see [implementation notes](docs/DEEPSEEK_API_MODE.md).

## Pick your AI

| | Launcher | Direct link |
|---|---|---|
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_chatgpt.png" width="56" alt="ChatGPT"> | ChatGPT | [chatgpt.com](https://chatgpt.com/) |
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_claude.png" width="56" alt="Claude"> | Claude | [claude.ai](https://claude.ai/) |
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_duet.png" width="56" alt="Claude Duet"> | Claude Duet | [Claude Duet](https://claude.ai/messages) |
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_gemini.png" width="56" alt="Gemini"> | Gemini | [gemini.google.com](https://gemini.google.com/app) |
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_grok.png" width="56" alt="Grok"> | Grok | [grok.com](https://grok.com/) |
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_perplexity.png" width="56" alt="Perplexity"> | Perplexity | [perplexity.ai](https://www.perplexity.ai/) |
| <img src="app/src/main/res/mipmap-xxxhdpi/ic_deepseek.png" width="56" alt="DeepSeek"> | DeepSeek | [chat.deepseek.com](https://chat.deepseek.com/) |

ChatGPT, Claude, Claude Duet and Gemini have their existing customizable interface and Visual Style controls. Grok, Perplexity and DeepSeek are direct web entry points with an editable start page. Each service retains its own sign-in and access requirements.

<p align="center">
  <img src="docs/artwork/llm-sheet.png" width="650" alt="Hand-drawn AI shortcut icons">
</p>

The supplied original graphics are preserved in [docs/artwork](docs/artwork/). Launcher icons use crops of those graphics, not replacement artwork.

**Direct image copies:** [logo wide](https://purdy.design/wrapper/logo-wide.png) · [chatgpt](https://purdy.design/wrapper/ic_chatgpt.png) · [claude](https://purdy.design/wrapper/ic_claude.png) · [duet](https://purdy.design/wrapper/ic_duet.png) · [gemini](https://purdy.design/wrapper/ic_gemini.png) · [grok](https://purdy.design/wrapper/ic_grok.png) · [perplexity](https://purdy.design/wrapper/ic_perplexity.png) · [deepseek](https://purdy.design/wrapper/ic_deepseek.png) · [llm sheet](https://purdy.design/wrapper/llm-sheet.png).

What gets hidden or turned off: `app/src/main/assets/dusty-rules*.css`.
See [developer handoff](docs/DEVELOPER_HANDOFF.md).
