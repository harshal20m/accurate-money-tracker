"""Makes build/device/demo-often.db: the sample data plus small things bought again and again, for the suggestions in Favourites."""
import pathlib, shutil, sqlite3

root = pathlib.Path(__file__).parent
out = root.parent.parent / 'build' / 'device' / 'demo-often.db'
shutil.copy(root / 'demo.db', out)
c = sqlite3.connect(out)
category = dict(c.execute("select nameResKey, id from categories where nameResKey is not null"))
for note, rupees, key, account, days in (
    ('Tea', 20, 'coffee', 2, range(10, 26)), ('Bus', 35, 'public_transport', 1, range(12, 25, 2)),
    ('Milk', 60, 'groceries', 1, range(8, 26, 4)), (None, 40, 'taxi', 2, range(20, 24)),
):
    for d in days:
        c.execute(
            "insert into transactions(type,amountMinor,currency,accountId,baseAmountMinor,categoryId,note,paymentMode,dateTime,zoneId,localDate,source,createdAt,updatedAt,isDeleted) "
            "values('EXPENSE',?,'INR',?,?,?,?,?,?,'Asia/Kolkata',?,'MANUAL',0,0,0)",
            (rupees * 100, account, rupees * 100, category[key], note, 'UPI' if account == 2 else 'CASH', 1797300000000, 20261200 + d),
        )
c.commit(); print(out)
