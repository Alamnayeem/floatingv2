#!/bin/sh
# Build a character pack ZIP from a folder that already contains character.json.
# Usage: ./make-pack.sh path/to/my-friend  -> writes my-friend.zip next to it
set -e
[ -f "$1/character.json" ] || { echo "Missing $1/character.json"; exit 1; }
cd "$1"
name=$(basename "$(pwd)")
cd ..
rm -f "$name.zip"
zip -r -q -X "$name.zip" "$name" -x '.*' -x '*/.*'
echo "Created $name.zip"
