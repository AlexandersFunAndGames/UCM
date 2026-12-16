import json
import os
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import release  # noqa: E402


class FakeHttp:
    def __init__(self, routes):
        self.routes = routes
        self.calls = []

    def __call__(self, method, url, headers=None, data=None):
        self.calls.append((method, url, data, headers or {}))
        for (m, prefix), answer in self.routes.items():
            if m == method and url.startswith(prefix):
                return answer(url, data) if callable(answer) else answer
        return 404, b""


def touch(root, rel):
    p = Path(root, rel)
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_bytes(b"jar")
    return p


class VersionTest(unittest.TestCase):
    def test_tag_to_version(self):
        self.assertEqual(release.release_version("v1.2.0"), "1.2.0")
        self.assertEqual(release.release_version("v2.0.0-beta.1"), "2.0.0-beta.1")

    def test_bad_tag(self):
        for tag in ("1.2.0", "vx", "release/0.9.1", ""):
            with self.assertRaises(release.ReleaseError):
                release.release_version(tag)

    def test_version_type(self):
        self.assertEqual(release.version_type("1.0.0"), "release")
        self.assertEqual(release.version_type("1.0.0-beta.2"), "beta")
        self.assertEqual(release.version_type("1.0.0-rc.1"), "beta")
        self.assertEqual(release.version_type("1.0.0-alpha.1"), "alpha")
        self.assertEqual(release.version_type("1.0.0-pre.3"), "beta")

    def test_dry_run_on_a_branch_uses_mod_version(self):
        self.assertEqual(release.resolve_version("master", {"mod_version": "1.4.0"}, dry=True), "1.4.0")
        self.assertEqual(release.resolve_version("v1.4.0", {"mod_version": "1.4.0"}, dry=False), "1.4.0")
        with self.assertRaises(release.ReleaseError):
            release.resolve_version("master", {"mod_version": "1.4.0"}, dry=False)
        with self.assertRaises(release.ReleaseError):
            release.resolve_version("master", {}, dry=True)
        with self.assertRaises(release.ReleaseError):
            release.resolve_version("v1.5.0", {"mod_version": "1.4.0"}, dry=True)

    def test_mod_version_must_match_tag(self):
        release.check_mod_version({"mod_version": "1.2.0"}, "1.2.0")
        release.check_mod_version({}, "1.2.0")
        with self.assertRaises(release.ReleaseError):
            release.check_mod_version({"mod_version": "1.1.0"}, "1.2.0")

    def test_plain_version_key_counts_too(self):
        release.check_mod_version({"version": "1.2.0"}, "1.2.0")
        with self.assertRaises(release.ReleaseError):
            release.check_mod_version({"version": "1.1.0"}, "1.2.0")
        self.assertEqual(release.resolve_version("main", {"version": "1.4.0"}, dry=True), "1.4.0")


