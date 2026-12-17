package com.mycompany.bountyfinder;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Everything that talks to MySQL for Accounts, Reports and Saved Posts,
 * plus the connection settings and the table setup for the WHOLE program.
 * (Posts, replies and rewards are in PostDAO, notifications in NotificationDAO.)
 */
public class Database {

    // ---- MySQL settings: change these to match YOUR computer ----
    private static final String HOST = "localhost";
    private static final String PORT = "";
    private static final String DATABASE = "bountyfind_app";   // created automatically if it doesn't exist
    private static final String USER = "root";
    private static final String PASSWORD = "";       // the password you use in MySQL Workbench

    private static final String URL = "jdbc:mysql://" + HOST + ":" + PORT + "/" + DATABASE
            + "?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true";

    public static Connection connect() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    // ------------------------------------------------------------------
    // Two small helpers so we don't repeat the same code everywhere.
    // "Object... values" just means "any number of values for the ? marks".
    // ------------------------------------------------------------------

    // Runs INSERT / UPDATE / DELETE
    public static void update(String sql, Object... values) {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
    }

    // Runs an INSERT and returns the new row's id number
    public static int insert(String sql, Object... values) {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }
            ps.executeUpdate();
            ResultSet keys = ps.getGeneratedKeys();
            keys.next();
            return keys.getInt(1);
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------
    // Create ALL the tables (safe to call every time the program starts)
    // ------------------------------------------------------------------
    public static void createTables() {
        // Users and Administrators share one table. The "role" column tells them apart.
        update("CREATE TABLE IF NOT EXISTS accounts ("
                + "account_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "role VARCHAR(10) NOT NULL,"                  // 'USER' or 'ADMIN'
                + "name VARCHAR(100) NOT NULL,"
                + "email VARCHAR(100) NOT NULL UNIQUE,"
                + "password_hash VARCHAR(100) NOT NULL,"
                + "created_at VARCHAR(30) NOT NULL,"
                + "contact_number VARCHAR(30),"                 // users only
                + "total_earned DOUBLE DEFAULT 0,"              // users only
                + "total_given DOUBLE DEFAULT 0,"               // users only
                + "staff_id VARCHAR(30)"                        // admins only
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS posts ("
                + "post_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "post_type VARCHAR(10) NOT NULL,"             // 'MISSING' or 'PRODUCT'
                + "author_id INT NOT NULL,"
                + "title VARCHAR(200) NOT NULL,"
                + "description TEXT,"
                + "category VARCHAR(20) NOT NULL,"
                + "location VARCHAR(200),"
                + "bounty_amount DOUBLE NOT NULL DEFAULT 0,"
                + "status VARCHAR(10) NOT NULL,"
                + "created_at VARCHAR(30) NOT NULL,"
                + "removed INT NOT NULL DEFAULT 0,"
                + "item_name VARCHAR(200),"                     // itemName or productName
                + "brand VARCHAR(100),"
                + "item_date VARCHAR(10)"                       // dateLost or dateLastSeen
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS post_photos ("
                + "photo_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "post_id INT NOT NULL,"
                + "path VARCHAR(500) NOT NULL"
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS replies ("
                + "reply_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "post_id INT NOT NULL,"
                + "finder_id INT NOT NULL,"
                + "message VARCHAR(1000),"
                + "photo_path VARCHAR(500),"
                + "found_location VARCHAR(200),"
                + "confirmed INT NOT NULL DEFAULT 0,"
                + "created_at VARCHAR(30) NOT NULL,"
                + "removed INT NOT NULL DEFAULT 0"
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS rewards ("
                + "reward_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "post_id INT NOT NULL,"
                + "reply_id INT NOT NULL,"
                + "finder_id INT NOT NULL,"
                + "amount DOUBLE NOT NULL,"
                + "status VARCHAR(10) NOT NULL,"
                + "released_at VARCHAR(30)"
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS reports ("
                + "report_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "reporter_id INT NOT NULL,"
                + "target_type VARCHAR(10) NOT NULL,"           // 'POST' or 'REPLY'
                + "target_id INT NOT NULL,"
                + "reason VARCHAR(1000) NOT NULL,"
                + "status VARCHAR(20) NOT NULL,"
                + "handled_by INT,"
                + "created_at VARCHAR(30) NOT NULL"
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS saved_posts ("
                + "user_id INT NOT NULL,"
                + "post_id INT NOT NULL,"
                + "PRIMARY KEY (user_id, post_id)"
                + ") DEFAULT CHARSET=utf8mb4");

        update("CREATE TABLE IF NOT EXISTS notifications ("
                + "notification_id INT PRIMARY KEY AUTO_INCREMENT,"
                + "recipient_id INT NOT NULL,"
                + "type VARCHAR(30) NOT NULL,"
                + "message VARCHAR(500) NOT NULL,"
                + "is_read INT NOT NULL DEFAULT 0,"
                + "created_at VARCHAR(30) NOT NULL"
                + ") DEFAULT CHARSET=utf8mb4");
    }

    // ------------------------------------------------------------------
    // ACCOUNTS (users and admins)
    // ------------------------------------------------------------------

    public static void saveAccount(Account a) {
        String role = "USER";
        String contact = null;
        String staffId = null;
        if (a instanceof Administrator) {
            role = "ADMIN";
            staffId = ((Administrator) a).getStaffId();
        } else if (a instanceof User) {
            contact = ((User) a).getContactNumber();
        }
        int id = insert("INSERT INTO accounts (role, name, email, password_hash, created_at,"
                        + " contact_number, staff_id) VALUES (?,?,?,?,?,?,?)",
                role, a.getName(), a.getEmail(), a.getPasswordHash(),
                a.getCreatedAt().toString(), contact, staffId);
        a.setAccountId(id);
    }

    // Loads every account (used once, when the program starts)
    public static List<Account> getAllAccounts() {
        List<Account> result = new ArrayList<>();
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM accounts ORDER BY account_id")) {
            while (rs.next()) {
                int id = rs.getInt("account_id");
                String name = rs.getString("name");
                String email = rs.getString("email");
                String hash = rs.getString("password_hash");
                LocalDateTime created = LocalDateTime.parse(rs.getString("created_at"));

                if (rs.getString("role").equals("ADMIN")) {
                    result.add(new Administrator(id, name, email, hash, created, rs.getString("staff_id")));
                } else {
                    result.add(new User(id, name, email, hash, created, rs.getString("contact_number"),
                            rs.getDouble("total_earned"), rs.getDouble("total_given")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
        return result;
    }

    public static void updateProfile(User u) {
        update("UPDATE accounts SET name = ?, contact_number = ? WHERE account_id = ?",
                u.getName(), u.getContactNumber(), u.getAccountId());
    }

    // For admins (they only have a name to change)
    public static void updateName(Account a) {
        update("UPDATE accounts SET name = ? WHERE account_id = ?", a.getName(), a.getAccountId());
    }

    public static void updatePassword(Account a) {
        update("UPDATE accounts SET password_hash = ? WHERE account_id = ?",
                a.getPasswordHash(), a.getAccountId());
    }

    public static void updateTotals(User u) {
        update("UPDATE accounts SET total_earned = ?, total_given = ? WHERE account_id = ?",
                u.getTotalEarned(), u.getTotalGiven(), u.getAccountId());
    }

    // ------------------------------------------------------------------
    // SAVED POSTS
    // ------------------------------------------------------------------

    public static void savePostFor(User u, Post p) {
        update("INSERT IGNORE INTO saved_posts (user_id, post_id) VALUES (?, ?)",
                u.getAccountId(), p.getId());
    }

    public static void unsavePostFor(User u, Post p) {
        update("DELETE FROM saved_posts WHERE user_id = ? AND post_id = ?",
                u.getAccountId(), p.getId());
    }

    // Every saved post as a pair {userId, postId} (used once, at startup)
    public static List<int[]> getAllSavedPosts() {
        List<int[]> result = new ArrayList<>();
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT user_id, post_id FROM saved_posts")) {
            while (rs.next()) {
                result.add(new int[]{rs.getInt("user_id"), rs.getInt("post_id")});
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
        return result;
    }

    // ------------------------------------------------------------------
    // REPORTS
    // ------------------------------------------------------------------

    public static void saveReport(Report r) {
        String type = (r.getTarget() instanceof Post) ? "POST" : "REPLY";
        int id = insert("INSERT INTO reports (reporter_id, target_type, target_id, reason, status, created_at)"
                        + " VALUES (?,?,?,?,?,?)",
                r.getReporter().getAccountId(), type, r.getTarget().getId(), r.getReason(),
                r.getStatus().name(), r.getCreatedAt().toString());
        r.setReportId(id);
    }

    // Saves the new status and which admin handled it
    public static void updateReport(Report r) {
        update("UPDATE reports SET status = ?, handled_by = ? WHERE report_id = ?",
                r.getStatus().name(), r.getHandledBy().getAccountId(), r.getReportId());
    }

    // Loads every report, newest first (used once, at startup).
    // The maps let us connect each report to the real Post / Reply / User objects.
    public static List<Report> loadReports(Map<Integer, Account> accounts,
                                           Map<Integer, Post> posts, Map<Integer, Reply> replies) {
        List<Report> result = new ArrayList<>();
        try (Connection c = connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM reports ORDER BY report_id DESC")) {
            while (rs.next()) {
                User reporter = (User) accounts.get(rs.getInt("reporter_id"));

                Reportable target;
                if (rs.getString("target_type").equals("POST")) {
                    target = posts.get(rs.getInt("target_id"));
                } else {
                    target = replies.get(rs.getInt("target_id"));
                }

                Administrator admin = null;
                int adminId = rs.getInt("handled_by");
                if (adminId != 0) {                      // 0 means "no admin yet"
                    admin = (Administrator) accounts.get(adminId);
                }

                if (reporter != null && target != null) {
                    result.add(new Report(rs.getInt("report_id"), reporter, target,
                            rs.getString("reason"), ReportStatus.valueOf(rs.getString("status")),
                            admin, LocalDateTime.parse(rs.getString("created_at"))));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
        return result;
    }
}
