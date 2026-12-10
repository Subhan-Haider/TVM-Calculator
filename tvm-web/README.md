# TVM Pro Web

From this folder, run:

```powershell
npm ci
npm run dev
```

Open http://127.0.0.1:43117. Express serves the React/Vite site and /api/health on the same origin. Requires Node.js 22.18+ or Node.js 24+. Set PORT to change the port.

Run `npm test` for finance checks and `npm run build` to type-check and produce the installable build. Use `npm start` to serve the build. The production service worker supports offline calculations after a successful online load on HTTPS or localhost. Installation varies by browser.

## Calculators and workspace

- Basic and Advanced TVM solve PV, PMT, FV, rate, and periods. Advanced supports independent quote, payment, and compounding frequencies, including a Canadian mortgage preset.
- Financial tools cover simple, compound, continuous and variable interest, annuities, perpetuities, rate conversion, inflation, uneven cash flows and NPV, IRR, scenarios, loan, mortgage, savings growth, percentages, and investment return.
- TVM includes amortization and an interactive balance chart, examples, formulas, automatic and named history, draft recovery, CSV export, Print / Save PDF, sharing, locale, currency display and decimal precision. Currency selection formats amounts without converting them.
- Investment return includes total return with an optional holding period for lump sums, CAGR for timed lump sums, and annualized money-weighted return for recurring investments. A search-based rate solver can miss closely spaced or tangent roots. Fractional amortization uses an equivalent partial payment to reconcile to the TVM equation.

## Teacher mode

Set a six-digit PIN and a duration, choose the permitted TVM modes and solve buttons, and select which of settings, amortization, rate of return, and explanations to make available. The setup displays a recovery code. The session keeps its deadline across refreshes and ends through teacher PIN or recovery code. History, saved drafts, general financial tools and sharing are hidden during exams. Opening the exam calculator requires a Continue action and requests fullscreen on browsers that support it. After the exam begins, hiding the page, losing window focus, exiting fullscreen or reloading pauses access to the calculator. A teacher PIN or recovery code is required to resume and the timer keeps running. The browser may show its own warning before leaving or reloading. Local logs record observed interruptions. Review those events immediately after ending the exam.

The rules are browser-local. Users can close the browser, change profiles, clear data or modify local storage, switch apps, and leave fullscreen. Interruption records are local observations and can be incomplete. Android Lock Task, screen pinning, managed-device policy and QR setup require the Android app. There is no shared teacher dashboard, one-time student enrollment, SQLite server store, or Android synchronization API. Android source was present locally.
