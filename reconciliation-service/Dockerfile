# Build the jar first: ..\mvnw.cmd -pl reconciliation-service package -DskipTests
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 app
COPY target/reconciliation-service-*.jar app.jar
USER app
EXPOSE 8092
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
