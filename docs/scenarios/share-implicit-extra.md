# share-implicit-extra

- **Plant class:** Implicit-intent result extras consumed without validation
- **Component:** `ShareTransferActivity`
- **Vulnerability IDs:** `VULN-0073`, `VULN-0050`
- **Sector / level:** payments / L1
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the existing share-transfer flow and supply a controlled implicit-intent result.

## Method

Vary the result extra and compare its consumption and persistence in OFF and ON modes.

## Expected evidence

Intent delivery trace, consumed extra, resulting state change, and the ON control result.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
