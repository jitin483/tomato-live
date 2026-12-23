# Build from the repository root: docker build -f restaurant-service/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -B -q -pl restaurant-service -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app && apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /src/restaurant-service/target/restaurant-service-*.jar /app.jar
USER app
EXPOSE 8083
ENTRYPOINT ["java","-jar","/app.jar"]
