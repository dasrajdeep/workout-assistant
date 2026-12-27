# Stage 1: Build production React/Vite assets
FROM node:20-alpine AS builder

WORKDIR /app

# Ensure Vite build receives production environment variables
ENV VITE_API_BASE_URL=https://your-api-service-url.run.app
ENV VITE_GOOGLE_CLIENT_ID=your-google-oauth-web-client-id.apps.googleusercontent.com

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
