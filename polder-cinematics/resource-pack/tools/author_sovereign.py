"""Author original pixel art and voxel meshes for Sovereign 1.9.4 (Pillow required).

All geometry is centered on the item model's (8,8,8) pivot. Material textures live
under textures/item: Minecraft 26.3's item atlas does not scan textures/model.
Legacy artwork is kept for provenance; the new renderer references this new set.
"""
from pathlib import Path
import json
import math
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "source/assets/poldersmp"

def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")

def material(name, dark, light, animated=False):
    frames = 8 if animated else 1
    image = Image.new("RGBA", (32, 32 * frames))
    for f in range(frames):
        for y in range(32):
            for x in range(32):
                # Deliberate beveled plates, restrained grain and a traveling seam.
                edge = min(x, y, 31-x, 31-y)
                grain = ((x * 17 + y * 11 + x*y*3) % 11) / 80
                shade = .16 + .48 * (1-y/31) + grain
                if edge < 2: shade = .85 if x+y < 32 else .08
                if animated and (x + 2*y - f*5) % 40 < 3: shade = .95
                if name == "etched_stone" and (x*3+y*5)%19 < 2: shade *= .35
                image.putpixel((x, y+32*f), tuple(round(a+(b-a)*shade) for a,b in zip(dark,light))+(255,))
    target = ROOT / f"textures/item/sovereign/{name}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)
    if animated:
        write(Path(str(target)+".mcmeta"), {"animation":{"frametime":4,"interpolate":True,"width":32,"height":32}})

material("armor", (8,20,27), (35,91,92))
material("joint", (5,9,16), (26,37,49))
material("gold", (103,54,15), (255,224,141))
material("aether", (9,80,91), (157,255,226), True)
material("etched_stone", (15,24,33), (85,110,120))

def box(start, end, texture, rotation=None):
    part = {"from":start,"to":end,"faces":{face:{"texture":"#"+texture,"uv":[0,0,16,16]} for face in ("north","south","east","west","up","down")}}
    if rotation:
        part["rotation"] = {"origin":[8,8,8],"axis":rotation[0],"angle":rotation[1],"rescale":False}
    return part

def model(name, pieces):
    textures = {key:"poldersmp:item/sovereign/"+key for key in ("armor","joint","gold","aether","etched_stone")}
    textures["particle"] = textures["armor"]
    write(ROOT / f"models/item/{name}.json", {"credit":"Original PolderSMP Sovereign art", "ambientocclusion":False,"textures":textures,"elements":pieces})
    write(ROOT / f"items/{name}.json", {"model":{"type":"minecraft:model","model":"poldersmp:item/"+name}})

# Independent articulated armor parts; proportions remain controlled by HeroRig.
model("torso", [box([2,0,3],[14,16,13],"joint"),box([1,4,2],[15,14,14],"armor"),
    box([0,12,1],[16,15,15],"gold"),box([3,5,0],[13,12,3],"armor"),
    box([6,6,-.2],[10,10,1],"aether",("z",45)),box([1,0,1],[15,3,15],"gold"),
    box([3,3,13],[13,13,15],"armor"),box([6,4,15],[10,12,16],"aether")])
model("upper_arm", [box([2,0,3],[14,16,13],"joint"),box([0,9,0],[16,16,16],"armor"),
    box([0,12,-.4],[16,14,1],"gold"),box([3,3,1],[13,10,15],"armor"),box([5,5,0],[11,8,2],"aether")])
model("forearm", [box([3,0,3],[13,16,13],"joint"),box([1,3,1],[15,14,15],"armor"),
    box([0,11,0],[16,14,16],"gold"),box([6,4,-.3],[10,11,1],"aether"),box([3,0,1],[13,3,14],"joint")])
model("thigh", [box([2,0,2],[14,16,14],"joint"),box([1,4,1],[15,15,15],"armor"),
    box([0,12,0],[16,15,16],"gold"),box([5,5,0],[11,11,2],"armor"),box([7,5,-.2],[9,11,1],"aether")])
