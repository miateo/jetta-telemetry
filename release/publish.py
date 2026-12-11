"""Publish a verified pair atomically to the dedicated distribution branch."""
import base64
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

REPO = "repos/miateo/jetta-telemetry"
BRANCH = "stable-updates"


def api(path, data=None):
    args = ["gh", "api", f"{REPO}/{path}"]
    if data is not None:
        args += ["--method", "POST", "--input", "-"]
    return json.loads(subprocess.check_output(args, input=None if data is None else json.dumps(data).encode()))


def main(first):
    if not re.fullmatch(r"[1-9][0-9]{0,8}", first):
        raise ValueError("Invalid version")
    n = int(first)
    directory = Path("signed")
    manifest = json.loads((directory / "manifest.json").read_bytes())
    files = [f"jetta-{n}.apk", f"jetta-{n+1}.apk", "manifest.json"]
    latest = (directory / files[1]).read_bytes()
    if manifest != dict(package="dev.jetta.telemetry", versionCode=n+1, file=files[1], sha256=hashlib.sha256(latest).hexdigest()):
        raise ValueError("Signed artifact manifest mismatch")

    refs = api(f"git/matching-refs/heads/{BRANCH}")
    ref = next((r for r in refs if r["ref"] == f"refs/heads/{BRANCH}"), None)
    tree = {}
    parents = []
    if ref:
        head = ref["object"]["sha"]
        old = api(f"contents/distribution/manifest.json?ref={head}")
        if n <= json.loads(base64.b64decode(old["content"]))["versionCode"]:
            raise ValueError("Both release versions must be new")
        tree["base_tree"] = api(f"git/commits/{head}")["tree"]["sha"]
        parents.append(head)
    entries = []
    for name in files:
        body = base64.b64encode((directory / name).read_bytes()).decode()
        blob = api("git/blobs", {"encoding": "base64", "content": body})
        entries.append(dict(path=f"distribution/{name}", mode="100644", type="blob", sha=blob["sha"]))
    tree["tree"] = entries
    new_tree = api("git/trees", tree)["sha"]
    commit = api("git/commits", dict(tree=new_tree, parents=parents, message=f"Publish Jetta builds {n} and {n+1}"))["sha"]
    if ref:
        subprocess.run(["gh","api","--method","PATCH",f"{REPO}/git/refs/heads/{BRANCH}","--input","-"],
                       input=json.dumps(dict(sha=commit,force=False)).encode(),stdout=subprocess.DEVNULL,check=True)
    else:
        api("git/refs",dict(ref=f"refs/heads/{BRANCH}",sha=commit))
    print(f"Published {BRANCH} at {commit}")


if __name__ == "__main__":
    main(sys.argv[1])
