# checkout-intent-forward

- **Plant class:** Intent redirection forwards an attacker-supplied inner intent
- **Component:** `CheckoutRedirectActivity`
- **Vulnerability IDs:** `VULN-9032`, `VULN-0069`
- **Sector / level:** payments / L2
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the checkout redirect component with a controlled inner intent.

## Method

Compare whether the supplied inner intent is forwarded in OFF and ON modes.

## Expected evidence

Outer and inner intent traces, reached destination, effect, and the ON control result.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
