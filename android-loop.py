#!/usr/bin/env python3
"""Serial Codex worker, local Android checks and independent review. Python 3.9+."""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import signal
import subprocess as sp
import sys
import time
import xml.etree.ElementTree as ET

# GUI-launched shells may have a shorter PATH than an interactive terminal.
sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or str(Path.home()/'Library/Android/sdk')
os.environ.setdefault('ANDROID_HOME', sdk)
os.environ['PATH'] += os.pathsep + os.pathsep.join([sdk+'/platform-tools', sdk+'/emulator',
    '/Applications/ChatGPT.app/Contents/Resources/codex-cli/CodexCLI.app/Contents/MacOS',
    '/opt/homebrew/bin','/usr/local/bin'])

PLAN = Path('android-plan')
OUT = Path('.android-loop')
STATE = OUT / 'state.json'
STOP = OUT / 'STOP'


def check(ok, reason):
    if not ok:
        raise RuntimeError(reason)


def write_json(path, data):
    temp = path.with_suffix('.tmp')
    temp.write_text(json.dumps(data, indent=2) + '\n')
    temp.replace(path)


def command(*args, timeout=30, log=None):
    # Keep output on disk for long commands and stop the group on interruption.
    if STOP.exists():
        raise RuntimeError('STOP is present. Review state before resuming.')
    env = os.environ.copy()
    if args[0] != 'codex':
        for key in ['OPENAI_API_KEY', 'CODEX_API_KEY']:
            env.pop(key, None)
    with open(log or os.devnull, 'wb') as stream:
        p = sp.Popen(args, stdout=stream if log else sp.PIPE,
                     stderr=stream if log else sp.PIPE, stdin=sp.DEVNULL,
                     env=env, start_new_session=True)
        try:
            out, err = p.communicate(timeout=timeout)
        except BaseException:
            if p.poll() is None:
                os.killpg(p.pid, signal.SIGTERM)
                try:
                    p.wait(timeout=5)
                except sp.TimeoutExpired:
                    os.killpg(p.pid, signal.SIGKILL)
                    p.wait()
            raise
    if p.returncode:
        detail = str(log) if log else err.decode(errors='replace')[-500:]
        raise RuntimeError(f'{args[0]} exited {p.returncode}. See {detail}')
    return out


def git(*args):
    return command('git', *args).decode().strip()


def commit_reviewed(key, allowed, head, reviewed):
    """Only the coordinator can advance the local baseline after a PASS."""
    check(git('rev-parse','HEAD') == head and snapshot() == reviewed,
          'Checkout changed after review. Inspect before committing.')
    check(not git('diff','--cached','--name-only'), 'Unexpected staged changes.')
    if not git('status','--porcelain'):
        return head
    git('add','-A','--',allowed)
    check(not git('ls-files','--others','--exclude-standard')
          and not git('diff','--name-only'), 'Unreviewed work outside task scope.')
    paths = command('git','diff','--cached','--no-renames','--name-only','-z').split(b'\0')[:-1]
    check(paths and all(os.fsdecode(path).startswith(allowed) for path in paths),
          'Unexpected staged paths.')
    git('diff','--cached','--check')
    check(git('rev-parse','HEAD') == head and snapshot() == reviewed,
          'Checkout changed during staging.')
    git('commit','-m',f'Android: {key} (verified)','--',allowed)
    check(git('rev-parse','HEAD^') == head and not git('status','--porcelain')
          and snapshot() == reviewed, 'Inspect post-commit changes before continuing.')
    return git('rev-parse','HEAD')


def snapshot():
    # Compare working files, including untracked source, across invocations.
    files = command('git', 'ls-files', '-z', '--cached', '--others', '--exclude-standard')
    result = {}
    for name in sorted(set(os.fsdecode(files).split('\0')) - {''}):
        path = Path(name)
        if path.is_symlink():
            data = b'link:' + os.fsencode(os.readlink(path))
        elif path.is_file():
            data = path.read_bytes()
        elif not path.exists():
            continue
        else:
            raise RuntimeError('Unsupported nested repo or directory: ' + name)
        result[name] = hashlib.sha256(data).hexdigest()
    return result


def project(q):
    root = Path(q.get('gradleRoot', '.'))
    module = q.get('module','app')
    variant = q.get('variant','debug')
    check(not root.is_absolute() and '..' not in root.parts, 'Invalid Gradle root')
    check(re.fullmatch(r'[A-Za-z0-9_-]+(:[A-Za-z0-9_-]+)*', module), 'Invalid Gradle module')
    check(re.fullmatch(r'[a-z][a-zA-Z0-9]*Debug|debug', variant), 'Expected debug or a flavored debug variant')
    base = root/module.replace(':','/')
    check((root/'gradlew').is_file() and (base/'src').is_dir(), 'Check gradleRoot, module and wrapper')
    check(Path.cwd() in base.resolve().parents, 'Module outside checkout')
    return root, module, base, variant[0].upper()+variant[1:]


