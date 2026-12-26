FROM eclipse-temurin:25-jre-alpine
RUN addgroup --system dwallet && adduser --system --ingroup dwallet dwallet
WORKDIR /home/dwallet
COPY --chown=dwallet:dwallet target/wallet-service-*.jar wallet-service.jar
USER dwallet:dwallet
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=60", "-jar", "wallet-service.jar"]
