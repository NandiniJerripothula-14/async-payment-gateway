FROM maven:3.9.2-eclipse-temurin-17 AS builder

WORKDIR /build

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src

RUN mvn clean package -DskipTests

FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

COPY --from=builder /build/target/*.jar app.jar

ENV JAVA_OPTS="-Xmx512m"
ENV DATABASE_URL="postgresql://gateway_user:gateway_pass@postgres:5432/payment_gateway"
ENV REDIS_URL="redis://redis:6379"
ENV REDIS_HOST="redis"
ENV REDIS_PORT="6379"

EXPOSE 8000

HEALTHCHECK --interval=10s --timeout=5s --retries=5 \
    CMD wget --quiet --tries=1 --spider http://localhost:8000/api/v1/health || exit 1

ENTRYPOINT ["sh", "-c", "java ${JAVA_OPTS} -jar app.jar com.gateway.GatewayApplication"]
