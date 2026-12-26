# Engagements & scope

An **engagement** is an authorized piece of work. Everything you do should belong to one.

## Authorization model
An engagement counts as *authorized* only when all of these are present:

1. **Authorized by** — the name of the person or organization who authorized the test.
2. **Authorization date** — when it was authorized.
3. **Signed authorization document** — a file you attach (stored as a content:// URI via the Android file picker).
4. **End date** — the last day of the test window.

New engagements need an end date before they can be authorized. Engagements saved before end dates existed keep a blank end date. The next time you open one, VictorDrax asks you to set it, and a tool or workflow run is refused until you do.

The end date is saved only by **Authorize** or **Re-authorize**. That step records who authorized the window and when. Extending the date later uses the same step.

Until authorization is complete, the engagement shows as unauthorized and scope-gated actions are blocked.

## After the end date
Once the end date has passed, the engagement shows **Expired**. Tool runs, workflow runs, payload builds, BeEF actions and scheduled scans are refused, with a message that names the date. A schedule that fires after the window is not started, and that schedule is paused. You can still review findings and write the report. To run again, re-authorize with a new end date.

A payload file already written, and a Metasploit handler already started, stay in place when the window ends. Delete the file in VictorSuite and quit msfconsole yourself. The handler keeps accepting callbacks until you do. The BeEF panel stops polling hooked browsers when the window ends and offers to stop the BeEF process. A BeEF process that is already running keeps running until you stop it.

Opening a tool from its detail page uses the same rule. An incomplete authorization record cannot be overridden.

## Scope entries
Scope defines the targets you are allowed to touch. A scope line can be:

- an exact host, IPv4 address or IPv6 address — `example.com`, `10.0.0.5`, `2001:db8::1`
- a domain (matches it and any sub-domain) — `example.com` matches `api.example.com`
- a wildcard domain — `*.example.com`
- an IPv4 or IPv6 CIDR range — `10.0.0.0/24`, `2001:db8::/32`

IPv6 lines are checked and stored in compressed lowercase form. An IPv6 CIDR is stored as the network address of that prefix. IPv4 and IPv6 do not match each other. A line that is not a hostname, wildcard, address or CIDR is rejected when you save.

## Hostnames and addresses
Hostname scope entries are matched by name and may resolve to addresses outside the authorized range. When a tool or workflow run starts against a hostname, VictorDrax resolves it again (IPv4 and IPv6) and warns when a resolved address is outside the engagement's IP and CIDR entries. The warning asks you to confirm. It does not block a test you choose to continue. The same check runs when you schedule a scan. If a later run resolves to an address you have not confirmed, that run is not started and the schedule is paused.

## In-scope checks
Before any tool, scan, workflow or scheduled run executes, VictorDrax checks the target against the engagement's scope. IPv4 and IPv6 targets match an exact address or a containing CIDR of the same family; hostnames match exactly or as a subdomain; wildcard entries match strict subdomains. Anything out of scope is refused.

## CVE lookup and AI helper
From the engagement screen you can open **Offline CVE lookup** and **AI triage & writing helper**. Both are advisory. The helper never runs tools and never changes scope or authorization.

## Audit log
Each engagement has an append-only audit log. Open it from the engagement screen. VictorDrax records engagement creation, authorization and re-authorization (who, date, document, end date), scope lines added, edited or removed, tool, workflow, payload, BeEF and scheduled runs that were launched or refused by the gate, and findings added or updated.

Each row stores a sequence number, timestamp, event type, summary, the previous row's SHA-256 hash, and its own hash. The Audit Log screen shows **Verified** or **Tampered** and names the first broken sequence. You can copy or export the log. Passwords and other secrets are not written to summaries.

## Imported results
Scan import (nmap XML, grepable, JSON or CSV) and the network-discovery import flag any host whose address is outside the engagement scope. A name that is in scope does not hide an address that is not. Those hosts stay visible and are marked **outside scope**. They are not saved as findings unless you confirm that one host.
