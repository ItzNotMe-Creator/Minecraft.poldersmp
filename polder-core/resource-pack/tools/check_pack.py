"""Validate the editable source, models and embedded SMP ZIP without optional libraries."""
from pathlib import Path
import json,struct,zipfile,hashlib
root=Path(__file__).resolve().parents[1]; source=root/'source';pack=root.parent/'src/main/resources/smp-pack.zip'
with zipfile.ZipFile(pack) as z:
 assert z.testzip() is None
 assert set(z.namelist())=={p.relative_to(source).as_posix() for p in source.rglob('*') if p.is_file()}
 for name in z.namelist():
  data=z.read(name);assert data==(source/name).read_bytes()
  assert not name.startswith('assets/minecraft/') and '..' not in Path(name).parts
  if name.endswith(('.json','.mcmeta')):json.loads(data)
  if name.endswith('.png'):
   assert data[:8]==b'\x89PNG\r\n\x1a\n';width,height=struct.unpack('>II',data[16:24]);assert 0<width<=1024 and 0<height<=1024
 meta=json.loads(z.read('pack.mcmeta'))['pack'];assert meta['min_format']==[97,1]==meta['max_format']
 for name in ['lightning_blade','shadow_dagger','titan_hammer','frostbite_sword','soul_reaper']:
  item=json.loads(z.read(f'assets/poldersmp_core/items/{name}.json'));assert item['model']['model']==f'poldersmp_core:item/{name}'
  model=json.loads(z.read(f'assets/poldersmp_core/models/item/{name}.json'));assert len(model['elements'])<32
  for element in model['elements']:
   assert all(-16<=a<b<=32 for a,b in zip(element['from'],element['to']))
 print('SMP PACK VALIDATION PASS:',len(z.namelist()),'files; SHA1',hashlib.sha1(pack.read_bytes()).hexdigest())
