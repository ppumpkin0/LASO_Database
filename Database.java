
import java.util.*;
import java.sql.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public class Database implements AutoCloseable {
    private final Connection connection;

    public Database() throws SQLException {
        String url = envOrDefault("LASO_DB_URL", "jdbc:mysql://localhost:3306/LASO");
        String user = envOrDefault("LASO_DB_USER", "root");
        String password = System.getenv("LASO_DB_PASS");
        if (password == null) {
            throw new IllegalStateException("Set the LASO_DB_PASS environment variable.");
        }
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC driver not found on the classpath.", e);
        }
        connection = DriverManager.getConnection(url, user, password);
    }

     private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value;
    }

    public void createTables() throws SQLException {
        String[] ddl = {
            """
            CREATE TABLE IF NOT EXISTS members (
                studentid INT PRIMARY KEY,
                name VARCHAR(50) NOT NULL,
                email VARCHAR(50) NOT NULL UNIQUE,
                phoneNumber VARCHAR(15) NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS events (
                eventid INT PRIMARY KEY AUTO_INCREMENT,
                eventName VARCHAR(50) NOT NULL,
                eventDate DATE NOT NULL,
                eventLocation VARCHAR(100) NOT NULL,
                budget DECIMAL(10,2) NOT NULL,
                description TEXT,
                supplies TEXT
            )""",
            """
            CREATE TABLE IF NOT EXISTS attendance (
                attendanceid INT PRIMARY KEY AUTO_INCREMENT,
                studentid INT NOT NULL,
                eventid INT NOT NULL,
                UNIQUE (studentid, eventid),
                FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE CASCADE,
                FOREIGN KEY (eventid) REFERENCES events(eventid) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS officers (
                officerid INT PRIMARY KEY AUTO_INCREMENT,
                studentid INT NOT NULL UNIQUE,
                position VARCHAR(50) NOT NULL,
                FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS fundraisers (
                fundraiserid INT PRIMARY KEY AUTO_INCREMENT,
                eventid INT NOT NULL,
                name VARCHAR(50) NOT NULL,
                description TEXT,
                supplies TEXT,
                goal DECIMAL(10,2) NOT NULL,
                raised DECIMAL(10,2) NOT NULL DEFAULT 0,
                date DATE NOT NULL,
                soldItems TEXT,
                FOREIGN KEY (eventid) REFERENCES events(eventid) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS committees (
                committeeid INT PRIMARY KEY AUTO_INCREMENT,
                name VARCHAR(100) NOT NULL UNIQUE,
                description TEXT,
                chair_studentid INT,
                FOREIGN KEY (chair_studentid) REFERENCES members(studentid) ON DELETE SET NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS noche_latina_budgets (
                budgetid INT PRIMARY KEY AUTO_INCREMENT,
                event_year INT NOT NULL,
                category VARCHAR(100) NOT NULL,
                planned_amount DECIMAL(10,2) NOT NULL,
                notes TEXT,
                UNIQUE (event_year, category)
            )""",
            """
            CREATE TABLE IF NOT EXISTS committee_members (
                committee_member_id INT PRIMARY KEY AUTO_INCREMENT,
                committeeid INT NOT NULL,
                studentid INT NOT NULL,
                role VARCHAR(50) NOT NULL DEFAULT 'Member',
                joined_date DATE NOT NULL,
                UNIQUE (committeeid, studentid),
                FOREIGN KEY (committeeid) REFERENCES committees(committeeid) ON DELETE CASCADE,
                FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS tasks (
                taskid INT PRIMARY KEY AUTO_INCREMENT,
                committeeid INT NOT NULL,
                title VARCHAR(150) NOT NULL,
                description TEXT,
                assigned_studentid INT,
                due_date DATE,
                status VARCHAR(30) NOT NULL DEFAULT 'Not started',
                FOREIGN KEY (committeeid) REFERENCES committees(committeeid) ON DELETE CASCADE,
                FOREIGN KEY (assigned_studentid) REFERENCES members(studentid) ON DELETE SET NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS expenses (
                expenseid INT PRIMARY KEY AUTO_INCREMENT,
                studentid INT,
                eventid INT,
                committeeid INT,
                budgetid INT,
                description VARCHAR(255) NOT NULL,
                vendor VARCHAR(100),
                amount DECIMAL(10,2) NOT NULL,
                expense_date DATE NOT NULL,
                FOREIGN KEY (studentid) REFERENCES members(studentid) ON DELETE SET NULL,
                FOREIGN KEY (eventid) REFERENCES events(eventid) ON DELETE SET NULL,
                FOREIGN KEY (committeeid) REFERENCES committees(committeeid) ON DELETE SET NULL,
                FOREIGN KEY (budgetid) REFERENCES noche_latina_budgets(budgetid) ON DELETE SET NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS purchases (
                purchaseid INT PRIMARY KEY AUTO_INCREMENT,
                fundraiserid INT,
                budgetid INT,
                item VARCHAR(100) NOT NULL,
                quantity INT NOT NULL,
                unit_cost DECIMAL(10,2) NOT NULL,
                sold_quantity INT NOT NULL DEFAULT 0,
                purchase_date DATE NOT NULL,
                vendor VARCHAR(100),
                notes TEXT,
                CHECK (quantity >= 0),
                CHECK (sold_quantity >= 0 AND sold_quantity <= quantity),
                FOREIGN KEY (fundraiserid) REFERENCES fundraisers(fundraiserid) ON DELETE SET NULL,
                FOREIGN KEY (budgetid) REFERENCES noche_latina_budgets(budgetid) ON DELETE SET NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS reimbursements (
                reimbursementid INT PRIMARY KEY AUTO_INCREMENT,
                expenseid INT NOT NULL UNIQUE,
                requested_by INT NOT NULL,
                request_date DATE NOT NULL,
                status VARCHAR(30) NOT NULL DEFAULT 'Pending',
                approved_by INT,
                paid_date DATE,
                notes TEXT,
                FOREIGN KEY (expenseid) REFERENCES expenses(expenseid) ON DELETE CASCADE,
                FOREIGN KEY (requested_by) REFERENCES members(studentid) ON DELETE CASCADE,
                FOREIGN KEY (approved_by) REFERENCES members(studentid) ON DELETE SET NULL
            )"""
        };
        try (Statement st = connection.createStatement()) {
            for (String sql : ddl) {
                st.executeUpdate(sql);
            }
        }
    }

