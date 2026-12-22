"""Draws the textures and writes the models, recipes, loot and tags. Run from the repo root."""
import json, os, random
from PIL import Image, ImageDraw
R = 'src/main/resources'; A = f'{R}/assets/ccserverroom'; D = f'{R}/data/ccserverroom'; M = 'ccserverroom:'
COLORS = 'white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split()

def put(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f: json.dump(data, f, indent=2); f.write('\n')
def save(img, name):
    p = f'{A}/textures/{name}.png'; os.makedirs(os.path.dirname(p), exist_ok=True); img.save(p)

# ---- textures (all original, 16x16) ----
random.seed(7)
def case(base=(46, 50, 58), n=3):
    im = Image.new('RGBA', (16, 16)); px = im.load()
    for y in range(16):
        for x in range(16):
            j = random.randint(-n, n); px[x, y] = tuple(c + j for c in base) + (255,)
    d = ImageDraw.Draw(im)
    d.line([(0, 0), (15, 0)], fill=(84, 90, 102, 255)); d.line([(0, 0), (0, 15)], fill=(70, 76, 88, 255))
    d.line([(0, 15), (15, 15)], fill=(24, 26, 31, 255)); d.line([(15, 0), (15, 15)], fill=(28, 31, 37, 255))
    return im
side = case(); d = ImageDraw.Draw(side)
for y in (5, 7, 9, 11): d.line([(4, y), (11, y)], fill=(22, 24, 29, 255))
save(side, 'block/gear_side')
top = case(); d = ImageDraw.Draw(top)
for y in range(4, 12, 2):
    for x in range(4 + (y // 2) % 2, 12, 2): d.point((x, y), fill=(18, 20, 24, 255))
save(top, 'block/gear_top')

OFF = (30, 38, 34, 255); GREEN = (86, 240, 120, 255); DIM = (34, 110, 58, 255); AMBER = (255, 184, 60, 255); BLUE = (92, 190, 255, 255)
def switch(frame):
    im = SW.copy(); d = ImageDraw.Draw(im)
    for row in range(2):
        for c in range(4):
            x, y = 2 + c * 3, 3 + row * 6
            d.rectangle([x, y + 1, x + 1, y + 3], fill=(12, 13, 16, 255)); d.point((x, y + 3), fill=(196, 160, 72, 255))
            lit = None if frame is None else ((frame * 5 + row * 3 + c * 7) % 8) < 5
            d.line([(x, y), (x + 1, y)], fill=OFF if lit is None else GREEN if lit else DIM)
    d.point((14, 13), fill=OFF if frame is None else BLUE)
    return im
def router(frame):
    im = RT.copy(); d = ImageDraw.Draw(im)
    d.rectangle([2, 3, 13, 7], fill=(14, 18, 24, 255))
    if frame is not None:
        pts = [6, 5, 6, 4, 5, 4, 6, 5]
        for i in range(10): d.point((3 + i, pts[(i + frame) % 8]), fill=BLUE)
    for i in range(4):
        x = 2 + i * 3; d.rectangle([x, 11, x + 1, 13], fill=(12, 13, 16, 255)); d.point((x, 13), fill=(196, 160, 72, 255))
        d.line([(x, 10), (x + 1, 10)], fill=OFF if frame is None else GREEN if (frame + i * 3) % 4 else DIM)
    d.point((14, 9), fill=OFF if frame is None else AMBER if frame % 4 < 2 else (120, 84, 30, 255))
    return im
SW, RT = case(), case((40, 46, 62))
for name, fn in (('switch', switch), ('router', router)):
    save(fn(None), f'block/{name}_front')
    strip = Image.new('RGBA', (16, 16 * 8))
    for f in range(8): strip.paste(fn(f), (0, 16 * f))
    save(strip, f'block/{name}_front_on')
    put(f'{A}/textures/block/{name}_front_on.png.mcmeta', {'animation': {'frametime': 5}})
cable = Image.new('RGBA', (16, 16)); px = cable.load()
for y in range(16):
    for x in range(16):
        v = (170, 236, 220, 178)[(x + y) % 4]; px[x, y] = (v, v, v, 255)
save(cable, 'block/cable')
coil = Image.new('RGBA', (16, 16)); d = ImageDraw.Draw(coil)
d.ellipse([1, 2, 13, 14], outline=(120, 120, 120, 255), width=1); d.ellipse([2, 3, 12, 13], outline=(235, 235, 235, 255), width=1)
d.ellipse([3, 4, 11, 12], outline=(190, 190, 190, 255), width=1); d.ellipse([4, 5, 10, 11], outline=(120, 120, 120, 255), width=1)
save(coil, 'item/cable')
plug = Image.new('RGBA', (16, 16)); d = ImageDraw.Draw(plug)
d.rectangle([11, 10, 14, 14], fill=(205, 214, 224, 255), outline=(96, 104, 116, 255)); d.line([(12, 14), (13, 14)], fill=(226, 182, 74, 255))
save(plug, 'item/cable_plug')

# ---- models ----
for name in ('router', 'switch'):
    for suffix in ('', '_on'):
        put(f'{A}/models/block/{name}{suffix}.json', {'parent': 'minecraft:block/orientable', 'textures': {
            'top': M + 'block/gear_top', 'front': f'{M}block/{name}_front{suffix}', 'side': M + 'block/gear_side'}})
    put(f'{A}/models/item/{name}.json', {'parent': f'{M}block/{name}_on'})
    put(f'{A}/blockstates/{name}.json', {'variants': {
        f'facing={f},lit={str(l).lower()}': {'model': f'{M}block/{name}' + ('_on' if l else ''), **({'y': y} if y else {})}
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for l in (False, True)}})
def box(a, b, faces): return {'from': a, 'to': b, 'faces': {f: {'texture': '#cable', 'tintindex': 0} for f in faces}}
ALL = ['north', 'south', 'east', 'west', 'up', 'down']
T = {'particle': M + 'block/cable', 'cable': M + 'block/cable'}
put(f'{A}/models/block/cable_core.json', {'parent': 'minecraft:block/block', 'textures': T, 'elements': [box([6] * 3, [10] * 3, ALL)]})
arm = box([6, 6, 0], [10, 10, 6], ['north', 'east', 'west', 'up', 'down'])
put(f'{A}/models/block/cable_arm.json', {'parent': 'minecraft:block/block', 'textures': T, 'elements': [arm]})
ROT = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
put(f'{A}/models/item/cable.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': M + 'item/cable', 'layer1': M + 'item/cable_plug'}})

lang = {'itemGroup.ccserverroom': 'CC: Server Room', 'block.ccserverroom.router': 'Router', 'block.ccserverroom.switch': 'Switch',
        'message.ccserverroom.offline': 'Offline: %s', 'message.ccserverroom.online': 'Online: %s',
        'message.ccserverroom.ports': 'Ports used: %s of %s', 'message.ccserverroom.no_port': ' - %s (no free port, add a switch)'}

# ---- recipes, loot, tags ----
def item(i): return {'item': i}
def tag(t): return {'tag': t}
def recipe(name, pattern, key, count=1, group=None):
    put(f'{D}/recipe/{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'redstone', **({'group': group} if group else {}),
        'pattern': pattern, 'key': key, 'result': {'id': M + name, 'count': count}})
