# Step 1: Build stage
FROM maven:3.9-eclipse-temurin-25 AS builder
WORKDIR /app

# Cache dependencies
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source and package
COPY src ./src
RUN mvn clean package -DskipTests

# Step 2: Runtime stage
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

# Non-root user for security
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
USER appuser

COPY --from=builder /app/target/*.jar app.jar

# 8080 serves the API. 8081 serves actuator only — keep it off the public
# listener and reachable from the VPC / monitoring stack alone.
EXPOSE 8080 8081

ENTRYPOINT ["java", "-jar", "app.jar"]