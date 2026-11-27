# PlaceHub demo in ONE container, for Render's free plan (see render.yaml and README "Demo on Render").
# The backend serves the web app too; the database lives in memory, so every restart starts from fresh demo data.
# Not for real student data: use deploy/ (MySQL, nginx, backups) for that.
FROM node:20-alpine AS web
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ .
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /src
# Google's mirror of Maven Central (see maven-settings.xml), and retries with pauses if a download is refused
COPY render/maven-settings.xml /root/.m2/settings.xml
ENV MAVEN_RETRY="-Daether.connector.http.retryHandler.count=6 -Daether.connector.http.retryHandler.interval=10000 -Daether.connector.http.retryHandler.serviceUnavailable=429,503"
COPY backend/pom.xml .
RUN mvn -q -B $MAVEN_RETRY dependency:go-offline
COPY backend/src src
RUN mvn -q -B $MAVEN_RETRY -DskipTests package && cp target/placement-backend-*.jar /app.jar

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S placehub && adduser -S -G placehub placehub && mkdir -p /tmp/placehub && chown placehub:placehub /tmp/placehub
WORKDIR /app
COPY --from=api /app.jar app.jar
COPY --from=web /src/dist web
COPY render/start.sh start.sh
RUN sed -i 's/\r$//' start.sh && chmod 755 start.sh
USER placehub
# Free plan: 512 MB memory, a tenth of a CPU. A small heap, the serial collector and quick (C1-only) compilation
# keep it inside the memory limit and make start-up faster.
ENV TZ=Asia/Kolkata \
    SPRING_PROFILES_ACTIVE=demo,render \
    APP_FRONTEND_DIR=/app/web \
    JAVA_OPTS="-Xmx300m -Xss512k -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Duser.timezone=Asia/Kolkata -Djava.security.egd=file:/dev/urandom"
EXPOSE 8080
ENTRYPOINT ["/app/start.sh"]
