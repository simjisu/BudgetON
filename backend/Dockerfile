# 백엔드 이미지. 빌드 위치(context)는 저장소 최상위다: deploy/docker-compose.yml 참고
FROM eclipse-temurin:21 AS build
WORKDIR /app
COPY backend/gradlew backend/settings.gradle backend/build.gradle ./
COPY backend/gradle gradle
COPY backend/src src
# 시험은 로컬 DB가 필요하므로 배포 전에 따로 돌린다(./gradlew build). 여기서는 실행 파일만 만든다.
RUN sh gradlew bootJar --no-daemon

FROM eclipse-temurin:21
COPY --from=build /app/build/libs/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
