package com.mycompany.bountyfinder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class User extends Account implements Notifiable {
    private String contactNumber;
    private double totalEarned;
    private double totalGiven;
    private final List<Post> posts = new ArrayList<>();
    private final Set<Post> savedPosts = new LinkedHashSet<>();
    private final List<Notification> notifications = new ArrayList<>();

    // New user
    public User(String name, String email, String password, String contactNumber) {
        super(name, email, password);
        this.contactNumber = contactNumber;
    }

    // User loaded from the database
    public User(int id, String name, String email, String passwordHash, LocalDateTime createdAt,
                String contactNumber, double totalEarned, double totalGiven) {
        super(id, name, email, passwordHash, createdAt);
        this.contactNumber = contactNumber;
        this.totalEarned = totalEarned;
        this.totalGiven = totalGiven;
    }

    // ---- Used only when the program loads everything from MySQL at startup (no saving) ----
    void attachPost(Post p) { posts.add(0, p); }
    void attachSavedPost(Post p) { savedPosts.add(p); }
    void attachNotification(Notification n) { notifications.add(0, n); }

    // ---- Methods from the class diagram ----

    public Post createPost(Post post) {
        PostDAO.insert(post);          // save the post to MySQL
        posts.add(post);
        return post;
    }

    public void savePost(Post post) {
        if (savedPosts.add(post)) {
            Database.savePostFor(this, post);
        }
    }

    public void unsavePost(Post post) {
        if (savedPosts.remove(post)) {
            Database.unsavePostFor(this, post);
        }
    }

    public boolean isPostSaved(Post post) {
        return savedPosts.contains(post);
    }

    public Reply replyTo(Post post, String message, String photoPath, String foundLocation) {
        Reply reply = new Reply(this, message, photoPath, foundLocation);
        post.addReply(reply);          // saves the reply
        post.getAuthor().receive(new Notification(
                post.getAuthor(),
                NotificationType.NEW_REPLY,
                this.getName() + " replied to your post: \"" + post.getTitle() + "\""
        ));
        return reply;
    }

    // The post owner confirms a reply: the bounty moves from this user to the finder
    public Reward confirmReply(Post post, Reply reply) {
        if (!post.isOwnedBy(this)) {
            throw new IllegalStateException("Only the post owner can confirm a reply.");
        }
        Reward reward = post.confirmReply(reply);
        if (reward != null) {
            addGiven(reward.getAmount());
            reply.getFinder().addEarned(reward.getAmount());

            reply.getFinder().receive(new Notification(
                    reply.getFinder(),
                    NotificationType.REPLY_CONFIRMED,
                    "Your reply on \"" + post.getTitle() + "\" was confirmed by " + this.getName() + "!"
            ));
            reply.getFinder().receive(new Notification(
                    reply.getFinder(),
                    NotificationType.REWARD_RECEIVED,
                    String.format("Reward of \u20B1%.2f released for \"%s\"!", reward.getAmount(), post.getTitle())
            ));
        }
        return reward;
    }

    public Report fileReport(Reportable target, String reason) {
        Report report = new Report(this, target, reason);
        Database.saveReport(report);   // save to MySQL
        return report;
    }

    public List<Post> viewHistory() {
        return new ArrayList<>(posts);
    }

    public void updateProfile(String newName, String newContact) {
        if (newName != null && !newName.trim().isEmpty()) {
            this.name = newName.trim();
        }
        if (newContact != null && !newContact.trim().isEmpty()) {
            this.contactNumber = newContact.trim();
        }
        Database.updateProfile(this);
    }

    // Moving bounty money (also saved to MySQL)
    public void addEarned(double amount) {
        this.totalEarned += amount;
        Database.updateTotals(this);
    }

    public void addGiven(double amount) {
        this.totalGiven += amount;
        Database.updateTotals(this);
    }

    @Override
    public String getRole() {
        return "User";
    }

    @Override
    public void receive(Notification notification) {
        NotificationDAO.insert(notification);   // save to MySQL
        notifications.add(0, notification);     // newest first
    }

    @Override
    public int getUnreadCount() {
        int count = 0;
        for (Notification n : notifications) {
            if (!n.isRead()) {
                count++;
            }
        }
        return count;
    }

    // getters
    public String getContactNumber() { return contactNumber; }
    public double getTotalEarned() { return totalEarned; }
    public double getTotalGiven() { return totalGiven; }
    public List<Post> getPosts() { return posts; }
    public Set<Post> getSavedPosts() { return savedPosts; }
    public List<Notification> getNotifications() { return notifications; }
}
