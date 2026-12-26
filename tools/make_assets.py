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

OFF = (30, 38, 34, 255); GREEN = (86, 240, 120, 255); DIM = (34, 110, 58, 255); BLUE = (92, 190, 255, 255)
def port(d, x, y, number, used, frame):
    """One Ethernet jack with its light: dark when empty, flickering green when something is plugged in."""
    d.rectangle([x, y + 1, x + 1, y + 3], fill=(12, 13, 16, 255)); d.point((x, y + 3), fill=(196, 160, 72, 255))
    # Each port has its own rhythm so they never blink together.
    busy = (0b11011101, 0b10110111, 0b01101110, 0b11101011, 0b10111010, 0b11010111, 0b01110111, 0b11101101)[number % 8]
    d.line([(x, y), (x + 1, y)], fill=OFF if number >= used else GREEN if busy >> frame & 1 else DIM)
def linked(d, pos, frame):
    """Blue light in the bottom corner: steady, with a quick blink, while the network is up."""
    d.point(pos, fill=OFF if frame is None else (38, 92, 140, 255) if frame == 5 else BLUE)
def switch(frame, used=0):
    im = SW.copy(); d = ImageDraw.Draw(im)
    for n in range(8): port(d, 2 + n % 4 * 3, 3 + n // 4 * 6, n, used, frame or 0)
    linked(d, (14, 14), frame)
    return im
def router(frame, used=0):
    im = RT.copy(); d = ImageDraw.Draw(im)
    d.rectangle([2, 3, 13, 7], fill=(14, 18, 24, 255))
    if frame is not None:
        pts = [6, 5, 6, 4, 5, 4, 6, 5]
        for i in range(10): d.point((3 + i, pts[(i + frame) % 8]), fill=BLUE)
    for n in range(4): port(d, 2 + n * 3, 10, n, used, frame or 0)
    linked(d, (14, 14), frame)
    return im
SW, RT = case(), case((40, 46, 62))
GEAR = {'switch': (switch, 8), 'router': (router, 4)}
for name, (fn, ports) in GEAR.items():
    save(fn(None), f'block/{name}_front')
    for used in range(ports + 1):
        strip = Image.new('RGBA', (16, 16 * 8))
        for f in range(8): strip.paste(fn(f, used), (0, 16 * f))
        save(strip, f'block/{name}_front_{used}')
        put(f'{A}/textures/block/{name}_front_{used}.png.mcmeta', {'animation': {'frametime': 3}})
# PoE switch: like the switch, with an amber power stripe in the other bottom corner.
AMBER = (255, 184, 60, 255)
PW = case((58, 50, 46))
def poe(frame, used, powered):
    im = PW.copy(); d = ImageDraw.Draw(im)
    for n in range(8): port(d, 2 + n % 4 * 3, 3 + n // 4 * 6, n, used, frame or 0)
    linked(d, (14, 14), frame)
    d.line([(2, 14), (5, 14)], fill=AMBER if powered else (66, 48, 26, 255))
    return im
for powered in (False, True):
    tail = '_powered' if powered else ''
    save(poe(None, 0, powered), f'block/poe_switch_front{tail}')
    for used in range(9):
        strip = Image.new('RGBA', (16, 16 * 8))
        for f in range(8): strip.paste(poe(f, used, powered), (0, 16 * f))
        save(strip, f'block/poe_switch_front_{used}{tail}')
        put(f'{A}/textures/block/poe_switch_front_{used}{tail}.png.mcmeta', {'animation': {'frametime': 3}})

# Smart plug: a round outlet with a ring light. Green works, amber needs attention, dark is off.
def plug(ring):
    im = Image.new('RGBA', (16, 16), (222, 226, 232, 255)); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 12], outline=(190, 196, 206, 255)); d.line([(4, 3), (12, 3)], fill=(244, 246, 250, 255))
    d.rectangle([5, 5, 10, 10], fill=(238, 241, 245, 255))
    d.line([(5, 4), (10, 4)], fill=ring); d.line([(5, 11), (10, 11)], fill=ring)
    d.line([(4, 5), (4, 10)], fill=ring); d.line([(11, 5), (11, 10)], fill=ring)
    d.line([(6, 6), (6, 8)], fill=(70, 76, 88, 255)); d.line([(9, 6), (9, 8)], fill=(70, 76, 88, 255))
    d.line([(7, 10), (8, 10)], fill=(70, 76, 88, 255))
    return im
