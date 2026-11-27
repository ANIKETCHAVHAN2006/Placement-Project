# PlaceHub backend (Spring Boot). Built by deploy/docker-compose.yml.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B -DskipTests package && cp target/placement-backend-*.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S placehub && adduser -S -G placehub placehub \
 && mkdir -p /var/lib/placehub/storage && chown -R placehub:placehub /var/lib/placehub
WORKDIR /app
COPY --from=build /app.jar app.jar
USER placehub
ENV TZ=Asia/Kolkata \
    APP_STORAGE_DIR=/var/lib/placehub/storage \
    JAVA_OPTS="-XX:MaxRAMPercentage=70 -Duser.timezone=Asia/Kolkata -Djava.security.egd=file:/dev/urandom"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/api/public/health >/dev/null || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
