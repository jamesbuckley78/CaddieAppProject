# Queue rules

The rules `QueueService` follows when ordering caddies. Every rule here must have a unit test in `backend/src/test/java/com/caddieapp/queue/QueueServiceTest.java`.

If a rule is missing or unclear, ask the caddie master and write the answer here before coding it.

## Two lists

### 1. Club list (everyone can see it)
The full list of all caddies, saved in `caddies.list_position`. It is recalculated **once a day at 4pm** (Europe/Dublin, `app.club-list.daily-update-time`) and does not move automatically at any other time. If the server was off at 4pm, it catches up when it starts.

Order - three groups, always in this order:
- **Priority caddies (the top 50)**, then **other adults**, then **juniors** (e.g. positions 90-97). Juniors are never priority. A caddie never moves out of their group: juniors stay together at the bottom and only move around each other.

Within each group:
1. **Priority caddies always come first**, whatever their bag count. A non-priority caddie on 0 bags is still below every priority caddie.
2. Within each group (priority, then non-priority): **fewest bags carried this week first.** A single counts as 1 bag, a double as 2. Singles, doubles and juniors are **not** split in this list.
3. **Ties keep the previous night's order.** No alphabetical order and no check-in times. If a tie needs sorting out, the admin moves people by hand.

Bag counts:
- Counts add up **Monday to Sunday**, then everyone starts the new week on 0. The order carries over into the new week.
- Each 4pm update counts every bag entered up to that moment. Bags entered after 4pm count from the next day's update - except on Sunday, where bags after 4pm fall into a week that has already been closed off, so they never affect the order.
- A caddie who doesn't come in keeps their count (e.g. still 2 bags on Wednesday). Because everyone else's count goes up, they move up relative to them.

Starting the list:
- The first list is the paper list: the admin adds caddies in paper-list order (the "add at the bottom" option).
- A new caddie added later goes to the **top of their group** (priority, other adults or juniors) with 0 bags. When copying the paper list, each goes to the **bottom of their group** - so an adult added that way still goes above the juniors.
- A bag carried by someone not yet on the list can be entered by the admin by hand, and they can be moved to the right spot.

### 2. Today's line (worked out live, nothing reordered in the database)
Who gets called next today. Only caddies who checked in today appear, ordered by:
0. The same three groups as the club list: priority, other adults, then **juniors at the bottom** of the board, after every adult.
1. Priority first.
2. Fewest bags this week, **including today's** - so someone who just carried a bag drops below everyone in their group with fewer bags.
3. Ties: club list position.

- A caddie sees **their own number in line** ("You're 5th in line") counted among checked-in caddies who aren't out on course, plus today's club-wide bag total. They don't see who else is checked in.
- The admin board shows everyone checked in, in this order, as two filtered views: **Singles** (single and junior caddies) and **Doubles** (double and junior caddies). Juniors can take singles and doubles, so they appear in both with a J tag. A double caddie taking a single is the admin's choice (Q4).

## Checking in and statuses
- **"I'm here"** needs the phone to be inside the club area set in `application.yml` (`app.check-in`). The server checks the distance, so a modified app can't skip it. Location is read only at that moment.
- Once checked in, a caddie can be: **Available**, **Getting food**, **Will be back** (with their own time estimate, e.g. 15 min - the admin sees "back ~10:45"), or **Finished for today** (checks out). The admin's buttons add **Called** and **Out on course**.
- Getting food / Will be back **keep their place**. The status only tells the admin they may not answer straight away; the admin can still call them.

## Calling a caddie
**Call** (admin, single or double) -> caddie sees "You're up!" (and gets a push notification) and can tap **On my way** -> admin taps **Sent out** when they turn up -> out on course -> **Back in** (caddie or admin).
- The bag is recorded (and counts) when they're **sent out**, not when they're called.
- Singles are called for a single, but on a busy day the admin can give one a double; doubles for a double, or a single if the admin chooses (rarely); juniors for either.
- **No reply**: it's the admin's call whether to try again or call the next person. The non-replier **keeps their place** ("a missed opportunity", shown as "missed 1" on the board) and is next in line for the following call. No automatic timer.
- A called caddie can't change their status or check out until the admin sends them out or marks no reply.
- **Wrong bag type?** The admin taps "Was a double/single" on someone out on course; their bag count changes straight away.
- Two admins can't call the same caddie at once: the database row is locked while each action runs.

