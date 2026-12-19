FROM node:22-alpine
WORKDIR /app
COPY index.html server.mjs ./
ENV PORT=8787 \
    HOST=0.0.0.0 \
    DEBUG_LOG_DIR=/app/data \
    PUBLIC_BASE_URL=https://debug.cosvast.com
RUN mkdir -p /app/data
VOLUME /app/data
EXPOSE 8787
CMD ["node", "server.mjs"]