PLUG_LIGHTS = {'off': (150, 156, 168, 255), 'on': (60, 205, 110, 255), 'problem': (240, 160, 40, 255)}
for light, ring in PLUG_LIGHTS.items(): save(plug(ring), f'block/smart_plug_{light}')

# Quest reader: an open book whose lines light up one after another.
QR = case((60, 46, 38))
def reader(frame):
    im = QR.copy(); d = ImageDraw.Draw(im); on = frame is not None
    d.rectangle([2, 3, 13, 12], fill=(22, 17, 15, 255))
    page = (236, 222, 184, 255) if on else (92, 84, 70, 255); shade = (206, 188, 146, 255) if on else (76, 69, 58, 255)
    d.rectangle([3, 5, 7, 10], fill=page); d.rectangle([8, 5, 12, 10], fill=page)
    d.line([(4, 4), (6, 4)], fill=page); d.line([(9, 4), (11, 4)], fill=page)
    d.line([(7, 5), (7, 11)], fill=shade); d.line([(8, 5), (8, 11)], fill=shade)
    for i, (x, y) in enumerate([(4, 6), (4, 8), (9, 6), (9, 8)]):
        ink = (72, 64, 54, 255) if not on else (60, 170, 90, 255) if frame % 8 // 2 >= i else (150, 134, 104, 255)
        d.line([(x, y), (x + 2, y)], fill=ink)
    linked(d, (14, 14), frame)
    return im
save(reader(None), 'block/quest_reader_front')
strip = Image.new('RGBA', (16, 16 * 8))
for f in range(8): strip.paste(reader(f), (0, 16 * f))
save(strip, 'block/quest_reader_front_on'); put(f'{A}/textures/block/quest_reader_front_on.png.mcmeta', {'animation': {'frametime': 6}})

# AE2 gateway: a crystal between a data arrow and a storage arrow.
def gateway(frame):
    im = GW.copy(); d = ImageDraw.Draw(im); on = frame is not None
    d.rectangle([2, 3, 13, 12], fill=(16, 15, 24, 255))
    core = [(168, 112, 240), (184, 134, 248), (204, 164, 255), (184, 134, 248)][frame % 8 // 2] if on else (52, 46, 66)
    for y, half in zip(range(4, 12), (0, 1, 2, 2, 2, 2, 1, 0)): d.line([(7 - half, y), (8 + half, y)], fill=core + (255,))
    if on: d.line([(6, 6), (7, 5)], fill=(240, 226, 255, 255))
    arrow = lambda x, tip, color: (d.line([(x, 7), (x + 1, 7)], fill=color), d.line([(x, 8), (x + 1, 8)], fill=color), d.point([(tip, 6), (tip, 9)], fill=color))
    arrow(3, 4, OFF if not on else BLUE if frame % 8 < 5 else (38, 92, 140, 255))
    arrow(11, 11, OFF if not on else GREEN if (frame + 4) % 8 < 5 else DIM)
    linked(d, (14, 14), frame)
    return im
GW = case((52, 48, 66)); save(gateway(None), 'block/ae2_gateway_front')
strip = Image.new('RGBA', (16, 16 * 8))
for f in range(8): strip.paste(gateway(f), (0, 16 * f))
save(strip, 'block/ae2_gateway_front_on'); put(f'{A}/textures/block/ae2_gateway_front_on.png.mcmeta', {'animation': {'frametime': 4}})

# Access point: a light panel with three arcs that ripple outward.
def arcs(d, cx, cy, frame, on, off):
    for i, pts in enumerate(([(0, 0)], [(-2, -1), (-1, -2), (0, -2), (1, -2), (2, -1)], [(-4, -2), (-3, -3), (-2, -4), (-1, -4), (0, -4), (1, -4), (2, -4), (3, -3), (4, -2)])):
        color = off if frame is None else on if (frame - i) % 8 < 5 else tuple((a + b) // 2 for a, b in zip(on, off))
        for x, y in pts: d.point((cx + x, cy + y), fill=color)
def panel(frame):
    im = Image.new('RGBA', (16, 16), (222, 226, 232, 255)); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 12], outline=(190, 196, 206, 255)); d.line([(4, 3), (12, 3)], fill=(244, 246, 250, 255))
    arcs(d, 7, 9, frame, (40, 150, 235, 255), (176, 182, 192, 255))
    d.line([(6, 11), (8, 11)], fill=(176, 182, 192, 255) if frame is None else (60, 205, 110, 255))
    return im
