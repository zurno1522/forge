#!/bin/bash
set -eu
root=$(cd "$(dirname "$0")" && pwd)
cd "$root/../../../../../forge-gui-desktop"
: "${CP:?absolute desktop test classpath required}"
dir=$1
case "$2" in
    build) mkdir "$dir/classes"; javac --release 17 -proc:none -cp "$CP" -d "$dir/classes" "$root/DecisionRepeatability.java";;
    0|1|2|3|4|5|6|7|8)
        mkdir "$dir/$2"
        timeout 300 java -Duser.home="$dir/$2/home" -Djava.awt.headless=true -Xmx1g \
            -Dstudy.run="$2" -Dstudy.file="$dir/$2/rows.jsonl" -cp "$dir/classes:$CP" org.testng.TestNG \
            -d "$dir/$2/results" -testclass forge.ai.simulation.DecisionRepeatability >"$dir/$2/log" 2>&1;;
    *) exit 2;;
esac
