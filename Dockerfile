# 1단계: 빌드 (JDK와 소스는 최종 이미지에 남지 않는다)
FROM eclipse-temurin:26-jdk AS build
WORKDIR /workspace

COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY src src

# 테스트는 CI에서 실행하므로 여기서는 실행 파일만 만든다. Gradle 캐시는 빌드 사이에 재사용된다.
RUN --mount=type=cache,target=/root/.gradle ./gradlew bootJar --no-daemon

# 2단계: 실행
FROM eclipse-temurin:26-jre
WORKDIR /app
ENV TZ=Asia/Seoul

RUN useradd --system --no-create-home app
USER app

COPY --from=build /workspace/build/libs/*.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