def loot(name, functions=None):
    put(f'{D}/loot_table/blocks/{name}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'bonus_rolls': 0,
        'conditions': [{'condition': 'minecraft:survives_explosion'}],
        'entries': [{'type': 'minecraft:item', 'name': M + name, **({'functions': functions} if functions else {})}]}]})
for c in COLORS:
    name = f'{c}_ethernet_cable'
    lang[f'block.ccserverroom.{name}'] = c.replace('_', ' ').title() + ' Ethernet Cable'
    put(f'{A}/blockstates/{name}.json', {'multipart': [{'apply': {'model': M + 'block/cable_core'}}] + [
        {'when': {s: 'true'}, 'apply': {'model': M + 'block/cable_arm', **r}} for s, r in ROT.items()]})
    put(f'{A}/models/item/{name}.json', {'parent': M + 'item/cable'})
    recipe(name, ['WWW', 'CCC', 'WWW'], {'W': item(f'minecraft:{c}_wool'), 'C': tag('c:ingots/copper')}, 12, 'ethernet_cable')
    loot(name)
CABLE = tag(M + 'ethernet_cables')
recipe('switch', ['ICI', 'CRC', 'ICI'], {'I': tag('c:ingots/iron'), 'C': CABLE, 'R': tag('c:dusts/redstone')})
recipe('router', ['IGI', 'CPC', 'IGI'], {'I': tag('c:ingots/iron'), 'G': tag('c:ingots/gold'), 'C': CABLE, 'P': tag('computercraft:computer')})
loot('switch')
loot('router', [{'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:custom_name']}])
cables = [f'{M}{c}_ethernet_cable' for c in COLORS]
put(f'{D}/tags/item/ethernet_cables.json', {'values': cables})
put(f'{D}/tags/block/ethernet_cables.json', {'values': cables})
put(f'{D}/tags/block/network_devices.json', {'values': ['#computercraft:computer', '#computercraft:turtle']})
put(f'{R}/data/minecraft/tags/block/mineable/pickaxe.json', {'values': [M + 'router', M + 'switch']})
put(f'{A}/lang/en_us.json', lang)

sheet = Image.new('RGB', (16 * 6 * 12, 16 * 12), (140, 140, 140))
for i, n in enumerate(['block/router_front', 'block/switch_front', 'block/gear_side', 'block/gear_top', 'block/cable', 'item/cable']):
    im = Image.open(f'{A}/textures/{n}.png').convert('RGBA')
    if n == 'item/cable': im.alpha_composite(Image.open(f'{A}/textures/item/cable_plug.png'))
    if i < 2: im = Image.open(f'{A}/textures/{n}_on.png').crop((0, 0, 16, 16))
    im = im.resize((184, 184), 0); sheet.paste(im, (i * 192 + 4, 4), im)
os.makedirs('build', exist_ok=True); sheet.save('build/textures.png')
