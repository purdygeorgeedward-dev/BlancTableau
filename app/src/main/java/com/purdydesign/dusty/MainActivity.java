package com.purdydesign.dusty;
// package com.purdy.webduster; // WebDuster name, Dec 9, 2026
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.webkit.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.JSONArray;
import org.json.JSONObject;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;
import android.content.pm.ResolveInfo;

/*
 * Dusty: a plain WebView for chatgpt.com. The other icons (Claude Duet,
 * Claude, Gemini) are small subclasses below that change the page and rules.
 * What gets hidden or switched off lives in app/src/main/assets/dusty-rules.css.
 * Settings: long-press the Dusty icon and pick "Settings".
 */
public class MainActivity extends Activity {
 static final String HOME = "https://chatgpt.com/";

 /* Per-site parts. ClaudeDuetActivity, ClaudeActivity and GeminiActivity
    override these, so each launcher icon gets its own page, rules file and
    switches. The ChatGPT icon keeps its old settings keys (empty prefix). */
 String home() { return HOME; }
 String siteName() { return "PWW ChatGPT"; }
 String rulesAsset() { return "dusty-rules.css"; }
 String keyPrefix() { return ""; }
 String apiProviderId() { return isChatGPT() ? "openai" : null; }
 /* Pages the rules apply to. */
 String[] ruledHosts() { return new String[] { "chatgpt.com" }; }
 /* Extra pages that stay inside the app (sign-in), without rules. */
 /* chat.openai.com is ChatGPT's old address; without it an old link leaves the app. */
 // String[] signInHosts() { return new String[] { "auth.openai.com", "auth0.openai.com" }; }
 String[] signInHosts() { return new String[] { "auth.openai.com", "auth0.openai.com", "chat.openai.com" }; }
 /* Page tools (Dec 31, 2026). linkHosts: this icon's own pages. resetHosts:
    whose cookies "Reset this sign-in" clears. */
 String[] linkHosts() {
  List<String> all = new ArrayList<>(Arrays.asList(ruledHosts()));
  all.addAll(Arrays.asList(signInHosts()));
  return all.toArray(new String[0]);
 }
 /* ChatGPT keeps sign-in cookies on openai.com too, and stale ones there are a
    likely source of "client_id_not_found_in_session". */
 /* True where the site signs in by an emailed link: tapping it in mail opens the
    phone's browser, so Page tools offers to open the pasted link here instead. */
 boolean linkSignIn() { return false; }
 /* Pages left exactly as the site made them. */
 boolean skipPage(String url) { return false; }
 /* Called for every address change, including ones the page makes without loading. */
 void onPageChanged(String url) { if (!isChatGPT()) filter(); }
 String[] resetHosts() { return new String[] { "chatgpt.com", "auth.openai.com", "auth0.openai.com", "openai.com" }; }
 static boolean hostIn(String h, String[] list) { if (h == null) return false; for (String d : list) if (h.equals(d) || h.endsWith("." + d)) return true; return false; }
 static final String ACTION_SETTINGS = "com.purdydesign.dusty.SETTINGS";

 WebView web; ValueCallback<Uri[]> upload;
 ImageView wallpaper;
 private android.graphics.Bitmap backgroundBitmap;
 private ValueCallback<Uri> backgroundPicker;
 // boolean clean; // WebDuster "Clean: ON/OFF" switch, replaced by per-rule switches in Settings

 // WebDuster filters, Dec 9, 2026. Now commented-out blocks at the end of dusty-rules.css.
 // final String[] filterNames={"Suggestion cards","Suggested prompts","Upgrade buttons","Composer suggestions"};
 // final String[] filterIds={"suggestion-card","suggested-prompts","upgrade-button","composer-suggestions"};

 // ---- Rules file -----------------------------------------------------------
 static class Rule { String id, name; boolean defaultOn; String[] flags = new String[0]; String body; List<String> hideTexts = new ArrayList<>(); }
 static final Pattern TOGGLE = Pattern.compile(
  "/\\*\\s*@toggle\\s+([A-Za-z0-9-]+)\\s*\\|\\s*([^|*]*?)\\s*\\|\\s*(on|off)\\s*(?:\\|\\s*js=([A-Za-z0-9,-]+)\\s*)?\\*/(.*?)/\\*\\s*@end\\s*\\*/",
  Pattern.DOTALL);
 static final Pattern HIDE_TEXT = Pattern.compile("/\\*\\s*@hide-button-text\\s+(.+?)\\s*\\*/");

 String rulesFile = "", engine = "";
 String chatAuthGuard = "";
 private boolean chatNavigationPending = true, chatStyleAllowed = false;
 private long chatNavigationEpoch = 0;
 private boolean isChatGPT() { return keyPrefix().isEmpty(); }
 List<Rule> rules = new ArrayList<>();
 List<String> alwaysOn = new ArrayList<>();

