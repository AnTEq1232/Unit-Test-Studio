FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build
# The Maven Wrapper is shared with the backend
COPY --from=backend .mvn .mvn
COPY --from=backend mvnw ./
COPY pom.xml ./
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 sh mvnw -q -B package

# The whole JDK, because the tests have to be compiled
FROM eclipse-temurin:21-jdk-alpine
WORKDIR /app
RUN adduser -S -D -H studio && mkdir /run/studio && chown studio /run/studio
COPY --from=build /build/target/libraries /build/target/runner.jar ./
USER studio
# The Java options keep the server small. The process with the tests has its own limits.
ENTRYPOINT ["java", "-Xmx64m", "-XX:+UseSerialGC", "-cp", "/app/*", "com.unittests.runner.RunnerServer", "/run/studio/runner.sock"]
