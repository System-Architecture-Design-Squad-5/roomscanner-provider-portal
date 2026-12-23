# syntax=docker/dockerfile:1
# Frontend image: builds the Vite app, then serves the static files with nginx.
#   docker build -t pp/frontend --build-arg VITE_API_BASE_URL=http://localhost:8080 .
# VITE_* values are baked into the JavaScript at build time and are visible to every browser,
# so they must never be secrets (API URL, CDN URL, Google client ID only).

FROM node:22.23.3-bookworm-slim AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
ARG VITE_API_BASE_URL=http://localhost:8080
ARG VITE_CDN_BASE_URL=http://localhost:9000/pp-images
ARG VITE_GOOGLE_CLIENT_ID=
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.29.8-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /src/dist /usr/share/nginx/html
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --retries=6 \
  CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