// insert methods for each table

    public void insertMember(String studentid, String name, String email, String phoneNumber) throws SQLException {
        
            String sql = "INSERT INTO members (studentid, name, email, phoneNumber) VALUES (?, ?, ?, ?)";
               try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, studentid);
            ps.setString(2, name);
            ps.setString(3, email);
            ps.setString(4, phoneNumber);
            ps.executeUpdate();
        }
    }


    public void insertOfficer(int studentId, String position) throws SQLException {
        String sql = "INSERT INTO officers (studentid, position) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setString(2, position);
            ps.executeUpdate();
        }
    }


      public int insertEvent(String eventName, LocalDate eventDate, String eventLocation,
                           double budget, String description, String supplies) throws SQLException {
        String sql = "INSERT INTO events (eventName, eventDate, eventLocation, budget, description, supplies) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, eventName);
            ps.setDate(2, java.sql.Date.valueOf(eventDate));
            ps.setString(3, eventLocation);
            ps.setDouble(4, budget);
            ps.setString(5, description);
            ps.setString(6, supplies);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public int insertFundraiser(int eventId, String name, String description, String supplies,
                                double goal, double raised, LocalDate date, String soldItems)
            throws SQLException {
        String sql = "INSERT INTO fundraisers (eventid, name, description, supplies, goal, raised, date, soldItems) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, eventId);
            ps.setString(2, name);
            ps.setString(3, description);
            ps.setString(4, supplies);
            ps.setDouble(5, goal);
            ps.setDouble(6, raised);
            ps.setDate(7, java.sql.Date.valueOf(date));
            ps.setString(8, soldItems);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }


    public void insertAttendance(int studentId, int eventId) throws SQLException {
        String sql = "INSERT INTO attendance (studentid, eventid) VALUES (?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setInt(2, eventId);
            ps.executeUpdate();
        }
    }

    public enum RegistrationStatus { REGISTERED, STUDENT_EXISTS, EMAIL_IN_USE }

    public record Registration(RegistrationStatus status, String memberName) {}

    public Registration registerAndCheckIn(int studentId, String name, String email,
                                           String phoneNumber, int eventId) throws SQLException {
        connection.setAutoCommit(false);
        try {
            try {
                insertMember(Integer.toString(studentId), name, email, phoneNumber);
                insertAttendance(studentId, eventId);
                connection.commit();
                return new Registration(RegistrationStatus.REGISTERED, name);
            } catch (SQLException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                    try {
                        connection.close();
                    } catch (SQLException closeFailure) {
                        failure.addSuppressed(closeFailure);
                    }
                    throw failure;
                }
                if (failure.getErrorCode() != 1062) { // MySQL duplicate key
                    throw failure;
                }
            }
        } finally {
            if (!connection.isClosed()) {
                connection.setAutoCommit(true);
            }
        }

        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT name FROM members WHERE studentid = ?")) {
            statement.setInt(1, studentId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return new Registration(RegistrationStatus.STUDENT_EXISTS, result.getString("name"));
                }
            }
        }
        return new Registration(RegistrationStatus.EMAIL_IN_USE, null);
    }


    //update 
 

