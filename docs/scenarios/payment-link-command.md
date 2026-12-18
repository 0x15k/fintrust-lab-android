# payment-link-command

- **Plant class:** Deep-link reference reaches the command interpreter
- **Component:** `PaymentLinkActivity`
- **Vulnerability IDs:** `VULN-9026`, `VULN-0055`, `VULN-0050`
- **Sector / level:** payments / L2
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the existing payment-link entry point with a controlled reference value.

## Method

Feed a runtime-generated canary through the reference path and compare OFF/ON behavior without relying on a sample-specific token.

## Expected evidence

The submitted value, command-path observation, output or side-effect, and the ON control result.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
