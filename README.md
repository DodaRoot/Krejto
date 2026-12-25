# Krejto.com
 
A marketplace for finding local service providers in Kosovo, such as electricians, plumbers, painters and cleaners.
 
## Features
 
- Search services by description, category, city and price range
- Service pages with photos, price and provider contact details
- User registration and login with JWT authentication
- Providers can create, edit and delete their services (up to 3 PNG or JPEG photos, 5 MB each)
- Image storage on Cloudflare R2, with upload rate limiting
- Direct messaging between users and providers, with unread indicators
- Profile editing
- Platform reviews
- Albanian and English translations
 
**In progress:**
 
- Email confirmation and password reset have screens only, with no backend yet
- The Liked page is a placeholder
 
## Tech Stack
 
| Layer | Technologies |
| --- | --- |
| Frontend | React 19, React Router 7 (SSR), TypeScript, Tailwind CSS 4, TanStack Query, i18next |
| Backend | Java 25, Spring Boot 4, Spring Security, Spring Data JPA |
| Database | PostgreSQL 17, Flyway migrations |
| Storage | Cloudflare R2 (S3-compatible) |
| Tooling | Docker Compose, Vitest, ESLint, GitHub Actions |
 
## Project Structure
 
```
.
├── client/              # React Router frontend
│   └── app/             # routes, components, hooks, API calls, tests
├── server/              # Spring Boot REST API
│   └── src/             # source, database migrations, tests
├── .github/workflows/   # CI pipeline
└── docker-compose.yml
```
 
## Getting Started
 
### Prerequisites
 
- A Cloudflare R2 bucket with an access key and a public URL
- [Docker](https://docs.docker.com/get-docker/), for the quick start
- Node.js 22, JDK 25 and Maven, for local development
 
### Configuration
 
Create the backend configuration file:
 
```bash
cp server/src/main/resources/application.properties.example \
   server/src/main/resources/application.properties
```
 
Then set your R2 values in it:
 
```properties
cloudflare.r2.access-key=...
cloudflare.r2.secret-key=...
cloudflare.r2.bucket-name=...
cloudflare.r2.endpoint=https://<account-id>.r2.cloudflarestorage.com
cloudflare.r2.public-url=https://...
```
 
This file is ignored by Git. It is copied into the backend image when you build it, so do not publish that image.
 
### Run with Docker
 
```bash
docker compose up --build
```
 
| Service | URL |
| --- | --- |
| Web app | http://localhost:8080 |
| API | http://localhost:3000/api/v1 |
| PostgreSQL | localhost:5432 |
 
The database schema and starter data (categories, cities, sample reviews) are created automatically.
 
### Run for Development
 
1. Start PostgreSQL:
 
   ```bash
   docker run --name krejto-db -p 5000:5432 \
     -e POSTGRES_DB=krejto_db \
     -e POSTGRES_USER=krejto_user \
     -e POSTGRES_PASSWORD=krejto_password \
     -d postgres:17
   ```
 
2. Start the API on port 3000:
 
   ```bash
   cd server
   SERVER_PORT=3000 mvn spring-boot:run
   ```
 
3. In a second terminal, start the web app on port 8080:
 
   ```bash
   cd client
   npm ci
   npm run dev -- --port 8080
   ```
 
Use these ports: the frontend calls the API at `localhost:3000`, and the API accepts browser requests only from `localhost:8080`.
 
## API Overview
 
All paths start with `/api/v1`. Protected endpoints require an `Authorization: Bearer <token>` header.
 
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| POST | `/users/register` | Public | Create an account |
| POST | `/users/login` | Public | Get a token |
| GET | `/users/myself` | User | Current user profile |
| PATCH | `/users` | User | Update your profile |
| DELETE | `/users` | User | Delete your account |
| GET | `/service` | Public | Search services (paginated) |
| GET | `/service/myServices` | User | List your services |
| POST | `/service` | User | Create a service (multipart) |
| PATCH | `/service/{id}` | Owner or admin | Update a service (multipart) |
| DELETE | `/service/{id}` | Owner or admin | Delete a service |
| GET | `/locationsAndTypes/getAllLocationsAndTypes` | Public | List cities and categories |
| GET | `/locationsAndTypes/getTopTypes` | Public | Popular categories |
| POST | `/locationsAndTypes/newLocation` | Admin | Add a city |
| POST | `/locationsAndTypes/newTypeOfService` | Admin | Add a category |
| GET | `/reviews/getSiteReviews` | Public | List platform reviews |
| POST | `/reviews/addSiteReview` | User | Add a platform review |
| GET | `/messaging/getConversations` | User | List your conversations |
| GET | `/messaging/getMessagesByConversation?conversationId={id}` | Participant | Read messages and mark them as read |
| POST | `/messaging/newConversation` | User | Start a conversation |
| POST | `/messaging/newMessageInConversation` | User | Send a message |
 
Administrators can also list, view, update and delete users under `/users`.
 
## Testing
 
```bash
# Frontend
cd client
npm run typecheck
npm run lint
npm test -- --run
 
# Backend
cd server
mvn verify
```
 
