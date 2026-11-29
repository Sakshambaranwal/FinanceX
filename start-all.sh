#!/bin/bash
set -e

DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOG_DIR="$DIR/logs"
mkdir -p "$LOG_DIR"

# Load environment variables from .env if present
if [ -f "$DIR/.env" ]; then
    echo " Loading centralized configuration from .env..."
    set -a
    source "$DIR/.env"
    set +a
fi

echo "========================================================"
echo " Starting FinanceApp Services..."
echo "========================================================"

USER_PORT="${USER_SERVICE_PORT:-8081}"
EXPENSE_PORT="${EXPENSE_SERVICE_PORT:-8082}"
P2P_PORT="${P2P_SERVICE_PORT:-8084}"
CC_PORT="${CREDITCARD_SERVICE_PORT:-8086}"
GATEWAY_P="${GATEWAY_PORT:-8080}"
JAVA_OPTS="${JAVA_OPTS:--XX:+UseSerialGC -XX:ActiveProcessorCount=1}"
read -r -a JAVA_ARGS <<< "$JAVA_OPTS"

SERVICE_JARS=(
    "$DIR/user-service/target/user-service-0.0.1-SNAPSHOT.jar"
    "$DIR/expense-service/target/expense-service-0.0.1-SNAPSHOT.jar"
    "$DIR/p2p-service/target/p2p-service-0.0.1-SNAPSHOT.jar"
    "$DIR/creditcard-service/target/creditcard-service-0.0.1-SNAPSHOT.jar"
    "$DIR/financeX-core/target/financex-core-0.0.1-SNAPSHOT.jar"
)

for jar in "${SERVICE_JARS[@]}"; do
    if [ ! -f "$jar" ]; then
        echo "Missing service JAR: $jar"
        echo "Build the services first with: bash ./build-services.sh"
        exit 1
    fi
done

if ! command -v nginx > /dev/null 2>&1; then
    echo "NGINX is not installed. Install it with: sudo apt install nginx"
    exit 1
fi

if [ ! -f "$DIR/financeX-ui/dist/index.html" ]; then
    echo "Missing frontend build: $DIR/financeX-ui/dist/index.html"
    echo "Deploy the built financeX-ui/dist directory before starting FinanceX."
    exit 1
fi

sudo install -d -m 755 /var/www/financex /etc/nginx/sites-available /etc/nginx/sites-enabled
sudo rsync -a --delete "$DIR/financeX-ui/dist/" /var/www/financex/

TLS_IP="3.109.157.0"
TLS_CERT_DIR="/etc/letsencrypt/live/$TLS_IP"
TLS_CERT="$TLS_CERT_DIR/fullchain.pem"
TLS_KEY="$TLS_CERT_DIR/privkey.pem"
CERTBOT_BIN="$(command -v certbot || true)"
if [ -x /snap/bin/certbot ]; then
    CERTBOT_BIN="/snap/bin/certbot"
fi

CERTBOT_VERSION=""
if [ -n "$CERTBOT_BIN" ]; then
    CERTBOT_VERSION="$("$CERTBOT_BIN" --version 2>&1 | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | head -n 1)"
fi
if [ -z "$CERTBOT_VERSION" ] || dpkg --compare-versions "$CERTBOT_VERSION" lt 5.4.0; then
    if ! command -v snap > /dev/null 2>&1; then
        echo "Certbot 5.4.0 or newer and snap are required for trusted IP certificates."
        echo "Install snapd and run: sudo snap install --classic certbot"
        exit 1
    fi

    echo "Installing or upgrading Certbot to the IP-certificate-capable snap..."
    if sudo snap list certbot > /dev/null 2>&1; then
        sudo snap refresh certbot
    else
        sudo snap install --classic certbot
    fi
    CERTBOT_BIN="/snap/bin/certbot"
    CERTBOT_VERSION="$("$CERTBOT_BIN" --version 2>&1 | grep -oE '[0-9]+\.[0-9]+\.[0-9]+' | head -n 1)"
    if [ -z "$CERTBOT_VERSION" ] || dpkg --compare-versions "$CERTBOT_VERSION" lt 5.4.0; then
        echo "Certbot 5.4.0 or newer is required; found ${CERTBOT_VERSION:-unknown}."
        exit 1
    fi
fi

if ! sudo test -s "$TLS_CERT" || ! sudo test -s "$TLS_KEY" || ! sudo openssl x509 -checkend 172800 -noout -in "$TLS_CERT" > /dev/null 2>&1; then
    echo "Requesting or renewing the short-lived Let's Encrypt certificate for $TLS_IP..."
    sudo tee /etc/nginx/sites-available/financex-acme > /dev/null <<'NGINX'
