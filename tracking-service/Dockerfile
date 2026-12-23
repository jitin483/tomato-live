# Build from the repository root: docker build -f tracking-service/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -B -q -pl tracking-service -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app && apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /src/tracking-service/target/tracking-service-*.jar /app.jar
USER app
EXPOSE 8087
ENTRYPOINT ["java","-jar","/app.jar"]
