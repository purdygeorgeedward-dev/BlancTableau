/* Only consulted on a committed ChatGPT document. No credentials, tokens,
   authentication requests or redirects are read, rewritten, or stored. */
(function (expectedUrl) {
  try {
    // A WebView evaluation can run after a redirect. Recheck the actual document.
    var expected = new URL(expectedUrl);
    if (location.href !== expected.href ||
        location.protocol !== "https:" ||
        (location.hostname !== "chatgpt.com" && location.hostname !== "www.chatgpt.com")) return false;
    if (document.readyState === "loading" || !document.body) return false;

    function visible(el) {
      return el.getClientRects().length > 0 &&
        getComputedStyle(el).visibility !== "hidden";
    }
    // Login can be a dialog at the ordinary home URL rather than an auth URL.
    var authFields = document.querySelectorAll(
      'input[type="password"], input[type="email"], input[autocomplete="one-time-code"],' +
      'input[autocomplete="username"], input[autocomplete="current-password"],' +
      'form[action*="/auth/"], form[action*="/login"], form[action*="/signin"],' +
      '[data-testid="login-button"], [data-testid="signup-button"]');
    for (var i = 0; i < authFields.length; i++) if (visible(authFields[i])) return false;

    var controls = document.querySelectorAll('a, button, [role="button"]');
    for (var j = 0; j < controls.length; j++) {
      var item = controls[j];
      if (item.closest('[data-message-author-role], [data-testid^="conversation-turn-"]')) continue;
      var label = ((item.getAttribute('aria-label') || item.textContent || '').trim()).toLowerCase();
      if (/^(log in|login|sign in|sign up|create account|create an account|continue with google|continue with apple|continue with microsoft)$/.test(label) && visible(item)) return false;
    }
    // The root URL is shared by sign-in and chat. Wait for a real chat surface
    // rather than modifying an empty or pre-authentication landing page.
    if (location.pathname === '/' || location.pathname === '') {
      return !!document.querySelector('#prompt-textarea, [data-testid="composer-speech-button"], [data-message-author-role], [data-testid^="conversation-turn-"]');
    }
    return true;
  } catch (ignored) { return false; }
})
