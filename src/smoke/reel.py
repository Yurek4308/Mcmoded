"""Складає плавні плівки з кадрів, знятих у грі: docs/reel-<назва>.webp. Запускає GitHub, коли в коміті є [reel]."""
import glob, os
from PIL import Image
clips = {}
for f in sorted(glob.glob('build/smoke/screenshots/reel-*.png')):
    name, per, n = os.path.basename(f)[5:-4].rsplit('-', 2)
    clips.setdefault((name, int(per)), []).append((int(n), f))
for (name, per), files in clips.items():
    frames, times = [], []
    for i, (n, f) in enumerate(files):
        im = Image.open(f).convert('RGB')
        if name[:2] in ('tp', 'mv', 'st', 'lb', 'hr', 'pk', 'lv'):  # гравець далеко: лишаємо середину
            w, h = im.size
            im = im.crop((int(w * .16), int(h * .2), int(w * .84), int(h * .88)))
        frames.append(im.resize((600, round(600 * im.size[1] / im.size[0])), Image.LANCZOS))
        after = files[i + 1][0] if i + 1 < len(files) else n + 1
        # Загублений кадр не пришвидшує плівку: попередній просто висить довше
        times.append(round(after * 50 / per) - round(n * 50 / per))
    path = f'docs/reel-{name}.webp'
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=times, loop=0, quality=64, method=4)
    print('SMOKE reel', name, len(frames), 'frames', os.path.getsize(path) // 1024, 'KB')
