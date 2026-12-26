# Findings manager

Findings live under an engagement (**Engage → an engagement → Findings**).

## What a finding holds
- Title and description
- Severity (with severity chips)
- Status, tags and target
- Evidence file paths (attach via the file picker)

## Tool-run log
Tool and workflow runs are recorded in a `tool_runs` log. From a run you can spawn a **pre-filled finding draft**. Note: runs record the *command* used — tool stdout is not captured because VictorSuite sessions are interactive and do not send output back.

## Filtering
The findings screen supports severity chips, text search, filtering and sorting. Runs and findings recorded only for authorized engagements.

## Offline CVE cards
Editing a finding shows matching offline CVE or advisory cards. **Insert remediation into finding** copies the catalog steps into the remediation field. See **Offline CVE lookup**.

## Explain this finding
**Explain finding** uses the offline assistant. **AI triage helper** opens the explain-only writing helper. Neither action runs a tool.
