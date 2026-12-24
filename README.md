# Agent Relay for Android

The phone app for [Agent Relay](https://github.com/aryanbansal73/agent-relay): approve your agents' work, watch it run and start new tasks from anywhere. Native Kotlin and Jetpack Compose.

<p>
  <img src="docs/pair.png" width="260" alt="First run: one button, Scan QR code">
  <img src="docs/home.png" width="260" alt="Home: tasks that need you, with Approve and Reject">
</p>

## What it does

- **One scan to set up.** In the dashboard open Settings → Connect a phone and scan the QR code. Nothing to type: the code carries the hub address and a one-time pairing code, which the app trades for its own revocable sign-in.
- **The inbox is the app.** Tasks that need you come first, each with Approve and Reject. Below them: what is running now (live), then recent results.
- **Approvals feel like payments.** Approving asks for your fingerprint, face or screen lock. Restricted tasks open the hub's passkey page in a browser tab, so your passkey still guards them.
- **Approve from the notification.** The app checks the hub every 15 minutes in the background and notifies you when a task needs approval, is ready to review, or failed. Approve opens straight to the fingerprint check; Reject works without opening the app.
- **Instant alerts, no Google account.** Turn on Settings → Instant alerts with a [UnifiedPush](https://unifiedpush.org) app such as ntfy installed. A push only tells the app to check the hub; it holds no task text, and the app ignores its content. Without it the 15-minute check stays.
- **See every machine's sign-in.** Machines lists what each one is signed in to and how your Claude and ChatGPT plans are doing. Home warns you when a machine is signed out, with the command that fixes it.
- **Start a task in seconds.** Type or dictate what you want. Auto picks the type, effort and agent, and a live line tells you what it will do ("Looks like a bugfix, starts at low effort, goes to claude-code on laptop"). Access presets (Read only, Edit and test, Full) replace six checkboxes.
- **Steer or stop** a running task from its page. Pause all work from Settings.
- Plain words everywhere: "Needs approval", "Working", "Ready to review", never raw state names.

## Set up

1. Run the hub somewhere your phone can reach. Best: on a tailnet with `tailscale serve`, started with `--origin https://<name>.ts.net`. A LAN address works too; the app warns that it is not encrypted. See the hub's [setup guide](https://github.com/aryanbansal73/agent-relay/blob/main/docs/setup.md).
2. Install the app: download `app-debug.apk` from the latest [build](../../actions) run, or build it (below), and open it on the phone.
3. Dashboard → Settings → **Connect a phone** → scan. Revoke the phone there at any time.

## Build

Needs JDK 17+ and the Android SDK (compileSdk 37.1).

```bash
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:recordRoborazziDebug   # renders screens to app/build/outputs/roborazzi without a device
```

## Hub API used

`POST /v1/phones/redeem` (pairing), `GET /v1/mobile/feed`, `GET /v1/tasks/{id}/plan`, `POST /v1/tasks/{id}/decisions|stop|steer|approval-requests`, `POST /v1/tasks`, `POST /v1/routing/classify`, `GET /v1/fleet`, `GET /v1/accounts`, `POST /v1/accounts/{adapter}/resume`, `PUT|DELETE /v1/mobile/push`, `POST /v1/control/pause`. A phone token cannot pair machines or phones, change routing, policies or triggers, or approve restricted tasks without a passkey.

## Not done yet

- Encrypted pushes. The hub sends its pointer unencrypted, which ntfy accepts. Push apps that insist on encryption won't deliver it.
- Tested with unit tests and rendered screens, not yet on a physical phone against a live hub.
- No release signing or Play Store listing.
