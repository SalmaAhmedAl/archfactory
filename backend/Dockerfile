FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY templates ./templates
COPY sample-data ./sample-data
COPY sample-adrs ./sample-adrs
COPY backend/pom.xml backend/pom.xml
COPY backend/src backend/src
WORKDIR /workspace/backend
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /workspace/backend/target/archfactory.jar /app/archfactory.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/archfactory.jar"]
