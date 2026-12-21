"""Opens GitHub's page for a new release with everything filled in; the user attaches the APK and publishes.

    python tools/release-page.py 0.2.9 notes.md

notes.md: "- " lines, which the app shows as what's new. The tag must have been pushed before.
"""
import hashlib, pathlib, re, sys, urllib.parse, webbrowser

version, notes = sys.argv[1], pathlib.Path(sys.argv[2]).read_text(encoding='utf-8').strip()
assert re.fullmatch(r'\d+\.\d+\.\d+', version) and any(l.startswith('- ') for l in notes.splitlines()), 'version X.Y.Z and "- " lines'
apk = pathlib.Path(__file__).parent.parent / 'release' / version / 'app-github-release.apk'
sha = hashlib.sha256(apk.read_bytes()).hexdigest()
body = f"""{notes}

Install it over the old version; your data and downloaded AI models stay.

Download `app-github-release.apk` below. Android 10 or newer.

SHA-256 of the APK: `{sha}`"""
url = 'https://github.com/harshal20m/accurate-money-tracker/releases/new?' + urllib.parse.urlencode(
    {'tag': f'v{version}', 'title': f'Accurate Money Tracker {version}', 'body': body}, quote_via=urllib.parse.quote)
print('SHA-256', sha)
print('attach ', apk.resolve())
if '--print' in sys.argv: print(url)
else: webbrowser.open(url)
