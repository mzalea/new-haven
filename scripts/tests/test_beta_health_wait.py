"""A live console can precede Docker's first periodic health probe."""
from pathlib import Path
import sys
import unittest
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'scripts/release'))
import deliver


class BetaHealthWaitTest(unittest.TestCase):
    def test_starting_then_healthy(self):
        with mock.patch.object(deliver, 'run', side_effect=['starting\n', 'healthy\n']), mock.patch.object(deliver.time, 'sleep') as sleep:
            deliver.wait_beta_health()
            sleep.assert_called_once_with(2)

    def test_unhealthy_and_unknown_fail(self):
        for status in ('unhealthy', '', '<no value>'):
            with self.subTest(status=status), mock.patch.object(deliver, 'run', return_value=status), mock.patch.object(deliver.time, 'sleep') as sleep:
                with self.assertRaisesRegex(ValueError, 'Beta is not healthy'):
                    deliver.wait_beta_health()
                sleep.assert_not_called()

    def test_starting_has_bounded_deadline(self):
        with mock.patch.object(deliver, 'run', return_value='starting'), mock.patch.object(deliver.time, 'monotonic', side_effect=[0, 91]), mock.patch.object(deliver.time, 'sleep') as sleep:
            with self.assertRaisesRegex(ValueError, 'Beta is not healthy'):
                deliver.wait_beta_health()
            sleep.assert_not_called()
