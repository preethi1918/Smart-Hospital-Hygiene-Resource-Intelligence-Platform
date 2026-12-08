FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=builder /build/target/smart-hospital-backend-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8080
HEALTHCHECK --interval=20s --timeout=5s --start-period=45s --retries=5 CMD sh -c "curl -fsS http://127.0.0.1:${PORT:-8080}/actuator/health || exit 1"
ENTRYPOINT ["sh", "-c", "exec java ${JAVA_OPTS:--XX:+UseSerialGC -Xms96m -Xmx256m -XX:MaxMetaspaceSize=120m -XX:ReservedCodeCacheSize=48m -Xss256k} -Djava.security.egd=file:/dev/./urandom -jar app.jar"]
