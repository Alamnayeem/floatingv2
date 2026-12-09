# Backend, admin dashboard and manual payments

Everything here is optional. The Android app builds and runs fully offline; it only uses
this server for the catalog, announcements, support number and premium approvals.

## What the server costs

`backend/` is a small Node.js + Express + SQLite service. It needs one small always-on
host (a free-tier VM, a home server, or a cheap $5/month VPS). There is **no** requirement
for Firebase, Cloud Functions, Cloud Storage, or a credit card. Media (ZIP packs and
previews) lives on the same disk as the database. If you later want managed hosting,
Cloudflare Workers + D1 is a good fit but needs adaptation (SQLite → D1, fs → R2).

## Run it

```bash
cd backend
npm install
ADMIN_PASSWORD="choose-a-long-password" PORT=8080 npm start
```

Open `http://localhost:8080/` for the dashboard. The dashboard is the same origin as the
API, so there is nothing else to configure. Put it behind HTTPS (Caddy, nginx, or your
host's proxy) before using it from a phone, because the app only allows HTTPS except on
localhost.

## Environment

| Variable | Purpose |
| --- | --- |
| `ADMIN_PASSWORD` | Admin login. Minimum 10 characters. Admin routes are disabled when unset. |
| `PORT` | Default 8080. |
| `DATA_DIR` | Where `app.db` and `media/` live. Defaults to `backend/data`. |

No secret is baked into the APK.

## Security model

- Admin sessions are random tokens held in server memory, expiring after 12 hours.
- Passwords are compared in constant time.
- All admin routes require the token; ordinary app users can never approve an order.
- Entitlements are only written when an admin approves, keyed by the app user ID.
- The app never unlocks from a transaction ID, screenshot or local flag.
- Uploads are size-limited (40 MB) and pack files are served from a dedicated folder.

## Manual payment flow

1. Admin sets **payment instructions** in the dashboard (bKash merchant/business number,
   amount, and what to write in the reference field).
2. The app shows those instructions and asks for a transaction reference.
3. The app posts an order: user ID, item, amount, reference. It stays `pending`.
4. Admin checks the payment in bKash, then approves or rejects it.
5. On approval the server stores an entitlement. The app refreshes and unlocks the item.

**Legal note:** a personal bKash number is generally not intended for commercial sales.
Use a merchant/business account, or confirm with bKash that your use is allowed, before
taking money. The dashboard makes the payment details configurable precisely so this can
change without a new APK.

## Connecting the app

Either paste the URL in **Settings → Set backend URL**, or set the build default:

```kotlin
buildConfigField("String", "DEFAULT_BACKEND_URL", "\"https://your-host.example\"")
buildConfigField("String", "DEFAULT_CATALOG_URL", "\"\"")  // optional separate catalog
```

With no URL the app shows "Offline mode" and everything local still works.

## Not implemented in this version

- Automatic payment verification (deliberately: manual admin approval instead).
- Push notifications for order status; the app polls when you open the store.
- Image re-encoding for uploads; the dashboard accepts PNG previews as-is.
