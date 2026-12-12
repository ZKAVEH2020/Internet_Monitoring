# -*- coding: utf-8 -*-
# آپلود پوشه پروژه به GitHub با حفظ کامل مسیر پوشه‌ها - فقط پایتون، بدون نصب چیز اضافه
import os, base64, json, getpass, hashlib
import urllib.request, urllib.parse, urllib.error

SKIP_DIRS = {".git", "build", ".gradle", ".idea"}
SKIP_FILES = {"local.properties"}
SKIP_EXT = (".jks", ".keystore")

folder = input("مسیر پوشه‌ای که app داخلش است: ").strip().strip('"')
repo_url = input("آدرس مخزن (https://github.com/USER/REPO): ").strip()
token = getpass.getpass("توکن GitHub (دیده نمی‌شود): ").strip()

p = repo_url.replace("https://github.com/", "").replace(".git", "").strip("/").split("/")
api = f"https://api.github.com/repos/{p[0]}/{p[1]}/contents/"
headers = {
    "Authorization": "Bearer " + token,
    "Accept": "application/vnd.github+json",
    "X-GitHub-Api-Version": "2022-11-28",
    "User-Agent": "netguard-uploader",
}


def call(method, path, data=None):
    body = json.dumps(data).encode() if data else None
    req = urllib.request.Request(api + urllib.parse.quote(path), data=body,
                                 method=method, headers=headers)
    with urllib.request.urlopen(req, timeout=90) as r:
        return json.loads(r.read().decode())


# جمع کردن فایل‌ها؛ فایل‌های .github آخر از همه می‌روند تا ساخت APK فقط یک بار شروع شود
items = []
for root, dirs, files in os.walk(folder):
    dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
    for name in files:
        if name in SKIP_FILES or name.endswith(SKIP_EXT):
            continue
        full = os.path.join(root, name)
        rel = os.path.relpath(full, folder).replace("\\", "/")
        items.append((rel.startswith(".github/"), rel, full))
items.sort()

ok = same = fail = 0
for _, rel, full in items:
    raw = open(full, "rb").read()
    blob_sha = hashlib.sha1(b"blob %d\0" % len(raw) + raw).hexdigest()
    data = {"message": "upload " + rel, "content": base64.b64encode(raw).decode()}
    try:
        try:
            remote_sha = call("GET", rel)["sha"]
            if remote_sha == blob_sha:
                same += 1
                print("SAME", rel)
                continue
            data["sha"] = remote_sha
        except urllib.error.HTTPError as e:
            if e.code != 404:
                raise
        call("PUT", rel, data)
        ok += 1
        print("OK  ", rel)
    except urllib.error.HTTPError as e:
        fail += 1
        print("ERR ", rel, e.code, e.read().decode(errors="ignore")[:150])

print(f"\nارسال شد: {ok}   بدون تغییر: {same}   خطا: {fail}")
