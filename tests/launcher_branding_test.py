"""Source-level checks for launcher destinations, icon resources and shortcut wiring."""
from pathlib import Path
import re, struct, xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
app = root / 'app/src/main'
res = app / 'res'
java = app / 'java/com/purdydesign/dusty'
ns = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse(app / 'AndroidManifest.xml').getroot()
a = manifest.find('application')
assert a.get(ns+'label') == 'Plain White Wrapper'
expected = {
    'MainActivity': ('chatgpt', 'https://chatgpt.com/'),
    'ClaudeActivity': ('claude', 'https://claude.ai/'),
    'ClaudeDuetActivity': ('duet', 'https://claude.ai/messages'),
    'GeminiActivity': ('gemini', 'https://gemini.google.com/app'),
    'GrokActivity': ('grok', 'https://grok.com/'),
    'PerplexityActivity': ('perplexity', 'https://www.perplexity.ai/'),
    'DeepSeekActivity': ('deepseek', 'https://chat.deepseek.com/'),
}
assert len(a.findall('activity')) == len(expected)
ids, tasks = set(), set()
for activity in a.findall('activity'):
    name = activity.get(ns+'name').lstrip('.')
    icon, url = expected[name]
    assert activity.get(ns+'icon') == '@mipmap/ic_'+icon
    assert activity.get(ns+'exported') == 'true'
    assert activity.get(ns+'launchMode') == 'singleTask'
    assert any(x.get(ns+'name') == 'android.intent.category.LAUNCHER'
               for x in activity.findall('intent-filter/category'))
    task = activity.get(ns+'taskAffinity', 'com.purdydesign.dusty')
    assert task not in tasks
    tasks.add(task)
    source = (java/f'{name}.java').read_text()
    assert f'"{url}"' in source
    shortcut_name = activity.find('meta-data').get(ns+'resource').split('/')[-1]
    shortcut = ET.parse(res/'xml'/f'{shortcut_name}.xml').getroot().find('shortcut')
    ident = shortcut.get(ns+'shortcutId')
    assert ident not in ids
    ids.add(ident)
    intent = shortcut.find('intent')
    assert intent.get(ns+'targetPackage') == 'com.purdydesign.dusty'
    assert intent.get(ns+'targetClass') == f'com.purdydesign.dusty.{name}'
    assert intent.get(ns+'action') == 'com.purdydesign.dusty.SETTINGS'
    label_id = shortcut.get(ns+'shortcutLongLabel').split('/')[-1]
    strings = ET.parse(res/'values/strings.xml').getroot()
    assert any(x.get('name') == label_id for x in strings)
    if name in ('GrokActivity', 'PerplexityActivity', 'DeepSeekActivity'):
        assert 'extends DirectSiteActivity' in source
        assert f'return "{icon}."' in source
        assert f'"{url}"' in (java/'StartPagePresets.java').read_text()

def png_dimensions(p):
    data=p.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n'
    return struct.unpack('>II', data[16:24])

for icon in {v[0] for v in expected.values()} | {'wrapper'}:
    assert png_dimensions(res/'mipmap-xxxhdpi'/f'ic_{icon}.png') == (192, 192)
    assert png_dimensions(res/'drawable-nodpi'/f'ic_{icon}_foreground.png') == (432,432)
    adaptive = ET.parse(res/'mipmap-anydpi-v26'/f'ic_{icon}.xml').getroot()
    assert adaptive.find('background').get(ns+'drawable') == '@android:color/white'
    assert adaptive.find('foreground').get(ns+'drawable') == f'@drawable/ic_{icon}_foreground'

readme=(root/'README.md').read_text()
# README uses the owner's verified public server, while exact local originals
# remain available for packaging and regression checks.
from urllib.parse import urlparse
hosted_images = re.findall(r'<img src="([^"]+)"', readme)
assert len(set(hosted_images)) == 9
expected_readme_images = {'logo-wide.png', 'llm-sheet.png'} | {
    f'ic_{icon}.png' for icon, _ in expected.values()
}
for url in hosted_images:
    asset = urlparse(url)
    assert asset.scheme == 'https' and asset.netloc == 'purdy.design'
    assert asset.path.startswith('/wrapper/') and not asset.query and not asset.fragment
    name = Path(asset.path).name
    local = root/'docs/artwork'/name if name in ('logo-wide.png', 'llm-sheet.png') else res/'mipmap-xxxhdpi'/name
    assert local.is_file(), url
assert {Path(urlparse(url).path).name for url in hosted_images} == expected_readme_images
for _,url in expected.values():
    assert f'({url})' in readme, url
assert len(list((root/'docs/artwork').glob('*'))) == 7
assert {e.get(ns+'name') for e in manifest.findall('uses-permission')} == {'android.permission.INTERNET'}
assert 'applicationId \'com.purdydesign.dusty\'' in (root/'app/build.gradle').read_text()
print('PASS: seven direct launcher mappings, seven unique settings/task links, eight icon resource pairs, README assets, permissions and app identity.')
