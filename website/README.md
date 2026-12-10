# TVM Pro Web

React, TypeScript, and Vite power the interface. A single Node.js server runs Vite in development and serves the static production build.

## Run locally

Requires Node.js 22.18+ on the Node 22 line, or Node.js 24+.

```powershell
cd website
npm ci
npm run dev
```

Open http://127.0.0.1:5173. If that port is busy, set `$env:PORT = '5187'` before starting the server and open the matching URL.

## Production

```powershell
npm run build
npm start
```

The production build also supports deployment from `dist` at the root of an HTTPS static host. The production service worker enables offline use after assets are cached.

## Features

- Basic and Advanced TVM, with separate rate, payment, and compounding frequencies and a Canadian mortgage preset.
- Ten financial tools, amortization, balance charts, rate-of-return analysis, examples, and formulas.
- Searchable calculation history, CSV export, browser printing and saving as PDF, and sharing.
- Browser-local settings and history, with precision, number formats, and AMOLED dark mode.
- Browser exam sessions with a timer, temporary teacher PIN, and configurable calculator access.

The website uses the existing browser storage keys. Open it on the same origin, including the same port, to retain saved calculations and settings. Exam controls apply inside the browser. Android Lock Task, screen pinning, and QR exam setup remain Android features.
