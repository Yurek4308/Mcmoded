"""Перетворює знімки з перевірки в грі на картинки для docs. Запускає GitHub, коли в коміті є [pictures]."""
import glob, os
from PIL import Image
for f in glob.glob('pictures/alone/[0-9]*.png'):
    name = os.path.basename(f)[4:-4]
    if name not in ('guards', 'menu-shadow', 'menu-body', 'menu-weapon', 'flap', 'wings', 'shield-blocks', 'armor-and-shield', 'bind', 'swims-fast', 'swim', 'scout-marks-ore-and-chest', 'form', 'puddle', 'pocket', 'sword-on-the-bar', 'the-shadow-rebels', 'rebel-second-phase', 'rebel-third-phase', 'golden-eyes', 'menu-skills', 'jaws', 'dash-trail', 'swing-sword', 'swing-scythe', 'swing-spear', 'swing-gauntlets', 'claws', 'spears-in-flight', 'up-the-wall', 'along-the-ceiling', 'hangs-still', 'combo', 'high-armor', 'high-armor-back', 'dark-meditation', 'meditation-aside', 'menu-combos', 'own-claws', 'gauntlets-on', 'cloak-in-the-wind', 'wings-open', 'wings-beat', 'tp-winged-ready', 'tp-form-ready', 'to-the-nether', 'army', 'everything-off', 'rmb-sword-caught', 'rmb-sword-riposte', 'rmb-scythe-souls', 'rmb-dagger-mark', 'rmb-fists-charge', 'rmb-javelin-throw', 'rmb-bow-draw', 'look-bow-0-drawn', 'a-core-awakens', 'awake-to-the-brink', 'menu-awakened', 'rift-opens', 'rift-wave', 'rift-fight', 'rift-guardian', 'rift-closes', 'rift-compass'):
        continue
    Image.open(f).convert('RGB').resize((960, 540), Image.LANCZOS).save(f'docs/{name}.jpg', quality=86)
# Усі навички на одному аркуші
from PIL import ImageDraw
shots = sorted(glob.glob('pictures/alone/*-skill-*.png'))
sheet = Image.new('RGB', (6 * 320, max(1, -(-len(shots) // 6)) * 200), (14, 8, 24))
for i, f in enumerate(shots):
    im = Image.open(f).convert('RGB').resize((318, 179), Image.LANCZOS)
    sheet.paste(im, (i % 6 * 320 + 1, i // 6 * 200))
    ImageDraw.Draw(sheet).text((i % 6 * 320 + 6, i // 6 * 200 + 183), ' '.join(os.path.basename(f)[4:-4].split('-')[1:]), fill=(217, 196, 255))
if shots:
    sheet.save('docs/skills.jpg', quality=84)
# Плівки: рядок на кожен рух
clips = {}
for f in sorted(glob.glob('pictures/alone/film-*.png')):
    clips.setdefault('-'.join(os.path.basename(f).split('-')[1:-1]), []).append(f)
def gif(name, parts, crop):
    frames = []
    for part in parts:
        for n in sorted(clips):
            if n.split('-')[1].startswith(part):
                for f in clips[n]:
                    im = Image.open(f).convert('RGB')
                    w, h = im.size
                    im = im.crop((int(w * crop[0]), int(h * crop[1]), int(w * crop[2]), int(h * crop[3])))
                    frames.append(im.resize((400, round(400 * im.size[1] / im.size[0])), Image.LANCZOS))
    if not frames:
        return
    base = Image.new('RGB', (frames[0].size[0], frames[0].size[1] * 6))
    for i in range(6):
        base.paste(frames[i * (len(frames) - 1) // 5], (0, i * frames[0].size[1]))
    # Тінь займає мало місця в кадрі, тож без окремої смужки палітра забула б фіолетовий
    w, h = base.size
    tints = Image.new('RGB', (w, h + h // 2))
    tints.paste(base, (0, 0))
    for i in range(32):
        t = i / 31
        for row, c in enumerate(((12 + 100 * t, 6 + 44 * t, 26 + 190 * t), (40 + 175 * t, 20 + 160 * t, 80 + 175 * t), (60 + 190 * t, 12 + 50 * t, 8 + 40 * t))):
            tints.paste(tuple(int(v) for v in c), (w * i // 32, h + row * h // 6, w * (i + 1) // 32, h + (row + 1) * h // 6))
    pal = tints.quantize(192)
    frames = [f.quantize(palette=pal, dither=Image.Dither.NONE) for f in frames]
    frames[0].save('docs/' + name + '.gif', save_all=True, append_images=frames[1:], duration=50, loop=0, optimize=True)
gif('combat', ['tp_sword_', 'tp_scythe_', 'tp_fists_'], (.2, .1, .8, .84))
gif('own-eyes', ['fp_sword_', 'fp_scythe_', 'fp_fists_'], (0, 0, 1, 1))
# Зброя: рядок на вид, три покоління збоку і три з власних очей
kinds = ['dagger', 'sword', 'gauntlets', 'spear', 'javelin', 'bow', 'scythe']
sheet = Image.new('RGB', (6 * 262, 7 * 202), (14, 8, 24))
for row, kind in enumerate(kinds):
    for col in range(6):
        found = glob.glob(f'pictures/alone/*-look-{kind}-{col % 3}-{"tp" if col < 3 else "fp"}.png')
        if not found:
            continue
        im = Image.open(found[0]).convert('RGB')
        w, h = im.size
        im = im.crop((int(w * .3), int(h * .2), int(w * .7), int(h * .75))) if col < 3 else im.crop((int(w * .38), int(h * .3), w, h))
        sheet.paste(im.resize((260, 200), Image.LANCZOS), (col * 262, row * 202))
sheet.save('docs/looks.jpg', quality=88)
gif('specials', ['rmb_sword_', 'rmb_spear_pull', 'rmb_scythe_release', 'rmb_fists_', 'rmb_dagger_jump', 'rmb_javelin_'], (.12, .1, .88, .9))
gif('morph', ['morph_scythe_', 'morph_sword_', 'morph_spear_', 'morph_gauntlets_'], (.2, .1, .8, .84))
gif('rift', ['rift_opens', 'rift_wave', 'rift_fight', 'rift_guardian'], (0, 0, 1, 1))
for part in ('fp', 'tp', 'rmb', 'morph', 'rift', 'etc') if os.environ.get('FILM') == 'true' else ():
    mine = {n: f for n, f in clips.items() if n.split('-')[1].startswith(part + '_') or part == 'etc' and n.split('-')[1].split('_')[0] not in ('fp', 'tp', 'rmb', 'morph', 'rift')}
    if not mine:
        continue
    reel = Image.new('RGB', (12 * 250, max(1, len(mine)) * 190), (14, 8, 24))
    for row, (name, files) in enumerate(mine.items()):
        for col, f in enumerate(files[:12]):
            im = Image.open(f).convert('RGB')
            w, h = im.size
            if part not in ('fp', 'rmb', 'rift') and 'dark' not in name and 'side' not in name:
                im = im.crop((int(w * .24), int(h * .16), int(w * .76), int(h * .86)))
            im = im.resize((248, 172), Image.LANCZOS)
            reel.paste(im, (col * 250, row * 190))
        ImageDraw.Draw(reel).text((6, row * 190 + 174), name, fill=(217, 196, 255))
    reel.save('docs/film-' + part + '.jpg', quality=80)
for f in glob.glob('build/smoke/screenshots/*-wings.png')[:1]:
    Image.open(f).convert('RGB').resize((960, 540), Image.LANCZOS).save('docs/with-seasons-wings.jpg', quality=86)
