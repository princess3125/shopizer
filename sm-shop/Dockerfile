FROM eclipse-temurin:11-jre-alpine

# Install curl for container healthcheck & smoke testing
RUN apk add --no-cache curl \
    && addgroup -S shopizer \
    && adduser -S shopizer -G shopizer \
    && mkdir -p /opt/app /files \
    && chown -R shopizer:shopizer /opt/app /files

WORKDIR /opt/app

# Copy pre-built fat JAR (built once in CI build stage)
COPY --chown=shopizer:shopizer target/shopizer.jar /opt/app/shopizer.jar

USER shopizer

EXPOSE 8080

# Runtime configuration via environment variables (no secrets baked into image)
ENV SPRING_PROFILES_ACTIVE=mysql \
    JAVA_OPTS="-Xms256m -Xmx768m"

HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
    CMD curl -sf http://localhost:8080/actuator/health/ping || curl -sf http://localhost:8080/v2/api-docs || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dspring.profiles.active=$SPRING_PROFILES_ACTIVE -jar /opt/app/shopizer.jar"]
