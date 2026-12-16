import argparse
import base64
import hashlib
import hmac
import json
import os
import re
import shutil
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass
from pathlib import Path

MODRINTH_API = "https://api.modrinth.com/v2"
PUBLIC_URL = "https://git.tysontheember.dev"
MAVEN_URL = "https://maven.tysontheember.dev"
BOT_URL = "http://discord-bot:8080"
USER_AGENT = "TysonTheEmber/release-ci"

LOADERS = {"forge": "Forge", "fabric": "Fabric", "neoforge": "NeoForge", "quilt": "Quilt"}
LOADER_ORDER = list(LOADERS)
DEFAULT_GAME_VERSIONS = {"26.1": ["26.1", "26.1.1", "26.1.2"]}

OUT = Path("release")


class ReleaseError(Exception):
    pass


@dataclass
class Target:
    loader: str
    mc: str
    path: Path

    @property
    def id(self):
        return f"{self.loader}-{self.mc}"

    @property
    def display(self):
        return f"{LOADERS[self.loader]} {self.mc}"


def read_properties(path):
    props = {}
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith(("#", "!")) or "=" not in line:
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()
    return props


def enabled(config, key):
    return config.get(key, "").lower() == "true"


def release_version(tag):
    if not re.fullmatch(r"v\d[\w.+-]*", tag or ""):
        raise ReleaseError(f"tag {tag!r} is not a release tag like v1.2.0")
    return tag[1:]


def version_type(version):
    v = version.lower()
    if "-alpha" in v:
        return "alpha"
    if "-beta" in v or "-rc" in v or "-pre" in v:
        return "beta"
    return "release"


def declared_version(gradle):
    return gradle.get("mod_version") or gradle.get("version")


def check_mod_version(gradle, version):
    declared = declared_version(gradle)
    if declared and declared != version:
        raise ReleaseError(f"tag says {version} but gradle.properties has version {declared}, bump it first")


def resolve_version(ref, gradle, dry):
    if dry and not ref.startswith("v"):
        if not declared_version(gradle):
            raise ReleaseError(f"{ref} is not a tag and gradle.properties has no mod_version to dry run with")
        return declared_version(gradle)
    version = release_version(ref)
    check_mod_version(gradle, version)
    return version


def mc_key(mc):
    return [int(p) if p.isdigit() else p for p in re.split(r"[.-]", mc)]


def find_targets(root, mod_id, version, single_target=None):
    if single_target:
        loader, _, mc = single_target.partition("-")
        if loader not in LOADERS or not mc:
            raise ReleaseError(f"target={single_target} should look like neoforge-1.21.1")
        pattern = re.compile(rf"{re.escape(mod_id)}-{re.escape(version)}\.jar")
    else:
        pattern = re.compile(rf"{re.escape(mod_id)}-({'|'.join(LOADERS)})-(\d[\w.]*)-{re.escape(version)}\.jar")
    found = {}
    for jar in sorted(Path(root).glob("**/build/libs/*.jar")):
        m = pattern.fullmatch(jar.name)
        if not m:
            continue
        target = Target(loader, mc, jar) if single_target else Target(m.group(1), m.group(2), jar)
        if target.id in found:
            raise ReleaseError(f"two jars for {target.id}: {found[target.id].path} and {jar}")
        found[target.id] = target
    if not found:
        name = f"{mod_id}-{version}.jar" if single_target else f"{mod_id}-<loader>-<mc>-{version}.jar"
        raise ReleaseError(f"no jars named {name} under */build/libs")
    return sorted(found.values(), key=lambda t: (mc_key(t.mc), LOADER_ORDER.index(t.loader)))


def game_versions(mc, config):
    override = config.get(f"game_versions.{mc}")
    if override:
        return [v.strip() for v in override.split(",") if v.strip()]
    return DEFAULT_GAME_VERSIONS.get(mc, [mc])


