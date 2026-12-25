#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
blud=$here/java/io/github/onenoted/blud
jar=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-*/android.jar | sort -V | tail -1)
out=$(mktemp -d "${TMPDIR:-/tmp}/blud-check.XXXXXX")
trap 'rm -rf "$out"' EXIT
javac -nowarn -d "$out/lines" "$blud/Lines.java" "$here/checks/LinesCheck.java"
java -cp "$out/lines" io.github.onenoted.blud.LinesCheck
javac -nowarn -d "$out/tally" "$blud/Tally.java" "$here/checks/TallyCheck.java"
java -cp "$out/tally" io.github.onenoted.blud.TallyCheck
javac -nowarn -classpath "$jar" -d "$out/pipe" "$blud/Pipe.java" "$blud/Wire.java" "$here/checks/PipeCheck.java" $(find "$here/checks/pipe" -name '*.java')
keytool -genkeypair -keystore "$out/key" -storetype PKCS12 -storepass changeit -alias a -keyalg EC -groupname secp256r1 -dname CN=localhost -ext san=dns:localhost -validity 2 2>/dev/null
java -cp "$out/pipe:$jar" io.github.onenoted.blud.PipeCheck "$out/key"
