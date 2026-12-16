# Stage 1: Build Spring Boot application
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests

# Stage 2: Minimal runtime image
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN apk add --no-cache curl tzdata \
    && cp /usr/share/zoneinfo/America/Mexico_City /etc/localtime \
    && echo "America/Mexico_City" > /etc/timezone \
    && addgroup -S sigec && adduser -S sigec -G sigec \
    && mkdir -p /app/uploads/fotos/alumnos /app/uploads/fotos/docentes /app/uploads/fotos/usuarios /app/uploads/plantillas \
    && chown -R sigec:sigec /app \
    && chmod -R 775 /app/uploads

ENV TZ=America/Mexico_City

COPY --from=builder /build/target/*.jar /app/app.jar

USER sigec
EXPOSE 8080

ENTRYPOINT ["java", "-Duser.timezone=America/Mexico_City", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
