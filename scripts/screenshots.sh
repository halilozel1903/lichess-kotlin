#!/usr/bin/env bash
# Captures README screenshots of the sample app on a running emulator.
#
#   bash scripts/screenshots.sh tablet   # pixel_tablet in landscape: TV and players
#   bash scripts/screenshots.sh phone    # pixel_7: puzzle, TV and players
#
# Everything on screen comes from the live Lichess API: the puzzle of the day, games that are being played right now
# and today's leaderboards. A tab that does not get its data fails the run; there is no offline fallback.
set -euo pipefail
source "$(dirname "$0")/screenshot-lib.sh"

device="${1:-phone}"

# scene <tab> <text that only shows with data>
scene() {
  fresh_launch --es scene "$1"
  wait_for_scene "$1"
  capture "$device-$1" "$2"
}

install_sample
set_night_mode dark
if [ "$device" = tablet ]; then
  ensure_landscape
  scene tv "Lichess TV"
  scene players "Latest games"
else
  scene puzzle "Show solution"
  scene tv "Top rated"
  scene players "Blitz"
fi