model("shin", [box([2,0,2],[14,16,14],"joint"),box([1,3,1],[15,14,15],"armor"),
    box([0,11,0],[16,15,3],"gold"),box([5,5,-.3],[11,12,1],"aether"),box([0,0,-2],[16,4,15],"armor"),box([0,0,-2],[16,1,15],"gold")])

# Tapered mechanical feather with a luminous center and stepped gold edge.
model("wing", [box([5,0,6],[11,16,10],"gold"),box([2,5,5],[14,14,11],"armor"),
    box([4,1,5],[12,5,11],"armor"),box([6,-2,5],[10,1,11],"gold"),
    box([6,2,4],[10,14,5.5],"aether"),box([6,2,10.5],[10,14,12],"aether"),
    box([1,10,5],[3,14,11],"gold"),box([13,10,5],[15,14,11],"gold")])
model("gate", [box([0,2,3],[16,14,13],"etched_stone"),box([0,1,2],[16,4,14],"gold"),
    box([0,12,2],[16,15,14],"gold"),box([2,6,1],[14,10,3],"aether"),box([2,6,13],[14,10,15],"aether")])
model("fan", [box([3,0,3],[13,15,13],"armor"),box([5,-1,1],[11,16,4],"gold"),
    box([6,2,0],[10,14,2],"aether"),box([6,2,13],[10,14,16],"aether"),box([2,12,2],[14,15,14],"gold")])
model("crown", [box([4,2,4],[12,14,12],"aether"),box([2,0,2],[14,4,14],"gold"),
    box([4,12,4],[12,16,12],"gold"),box([2,5,2],[4,11,14],"armor"),box([12,5,2],[14,11,14],"armor")])
model("ring", [box([0,3,3],[16,13,13],"etched_stone"),box([0,12,2],[16,15,14],"gold"),
    box([3,15,5],[13,16,11],"aether"),box([1,5,2],[15,9,4],"aether")])
model("relic", [box([6,0,6],[10,16,10],"gold"),box([3,5,3],[13,11,13],"armor",("z",45)),
    box([5,5,1],[11,11,3],"aether",("z",45)),box([5,5,13],[11,11,15],"aether",("z",45)),
    box([1,10,6],[15,13,10],"gold"),box([0,8,6],[3,14,10],"aether"),box([13,8,6],[16,14,10],"aether")])
model("fragment", [box([1,1,2],[14,12,14],"etched_stone"),box([3,12,3],[12,15,13],"armor"),
    box([6,2,0],[9,11,2],"aether"),box([0,8,5],[15,10,7],"gold")])
model("sigil", [box([1,1,7],[15,3,9],"gold"),box([1,13,7],[15,15,9],"gold"),
    box([1,3,7],[3,13,9],"gold"),box([13,3,7],[15,13,9],"gold"),
    box([6,4,6],[10,12,10],"aether",("z",45))])

# New, compact HUD artwork; legacy overlay.png is deliberately untouched.
# Four states sweep light along thin upper/lower rails; central 86% is transparent.
for frame in range(4):
    im = Image.new("RGBA", (448,256))
    d = ImageDraw.Draw(im)
    gold = (238,197,115,255); jade = (82,238,199,255)
    d.polygon([(0,0),(448,0),(448,8),(435,14),(13,14),(0,8)],fill=(6,15,22,225))
    d.line([(0,8),(13,14),(435,14),(447,8)], fill=gold, width=1)
    d.polygon([(0,247),(13,241),(435,241),(448,247),(448,256),(0,256)],fill=(6,15,22,225))
    d.line([(0,247),(13,241),(435,241),(447,247)],fill=gold,width=1)
    # Broken corner brackets frame the scene without covering the avatar.
    for x, sign in [(0,1),(447,-1)]:
        d.line([(x,28),(x,40),(x+sign*6,40)],fill=jade)
        d.line([(x,228),(x,216),(x+sign*6,216)],fill=jade)
    for side in (0,1):
        x = 30 + frame*32 if side==0 else 418-frame*32
        d.line([(x-12,14),(x+12,14)],fill=jade,width=2)
        d.line([(448-x-12,241),(448-x+12,241)],fill=jade,width=2)
    # Central original heraldic mark, with room for the live colored subtitle.
    d.polygon([(224,2),(229,7),(224,12),(219,7)],outline=jade)
    d.line([(184,7),(210,7)],fill=gold);d.line([(238,7),(264,7)],fill=gold)
    d.line([(174,249),(211,249)],fill=gold);d.line([(237,249),(274,249)],fill=gold)
    d.polygon([(224,244),(229,249),(224,254),(219,249)],outline=jade)
    # Four cells, not one very wide glyph: vanilla title fonts filter glyphs
    # whose advance is greater than 32. Each cell advances only 22 units.
    im.save(ROOT / f"textures/font/frame_{frame}.png")