class TargetsTest(unittest.TestCase):
    def test_stonecutter_layout(self):
        with tempfile.TemporaryDirectory() as root:
            touch(root, "fabric/versions/1.20.1/build/libs/mymod-fabric-1.20.1-1.0.0.jar")
            touch(root, "fabric/versions/1.20.1/build/libs/mymod-fabric-1.20.1-1.0.0-sources.jar")
            touch(root, "neoforge/versions/26.1/build/libs/mymod-neoforge-26.1-1.0.0.jar")
            touch(root, "forge/versions/1.20.1/build/libs/mymod-forge-1.20.1-1.0.0.jar")
            touch(root, "versions/1.20.1/build/libs/mymod-common-1.20.1-1.0.0.jar")
            touch(root, "fabric/versions/1.21.1/build/libs/mymod-fabric-1.21.1-0.9.0.jar")
            targets = release.find_targets(Path(root), "mymod", "1.0.0")
        self.assertEqual([t.id for t in targets], ["forge-1.20.1", "fabric-1.20.1", "neoforge-26.1"])
        self.assertEqual(targets[0].display, "Forge 1.20.1")
        self.assertEqual(targets[2].display, "NeoForge 26.1")

    def test_traditional_layout(self):
        with tempfile.TemporaryDirectory() as root:
            touch(root, "fabric-1201/build/libs/bhl-fabric-1.20.1-2.2.0.jar")
            touch(root, "fabric-1201/build/libs/bhl-fabric-1.20.1-2.2.0-javadoc.jar")
            touch(root, "neoforge-1211/build/libs/bhl-neoforge-1.21.1-2.2.0.jar")
            touch(root, "common/build/libs/bhl-common-1.21.1-2.2.0.jar")
            targets = release.find_targets(Path(root), "bhl", "2.2.0")
        self.assertEqual([t.id for t in targets], ["fabric-1.20.1", "neoforge-1.21.1"])

    def test_dev_jars_ignored(self):
        with tempfile.TemporaryDirectory() as root:
            touch(root, "fabric/versions/1.21.1/build/devlibs/mymod-fabric-1.21.1-1.0.0-dev.jar")
            touch(root, "fabric/versions/1.21.1/build/libs/mymod-fabric-1.21.1-1.0.0.jar")
            targets = release.find_targets(Path(root), "mymod", "1.0.0")
        self.assertEqual([t.id for t in targets], ["fabric-1.21.1"])

    def test_no_jars_is_an_error(self):
        with tempfile.TemporaryDirectory() as root:
            with self.assertRaises(release.ReleaseError):
                release.find_targets(Path(root), "mymod", "1.0.0")

    def test_duplicate_target_is_an_error(self):
        with tempfile.TemporaryDirectory() as root:
            touch(root, "a/build/libs/mymod-fabric-1.20.1-1.0.0.jar")
            touch(root, "b/build/libs/mymod-fabric-1.20.1-1.0.0.jar")
            with self.assertRaises(release.ReleaseError):
                release.find_targets(Path(root), "mymod", "1.0.0")

    def test_single_jar_with_configured_target(self):
        with tempfile.TemporaryDirectory() as root:
            touch(root, "build/libs/alexscaves-2.0.4.jar")
            touch(root, "build/libs/alexscaves-2.0.4-sources.jar")
            targets = release.find_targets(Path(root), "alexscaves", "2.0.4", "neoforge-1.21.1")
        self.assertEqual([(t.id, t.path.name) for t in targets], [("neoforge-1.21.1", "alexscaves-2.0.4.jar")])

    def test_configured_target_must_name_a_loader(self):
        with tempfile.TemporaryDirectory() as root:
            touch(root, "build/libs/alexscaves-2.0.4.jar")
            with self.assertRaises(release.ReleaseError):
                release.find_targets(Path(root), "alexscaves", "2.0.4", "neo-1.21.1")

    def test_game_versions(self):
        self.assertEqual(release.game_versions("1.20.1", {}), ["1.20.1"])
        self.assertEqual(release.game_versions("26.1", {}), ["26.1", "26.1.1", "26.1.2"])
        config = {"game_versions.26.1": "26.1.2", "game_versions.1.21.11": "1.21.11, 1.21.10"}
        self.assertEqual(release.game_versions("26.1", config), ["26.1.2"])
        self.assertEqual(release.game_versions("1.21.11", config), ["1.21.11", "1.21.10"])


class BuildDirsTest(unittest.TestCase):
    def test_root_plus_listed_builds(self):
        with tempfile.TemporaryDirectory() as d:
            touch(Path(d), "gradlew")
            touch(Path(d), "forge-1.20.1/gradlew")
            self.assertEqual(release.build_dirs({}, Path(d)), ["."])
            self.assertEqual(release.build_dirs({"builds": "forge-1.20.1"}, Path(d)), [".", "forge-1.20.1"])

    def test_listed_build_needs_a_wrapper(self):
        with tempfile.TemporaryDirectory() as d:
            touch(Path(d), "gradlew")
            with self.assertRaises(release.ReleaseError):
                release.build_dirs({"builds": "forge-1.20.1"}, Path(d))
            with self.assertRaises(release.ReleaseError):
                release.build_dirs({"builds": "../elsewhere"}, Path(d))


class ChecksTest(unittest.TestCase):
    def test_tasks_from_config(self):
        self.assertEqual(release.extra_checks({}), [])
        self.assertEqual(release.extra_checks({"checks": ":neoforge:1.21.1:runGameTestServer, :forge:1.20.1:runGameTestServer"}),
                         [":neoforge:1.21.1:runGameTestServer", ":forge:1.20.1:runGameTestServer"])

    def test_only_task_paths(self):
        with self.assertRaises(release.ReleaseError):
            release.extra_checks({"checks": "build; rm -rf /"})


