# The whole SSO in one image: the web pages are built first and packed into the server. Built by docker-compose.yml.

FROM node:24-alpine AS pages
WORKDIR /pages
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21-alpine AS server
WORKDIR /server
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=pages /pages/dist ./src/main/resources/static
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=server /server/target/ciaboc-sso.jar app.jar
USER 10001:10001
EXPOSE 9000
# CMD, not ENTRYPOINT: the base image's own entry point adds the files in /certificates to the trusted ones.
CMD ["java", "-XX:MaxRAMPercentage=60", "-jar", "app.jar"]
