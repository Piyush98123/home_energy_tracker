FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
ARG SERVICE
ARG PORT=8080
RUN groupadd --system spring \
    && useradd --system --gid spring --home-dir /app --shell /usr/sbin/nologin spring
COPY --chown=spring:spring ${SERVICE}/target/*.jar /app/app.jar
USER spring:spring
EXPOSE ${PORT}
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
