import json
import tempfile
import unittest
import zipfile
from pathlib import Path

from configure_personal_apk import configure_apk


class PersonalApkTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.source = self.root / 'unsigned.apk'
        self.output = self.root / 'configured.apk'
        self.config = self.root / 'client.json'
        self.client = dict(packageName='com.joel.forge', projectNumber='123456789012',
                           appId='1:123456789012:android:fake', apiKey='AIza' + 'x' * 35)
        self.config.write_text(json.dumps(self.client))

    def make_apk(self, entries):
        with zipfile.ZipFile(self.source, 'w') as apk:
            for name, content in entries.items():
                apk.writestr(name, content)

    def test_shortened_release_path_preserves_other_entries_and_original(self):
        self.make_apk({'res/lb.json': '{"configured": false}', 'classes.dex': b'unchanged'})
        original = self.source.read_bytes()
        configure_apk(self.source, self.config, self.output)
        self.assertEqual(original, self.source.read_bytes())
        with zipfile.ZipFile(self.output) as apk:
            self.assertEqual(self.client, json.loads(apk.read('res/lb.json')))
            self.assertEqual(b'unchanged', apk.read('classes.dex'))

    def test_ambiguous_placeholders_rejected(self):
        self.make_apk({'res/a.json': '{"configured": false}',
                       'res/b.json': '{"configured": false}'})
        with self.assertRaises(ValueError):
            configure_apk(self.source, self.config, self.output)
        self.assertFalse(self.output.exists())

    def test_already_configured_apk_rejected(self):
        self.make_apk({'res/a.json': json.dumps(self.client)})
        with self.assertRaises(ValueError):
            configure_apk(self.source, self.config, self.output)
        self.assertFalse(self.output.exists())

    def test_service_account_config_rejected(self):
        self.make_apk({'res/a.json': '{"configured": false}'})
        self.client['private_key'] = 'never package this'
        self.config.write_text(json.dumps(self.client))
        with self.assertRaises(ValueError):
            configure_apk(self.source, self.config, self.output)
        self.assertFalse(self.output.exists())


if __name__ == '__main__':
    unittest.main()
