FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY src src
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar

# Agente de New Relic: se engancha a la aplicación sin tocar el código. Viene apagado; lo prende docker-stack.yml.
# El checksum asegura que sea el archivo oficial.
ADD --checksum=sha256:411587286dbb83b06fcdd042ad1c9c1818655831366717aef3611962ea2c1b73 \
    https://repo1.maven.org/maven2/com/newrelic/agent/java/newrelic-agent/9.5.0/newrelic-agent-9.5.0.jar newrelic.jar
ENV NEW_RELIC_AGENT_ENABLED=false

EXPOSE 8080
ENTRYPOINT ["java", "-javaagent:/app/newrelic.jar", "-jar", "app.jar"]