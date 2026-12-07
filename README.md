# GovJobs

Independent Indian recruitment information portal. Not affiliated with the Government of India.

## First working version (source code)

- React + Vite, React Router, responsive CSS; public pages use React server-side rendering in production, with metadata and sitemap.
- Spring Boot 3.5, Java 21, Spring Security, JDBC, MySQL 8.4 LTS and Flyway.
- Protected admin dashboard at /admin; session authentication, CSRF checks, review evidence, approve/reject, scanner status and logs.
- Official-source scanner with robots.txt checks, HTTPS host allowlists, size limits, PDF/HTML extraction, duplicate detection by document hash, AI evidence checks and revision approval.
- Initial sources: UPSC examinations, recruitment and updates, SSC notice board, IBPS updates. The scanner examines a bounded number of relevant links and never bypasses access restrictions. Dynamic/blocked pages may yield no results; coverage is not exhaustive.
- No live notices are seeded. Only explicitly approved drafts are publicly visible. Unknown details direct users to the official notice. Standalone Indian deadline dates are parsed conservatively; expired known dates are excluded from the jobs category. Other deadlines require review.

## Local setup (Windows PowerShell)

Prerequisites: Java 21, Maven 3.9+, Node.js 22+, MySQL Server 8.4 LTS (MySQL 8.0 is also supported by this schema). MySQL Workbench is optional for database administration. Docker Desktop is optional.

1. Copy .env.example to .env. Set DB_USER and DB_PASSWORD to your MySQL account, and set a unique admin password of at least 16 characters. Keep SESSION_SECURE=false only for localhost. For a local MySQL installation, use Workbench to execute `CREATE DATABASE IF NOT EXISTS govjobs CHARACTER SET utf8mb4;`. The account needs schema creation and read/write privileges on govjobs; Flyway creates the tables automatically. Do not use a global administrator account in production.
   If you prefer Docker instead, set MYSQL_PASSWORD and DB_PASSWORD to the same strong password, set MYSQL_ROOT_PASSWORD to a different strong password, and run `docker compose up -d db`. Do not run both database servers on port 3306.
2. From the repository root run:
   ```powershell
   Get-Content .env | ForEach-Object {
     if ($_ -match '^([^#=]+)=(.*)$') {
       [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
     }
   }
   cd backend
   mvn spring-boot:run
   ```
3. In another terminal, from the repository root:
   ```powershell
   cd frontend
   npm install
   npm run dev
   ```
   Open http://localhost:5173 and http://localhost:5173/admin. Login with ADMIN_USERNAME and ADMIN_PASSWORD.

For production-like SSR testing, run npm run build and npm start in frontend, then open http://localhost:3000. Keep the backend running. Set SITE_URL and BACKEND_URL in the frontend server environment in production.

## Enable automated discovery

Before enabling automated retrieval, review each configured source's terms and applicable access policies. Set AI_API_KEY to an OpenAI-compatible provider key and choose a supported AI_MODEL. Set CRAWL_ENABLED=true in the backend environment and restart. The scanner runs every 30 minutes by default, or can be started manually in the admin dashboard. It queues drafts; it does not publish. Review the original document and extracted fields, then approve or reject. The provider may charge for usage. No key should ever be committed.

## Database migration note

The project has switched from PostgreSQL to MySQL before production deployment. Use a fresh MySQL database. An existing PostgreSQL database or Docker volume is not converted or deleted automatically; any existing data needs a separate migration. If you previously copied .env.example, update DB_URL, DB_USER and DB_PASSWORD manually using the new example. Do not overwrite an existing .env with secrets.

## Tests

`cd backend && mvn test`

The MySQL integration tests run in GitHub Actions against a dedicated `govjobs_test` database. To run them locally, provision that separate database, set `RUN_MYSQL_TESTS=true`, `TEST_DB_URL`, `TEST_DB_USER` and `TEST_DB_PASSWORD`, then run Maven tests. Never point the integration tests at production.

`cd frontend && npm install && npm test && npm run build`

## Before public deployment

This is an initial implementation, not a verified production deployment. Run tests and live source checks, audit dependencies and security, configure HTTPS and secure session cookies, keep the backend private behind the frontend proxy, use deployment secrets, database backups, monitoring and authentication rate limiting. Inspect notice accuracy and crawler coverage. Add source-specific adapters for JavaScript-heavy websites, broader state and recruitment sources, verified link health, improved deadline and correction handling, additional duplicate matching, job structured data only when required fields are verified, ads and Search Console after validation. Direct apply/download URLs are included only if extracted from approved-domain page links; some listings link to the official notice instead.

Do not use this portal as a substitute for the original recruitment announcement.
