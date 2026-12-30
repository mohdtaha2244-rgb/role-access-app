# 1. Build the React app
FROM node:24-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# 2. Build the Java app, with the React files inside the jar
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app/backend
COPY backend/pom.xml ./
COPY backend/src ./src
COPY --from=frontend /app/frontend/dist /app/frontend/dist
RUN mvn -q -B -DskipTests package

# 3. Run it as a normal user, not as root
FROM eclipse-temurin:21-jre
RUN useradd --create-home app
USER app
WORKDIR /home/app
COPY --from=backend /app/backend/target/role-access.jar app.jar
# Online the site uses HTTPS, so the login cookie is sent only over HTTPS
ENV SERVER_SERVLET_SESSION_COOKIE_SECURE=true SERVER_FORWARD_HEADERS_STRATEGY=native
CMD ["sh", "-c", "exec java -XX:MaxRAMPercentage=60 -XX:TieredStopAtLevel=1 -jar app.jar --server.port=${PORT:-8080}"]
