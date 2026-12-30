from pathlib import Path
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
app=root/'app/src/main'
java=app/'java/com/purdydesign/dusty'
manifest=ET.parse(app/'AndroidManifest.xml').getroot()
ns='{http://schemas.android.com/apk/res/android}'
api=next(a for a in manifest.find('application').findall('activity') if a.get(ns+'name')=='.DeepSeekApiActivity')
assert api.get(ns+'exported')=='false' and not api.findall('intent-filter')
assert manifest.find('application').get(ns+'allowBackup')=='false'
a=(java/'DeepSeekApiActivity.java').read_text()
for expected in ['addJavascriptInterface(bridge,"PwwNative")','setAllowFileAccess(false)','setAllowContentAccess(false)','setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW)','DeepSeekApiPolicy.CSP','DeepSeekApiPolicy.home(url)','DeepSeekApiPolicy.remote(url)','requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}', 'Intent.ACTION_CREATE_DOCUMENT','file.delete()']:
    assert expected in a, expected
for f in java.glob('*.java'):
    if f.name!='DeepSeekApiActivity.java':
        assert 'addJavascriptInterface' not in f.read_text(), f.name
assert 'Open DeepSeek API Chat' in (java/'DeepSeekActivity.java').read_text()
key=(java/'DeepSeekApiKeyStore.java').read_text()
assert 'AndroidKeyStore' in key and 'AES/GCM/NoPadding' in key
assert 'putString("value", Base64.encodeToString(cipher.doFinal' in key
patch=(root/'tools/patch_deepseek_api.py').read_text()
assert "credentials: 'omit'" in patch and "redirect: 'error'" in patch
assert 'window.PwwNative.readApiKey()' in patch and 'window.PwwNative.writeApiKey(apiKey)' in patch
assert 'document.hidden' in patch and 'appendExport' in patch
build=(root/'tools/build_deepseek_api.sh').read_text()
assert 'revision=cdf9617c5f265d58e0e1805635b2c10a3d41284d' in build
assert 'pnpm install --frozen-lockfile' in build and 'pnpm type' in build
assert 'prepareDeepSeekApi' in (root/'app/build.gradle').read_text()
print('PASS: optional entry, native bridge isolation, key encryption, file export, voice authorization, pinned build and existing launcher policy.')
