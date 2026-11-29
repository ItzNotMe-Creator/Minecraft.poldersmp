"""Validate the resource graph consumed by Minecraft 26.3, without extra packages.

Official assets/minecraft/atlases/items.json scans textures/item, not textures/model.
A PNG's existence alone therefore does not prove the client can render a model.
"""
from pathlib import Path
import hashlib
import json
import math
import struct
import zipfile

MODELS = ('wing','gate','crown','fan','ring','torso','upper_arm','forearm','thigh','shin','relic','fragment','sigil')

def require(condition, message):
    if not condition: raise ValueError(message)

def validate(files):
    def data(name):
        require(name in files, 'Missing resource: ' + name)
        return files[name]
    def js(name): return json.loads(data(name))
    def png(name):
        b = data(name)
        require(b[:8] == b'\x89PNG\r\n\x1a\n', 'Invalid PNG: ' + name)
        size = struct.unpack('>II',b[16:24])
        require(all(0 < n <= 2048 for n in size), 'Invalid dimensions: ' + name)
        return size
    for name,content in files.items():
        require(not name.startswith('assets/minecraft/') and '..' not in Path(name).parts, 'Vanilla override or unsafe path')
        if name.endswith(('.json','.mcmeta')): js(name)
        if name.endswith('.png'): png(name)
        if name.endswith('.ogg'): require(content[:4] == b'OggS' and b'vorbis' in content[:128], 'Invalid Vorbis')
    meta = js('pack.mcmeta')['pack']
    require(meta['min_format'] == [97,1] == meta['max_format'], 'Expected format 97.1')
    for model in MODELS:
        item = js(f'assets/poldersmp/items/{model}.json')['model']
        require(item['type'] == 'minecraft:model', 'Unexpected model type')
        require(item['model'] == f'poldersmp:item/{model}', 'Wrong model reference')
        mesh = js(f'assets/poldersmp/models/item/{model}.json')
        textures = mesh['textures']
        for ref in textures.values():
            require(ref.startswith('poldersmp:item/'), "Texture is outside Minecraft's item atlas: " + ref)
            path = 'assets/poldersmp/textures/' + ref.split(':',1)[1] + '.png'
            width,height = png(path)
            if path + '.mcmeta' in files:
                animation = js(path + '.mcmeta')['animation']
                fw,fh = animation.get('width',width),animation.get('height',width)
                require(fw > 0 and fh > 0 and width % fw == 0 and height % fh == 0, 'Invalid animation frame dimensions')
                total = width//fw * (height//fh)
                require(animation.get('frametime',1) > 0, 'Nonpositive frame time')
                for f in animation.get('frames',range(total)):
                    index = f['index'] if isinstance(f,dict) else f
                    require(isinstance(index,int) and 0 <= index < total, 'Animation frame outside texture')
            else: require(width == height, 'Unanimated material must be square')
        require(0 < len(mesh['elements']) <= 32, 'Geometry budget exceeded')
        for element in mesh['elements']:
            require(all(math.isfinite(a) and math.isfinite(b) and -16 <= a < b <= 32 for a,b in zip(element['from'],element['to'])), 'Invalid model bounds')
            if 'rotation' in element:
                rot = element['rotation']
                require(rot['axis'] in 'xyz' and rot['angle'] in (-45,-22.5,0,22.5,45), 'Unsupported element rotation')
            for face in element['faces'].values():
                require(face['texture'].startswith('#') and face['texture'][1:] in textures, 'Unresolved texture variable')
                require(all(math.isfinite(n) and 0 <= n <= 16 for n in face['uv']), 'UV outside tile')
    glyphs = {}
    for provider in js('assets/poldersmp/font/cinematic.json')['providers']:
        if provider['type'] != 'bitmap': continue
        width, height = png('assets/poldersmp/textures/' + provider['file'].split(':',1)[1])
        require(provider['ascent'] <= provider['height'], 'Font ascent exceeds height')
        if provider['file'].startswith('poldersmp:font/frame_'):
            cell_width = width / len(provider['chars'][0])
            cell_height = height / len(provider['chars'])
            require(math.floor(cell_width * provider['height'] / cell_height + .5) + 1 <= 32,
                    'Frame glyph advance exceeds vanilla title limit')
        for row in provider['chars']:
            for char in row:
                require(char not in glyphs, 'Duplicate glyph')
                glyphs[char] = provider
    for c in range(0xe010,0xe020):
        require(chr(c) in glyphs, 'Missing animated frame glyph')
        p = glyphs[chr(c)]
        require(p['height'] == 48 and p['ascent'] == 27, 'HUD no longer compact and raised')
    for layers in js('assets/poldersmp/equipment/wings.json')['layers'].values():
        for layer in layers:
            png('assets/poldersmp/textures/entity/equipment/wings/' + layer['texture'].split(':',1)[1] + '.png')
    caption = js('assets/poldersmp/font/caption.json')['providers'][0]
    require(caption['height'] == 6 and caption['ascent'] == -12, 'Caption must stay below the character')
    png('assets/poldersmp/textures/font/caption.png')
    for sound in js('assets/poldersmp/sounds.json').values():
        for entry in sound['sounds']:
            name = entry if isinstance(entry,str) else entry['name']
            data('assets/poldersmp/sounds/' + name.split(':',1)[-1] + '.ogg')

def main():
    root = Path(__file__).resolve().parents[1]
    source = root / 'source'
    pack = root.parent / 'src/main/resources/cinematic-pack.zip'
    files = {p.relative_to(source).as_posix():p.read_bytes() for p in source.rglob('*') if p.is_file()}
    validate(files)
    with zipfile.ZipFile(pack) as z:
        require(z.testzip() is None, 'Corrupt archive')
        require(len(z.namelist()) == len(files) and set(z.namelist()) == files.keys(), 'Archive entries differ')
        require(all(z.read(n) == b for n,b in files.items()), 'Archive bytes differ from source')
    print('PACK VALIDATION PASS:',len(files),'files; 13 atlas-safe models; SHA1',hashlib.sha1(pack.read_bytes()).hexdigest())

if __name__ == '__main__': main()
