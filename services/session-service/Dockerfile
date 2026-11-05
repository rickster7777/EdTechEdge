FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY services/session-service/pom.xml services/session-service/pom.xml
RUN mvn -q -f services/session-service/pom.xml dependency:go-offline
COPY services/session-service/src services/session-service/src
RUN mvn -q -f services/session-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/services/session-service/target/session-service-0.0.1-SNAPSHOT.jar app.jar
USER 10001:10001
EXPOSE 8082
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]