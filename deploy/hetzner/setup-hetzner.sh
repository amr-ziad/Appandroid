#!/usr/bin/env bash
set -euo pipefail

echo "=== 1. Installing Docker & Docker Compose (if missing) ==="
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sh
  systemctl enable --now docker
fi

echo "=== 2. Configuring UFW Firewall for HTTPS + WebRTC Coturn ==="
if command -v ufw >/dev/null 2>&1; then
  ufw allow 22/tcp
  ufw allow 80/tcp
  ufw allow 443/tcp
  ufw allow 3478/tcp
  ufw allow 3478/udp
  ufw allow 49152:65535/udp
  ufw --force enable
fi

echo "=== 3. Preparing data & secrets directories ==="
mkdir -p data secrets

if [ ! -f .env ]; then
  echo "ERROR: .env file not found in $(pwd)."
  echo "Run: cp .env.production.example .env && nano .env"
  exit 1
fi

echo "=== 4. Building & starting Signaling + Caddy (SSL) + Coturn (TURN) ==="
docker compose up -d --build

echo ""
echo "=== Deployment Complete ==="
docker compose ps
