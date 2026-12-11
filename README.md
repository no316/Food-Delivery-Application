# Midnight Munchies

A full-stack food delivery simulator. A single order moves through four live dashboards:
- the **customer** places it and tracks it on a progress timeline
- the **restaurant** accepts and prepares it
- the **courier** picks it up and delivers it
- the **operator** watches the whole city on a live map, and can pause restaurants and issue refunds

**Stack:** React 19, Vite, Java 21, Spring Boot, PostgreSQL (optional), Flyway, Docker

![Midnight Munchies](docs/screenshots/landing.png)

## How to run

**Requirements:** Java 21 and Node.js 22 or newer.

**Windows:** double-click `start-app.cmd`. It opens the backend and frontend in their own windows.

**Any OS:** run these in two terminals from the project folder:

```bash
cd backend
./mvnw spring-boot:run          # Windows PowerShell: .\mvnw.cmd spring-boot:run
```

```bash
cd frontend
npm ci
npm run dev
```

Open <http://localhost:5173> and click one of the demo accounts. The backend keeps its data in memory, so it needs no setup.

**With Docker** (this also starts PostgreSQL):

```bash
docker compose up --build
```

**Optional settings:** copy `.env.example` to `.env` to add a PostgreSQL database or a Google Maps key. Without them, the app stores data in memory and shows an OpenStreetMap map.

## Deploy (free)

The root `Dockerfile` builds the whole app into a single service. Push the repository to GitHub. On [Render](https://render.com), choose **New → Blueprint** and pick the repository. `render.yaml` sets everything up and gives you a public link. On the free plan, the app sleeps after 15 idle minutes, so the first visit after that takes about a minute.

---

Originally a SOEN 343 team project by Andrew Phillips, Anish Mehra, Jeffrey Gueyie, Kevin Saliba and Noe Menacho Tardieu.
