# Plan 8.3: el JAR se compila en la máquina con scripts/build-all.sh (trae club-commons adentro)
FROM eclipse-temurin:21-jre
COPY target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app.jar"]
