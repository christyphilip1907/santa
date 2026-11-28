# ---- Stage 1: build Angular with Node ----
# Build context is the repo root, so every COPY path starts with secret-santa-ui/
FROM node:24-alpine AS build
WORKDIR /app
COPY secret-santa-ui/package.json secret-santa-ui/package-lock.json ./
RUN npm ci
COPY secret-santa-ui/ ./
RUN npx ng build --configuration production

# ---- Stage 2: Caddy serves the built files and proxies /api ----
FROM caddy:2-alpine
COPY Caddyfile /etc/caddy/Caddyfile
COPY --from=build /app/dist/secret-santa-ui/browser /srv
