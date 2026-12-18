"""Windows acceptance smoke: real console/JVM and a loopback-only PostgreSQL fault proxy.

Requires Python + pywinpty, Java 21, Docker, and a current bootJar. Uses disposable
containers only. No Compose database, Kafka consumer, or application source changes.
Run: python scripts/verify_stage10_smoke.py --docker <docker.exe>
"""
import argparse
import hashlib
import os
from pathlib import Path
import secrets
import socket
import struct
import subprocess
import threading
import time
import uuid

from winpty import PtyProcess


def until(predicate, seconds=60):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if predicate():
            return
        time.sleep(0.1)
    raise AssertionError("Timed out waiting for acceptance condition")


def receive(sock, count):
    data = bytearray()
    while len(data) < count:
        chunk = sock.recv(count - len(data))
        if not chunk:
            raise EOFError()
        data.extend(chunk)
    return bytes(data)


class CommitProxy:
    """Consume COMMIT CommandComplete but withhold it from this JDBC connection.

    Only arm a connection after the manual-start INSERT. SSL/GSS are disabled
    exclusively on the test JDBC URL so protocol frames can be inspected.
    """
    def __init__(self, target_port):
        self.target_port = target_port
        self.listener = socket.socket()
        self.listener.bind(("127.0.0.1", 0))
        self.listener.listen()
        self.port = self.listener.getsockname()[1]
        self.mode = None
        self.hit = threading.Event()
        self.release = threading.Event()
        self.connections = []
        threading.Thread(target=self.accept, daemon=True).start()

    def arm(self, mode):
        self.mode = mode
        self.hit.clear()
        self.release.clear()

    def accept(self):
        try:
            while True:
                client, _ = self.listener.accept()
                server = socket.create_connection(("127.0.0.1", self.target_port))
                self.connections.extend([client, server])
                targeted = threading.Event()
                threading.Thread(target=self.up, args=(client, server, targeted), daemon=True).start()
                threading.Thread(target=self.down, args=(server, client, targeted), daemon=True).start()
        except OSError:
            pass

    @staticmethod
    def close_pair(a, b):
        for sock in (a, b):
            try:
                sock.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
            sock.close()

    def up(self, client, server, targeted):
        try:
            header = receive(client, 4)
            server.sendall(header + receive(client, struct.unpack("!I", header)[0] - 4))
            while True:
                header = receive(client, 5)
                body = receive(client, struct.unpack("!I", header[1:])[0] - 4)
                if header[:1] in (b"P", b"Q") and b"insert into fds_manual_recovery" in body.lower():
                    targeted.set()
                server.sendall(header + body)
        except (OSError, EOFError):
            self.close_pair(client, server)

    def down(self, server, client, targeted):
        try:
            while True:
                header = receive(server, 5)
                body = receive(server, struct.unpack("!I", header[1:])[0] - 4)
                if header[:1] == b"C" and body == b"COMMIT\0" and targeted.is_set():
                    targeted.clear()
                    mode, self.mode = self.mode, None
                    if mode:
                        self.hit.set()  # PostgreSQL confirmed commit; client has not received it.
                        if mode == "hold":
                            self.release.wait(60)
                        return
                client.sendall(header + body)
        except (OSError, EOFError):
            pass
        finally:
            self.close_pair(client, server)

    def close(self):
        self.release.set()
        self.listener.close()
        for sock in self.connections:
            try:
                sock.close()
            except OSError:
                pass


