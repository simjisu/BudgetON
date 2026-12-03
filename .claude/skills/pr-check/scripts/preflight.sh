#!/usr/bin/env bash
# pr-check preflight — 읽기 전용 점검. 아무것도 고치거나 올리지 않는다.
# 사용법 (저장소 최상위에서, Git Bash):
#   bash .claude/skills/pr-check/scripts/preflight.sh [검사할 브랜치] [기준 브랜치]
#   검사할 브랜치 기본값: 지금 브랜치(HEAD) · 기준 브랜치 기본값: origin/develop
set -u

# 따옴표 안의 긴 값은 앞 4글자만 보여 준다 (비밀 값이 화면에 그대로 나오지 않게)
mask() { sed -E "s/([\"'])([A-Za-z0-9\/+_-]{4})[A-Za-z0-9\/+_-]{8,}([\"'])/\1\2****\3/g"; }

TARGET="${1:-HEAD}"
BASE_REF="${2:-origin/develop}"

git rev-parse --git-dir >/dev/null 2>&1 || { echo "ERROR: 저장소 폴더 안에서 실행하세요"; exit 2; }
git fetch -q origin 2>/dev/null || echo "NOTE: git fetch 실패 — 마지막으로 받은 origin 기준으로 비교합니다"

BASE=$(git merge-base "$BASE_REF" "$TARGET" 2>/dev/null) || { echo "ERROR: $BASE_REF 와 $TARGET 의 공통 조상을 찾지 못했습니다"; exit 2; }

echo "== 브랜치·커밋"
echo "검사 대상 : $TARGET ($(git rev-parse --abbrev-ref "$TARGET" 2>/dev/null || echo "$TARGET"))"
echo "기준      : $BASE_REF (공통 조상 $(git rev-parse --short "$BASE"))"
echo "커밋 수   : $(git rev-list --count "$BASE".."$TARGET")"
git log --format='  %h %s' "$BASE".."$TARGET"

echo
echo "== 커밋 메시지 형식 (feat|fix|docs|chore: 한 일)"
BAD_MSG=$(git log --format='%s' "$BASE".."$TARGET" | grep -vE '^(feat|fix|docs|chore): .+' | grep -vE '^Merge ' || true)
if [ -z "$BAD_MSG" ]; then echo "(모두 맞음)"; else echo "$BAD_MSG" | sed 's/^/  형식 다름: /'; fi

CHANGED=$(git diff --name-only "$BASE".."$TARGET")
echo
echo "== 바뀐 파일 (폴더별 개수)"
if [ -z "$CHANGED" ]; then echo "(없음)"; else
  echo "$CHANGED" | sed -E 's#^(backend/src/(main|test)/java/com/budgeton/[^/]+)/.*#\1#; s#^(frontend/src/[^/]+(/[^/]+)?)/.*#\1#; s#^(docs/[^/]+)/.*#\1#' | sort | uniq -c
fi

echo
echo "== 바뀐 파일 전체 (소유자는 CLAUDE.md 4장으로 확인)"
echo "$CHANGED" | sed 's/^/  /'

echo
echo "== 공용 파일 변경 (심지수 소유 또는 여러 사람이 함께 쓰는 파일)"
HOT=$(echo "$CHANGED" | grep -E '^backend/build\.gradle$|^backend/settings\.gradle$|application[^/]*\.ya?ml$|/common/|^frontend/package(-lock)?\.json$|^frontend/vite\.config\.ts$|^frontend/src/(components/common|layouts|router|styles)/|^frontend/src/api/client\.ts$|^CLAUDE\.md$|^CONTRIBUTING\.md$|^README\.md$|^\.claude/|^\.github/|^docker-compose\.yml$|^\.env\.example$|^\.gitignore$|^docs/' || true)
if [ -z "$HOT" ]; then echo "(없음)"; else echo "$HOT" | sed 's/^/  /'; fi

echo
echo "== DB 변경 ([DB] 표시가 필요한지)"
DB=$(echo "$CHANGED" | grep -E '/entity/|^db/schema\.sql$' || true)
if [ -z "$DB" ]; then echo "(엔티티·schema.sql 변경 없음)"; else
  echo "$DB" | sed 's/^/  /'
  echo "  → PR 제목 앞에 [DB]가 있어야 하고, 엔티티를 바꿨다면 db/schema.sql도 같이 바뀌어야 합니다"
  echo "$CHANGED" | grep -q '^db/schema\.sql$' || echo "  ! db/schema.sql은 바뀌지 않았습니다"
fi

