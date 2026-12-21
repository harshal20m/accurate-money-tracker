#!/usr/bin/env bash
# Raises the version, builds the signed apps and checks them: tools/build-release.sh 0.2.9 [both|github|play]
# Takes 5 to 11 minutes. The result lands in release/<version>/ (not in Git). Nothing is committed or published.
set -e
cd "$(git rev-parse --show-toplevel)"
V=$1; WHAT=${2:-both}; G=app/build.gradle.kts
[[ $V =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "usage: tools/build-release.sh X.Y.Z [both|github|play]"; exit 1; }
OLD=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' $G | head -1); CODE=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' $G | head -1)
if [ "$OLD" != "$V" ]; then sed -i "s/versionCode = $CODE\b/versionCode = $((CODE+1))/; s/versionName = \"$OLD\"/versionName = \"$V\"/" $G; fi
grep -n "versionCode = \|versionName = " $G
case $WHAT in both) T="assembleGithubRelease assemblePlayRelease";; github) T=assembleGithubRelease;; play) T=assemblePlayRelease;; *) echo "both, github or play"; exit 1;; esac
./gradlew $T
SDK=$(ls -d "$LOCALAPPDATA"/Android/Sdk/build-tools/* | tail -1); mkdir -p "release/$V"
for f in github play; do
  [ $WHAT = both ] || [ $WHAT = $f ] || continue
  A=release/$V/app-$f-release.apk; cp app/build/outputs/apk/$f/release/app-$f-release.apk $A
  "$SDK/aapt2.exe" dump badging $A | grep ^package | cut -c1-100
  WHO=$("/c/Program Files/Android/Android Studio/jbr/bin/java" -jar "$SDK/lib/apksigner.jar" verify --print-certs $A 2>/dev/null | grep DN)
  echo "$WHO"; echo "$WHO" | grep -q "CN=Accurate Money Tracker" || { echo "NOT SIGNED WITH THE PROJECT KEY: don't publish or install it"; exit 1; }
  sha256sum $A
done
echo "BUILT $V"
