#!/bin/bash
# Плівки й контрольні аркуші йдуть в окрему гілку з одним-єдиним комітом: щоразу новим, щоб історія репозиторію не росла.
set -e
rm -rf /tmp/hand && mkdir -p /tmp/hand
for f in "$@"; do
  [ -f "$f" ] || continue
  git ls-files --error-unmatch "$f" >/dev/null 2>&1 && git diff --quiet -- "$f" && continue # лежало тут і до цього
  cp "$f" /tmp/hand/
done
cp smoke.log /tmp/hand/ 2>/dev/null || true
url=$(git remote get-url origin); auth=$(git config --get-regexp 'http\..*\.extraheader' | head -1 | cut -d' ' -f2- || true)
cd /tmp/hand && git init -q -b shadow-self-films
git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
git add -A && git commit -qm "Films of $GITHUB_SHA"
git -c http.extraheader="$auth" push -qf "$url" shadow-self-films
ls -la /tmp/hand | head -60
