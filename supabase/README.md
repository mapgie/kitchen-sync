# Sharing between phones

You only need this to use the same foods and meals on more than one phone. It's done
once, in a browser, and easiest on a computer. Install the app first: see
[the main README](../README.md#install-the-app).

[Supabase](https://supabase.com) hosts the database. The project is yours: nobody
else runs it or can see into it. The free plan is enough, but Supabase
[pauses free projects](https://supabase.com/docs/guides/platform/free-project-pausing)
that go unused. The app keeps working while it's paused, and shares again once you
restore the project from the dashboard.

## 1. Create a project

Sign up at [supabase.com](https://supabase.com) and create a project. Leave the
Data API on, which the app uses to reach the database. Save the database password
in a password manager.

Already have a Supabase project for another app? You can use that one. Everything
here is named `kitchen_*` and touches nothing else, but read step 3 first.

## 2. Create the tables

Open the **SQL Editor**, start a new query, paste in all of
[`schema.sql`](schema.sql) and run it. Running it again is safe.

## 3. Make an account for each person

1. In **Authentication**, under **Sign In / Providers**, turn off **Allow new users
   to sign up**. This covers the whole project, so leave it on if another app in the
   same project needs people to sign themselves up. Kitchen Sync stays closed either
   way, because of step 4.
2. In **Authentication > Users**, choose **Add user > Create new user**. Enter an
   email and a temporary password, and leave **Auto Confirm User** ticked. They can
   change the password in the app.

Don't use **Send invitation**. Its link opens a web page, and this app doesn't have one.

## 4. Let them in

An account can't see anything until it's on the kitchen's member list. In the SQL
Editor, put in the emails you used and run:

```sql
INSERT INTO kitchen_members (user_id)
SELECT id FROM auth.users WHERE email IN ('one@example.com', 'two@example.com')
ON CONFLICT DO NOTHING;
```

It should add one row for each new person. If it adds fewer, an email doesn't match its
account. If you keep a copy of this repository, don't save real emails in it.

## 5. Sign in on each phone

In the Supabase dashboard, choose **Connect** at the top of the project. Copy:

- the **project URL**, which looks like `https://yourproject.supabase.co`
- the **publishable key**, which starts with `sb_publishable_`. Never use a secret key:
  it skips every access rule, and the app refuses it.

In Kitchen Sync, open **Settings > Sharing**, enter both, and sign in with an
account from step 3. It says **Sharing is on** when it's working.

Start with the phone that has your foods and kitchen set up. A phone that joins
later adds its own foods and meals to what's there, but takes on the shared
kitchen, lists and tags in place of its own.

## Adding or removing someone later

To add someone, repeat steps 3 to 5 for them. To shut someone out, run this. What's
already on their phone stays there.

```sql
DELETE FROM kitchen_members
WHERE user_id = (SELECT id FROM auth.users WHERE email = 'one@example.com');
```

## If something goes wrong

| The app says | What to do |
|---|---|
| This database isn't set up for Kitchen Sync yet | Run `schema.sql` (step 2) in the project the address belongs to |
| This account isn't on the kitchen's member list yet | Step 4 |
| That email or password isn't right | Check the account in **Authentication > Users**, which can also set a new password |
| This account's email still needs confirming | Delete the user, add them again with **Auto Confirm User** ticked, and repeat step 4 |
| That key doesn't belong to this address | Copy both again from the same project |
| Can't reach the database | Check you're online, and that the project isn't paused |

## Who can get in

| Someone has | They can read or change |
|---|---|
| The app, or this code | Nothing |
| The project URL and publishable key | Nothing |
| Those, and an account that isn't on the member list | Nothing |
| An account on the member list | This kitchen's foods, meals and settings |

Nothing here logs or keeps history, so it only grows with the number of foods
and meals. 1,000 foods and 2,000 meals take a few megabytes.

---

## Changing the database

`schema.sql` is the one source of truth. Change the file, never the live database,
and get the change to the database by merging it (below) or pasting the file into the
SQL Editor again. Whichever way, the whole file runs each time, so every statement has to:

- be safe to run again: `IF NOT EXISTS`, `CREATE OR REPLACE`, or a check first
- touch only things named `kitchen_*`, since the project may hold another app's tables
- keep every row

The same change has to work with the version of the app already on people's phones.

### Applying changes from GitHub

If you keep your own copy of this repository, GitHub can run `schema.sql` for you.
The **Deploy Supabase schema** workflow does it on each merge to `main` that changes the file, in
one transaction, so a mistake leaves the database as it was. It needs no Supabase
CLI or paid plan, and stays off until you add one repository secret:

1. In Supabase, choose **Connect** and copy the **Session pooler** connection string.
   GitHub can't use the direct one, which needs IPv6.
2. Put your database password in place of the placeholder. If it has symbols in it,
   [percent-encode](https://developer.mozilla.org/en-US/docs/Glossary/Percent-encoding) them.
3. In GitHub, open **Settings > Secrets and variables > Actions** and add it as
   `SUPABASE_DB_URL`.
4. Run it once from **Actions > Deploy Supabase schema** to check it works.

This string opens the whole database, including any other app's tables in it. Only
ever put it in that secret.

Leave Supabase's own GitHub integration alone for this. It reads a
`supabase/migrations` folder, which this repository doesn't have. In a project
shared between apps it also fails on migrations it finds no file for.
