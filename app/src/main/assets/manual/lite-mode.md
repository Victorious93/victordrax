# Lite Mode (No-Root)

VictorDrax is useful on a stock Android phone. **Lite Mode (No-Root)** does not need `su`, Shizuku, VictorSuite, or the ANDRAX-NG core. **Full mode** is the rooted or Shizuku path that drives ANDRAX-NG.

Authorized testing only. Lite tools use the same engagement rules as every other run.

## When Lite mode turns on
**Settings → Operating mode**:

- **Auto** (default) — Lite mode when root or Shizuku and the ANDRAX-NG core are not both available.
- **Full** — always present Full mode.
- **Lite** — always present Lite mode.

When Lite mode is active, the dashboard and tool library show a **Lite Mode (No-Root)** banner.

## Catalog badges
Each tool is marked **Lite (No-Root)** or **Needs Root / Core**. The **Lite-ready only** chip hides tools that need the core, so an unrooted phone does not open a dead end.

These screens are Lite-ready:

- TCP Connect Port Scanner
- HTTP/HTTPS Header & TLS Inspector
- DNS Lookup Inspector
- Nmap XML import
- Findings
- Offline CVE lookup
- Explain-only AI helper
- Audit log
- Markdown and PDF reports

## Built-in Lite tools
Open them from **Tools**, **More**, or the dashboard tiles.

Every Lite run needs:

1. An active engagement.
2. Full authorization: who, date, signed document, and an end date that has not passed.
3. A target inside scope (IPv4, IPv6, CIDR, or hostname). A CIDR range is not a live Lite target; enter one host.
4. A hostname is resolved at launch. If an address is outside the IP/CIDR scope, you confirm before the run.
5. The launch or the refusal is written to the engagement audit log.

### TCP Connect Port Scanner
A pure socket connect scan. Presets: Web, Top 20, or a custom list/range (at most 1024 ports). Timeout is configurable. Each port is open, closed, or filtered, with a simple service name. **Save to engagement** stores a finding. **Check offline CVEs** opens the bundled catalog.

### HTTP/HTTPS Header & TLS Inspector
Enter an in-scope `http://` or `https://` URL. The inspector shows status, HSTS, CSP, X-Content-Type-Options, X-Frame-Options, Referrer-Policy, and the Server banner. For HTTPS it shows certificate subject, issuer, validity dates, days until expiry, and protocol. Missing headers, a self-signed certificate, or a certificate that is expired or close to expiry are highlighted. **Add finding** stores the result.

### DNS Lookup Inspector
Enter an in-scope hostname or IP. The inspector resolves A, AAAA, and reverse PTR records and marks each address as inside or outside the engagement's IP/CIDR scope.

## Self-check
On an unrooted phone, **More → Self-check** shows **Lite mode ready**. Root, Shizuku, the root module, VictorSuite, nmap, and the ANDRAX-NG core are **Optional** for Full mode. The phone is not treated as broken.

## Full mode
Full mode still needs privilege (root or Shizuku) and the ANDRAX-NG core for Kali tools, workflows, the payload builder, BeEF, MITM, VNC, and afos-ng. See **Privilege modes** and **Installer & rootfs**.

ANDRAX is by Weidsom Nascimento / The Cracker Technology. ANDRAX-NG is by SNAKE Security. Authorized testing only.
