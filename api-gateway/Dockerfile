# El JAR se crea antes con scripts/build-all.sh, como en ms-equipamiento.
FROM eclipse-temurin:21-jre
COPY target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app.jar"]