def build_dirs(config, root):
    dirs = ["."]
    for d in config.get("builds", "").split(","):
        d = d.strip()
        if not d:
            continue
        if Path(d).is_absolute() or ".." in Path(d).parts or not (Path(root) / d / "gradlew").is_file():
            raise ReleaseError(f"builds lists {d}, which is not a folder with its own gradlew in this repo")
        dirs.append(d)
    return dirs


def extra_checks(config):
    tasks = [t.strip() for t in config.get("checks", "").split(",") if t.strip()]
    for t in tasks:
        if not re.fullmatch(r"[\w:.-]+", t):
            raise ReleaseError(f"checks has {t!r}, it takes Gradle task paths like :neoforge:1.21.1:runGameTestServer")
    return tasks


def changelog_section(text, version):
    lines = text.splitlines()
    heading = re.compile(rf"^##\s+v?{re.escape(version)}(\s|$)")
    for i, line in enumerate(lines):
        if heading.match(line):
            body = []
            for rest in lines[i + 1:]:
                if rest.startswith("## "):
                    break
                body.append(rest)
            return "\n".join(body).strip()
    return "\n".join(l for l in lines if not l.startswith("# ")).strip()


# curseforge can't list uploaded files with an upload token, so we keep our own record.
# keyed by curseforge project id since repos and mod ids get renamed
class Ledger:
    def __init__(self, root):
        self.root = Path(root)

    def _path(self, project, version, target):
        if not self.root.is_dir():
            raise ReleaseError(f"ledger folder {self.root} is missing, refusing to guess what was uploaded")
        return self.root / "curseforge" / project / version / target

    def state(self, project, version, target):
        path = self._path(project, version, target)
        return path.read_text().strip() if path.exists() else None

    def begin(self, project, version, target):
        path = self._path(project, version, target)
        if path.exists():
            raise ReleaseError(f"CurseForge upload for {target} is already marked {path.read_text().strip()}")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text("pending\n")

    def finish(self, project, version, target, file_id):
        self._path(project, version, target).write_text(f"{file_id or 'unknown'}\n")

    def abort(self, project, version, target):
        self._path(project, version, target).unlink(missing_ok=True)


def curseforge_needs_upload(ledger, project, version, target):
    state = ledger.state(project, version, target)
    if state == "pending":
        rel = ledger._path(project, version, target).relative_to(ledger.root)
        raise ReleaseError(
            f"an earlier CurseForge upload of {target} stopped halfway. Check the project's files on CurseForge. "
            f"If {version}+{target} is there, write its file id into {rel} in the light runner's ledger folder, "
            f"otherwise delete that file, then rerun")
    return state is None


def http_request(method, url, headers=None, data=None, attempts=3):
    headers = {"User-Agent": USER_AGENT, **(headers or {})}
    for attempt in range(1, attempts + 1):
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=120) as resp:
                return resp.status, resp.read()
        except urllib.error.HTTPError as e:
            status, body = e.code, e.read()
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            status, body = 0, str(e).encode()
        # only GET is safe to repeat blindly, an upload that timed out may still have landed
        if method != "GET" or (status != 0 and status < 500) or attempt == attempts:
            return status, body
        print(f"{method} {url} answered {status or body.decode()}, retrying")
        time.sleep(5 * attempt)


def modrinth_needs_upload(http, project, number, token):
    auth = {"Authorization": token} if token else {}
    status, _ = http("GET", f"{MODRINTH_API}/project/{project}", auth)
    if status != 200:
        # a token that cannot see the project would make every version look missing
        raise ReleaseError(f"Modrinth answered {status} for project {project}, check MODRINTH_TOKEN and the project id")
    status, _ = http("GET", f"{MODRINTH_API}/project/{project}/version/{urllib.parse.quote(number, safe='')}", auth)
    if status == 200:
        return False
    if status == 404:
        return True
    raise ReleaseError(f"Modrinth answered {status} for version {number}")


