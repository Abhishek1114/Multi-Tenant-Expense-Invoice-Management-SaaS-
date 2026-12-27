FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY maven-settings.xml pom.xml ./
RUN mvn -B -q -s maven-settings.xml dependency:go-offline
COPY src src
RUN mvn -B -q -s maven-settings.xml package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app && mkdir -p data/receipts && chown -R app:app data
COPY --from=build /app/target/*.jar app.jar
USER app
# Sized for a 512 MB container.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=45 -XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=64m -Xss512k -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError"
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
