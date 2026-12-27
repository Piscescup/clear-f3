"""Exercise selection, artifact completeness, checksums and release validation."""

import hashlib
import json
from pathlib import Path
import tempfile
import unittest
import zipfile
from unittest.mock import patch

import ci


class CiTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory(prefix="clear-f3-ci-")
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.write("gradle.properties", "version=1.2.3\n")
        self.write("fabric/versions.json", json.dumps({"versions": ["1.20.1", "1.21.1", "26.3"]}))
        self.write("neoforge/versions.json", json.dumps({"versions": ["1.21.1", "26.3"]}))
        self.write("fabric/versions/mainProject", "26.3\n")
        for minecraft, api, java in (("1.20.1", "0.92.6+1.20.1", 17), ("1.21.1", "0.116.6+1.21.1", 21),
                                     ("26.3", "0.166.2+26.3", 25)):
            self.write(f"fabric/versions/{minecraft}/gradle.properties",
                       f"minecraft_version={minecraft}\nfabric_api_version={api}\njava_version={java}\n"
                       f"minecraft_dependency={minecraft}\n")
        for minecraft, nf, java in (("1.21.1", "21.1.268", 21), ("26.3", "26.3.0.26-beta", 25)):
            self.write(f"neoforge/versions/{minecraft}/gradle.properties",
                       f"minecraft_version={minecraft}\nneoforge_version={nf}\njava_version={java}\n"
                       f"minecraft_version_range=[{minecraft}]\nneoforge_version_range=[{nf},)\nfml_version_range=[4,)\n")
        self.write("CHANGELOG.md", "# Changelog\n\n## 1.2.3\n\n### Features\n\n- Current release.\n\n## 1.2.2\n\n- Old release.\n")

    def write(self, relative, content):
        path = self.root / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return path

    def downloaded(self):
        for target in ci.targets(self.root):
            self.write(f"build/targets/{target['artifact']}/{target['filename']}", target["id"])

    def sample_jar(self, target, java, *, reobfuscated=True, register_pipeline=True):
        loader, mc = target["loader"], target["minecraft"]
        forge47 = mc == "1.20.1"
        native = loader == "neoforge" and (forge47 or mc == "1.21.1")
        path = self.root / loader / "versions" / mc / "build/libs" / target["filename"]
        path.parent.mkdir(parents=True, exist_ok=True)
        header = b"\xca\xfe\xba\xbe\x00\x00" + (java + 44).to_bytes(2, "big")
        with zipfile.ZipFile(path, "w") as jar:
            jar.writestr("io/github/piscescup/mc/clear_f3/client/debug/DebugOverlay.class", header)
            for locale in ("en_us", "zh_cn"):
                jar.writestr(f"assets/clear_f3/lang/{locale}.json", "{}")
            if loader == "neoforge":
                entry = "io/github/piscescup/neoforgemc/clear_f3/ClearF3NeoForge"
                client = header + (b"CustomizeGuiOverlayEvent$DebugText" if native else b"")
                if mc == "26.3" and register_pipeline:
                    client += b"RegisterRenderPipelinesEvent"
                if forge47:
                    jar.writestr(entry + "$Client.class", client + (b"m_91087_" if reobfuscated else b"getInstance"))
                    client = header
                jar.writestr(entry + ".class", client)
                descriptor = "META-INF/mods.toml" if forge47 else "META-INF/neoforge.mods.toml"
                mixin = '' if native else '[[mixins]]\nconfig = "clear_f3.mixins.json"'
                jar.writestr(descriptor, f"""
loaderVersion = "[4,)"
[[mods]]
modId = "clear_f3"
{mixin}
[[dependencies.clear_f3]]
modId = "minecraft"
versionRange = "[{mc}]"
[[dependencies.clear_f3]]
modId = "{'forge' if forge47 else 'neoforge'}"
versionRange = "[{target['dependency']},)"
""")
            else:
                jar.writestr("fabric.mod.json", json.dumps({"depends": {"minecraft": mc}}))
            if not native:
                hook = "DebugScreenOverlayMixin" if mc == "26.3" else "LegacyDebugScreenOverlayMixin"
                jar.writestr(f"io/github/piscescup/mc/clear_f3/mixin/client/{hook}.class", header)
                jar.writestr("clear_f3.mixins.json", json.dumps({
                    "client": ["client." + hook], "compatibilityLevel": f"JAVA_{java}"}))
        return path

    def test_matrix_covers_both_loaders_and_checks_common_on_primary_fabric(self):
        targets = ci.targets(self.root)
        self.assertEqual([target["id"] for target in targets], [
            "fabric:1.20.1", "fabric:1.21.1", "fabric:26.3", "neoforge:1.21.1", "neoforge:26.3"])
        self.assertEqual([target["common"] for target in targets], [False, False, True, False, False])
        self.assertEqual(targets[0]["task"], ":fabric:1.20.1:build")
        self.assertEqual(targets[-2]["task"], ":neoforge:1.21.1:build")
        self.assertEqual(targets[-1]["task"], ":neoforge:26.3:build")
        self.assertEqual([target["filename"] for target in targets], [
            "clean-f3-v1.2.3-fabric-0.92.6+1.20.1mc.jar",
            "clean-f3-v1.2.3-fabric-0.116.6+1.21.1mc.jar",
            "clean-f3-v1.2.3-fabric-0.166.2+26.3mc.jar",
            "clean-f3-v1.2.3-mc-1.21.1-neoforge-21.1.268.jar",
            "clean-f3-v1.2.3-mc-26.3-neoforge-26.3.0.26-beta.jar",
        ])

    def test_build_matrix_only_runs_the_matching_neoforge_smoke_test(self):
        matrix = ci.build_matrix(self.root, "fabric:26.3,neoforge:1.21.1")["include"]
        self.assertEqual([entry["smoke"] for entry in matrix], ["", ":neoforge:1.21.1:runSmokeTest"])

    def test_selection_supports_loader_names_explicit_targets_and_deduplication(self):
        self.assertEqual(len(ci.targets(self.root, "fabric, fabric:26.3")), 3)
        self.assertEqual([target["minecraft"] for target in ci.targets(self.root, "neoforge")], ["1.21.1", "26.3"])
        self.assertEqual(len(ci.targets(self.root, "fabric:1.20.1,neoforge:26.3")), 2)

    def test_unknown_or_unsafe_target_is_rejected(self):
        for selection in ("1.20.1", "fabric:99.9", "fabric:../../outside", "fabric,,neoforge", ":common:publish"):
            with self.subTest(selection=selection), self.assertRaises(ValueError):
                ci.targets(self.root, selection)

    def test_unsafe_version_component_is_rejected(self):
        self.write("gradle.properties", "version=../../outside\n")
        with self.assertRaises(ValueError):
            ci.targets(self.root)

    def test_neoforge_requires_unique_versions_and_shared_source_nodes(self):
        for versions in (["1.21.1"], ["26.3", "26.3"], ["1.21.4", "26.3"]):
            with self.subTest(versions=versions), self.assertRaises(ValueError):
                self.write("neoforge/versions.json", json.dumps({"versions": versions}))
                self.write("neoforge/versions/1.21.4/gradle.properties",
                           "minecraft_version=1.21.4\nneoforge_version=21.4.161\njava_version=21\n")
                ci.targets(self.root)

    def test_java_release_mismatch_is_rejected(self):
        self.write("neoforge/versions/1.21.1/gradle.properties",
                   "minecraft_version=1.21.1\nneoforge_version=21.1.268\njava_version=25\n")
        with self.assertRaises(ValueError):
            ci.targets(self.root)

    def test_neoforge_collection_uses_only_the_selected_version_project(self):
        target = ci.targets(self.root, "neoforge:1.21.1")[0]
        self.write(f"neoforge/build/libs/{target['filename']}", "stale")
        selected = self.sample_jar(target, 21)
        self.assertEqual(ci.collect(self.root, "neoforge", "1.21.1").read_bytes(), selected.read_bytes())

    def test_neo_jar_rejects_wrong_java_and_conflicting_hooks(self):
        target = ci.targets(self.root, "neoforge:1.21.1")[0]
        with self.assertRaisesRegex(ValueError, "Java 21"):
            ci.verify_jar(self.root, target, self.sample_jar(target, 25))
        for extra in ("clear_f3.mixins.json", "clear_f3.accesswidener", "fabric.mod.json",
                      "META-INF/mods.toml", "META-INF/accesstransformer.cfg",
                      "io/github/piscescup/neoforgemc/clear_f3/ClearF3SmokeTest.class"):
            with self.subTest(extra=extra):
                path = self.sample_jar(target, 21)
                with zipfile.ZipFile(path, "a") as jar:
                    jar.writestr(extra, "unexpected")
                with self.assertRaises(ValueError):
                    ci.collect(self.root, "neoforge", "1.21.1")

    def test_neo_47_requires_the_reobfuscated_client(self):
        self.write("neoforge/versions.json", json.dumps({"versions": ["1.20.1", "26.3"]}))
        self.write("neoforge/versions/1.20.1/gradle.properties",
                   "minecraft_version=1.20.1\nneoforge_version=47.1.106\njava_version=17\n"
                   "minecraft_version_range=[1.20.1]\nneoforge_version_range=[47.1.106,)\nfml_version_range=[4,)\n")
        target = ci.targets(self.root, "neoforge:1.20.1")[0]
        ci.verify_jar(self.root, target, self.sample_jar(target, 17))
        with self.assertRaisesRegex(ValueError, "reobfuscated"):
            ci.verify_jar(self.root, target, self.sample_jar(target, 17, reobfuscated=False))

    def test_neo_primary_registers_the_pipeline_on_the_mod_bus(self):
        target = ci.targets(self.root, "neoforge:26.3")[0]
        ci.verify_jar(self.root, target, self.sample_jar(target, 25))
        with self.assertRaisesRegex(ValueError, "pipeline"):
            ci.verify_jar(self.root, target, self.sample_jar(target, 25, register_pipeline=False))

    def test_collect_selects_current_installable_jar_only(self):
        target = ci.targets(self.root)[0]
        selected = self.sample_jar(target, 17)
        self.write("fabric/versions/1.20.1/build/libs/example-sources.jar", "sources")
        result = ci.collect(self.root, "fabric", "1.20.1")
        self.assertEqual(result.name, target["filename"])
        self.assertEqual(result.read_bytes(), selected.read_bytes())
        self.assertEqual(len(list((self.root / "build/ci").rglob("*.jar"))), 1)

    def test_missing_or_empty_jar_stops_collection(self):
        with self.assertRaises(ValueError):
            ci.collect(self.root, "neoforge", "26.3")
        target = ci.targets(self.root)[-1]
        self.write(f"neoforge/versions/26.3/build/libs/{target['filename']}", "")
        with self.assertRaises(ValueError):
            ci.collect(self.root, "neoforge", "26.3")

    def test_gather_preserves_loaders_and_writes_verifiable_relative_checksums(self):
        self.downloaded()
        with patch.dict("os.environ", {"GITHUB_STEP_SUMMARY": ""}):
            paths = ci.gather(self.root)
        self.assertEqual({path.parent.name for path in paths}, {"fabric", "neoforge"})
        directory = self.root / "build/releases"
        for line in (directory / "SHA256SUMS").read_text(encoding="utf-8").splitlines():
            digest, relative = line.split("  ", 1)
            self.assertEqual(digest, hashlib.sha256((directory / relative).read_bytes()).hexdigest())

    def test_missing_target_prevents_partial_bundle(self):
        with self.assertRaises(ValueError):
            ci.gather(self.root)
        self.assertFalse((self.root / "build/releases").exists())

    def test_unexpected_development_jar_prevents_bundle(self):
        self.downloaded()
        self.write("build/targets/unexpected/example-dev.jar", "development")
        with self.assertRaises(ValueError):
            ci.gather(self.root)

    def test_release_notes_require_matching_tag_and_only_include_current_version(self):
        self.assertEqual(ci.release_notes(self.root, "v1.2.3"), "### Features\n\n- Current release.\n")
        self.assertEqual(ci.release_notes(self.root, "1.2.3"), ci.release_notes(self.root, "v1.2.3"))
        with self.assertRaises(ValueError):
            ci.release_notes(self.root, "v9.9.9")

    def test_missing_changelog_section_is_rejected(self):
        self.write("CHANGELOG.md", "# Changelog\n\n## 1.2.2\n\n- Older release.\n")
        with self.assertRaises(ValueError):
            ci.release_notes(self.root, "v1.2.3")

    def test_release_notes_keep_both_languages_under_one_version(self):
        notes = "### Features\n\n- Current release.\n\n---\n\n### 功能\n\n- 本次更新。\n"
        self.write("CHANGELOG.md", f"## 1.2.3\n\n{notes}\n## 1.2.2\n\n- Older release.\n")
        self.assertEqual(ci.release_notes(self.root, "v1.2.3"), notes)

    def test_duplicate_release_sections_do_not_silently_drop_notes(self):
        self.write("CHANGELOG.md", "## 1.2.3\n\nEnglish\n\n## [1.2.3] - 2026-11-17\n\n中文\n")
        with self.assertRaisesRegex(ValueError, "duplicate sections"):
            ci.release_notes(self.root, "v1.2.3")

    def test_dated_bracketed_release_heading_keeps_subheadings(self):
        self.write("CHANGELOG.md", "# Changelog\n\n## [1.2.3] - 2026-11-17\n\n### Features\n\n- Current release.\n")
        self.assertEqual(ci.release_notes(self.root, "v1.2.3"), "### Features\n\n- Current release.\n")

    def test_empty_release_section_does_not_borrow_older_notes(self):
        self.write("CHANGELOG.md", "# Changelog\n\n## 1.2.3\n\n## 1.2.2\n\n- Older release.\n")
        with self.assertRaises(ValueError):
            ci.release_notes(self.root, "v1.2.3")

    def test_release_assets_use_flat_checksums_for_github_downloads(self):
        self.downloaded()
        with patch.dict("os.environ", {"GITHUB_STEP_SUMMARY": ""}):
            ci.gather(self.root)
        paths = ci.release_assets(self.root)
        directory = self.root / "build/release-assets"
        self.assertEqual(len(paths), 5)
        for line in (directory / "SHA256SUMS").read_text(encoding="utf-8").splitlines():
            digest, filename = line.split("  ", 1)
            self.assertNotIn("/", filename)
            self.assertEqual(digest, hashlib.sha256((directory / filename).read_bytes()).hexdigest())

    def test_publish_matrix_pairs_each_installable_jar_with_both_platforms(self):
        self.downloaded()
        paths = ci.gather(self.root)
        matrix = ci.publish_matrix(self.root, "both")["include"]
        self.assertEqual(len(matrix), 10)
        self.assertEqual({self.root / job["file"] for job in matrix}, set(paths))
        for path in paths:
            jobs = [job for job in matrix if self.root / job["file"] == path]
            self.assertEqual({job["platform"] for job in jobs}, {"curseforge", "modrinth"})
            self.assertEqual(len({job["version"] for job in jobs}), 1)
        self.assertEqual(len({job["version"] for job in matrix}), len(paths))

    def test_publish_matrix_limits_a_manual_upload_to_the_selected_platform_and_target(self):
        self.assertEqual(ci.publish_matrix(self.root, "modrinth", "fabric:26.3")["include"], [{
            "platform": "modrinth",
            "loader": "fabric",
            "minecraft": "26.3",
            "file": "build/releases/fabric/clean-f3-v1.2.3-fabric-0.166.2+26.3mc.jar",
            "version": "1.2.3+mc26.3-fabric",
        }])


if __name__ == "__main__":
    unittest.main()
