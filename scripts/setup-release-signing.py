"""Create a persistent local release identity; never replace an existing key."""
import os
from pathlib import Path
import secrets
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
directory = ROOT / ".android-local"
properties = directory / "release-signing.properties"
keystore = directory / "autoledger-release.p12"

if properties.exists():
    if not keystore.exists():
        raise SystemExit("Signing properties exist but key is missing. Restore your backup.")
    print("Existing release identity preserved.")
else:
    if keystore.exists():
        raise SystemExit("Existing key preserved. Restore its signing properties from backup.")
    keytool = shutil.which("keytool")
    if not keytool:
        raise SystemExit("keytool is required (Android Studio JBR or JDK).")
    directory.mkdir(parents=True, exist_ok=True)
    password = secrets.token_urlsafe(36)
    env = os.environ.copy()
    env["AUTOLEDGER_KEY_PASSWORD"] = password
    subprocess.run([
        keytool, "-genkeypair", "-keystore", str(keystore), "-storetype", "PKCS12",
        "-storepass:env", "AUTOLEDGER_KEY_PASSWORD", "-keypass:env", "AUTOLEDGER_KEY_PASSWORD",
        "-alias", "autoledger", "-keyalg", "RSA", "-keysize", "3072",
        "-validity", "10000", "-dname", "CN=AutoLedger, O=HipeTeam", "-noprompt",
    ], env=env, check=True, capture_output=True)
    properties.write_text(
        "storeFile=.android-local/autoledger-release.p12\n"
        f"storePassword={password}\nkeyAlias=autoledger\nkeyPassword={password}\n",
        encoding="utf-8",
    )
    print("Release identity created in .android-local. Back up the key and properties securely.")

keytool = shutil.which("keytool")
if not keytool:
    raise SystemExit("keytool is required to export the public certificate.")
settings = dict(line.split("=", 1) for line in properties.read_text(encoding="utf-8").splitlines()
                if "=" in line)
env = os.environ.copy()
env["AUTOLEDGER_KEY_PASSWORD"] = settings["storePassword"]
certificate = directory / "autoledger-release-cert.pem"
subprocess.run([
    keytool, "-exportcert", "-rfc", "-keystore", str(ROOT / settings["storeFile"]),
    "-storepass:env", "AUTOLEDGER_KEY_PASSWORD", "-alias", settings["keyAlias"],
    "-file", str(certificate),
], env=env, check=True, capture_output=True)
print("Public certificate exported to .android-local/autoledger-release-cert.pem.")
