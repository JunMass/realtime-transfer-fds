#!/usr/bin/env bash
# Initial old-image baseline only. Does not start the application or proxy.
set +x
set -euo pipefail

fail() { printf '%s\n' "$1" >&2; exit 1; }
[[ $EUID -eq 0 ]] || fail 'Run with sudo bash.'
[[ $# -eq 2 ]] || fail 'Usage: Run-DeploymentAcceptance.sh /opt/fds-acceptance-XXXXXXXX config|stores-up|baseline|stop|status'
fds_dir=$1
fds_action=$2
[[ $fds_dir =~ ^/opt/fds-acceptance-[A-Za-z0-9]{8}$ ]] || fail 'ACCEPTANCE_PATH_ERROR'
[[ $(realpath -e -- "$fds_dir") == "$fds_dir" ]] || fail 'ACCEPTANCE_PATH_ERROR'
[[ $(stat -c '%a:%u:%g' "$fds_dir") == '700:0:0' ]] || fail 'ACCEPTANCE_PERMISSION_ERROR'
case "$fds_action" in config|stores-up|baseline|stop|status) ;; *) fail 'UNKNOWN_ACTION' ;; esac

fds_tools=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
export FDS_ACCEPTANCE_DIR=$fds_dir
export FDS_ACCEPTANCE_PROJECT=${fds_dir##*/}
FDS_ACCEPTANCE_PROJECT=${FDS_ACCEPTANCE_PROJECT,,}
export FDS_ACCEPTANCE_APP_IMAGE=realtime-transfer-fds:local-dirty

for fds_path in config/compose.deploy.yml config/deploy/deployment.env config/deploy/nginx.conf \
  config/deploy/secrets/DB_PASSWORD config/deploy/secrets/DEMO_READER_TOKEN_SHA256 \
  config/deploy/secrets/DEMO_OPERATOR_TOKEN_SHA256 data/postgres/PG_VERSION data/kafka/meta.properties; do
  [[ -f "$fds_dir/$fds_path" ]] || fail 'ACCEPTANCE_FILE_MISSING'
  [[ $(realpath -e -- "$fds_dir/$fds_path") == "$fds_dir/$fds_path" ]] || fail 'ACCEPTANCE_SYMLINK_ERROR'
done
for fds_store in postgres redis kafka kafka-extra-data; do
  [[ -d "$fds_dir/data/$fds_store" ]] || fail 'ACCEPTANCE_DATA_MISSING'
  [[ $(realpath -e -- "$fds_dir/data/$fds_store") == "$fds_dir/data/$fds_store" ]] || fail 'ACCEPTANCE_SYMLINK_ERROR'
done
[[ $(<"$fds_dir/data/postgres/PG_VERSION") == 16 ]] || fail 'POSTGRES_VERSION_ERROR'

fds_compose=(docker compose --project-directory "$fds_dir/config"
  --env-file "$fds_dir/config/deploy/deployment.env" -p "$FDS_ACCEPTANCE_PROJECT"
  -f "$fds_dir/config/compose.deploy.yml" -f "$fds_tools/compose.deploy.acceptance.yml")

# Consume the resolved config privately; never print environment or secret content.
"${fds_compose[@]}" config --format json | python3 -c '
import json, pathlib, sys
def check(ok):
    if not ok:
        raise SystemExit("ISOLATION_CONFIG_ERROR")
root = pathlib.Path(sys.argv[1])
m = json.load(sys.stdin)
check(m.get("name") == root.name.lower() and not m.get("volumes"))
services = m["services"]
check(set(services) == {"app", "nginx", "postgres", "redis", "kafka"})
images = {"app": "realtime-transfer-fds:local-dirty", "nginx": "nginx:1.30.5-alpine",
          "postgres": "postgres:16.4-alpine", "redis": "redis:7.4.2-alpine", "kafka": "apache/kafka:3.9.0"}
mounts = {"app": {}, "nginx": {"/etc/nginx/nginx.conf": "config/deploy/nginx.conf"},
          "postgres": {"/var/lib/postgresql/data": "data/postgres"}, "redis": {"/data": "data/redis"},
          "kafka": {"/tmp/kraft-combined-logs": "data/kafka", "/var/lib/kafka/data": "data/kafka-extra-data"}}
for name, s in services.items():
    check(s["image"] == images[name] and s.get("pull_policy") == "never" and s.get("restart") == "no")
    check(not s.get("container_name") and s.get("network_mode") != "host")
    check(set(s.get("networks", {})) == {"default"})
    ports = s.get("ports", [])
    if name == "nginx":
        check(len(ports) == 1 and ports[0].get("host_ip") == "127.0.0.1"
              and str(ports[0].get("published")) == "19080" and ports[0].get("target") == 8080)
    else:
        check(not ports)
    actual = s.get("volumes", [])
    check(len(actual) == len(mounts[name]))
    for v in actual:
        relative = mounts[name].get(v.get("target"))
        check(relative is not None and v.get("type") == "bind")
        check(v.get("source") == str(root / relative) and v.get("bind", {}).get("create_host_path") is False)
        check(pathlib.Path(v["source"]).resolve() == root / relative)
    for key, value in s.get("environment", {}).items():
        if key.startswith("APP_") and key.endswith("_ENABLED"):
            check(str(value).lower() == "false")
for name in ("DB_PASSWORD", "DEMO_READER_TOKEN_SHA256", "DEMO_OPERATOR_TOKEN_SHA256"):
    check(m["secrets"][name].get("file") == str(root / "config/deploy/secrets" / name))
net = m.get("networks", {}).get("default", {})
check(not net.get("external") and net.get("name") == root.name.lower() + "_default")
print("ISOLATION_CONFIG_OK")
' "$fds_dir"

if [[ $fds_action == stores-up ]]; then
  for fds_service in app nginx postgres redis kafka; do
    fds_original="fds-demo-$fds_service-1"
    [[ $(docker inspect --format '{{.State.Status}}' "$fds_original") == exited ]] || fail 'ORIGINAL_SERVICE_NOT_STOPPED'
    # Inspect only selected IDs, not Docker Config.Env.
    fds_original_id=$(docker inspect --format '{{.Image}}' "$fds_original")
    fds_original_ref=$(docker inspect --format '{{.Config.Image}}' "$fds_original")
    case "$fds_service" in
      app) fds_expected_ref=realtime-transfer-fds:local-dirty ;;
      nginx) fds_expected_ref=nginx:1.30.5-alpine ;;
      postgres) fds_expected_ref=postgres:16.4-alpine ;;
      redis) fds_expected_ref=redis:7.4.2-alpine ;;
      kafka) fds_expected_ref=apache/kafka:3.9.0 ;;
    esac
    [[ $fds_original_ref == "$fds_expected_ref" ]] || fail 'OLD_IMAGE_REFERENCE_CHANGED'
    [[ $(docker image inspect --format '{{.Id}}' "$fds_original_ref") == "$fds_original_id" ]] || fail 'OLD_IMAGE_DRIFT'
    printf 'ORIGINAL_STOPPED=%s\n' "$fds_service"
  done
  "${fds_compose[@]}" up -d --no-build --pull never --wait --wait-timeout 240 postgres redis kafka
  printf 'OLD_STORES_READY\n'
