# Dusty push log

Times are Mountain Time (America/Denver).

## Dec 12, 2026, 4:53 AM - first Dusty push (branch main)
- Renamed WebDuster to Dusty: package com.purdydesign.dusty, app name Dusty, project name Dusty.
- Build workflow now manual only (Run workflow); the push trigger is commented out.
- Removed (commented out) WebDuster's button bar; Settings moved to the icon's long-press menu.
- Added assets/dusty-rules.css (switches: hide mic/voice, no animations, no edge fades,
  no sounds, no selection popups, no blur) and assets/dusty-engine.js.
- Added Text settings: line spacing, text size, letter spacing, My CSS.
- Added docs/DEVELOPER_HANDOFF.md and this log.
- No build started.

## Dec 12, 2026, 4:53 AM - build workflow fix (branch main)
- All 3 WebDuster builds (Dec 9, Dec 9, Dec 12) failed at "setup-android": its default
  package list asks for "tools", which no longer exists. Now it installs only platform-tools.
- No build started.

## Dec 12, 2026, 5:05 AM - Claude Duet, Claude and Gemini icons (branch main)
- Three more launcher icons from the same app: Dusty Duet (claude.ai/messages),
  Dusty Claude (claude.ai) and Dusty Gemini (gemini.google.com/app). Each has its own
  long-press Settings and its own task in Recents.
- New rules files: assets/dusty-rules-claude.css (shared by both Claude icons) and
  assets/dusty-rules-gemini.css (most switches: aurora/halo, shimmer, rainbow greeting,
  edge fades, glass blur, mic and Gemini Live).
- Line spacing, text size and letter spacing are shared by all icons; My CSS and the
  switches are kept per site. The ChatGPT icon keeps its old settings.
- Gemini runs signed out: Google refuses sign-in inside apps' built-in browsers.
- No build started.

## Dec 27, 2026 — custom colors and parchment
- Add paired palette choices: Site default, Black, White, Parchment.
- Native RGB sliders and live color preview for text and chat background;
  exact hex and existing presets retained. No saved values changed on Cancel.
- Add VisualStyle regression checks to manual build workflow.
- No new graphics, no rename, no navigation changes.
- Restore previously passing runner SDK setup and Start Page tests from first APK branch; retain manual-only build trigger.

## Dec 27, 2026 — user-selected background raster
- Add local native wallpaper and document picker; image drafts are private
  and committed only on Apply. Retain independent text and color selectors.
- Parchment base adjusted to muted beige. Actual aged paper asset pending
  owner-provided artwork; no graphics substituted.
- Regressions cover CSS transparency, existing colors, and supported site scope.
- Preserve package, launcher labels and website navigation.

## Dec 28, 2026 — Plain White Wrapper branding
- Owner request: "Can you put these graphics in the repo and the readme and then use these icons for the different versions for the LLMs direct links?"
- Retain six supplied originals in docs/artwork; use the wide PNG and hand-drawn sheet in README. Crop, proportionally size and pad artwork for seven launcher entries (Claude and Duet share the Claude icon).
- Add direct web entry points for Grok, Perplexity and DeepSeek, with independent start pages and Settings shortcuts. No provider-specific rules or sign-in bypasses for these new entry points.
- Keep existing four activity classes, settings keys, start pages, package ID, and CSS unchanged; only update display labels, plus expose the existing Start Page editor to the new direct-site activities.
- Source-level launcher/shortcut/resource/README checks and byte-for-byte checks of six originals passed locally; Android compilation and device QA remain for the next authorized build. No build started.

## Dec 28, 2026 — distinct Claude Duet icon
- Owner approved replacing only the Duet launcher icon with their new orange drawing and updating the README.
- Original artwork preserved byte-for-byte at docs/artwork/claude-duet.png; adaptive and legacy icons derived by proportional resizing and padding. Other six launcher icons and all destinations unchanged. No new build or release started.

## Dec 28, 2026 — isolate ChatGPT sign-in from wrapper presentation
- Owner reported intermittent client_id_not_found_in_session after both authentication methods and approved a narrow investigation/change.
- Skip ChatGPT customization and native background/text zoom during known auth URLs and uncommitted navigations. Recheck the current document URL and visible sign-in controls before applying any CSS/engine; use bounded retries for delayed chat UI. No credentials, tokens, or authorization parameters are recorded. Preserve existing cookies, trusted host allowlist, browser redirects and all other providers.
- Original auth error is a hypothesis (not a confirmed root cause). 38 native URL checks, 17 document-gate checks, 15 preset checks, 840 Visual Style assertions, and launcher checks passed locally. Android/device sign-in still requires verification; no build started.

