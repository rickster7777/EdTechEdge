FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY services/user-service/pom.xml services/user-service/pom.xml
RUN mvn -q -f services/user-service/pom.xml dependency:go-offline
COPY services/user-service/src services/user-service/src
RUN mvn -q -f services/user-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/services/user-service/target/user-service-0.0.1-SNAPSHOT.jar app.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]