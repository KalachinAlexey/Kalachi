FROM node:22-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app
COPY backend/ backend/
COPY --from=frontend /app/frontend/dist frontend/dist
RUN mvn -B -f backend/pom.xml package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
ENV SERVER_ADDRESS=0.0.0.0
RUN addgroup -S kalachi && adduser -S -G kalachi kalachi
COPY --from=backend /app/backend/target/kalachi-1.0.0.jar kalachi.jar
USER kalachi
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/kalachi.jar"]