def sync_forgejo_release(http, api, token, tag, name, body, prerelease, jars):
    auth = {"Authorization": f"token {token}", "Content-Type": "application/json"}
    status, raw = http("GET", f"{api}/releases/tags/{tag}", auth)
    fields = {"name": name, "body": body, "prerelease": prerelease, "draft": False}
    if status == 200:
        rel = json.loads(raw)
        status, raw = http("PATCH", f"{api}/releases/{rel['id']}", auth, json.dumps(fields).encode())
        if status != 200:
            raise ReleaseError(f"updating release {rel['id']} failed: {status} {raw[:300]!r}")
    elif status == 404:
        status, raw = http("POST", f"{api}/releases", auth, json.dumps({"tag_name": tag, **fields}).encode())
        if status != 201:
            raise ReleaseError(f"creating release for {tag} failed: {status} {raw[:300]!r}")
        rel = json.loads(raw)
    else:
        raise ReleaseError(f"reading release for {tag} failed: {status} {raw[:300]!r}")

    have = {a["name"] for a in rel.get("assets") or []}
    uploaded = []
    for jar in jars:
        jar = Path(jar)
        if jar.name in have:
            print(f"{jar.name} is already attached")
            continue
        status, raw = http(
            "POST",
            f"{api}/releases/{rel['id']}/assets?name={urllib.parse.quote(jar.name)}",
            {"Authorization": f"token {token}", "Content-Type": "application/java-archive"},
            jar.read_bytes(),
        )
        if status != 201:
            raise ReleaseError(f"uploading {jar.name} failed: {status} {raw[:300]!r}")
        print(f"attached {jar.name}")
        uploaded.append(jar.name)
    return uploaded


def upload_maven(http, base, user, token, root):
    auth = "Basic " + base64.b64encode(f"{user}:{token}".encode()).decode()
    files = [f for f in Path(root).rglob("*") if f.is_file()
             and not f.name.startswith("maven-metadata")
             and not f.name.endswith((".md5", ".sha1", ".sha256", ".sha512"))]
    # the registry reads the pom for package info, so it goes after the jars of its version
    files.sort(key=lambda f: (str(f.parent), f.suffix == ".pom", f.name))
    uploaded, existing, failed = [], [], []
    for f in files:
        rel = f.relative_to(root).as_posix()
        # without a type urllib says form data, and Forgejo's token check reads a form body before the upload sees it
        headers = {"Authorization": auth, "Content-Type": "application/octet-stream"}
        status, raw = http("PUT", f"{base}/{rel}", headers, f.read_bytes())
        if status in (200, 201):
            uploaded.append(rel)
        elif status == 409:
            existing.append(rel)
        else:
            print(f"::error::{rel}: {status} {raw[:200]!r}")
            failed.append(rel)
    if failed:
        raise ReleaseError(f"{len(failed)} Maven files did not upload, a rerun only sends the missing ones")
    return uploaded, existing


def link_maven_packages(http, api, owner, repo, token, root):
    names = sorted({".".join(pom.relative_to(root).parts[:-3]) + ":" + pom.parts[-3]
                    for pom in Path(root).rglob("*.pom")})
    for name in names:
        url = f"{api}/packages/{owner}/maven/{urllib.parse.quote(name, safe='')}/-/link/{repo}"
        status, raw = http("POST", url, {"Authorization": f"token {token}"})
        # 400 means it is linked already
        if status not in (201, 400):
            print(f"::warning::could not link {name} to {repo}: {status} {raw[:200]!r}")
    return names


def failed_jobs(needs):
    return [job for job, info in needs.items() if info.get("result") in ("failure", "cancelled")]


def sign(secret, body):
    return "sha256=" + hmac.new(secret.encode(), body, hashlib.sha256).hexdigest()


