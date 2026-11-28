#!/usr/bin/env bash
# Run locally with GitHub CLI authenticated and JDK 17 installed. Never upload a key to chat.
set -euo pipefail
cd "$(dirname "$0")/.."
repo=topgun1111/Video-Merger-
for tool in gh git keytool openssl base64; do command -v "$tool" >/dev/null || { echo "Missing $tool" >&2; exit 1; }; done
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
if [[ ! -e "$key" && ! -e "$passfile" ]]; then
  openssl rand -hex 32 > "$passfile"
  VM_PASS=$(cat "$passfile"); export VM_PASS
  keytool -genkeypair -storetype PKCS12 -keystore "$key" -storepass:env VM_PASS -keypass:env VM_PASS -alias videomerge -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=VideoMerge Android'
else
  [[ -f "$key" && -f "$passfile" ]] || { echo 'Incomplete local signing backup; recover before continuing.'; exit 1; }
  VM_PASS=$(cat "$passfile"); export VM_PASS
  keytool -list -keystore "$key" -storepass:env VM_PASS -alias videomerge >/dev/null
fi
base64 < "$key" | tr -d '\n' | gh secret set VM_KEYSTORE_B64 --repo "$repo"
printf '%s' "$VM_PASS" | gh secret set VM_STORE_PASSWORD --repo "$repo"
printf '%s' "$VM_PASS" | gh secret set VM_KEY_PASSWORD --repo "$repo"
printf '%s' videomerge | gh secret set VM_KEY_ALIAS --repo "$repo"
unset VM_PASS
gh workflow run android.yml --repo "$repo" --ref main
echo "Keep an offline backup of $keydir. Never commit the signing key."
echo "https://github.com/$repo/actions"
