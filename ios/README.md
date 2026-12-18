# FinTrust iOS parity target

This directory reserves space for an owned iOS lab that mirrors the Android
FinTrust user flows and scenario intent where iOS APIs permit a meaningful
parallel test. The iOS app, project, ground-truth manifest, and IPA do not
exist yet. No iOS build command or detection claim is available.

Future work should define each iOS scenario's precondition, observed evidence,
control leg, and confirmation status before publishing an IPA. Preserve the
artifact contract: the consuming assessment tool receives a built IPA, its
ground-truth manifest, and a digest, never this repository's source.
