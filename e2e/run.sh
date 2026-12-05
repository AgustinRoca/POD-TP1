#!/usr/bin/env bash
# End-to-end test: starts the server and runs the four clients on the sample votes the way the README does,
# then compares every query with what expected.py computes from the same CSV. Run it after `mvn package`.
set -euo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
WORK=$(mktemp -d)
SERVER_DIR=$WORK/elecciones-server-1.0-SNAPSHOT
CLIENT_DIR=$WORK/elecciones-client-1.0-SNAPSHOT
VOTES=$ROOT/client/src/main/resources/votos.csv
ADDRESS=127.0.0.1:1099
LIMIT=60 # seconds a client may take before it counts as hung

cleanup() {
    pkill -f 'ar\.edu\.itba\.g5' 2> /dev/null || true
}
trap cleanup EXIT

fail() {
    echo "FAIL: $*" >&2
    for log in server fiscal; do
        [ -f "$WORK/$log.log" ] && { echo "--- $log output:" >&2; cat "$WORK/$log.log" >&2; }
    done
    exit 1
}

ok() {
    echo "ok: $*"
}

# client SCRIPT ARGS...: runs a client script from the extracted client directory
client() {
    local script=$1
    shift
    (cd "$CLIENT_DIR" && timeout "$LIMIT" "./$script" "-DserverAddress=$ADDRESS" "$@")
}

# expect_line DESCRIPTION LINE CLIENT ARGS...: the client must succeed and print LINE
expect_line() {
    local what=$1 line=$2 out
    shift 2
    out=$(client "$@" 2>&1) || fail "$what: exited with an error: $out"
    grep -qxF -- "$line" <<< "$out" || fail "$what: expected '$line' in: $out"
    ok "$what"
}

# expect_error DESCRIPTION TEXT CLIENT ARGS...: the client must exit with an error and print TEXT
expect_error() {
    local what=$1 text=$2 out
    shift 2
    if out=$(client "$@" 2>&1); then fail "$what: exited with 0: $out"; fi
    grep -qF -- "$text" <<< "$out" || fail "$what: expected '$text' in: $out"
    ok "$what"
}

# query NAME ARGS...: writes the query result to $WORK/actual/NAME.csv
query() {
    local name=$1 out
    shift
    out=$(client run-query "-DoutPath=$WORK/actual/$name.csv" "$@" 2>&1) || fail "query $name: $out"
}

notices() {
    grep -c 'New vote for TIGER on polling place 1001$' "$WORK/fiscal.log" || true
}

tar -xzf "$ROOT/server/target/elecciones-server-1.0-SNAPSHOT-bin.tar.gz" -C "$WORK"
tar -xzf "$ROOT/client/target/elecciones-client-1.0-SNAPSHOT-bin.tar.gz" -C "$WORK"
python3 "$ROOT/e2e/expected.py" "$VOTES" "$WORK/expected"
mkdir "$WORK/actual"

(cd "$SERVER_DIR" && ./run-server.sh > "$WORK/server.log" 2>&1) &
state=""
for _ in $(seq 60); do
    state=$(client run-management -Daction=state 2> /dev/null) && break
    sleep 1
done
grep -qxF 'The elections have not started' <<< "$state" || fail "the server did not start"
sleep 1 # the server binds its services one after the other
ok "server started"

expect_error "query before opening" "The election has not been started yet." run-query "-DoutPath=$WORK/none.csv"
expect_error "missing -Daction" "Missing required option: -Daction" run-management
expect_error "missing -Dparty" "Missing required option: -Dparty" run-fiscal -Did=1001
expect_error "missing -DoutPath" "Missing required option: -DoutPath" run-query
expect_error "missing votes file" "Error while trying to read the votes file" run-vote "-DvotesPath=$WORK/none.csv"

(cd "$CLIENT_DIR" && exec ./run-fiscal "-DserverAddress=$ADDRESS" -Did=1001 -Dparty=TIGER > "$WORK/fiscal.log" 2>&1) &
for _ in $(seq 30); do
    grep -q 'registered on polling place' "$WORK/fiscal.log" && break
    sleep 1
done
grep -qxF 'Fiscal of TIGER registered on polling place 1001' "$WORK/fiscal.log" || fail "the fiscal did not register"
ok "fiscal registered"

expect_line "open" "Election Started" run-management -Daction=open
expect_error "fiscal after opening" "The election has already started." run-fiscal -Did=1001 -Dparty=LYNX
expect_line "vote" "$(cat "$WORK/expected/votes.txt") votes registered" run-vote "-DvotesPath=$VOTES"

query open-national
query open-table-1001 -Did=1001
query open-table-9999 -Did=9999
for province in JUNGLE SAVANNAH TUNDRA; do
    query "open-$province" "-Dstate=$province"
done
ok "queries while open"

expected_notices=$(cat "$WORK/expected/notices.txt")
for _ in $(seq 30); do
    [ "$(notices)" -ge "$expected_notices" ] && break
    sleep 1
done
sleep 2 # no extra notices arrive
[ "$(notices)" -eq "$expected_notices" ] || fail "the fiscal got $(notices) notices, expected $expected_notices"
ok "fiscal got $expected_notices notices"

expect_line "close" "Election Closed" run-management -Daction=close
expect_line "state" "The elections are closed" run-management -Daction=state
expect_error "vote after closing" "The election has already finished." run-vote "-DvotesPath=$VOTES"

# TUNDRA has no votes: before 2026 this query failed and every later province query hung
for province in TUNDRA JUNGLE SAVANNAH; do
    query "closed-$province" "-Dstate=$province"
done
query closed-national
query closed-table-1001 -Did=1001
query closed-table-9999 -Did=9999
ok "queries after closing"
expect_error "query into a missing directory" "Error while trying to write the results" run-query \
    "-DoutPath=$WORK/missing/out.csv"

diff -ru "$WORK/expected/queries" "$WORK/actual" || fail "the query results differ from expected.py"
ok "all $(ls "$WORK/actual" | wc -l) query results match expected.py"
