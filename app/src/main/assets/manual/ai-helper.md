# AI triage and writing helper

Open **Engage → an engagement → AI triage & writing helper**, or **AI triage helper** from a finding.

## Explain-only
The helper explains a finding, suggests a remediation order, and drafts an executive summary or remediation paragraph. It never runs tools, never launches VictorSuite, and never changes engagement scope or authorization. The screen shows the badge **Explain-only · Never runs tools**.

## Offline assistant
The default backend is the built-in offline assistant. It uses the engagement findings and the offline CVE catalog. It needs no network.

## Optional local endpoint
You can turn on a local or private OpenAI-compatible HTTP endpoint, such as an Ollama server on your own LAN. The endpoint is off by default. Enter the URL and model name yourself. Nothing is hardcoded. An optional API key is encrypted on the device with the same AES-GCM pattern used for the BeEF password. The key is not written to logs, audit logs, or reports.

HTTP is accepted only for localhost or a private LAN address. Other hosts must use HTTPS. If the endpoint is unreachable, the helper falls back to the offline assistant.

Remote replies are limited to defensive explanation and remediation writing. A reply that contains exploit or attack material is blocked.

## Copy or insert
Copy a draft, insert an executive summary into the engagement report, or insert text into the finding notes. Review every draft before it goes into a client report.
