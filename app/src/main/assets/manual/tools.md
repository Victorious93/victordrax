# Running tools

The **Tools** tab is the tool library. Tools are grouped by category and marked as Kali **Top 10** where applicable. Each row is badged **Lite (No-Root)** or **Needs Root / Core**. Search and filter by name, favorites, category, or **Lite-ready only**. Lite tools open inside VictorDrax. See **Lite Mode (No-Root)**.

## Three kinds of tool
- **GUI form tools** — tools with a full data-driven form (for example nmap). You fill fields, VictorDrax builds a safe, argv-escaped command, and runs it through the terminal. The target must be in scope.
- **Metasploit builder** — builds an `msfconsole` resource script from your inputs.
- **Launch-only desktop tools** — heavy Java/desktop GUIs (for example Burp, Wireshark) that open through the **VNC desktop** rather than a form.

## Safety
Every form validates its target against the active engagement's scope before it will run. A hostname is resolved at that moment. If an address is outside the engagement's IP and CIDR scope, you confirm before the run starts. Pasted nmap output flags hosts that are outside scope. Commands are argv-escaped so inputs cannot break out into extra shell commands.

## Payload and listener builder
**More → Payload & listener builder** generates an `msfvenom` payload and a matching Metasploit handler for your own authorized test. It does not deploy, spread, or persist anything.

The form asks for the **target** the payload is for. That target must be inside the active engagement's scope before a payload or a listener can be built. LHOST is your listener address. It is not a substitute for the in-scope target. The target is stored on the tool run. It is not placed on the command line.

Build and listener both reload the engagement and check the full authorization (who, date, signed document, and an end date that is still ahead) immediately before anything is sent to VictorSuite.

A payload file already written, and a handler already started, stay in place after the authorization window ends. The handler keeps accepting callbacks until you quit `msfconsole`. Delete the payload file in VictorSuite and quit `msfconsole` yourself.

## Tool page
Each tool page shows its description, usage, a safe default (help) command, and a documentation link upstream.

**Open in VictorSuite** requires the same full authorization record as a form: who, date, signed document, and an end date that has not passed. An incomplete record has no override, and an expired window stays blocked. The check runs again when you tap the button.
