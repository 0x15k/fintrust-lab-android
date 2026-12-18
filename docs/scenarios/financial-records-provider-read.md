# financial-records-provider-read

- **Plant class:** Exported ContentProvider resolves statements via a caller filter value interpolated into a quoted SQL comparison behind a partial token blocklist, allowing boolean-break row expansion and cross-table read by an unauthorized IPC caller
- **Component:** `FinancialRecordsProvider`
- **Vulnerability IDs:** `VULN-0067`
- **Sector / level:** payments / L2
- **MASVS mapping:** Unassigned in the extracted ground truth

## Precondition

Reach the exported financial records provider as an unauthorized IPC caller in each secure mode.

## Method

Submit a controlled caller filter that exercises the partial blocklist and compare row selection.

## Expected evidence

Caller identity, query input, returned row scope, any cross-table read, and the ON control result.

## Confirmation boundary

The manifest currently records `device_confirmed=true` and
`analyst_ratified=false`. An intended SAST or DAST
label is not a run result. Keep execution, oracle, analyst review, and
publication decisions distinct.
