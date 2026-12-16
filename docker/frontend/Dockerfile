FROM node:24-alpine AS build
WORKDIR /app
COPY --from=finance package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY --from=finance index.html vite.config.ts postcss.config.js tailwind.config.js tsconfig*.json ./
COPY --from=finance public/ public/
COPY --from=finance src/ src/
ENV VITE_API_BASE_URL=/api/v1
RUN npm exec --offline -- vite build

FROM nginx:stable-alpine
RUN apk upgrade --no-cache
COPY default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist/ /usr/share/nginx/html/
