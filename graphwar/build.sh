#!/bin/sh
# Builds graphwar.jar. Needs a JDK (9 or newer); the jar itself runs on Java 8 and up.
set -e
cd "$(dirname "$0")"
OUT=$(mktemp -d)
javac --release 8 -nowarn -encoding UTF-8 -d "$OUT" $(find src -name '*.java')
cp -R rsc COPYING "$OUT"
jar cfe graphwar.jar Graphwar.Graphwar -C "$OUT" .
rm -r "$OUT"
echo "Built graphwar.jar. Start it with: java -jar graphwar.jar"
