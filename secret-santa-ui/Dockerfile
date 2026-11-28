# ---- Stage 1: build Angular with Node ----
# Build context is the repo root, so every COPY path starts with secret-santa-ui/
FROM node:24-alpine AS build
WORKDIR /app
COPY secret-santa-ui/package.json secret-santa-ui/package-lock.json ./
# The lock file was created on the office network, so its download links point to the company's internal
# npm mirror, which a cloud server cannot reach. Rewrite them to the public registry (same packages,
# same checksums) before installing.
RUN sed -i -E 's#https://[^/"]+/artifactory/api/npm/[^/"]+/#https://registry.npmjs.org/#g' package-lock.json \
 && npm ci
COPY secret-santa-ui/ ./
RUN npx ng build --configuration production

# ---- Stage 2: Caddy serves the built files and proxies /api ----
FROM caddy:2-alpine
COPY Caddyfile /etc/caddy/Caddyfile
COPY --from=build /app/dist/secret-santa-ui/browser /srv