class ChangelogTest(unittest.TestCase):
    def test_section_for_version(self):
        text = "# Changelog\n\n## v1.2.0\n\n- New thing\n- Fix\n\n## v1.1.0\n\n- Old\n"
        self.assertEqual(release.changelog_section(text, "1.2.0"), "- New thing\n- Fix")

    def test_section_without_v(self):
        text = "# Changelog\n\n## 1.2.0\n\nBody\n"
        self.assertEqual(release.changelog_section(text, "1.2.0"), "Body")

    def test_prerelease_heading_is_not_the_release(self):
        text = "# Changelog\n\n## v1.2.0-beta.1\n\nBeta\n\n## v1.2.0\n\nFinal\n"
        self.assertEqual(release.changelog_section(text, "1.2.0"), "Final")
        self.assertEqual(release.changelog_section(text, "1.2.0-beta.1"), "Beta")

    def test_falls_back_to_whole_file(self):
        text = "# Changelog\n\n## Unreleased\n\n- Thing\n"
        self.assertEqual(release.changelog_section(text, "1.2.0"), "## Unreleased\n\n- Thing")


class LedgerTest(unittest.TestCase):
    def test_upload_lifecycle(self):
        with tempfile.TemporaryDirectory() as d:
            ledger = release.Ledger(Path(d))
            self.assertIsNone(ledger.state("1234", "1.0.0", "fabric-1.20.1"))
            ledger.begin("1234", "1.0.0", "fabric-1.20.1")
            self.assertEqual(ledger.state("1234", "1.0.0", "fabric-1.20.1"), "pending")
            ledger.finish("1234", "1.0.0", "fabric-1.20.1", "98765")
            self.assertEqual(ledger.state("1234", "1.0.0", "fabric-1.20.1"), "98765")
            self.assertIsNone(ledger.state("1234", "1.0.0", "neoforge-1.21.1"))
            self.assertIsNone(ledger.state("1234", "1.0.1", "fabric-1.20.1"))
            self.assertIsNone(ledger.state("9999", "1.0.0", "fabric-1.20.1"))

    def test_failed_upload_clears_pending(self):
        with tempfile.TemporaryDirectory() as d:
            ledger = release.Ledger(Path(d))
            ledger.begin("1234", "1.0.0", "fabric-1.20.1")
            ledger.abort("1234", "1.0.0", "fabric-1.20.1")
            self.assertIsNone(ledger.state("1234", "1.0.0", "fabric-1.20.1"))

    def test_unknown_file_id_still_counts_as_uploaded(self):
        with tempfile.TemporaryDirectory() as d:
            ledger = release.Ledger(Path(d))
            ledger.begin("1234", "1.0.0", "fabric-1.20.1")
            ledger.finish("1234", "1.0.0", "fabric-1.20.1", "")
            self.assertEqual(ledger.state("1234", "1.0.0", "fabric-1.20.1"), "unknown")

    def test_begin_refuses_a_pending_upload(self):
        with tempfile.TemporaryDirectory() as d:
            ledger = release.Ledger(Path(d))
            ledger.begin("1234", "1.0.0", "fabric-1.20.1")
            with self.assertRaises(release.ReleaseError):
                ledger.begin("1234", "1.0.0", "fabric-1.20.1")

    def test_missing_dir_is_an_error(self):
        with self.assertRaises(release.ReleaseError):
            release.Ledger(Path("/nonexistent/ledger")).state("1", "1", "x")


class CurseForgeDecisionTest(unittest.TestCase):
    def test_decisions(self):
        with tempfile.TemporaryDirectory() as d:
            ledger = release.Ledger(Path(d))
            self.assertTrue(release.curseforge_needs_upload(ledger, "1", "1.0.0", "fabric-1.20.1"))
            ledger.begin("1", "1.0.0", "fabric-1.20.1")
            with self.assertRaises(release.ReleaseError):
                release.curseforge_needs_upload(ledger, "1", "1.0.0", "fabric-1.20.1")
            ledger.finish("1", "1.0.0", "fabric-1.20.1", "55")
            self.assertFalse(release.curseforge_needs_upload(ledger, "1", "1.0.0", "fabric-1.20.1"))


