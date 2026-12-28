#!/usr/bin/env bash
# Run from the repository root with JDK 21 and an absolute desktop test CP.
set -eu
: "${CP:?set CP to the desktop test classpath}"
u="$PWD/docs/Development/assessments/F4-E4-T1/turn-intervals"
out=$(realpath "$1")
case "$2" in
  build|build-cpu|build-blocks)
    extra_step=()
    if [[ $2 == build-cpu ]]; then extra_step+=(--cpu); fi
    if [[ $2 == build-blocks ]]; then extra_step+=(--blocks); fi
    for build in toggle waits; do
      python3 -B "$u/toggle/prepare.py" "$out/$build-src" "$build" "${extra_step[@]}"
      extra=()
      if [[ $build == toggle ]]; then extra+=("$u/enumeration/EnumerationCapture.java"); fi
      javac -J-Xmx1g --release 17 -proc:none -cp "$CP" -d "$out/$build" \
        "$out/$build-src/"*.java "$u/waits/WaitCapture.java" "${extra[@]}"
    done
    exit 0 ;;
  smoke) vms=(toggleSmoke waitsSmoke); repeat=false ;;
  measure) vms=(toggleA waitsA waitsB toggleB); repeat=true ;;
  *) echo "usage: run.sh EXISTING_OUT build|build-cpu|build-blocks|smoke|measure" >&2; exit 2 ;;
esac
for vm in "${vms[@]}"; do
  dir="$out/$vm"
  mkdir "$dir"
  build=waits
  if [[ $vm == toggle* ]]; then build=toggle; fi
  reverse=false
  if [[ $vm == *B ]]; then reverse=true; fi
  (cd "$out/$build"; find . -name '*.class' -print0 | sort -z | xargs -0 sha256sum) > "$dir/classes.sha256"
  (cd forge-gui-desktop; timeout 240 java -Djava.awt.headless=true -Xmx1g -Duser.home="$dir/home" \
      -Dstudy.repeat="$repeat" -Dstudy.reverse="$reverse" -Dstudy.dir="$dir" \
      -cp "$out/$build:$CP" org.testng.TestNG -d "$dir/results" -testclass forge.view.TurnFixture) \
      >"$dir/log" 2>&1 || { tail -12 "$dir/log"; exit 1; }
  tail -4 "$dir/log"
done
