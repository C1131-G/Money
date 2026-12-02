# Cmon

Native Android money tracker built with Kotlin, Jetpack Compose, Supabase, and the same sign-in design as the Task app. It has a separate Android application ID (`com.cibi.money`) and a separate `money_entries` table. The Task app's tables are untouched.

## Build

Requires Node.js, pnpm 12.9.1, JDK 17, and Android SDK Platform 36. Open `apps/android` in Android Studio or run:

```sh
pnpm install
pnpm check
```

Set `MONEY_SUPABASE_URL` and `MONEY_SUPABASE_PUBLISHABLE_KEY` to the **same** project URL and publishable key as the Task app. These are build-time variables. Use a publishable key, never a service-role key. The same existing Supabase email and password signs in to both apps.

Apply `supabase/migrations/20261202000000_money_entries.sql` to that project before saving entries. Row level security restricts each entry to its owner. Amounts are stored as integer minor units; this starter screen uses INR.

The earlier SQL files in `supabase/migrations` are the existing Task project migration history. They are included so the Supabase CLI can compare this repository with the shared project; they were already applied and were not run again during Cmon setup.

## CI and release

GitHub Actions runs formatting, Android Lint, unit tests, and a debug build on pushes and pull requests. On `main`, it also builds a signed APK and publishes `cmon-0.1.0.apk` to a GitHub release. Configure repository variables `MONEY_SUPABASE_URL` and `MONEY_SUPABASE_PUBLISHABLE_KEY`, and secrets `MONEY_RELEASE_KEYSTORE_BASE64`, `MONEY_RELEASE_STORE_PASSWORD`, `MONEY_RELEASE_KEY_ALIAS`, and `MONEY_RELEASE_KEY_PASSWORD`. Never commit signing material.

The release key is stored locally at `D:\CIBI\Personal\Cmon-release-key.jks`, with its password protected for the current Windows account at `D:\CIBI\Personal\Cmon-release-password.dpapi`. Back up both securely; losing the key prevents updates signed with the same app identity.

The app currently provides sign in, a balance, income and expense entries, refresh, and sign out. It reads and writes directly to Supabase, so entry changes require a connection.
