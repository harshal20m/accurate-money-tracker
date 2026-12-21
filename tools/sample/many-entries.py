"""Makes build/device/demo5k.db: the sample data plus 5000 entries over two and a half years, for testing speed."""
import datetime, pathlib, random, shutil, sqlite3

here = pathlib.Path(__file__).parent; out = here.parent.parent / 'build' / 'device' / 'demo5k.db'
out.parent.mkdir(parents=True, exist_ok=True); shutil.copy(here / 'demo.db', out)
random.seed(3); c = sqlite3.connect(out); rows = []
cats = [r[0] for r in c.execute("select id from categories where type='EXPENSE'")]
for _ in range(5000):
    d = datetime.date(2026, 12, 20) - datetime.timedelta(days=random.randrange(900)); a = random.randrange(20, 2500) * 100
    ms = int(datetime.datetime(d.year, d.month, d.day, 12).timestamp() * 1000)
    rows.append((a, a, random.choice(cats), random.choice(['Swiggy', 'Uber', 'Chai', 'Groceries', 'Petrol']), ms, d.year * 10000 + d.month * 100 + d.day, ms, ms))
c.executemany("insert into transactions(type,amountMinor,currency,accountId,baseAmountMinor,categoryId,note,dateTime,zoneId,localDate,source,createdAt,updatedAt,isDeleted) "
              "values('EXPENSE',?,'INR',2,?,?,?,?,'Asia/Kolkata',?,'MANUAL',?,?,0)", rows)
c.commit(); print(out)
