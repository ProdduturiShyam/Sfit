# SFIT

Premium AI virtual try-on and fashion commerce application.

## Run frontend

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.

## Run backend

```powershell
cd backend-spring
.\mvnw.cmd spring-boot:run
```

The backend runs at `http://localhost:5000` with H2 persistence by default.

## Configuration

Copy `.env.example` to `backend-spring/.env` for local development or configure equivalent backend environment variables in deployment. The local `.env` is ignored by Git. Never place credentials in frontend code.

Local development defaults to in-memory H2, so saved API keys are lost when the backend stops. Use PostgreSQL/Neon when you need credentials and other application data to persist across restarts.

- `HF_TOKEN`: enable the Hugging Face IDM-VTON provider.
- `SFIT_DASHBOARD_ADMIN_PASSWORD`: configure the only default account, `Shyam`, which opens the user-management dashboard and has no generation quota. The production `neon` profile fails startup if this password is missing.
- The admin password is stored as a BCrypt hash. The same Shyam account signs into the dashboard and existing provider-token settings. No regular users are pre-created; account requests are stored pending until Shyam approves them.
- `SFIT_API_KEY_ENCRYPTION_SECRET`: random secret of at least 32 characters used to encrypt API keys managed in the admin panel. Keep a backup; losing it prevents decrypting saved keys.
- `JWT_SECRET`: stable random signing secret for authentication tokens.
- `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`: use Neon/PostgreSQL in production.
- `CORS_ALLOWED_ORIGINS`: allowed frontend origins.

Open `/login` to sign in as Shyam or request access with a username, email, and chosen password. Shyam reviews pending requests in `/admin/dashboard`; approved users can sign in with their username or email. Each approved account starts with three generations and a five-minute cooldown. Usage history is stored per account. Shyam can create, edit, disable, enable, or delete accounts, reset passwords and quotas, change per-user generation limits and cooldowns, and inspect usage history. Deleted/disabled accounts cannot sign in, and account history is retained.

Shyam can access provider settings at `/admin` using the same account session. Saved tokens are encrypted and never returned in full. Give each token a custom name, edit its name or replace its secret later, and keep the default `Token N` label by leaving the name blank. The first five saved tokens (or all tokens when fewer than five) rotate hourly in order; additional tokens are reserved as one-hour backups when Hugging Face reports a rate or quota limit. The regular schedule continues while a backup is active, and a backend restart starts again with the first saved token and a fresh hour. Admin-saved tokens override the backend environment variable until all managed tokens are cleared.

## Deploy: Vercel frontend, Render backend, Neon database

The frontend is a Vite SPA with Vercel rewrites configured in `frontend/vercel.json`. The root `render.yaml` configures the Spring Boot backend only; Render environment variables provide the Neon connection string and the exact Vercel site origin.

### Vercel frontend

1. Import this GitHub repository into Vercel and set **Root Directory** to `frontend`.
2. Use the Vite framework preset, build command `npm run build`, and output directory `dist`.
3. Set `VITE_API_BASE_URL` to the Render backend URL, for example `https://sfit-backend.onrender.com` (no trailing slash).
4. Deploy and note the production site origin, for example `https://sfit.vercel.app`.

`frontend/.env.example` documents the API URL setting. Vite embeds it at build time, so redeploy the Vercel frontend after changing it.

### Neon database and Render backend

