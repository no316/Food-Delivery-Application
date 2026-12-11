# Single-service image for hosting (e.g. Render): Spring Boot serves the API and the built React app
# from one address, so the login cookie is first-party and no CORS setup is needed.
# For local development with separate containers, use docker-compose.yml instead.

# 1. Build the frontend. VITE_API_URL stays empty so the app calls the API on its own address.
FROM node:22-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/index.html frontend/vite.config.js ./
COPY frontend/public public
COPY frontend/src src
# Optional Google Maps settings, read at build time (hosts such as Render pass them as build args).
ARG VITE_GOOGLE_MAPS_API_KEY=
ARG VITE_GOOGLE_MAPS_MAP_ID=
ENV VITE_GOOGLE_MAPS_API_KEY=$VITE_GOOGLE_MAPS_API_KEY \
    VITE_GOOGLE_MAPS_MAP_ID=$VITE_GOOGLE_MAPS_MAP_ID
RUN npm run build

# 2. Build the backend jar with the frontend inside it as static files.
FROM eclipse-temurin:21-jdk AS backend
WORKDIR /build
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN sh ./mvnw -B -q dependency:go-offline
COPY backend/src src
COPY --from=frontend /frontend/dist src/main/resources/static
RUN sh ./mvnw -B -q -DskipTests package

# 3. Run it as a non-root user, sized for small free-tier machines (512 MB).
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home app \
    && mkdir -p /app/data \
    && chown app /app/data
COPY --from=backend /build/target/*.jar app.jar
USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
