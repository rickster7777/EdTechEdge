FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY services/booking-service/pom.xml services/booking-service/pom.xml
RUN mvn -q -f services/booking-service/pom.xml dependency:go-offline
COPY services/booking-service/src services/booking-service/src
RUN mvn -q -f services/booking-service/pom.xml -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/services/booking-service/target/booking-service-0.0.1-SNAPSHOT.jar app.jar
USER 10001:10001
EXPOSE 8083
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]