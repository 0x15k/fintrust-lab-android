# register-credential-at-rest

- **Plant class:** Remember-me credential record encrypted with an app-embedded AES key and stored in SharedPreferences
- **Component:** `RegisterActivity`
- **Vulnerability IDs:** `VULN-0013`
- **Sector / level:** onboarding / L1
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Register a controlled canary credential and enable the remember-me path in each secure mode.

## Method

Inspect the stored record and compare whether the app-embedded key permits recovery in OFF versus ON.

## Expected evidence

Canary provenance, stored bytes, key-source observation, recovered value or ciphertext, and paired mode result.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
