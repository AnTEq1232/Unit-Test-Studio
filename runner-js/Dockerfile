FROM node:24-alpine
WORKDIR /app
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY src src
RUN mkdir /run/studio && chown node /run/studio
USER node
# The option keeps the server small. The process with the tests has its own limit.
ENTRYPOINT ["node", "--max-old-space-size=64", "/app/src/server.js", "/run/studio/runner.sock"]
