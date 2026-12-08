# 루틴 스왑 실행 이미지 (M2)
# 두 단계로 만든다: 1) JDK로 소스를 빌드해 app.jar를 만들고 → 2) JRE만 있는 작은 이미지에 jar만 옮긴다.
# 직접 docker build 할 일은 없고, compose.yaml의 `docker compose up -d --build`가 이 파일을 쓴다.

# ===== 1단계: 빌드 =====
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Gradle wrapper, 빌드 설정, 소스만 복사한다 (.dockerignore가 이 다섯 가지만 허용해서 다른 파일은 빌드로 보내지지도 않는다)
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY src ./src

# 실행 jar(build/libs/app.jar) 만들기. bootJar는 테스트를 돌리지 않는다.
# 테스트는 노트북에서 `gradlew test`로 확인하고, 사양이 작은 서버에서는 빌드만 한다.
# --mount=type=cache: Gradle 본체와 라이브러리 다운로드를 다음 빌드에서도 재사용 (두 번째 빌드부터 빨라짐)
RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew && ./gradlew --no-daemon bootJar

# ===== 2단계: 실행 =====
FROM eclipse-temurin:21-jre
WORKDIR /app

# root가 아닌 전용 사용자로 실행한다 (앱에 문제가 생겨도 컨테이너 안에서 할 수 있는 일을 최소로)
RUN groupadd --system app && useradd --system --gid app --no-create-home app
COPY --from=build /workspace/build/libs/app.jar app.jar
USER app

# 서비스의 "오늘"은 한국 시간 기준이다. JVM 기본 시간대도 한국으로 맞춰야
# DB에 저장되는 시각이 9시간 어긋나지 않는다 (JDBC 주소의 serverTimezone=Asia/Seoul과 짝)
ENV TZ=Asia/Seoul
EXPOSE 8080
ENTRYPOINT ["java", "-Duser.timezone=Asia/Seoul", "-jar", "app.jar"]
