FROM eclipse-temurin:25-jre-alpine
RUN addgroup --system dwallet && adduser --system --ingroup dwallet dwallet
WORKDIR /home/dwallet
COPY --chown=dwallet:dwallet target/user-service-*.jar user-service.jar
USER dwallet:dwallet
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "user-service.jar"]
