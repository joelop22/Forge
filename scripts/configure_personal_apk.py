#!/usr/bin/env python3
"""Insert private Firebase client config into an unsigned CI APK. Align and sign the result.

The public source/CI APK intentionally contains an unconfigured placeholder. Do not upload
this configured intermediate or a user's configuration to a public repository/artifact store.
"""
import argparse
import json
import re
import zipfile
from pathlib import Path


def validate(config):
    if "private_key" in config or "client_email" in config:
        raise ValueError("Service-account credentials must never be packaged in an Android APK")
    if config.get("packageName") != "com.joel.forge":
        raise ValueError("Configuration is not for FORGE Android")
    number = str(config.get("projectNumber", ""))
    if not re.fullmatch(r"[0-9]{6,20}", number):
        raise ValueError("Invalid Firebase project number")
    if not config.get("appId", "").startswith("1:" + number + ":android:"):
        raise ValueError("Firebase app ID does not match the project")
    if not re.fullmatch(r"AIza[A-Za-z0-9_-]{35}", config.get("apiKey", "")):
        raise ValueError("Invalid Firebase client key")


def configure_apk(unsigned_apk, config_path, output_apk):
    config = json.loads(Path(config_path).read_text())
    validate(config)
    with zipfile.ZipFile(unsigned_apk) as source:
        # AAPT can shorten release resource paths, e.g. res/lb.json. Locate the
        # unique exact placeholder rather than assuming the source filename.
        candidates = []
        for entry in source.infolist():
            if (entry.filename.startswith("res/") and entry.filename.endswith(".json")
                    and entry.file_size <= 16384):
                try:
                    if json.loads(source.read(entry)) == {"configured": False}:
                        candidates.append(entry.filename)
                except (ValueError, UnicodeDecodeError):
                    pass
        if len(candidates) != 1 or source.namelist().count(candidates[0]) != 1:
            raise ValueError("APK does not contain exactly one Firebase config placeholder")
        target = candidates[0]
        with zipfile.ZipFile(output_apk, "w") as result:
            for entry in source.infolist():
                if entry.filename == target:
                    result.writestr(entry, json.dumps(config).encode())
                else:
                    result.writestr(entry, source.read(entry.filename))
    with zipfile.ZipFile(output_apk) as check:
        if json.loads(check.read(target)) != config:
            raise ValueError("Configured APK failed verification")
    Path(output_apk).chmod(0o600)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("unsigned_apk", type=Path)
    parser.add_argument("private_config", type=Path)
    parser.add_argument("output_apk", type=Path)
    args = parser.parse_args()
    if args.output_apk.resolve() == args.unsigned_apk.resolve():
        parser.error("Use a separate output APK")
    configure_apk(args.unsigned_apk, args.private_config, args.output_apk)
    print("Private configuration inserted and verified. APK still requires alignment and signing.")
