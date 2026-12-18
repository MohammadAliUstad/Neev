<div align="center">

<h1>Neev</h1>

<p><i>Run your construction sites from one phone: labour, money, material, tasks and GST bills in one place.</i></p>

</div>

---

## Overview

Neev is an Android app for a building contractor. Every site gets its own project with labour and attendance, money in and out, material stock, tasks and site photos, and the overview shows at a glance how much cash is in hand, who owes you and whether the site is making a profit. Quotations and invoices follow Indian GST rules and share as PDF.

Neev is made for one person on one phone: no login, no server and no sync. All data stays on the phone, and one backup file holds everything.

---

## ✨ Key Features

### Projects & Parties
- **Projects:** A list of sites, each with a contract value and the state the site is in.
- **Sample Project:** "Try a sample project" adds a realistic six-week site to explore.
- **Parties:** Clients, suppliers and subcontractors with address, GSTIN and state. A valid GSTIN fills in the state for you, and each party has a statement you can export as CSV.

### Inside a Project
- **Overview:** Cash in hand, a drawing of the building rising with progress, today's tiles (on site, to collect, tasks late, to order, photos), a cost breakdown and profit and loss. Profit leaves out GST.
- **Labour:** Workers and daily wages, attendance (present, half day, absent, overtime) and wages due.
- **Money:** Invoices, payments received and paid, purchase bills, subcontract bills, expenses and wages.
- **Material:** Stock in and out, which can never go below zero, and a "To order" list.
- **Tasks:** Progress and due dates, with late tasks called out.
- **Site Photos:** Photos kept as copies inside the app.

### Bills with GST
- **Quotations & Invoices:** Your business details on top, numbers like `INV/26-27/001` that are unique within each financial year, and long item lists that continue onto the next page.
- **Quotation to Invoice:** Turn a quotation into an invoice in one step and share it as PDF.
- **Correct Tax Every Time:** The site's state decides the place of supply, so CGST + SGST (or UTGST) within a state and IGST between states are chosen for you, at the current 0, 5, 18 and 40% rates.
- **Safe Cancelling:** A cancelled invoice keeps its number and is never deleted.

### Reports & Your Data
- **Daily Report:** Today's note for a site, shared as PDF or text.
- **CSV Exports:** Money and party statements as spreadsheets.
- **Backup & Restore:** One zip file holds the database and every photo. A restore is fully checked before anything changes, and if it fails your old data is put back.

### Look & Feel
- **Blueprint Design:** Each section has its own colour, with headers drawn like blueprints.
- **Charts:** Cost breakdown and progress at a glance.
- **Dark Theme:** For the evenings at the office.

---

## Technical Architecture

```text
Language:             Kotlin
UI Framework:         Jetpack Compose (Material 3)
Architecture:         MVVM
Dependency Injection: Koin
Local Database:       Room
Image Loading:        Coil
Concurrency:          Kotlin Coroutines & Flow
Testing:              JUnit 4
Min / Target SDK:     26 (Android 8.0) / 37
```

### Tech Stack
* **Kotlin** - Modern, concise, and safe programming language.
* **Jetpack Compose** - Declarative UI toolkit for building native Android interfaces.
* **Material 3** - Latest Material Design system for beautiful, accessible UIs.
* **MVVM Architecture** - Separation of concerns for maintainable code.
* **Room Database** - Every project, party, bill and entry, stored on the phone.
* **Koin** - Lightweight dependency injection.
* **Coil** - Site photos.
* **Coroutines & Flow** - Asynchronous programming made simple.

Money is stored as whole paise (`Long`), never as decimals, and the GST rules live in `logic/Gst.kt` with unit tests.

---

## Setup & Installation

### Prerequisites

* Android Studio (latest version recommended)
* JDK 11 or higher
* Android SDK API 26+

### Steps

1. **Clone the Repository**
```bash
git clone https://github.com/MohammadAliUstad/Neev.git
cd Neev
```

2. **Build & Run**
* Open the project in Android Studio
* Sync Gradle files
* Select your target device/emulator
* Click Run ▶️

No backend or API keys are needed.

> **Note:** While Neev is in development, a change to the database layout wipes the data and starts empty. Turn migrations back on before the first real release.

---

## Roadmap

- **Credit notes** for correcting an issued invoice.
- **GST summaries for your accountant**, such as a GSTR-1 style export.
- **Input GST** on purchase bills, to track tax credit.
- **Payments against invoices**, with what each invoice still has outstanding.
- **Photos of bills and receipts** attached to money entries.

---

## 🤝 Contributing

Pull requests are welcome: fork the repo, make your change on a branch, and open a pull request against `main`.

---

## 📄 License

Neev is free and open source software, licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [`LICENSE`](LICENSE) for the full text and [`NOTICE.md`](NOTICE.md) for the copyright notice and additional terms.

In short, you may use, study, modify and share the code. If you distribute a modified version, you must release its full source code under the same license and keep the copyright notices.


### Name and branding

The license covers the code, not the brand. The **Neev** name, the **Yugen Tech** name, the logo and the app icon are **not** licensed under the GPL and remain all rights reserved.

If you publish a fork, give it a different name, icon and application ID, and don't present it as an official Neev release. You're welcome to describe it as "based on Neev" and link back here. See [`NOTICE.md`](NOTICE.md) for details.

### Contributing and licensing

By submitting a pull request, you agree that your contribution is licensed under GPL-3.0-or-later.

---

## Contact

Found a bug or have an idea? [Open an issue](https://github.com/MohammadAliUstad/Neev/issues) or [send an email](mailto:mohammadaliustad@gmail.com).

Neev is made by [Mohammad Ali Ustad](https://github.com/MohammadAliUstad) under [Yugen Tech](https://play.google.com/store/apps/developer?id=Yugen+Tech).
