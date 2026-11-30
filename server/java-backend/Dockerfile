# syntax=docker/dockerfile:1

# ---- build stage: compile the Spring Boot fat JAR ----
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -q -B -DskipTests package

# ---- runtime stage: JRE + Python 3 (the detection engine shells out to it) ----
FROM eclipse-temurin:25-jre
# detect.py / compute_series.py use only the Python standard library — no pip deps.
RUN apt-get update \
 && apt-get install -y --no-install-recommends python3 \
 && rm -rf /var/lib/apt/lists/*
ENV PYTHON_EXECUTABLE=python3 \
    UPLOADS_DIR=/app/uploads
WORKDIR /app
RUN useradd -r -u 1001 -m appuser \
 && mkdir -p /app/uploads \
 && chown -R appuser /app
COPY --from=build /build/target/*.jar /app/app.jar
EXPOSE 8080
USER appuser
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
