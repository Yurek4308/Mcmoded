#!/bin/bash
# Плівки й контрольні аркуші йдуть в окрему гілку з одним-єдиним комітом: щоразу новим, щоб історія репозиторію не росла.
# Кожен запуск у своїй теці, і тримаються лише останні чотири: паралельні запуски не затирають один одного.
set -e
own=${GITHUB_SHA:0:8}
rm -rf /tmp/hand && mkdir -p /tmp/hand/$own
for f in "$@"; do
  [ -f "$f" ] || continue
  git ls-files --error-unmatch "$f" >/dev/null 2>&1 && git diff --quiet -- "$f" && continue # лежало тут і до цього
  cp "$f" /tmp/hand/$own/
done
cp smoke.log /tmp/hand/$own/ 2>/dev/null || true
url=$(git remote get-url origin); auth=$(git config --get-regexp 'http\..*\.extraheader' | head -1 | cut -d' ' -f2- || true)
cd /tmp/hand && git init -q -b shadow-self-films
git config user.name 'github-actions[bot]'
git config user.email '41898282+github-actions[bot]@users.noreply.github.com'
if git -c http.extraheader="$auth" fetch -q --depth 1 "$url" shadow-self-films; then
  git show FETCH_HEAD:order 2>/dev/null | grep -v "^$own$" | tail -3 > order || true
  while read -r old; do git archive FETCH_HEAD "$old" 2>/dev/null | tar x || true; done < order
fi
echo "$own" >> order
git add -A && git commit -qm "Films of $GITHUB_SHA"
git -c http.extraheader="$auth" push -qf "$url" shadow-self-films
ls -la /tmp/hand/$own | head -60
