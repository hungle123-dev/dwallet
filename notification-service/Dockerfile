FROM eclipse-temurin:25-jre-alpine
RUN addgroup --system dwallet && adduser --system --ingroup dwallet dwallet
WORKDIR /home/dwallet
COPY --chown=dwallet:dwallet target/notification-service-*.jar notification-service.jar
USER dwallet:dwallet
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "notification-service.jar"]
