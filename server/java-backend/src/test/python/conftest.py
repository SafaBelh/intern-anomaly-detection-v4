import json
import sys
from pathlib import Path

import pytest


BACKEND_ROOT = Path(__file__).resolve().parents[3]
SCRIPTS_DIR = BACKEND_ROOT / "src" / "main" / "resources" / "scripts"
sys.path.insert(0, str(SCRIPTS_DIR))


@pytest.fixture
def load_fixture():
    fixture_dir = Path(__file__).parent / "fixtures"

    def load(name):
        return json.loads((fixture_dir / name).read_text(encoding="utf-8"))

    return load
