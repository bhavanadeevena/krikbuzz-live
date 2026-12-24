# Krikbuzz Live

A Java Spring Boot + React cricket live-match centre starter.

## Requirements
- Java 21
- Maven 3.9+
- Node.js 20+
- MySQL 8+

## Run backend
1. Create database: `CREATE DATABASE krikbuzz;`
2. Set environment variables (or edit `application.yml`):
   - `DB_URL=jdbc:mysql://localhost:3306/krikbuzz`
   - `DB_USERNAME=root`
   - `DB_PASSWORD=your_password`
   - `JWT_SECRET` (at least 32 characters)
   - `GEMINI_API_KEY` (optional; without it, deterministic fallback answers/commentary are used)
3. `cd backend && mvn spring-boot:run`

Backend: `http://localhost:8080`
Health: `GET http://localhost:8080/api/health`

## Run frontend
1. `cd frontend`
2. `npm install`
3. `npm run dev`
4. Open `http://localhost:5173`

## Demo admin
For local evaluation, the first signup is a FAN. Promote a user manually:
`UPDATE users SET role='ADMIN' WHERE email='admin@example.com';`
Then log in again to receive an admin token.

## API contract
- `GET /api/health`
- `POST /api/auth/signup` `{email,password,name}`
- `POST /api/auth/login` `{email,password}`
- `GET /api/matches`
- `GET /api/matches/{id}/balls?since=0`
- `ws://localhost:8080/ws?matchId=demo&since=0`
- `POST /api/matches/{id}/predictions` `{innings,over,bucket}`
- `GET /api/matches/{id}/leaderboard`
- `POST /api/matches/{id}/chat` `{text}`
- `POST /api/matches/{id}/ask` `{question}`
- `POST /api/matches/{id}/simulate` (ADMIN)

## Notes
This is a runnable foundation for the challenge. AI is optional by environment variable and falls back safely.
The simulator runs automatically for the `demo` match. Ball sequence is monotonic and replay is ordered.
For production/100k fan scale, use Redis Pub/Sub, a shared rate limiter, database-backed message broker/outbox, and horizontally scaled WebSocket gateways.
