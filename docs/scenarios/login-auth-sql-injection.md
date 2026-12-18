# login-auth-sql-injection

- **Plant class:** Local SQLite auth query built by string concatenation behind a bypassable blocklist
- **Component:** `LoginActivity`
- **Vulnerability IDs:** `VULN-0067`
- **Sector / level:** onboarding / L1
- **MASVS mapping:** MASVS-CODE (flow-map association)

## Precondition

Reach login with secure mode OFF and a known local account state; repeat with ON.

## Method

Submit the flow map's controlled boolean-break password probe and compare authentication transitions.

## Expected evidence

Input, query-path observation, dashboard or login-screen state, and paired OFF/ON outcome.

## Confirmation boundary

The manifest currently records `device_confirmed=false` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
