# A backpack changes hands

**Five minutes with two browser profiles.** Use a local development database with fictional data. Start the [stack](../README.md#run-locally-on-windows), verify two members via [Mailpit](http://localhost:8025) and check that both models are loaded. Keep mail, private evidence, tokens and the code off the shared screen. Mailpit is a shared development inbox. Pre-stage the reports if CPU inference is still warming up.

![LostLink home screen](screenshots/home.png)

| Time | Action in the browser | What to point out |
|---|---|---|
| 0–1 min | In profile A report a lost blue canvas backpack near a library. In profile B report finding a navy backpack nearby a little later. Use similar fictional pictures and keep one identifying detail private. | Search shows an approximate location. Private details give the finder something independent to verify. |
| 1–2 min | In A open the lost report and **View potential matches**. Compare photos and reasons. | Ask which evidence might distinguish two identical bags. A close score alone cannot resolve that. |
| 2–3 min | Choose **Claim this item**, confirm the linked lost report and answer the hidden-feature question privately. Switch to B and open **Claims**. | The notification leads to a restricted conversation. Proof belongs in the private review. |
| 3–4 min | In B start review and approve after checking the detail. Refresh public search. | The bag leaves search while reserved. Approval and physical collection are distinct events. |
| 4–5 min | Check A's latest email off screen. Simulate collection, enter the code privately in B and confirm return. Open **Claims → Recovery history** in both profiles. | Show the custody timeline. Explain why retrying the return cannot create another recovery. |

![Explained comparison from the live test](screenshots/comparison.png)

| Mobile alert | History after collection |
|---|---|
| <img src="screenshots/notification.png" width="280" alt="Mobile claim notification"> | <img src="screenshots/custody.png" width="320" alt="Custody events from the completed claim"> |

## Reproduce the illustrated run

Use a dedicated local stack without unrelated reports or messages in view. From the root with Node, Edge and the [test prerequisites](TESTING.md) installed, run the following in a fresh PowerShell window. The test registers three fictional users, submits original drawings as uploads, exercises competing claims and writes four PNGs over the gallery. It creates real local records. Review every image for unrelated content before sharing.

```powershell
Set-Location frontend
npm.cmd ci
$env:BROWSER_CHANNEL='msedge'
$env:PORTFOLIO_CAPTURE='1'
npx.cmd playwright test --workers=1 -g 'private claim, proof'
Remove-Item Env:PORTFOLIO_CAPTURE
Set-Location ..
```

[Scenario](../frontend/e2e/reports.spec.ts) · [Illustration and screenshot helper](../frontend/e2e/portfolio.ts). The test uses API setup and browser interactions. The score can vary with inputs and model versions.

**If the pair is missing**, check [status](http://localhost:3000/api/v1/status), the worker and broker, then verify opposite report types, different owners, active status and organization consent. Open the found report directly to demonstrate claims while processing recovers. Identify any saved screenshot as a previous run. For expired codes use the latest valid handover message and the [recovery guide](CLAIMS_AND_RECOVERY.md).
