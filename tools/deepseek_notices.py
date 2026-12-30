"""Package actual third-party license and notice text; omit temporary paths."""
import json
from pathlib import Path
import sys
out=Path(sys.argv[1])
source=out/'DEPENDENCY-LICENSES.json'
data=json.loads(source.read_text())
notices=[]
for license_name, packages in sorted(data.items()):
    for package in sorted(packages,key=lambda p:(p['name'],p.get('versions',[]))):
        paths=package.pop('paths',[])
        for path in paths:
            p=Path(path)
            files=[f for f in p.iterdir() if f.is_file() and f.name.lower().startswith(('license','licence','copying','notice','copyright'))]
            # pnpm reports khroma as unknown because its manifest lacks an SPDX tag.
            # Its included license file is MIT; retain the exact original text.
            if package['name']=='khroma':
                assert any('The MIT License' in f.read_text(errors='replace') for f in files)
            for f in sorted(files):
                notices.append(f"\n=== {package['name']} {', '.join(package['versions'])} / {f.name} ===\n"+f.read_text(errors='replace'))
source.write_text(json.dumps(data,indent=2,ensure_ascii=False)+'\n')
(out/'THIRD-PARTY-NOTICES.txt').write_text('Third-party notices for the bundled DeepSeek demo.\n'+''.join(notices))
assert notices, 'No third-party license texts found'