public boolean updateMember(int studentId, String name, String email, String phoneNumber)
            throws SQLException {
        String sql = "UPDATE members SET name = ?, email = ?, phoneNumber = ? WHERE studentid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, email);
            ps.setString(3, phoneNumber);
            ps.setInt(4, studentId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateOfficerPosition(int officerId, String position) throws SQLException {
        String sql = "UPDATE officers SET position = ? WHERE officerid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, position);
            ps.setInt(2, officerId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateEvent(int eventId, String eventName, LocalDate eventDate,
                               String eventLocation, double budget, String description,
                               String supplies) throws SQLException {
        String sql = "UPDATE events SET eventName = ?, eventDate = ?, eventLocation = ?, "
                   + "budget = ?, description = ?, supplies = ? WHERE eventid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, eventName);
            ps.setDate(2, java.sql.Date.valueOf(eventDate));
            ps.setString(3, eventLocation);
            ps.setDouble(4, budget);
            ps.setString(5, description);
            ps.setString(6, supplies);
            ps.setInt(7, eventId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateFundraiser(int fundraiserId, int eventId, String name, String description,
                                    String supplies, double goal, double raised, LocalDate date,
                                    String soldItems) throws SQLException {
        String sql = "UPDATE fundraisers SET eventid = ?, name = ?, description = ?, supplies = ?, "
                   + "goal = ?, raised = ?, date = ?, soldItems = ? WHERE fundraiserid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, eventId);
            ps.setString(2, name);
            ps.setString(3, description);
            ps.setString(4, supplies);
            ps.setDouble(5, goal);
            ps.setDouble(6, raised);
            ps.setDate(7, java.sql.Date.valueOf(date));
            ps.setString(8, soldItems);
            ps.setInt(9, fundraiserId);
            return ps.executeUpdate() > 0;
        }
    }

    //for fundraiser funds, easy to update earned

public boolean addToRaised(int fundraiserId, double amount) throws SQLException {
        String sql = "UPDATE fundraisers SET raised = raised + ? WHERE fundraiserid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setDouble(1, amount);
            ps.setInt(2, fundraiserId);
            return ps.executeUpdate() > 0;
        }
    }

    // delete methods for each table

    public boolean deleteMember(int studentId) throws SQLException {
        return deleteById("DELETE FROM members WHERE studentid = ?", studentId);
    }

    public boolean deleteOfficer(int officerId) throws SQLException {
        return deleteById("DELETE FROM officers WHERE officerid = ?", officerId);
    }

    public boolean deleteEvent(int eventId) throws SQLException {
        return deleteById("DELETE FROM events WHERE eventid = ?", eventId);
    }

    public boolean deleteFundraiser(int fundraiserId) throws SQLException {
        return deleteById("DELETE FROM fundraisers WHERE fundraiserid = ?", fundraiserId);
    }

    public boolean deleteAttendance(int studentId, int eventId) throws SQLException {
        String sql = "DELETE FROM attendance WHERE studentid = ? AND eventid = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setInt(2, eventId);
            return ps.executeUpdate() > 0;
        }
    }


// getters for each table to retrieve data


    public List<Map<String, String>> getMembers() throws SQLException {
        return query("SELECT studentid, name, email, phoneNumber FROM members ORDER BY name",
                "studentid", "name", "email", "phoneNumber");
    }

    public List<Map<String, String>> getOfficers() throws SQLException {
        return query("""
                SELECT o.officerid, o.studentid, m.name, m.email, m.phoneNumber, o.position
                FROM officers o JOIN members m ON o.studentid = m.studentid
                ORDER BY o.officerid""",
                "officerid", "studentid", "name", "email", "phoneNumber", "position");
    }

    public List<Map<String, String>> getEvents() throws SQLException {
        return query("""
                SELECT eventid, eventName, eventDate, eventLocation, budget, description, supplies
                FROM events ORDER BY eventDate""",
                "eventid", "eventName", "eventDate", "eventLocation", "budget", "description", "supplies");
    }

    public List<Map<String, String>> getFundraisers() throws SQLException {
        return query("""
                SELECT fundraiserid, eventid, name, description, supplies, goal, raised, date, soldItems
                FROM fundraisers ORDER BY date""",
                "fundraiserid", "eventid", "name", "description", "supplies",
                "goal", "raised", "date", "soldItems");
    }

    /** Attendance joined with member and event names. */
    public List<Map<String, String>> getAttendance() throws SQLException {
        return query("""
                SELECT a.attendanceid, a.studentid, m.name AS memberName,
                       a.eventid, e.eventName
                FROM attendance a
                JOIN members m ON a.studentid = m.studentid
                JOIN events e ON a.eventid = e.eventid
                ORDER BY e.eventDate, m.name""",
                "attendanceid", "studentid", "memberName", "eventid", "eventName");
    }

    /** Members who attended one event. */
    public List<Map<String, String>> getAttendeesForEvent(int eventId) throws SQLException {
        String sql = """
                SELECT m.studentid, m.name, m.email
                FROM attendance a JOIN members m ON a.studentid = m.studentid
                WHERE a.eventid = ? ORDER BY m.name""";
        List<Map<String, String>> rows = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, eventId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, String> row = new HashMap<>();
                    for (String col : new String[] {"studentid", "name", "email"}) {
                        row.put(col, rs.getString(col));
                    }
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    public int insertPurchase(Integer fundraiserId, Integer budgetId, String item, int quantity,
                              BigDecimal unitCost, int soldQuantity, LocalDate purchaseDate,
                              String vendor, String notes) throws SQLException {
        String sql = """
                INSERT INTO purchases (fundraiserid, budgetid, item, quantity, unit_cost,
                                       sold_quantity, purchase_date, vendor, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setNullableInt(ps, 1, fundraiserId);
            setNullableInt(ps, 2, budgetId);
            ps.setString(3, item);
            ps.setInt(4, quantity);
            ps.setBigDecimal(5, unitCost);
            ps.setInt(6, soldQuantity);
            ps.setDate(7, java.sql.Date.valueOf(purchaseDate));
            ps.setString(8, vendor);
            ps.setString(9, notes);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updatePurchase(int purchaseId, Integer fundraiserId, Integer budgetId, String item,
                                  int quantity, BigDecimal unitCost, int soldQuantity,
                                  LocalDate purchaseDate, String vendor, String notes) throws SQLException {
        String sql = """
                UPDATE purchases SET fundraiserid = ?, budgetid = ?, item = ?, quantity = ?,
                    unit_cost = ?, sold_quantity = ?, purchase_date = ?, vendor = ?, notes = ?
                WHERE purchaseid = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            setNullableInt(ps, 1, fundraiserId);
            setNullableInt(ps, 2, budgetId);
            ps.setString(3, item);
            ps.setInt(4, quantity);
            ps.setBigDecimal(5, unitCost);
            ps.setInt(6, soldQuantity);
            ps.setDate(7, java.sql.Date.valueOf(purchaseDate));
            ps.setString(8, vendor);
            ps.setString(9, notes);
            ps.setInt(10, purchaseId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insertExpense(Integer studentId, Integer eventId, Integer committeeId, Integer budgetId,
                             String description, String vendor, BigDecimal amount,
                             LocalDate expenseDate) throws SQLException {
        String sql = """
                INSERT INTO expenses (studentid, eventid, committeeid, budgetid,
                                      description, vendor, amount, expense_date)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setNullableInt(ps, 1, studentId);
            setNullableInt(ps, 2, eventId);
            setNullableInt(ps, 3, committeeId);
            setNullableInt(ps, 4, budgetId);
            ps.setString(5, description);
            ps.setString(6, vendor);
            ps.setBigDecimal(7, amount);
            ps.setDate(8, java.sql.Date.valueOf(expenseDate));
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updateExpense(int expenseId, Integer studentId, Integer eventId, Integer committeeId,
                                 Integer budgetId, String description, String vendor, BigDecimal amount,
                                 LocalDate expenseDate) throws SQLException {
        String sql = """
                UPDATE expenses SET studentid = ?, eventid = ?, committeeid = ?, budgetid = ?,
                    description = ?, vendor = ?, amount = ?, expense_date = ?
                WHERE expenseid = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            setNullableInt(ps, 1, studentId);
            setNullableInt(ps, 2, eventId);
            setNullableInt(ps, 3, committeeId);
            setNullableInt(ps, 4, budgetId);
            ps.setString(5, description);
            ps.setString(6, vendor);
            ps.setBigDecimal(7, amount);
            ps.setDate(8, java.sql.Date.valueOf(expenseDate));
            ps.setInt(9, expenseId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insertReimbursement(int expenseId, int requestedBy, LocalDate requestDate,
                                   String reimbursementStatus, Integer approvedBy,
                                   LocalDate paidDate, String notes) throws SQLException {
        String sql = """
                INSERT INTO reimbursements (expenseid, requested_by, request_date, status,
                                            approved_by, paid_date, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, expenseId);
            ps.setInt(2, requestedBy);
            ps.setDate(3, java.sql.Date.valueOf(requestDate));
            ps.setString(4, reimbursementStatus);
            setNullableInt(ps, 5, approvedBy);
            setNullableDate(ps, 6, paidDate);
            ps.setString(7, notes);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updateReimbursement(int reimbursementId, int expenseId, int requestedBy,
                                       LocalDate requestDate, String reimbursementStatus,
                                       Integer approvedBy, LocalDate paidDate, String notes)
            throws SQLException {
        String sql = """
                UPDATE reimbursements SET expenseid = ?, requested_by = ?, request_date = ?,
                    status = ?, approved_by = ?, paid_date = ?, notes = ?
                WHERE reimbursementid = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, expenseId);
            ps.setInt(2, requestedBy);
            ps.setDate(3, java.sql.Date.valueOf(requestDate));
            ps.setString(4, reimbursementStatus);
            setNullableInt(ps, 5, approvedBy);
            setNullableDate(ps, 6, paidDate);
            ps.setString(7, notes);
            ps.setInt(8, reimbursementId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insertNocheLatinaBudget(int year, String category, BigDecimal plannedAmount,
                                       String notes) throws SQLException {
        String sql = """
                INSERT INTO noche_latina_budgets (event_year, category, planned_amount, notes)
                VALUES (?, ?, ?, ?)""";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, year);
            ps.setString(2, category);
            ps.setBigDecimal(3, plannedAmount);
            ps.setString(4, notes);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updateNocheLatinaBudget(int budgetId, int year, String category,
                                           BigDecimal plannedAmount, String notes) throws SQLException {
        String sql = """
                UPDATE noche_latina_budgets SET event_year = ?, category = ?,
                    planned_amount = ?, notes = ? WHERE budgetid = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, year);
            ps.setString(2, category);
            ps.setBigDecimal(3, plannedAmount);
            ps.setString(4, notes);
            ps.setInt(5, budgetId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insertCommittee(String name, String description, Integer chairStudentId) throws SQLException {
        String sql = "INSERT INTO committees (name, description, chair_studentid) VALUES (?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, description);
            setNullableInt(ps, 3, chairStudentId);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updateCommittee(int committeeId, String name, String description,
                                   Integer chairStudentId) throws SQLException {
        String sql = """
                UPDATE committees SET name = ?, description = ?, chair_studentid = ?
                WHERE committeeid = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, description);
            setNullableInt(ps, 3, chairStudentId);
            ps.setInt(4, committeeId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insertCommitteeMember(int committeeId, int studentId, String role,
                                     LocalDate joinedDate) throws SQLException {
        String sql = """
                INSERT INTO committee_members (committeeid, studentid, role, joined_date)
                VALUES (?, ?, ?, ?)""";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, committeeId);
            ps.setInt(2, studentId);
            ps.setString(3, role);
            ps.setDate(4, java.sql.Date.valueOf(joinedDate));
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updateCommitteeMember(int committeeMemberId, int committeeId, int studentId,
                                         String role, LocalDate joinedDate) throws SQLException {
        String sql = """
                UPDATE committee_members SET committeeid = ?, studentid = ?, role = ?, joined_date = ?
                WHERE committee_member_id = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, committeeId);
            ps.setInt(2, studentId);
            ps.setString(3, role);
            ps.setDate(4, java.sql.Date.valueOf(joinedDate));
            ps.setInt(5, committeeMemberId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insertTask(int committeeId, String title, String description, Integer assignedStudentId,
                          LocalDate dueDate, String taskStatus) throws SQLException {
        String sql = """
                INSERT INTO tasks (committeeid, title, description, assigned_studentid, due_date, status)
                VALUES (?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, committeeId);
            ps.setString(2, title);
            ps.setString(3, description);
            setNullableInt(ps, 4, assignedStudentId);
            setNullableDate(ps, 5, dueDate);
            ps.setString(6, taskStatus);
            ps.executeUpdate();
            return generatedId(ps);
        }
    }

    public boolean updateTask(int taskId, int committeeId, String title, String description,
                              Integer assignedStudentId, LocalDate dueDate, String taskStatus)
            throws SQLException {
        String sql = """
                UPDATE tasks SET committeeid = ?, title = ?, description = ?, assigned_studentid = ?,
                    due_date = ?, status = ? WHERE taskid = ?""";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, committeeId);
            ps.setString(2, title);
            ps.setString(3, description);
            setNullableInt(ps, 4, assignedStudentId);
            setNullableDate(ps, 5, dueDate);
            ps.setString(6, taskStatus);
            ps.setInt(7, taskId);
            return ps.executeUpdate() > 0;
        }
    }

    public List<Map<String, String>> getPurchases() throws SQLException {
        return query("""
                SELECT purchaseid, fundraiserid, budgetid, item, quantity, unit_cost,
                       sold_quantity, purchase_date, vendor, notes
                FROM purchases ORDER BY purchase_date DESC, purchaseid""",
                "purchaseid", "fundraiserid", "budgetid", "item", "quantity", "unit_cost",
                "sold_quantity", "purchase_date", "vendor", "notes");
    }

    public List<Map<String, String>> getExpenses() throws SQLException {
        return query("""
                SELECT expenseid, studentid, eventid, committeeid, budgetid, description,
                       vendor, amount, expense_date
                FROM expenses ORDER BY expense_date DESC, expenseid""",
                "expenseid", "studentid", "eventid", "committeeid", "budgetid",
                "description", "vendor", "amount", "expense_date");
    }

    public List<Map<String, String>> getReimbursements() throws SQLException {
        return query("""
                SELECT r.reimbursementid, r.expenseid, r.requested_by, r.request_date, r.status,
                       r.approved_by, r.paid_date, r.notes, e.amount, e.description
                FROM reimbursements r JOIN expenses e ON e.expenseid = r.expenseid
                ORDER BY r.request_date DESC, r.reimbursementid""",
                "reimbursementid", "expenseid", "requested_by", "request_date", "status",
                "approved_by", "paid_date", "notes", "amount", "description");
    }

    public List<Map<String, String>> getNocheLatinaBudgets() throws SQLException {
        return query("""
                SELECT b.budgetid, b.event_year, b.category, b.planned_amount, b.notes,
                       COALESCE(actual.amount, 0.00) AS actual_amount
                FROM noche_latina_budgets b
                LEFT JOIN (
                    SELECT budget_spending.budgetid, SUM(budget_spending.amount) AS amount
                    FROM (
                        SELECT budgetid, amount FROM expenses WHERE budgetid IS NOT NULL
                        UNION ALL
                        SELECT budgetid, quantity * unit_cost AS amount
                        FROM purchases WHERE budgetid IS NOT NULL
                    ) budget_spending
                    GROUP BY budget_spending.budgetid
                ) actual ON actual.budgetid = b.budgetid
                ORDER BY b.event_year DESC, b.category""",
                "budgetid", "event_year", "category", "planned_amount", "notes", "actual_amount");
    }

    public List<Map<String, String>> getCommittees() throws SQLException {
        return query("""
                SELECT c.committeeid, c.name, c.description, c.chair_studentid,
                       m.name AS chair_name
                FROM committees c LEFT JOIN members m ON m.studentid = c.chair_studentid
                ORDER BY c.name""",
                "committeeid", "name", "description", "chair_studentid", "chair_name");
    }

    public List<Map<String, String>> getCommitteeMembers() throws SQLException {
        return query("""
                SELECT cm.committee_member_id, cm.committeeid, c.name AS committee_name,
                       cm.studentid, m.name AS member_name, cm.role, cm.joined_date
                FROM committee_members cm
                JOIN committees c ON c.committeeid = cm.committeeid
                JOIN members m ON m.studentid = cm.studentid
                ORDER BY c.name, m.name""",
                "committee_member_id", "committeeid", "committee_name", "studentid",
                "member_name", "role", "joined_date");
    }

    public List<Map<String, String>> getTasks() throws SQLException {
        return query("""
                SELECT t.taskid, t.committeeid, c.name AS committee_name, t.title, t.description,
                       t.assigned_studentid, m.name AS assignee, t.due_date, t.status
                FROM tasks t JOIN committees c ON c.committeeid = t.committeeid
                LEFT JOIN members m ON m.studentid = t.assigned_studentid
                ORDER BY t.due_date, t.taskid""",
                "taskid", "committeeid", "committee_name", "title", "description",
                "assigned_studentid", "assignee", "due_date", "status");
    }

    public List<Map<String, String>> getAttendanceRanking() throws SQLException {
        return query("""
                SELECT m.studentid, m.name,
                       COUNT(a.attendanceid) AS attendance_count
                FROM members m LEFT JOIN attendance a ON a.studentid = m.studentid
                GROUP BY m.studentid, m.name
                ORDER BY attendance_count DESC, m.name""",
                "studentid", "name", "attendance_count");
    }

    public List<Map<String, String>> getSpendingReport() throws SQLException {
        return query("""
                SELECT spending.eventid AS event_id,
                       COALESCE(e.eventName, 'Unassigned') AS event_name,
                       spending.category, SUM(spending.amount) AS total_spent
                FROM (
                    SELECT eventid, 'Expenses' AS category, amount
                    FROM expenses
                    UNION ALL
                    SELECT f.eventid, 'Fundraiser purchases' AS category,
                           p.quantity * p.unit_cost AS amount
                    FROM purchases p LEFT JOIN fundraisers f ON f.fundraiserid = p.fundraiserid
                ) spending
                LEFT JOIN events e ON e.eventid = spending.eventid
                GROUP BY spending.eventid, e.eventName, spending.category
                ORDER BY event_name, spending.category""",
                "event_id", "event_name", "category", "total_spent");
    }

    public List<Map<String, String>> getNocheLatinaSpendingReport() throws SQLException {
        return query("""
                SELECT b.event_year, b.category, b.planned_amount,
                       COALESCE(SUM(spending.amount), 0.00) AS actual_amount
                FROM noche_latina_budgets b
                LEFT JOIN (
                    SELECT budgetid, amount FROM expenses WHERE budgetid IS NOT NULL
                    UNION ALL
                    SELECT budgetid, quantity * unit_cost AS amount
                    FROM purchases WHERE budgetid IS NOT NULL
                ) spending ON spending.budgetid = b.budgetid
                GROUP BY b.budgetid, b.event_year, b.category, b.planned_amount
                ORDER BY b.event_year DESC, b.category""",
                "event_year", "category", "planned_amount", "actual_amount");
    }

    public boolean deletePurchase(int id) throws SQLException {
        return deleteById("DELETE FROM purchases WHERE purchaseid = ?", id);
    }

    public boolean deleteExpense(int id) throws SQLException {
        return deleteById("DELETE FROM expenses WHERE expenseid = ?", id);
    }

    public boolean deleteReimbursement(int id) throws SQLException {
        return deleteById("DELETE FROM reimbursements WHERE reimbursementid = ?", id);
    }

    public boolean deleteNocheLatinaBudget(int id) throws SQLException {
        return deleteById("DELETE FROM noche_latina_budgets WHERE budgetid = ?", id);
    }

    public boolean deleteCommittee(int id) throws SQLException {
        return deleteById("DELETE FROM committees WHERE committeeid = ?", id);
    }

    public boolean deleteCommitteeMember(int id) throws SQLException {
        return deleteById("DELETE FROM committee_members WHERE committee_member_id = ?", id);
    }

    public boolean deleteTask(int id) throws SQLException {
        return deleteById("DELETE FROM tasks WHERE taskid = ?", id);
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static void setNullableDate(PreparedStatement ps, int index, LocalDate value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.DATE);
        } else {
            ps.setDate(index, java.sql.Date.valueOf(value));
        }
    }

    private List<Map<String, String>> query(String sql, String... columns) throws SQLException {
        List<Map<String, String>> rows = new ArrayList<>();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                Map<String, String> row = new HashMap<>();
                for (String col : columns) {
                    row.put(col, rs.getString(col));
                }
                rows.add(row);
            }
        }
        return rows;
    }

    private boolean deleteById(String sql, int id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private int generatedId(PreparedStatement ps) throws SQLException {
        try (ResultSet keys = ps.getGeneratedKeys()) {
            if (keys.next()) {
                return keys.getInt(1);
            }
        }
        throw new SQLException("No generated key returned.");
    }

    @Override
    public void close() throws SQLException {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
    }
}
