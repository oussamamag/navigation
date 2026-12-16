# Runtime image — expects a pre-built jar. Behind restrictive networks, building from source
# inside the container can't reach Maven Central reliably, so build the jar on a machine that can:
#   (from backend/)  JAVA_HOME=<JDK 21>  mvn -B package
# then:  docker compose build backend
# (A self-contained multi-stage build for CI lives in Dockerfile.ci.)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S navigation && adduser -S navigation -G navigation
COPY target/navigation-backend.jar app.jar
# Writable document-storage dir owned by the runtime user (also seeds ownership for a mounted volume).
RUN mkdir -p /app/data/documents && chown -R navigation:navigation /app/data
USER navigation
EXPOSE 8085
HEALTHCHECK --interval=15s --timeout=3s --retries=5 \
  CMD wget -qO- http://localhost:8085/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
