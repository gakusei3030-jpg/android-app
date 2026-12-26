"""Checks that all supported app locales expose the same shell resource keys."""
import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1] / "app" / "src" / "main" / "res"
LOCALES = ("values", "values-ar", "values-en", "values-ja", "values-es", "values-tr")
REQUIRED = {
    "app_name", "domain_tasks", "domain_journal", "domain_knowledge",
    "nav_today", "nav_library", "nav_planning", "nav_history", "nav_reports",
    "theme_toggle", "language_title", "language_arabic", "language_english",
    "language_japanese", "language_spanish", "language_turkish",
    "date_gregorian", "date_hijri", "knowledge_title",
    "knowledge_coming_soon", "knowledge_scope", "knowledge_local_status",
}


class LocalizationResourceTests(unittest.TestCase):
    def test_all_supported_locales_have_the_same_complete_shell_keys(self):
        key_sets = {}
        for locale in LOCALES:
            path = ROOT / locale / "strings.xml"
            self.assertTrue(path.is_file(), f"Missing locale resources: {locale}")
            root = ET.parse(path).getroot()
            key_sets[locale] = {node.attrib["name"] for node in root.findall("string")}
            self.assertTrue(REQUIRED <= key_sets[locale], f"Missing keys in {locale}: {REQUIRED - key_sets[locale]}")
            for node in root.findall("string"):
                self.assertTrue((node.text or "").strip(), f"Empty string in {locale}: {node.attrib['name']}")
        expected = key_sets["values"]
        for locale, keys in key_sets.items():
            self.assertEqual(keys, expected, f"Resource key mismatch in {locale}")

    def test_manifest_uses_localized_app_name_and_supports_rtl(self):
        manifest = (ROOT.parent / "AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn('android:label="@string/app_name"', manifest)
        self.assertIn('android:supportsRtl="true"', manifest)


if __name__ == "__main__":
    unittest.main()