# loom stores the owner pid in its lock and job containers reuse low pids, so a cancelled job's lock looks
# alive to the next one. "disowned" is what loom writes itself on abrupt exits. needs a gradle home per runner
def disown_loom_locks(gradle_home):
    loom = Path(gradle_home, "caches", "fabric-loom")
    changed = []
    for lock in sorted(loom.glob(".*.lock")) if loom.is_dir() else []:
        if lock.read_bytes() != b"disowned":
            lock.write_bytes(b"disowned")
            changed.append(lock)
    return changed


def write_outputs(**values):
    lines = []
    for key, value in values.items():
        value = str(value)
        lines.append(f"{key}<<__EOF__\n{value}\n__EOF__\n" if "\n" in value else f"{key}={value}\n")
    path = os.environ.get("GITHUB_OUTPUT")
    if not path:
        print("".join(lines), end="")
        return
    with open(path, "a", encoding="utf-8") as out:
        out.writelines(lines)


def load_config():
    gradle = read_properties("gradle.properties") if Path("gradle.properties").exists() else {}
    config = read_properties(".forgejo/release.properties")
    mod_id = config.get("mod_id") or gradle.get("mod_id")
    if not mod_id:
        raise ReleaseError("no mod_id in .forgejo/release.properties or gradle.properties")
    config["mod_id"] = mod_id
    config.setdefault("name", gradle.get("mod_name") or mod_id)
    return gradle, config


def env(name):
    value = os.environ.get(name)
    if not value:
        raise ReleaseError(f"{name} is not set")
    return value


def cmd_prepare(_):
    gradle, config = load_config()
    dry = os.environ.get("DRY_RUN", "").lower() == "true"
    version = resolve_version(env("TAG"), gradle, dry)
    stores = bool(config.get("modrinth") or config.get("curseforge"))
    print(f"{config['name']} {version} ({version_type(version)}){' dry run' if dry else ''}")
    for key in ("modrinth", "curseforge", "maven", "forgejo_release", "discord"):
        print(f"  {key}: {config.get(key) or 'off'}")
    builds = build_dirs(config, Path("."))
    write_outputs(
        version=version,
        builds=" ".join(builds),
        dry_run=str(dry).lower(),
        stores=str(stores).lower(),
        maven=str(enabled(config, "maven")).lower(),
        forgejo_release=str(enabled(config, "forgejo_release")).lower(),
        discord=str(enabled(config, "discord")).lower(),
    )


def cmd_builds(_):
    _, config = load_config()
    print(" ".join(build_dirs(config, Path("."))))


def cmd_checks(_):
    _, config = load_config()
    print(" ".join(extra_checks(config)))


def cmd_unlock_loom(_):
    home = Path(os.environ.get("GRADLE_USER_HOME") or Path.home() / ".gradle")
    for lock in disown_loom_locks(home):
        print(f"disowned stale Loom lock {lock}")


