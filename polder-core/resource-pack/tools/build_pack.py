"""Rebuild original PolderSMP weapon artwork; requires Pillow only for authoring PNGs."""
from pathlib import Path
import json, zipfile, random, hashlib
from PIL import Image, ImageDraw
root=Path(__file__).resolve().parents[1]; source=root/'source'
def write(name,data):
 p=source/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(json.dumps(data,indent=2)+'\n')
def box(lo,hi,texture='#metal',rotation=None):
 b={'from':lo,'to':hi,'faces':{d:{'uv':[0,0,16,16],'texture':texture} for d in ('north','south','east','west','up','down')}}
 if rotation:b['rotation']={'origin':rotation[0],'axis':rotation[1],'angle':rotation[2]}
 return b
colors={'lightning_blade':(246,199,74),'shadow_dagger':(174,100,246),'titan_hammer':(239,143,55),'frostbite_sword':(88,220,248),'soul_reaper':(66,230,166)}
write('pack.mcmeta',{'pack':{'min_format':[97,1],'max_format':[97,1],'description':'PolderSMP • Relics of the Polder\nFive original legendary weapons — Minecraft 26.3'}})
for index,(name,color) in enumerate(colors.items()):
 rng=random.Random(1200+index);im=Image.new('RGBA',(16,64));d=ImageDraw.Draw(im)
 for f in range(4):
  for y in range(16):
   for x in range(16):
    v=.38+.35*(1-abs(x-7.5)/7.5)+rng.random()*.12
    if (x+y+f*3)%13==0:v=1
    d.point((x,y+f*16),fill=tuple(int(c*v) for c in color)+(255,))
 p=source/f'assets/poldersmp_core/textures/item/{name}.png';p.parent.mkdir(parents=True,exist_ok=True);im.save(p)
 write(f'assets/poldersmp_core/textures/item/{name}.png.mcmeta',{'animation':{'frametime':5,'interpolate':True}})
 # Layered hilt, pommel and dimensional guard; each weapon has a distinct silhouette.
 parts=[box([7,-2,7],[9,8,9]),box([6.5,-3,6.5],[9.5,-1,9.5]),box([4,7,6.5],[12,9,9.5])]
 if name=='lightning_blade':
  parts += [box([6.8,9,7.2],[9.2,27,8.8]),box([7.4,27,7.4],[8.6,30,8.6])]
  for y in (12,17,22):parts += [box([4.8,y,7.4],[7,y+3,8.6]),box([9,y+2,7.4],[11.2,y+5,8.6])]
 elif name=='shadow_dagger':
  parts += [box([6,9,7],[10,19,9]),box([6.7,19,7.3],[9.3,22,8.7]),box([7.3,22,7.5],[8.7,24,8.5]),box([3,8,7],[5,13,9]),box([11,5,7],[13,9,9])]
 elif name=='titan_hammer':
  parts += [box([6.7,9,6.7],[9.3,18,9.3]),box([0,17,4],[16,24,12]),box([-1,18,3],[2,23,13]),box([14,18,3],[17,23,13]),box([6,24,6],[10,26,10])]
 elif name=='frostbite_sword':
  parts += [box([6,9,7],[10,23,9]),box([6.6,23,7.3],[9.4,27,8.7]),box([7.3,27,7.5],[8.7,30,8.5])]
  for side in (-1,1):parts += [box([8+side*5-1,7,7],[8+side*5+1,12,9]),box([8+side*3-.5,12,7.5],[8+side*3+.5,18,8.5])]
 else:
  parts += [box([6.5,9,7],[9.5,26,9]),box([8,22,6.8],[15,26,9.2]),box([13,17,7],[16,24,9]),box([14,14,7.4],[15.5,18,8.6]),box([3,8,7],[5,12,9]),box([11,8,7],[13,12,9])]
 display={'thirdperson_righthand':{'rotation':[0,-90,55],'translation':[0,4,.5],'scale':[.65,.65,.65]},'thirdperson_lefthand':{'rotation':[0,90,-55],'translation':[0,4,.5],'scale':[.65,.65,.65]},'firstperson_righthand':{'rotation':[0,-90,20],'translation':[1,3,1],'scale':[.7,.7,.7]},'firstperson_lefthand':{'rotation':[0,90,-20],'translation':[1,3,1],'scale':[.7,.7,.7]},'gui':{'rotation':[0,0,-40],'translation':[0,-2,0],'scale':[.62,.62,.62]},'ground':{'translation':[0,3,0],'scale':[.35,.35,.35]},'fixed':{'scale':[.7,.7,.7]}}
 write(f'assets/poldersmp_core/models/item/{name}.json',{'gui_light':'front','textures':{'metal':f'poldersmp_core:item/{name}','particle':f'poldersmp_core:item/{name}'},'elements':parts,'display':display})
 write(f'assets/poldersmp_core/items/{name}.json',{'model':{'type':'minecraft:model','model':f'poldersmp_core:item/{name}'}})
p=source/'assets/poldersmp_core/textures/gui/crest.png';p.parent.mkdir(parents=True,exist_ok=True)
im=Image.new('RGBA',(64,16));d=ImageDraw.Draw(im);d.polygon([(24,2),(32,0),(40,2),(38,11),(32,16),(26,11)],fill=(30,71,65),outline=(236,196,108));d.line([(29,11),(29,4),(35,4),(35,7),(29,7)],fill=(101,255,194),width=2)
for x in (3,10,17,47,54,61):d.polygon([(x,6),(x+2,8),(x,10),(x-2,8)],fill=(236,196,108))
im.save(p)
write('assets/poldersmp_core/font/branding.json',{'providers':[{'type':'bitmap','file':'poldersmp_core:gui/crest.png','ascent':12,'height':16,'chars':['\uf100']}]})
pack=root.parent/'src/main/resources/smp-pack.zip';pack.parent.mkdir(parents=True,exist_ok=True)
with zipfile.ZipFile(pack,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=9) as z:
 for p in sorted(source.rglob('*')):
  if p.is_file():
   info=zipfile.ZipInfo(p.relative_to(source).as_posix(),(2026,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,p.read_bytes())
print(pack,pack.stat().st_size,'SHA1',hashlib.sha1(pack.read_bytes()).hexdigest())
