# Build from the repository root: docker build -f auth-service/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -B -q -pl auth-service -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app && apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /src/auth-service/target/auth-service-*.jar /app.jar
USER app
EXPOSE 8081
ENTRYPOINT ["java","-jar","/app.jar"]
