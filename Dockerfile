FROM node:24-bookworm-slim AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
COPY examples/four-intervals.csv /build/examples/four-intervals.csv
RUN npm run build

FROM eclipse-temurin:21-jdk-noble AS backend
WORKDIR /build/backend
RUN apt-get update && apt-get install -y --no-install-recommends curl unzip \
    && rm -rf /var/lib/apt/lists/*
COPY backend/ ./
COPY --from=frontend /build/frontend/dist/ ./src/main/resources/static/
RUN chmod +x mvnw && ./mvnw -B -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-noble
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 wattscope \
    && useradd --uid 10001 --gid wattscope --no-create-home --shell /usr/sbin/nologin wattscope
WORKDIR /app
COPY --from=backend /build/backend/target/wattscope-0.1.0.jar /app/wattscope.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/wattscope.jar"]