class MavenTest(unittest.TestCase):
    BASE = "http://forgejo:3000/api/packages/o/maven"

    def staged(self, d):
        root = Path(d)
        v = "dev/x/mymod-fabric-1.20.1/1.0.0"
        for name in ("mymod-fabric-1.20.1-1.0.0.pom", "mymod-fabric-1.20.1-1.0.0.jar",
                     "mymod-fabric-1.20.1-1.0.0-sources.jar", "mymod-fabric-1.20.1-1.0.0.module",
                     "mymod-fabric-1.20.1-1.0.0.jar.sha1", "mymod-fabric-1.20.1-1.0.0.jar.md5"):
            touch(root, f"{v}/{name}")
        touch(root, "dev/x/mymod-fabric-1.20.1/maven-metadata.xml")
        touch(root, "dev/x/mymod-fabric-1.20.1/maven-metadata.xml.sha256")
        return root

    def test_uploads_missing_files_pom_last_and_skips_existing(self):
        def put(url, data):
            return (409, b"") if url.endswith("-sources.jar") else (201, b"")
        http = FakeHttp({("PUT", self.BASE): put})
        with tempfile.TemporaryDirectory() as d:
            uploaded, existing = release.upload_maven(http, self.BASE, "o", "tok", self.staged(d))
        names = [c[1].rsplit("/", 1)[1] for c in http.calls]
        self.assertEqual(names[-1], "mymod-fabric-1.20.1-1.0.0.pom")
        self.assertEqual(len(names), 4)
        self.assertFalse(any("maven-metadata" in n or n.endswith((".sha1", ".md5")) for n in names))
        self.assertEqual(len(uploaded), 3)
        self.assertEqual(existing, ["dev/x/mymod-fabric-1.20.1/1.0.0/mymod-fabric-1.20.1-1.0.0-sources.jar"])

    def test_puts_are_binary_so_the_server_does_not_read_them_as_a_form(self):
        http = FakeHttp({("PUT", self.BASE): (201, b"")})
        with tempfile.TemporaryDirectory() as d:
            release.upload_maven(http, self.BASE, "o", "tok", self.staged(d))
        self.assertTrue(all(c[3].get("Content-Type") == "application/octet-stream" for c in http.calls))

    def test_links_every_staged_package_to_the_repo(self):
        api = "https://git.test/api/v1"
        http = FakeHttp({("POST", f"{api}/packages/o/maven/"): (201, b"")})
        with tempfile.TemporaryDirectory() as d:
            linked = release.link_maven_packages(http, api, "o", "mymod-repo", "tok", self.staged(d))
        self.assertEqual(linked, ["dev.x:mymod-fabric-1.20.1"])
        self.assertEqual(http.calls[0][1], f"{api}/packages/o/maven/dev.x%3Amymod-fabric-1.20.1/-/link/mymod-repo")

    def test_already_linked_package_is_fine(self):
        api = "https://git.test/api/v1"
        http = FakeHttp({("POST", api): (400, b"already linked")})
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(release.link_maven_packages(http, api, "o", "r", "tok", self.staged(d)),
                             ["dev.x:mymod-fabric-1.20.1"])

    def test_server_error_fails_after_trying_everything(self):
        http = FakeHttp({("PUT", self.BASE): (500, b"boom")})
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(release.ReleaseError):
                release.upload_maven(http, self.BASE, "o", "tok", self.staged(d))
        self.assertEqual(len(http.calls), 4)


class ModrinthTest(unittest.TestCase):
    API = release.MODRINTH_API

    def test_existing_version_is_skipped(self):
        http = FakeHttp({
            ("GET", f"{self.API}/project/mymod/version/"): (200, b"{}"),
            ("GET", f"{self.API}/project/mymod"): (200, b"{}"),
        })
        self.assertFalse(release.modrinth_needs_upload(http, "mymod", "1.0.0+fabric-1.20.1", "t"))
        self.assertIn("1.0.0%2Bfabric-1.20.1", http.calls[-1][1])

    def test_missing_version_is_uploaded(self):
        http = FakeHttp({
            ("GET", f"{self.API}/project/mymod/version/"): (404, b""),
            ("GET", f"{self.API}/project/mymod"): (200, b"{}"),
        })
        self.assertTrue(release.modrinth_needs_upload(http, "mymod", "1.0.0+fabric-1.20.1", "t"))

    def test_unreadable_project_is_an_error(self):
        for code in (401, 403, 404, 500):
            http = FakeHttp({("GET", f"{self.API}/project/mymod"): (code, b"")})
            with self.assertRaises(release.ReleaseError):
                release.modrinth_needs_upload(http, "mymod", "1.0.0+fabric-1.20.1", "t")


