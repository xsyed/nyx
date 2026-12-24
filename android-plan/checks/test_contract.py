"""Run with python3 -B android-plan/checks/test_contract.py [django_fixture_path]."""
import json
from pathlib import Path
import sys
import unittest
from uuid import UUID


PLAN = Path(__file__).resolve().parents[1]
FIXTURE = PLAN / 'fixtures/mobile-v1.json'
MIRROR = PLAN.parent.parent / 'django-expense-month/tests/fixtures/mobile-v1.json'
PREFIX = '/expense-tracker/api/mobile/v1/'
MAX_AMOUNT = 9_999_999_999
MAX_LONG = 2**63 - 1


def unique_object(pairs):
    obj = dict(pairs)
    if len(obj) != len(pairs):
        raise ValueError('Duplicate field in mobile v1 fixture')
    return obj


def read_fixture(path):
    if not path.is_file():
        raise FileNotFoundError(f'Missing mobile v1 fixture at {path}. Pass the Django fixture as the first argument.')
    return json.loads(path.read_text(encoding='utf-8'), object_pairs_hook=unique_object)


def name(choice):
    return choice['name'] if choice else None


def ledger(entries):
    income = sum(row['amount_hundredths'] for row in entries if row['direction'] == 'income')
    costs = {}
    for row in entries:
        if row['direction'] == 'expense':
            category = name(row['category'])
            costs[category] = costs.get(category, 0) + row['amount_hundredths']
    return income, costs


def edited_totals(entries, limits):
    income, costs = ledger(entries)
    expenses = sum(costs.values())
    covered = sum(costs.get(category, 0) for category in limits)
    return dict(income_hundredths=income, expenses_hundredths=expenses, net_hundredths=income - expenses,
                food_hundredths=costs['Food'], covered_hundredths=covered, left_hundredths=sum(limits.values()) - covered)


