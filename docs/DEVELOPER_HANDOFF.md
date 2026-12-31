# Dusty - Developer Handoff

## Dec 30, 2026 update - keyboard and Grok sign-in (branch claude/keyboard-grok-signin, from main)
- Keyboard: the root view pads for system bars and keyboard and passes those insets to the WebView as zero, so the page is not shrunk twice. https://developer.android.com/develop/ui/views/layout/webapps/understand-window-insets
- Grok: xAI sign-in hosts stay in the app (GrokActivity.signInHosts).
- Not built. Check on the phone: tap the message box on every launcher (Gemini first), keyboard open and close, rotate, and Grok email sign-in.
- Later the same morning ("Fix everything"): merged dot/pww-browser-backed-auth (browser mode, default still WebView). A Google, Apple, Microsoft or X sign-in in WebView mode now offers to switch that icon to browser mode. Browser lookup uses MATCH_ALL.
- Signing: the workflow and app/build.gradle use a fixed key when the repository secrets PWW_KEYSTORE_BASE64, PWW_KEYSTORE_PASSWORD (store and key password the same) and PWW_KEY_ALIAS exist. The owner creates them by running tools/set-signing-key.sh in Termux. Never commit a key; the repo is public.
- Passkeys: not available in WebView mode (WebView passkeys need the app to be linked to a site you own); use browser mode. https://developer.android.com/identity/sign-in/credential-manager-webview
- Also check on the phone in browser mode: sign in, leave for an email code, come back by Recents and by the launcher icon (the icon may reopen the home page).

## Dec 29, 2026 update — Plain White Wrapper login modes

Long-press any PWW launcher icon, choose **Settings → Browsing Mode**. Each launcher remembers its own choice.

- **Customizable WebView** (existing default): retains current visual styles, start page, browser storage and login session unchanged.
- **Browser-backed sign-in**: opens the complete site in a compatible installed browser's Custom Tab, so the same browser handles both login and chat. PWW does not customize or inject scripts into the tab, obtain its cookies, capture credentials, copy authorization callbacks or bypass provider restrictions. Browser sessions and WebView sessions remain separate.

Save a mode and reopen the launcher icon to switch. If a selected browser-backed tab is closed, Open site and Settings are available. Custom Tabs rely on the installed browser and each provider's supported authentication methods.

Implementation: `BrowserMode.java` pure launch/prefs policy, `MainActivity` launches browser-backed mode only on deliberate launcher navigation, with a small return screen and Settings. `DirectSiteActivity` now exposes Browsing Mode alongside Start Page; `ChatAuthGuard`, original styles and WebView cookie store remain intact. AndroidX Custom Tabs SDK 1.8.0, query only generic HTTPS handlers and Custom Tabs providers. Test both options for each launcher with account signup methods supported by providers; confirm relaunch and rotation, no looping opens, no cookies lost, no native app unexpected dispatch, and no CSS applied in Custom Tabs. Verify signing remains permanent before delivery. Source checks passed; Android build and physical-device authentication are separate steps.


Last updated: Dec 12, 2026, 5:05 AM Mountain Time.

## What Dusty is
A plain Android WebView with switches to cut out extra stuff. One app, four
launcher icons:
- **Dusty** - https://chatgpt.com (`MainActivity`)
- **Dusty Duet** - Claude Duet, https://claude.ai/messages (`ClaudeDuetActivity`)
- **Dusty Claude** - regular Claude, https://claude.ai (`ClaudeActivity`)
- **Dusty Gemini** - https://gemini.google.com/app, signed out (`GeminiActivity`)

The three newer icons are small subclasses of `MainActivity` that change the start
page, the rules file, the settings-key prefix and which sites stay in the app. Package `com.purdydesign.dusty`, app name Dusty. Built on the WebDuster
code from Dec 9, 2026 (renamed; WebDuster's button bar and filter list are
commented out, not deleted).

## Files
- `app/src/main/assets/dusty-rules.css` - **ChatGPT rules**. Every `@toggle ... @end`
  block is one switch in Settings. Edit this when ChatGPT's page changes.
