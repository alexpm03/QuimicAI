# QuimicAI en una sola imagen: Spring Boot sirve la API y el portal de Angular en el mismo puerto.
#   docker build -t quimicai .
#   docker run -p 8080:8080 quimicai      -> http://localhost:8080
# Así las cuentas se guardan dentro del contenedor; con docker compose up, en PostgreSQL (docker-compose.yml).

# 1. Portal
FROM node:24-slim AS portal
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# 2. Backend, con el portal ya compilado dentro
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=portal /app/dist/frontend/browser ./src/main/resources/static
RUN mvn -q -B package -DskipTests

# 3. Modelo entrenado, desde Releases
FROM maven:3.9-eclipse-temurin-21 AS modelo
WORKDIR /modelos
ARG MODELOS_URL=https://github.com/alexpm03/QuimicAI/releases/latest/download/modelos.zip
RUN curl -fsSL -o /tmp/modelos.zip "$MODELOS_URL" && jar xf /tmp/modelos.zip

# 4. Lo que se ejecuta
FROM eclipse-temurin:21-jre
RUN useradd --create-home quimicai && install -d -o quimicai /home/quimicai/datos_locales
WORKDIR /home/quimicai/backend
COPY --from=modelo --chown=quimicai /modelos/ ../
COPY --chown=quimicai datos/compuestos_pubchem.csv datos/ejercicios.csv ../datos/
COPY --chown=quimicai modelo_lectora/ ../modelo_lectora/
COPY --from=backend --chown=quimicai /app/target/backend-*.jar app.jar
USER quimicai
ENV PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "exec java -XX:MaxRAMPercentage=50 -jar app.jar --server.port=$PORT"]
