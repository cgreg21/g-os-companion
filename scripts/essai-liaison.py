#!/usr/bin/env python3
"""Lance le vrai serveur de g-os, puis les tests de l'application contre lui : scripts/essai-liaison.py [tâche Gradle…]"""
import json, os, pathlib, shutil, subprocess, sys, tempfile, threading

project = pathlib.Path(__file__).resolve().parent.parent
# Le dossier de g-os : à côté de celui-ci, ou dans la variable GOS.
gos = pathlib.Path(os.environ.get('GOS', project.parent / 'g-os-v2/g-os'))
folder = tempfile.mkdtemp(prefix='gos-liaison-', dir=pathlib.Path.home() / '.cache')
host = ['flatpak-spawn', '--host', '--watch-bus'] if os.path.exists('/.flatpak-info') else []
server = subprocess.Popen([*host, 'gjs', '-m', str(gos / 'dist/companion-server.js'), f'{folder}/data', f'{folder}/files', 'Banc', '47912'],
                          stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True)
link, seen = threading.Event(), {'requests': [], 'files': []}
address = ''


def tell(**order):
    server.stdin.write(json.dumps(order) + '\n')
    server.stdin.flush()


def listen():
    global address
    for line in server.stdout:
        event = json.loads(line)
        kind = event['e']
        if kind == 'ready': tell(c='pair', on=True)
        elif kind == 'link':
            address = event['link']
            link.set()
        elif kind == 'online':
            tell(c='send', message={'t': 'state', 'audio': {'volume': 0.4, 'muted': False}})
            tell(c='send', message={'t': 'deck', 'buttons': [{'kind': 'action', 'value': 'audio:mute', 'title': 'Muet'}]})
        elif kind == 'icon': tell(c='icon', n=event['n'], path=str(gos / 'icons/gnome-logo-symbolic.svg'))
        elif kind == 'file': seen['files'].append((os.path.basename(event['path']), os.path.getsize(event['path'])))
        elif kind == 'paired': seen['name'] = event['device']['name']
        elif kind == 'request':
            request = event['request']
            seen['requests'].append(request)
            if request['t'] == 'clip': tell(c='send', message={'t': 'clip', 'text': 'du PC'})
            if request.get('s') == 'retire-moi': tell(c='devices', devices=[])


threading.Thread(target=listen, daemon=True).start()
try:
    if not link.wait(15): sys.exit('Le serveur n’a pas démarré : compilez d’abord g-os (npm run build).')
    code = subprocess.call(['./gradlew', '--console=plain', '-q', *(sys.argv[1:] or [':app:testDebugUnitTest'])], cwd=project, env={**os.environ, 'GOS_LINK': address})
    print('Vu par le PC :', json.dumps(seen, ensure_ascii=False))
    sys.exit(code)
finally:
    server.stdin.close()
    server.wait(5)
    shutil.rmtree(folder)
