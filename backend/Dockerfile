FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN ./gradlew --no-daemon --quiet dependencies --configuration runtimeClasspath > /dev/null
COPY src src
RUN ./gradlew --no-daemon --quiet bootJar \
    && java -Djarmode=tools -jar build/libs/moonroute-*.jar extract --layers --application-filename moonroute.jar --destination extracted

FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S -g 10001 moonroute && adduser -S -D -H -u 10001 -G moonroute moonroute
WORKDIR /app
ENV LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./
RUN java -XX:+UseSerialGC -Xms128m -XX:AOTCacheOutput=moonroute.aot -Xlog:aot*=error \
    -Dspring.aot.enabled=true \
    -Dspring.context.exit=onRefresh \
    -Dmoonroute.migrate-on-start=false \
    -Dspring.jpa.hibernate.ddl-auto=none \
    -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect \
    -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
    -jar moonroute.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseSerialGC", "-Xms128m", "-XX:MaxRAMPercentage=70", "-XX:AOTCache=moonroute.aot", "-Dspring.aot.enabled=true", "-jar", "moonroute.jar"]
