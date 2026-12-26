FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /build
COPY .mvn .mvn
COPY --chmod=755 mvnw .
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp test-compile
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/target/lostlink-*.jar app.jar
USER 10001
ENV JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=2 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java","-Xmx384m","-jar","app.jar"]
