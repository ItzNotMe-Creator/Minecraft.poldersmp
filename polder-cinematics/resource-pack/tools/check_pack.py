"""Validate the shipped pack and exact editable source without external packages."""
from pathlib import Path
import hashlib, json, zipfile, struct
root=Path(__file__).resolve().parents[1]
source=root/'source'
pack=root.parent/'src/main/resources/cinematic-pack.zip'
with zipfile.ZipFile(pack) as archive:
    assert archive.testzip() is None
    assert set(archive.namelist())=={p.relative_to(source).as_posix() for p in source.rglob('*') if p.is_file()}
    for name in archive.namelist():
        assert not name.startswith('assets/minecraft/') and '..' not in Path(name).parts
        data=archive.read(name)
        assert data==(source/name).read_bytes()
        if name.endswith('.json') or name.endswith('.mcmeta'):json.loads(data)
        if name.endswith('.png'):
            assert data[:8]==b'\x89PNG\r\n\x1a\n'
            width,height=struct.unpack('>II',data[16:24]);assert 0<width<=2048 and 0<height<=2048
        if name.endswith('.ogg'):assert data[:4]==b'OggS' and b'vorbis' in data[:128]
    meta=json.loads(archive.read('pack.mcmeta'))['pack'];assert meta['min_format']==[75,0] and meta['max_format']==[75,0]
    for name in ('wing','gate','crown','fan','ring','torso','upper_arm','forearm','thigh','shin'):
        item=json.loads(archive.read(f'assets/poldersmp/items/{name}.json'))
        model=item['model']['model'].split(':',1)[1]
        assert f'assets/poldersmp/models/{model}.json' in archive.namelist()
print('PACK VALIDATION PASS:',len(archive.namelist()),'files; SHA1',hashlib.sha1(pack.read_bytes()).hexdigest())
