FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
# The tests need Docker themselves, so they run outside the image: ./mvnw verify
RUN --mount=type=cache,target=/root/.m2 sh mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN adduser -S -D -H studio
COPY --from=build /build/target/*.jar app.jar
USER studio
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
