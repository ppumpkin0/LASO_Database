
import java.util.*;
import java.sql.*;
import java.time.LocalDate;
// database creation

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

    //helpers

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
