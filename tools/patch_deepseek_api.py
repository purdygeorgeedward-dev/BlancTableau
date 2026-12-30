"""Minimal adaptation of the pinned upstream DeepSeek demo; no artwork changes."""
from pathlib import Path
import sys
root = Path(sys.argv[1])
def replace(path, old, new):
    p = root / path
    s = p.read_text()
    if s.count(old) != 1:
        raise RuntimeError(f"Upstream anchor drift: {path}: {old[:90]!r}")
    p.write_text(s.replace(old, new))

# This client is hosted only inside the app. The bridge is unavailable in ordinary web mode.
# Store the key in Android Keystore rather than the upstream demo's localStorage.
replace('src/services/settings.ts', "apiKey: read(KEYS.apiKey),", "apiKey: window.PwwNative.readApiKey(),")
replace('src/services/settings.ts', "  write(KEYS.apiKey, apiKey)", """  if (!window.PwwNative.writeApiKey(apiKey)) throw new Error('Could not save the key securely on this device')""")
replace('src/services/settings.ts', "return saved === 'light' || saved === 'dark' ? saved : 'system'", "return saved === 'light' || saved === 'dark' || saved === 'system' ? saved : 'light'")
# Prevent credentials from being forwarded on redirects. The real API endpoint uses HTTPS directly.
replace('src/services/api/client.ts', 'response = await fetch(url, init)', "response = await fetch(url, { ...init, redirect: 'error', credentials: 'omit', referrerPolicy: 'no-referrer' })")
# Keep the existing upstream export archive format. Android's SAF lets the user pick the destination.
replace('src/components/settings/SettingsDialog.tsx', """      const url = URL.createObjectURL(blob)
      const link = document.createElement('a')
      link.href = url
      link.download = name
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 10_000)""", """      void name
      if (!window.PwwNative.beginExport()) throw new Error('Unable to start history export')
      try {
        for (let offset = 0; offset < blob.size; offset += 48 * 1024) {
          const bytes = new Uint8Array(await blob.slice(offset, offset + 48 * 1024).arrayBuffer())
          let raw = ''
          for (const byte of bytes) raw += String.fromCharCode(byte)
          if (!window.PwwNative.appendExport(btoa(raw))) throw new Error('History export exceeds the local limit or could not be written')
        }
        if (!window.PwwNative.finishExport()) throw new Error('Unable to save history export')
      } catch (error) {
        window.PwwNative.abortExport()
        throw error
      }""")
# Release the microphone on backgrounding the page; no background recording or transmission.
replace('src/components/chatInput/useVoiceInput.ts', '  useEffect(() => cancelOperation, [cancelOperation])',
"""  useEffect(() => cancelOperation, [cancelOperation])
  useEffect(() => {
    const onVisibility = () => { if (document.hidden) cancel() }
    document.addEventListener('visibilitychange', onVisibility)
    return () => document.removeEventListener('visibilitychange', onVisibility)
  }, [cancel])""")
# Native navigation guard opens citations in an external browser, never in the trusted origin.
replace('src/components/search/CitationLink.tsx', "window.open(source.url, '_blank', 'noopener,noreferrer')", "window.location.assign(source.url)")
# Set a unique title that clearly identifies this independent client.
replace('src/index.html', '<title>API 使用 demo</title>', '<title>PWW DeepSeek API</title>')
(root/'src/pww-native.d.ts').write_text('''interface Window {
  PwwNative: {
    readApiKey(): string | null
    writeApiKey(value: string | null): boolean
    beginExport(): boolean
    appendExport(chunk: string): boolean
    finishExport(): boolean
    abortExport(): void
  }
}
''')
# Source links named target=_blank must arrive as main-frame gesture navigation in Android.
for file in (root/'src/components').rglob('*.tsx'):
    s=file.read_text()
    if 'target="_blank"' in s:
        file.write_text(s.replace('target="_blank"', 'target="_self"'))
