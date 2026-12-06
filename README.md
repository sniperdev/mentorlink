# MentorLink

A tutor-matching platform, built as a Spring Boot backend and a Next.js frontend — mainly as a place to practice
backend design, authentication, and a typed API layer end to end.

> **Status: in progress.** The backend (auth + tutor/subject domain, one Spring Boot service) is functional
> and tested. The frontend currently covers browsing tutors only — there is no
> login/registration UI or booking flow yet. See [Roadmap](#roadmap).

## Architecture

```
        ┌──────────────────────┐
        │   Next.js frontend    │
        │ (apps/mentorlink-      │
        │  frontend)             │
        └───────────┬───────────┘
                    │ REST (JSON, httpOnly cookies)
        ┌───────────▼───────────┐
        │  mentorlink-backend    │
        │  (Spring Boot, :8080)  │
        │                       │
        │  - register / login   │
        │  - JWT access tokens  │
        │  - refresh tokens     │
        │  - tutor profiles     │
        │  - subjects           │
        └───────────┬───────────┘
                    │
            ┌───────▼───────┐
            │ mentorlink_db  │
            └───────────────┘
```

`mentorlink-backend` is a single Spring Boot application that handles both
authentication and the tutor/subject domain. On register/login it issues short-lived
JWT access tokens and longer-lived refresh tokens (refresh tokens are stored
server-side, both are delivered as httpOnly cookies). Incoming requests are
authenticated as a standard OAuth2 resource server: a custom `BearerTokenResolver`
reads the token from the `access_token` cookie, falling back to the
`Authorization: Bearer` header. Auth endpoints live under `/api/v1/auth`. Code is
organised by feature package (`auth`, `users`, `tutors`, `subjects`) with shared
infrastructure in `security`, `common` and `config`.

## Tech stack

| Layer         | Stack                                                                 |
|---------------|------------------------------------------------------------------------|
| Frontend      | Next.js 16 (App Router), React 19, TypeScript, TanStack Query, Tailwind, shadcn/ui |
| Backend       | Java 21, Spring Boot, Spring Security (OAuth2 resource server), JJWT, Flyway, PostgreSQL, springdoc-openapi |
| Infra (local) | Docker Compose (PostgreSQL 17)                                         |
| Testing       | JUnit 5, Mockito, AssertJ, Spring Boot Test (unit + integration)       |

## Project structure

```
mentorlink/
├── apps/
│   └── mentorlink-frontend/     # Next.js app (public tutor browsing pages)
├── services/
│   └── mentorlink-backend/      # auth, users, tutor profiles & subjects
├── docker/
│   └── postgres/init/           # creates mentorlink_db on first boot
└── docker-compose.yml           # local PostgreSQL instance
```

## Running locally

**Prerequisites:** Java 21, Node 20+, Docker.

1. **Start PostgreSQL**

   ```bash
   docker compose up -d
   ```

   This boots Postgres 17 and creates the `mentorlink_db` database.
   The backend applies its Flyway migrations on startup.

2. **Start `mentorlink-backend`** (port `8080`)

   ```bash
   cd services/mentorlink-backend
   JWT_SECRET=<any-base64-encoded-256-bit-secret> ./mvnw spring-boot:run
   ```

   The same service issues and validates the tokens, so a single `JWT_SECRET`
   is enough. API docs (springdoc/Swagger UI) are available once the backend is
   running.

3. **Start the frontend** (port `3000`)

   ```bash
   cd apps/mentorlink-frontend
   npm install
   npm run dev
   ```

## Tests

```bash
cd services/mentorlink-backend && ./mvnw test
```

Covers JWT issuing/validation, the auth flow (register/login), and the
tutors/subjects services and controllers (unit tests with Mockito, plus an
controller tests with MockMvc).

## Roadmap

- [ ] Login / registration UI in the frontend, wired to `/api/v1/auth`
- [ ] Booking flow between students and tutors
- [ ] Tutor-side dashboard (manage profile, availability)
- [ ] Deployed demo environment