- `app/src/main/assets/dusty-rules-claude.css` - Claude rules, used by Dusty Duet and Dusty Claude.
- `app/src/main/assets/dusty-rules-gemini.css` - Gemini rules (the most switches).
- `app/src/main/assets/dusty-engine.js` - puts the rules into the page and keeps them
  there; handles the script parts (reduce motion, no smooth scroll, mute sound and
  vibration, selection popups, hide buttons by text). Normally no need to edit.
- `app/src/main/java/com/purdydesign/dusty/MainActivity.java` - the app.
- `app/src/main/java/com/purdydesign/dusty/ClaudeDuetActivity.java`, `ClaudeActivity.java`,
  `GeminiActivity.java` - the other icons.
- `app/src/main/res/xml/shortcuts*.xml` - the "Settings" item on each icon's long-press menu
  (shortcut ids must be unique in the app).
- `.github/workflows/build.yml` - APK build, manual only.

## What it does
- Opens chatgpt.com full screen, no toolbar.
- Stays signed in (cookies and page storage kept, flushed on pause).
- Attach button opens Android's file picker.
- Back goes back in the page; at the first page it leaves the app.
- Links to other sites open in the phone's browser. Stays in-app for chatgpt.com,
  *.chatgpt.com, auth.openai.com, auth0.openai.com.
- No microphone or camera permission, so the page can't use the mic at all.
- Sign in with email. Google sign-in is blocked by Google inside WebViews
  (error 403 disallowed_useragent).
- Claude icons: stay in-app for claude.ai and *.claude.ai. Sign in with the emailed
  code; Google and Apple sign-in open the phone's browser. Both Claude icons share
  cookies, so one sign-in covers both.
- Gemini icon: stays in-app for gemini.google.com only. Google's support page says it
  may stop sign-ins from browsers "embedded in a different application", so Gemini is
  used signed out (Google: "some features" without signing in, no saved history;
  Android Authority, Mar 2025: default model only, no file uploads). Changing the
  user agent to slip past Google's block was not done on purpose.

## Settings (long-press the Dusty icon, then Settings)
Switches from the rules file, on by default unless noted:
1. Hide microphone, dictation and voice buttons
2. No animations, transitions or smooth scrolling (also tells the page "reduce motion")
3. No edge fades
4. No page sounds or vibration (also silences Read Aloud while on)
5. No popups when selecting text
6. No frosted-glass blur (off by default)

Claude icons: hide voice/dictate, no animations, no edge fades, no sounds, no
selection tooltip, no blur (off).
Gemini icon: hide mic and Gemini Live, no animations, no aurora/halo/color blobs,
no shimmer, plain greeting text, no edge fades, no blur (on), no sounds, no
selection popups. Switches are stored per site (`claude.` and `gemini.` key
prefixes; ChatGPT keeps the unprefixed keys).

"Text" button: line spacing, text size (percent, uses WebView text zoom), letter
spacing (em) - shared by all icons - and a "My CSS" box per site for your own
Stylus-style CSS. Empty box = page default.

## How to build
GitHub, Actions tab, "Build Android APK", Run workflow. The APK is the
`Dusty-debug` artifact (debug-signed, installable by sideloading). The workflow
never runs on push.

## Unverified
- The three WebDuster builds all failed at the Android SDK setup step (missing "tools" package). Fixed Dec 12; not yet run.
- Not built yet with Gradle/CI (no Android SDK in Claude's workspace). The Java
  compiles against Android 14 framework classes (Robolectric android-all) as a check.
- No selector has been seen on the live ChatGPT page: Claude's browser can't open
  chatgpt.com. All come from other people's published scripts (sources and dates
  are in the rules file). Most likely to need fixes: the voice button on ChatGPT's
  newer composer, edge-fade selectors (from Sep 2025), "Ask ChatGPT" selection button
  (Jul 2025).
- "No popups when selecting text" blocks the page's selectionchange events outside
  the message box. If ChatGPT relies on that for something else, turn the switch off.
