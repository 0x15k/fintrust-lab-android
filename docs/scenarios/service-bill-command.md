# service-bill-command

- **Plant class:** Service bill reference reaches the command interpreter
- **Component:** `ServiceBillActivity`
- **Vulnerability IDs:** `VULN-9026`, `VULN-0050`
- **Sector / level:** payments / L2
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the service-bill reference entry point with a controlled reference value.

## Method

Compare how the same reference reaches the command interpreter in OFF and ON modes.

## Expected evidence

The submitted value, interpreter observation, resulting effect, and the ON control result.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
