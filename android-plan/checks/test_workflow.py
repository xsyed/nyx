"""Planning and Git checks only. No Gradle, workers, device or project Git changes."""
import json
import os
from pathlib import Path
import re
import runpy
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]
PLAN = ROOT / 'android-plan'
RUNNER = runpy.run_path(str(ROOT / 'android-loop.py'))


class PlanningTests(unittest.TestCase):
    def test_tasks_and_queue(self):
        self.assertEqual(Path.cwd(), ROOT)
        queue = RUNNER['load_plan'](inspect_draft=True)
        if not queue['approved']:
            with self.assertRaisesRegex(RuntimeError, 'draft'):
                RUNNER['load_plan']()
        self.assertEqual(queue['avd'], 'Pixel-9')
        seen, criteria, methods = set(), set(), set()
        index = (PLAN / 'plan.md').read_text()
        for file in sorted((PLAN / 'tasks').glob('*.md')):
            self.assertRegex(file.name, r'^\d+-[a-z0-9]+(-[a-z0-9]+)*\.md$')
            self.assertEqual(index.count('tasks/' + file.name), 1)
            body = file.read_text()
            self.assertLess(len(body.splitlines()), 200)
            for title in ('Goal', 'Description', 'Acceptance Criteria', 'Dependencies'):
                self.assertIn('## ' + title + '\n', body)
            deps = body.split('## Dependencies\n')[-1].strip()
            if deps != 'None':
                parents = re.findall(r'\(([^)]+\.md)\)', deps)
                self.assertTrue(parents and set(parents) <= seen)
            seen.add(file.name)
            checks = re.findall(r'^- \[ \] (.+)$', body, re.M)
            self.assertTrue(checks)
            for item in checks:
                self.assertNotIn(item, criteria)
                criteria.add(item)
        for task in queue['tasks']:
            body = (PLAN / 'tasks' / (task['id'] + '.md')).read_text()
            self.assertIn('· Loop', body)
            for name in filter(None, [task['unit'], task['device']]):
                self.assertNotIn(name, methods)
                self.assertIn('`' + name + '`', body)
                methods.add(name)
            self.assertEqual(bool(task['device']), bool(task['screens']))
            for screen in task['screens']:
                ref = Path(screen['reference'])
                self.assertEqual(ref.stem, screen['fixture'])
                self.assertIn(str(ref), body)
                self.assertTrue(ref.read_bytes().startswith(b'\x89PNG\r\n\x1a\n'))

    def test_fixture(self):
        data = json.loads((PLAN / 'fixtures/stream.json').read_text())
        ids = set()
        for period, month in data['months'].items():
            income, costs = 0, {}
            self.assertEqual(len(month['rows']), 30)
            for row in month['rows']:
                self.assertNotIn(row['id'], ids)
                ids.add(row['id'])
                self.assertEqual(row['date'][:7], period)
                if row['direction'] == 'income':
                    income += row['amount_hundredths']
                else:
                    name = row['category']
                    costs[name] = costs.get(name, 0) + row['amount_hundredths']
            spent = sum(costs.values())
            covered = sum(costs.get(k, 0) for k in data['limits'])
            left = sum(data['limits'].values()) - covered
            self.assertEqual(month['expected'], dict(income=income, expenses=spent, net=income-spent,
                                                     amounts=costs, covered=covered, left=left))
        dec = data['months']['2026-12']['expected']
        self.assertEqual((dec['net'], dec['left']), (166000, 101100))


class LocalCommitTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.addCleanup(os.chdir, Path.cwd())
        os.chdir(tmp.name)
        self.git = RUNNER['git']
        self.git('init', '-q', '-b', 'main')
        self.git('config', 'user.name', 'Fixture')
        self.git('config', 'user.email', 'test@example.invalid')
        self.git('config', 'commit.gpgsign', 'false')
        self.git('commit', '-qm', 'baseline', '--allow-empty')
        self.head = self.git('rev-parse', 'HEAD')
        self.source = Path('app/src/sample.txt')
        self.source.parent.mkdir(parents=True)
        self.source.write_text('reviewed\n')
        self.reviewed = RUNNER['snapshot']()

    def commit(self):
        return RUNNER['commit_reviewed']('fixture', 'app/src/', self.head, self.reviewed)

    def test_local_commits_and_resume(self):
        self.head = self.commit()
        self.assertFalse(self.git('status', '--porcelain'))
        self.assertEqual(self.commit(), self.head)
        self.source.write_text('next reviewed task\n')
        self.reviewed = RUNNER['snapshot']()
        self.assertNotEqual(self.commit(), self.head)
        self.assertEqual(self.git('rev-list', '--count', 'HEAD'), '3')
        self.assertFalse(self.git('remote'))

    def test_refuses_unreviewed_edits(self):
        self.source.write_text('changed after review\n')
        with self.assertRaises(RuntimeError):
            self.commit()
        self.assertEqual(self.git('rev-parse', 'HEAD'), self.head)

    def test_refuses_existing_staged_file(self):
        self.git('add', 'app/src/sample.txt')
        with self.assertRaises(RuntimeError):
            self.commit()
        self.assertEqual(self.git('rev-parse', 'HEAD'), self.head)

    def test_refuses_unrelated_files(self):
        Path('outside.txt').write_text('unrelated\n')
        self.reviewed = RUNNER['snapshot']()
        with self.assertRaises(RuntimeError):
            self.commit()
        self.assertEqual(self.git('rev-parse', 'HEAD'), self.head)


if __name__ == '__main__':
    unittest.main()
