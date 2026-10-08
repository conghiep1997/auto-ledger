"""Checks the verifier's false-pass and output-bounding boundaries without Android."""
from contextlib import redirect_stdout
from io import StringIO
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import verify


class VerificationRunnerTest(unittest.TestCase):
    def invoke(self, program, expected_exit=None):
        with tempfile.TemporaryDirectory() as folder, patch.object(verify, "LOGS", Path(folder)):
            output = StringIO()
            with redirect_stdout(output):
                if expected_exit is None:
                    verify.run_logged([sys.executable, "-c", program], "probe", os.environ.copy(), require_instrumentation=True)
                else:
                    with self.assertRaises(SystemExit) as failure:
                        verify.run_logged([sys.executable, "-c", program], "probe", os.environ.copy(), require_instrumentation=True)
                    self.assertEqual(expected_exit, failure.exception.code)
            logs = list(Path(folder).glob("*.log"))
            self.assertEqual(1, len(logs))
            return output.getvalue(), logs[0].read_text(encoding="utf-8")

    def test_native_stderr_and_large_output_are_logged_without_false_failure(self):
        output, log = self.invoke("import sys; print('graphics diagnostic',file=sys.stderr); print('detail\\n'*2000); print('OK (2 tests)')")
        self.assertIn("PASS", output)
        self.assertLess(len(output), 500)
        self.assertIn("graphics diagnostic", log)
        self.assertGreater(len(log), 10000)

    def test_adb_zero_exit_without_junit_success_is_failure(self):
        self.invoke("print('INSTRUMENTATION_FAILED: Process crashed')", expected_exit=1)

    def test_failed_instrumentation_cannot_be_masked_by_success_text(self):
        self.invoke("print('OK (2 tests)'); print('FAILURES!!!')", expected_exit=1)

    def test_nonzero_process_exit_is_preserved(self):
        self.invoke("import sys; print('OK (2 tests)'); sys.exit(7)", expected_exit=7)

    def test_zero_tests_is_not_accepted(self):
        self.invoke("print('OK (0 tests)')", expected_exit=1)

    def test_dry_run_has_no_subprocess_side_effect(self):
        with patch.object(verify.subprocess, "run", side_effect=AssertionError("must not run")), redirect_stdout(StringIO()):
            verify.run_logged(["adb", "install", "-r", "example.apk"], "probe", {}, dry_run=True)


if __name__ == "__main__":
    unittest.main()
