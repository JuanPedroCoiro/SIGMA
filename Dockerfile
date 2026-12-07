# =============================================================================
# SIGMA en una sola imagen (#96): el backend sirve también el frontend, así la sesión por cookie
# y el CSRF funcionan en el mismo origen. Tres etapas: compilar el frontend (Node), compilar el
# backend con el frontend adentro (JDK) y ejecutar (solo JRE). Imágenes oficiales con tag fijo.
# Nada del .env entra en la imagen: las credenciales llegan como variables de entorno.
# =============================================================================

# --- 1. Frontend: npm run build deja los estáticos en dist/ ---
FROM node:24.19.0-alpine3.24 AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# --- 2. Backend: el jar con el frontend en classpath:/static ---
FROM eclipse-temurin:25.0.5.1_2-jdk-alpine-3.24 AS backend
WORKDIR /backend
# Primero el pom y el wrapper: las dependencias quedan en caché mientras no cambie el pom.
COPY backend/mvnw backend/pom.xml ./
COPY backend/.mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY backend/src src
COPY --from=frontend /frontend/dist src/main/resources/static
# Los tests ya corren en el CI (con Testcontainers, que no hay dentro del build).
RUN ./mvnw -B -q package -DskipTests && cp target/sigma-*.jar sigma.jar

# --- 3. Ejecución: solo el JRE y el jar, con un usuario sin privilegios ---
FROM eclipse-temurin:25.0.5.1_2-jre-alpine-3.24
RUN addgroup -S sigma && adduser -S sigma -G sigma \
    && mkdir -p /var/sigma/archivos && chown sigma:sigma /var/sigma/archivos
WORKDIR /app
COPY --from=backend /backend/sigma.jar sigma.jar
USER sigma
# Perfil del servidor (logs en JSON) y la carpeta de las fotos, donde se monta sigma_archivos.
ENV SPRING_PROFILES_ACTIVE=prod \
    SIGMA_ARCHIVOS=/var/sigma/archivos
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/sigma.jar"]
