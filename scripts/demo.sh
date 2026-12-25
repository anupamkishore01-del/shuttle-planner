#!/bin/sh
# One command: build (plain javac, no network) and show the missed-transfer demo.
set -e
cd "$(dirname "$0")/.."
rm -rf target/classes && mkdir -p target/classes
javac -d target/classes --release 21 $(find src/main/java -name '*.java')
java -cp target/classes com.campus.shuttle.cli.Main plan --from GATE1 --to CANTEEN --time 09:00:00
