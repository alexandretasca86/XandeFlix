#!/usr/bin/env bash
# Configura uma VPS Ubuntu como porta de entrada dos apps de casa:
#   - Tailscale (elo privado VPS <-> PC de casa)
#   - Caddy (proxy reverso + HTTPS automático)
# Portável: roda em qualquer VPS Ubuntu (Oracle, Hetzner, DigitalOcean...).
# Uso: copie este arquivo e o Caddyfile para a VPS e rode:  bash setup-vps.sh
set -euo pipefail

echo "==> 1/4  Instalando Tailscale..."
curl -fsSL https://tailscale.com/install.sh | sh

echo "==> 2/4  Conectando à tailnet (vai abrir uma URL para autorizar no navegador)..."
# --ssh opcional; --accept-routes para alcançar sub-redes se necessário.
sudo tailscale up
echo "    IP Tailscale desta VPS: $(tailscale ip -4 2>/dev/null || echo '???')"

echo "==> 3/4  Instalando Caddy..."
sudo apt-get update
sudo apt-get install -y debian-keyring debian-archive-keyring apt-transport-https curl gnupg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' \
  | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' \
  | sudo tee /etc/apt/sources.list.d/caddy-stable.list
sudo apt-get update
sudo apt-get install -y caddy

echo "==> 4/4  Aplicando o Caddyfile..."
if [ -f ./Caddyfile ]; then
  sudo cp ./Caddyfile /etc/caddy/Caddyfile
  sudo systemctl reload caddy
  echo "    Caddy recarregado. HTTPS será emitido automaticamente quando o DNS apontar para esta VPS."
else
  echo "    AVISO: Caddyfile não encontrado nesta pasta. Copie-o e rode: sudo cp Caddyfile /etc/caddy/Caddyfile && sudo systemctl reload caddy"
fi

echo "==> Pronto. Verifique: sudo systemctl status caddy  |  tailscale status"
