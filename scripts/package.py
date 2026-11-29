#!/usr/bin/env python3
"""Package verified build outputs without server worlds, databases, or secrets."""
from pathlib import Path
import hashlib
import shutil
import zipfile

root = Path(__file__).resolve().parent.parent
dist = root / 'dist'
dist.mkdir(exist_ok=True)
plugins = [('core', 'PolderCore'), ('lobby', 'PolderLobby'), ('velocity', 'PolderVelocity'), ('cinematics', 'PolderCinematics')]
for module, name in plugins:
    shutil.copy2(root / f'polder-{module}/target/{name}.jar', dist / f'{name}.jar')
for module, source_name, name in [('cinematics', 'cinematic-pack.zip', 'PolderCinematics-Pack-26.3.zip'), ('core', 'smp-pack.zip', 'PolderSMP-Relics-26.3.zip')]:
    shutil.copy2(root / f'polder-{module}/src/main/resources/{source_name}', dist / name)
source = []
for path in root.rglob('*'):
    rel = path.relative_to(root)
    if not path.is_file() or any(part in {'.git', 'target', 'dist', '__pycache__', 'node_modules'} for part in rel.parts):
        continue
    # Deliberate allowlist: do not package accidental private runtime configuration.
    if rel.parts[0] in {'polder-common', 'polder-core', 'polder-lobby', 'polder-velocity', 'polder-cinematics', 'docs', 'maintenance', '.github', 'scripts'} or str(rel) in {'pom.xml', 'README.md', 'BUILD-REPORT.txt', 'AGENTS.md', '.gitignore'}:
        source.append(path)
with zipfile.ZipFile(dist / 'PolderSMP-Paper26.3-Source.zip', 'w', zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(source):
        archive.write(path, 'PolderSMP/' + str(path.relative_to(root)))
with zipfile.ZipFile(dist / 'PolderSMP-Paper26.3.zip', 'w', zipfile.ZIP_DEFLATED) as archive:
    for _, name in plugins:
        archive.write(dist / f'{name}.jar', f'plugins/{name}.jar')
        archive.write(root / 'polder-common/src/main/resources/foundation.properties', f'config/{name}/foundation.properties')
    for module, name in plugins:
        for config in (root / f'polder-{module}/src/main/resources').glob('*.yml'):
            if config.name != 'plugin.yml': archive.write(config, f'config/{name}/{config.name}')
    for name in ['README.md', 'BUILD-REPORT.txt']:
        archive.write(root / name, name)
    archive.write(dist / 'PolderSMP-Paper26.3-Source.zip', 'PolderSMP-Paper26.3-Source.zip')
(dist / 'SHA256SUMS.txt').write_text(''.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n' for p in sorted(dist.iterdir()) if p.is_file() and p.name != 'SHA256SUMS.txt'))
print('Packaged Paper 26.3 plugins, source and configuration in', dist)
