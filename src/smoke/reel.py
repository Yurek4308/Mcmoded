"""Складає плавні плівки з кадрів, знятих у грі: docs/reel-<назва>.webp. Запускає GitHub, коли в коміті є [reel]."""
import glob, os, subprocess
from PIL import Image
clips = {}
for f in sorted(glob.glob('build/smoke/screenshots/reel-*.png')):
    name, per, n = os.path.basename(f)[5:-4].rsplit('-', 2)
    clips.setdefault((name, int(per)), []).append((int(n), f))
for (name, per), files in clips.items():
    fair = name.startswith(('fs', 'fc', 'fd', 'fe', 'fg', 'fh', 'fw', 'fk', 'fm', 'fr', 'fo', 'fb', 'fn', 'ft', 'fy'))
    if fair:  # для відео: звичайний mp4 у повній плавності; у README лишається тільки webp
        first = Image.open(files[0][1]).size
        out = subprocess.Popen(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', '854x480', '-r', str(20 * per), '-i', '-', '-c:v', 'libx264', '-crf', '24', '-preset', 'slow', '-pix_fmt', 'yuv420p', f'docs/film-{name}.mp4'], stdin=subprocess.PIPE)
        good = []
        for n, f in files:
            im = Image.open(f)
            if im.size != first:  # знімок для літопису міг підмінити кадр
                continue
            good.append((n, f))
            out.stdin.write(im.convert('RGB').resize((854, 480), Image.LANCZOS).tobytes())
        out.stdin.close()
        out.wait()
        files = good[::2] if per == 2 else good
    frames, times = [], []
    for i, (n, f) in enumerate(files):
        im = Image.open(f).convert('RGB')
        if name[:2] in ('tp', 'mv', 'st', 'lb', 'hr', 'pk', 'lv'):  # гравець далеко: лишаємо середину
            w, h = im.size
            im = im.crop((int(w * .16), int(h * .2), int(w * .84), int(h * .88)))
        wide = 854 if name[:2] == 'nw' else 640 if fair else 600
        frames.append(im.resize((wide, round(wide * im.size[1] / im.size[0])), Image.LANCZOS))
        after = files[i + 1][0] if i + 1 < len(files) else n + 1
        # Загублений кадр не пришвидшує плівку: попередній просто висить довше
        times.append(round(after * 50 / per) - round(n * 50 / per))
    path = f'docs/reel-{name}.webp'
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=times, loop=0, quality=80 if name[:2] == 'nw' else 52 if fair else 64, method=4)
    print('SMOKE reel', name, len(frames), 'frames', os.path.getsize(path) // 1024, 'KB')