server {
    listen 80;
    listen [::]:80;
    server_name 3.109.157.0;

    location ^~ /.well-known/acme-challenge/ {
        root /var/www/financex;
        default_type text/plain;
        try_files $uri =404;
    }

    location / {
        return 404;
    }
}
NGINX
    sudo ln -sfn /etc/nginx/sites-available/financex-acme /etc/nginx/sites-enabled/financex
    sudo rm -f /etc/nginx/sites-enabled/default
    sudo nginx -t
    if sudo systemctl is-active --quiet nginx; then
        sudo systemctl reload nginx
    else
        sudo systemctl enable nginx
        sudo systemctl start nginx
    fi

    sudo "$CERTBOT_BIN" certonly \
        --non-interactive \
        --agree-tos \
        --register-unsafely-without-email \
        --webroot \
        --webroot-path /var/www/financex \
        --preferred-profile shortlived \
        --cert-name "$TLS_IP" \
        --ip-address "$TLS_IP"
fi

if ! sudo test -s "$TLS_CERT" || ! sudo test -s "$TLS_KEY"; then
    echo "Certbot completed without creating the expected certificate files in $TLS_CERT_DIR."
    exit 1
fi

sudo install -m 644 "$DIR/financeX-ui/nginx.conf" /etc/nginx/sites-available/financex
sudo ln -sfn /etc/nginx/sites-available/financex /etc/nginx/sites-enabled/financex
sudo rm -f /etc/nginx/sites-available/financex-acme
sudo nginx -t

NGINX_BIN="$(command -v nginx)"
SYSTEMCTL_BIN="$(command -v systemctl)"
RENEWAL_HOOK="/etc/letsencrypt/renewal-hooks/deploy/financex-nginx-reload"
sudo install -d -m 755 /etc/letsencrypt/renewal-hooks/deploy
sudo tee "$RENEWAL_HOOK" > /dev/null <<HOOK
#!/bin/sh
set -eu
$NGINX_BIN -t
$SYSTEMCTL_BIN reload nginx
HOOK
sudo chmod 755 "$RENEWAL_HOOK"

sudo tee /etc/systemd/system/financex-certbot-renew.service > /dev/null <<SERVICE
[Unit]
Description=Renew FinanceX Let's Encrypt IP certificate

[Service]
Type=oneshot
ExecStart=$CERTBOT_BIN renew --quiet
SERVICE
sudo tee /etc/systemd/system/financex-certbot-renew.timer > /dev/null <<'TIMER'
[Unit]
Description=Twice-daily FinanceX certificate renewal check

[Timer]
OnCalendar=*-*-* 00,12:00:00
RandomizedDelaySec=1h
Persistent=true

[Install]
WantedBy=timers.target
TIMER
sudo systemctl daemon-reload
sudo systemctl enable --now financex-certbot-renew.timer

if ! sudo openssl x509 -checkend 0 -noout -in "$TLS_CERT" > /dev/null 2>&1; then
    echo "The Let's Encrypt certificate is expired or invalid: $TLS_CERT"
    exit 1
fi

sudo nginx -t

# Helper function to start a service if not already running
start_service() {
    local name=$1
    local jar=$2
    local port=$3
    local log="$LOG_DIR/$name.log"

    if lsof -iTCP:$port -sTCP:LISTEN > /dev/null 2>&1; then
        echo " [ALREADY RUNNING] $name on port $port"
    else
        echo " [STARTING] $name on port $port..."
        java "${JAVA_ARGS[@]}" -jar "$jar" --server.port="$port" > "$log" 2>&1 &
    fi
}

start_service "user-service" "${SERVICE_JARS[0]}" "$USER_PORT"
start_service "expense-service" "${SERVICE_JARS[1]}" "$EXPENSE_PORT"
start_service "p2p-service" "${SERVICE_JARS[2]}" "$P2P_PORT"
start_service "creditcard-service" "${SERVICE_JARS[3]}" "$CC_PORT"
start_service "financeX-core" "${SERVICE_JARS[4]}" "$GATEWAY_P"

sudo systemctl enable nginx
if sudo systemctl is-active --quiet nginx; then
    sudo systemctl reload nginx
else
    sudo systemctl start nginx
fi

echo "========================================================"
echo " All services launched! Check status with: ./status.sh"
echo " Stop all services anytime with:         ./stop-all.sh"
echo " Access frontend at:                     http://localhost/"
echo "========================================================"