- WebDuster's four filters (suggestion cards etc.) used test IDs that were never checked;
  kept commented out at the end of the rules file.
- Claude and Gemini selectors also come from other people's scripts, none seen on
  the live pages (sources and dates in each rules file). Nothing was checked on
  Claude Duet's page specifically.
- Claude sign-in: whether the emailed code finishes the sign-in inside Dusty is unknown.
- Gemini signed out: Google may change what works without an account.

## Pick-up point
Waiting on a first build and a phone test.

## Visual Style — color selection (Dec 27, 2026)
Long-press any existing launcher icon → Settings → Visual Style. The Palette
control sets both text and chat background in one action: Site default, Black
(white text), White (black text), or Parchment (warm paper #F2E5C4 with dark
brown #382C21 text). Text color and Chat background also each support the
native RGB selector (Choose color…), exact RGB hex entry and existing presets.
The selected color previews in the picker, and changes remain drafts until
Apply in Visual Style. Reset restores site defaults only after Apply.
Existing stored values, font/size and advanced CSS are unchanged unless the
user edits them. Preferences use the existing site prefixes; Claude and Duet
share the Claude preferences. Custom styling applies only to the existing
site-specific chat selectors. Verify on Android: preview, apply, cancel,
reset, reopen/relaunch persistence, site independence, and check readability
of message surfaces in each site's light/dark modes. No artwork or navigation
behavior changed.

## Custom raster backgrounds — Dec 27, 2026
Visual Style → Background image → Choose image… opens the Android file picker
for JPG, PNG or WebP. A local, center-cropped image preview appears in the
sample; Apply commits the original selected bytes to app-private storage.
None or Reset clears the image only on Apply; Cancel preserves the saved
image. The color/font controls remain independent; choosing a palette keeps
the current image until the user explicitly chooses None or Reset. The
Parchment color fallback is now muted beige (#D8C9B5); an actual built-in aged
paper raster requires the owner's approved artwork. No replacement texture
has been generated. Users can select their own paper raster immediately.
The wallpaper is displayed natively behind the WebView, with only structural
chat backgrounds made transparent. It is not sent into page JavaScript,
uploaded, or exposed via a file URL. Import is bounded to 16 MiB / 64 MP;
display decode is sampled to at most about 2048 pixels per side. The original
selected file is not edited. Existing site scope and navigation are unchanged.
Device verification: pick image, preview, cancel, apply, reopening, reset,
invalid/large images, portrait/landscape crop, real chat-surface transparency
and readability on each service. The built-in paper raster is still pending.

## Plain White Wrapper branding — Dec 28, 2026
The app's public-facing name is Plain White Wrapper. The original package
`com.purdydesign.dusty` is retained for installed-app upgrades and settings.
Existing ChatGPT, Claude, Duet and Gemini activities retain their previous URLs
and behavior. Grok, Perplexity and DeepSeek have independent direct-site
activities, task affinities, long-press Settings and start page preferences.
Their Settings opens Start Page only; provider-specific Visual Style and CSS
rules have not been added. All seven launcher entries use the owner's hand-drawn
icons, with adaptive and legacy resources. Claude and Duet share the supplied
Claude mark. Six original artwork files in docs/artwork are byte-for-byte copies.
Check on Android after the next authorized build: every launcher opens its
intended URL; icon masking; app upgrade/prefs; long-press settings and sign-in.

### Distinct Claude Duet icon
After build 8, George supplied the orange Duet artwork and approved its use. Duet now uses its own adaptive and legacy icon, and the README displays the same icon. The six previously supplied originals are preserved alongside the new seventh original. All other launcher activities retain their prior icons and URLs.

### ChatGPT sign-in presentation guard
ChatGPT's native and injected customization waits for committed pages and
rejects known auth URLs, cross-origin/stale callbacks, visible sign-in fields
and sign-in controls; at the shared home route, it requires a chat surface.
The content guard also rechecks the live document before applying any engine
or CSS. Text zoom and wallpaper are left at their normal default on protected
pages. Two bounded retries can handle delayed chat hydration. Existing cookie
handling, external-browser policy, sign-in host allowlist and other site
rules are unchanged. The intermittent client_id_not_found_in_session report
has not established a cause. Verify fresh email sign-in, sign-out/relogin,
back/redirect behavior, signed-in root and custom start pages, settings
persistence, wallpaper and text styling, and other providers. Google may
reject embedded WebViews; do not bypass provider restrictions.


## Dec 30, 2026 — light appearance by default
- Owner reported black Gemini view and asked for white defaults on all launchers.
- Cumulative baseline: build 10, Claude keyboard/Grok/sign-in branch commit 3d3805e. Application-level light theme inherited by all seven activities; white startup background and Android Force Dark disabled on API 29+. WebView automatic algorithmic darkening disabled on API 33+. Custom Tabs request light browser UI.
- Provider-specific theme choices, custom visual colors and wallpaper, sign-in hosts/cookies, keyboard insets, launcher identity and signing are unchanged. Browser-backed pages can still honor the provider/account's own dark-mode choice; no page injection into Custom Tabs.
- Source regression checks cover the theme inheritance and light defaults. Test Gemini and all other launchers with Android dark mode on/off, with both browsing modes, then check settings, keyboard, rotation, sign-in, saved custom palettes and any genuine blank page separately. Do not conflate dark appearance with failed page loading.

## Dec 30, 2026 — Optional DeepSeek API mode
- Preview 4 base retained, new mode separate from web. See [implementation and test checklist](DEEPSEEK_API_MODE.md).

## Dec 31, 2026 - per-site fixes (branch claude/per-llm-fixes, from dot/pww-universal-api build 12)
Owner asked: "Determine how to make PWW functional. Add a branch with corrective code for each LLM to make it work right."
One commit for all sites, then one per site. Nothing built or phone tested. Web mode only; the API chat clients are unchanged.

All seven sites:
- Settings, Page tools: reload, start page, page changes off (ChatGPT, Claude, Duet, Gemini), reset this sign-in (cookies only).
- File picker takes every accepted type and several files. Saving to Downloads (Android 10+) for signed-in, blob: and data: downloads.
  https://developer.android.com/reference/android/webkit/WebChromeClient.FileChooserParams
- A lost WebView renderer shows a reload screen instead of closing the app.
- Google, Apple, Microsoft and X sign-in still need browser mode; app styles do not apply there. Not worked around on purpose.

| Site | Changed in code | Inferred, not seen | Phone test |
|---|---|---|---|
| ChatGPT | Reset also clears openai.com cookies; chat.openai.com stays in app | Stale cookies behind client_id_not_found_in_session | Email sign-in, attach, download |
| Claude | Paste the emailed sign-in link; no styles or script on sign-in pages | That app styles or script hurt sign-in; link host is claude.ai | Request link in app, copy, paste |
| Claude Duet | Claude's changes, plus return to /messages after sign-in | Where claude.ai lands after sign-in | Sign in from the Duet icon |
| Gemini | No longer hides .mic-button-container; page changes off switch | That the box held Send | Type and send, signed out. If it fails, turn page changes off and retry |
| Grok | All of spacexsi.com, grokusercontent.com, grokipedia.com stay in app | grok.com works in WebView | Email sign-in |
| Perplexity | Paste the emailed sign-in link | Link format and host | Request link in app, copy, paste |
| DeepSeek | No site-specific change | Nothing found to fix in code | Email or phone sign-in |

Signed-out Gemini has no history or uploads (sources from March 2025, may have changed):
https://www.androidauthority.com/google-gemini-login-restriction-3537530/
Grok domains: https://docs.grok.com/x-subscription/sign-in-domains
Claude login: https://support.claude.com/en/articles/13189465-log-in-to-your-claude-account
Could not read: OpenAI's login help page, chat.deepseek.com's sign-in page.
Checked here: every workflow test passes (29 new page tool checks); all Java compiles against the Android 15 framework jar with stand-ins for androidx.browser. No Gradle build.
