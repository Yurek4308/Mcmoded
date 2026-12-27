"""Перетворює знімки з перевірки в грі на картинки для docs. Запускає GitHub, коли в коміті є [pictures]."""
import glob, os
from PIL import Image
for f in glob.glob('pictures/alone/[0-9]*.png'):
    name = os.path.basename(f)[4:-4]
    if name not in ('my-part-of-the-book', 'guards', 'menu-shadow', 'menu-body', 'menu-weapon', 'flap', 'wings', 'shield-blocks', 'armor-and-shield', 'bind', 'swims-fast', 'swim', 'scout-marks-ore-and-chest', 'form', 'puddle', 'pocket', 'sword-on-the-bar', 'the-shadow-rebels', 'rebel-second-phase', 'rebel-third-phase', 'golden-eyes', 'menu-skills', 'jaws', 'dash-trail', 'swing-sword', 'swing-scythe', 'swing-spear', 'swing-gauntlets', 'claws', 'spears-in-flight', 'up-the-wall', 'along-the-ceiling', 'hangs-still', 'combo', 'high-armor', 'high-armor-back', 'dark-meditation', 'meditation-aside', 'menu-combos', 'menu-moves', 'own-claws', 'gauntlets-on', 'cloak-in-the-wind', 'wings-open', 'wings-beat', 'tp-winged-ready', 'tp-form-ready', 'to-the-nether', 'army', 'everything-off', 'rmb-sword-caught', 'rmb-sword-riposte', 'rmb-scythe-souls', 'rmb-dagger-mark', 'rmb-fists-charge', 'rmb-javelin-throw', 'rmb-bow-draw', 'look-bow-0-drawn', 'a-core-awakens', 'awake-to-the-brink', 'menu-awakened', 'rift-opens', 'rift-wave', 'rift-fight', 'rift-guardian', 'rift-closes', 'rift-compass', 'a-new-shadow', 'first-scout', 'the-path-in-the-menu', 'chronicle', 'chronicle-locked-page', 'chronicle-drop', 'chronicle-veres', 'chronicle-rebel', 'chronicle-lord', 'chronicle-winter', 'chronicle-rhyme', 'chronicle-beast-deer', 'chronicle-beast_deer', 'chronicle-depth', 'half-a-turn', 'up-leads-to-the-contents', 'the-living-ones', 'clear-1', 'the-well-of-the-day', 'a-gift', 'it-grows', 'something-of-mine', 'counting-on-one-foot', 'it-dances', 'a-flower-for-a-deer', 'the-shadow-says-hello', 'a-level-brings-a-page', 'torn-page', 'shrine-stands', 'to-the-well', 'drink-from-the-well', 'the-shadow-is-afraid', 'lord-speaks', 'the-path-halfway', 'achievements'):
        continue
    Image.open(f).convert('RGB').resize((960, 540), Image.LANCZOS).save(f'docs/{name}.jpg', quality=86)
bags = sorted(glob.glob('pictures/alone/*-bag-[0-2].png'))
if bags and os.environ.get('FILM') == 'true':
    row = Image.new('RGB', (len(bags) * 854, 480))
    for i, f in enumerate(bags):
        row.paste(Image.open(f).convert('RGB'), (i * 854, 0))
    row.save('docs/film-bags.jpg', quality=90)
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
# Зброя: рядок на вид, стовпчик на покоління
kinds = ['dagger', 'sword', 'gauntlets', 'spear', 'javelin', 'bow', 'scythe', 'chain']
fonts = [f for f in glob.glob('/usr/share/fonts/**/*.ttf', recursive=True) if 'DejaVuSans-Bold.' in f or 'LiberationSans-Bold.' in f]
sheet, any_look = Image.new('RGB', (3 * 322, 30 + len(kinds) * 202), (14, 8, 24)), False
if fonts:
    from PIL import ImageFont
    for col, (text, tint) in enumerate((('Чорне вістря', (181, 138, 255)), ('Хижак, з 20 рівня', (255, 116, 128)), ('Гнів, з 40 рівня', (255, 190, 92)))):
        ImageDraw.Draw(sheet).text((col * 322 + 161, 15), text, fill=tint, font=ImageFont.truetype(fonts[0], 17), anchor='mm')
for row, kind in enumerate(kinds):
    for col in range(3):
        found = glob.glob(f'pictures/alone/*-look-{kind}-{col}.png')
        if not found:
            continue
        any_look = True
        im = Image.open(found[0]).convert('RGB')
        w, h = im.size
        im = im.crop((int(w * (.12 if kind == 'gauntlets' else .36)), int(h * .2), int(w * (.88 if kind == 'gauntlets' else .92)), h))
        k = max(320 / im.size[0], 200 / im.size[1])
        im = im.resize((round(im.size[0] * k), round(im.size[1] * k)), Image.LANCZOS)
        left, top = (im.size[0] - 320) // 2, im.size[1] - 200
        sheet.paste(im.crop((left, top, left + 320, top + 200)), (col * 322, 30 + row * 202))
if any_look:
    sheet.save('docs/looks.jpg', quality=88)
gif('specials', ['rmb_sword_', 'rmb_spear_pull', 'rmb_scythe_release', 'rmb_fists_', 'rmb_dagger_jump', 'rmb_javelin_'], (.12, .1, .88, .9))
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
from PIL import ImageOps
# Коміт зі словом [show]: усі знімки перевірки на аркушах, щоб роздивитися
if os.environ.get('SHOW') == 'true':
    shots = sorted(glob.glob('pictures/alone/[0-9]*.png'))
    for n in range(0, len(shots), 6):
        page = Image.new('RGB', (2 * 856, 3 * 500), (14, 8, 24))
        for i, f in enumerate(shots[n:n + 6]):
            page.paste(ImageOps.pad(Image.open(f).convert('RGB'), (854, 480)), (i % 2 * 856, i // 2 * 500))
            ImageDraw.Draw(page).text((i % 2 * 856 + 6, i // 2 * 500 + 484), os.path.basename(f), fill=(217, 196, 255))
        page.save(f'docs/check-{n // 6:02d}.jpg', quality=88)
# Лад у docs: лишається тільки те, що показує README; решту плівок щоразу можна зняти наново
if os.environ.get('FILM') != 'true':
    text = open('README.md', encoding='utf-8').read()
    for f in glob.glob('docs/*'):
        if os.path.basename(f) not in text and not (os.environ.get('SHOW') == 'true' and '/check-' in f):
            os.remove(f)
