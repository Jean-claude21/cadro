#!/bin/sh
# Builds on the remote Android machine (too heavy for a small laptop). Usage: tools/remote.sh "<gradle tasks>" [lines]
# Needs ../prise/voice-trial/tools/a37.py and its key, both outside this repository.
# The build runs detached: a long remote command would be cut. Exits with the status of Gradle.
set -e
cd "$(dirname "$0")/.."
A="python ../prise/voice-trial/tools/a37.py"
$A exec "sh /root/w/up.sh" >/dev/null
tar --force-local -czf "${TEMP:-/tmp}/cadro.tgz" --exclude=./.git --exclude=./docs --exclude=build --exclude=./.gradle --exclude=./models --exclude=./specs --exclude=./dist .
$A put "${TEMP:-/tmp}/cadro.tgz" cadro.tgz >/dev/null
cat > "${TEMP:-/tmp}/cadro-build.sh" <<END
cd /root/cadro
rm -f /root/cadro.status
find . -maxdepth 4 -name src -type d -prune -exec rm -rf {} +
tar xzf ../w/cadro.tgz
echo sdk.dir=/opt/android-sdk > local.properties
chmod +x gradlew
export JAVA_HOME=\$(dirname \$(dirname \$(ls /usr/lib/jvm/java-17*/bin/javac)))
./gradlew --console=plain -Dorg.gradle.jvmargs=-Xmx1800m --max-workers=3 $1 > /root/cadro.log 2>&1
echo \$? > /root/cadro.status
END
$A put "${TEMP:-/tmp}/cadro-build.sh" cadro-build.sh >/dev/null
$A exec "rm -f /root/cadro.status; setsid nohup sh /root/w/cadro-build.sh >/dev/null 2>&1 </dev/null &" >/dev/null
i=0
while [ $i -lt 100 ]; do
  sleep 12; i=$((i + 1))
  S=$($A exec "cat /root/cadro.status 2>/dev/null; pgrep -f cadro-build.sh >/dev/null || echo gone" 2>/dev/null | grep -E '^([0-9]+|gone)$' | head -1) || S=
  [ -n "$S" ] && break
done
$A exec "grep -E '^e: |error:|FAILED|BUILD|What went wrong|^> Could|Caused by|Expected|expected:|AssertionError|Exception:' /root/cadro.log | head -${2:-40}; tail -3 /root/cadro.log" || true
echo "gradle status: ${S:-timeout}"
[ "$S" = 0 ]
