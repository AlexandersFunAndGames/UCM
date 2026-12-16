import gzip
import json
import os
import re
import urllib.request

LOGS_API = "https://api-logs.tysontheember.dev"
NEED_INFO = "Status/Need More Info"
MARKER = "<!-- issue-logs -->"

OWN = re.compile(r"https?://(?:api-)?logs\.tysontheember\.dev/(?:1/raw/)?([A-Za-z0-9]+)")
MCLOGS = re.compile(r"https?://(?:www\.)?(?:mclo\.gs|api\.mclo\.gs/1/raw|gnomebot\.dev/paste/mclogs)/([A-Za-z0-9]+)")
ATTACHMENT = re.compile(r"\[([^\]]*)\]\(((?:https?://[^\s/)]+)?(?:/[^\s/)]+/[^\s/)]+)?/attachments/([0-9a-f-]{36}))\)")

NO_LOG = (
    "This issue needs your full `latest.log`. Edit the issue and add a link from "
    "[logs.tysontheember.dev](https://logs.tysontheember.dev/), [mclo.gs](https://mclo.gs/) "
    "or gnomebot, or drag the file in. Log text pasted into the issue "
    "and links to other sites are not accepted. The file is `logs/latest.log` in your instance folder."
)
CRASH = (
    "{} is a crash report, not `latest.log`. A crash report alone is not enough. "
    "`latest.log` already contains the crash report plus everything that led up to it, so please "
    "edit the issue and add that instead. It is `logs/latest.log` in your instance folder."
)
UNREADABLE = (
    "Could not read {} as a log. Check that the link opens, or edit the issue and add your `latest.log` again."
)
UPLOADED = "Uploaded {} to {}"


def log_section(body):
    m = re.search(r"^### latest\.log[ \t]*$(.*?)(?=^### |\Z)", body, re.M | re.S)
    return m.group(1) if m else None


def find_logs(text, server, attachments):
    logs = {}
    for m in OWN.finditer(text):
        logs.setdefault(m.group(0), (f"{LOGS_API}/1/raw/{m.group(1)}", True))
    for m in MCLOGS.finditer(text):
        logs.setdefault(m.group(0), (f"https://api.mclo.gs/1/raw/{m.group(1)}", False))
    if attachments:
        for m in ATTACHMENT.finditer(text):
            logs.setdefault(m.group(0), (f"{server}/attachments/{m.group(3)}", False))
    return logs


def is_crash_report(text):
    return "---- Minecraft Crash Report ----" in text[:500]


def review(body, history, server, fetch, upload):
    section = log_section(body)
    form = section is not None
    logs = find_logs(section if form else body, server, form)
    lines = []
    crashes = []
    found = False
    for source, (raw_url, own) in logs.items():
        if f"Uploaded {source} " in history:
            found = True
            continue
        if f"{source} is a crash report" in history or f"Could not read {source} " in history:
            continue
        if own and not form:
            continue
        try:
            text = fetch(raw_url)
        except OSError:
            text = None
        if text is None or "\x00" in text:
            lines.append(UNREADABLE.format(source))
        elif form and is_crash_report(text):
            crashes.append(source)
        elif own:
            found = True
        else:
            lines.append(UPLOADED.format(source, upload(text)))
            found = True
    flag = form and not found
    if flag:
        if not logs and NO_LOG not in history:
            lines.append(NO_LOG)
        lines += [CRASH.format(source) for source in crashes]
    return lines, flag


def request(url, token=None, data=None, method=None):
    # custom user agent because cloudflare blocks the default python one
    req = urllib.request.Request(url, data=data, method=method, headers={"User-Agent": "issue-logs"})
    if token:
        req.add_header("Authorization", f"token {token}")
    if data is not None:
        req.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(req, timeout=60) as res:
        return res.read()


def main():
    server = os.environ["GITHUB_SERVER_URL"].rstrip("/")
    token = os.environ["GITHUB_TOKEN"]
    with open(os.environ["GITHUB_EVENT_PATH"]) as f:
        issue = json.load(f)["issue"]
    api = f"{server}/api/v1/repos/{os.environ['GITHUB_REPOSITORY']}/issues/{issue['number']}"

    def call(url, payload=None, method=None):
        data = None if payload is None else json.dumps(payload).encode()
        return json.loads(request(url, token, data, method) or "null")

    def fetch(url):
        raw = request(url, token if url.startswith(server) else None)
        if raw[:2] == b"\x1f\x8b":
            raw = gzip.decompress(raw)
        return raw.decode("utf-8", errors="replace")

    def upload(text):
        res = json.loads(request(f"{LOGS_API}/1/log", data=json.dumps({"content": text}).encode()))
        return res["url"]

    comments = call(f"{api}/comments")
    history = "\n".join(c["body"] for c in comments if c["body"].startswith(MARKER))
    lines, flag = review(issue.get("body") or "", history, server, fetch, upload)
    if flag:
        call(f"{api}/labels", {"labels": [NEED_INFO]}, "POST")
    if lines:
        call(f"{api}/comments", {"body": MARKER + "\n" + "\n\n".join(lines)}, "POST")


if __name__ == "__main__":
    main()