1. Create a Neon project and database. Copy its pooled PostgreSQL connection string for the Render app; never commit it to Git or put it in a `VITE_` variable. See [Neon's Render migration guide](https://neon.com/docs/import/migrate-from-render) if you need to copy data from the existing Render database. Use an unpooled Neon connection string for `pg_restore`.
2. In the existing Render backend service, set `DATABASE_URL` to that Neon connection string and `CORS_ALLOWED_ORIGINS` to the exact Vercel production origin (no trailing slash). Include additional comma-separated origins only when needed.
3. Keep the existing `SFIT_API_KEY_ENCRYPTION_SECRET` unchanged. The admin-managed provider keys in the database are encrypted with it and cannot be decrypted if it changes. Keep `JWT_SECRET` stable as well.
4. Save the environment changes and redeploy/restart the Render backend. Check `https://<your-backend>.onrender.com/api/health`, then test the Vercel site and admin key status.

The Blueprint uses `sync: false` for `DATABASE_URL` and `CORS_ALLOWED_ORIGINS`; configure both in the Render dashboard. If you connect/sync this Blueprint to an existing Render deployment, removing the old Render frontend and database from the YAML does not migrate or back up their data. Keep the old Render frontend and database until cutover is verified.

Before deploying, set `SFIT_DASHBOARD_ADMIN_PASSWORD` in Render's environment settings to Shyam's password. Render treats it as a secret; Shyam is created and BCrypt-hashed automatically at backend startup without SQL or database setup commands. Set `HF_TOKEN` if try-on generation must work immediately after deployment; otherwise Shyam can configure provider tokens through the existing settings UI.

### Preserve existing production data

Neon starts as a separate, empty database: changing `DATABASE_URL` does not copy data. Back up the current Render database and import it into Neon before switching the backend if you need to retain products, orders, or the saved Hugging Face token. Use a maintenance window for the final export/import so writes during cutover are not missed. Keep the current Render database until the Neon-backed app has been verified and a backup is safe. Do not change `SFIT_API_KEY_ENCRYPTION_SECRET` during the migration; otherwise existing encrypted Hugging Face tokens cannot be read.

Render services use an ephemeral filesystem unless a persistent disk is attached. Without a disk, filesystem changes are lost on restart or redeploy, not after each request. SFit does not write uploaded or generated try-on images to disk or the database; multipart data is processed in memory and the generated result is returned directly to the authenticated caller with `Cache-Control: no-store`. The browser keeps the result only in memory while it is displayed and downloadable, then clears it when the result page is left or the user signs out.

Try-on inputs are sent to the public Hugging Face `yisol/IDM-VTON` Gradio Space. Its current app does not configure Gradio `delete_cache` or expose per-request file deletion, so SFit cannot guarantee immediate deletion of copies held in that third-party Space; Gradio cleanup and Space restarts are provider-controlled. Use a Space you control with an explicit cleanup policy if immediate provider-side deletion is required. Neon free-tier database limits also apply. Review provider plan limits before relying on this setup for production.

## API

- `GET /api/health`
- `GET /api/products` (authenticated)
- `POST /api/products`
- `POST /api/cart/calculate`
- `POST /api/measurements`
- `POST /api/extract-url`
- `POST /api/try-on` (authenticated; each user attempt consumes quota, administrators are exempt)
- `POST /api/auth/login`
- `GET /api/auth/me` (authenticated)
- `GET /api/auth/quota` (authenticated)
- `GET /api/admin/users` (administrator only)
- `POST /api/admin/users` (administrator only)
- `PATCH /api/admin/users/{id}/name` (administrator only)
- `PUT /api/admin/users/{id}/password` (administrator only)
- `POST /api/admin/users/{id}/quota/reset` (administrator only)
- `DELETE /api/admin/users/{id}` (administrator only)
- `POST /api/admin/session`
- `GET /api/admin/api-keys` (administrator only)
- `PUT /api/admin/api-keys` (administrator only)
- `POST /api/admin/api-keys/tokens` (administrator only)
- `PUT /api/admin/api-keys/tokens/{index}` (administrator only)
- `DELETE /api/admin/api-keys/tokens/{index}` (administrator only)

## Current implementation status

The React application implements the catalogue, responsive themes, filters, cart, checkout UI, try-on journey, profile, orders, wishlist, assistant and admin views. Spring Boot provides product, cart, measurement, URL-validation and try-on configuration APIs with H2/PostgreSQL persistence.

The try-on API requires an authenticated user and explicitly returns an error until a provider token is configured; it does not fabricate generated images. This application does not require, collect, or process payments.
