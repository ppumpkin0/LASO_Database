# LASO Event Attendance

Open this folder in VS Code with JDK 21. From its PowerShell terminal:

```powershell
javac -encoding UTF-8 -d out Database.java LasoEvent.java EventEditor.java AttendanceApp.java
java -cp out AttendanceApp --demo
```

The demo includes one event with two attendees and another with zero. Choose an event to see its attendee list and count. Select a member and click **Check in**. Select the same member again to try the duplicate check. Demo check-ins reset when you reopen the app.

For a first-time attendee, select the event and click **Register & Check In**. Enter their TU student ID, name, email, and phone number. An existing student ID selects that member so you can use **Check in**. An email already used by another member can be corrected in the form.

Open **Manage events** to edit an existing event or click **New event**. Enter a name, date, location, and budget. Description and supplies are optional. **Save & open attendance** selects the saved event for check-in. Demo events reset when you reopen the app.

## Use the team database

Place the MySQL Connector/J JAR in `lib/`. Run from a terminal with `LASO_DB_PASS` set. Set `LASO_DB_USER` and `LASO_DB_URL` if needed to override `root` and `jdbc:mysql://localhost:3306/LASO`. The `members`, `events`, and `attendance` tables must already exist. Check-in requires read access to these tables and permission to insert into `attendance`. First-time registration also requires permission to insert into `members`.

Creating and editing events requires permission to insert into and update `events`.

```powershell
java -cp 'out;lib/*' AttendanceApp
```
