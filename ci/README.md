# Reproducible Android build

`build_debug.sh OUTPUT_APK` requires the pinned JDK, Android SDK platform 36,
build tools 35.0.0, Python 3, and `ANDROID_HOME` or `ANDROID_SDK_ROOT`. It
sets a fixed epoch and locale, performs a clean uncached Gradle build, then
uses `reproducible_apk.py` to sort APK ZIP entries, store their bytes without
compression, and assign the earliest ZIP timestamp (1980-01-01). The ZIP
format cannot encode the Unix epoch. It then runs the pinned build tools'
`zipalign` and `apksigner` with the committed test key and verifies both.

Gradle archive tasks use stable entry ordering and fixed timestamps. AGP owns
resource and DEX generation; the script does not rewrite their contents. CI
runs this entire path twice and compares the final signed APK byte for byte.
The SHA-256 digest is useful only after that CI gate passes. If the gate fails,
inspect the two APKs and their input resources/DEX before publishing a fixture.