class ContractTests(unittest.TestCase):
    def compare(self, local, mirror, path='v1'):
        # Equality alone treats true, 1 and 1.0 as interchangeable.
        self.assertIs(type(local), type(mirror), path)
        if isinstance(local, dict):
            self.assertEqual(set(local), set(mirror), path)
            for key, value in local.items():
                self.compare(value, mirror[key], f'{path}.{key}')
        elif isinstance(local, list):
            self.assertEqual(len(local), len(mirror), path)
            for i, value in enumerate(local):
                self.compare(value, mirror[i], f'{path}[{i}]')
        else:
            self.assertEqual(local, mirror, path)
            self.assertNotIsInstance(local, float, path)
            if type(local) is int:
                self.assertTrue(-2**63 <= local <= MAX_LONG, path)
            if path.endswith(('.id', '_id')) and local is not None:
                self.assertTrue(type(local) is int and 1 <= local <= MAX_LONG, path)

    def body(self, case):
        return self.examples[case]['response']['body']

    def check_read(self, case):
        month = self.body(case)
        period, today = month['period'], month['today']
        self.assertEqual(self.examples[case]['request'],
                         dict(method='GET', path=f'{PREFIX}months/{period}/?today={today}'))
        self.assertEqual(self.examples[case]['response']['status'], 200)
        self.assertIn('label', month)
        rows = month['entries']
        self.assertEqual(rows, sorted(rows, key=lambda r: (r['date'], r['id']), reverse=True))
        income, costs = ledger(rows)
        for row in rows:
            self.assertEqual(row['assigned_period'], period)
            self.assertIn('account', row)
            self.assertIn('category', row)
            amount = row['amount_hundredths']
            self.assertTrue(type(amount) is int and 1 <= amount <= MAX_AMOUNT)
            self.assertIn(row['direction'], ('expense', 'income', 'unassigned'))
        summary, spending = month['summary'], month['spending']
        self.assertEqual({name(b['category']): b['amount_hundredths'] for b in spending['buckets']}, costs)
        self.assertEqual(spending['total_hundredths'], sum(costs.values()))
        self.assertEqual(summary['income_hundredths'], income)
        self.assertEqual(summary['expenses_hundredths'], sum(costs.values()))
        self.assertEqual(summary['net_hundredths'], income - sum(costs.values()))
        self.assertEqual(summary['daily'][-1]['closing_hundredths'], summary['net_hundredths'])
        self.check_budget(month)

    def check_budget(self, month):
        budget = month['budgets']
        rows = month['entries'] + month['extra_budget_entries']
        self.assertEqual(len({r['id'] for r in rows}), len(rows))
        allocated = covered = 0
        for line in budget['lines']:
            dated = [r for r in rows if r['direction'] == 'expense' and r['category'] == line['category']
                     and r['date'][:7] == month['period']]
            self.assertCountEqual(line['entry_ids'], [r['id'] for r in dated])
            spent = sum(r['amount_hundredths'] for r in dated)
            self.assertEqual(line['spent_hundredths'], spent)
            self.assertEqual(line['remaining_hundredths'], line['limit_hundredths'] - spent)
            allocated += line['limit_hundredths']
            covered += spent
        self.assertEqual((budget['allocated_hundredths'], budget['covered_hundredths'], budget['left_hundredths']),
                         (allocated, covered, allocated - covered))

    def check_stream(self):
        source = read_fixture(PLAN / 'fixtures/stream.json')
        month = self.body('stream')
        rows = month['entries']
        self.assertEqual(month['today'], source['businessDate'])
        self.assertCountEqual([dict(id=r['id'], date=r['date'], description=r['description'], direction=r['direction'],
                                    amount_hundredths=r['amount_hundredths'], category=name(r['category']),
                                    account=name(r['account'])) for r in rows], source['months']['2026-12']['rows'])
        self.assertEqual({name(line['category']): line['limit_hundredths'] for line in month['budgets']['lines']},
                         source['limits'])
        self.assertEqual((month['summary']['net_hundredths'], month['budgets']['left_hundredths']), (166000, 101100))
        for case, entry_id, after, left in [('edit_groceries', 12001, 5020, 100600),
                                            ('edit_unbudgeted', 12004, 7500, 101100)]:
            example = self.examples[case]
            self.assertEqual(example['request']['body']['amount_hundredths'], after)
            self.assertEqual(self.body(case)['entry_id'], entry_id)
            edited = [dict(r, amount_hundredths=after) if r['id'] == entry_id else r for r in rows]
            result = edited_totals(edited, source['limits'])
            self.assertEqual(example['expected_after_read'], result)
            self.assertEqual((result['net_hundredths'], result['left_hundredths']), (165500, left))

    def check_scenarios(self):
        five = self.body('five_rows')
        choices = self.body('choices')
        self.assertEqual(self.examples['choices']['request'], dict(method='GET', path=PREFIX + 'choices/'))
        self.assertEqual(five['spending']['categories'], [c for c in choices['categories'] if c['direction'] == 'expense'])
        self.assertIn(five['entries'][-1]['category'], choices['categories'])
        self.assertIn(five['entries'][-1]['account'], choices['accounts'])
        self.assertEqual(len(five['entries']), 5)
        self.assertEqual((five['summary']['net_hundredths'], five['summary']['expenses_hundredths'],
                          five['budgets']['left_hundredths']), (77000, 23000, 7475))
        self.assertEqual(five['entries'][0]['direction'], 'unassigned')
        self.assertIsNone(five['entries'][1]['category'])
        self.assertEqual(five['entries'][2]['category']['expense_type'], 'savings_transfer')
        self.assertIsNone(five['goals'][1]['period'])
        self.assertIsNone(five['goals'][1]['deadline'])
        cross = self.body('cross_month')
        late, early = cross['entries']
        self.assertEqual((late['date'], early['date']), ('2027-01-01', '2026-11-30'))
        self.assertEqual(cross['summary']['daily'], [
            dict(date='2026-12-01', closing_hundredths=50000, adjusted_entry_ids=[early['id']]),
            dict(date='2026-12-02', closing_hundredths=45500, adjusted_entry_ids=[late['id']])])
        self.assertEqual(self.body('one_point')['summary']['daily'], [
            dict(date='2026-12-01', closing_hundredths=45500, adjusted_entry_ids=[late['id'], early['id']])])
        absent, empty = self.body('absent_month'), self.body('empty_month')
        self.assertEqual((absent['month_id'], absent['label'], absent['entries']), (None, None, []))
        self.assertEqual(absent['extra_budget_entries'], [late])
        self.assertEqual((absent['budgets']['covered_hundredths'], absent['budgets']['left_hundredths']), (4500, 0))
        self.assertIsNotNone(empty['month_id'])
        self.assertEqual((empty['entries'], empty['budgets']['lines']), ([], []))

    def check_writes(self):
        for case in ('create_minimum', 'create_maximum', 'edit_groceries', 'edit_unbudgeted', 'edit_date', 'delete'):
            request, receipt = self.examples[case]['request'], self.body(case)
            action = case.split('_')[0]
            create = action == 'create'
            self.assertEqual(request['method'], 'POST')
            target = 'months/2027-01/transactions/' if create else f"transactions/{receipt['entry_id']}/{action}/"
            self.assertEqual(request['path'], PREFIX + target)
            self.assertEqual(self.examples[case]['response']['status'], 201 if create else 200)
            self.assertEqual(receipt['action'], action)
            self.assertEqual(receipt['operation_key'], request['body']['operation_key'])
            self.assertEqual(UUID(receipt['operation_key']).version, 4)
            self.assertEqual(receipt['version'] is None, action == 'delete')
            periods = {'2027-01'}
            if not create:
                original = next(row for source in ('stream', 'cross_month') for row in self.body(source)['entries']
                                if row['id'] == receipt['entry_id'])
                self.assertEqual(request['body']['expected_version'], original['version'])
                periods = {original['assigned_period'], original['date'][:7]}
                if 'date' in request['body']:
                    periods.add(request['body']['date'][:7])
            self.assertCountEqual(receipt['affected_periods'], periods)
        self.assertIsNone(self.examples['edit_date']['request']['body']['account_id'])
        self.assertNotIn('account_id', self.examples['edit_groceries']['request']['body'])
        minimum = self.examples['create_minimum']['request']['body']
        self.assertIsNone(minimum['account_id'])
        self.assertIsNone(minimum['category_id'])
        self.assertEqual(self.examples['reused_key']['request']['body'], dict(minimum, amount_hundredths=2))
        for case, amount in [('create_minimum', 1), ('create_maximum', MAX_AMOUNT),
                             ('zero', 0), ('too_large', MAX_AMOUNT + 1)]:
            self.assertEqual(self.examples[case]['request']['body']['amount_hundredths'], amount)

    def check_errors(self):
        for case, status, code in [('expired', 401, 'unauthorized'), ('denied', 403, 'forbidden'),
                                   ('foreign_entry', 404, 'not_found'), ('missing_entry', 404, 'not_found'),
                                   ('stale', 409, 'stale_version'), ('reused_key', 409, 'operation_key_mismatch'),
                                   ('limited', 429, 'rate_limited'), ('unavailable', 503, 'unavailable')]:
            self.assertEqual(self.examples[case]['response'], dict(
                status=status, body=dict(code=code, field_errors=None, retryable=status in (429, 503))))
        for case, field, code in [('zero', 'amount_hundredths', 'out_of_range'),
                                  ('too_large', 'amount_hundredths', 'out_of_range'),
                                  ('foreign_category', 'category_id', 'invalid_choice'),
                                  ('missing_today', 'today', 'required'), ('invalid_today', 'today', 'invalid_date')]:
            self.assertEqual(self.examples[case]['response'], dict(
                status=400, body=dict(code='invalid_fields', field_errors={field: [code]}, retryable=False)))

    def test_contractExamplesAgree(self):
        data = read_fixture(FIXTURE)
        self.compare(data, read_fixture(MIRROR))
        self.assertEqual(data['version'], 'v1')
        self.assertEqual(data['bounds'], dict(long=[-2**63, MAX_LONG], id=[1, MAX_LONG], amount_hundredths=[1, MAX_AMOUNT]))
        self.examples = data['examples']
        for case in ('stream', 'five_rows', 'cross_month', 'one_point', 'absent_month', 'empty_month'):
            with self.subTest(case=case):
                self.check_read(case)
        self.check_stream()
        self.check_scenarios()
        self.check_writes()
        self.check_errors()


if __name__ == '__main__':
    if len(sys.argv) > 1 and not sys.argv[1].startswith('-'):
        MIRROR = Path(sys.argv.pop(1))
    unittest.main(verbosity=2)
