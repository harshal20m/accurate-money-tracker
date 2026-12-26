"""Makes build/device/demo-year.db: the sample data plus a made-up 2026 (salary, months of different size, a shop), for the story of the year."""
import datetime, pathlib, random, shutil, sqlite3

here = pathlib.Path(__file__).parent; out = here.parent.parent / 'build' / 'device' / 'demo-year.db'
out.parent.mkdir(parents=True, exist_ok=True); shutil.copy(here / 'demo.db', out)
random.seed(5); c = sqlite3.connect(out); rows = []
cat = {r[1]: r[0] for r in c.execute("select id, nameResKey from categories")}
def add(kind, day, rupees, key, shop=None):
    ms = int(datetime.datetime(day.year, day.month, day.day, 12).timestamp() * 1000)
    rows.append((kind, rupees * 100, rupees * 100, cat[key], shop, ms, day.year * 10000 + day.month * 100 + day.day, ms, ms))
share = [('groceries', 27), ('transport', 18), ('shopping', 15), ('restaurants', 12), ('bills', 9), ('entertainment', 8), ('health', 6), ('education', 5)]
share = [(k, w) for k, w in share if k in cat]
for m, thousand in enumerate([34, 31, 36, 33, 38, 35, 37, 24, 36, 41, 52, 20], 1):
    add('INCOME', datetime.date(2026, m, 1), 55000, 'salary')
    for k, w in share:
        for i in range(4):
            add('EXPENSE', datetime.date(2026, m, random.randrange(1, 28 if m < 12 else 19)), max(20, int(thousand * 1000 * w / 100 / 4 * random.uniform(.6, 1.4))), k, 'Sharma Store' if k == 'groceries' or (k == 'shopping' and i == 0) else None)
add('EXPENSE', datetime.date(2026, 11, 8), 14500, 'shopping')
c.executemany("insert into transactions(type,amountMinor,currency,accountId,baseAmountMinor,categoryId,merchant,dateTime,zoneId,localDate,source,createdAt,updatedAt,isDeleted) "
              "values(?,?,'INR',2,?,?,?,?,'Asia/Kolkata',?,'MANUAL',?,?,0)", rows)
c.commit(); print(out, len(rows), sorted(k for k, _ in share))
