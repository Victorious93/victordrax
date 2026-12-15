# BeEF-XSS control panel

**More → BeEF-XSS control panel** is an in-app front end for BeEF (the Browser Exploitation Framework), which runs inside VictorSuite.

## What you can do
- **Start / stop** BeEF in VictorSuite.
- See **hooked browsers** in a dashboard.
- Run **modules** against a hooked browser.

## Authorized use only
BeEF hooks browsers. Use it only within an authorized engagement, against targets that consented and are in scope. The panel carries the authorized-use banner.

Starting BeEF, connecting to its API, launching a module, and the hooked-browser poll each check the engagement again at the moment you use them.

A module runs only when every identifier BeEF reported for that browser is inside the engagement scope: the browser IP, the page domain, and the host of the page URL. An in-scope domain does not override an out-of-scope IP. If any of those values is present and outside scope, the module is refused. A blank value is skipped. If BeEF reported no identifier at all, the module is refused.

When the authorization window ends, polling stops. The panel offers to stop the BeEF process in VictorSuite. A BeEF process that is already running keeps running until you stop it.

The BeEF password is encrypted on this device before it is saved. It is not written to the tool log. The REST token stays in memory and is not saved.
