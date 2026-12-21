# Hugging Face Spaces (Docker) — Wasl Zero-Log Blind Signaling Relay
FROM node:20-alpine

WORKDIR /app

# Install dependencies first for fast cached builds
COPY package*.json ./
RUN npm install --omit=dev

# Copy server source
COPY server.js ./

# Hugging Face Spaces expects the container to listen on port 7860
ENV PORT=7860
ENV ZERO_LOG_MODE=true
EXPOSE 7860

CMD ["node", "server.js"]
