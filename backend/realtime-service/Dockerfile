FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

# Parent POM (sem dependências de módulos filhos necessários aqui)
COPY backend/pom.xml backend/pom.xml

# Apenas o pom e src do realtime-service (sem ledger-core — sem JPA)
COPY backend/realtime-service/pom.xml backend/realtime-service/pom.xml
COPY backend/realtime-service/src backend/realtime-service/src

RUN mvn -B -ntp -f backend/pom.xml -N install \
 && mvn -B -ntp -f backend/realtime-service/pom.xml clean package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/backend/realtime-service/target/*.jar app.jar

EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
