# --- build stage: compile the Spring Boot fat jar ---
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q -e -DskipTests dependency:go-offline
COPY src ./src
RUN mvn -B -q -e -DskipTests clean package

# --- run stage: small JRE image ---
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/lead-engine-0.0.1-SNAPSHOT.jar app.jar
# Hosts (Render/Railway/Fly/Koyeb) inject $PORT; default to 8081 locally.
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["sh", "-c", "java -XX:MaxRAMPercentage=75 -Dserver.port=${PORT:-8081} -jar app.jar"]
