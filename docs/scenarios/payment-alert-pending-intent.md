# payment-alert-pending-intent

- **Plant class:** Mutable PendingIntent exposes a privileged inner intent
- **Component:** `PaymentAlertActivity`
- **Vulnerability IDs:** `VULN-0053`
- **Sector / level:** payments / L1
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Create the existing payment alert PendingIntent in both secure modes.

## Method

Inspect mutability and exercise an authorized controlled modification before dispatch.

## Expected evidence

PendingIntent flags, delivered inner intent, privileged action or refusal, and paired OFF/ON observations.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