def load_plan(*, inspect_draft=False):
    q = json.loads((PLAN/'queue.json').read_text())
    check(inspect_draft or q['approved'] is True,
          'Queue is a draft. Review the baseline and obtain approval for the exact batch.')
    check((PLAN/'brief.md').read_text().strip(), 'Missing brief')
    check(q['tasks'] and q['avd'], 'Missing tasks or emulator name')
    check(re.fullmatch(r'[\w.]+/[\w.$]+', q['component']), 'Invalid debug applicationId/activity')
    ids = set()
    for t in q['tasks']:
        key = t['id']
        check(re.fullmatch('[a-z0-9-]+', key) and key not in ids, 'Duplicate or invalid task ID')
        ids.add(key)
        check((PLAN/'tasks'/(key+'.md')).read_text().strip(), 'Missing task text')
        check(t['unit'] or t['device'], 'Each task needs a named test')
        check(not t['screens'] or t['device'], 'Visual tasks require a device test')
        for screen in t['screens']:
            ref = Path(screen['reference'])
            check(re.fullmatch('[a-z0-9-]+', screen['fixture']), 'Invalid debug fixture')
            check(ref.is_file() and Path.cwd() in ref.resolve().parents and not ref.is_absolute(),
                  'Missing or external image: ' + str(ref))
            check(0 <= screen['wait'] <= 15, 'Invalid screenshot delay')
            for step in screen['steps']:
                check(re.fullmatch(r'tap \d+ \d+|keyevent (BACK|ENTER)|wait [0-9]', step),
                      'Unsupported step: ' + step)
    return q


def start_avd(q):
    # Never start a second device or attach to a phone.
    if any(line.strip() for line in command('adb','devices').decode().splitlines()[1:]):
        return
    name = q['avd']
    check(name in command('emulator','-list-avds').decode().splitlines(), 'No such AVD: '+name)
    print('Starting', name, flush=True)
    with (OUT/'emulator.log').open('wb') as log:
        proc=sp.Popen(['emulator','-avd',name,'-no-snapshot-save','-no-audio','-no-boot-anim'],
                      stdin=sp.DEVNULL,stdout=log,stderr=log,start_new_session=True)
    for _ in range(90):
        check(proc.poll() is None, 'Emulator exited. Inspect .android-loop/emulator.log')
        time.sleep(2)
        try:
            device(q)
        except RuntimeError:
            if STOP.exists():
                raise
        else:
            return
    raise RuntimeError('Emulator not ready after 180 seconds. Inspect .android-loop/emulator.log')


def device(q):
    rows = [s for s in command('adb', 'devices').decode().splitlines()[1:] if s.strip()]
    check(len(rows) == 1 and re.fullmatch(r'emulator-\d+\s+device', rows[0].strip()),
          'Connect only the requested emulator, with no physical phones attached.')
    serial = rows[0].split()[0]
    os.environ['ANDROID_SERIAL'] = serial
    name = command('adb', '-s', serial, 'emu', 'avd', 'name').decode().splitlines()
    check(name and name[0].strip() == q['avd'], 'Wrong AVD. Expected ' + q['avd'])
    check(command('adb', '-s', serial, 'shell', 'getprop', 'sys.boot_completed').strip() == b'1',
          'Emulator has not finished booting.')
    return serial


def reports(root, since, expected, dest):
    names = []
    dest.mkdir()
    for xml in root.rglob('TEST-*.xml'):
        if xml.stat().st_mtime < since:
            continue
        tree = ET.parse(xml)
        shutil.copyfile(xml, dest / (str(len(list(dest.iterdir()))) + '.xml'))
        for case in tree.iter('testcase'):
            check(all(case.find(mark) is None for mark in ('error','failure')),
                  'Failed test in ' + str(xml))
            if case.find('skipped') is None:
                names.append(case.get('name'))
    check(expected in names, f'No fresh passing result for {expected} in {root}')
    print(f'  {len(names)} tests passed, including {expected}', flush=True)


