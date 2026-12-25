#!/bin/bash
# 단어 파일을 검사한다. 두 가지와 비교한다.
# - 이전 배포(가장 최근 v* 태그)의 단어 파일과 그림
# - 이미 내보낸 단어(main의 words/dist). 앱 배포 없이 단어만 내보낸 것은 태그에 없다.
set -euo pipefail
cd "$(dirname "$0")/.."

WORDS=words/data/words.json
DIST=words/dist
PICTURES=art/pictures
# CI처럼 얕게 받은 저장소에서만 얕게 받는다. 온전한 저장소에서 --depth를 쓰면 기록이 잘려 푸시가 막힌다.
TAG_DEPTH=()
MAIN_DEPTH=()
if [ "$(git rev-parse --is-shallow-repository)" = true ]; then TAG_DEPTH=(--depth=1); MAIN_DEPTH=(--depth=2); fi
git fetch --quiet "${TAG_DEPTH[@]}" origin '+refs/tags/v*:refs/tags/v*'
# 태그 푸시로 배포할 때는 지금 커밋의 태그를 뺀다.
TAG=$(git tag --list 'v*' --sort=-v:refname --no-contains HEAD | head -n 1)

ARGS=()
if [ -n "$TAG" ] && git cat-file -e "$TAG:$WORDS" 2>/dev/null; then
  PREVIOUS=$(mktemp)
  git show "$TAG:$WORDS" > "$PREVIOUS"
  ARGS+=("-PpreviousWords=$PREVIOUS")
  if git cat-file -e "$TAG:$PICTURES" 2>/dev/null; then
    BEFORE=$(mktemp -d)
    git archive "$TAG" "$PICTURES" | tar -x -C "$BEFORE"
    ARGS+=("-PpreviousPictures=$BEFORE/$PICTURES")
  fi
  echo "이전 배포: $TAG"
else
  echo "이전 배포에 단어 파일 없음(${TAG:-태그 없음})"
fi

# main에 병합된 뒤에 돌 때는 main이 자기 자신이므로 병합 전의 것과 비교한다.
git fetch --quiet "${MAIN_DEPTH[@]}" origin main
BASE=$(git rev-parse FETCH_HEAD)
if [ "$BASE" = "$(git rev-parse HEAD)" ]; then BASE=$(git rev-parse HEAD^); fi
if git cat-file -e "$BASE:$DIST/manifest.json" 2>/dev/null; then
  PUBLISHED=$(mktemp -d)
  git archive "$BASE" "$DIST" | tar -x -C "$PUBLISHED"
  ARGS+=("-PpreviousDist=$PUBLISHED/$DIST")
  echo "내보낸 단어: main의 $(git rev-parse --short "$BASE")"
else
  echo "내보낸 단어 없음"
fi
./gradlew :words:checkWords --console=plain "${ARGS[@]}"
