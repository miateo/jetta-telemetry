"""Run on the owner's trusted computer. Never print key material or passwords."""
import base64
import hashlib
import json
import os
from pathlib import Path
import secrets
import subprocess
import sys
import tempfile

REPO = "miateo/jetta-telemetry"
ENV = "android-release"
API = f"repos/{REPO}/environments/{ENV}"
KEY = "JETTA_KEYSTORE_B64"
PASSWORD = "JETTA_KEY_PASSWORD"
PIN = "JETTA_CERT_SHA256"


def gh(*args, payload=None):
    command = ["gh", *args]
    return subprocess.check_output(command, input=payload)


def get(path):
    return json.loads(gh("api", path))


def setup():
    if gh("api", "user", "--jq", ".login").strip() != b"miateo":
        raise SystemExit("Sign in as miateo with gh on your trusted computer.")
    # Require an owner-reviewed, branch-restricted environment before providing any key.
    response = subprocess.run(["gh","api",API],capture_output=True)
    if response.returncode == 0:
        environment = json.loads(response.stdout)
    elif b"HTTP 404" in response.stderr:
        uid = int(gh("api","user","--jq",".id"))
        settings = {"reviewers":[{"type":"User","id":uid}],"prevent_self_review":False,
                    "can_admins_bypass":False,
                    "deployment_branch_policy":{"protected_branches":False,"custom_branch_policies":True}}
        gh("api","--method","PUT",API,"--input","-",payload=json.dumps(settings).encode())
        gh("api","--method","POST",API+"/deployment-branch-policies","--input","-",
           payload=b'{"name":"release-signing","type":"branch"}')
        environment = get(API)
    else:
        raise SystemExit("Cannot verify environment access. Check gh authentication and repository permissions.")
    rules = environment["protection_rules"]
    owner_review = any(rule["type"] == "required_reviewers" and
                       not rule.get("prevent_self_review", False) and len(rule["reviewers"]) == 1 and
                       rule["reviewers"][0]["type"] == "User" and rule["reviewers"][0]["reviewer"]["login"] == "miateo"
                       for rule in rules)
    policies = get(f"{API}/deployment-branch-policies?per_page=100")
    if (not owner_review or not (environment.get("deployment_branch_policy") or {}).get("custom_branch_policies")
            or policies["total_count"] != 1 or policies["branch_policies"][0]["name"] != "release-signing"
            or policies["branch_policies"][0].get("type") != "branch"):
        raise SystemExit("Restrict android-release to the release-signing branch only and require reviewer miateo.")
    names = {x["name"] for x in json.loads(gh("secret","list","-R",REPO,"--env",ENV,"--json","name"))}
    vars_ = {x["name"] for x in json.loads(gh("variable","list","-R",REPO,"--env",ENV,"--json","name"))}
    if {KEY, PASSWORD} & names or PIN in vars_:
        raise SystemExit("Signing state already exists. Stop to avoid replacing a release identity.")
    os.umask(0o077)
    with_saved = Path(tempfile.mkdtemp(prefix="jetta-signing-",dir=Path.home()))
    print(f"Private temporary recovery directory: {with_saved}", flush=True)
    password = secrets.token_urlsafe(48)
    ks = with_saved / "release.p12"
    (with_saved / "pending-password").write_text(password)
    env = {**os.environ, "JETTA_TEMP_PASSWORD":password}
    subprocess.run(["keytool","-genkeypair","-keystore",str(ks),"-storetype","PKCS12",
                    "-storepass:env","JETTA_TEMP_PASSWORD","-alias","jetta","-keyalg","RSA",
                    "-keysize","3072","-validity","10000","-dname","CN=Jetta Telemetry Release"],env=env,check=True)
    cert = with_saved / "public.der"
    subprocess.run(["keytool","-exportcert","-keystore",str(ks),"-storepass:env","JETTA_TEMP_PASSWORD",
                    "-alias","jetta","-file",str(cert)],env=env,check=True)
    fingerprint = hashlib.sha256(cert.read_bytes()).hexdigest()
    gh("secret","set",KEY,"-R",REPO,"--env",ENV,payload=base64.b64encode(ks.read_bytes()))
    gh("secret","set",PASSWORD,"-R",REPO,"--env",ENV,payload=password.encode())
    gh("variable","set",PIN,"-R",REPO,"--env",ENV,"--body",fingerprint)
    print("Public certificate SHA-256:",fingerprint)
    print("Wait for a successful signing run and verify both published APKs against public.der before deleting the temporary directory.")


if __name__ == "__main__":
    setup()