## Manual moves by the admin
- **On the board (today's line)**: "Move to number N". Used when someone comes back from another job, or to fix a mistake. The move **holds until the caddie's next bag** (it's cleared when they're sent out) or the end of the day. "Undo move" puts them back where the rules say.
- **On the club list** (Caddies tab): move a caddie to another position, e.g. 70 -> 50 after a mistake, but only **within their own group** (priority / other adults / juniors). It holds until the next 4pm update re-sorts by bags.
- Every move, call, send-out, no-reply, bag correction and absence decision goes in the audit log (`audit_log`).

## Printed list
- The board's **Print preview** prints one table of everyone checked in, numbered in order.
- Caddies out on course are included, **placed where they're expected to be once they're back** (their bags already include the one they're carrying), instead of in a separate table.
- Each row: the coloured P/S/D/J letter beside the name, bags for each day of the week so far (M T W T F, plus the weekend once it's here; later days blank), and the week total. A Total row adds up each day. The letters are coloured as in the app: P red, S blue, D orange, J grey.

## Changing a caddie's details or group
- The admin can correct a name or phone number, or change grade and priority (promote / demote, or a junior becoming an adult) from the Caddies tab.
- Someone who **changes group** goes to the **top of their new group**, like a new caddie. The next 4pm update then sorts them by bags within it. Changing only the name, phone, or single/double (same group) keeps their place.

## Leaving and coming back
- **Mark as left**: off the club list (everyone below moves up one), logged out and can't log in. Their bags, history and audit entries are kept.
- **Bring back**: top of their group, like a new caddie. Their old password works again.
- Admins who leave are removed the same way (Admins tab); an admin can't remove their own account, so there's always one left.

## Double loop
- A **double loop** = going round twice (36 holes) on the same bag. It usually isn't marked; it's up to the admin.
- The admin marks it on the board while the caddie is out on course (**Double loop**, tap again to undo). A marked loop **counts twice**: a single on a double loop = 2 bags, a double bag = 4.
- It shows on the board, in the caddie's history, and goes in the audit log.

## Bags entered by hand
- The admin can enter a single or double for any caddie on the list, for today or an earlier day (Caddies tab -> Add a bag), e.g. someone not yet on the list or who didn't check in.
- It counts straight away in today's line, and in the club list from the next 4pm update (same as any bag).
- It never shows as "out on course".

## Not coming in
- A caddie picks a date at least **24 hours before the start of that day** (`app.absence.min-notice-hours`), with an optional reason. One request per day.
- The admin approves or rejects it in the **Inbox**. The caddie sees the answer and can withdraw a request until it's answered.
- Approved absences for today are listed at the top of the admin board.

## Club list screen and daily total
- Shown as a table: position, name with one coloured tag (**P** priority, otherwise **S** single, **D** double, **J** junior), bags on each day Mon-Fri, and the week total (weekend included - that's what orders the list). A **Total** row at the bottom shows the whole club's bags each day and for the week.
- The order, the bag figures and the club-wide total ("120 bags today", a double counts as 2) **all update together at 4pm**, so the numbers always match the order. Before 4pm they show up to yesterday, so on Monday morning the table still shows last week until Monday 4pm. Each update saves a snapshot (`club_list_snapshots`) recording which bags it counted.
- A bag corrected after 4pm ("Was a double/single", "Double loop") shows its new figure straight away but only moves the caddie at the next 4pm update. The admin normally finishes by 3-4pm, so this is rare.
- The total is at the top of the club list, not on the caddie's home screen. The home screen shows their club list number on its own (e.g. "73").
- The admin board keeps a live total for the caddie master.

## Still open
| # | Question | Answer |
|---|---|---|
| 7 | Does the club's review system have an API we could link to? | Unknown |