def verify(q, task, folder):
    root, module, base, variant = project(q)
    def gradle(label, *targets):
        targets = [x.replace(':app:', ':'+module+':').replace('Debug',variant)
                   if x.startswith(':app:') else x for x in targets]
        print('  Gradle', *targets, flush=True)
        command(str((root/'gradlew').absolute()), '-p', str(root), '--console=plain', *targets, timeout=1200, log=folder/(label+'.log'))
    gradle('build', ':app:assembleDebug', ':app:lintDebug')
    if task['unit']:
        start = time.time()
        gradle('unit', ':app:testDebugUnitTest', '--rerun')
        reports(base/f'build/test-results/test{variant}UnitTest', start, task['unit'], folder/'unit')
    if not task['device']:
        return []
    serial = device(q)
    start = time.time()
    gradle('device', ':app:connectedDebugAndroidTest', '--rerun')
    reports(base/'build/outputs/androidTest-results/connected', start, task['device'], folder/'device')
    if not task['screens']:
        return []
    check(serial == device(q), 'Device changed')
    gradle('install', ':app:installDebug')
    images = []
    for i, screen in enumerate(task['screens']):
        check(serial == device(q), 'Device changed')
        adb = ('adb', '-s', serial)
        launch = command(*adb, 'shell', 'am', 'start', '-S', '-W', '-n', q['component'],
                         '--es', 'fixture', screen['fixture'])
        (folder/f'launch-{i}.txt').write_bytes(launch)
        check(b'Status: ok' in launch, 'Debug activity failed to launch')
        for step in screen['steps']:
            if step.startswith('wait '):
                time.sleep(int(step.split()[1]))
            else:
                command(*adb, 'shell', 'input', *step.split())
        time.sleep(screen['wait'])
        foreground = command(*adb, 'shell', 'dumpsys', 'window').decode(errors='replace')
        package = q['component'].split('/')[0]
        check(any('mCurrentFocus=' in line and package + '/' in line for line in foreground.splitlines()),
              'The app is not in focus. Refusing to capture another window.')
        png = command(*adb, 'exec-out', 'screencap', '-p')
        check(png.startswith(b'\x89PNG\r\n\x1a\n'), 'Failed screen capture')
        path = folder/f'actual-{i}.png'
        path.write_bytes(png)
        images.extend([screen['reference'], str(path)])
    return images


