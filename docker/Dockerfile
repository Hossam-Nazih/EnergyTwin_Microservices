FROM eclipse-temurin:21-jre
ARG JAR
COPY ${JAR} /app/app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
