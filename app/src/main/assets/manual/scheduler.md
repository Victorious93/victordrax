# Scan scheduler

Schedule a tool command or a workflow to run later or on a repeat, from **More → Scan scheduler**.

## Intervals
Run once, or recurring: hourly, every 6 hours, daily, or weekly. Scheduling uses Android **WorkManager**, with start and finish notifications.

## Scope is re-checked at run time
Scope and authorization are enforced both when you create a schedule **and** again each time a run fires. If the engagement is no longer authorized, its end date has passed, it has no end date yet, or the target is no longer in scope, that run is blocked and the schedule is switched off. A hostname target is resolved again when the run fires. An address outside the IP and CIDR scope that you already confirmed is allowed. A new outside address holds the run, notifies you, and pauses the schedule until you schedule it again and confirm.

## Authorization end date
Each run checks the engagement's authorization end date. If the end date has passed, or the engagement has no end date yet, the run is not started, you are notified, and the schedule is paused. Extend the end date from the engagement's Re-authorize step before scheduling it again. A hostname target is resolved when you schedule it; if an address falls outside the IP and CIDR scope, you confirm before the schedule is saved. That confirmation is checked again at run time.

## Caveat
"Finished" only means the command was handed to VictorSuite. Because its sessions are interactive, the app cannot see the actual completion of the command.
