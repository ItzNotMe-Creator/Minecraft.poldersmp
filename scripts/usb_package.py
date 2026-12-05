"""Assemble the Windows deployment USB from verified Maven outputs."""
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from io import BytesIO

root = Path(__file__).resolve().parents[1]
dist = root / 'dist'
dist.mkdir(exist_ok=True)
plugins = [
    ('SMP', 'PolderCore', 'polder-core'), ('Lobby', 'PolderLobby', 'polder-lobby'),
    ('Lobby', 'PolderCinematics', 'polder-cinematics'), ('Velocity', 'PolderVelocity', 'polder-velocity'),
    ('Lobby', 'PolderLinkLobby', 'network/PolderLinkLobby'),
    ('Velocity', 'PolderLinkProxy', 'network/PolderLinkProxy')]
manifest = []
with ZipFile(dist / 'PolderSMP-Windows-USB.zip', 'w', ZIP_DEFLATED) as archive:
    def add(name, data, **metadata):
        archive.writestr(name, data)
        manifest.append(dict(path=name, sha256=hashlib.sha256(data).hexdigest(), **metadata))

    for service, name, module in plugins:
        data = (root / module / 'target' / (name + '.jar')).read_bytes()
        with ZipFile(BytesIO(data)) as jar:
            if service == 'Velocity':
                if json.loads(jar.read('velocity-plugin.json'))['id'] != name.lower():
                    raise ValueError(f'Unexpected Velocity plugin identity in {name}')
            elif 'plugin.yml' not in jar.namelist():
                raise ValueError(f'Missing Paper descriptor in {name}')
        add(f'payload/{service}/{name}.jar', data, service=service, plugin=name.lower())
        for cfg in sorted((root / module / 'src/main/resources').glob('*.yml')):
            if cfg.name != 'plugin.yml':
                add(f'defaults/{name}/{cfg.name}', cfg.read_bytes())
    for module, name in [('core', 'smp-pack'), ('cinematics', 'cinematic-pack')]:
        add(f'packs/{name}.zip', (root / f'polder-{module}/src/main/resources/{name}.zip').read_bytes())
    for path in sorted((root / 'maintenance').glob('*')):
        if path.is_file():
            add('maintenance/' + path.name, path.read_bytes())
    for name in ['README.md','docs/PAPER-26.3.md','docs/TEAMS-ECONOMY.md','docs/LOBBY.md']:
        add('docs/' + Path(name).name, (root / name).read_bytes())
    for name in ['Deploy.ps1','README.txt']:
        add(name,(root / 'usb' / name).read_bytes())
    for mode in ['install','verify','backup','restore']:
        batch = f'@echo off\r\nsetlocal\r\nif "%~1"=="" (echo Supply the network directory in double quotes. & exit /b 2)\r\npowershell.exe -NoProfile -File "%~dp0Deploy.ps1" {mode} %*\r\nexit /b %errorlevel%\r\n'
        add(mode.upper()+'.bat', batch.encode('ascii'))
    archive.writestr('manifest.json', json.dumps(manifest, indent=2))
