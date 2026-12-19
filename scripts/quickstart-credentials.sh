#!/bin/sh
# Quickstart only (compose.quickstart.yml). Creates random local credentials once, then
# derives the files the app and PostgreSQL read. Never prints a token, hash or password.
# Raw values stay in the credentials volume; only the app-facing secrets volume is shared.
set -eu
umask 077
credentials=${QUICKSTART_CREDENTIALS_DIR:-/credentials}
secrets=${QUICKSTART_SECRETS_DIR:-/secrets}

fail() { echo "$1" >&2; exit 1; }
# 32 random bytes as 64 lowercase hex characters, the token format in docs/DEMO_SECURITY.md.
new_secret() { od -An -tx1 -N32 /dev/urandom | tr -d ' \n'; }
sha256_hex() { printf '%s' "$1" | sha256sum | cut -d' ' -f1; }

chmod 0700 "$credentials"
for name in reader.token operator.token db-password; do
    file=$credentials/$name
    if [ -s "$file" ]; then
        echo "reused $name"
    else
        rm -f "$file.tmp"
        new_secret > "$file.tmp"
        mv -f "$file.tmp" "$file"
        echo "created $name"
    fi
    value=$(cat "$file")
    case $value in
        *[!0-9a-f]* | '') fail "invalid $name; not overwritten" ;;
    esac
    [ "${#value}" -eq 64 ] || fail "invalid $name; not overwritten"
done

reader=$(cat "$credentials/reader.token")
operator=$(cat "$credentials/operator.token")
[ "$reader" != "$operator" ] || fail 'reader and operator tokens must differ'

# Readable by the app (uid 10001) and PostgreSQL (uid 70). Hashes are not login tokens.
publish() {
    rm -f "$secrets/$1.tmp"
    printf '%s' "$2" > "$secrets/$1.tmp"
    chmod 0444 "$secrets/$1.tmp"
    mv -f "$secrets/$1.tmp" "$secrets/$1"
}
chmod 0755 "$secrets"
publish DEMO_READER_TOKEN_SHA256 "$(sha256_hex "$reader")"
publish DEMO_OPERATOR_TOKEN_SHA256 "$(sha256_hex "$operator")"
publish DB_PASSWORD "$(cat "$credentials/db-password")"
reader=; operator=
echo 'quickstart credentials ready'
