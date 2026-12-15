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

- an exact host or IPv4 address — `example.com`, `10.0.0.5`
- a domain (matches it and any sub-domain) — `example.com` matches `api.example.com`
- a wildcard domain — `*.example.com`
- an IPv4 CIDR range — `10.0.0.0/24`

## Hostnames and addresses
Hostname scope entries are matched by name and may resolve to addresses outside the authorized range. Before a scan of a hostname, VictorDrax resolves it and warns when a resolved address is outside the engagement's IP and CIDR entries. The warning asks you to confirm. It does not block a test you choose to continue.

## In-scope checks
Before any tool, scan, workflow or scheduled run executes, VictorDrax checks the target against the engagement's scope. IPv4 targets match an exact IP or a containing CIDR; hostnames match exactly or as a subdomain; wildcard entries match strict subdomains. Anything out of scope is refused.
