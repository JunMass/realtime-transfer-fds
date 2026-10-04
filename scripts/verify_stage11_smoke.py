"""Windows one-shot notification CLI acceptance; disposable PostgreSQL, no Slack sends.

Requires an already built bootJar, Python/pywinpty and Docker. Only RECOVER/RESUME
are authorized; RETRY is invoked solely with a wrong secret or mismatched ID.
"""
import argparse
import hashlib
import os
from pathlib import Path
import secrets
import subprocess
import uuid
from verify_stage10_smoke import ConsoleApp, until


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--docker", default="docker")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    jar = root / "build/libs/realtime-transfer-fds-0.0.1-SNAPSHOT.jar"
    assert jar.is_file(), "Build bootJar first"
    apps, containers = [], []

    def docker(*argv):
        result = subprocess.run([args.docker, *argv], capture_output=True, text=True, timeout=60)
        if result.returncode:
            raise RuntimeError("Disposable Docker command failed")
        return result.stdout.strip()

    try:
        run_id = "notification-stage11-" + uuid.uuid4().hex[:12]
        pg = docker("run", "-d", "--name", run_id, "--label", "fds.stage11.smoke=" + run_id,
                    "-p", "127.0.0.1::5432", "-e", "POSTGRES_PASSWORD=isolated-smoke-only",
                    "-e", "POSTGRES_DB=smoke", "postgres:16.4-alpine")
        containers.append(pg)
        port = int(docker("port", pg, "5432").rsplit(":", 1)[1])
        until(lambda: subprocess.run([args.docker, "exec", pg, "pg_isready", "-U", "postgres"],
                                    capture_output=True).returncode == 0)
        token = secrets.token_hex(32)
        env = os.environ.copy()
        for key in list(env):
            if key.startswith(("SPRING_", "APP_", "FDS_", "SLACK_", "NOTIFICATION_")) or key in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS"):
                env.pop(key)
        env["NOTIFICATION_MANUAL_TOKEN_SHA256"] = hashlib.sha256(token.encode()).hexdigest()
        # Synthetic, never sent to. This test does not run an authorized RETRY.
        env["SLACK_WEBHOOK_URL"] = "https://hooks.slack.com/services/TEST/TEST/NOTREAL"
        common = ["java", "-jar", str(jar), "--spring.profiles.active=stage11-smoke",
                  "--spring.main.web-application-type=none", "--spring.output.ansi.enabled=never",
                  f"--spring.datasource.url=jdbc:postgresql://127.0.0.1:{port}/smoke",
                  "--spring.datasource.username=postgres", "--spring.datasource.password=isolated-smoke-only",
                  "--app.kafka.consumer.transfer-command.enabled=false", "--app.fds.aggregation.enabled=false",
                  "--app.fds.recovery.enabled=false", "--app.fds.manual.enabled=false",
                  "--app.notification.enabled=true", "--app.notification.dispatch.enabled=false",
                  "--app.notification.manual.enabled=true", "--app.notification.manual.workers-stopped=true",
                  "--app.notification.manual.duplicate-risk-accepted=true",
                  "--app.notification.manual.alert-id=1", "--app.notification.manual.operator-id=smoke",
                  "--app.notification.manual.reason=DELIVERY_REVIEWED"]

        def sql(statement):
            return docker("exec", pg, "psql", "-U", "postgres", "-d", "smoke", "-At",
                          "-v", "ON_ERROR_STOP=1", "-c", statement)

        def command(action, secret, success, confirm=1, reviewed=True):
            app = ConsoleApp(common + [f"--app.notification.manual.action={action}",
                             f"--app.notification.manual.confirm-alert-id={confirm}",
                             f"--app.notification.manual.cooldown-reviewed={str(reviewed).lower()}"], env, root)
            apps.append(app)
            until(lambda: "Notification operator secret:" in app.output or not app.process.isalive())
            assert app.process.isalive(), "Command did not reach interactive authorization"
            app.process.write(secret + "\r\n")
            app.finished(success)
            assert token not in app.output and env["SLACK_WEBHOOK_URL"] not in app.output, "Sensitive output"

        command("RETRY", "wrong-" + token, False)
        assert sql("SELECT count(*) FROM audit_log") == "0"
        print("PASS wrong secret rejected by real console; no audit or delivery", flush=True)
        sql("INSERT INTO account(id,account_number,balance) VALUES (1,'source',100),(2,'target',100)")
        sql(f"INSERT INTO account_transfer(id,request_id,source_account_id,target_account_id,amount,status,fds_status) VALUES (1,'{uuid.uuid4()}',1,2,1,'COMPLETED','PENDING')")
        sql("""INSERT INTO fraud_alert(id,transfer_id,account_id,rule_code,risk_score,evidence,status,notification_status,
             notification_attempt_count,notification_started_at,notification_lease_until,notification_manual_used)
             VALUES(1,1,1,'HIGH_FREQUENCY',40,'{}','OPEN','PROCESSING',4,
             clock_timestamp()-interval '2 minutes',clock_timestamp()-interval '1 minute',true)""")
        command("RETRY", token, False, confirm=2)
        assert sql("SELECT notification_status FROM fraud_alert WHERE id=1") == "PROCESSING"
        print("PASS mismatched target refused without consuming or sending", flush=True)
        command("RECOVER", token, True)
        assert sql("SELECT notification_status||'|'||notification_manual_used||'|'||(notification_next_retry_at IS NULL) FROM fraud_alert WHERE id=1") == "FAILED|true|true"
        assert sql("SELECT stopped FROM notification_destination") == "t"
        assert sql("SELECT count(*) FROM audit_log WHERE event_type='NOTIFICATION_MANUAL_EXPIRED'") == "1"
        print("PASS new JVM recovers expired manual claim; no refund or automatic retry", flush=True)
        sql("UPDATE notification_destination SET next_allowed_at=clock_timestamp()+interval '10 minutes'")
        command("RESUME", token, False, reviewed=False)
        assert sql("SELECT stopped FROM notification_destination") == "t"
        command("RESUME", token, True)
        assert sql("SELECT (NOT stopped AND next_allowed_at>clock_timestamp()+interval '8 minutes') FROM notification_destination") == "t"
        print("PASS reviewed resume across JVMs preserves durable cooldown; no Slack request", flush=True)
    finally:
        for app in apps:
            app.kill()
        for cid in containers:
            docker("rm", "-f", cid)  # Only IDs created by this invocation; never existing containers.


if __name__ == "__main__":
    main()
