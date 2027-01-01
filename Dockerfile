FROM maven:3.10.3-eclipse-temurin-25-noble@sha256:368e0d0a7af93e9e47ee63b22111597e2c884523b01984005ff02af95c0bd015 AS build
WORKDIR /work
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,id=edgedesk-sla-maven,target=/root/.m2,sharing=locked \
    mvn -B -ntp verify dependency:tree -DoutputFile=target/resolved.json -DoutputType=json

FROM eclipse-temurin:25-jre-noble@sha256:e1f573688f5faf6da5726c0edc3a52bfd8b160f512532ba3aa5a37a79d5c9ffb
WORKDIR /app
COPY --from=build --chown=10001:10001 /work/target/first-response.jar app.jar
COPY --from=build --chown=10001:10001 /work/target/resolved.json resolved.json
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-XX:MaxRAMPercentage=65","-Djava.awt.headless=true","-jar","app.jar"]