def cmd_targets(_):
    _, config = load_config()
    version = env("VERSION")
    targets = find_targets(Path("."), config["mod_id"], version, config.get("target"))
    jars = OUT / "jars"
    jars.mkdir(parents=True, exist_ok=True)
    for t in targets:
        shutil.copy2(t.path, jars / t.path.name)
        print(f"{t.id:<20} {', '.join(game_versions(t.mc, config)):<24} {t.path}")
    changelog = Path("CHANGELOG.md")
    section = changelog_section(changelog.read_text(encoding="utf-8"), version) if changelog.exists() else ""
    (OUT / "changelog.md").write_text((section or f"{config['name']} {version}") + "\n", encoding="utf-8")
    manifest = {t.id: {"display": t.display, "jar": t.path.name, "game_versions": game_versions(t.mc, config)}
                for t in targets}
    (OUT / "targets.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    write_outputs(targets=json.dumps([{"target": t.id} for t in targets]))


def read_manifest():
    path = OUT / "targets.json"
    if not path.is_file():
        raise ReleaseError(f"{path} was not handed over by the build job")
    return json.loads(path.read_text(encoding="utf-8"))


def cmd_check(_):
    _, config = load_config()
    version, target = env("VERSION"), env("TARGET")
    entry = read_manifest().get(target)
    if not entry:
        raise ReleaseError(f"the build job did not produce {target}")
    loader = target.split("-", 1)[0]
    jar = OUT / "jars" / entry["jar"]
    if not jar.is_file():
        raise ReleaseError(f"{jar} was not handed over by the build job")
    number = f"{version}+{target}"
    dry = os.environ.get("DRY_RUN", "").lower() == "true"

    modrinth = False
    if config.get("modrinth"):
        modrinth = modrinth_needs_upload(http_request, config["modrinth"], number, os.environ.get("MODRINTH_TOKEN"))
        print(f"Modrinth {number}: {'upload' if modrinth else 'already there'}")

    curseforge = False
    if config.get("curseforge"):
        try:
            curseforge = curseforge_needs_upload(ledger(), config["curseforge"], version, target)
        except ReleaseError as e:
            if not dry:
                raise
            print(f"::warning::{e}")
            curseforge = True
        print(f"CurseForge {number}: {'upload' if curseforge else 'already there'}")

    write_outputs(
        jar=jar,
        name=f"{config['name']} {version} ({entry['display']})",
        number=number,
        version_type=version_type(version),
        loader=loader,
        game_versions="\n".join(entry["game_versions"]),
        modrinth=str(modrinth and not dry).lower(),
        curseforge=str(curseforge and not dry).lower(),
        modrinth_id=config.get("modrinth", ""),
        curseforge_id=config.get("curseforge", ""),
    )


def ledger():
    return Ledger(os.environ.get("LEDGER_DIR", "/ledger"))


def cmd_curseforge(args):
    _, config = load_config()
    version, target, project = env("VERSION"), env("TARGET"), config["curseforge"]
    if args.command == "curseforge-begin":
        ledger().begin(project, version, target)
    elif args.command == "curseforge-done":
        ledger().finish(project, version, target, os.environ.get("FILE_ID"))
        print(f"recorded CurseForge file {os.environ.get('FILE_ID') or 'with unknown id'}")
    else:
        ledger().abort(project, version, target)
        print("the upload failed, cleared its mark so a rerun tries again")


def cmd_maven(_):
    root = OUT / "maven"
    if os.environ.get("DRY_RUN", "").lower() == "true":
        files = [f for f in root.rglob("*") if f.is_file()]
        print(f"dry run: would send the missing ones of {len(files)} staged Maven files")
        return
    base = f"{env('GITHUB_SERVER_URL')}/api/packages/{env('GITHUB_REPOSITORY_OWNER')}/maven"
    uploaded, existing = upload_maven(http_request, base, env("MAVEN_USER"), env("MAVEN_TOKEN"), root)
    print(f"uploaded {len(uploaded)} Maven files, {len(existing)} were already there")
    api = f"{env('GITHUB_SERVER_URL')}/api/v1"
    repo = env("GITHUB_REPOSITORY").split("/")[1]
    linked = link_maven_packages(http_request, api, env("GITHUB_REPOSITORY_OWNER"), repo, env("MAVEN_TOKEN"), root)
    print(f"{len(linked)} Maven packages linked to {repo}")


def release_body(config, version):
    links = []
    if config.get("modrinth"):
        links.append(f"[Modrinth](https://modrinth.com/mod/{config['modrinth']}/versions)")
    if config.get("curseforge"):
        links.append(f"[CurseForge](https://www.curseforge.com/projects/{config['curseforge']})")
    lines = ["## Downloads", "", "Pick the jar that matches your loader and Minecraft version."]
    if links:
        lines[-1] += f" The same files are on {' and '.join(links)}."
    if enabled(config, "maven") and not config.get("target"):
        gradle = read_properties("gradle.properties")
        group = gradle.get("mod_group_id", "")
        lines += ["", f"Maven: `{group}:{config['mod_id']}-<loader>-<mc>:{version}` from {MAVEN_URL}"]
    changelog = (OUT / "changelog.md").read_text(encoding="utf-8").strip()
    return "\n".join(lines + ["", "## Changelog", "", changelog]) + "\n"


def cmd_forgejo_release(_):
    _, config = load_config()
    version, tag = env("VERSION"), env("TAG")
    jars = sorted((OUT / "jars").glob("*.jar"))
    name = f"{config['name']} {version}"
    body = release_body(config, version)
    if os.environ.get("DRY_RUN", "").lower() == "true":
        print(f"dry run: would create or update release {name!r} on {tag} with {len(jars)} jars\n\n{body}")
        return
    api = f"{env('GITHUB_SERVER_URL')}/api/v1/repos/{env('GITHUB_REPOSITORY')}"
    uploaded = sync_forgejo_release(http_request, api, env("GITHUB_TOKEN"), tag, name, body,
                                    version_type(version) != "release", jars)
    print(f"release {tag} has all {len(jars)} jars, {len(uploaded)} new")


def post_bot(path, payload, secret):
    body = json.dumps(payload).encode()
    headers = {"Content-Type": "application/json", "X-Webhook-Signature": sign(secret, body)}
    return http_request("POST", f"{os.environ.get('BOT_URL', BOT_URL)}{path}", headers, body, attempts=1)


def cmd_announce(_):
    _, config = load_config()
    version, tag = env("VERSION"), env("TAG")
    platforms = [entry["display"] for entry in read_manifest().values()]
    payload = {
        "mod": config.get("discord_mod") or config["mod_id"],
        "name": config["name"],
        "version": version,
        "tag": tag,
        "changelog": (OUT / "changelog.md").read_text(encoding="utf-8").strip(),
        "platforms": platforms,
        "repo": env("GITHUB_REPOSITORY"),
        "modrinth": config.get("modrinth") or None,
        "curseforge": config.get("curseforge") or None,
        "ping": True,
    }
    status, raw = post_bot("/webhook/release", payload, env("DISCORD_SECRET"))
    if status != 200:
        raise ReleaseError(f"release bot answered {status}: {raw[:300]!r}")
    answer = json.loads(raw)
    print("already announced" if answer.get("duplicate") else f"announced: {answer.get('message_url')}")


def cmd_alert(_):
    needs = json.loads(os.environ.get("NEEDS") or "{}")
    failed = failed_jobs(needs)
    if not failed:
        print("nothing failed")
        return
    repo = env("GITHUB_REPOSITORY")
    payload = {
        "repo": repo,
        "ref": os.environ.get("TAG") or os.environ.get("GITHUB_REF_NAME", ""),
        "workflow": os.environ.get("GITHUB_WORKFLOW", ""),
        "failed": failed,
        "url": f"{PUBLIC_URL}/{repo}/actions/runs/{env('RUN_NUMBER')}",
    }
    print(json.dumps(payload))
    status, raw = post_bot("/webhook/ci", payload, env("DISCORD_SECRET"))
    if status != 200:
        raise ReleaseError(f"alert bot answered {status}: {raw[:300]!r}")


def main(argv=None):
    commands = {
        "prepare": cmd_prepare,
        "builds": cmd_builds,
        "checks": cmd_checks,
        "unlock-loom": cmd_unlock_loom,
        "targets": cmd_targets,
        "check": cmd_check,
        "curseforge-begin": cmd_curseforge,
        "curseforge-done": cmd_curseforge,
        "curseforge-abort": cmd_curseforge,
        "maven": cmd_maven,
        "forgejo-release": cmd_forgejo_release,
        "announce": cmd_announce,
        "alert": cmd_alert,
    }
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=commands)
    args = parser.parse_args(argv)
    try:
        commands[args.command](args)
    except ReleaseError as e:
        print(f"::error::{e}")
        sys.exit(1)


if __name__ == "__main__":
    main()
