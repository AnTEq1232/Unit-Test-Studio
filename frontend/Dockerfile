FROM node:24-alpine AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY . .
# Written into the page during the build. Empty turns Sentry off.
ARG VITE_SENTRY_DSN=
# Where the source maps go. The token is a secret, so it does not stay in the image.
ARG SENTRY_ORG=
ARG SENTRY_PROJECT=
RUN --mount=type=secret,id=sentry_auth_token,env=SENTRY_AUTH_TOKEN npm run build
# The plugin leaves out the map of the editor's worker, which would then be public
RUN find dist -name '*.map' -delete

# nginx running without root, so it listens on a port above 1024
FROM nginxinc/nginx-unprivileged:stable-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html
EXPOSE 8080
