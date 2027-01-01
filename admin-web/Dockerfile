FROM node:26-alpine AS build
WORKDIR /workspace
COPY package.json package-lock.json .
RUN npm ci --no-audit --no-fund
COPY . .
ARG VITE_API_BASE_URL=/api/v1
ARG VITE_ACADEMY_APP_CODE=
ARG VITE_ACADEMY_APPLICATION_ID=
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL \
    VITE_ACADEMY_APP_CODE=$VITE_ACADEMY_APP_CODE \
    VITE_ACADEMY_APPLICATION_ID=$VITE_ACADEMY_APPLICATION_ID
RUN npm run build

FROM nginx:1.28-alpine
COPY infra/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /workspace/dist /usr/share/nginx/html
EXPOSE 8080
HEALTHCHECK --interval=20s --timeout=5s --start-period=10s --retries=3 \
  CMD wget --quiet --tries=1 --spider http://127.0.0.1:8080/health || exit 1
