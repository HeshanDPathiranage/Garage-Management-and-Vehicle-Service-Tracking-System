# Theekshana Motors Garage Operations

Initial MVP for customer accounts, vehicle registration, service requests, job tracking, and spare-parts inventory.

## Architecture

- `frontend/`: React, TypeScript, Vite, Tailwind CSS, Recharts, Lucide, and PDF dependencies.
- `backend/`: Java 21, Spring Boot 3, Spring Security/JWT, Bean Validation, and Spring Data MongoDB.
- MongoDB collections keep job tasks and status history embedded, while audit events and uploaded image data are stored separately.

## Run locally

1. Replace `<DB_PASSWORD>` once in the ignored `backend/src/main/resources/application-local.yml` with your URL-encoded Atlas database password. The file also holds a stable development JWT key.
2. Start the API: `cd backend; mvn spring-boot:run` (the Maven plugin activates the `local` profile by default).
3. Start the UI: `cd frontend; npm install; npm run dev`
4. Open the Vite URL (normally `http://localhost:5173`).

## Administrator account

There is **no default administrator email or password**. Public registration creates a `CUSTOMER` account only. To create the first administrator, set these values in the PowerShell window used to start the backend, then run `mvn spring-boot:run` from `backend/`:

```powershell
$env:GARAGE_ADMIN_EMAIL = "admin@example.com"
$env:GARAGE_ADMIN_PASSWORD = "<choose-a-unique-password-of-at-least-12-characters>"
$env:GARAGE_ADMIN_NAME = "Garage Administrator"
mvn spring-boot:run
```

Choose and enter your own password; the example is a placeholder, not a working credential. The backend hashes it with BCrypt. Bootstrap creates the administrator only when that email does not already exist. Once created, the account remains in MongoDB and the bootstrap variables can be omitted on later starts. Bootstrap does not change an existing account's password. Password reset is not implemented in this MVP.

## Roles and access

- **ADMIN:** View workshop jobs and vehicles; assign/reassign mechanics and update job status; manage spare-part catalog and issue stock; view overall dashboard metrics and audit logs; create/list mechanics and reception accounts from the Team Accounts screen or `GET|POST /api/users/staff`; issue invoices for jobs.
- **MECHANIC:** View jobs assigned to them; update their assigned job status, add or replace a diagnostic note, upload/remove damage photos, and issue spare parts; view vehicles and inventory.
- **RECEPTIONIST:** Create customer accounts and register their vehicles; book appointments, view all job cards, assign/reassign mechanics, upload/remove damage photos, and issue invoices; cannot change job stages or modify inventory.
- **CUSTOMER:** Register and sign in; use the customer portal to manage their own vehicles, request appointments, track service history (including damage photos), and view invoices for their jobs.

Invoices are manually issued by admin/reception with an amount and default to unpaid. Payment collection and PDF exports are not included.
The notification bell shows live low-stock alerts to admins and pending appointment alerts to admin/reception; mechanics and customers see their active job cards. These alerts are derived from current data and are not a persisted inbox.

For production/CI, provide these backend environment variables instead:

```text
MONGODB_URI=mongodb+srv://<user>:<password>@<cluster>/<database>?retryWrites=true&w=majority
MONGODB_DATABASE=theekshana_motors
JWT_SECRET=<base64-encoded secret of at least 32 bytes>
```

For automated deployment, these optional environment variables perform the same one-time administrator bootstrap (the password must be at least 12 characters):

```text
GARAGE_ADMIN_EMAIL=admin@example.com
GARAGE_ADMIN_PASSWORD=<strong password>
GARAGE_ADMIN_NAME=Garage Administrator
```

The backend defaults to the `theekshana_motors` database. The inventory deduction flow uses MongoDB transactions, so use Atlas or a local replica-set deployment (a standalone MongoDB server does not support this transaction). The local profile is ignored by Git; do not commit local credentials or use its development JWT key in production.

## MVP API surface

- `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout`
- `GET|POST /api/vehicles`
- `POST /api/vehicles/customer/{customerId}` (admin/reception)
- `GET|POST /api/jobs` (customers and reception can submit appointment requests)
- `GET /api/invoices` (customer's own invoices), `POST /api/invoices` (admin/reception issue one unpaid invoice per job)
- `PATCH /api/jobs/{id}/status` (admin/mechanic), `PATCH /api/jobs/{id}/assign` (admin/reception), `PUT /api/jobs/{id}/diagnostics` (admin/mechanic; replaces or clears the diagnostic note)
- `POST /api/upload` (staff image upload, JPEG/PNG/GIF/WebP up to 5 MB), `GET /api/uploads/{id}` (authenticated image data)
- `POST /api/jobs/{id}/damage-photos`, `DELETE /api/jobs/{id}/damage-photos/{imageId}` (admin/mechanic/reception; add/remove job damage photos)
- `GET|POST|PATCH /api/parts` (admin manages catalog; all authenticated roles can view)
- `POST /api/jobs/{id}/parts` (admin/mechanic; stock is atomically checked and deducted)
- `GET|POST /api/users/staff` (admin creates and lists mechanics/reception accounts)
- `GET /api/users/mechanics` (admin/reception mechanic options)
- `GET|POST /api/users/customers` (admin/reception manages customer accounts)
- `GET /api/dashboard/summary` (role-scoped operational counts)
- `GET /api/audit-logs` (admin; paginated, filterable audit events)

Refresh tokens are single-use, rotated on refresh, stored as hashes, and removed on logout; expired sessions are removed by MongoDB TTL indexing. All API responses use `{ "success": true, "data": ..., "message": ... }`. Payment collection and PDF export remain deferred.
