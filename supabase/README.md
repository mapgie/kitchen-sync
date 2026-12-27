# Sharing between phones

`schema.sql` creates everything Kitchen Sync needs in a Supabase project. All of
it is named `kitchen_*`, so it can live alongside another app's tables, and
running it again is safe.

## Who can get in

The app ships without a database address or key. Each phone has them typed into
Settings, and then someone signs in. All three have to line up:

| Someone has | They can read or change |
|---|---|
| The app, or this code | Nothing |
| The project address and publishable key | Nothing |
| Those, and an account that isn't on the member list | Nothing |
| An account on the member list | This kitchen's foods, meals and settings |

## Setting up

1. Run `schema.sql` in the project's SQL Editor.
2. In **Authentication**, turn off new sign-ups, then add a user for each person
   with an email and password.
3. Put them on the member list, in the SQL Editor. Don't save this anywhere in
   the repository, which is public:

   ```sql
   INSERT INTO kitchen_members (user_id)
   SELECT id FROM auth.users WHERE email IN ('one@example.com', 'two@example.com')
   ON CONFLICT DO NOTHING;
   ```

Give each person a temporary password when you create their account. They can
change it in the app, under **Settings > Sharing**. Don't use Supabase's email
invite: its link opens a web page, and this app doesn't have one.

To shut someone out, delete their row from `kitchen_members`.

## Size

Nothing here logs or keeps history, so it only grows with the number of foods
and meals. 1,000 foods and 2,000 meals take a few megabytes.
