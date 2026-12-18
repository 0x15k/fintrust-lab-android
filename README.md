# FinTrust Lab

FinTrust is an owned, intentionally vulnerable mobile security test lab. The
Android app retains its existing secure-mode scenarios: OFF is the vulnerable
leg and ON is the control leg on the same component. This repository separates
the lab from the assessment product; it does not add scenarios or change
existing vulnerability behavior.

## Platforms

- **Android:** source and pinned build at the repository root. With the JDK
  and Android SDK versions listed below, run `bash ci/build_debug.sh
  /path/to/lab-debug.apk` from the repository root. The script performs a clean
  Gradle build, normalizes ZIP ordering and timestamps, aligns, signs with the
  test key, and verifies the APK signature. `./gradlew assembleDebug`
  alone produces an intermediate AGP debug APK; use the script for the
  reproducible artifact.
- **iOS:** the planned parity target lives in a **separate** repo
  (`fintrust-lab-ios`), created when the iOS app is written. There is no iOS app
  or IPA yet.

Android pins: AGP **8.13.2**, Gradle **8.13**, Eclipse Temurin JDK
**17.0.17+10**, Kotlin plugin **2.2.21**, compile SDK **36**, target SDK
**36**, build tools **35.0.0**, minimum SDK **26**. Install Android SDK
`platforms;android-36` and `build-tools;35.0.0`. CI runs on Ubuntu 24.04 and
builds twice from clean outputs; identical SHA-256 digests are the acceptance
gate. Local Android SDK validation has not been performed as part of this
extraction.

## Ground truth and consumption

[`ground-truth/coverage.json`](ground-truth/coverage.json) is
the detection authority for planted Android scenarios and their stated
confirmation status. [`ground-truth/VULN_FLOW_MAP.md`](ground-truth/VULN_FLOW_MAP.md)
records flow placement and design intent, including prospective work; it is
not itself proof that every listed technique is implemented. Per-plant
assessment stubs are in [`docs/scenarios/`](docs/scenarios/).

A consuming assessment tool vendors the **built APK**, the matching
`coverage.json`, and the APK SHA-256 digest as a versioned fixture. It does not
consume this repository's source. An eventual iOS fixture uses the same
artifact-and-digest contract once an iOS lab exists. A digest identifies one
exact binary; recompute and record it for every published lab artifact.

The debug signing key in `tools/sign/` is public test material with no
production security value. Never use it for production distribution.
