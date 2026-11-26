# TVM Calculator - Offline Time Value of Money Calculator with Teacher Exam Mode

**TVM Calculator** is a native Android financial mathematics application written in Kotlin, Jetpack Compose, and Material Design 3. It focuses exclusively on **Time Value of Money (TVM)** calculations with a streamlined **Basic TVM** calculator, an **Advanced TVM** calculator supporting independent rate/payment/compounding frequencies, an **Amortization Schedule** generator, local **Calculation History**, and a **Teacher-Controlled Exam Mode**.

TVM Calculator operates **100% offline** with zero advertisements, zero tracking or analytics, zero accounts, and zero unnecessary permissions.

---

## Core Features

### 1. Basic TVM Calculator
- **Direct Single-Screen Workflow**: Five rounded numerical fields - **Present Value (PV)**, **Payments (PMT)**, **Future Value (FV)**, **Annual Interest Rate (%)**, and **Number of Periods (N)** - each paired directly beside its own calculation button (`PV`, `PMT`, `FV`, `RATE`, `PERIOD`). Enter any four values and tap the button beside the unknown variable to compute and highlight the result immediately.
- **Inline Controls**:
  - **Compounding Frequency (8 options)**: Annually (`1/yr`), Semiannually (`2/yr`), Quarterly (`4/yr`), Monthly (`12/yr`), Semimonthly (`24/yr`), Biweekly (`26/yr`), Weekly (`52/yr`), and Daily (`365/yr`), synchronized with payment frequency.
  - **Interest Rate Type**: `Nominal` or `Effective`.
  - **Payment Mode**: `End of period` (ordinary annuity) or `Beginning of period` (annuity due).
  - **Decimal Precision**: Quick buttons (`2`, `3`, `4`, `5`) plus full `0–12` precision and locale formatting in Settings.
- **Full Numerical Fidelity**: Supports positive and negative cash flows (inline `±` toggle), zero interest rates, negative interest rates, high-precision internal double storage, and clear mathematical error messages.

### 2. Advanced TVM Calculator
- Switch seamlessly via the top **Basic / Advanced** segmented selector.
- **Inline 3-Element Rate & Periods Rows**:
  - **Rate row**: Interest rate (%) input, inline **Rate Frequency** dropdown (`Annually` through `Daily`), and dedicated `RATE` calculation button.
  - **Periods row**: Number of periods (`N`) input, inline **Payment Period Frequency** dropdown (`Annually` through `Daily`), and dedicated `PERIOD` calculation button.
- **Separate Compounding Selector**: Independent **Compounding** frequency dropdown directly below the five TVM rows (`Annually` through `Daily`), defaulting to Rate = `Annually`, Period = `Monthly`, Compounding = `Monthly`, Rate Type = `Nominal`, Payment Timing = `End`, and Precision = `2`.
- **Canadian Mortgage Support**: One-tap preset for Annual Interest Rate, Monthly Payments (`P/Y = 12`), and Semiannual Compounding (`C/Y = 2`), with live conversion readout distinguishing payment periods from years.

### 3. Calculator Actions & Amortization
- **Amortization**: Full period-by-period loan schedule displaying Period #, Opening Balance, Payment, Principal, Interest, and Closing Balance, plus totals and a Principal vs. Interest accumulation chart.
- **Reset**: Clears active inputs and restores configured defaults.
- **Instructions**: Built-in guide explaining cash flow sign conventions, Basic vs. Advanced modes, and Nominal vs. Effective rates.
- **Examples**: Curated TVM presets (including Compound Growth `PV = -10,000, 5%, N = 10 → FV = 16,288.95`, Canadian Semiannual Mortgage, Retirement Annuity Due, and Zero-Interest Loans).
- **Save & History**: Name and save calculations locally in Room SQLite; search, rename, reopen, duplicate, delete, or export to sanitized **CSV** and **PDF** via Android's Storage Access Framework.
- **Share**: Export formatted calculation summaries through Android's native share sheet (`Intent.ACTION_SEND`).

### 4. Original Modern Design
- **Light Mode**: Clean white backgrounds with **Navy Blue** (`#0F2C4D`) primary and **Teal** (`#0D7C72`) accents.
- **AMOLED Dark Mode**: Pure `#000000` background with crisp contrast and high-legibility JetBrains Mono numerals.
- **Responsive Layout**: Compact vertical stack on phones; two-column side-by-side workspace on tablets and foldables.

### 5. Teacher-Controlled Exam Mode
- **Private Teacher Authentication**: Offline 4–8 digit Teacher PIN hashed with **PBKDF2-HMAC-SHA256** (120,000 iterations, random 16-byte salt) and wrapped via **Android Keystore AES-256-GCM**, protected by progressive rate-limiting lockout and a one-time **Emergency Recovery Code** (never displayed again).
- **Granular Exam Rules**: Configure exam title, duration (`5–180 min`), Basic and/or Advanced mode access, individually permitted calculation buttons (`PV`, `PMT`, `FV`, `RATE`, `PERIOD`), Amortization access, Instructions & Examples access, and locked decimal precision.
- **Data Hygiene**: Starting an exam clears active calculator values and hides/disables History, Save, Share, and Settings.
- **Two Honest Android Security Modes**:
  1. **Personal Device Screen Pinning**: Uses Android's official `startLockTask()` Screen Pinning with explicit consent and transparent limitation disclosure. Detects and logs unpinning, backgrounding, and restarts in the local audit log.
  2. **School-Managed Lock Task Mode (Android Enterprise)**: Supports `DevicePolicyManager` Lock Task whitelisting and `RestrictionsManager` (`res/xml/app_restrictions.xml`) on school IT-provisioned devices. Always reports verified system status honestly (`Verified Lock Task`, `Screen Pinning Active`, or `App-Only Restricted`) - never fakes system security.
- **Credential-Free Config QR**: Share reusable exam rules offline via QR code without ever embedding PINs, hashes, or recovery codes.

---

## Financial Mathematics Reference

Let $P/Y$ be payment periods per year, $C/Y$ be compounding periods per year, and $r_{\text{in}}$ be the entered interest rate (%).
- **Nominal rate** quoted at frequency $F_r$:
  $$j = \frac{r_{\text{in}}}{100} \cdot F_r, \quad i = \left(1 + \frac{j}{C/Y}\right)^{\frac{C/Y}{P/Y}} - 1$$
- **Effective annual rate**:
  $$i = \left(1 + \frac{r_{\text{in}}}{100}\right)^{\frac{1}{P/Y}} - 1$$
- **Core TVM Identity** ($t = 0$ for `END`, $t = 1$ for `BEGIN`):
  $$PV(1 + i)^N + PMT(1 + i \cdot t)\frac{(1 + i)^N - 1}{i} + FV = 0$$
- **Verification Example**: `PV = -10,000`, `PMT = 0`, `Annual Interest Rate = 5%`, `Periods = 10`, `Annual Compounding` $\Rightarrow$ `FV = 16,288.95`.

---

## Build & Testing

- **Build Debug APK**: `gradle :app:assembleDebug`
- **Run Unit & Robolectric Tests**: `gradle :app:testDebugUnitTest`
- **Minimum SDK**: Android 7.0+ (`minSdk 24`, full support for Android 10–16, `targetSdk 36`).
- **School MDM Provisioning**: Deploy via Android Enterprise EMM/MDM, authorize `apps.subhanh.com.tvmpro.xqmzkt` in the Lock Task allowlist, and optionally supply managed restrictions defined in `res/xml/app_restrictions.xml`.
