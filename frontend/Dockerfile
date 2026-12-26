FROM node:24-alpine AS build
WORKDIR /app
COPY frontend/package*.json .
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ .
RUN npm run lint && npm test && npm run build

FROM nginx:1.30-alpine
COPY infrastructure/nginx/nginx.conf /etc/nginx/nginx.conf
COPY --from=build /app/dist /usr/share/nginx/html
USER nginx
ENTRYPOINT ["nginx","-g","daemon off;"]
