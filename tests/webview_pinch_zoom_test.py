"""Check that each embedded WebView supports native pinch without on-screen buttons."""
from pathlib import Path
import re
root = Path(__file__).resolve().parents[1]
src = root / 'app/src/main/java/com/purdydesign/dusty'
def read(name): return (src / (name + '.java')).read_text()
for name, prefix in [('MainActivity','s'),('DeepSeekApiActivity','settings')]:
    text = read(name)
    for method, value in [('setSupportZoom','true'),('setBuiltInZoomControls','true'),('setDisplayZoomControls','false')]:
        assert re.findall(r'\b' + prefix + r'\.' + method + r'\((true|false)\)', text) == [value], (name, method)
        assert text.index(prefix + '.' + method + '(') < text.index('web.setWebViewClient'), (name, method)
    assert 'setUseWideViewPort(' not in text
    assert 'setLoadWithOverviewMode(' not in text
    assert 'setInitialScale(' not in text
    assert 'web.setOnTouchListener(' not in text
for name, parent in [('ClaudeActivity','MainActivity'),('ClaudeDuetActivity','ClaudeActivity'),('GeminiActivity','MainActivity'),('DirectSiteActivity','MainActivity'),('GrokActivity','DirectSiteActivity'),('PerplexityActivity','DirectSiteActivity'),('DeepSeekActivity','DirectSiteActivity')]:
    assert re.search(r'class\s+' + name + r'\s+extends\s+' + parent + r'\b', read(name)), name
    assert 'setSupportZoom(' not in read(name), name
    assert 'new WebView(' not in read(name), name
assert 'setTextZoom(' in read('MainActivity')
assert 'setOnApplyWindowInsetsListener(' in read('MainActivity')
assert 'setOnApplyWindowInsetsListener(' in read('DeepSeekApiActivity')
print('PASS: both embedded WebViews opt into native pinch; all seven website launchers inherit it; no viewport or touch interception.')
