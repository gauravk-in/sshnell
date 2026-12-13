#!/usr/bin/env bash
# Starts a throwaway SSH server on the CI runner (port 2222) with three demo accounts, so the screenshot test
# can show real terminal output (htop, git, vim) for made-up hosts. The emulator reaches it at 10.0.2.2:2222.
# Nothing here is a real server or real credential.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
PASS="sshnell-demo"

sudo apt-get update -qq
sudo apt-get install -y -qq openssh-server htop vim git >/dev/null

for u in deploy dev pi; do
  id "$u" >/dev/null 2>&1 || sudo useradd -m -s /bin/bash "$u"
  echo "$u:$PASS" | sudo chpasswd
done

write_home() { # user hostname colour
  local u="$1" h="$2" c="$3"
  sudo tee "/home/$u/.bashrc" >/dev/null <<RC
[ -z "\$PS1" ] && return
export TERM=\${TERM:-xterm-256color}
export GIT_PAGER=cat PAGER=less LESS=-R
eval "\$(dircolors -b)"
alias ls='ls --color=auto' ll='ls -lah --color=auto' grep='grep --color=auto'
source /usr/lib/git-core/git-sh-prompt 2>/dev/null || true
PS1='\[\e[1;${c}m\]$u@$h\[\e[0m\]:\[\e[1;34m\]\w\[\e[0;33m\]\$(__git_ps1 " (%s)" 2>/dev/null)\[\e[0m\]\$ '
RC
  echo '[ -f ~/.bashrc ] && . ~/.bashrc' | sudo tee "/home/$u/.bash_profile" >/dev/null
  sudo touch "/home/$u/.hushlogin"
  sudo tee "/home/$u/.vimrc" >/dev/null <<'VRC'
syntax on
set number
set background=dark
set laststatus=2
VRC
}
write_home deploy atlas 32
write_home dev web-01 36
write_home pi pi-home 35

# web-01: a small project with history
sudo -H -u dev bash -s <<'DEV'
set -e
rm -rf ~/shop-api && mkdir -p ~/shop-api && cd ~/shop-api
git init -q -b main
git config user.name "Mara Lindqvist"; git config user.email "mara@example.com"
c() { # date author message
  mkdir -p src tests
  echo "// $3" >> "src/$(echo "$3" | tr 'A-Z :+' 'a-z___' | tr -cd 'a-z_-' | cut -c1-24).ts"
  git add -A
  GIT_AUTHOR_DATE="$1" GIT_COMMITTER_DATE="$1" git -c user.name="$2" commit -qm "$3"
}
c "2026-11-30T09:12:00" "Mara Lindqvist" "Initial API skeleton"
c "2026-12-01T10:40:00" "Jonas Weber" "Add product catalogue endpoints"
c "2026-12-02T14:05:00" "Mara Lindqvist" "Postgres connection pool + migrations"
git checkout -q -b feature/checkout-v2
c "2026-12-03T11:20:00" "Priya Nair" "Checkout: split payment step"
c "2026-12-04T16:45:00" "Priya Nair" "Checkout: retry failed card auth"
git checkout -q main
c "2026-12-05T08:30:00" "Jonas Weber" "Cache product images at the edge"
GIT_AUTHOR_DATE="2026-12-06T12:00:00" GIT_COMMITTER_DATE="2026-12-06T12:00:00" git merge -q --no-ff feature/checkout-v2 -m "Merge branch 'feature/checkout-v2'"
c "2026-12-08T09:55:00" "Mara Lindqvist" "Rate-limit login attempts"
c "2026-12-10T17:10:00" "Jonas Weber" "Fix N+1 query on order history"
git tag v2.4.0
c "2026-12-11T10:02:00" "Priya Nair" "Health check returns build info"
printf 'node_modules\n.env\n' > .gitignore
mkdir -p docker && echo "FROM node:22-alpine" > docker/Dockerfile
echo '{ "name": "shop-api", "version": "2.4.1" }' > package.json
echo "# shop-api" > README.md
echo "Shop API" > notes.txt
git add .gitignore docker package.json README.md && GIT_AUTHOR_DATE="2026-12-12T08:40:00" GIT_COMMITTER_DATE="2026-12-12T08:40:00" git commit -qm "Dockerfile for the API"
echo "PORT=8080" > .env
echo "// TODO: pagination" >> src/app.ts
DEV

# pi-home: a script to open in vim, plus some folders
sudo -H -u pi bash -s <<'PI'
set -e
mkdir -p ~/backups ~/media ~/scripts ~/docker
cat > ~/scripts/sensors.py <<'PY'
#!/usr/bin/env python3
"""Read the greenhouse sensors every minute and push them to the dashboard."""
import json
import time
from pathlib import Path

import requests

DASHBOARD = "http://dashboard.local:8086/api/v2/write"
SENSORS = {"greenhouse": 0x76, "garage": 0x77}
LOG = Path.home() / "sensors.log"


def read_bme280(address: int) -> dict:
    # Placeholder for the real I2C read
    return {"temp_c": 21.4, "humidity": 48.0, "pressure_hpa": 1013.2}


def main() -> None:
    while True:
        for name, address in SENSORS.items():
            reading = read_bme280(address)
            reading["sensor"] = name
            requests.post(DASHBOARD, data=json.dumps(reading), timeout=5)
            LOG.open("a").write(f"{time.ctime()} {name} {reading}\n")
        time.sleep(60)


if __name__ == "__main__":
    main()
PY
chmod +x ~/scripts/sensors.py
touch ~/backups/nextcloud-2026-12-11.tar.zst ~/media/.keep
PI

# atlas: a few named background processes for htop and the monitor widget
gcc -O1 -o /tmp/fakeproc "$HERE/fakeproc.c"
sudo install -m 755 /tmp/fakeproc /usr/local/bin/fakeproc
start() { sudo -u deploy nohup /usr/local/bin/fakeproc "$1" "$2" "$3" >/dev/null 2>&1 & }
start node "node /srv/shop/server.js" 14
start postgres "postgres: checkpointer" 5
start nginx "nginx: worker process" 4
start python3 "python3 worker.py --queue emails" 8
start redis-server "redis-server *:6379" 2

# Users only see their own processes (keeps the runner's own processes out of htop).
sudo mount -o remount,hidepid=2 /proc || echo "hidepid not available"

sudo mkdir -p /run/sshd
cat > /tmp/sshd_demo_config <<CFG
Port 2222
ListenAddress 0.0.0.0
HostKey /tmp/ssh_demo_host_ed25519
PasswordAuthentication yes
KbdInteractiveAuthentication no
PubkeyAuthentication yes
UsePAM no
PrintMotd no
PrintLastLog no
PidFile /tmp/sshd_demo.pid
AllowUsers deploy dev pi
Subsystem sftp internal-sftp
CFG
rm -f /tmp/ssh_demo_host_ed25519*
ssh-keygen -q -t ed25519 -N "" -f /tmp/ssh_demo_host_ed25519
sudo chown root:root /tmp/ssh_demo_host_ed25519
sudo chmod 600 /tmp/ssh_demo_host_ed25519
sudo /usr/sbin/sshd -f /tmp/sshd_demo_config
sleep 1
ss -ltn | grep 2222 && echo "Demo SSH server is up on :2222"
