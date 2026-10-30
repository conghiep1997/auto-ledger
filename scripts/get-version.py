"""Extract versionName from app/build.gradle.kts."""
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
gradle_file = ROOT / "app" / "build.gradle.kts"

match = re.search(r'versionName\s*=\s*"([^"]+)"', gradle_file.read_text(encoding="utf-8"))
if not match:
    raise SystemExit("versionName not found in app/build.gradle.kts")
print(match.group(1).strip())