 String asset(String name) {
  try (InputStream in = getAssets().open(name)) {
   ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
   while ((n = in.read(b)) > 0) out.write(b, 0, n);
   return out.toString("UTF-8");
  } catch (IOException e) { return ""; }
 }

 void loadRules() {
  // rulesFile = asset("dusty-rules.css"); (one site only, Dec 12, 2026)
  rulesFile = asset(rulesAsset()); engine = asset("dusty-engine.js");
  if (isChatGPT()) chatAuthGuard = asset("dusty-chat-auth-guard.js");
  rules.clear(); alwaysOn.clear();
  Matcher m = TOGGLE.matcher(rulesFile); int last = 0;
  while (m.find()) {
   alwaysOn.add(rulesFile.substring(last, m.start())); last = m.end();
   Rule r = new Rule(); r.id = m.group(1); r.name = m.group(2).trim(); r.defaultOn = "on".equals(m.group(3));
   if (m.group(4) != null) r.flags = m.group(4).split(",");
   r.body = m.group(5);
   Matcher t = HIDE_TEXT.matcher(r.body); while (t.find()) r.hideTexts.add(t.group(1));
   rules.add(r);
  }
  alwaysOn.add(rulesFile.substring(last));
 }

 SharedPreferences prefs() { return getSharedPreferences("dusty", 0); }
 /* "Page changes off": no style sheet, script, wallpaper or text size from this app.
    It shows whether a page problem is caused by the app or by the site. */
 private boolean plainPage() { return !rulesAsset().isEmpty() && prefs().getBoolean(keyPrefix() + "plain_page", false); }

