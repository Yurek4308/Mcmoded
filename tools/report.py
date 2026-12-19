"""Shows the important lines of a build log on the summary page of the run: python3 tools/report.py <title> <level> <log>..."""
import re
import sys

title, level, logs = sys.argv[1], sys.argv[2], sys.argv[3:]
GOOD = re.compile(r'SMOKE|error: |^\s+symbol:|^\s+location:|went wrong|Caused by|Exception|AssertionError|GameTestAssert|failed!|should |expected .* but|'
                  r'yurek4308.*\.java:\d+|(WARN|ERROR)|Description:|Could not|translated|shader|GLSL|taught')
BAD = re.compile(r'flite|narrator|text2speech|No data fixer|yggdrasil|Failed to (retrieve|fetch) (profile|user)|RealmsClient|'
                 r'Ignoring chunk|othermod:|event: minecraft:|RTKit|server.properties|eula.txt|GraphicsAdapterProbe|XDG_SESSION|^\s+(fabric-|- )|Force-disabling|mods.toml|rule .mixin|Can.t keep up|SSLHandshake', re.I)
lines, seen = [], set()
for log in logs:
    try:
        text = open(log, encoding='utf-8', errors='replace').read().splitlines()
    except OSError:
        continue
    for line in text:
        line = re.sub(r'^\[[\d:]+\] ', '', line).replace('/home/runner/work/Mcmoded/Mcmoded/', '')
        if GOOD.search(line) and not BAD.search(line) and line not in seen:
            seen.add(line)
            lines.append(line[:260])
size = max(12, -(-len(lines) // 9))
lines = lines[-size * 9:]
for start in range(0, len(lines), size):
    part = '%0A'.join(line.replace('%', '%25') for line in lines[start:start + size])
    print(f'::{level} title={title}::{part}')
