FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn -B -ntp clean verify

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir /app/uploads && chown 10001:10001 /app/uploads
COPY --from=build /workspace/target/complaintSystem-1.0.0.jar /app/portal.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/portal.jar"]
