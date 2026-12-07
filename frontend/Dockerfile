# Multi-stage production Dockerfile for SmartLB-AI React Frontend
# Stage 1: Build production static bundle using Node.js 22 Alpine
FROM node:22-alpine AS builder

WORKDIR /app

# Copy dependency lockfiles
COPY package.json package-lock.json ./

# Clean installation of dependencies
RUN npm ci

# Copy application source code
COPY . .

# Build production bundle using Vite
RUN npm run build

# Stage 2: Serve static bundle via high-performance Nginx Alpine
FROM nginx:1.27-alpine AS runtime

# Remove default nginx welcome page
RUN rm -rf /usr/share/nginx/html/*

# Copy built static assets from builder stage
COPY --from=builder /app/dist /usr/share/nginx/html

# Copy custom production nginx configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Set proper permissions for nginx runtime
RUN chown -R nginx:nginx /usr/share/nginx/html && \
    chmod -R 755 /usr/share/nginx/html && \
    touch /var/run/nginx.pid && \
    chown -R nginx:nginx /var/run/nginx.pid /var/cache/nginx

USER nginx

EXPOSE 80

HEALTHCHECK --interval=20s --timeout=3s --start-period=5s --retries=3 \
  CMD wget --no-verbose --tries=1 --spider http://localhost/healthz || exit 1

CMD ["nginx", "-g", "daemon off;"]

