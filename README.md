# Settlr

Settlr is an Android app for splitting shared expenses within groups of friends, roommates or travel companions. It keeps track of who paid for what, calculates everyone's balance and shows the smallest number of payments needed to settle up.

## Table of Contents

- [About](#about)
- [Features](#features)
  - [Debt Simplifier](#debt-simplifier)
  - [Expense splitting](#expense-splitting)
  - [Groups and friends](#groups-and-friends)
  - [Settlements](#settlements)
  - [Notifications](#notifications)
  - [Accounts and security](#accounts-and-security)
- [Prerequisites](#prerequisites)
  - [Building and running](#building-and-running)
  - [Running the tests](#running-the-tests)
  - [Backend setup](#backend-setup)
- [Resources / Tech Stack](#resources--tech-stack)
- [Project Structure](#project-structure)

## About

Shared costs get messy fast. After a weekend trip or a month of living together, it is hard to remember who paid for groceries, who covered the fuel and who still owes whom. Settlr solves this by letting group members record expenses as they happen. The app then works out each person's balance and turns a tangle of small debts into a short, clear list of transfers.

The app is written in Kotlin with Jetpack Compose and uses Supabase as its backend, so all data is synced between the devices of every group member. Money is always handled in whole cents to avoid rounding errors, and the business rules (who can edit an expense, who can approve a payment, which currency a group uses) are enforced on the server as well as in the app.

Settlr was created as a university project.

## Features

### Debt Simplifier

The core of the app is a minimum cash flow algorithm ([`DebtSimplifier.kt`](app/src/main/java/com/example/settlr/data/model/DebtSimplifier.kt)) that reduces the number of payments needed to settle a group.

For every member the app computes a net balance (`paid - owed shares + settlements sent - settlements received`). The algorithm then:

1. Matches exact debtor/creditor pairs first (for example, someone who owes 50.00 and someone who is owed 50.00).
2. When up to 12 members with non-zero balances remain after step 1, runs an exact `O(k * 2^k)` bitmask dynamic programming search that splits them into the largest possible number of zero-sum subsets. This yields the mathematically minimal number of transfers.
3. For larger groups, falls back to a greedy matcher that pairs the largest debtor with the largest creditor, which needs at most `k - 1` transfers.

Ties are always broken by user ID, so every member's device computes exactly the same plan from the same data. Debt simplification is an opt-in setting per group, and the app shows how many transfers were cut compared to plain pairwise debts.

### Expense splitting

- Six split methods: equally, exact amounts, percentages, shares (weights), equal split with per-person adjustments, and itemized receipts where each item is split between selected people.
- Expenses paid by several people at once.
- A default split rule per group.
- Largest remainder apportionment, so the shares always add up to the exact total, down to the last cent.
- Expense categories, editing and deleting (allowed for the author and the group owner).
- Quick expense entry from the main screen.

### Groups and friends

- Create groups with a name, emoji and currency.
- Invite people with a random, revocable invite code or a QR code that can be scanned in the app.
- Add participants from the phone's contact list.
- Friends view with the overall balance with each person across all shared groups.
- Activity feed with filters for expenses, settlements and membership changes.
- Group currency guard: a group's currency cannot be changed once it contains expenses or settlements.

### Settlements

- Two-sided confirmation: the debtor records a payment (cash, bank transfer or BLIK) and the creditor approves or rejects it.
- The debtor can withdraw a pending payment that was recorded by mistake.
- Optimal settlement plan view based on the Debt Simplifier.
- Payment details (BLIK phone number and IBAN) visible only to people who share a group with the user.

### Notifications

- Payment reminders that can be sent to a single person or to everyone who owes money.
- In-app notification list and system notifications, synced in the background every 15 minutes with WorkManager.

### Accounts and security

- Sign up and log in with email and password, or with Google Sign-In (Credential Manager).
- Password reset through an email link that opens the app directly.
- Session tokens stored in `EncryptedSharedPreferences` with automatic token refresh.
- Optional biometric lock (fingerprint or face) when opening the app.
- Profile editing, avatars, email change with re-authentication, and account deletion that keeps other members' balances intact.
- Row Level Security policies and server-side RPC functions in Supabase protect every table.

## Prerequisites

To compile and run this project, make sure you have:

- **Android Studio**, a recent version that supports Android Gradle Plugin 9.4 (the IDE ships with a compatible JDK).
- **JDK 17 or newer** if you build from the command line.
- **Android SDK Platform 37** (installed through the Android Studio SDK Manager).
- **An Android device or emulator** running Android 7.0 (API 24) or newer, with Google Play services. Play services are required for Google Sign-In and the QR code scanner.
- **An internet connection**, since all data is stored in Supabase.

### Building and running

1. Clone the repository:

   ```bash
   git clone https://github.com/qShuan/settlr.git
   ```

2. Open the project folder in Android Studio and wait for the Gradle sync to finish.
3. Select a device or emulator and press **Run**.

To build a debug APK from the command line:

```bash
# Windows (PowerShell / cmd)
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

The APK is generated in `app/build/outputs/apk/debug/`.

### Running the tests

The project contains an extensive set of JVM unit tests for the models, repositories, view models and the Debt Simplifier:

```bash
# Windows (PowerShell / cmd)
.\gradlew.bat test

# macOS / Linux
./gradlew test
```

### Backend setup

The app is preconfigured to use the project's Supabase instance, so no extra setup is needed to run it. To connect it to your own Supabase project:

1. Create a new project at [supabase.com](https://supabase.com).
2. In the Supabase SQL Editor, run the scripts from the [`supabase/`](supabase) folder one by one, in this order (later scripts depend on functions and tables created by earlier ones):

   | # | Script | What it adds |
   | --- | --- | --- |
   | 1 | `base_schema.sql` | Core tables (users, groups, members, expenses, splits) and their base RLS policies |
   | 2 | `join_group.sql` | Membership helper, member policies, creator added as owner |
   | 3 | `join_group_by_code.sql` | Invite codes and rate-limited joining |
   | 4 | `simplify_debts.sql` | Simplify debts setting, owner check, group update policy |
   | 5 | `delete_group.sql` | Group deletion |
   | 6 | `expenses.sql` | Expense policies and the first version of `create_expense` |
   | 7 | `advanced_split_rules.sql` | Multiple payers, itemized splits, default split per group |
   | 8 | `expense_edit_delete.sql` | Editing and deleting expenses |
   | 9 | `settlements.sql` | Settlements table, policies and RPC functions |
   | 10 | `group_currency_guard.sql` | Currency checks for expenses and groups |
   | 11 | `payment_details.sql` | BLIK phone number and IBAN |
   | 12 | `notifications.sql` | Notifications and payment reminders |
   | 13 | `delete_my_account.sql` | Account deletion |
   | 14 | `members_and_search_rpc.sql` | User search and member management |
   | 15 | `update_my_account_profile.sql` | Username changes |
   | 16 | `change_my_email.sql` | Email sync after a confirmed email change |
   | 17 | `google_oauth_user_trigger.sql` | Profile row created for every new account (email and Google) |
   | 18 | `user_avatars.sql` | Avatar column and the `avatars` storage bucket |

   The remaining scripts (`fix_create_expense_overloads.sql`, `settlement_withdraw.sql`, `email_for_username.sql`) only migrate older databases and therefore should not be needed on a fresh project.

3. Enable the Email and Google providers in **Authentication** (configure your Google Web Client ID in the Google provider settings, and Client Secret if you also want the browser PKCE fallback) and add `settlr://reset-password` and `settlr://auth-callback` as redirect URLs.
4. Put your project URL, publishable key and Google Web Client ID in [`SupabaseConfig.kt`](app/src/main/java/com/example/settlr/data/remote/SupabaseConfig.kt).

## Resources / Tech Stack

| Area | Technology |
| --- | --- |
| Language | [Kotlin](https://kotlinlang.org/) |
| UI | [Jetpack Compose](https://developer.android.com/compose) with [Material 3](https://m3.material.io/) |
| Architecture | MVVM (ViewModels, repositories, Kotlin Coroutines) |
| Backend | [Supabase](https://supabase.com/) (PostgreSQL, Auth, Storage, Row Level Security, RPC functions) |
| Networking | [Retrofit](https://square.github.io/retrofit/), [OkHttp](https://square.github.io/okhttp/), [Gson](https://github.com/google/gson) |
| Authentication | Supabase Auth, [Credential Manager](https://developer.android.com/identity/sign-in/credential-manager) with Google ID |
| Background work | [WorkManager](https://developer.android.com/topic/libraries/architecture/workmanager) |
| Security | [AndroidX Security Crypto](https://developer.android.com/jetpack/androidx/releases/security), [AndroidX Biometric](https://developer.android.com/jetpack/androidx/releases/biometric) |
| QR codes | [ZXing](https://github.com/zxing/zxing) (generation), [Google Code Scanner](https://developers.google.com/ml-kit/vision/barcode-scanning/code-scanner) (scanning) |
| Testing | JUnit 4, OkHttp MockWebServer, kotlinx-coroutines-test, Espresso |
| Build | Gradle (Kotlin DSL) with a version catalog |

## Project Structure

```
settlr/
|-- app/src/main/java/com/example/settlr/
|   |-- data/
|   |   |-- local/        # Encrypted session, preferences, biometrics, notification worker
|   |   |-- model/        # Domain models, split calculator, Debt Simplifier, money helpers
|   |   |-- remote/       # Retrofit services, DTOs, Supabase config, session manager
|   |   `-- repository/   # Repositories combining remote and local data
|   `-- ui/
|       |-- components/   # Reusable Compose components and bottom sheets
|       |-- screens/      # App screens
|       |-- theme/        # Colors, typography, shapes
|       `-- viewmodels/   # ViewModels for each feature
|-- app/src/test/         # Unit tests
`-- supabase/             # SQL scripts (schema, RLS policies, RPC functions, triggers)
```
