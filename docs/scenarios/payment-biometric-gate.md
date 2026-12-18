# payment-biometric-gate

- **Plant class:** Biometric result not bound to a CryptoObject
- **Component:** `ConfirmPaymentActivity`
- **Vulnerability IDs:** `VULN-0021`
- **Sector / level:** payments / L1
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the payment confirmation gate with secure mode OFF, then repeat on the same component with secure mode ON.

## Method

Compare an uninstrumented biometric gate with an authorized instrumented attempt. Record the bound or unbound result path and the same-component OFF/ON difference.

## Expected evidence

Gate state before and after, attributable hook telemetry, and the payment-confirmation UI transition or refusal.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
