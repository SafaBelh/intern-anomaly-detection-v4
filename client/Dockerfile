# syntax=docker/dockerfile:1

# ---- build stage: build the Vite SPA ----
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# build:app = the SPA. The embeddable widget bundle (build:widgets) is emitted
# into the backend's static resources and is served by the backend, not here.
RUN npm run build:app

# ---- runtime stage: nginx serving the static build + /api proxy ----
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
