# ---- Stage 1: build the jar with Maven + JDK 17 ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
# Copy pom.xml first so the dependency download is cached between builds
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- Stage 2: small runtime image with only the JRE + jar ----
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN groupadd --system santa && useradd --system --gid santa santa
COPY --from=build /build/target/secret-santa.jar /app/app.jar
USER santa
EXPOSE 8080
ENV JAVA_OPTS="-Xmx512m"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]