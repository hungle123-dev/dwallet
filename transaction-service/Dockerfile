FROM eclipse-temurin:25-jre-alpine
RUN addgroup --system dwallet && adduser --system --ingroup dwallet dwallet
WORKDIR /home/dwallet
COPY --chown=dwallet:dwallet target/transaction-service-*.jar transaction-service.jar
USER dwallet:dwallet
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "transaction-service.jar"]
