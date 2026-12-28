#!/usr/bin/env bash
# Plants one bug at a time in a copy of the app and checks that the named test notices it.
# Usage: scripts/prove-tests.sh [mutants/01-oversell.patch ...]
# Needs Docker, Java 21, Maven, and `npm ci` done in tests-playwright. JOBS sets how many run at once.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
work=$(mktemp -d)
db=simshop-prove-$$
jobs=${JOBS:-3}

cleanup() {
  docker rm -f "$db" >/dev/null 2>&1 || true
  rm -rf "$work"
}
trap cleanup EXIT

if [ $# -gt 0 ]; then
  patches=()
  for p in "$@"; do patches+=("$(cd "$(dirname "$p")" && pwd)/$(basename "$p")"); done
else
  patches=("$root"/mutants/*.patch)
fi

docker run -d --name "$db" -e POSTGRES_USER=simshop -e POSTGRES_PASSWORD=simshop -p 127.0.0.1::5432 \
  postgres:17-alpine >/dev/null
until docker exec "$db" pg_isready -q -h 127.0.0.1 -U simshop; do sleep 1; done
db_port=$(docker port "$db" 5432/tcp | head -1 | sed 's/.*://')
(cd "$root/tests-java" && mvn -q -B test-compile)

field() { sed -n "s/^$2: //p" "$1" | head -1; }

# Runs one suite against one copy of the app. $1 name, $2 port, $3 patch or "", $4 suite, $5 filter.
run_suite() {
  local dir=$work/$1 port=$2 patch=$3 suite=$4 filter=$5 pid status=0
  mkdir -p "$dir/app"
  cp -R "$root/app/pom.xml" "$root/app/src" "$dir/app/"
  if [ -n "$patch" ]; then
    (cd "$dir" && patch -s -p1 < "$patch") || return 90
  fi
  (cd "$dir/app" && mvn -q -B package -DskipTests) >"$dir/build.log" 2>&1 || return 91
  docker exec "$db" createdb -U simshop "m$port"

  export BASE_URL=http://localhost:$port ADMIN_PASSWORD=prove-admin-password
  export DB_URL=jdbc:postgresql://localhost:$db_port/m$port
  JWT_SECRET=prove-only-secret-prove-only-secret PORT=$port \
    java -jar "$dir/app/target/simshop.jar" >"$dir/app.log" 2>&1 &
  pid=$!
  for _ in $(seq 60); do
    curl -sf "$BASE_URL/actuator/health" >/dev/null 2>&1 && break
    sleep 1
  done
  if ! curl -sf "$BASE_URL/actuator/health" >/dev/null 2>&1; then
    kill "$pid" 2>/dev/null || true
    return 92
  fi
  if [ "$suite" = java ]; then
    cp -R "$root/tests-java" "$dir/tests"
    (cd "$dir/tests" && mvn -B test "-Dtest=$filter") >"$dir/test.log" 2>&1 || status=1
  else
    (cd "$root/tests-playwright" && npx playwright test "$filter" --project=chromium --workers=1 \
      --reporter=list --output="$dir/results") >"$dir/test.log" 2>&1 || status=1
  fi
  kill "$pid" 2>/dev/null || true
  wait "$pid" 2>/dev/null || true
  return $status
}

check_mutant() {
  local patch=$1 port=$2 name bug caught status=0
  name=$(basename "$patch" .patch)
  bug=$(field "$patch" Bug)
  caught=$(field "$patch" 'Caught by')
  read -r suite filter <<<"$(field "$patch" Suite)"
  run_suite "$name" "$port" "$patch" "$suite" "$filter" || status=$?
  # A failing run is not enough: the test written for this risk has to be the one that fails.
  if [ $status -eq 1 ] && grep -F -- "$caught" "$work/$name/test.log" | grep -qE 'FAILURE!|ERROR!|✘|^ +x '; then
    echo "caught   $name: $bug"
  elif [ $status -ge 90 ]; then
    echo "BROKEN   $name: could not patch, build or start the app (code $status)"
    return 1
  else
    echo "MISSED   $name: $bug"
    tail -30 "$work/$name/test.log" | sed 's/^/    /'
    return 1
  fi
}

echo "Checking that the suites pass on the unchanged app"
run_suite control-java 18080 "" java '*Test' &
java_control=$!
run_suite control-playwright 18081 "" playwright . &
playwright_control=$!
wait $java_control || { echo "Java suite fails without any bug"; tail -40 "$work/control-java/test.log"; exit 1; }
wait $playwright_control || { echo "Playwright suite fails without any bug"; tail -40 "$work/control-playwright/test.log"; exit 1; }

failed=0
port=18100
running=()
for patch in "${patches[@]}"; do
  check_mutant "$patch" $port &
  running+=($!)
  port=$((port + 1))
  if [ ${#running[@]} -ge "$jobs" ]; then
    wait "${running[0]}" || failed=$((failed + 1))
    running=("${running[@]:1}")
  fi
done
for pid in "${running[@]}"; do
  wait "$pid" || failed=$((failed + 1))
done

echo "${#patches[@]} bugs planted, $((${#patches[@]} - failed)) caught"
[ $failed -eq 0 ]
