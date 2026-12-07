# GovJobs

Independent Indian recruitment information portal for jobs, admit cards and examination results.

## Project structure

- `frontend/`: React + Vite public website and protected admin dashboard. Public pages will use server rendering or prerendering for search indexing; admin routes require server-enforced authorization.
- `backend/`: Spring Boot API, PostgreSQL, official-source ingestion and approval workflow.

All discovered notices must be reviewed and explicitly approved by an authenticated administrator before publication. Official source links are mandatory. Unknown details must not be invented.

GovJobs is an independent information portal and is not affiliated with the Government of India. Always verify details against the official notification.