def agent(task, folder, review=False, images=(), feedback=''):
    role = 'android-verify' if review else 'android-slice'
    states = ['PASS','RETRY','BLOCKED'] if review else ['READY','BLOCKED']
    schema = folder/(role+'.schema.json')
    result = folder/(role+'.json')
    write_json(schema, dict(type='object', additionalProperties=False,
        required=['status','summary'], properties={
            'status':dict(type='string',enum=states), 'summary':dict(type='string')}))
    prompt = (f'Use ${role} at .agents/skills/{role}/SKILL.md in runner mode. '
              f'Only task android-plan/tasks/{task["id"]}.md. See android-plan/queue.json '
              'for required test names. Read .android-loop/state.json for completed work. '
              'No subagents. Give a concise status and evidence summary. ')
    if not review:
        prompt += f'Only edit {project(load_plan())[2]}/src/. '
    if review:
        prompt += f'Inspect current evidence in {folder}. Images are ordered reference, actual per pair. '
    else:
        prompt += 'Reference images follow queue order. The runner performs all checks after you finish. '
    if feedback:
        prompt += 'Previous attempt, for diagnosis only: ' + feedback
    print(' ', role, flush=True)
    args = ['codex','-a','never','exec','--ephemeral','--no-read-memories','--sandbox',
            'read-only' if review else 'workspace-write','--output-schema',str(schema),
            '-o', str(result)]
    if os.environ.get('ANDROID_LOOP_EFFORT') in ('low', 'medium', 'high'):
        args.extend(['--effort',os.environ['ANDROID_LOOP_EFFORT']])
    for img in images:
        args.extend(['-i',img])
    command(*args, '--', prompt, log=folder/(role+'.log'), timeout=1800)
    data = json.loads(result.read_text())
    check(data['status'] in states and data['summary'].strip(), 'Invalid agent response')
    print(' ', data['status'], data['summary'][:350], flush=True)
    return data['status'], data['summary']


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--validate-plan', action='store_true', help='Inspect queue files only, including drafts')
    parser.add_argument('--limit', type=int, default=1, help='Maximum tasks per launch, 1 to 20')
    parser.add_argument('--check', action='store_true', help='Preflight only, no model or Gradle calls')
    parser.add_argument('--start-emulator', action='store_true', help='Boot the queue AVD for device work if no device is attached')
    parser.add_argument('--verify-only', action='store_true', help='Replay all approved checks without a model call or changing queue state')
    args = parser.parse_args()
    if args.validate_plan:
        check(not (args.check or args.verify_only or args.start_emulator), 'Plan validation runs alone')
        plan = load_plan(inspect_draft=True)
        print(len(plan['tasks']), 'tasks. Approved:', plan['approved'], 'No execution requested.')
        return
    check(not (args.check and args.verify_only), 'Choose preflight or replay')
    check(1 <= args.limit <= 20, 'Limit must be 1 to 20')
    check(Path(git('rev-parse', '--show-toplevel')).resolve() == Path.cwd(), 'Run at Git root')

    if not args.verify_only:
        check(shutil.which('codex'), 'Codex CLI missing from PATH')
    check(not OUT.is_symlink(), 'Expected a local state folder')
    OUT.mkdir(exist_ok=True, mode=0o700)
    check(not git('status','--porcelain','--untracked-files=all','--','.android-loop'), 'Ignore /.android-loop/ in .gitignore before running.')
    command('git','check-ignore','-q','.android-loop/state.json')
    lock = (OUT/'lock').open('a')
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except BlockingIOError:
        raise RuntimeError('Another runner owns this checkout')
    q = load_plan()
    _, _, base, _ = project(q)
    allowed = str(base/'src')+'/'
    if args.verify_only:
        if any(t['device'] for t in q['tasks']):
            if args.start_emulator:
                start_avd(q)
            print('Emulator', device(q))
        replay = OUT/'replay'/str(time.time_ns())
        print('Replaying checks in', replay, flush=True)
        for t in q['tasks']:
            folder = replay/t['id']
            folder.mkdir(parents=True)
            verify(q, t, folder)
        print('Checks passed. Inspect screenshots manually. Queue unchanged.')
        return
    head = git('rev-parse','HEAD')
    def digest(files):
        return hashlib.sha256(json.dumps(files,sort_keys=True).encode()).hexdigest()
    state = {'head':head,'done':[], 'digest':digest(snapshot())}
    if STATE.exists():
        state = json.loads(STATE.read_text())
        check(state['head'] == head and state['digest'] == digest(snapshot()),
              'Checkout changed. Reconcile changes and start a new reviewed batch.')
    else:
        check(not git('status','--porcelain'), 'Start from a clean committed baseline.')
    done = [entry['id'] for entry in state['done']]
    check(done == [t['id'] for t in q['tasks'][:len(done)]], 'Queue changed')
    batch = q['tasks'][len(done):len(done)+args.limit]
    if any(t['device'] for t in batch):
        if args.start_emulator:
            start_avd(q)
        print('Emulator', device(q))
    print(len(done), 'accepted. Next batch', [t['id'] for t in batch], flush=True)
    if not batch or args.check:
        return
    write_json(STATE, state)
    for t in batch:
        key = t['id']
        feedback = state.get('feedback','')
        for num in range(1,4):
            print(f'{key} attempt {num}/3', flush=True)
            before = snapshot()
            check(state['digest'] == digest(before), 'Unexpected change before task')
            folder = OUT/key/str(time.time_ns())
            folder.mkdir(parents=True)
            verdict, message = agent(t,folder,images=[s['reference'] for s in t['screens']],
                                     feedback=feedback)
            after = snapshot()
            changed = [p for p in sorted(set(before)|set(after)) if before.get(p)!=after.get(p)]
            check(all(p.startswith(allowed) for p in changed) and git('rev-parse','HEAD') == head,
                  'Out-of-scope changes. Inspect Git status before continuing.')
            write_json(folder/'changed.json',changed)
            state['digest'] = digest(after)
            state['feedback'] = f'Inspect previous attempt in {folder}.'
            write_json(STATE,state)
            if verdict == 'READY':
                try:
                    imgs = verify(q,t,folder)
                except RuntimeError as e:
                    verdict, message = 'RETRY', str(e)
                    print(' ',message,flush=True)
                else:
                    verdict, message = agent(t,folder,True,imgs)
            check(state['digest'] == digest(snapshot()) and git('rev-parse','HEAD') == head,
                  'Checkout changed during verification.')
            if verdict == 'PASS':
                head = commit_reviewed(key, allowed, head, after)
                state['head'] = head
                state['done'].append(dict(id=key, evidence=str(folder), summary=message, commit=head))
                state.pop('feedback',None)
                write_json(STATE,state)
                break
            feedback = f'{folder} — {message}'
            state['feedback'] = feedback
            write_json(STATE,state)
            check(verdict != 'BLOCKED' and num < 3, f'Task {key}. {feedback}')
    print('Accepted',len(state['done']),'of',len(q['tasks']), 'tasks. Review the diff and evidence.')


if __name__ == '__main__':
    try:
        main()
    except KeyboardInterrupt:
        sys.exit('Interrupted. Inspect the checkout before resuming.')
    except Exception as exc:
        sys.exit('Stopped: ' + str(exc))
