# Build from the repository root: docker build -f support-service/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN mvn -B -q -pl support-service -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app && apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /src/support-service/target/support-service-*.jar /app.jar
USER app
EXPOSE 8088
ENTRYPOINT ["java","-jar","/app.jar"]