class ConsoleApp:
    def __init__(self, argv, env, cwd):
        self.output = ""
        self.process = PtyProcess.spawn(argv, env=env, cwd=str(cwd), dimensions=(40, 160))
        self.reader = threading.Thread(target=self.read, daemon=True)
        self.reader.start()

    def read(self):
        try:
            while True:
                self.output += self.process.read(4096)
        except (EOFError, OSError):
            pass

    def password(self, value):
        until(lambda: "Manual recovery secret:" in self.output or not self.process.isalive())
        assert self.process.isalive(), self.output[-2500:]
        self.process.write(value + "\r\n")

    def finished(self, success):
        until(lambda: not self.process.isalive())
        code = self.process.wait()
        self.reader.join(timeout=2)
        assert (code == 0) == success, f"exit={code}\n{self.output[-2500:]}"

    def kill(self):
        if self.process.isalive():
            self.process.terminate(force=True)
        until(lambda: not self.process.isalive(), 10)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--docker", default="docker")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    jar = root / "build/libs/realtime-transfer-fds-0.0.1-SNAPSHOT.jar"
    assert jar.is_file(), "Build bootJar first"
    run_id = "fds-stage10-" + uuid.uuid4().hex[:12]
    containers, apps, proxy = [], [], None

    def docker(*argv):
        result = subprocess.run([args.docker, *argv], capture_output=True, text=True, timeout=60)
        if result.returncode:
            raise RuntimeError(result.stderr)
        return result.stdout.strip()

    def container(suffix, image, port, *extra):
        name = run_id + suffix
        cid = docker("run", "-d", "--label", "fds.stage10.smoke=" + run_id,
                     "--name", name, "-p", f"127.0.0.1::{port}", *extra, image)
        containers.append(cid)
        mapped = int(docker("port", cid, str(port)).rsplit(":", 1)[1])
        return cid, mapped

    try:
        pg, pg_port = container("-pg", "postgres:16.4-alpine", 5432,
                                "-e", "POSTGRES_PASSWORD=isolated-smoke-only", "-e", "POSTGRES_DB=smoke")
        redis, redis_port = container("-redis", "redis:7.4.2-alpine", 6379)
        until(lambda: subprocess.run([args.docker, "exec", pg, "pg_isready", "-U", "postgres"],
                                      capture_output=True).returncode == 0)
        proxy = CommitProxy(pg_port)
        token = secrets.token_hex(32)
        env = os.environ.copy()
        # Avoid inherited application/Java settings affecting this disposable run.
        for key in list(env):
            if key.startswith(("SPRING_", "APP_", "FDS_")) or key in ("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS"):
                env.pop(key)
        env["FDS_MANUAL_TOKEN_SHA256"] = hashlib.sha256(token.encode()).hexdigest()
        common = ["java", "-jar", str(jar), "--spring.profiles.active=stage10-smoke",
                  "--spring.main.web-application-type=none",
                  f"--spring.datasource.url=jdbc:postgresql://127.0.0.1:{proxy.port}/smoke?sslmode=disable&gssEncMode=disable&socketTimeout=15",
                  "--spring.datasource.username=postgres", "--spring.datasource.password=isolated-smoke-only",
                  f"--spring.data.redis.url=redis://127.0.0.1:{redis_port}",
                  "--app.kafka.consumer.transfer-command.enabled=false",
                  "--app.fds.aggregation.enabled=true", "--app.fds.recovery.lease-duration=5s",
                  "--app.fds.rules.amount-threshold=5.00", "--spring.output.ansi.enabled=never"]

        def sql(statement):
            return docker("exec", pg, "psql", "-U", "postgres", "-d", "smoke", "-At", "-v", "ON_ERROR_STOP=1", "-c", statement)

        def launch(transfer=None):
            argv = common + (["--app.fds.manual.enabled=true", "--app.fds.recovery.enabled=false",
                              f"--app.fds.manual.transfer-id={transfer}", f"--app.fds.manual.confirm-transfer-id={transfer}",
                              "--app.fds.manual.operator-id=smoke", "--app.fds.manual.reason=DATABASE_RESTORED"]
                             if transfer else ["--app.fds.manual.enabled=false", "--app.fds.recovery.enabled=true",
                                               "--app.fds.recovery.scan-interval=500ms", "--app.fds.recovery.pending-grace=1s"])
            app = ConsoleApp(argv, env, root)
            apps.append(app)
            return app

        def seed(ident, pending=False):
            state = "'PENDING',0,NULL,NULL,NULL" if pending else "'FAILED',3,'FDS_DB_TRANSIENT',clock_timestamp()-interval '10 seconds',clock_timestamp()-interval '5 seconds'"
            sql(f"INSERT INTO account_transfer (id,request_id,source_account_id,target_account_id,amount,status,completed_at,fds_status,fds_attempt_count,fds_failure_reason,fds_started_at,fds_lease_until) VALUES ({ident},'{uuid.uuid4()}',1,2,10,'COMPLETED',clock_timestamp()-interval '2 seconds',{state})")

        def state(ident):
            return sql(f"SELECT fds_status||'|'||fds_attempt_count||'|'||fds_manual_used||'|'||coalesce(fds_failure_reason,'') FROM account_transfer WHERE id={ident}")

        wrong = launch(1)  # Boot and apply migrations, but never authorize this attempt.
        wrong.password("wrong-" + token)
        wrong.finished(False)
        assert "SecurityException" in wrong.output and token not in wrong.output
        assert sql("SELECT count(*) FROM fds_manual_recovery") == "0"
        sql("INSERT INTO account(id,account_number,balance) VALUES (1,'smoke-source',90),(2,'smoke-target',10)")
        seed(1)
        print("PASS wrong secret rejected; hidden input; nonzero exit; no manual audit", flush=True)

        good = launch(1)
        good.password(token)
        good.finished(True)
        assert token not in good.output and "executed=true" in good.output
        # Redis is empty, but transfer 1 is the only completed transfer of account 1, so the DB check completes it.
        assert state(1) == "COMPLETED|4|true|", state(1)
        assert sql("SELECT count(*) FROM fraud_alert WHERE transfer_id=1") == "1"
        again = launch(1)
        again.password(token)
        again.finished(True)
        assert "executed=false" in again.output and token not in again.output
        assert state(1) == "COMPLETED|4|true|"
        assert sql("SELECT count(*) FROM fraud_alert WHERE transfer_id=1") == "1"
        print("PASS authorized console exits; fresh JVM cannot reuse manual attempt or duplicate alert", flush=True)

        seed(2)
        proxy.arm("hold")
        killed = launch(2)
        killed.password(token)
        assert proxy.hit.wait(30), "Manual COMMIT was not observed"
        assert state(2) == "PROCESSING|4|true|"
        killed.kill()  # Actual JVM termination after confirmed DB commit, before response delivery.
        proxy.release.set()
        seed(3, pending=True)
        recovered = launch()
        until(lambda: state(2) == "FAILED|4|true|FDS_LEASE_EXPIRED")
        # Transfer 2 completed in the window but its killed attempt never reached Redis, so 3 stays WARMING_UP.
        until(lambda: state(3) == "FAILED|1|false|FDS_INSUFFICIENT_HISTORY")
        assert sql("SELECT outcome||'|'||failure_code FROM fds_manual_recovery WHERE transfer_id=2") == "FAILED|FDS_LEASE_EXPIRED"
        recovered.kill()
        print("PASS killed JVM -> new JVM timer closes manual lease without retry and recovers PENDING", flush=True)

        seed(4)
        proxy.arm("drop")
        lost = launch(4)
        lost.password(token)
        assert proxy.hit.wait(30), "Manual COMMIT response loss was not injected"
        lost.finished(False)
        assert token not in lost.output
        assert state(4) == "PROCESSING|4|true|", state(4)
        resumed = launch()
        until(lambda: state(4) == "FAILED|4|true|FDS_LEASE_EXPIRED")
        resumed.kill()
        assert sql("SELECT count(*) FROM fds_manual_recovery") == "3"
        assert sql("SELECT count(*) FROM fraud_alert WHERE transfer_id IN (2,4)") == "0"
        assert sql("SELECT string_agg(balance::text,',' ORDER BY id) FROM account") == "90.00,10.00"
        print("PASS real TCP COMMIT response loss -> uncertain PROCESSING preserved -> restart closes audit; balances unchanged", flush=True)
        print("STAGE10_SMOKE_SUCCESS (4 acceptance groups)", flush=True)
    finally:
        for app in apps:
            app.kill()
        if proxy:
            proxy.close()
        for cid in reversed(containers):
            # IDs came only from this run; verify ownership before removing disposable volumes.
            label = docker("inspect", "--format", '{{index .Config.Labels "fds.stage10.smoke"}}', cid)
            if label != run_id:
                raise RuntimeError("Refusing cleanup of unowned container")
            docker("rm", "-f", "-v", cid)
        print("Disposable smoke containers cleaned; existing containers untouched", flush=True)


if __name__ == "__main__":
    main()