echo
echo "== 비밀 값 의심 (추가된 줄)"
ADDED=$(git diff "$BASE".."$TARGET" -- . ':(exclude)*.lock' ':(exclude)*package-lock.json' | grep -E '^\+' | grep -vE '^\+\+\+' || true)
ENVF=$(echo "$CHANGED" | grep -E '(^|/)\.env($|\.)' | grep -v '\.env\.example$' || true)
[ -n "$ENVF" ] && echo "  ! .env 파일이 들어 있습니다: $ENVF"
SECRET=$(echo "$ADDED" | grep -nEi 'AKIA[0-9A-Z]{16}|AIza[0-9A-Za-z_-]{20,}|(secret|password|api[_-]?key|token)[^=:]{0,20}[=:] *["'\'']?[A-Za-z0-9/+_-]{12,}' | grep -viE '\$\{|example|placeholder|budgeton-local' || true)
if [ -z "$SECRET$ENVF" ]; then echo "(의심 없음)"; else [ -n "$SECRET" ] && echo "$SECRET" | mask | cut -c1-160 | sed 's/^/  ! /'; fi

echo
echo "== 규칙 위반 의심 (추가된 줄, Java)"
JADD=$(git diff "$BASE".."$TARGET" -- '*.java' | grep -E '^\+' | grep -vE '^\+\+\+' || true)
NOW=$(echo "$JADD" | grep -E '(LocalDate|LocalDateTime|OffsetDateTime|ZonedDateTime|Instant)\.now\(\)|new Date\(\)|System\.currentTimeMillis' || true)
[ -n "$NOW" ] && { echo "  ! Clock 없이 현재 시각을 읽음:"; echo "$NOW" | mask | cut -c1-140 | sed 's/^/      /'; }
LOMBOK=$(git diff --name-only "$BASE".."$TARGET" -- '*.java' | grep -v '/entity/' | while read -r f; do
  git diff "$BASE".."$TARGET" -- "$f" | grep -E '^\+.*@(Setter|Data|Builder|RequiredArgsConstructor|AllArgsConstructor|Getter|NoArgsConstructor)\b' >/dev/null && echo "$f"; done)
[ -n "$LOMBOK" ] && { echo "  ! 엔티티가 아닌 곳에 Lombok:"; echo "$LOMBOK" | sed 's/^/      /'; }
SETTER=$(git diff "$BASE".."$TARGET" -- '*/entity/*.java' | grep -E '^\+.*@(Setter|Data)\b' || true)
[ -n "$SETTER" ] && echo "  ! 엔티티에 @Setter/@Data"
TXC=$(git diff --name-only "$BASE".."$TARGET" -- '*Controller.java' | while read -r f; do
  git diff "$BASE".."$TARGET" -- "$f" | grep -E '^\+.*@Transactional' >/dev/null && echo "$f"; done)
[ -n "$TXC" ] && { echo "  ! 컨트롤러에 @Transactional:"; echo "$TXC" | sed 's/^/      /'; }
MONEY=$(echo "$JADD" | grep -E '\b(int|double|float|Integer|Double)\s+\w*([Aa]mount|[Ll]imit|[Ii]ncome|[Ss]pent)\w*\b' || true)
[ -n "$MONEY" ] && { echo "  ! 금액으로 보이는 값이 long이 아님:"; echo "$MONEY" | mask | cut -c1-140 | sed 's/^/      /'; }
[ -z "$NOW$LOMBOK$SETTER$TXC$MONEY" ] && echo "(의심 없음)"

echo
echo "== 프론트 규칙 의심 (추가된 줄)"
FADD=$(git diff "$BASE".."$TARGET" -- 'frontend/src/*' | grep -E '^\+' | grep -vE '^\+\+\+' || true)
JSF=$(echo "$CHANGED" | grep -E '^frontend/src/.*\.(js|jsx)$' || true)
[ -n "$JSF" ] && { echo "  ! TypeScript가 아닌 파일:"; echo "$JSF" | sed 's/^/      /'; }
LS=$(echo "$FADD" | grep -E 'localStorage|sessionStorage' || true)
[ -n "$LS" ] && echo "  ! localStorage/sessionStorage 사용 (와이어프레임 저장 방식을 옮기지 않는 규칙 확인)"
[ -z "$JSF$LS" ] && echo "(의심 없음)"

echo
echo "== 작업 폴더에 커밋 안 한 변경"
DIRTY=$(git status --short)
if [ -z "$DIRTY" ]; then echo "(깨끗함)"; else echo "$DIRTY" | sed 's/^/  /'; fi

echo
echo "== Docker (백엔드 빌드 시험에 필요)"
if docker info >/dev/null 2>&1; then echo "켜져 있음"; else echo "꺼져 있음 — ./gradlew build의 서버 시험이 실패합니다"; fi
