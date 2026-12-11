from pathlib import Path
import hashlib
import json
import urllib.request

root = Path(__file__).resolve().parents[1]
destination = root / 'target/deps'
destination.mkdir(parents=True, exist_ok=True)
for item in json.loads((root / 'dependencies.lock.json').read_text()):
    target = destination / item['file']
    if not target.exists():
        temporary = target.with_suffix('.download')
        urllib.request.urlretrieve(item['url'], temporary)
        if hashlib.sha256(temporary.read_bytes()).hexdigest() != item['sha256']:
            temporary.unlink()
            raise SystemExit('Checksum mismatch: ' + item['file'])
        temporary.replace(target)
    if hashlib.sha256(target.read_bytes()).hexdigest() != item['sha256']:
        raise SystemExit('Checksum mismatch: ' + item['file'])
print('Dependencies verified')
