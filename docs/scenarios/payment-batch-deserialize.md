# payment-batch-deserialize

- **Plant class:** Unsafe Java deserialization of batch payload
- **Component:** `ImportBatchActivity`
- **Vulnerability IDs:** `VULN-0066`
- **Sector / level:** payments / L2
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the payment-batch import with a controlled serialized payload.

## Method

Compare the deserialization path and resulting state in OFF and ON modes.

## Expected evidence

Payload identity, deserialization trace, resulting effect, and the ON control result.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
