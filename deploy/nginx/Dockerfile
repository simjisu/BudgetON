# 프론트를 빌드해 Nginx로 내보내는 이미지. 빌드 위치(context)는 저장소 최상위다.
FROM node:24 AS build
# 저장소와 같은 폴더 모양을 만든다: 화면 코드가 ../docs/spec의 문서를 불러온다
WORKDIR /repo/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
# 처리방침·이용약관 화면이 불러오는 원문
COPY docs/spec/개인정보처리방침.md docs/spec/이용약관.md /repo/docs/spec/
# 화면 코드에 들어가는 공개 값(비밀 값이 아니다). 빌드할 때 넘긴다.
ARG VITE_AWS_REGION
ARG VITE_COGNITO_USER_POOL_ID
ARG VITE_COGNITO_CLIENT_ID
RUN npm run build

FROM nginx:stable
# default.conf는 템플릿이다: 시작할 때 ${BUDGETON_DOMAIN}만 채워 conf.d/default.conf를 만든다
COPY deploy/nginx/default.conf /etc/nginx/templates/default.conf.template
COPY deploy/nginx/locations.conf /etc/nginx/budgeton-locations.conf
COPY --from=build /repo/frontend/dist /usr/share/nginx/html