 // ---- Page tools: the app has no address bar, so a stuck page needs these ----
 void pageTools() {
  if (web == null) return;
  List<String> names = new ArrayList<>();
  List<Runnable> actions = new ArrayList<>();
  names.add("Reload this page"); actions.add(() -> web.reload());
  names.add("Go to the start page"); actions.add(this::openStartPage);
  if (linkSignIn()) { names.add("Paste a sign-in link"); actions.add(this::pasteSignInLink); }
  if (!rulesAsset().isEmpty()) {
   final boolean plain = plainPage();
   names.add(plain ? "Turn app page changes on" : "Turn app page changes off");
   actions.add(() -> {
    prefs().edit().putBoolean(keyPrefix() + "plain_page", !plain).apply();
    web.reload();
   });
  }
  names.add("Reset this sign-in"); actions.add(this::confirmResetSignIn);
  new AlertDialog.Builder(this).setTitle(siteName() + " page tools")
   .setItems(names.toArray(new String[0]), (d, i) -> { if (web != null) actions.get(i).run(); })
   .setNegativeButton("Cancel", null).show();
 }
 private void pasteSignInLink() {
  LinearLayout box = new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  int pad = (int) (20 * getResources().getDisplayMetrics().density);
  box.setPadding(pad, pad / 2, pad, 0);
  TextView how = new TextView(this);
  how.setText("Ask the site for the sign-in email here in the app. In your mail, press and hold the link and copy it. Don't tap it first. Then paste it below.");
  how.setTextSize(18); box.addView(how);
  EditText input = new EditText(this);
  input.setHint("https://"); input.setSingleLine(true); input.setTextSize(18);
  input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
  box.addView(input);
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Sign-in link").setView(box)
   .setNegativeButton("Cancel", null).setNeutralButton("Paste", null).setPositiveButton("Open", null).show();
  dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
   ClipData clip = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
   if (clip != null && clip.getItemCount() > 0) input.setText(clip.getItemAt(0).coerceToText(this));
  });
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String link = PageTools.extractLink(input.getText().toString());
   if (!PageTools.onHosts(link, linkHosts())) {
    input.setError("That isn't a " + linkHosts()[0] + " link");
    return;
   }
   dialog.dismiss();
   if (web != null) web.loadUrl(link);
  });
 }
 private void confirmResetSignIn() {
  new AlertDialog.Builder(this).setTitle("Reset this sign-in?")
   .setMessage("This clears this site's cookies inside the app, so you have to sign in again. The Claude and Claude Duet icons share one sign-in.")
   .setNegativeButton("Cancel", null)
   .setPositiveButton("Reset", (d, w) -> resetSignIn()).show();
 }
 private void resetSignIn() {
  CookieManager cookies = CookieManager.getInstance();
  for (String host : resetHosts()) {
   int dot = host.lastIndexOf('.', host.lastIndexOf('.') - 1);
   String base = dot < 0 ? host : host.substring(dot + 1);
   for (String h : new String[] { host, "www." + host }) {
    String url = "https://" + h + "/";
    String all = cookies.getCookie(url);
    if (all == null) continue;
    for (String pair : all.split(";")) {
     String name = pair.split("=", 2)[0].trim();
     if (name.isEmpty()) continue;
     String dead = name + "=; Max-Age=0; Path=/; Secure";
     cookies.setCookie(url, dead);
     if (!name.startsWith("__Host-")) {
      cookies.setCookie(url, dead + "; Domain=" + host);
      cookies.setCookie(url, dead + "; Domain=" + base);
     }
    }
   }
  }
  cookies.flush();
  if (web != null) openStartPage();
 }
 // boolean isOn(Rule r) { return prefs().getBoolean("rule." + r.id, r.defaultOn); } (one site only, Dec 12, 2026)
 boolean isOn(Rule r) { return prefs().getBoolean(keyPrefix() + "rule." + r.id, r.defaultOn); }

 private String activeStartPage = "";
 private boolean browserBackedSession = false, launchAfterModeChange = false;
 private String browserModeKey() { return BrowserMode.preferenceKey(getClass().getSimpleName()); }
 private boolean browserBackedPreferred() { return BrowserMode.isBrowserBacked(prefs().getString(browserModeKey(), "")); }
 private String browserLaunchUrl() { return BrowserMode.launchUrl(home(), savedStartPage()); }

 // Keep signin and subsequent browsing in the same actual browser session.
 // Never copy cookies, credentials or OAuth callbacks into the WebView.
 private void openBrowserSite() {
  String url = browserLaunchUrl();
  if (url == null) {
   Toast.makeText(this, "Invalid start page", Toast.LENGTH_SHORT).show();
   return;
  }
  Intent browserQuery = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid/"))
   .addCategory(Intent.CATEGORY_BROWSABLE);
  List<String> candidates = new ArrayList<>();
  // Flag 0 can list only the default browser; MATCH_ALL lists every browser (Dec 30, 2026).
  // for (ResolveInfo h : getPackageManager().queryIntentActivities(browserQuery, 0)) {
  for (ResolveInfo h : getPackageManager().queryIntentActivities(browserQuery, android.content.pm.PackageManager.MATCH_ALL)) {
   if (h.activityInfo != null && !candidates.contains(h.activityInfo.packageName)) candidates.add(h.activityInfo.packageName);
  }
  String provider = CustomTabsClient.getPackageName(this, candidates);
  if (provider == null || !candidates.contains(provider)) {
   Toast.makeText(this, "No compatible browser available. Change Browsing Mode in Settings.", Toast.LENGTH_LONG).show();
   return;
  }
  try {
   CustomTabsIntent tab = new CustomTabsIntent.Builder().setShowTitle(false)
     .setColorScheme(CustomTabsIntent.COLOR_SCHEME_LIGHT).build();
   tab.intent.setPackage(provider);
   tab.launchUrl(this, Uri.parse(url));
  } catch (ActivityNotFoundException | SecurityException e) {
   Toast.makeText(this, "Browser couldn't open the site. Try again or change Browsing Mode.", Toast.LENGTH_LONG).show();
  }
 }
 // Google, Apple, Microsoft and X sign-in cannot finish in the WebView. Sending
 // that one page to the browser never signed the app in, so offer to run this
 // icon's whole site in the browser instead (Dec 30, 2026).
 private boolean offeringBrowserMode = false;
 private void offerBrowserMode() {
  if (offeringBrowserMode || isFinishing()) return;
  offeringBrowserMode = true;
  new AlertDialog.Builder(this).setTitle("Sign-in needs your browser")
   .setMessage("This sign-in can't finish inside the app. Browser mode opens this icon's whole site in your browser, and you sign in there. The app's styles and hidden buttons don't apply in browser mode. You can switch back in Settings.")
   .setPositiveButton("Use browser mode", (d, w) -> {
    prefs().edit().putString(browserModeKey(), BrowserMode.valueFor(true)).apply();
    setIntent(new Intent(Intent.ACTION_MAIN).setClass(this, getClass()));
    launchAfterModeChange = true;
    recreate();
   })
   .setNegativeButton("Not now", null)
   .setOnDismissListener(d -> offeringBrowserMode = false)
   .show();
 }
 // Only visible when the user closes a browser tab or opens Settings deliberately.
 private void showBrowserLanding() {
  LinearLayout box = new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setGravity(Gravity.CENTER);
  int pad = (int) (20 * getResources().getDisplayMetrics().density);
  box.setPadding(pad, pad, pad, pad);
  TextView name = new TextView(this); name.setText(siteName()); name.setTextSize(20);
  Button open = new Button(this); open.setText("Open site"); open.setOnClickListener(v -> {
   if (browserBackedPreferred()) openBrowserSite();
   else { setIntent(new Intent(Intent.ACTION_MAIN).setClass(this, getClass())); launchAfterModeChange = true; recreate(); }
  });
  Button settingsButton = new Button(this); settingsButton.setText("Settings"); settingsButton.setOnClickListener(v -> settings());
  box.addView(name); box.addView(open); box.addView(settingsButton); setContentView(box);
 }
 void editBrowserMode() {
  String[] names = {"Customizable WebView", "Browser-backed sign-in"};
  final int[] choice = {browserBackedPreferred() ? 1 : 0};
  new AlertDialog.Builder(this).setTitle("Browsing Mode")
   .setSingleChoiceItems(names, choice[0], (d, index) -> choice[0] = index)
   .setNegativeButton("Cancel", null)
   .setPositiveButton("Save", (d, w) -> {
    prefs().edit().putString(browserModeKey(), BrowserMode.valueFor(choice[0] == 1)).apply();
    Toast.makeText(this, "Browsing mode saved for next launch", Toast.LENGTH_SHORT).show();
   })
   .setNeutralButton("About modes", (d, w) -> new AlertDialog.Builder(this)
    .setTitle("Browsing Modes")
    .setMessage("WebView keeps your custom styles and its own sign-in. Browser-backed mode uses your browser for both sign-in and chat, so its normal login works where supported. PWW visual styles do not apply inside the browser. Both sessions stay separate; neither is cleared.")
    .setPositiveButton("OK", null).show()).show();
 }
 private String startPageKey() { return "start_page." + getClass().getSimpleName(); }
 private String savedStartPage() {
  String validated = StartPage.validate(prefs().getString(startPageKey(), ""));
  return validated == null ? "" : validated;
 }
 void openStartPage() {
  if (web == null) { recreate(); return; }
  activeStartPage = savedStartPage();
  web.loadUrl(activeStartPage.isEmpty() ? home() : activeStartPage);
 }
 void editStartPage() {
  LinearLayout box = new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  int margin = (int) (20 * getResources().getDisplayMetrics().density);
  box.setPadding(margin, 0, margin, 0);
  EditText input = field(box, "URL", startPageKey(), home(),
   android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
  input.setSingleLine(true);
  Button presets = new Button(this);
  presets.setText("Presets");
  box.addView(presets, new LinearLayout.LayoutParams(-2, -2));
  presets.setOnClickListener(v -> {
   StartPagePresets.Page[] pages = StartPagePresets.forPrefix(keyPrefix());
   String[] labels = new String[pages.length];
   for (int i = 0; i < pages.length; i++) labels[i] = pages[i].label;
   new AlertDialog.Builder(this).setTitle("Start Page Presets")
    .setItems(labels, (d, index) -> {
     input.setError(null);
     input.setText(pages[index].url);
     input.setSelection(input.length());
    }).setNegativeButton("Cancel", null).show();
  });
  AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Start Page").setView(box)
   .setNegativeButton("Cancel", null).setNeutralButton("Use Default", (d, w) -> {
    prefs().edit().remove(startPageKey()).apply();
    Toast.makeText(this, "Default restored for next launch", Toast.LENGTH_SHORT).show();
   }).setPositiveButton("Save", null).show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
   String validated = StartPage.validate(input.getText().toString());
   if (validated == null) {
    input.setError("Enter a full https:// address");
    return;
   }
   if (validated.isEmpty()) prefs().edit().remove(startPageKey()).apply();
   else prefs().edit().putString(startPageKey(), validated).apply();
   dialog.dismiss();
   Toast.makeText(this, "Start page saved for next launch", Toast.LENGTH_SHORT).show();
  });
 }

 void settings(){
  String[] names = new String[rules.size()]; boolean[] selected = new boolean[rules.size()];
  for (int i = 0; i < rules.size(); i++) { names[i] = rules.get(i).name; selected[i] = isOn(rules.get(i)); }
  // new AlertDialog.Builder(this).setTitle("Dusty settings") (one site only, Dec 12, 2026)
  Button startPage = new Button(this);
  startPage.setText("Start Page");
  LinearLayout startPageRow = new LinearLayout(this);
  startPageRow.addView(startPage, new LinearLayout.LayoutParams(0, -2, 1));
  Button browserMode = new Button(this);
  browserMode.setText("Browsing Mode");
  startPageRow.addView(browserMode, new LinearLayout.LayoutParams(0, -2, 1));
  Button apiMode = new Button(this);
  String providerId=apiProviderId();
  boolean hasApi = ApiProviders.find(providerId)!=null;
  apiMode.setText("API Chat");
  if(hasApi) startPageRow.addView(apiMode,new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout top = new LinearLayout(this);
  top.setOrientation(LinearLayout.VERTICAL);
  top.addView(startPageRow);
  Button tools = new Button(this);
  tools.setText("Page tools");
  if (web != null) top.addView(tools, new LinearLayout.LayoutParams(-1, -2));
  // .setView(startPageRow) (one row only, before Page tools, Dec 31, 2026)
  AlertDialog settingsDialog = new AlertDialog.Builder(this).setTitle(siteName() + " settings")
   .setView(top)
   .setMultiChoiceItems(names, selected, (d, i, checked) -> selected[i] = checked)
   .setNegativeButton("Cancel", null)
   .setPositiveButton("Apply", (d, w) -> {
    SharedPreferences.Editor e = prefs().edit();
    // for (int i = 0; i < rules.size(); i++) e.putBoolean("rule." + rules.get(i).id, selected[i]); (one site only, Dec 12, 2026)
    for (int i = 0; i < rules.size(); i++) e.putBoolean(keyPrefix() + "rule." + rules.get(i).id, selected[i]);
    e.apply(); filter();
   })
   .setNeutralButton("Visual Style", (d, w) -> new VisualStyleDialog(this).show()).show();
  startPage.setOnClickListener(v -> { settingsDialog.dismiss(); editStartPage(); });
  browserMode.setOnClickListener(v -> { settingsDialog.dismiss(); editBrowserMode(); });
  if(hasApi) apiMode.setOnClickListener(v -> { settingsDialog.dismiss(); ApiChatActivity.open(this,providerId); });
  tools.setOnClickListener(v -> { settingsDialog.dismiss(); pageTools(); });
 }

 // ---- Text settings (line spacing, size, letter spacing, your own CSS) ----
 // Empty box = leave the page's own value. Applied on top of the rules file.
 static final String TEXT_TARGETS = "p, li, blockquote, td, th, dd, dt, .markdown, .whitespace-pre-wrap, #prompt-textarea, [contenteditable=\"true\"]";
 String typographyCss() {
  String prefix = keyPrefix();
  StringBuilder c = new StringBuilder(VisualStyle.css(prefix,
   prefs().getString(prefix + "visual.font", ""),
   prefs().getString(prefix + "visual.text", ""),
   prefs().getString(prefix + "visual.background", ""), backgroundBitmap != null));
  String lh = prefs().getString("text.lineHeight", "").trim();
  String ls = prefs().getString("text.letterSpacing", "").trim();
  if (!lh.isEmpty() || !ls.isEmpty()) {
   c.append("\n/* Dusty text settings */\n").append(TEXT_TARGETS).append(" {");
   if (!lh.isEmpty()) c.append(" line-height: ").append(lh).append(" !important;");
   if (!ls.isEmpty()) c.append(" letter-spacing: ").append(ls).append("em !important;");
   c.append(" }\n");
  }
  // String mine = prefs().getString("text.myCss", ""); (one site only, Dec 12, 2026)
  String mine = prefs().getString(keyPrefix() + "text.myCss", "");
  if (!mine.trim().isEmpty()) c.append("\n/* My CSS (from Dusty settings) */\n").append(mine).append("\n");
  return c.toString();
 }
 int visualTextZoom() {
  return VisualStyle.zoom(prefs().getString(keyPrefix() + "visual.size",
   prefs().getString("text.size", "100")));
 }
 void chooseBackgroundImage(ValueCallback<Uri> callback) {
  if (backgroundPicker != null) backgroundPicker.onReceiveValue(null);
  backgroundPicker = callback;
  Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
  pick.setType("image/*");
  pick.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/jpeg","image/png","image/webp"});
  try { startActivityForResult(pick,8); }
  catch (ActivityNotFoundException e) {
   backgroundPicker = null;
   callback.onReceiveValue(null);
   Toast.makeText(this,"No image picker available",Toast.LENGTH_SHORT).show();
  }
 }
 void reloadBackgroundImage() {
  backgroundBitmap = BackgroundImage.decode(BackgroundImage.current(this,keyPrefix()));
  if (wallpaper != null) wallpaper.setImageBitmap(backgroundBitmap);
  showBackgroundForPage(web == null ? null : web.getUrl());
 }
 private void showBackgroundForPage(String url) {
  boolean visible = backgroundBitmap != null && ruled(url) && !plainPage() && !skipPage(url) &&
   (!isChatGPT() || (chatStyleAllowed && !chatNavigationPending && ChatAuthGuard.mayCustomize(url)));
  if (wallpaper != null) wallpaper.setVisibility(visible ? View.VISIBLE : View.GONE);
  if (web != null) web.setBackgroundColor(visible ? android.graphics.Color.TRANSPARENT : android.graphics.Color.WHITE);
 }
 void applyTextZoom() {
  if (web != null) web.getSettings().setTextZoom(plainPage() || (isChatGPT() &&
   (!chatStyleAllowed || chatNavigationPending || !ChatAuthGuard.mayCustomize(web.getUrl()))) ? 100 : visualTextZoom());
 }
 EditText field(LinearLayout box, String label, String key, String hint, int inputType) {
  TextView t = new TextView(this); t.setText(label); t.setTextSize(18); box.addView(t);
  EditText e = new EditText(this); e.setText(prefs().getString(key, "")); e.setHint(hint); e.setInputType(inputType); e.setTextSize(18); box.addView(e);
  return e;
 }
 void advancedTextSettings() {
  LinearLayout box = new LinearLayout(this); box.setOrientation(1); int pad = (int) (20 * getResources().getDisplayMetrics().density); box.setPadding(pad, pad / 2, pad, 0);
  int num = android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED;
  EditText lh = field(box, "Line spacing (e.g. 1.8)", "text.lineHeight", "page default", num);
  EditText ls = field(box, "Letter spacing, em (e.g. 0.02)", "text.letterSpacing", "page default", num);
  // My CSS is kept per site, since each site needs its own selectors. Line spacing, size and letter spacing are shared by all Dusty icons.
  EditText mine = field(box, "My CSS for this site (like Stylus)", keyPrefix() + "text.myCss", "e.g. .markdown { max-width: 100% !important; }", android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  mine.setMinLines(4); mine.setGravity(Gravity.TOP); mine.setTypeface(android.graphics.Typeface.MONOSPACE);
  ScrollView scroll = new ScrollView(this); scroll.addView(box);
  new AlertDialog.Builder(this).setTitle("Advanced").setView(scroll)
   .setNegativeButton("Cancel", null)
   .setPositiveButton("Apply", (d, w) -> {
    prefs().edit().putString("text.lineHeight", lh.getText().toString())
     .putString("text.letterSpacing", ls.getText().toString()).putString(keyPrefix() + "text.myCss", mine.getText().toString()).apply();
    applyTextZoom(); filter();
   }).show();
 }
 // WebDuster settings dialog, Dec 9, 2026:
 // void settings(){
 // boolean[] selected=new boolean[filterIds.length];
 // for(int i=0;i<selected.length;i++)selected[i]=getPreferences(0).getBoolean(filterIds[i],true);
 // new AlertDialog.Builder(this).setTitle("Filtering options").setMultiChoiceItems(filterNames,selected,(d,i,checked)->selected[i]=checked).setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,w)->{SharedPreferences.Editor e=getPreferences(0).edit();for(int i=0;i<selected.length;i++)e.putBoolean(filterIds[i],selected[i]);e.apply();filter();}).show();
 // }

 // ChatGPT-only versions (Dec 12, 2026):
 // boolean trusted(Uri u) { String h=u.getHost(); return "https".equals(u.getScheme()) && h!=null && (h.equals("chatgpt.com") || h.endsWith(".chatgpt.com") || h.equals("auth.openai.com") || h.equals("auth0.openai.com")); }
 // boolean ruled(String url) { if (url == null) return false; String h = Uri.parse(url).getHost(); return h != null && (h.equals("chatgpt.com") || h.endsWith(".chatgpt.com")); }
 boolean trusted(Uri u) { String h = u.getHost(); return "https".equals(u.getScheme()) && (hostIn(h, ruledHosts()) || hostIn(h, signInHosts())); }
 boolean ruled(String url) { if (url == null) return false; return hostIn(Uri.parse(url).getHost(), ruledHosts()); }

 void filter() {
  if (web == null) return;
  String url = web.getUrl();
  if (plainPage() || skipPage(url)) { chatStyleAllowed = false; showBackgroundForPage(url); applyTextZoom(); return; }
  if (isChatGPT() && (chatNavigationPending || !ChatAuthGuard.mayCustomize(url) || chatAuthGuard.isEmpty())) {
   chatStyleAllowed = false; showBackgroundForPage(url); applyTextZoom(); return;
  }
  showBackgroundForPage(url);
  if (!ruled(url)) return;
  StringBuilder css = new StringBuilder(); JSONArray flags = new JSONArray(); JSONArray texts = new JSONArray();
  for (String s : alwaysOn) css.append(s);
  for (Rule r : rules) if (isOn(r)) {
   css.append(r.body);
   for (String f : r.flags) flags.put(f.trim());
   for (String t : r.hideTexts) texts.put(t);
  }
  css.append(typographyCss());
  String customization = "window.__dustyCss=" + JSONObject.quote(css.toString()) + ";window.__dustyFlags=" + flags + ";window.__dustyHideTexts=" + texts + ";" + engine;
  if (!isChatGPT()) { web.evaluateJavascript(customization, null); return; }
  // Evaluate the guard and customization atomically in the same document.
  // A stale callback or auth page never receives the customization script.
  String guarded = "(function(){if(!(" + chatAuthGuard + ")(" + JSONObject.quote(url)
   + "))return false;\n" + customization + "\nreturn true;})()";
  final long epoch = chatNavigationEpoch;
  web.evaluateJavascript(guarded, result -> {
   if (web == null || epoch != chatNavigationEpoch || chatNavigationPending || !url.equals(web.getUrl())) return;
   chatStyleAllowed = "true".equals(result);
   showBackgroundForPage(url);
   applyTextZoom();
  });
 }
 // ChatGPT may hydrate its composer after WebView's commit/finish callbacks.
 // A bounded retry still runs the same native + document guard, never a login request.
 private void retryChatStyle(String url) {
  if (!isChatGPT() || !ChatAuthGuard.mayCustomize(url)) return;
  final long epoch = chatNavigationEpoch;
  for (long delay : new long[]{350, 1200}) web.postDelayed(() -> {
   if (epoch == chatNavigationEpoch && !chatNavigationPending && !chatStyleAllowed && url.equals(web.getUrl())) filter();
  }, delay);
 }
 // WebDuster filter(), Dec 9, 2026:
 // void filter() {
 // if(web.getUrl()==null || !"chatgpt.com".equals(Uri.parse(web.getUrl()).getHost())) return;
 // StringBuilder css=new StringBuilder();
 // if(clean)for(String id:filterIds)if(getPreferences(0).getBoolean(id,true))css.append("[data-testid='").append(id).append("']{display:none!important}");
 // web.evaluateJavascript("(function(){let s=document.getElementById('webduster-style');if(s)s.remove();if(!document.head)return;s=document.createElement('style');s.id='webduster-style';s.textContent="+org.json.JSONObject.quote(css.toString())+";document.head.appendChild(s);})()",null);
 // }

 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  // clean=getPreferences(0).getBoolean("clean",true);
  loadRules();
  browserBackedSession = browserBackedPreferred();
  if (browserBackedSession) {
   showBrowserLanding();
   if (ACTION_SETTINGS.equals(getIntent().getAction())) settings();
   else if (BrowserMode.shouldAutoOpen(state != null,
       state != null && state.getBoolean("launchAfterModeChange", false),
       Intent.ACTION_MAIN.equals(getIntent().getAction()))) openBrowserSite();
   return;
  }
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);
  // Passed the handled insets on to the WebView, so the keyboard was counted twice (Dec 30, 2026):
  // root.setOnApplyWindowInsetsListener((v,i)->{if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());v.setPadding(b.left,b.top,b.right,b.bottom);}else{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());}return i;});
  // The padding below makes room for the system bars and keyboard. The WebView
  // (WebView 139 and newer shrinks the page for any keyboard inset it receives)
  // gets those insets as zero. Zeroed, not consumed, so it still hears changes.
  root.setOnApplyWindowInsetsListener((v,i)->{
   if(android.os.Build.VERSION.SDK_INT>=30){
    android.graphics.Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime());
    v.setPadding(b.left,b.top,b.right,b.bottom);
    return new WindowInsets.Builder(i)
     .setInsets(WindowInsets.Type.systemBars(),android.graphics.Insets.NONE)
     .setInsets(WindowInsets.Type.ime(),android.graphics.Insets.NONE)
     .build();
   }
   v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());
   return i.replaceSystemWindowInsets(i.getSystemWindowInsetLeft(),0,i.getSystemWindowInsetRight(),0);
  });
  // WebDuster button bar (Home, Reload, Clean, Settings), Dec 9, 2026. Removed to keep Dusty plain;
  // Settings is now on the app icon's long-press menu.
  // LinearLayout bar=new LinearLayout(this);
  // Button home=new Button(this);home.setText("Home");home.setOnClickListener(v->web.loadUrl("https://chatgpt.com/"));bar.addView(home);
  // Button reload=new Button(this);reload.setText("Reload");reload.setOnClickListener(v->web.reload());bar.addView(reload);
  // Button toggle=new Button(this);toggle.setText(clean?"Clean: ON":"Clean: OFF");toggle.setOnClickListener(v->{clean=!clean;getPreferences(0).edit().putBoolean("clean",clean).apply();toggle.setText(clean?"Clean: ON":"Clean: OFF");filter();});bar.addView(toggle);
  // Button settingsButton=new Button(this);settingsButton.setText("Settings");settingsButton.setOnClickListener(v->settings());bar.addView(settingsButton,new LinearLayout.LayoutParams(0,-2,1));
  // root.addView(bar);
  FrameLayout content = new FrameLayout(this);
  wallpaper = new ImageView(this);
  wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
  wallpaper.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  wallpaper.setVisibility(View.GONE);
  content.addView(wallpaper,new FrameLayout.LayoutParams(-1,-1));
  web=new WebView(this);
  content.addView(web,new FrameLayout.LayoutParams(-1,-1));
  root.addView(content,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
  reloadBackgroundImage();
  WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  // The shared light Activity theme gives every WebView a light color-scheme preference.
  // Disable optional automatic darkening; do not override a provider's explicit theme or saved CSS.
  if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);
  s.setMediaPlaybackRequiresUserGesture(true);
  applyTextZoom();
  CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(web,true);
  web.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(!r.isForMainFrame())return false;Uri u=r.getUrl();if(trusted(u) || StartPage.sameOrigin(activeStartPage, u.toString()))return false;if("https".equals(u.getScheme()) && BrowserMode.isOutsideSignIn(u.getHost(),u.getPath())){offerBrowserMode();return true;}if("https".equals(u.getScheme()))try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){Toast.makeText(getApplicationContext(),"No browser available",0).show();}return true;}
   // For ChatGPT, wait until the committed document is available. During sign-in
   // redirects a WebView's getUrl() can still describe the previous page.
   @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){
    if (isChatGPT()) { chatNavigationEpoch++; chatNavigationPending = true; chatStyleAllowed = false; applyTextZoom(); showBackgroundForPage(url); }
    else { showBackgroundForPage(url);filter(); }
   }
   @Override public void onPageCommitVisible(WebView v,String url){
    if (isChatGPT()) { if (v != web || url == null || !url.equals(v.getUrl())) return; chatNavigationPending = false; }
    filter();
   }
   @Override public void onPageFinished(WebView v,String url){
    if (!isChatGPT() || (v == web && url != null && url.equals(v.getUrl()))) {
     if (isChatGPT()) chatNavigationPending = false;
     filter();
     retryChatStyle(url);
    }
    CookieManager.getInstance().flush();
   }
   @Override public void doUpdateVisitedHistory(WebView v,String url,boolean isReload){
    if (v == web) onPageChanged(url);
   }
   // A heavy chat page can lose WebView's renderer. Unhandled, that closes the
   // whole app: https://developer.android.com/develop/ui/views/layout/webapps/handle-termination
   @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail){
    if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    v.destroy();
    if (v == web) { web = null; wallpaper = null; upload = null; chatNavigationEpoch++; showStopped(); }
    return true;
   }
  });
  web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){if(upload!=null)upload.onReceiveValue(null);upload=cb;/* was p.createIntent() */try{startActivityForResult(pickFiles(p),7);return true;}catch(Exception e){upload.onReceiveValue(null);upload=null;return false;}}});
  web.setDownloadListener((url,ua,cd,mime,len)->{if(FileSaver.supported()){if(web!=null)FileSaver.save(this,web,url,ua,cd,mime);return;}Uri u=Uri.parse(url);if(!"https".equals(u.getScheme())){Toast.makeText(this,"This download type is not supported",0).show();return;}try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){Toast.makeText(this,"No browser available",0).show();}});
  // if(state==null || web.restoreState(state)==null)web.loadUrl(HOME); (one site only, Dec 12, 2026)
  activeStartPage = savedStartPage();
  if (state == null || !activeStartPage.equals(state.getString("activeStartPage", ""))
      || web.restoreState(state) == null) openStartPage();
  if(ACTION_SETTINGS.equals(getIntent().getAction()))settings();
 }
 private Intent pickFiles(WebChromeClient.FileChooserParams p) {
  Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
  pick.setType("*/*");
  String[] types = PageTools.mimeTypes(p.getAcceptTypes(), e -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(e));
  if (types != null) pick.putExtra(Intent.EXTRA_MIME_TYPES, types);
  if (p.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
  return pick;
 }
 private static Uri[] pickedFiles(int result, Intent data) {
  if (result != RESULT_OK || data == null) return null;
  ClipData many = data.getClipData();
  if (many != null && many.getItemCount() > 0) {
   Uri[] out = new Uri[many.getItemCount()];
   for (int i = 0; i < out.length; i++) out[i] = many.getItemAt(i).getUri();
   return out;
  }
  return data.getData() == null ? null : new Uri[] { data.getData() };
 }
 private void showStopped() {
  LinearLayout box = new LinearLayout(this);
  box.setOrientation(LinearLayout.VERTICAL);
  box.setGravity(Gravity.CENTER);
  int pad = (int) (20 * getResources().getDisplayMetrics().density);
  box.setPadding(pad, pad, pad, pad);
  TextView why = new TextView(this); why.setText("The page stopped. Nothing else was closed."); why.setTextSize(22);
  why.setGravity(Gravity.CENTER);
  Button again = new Button(this); again.setText("Load it again"); again.setTextSize(20);
  again.setOnClickListener(v -> recreate());
  box.addView(why); box.addView(again); setContentView(box);
 }
 @Override protected void onNewIntent(Intent intent) {
  super.onNewIntent(intent); setIntent(intent);
  if (ACTION_SETTINGS.equals(intent.getAction())) settings();
  else if (Intent.ACTION_MAIN.equals(intent.getAction())) {
   if (browserBackedSession != browserBackedPreferred()) {
    launchAfterModeChange = true;
    recreate();
   } else if (browserBackedSession) openBrowserSite();
   else if (!activeStartPage.equals(savedStartPage())) openStartPage();
  }
 }
 @Override protected void onActivityResult(int req,int res,Intent data){
  super.onActivityResult(req,res,data);
  // upload.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res,data)) kept one file only (Dec 31, 2026).
  if(req==7 && upload!=null){upload.onReceiveValue(pickedFiles(res,data));upload=null;}
  if(req==8 && backgroundPicker!=null){
   ValueCallback<Uri> callback=backgroundPicker; backgroundPicker=null;
   callback.onReceiveValue(res==RESULT_OK && data!=null ? data.getData() : null);
  }
 }
 @Override protected void onResume(){super.onResume();if(web!=null){reloadBackgroundImage();filter();}}
 @Override protected void onPause(){super.onPause();if(web!=null)CookieManager.getInstance().flush();}
 @Override protected void onSaveInstanceState(Bundle b){
  b.putString("activeStartPage", activeStartPage);
  b.putBoolean("launchAfterModeChange", launchAfterModeChange);
  if(web!=null)web.saveState(b);
  super.onSaveInstanceState(b);
 }
 @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
}