save(panel(None), 'block/access_point')
strip = Image.new('RGBA', (16, 16 * 8))
for f in range(8): strip.paste(panel(f), (0, 16 * f))
save(strip, 'block/access_point_on'); put(f'{A}/textures/block/access_point_on.png.mcmeta', {'animation': {'frametime': 4}})
edge = Image.new('RGBA', (16, 16), (204, 209, 217, 255)); ImageDraw.Draw(edge).line([(0, 13), (15, 13)], fill=(168, 174, 184, 255))
save(edge, 'block/access_point_side')
card = Image.new('RGBA', (16, 16)); d = ImageDraw.Draw(card)
d.rectangle([2, 3, 13, 11], fill=(34, 112, 74, 255), outline=(20, 72, 48, 255))
for x in range(4, 12, 2): d.line([(x, 12), (x, 13)], fill=(226, 182, 74, 255))
arcs(d, 7, 9, 0, (236, 244, 250, 255), (236, 244, 250, 255))
save(card, 'item/wifi_card')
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
for name, (fn, ports) in GEAR.items():
    for suffix in [''] + [f'_{n}' for n in range(ports + 1)]:
        put(f'{A}/models/block/{name}{suffix}.json', {'parent': 'minecraft:block/orientable', 'textures': {
            'top': M + 'block/gear_top', 'front': f'{M}block/{name}_front{suffix}', 'side': M + 'block/gear_side'}})
    put(f'{A}/models/item/{name}.json', {'parent': f'{M}block/{name}_{ports}'})
    put(f'{A}/blockstates/{name}.json', {'variants': {
        f'facing={f},lit={str(l).lower()},ports={n}': {'model': f'{M}block/{name}' + (f'_{n}' if l else ''), **({'y': y} if y else {})}
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for l in (False, True) for n in range(ports + 1)}})
for name in ('ae2_gateway', 'quest_reader'):
    for on in ('', '_on'):
        put(f'{A}/models/block/{name}{on}.json', {'parent': 'minecraft:block/orientable', 'textures': {
            'top': M + 'block/gear_top', 'front': f'{M}block/{name}_front{on}', 'side': M + 'block/gear_side'}})
    put(f'{A}/models/item/{name}.json', {'parent': f'{M}block/{name}_on'})
    put(f'{A}/blockstates/{name}.json', {'variants': {
        f'facing={f},lit={str(l).lower()}': {'model': f'{M}block/{name}' + ('_on' if l else ''), **({'y': y} if y else {})}
        for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for l in (False, True)}})
for tail in ('', '_powered'):
    for n in [''] + [f'_{n}' for n in range(9)]:
        put(f'{A}/models/block/poe_switch{n}{tail}.json', {'parent': 'minecraft:block/orientable', 'textures': {
            'top': M + 'block/gear_top', 'front': f'{M}block/poe_switch_front{n}{tail}', 'side': M + 'block/gear_side'}})
