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

RUN apk add --no-cache curl \
    && addgroup -S sigec && adduser -S sigec -G sigec \
    && mkdir -p /app/uploads/fotos/alumnos /app/uploads/fotos/docentes /app/uploads/fotos/usuarios /app/uploads/plantillas \
    && chown -R sigec:sigec /app \
    && chmod -R 775 /app/uploads

COPY --from=builder /build/target/*.jar /app/app.jar

USER sigec
EXPOSE 8080

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
