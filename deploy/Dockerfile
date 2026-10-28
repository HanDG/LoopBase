FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY app.jar /app/app.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60.0","-XX:ActiveProcessorCount=2","-jar","/app/app.jar"]
