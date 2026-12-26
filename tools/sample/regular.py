"""Makes build/device/demo-regular.db: the sample data plus subscriptions (one dearer, one stopped), bills and a friend who owes money, dated up to today."""
import calendar, datetime as dt, pathlib, shutil, sqlite3

root = pathlib.Path(__file__).parent
out = root.parent.parent / 'build' / 'device' / 'demo-regular.db'
shutil.copy(root / 'demo.db', out)
c = sqlite3.connect(out)
category = dict(c.execute("select nameResKey, id from categories where nameResKey is not null"))
today = dt.date.today()

def add(day, rupees, key, shop=None, note=None, kind='EXPENSE', loan=None):
    if day > today: return
    noon = int(dt.datetime(day.year, day.month, day.day, 6, tzinfo=dt.timezone.utc).timestamp() * 1000)
    c.execute(
        "insert into transactions(type,amountMinor,currency,accountId,baseAmountMinor,categoryId,merchant,note,paymentMode,dateTime,zoneId,localDate,source,createdAt,updatedAt,isDeleted,lendBorrowId) "
        "values(?,?,'INR',2,?,?,?,?,'UPI',?,'Asia/Kolkata',?,'MANUAL',0,0,0,?)",
        (kind, rupees * 100, rupees * 100, category.get(key), shop, note, noon, day.year * 10000 + day.month * 100 + day.day, loan),
    )

def month(back, day):
    m = today.year * 12 + today.month - 1 - back
    return dt.date(m // 12, m % 12 + 1, min(day, calendar.monthrange(m // 12, m % 12 + 1)[1]))

for back in range(0, 7):
    add(month(back, 28), 649, 'subscriptions', 'Netflix')
    add(month(back, 5), 119 if back < 2 else 99, 'subscriptions', 'Spotify')
    add(month(back, 27), 799, 'phone_internet', note='Wi-Fi')
    add(month(back, 8), 900 + back * 137 % 500, 'utilities', note='Electricity')
    if back > 2: add(month(back, 9), 199, 'subscriptions', note='News app')
    for week in range(4): add(month(back, 3 + 7 * week), 180 + (back * 7 + week * 53) % 160, 'groceries', note='Vegetables')
for back in (12, 0): add(month(back, 14), 1499, 'subscriptions', 'Amazon Prime')

dinner = today - dt.timedelta(days=4)
person = c.execute("insert into people(name) values('Kabir')").lastrowid
loan = c.execute(
    "insert into lend_borrow(personId,direction,amountMinor,currency,localDate,note,status) values(?,'LENT',120000,'INR',?,'Dinner','OPEN')",
    (person, dinner.year * 10000 + dinner.month * 100 + dinner.day),
).lastrowid
add(dinner, 1200, None, note='Dinner', loan=loan)
c.commit(); print(out)
