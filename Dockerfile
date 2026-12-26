# The server of the optional account. The phone's app is not in this image.
# The base and the secrets arrive through the environment when it starts, never in here.
FROM node:22-slim
WORKDIR /app
# curl: the health of the container is checked with it.
RUN apt-get -o Acquire::ForceIPv4=true update \
 && apt-get -o Acquire::ForceIPv4=true install -y --no-install-recommends curl ca-certificates \
 && rm -rf /var/lib/apt/lists/* && chown node:node /app
USER node
ENV NODE_ENV=production
COPY --chown=node:node apps/server/package.json apps/server/package-lock.json ./
RUN npm ci --omit=dev && npm cache clean --force
COPY --chown=node:node apps/server/ ./
ARG SOURCE_COMMIT=dev
ENV APP_VERSION=$SOURCE_COMMIT PORT=3000
EXPOSE 3000
# /health never touches the base: whoever watches must not keep it awake.
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 CMD curl -fsS http://127.0.0.1:3000/health || exit 1
CMD ["node", "src/main.ts"]
