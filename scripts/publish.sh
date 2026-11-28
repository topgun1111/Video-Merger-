#!/usr/bin/env bash
# Run locally with GitHub CLI authenticated and OpenSSL installed. Never upload a key to chat.
set -euo pipefail
cd "$(dirname "$0")/.."
repo=topgun1111/Video-Merger-
for tool in gh git openssl base64; do command -v "$tool" >/dev/null || { echo "Missing $tool" >&2; exit 1; }; done
gh auth status
test "$(gh api user --jq .login)" = topgun1111 || { echo 'Wrong GitHub account'; exit 1; }
gh repo view "$repo" >/dev/null
existing=$(gh secret list --repo "$repo" --json name --jq '[.[] | select(.name | startswith("VM_")) | .name] | length')
[[ "$existing" == 0 ]] || { echo "Signing secrets already exist. Refusing to replace them; recover the original key and configure any missing secrets manually."; exit 1; }
read -r -p 'Have you reviewed GPL FFmpeg dependency redistribution/source obligations? Type YES: ' choice
[[ "$choice" = YES ]] || exit 1
umask 077
keydir="$HOME/.videomerge-signing"; mkdir -p "$keydir"
key="$keydir/release.p12"; passfile="$keydir/password"
lock="$keydir/.setup-lock"
mkdir "$lock" || { echo "Signing setup is locked; ensure no other setup is running before removing $lock." >&2; exit 1; }
tmp=""
cleanup() {
  if [[ -n "$tmp" ]]; then rm -rf -- "$tmp"; fi
  rmdir -- "$lock"
}
trap cleanup EXIT
if [[ ! -e "$key" ]]; then
  if [[ ! -e "$passfile" ]]; then
    openssl rand -hex 32 > "$passfile"
  fi
  [[ -f "$passfile" && -s "$passfile" ]] || { echo 'Invalid password backup; recover before continuing.'; exit 1; }
  VM_PASS=$(cat "$passfile"); export VM_PASS
  tmp=$(mktemp -d "$keydir/.generate.XXXXXX")
  openssl req -x509 -newkey rsa:3072 -nodes -sha256 -days 10000 \
    -subj '/CN=VideoMerge Android' -keyout "$tmp/key.pem" -out "$tmp/cert.pem"
  openssl pkcs12 -export -inkey "$tmp/key.pem" -in "$tmp/cert.pem" \
    -name videomerge -out "$tmp/release.p12" -passout env:VM_PASS
  openssl pkcs12 -in "$tmp/release.p12" -passin env:VM_PASS -noout
  # Android may prohibit hard links. Move within the same filesystem, without replacement.
  mv -n -- "$tmp/release.p12" "$key"
  [[ ! -e "$tmp/release.p12" && -f "$key" ]] || { echo "Signing key already exists; refusing to overwrite." >&2; exit 1; }
  rm -rf -- "$tmp"
  tmp=""
else
  [[ -f "$key" && -f "$passfile" && -s "$passfile" ]] || { echo 'Incomplete local signing backup; recover before continuing.'; exit 1; }
  VM_PASS=$(cat "$passfile"); export VM_PASS
  openssl pkcs12 -in "$key" -passin env:VM_PASS -noout
fi
base64 < "$key" | tr -d '\n' | gh secret set VM_KEYSTORE_B64 --repo "$repo"
printf '%s' "$VM_PASS" | gh secret set VM_STORE_PASSWORD --repo "$repo"
printf '%s' "$VM_PASS" | gh secret set VM_KEY_PASSWORD --repo "$repo"
printf '%s' videomerge | gh secret set VM_KEY_ALIAS --repo "$repo"
unset VM_PASS
gh workflow run android.yml --repo "$repo" --ref main
echo "Keep an offline backup of $keydir. Never commit the signing key."
echo "https://github.com/$repo/actions"
