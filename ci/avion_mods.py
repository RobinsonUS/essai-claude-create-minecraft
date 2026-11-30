# Telecharge depuis Modrinth les mods du serveur de test (memes versions que le serveur de Robinson).
import json, sys, urllib.request, urllib.parse
WANT = [  # (requete, motif dans le nom de fichier)
    ('create', 'create-1.21.1-6.0.10.jar'),
    ('create aeronautics', 'create-aeronautics-bundled-1.21.1-1.3.3.jar'),
    ('sable', 'sable-neoforge-1.21.1-2.0.6.jar'),
]
def get(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'robinson-ci-test/1.0'})
    return json.load(urllib.request.urlopen(req))
for query, fname in WANT:
    facets = json.dumps([["categories:neoforge"], ["versions:1.21.1"]])
    hits = get('https://api.modrinth.com/v2/search?' + urllib.parse.urlencode({'query': query, 'facets': facets, 'limit': 10}))['hits']
    found = None
    for h in hits:
        vs = get('https://api.modrinth.com/v2/project/%s/version?%s' % (h['project_id'], urllib.parse.urlencode({'loaders': '["neoforge"]', 'game_versions': '["1.21.1"]'})))
        for v in vs:
            for fl in v['files']:
                if fl['filename'] == fname:
                    found = fl['url']
        if found: break
    if not found:
        print('INTROUVABLE', fname, [h['slug'] for h in hits]); sys.exit(1)
    print('OK', fname, found)
    urllib.request.urlretrieve(found, sys.argv[1] + '/' + fname)
