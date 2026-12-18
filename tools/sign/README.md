# Test-only Android signing key

`lab-debug.p12` is a committed, throwaway RSA 2048 debug key. Its alias is
`lab-debug`; the store and key password are both `test-only-fintrust` and are
intentionally public. The key is used only to make lab debug APK signatures
stable across clean builds. It has no production value and must never sign a
production or customer app. The final reproducible APK is v2-signed after
ZIP normalization and alignment.