put(f'{A}/models/item/poe_switch.json', {'parent': M + 'block/poe_switch_8_powered'})
put(f'{A}/blockstates/poe_switch.json', {'variants': {
    f'facing={f},lit={str(l).lower()},ports={n},powered={str(p).lower()}':
        {'model': f'{M}block/poe_switch' + (f'_{n}' if l else '') + ('_powered' if p else ''), **({'y': y} if y else {})}
    for f, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for l in (False, True) for n in range(9) for p in (False, True)}})
def box(a, b, faces): return {'from': a, 'to': b, 'faces': {f: {'texture': '#cable', 'tintindex': 0} for f in faces}}
ALL = ['north', 'south', 'east', 'west', 'up', 'down']
T = {'particle': M + 'block/cable', 'cable': M + 'block/cable'}
put(f'{A}/models/block/cable_core.json', {'parent': 'minecraft:block/block', 'textures': T, 'elements': [box([6] * 3, [10] * 3, ALL)]})
arm = box([6, 6, 0], [10, 10, 6], ['north', 'east', 'west', 'up', 'down'])
put(f'{A}/models/block/cable_arm.json', {'parent': 'minecraft:block/block', 'textures': T, 'elements': [arm]})
ROT = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
SURF = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'west': {'x': 90, 'y': 270}, 'east': {'x': 90, 'y': 90}}
def panel_model(tex, turn):
    f = {s: {'texture': '#side', 'uv': [3, 13, 13, 16]} for s in ('north', 'south', 'east', 'west')}
    front = {'texture': '#front', 'uv': [3, 3, 13, 13], **({'rotation': turn} if turn else {})}
    return {'parent': 'minecraft:block/block', 'textures': {'particle': M + 'block/access_point_side', 'side': M + 'block/access_point_side', 'front': M + tex},
            'elements': [{'from': [3, 0, 3], 'to': [13, 3, 13], 'faces': {**f, 'up': front, 'down': {'texture': '#side', 'uv': [3, 3, 13, 13]}}}]}
for on in ('', '_on'):
    put(f'{A}/models/block/access_point{on}.json', panel_model('block/access_point' + on, 0))
    put(f'{A}/models/block/access_point_wall{on}.json', panel_model('block/access_point' + on, 180))
# Cable from the side bends down into the edge of the panel, so it never covers the front.
def spin(p, side):
    x, y, z = p
    return {'north': [x, y, z], 'south': [16 - x, y, 16 - z], 'east': [16 - z, y, x], 'west': [z, y, 16 - x]}[side]
def bent(side):
    out = []
    for a, b in (([6, 6, 0], [10, 10, 3]), ([6, 0, 0], [10, 6, 3])):
        a, b = spin(a, side), spin(b, side)
        out.append(box([min(u, v) for u, v in zip(a, b)], [max(u, v) for u, v in zip(a, b)], ALL))
    return out
for side in ('north', 'south', 'east', 'west'):
    put(f'{A}/models/block/access_point_cable_{side}.json', {'parent': 'minecraft:block/block', 'textures': T, 'elements': bent(side)})
