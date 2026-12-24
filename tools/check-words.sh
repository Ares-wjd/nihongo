#!/bin/bash
# 단어 파일을 검사한다. 이전 배포(가장 최근 v* 태그)에 단어 파일이 있으면 고유 번호가 그대로인지, 바뀐 뜻과 읽기에 정정이 있는지도 비교한다.
set -euo pipefail
cd "$(dirname "$0")/.."

WORDS=words/data/words.json
# CI처럼 얕게 받은 저장소에서만 얕게 받는다. 온전한 저장소에서 --depth를 쓰면 기록이 잘려 푸시가 막힌다.
DEPTH=()
if [ "$(git rev-parse --is-shallow-repository)" = true ]; then DEPTH=(--depth=1); fi
git fetch --quiet "${DEPTH[@]}" origin '+refs/tags/v*:refs/tags/v*'
# 태그 푸시로 배포할 때는 지금 커밋의 태그를 뺀다.
TAG=$(git tag --list 'v*' --sort=-v:refname --no-contains HEAD | head -n 1)

ARGS=()
if [ -n "$TAG" ] && git cat-file -e "$TAG:$WORDS" 2>/dev/null; then
  PREVIOUS=$(mktemp)
  git show "$TAG:$WORDS" > "$PREVIOUS"
  ARGS+=("-PpreviousWords=$PREVIOUS")
  echo "이전 배포: $TAG"
else
  echo "이전 배포에 단어 파일 없음(${TAG:-태그 없음})"
fi
./gradlew :words:checkWords --console=plain "${ARGS[@]}"
