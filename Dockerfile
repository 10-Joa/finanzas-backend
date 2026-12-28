# Imagen del API (multi-etapa). Compilar: docker build -t finanzas-api .
# Las imágenes base van fijadas por digest: Dependabot propone las nuevas cada semana
FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS build
WORKDIR /app
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon dependencies > /dev/null 2>&1 || true
COPY src src
RUN ./gradlew --no-daemon bootJar -x test

# Alpine trae mucho menos que la imagen normal: menos que actualizar. Aun así se actualiza al crear la imagen
FROM eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89
# El grupo 1000 es el que puede leer los archivos secretos en Render (/etc/secrets)
RUN apk upgrade --no-cache && addgroup -g 1000 secretos && adduser -S -D -H -u 1001 -G secretos app
USER app
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
# Usa hasta el 65 % de la memoria del contenedor (por defecto, el 25 %) y, si se agota, termina para que se reinicie limpio
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=65", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
