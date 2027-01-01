#!/bin/sh
set -eu

test "${GITHUB_ACTIONS:-}" = true
sudo systemctl mask --now apt-daily.timer apt-daily-upgrade.timer apt-daily.service apt-daily-upgrade.service unattended-upgrades.service man-db.timer >/dev/null 2>&1 || true
