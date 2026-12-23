#!/usr/bin/env python3
"""Verify local provider sessions through a gateway using a disposable, activated account."""

import argparse
from getpass import getpass
from http.client import HTTPConnection, HTTPException, HTTPSConnection
from http.cookies import CookieError, SimpleCookie
import json
import os
from urllib.parse import urlsplit


REFRESH_COOKIE = "__Secure-pp_refresh"
COOKIE_AGE_SECONDS = 7 * 24 * 60 * 60
MAX_RESPONSE_BYTES = 64 * 1024


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def endpoint(address, label):
    url = urlsplit(address)
    check(url.hostname and not (url.username or url.password or url.query or url.fragment)
          and url.path in ("", "/"), f"{label} must be an origin without a path or credentials")
    check(url.scheme == "https" or (url.scheme == "http" and url.hostname in ("localhost", "127.0.0.1", "::1")),
          f"{label} must use HTTPS unless it is on loopback")
    return url


class Probe:
    def __init__(self, gateway, origin):
        self.gateway = endpoint(gateway, "Gateway")
        frontend = endpoint(origin, "Frontend")
        self.origin = f"{frontend.scheme}://{frontend.netloc}"

    def call(self, method, path, status, step, *, payload=None, token=None, cookie=None):
        headers = {"Accept": "application/json", "Origin": self.origin}
        if payload is not None:
            headers["Content-Type"] = "application/json"
        if token is not None:
            headers["Authorization"] = "Bearer " + token
        if cookie is not None:
            headers["Cookie"] = f"{REFRESH_COOKIE}={cookie}"
        connect = HTTPSConnection if self.gateway.scheme == "https" else HTTPConnection
        connection = connect(self.gateway.hostname, self.gateway.port, timeout=15)
        try:
            connection.request(method, path, json.dumps(payload) if payload is not None else None, headers)
            response = connection.getresponse()
            check(response.status == status, f"{step}: expected HTTP {status}, got {response.status}")
            body = response.read(MAX_RESPONSE_BYTES + 1)
            check(len(body) <= MAX_RESPONSE_BYTES, f"{step}: response exceeds the smoke test limit")
            return response.headers, body
        finally:
            connection.close()

    def grant(self, path, step, **request):
        headers, body = self.call("POST", path, 200, step, **request)
        token = json.loads(body).get("accessToken")
        check(isinstance(token, str) and bool(token), f"{step}: access token missing")
        return token, self.read_cookie(headers, step, COOKIE_AGE_SECONDS)

    def protected_identity(self, token):
        _, body = self.call("GET", "/accounts/ping", 200, "protected account route", token=token)
        provider_id = json.loads(body).get("providerId")
        check(isinstance(provider_id, str) and bool(provider_id), "protected route did not receive a provider ID")
        return provider_id

    def logout(self, token, cookie):
        headers, _ = self.call("POST", "/auth/logout", 204, "logout", cookie=cookie)
        check(not self.read_cookie(headers, "logout", 0), "logout did not clear the refresh cookie value")
        self.call("GET", "/accounts/ping", 401, "logged-out access token", token=token)
        self.call("POST", "/auth/refresh", 401, "logged-out refresh cookie", cookie=cookie)

    @staticmethod
    def read_cookie(headers, step, max_age):
        check("no-store" in headers.get("Cache-Control", "").lower(), f"{step}: missing Cache-Control: no-store")
        parsed = SimpleCookie()
        for value in headers.get_all("Set-Cookie", []):
            parsed.load(value)
        refresh = parsed.get(REFRESH_COOKIE)
        check(refresh is not None, f"{step}: refresh cookie missing")
        check(refresh["secure"] and refresh["httponly"] and not refresh["domain"]
              and refresh["samesite"].lower() == "lax" and refresh["path"] == "/auth"
              and refresh["max-age"] == str(max_age), f"{step}: unexpected refresh cookie attributes")
        check(bool(refresh.value) == (max_age > 0), f"{step}: unexpected refresh cookie value")
        return refresh.value


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gateway", required=True, help="gateway origin")
    parser.add_argument("--origin", required=True, help="allowed frontend origin")
    parser.add_argument("--email", required=True, help="disposable provider's email")
    parser.add_argument("--phone", required=True, help="same provider's international phone number")
    args = parser.parse_args()

    try:
        probe = Probe(args.gateway, args.origin)
        password = os.environ.get("PP_SMOKE_PASSWORD") or getpass("Disposable provider password: ")
        probe.call("GET", "/accounts/ping", 401, "anonymous protected route")
        first_token, first_cookie = probe.grant("/auth/login", "email login",
                                               payload={"identifier": args.email, "password": password})
        provider = probe.protected_identity(first_token)
        second_token, second_cookie = probe.grant("/auth/refresh", "refresh", cookie=first_cookie)
        check(first_token != second_token and first_cookie != second_cookie, "refresh did not rotate both credentials")
        check(probe.protected_identity(second_token) == provider, "refresh changed the provider identity")
        probe.call("GET", "/accounts/ping", 401, "rotated access token", token=first_token)
        probe.call("POST", "/auth/refresh", 401, "rotated refresh cookie", cookie=first_cookie)
        probe.logout(second_token, second_cookie)

        phone_token, phone_cookie = probe.grant("/auth/login", "phone login",
                                               payload={"identifier": args.phone, "password": password})
        check(probe.protected_identity(phone_token) == provider, "email and phone authenticated different providers")
        probe.logout(phone_token, phone_cookie)
        print("PASS: email and phone reached the same protected identity; refresh and logout invalidated old credentials.")
    except RuntimeError as failed:
        parser.exit(1, f"FAIL: {failed}\n")
    except (OSError, HTTPException, ValueError, CookieError, AttributeError) as failed:
        # Never print a response body, header, or credential, even if parsing failed.
        parser.exit(1, f"FAIL: session probe did not complete ({type(failed).__name__}).\n")


if __name__ == "__main__":
    main()
