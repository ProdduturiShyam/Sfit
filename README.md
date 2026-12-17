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

- `HF_TOKEN` or `REPLICATE_API_TOKEN`: enable IDM-VTON provider integration. Provider `auto` prefers Hugging Face when both tokens are configured; set `TRYON_PROVIDER=replicate` to force Replicate. Replicate uses the pinned `cuuupid/idm-vton` model version by default; set `REPLICATE_MODEL_VERSION` to override it when updating versions.
- `SFIT_DASHBOARD_ADMIN_PASSWORD`: set Shyam's administrator password. In production, the `neon` profile requires it and provisions the BCrypt-hashed admin account at startup.
- `SFIT_API_KEY_ENCRYPTION_SECRET`: random secret of at least 32 characters used to encrypt API keys managed in the admin panel. Keep a backup; losing it prevents decrypting saved keys.
- `JWT_SECRET`: stable random signing secret for authentication tokens.
- `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`: use Neon/PostgreSQL in production.
- `CORS_ALLOWED_ORIGINS`: allowed frontend origins.

Open `/login` to sign in as Shyam or submit an access request with a username, email, and chosen password. Shyam reviews requests at `/admin/dashboard`; approved users can sign in with either username or email. Each approved account starts with three generations and a five-minute cooldown. Shyam can manage users, reset passwords and quotas, change limits and cooldowns, and inspect retained usage history.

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

The Blueprint uses `sync: false` for `DATABASE_URL` and `CORS_ALLOWED_ORIGINS`; configure both in the Render dashboard. Also set `SFIT_DASHBOARD_ADMIN_PASSWORD` there; Shyam is provisioned automatically at startup, with no SQL setup. If you connect/sync this Blueprint to an existing Render deployment, removing the old Render frontend and database from the YAML does not migrate or back up their data. Keep the old Render frontend and database until cutover is verified.

### Preserve existing production data

Neon starts as a separate, empty database: changing `DATABASE_URL` does not copy data. Back up the current Render database and import it into Neon before switching the backend if you need to retain products, orders, or saved provider keys. Use a maintenance window for the final export/import so writes during cutover are not missed. Keep the current Render database until the Neon-backed app has been verified and a backup is safe. Do not change `SFIT_API_KEY_ENCRYPTION_SECRET` during the migration; otherwise existing encrypted provider keys cannot be read.

Render's free backend can spin down while idle, and its filesystem is temporary; uploaded try-on files are not durable there. Neon free-tier database limits also apply. Review both providers' current plan limits before relying on this setup for production.

## API

- `GET /api/health`
- `GET /api/products`
- `POST /api/products`
- `POST /api/cart/calculate`
- `POST /api/measurements`
- `POST /api/extract-url`
- `POST /api/try-on`
- `POST /api/auth/login`
- `POST /api/auth/access-requests`
- `GET /api/admin/access-requests` (administrator only)
- `POST /api/admin/access-requests/{id}/approve` and `/reject` (administrator only)
- `/api/admin/users` (administrator-only user management)
- `POST /api/admin/session`
- `GET /api/admin/api-keys` (administrator only)
- `PUT /api/admin/api-keys` (administrator only)

## Current implementation status

The React application implements the catalogue, responsive themes, filters, cart, checkout UI, try-on journey, profile, orders, wishlist, assistant and admin views. Spring Boot provides product, cart, measurement, URL-validation and try-on configuration APIs with H2/PostgreSQL persistence.

External IDM-VTON and OAuth/OTP credentials are not included. The try-on API explicitly returns `503` until a provider token is configured and does not fabricate generated images. This application does not require, collect, or process payments.
