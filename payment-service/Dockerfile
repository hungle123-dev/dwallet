FROM eclipse-temurin:25-jre-alpine
RUN addgroup --system dwallet && adduser --system --ingroup dwallet dwallet
WORKDIR /home/dwallet
COPY --chown=dwallet:dwallet target/payment-service-*.jar payment-service.jar
USER dwallet:dwallet
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "payment-service.jar"]
