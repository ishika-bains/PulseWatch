# Stage 1: Build executable JAR using JDK 27 and Maven Wrapper
FROM eclipse-temurin:27-jdk AS builder
WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN ./mvnw dependency:go-offline -B

COPY src src
RUN ./mvnw package -DskipTests -B

# Stage 2: Minimal JRE 27 runtime image
FROM eclipse-temurin:27-jre-alpine
WORKDIR /app

RUN addgroup -S pulsewatch && adduser -S pulsewatch -G pulsewatch

COPY --from=builder /app/target/pulsewatch-*.jar app.jar
RUN chown pulsewatch:pulsewatch app.jar

USER pulsewatch

ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=70.0 -Djava.security.egd=file:/dev/./urandom"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=30s --retries=3 \
  CMD wget -qO- "http://localhost:${PORT:-8080}/actuator/health" || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
