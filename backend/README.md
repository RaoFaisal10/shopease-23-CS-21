# ShopEase REST API — Phase 07 foundation (0.7.0)

This backend sits beside the Android project. It does not change its data access or deploy any cloud resources. Phase 07 exposes only three real endpoints. No Firebase writes, catalog reimport, secondary database, mock production login, or client-facing generic Firestore proxy is provided.

## Start locally (Ubuntu, Python 3.10–3.13)

From `ShopEase/backend`:

```bash
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements-dev.txt
cp -n .env.example .env
python -m uvicorn app.main:app --env-file .env --host 127.0.0.1 --port 8000 --no-access-log
```

Use a supported Python interpreter explicitly (e.g. `python3.12 -m venv .venv`) if your default Python is newer than the supported range. Dependencies are compatible version ranges, not a fully resolved lockfile. The Firebase Admin SDK could not be installed in the offline development environment, so install the complete requirements locally and run the tests before using live credentials.

Open http://127.0.0.1:8000/docs for Swagger UI (its default JS/CSS assets require browser internet access), http://127.0.0.1:8000/openapi.json for the raw contract, or `curl -i http://127.0.0.1:8000/health` for a quick liveness check. Without valid credentials `/ready` and authenticated operations fail closed with 503. Missing authentication returns 401.

## Configure Firebase securely

Default target: `shop-ease-228e9`, the same project as the Android client. A project ID is not a credential. For integration tests, prefer a separate authorized test Firebase project via `SHOPEASE_FIREBASE_PROJECT_ID`; never test destructive operations on production data. Phase 07 only performs a bounded Firestore read and token verification.

- In a hosted Google environment prefer an attached, appropriately permissioned runtime service account via Application Default Credentials (ADC). Grant only the permissions needed for Firestore reads and Firebase Auth user lookup. Broader write permissions are not needed yet.
- For a local run, if authorized, use ADC from an externally stored service-account file or approved application-default identity. For example, set `GOOGLE_APPLICATION_CREDENTIALS` to an absolute path outside the source tree via `.env` or your shell. Use restricted filesystem permissions; never copy the file into the Android app, ZIP, git, Docker build context, or a chat. `app/google-services.json` is the Android client configuration, not an Admin credential.
- The adapter explicitly chooses the configured project and verifies the ID token's project, UID, and issuer. Firebase Admin performs signature, expiry and revocation verification (`check_revoked=True`), which requires Auth backend access. ADC must have authorization for the target project. Use an ID token obtained by the Firebase client SDK, not an API key or custom token.
- Emulator environment variables are intentionally rejected in Phase 07 to prevent acceptance of unsigned emulator tokens; isolated emulator support requires a separately designed explicit test-only mode. Automated tests inject controlled SDK doubles, not real tokens or live Firebase.
- Do not log bearer tokens, request addresses or raw SDK errors. Avoid putting tokens in URLs or shared terminal history. Use a local test client/Swagger Authorize with a short-lived test ID token, and HTTPS for remote environments. Do not send real tokens over insecure network HTTP.

## Actual endpoints

| Method | Path | Result |
|---|---|---|
| GET | `/health` | 200 `{"status":"ok"}`; process liveness only, no network calls |
| GET | `/ready` | 200 `{"status":"ready"}` if Firestore read succeeds, otherwise 503; checks Firestore only, not Auth availability |
| GET | `/api/v1/auth/me` | 200 `{"uid":"..."}` for a verified Firebase user; 401 invalid/missing/revoked token, 503 dependency unavailable |
| GET | `/docs`, `/openapi.json` | Development-only documentation; disabled in production |

`/ready` makes a single limited `products` query with configured RPC timeout and no retry. Empty catalog is considered connected. This may consume Firestore reads; restrict/rate-limit readiness at the production ingress and choose a sensible probe interval. Never rely on liveness as proof of credential validity. Production deployment, TLS, monitoring and rate limiting remain Phase 11 work.

All errors use `{"error":{"code":"...","message":"..."}}`. The bearer dependency derives user identity only from verified claims. Responses have no-store and nosniff headers. CORS is not enabled by default; native Android clients do not need browser CORS. No privileged operation or data retrieval route is exposed beyond the identity test.

## Tests

```bash
python -m pytest -q
```

The 45 test cases exercise actual FastAPI routing and the adapter with mocked Firebase modules. They do not cryptographically validate real tokens or exercise actual Firebase IAM, connectivity, or billing. The independent local Uvicorn HTTP smoke test was performed without SDK/credentials. Full live readiness and valid/expired/revoked token testing should be completed with an authorized test account in Phase 11, or earlier when credentials are available.

## Optional container

`docker build -t shopease-api:phase07 .` builds a nonroot runtime; its default `SHOPEASE_ENVIRONMENT=production` hides documentation. Configure ADC at runtime via attached identity or read-only external secret mount accessible to UID 10001. Do not bake credentials into an image. Bind a local test container to loopback (`-p 127.0.0.1:8000:8000`). Docker build was not performed here. No deployment was made.

## Architecture and next phases

Routes -> authentication dependency -> service -> feature-specific repository -> FirebaseGateway -> Admin SDK / Firestore. The gateway initializes one named Firebase app and reusable Firestore client per process, lazily and thread-safely; shuts down on app lifespan exit. `FirestoreRepository` is an internal base, not a security boundary. Future feature services must derive document paths from verified UID and enforce authorization: Admin SDK bypasses Firestore client rules.

Phase 08: Products API and Android catalog integration; Phase 09: Profile and Cart; Phase 10: Checkout and Orders; Phase 11: security and deployment. The existing Android app continues direct Firestore access until explicitly migrated. Both data modes must remain deliberate, never silently fallback for uncertain writes. Original Firebase records and rules are unchanged.

Official references: https://firebase.google.com/docs/admin/setup and https://firebase.google.com/docs/auth/admin/verify-id-tokens .