put(f'{A}/models/block/access_point_cable_up.json', {'parent': 'minecraft:block/block', 'textures': T, 'elements': [box([6, 3, 6], [10, 16, 10], ALL)]})
def turned(side, r):
    """Where a side of the upright model ends up after a blockstate rotation."""
    for _ in range(r.get('x', 0) // 90): side = {'up': 'north', 'north': 'down', 'down': 'south', 'south': 'up'}.get(side, side)
    for _ in range(r.get('y', 0) // 90): side = {'north': 'east', 'east': 'south', 'south': 'west', 'west': 'north'}.get(side, side)
    return side
put(f'{A}/models/item/access_point.json', {'parent': M + 'block/access_point_on', 'display': {'gui': {'rotation': [60, 45, 0], 'translation': [0, 4, 0], 'scale': [1, 1, 1]}}})
for light in PLUG_LIGHTS:
    put(f'{A}/models/block/smart_plug_{light}.json', panel_model('block/smart_plug_' + light, 0))
    put(f'{A}/models/block/smart_plug_wall_{light}.json', panel_model('block/smart_plug_' + light, 180))
put(f'{A}/models/item/smart_plug.json', {'parent': M + 'block/smart_plug_on', 'display': {'gui': {'rotation': [60, 45, 0], 'translation': [0, 4, 0], 'scale': [1, 1, 1]}}})
put(f'{A}/blockstates/smart_plug.json', {'multipart':
    [{'when': {'facing': f, 'light': l}, 'apply': {'model': M + 'block/smart_plug_' + ('' if f in ('up', 'down') else 'wall_') + l, **r}}
     for f, r in SURF.items() for l in PLUG_LIGHTS]
    + [{'when': {'facing': f, turned(s, r): 'true'}, 'apply': {'model': f'{M}block/access_point_cable_{s}', **r}}
       for f, r in SURF.items() for s in ('up', 'north', 'south', 'east', 'west')]})
put(f'{A}/models/item/wifi_card.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': M + 'item/wifi_card'}})
put(f'{A}/blockstates/access_point.json', {'multipart':
    [{'when': {'facing': f, 'lit': l}, 'apply': {'model': M + 'block/access_point' + ('' if f in ('up', 'down') else '_wall') + ('_on' if l == 'true' else ''), **r}}
     for f, r in SURF.items() for l in ('false', 'true')]
    + [{'when': {'facing': f, turned(s, r): 'true'}, 'apply': {'model': f'{M}block/access_point_cable_{s}', **r}}
       for f, r in SURF.items() for s in ('up', 'north', 'south', 'east', 'west')]})
put(f'{A}/models/item/cable.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': M + 'item/cable', 'layer1': M + 'item/cable_plug'}})

lang = {'itemGroup.ccserverroom': 'CC: Server Room', 'block.ccserverroom.router': 'Router', 'block.ccserverroom.switch': 'Switch',
        'block.ccserverroom.access_point': 'Access Point', 'item.ccserverroom.wifi_card': 'WiFi Card',
        'upgrade.ccserverroom.wifi_card.adjective': 'WiFi', 'message.ccserverroom.range': 'WiFi range: %s blocks',
        'block.ccserverroom.poe_switch': 'PoE Switch', 'block.ccserverroom.smart_plug': 'Smart Plug',
        'message.ccserverroom.poe': 'Power stored: %s of %s FE', 'message.ccserverroom.plug_on': '%s is on',
        'message.ccserverroom.plug_off': '%s is off', 'message.ccserverroom.plug_problem': 'Problem: %s',
        'block.ccserverroom.ae2_gateway': 'AE2 Gateway', 'block.ccserverroom.quest_reader': 'Quest Reader',
        'message.ccserverroom.quests_online': 'Quests: %s of %s done', 'message.ccserverroom.quests_offline': 'Quests: %s', 'message.ccserverroom.ae2_online': 'AE2: connected, %s types stored',
        'message.ccserverroom.ae2_offline': 'AE2: %s', 'message.ccserverroom.block_no_port': 'This block has no free port. Add a switch.',
        'message.ccserverroom.access_points': 'Access points: %s', 'message.ccserverroom.wifi_device': ' - %s (WiFi %s%%)',
        'message.ccserverroom.offline': 'Offline: %s', 'message.ccserverroom.online': 'Online: %s',
        'message.ccserverroom.ports': 'Ports used: %s of %s', 'message.ccserverroom.ports_here': 'Ports used on this one: %s of %s', 'message.ccserverroom.no_port': ' - %s (no free port, add a switch)'}

# ---- recipes, loot, tags ----
def item(i): return {'item': i}
def tag(t): return {'tag': t}
IF_AE2 = {'neoforge:conditions': [{'type': 'neoforge:mod_loaded', 'modid': 'ae2'}]}
IF_QUESTS = {'neoforge:conditions': [{'type': 'neoforge:mod_loaded', 'modid': 'ftbquests'}]}
def recipe(name, pattern, key, count=1, group=None, extra={}):
    put(f'{D}/recipe/{name}.json', {**extra, 'type': 'minecraft:crafting_shaped', 'category': 'redstone', **({'group': group} if group else {}),
        'pattern': pattern, 'key': key, 'result': {'id': M + name, 'count': count}})
