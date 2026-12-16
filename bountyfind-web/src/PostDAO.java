package com.mycompany.bountyfinder;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All SQL for posts, their photos, their replies and the rewards. */
public class PostDAO {

    // ---------------- Saving ----------------

    public static void insert(Post p) {
        String type;
        String itemName;
        String brand;
        String itemDate;
        if (p instanceof MissingItemPost) {
            MissingItemPost m = (MissingItemPost) p;
            type = "MISSING";
            itemName = m.getItemName();
            brand = m.getBrand();
            itemDate = m.getDateLost().toString();
        } else {
            ProductRequestPost r = (ProductRequestPost) p;
            type = "PRODUCT";
            itemName = r.getProductName();
            brand = r.getBrand();
            itemDate = r.getDateLastSeen().toString();
        }

        int id = Database.insert("INSERT INTO posts (post_type, author_id, title, description, category,"
                        + " location, bounty_amount, status, created_at, removed, item_name, brand, item_date)"
                        + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                type, p.getAuthor().getAccountId(), p.getTitle(), p.getDescription(), p.getCategory().name(),
                p.getLocation(), p.getBountyAmount(), p.getStatus().name(), p.getCreatedAt().toString(),
                p.isRemoved() ? 1 : 0, itemName, brand, itemDate);
        p.setPostId(id);

        for (String path : p.getPhotos()) {
            insertPhoto(id, path);
        }
    }

    public static void insertPhoto(int postId, String path) {
        Database.update("INSERT INTO post_photos (post_id, path) VALUES (?, ?)", postId, path);
    }

    public static void updateStatus(int postId, PostStatus status) {
        Database.update("UPDATE posts SET status = ? WHERE post_id = ?", status.name(), postId);
    }

    public static void markRemoved(int postId) {
        Database.update("UPDATE posts SET removed = 1 WHERE post_id = ?", postId);
    }

    public static void insertReply(Reply r) {
        int id = Database.insert("INSERT INTO replies (post_id, finder_id, message, photo_path,"
                        + " found_location, confirmed, created_at, removed) VALUES (?,?,?,?,?,?,?,?)",
                r.getPostId(), r.getFinder().getAccountId(), r.getMessage(), r.getPhotoPath(),
                r.getFoundLocation(), 0, r.getCreatedAt().toString(), 0);
        r.setReplyId(id);
    }

    public static void markReplyConfirmed(int replyId) {
        Database.update("UPDATE replies SET confirmed = 1 WHERE reply_id = ?", replyId);
    }

    public static void markReplyRemoved(int replyId) {
        Database.update("UPDATE replies SET removed = 1 WHERE reply_id = ?", replyId);
    }

    public static void insertReward(Reward r) {
        int id = Database.insert("INSERT INTO rewards (post_id, reply_id, finder_id, amount, status, released_at)"
                        + " VALUES (?,?,?,?,?,?)",
                r.getPost().getId(), r.getReply().getId(), r.getFinder().getAccountId(), r.getAmount(),
                r.getStatus().name(), r.getReleasedAt() == null ? null : r.getReleasedAt().toString());
        r.setRewardId(id);
    }

    // ---------------- Loading (used once, when the program starts) ----------------

    // Loads every post with its photos and replies, newest post first
    public static List<Post> loadAllPosts(Map<Integer, Account> accounts) {
        List<Post> list = new ArrayList<>();
        Map<Integer, Post> byId = new HashMap<>();

        try (Connection c = Database.connect(); Statement st = c.createStatement()) {

            try (ResultSet rs = st.executeQuery("SELECT * FROM posts ORDER BY post_id DESC")) {
                while (rs.next()) {
                    User author = (User) accounts.get(rs.getInt("author_id"));
                    if (author == null) {
                        continue;
                    }
                    int id = rs.getInt("post_id");
                    String title = rs.getString("title");
                    String desc = rs.getString("description");
                    Category category = Category.valueOf(rs.getString("category"));
                    String location = rs.getString("location");
                    double bounty = rs.getDouble("bounty_amount");
                    PostStatus status = PostStatus.valueOf(rs.getString("status"));
                    LocalDateTime created = LocalDateTime.parse(rs.getString("created_at"));
                    boolean removed = rs.getInt("removed") == 1;
                    String itemName = rs.getString("item_name");
                    String brand = rs.getString("brand");
                    LocalDate itemDate = LocalDate.parse(rs.getString("item_date"));

                    Post p;
                    if (rs.getString("post_type").equals("MISSING")) {
                        p = new MissingItemPost(id, author, title, desc, category, location, bounty,
                                status, created, removed, itemName, brand, itemDate);
                    } else {
                        p = new ProductRequestPost(id, author, title, desc, category, location, bounty,
                                status, created, removed, itemName, brand, itemDate);
                    }
                    list.add(p);
                    byId.put(id, p);
                }
            }

            try (ResultSet rs = st.executeQuery("SELECT * FROM post_photos ORDER BY photo_id")) {
                while (rs.next()) {
                    Post p = byId.get(rs.getInt("post_id"));
                    if (p != null) {
                        p.attachPhoto(rs.getString("path"));
                    }
                }
            }

            try (ResultSet rs = st.executeQuery("SELECT * FROM replies ORDER BY reply_id")) {
                while (rs.next()) {
                    Post p = byId.get(rs.getInt("post_id"));
                    User finder = (User) accounts.get(rs.getInt("finder_id"));
                    if (p != null && finder != null) {
                        p.attachReply(new Reply(rs.getInt("reply_id"), p.getId(), finder,
                                rs.getString("message"), rs.getString("photo_path"),
                                rs.getString("found_location"), rs.getInt("confirmed") == 1,
                                LocalDateTime.parse(rs.getString("created_at")), rs.getInt("removed") == 1));
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
        return list;
    }

    // Loads every reward, newest first
    public static List<Reward> loadAllRewards(Map<Integer, Post> posts, Map<Integer, Reply> replies) {
        List<Reward> list = new ArrayList<>();
        try (Connection c = Database.connect();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM rewards ORDER BY reward_id DESC")) {
            while (rs.next()) {
                Post p = posts.get(rs.getInt("post_id"));
                Reply r = replies.get(rs.getInt("reply_id"));
                if (p != null && r != null) {
                    String released = rs.getString("released_at");
                    list.add(new Reward(rs.getInt("reward_id"), p, r, rs.getDouble("amount"),
                            RewardStatus.valueOf(rs.getString("status")),
                            released == null ? null : LocalDateTime.parse(released)));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
        return list;
    }
}
