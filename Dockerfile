# Etapa 1: Build con Maven y JDK 17 (coincide con maven.compiler.release=17 en pom.xml)
FROM maven:3.9-eclipse-temurin-17 AS builder

WORKDIR /build

COPY pom.xml ./
COPY src/ ./src/

RUN mvn -B -DskipTests package

# Etapa 2: Imagen final ligera con JRE 17
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

COPY --from=builder /build/target/sistema-alerta-nino-1.0-SNAPSHOT.jar app.jar
COPY datos/ ./datos/

EXPOSE 7070

CMD ["java", "-Xmx384m", "-jar", "app.jar"]
