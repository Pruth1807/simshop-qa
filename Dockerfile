FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /src
COPY app/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY app/src src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -H simshop
USER simshop
WORKDIR /app
COPY --from=build /src/target/simshop.jar .
EXPOSE 8080
# Sized for a 512 MB free host.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-XX:+UseSerialGC", "-jar", "simshop.jar"]