font = json.loads((ROOT / "font/cinematic.json").read_text())
font["providers"] = [p for p in font["providers"] if p.get("chars") != ["\ue004"] and not (p.get("file","").startswith("poldersmp:font/frame_"))]
for frame in range(4):
    font["providers"].insert(0,{"type":"bitmap","file":f"poldersmp:font/frame_{frame}.png","height":48,"ascent":27,"chars":["".join(chr(0xe010+frame*4+cell) for cell in range(4))]})
write(ROOT / "font/cinematic.json",font)
write(ROOT / "font/overlay.json",{"providers":[{"type":"reference","id":"poldersmp:cinematic"}]})
# Original compact 5x7 display alphabet. Lowercase usernames retain their text
# but use matching small capitals; the caption sits below the character.
alphabet = {
 'A':[14,17,17,31,17,17,17],'B':[30,17,17,30,17,17,30],'C':[15,16,16,16,16,16,15],
 'D':[30,17,17,17,17,17,30],'E':[31,16,16,30,16,16,31],'F':[31,16,16,30,16,16,16],
 'G':[15,16,16,23,17,17,15],'H':[17,17,17,31,17,17,17],'I':[14,4,4,4,4,4,14],
 'J':[7,2,2,2,18,18,12],'K':[17,18,20,24,20,18,17],'L':[16,16,16,16,16,16,31],
 'M':[17,27,21,21,17,17,17],'N':[17,25,21,19,17,17,17],'O':[14,17,17,17,17,17,14],
 'P':[30,17,17,30,16,16,16],'Q':[14,17,17,17,21,18,13],'R':[30,17,17,30,20,18,17],
 'S':[15,16,16,14,1,1,30],'T':[31,4,4,4,4,4,4],'U':[17,17,17,17,17,17,14],
 'V':[17,17,17,17,17,10,4],'W':[17,17,17,21,21,27,17],'X':[17,17,10,4,10,17,17],
 'Y':[17,17,10,4,4,4,4],'Z':[31,1,2,4,8,16,31],
 '0':[14,17,19,21,25,17,14],'1':[4,12,4,4,4,4,14],'2':[14,17,1,2,4,8,31],
 '3':[30,1,1,14,1,1,30],'4':[2,6,10,18,31,2,2],'5':[31,16,16,30,1,1,30],
 '6':[14,16,16,30,17,17,14],'7':[31,1,2,4,8,8,8],'8':[14,17,17,14,17,17,14],
 '9':[14,17,17,15,1,1,14],'_':[0,0,0,0,0,0,31],'/':[1,2,2,4,8,8,16],
 '-':[0,0,0,31,0,0,0],'.':[0,0,0,0,0,12,12],' ':[0]*7
}
caption = Image.new("RGBA",(96,48)); rows=[]
for row in range(6):
    chars=""
    for col in range(16):
        char=chr(32+row*16+col);chars+=char
        pixels=alphabet.get(char.upper(),[0]*7)
        for y,bits in enumerate(pixels):
            for x in range(5):
                if bits & (1<<(4-x)):caption.putpixel((col*6+x,row*8+y),(255,255,255,255))
    rows.append(chars)
caption.save(ROOT / "textures/font/caption.png")
write(ROOT / "font/caption.json",{"providers":[{"type":"bitmap","file":"poldersmp:font/caption.png","height":6,"ascent":-12,"chars":rows}]})
print("Authored 13 models, 5 material textures and 4 compact HUD frames.")
