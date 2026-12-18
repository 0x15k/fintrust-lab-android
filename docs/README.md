# Scenario notes

Each file in `scenarios/` corresponds to one plant in the Android
`coverage.json`. These are assessment stubs, not new lab implementations or
confirmation claims. The manifest is authoritative for plant identity,
intended checks, and current device/analyst status. The flow map gives design
context and includes future scenarios that are not planted in the manifest.

For every run, record actual preconditions, method, raw evidence, OFF and ON
outcomes, the oracle decision, and analyst review separately. Do not infer a
PASS from an unexecuted method or a device-confirmed flag from an intended
check label.