## Dec 29, 2026, 09:53 MST — optional browser-backed sign-in mode
- Owner approved a per-launcher choice between existing customizable WebView and browser-backed mode. The current code routes some cross-host auth links to a different browser session with no shared cookies, and Google OAuth prohibits embedded WebViews; this change uses an actual Custom Tab for the whole site rather than attempting auth state transfer. Existing default, trusted-host navigation, login guard, saved account data, package and signing process remain unchanged.
- Settings uses per-launcher mode keys, including independent Claude/Duet choices. Explicit launcher starts can switch modes; no automatic reopening after ordinary rotation/resume; confirmed browser provider is selected from generic HTTPS handlers supporting Custom Tabs. If no compatible browser exists, retain settings access rather than silently redirecting to a native LLM or WebView login. Added AndroidX browser 1.8.0 and narrowly scoped package queries; no new artwork or UI changes in existing WebView.
- 31 browser policy checks, 15 official presets, Start Page tests, 38 ChatGPT URL guards, 17 document guards, 840 visual-style assertions passed locally. Android activity Java syntax and manifest XML checked; full Android compile and provider sign-in on device remain pending. No APK build or release authorized.

## Dec 30, 2026, 4:47 AM MST - keyboard space counted once, Grok sign-in stays in the app
- Owner reported that logging in is very hard and Gemini jumps and will not take text, then approved these two fixes, push only.
- MainActivity: the root view still pads for the system bars and keyboard, but now hands the WebView those insets as zero. Before, WebView 139+ could shrink the page for the keyboard a second time. Old line kept, commented out. This as the cause of the Gemini symptom is inferred, not reproduced on a device.
- GrokActivity: accounts.x.ai, accounts.spacexsi.com, auth.grokusercontent.com and auth.grokipedia.com stay inside the app (hosts from xAI's sign-in domains page). Sign-in with Google, Apple or X still opens the browser.
- Not included in this first push: browser-backed mode and a fixed signing key (see the next entry).
- No APK build started. Phone test still needed.

## Dec 30, 2026, 5:16 AM MST - browser mode, sign-in prompt, fixed signing key support
- Owner: "Fix everything."
- Merged dot/pww-browser-backed-auth into claude/keyboard-grok-signin. WebView stays the default.
- New: a Google, Apple, Microsoft or X sign-in page in WebView mode offers to switch that icon to browser mode, instead of opening one page in the browser that never signs the app in.
- Browser-mode provider lookup uses MATCH_ALL.
- Signing key read from repository secrets when present; none committed. Keystore file types added to .gitignore.
- No APK build started. Phone test still needed.

## Dec 30, 2026, 5:30 AM MST - one-command signing key setup
- Owner: "Set it up." Added tools/set-signing-key.sh. Run in Termux on the phone; it makes the key there and saves the three repository secrets. No key or password is committed or printed.
- Tested here with a stand-in for the GitHub tool: makes a key that opens, reuses it on a rerun, and leaves a saved key alone. Not run on the phone. No build started.


## Dec 30, 2026 — light appearance by default
- Owner reported black Gemini view and asked for white defaults on all launchers.
- Cumulative baseline: build 10, Claude keyboard/Grok/sign-in branch commit 3d3805e. Application-level light theme inherited by all seven activities; white startup background and Android Force Dark disabled on API 29+. WebView automatic algorithmic darkening disabled on API 33+. Custom Tabs request light browser UI.
- Provider-specific theme choices, custom visual colors and wallpaper, sign-in hosts/cookies, keyboard insets, launcher identity and signing are unchanged. Browser-backed pages can still honor the provider/account's own dark-mode choice; no page injection into Custom Tabs.
- Source regression checks cover the theme inheritance and light defaults. Test Gemini and all other launchers with Android dark mode on/off, with both browsing modes, then check settings, keyboard, rotation, sign-in, saved custom palettes and any genuine blank page separately. Do not conflate dark appearance with failed page loading.

## Dec 30, 2026 — DeepSeek API mode (source branch)
- Optional bundled API chat on DeepSeek Settings; existing release untouched.

## Dec 31, 2026, 3:20 AM MST - per-site fixes (branch claude/per-llm-fixes)
- Owner: "Determine how to make PWW functional. Add a branch with corrective code for each LLM to make it work right."
- Based on build 12 (dot/pww-universal-api, 2acd562). Commits: all sites, ChatGPT, Claude, Claude Duet, Gemini, Grok, Perplexity. DeepSeek has no site-specific change.
- Details and what needs a phone test: DEVELOPER_HANDOFF.md. No APK build or release.