class ForgejoReleaseTest(unittest.TestCase):
    API = "http://forgejo:3000/api/v1/repos/o/r"

    def jars(self, d, names):
        return [touch(d, n) for n in names]

    def test_creates_release_and_uploads_all(self):
        created = {"id": 7, "assets": []}
        http = FakeHttp({
            ("GET", f"{self.API}/releases/tags/v1.0.0"): (404, b""),
            ("POST", f"{self.API}/releases/7/assets"): (201, b"{}"),
            ("POST", f"{self.API}/releases"): (201, json.dumps(created).encode()),
        })
        with tempfile.TemporaryDirectory() as d:
            jars = self.jars(d, ["a.jar", "b.jar"])
            uploaded = release.sync_forgejo_release(http, self.API, "tok", "v1.0.0", "Mod 1.0.0", "body", False, jars)
        self.assertEqual(uploaded, ["a.jar", "b.jar"])
        self.assertFalse(any(c[0] == "DELETE" for c in http.calls))

    def test_existing_release_only_gets_missing_assets(self):
        existing = {"id": 7, "assets": [{"name": "a.jar"}]}
        http = FakeHttp({
            ("GET", f"{self.API}/releases/tags/v1.0.0"): (200, json.dumps(existing).encode()),
            ("PATCH", f"{self.API}/releases/7"): (200, b"{}"),
            ("POST", f"{self.API}/releases/7/assets"): (201, b"{}"),
        })
        with tempfile.TemporaryDirectory() as d:
            jars = self.jars(d, ["a.jar", "b.jar"])
            uploaded = release.sync_forgejo_release(http, self.API, "tok", "v1.0.0", "Mod 1.0.0", "body", False, jars)
        self.assertEqual(uploaded, ["b.jar"])
        posts = [c[1] for c in http.calls if c[0] == "POST"]
        self.assertEqual(posts, [f"{self.API}/releases/7/assets?name=b.jar"])
        self.assertFalse(any(c[0] == "DELETE" for c in http.calls))


class AlertTest(unittest.TestCase):
    def test_failed_jobs_from_needs(self):
        needs = {
            "build": {"result": "success"},
            "publish": {"result": "failure"},
            "maven": {"result": "skipped"},
            "forgejo-release": {"result": "cancelled"},
        }
        self.assertEqual(release.failed_jobs(needs), ["publish", "forgejo-release"])
        self.assertEqual(release.failed_jobs({"build": {"result": "success"}}), [])

    def test_signature(self):
        sig = release.sign("secret", b"{}")
        self.assertTrue(sig.startswith("sha256="))
        self.assertEqual(len(sig), 7 + 64)


class LoomLockTest(unittest.TestCase):
    def test_stale_locks_are_disowned(self):
        with tempfile.TemporaryDirectory() as home:
            loom = Path(home, "caches/fabric-loom")
            loom.mkdir(parents=True)
            stale = loom / ".abc.lock"
            stale.write_bytes((123).to_bytes(8, "big"))
            done = loom / ".def.lock"
            done.write_bytes(b"disowned")
            other = loom / "1.20.1" / ".keep.lock"
            other.parent.mkdir()
            other.write_bytes(b"x")
            changed = release.disown_loom_locks(Path(home))
            self.assertEqual(changed, [stale])
            self.assertEqual(stale.read_bytes(), b"disowned")
            self.assertEqual(other.read_bytes(), b"x")

    def test_no_loom_cache(self):
        with tempfile.TemporaryDirectory() as home:
            self.assertEqual(release.disown_loom_locks(Path(home)), [])


class PropertiesTest(unittest.TestCase):
    def test_reads_properties(self):
        with tempfile.TemporaryDirectory() as d:
            p = Path(d, "x.properties")
            p.write_text("# comment\nmod_id=mymod\nmod_name = My Mod\n\nempty=\nurl=a=b\n")
            props = release.read_properties(p)
        self.assertEqual(props, {"mod_id": "mymod", "mod_name": "My Mod", "empty": "", "url": "a=b"})

    def test_enabled(self):
        self.assertTrue(release.enabled({"maven": "true"}, "maven"))
        self.assertFalse(release.enabled({"maven": "false"}, "maven"))
        self.assertFalse(release.enabled({}, "maven"))


if __name__ == "__main__":
    unittest.main()