def loot(name, functions=None, extra={}):
    put(f'{D}/loot_table/blocks/{name}.json', {**extra, 'type': 'minecraft:block', 'pools': [{'rolls': 1, 'bonus_rolls': 0,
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
MODEM = [item('computercraft:wireless_modem_normal'), item('computercraft:wireless_modem_advanced')]
recipe('access_point', ['IMI', 'ICI'], {'I': tag('c:ingots/iron'), 'M': MODEM, 'C': CABLE})
recipe('wifi_card', ['MGC'], {'M': MODEM, 'G': tag('c:ingots/gold'), 'C': CABLE})
loot('access_point')
recipe('poe_switch', ['RGR', 'GSG', 'RGR'], {'R': tag('c:dusts/redstone'), 'G': tag('c:ingots/gold'), 'S': item(M + 'switch')})
recipe('smart_plug', [' T ', 'IEI', ' C '], {'T': item('minecraft:redstone_torch'), 'I': tag('c:ingots/iron'), 'E': CABLE, 'C': tag('c:ingots/copper')}, 2)
loot('poe_switch')
loot('smart_plug', [{'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:custom_name']}])
recipe('ae2_gateway', ['PIP', ' S '], {'P': item('ae2:engineering_processor'), 'I': item('ae2:interface'), 'S': item(M + 'switch')}, extra=IF_AE2)
loot('ae2_gateway', extra=IF_AE2)
recipe('quest_reader', [' B ', 'CPC'], {'B': item('minecraft:book'), 'C': CABLE, 'P': tag('computercraft:computer')}, extra=IF_QUESTS)
loot('quest_reader', extra=IF_QUESTS)
for kind in ('turtle', 'pocket'):
    put(f'{D}/computercraft/{kind}_upgrade/wifi_card.json', {'type': M + 'wifi_card', 'item': M + 'wifi_card'})
loot('router', [{'function': 'minecraft:copy_components', 'source': 'block_entity', 'include': ['minecraft:custom_name']}])
cables = [f'{M}{c}_ethernet_cable' for c in COLORS]
put(f'{D}/tags/item/ethernet_cables.json', {'values': cables})
put(f'{D}/tags/block/ethernet_cables.json', {'values': cables})
put(f'{D}/tags/block/network_devices.json', {'values': ['#computercraft:computer', '#computercraft:turtle']})
put(f'{R}/data/minecraft/tags/block/mineable/pickaxe.json', {'values': [M + 'router', M + 'switch', M + 'access_point', M + 'poe_switch', M + 'smart_plug', {'id': M + 'ae2_gateway', 'required': False}, {'id': M + 'quest_reader', 'required': False}]})
put(f'{A}/lang/en_us.json', lang)

sheet = Image.new('RGB', (16 * 12 * 15, 16 * 12), (140, 140, 140))
for i, (n, f) in enumerate([('switch_front', 0), ('switch_front_1', 0), ('switch_front_5', 2), ('switch_front_8', 0), ('router_front_2', 0), ('access_point_on', 4), ('ae2_gateway_front_on', 0), ('poe_switch_front', 0), ('poe_switch_front_5_powered', 0), ('smart_plug_on', 0), ('smart_plug_problem', 0), ('smart_plug_off', 0), ('quest_reader_front', 0), ('quest_reader_front_on', 4)]):
    im = Image.open(f'{A}/textures/block/{n}.png').crop((0, 16 * f, 16, 16 * f + 16)).resize((184, 184), 0); sheet.paste(im, (i * 192 + 4, 4))
im = Image.open(f'{A}/textures/item/wifi_card.png').resize((184, 184), 0); sheet.paste(im, (14 * 192 + 4, 4), im)
os.makedirs('build', exist_ok=True); sheet.save('build/textures.png')
