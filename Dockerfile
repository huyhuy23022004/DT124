FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache fontconfig ttf-dejavu
RUN addgroup -S dt124 && adduser -S dt124 -G dt124 \
    && mkdir -p /app/artifacts && chown -R dt124:dt124 /app
WORKDIR /app
COPY --chown=dt124:dt124 --from=build /src/target/dt124-cli-tool.jar /app/dt124-cli-tool.jar
USER dt124
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/dt124-cli-tool.jar"]
