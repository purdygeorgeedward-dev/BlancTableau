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
assert a.get(ns+'theme') == '@style/PwwLightTheme'
for qualifier in ('values', 'values-v29'):
    style = ET.parse(res/qualifier/'styles.xml').getroot().find("style[@name='PwwLightTheme']")
    assert style.get('parent') == 'android:style/Theme.Material.Light.NoActionBar'
    assert style.find("item[@name='android:windowBackground']").text == '@android:color/white'
    if qualifier == 'values-v29':
        assert style.find("item[@name='android:forceDarkAllowed']").text == 'false'
main = (java/'MainActivity.java').read_text()
assert 'if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(false);' in main
assert '.setColorScheme(CustomTabsIntent.COLOR_SCHEME_LIGHT).build()' in main
expected = {
    'MainActivity': ('chatgpt', 'https://chatgpt.com/'),
    'ClaudeActivity': ('claude', 'https://claude.ai/'),
    'ClaudeDuetActivity': ('duet', 'https://claude.ai/messages'),
    'GeminiActivity': ('gemini', 'https://gemini.google.com/app'),
    'GrokActivity': ('grok', 'https://grok.com/'),
    'PerplexityActivity': ('perplexity', 'https://www.perplexity.ai/'),
    'DeepSeekActivity': ('deepseek', 'https://chat.deepseek.com/'),
}
internal_names = {'DeepSeekApiActivity', 'ApiChatActivity'}
assert len(a.findall('activity')) == len(expected) + len(internal_names)
for internal_name in internal_names:
    internal = a.find("activity[@android:name='." + internal_name + "']", {'android': ns[1:-1]})
    assert internal is not None and internal.get(ns+'exported') == 'false' and not internal.findall('intent-filter')
ids, tasks = set(), set()
for activity in a.findall('activity'):
    assert activity.get(ns+'theme') is None  # every launcher inherits the shared light theme
    name = activity.get(ns+'name').lstrip('.')
    if name in internal_names:
        continue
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
# Use GitHub-native relative image links; preserve direct server fallback links.
readme_images = re.findall(r'<img src="([^"]+)"', readme)
assert len(set(readme_images)) == 9
expected_readme_images = {'logo-wide.png', 'llm-sheet.png'} | {
    f'ic_{icon}.png' for icon, _ in expected.values()
}
for asset in readme_images:
    assert not asset.startswith(('http:', 'https:', '/'))
    local = root/asset
    assert local.is_file(), asset
    assert f'(https://purdy.design/wrapper/{local.name})' in readme
assert {Path(asset).name for asset in readme_images} == expected_readme_images
for _,url in expected.values():
    assert f'({url})' in readme, url
assert len(list((root/'docs/artwork').glob('*'))) == 7
assert {e.get(ns+'name') for e in manifest.findall('uses-permission')} == {'android.permission.INTERNET', 'android.permission.RECORD_AUDIO'}
assert 'applicationId \'com.purdydesign.dusty\'' in (root/'app/build.gradle').read_text()
print('PASS: seven direct launcher mappings, seven unique settings/task links, eight icon resource pairs, README assets, permissions, app identity and shared light defaults.')
