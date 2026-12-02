
import java.util.*;
import java.sql.*;

// database creation

public class database {
    private Connection connection;
    private Statement statement;

    public database() {
        try {
            // Load the JDBC driver
            Class.forName("com.mysql.cj.jdbc.Driver");
            // Establish a connection to the database
            connection = DriverManager.getConnection("jdbc:mysql://localhost:3360/LASODatabase", "username", "password"); //need to update with actual db link
            statement = connection.createStatement();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void createTable() {
        try {
            String sql = """
            CREATE TABLE IF NOT EXISTS members(
                studentid INT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(50) NOT NULL, email VARCHAR(50) NOT NULL, phoneNumber VARCHAR(15) NOT NULL);
            CREATE TABLE IF NOT EXISTS events(
                eventid INT PRIMARY KEY AUTO_INCREMENT, eventName VARCHAR(50) NOT NULL, eventDate DATE NOT NULL, eventLocation VARCHAR(100) NOT NULL, budget DECIMAL(10, 2) NOT NULL, description TEXT, supplies TEXT);
            CREATE TABLE IF NOT EXISTS attendance(
                attendanceid INT PRIMARY KEY AUTO_INCREMENT, studentid INT NOT NULL, eventid
    INT NOT NULL, FOREIGN KEY (studentid) REFERENCES members(studentid), FOREIGN KEY (eventid) REFERENCES events(eventid));
            CREATE TABLE IF NOT EXISTS officers(
                officerid INT PRIMARY KEY AUTO_INCREMENT, FOREIGN KEY (studentid) REFERENCES members(studentid), name VARCHAR(50) NOT NULL, email VARCHAR(50) NOT NULL, position VARCHAR(50) NOT NULL, phoneNumber VARCHAR(15) NOT NULL);
            CREATE TABLE IF NOT EXISTS fundraisers(
                fundraiserid INT PRIMARY KEY AUTO_INCREMENT, eventid INT NOT NULL, FOREIGN KEY (eventid) REFERENCES events(eventid), name VARCHAR(50) NOT NULL, description TEXT, supplies TEXT, goal DECIMAL(10, 2) NOT NULL, raised DECIMAL(10, 2) NOT NULL, date DATE NOT NULL, soldItems TEXT);
            """;;
            statement.executeUpdate(sql);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void insertMember(String studentid, String name, String email, String phoneNumber) {
        try {
            String sql = "INSERT INTO members (studentid, name, email, phoneNumber) VALUES (?, ?, ?, ?)";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, studentid);
            preparedStatement.setString(2, name);
            preparedStatement.setString(3, email);
            preparedStatement.setString(4, phoneNumber);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void insertOfficer(String studentid, String name, String email, String phoneNumber, String position) {
        try {
            String sql = "INSERT INTO officers (studentid, name, email, phoneNumber, position) VALUES (?, ?, ?, ?, ?)";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, studentid);
            preparedStatement.setString(2, name);
            preparedStatement.setString(3, email);
            preparedStatement.setString(4, phoneNumber);
            preparedStatement.setString(5, position);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
        public void insertEvent(String eventId,String eventName, String eventDate, String eventLocation, double budget, String description, String supplies) {
        try {
            String sql = "INSERT INTO events (eventid, eventName, eventDate, eventLocation, budget, description, supplies) VALUES (?, ?, ?, ?, ?, ?, ?)";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, eventId);
            preparedStatement.setString(2, eventName);
            preparedStatement.setString(3, eventDate);
            preparedStatement.setString(4, eventLocation);
            preparedStatement.setDouble(5, budget);
            preparedStatement.setString(6, description);
            preparedStatement.setString(7, supplies);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
    public void insertFundraiser(String fundraiserId, String eventId, String name, String description, String supplies, double goal, double raised, String date, String soldItems) {
        try {
            String sql = "INSERT INTO fundraisers (fundraiserid, eventid, name, description, supplies, goal, raised, date, soldItems) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, fundraiserId);
            preparedStatement.setString(2, eventId);
            preparedStatement.setString(3, name);
            preparedStatement.setString(4, description);
            preparedStatement.setString(5, supplies);
            preparedStatement.setDouble(6, goal);
            preparedStatement.setDouble(7, raised);
            preparedStatement.setString(8, date);
            preparedStatement.setString(9, soldItems);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void deleteMember(String studentid) {
        try {
            String sql = "DELETE FROM members WHERE studentid = ?";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, studentid);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void deleteOfficer(String officerId) {
        try {
            String sql = "DELETE FROM officers WHERE officerid = ?";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, officerId);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void deleteEvent(String eventId) {
        try {
            String sql = "DELETE FROM events WHERE eventid = ?";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, eventId);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void deleteFundraiser(String fundraiserId) {
        try {
            String sql = "DELETE FROM fundraisers WHERE fundraiserid = ?";
            PreparedStatement preparedStatement = connection.prepareStatement(sql);
            preparedStatement.setString(1, fundraiserId);
            preparedStatement.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public List<Map<String, String>> getMembers() {
        List<Map<String, String>> members = new ArrayList<>();
        try {
            String sql = "SELECT * FROM members";
            ResultSet resultSet = statement.executeQuery(sql);
            while (resultSet.next()) {
                Map<String, String> member = new HashMap<>();
                member.put("studentid", String.valueOf(resultSet.getInt("studentid")));
                member.put("name", resultSet.getString("name"));
                member.put("email", resultSet.getString("email"));
                member.put("phoneNumber", resultSet.getString("phoneNumber"));
                members.add(member);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return members;
    }

    public List<Map<String, String>> getOfficers() {
        List<Map<String, String>> officers = new ArrayList<>();
        try {
            String sql = "SELECT * FROM officers";
            ResultSet resultSet = statement.executeQuery(sql);
            while (resultSet.next()) {
                Map<String, String> officer = new HashMap<>();
                officer.put("studentid", String.valueOf(resultSet.getInt("studentid")));
                officer.put("name", resultSet.getString("name"));
                officer.put("email", resultSet.getString("email"));
                officer.put("phoneNumber", resultSet.getString("phoneNumber"));
                officer.put("position", resultSet.getString("position"));
                officers.add(officer);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return officers;
    }

    public List<Map<String, String>> getEvents() {
        List<Map<String, String>> events = new ArrayList<>();
        try {
            String sql = "SELECT * FROM events";
            ResultSet resultSet = statement.executeQuery(sql);
            while (resultSet.next()) {
                Map<String, String> event = new HashMap<>();
                event.put("eventid", String.valueOf(resultSet.getInt("eventid")));
                event.put("name", resultSet.getString("name"));
                event.put("description", resultSet.getString("description"));
                event.put("date", resultSet.getString("date"));
                event.put("time", resultSet.getString("time"));
                event.put("budget", String.valueOf(resultSet.getDouble("budget")));
                event.put("description", resultSet.getString("description"));
                events.add(event);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return events;
    }


    // delete member, events, and officers next
    public void close() {
        try {
            if (statement != null) statement.close();
            if (connection != null) connection.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}