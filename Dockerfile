FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY profiles/src profiles/src
COPY tracking/src tracking/src
RUN --mount=type=cache,target=/root/.gradle sed -i 's/\r$//' gradlew && sh gradlew --no-daemon bootJar

FROM eclipse-temurin:21-jre
ARG SERVICE
WORKDIR /app
COPY --from=build /workspace/${SERVICE}/build/libs/*.jar /app/app.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
