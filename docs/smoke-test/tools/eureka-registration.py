#!/usr/bin/env python3
"""Isolated #251 run: packaged Eureka, packaged gateway, disposable Redis and three loopback fixtures."""

import base64
from contextlib import ExitStack, suppress
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import secrets
import socket
import subprocess
import tempfile
from threading import Thread
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen


BACKEND = Path(__file__).resolve().parents[3] / "backend"
JAVA = str(Path(os.environ["JAVA_HOME"]) / "bin/java") if "JAVA_HOME" in os.environ else "java"


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def call(url, *, payload=None, credentials=None):
    headers = {"Accept": "application/json"}
    data = None
    if payload is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(payload).encode()
    if credentials is not None:
        headers["Authorization"] = "Basic " + base64.b64encode(credentials.encode()).decode()
    try:
        with urlopen(Request(url, data=data, headers=headers), timeout=3) as response:
            return response.status, response.read().decode()
    except HTTPError as error:
        with error:
            return error.code, error.read().decode()


def wait_for(description, ready, *processes):
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        if any(process.poll() is not None for process in processes):
            raise RuntimeError(f"Process exited while waiting for {description}")
        try:
            if ready():
                return
        except (OSError, URLError):
            pass
        time.sleep(0.3)
    raise RuntimeError(f"Timed out waiting for {description}")


def stop(process):
    if process.poll() is None:
        process.terminate()
        with suppress(subprocess.TimeoutExpired):
            process.wait(timeout=8)
        if process.poll() is None:
            process.kill()
            process.wait()


def start(stack, service, port, env, logs):
    jars = sorted((BACKEND / service / "target").glob(f"{service}-*.jar"))
    if len(jars) != 1:
        raise RuntimeError(f"Expected one packaged {service} JAR; see the #251 runbook")
    with (logs / f"{service}.log").open("w") as log:
        process = subprocess.Popen(
            [JAVA, "-jar", str(jars[0]), f"--server.port={port}", "--server.address=127.0.0.1"],
            env=os.environ | env, stdout=log, stderr=subprocess.STDOUT,
        )
    stack.callback(stop, process)
    return process


def stop_redis(name):
    subprocess.run(["docker", "rm", "-f", name], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=False)


class Probe(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != "/accounts/ping":
            self.send_error(404)
            return
        self.send_response(200)
        self.end_headers()
        self.wfile.write(self.server.marker.encode())

    def log_message(self, *_):
        pass


def fixture(stack, marker):
    service = stack.enter_context(ThreadingHTTPServer(("127.0.0.1", 0), Probe))
    service.marker = marker
    Thread(target=service.serve_forever, daemon=True).start()
    stack.callback(service.shutdown)
    return {
        "instance": {
            "instanceId": marker, "app": "ACCOUNT-SERVICE", "vipAddress": "account-service",
            "hostName": "127.0.0.1", "ipAddr": "127.0.0.1", "status": "UP",
            "port": {"$": service.server_port, "@enabled": "true"},
            "dataCenterInfo": {"@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo", "name": "MyOwn"},
        },
    }


def require(actual, expected, step):
    if actual != expected:
        raise RuntimeError(f"{step}: expected {expected}, got {actual}")


def main():
    logs = Path(tempfile.mkdtemp(prefix="roomscanner-eureka-smoke-"))
    print(f"Service logs: {logs}", flush=True)
    password = secrets.token_hex(16)
    redis = "roomscanner-eureka-" + secrets.token_hex(4)
    registry_port, gateway_port = free_port(), free_port()
    while gateway_port == registry_port:
        gateway_port = free_port()
    registry = f"http://127.0.0.1:{registry_port}"
    app = registry + "/eureka/apps/ACCOUNT-SERVICE"
    ping = f"http://127.0.0.1:{gateway_port}/accounts/ping"
    credentials = f"eureka:{password}"
    env = {"EUREKA_USER": "eureka", "EUREKA_PASSWORD": password, "EUREKA_HOST": "127.0.0.1",
           "EUREKA_PORT": str(registry_port), "SPRING_PROFILES_ACTIVE": "local"}

    with ExitStack() as stack:
        subprocess.run(["docker", "run", "--rm", "-d", "--name", redis, "-p", "127.0.0.1::6379",
                        "redis:7-alpine", "redis-server", "--requirepass", password],
                       check=True, stdout=subprocess.DEVNULL)
        stack.callback(stop_redis, redis)
        redis_port = subprocess.check_output(["docker", "port", redis, "6379/tcp"], text=True).strip().rsplit(":", 1)[1]
        discovery = start(stack, "discovery-server", registry_port, env, logs)
        wait_for("Eureka", lambda: call(registry + "/actuator/health")[0] == 200, discovery)
        gateway = start(stack, "api-gateway", gateway_port, env | {
            "CACHE_REDIS_HOST": "127.0.0.1", "CACHE_REDIS_PORT": redis_port, "CACHE_REDIS_GATEWAY_PASSWORD": password,
            "SPRING_DATA_REDIS_USERNAME": "default", "EUREKA_CLIENT_REGISTRY_FETCH_INTERVAL_SECONDS": "1",
            "GATEWAY_AUTH_ENABLED": "false",
        }, logs)
        wait_for("unroutable gateway baseline", lambda: call(ping)[0] == 503, gateway, discovery)

        # All three instances advertise the same service name. A wrongly registered instance could receive real traffic.
        for marker, auth in [("missing", None), ("incorrect", "eureka:known-bad-password")]:
            require(call(app, payload=fixture(stack, marker), credentials=auth)[0], 401, marker + " registration")
            require(call(app + "/" + marker, credentials=credentials)[0], 404, marker + " registry lookup")
            require(call(ping)[0], 503, marker + " gateway lookup")

        require(call(app, payload=fixture(stack, "accepted"), credentials=credentials)[0], 204, "valid registration")
        require(call(app + "/accepted", credentials=credentials)[0], 200, "valid registry lookup")
        wait_for("the accepted account route", lambda: call(ping) == (200, "accepted"), gateway, discovery)
        for _ in range(6):
            require(call(ping), (200, "accepted"), "gateway destination")
        print("PASS: missing and bad credentials never registered or received gateway traffic; valid registration routed.")


if __name__ == "__main__":
    main()
