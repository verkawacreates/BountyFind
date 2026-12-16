package com.mycompany.bountyfinder;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** All SQL for the notifications table. */
public class NotificationDAO {

    public static void insert(Notification n) {
        int id = Database.insert("INSERT INTO notifications (recipient_id, type, message, is_read, created_at)"
                        + " VALUES (?,?,?,?,?)",
                n.getRecipient().getAccountId(), n.getType().name(), n.getMessage(),
                n.isRead() ? 1 : 0, n.getCreatedAt().toString());
        n.setNotificationId(id);
    }

    public static void markRead(int notificationId) {
        Database.update("UPDATE notifications SET is_read = 1 WHERE notification_id = ?", notificationId);
    }

    // Every notification, oldest first (used once, at startup)
    public static List<Notification> loadAll(Map<Integer, Account> accounts) {
        List<Notification> list = new ArrayList<>();
        try (Connection c = Database.connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM notifications ORDER BY notification_id")) {
            while (rs.next()) {
                Account recipient = accounts.get(rs.getInt("recipient_id"));
                if (recipient instanceof User) {
                    list.add(new Notification(rs.getInt("notification_id"), (User) recipient,
                            NotificationType.valueOf(rs.getString("type")), rs.getString("message"),
                            rs.getInt("is_read") == 1, LocalDateTime.parse(rs.getString("created_at"))));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
        return list;
    }
}
