# Stage 1: Build
FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /build

COPY pom.xml .
COPY common/pom.xml               common/pom.xml
COPY database-node/pom.xml        database-node/pom.xml
COPY product-service/pom.xml      product-service/pom.xml
COPY shoppingcart-service/pom.xml shoppingcart-service/pom.xml
COPY warehouse-service/pom.xml    warehouse-service/pom.xml
COPY cca-service/pom.xml          cca-service/pom.xml

RUN mvn dependency:go-offline -pl common,shoppingcart-service -am -q || true

COPY common/src               common/src
COPY shoppingcart-service/src shoppingcart-service/src

RUN mvn clean package -pl common,shoppingcart-service -am -DskipTests -q

# Stage 2: Runtime
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /build/shoppingcart-service/target/shoppingcart-service-1.0-SNAPSHOT.jar app.jar
EXPOSE 8080
ENV JAVA_OPTS="-Xmx256m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
