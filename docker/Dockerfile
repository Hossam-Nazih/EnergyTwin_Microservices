FROM eclipse-temurin:21-jre
ARG JAR
RUN useradd --system --no-create-home app
COPY ${JAR} /app/app.jar
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
