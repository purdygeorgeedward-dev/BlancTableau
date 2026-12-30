"""Source integration guard applied in CI, no network/account required."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
src=root/'app/src/main/java/com/purdydesign/dusty'
def read(name): return (src/(name+'.java')).read_text()
registry=read('ApiProviders')
expected={'openai':'OpenAiProvider','gemini':'GeminiApiProvider','claude':'ClaudeApiProvider','grok':'GrokApiProvider','perplexity':'PerplexityApiProvider'}
assert dict(re.findall(r'if\("([a-z]+)"\.equals\(id\)\)return new (\w+)\(\);',registry))==expected
for key, cls in expected.items():
    s=read(cls)
    assert f'return "{key}"' in s
    assert 'allowedHosts()' in s
    assert 'static final String' in s
    assert 'WebView' not in s or 'Credentials never enter a URL or WebView' in s
m=read('MainActivity')
assert 'isChatGPT() ? "openai" : null' in m
assert 'ApiChatActivity.open(this,providerId)' in m
for cls,key in [('Claude','claude'),('Gemini','gemini'),('Grok','grok'),('Perplexity','perplexity')]:
    assert f'String apiProviderId() {{ return "{key}"; }}' in read(cls+'Activity')
assert 'ApiChatActivity.open(this,providerId)' in read('DirectSiteActivity')
assert 'apiProviderId' not in read('ClaudeDuetActivity')
assert 'DeepSeekApiActivity.class' in read('DeepSeekActivity')
assert 'ApiProviders.find(getIntent().getStringExtra("provider"))' in read('ApiChatActivity')
assert 'new ApiKeyStore(this,provider.id())' in read('ApiChatActivity')
assert 'new ApiHttp(provider.allowedHosts())' in read('ApiChatActivity')
assert 'provider.disclosure()' in read('ApiChatActivity')
assert 'tool."+cap.name(),false' in read('ApiChatActivity')
assert 'new ApiProvider.Request' in read('ApiChatActivity')
assert 'setInstanceFollowRedirects(false)' in read('ApiHttp')
assert 'x-goog-api-key' in read('GeminiApiProvider')
assert 'Capability.WEB_SEARCH' not in re.search(r'public EnumSet<Capability> capabilities\(\)\{(.*?)\}',read('GeminiApiProvider'),re.S).group(1)
n='{http://schemas.android.com/apk/res/android}'
manifest=ET.parse(root/'app/src/main/AndroidManifest.xml').getroot()
activities={a.get(n+'name'):a for a in manifest.find('application').findall('activity')}
for name in ('.ApiChatActivity','.DeepSeekApiActivity'):
    assert activities[name].get(n+'exported')=='false'
    assert activities[name].find('intent-filter') is None
print('PASS: five native providers, separate DeepSeek, isolated key/history/transport, launch routing and terms gate.')