elif [[ $fds_action == baseline ]]; then
  date -u '+UTC %Y-%m-%d %H:%M:%S'
  "${fds_compose[@]}" exec -T postgres psql -v ON_ERROR_STOP=1 -U fds_demo -d fds_demo -c \
    "BEGIN READ ONLY; SELECT id,balance FROM account ORDER BY id; SELECT COUNT(*) AS transfer_count FROM account_transfer; SELECT COUNT(*) AS alert_count FROM fraud_alert; SELECT version,success FROM flyway_schema_history ORDER BY installed_rank; COMMIT;"
  "${fds_compose[@]}" exec -T redis redis-cli ZCARD 'fds:{1}:transfers'
  "${fds_compose[@]}" exec -T redis redis-cli HGET 'fds:{1}:meta' started
  "${fds_compose[@]}" exec -T redis redis-cli PTTL 'fds:{1}:transfers'
  "${fds_compose[@]}" exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic 'transfer-command(-dlt)?'
  for fds_time in earliest latest; do
    "${fds_compose[@]}" exec -T kafka /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic 'transfer-command(-dlt)?' --time "$fds_time"
  done
  "${fds_compose[@]}" exec -T kafka /opt/kafka/bin/kafka-features.sh --bootstrap-server localhost:9092 describe
  "${fds_compose[@]}" exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group settlement
  printf 'OLD_BASELINE_COLLECTED\n'
elif [[ $fds_action == stop ]]; then
  "${fds_compose[@]}" stop
elif [[ $fds_action == status ]]; then
  "${fds_compose[@]}" ps -a
fi
