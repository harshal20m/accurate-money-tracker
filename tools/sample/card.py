"""Makes build/device/demo-card.db: the sample year plus a credit card with a bill (16 December, due on the 28th), for card bills and their reminder."""
import pathlib, shutil, sqlite3

out = pathlib.Path(__file__).parent.parent.parent / 'build' / 'device' / 'demo-card.db'
shutil.copy(out.with_name('demo-year.db'), out)  # run one-year.py first
c = sqlite3.connect(out)
c.execute("update accounts set name='HDFC Credit Card', last4='4821', statementDay=16, dueDay=28, creditLimitMinor=10000000 where type='CREDIT_CARD'")
card = c.execute("select id from accounts where type='CREDIT_CARD'").fetchone()[0]
cat = c.execute("select id from categories where nameResKey='shopping'").fetchone()[0]
c.execute("delete from transactions where accountId=? or toAccountId=?", (card, card))
for day, rupees in ((20261210, 8400), (20261215, 4000), (20261218, 4250), (20261222, 2000)):
    c.execute("insert into transactions(type,amountMinor,currency,accountId,baseAmountMinor,categoryId,dateTime,zoneId,localDate,source,createdAt,updatedAt,isDeleted) values('EXPENSE',?,'INR',?,?,?,1797300000000,'Asia/Kolkata',?,'MANUAL',0,0,0)", (rupees * 100, card, rupees * 100, cat, day))
c.commit(); print(out)
