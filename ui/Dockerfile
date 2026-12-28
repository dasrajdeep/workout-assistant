# Stage 1: Build production React/Vite assets
FROM node:20-alpine AS builder

WORKDIR /app

# Optional build args when building outside ui/deploy.{ps1,sh}.
# Otherwise Vite reads the gitignored .env.production.local generated during deploy.
ARG VITE_API_BASE_URL
ARG VITE_GOOGLE_CLIENT_ID

COPY package*.json ./
RUN npm ci

COPY . .
RUN npm run build

# Stage 2: Serve with lightweight Nginx on Cloud Run port 8080
FROM nginx:alpine

COPY --from=builder /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

EXPOSE 8080

CMD ["nginx", "-g", "daemon off;"]
