# Multi-stage build. Builder compiles TS and native deps; runtime carries only
# production node_modules + compiled dist.
FROM node:22-bookworm-slim AS builder
WORKDIR /app
# better-sqlite3 compiles a native addon → needs a toolchain in the builder only.
RUN apt-get update && apt-get install -y --no-install-recommends python3 make g++ \
    && rm -rf /var/lib/apt/lists/*
COPY package.json package-lock.json ./
RUN npm ci
COPY tsconfig.json tsconfig.build.json ./
COPY src ./src
RUN npm run build && npm prune --omit=dev

FROM node:22-bookworm-slim AS runtime
ENV NODE_ENV=production
WORKDIR /app
# Run as the built-in unprivileged node user; state dir is mounted at /state.
COPY --from=builder --chown=node:node /app/node_modules ./node_modules
COPY --from=builder --chown=node:node /app/dist ./dist
COPY --chown=node:node package.json ./
USER node
CMD ["node", "dist/index.js"]
