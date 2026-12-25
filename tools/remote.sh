#!/bin/sh
# Builds on the remote Android machine (too heavy for a small laptop). Usage: tools/remote.sh "<gradle tasks>"
# Needs ../prise/voice-trial/tools/a37.py and its key, both outside this repository.
set -e
cd "$(dirname "$0")/.."
A="python ../prise/voice-trial/tools/a37.py"
$A exec "sh /root/w/up.sh" >/dev/null
tar --force-local -czf "${TEMP:-/tmp}/cadro.tgz" --exclude=./.git --exclude=./docs --exclude=build --exclude=./.gradle --exclude=./models --exclude=./specs .
$A put "${TEMP:-/tmp}/cadro.tgz" cadro.tgz >/dev/null
$A exec "mkdir -p /root/cadro && cd /root/cadro && find . -name src -maxdepth 4 -type d -prune -exec rm -rf {} + ; tar xzf ../w/cadro.tgz && echo sdk.dir=/opt/android-sdk > local.properties && chmod +x gradlew && export JAVA_HOME=\$(dirname \$(dirname \$(ls /usr/lib/jvm/java-17*/bin/javac))) && timeout 580 ./gradlew --console=plain -Dorg.gradle.jvmargs='-Xmx1800m' --max-workers=3 $1 > /root/cadro.log 2>&1; echo status \$?; grep -E '^e: |error:|FAILED|BUILD|What went wrong|^\* |^> Could|Caused by|Expected|expected:|AssertionError' /root/cadro.log | head -${2:-40}"
