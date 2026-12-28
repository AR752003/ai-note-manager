# AI Note Manager

A Spring Boot application for capturing tasks, storing notes, and generating AI summaries and priorities with Ollama.

## Architecture

```text
Browser
   |
Spring Boot REST application
   |
PostgreSQL ---------------- Ollama
```

The application is stateless. PostgreSQL stores tasks permanently, while Ollama provides local AI enrichment. Docker volumes preserve both database data and downloaded AI models across restarts.

## Run with Docker

Requirements:

- Docker Desktop or Docker Engine
- Docker Compose

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Open http://localhost:8080. The first startup downloads the configured Ollama model and may take several minutes.

Stop the stack with:

```powershell
docker compose down
```

Data remains because `postgres-data` and `ollama-data` are named volumes. To delete all local data:

```powershell
docker compose down -v
```

## Run locally without Docker

Requirements:

- Java 25
- Maven Wrapper
- PostgreSQL
- Ollama with the configured model

Create a PostgreSQL database and user, then set environment variables:

```powershell
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/taskdb"
$env:DATABASE_USERNAME = "taskuser"
$env:DATABASE_PASSWORD = "taskpassword"
$env:OLLAMA_BASE_URL = "http://localhost:11434"
$env:OLLAMA_MODEL = "qwen2.5-coder:1.5b"
.\mvnw spring-boot:run
```

## API

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `POST` | `/api/tasks` | Create and enhance a task; include `expectedDeadline` and set `draftPlanRequested` to `true` for an AI plan |
| `GET` | `/api/tasks` | List all tasks |
| `GET` | `/api/tasks/priority/{level}` | Filter by `HIGH`, `MEDIUM`, or `LOW` |
| `DELETE` | `/api/tasks/{id}` | Delete a task |
| `PATCH` | `/api/tasks/{id}/complete` | Mark a task complete or reopen it |
| `POST` | `/api/tasks/{id}/plan` | Draft or regenerate an AI plan for one task |
| `GET` | `/api/tasks/{id}/messages` | List the conversation for one task |
| `POST` | `/api/tasks/{id}/messages` | Send a message to the task-specific AI chat |

Example:

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/tasks `
  -ContentType "application/json" `
  -Body '{"title":"Prepare interview","rawNotes":"Review Spring Boot and database design","expectedDeadline":"2026-12-20","draftPlanRequested":true}'
```

## Test and build

```powershell
.\mvnw test
.\mvnw package
```

Tests use an isolated in-memory H2 database, so no PostgreSQL service is required for CI.

## Portfolio deployment path

This setup is free to run locally and is reproducible for recruiters. A production deployment can later use managed PostgreSQL and a container platform such as AWS ECS, without changing the application code.
