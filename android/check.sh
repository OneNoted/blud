#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
blud=$here/java/io/github/onenoted/blud
jar=$(ls -d "${ANDROID_HOME:-$HOME/Android/Sdk}"/platforms/android-*/android.jar | sort -V | tail -1)
out=$(mktemp -d "${TMPDIR:-/tmp}/blud-check.XXXXXX")
trap 'rm -rf "$out"' EXIT
javac -nowarn -d "$out/preview" "$blud/PreviewSocket.java" "$here/checks/PreviewCheck.java"
java -cp "$out/preview" io.github.onenoted.blud.PreviewCheck
javac -nowarn -d "$out/lines" "$blud/Lines.java" "$here/checks/LinesCheck.java"
java -cp "$out/lines" io.github.onenoted.blud.LinesCheck
javac -nowarn -d "$out/tally" "$blud/Tally.java" "$here/checks/TallyCheck.java"
java -cp "$out/tally" io.github.onenoted.blud.TallyCheck
javac -nowarn -classpath "$jar" -d "$out/pipe" "$blud/Pipe.java" "$blud/Wire.java" "$here/checks/PipeCheck.java" $(find "$here/checks/pipe" -name '*.java')
keytool -genkeypair -keystore "$out/key" -storetype PKCS12 -storepass changeit -alias a -keyalg EC -groupname secp256r1 -dname CN=localhost -ext san=dns:localhost -validity 2 2>/dev/null
java -cp "$out/pipe:$jar" io.github.onenoted.blud.PipeCheck "$out/key"
reader=${BLUD_ZXING:-$(ls "$here"/../dist/android/zxing-core-*.jar 2>/dev/null | sort -V | tail -1)}
if [ -n "$reader" ]; then
    javac -nowarn -classpath "$reader" -d "$out/reading" "$blud/Reading.java" "$here/checks/ReadingCheck.java"
    java -cp "$out/reading:$reader" io.github.onenoted.blud.ReadingCheck "$here/checks/codes"
else
    echo "reading: not checked, android/build.sh fetches the reader first"
fi
javac -nowarn -classpath "$jar" -d "$out/vault" "$blud/Vault.java" "$here/checks/pipe/Report.java" "$here/checks/vault/android/system/Os.java" "$here/checks/VaultCheck.java"
mkdir "$out/home"
java -cp "$out/vault:$jar" io.github.onenoted.blud.VaultCheck "$out/home"
javac -nowarn -d "$out/Delivery" "$blud/Delivery.java" "$here/checks/DeliveryCheck.java"
java -cp "$out/Delivery" io.github.onenoted.blud.DeliveryCheck "$out"
javac -nowarn -d "$out/Shares" "$blud/Shares.java" "$here/checks/SharesCheck.java" "$here/checks/LimitCheck.java"
java -cp "$out/Shares" io.github.onenoted.blud.SharesCheck "$out"
java -cp "$out/Shares" io.github.onenoted.blud.LimitCheck
javac -nowarn -d "$out/Picks" "$blud/Picks.java" "$here/checks/PicksCheck.java"
java -cp "$out/Picks" io.github.onenoted.blud.PicksCheck "$out"
