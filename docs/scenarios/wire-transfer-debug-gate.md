# wire-transfer-debug-gate

- **Plant class:** Debugger-detection gate releases high-value transfer
- **Component:** `WireTransferActivity`
- **Vulnerability IDs:** `VULN-0094`
- **Sector / level:** payments / L1
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the wire transfer gate with a debugger present; capture secure-mode OFF and ON states.

## Method

Run the unhooked negative control, then an authorized bypass attempt against the debugger check.

## Expected evidence

Debugger observation, hook telemetry, and paired blocked/proceeded transfer-gate states.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
