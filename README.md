# LASO Database

LASO is a Java 21 Swing application for event attendance and organization operations. Open this folder in VS Code with JDK 21. From a terminal, compile and run the in-memory attendance demo:

```powershell
javac --release 21 -encoding UTF-8 -d out Database.java LasoEvent.java EventEditor.java ManagementDialog.java AttendanceApp.java
java -cp out AttendanceApp --demo
```

The demo includes three representative events with two attendees on one event and none on another. Choose an event, select a member, and click **Check in**. The status shows whether check-in succeeded or was a duplicate, followed by the attendee count. For a first-time attendee, choose **Register & Check In** and enter their TU student ID, name, email, and phone number. Demo events, members, registrations, and check-ins exist only in memory and reset when the app closes.

Open **Manage events** to create or edit an event. Enter a name, date, location, and budget; type, theme, description, supplies, and expected attendance are optional. Enter start and end times together in 24-hour `HH:mm` format; the end time must be later. **Save & open attendance** selects the saved event for check-in. Event type, theme, times, and expected attendance are demo-only and are not stored in MySQL.

## Set up the MySQL database

Install MySQL and MySQL Connector/J. Create the LASO schema and tables from the repository root:

```sh
mysql -u root -p < database/schema.sql
```

Place the MySQL Connector/J JAR in `lib/`. Set `LASO_DB_PASS` before starting the application. The optional `LASO_DB_USER` and `LASO_DB_URL` environment variables override the defaults `root` and `jdbc:mysql://localhost:3306/LASO`.

```powershell
javac --release 21 -encoding UTF-8 -d out Database.java LasoEvent.java EventEditor.java ManagementDialog.java AttendanceApp.java
java -cp 'out;lib/*' AttendanceApp
```

On macOS or Linux, use `java -cp 'out:lib/*' AttendanceApp` instead. Database mode keeps the attendance workflow and adds **Manage LASO**, with screens for members and officers, fundraisers and inventory purchases, expenses and reimbursement requests, Noche Latina budget lines and actuals, committees and membership, and committee tasks. Reports show member attendance rankings, event spending by type, and Noche Latina planned-versus-actual spending. Management forms use database IDs for related records; create referenced members, events, committees, and budgets first.

The application account needs `SELECT`, `INSERT`, `UPDATE`, and `DELETE` access on the managed tables. If the schema already exists, apply the new table definitions in `database/schema.sql` or recreate the database before using these features. Check-in requires read access to `members`, `events`, and `attendance`, and insert access to `attendance`; registration also inserts into `members`. Event management inserts and updates `events`.
