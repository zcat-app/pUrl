import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import verification_queue as queue
from verify_instrumentation import verify


def cell(name, *deps):
    return dict(id=name, sdk=30, test='crypto.crab.app.purl.ui.SomeTest#run', requires=list(deps))


class QueueTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.out = Path(tmp.name) / 'logs'
        self.plan = [cell('base'), cell('dependent', 'base'), cell('next', 'dependent'), cell('independent')]

    def test_skip_transitive_and_continue_independent(self):
        seen = []
        def run(item, directory):
            seen.append(item['id'])
            return ('guest-health' if len(seen) == 1 else 'pass'), True
        self.assertEqual(1, queue.execute(self.plan, self.out, run))
        self.assertEqual(seen, ['base', 'independent'])
        rows = [json.loads(row) for row in (self.out/'results.jsonl').read_text().splitlines()]
        self.assertEqual([r['status'] for r in rows], ['guest-health','blocked','blocked','pass'])

    def test_stop_even_independent_on_missing_cleanup(self):
        with patch.object(queue.subprocess, 'run') as invoke:
            invoke.return_value.returncode = 1
            self.assertEqual(1, queue.execute(self.plan, self.out))
            self.assertEqual(1, invoke.call_count)

    def test_exact_runner_protocol(self):
        def run(command, cwd, env, stdin, stdout, stderr):
            self.assertEqual(subprocess.DEVNULL, stdin)
            self.assertEqual([queue.RUNNER, '--full'], command)
            self.assertEqual('1', env['PURL_TEST_READ_ONLY'])
            self.assertEqual('Purl_P053_API30_ReadOnly', env['PURL_TEST_AVD'])
            self.assertEqual(cell('one')['test'], env['PURL_TEST_CLASS'])
            print(f'Test emulator stopped. Result: 0. Logs: {self.out}', file=stdout)
            return subprocess.CompletedProcess(command, 0)
        with patch.object(queue.subprocess, 'run', run):
            self.assertEqual(1, queue.execute([cell('one')], self.out))
            (self.out/'queue-cleanup.ok').touch()
            self.assertEqual(('pass', True), queue.run_cell(cell('two'), self.out))

    def test_reject_entire_bad_plan_before_start(self):
        for bad in [cell('base'), cell('bad','later'), dict(cell('bad'),sdk=31),
                    dict(cell('bad'),test='*'),dict(cell('bad'),command='arbitrary')]:
            with self.assertRaises(ValueError):
                queue.execute([cell('base'),bad],self.out)
            self.assertFalse(self.out.exists())

    def test_exact_status_rejects_empty_failed_skipped_extra_and_wrong_identity(self):
        selected = cell('one')['test']
        cls, method = selected.split('#')
        block = (f'INSTRUMENTATION_STATUS: class={cls}\nINSTRUMENTATION_STATUS: test={method}\n'
                 'INSTRUMENTATION_STATUS: numtests=1\nINSTRUMENTATION_STATUS_CODE: ')
        log = block + '1\n' + block + '0\nOK (1 test)\nINSTRUMENTATION_CODE: -1\n'
        verify(log,selected)
        for bad in ['',log.replace('CODE: 0','CODE: -2'),log.replace('CODE: 0','CODE: -3'),
                    log+log,log.replace('test=run','test=runner'),log.replace('CODE: -1','CODE: 0')]:
            with self.assertRaises(ValueError):
                verify(bad,selected)

    def test_before_boot_build_failure_stops_dispatch(self):
        def fail_build(command, cwd, env, stdin, stdout, stderr):
            self.assertEqual(subprocess.DEVNULL, stdin)
            print('Phase 1: focused queue APK assembly only.', file=stdout)
            print(f'Test emulator stopped. Result: 1. Logs: {self.out}', file=stdout)
            return subprocess.CompletedProcess(command, 1)
        with patch.object(queue.subprocess, 'run', fail_build):
            self.assertEqual(1, queue.execute(self.plan, self.out))
        rows = [json.loads(row) for row in (self.out/'results.jsonl').read_text().splitlines()]
        self.assertEqual([r['status'] for r in rows], ['build','stopped','stopped','stopped'])

    def test_diagnostics(self):
        self.assertEqual('queue-refused', queue.classify('Queue guest SDK mismatch', ''))
        self.assertEqual('selection', queue.classify('ValueError: Unexpected instrumentation test', ''))
        self.assertEqual('assertion', queue.classify('ValueError: Incomplete or failed instrumentation', 'AssertionError'))
        self.assertEqual('guest-health', queue.classify('Emulator UI is unhealthy', ''))
        self.assertEqual('assertion', queue.classify('', 'AssertionError'))
        self.assertEqual('dialog-focus', queue.classify('', 'RootViewWithoutFocusException'))
        self.assertEqual('build', queue.classify('Phase 1:', ''))
        self.assertEqual('unclassified', queue.classify('Phase 1: Phase 2:', ''))

if __name__ == '__main__':
    unittest.main()
