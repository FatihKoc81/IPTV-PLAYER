#!/usr/bin/env python3
"""Yereldeki git dosyalarını GitLab'daki main dalına tek commit olarak eşitler (API ile).

Kullanım: python3 tools/sync-gitlab.py "commit mesajı"
"""
import base64, json, os, subprocess, sys, urllib.request

PID = 89623403
API = f"https://gitlab.com/api/v4/projects/{PID}"
TOKEN = os.environ.get("GITLAB_TOKEN")


def call(path, data=None, method=None):
    req = urllib.request.Request(API + path, data=json.dumps(data).encode() if data else None, method=method)
    req.add_header("Content-Type", "application/json")
    if TOKEN:
        req.add_header("PRIVATE-TOKEN", TOKEN)
    with urllib.request.urlopen(req) as r:
        return json.loads(r.read()), r.headers


def remote_tree():
    out, page = {}, 1
    while True:
        items, h = call(f"/repository/tree?ref=main&recursive=true&per_page=100&page={page}")
        out.update({i["path"]: i["id"] for i in items if i["type"] == "blob"})
        if not h.get("X-Next-Page"):
            return out
        page = int(h["X-Next-Page"])


def main():
    msg = sys.argv[1] if len(sys.argv) > 1 else "Güncelleme"
    os.chdir(os.path.join(os.path.dirname(__file__), ".."))
    local = subprocess.run(["git", "ls-files"], capture_output=True, text=True, check=True).stdout.split()
    remote = remote_tree()
    actions = []
    for f in local:
        sha = subprocess.run(["git", "hash-object", f], capture_output=True, text=True, check=True).stdout.strip()
        if remote.get(f) == sha:
            continue
        actions.append({"action": "update" if f in remote else "create", "file_path": f,
                        "content": base64.b64encode(open(f, "rb").read()).decode(), "encoding": "base64"})
    actions += [{"action": "delete", "file_path": f} for f in remote if f not in local]
    if not actions:
        print("Değişiklik yok.")
        return
    res, _ = call("/repository/commits", {"branch": "main", "commit_message": msg, "actions": actions})
    print(f"{len(actions)} dosya gönderildi: {res['web_url']}")


if __name__ == "__main__":
    main()
