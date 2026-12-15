import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * BountyFind: A Social Feed-Based Lost Item and Product Finder with Reward System
 * IT214 Object-Oriented Programming - BSIT-2R2
 * Single-File Complete Application with Window Icon & Image Rendering
 */
public class BountyFind {
    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        SwingUtilities.invokeLater(() -> {
            LoginDialog loginDialog = new LoginDialog(null);
            loginDialog.setVisible(true);

            if (loginDialog.getAuthenticatedAccount() != null) {
                MainDashboardFrame dashboard = new MainDashboardFrame(loginDialog.getAuthenticatedAccount());
                dashboard.setVisible(true);
            } else {
                System.exit(0);
            }
        });
    }
}

// ============================================================================
// 1. ENUMERATIONS (Domain Attribute Types)
// ============================================================================

enum PostStatus {
    MISSING, FOUND, CLOSED
}

enum Category {
    ELECTRONICS, DOCUMENTS, ACCESSORIES, CLOTHING, PERSONAL_CARE, OTHER
}

enum RewardStatus {
    PENDING, RELEASED
}

enum ReportStatus {
    PENDING, RESOLVED, DISMISSED
}

enum NotificationType {
    NEW_REPLY, REPLY_CONFIRMED, REWARD_RECEIVED, REPORT_RESOLVED
}

// ============================================================================
// 2. INTERFACES (Reportable & Notifiable)
// ============================================================================

interface Reportable {
    int getId();
    boolean isRemoved();
    void remove();
    String getReportableSummary();
}

interface Notifiable {
    void receive(Notification notification);
    int getUnreadCount();
}

// ============================================================================
// 3. OOP DOMAIN MODEL (Abstraction, Inheritance, Encapsulation, Polymorphism)
// ============================================================================

abstract class Account {
    private static int idCounter = 100;

    protected int accountId;
    protected String name;
    protected String email;
    protected String passwordHash;
    protected LocalDateTime createdAt;

    public Account(String name, String email, String password) {
        this.accountId = ++idCounter;
        this.name = name;
        this.email = email;
        this.passwordHash = hashPassword(password);
        this.createdAt = LocalDateTime.now();
    }

    private String hashPassword(String raw) {
        return Integer.toHexString(raw.hashCode());
    }

    public boolean login(String email, String password) {
        return this.email.equalsIgnoreCase(email.trim())
                && this.passwordHash.equals(hashPassword(password));
    }

    public void logout() {
        // Session cleanup hook
    }

    public boolean changePassword(String oldPwd, String newPwd) {
        if (newPwd == null || newPwd.trim().length() < 4) {
            return false;
        }
        if (this.passwordHash.equals(hashPassword(oldPwd))) {
            this.passwordHash = hashPassword(newPwd.trim());
            return true;
        }
        return false;
    }

    public abstract String getRole();

    public int getAccountId() { return accountId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

class User extends Account implements Notifiable {
    private String contactNumber;
    private double totalEarned;
    private double totalGiven;
    private final List<Post> posts;
    private final Set<Post> savedPosts;
    private final List<Notification> notifications;

    public User(String name, String email, String password, String contactNumber) {
        super(name, email, password);
        this.contactNumber = contactNumber;
        this.totalEarned = 0.0;
        this.totalGiven = 0.0;
        this.posts = new ArrayList<>();
        this.savedPosts = new LinkedHashSet<>();
        this.notifications = new ArrayList<>();
    }

    public Post createPost(Post post) {
        posts.add(post);
        return post;
    }

    public void savePost(Post post) {
        savedPosts.add(post);
    }

    public void unsavePost(Post post) {
        savedPosts.remove(post);
    }

    public boolean isPostSaved(Post post) {
        return savedPosts.contains(post);
    }

    public Reply replyTo(Post post, String message, String photoPath, String foundLocation) {
        Reply reply = new Reply(this, message, photoPath, foundLocation);
        post.addReply(reply);
        post.getAuthor().receive(new Notification(
                post.getAuthor(),
                NotificationType.NEW_REPLY,
                this.getName() + " replied to your post: \"" + post.getTitle() + "\""
        ));
        return reply;
    }

    public Reward confirmReply(Post post, Reply reply) {
        Reward reward = post.confirmReply(reply);
        if (reward != null) {
            this.totalGiven += reward.getAmount();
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
        return new Report(this, target, reason);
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
    }

    public void addEarned(double amount) { this.totalEarned += amount; }
    public void addGiven(double amount) { this.totalGiven += amount; }

    @Override
    public String getRole() {
        return "User";
    }

    @Override
    public void receive(Notification notification) {
        notifications.add(0, notification);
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

    public String getContactNumber() { return contactNumber; }
    public double getTotalEarned() { return totalEarned; }
    public double getTotalGiven() { return totalGiven; }
    public Set<Post> getSavedPosts() { return savedPosts; }
    public List<Notification> getNotifications() { return notifications; }
}

class Administrator extends Account {
    private final String staffId;

    public Administrator(String name, String email, String password, String staffId) {
        super(name, email, password);
        this.staffId = staffId;
    }

    public void reviewReport(Report report) {
        if (report != null && report.isPending()) {
            removeContent(report.getTarget());
            report.resolve(this);
            report.getReporter().receive(new Notification(
                    report.getReporter(),
                    NotificationType.REPORT_RESOLVED,
                    "Your report #" + report.getReportId() + " was resolved and violating content was removed."
            ));
        }
    }

    public void removeContent(Reportable target) {
        if (target != null && !target.isRemoved()) {
            target.remove();
        }
    }

    public void dismissReport(Report report) {
        if (report != null && report.isPending()) {
            report.dismiss(this);
            report.getReporter().receive(new Notification(
                    report.getReporter(),
                    NotificationType.REPORT_RESOLVED,
                    "Your report #" + report.getReportId() + " was reviewed and dismissed by Admin."
            ));
        }
    }

    @Override
    public String getRole() {
        return "Administrator";
    }

    public String getStaffId() { return staffId; }
}

abstract class Post implements Reportable {
    private static int postCounter = 100;

    protected int postId;
    protected User author;
    protected String title;
    protected String description;
    protected Category category;
    protected String location;
    protected double bountyAmount;
    protected PostStatus status;
    protected LocalDateTime createdAt;
    protected List<String> photos;
    protected List<Reply> replies;
    protected boolean removed;

    public Post(User author, String title, String description, Category category,
                String location, double bountyAmount) {
        this.postId = ++postCounter;
        this.author = author;
        this.title = title;
        this.description = description;
        this.category = category;
        this.location = location;
        this.bountyAmount = bountyAmount;
        this.status = PostStatus.MISSING;
        this.createdAt = LocalDateTime.now();
        this.photos = new ArrayList<>();
        this.replies = new ArrayList<>();
        this.removed = false;
    }

    public void addReply(Reply reply) {
        this.replies.add(reply);
    }

    public Reward confirmReply(Reply reply) {
        if (this.status != PostStatus.MISSING || reply == null || reply.isRemoved()) {
            return null;
        }
        reply.confirm();
        updateStatus(PostStatus.FOUND);
        Reward reward = new Reward(this, reply);
        reward.release();
        return reward;
    }

    public void updateStatus(PostStatus status) {
        this.status = status;
    }

    public void close() {
        this.status = PostStatus.CLOSED;
    }

    public boolean isOwnedBy(User user) {
        return user != null && this.author.getAccountId() == user.getAccountId();
    }

    public abstract String getPostType();
    public abstract String getSummary();

    @Override
    public int getId() { return postId; }

    @Override
    public boolean isRemoved() { return removed; }

    @Override
    public void remove() { this.removed = true; }

    @Override
    public String getReportableSummary() {
        return "[Post #" + postId + "] " + title + " by " + author.getName();
    }

    public int getPostId() { return postId; }
    public User getAuthor() { return author; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Category getCategory() { return category; }
    public String getLocation() { return location; }
    public double getBountyAmount() { return bountyAmount; }
    public PostStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<String> getPhotos() { return photos; }

    public void addPhoto(String photoPath) {
        if (photoPath != null && !photoPath.trim().isEmpty()) {
            this.photos.add(photoPath.trim());
        }
    }

    public List<Reply> getReplies() { return replies; }
}

class MissingItemPost extends Post {
    private final String itemName;
    private final String brand;
    private final LocalDate dateLost;

    public MissingItemPost(User author, String title, String description, Category category,
                           String location, double bountyAmount,
                           String itemName, String brand, LocalDate dateLost) {
        super(author, title, description, category, location, bountyAmount);
        this.itemName = itemName;
        this.brand = brand;
        this.dateLost = dateLost;
    }

    @Override
    public String getPostType() {
        return "MISSING ITEM";
    }

    @Override
    public String getSummary() {
        return String.format("Item: %s (%s) | Lost on %s at %s",
                itemName, brand.isEmpty() ? "Unbranded" : brand, dateLost, location);
    }

    public String getItemName() { return itemName; }
    public String getBrand() { return brand; }
    public LocalDate getDateLost() { return dateLost; }
}

class ProductRequestPost extends Post {
    private final String productName;
    private final String brand;
    private final LocalDate dateLastSeen;

    public ProductRequestPost(User author, String title, String description, Category category,
                              String location, double bountyAmount,
                              String productName, String brand, LocalDate dateLastSeen) {
        super(author, title, description, category, location, bountyAmount);
        this.productName = productName;
        this.brand = brand;
        this.dateLastSeen = dateLastSeen;
    }

    @Override
    public String getPostType() {
        return "PRODUCT REQUEST";
    }

    @Override
    public String getSummary() {
        return String.format("Product: %s (%s) | Last seen %s near %s",
                productName, brand.isEmpty() ? "Any Brand" : brand, dateLastSeen, location);
    }

    public String getProductName() { return productName; }
    public String getBrand() { return brand; }
    public LocalDate getDateLastSeen() { return dateLastSeen; }
}

class Reply implements Reportable {
    private static int replyCounter = 500;

    private final int replyId;
    private final User finder;
    private final String message;
    private final String photoPath;
    private final String foundLocation;
    private boolean confirmed;
    private final LocalDateTime createdAt;
    private boolean removed;

    public Reply(User finder, String message, String photoPath, String foundLocation) {
        this.replyId = ++replyCounter;
        this.finder = finder;
        this.message = message;
        this.photoPath = photoPath;
        this.foundLocation = foundLocation;
        this.confirmed = false;
        this.createdAt = LocalDateTime.now();
        this.removed = false;
    }

    public void confirm() { this.confirmed = true; }
    public boolean isConfirmed() { return confirmed; }

    @Override
    public int getId() { return replyId; }

    @Override
    public boolean isRemoved() { return removed; }

    @Override
    public void remove() { this.removed = true; }

    @Override
    public String getReportableSummary() {
        return "[Reply #" + replyId + "] \"" + message + "\" by " + finder.getName();
    }

    public int getReplyId() { return replyId; }
    public User getFinder() { return finder; }
    public String getMessage() { return message; }
    public String getPhotoPath() { return photoPath; }
    public String getFoundLocation() { return foundLocation; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

class Reward {
    private static int rewardCounter = 900;

    private final int rewardId;
    private final Post post;
    private final Reply reply;
    private final User finder;
    private final double amount;
    private RewardStatus status;
    private LocalDateTime releasedAt;

    public Reward(Post post, Reply reply) {
        this.rewardId = ++rewardCounter;
        this.post = post;
        this.reply = reply;
        this.finder = reply.getFinder();
        this.amount = post.getBountyAmount();
        this.status = RewardStatus.PENDING;
    }

    public void release() {
        this.status = RewardStatus.RELEASED;
        this.releasedAt = LocalDateTime.now();
    }

    public int getRewardId() { return rewardId; }
    public Post getPost() { return post; }
    public Reply getReply() { return reply; }
    public User getFinder() { return finder; }
    public double getAmount() { return amount; }
    public RewardStatus getStatus() { return status; }
    public LocalDateTime getReleasedAt() { return releasedAt; }
}

class Report {
    private static int reportCounter = 700;

    private final int reportId;
    private final User reporter;
    private final Reportable target;
    private final String reason;
    private ReportStatus status;
    private Administrator handledBy;
    private final LocalDateTime createdAt;

    public Report(User reporter, Reportable target, String reason) {
        this.reportId = ++reportCounter;
        this.reporter = reporter;
        this.target = target;
        this.reason = reason;
        this.status = ReportStatus.PENDING;
        this.createdAt = LocalDateTime.now();
    }

    public void resolve(Administrator admin) {
        this.handledBy = admin;
        this.status = ReportStatus.RESOLVED;
    }

    public void dismiss(Administrator admin) {
        this.handledBy = admin;
        this.status = ReportStatus.DISMISSED;
    }

    public boolean isPending() {
        return this.status == ReportStatus.PENDING;
    }

    public int getReportId() { return reportId; }
    public User getReporter() { return reporter; }
    public Reportable getTarget() { return target; }
    public String getReason() { return reason; }
    public ReportStatus getStatus() { return status; }
    public Administrator getHandledBy() { return handledBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

class Notification {
    private static int notifCounter = 300;

    private final int notificationId;
    private final User recipient;
    private final NotificationType type;
    private final String message;
    private boolean read;
    private final LocalDateTime createdAt;

    public Notification(User recipient, NotificationType type, String message) {
        this.notificationId = ++notifCounter;
        this.recipient = recipient;
        this.type = type;
        this.message = message;
        this.read = false;
        this.createdAt = LocalDateTime.now();
    }

    public void markAsRead() { this.read = true; }
    public boolean isRead() { return read; }
    public int getNotificationId() { return notificationId; }
    public User getRecipient() { return recipient; }
    public NotificationType getType() { return type; }
    public String getMessage() { return message; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

// ============================================================================
// 4. DATA & BUSINESS SERVICE (In-Memory Store + Pre-Seeded Demo Records)
// ============================================================================

class BountyFindService {
    private static BountyFindService instance;

    private final List<Account> accounts;
    private final List<Post> posts;
    private final List<Reward> rewards;
    private final List<Report> reports;

    private BountyFindService() {
        accounts = new ArrayList<>();
        posts = new ArrayList<>();
        rewards = new ArrayList<>();
        reports = new ArrayList<>();
        seedInitialData();
    }

    public static synchronized BountyFindService getInstance() {
        if (instance == null) {
            instance = new BountyFindService();
        }
        return instance;
    }

    private void seedInitialData() {
        User johnver = new User("Johnver Ordeniza", "johnver@ustp.edu.ph", "1234", "0917-111-2233");
        User jet = new User("Jet Clev Tion", "jet@ustp.edu.ph", "1234", "0917-444-5566");
        User mark = new User("Mark John Nanol", "mark@ustp.edu.ph", "1234", "0917-777-8899");
        User nicole = new User("Nicole Duyan", "nicole@ustp.edu.ph", "1234", "0918-222-3344");
        Administrator admin = new Administrator("Mrs. Jocelyn Garrido (Admin)", "admin@ustp.edu.ph", "admin123", "2026-004");

        johnver.addEarned(1500.00);
        johnver.addGiven(500.00);

        accounts.add(johnver);
        accounts.add(jet);
        accounts.add(mark);
        accounts.add(nicole);
        accounts.add(admin);

        // Post 1: Missing Headset
        MissingItemPost post1 = new MissingItemPost(
                nicole,
                "LOST: Sony WH-1000XM4 Headset",
                "Left on chair after IT214 lab class. Black carrying case with silver zipper. Please help find!",
                Category.ELECTRONICS,
                "Rm 09-308, USTP CDO",
                1500.00,
                "Sony WH-1000XM4",
                "Sony",
                LocalDate.of(2026, 12, 16)
        );
        post1.addPhoto("sample_headset.png");
        nicole.createPost(post1);
        posts.add(post1);

        jet.replyTo(post1,
                "Found on the teacher's podium in Rm 09-308! Turned over to lab guard.",
                "proof_podium.jpg",
                "Rm 09-308, USTP");

        // Post 2: Product Request
        ProductRequestPost post2 = new ProductRequestPost(
                mark,
                "LOOKING FOR: Sunsilk Black Shampoo 180ml",
                "Need specific smooth & manageable formula, currently out of stock in local campus convenience stores.",
                Category.PERSONAL_CARE,
                "Cogon Market / Lapasan",
                300.00,
                "Sunsilk Black Shine 180ml",
                "Sunsilk",
                LocalDate.of(2026, 12, 15)
        );
        post2.addPhoto("sample_shampoo.png");
        mark.createPost(post2);
        posts.add(post2);

        // Post 3: Missing USTP ID & Lanyard
        MissingItemPost post3 = new MissingItemPost(
                johnver,
                "LOST: USTP Student ID & Flash Drive",
                "Dropped near the CITC building entrance or cafeteria around lunch break. 64GB Kingston USB attached.",
                Category.DOCUMENTS,
                "CITC Building, USTP CDO",
                500.00,
                "USTP Student ID + 64GB USB",
                "Kingston",
                LocalDate.of(2026, 12, 14)
        );
        post3.addPhoto("sample_id.png");
        johnver.createPost(post3);
        posts.add(post3);

        // Post 4: Resolved/Found Post with Released Reward
        MissingItemPost post4 = new MissingItemPost(
                mark,
                "LOST: Casio fx-991EX Scientific Calculator",
                "Left inside Engineering lecture hall row 3 after Discrete Math quiz.",
                Category.ELECTRONICS,
                "CEA Building, USTP CDO",
                800.00,
                "Casio fx-991EX ClassWiz",
                "Casio",
                LocalDate.of(2026, 12, 12)
        );
        post4.addPhoto("sample_calc.png");
        mark.createPost(post4);
        posts.add(post4);

        Reply foundCalcReply = johnver.replyTo(post4,
                "Picked it up after class and kept it safe. Ready to hand over at the library.",
                "calc_proof.jpg",
                "USTP Main Library");
        Reward releasedReward = mark.confirmReply(post4, foundCalcReply);
        if (releasedReward != null) {
            rewards.add(releasedReward);
        }

        // Post 5: Suspicious Post for Admin Moderation Demo
        ProductRequestPost spamPost = new ProductRequestPost(
                jet,
                "FREE CRYPTO DOUBLE BOUNTY CLICK LINK",
                "Send GCash first to claim instant 10,000 PHP reward outside campus!",
                Category.OTHER,
                "Unknown Location",
                9999.00,
                "Promo Scam Link",
                "N/A",
                LocalDate.of(2026, 12, 15)
        );
        spamPost.addPhoto("sample_scam.png");
        jet.createPost(spamPost);
        posts.add(spamPost);

        reports.add(johnver.fileReport(spamPost, "Suspected scam / fraudulent bounty post"));
        johnver.savePost(post1);
    }

    public Account authenticate(String email, String password) {
        for (Account acc : accounts) {
            if (acc.login(email, password)) {
                return acc;
            }
        }
        return null;
    }

    public User registerUser(String name, String email, String password, String contact) {
        for (Account acc : accounts) {
            if (acc.getEmail().equalsIgnoreCase(email.trim())) {
                return null;
            }
        }
        User newUser = new User(name.trim(), email.trim(), password, contact.trim());
        accounts.add(newUser);
        return newUser;
    }

    public void addPost(Post post) {
        post.getAuthor().createPost(post);
        posts.add(0, post);
    }

    public void addReward(Reward reward) {
        if (reward != null) {
            rewards.add(0, reward);
        }
    }

    public void addReport(Report report) {
        if (report != null) {
            reports.add(0, report);
        }
    }

    public List<Post> searchPosts(String keyword, Category category, String location,
                                  double minBounty, double maxBounty,
                                  boolean showMissing, boolean showFound, boolean showClosed) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        String loc = location == null ? "" : location.trim().toLowerCase();

        return posts.stream()
                .filter(p -> !p.isRemoved())
                .filter(p -> kw.isEmpty()
                        || p.getTitle().toLowerCase().contains(kw)
                        || p.getDescription().toLowerCase().contains(kw)
                        || p.getSummary().toLowerCase().contains(kw)
                        || p.getAuthor().getName().toLowerCase().contains(kw))
                .filter(p -> category == null || p.getCategory() == category)
                .filter(p -> loc.isEmpty() || p.getLocation().toLowerCase().contains(loc))
                .filter(p -> p.getBountyAmount() >= minBounty && p.getBountyAmount() <= maxBounty)
                .filter(p -> (showMissing && p.getStatus() == PostStatus.MISSING)
                        || (showFound && p.getStatus() == PostStatus.FOUND)
                        || (showClosed && p.getStatus() == PostStatus.CLOSED))
                .collect(Collectors.toList());
    }

    public List<Reward> getRewards() { return rewards; }
    public List<Report> getReports() { return reports; }
}

// ============================================================================
// 5. GRAPHICS ENGINE: WINDOW ICON & POST ITEM PICTURES
// ============================================================================

class MediaAssets {

    /**
     * Loads custom images/icon.png if present in the NetBeans project folder,
     * otherwise generates a crisp vector BountyFind emblem for the window title bar & taskbar.
     */
    public static Image getWindowIcon(int size) {
        File customIcon = new File("images/icon.png");
        if (!customIcon.exists()) {
            customIcon = new File("icon.png");
        }
        if (customIcon.exists()) {
            try {
                BufferedImage loaded = ImageIO.read(customIcon);
                if (loaded != null) {
                    return loaded.getScaledInstance(size, size, Image.SCALE_SMOOTH);
                }
            } catch (Exception ignored) {
            }
        }

        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // Dark slate rounded square background
        g2.setColor(new Color(30, 41, 59));
        g2.fill(new RoundRectangle2D.Double(1, 1, size - 2, size - 2, size * 0.28, size * 0.28));

        // Emerald accent ring
        g2.setStroke(new BasicStroke(Math.max(2f, size * 0.06f)));
        g2.setColor(new Color(16, 185, 129));
        g2.draw(new RoundRectangle2D.Double(2, 2, size - 4, size - 4, size * 0.26, size * 0.26));

        // Gold magnifying glass lens
        double lensR = size * 0.48;
        double lensX = size * 0.18;
        double lensY = size * 0.16;
        g2.setColor(new Color(245, 158, 11));
        g2.fill(new Ellipse2D.Double(lensX, lensY, lensR, lensR));

        g2.setColor(new Color(15, 23, 42));
        double innerOffset = size * 0.07;
        g2.fill(new Ellipse2D.Double(lensX + innerOffset, lensY + innerOffset,
                lensR - innerOffset * 2, lensR - innerOffset * 2));

        // Magnifying glass handle
        g2.setStroke(new BasicStroke(Math.max(3f, size * 0.10f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.setColor(new Color(245, 158, 11));
        g2.drawLine((int) (size * 0.58), (int) (size * 0.58), (int) (size * 0.82), (int) (size * 0.82));

        // Peso sign inside the lens
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(11, (int) (size * 0.30))));
        FontMetrics fm = g2.getFontMetrics();
        String symbol = "\u20B1";
        int tx = (int) (lensX + (lensR - fm.stringWidth(symbol)) / 2);
        int ty = (int) (lensY + (lensR + fm.getAscent() - fm.getDescent()) / 2);
        g2.drawString(symbol, tx, ty);

        g2.dispose();
        return img;
    }

    /**
     * Resolves a real image from disk or images/ directory; falls back to
     * studio-rendered item/product illustrations for the built-in sample posts.
     */
    public static ImageIcon getPostImageIcon(String photoPath, int width, int height) {
        if (photoPath == null || photoPath.trim().isEmpty()) {
            return null;
        }

        File direct = new File(photoPath);
        File inImagesDir = new File("images" + File.separator + direct.getName());
        File resolved = direct.exists() ? direct : (inImagesDir.exists() ? inImagesDir : null);

        if (resolved != null) {
            try {
                BufferedImage raw = ImageIO.read(resolved);
                if (raw != null) {
                    return new ImageIcon(scaleCover(raw, width, height));
                }
            } catch (Exception ignored) {
            }
        }

        // Built-in vector illustrations for seeded sample items
        String key = direct.getName().toLowerCase();
        BufferedImage rendered = renderSampleIllustration(key, Math.max(width, 240), Math.max(height, 240));
        return new ImageIcon(rendered.getScaledInstance(width, height, Image.SCALE_SMOOTH));
    }

    private static BufferedImage scaleCover(BufferedImage src, int targetW, int targetH) {
        BufferedImage out = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = out.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setColor(new Color(248, 250, 252));
        g2.fillRect(0, 0, targetW, targetH);

        double scale = Math.min((double) targetW / src.getWidth(), (double) targetH / src.getHeight());
        int drawW = (int) (src.getWidth() * scale);
        int drawH = (int) (src.getHeight() * scale);
        int x = (targetW - drawW) / 2;
        int y = (targetH - drawH) / 2;
        g2.drawImage(src, x, y, drawW, drawH, null);
        g2.dispose();
        return out;
    }

    private static BufferedImage renderSampleIllustration(String key, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        if (key.contains("headset")) {
            // Soft blue-gray studio backdrop
            g2.setPaint(new GradientPaint(0, 0, new Color(226, 232, 240), 0, h, new Color(203, 213, 225)));
            g2.fillRect(0, 0, w, h);

            // Headband arc
            g2.setColor(new Color(30, 41, 59));
            g2.setStroke(new BasicStroke(w * 0.065f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawArc((int) (w * 0.22), (int) (h * 0.14), (int) (w * 0.56), (int) (h * 0.56), 0, 180);

            // Gold accent trim
            g2.setColor(new Color(217, 119, 6));
            g2.setStroke(new BasicStroke(w * 0.015f));
            g2.drawLine((int) (w * 0.24), (int) (h * 0.44), (int) (w * 0.24), (int) (h * 0.50));
            g2.drawLine((int) (w * 0.76), (int) (h * 0.44), (int) (w * 0.76), (int) (h * 0.50));

            // Ear cups
            g2.setColor(new Color(15, 23, 42));
            g2.fill(new RoundRectangle2D.Double(w * 0.16, h * 0.46, w * 0.17, h * 0.30, 22, 22));
            g2.fill(new RoundRectangle2D.Double(w * 0.67, h * 0.46, w * 0.17, h * 0.30, 22, 22));

            // Cushions
            g2.setColor(new Color(51, 65, 85));
            g2.fill(new RoundRectangle2D.Double(w * 0.28, h * 0.48, w * 0.08, h * 0.26, 12, 12));
            g2.fill(new RoundRectangle2D.Double(w * 0.64, h * 0.48, w * 0.08, h * 0.26, 12, 12));

            drawCaption(g2, w, h, "SONY WH-1000XM4");
        } else if (key.contains("shampoo")) {
            g2.setPaint(new GradientPaint(0, 0, new Color(254, 243, 199), 0, h, new Color(253, 230, 138)));
            g2.fillRect(0, 0, w, h);

            // Bottle cap
            g2.setColor(new Color(217, 119, 6));
            g2.fill(new RoundRectangle2D.Double(w * 0.41, h * 0.11, w * 0.18, h * 0.09, 8, 8));

            // Glossy black shampoo bottle
            g2.setColor(new Color(24, 24, 27));
            g2.fill(new RoundRectangle2D.Double(w * 0.33, h * 0.19, w * 0.34, h * 0.60, 28, 28));

            // Pink/Gold label
            g2.setColor(new Color(236, 72, 153));
            g2.fill(new RoundRectangle2D.Double(w * 0.36, h * 0.34, w * 0.28, h * 0.26, 10, 10));
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(10, w / 16)));
            g2.drawString("SUNSILK", (int) (w * 0.38), (int) (h * 0.48));

            drawCaption(g2, w, h, "SUNSILK 180ML");
        } else if (key.contains("id")) {
            g2.setPaint(new GradientPaint(0, 0, new Color(219, 234, 254), 0, h, new Color(191, 219, 254)));
            g2.fillRect(0, 0, w, h);

            // Lanyard strap
            g2.setColor(new Color(30, 58, 138));
            g2.setStroke(new BasicStroke(w * 0.04f));
            g2.drawLine((int) (w * 0.34), (int) (h * 0.05), (int) (w * 0.48), (int) (h * 0.25));
            g2.drawLine((int) (w * 0.66), (int) (h * 0.05), (int) (w * 0.52), (int) (h * 0.25));

            // ID Card
            g2.setColor(Color.WHITE);
            g2.fill(new RoundRectangle2D.Double(w * 0.24, h * 0.24, w * 0.42, h * 0.54, 14, 14));
            g2.setColor(new Color(245, 158, 11));
            g2.fillRect((int) (w * 0.24), (int) (h * 0.24), (int) (w * 0.42), (int) (h * 0.10));

            // Photo placeholder & lines on ID
            g2.setColor(new Color(37, 99, 235));
            g2.fillRect((int) (w * 0.29), (int) (h * 0.38), (int) (w * 0.13), (int) (h * 0.16));
            g2.setColor(new Color(100, 116, 139));
            g2.fillRect((int) (w * 0.45), (int) (h * 0.40), (int) (w * 0.16), (int) (h * 0.03));
            g2.fillRect((int) (w * 0.45), (int) (h * 0.47), (int) (w * 0.14), (int) (h * 0.03));

            // Kingston Flash Drive beside ID
            g2.setColor(new Color(148, 163, 184));
            g2.fillRect((int) (w * 0.72), (int) (h * 0.36), (int) (w * 0.08), (int) (h * 0.08));
            g2.setColor(new Color(220, 38, 38));
            g2.fill(new RoundRectangle2D.Double(w * 0.70, h * 0.43, w * 0.12, h * 0.28, 8, 8));

            drawCaption(g2, w, h, "USTP ID + 64GB USB");
        } else if (key.contains("calc")) {
            g2.setPaint(new GradientPaint(0, 0, new Color(209, 250, 229), 0, h, new Color(167, 243, 208)));
            g2.fillRect(0, 0, w, h);

            // Calculator Body
            g2.setColor(new Color(30, 41, 59));
            g2.fill(new RoundRectangle2D.Double(w * 0.28, h * 0.12, w * 0.44, h * 0.68, 16, 16));

            // LCD Screen
            g2.setColor(new Color(187, 247, 208));
            g2.fillRect((int) (w * 0.33), (int) (h * 0.18), (int) (w * 0.34), (int) (h * 0.14));

            // Keypad buttons
            g2.setColor(new Color(148, 163, 184));
            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < 4; c++) {
                    g2.fillRoundRect(
                            (int) (w * (0.33 + c * 0.09)),
                            (int) (h * (0.37 + r * 0.09)),
                            (int) (w * 0.065),
                            (int) (h * 0.06),
                            4, 4
                    );
                }
            }
            drawCaption(g2, w, h, "CASIO FX-991EX");
        } else if (key.contains("scam")) {
            g2.setPaint(new GradientPaint(0, 0, new Color(255, 237, 213), 0, h, new Color(253, 215, 170)));
            g2.fillRect(0, 0, w, h);

            // Phone body and screen
            g2.setColor(new Color(30, 41, 59));
            g2.fill(new RoundRectangle2D.Double(w * 0.28, h * 0.07, w * 0.44, h * 0.72, 24, 24));
            g2.setColor(Color.WHITE);
            g2.fill(new RoundRectangle2D.Double(w * 0.31, h * 0.12, w * 0.38, h * 0.62, 10, 10));

            // Fake "double bounty" coin
            g2.setColor(new Color(245, 158, 11));
            g2.fill(new Ellipse2D.Double(w * 0.41, h * 0.17, w * 0.18, h * 0.18));
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(10, w / 12)));
            g2.drawString("x2", (int) (w * 0.455), (int) (h * 0.29));

            // Suspicious link button
            g2.setColor(new Color(37, 99, 235));
            g2.fill(new RoundRectangle2D.Double(w * 0.35, h * 0.44, w * 0.30, h * 0.09, 8, 8));
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(9, w / 22)));
            g2.drawString("CLICK LINK", (int) (w * 0.38), (int) (h * 0.50));

            // Red warning triangle
            g2.setColor(new Color(220, 38, 38));
            g2.fillPolygon(
                    new int[]{(int) (w * 0.72), (int) (w * 0.90), (int) (w * 0.54)},
                    new int[]{(int) (h * 0.49), (int) (h * 0.78), (int) (h * 0.78)},
                    3);
            g2.setColor(Color.WHITE);
            g2.fill(new RoundRectangle2D.Double(w * 0.705, h * 0.58, w * 0.03, h * 0.11, 6, 6));
            g2.fill(new Ellipse2D.Double(w * 0.70, h * 0.71, w * 0.04, h * 0.04));

            drawCaption(g2, w, h, "PROMO SCAM LINK");
        } else {
            g2.setColor(new Color(226, 232, 240));
            g2.fillRect(0, 0, w, h);
            drawCaption(g2, w, h, "PROOF PHOTO");
        }

        g2.dispose();
        return img;
    }

    private static void drawCaption(Graphics2D g2, int w, int h, String label) {
        g2.setColor(new Color(15, 23, 42, 215));
        g2.fillRect(0, (int) (h * 0.84), w, (int) (h * 0.16));
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(10, w / 15)));
        FontMetrics fm = g2.getFontMetrics();
        int tx = (w - fm.stringWidth(label)) / 2;
        int ty = (int) (h * 0.84) + ((int) (h * 0.16) + fm.getAscent() - fm.getDescent()) / 2;
        g2.drawString(label, tx, ty);
    }
}

// ============================================================================
// 6. CUSTOM ANTI-ALIASED BUTTON & UI THEME SYSTEM
// ============================================================================

class StyledButton extends JButton {
    private Color baseBg;
    private Color hoverBg;
    private Color pressBg;
    private Color borderCol;
    private boolean hovered = false;
    private boolean pressed = false;
    private final int radius = 8;

    public StyledButton(String text, Color bg, Color fg, Color borderCol, Font font, Insets padding) {
        super(text);
        this.baseBg = bg;
        this.hoverBg = computeHoverColor(bg);
        this.pressBg = computePressColor(bg);
        this.borderCol = borderCol;

        setFont(font);
        setForeground(fg);
        setMargin(new Insets(0, 0, 0, 0));
        setBorder(new EmptyBorder(padding));
        setFocusPainted(false);
        setBorderPainted(false);
        setContentAreaFilled(false);
        setOpaque(false);
        setCursor(new Cursor(Cursor.HAND_CURSOR));

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (isEnabled()) {
                    hovered = true;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hovered = false;
                pressed = false;
                repaint();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (isEnabled()) {
                    pressed = true;
                    repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                pressed = false;
                repaint();
            }
        });
    }

    public void setButtonColors(Color bg, Color fg, Color borderCol) {
        this.baseBg = bg;
        this.hoverBg = computeHoverColor(bg);
        this.pressBg = computePressColor(bg);
        this.borderCol = borderCol;
        setForeground(fg);
        repaint();
    }

    private Color computeHoverColor(Color c) {
        int brightness = (c.getRed() + c.getGreen() + c.getBlue()) / 3;
        if (brightness > 230) {
            return new Color(241, 245, 249);
        }
        return new Color(
                Math.min(255, (int) (c.getRed() * 1.12)),
                Math.min(255, (int) (c.getGreen() * 1.12)),
                Math.min(255, (int) (c.getBlue() * 1.12))
        );
    }

    private Color computePressColor(Color c) {
        return new Color(
                Math.max(0, (int) (c.getRed() * 0.88)),
                Math.max(0, (int) (c.getGreen() * 0.88)),
                Math.max(0, (int) (c.getBlue() * 0.88))
        );
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        Color fill = baseBg;
        if (!isEnabled()) {
            fill = new Color(203, 213, 225);
        } else if (pressed) {
            fill = pressBg;
        } else if (hovered) {
            fill = hoverBg;
        }

        g2.setColor(fill);
        g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);

        if (borderCol != null) {
            g2.setColor(hovered && isEnabled() ? borderCol.darker() : borderCol);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
        }

        g2.dispose();
        super.paintComponent(g);
    }
}

class UITheme {
    public static final Color HEADER_BG = new Color(30, 41, 59);
    public static final Color SIDEBAR_BG = new Color(248, 250, 252);
    public static final Color CANVAS_BG = new Color(241, 245, 249);
    public static final Color CARD_BG = Color.WHITE;
    public static final Color BORDER_COLOR = new Color(203, 213, 225);

    public static final Color TEXT_PRIMARY = new Color(15, 23, 42);
    public static final Color TEXT_SECONDARY = new Color(51, 65, 85);
    public static final Color TEXT_MUTED = new Color(100, 116, 139);

    public static final Color PRIMARY_BLUE = new Color(37, 99, 235);
    public static final Color ACCENT_GREEN = new Color(22, 163, 74);
    public static final Color BADGE_MISSING = new Color(239, 68, 68);
    public static final Color BADGE_REQUEST = new Color(217, 119, 6);
    public static final Color BADGE_FOUND = new Color(16, 185, 129);
    public static final Color BADGE_CLOSED = new Color(100, 116, 139);
    public static final Color DANGER_RED = new Color(220, 38, 38);
    public static final Color NAV_ACTIVE_BG = new Color(219, 234, 254);

    public static final Font FONT_BRAND = new Font("Segoe UI", Font.BOLD, 20);
    public static final Font FONT_H1 = new Font("Segoe UI", Font.BOLD, 18);
    public static final Font FONT_H2 = new Font("Segoe UI", Font.BOLD, 15);
    public static final Font FONT_BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_SMALL_BOLD = new Font("Segoe UI", Font.BOLD, 12);
    public static final Font FONT_BADGE = new Font("Segoe UI", Font.BOLD, 11);

    public static StyledButton createButton(String text, Color bg, Color fg) {
        return new StyledButton(
                text,
                bg,
                fg,
                bg.darker(),
                FONT_BOLD,
                new Insets(7, 14, 7, 14)
        );
    }

    public static StyledButton createCompactButton(String text, Color bg, Color fg) {
        return new StyledButton(
                text,
                bg,
                fg,
                bg.darker(),
                FONT_SMALL_BOLD,
                new Insets(6, 10, 6, 10)
        );
    }

    public static StyledButton createOutlineButton(String text, Color fg) {
        return new StyledButton(
                text,
                Color.WHITE,
                fg,
                BORDER_COLOR,
                FONT_SMALL_BOLD,
                new Insets(6, 12, 6, 12)
        );
    }

    public static JLabel createBadge(String text, Color bg) {
        JLabel badge = new JLabel(text);
        badge.setFont(FONT_BADGE);
        badge.setForeground(Color.WHITE);
        badge.setBackground(bg);
        badge.setOpaque(true);
        badge.setBorder(new EmptyBorder(3, 8, 3, 8));
        return badge;
    }

    public static Border createCardBorder() {
        return new CompoundBorder(
                new LineBorder(BORDER_COLOR, 1, true),
                new EmptyBorder(14, 16, 14, 16)
        );
    }
}

// ============================================================================
// 7. GUI DIALOGS & FEED COMPONENTS
// ============================================================================

class LoginDialog extends JDialog {
    private final BountyFindService service;
    private Account authenticatedAccount;

    public LoginDialog(Frame parent) {
        super(parent, "BountyFind — Sign In", true);
        this.service = BountyFindService.getInstance();
        setIconImage(MediaAssets.getWindowIcon(64));
        initComponents();
    }

    private void initComponents() {
        setSize(500, 515);
        setLocationRelativeTo(getParent());
        setResizable(false);
        setLayout(new BorderLayout());

        JPanel banner = new JPanel(new BorderLayout(0, 4));
        banner.setBackground(UITheme.HEADER_BG);
        banner.setBorder(new EmptyBorder(18, 22, 18, 22));

        JLabel title = new JLabel("BountyFind", new ImageIcon(MediaAssets.getWindowIcon(30)), SwingConstants.LEFT);
        title.setIconTextGap(10);
        title.setFont(new Font("Segoe UI", Font.BOLD, 24));
        title.setForeground(Color.WHITE);

        JLabel subtitle = new JLabel("Social Feed-Based Lost Item & Product Finder (BSIT-2R2)");
        subtitle.setFont(UITheme.FONT_SMALL);
        subtitle.setForeground(new Color(203, 213, 225));

        banner.add(title, BorderLayout.NORTH);
        banner.add(subtitle, BorderLayout.SOUTH);
        add(banner, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(UITheme.FONT_BOLD);
        tabs.addTab("Sign In", buildLoginPanel());
        tabs.addTab("Register Account", buildRegisterPanel());

        add(tabs, BorderLayout.CENTER);
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(new EmptyBorder(16, 24, 16, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(5, 0, 5, 0);
        gbc.gridx = 0;

        JTextField emailField = new JTextField("johnver@ustp.edu.ph");
        emailField.setFont(UITheme.FONT_BODY);
        JPasswordField passField = new JPasswordField("1234");
        passField.setFont(UITheme.FONT_BODY);

        gbc.gridy = 0; panel.add(new JLabel("Email Address:"), gbc);
        gbc.gridy = 1; panel.add(emailField, gbc);
        gbc.gridy = 2; panel.add(new JLabel("Password:"), gbc);
        gbc.gridy = 3; panel.add(passField, gbc);

        StyledButton loginBtn = UITheme.createButton("Log In to BountyFind", UITheme.PRIMARY_BLUE, Color.WHITE);
        loginBtn.addActionListener(e -> {
            String email = emailField.getText();
            String pwd = new String(passField.getPassword());
            Account acc = service.authenticate(email, pwd);
            if (acc != null) {
                authenticatedAccount = acc;
                dispose();
            } else {
                JOptionPane.showMessageDialog(this,
                        "Invalid email or password.",
                        "Authentication Failed",
                        JOptionPane.ERROR_MESSAGE);
            }
        });

        gbc.gridy = 4;
        gbc.insets = new Insets(12, 0, 10, 0);
        panel.add(loginBtn, gbc);

        JPanel demoBox = new JPanel(new GridLayout(3, 1, 6, 8));
        demoBox.setBackground(UITheme.SIDEBAR_BG);
        demoBox.setBorder(new CompoundBorder(
                BorderFactory.createTitledBorder("Quick Demo Accounts (Oral Defense)"),
                new EmptyBorder(6, 8, 8, 8)
        ));

        StyledButton demoJohnver = UITheme.createOutlineButton(
                "User Demo: Johnver Ordeniza (Poster / Finder)",
                UITheme.TEXT_PRIMARY
        );
        demoJohnver.setHorizontalAlignment(SwingConstants.LEFT);
        demoJohnver.addActionListener(e -> {
            authenticatedAccount = service.authenticate("johnver@ustp.edu.ph", "1234");
            dispose();
        });

        StyledButton demoNicole = UITheme.createOutlineButton(
                "User Demo: Nicole Duyan (Review Pending Claim)",
                UITheme.TEXT_PRIMARY
        );
        demoNicole.setHorizontalAlignment(SwingConstants.LEFT);
        demoNicole.addActionListener(e -> {
            authenticatedAccount = service.authenticate("nicole@ustp.edu.ph", "1234");
            dispose();
        });

        StyledButton demoAdmin = UITheme.createOutlineButton(
                "Admin Demo: Mrs. Jocelyn Garrido (Staff 2026-004)",
                UITheme.DANGER_RED
        );
        demoAdmin.setHorizontalAlignment(SwingConstants.LEFT);
        demoAdmin.addActionListener(e -> {
            authenticatedAccount = service.authenticate("admin@ustp.edu.ph", "admin123");
            dispose();
        });

        demoBox.add(demoJohnver);
        demoBox.add(demoNicole);
        demoBox.add(demoAdmin);

        gbc.gridy = 5;
        gbc.insets = new Insets(6, 0, 0, 0);
        panel.add(demoBox, gbc);

        return panel;
    }

    private JPanel buildRegisterPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(new EmptyBorder(16, 24, 16, 24));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(5, 0, 5, 0);
        gbc.gridx = 0;

        JTextField nameField = new JTextField();
        JTextField emailField = new JTextField();
        JTextField contactField = new JTextField();
        JPasswordField passField = new JPasswordField();

        gbc.gridy = 0; panel.add(new JLabel("Full Name:"), gbc);
        gbc.gridy = 1; panel.add(nameField, gbc);
        gbc.gridy = 2; panel.add(new JLabel("Email Address:"), gbc);
        gbc.gridy = 3; panel.add(emailField, gbc);
        gbc.gridy = 4; panel.add(new JLabel("Contact Number:"), gbc);
        gbc.gridy = 5; panel.add(contactField, gbc);
        gbc.gridy = 6; panel.add(new JLabel("Password (min 4 chars):"), gbc);
        gbc.gridy = 7; panel.add(passField, gbc);

        StyledButton regBtn = UITheme.createButton("Create User Account", UITheme.ACCENT_GREEN, Color.WHITE);
        regBtn.addActionListener(e -> {
            String name = nameField.getText().trim();
            String email = emailField.getText().trim();
            String contact = contactField.getText().trim();
            String pwd = new String(passField.getPassword());

            if (name.isEmpty() || email.isEmpty() || pwd.length() < 4) {
                JOptionPane.showMessageDialog(this,
                        "Please enter your name, valid email, and a password of at least 4 characters.",
                        "Validation Error",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            User created = service.registerUser(name, email, pwd, contact);
            if (created == null) {
                JOptionPane.showMessageDialog(this,
                        "That email is already registered.",
                        "Registration Error",
                        JOptionPane.ERROR_MESSAGE);
            } else {
                authenticatedAccount = created;
                dispose();
            }
        });

        gbc.gridy = 8;
        gbc.insets = new Insets(12, 0, 0, 0);
        panel.add(regBtn, gbc);

        return panel;
    }

    public Account getAuthenticatedAccount() {
        return authenticatedAccount;
    }
}

class PostCardPanel extends JPanel {

    public interface PostActionListener {
        void onOpenDetails(Post post);
        void onToggleSave(Post post);
        void onReportPost(Post post);
        void onClosePost(Post post);
    }

    public PostCardPanel(Post post, Account currentAccount, PostActionListener listener) {
        setLayout(new BorderLayout(16, 10));
        setBackground(UITheme.CARD_BG);
        setBorder(UITheme.createCardBorder());

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(UITheme.CARD_BG);

        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.setBackground(UITheme.CARD_BG);
        topRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel titleLabel = new JLabel(post.getTitle());
        titleLabel.setFont(UITheme.FONT_H2);
        titleLabel.setForeground(UITheme.TEXT_PRIMARY);
        topRow.add(titleLabel, BorderLayout.CENTER);

        JPanel badgePanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        badgePanel.setBackground(UITheme.CARD_BG);

        Color typeColor = (post instanceof MissingItemPost) ? UITheme.BADGE_MISSING : UITheme.BADGE_REQUEST;
        badgePanel.add(UITheme.createBadge(post.getPostType(), typeColor));

        Color statusColor;
        switch (post.getStatus()) {
            case FOUND:
                statusColor = UITheme.BADGE_FOUND;
                break;
            case CLOSED:
                statusColor = UITheme.BADGE_CLOSED;
                break;
            default:
                statusColor = UITheme.PRIMARY_BLUE;
                break;
        }
        badgePanel.add(UITheme.createBadge(post.getStatus().name(), statusColor));
        topRow.add(badgePanel, BorderLayout.EAST);

        content.add(topRow);
        content.add(Box.createVerticalStrut(4));

        JLabel authorLabel = new JLabel("Posted by " + post.getAuthor().getName()
                + "  •  Category: " + post.getCategory().name());
        authorLabel.setFont(UITheme.FONT_SMALL);
        authorLabel.setForeground(UITheme.TEXT_MUTED);
        authorLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(authorLabel);
        content.add(Box.createVerticalStrut(8));

        JPanel metaGrid = new JPanel(new GridLayout(2, 2, 12, 4));
        metaGrid.setBackground(UITheme.SIDEBAR_BG);
        metaGrid.setBorder(new EmptyBorder(8, 12, 8, 12));
        metaGrid.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel bountyLbl = new JLabel(String.format("Bounty Reward: \u20B1%.2f", post.getBountyAmount()));
        bountyLbl.setFont(UITheme.FONT_BOLD);
        bountyLbl.setForeground(UITheme.ACCENT_GREEN);

        JLabel locLbl = new JLabel("Location: " + post.getLocation());
        locLbl.setFont(UITheme.FONT_SMALL);
        locLbl.setForeground(UITheme.TEXT_SECONDARY);

        JLabel summaryLbl = new JLabel(post.getSummary());
        summaryLbl.setFont(UITheme.FONT_SMALL);
        summaryLbl.setForeground(UITheme.TEXT_SECONDARY);

        long activeReplies = post.getReplies().stream().filter(r -> !r.isRemoved()).count();
        JLabel replyCountLbl = new JLabel("Replies / Claims: " + activeReplies);
        replyCountLbl.setFont(UITheme.FONT_BOLD);
        replyCountLbl.setForeground(UITheme.PRIMARY_BLUE);

        metaGrid.add(bountyLbl);
        metaGrid.add(locLbl);
        metaGrid.add(summaryLbl);
        metaGrid.add(replyCountLbl);

        content.add(metaGrid);
        content.add(Box.createVerticalStrut(8));

        JLabel descLbl = new JLabel("<html><body style='width:500px;'>" + post.getDescription() + "</body></html>");
        descLbl.setFont(UITheme.FONT_BODY);
        descLbl.setForeground(UITheme.TEXT_PRIMARY);
        descLbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(descLbl);
        content.add(Box.createVerticalStrut(12));

        // Action Bar
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setBackground(UITheme.CARD_BG);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);

        boolean isUser = currentAccount instanceof User;
        User currentUser = isUser ? (User) currentAccount : null;
        boolean isOwner = isUser && post.isOwnedBy(currentUser);

        String primaryBtnText;
        Color primaryBtnBg = UITheme.PRIMARY_BLUE;
        if (!isUser) {
            primaryBtnText = "Inspect Replies (" + activeReplies + ")";
        } else if (isOwner) {
            if (post.getStatus() == PostStatus.MISSING) {
                primaryBtnText = "Review Claims & Release Bounty (" + activeReplies + ")";
                primaryBtnBg = UITheme.ACCENT_GREEN;
            } else {
                primaryBtnText = "View Confirmed Claim (" + activeReplies + ")";
            }
        } else {
            primaryBtnText = (post instanceof MissingItemPost)
                    ? "Reply & Claim Bounty"
                    : "Reply with Product Info";
        }

        StyledButton replyBtn = UITheme.createButton(primaryBtnText, primaryBtnBg, Color.WHITE);
        replyBtn.addActionListener(e -> listener.onOpenDetails(post));
        actions.add(replyBtn);

        if (isUser) {
            boolean saved = currentUser.isPostSaved(post);
            StyledButton saveBtn = UITheme.createOutlineButton(
                    saved ? "Saved" : "Save Post",
                    saved ? UITheme.BADGE_REQUEST : UITheme.TEXT_SECONDARY
            );
            saveBtn.addActionListener(e -> listener.onToggleSave(post));
            actions.add(saveBtn);

            if (isOwner && post.getStatus() == PostStatus.MISSING) {
                StyledButton closeBtn = UITheme.createOutlineButton("Close Post", UITheme.TEXT_MUTED);
                closeBtn.addActionListener(e -> listener.onClosePost(post));
                actions.add(closeBtn);
            }

            if (!isOwner) {
                StyledButton reportBtn = UITheme.createOutlineButton("Report Post", UITheme.DANGER_RED);
                reportBtn.addActionListener(e -> listener.onReportPost(post));
                actions.add(reportBtn);
            }
        }

        content.add(actions);
        add(content, BorderLayout.CENTER);
        add(buildThumbnailPanel(post), BorderLayout.EAST);

        Dimension pref = getPreferredSize();
        setMaximumSize(new Dimension(Integer.MAX_VALUE, pref.height + 8));
    }

    private JComponent buildThumbnailPanel(Post post) {
        JLabel thumb = new JLabel("", SwingConstants.CENTER);
        thumb.setPreferredSize(new Dimension(125, 125));
        thumb.setOpaque(true);
        thumb.setBackground(UITheme.SIDEBAR_BG);
        thumb.setBorder(BorderFactory.createLineBorder(UITheme.BORDER_COLOR, 1, true));
        thumb.setFont(UITheme.FONT_SMALL);
        thumb.setForeground(UITheme.TEXT_MUTED);

        if (!post.getPhotos().isEmpty()) {
            String path = post.getPhotos().get(0);
            ImageIcon scaledIcon = MediaAssets.getPostImageIcon(path, 123, 123);
            if (scaledIcon != null) {
                thumb.setIcon(scaledIcon);
                thumb.setToolTipText("Click to enlarge photo");
                thumb.setCursor(new Cursor(Cursor.HAND_CURSOR));
                thumb.addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseClicked(MouseEvent e) {
                        ImageIcon large = MediaAssets.getPostImageIcon(path, 380, 380);
                        JOptionPane.showMessageDialog(
                                PostCardPanel.this,
                                new JLabel(large),
                                post.getTitle(),
                                JOptionPane.PLAIN_MESSAGE
                        );
                    }
                });
            }
        } else {
            thumb.setText("<html><center>No Photo<br>Attached</center></html>");
        }

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(UITheme.CARD_BG);
        wrapper.add(thumb, BorderLayout.NORTH);
        return wrapper;
    }
}

class CreatePostDialog extends JDialog {
    private final User author;
    private final BountyFindService service;
    private boolean postCreated = false;
    private String selectedPhotoPath = "";

    public CreatePostDialog(Frame parent, User author) {
        super(parent, "Create New Post — BountyFind", true);
        this.author = author;
        this.service = BountyFindService.getInstance();
        setIconImage(MediaAssets.getWindowIcon(64));
        initComponents();
    }

    private void initComponents() {
        setSize(530, 585);
        setLocationRelativeTo(getParent());
        setLayout(new BorderLayout());

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Color.WHITE);
        form.setBorder(new EmptyBorder(18, 22, 18, 22));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 6, 5, 6);

        JRadioButton missingRadio = new JRadioButton("Missing Item", true);
        JRadioButton requestRadio = new JRadioButton("Product Request");
        missingRadio.setBackground(Color.WHITE);
        requestRadio.setBackground(Color.WHITE);
        missingRadio.setFont(UITheme.FONT_BOLD);
        requestRadio.setFont(UITheme.FONT_BOLD);

        ButtonGroup typeGroup = new ButtonGroup();
        typeGroup.add(missingRadio);
        typeGroup.add(requestRadio);

        JPanel typePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        typePanel.setBackground(Color.WHITE);
        typePanel.add(missingRadio);
        typePanel.add(requestRadio);

        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        form.add(typePanel, gbc);

        JLabel nameLbl = new JLabel("Item Name:*");
        JLabel dateLbl = new JLabel("Date Lost (YYYY-MM-DD):*");

        missingRadio.addActionListener(e -> {
            nameLbl.setText("Item Name:*");
            dateLbl.setText("Date Lost (YYYY-MM-DD):*");
        });
        requestRadio.addActionListener(e -> {
            nameLbl.setText("Product Name:*");
            dateLbl.setText("Date Last Seen (YYYY-MM-DD):*");
        });

        JTextField titleField = new JTextField();
        JTextField itemOrProductField = new JTextField();
        JTextField brandField = new JTextField();
        JComboBox<Category> categoryCombo = new JComboBox<>(Category.values());
        JTextField locationField = new JTextField("Rm 09-308, USTP CDO");
        JTextField bountyField = new JTextField("500");
        JTextField dateField = new JTextField(LocalDate.now().toString());
        JTextArea descArea = new JTextArea(3, 20);
        descArea.setLineWrap(true);
        descArea.setWrapStyleWord(true);
        JScrollPane descScroll = new JScrollPane(descArea);

        gbc.gridwidth = 2;
        gbc.gridy = 1; form.add(new JLabel("Post Headline / Title:*"), gbc);
        gbc.gridy = 2; form.add(titleField, gbc);

        gbc.gridwidth = 1;
        gbc.gridx = 0; gbc.gridy = 3; form.add(nameLbl, gbc);
        gbc.gridx = 1; gbc.gridy = 3; form.add(new JLabel("Brand:"), gbc);
        gbc.gridx = 0; gbc.gridy = 4; form.add(itemOrProductField, gbc);
        gbc.gridx = 1; gbc.gridy = 4; form.add(brandField, gbc);

        gbc.gridx = 0; gbc.gridy = 5; form.add(new JLabel("Category:*"), gbc);
        gbc.gridx = 1; gbc.gridy = 5; form.add(new JLabel("Location:*"), gbc);
        gbc.gridx = 0; gbc.gridy = 6; form.add(categoryCombo, gbc);
        gbc.gridx = 1; gbc.gridy = 6; form.add(locationField, gbc);

        gbc.gridx = 0; gbc.gridy = 7; form.add(new JLabel("Bounty Amount (\u20B1):*"), gbc);
        gbc.gridx = 1; gbc.gridy = 7; form.add(dateLbl, gbc);
        gbc.gridx = 0; gbc.gridy = 8; form.add(bountyField, gbc);
        gbc.gridx = 1; gbc.gridy = 8; form.add(dateField, gbc);

        gbc.gridwidth = 2;
        gbc.gridx = 0; gbc.gridy = 9; form.add(new JLabel("Description & Identifying Details:*"), gbc);
        gbc.gridy = 10; form.add(descScroll, gbc);

        JLabel photoStatusLbl = new JLabel("No photo selected");
        photoStatusLbl.setFont(UITheme.FONT_SMALL);
        photoStatusLbl.setForeground(UITheme.TEXT_MUTED);

        StyledButton attachBtn = UITheme.createOutlineButton("Attach Photo...", UITheme.PRIMARY_BLUE);
        attachBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("Image Files (JPG, PNG, GIF)", "jpg", "jpeg", "png", "gif"));
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                File selected = chooser.getSelectedFile();
                selectedPhotoPath = selected.getAbsolutePath();
                photoStatusLbl.setText(selected.getName());
            }
        });

        JPanel photoRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        photoRow.setBackground(Color.WHITE);
        photoRow.add(attachBtn);
        photoRow.add(photoStatusLbl);

        gbc.gridy = 11; form.add(photoRow, gbc);

        add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 12));
        footer.setBackground(UITheme.SIDEBAR_BG);

        StyledButton cancelBtn = UITheme.createOutlineButton("Cancel", UITheme.TEXT_SECONDARY);
        cancelBtn.addActionListener(e -> dispose());

        StyledButton publishBtn = UITheme.createButton("Publish Post", UITheme.PRIMARY_BLUE, Color.WHITE);
        publishBtn.addActionListener(e -> {
            try {
                String title = titleField.getText().trim();
                String itemProd = itemOrProductField.getText().trim();
                String brand = brandField.getText().trim();
                String loc = locationField.getText().trim();
                String desc = descArea.getText().trim();
                double bounty = Double.parseDouble(bountyField.getText().trim());
                LocalDate parsedDate = LocalDate.parse(dateField.getText().trim());
                Category cat = (Category) categoryCombo.getSelectedItem();

                if (title.isEmpty() || itemProd.isEmpty() || loc.isEmpty() || desc.isEmpty() || bounty < 0) {
                    JOptionPane.showMessageDialog(this, "Please fill out all required (*) fields.");
                    return;
                }

                Post newPost;
                if (missingRadio.isSelected()) {
                    newPost = new MissingItemPost(author, title, desc, cat, loc, bounty, itemProd, brand, parsedDate);
                } else {
                    newPost = new ProductRequestPost(author, title, desc, cat, loc, bounty, itemProd, brand, parsedDate);
                }

                if (!selectedPhotoPath.isEmpty()) {
                    newPost.addPhoto(selectedPhotoPath);
                }

                service.addPost(newPost);
                postCreated = true;
                dispose();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Please enter a valid numeric bounty amount.");
            } catch (DateTimeParseException ex) {
                JOptionPane.showMessageDialog(this, "Please enter a valid date in YYYY-MM-DD format.");
            }
        });

        footer.add(publishBtn);
        footer.add(cancelBtn);
        add(footer, BorderLayout.SOUTH);
    }

    public boolean isPostCreated() {
        return postCreated;
    }
}

class PostDetailsDialog extends JDialog {
    private final Post post;
    private final Account currentAccount;
    private final BountyFindService service;
    private boolean stateChanged = false;
    private String replyPhotoPath = "";

    private JPanel repliesContainer;

    public PostDetailsDialog(Frame parent, Post post, Account currentAccount) {
        super(parent, "Post #" + post.getPostId() + ": View Claims & Release Bounty", true);
        this.post = post;
        this.currentAccount = currentAccount;
        this.service = BountyFindService.getInstance();
        setIconImage(MediaAssets.getWindowIcon(64));
        initComponents();
    }

    private void initComponents() {
        setSize(640, 630);
        setLocationRelativeTo(getParent());
        setLayout(new BorderLayout(10, 10));

        JPanel header = new JPanel(new BorderLayout(8, 4));
        header.setBackground(UITheme.SIDEBAR_BG);
        header.setBorder(new EmptyBorder(14, 18, 14, 18));

        JLabel title = new JLabel(String.format("%s (Bounty: \u20B1%.2f)",
                post.getTitle(), post.getBountyAmount()));
        title.setFont(UITheme.FONT_H1);
        title.setForeground(UITheme.TEXT_PRIMARY);

        JLabel sub = new JLabel("Posted by " + post.getAuthor().getName()
                + " | Status: " + post.getStatus() + " | " + post.getSummary());
        sub.setFont(UITheme.FONT_SMALL);
        sub.setForeground(UITheme.TEXT_SECONDARY);

        header.add(title, BorderLayout.NORTH);
        header.add(sub, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        repliesContainer = new JPanel();
        repliesContainer.setLayout(new BoxLayout(repliesContainer, BoxLayout.Y_AXIS));
        repliesContainer.setBackground(Color.WHITE);
        repliesContainer.setBorder(new EmptyBorder(12, 16, 12, 16));
        refreshRepliesList();

        JScrollPane scrollPane = new JScrollPane(repliesContainer);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        if ((currentAccount instanceof User)
                && !post.isOwnedBy((User) currentAccount)
                && post.getStatus() == PostStatus.MISSING) {
            add(buildReplyComposer((User) currentAccount), BorderLayout.SOUTH);
        } else {
            JPanel closeBar = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            closeBar.setBackground(UITheme.SIDEBAR_BG);
            StyledButton closeBtn = UITheme.createOutlineButton("Close Window", UITheme.TEXT_PRIMARY);
            closeBtn.addActionListener(e -> dispose());
            closeBar.add(closeBtn);
            add(closeBar, BorderLayout.SOUTH);
        }
    }

    private void refreshRepliesList() {
        repliesContainer.removeAll();
        boolean hasVisibleReply = false;

        boolean isPostOwner = (currentAccount instanceof User) && post.isOwnedBy((User) currentAccount);

        for (Reply reply : post.getReplies()) {
            if (reply.isRemoved()) {
                continue;
            }
            hasVisibleReply = true;

            JPanel card = new JPanel(new BorderLayout(8, 6));
            card.setBackground(reply.isConfirmed() ? new Color(236, 253, 245) : UITheme.SIDEBAR_BG);
            card.setBorder(UITheme.createCardBorder());

            JLabel finderLbl = new JLabel(reply.getFinder().getName()
                    + "  •  Location: " + reply.getFoundLocation()
                    + (reply.isConfirmed() ? "   [CONFIRMED & BOUNTY RELEASED]" : ""));
            finderLbl.setFont(UITheme.FONT_BOLD);
            finderLbl.setForeground(reply.isConfirmed() ? UITheme.ACCENT_GREEN : UITheme.TEXT_PRIMARY);

            JLabel msgLbl = new JLabel("<html><body style='width:510px;'>" + reply.getMessage() + "</body></html>");
            msgLbl.setFont(UITheme.FONT_BODY);

            String proofText = (reply.getPhotoPath() == null || reply.getPhotoPath().isEmpty())
                    ? "No proof photo attached"
                    : "Proof attached: " + new File(reply.getPhotoPath()).getName();
            JLabel proofLbl = new JLabel(proofText);
            proofLbl.setFont(UITheme.FONT_SMALL);
            proofLbl.setForeground(UITheme.TEXT_MUTED);

            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            btnRow.setOpaque(false);

            if (isPostOwner && post.getStatus() == PostStatus.MISSING) {
                StyledButton confirmBtn = UITheme.createButton(
                        String.format("Confirm Reply & Release Bounty (\u20B1%.2f)", post.getBountyAmount()),
                        UITheme.ACCENT_GREEN,
                        Color.WHITE
                );
                confirmBtn.addActionListener(e -> {
                    User owner = (User) currentAccount;
                    Reward reward = owner.confirmReply(post, reply);
                    if (reward != null) {
                        service.addReward(reward);
                        stateChanged = true;
                        JOptionPane.showMessageDialog(this,
                                String.format("Reply confirmed! Reward of \u20B1%.2f released to %s.",
                                        reward.getAmount(), reply.getFinder().getName()),
                                "Bounty Released",
                                JOptionPane.INFORMATION_MESSAGE);
                        refreshRepliesList();
                    }
                });
                btnRow.add(confirmBtn);
            }

            if (reply.getPhotoPath() != null && !reply.getPhotoPath().isEmpty()) {
                StyledButton viewProofBtn = UITheme.createOutlineButton("View Proof Photo", UITheme.PRIMARY_BLUE);
                viewProofBtn.addActionListener(e -> {
                    ImageIcon proofImg = MediaAssets.getPostImageIcon(reply.getPhotoPath(), 340, 340);
                    JOptionPane.showMessageDialog(this, new JLabel(proofImg), "Finder Proof Photo", JOptionPane.PLAIN_MESSAGE);
                });
                btnRow.add(viewProofBtn);
            }

            if (currentAccount instanceof User) {
                User u = (User) currentAccount;
                if (u.getAccountId() != reply.getFinder().getAccountId()) {
                    StyledButton reportReplyBtn = UITheme.createOutlineButton("Report Reply", UITheme.DANGER_RED);
                    reportReplyBtn.addActionListener(e -> {
                        Window win = SwingUtilities.getWindowAncestor(this);
                        Frame ownerFrame = (win instanceof Frame) ? (Frame) win : null;
                        ReportDialog rd = new ReportDialog(ownerFrame, u, reply);
                        rd.setVisible(true);
                    });
                    btnRow.add(reportReplyBtn);
                }
            }

            JPanel body = new JPanel();
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            body.setOpaque(false);
            body.add(finderLbl);
            body.add(Box.createVerticalStrut(4));
            body.add(msgLbl);
            body.add(Box.createVerticalStrut(4));
            body.add(proofLbl);
            body.add(Box.createVerticalStrut(8));
            body.add(btnRow);

            card.add(body, BorderLayout.CENTER);
            Dimension pref = card.getPreferredSize();
            card.setMaximumSize(new Dimension(Integer.MAX_VALUE, pref.height + 6));

            repliesContainer.add(card);
            repliesContainer.add(Box.createVerticalStrut(10));
        }

        if (!hasVisibleReply) {
            JLabel empty = new JLabel("No claims or replies submitted yet.");
            empty.setFont(UITheme.FONT_BODY);
            empty.setForeground(UITheme.TEXT_MUTED);
            repliesContainer.add(empty);
        }

        repliesContainer.revalidate();
        repliesContainer.repaint();
    }

    private JPanel buildReplyComposer(User user) {
        JPanel composer = new JPanel(new GridBagLayout());
        composer.setBackground(UITheme.SIDEBAR_BG);
        composer.setBorder(new EmptyBorder(12, 16, 12, 16));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 4, 4, 4);

        JTextField locField = new JTextField();
        JTextField msgField = new JTextField();
        JLabel photoLbl = new JLabel("No proof photo");
        photoLbl.setFont(UITheme.FONT_SMALL);

        StyledButton attachBtn = UITheme.createOutlineButton("Attach Proof Photo", UITheme.PRIMARY_BLUE);
        attachBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("Image Files (JPG, PNG, GIF)", "jpg", "jpeg", "png", "gif"));
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                replyPhotoPath = chooser.getSelectedFile().getAbsolutePath();
                photoLbl.setText(chooser.getSelectedFile().getName());
            }
        });

        StyledButton sendBtn = UITheme.createButton("Submit Reply & Proof", UITheme.PRIMARY_BLUE, Color.WHITE);
        sendBtn.addActionListener(e -> {
            String loc = locField.getText().trim();
            String msg = msgField.getText().trim();
            if (loc.isEmpty() || msg.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Please provide both where it was found/available and a message.");
                return;
            }
            user.replyTo(post, msg, replyPhotoPath, loc);
            stateChanged = true;
            locField.setText("");
            msgField.setText("");
            replyPhotoPath = "";
            photoLbl.setText("No proof photo");
            refreshRepliesList();
        });

        gbc.gridx = 0; gbc.gridy = 0; composer.add(new JLabel("Where Found / Store Location:"), gbc);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1.0; composer.add(locField, gbc);

        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0; composer.add(new JLabel("Message / Details:"), gbc);
        gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 1.0; composer.add(msgField, gbc);

        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionRow.setOpaque(false);
        actionRow.add(attachBtn);
        actionRow.add(photoLbl);
        actionRow.add(sendBtn);

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 2;
        composer.add(actionRow, gbc);

        return composer;
    }

    public boolean isStateChanged() {
        return stateChanged;
    }
}

class ReportDialog extends JDialog {

    public ReportDialog(Frame parent, User reporter, Reportable target) {
        super(parent, "Report Violating Content", true);
        setIconImage(MediaAssets.getWindowIcon(64));
        setSize(450, 305);
        setLocationRelativeTo(parent);
        setLayout(new BorderLayout());

        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(new EmptyBorder(16, 20, 16, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(6, 0, 6, 0);
        gbc.gridx = 0;

        JLabel targetLbl = new JLabel("Target: " + target.getReportableSummary());
        targetLbl.setFont(UITheme.FONT_BOLD);

        String[] presetReasons = {
            "Fake or fraudulent bounty claim",
            "Spam or misleading advertisement",
            "Harassment or abusive language",
            "Duplicate / resolved post left open",
            "Other violation"
        };
        JComboBox<String> reasonBox = new JComboBox<>(presetReasons);
        JTextField detailsField = new JTextField();

        gbc.gridy = 0; panel.add(targetLbl, gbc);
        gbc.gridy = 1; panel.add(new JLabel("Select Violation Category:"), gbc);
        gbc.gridy = 2; panel.add(reasonBox, gbc);
        gbc.gridy = 3; panel.add(new JLabel("Additional Context (Optional):"), gbc);
        gbc.gridy = 4; panel.add(detailsField, gbc);

        add(panel, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 10));
        footer.setBackground(UITheme.SIDEBAR_BG);

        StyledButton submitBtn = UITheme.createButton("Submit Report", UITheme.DANGER_RED, Color.WHITE);
        submitBtn.addActionListener(e -> {
            String reason = reasonBox.getSelectedItem().toString();
            if (!detailsField.getText().trim().isEmpty()) {
                reason += " — " + detailsField.getText().trim();
            }
            Report report = reporter.fileReport(target, reason);
            BountyFindService.getInstance().addReport(report);
            JOptionPane.showMessageDialog(this,
                    "Report #" + report.getReportId() + " submitted for Administrator review.");
            dispose();
        });

        StyledButton cancelBtn = UITheme.createOutlineButton("Cancel", UITheme.TEXT_SECONDARY);
        cancelBtn.addActionListener(e -> dispose());

        footer.add(submitBtn);
        footer.add(cancelBtn);
        add(footer, BorderLayout.SOUTH);
    }
}

// ============================================================================
// 8. MAIN DESKTOP APPLICATION WINDOW
// ============================================================================

class MainDashboardFrame extends JFrame {
    private final Account currentAccount;
    private final BountyFindService service;

    private JLabel welcomeBannerLbl;
    private StyledButton notifHeaderBtn;

    private JTextField keywordField;
    private JComboBox<String> categoryFilterBox;
    private JTextField locationFilterField;
    private JTextField minBountyField;
    private JTextField maxBountyField;
    private JCheckBox missingChk;
    private JCheckBox foundChk;
    private JCheckBox closedChk;

    private final List<StyledButton> navButtons = new ArrayList<>();

    private CardLayout contentCardLayout;
    private JPanel contentDeck;
    private JPanel feedListPanel;
    private JPanel savedListPanel;
    private DefaultTableModel rewardsTableModel;
    private JLabel ledgerSummaryLbl;
    private JPanel notificationsListPanel;
    private DefaultTableModel adminReportsTableModel;

    private static final String VIEW_FEED = "FEED";
    private static final String VIEW_SAVED = "SAVED";
    private static final String VIEW_REWARDS = "REWARDS";
    private static final String VIEW_NOTIFS = "NOTIFS";
    private static final String VIEW_SETTINGS = "SETTINGS";
    private static final String VIEW_ADMIN = "ADMIN";

    public MainDashboardFrame(Account account) {
        this.currentAccount = account;
        this.service = BountyFindService.getInstance();

        setTitle("BountyFind Desktop Client v1.0 — BSIT-2R2 (IT214 OOP Project)");
        setIconImage(MediaAssets.getWindowIcon(64));
        setSize(1260, 790);
        setMinimumSize(new Dimension(1080, 680));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        add(buildHeaderBar(), BorderLayout.NORTH);
        add(buildLeftSidebar(), BorderLayout.WEST);
        add(buildCenterContentDeck(), BorderLayout.CENTER);

        refreshAllViews();
    }

    private JPanel buildHeaderBar() {
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(UITheme.HEADER_BG);
        header.setBorder(new EmptyBorder(12, 18, 12, 18));

        JLabel logo = new JLabel("BountyFind", new ImageIcon(MediaAssets.getWindowIcon(28)), SwingConstants.LEFT);
        logo.setIconTextGap(10);
        logo.setFont(UITheme.FONT_BRAND);
        logo.setForeground(Color.WHITE);
        header.add(logo, BorderLayout.WEST);

        welcomeBannerLbl = new JLabel("", SwingConstants.CENTER);
        welcomeBannerLbl.setFont(UITheme.FONT_BODY);
        welcomeBannerLbl.setForeground(new Color(226, 232, 240));
        header.add(welcomeBannerLbl, BorderLayout.CENTER);

        JPanel rightControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        rightControls.setOpaque(false);

        if (currentAccount instanceof User) {
            User user = (User) currentAccount;
            StyledButton createPostBtn = UITheme.createButton("+ Create New Post", UITheme.ACCENT_GREEN, Color.WHITE);
            createPostBtn.addActionListener(e -> {
                CreatePostDialog dialog = new CreatePostDialog(this, user);
                dialog.setVisible(true);
                if (dialog.isPostCreated()) {
                    refreshAllViews();
                }
            });
            rightControls.add(createPostBtn);

            notifHeaderBtn = UITheme.createButton("Notifications (0)", UITheme.PRIMARY_BLUE, Color.WHITE);
            notifHeaderBtn.addActionListener(e -> {
                refreshNotificationsView();
                contentCardLayout.show(contentDeck, VIEW_NOTIFS);
                highlightNavByPrefix("Notifications");
            });
            rightControls.add(notifHeaderBtn);
        }

        StyledButton logoutBtn = UITheme.createButton("Log Out", new Color(71, 85, 105), Color.WHITE);
        logoutBtn.addActionListener(e -> {
            currentAccount.logout();
            dispose();
            LoginDialog login = new LoginDialog(null);
            login.setVisible(true);
            if (login.getAuthenticatedAccount() != null) {
                new MainDashboardFrame(login.getAuthenticatedAccount()).setVisible(true);
            }
        });
        rightControls.add(logoutBtn);

        header.add(rightControls, BorderLayout.EAST);
        return header;
    }

    private JPanel buildLeftSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(0, 10));
        sidebar.setPreferredSize(new Dimension(285, 0));
        sidebar.setBackground(UITheme.SIDEBAR_BG);
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, UITheme.BORDER_COLOR));

        JPanel filterPanel = new JPanel();
        filterPanel.setLayout(new BoxLayout(filterPanel, BoxLayout.Y_AXIS));
        filterPanel.setBackground(UITheme.SIDEBAR_BG);
        filterPanel.setBorder(new EmptyBorder(14, 14, 10, 14));

        JLabel filterHeading = new JLabel("Search & Filters");
        filterHeading.setFont(UITheme.FONT_H2);
        filterHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        filterPanel.add(filterHeading);
        filterPanel.add(Box.createVerticalStrut(8));

        keywordField = new JTextField();
        keywordField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        filterPanel.add(makeLabeledField("Keyword:", keywordField));

        categoryFilterBox = new JComboBox<>();
        categoryFilterBox.addItem("ALL CATEGORIES");
        for (Category c : Category.values()) {
            categoryFilterBox.addItem(c.name());
        }
        categoryFilterBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        filterPanel.add(makeLabeledField("Category:", categoryFilterBox));

        locationFilterField = new JTextField();
        locationFilterField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        filterPanel.add(makeLabeledField("Location:", locationFilterField));

        JPanel bountyRow = new JPanel(new GridLayout(1, 2, 6, 0));
        bountyRow.setBackground(UITheme.SIDEBAR_BG);
        bountyRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        minBountyField = new JTextField("0");
        maxBountyField = new JTextField("50000");
        bountyRow.add(minBountyField);
        bountyRow.add(maxBountyField);
        filterPanel.add(makeLabeledField("Bounty Range (\u20B1 Min / Max):", bountyRow));

        JPanel statusRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        statusRow.setBackground(UITheme.SIDEBAR_BG);
        statusRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        missingChk = new JCheckBox("Missing", true);
        foundChk = new JCheckBox("Found", true);
        closedChk = new JCheckBox("Closed", false);
        missingChk.setBackground(UITheme.SIDEBAR_BG);
        foundChk.setBackground(UITheme.SIDEBAR_BG);
        closedChk.setBackground(UITheme.SIDEBAR_BG);
        statusRow.add(missingChk);
        statusRow.add(foundChk);
        statusRow.add(closedChk);
        filterPanel.add(statusRow);
        filterPanel.add(Box.createVerticalStrut(8));

        JPanel filterBtns = new JPanel(new GridLayout(1, 2, 8, 0));
        filterBtns.setBackground(UITheme.SIDEBAR_BG);
        filterBtns.setAlignmentX(Component.LEFT_ALIGNMENT);
        filterBtns.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

        StyledButton applyFilterBtn = UITheme.createCompactButton("Apply Filters", UITheme.PRIMARY_BLUE, Color.WHITE);
        applyFilterBtn.addActionListener(e -> {
            refreshFeedView();
            contentCardLayout.show(contentDeck, VIEW_FEED);
            highlightNavByPrefix("Social Feed");
        });

        StyledButton resetFilterBtn = UITheme.createOutlineButton("Reset", UITheme.TEXT_SECONDARY);
        resetFilterBtn.addActionListener(e -> {
            keywordField.setText("");
            categoryFilterBox.setSelectedIndex(0);
            locationFilterField.setText("");
            minBountyField.setText("0");
            maxBountyField.setText("50000");
            missingChk.setSelected(true);
            foundChk.setSelected(true);
            closedChk.setSelected(false);
            refreshFeedView();
        });

        filterBtns.add(applyFilterBtn);
        filterBtns.add(resetFilterBtn);
        filterPanel.add(filterBtns);

        sidebar.add(filterPanel, BorderLayout.NORTH);

        JPanel navPanel = new JPanel();
        navPanel.setLayout(new BoxLayout(navPanel, BoxLayout.Y_AXIS));
        navPanel.setBackground(UITheme.SIDEBAR_BG);
        navPanel.setBorder(new EmptyBorder(6, 14, 14, 14));

        JLabel navHeading = new JLabel("Navigation");
        navHeading.setFont(UITheme.FONT_H2);
        navHeading.setAlignmentX(Component.LEFT_ALIGNMENT);
        navPanel.add(navHeading);
        navPanel.add(Box.createVerticalStrut(8));

        StyledButton feedNav = makeNavButton("Social Feed", () -> {
            refreshFeedView();
            contentCardLayout.show(contentDeck, VIEW_FEED);
        });
        navPanel.add(feedNav);
        navPanel.add(Box.createVerticalStrut(6));

        if (currentAccount instanceof User) {
            navPanel.add(makeNavButton("Saved Posts", () -> {
                refreshSavedView();
                contentCardLayout.show(contentDeck, VIEW_SAVED);
            }));
            navPanel.add(Box.createVerticalStrut(6));

            navPanel.add(makeNavButton("Rewards Ledger", () -> {
                refreshRewardsView();
                contentCardLayout.show(contentDeck, VIEW_REWARDS);
            }));
            navPanel.add(Box.createVerticalStrut(6));

            navPanel.add(makeNavButton("Notifications & Alerts", () -> {
                refreshNotificationsView();
                contentCardLayout.show(contentDeck, VIEW_NOTIFS);
            }));
            navPanel.add(Box.createVerticalStrut(6));

            navPanel.add(makeNavButton("Profile & Settings", () -> {
                contentCardLayout.show(contentDeck, VIEW_SETTINGS);
            }));
            setActiveNavButton(feedNav);
        }

        if (currentAccount instanceof Administrator) {
            StyledButton adminNavBtn = makeNavButton("Admin Moderation Panel", () -> {
                refreshAdminView();
                contentCardLayout.show(contentDeck, VIEW_ADMIN);
            });
            adminNavBtn.setButtonColors(Color.WHITE, UITheme.DANGER_RED, UITheme.BORDER_COLOR);
            navPanel.add(adminNavBtn);
            setActiveNavButton(adminNavBtn);
        }

        sidebar.add(navPanel, BorderLayout.CENTER);
        return sidebar;
    }

    private JPanel makeLabeledField(String labelText, JComponent field) {
        JPanel wrapper = new JPanel();
        wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
        wrapper.setBackground(UITheme.SIDEBAR_BG);
        wrapper.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel lbl = new JLabel(labelText);
        lbl.setFont(UITheme.FONT_SMALL);
        lbl.setForeground(UITheme.TEXT_SECONDARY);
        lbl.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setAlignmentX(Component.LEFT_ALIGNMENT);

        wrapper.add(lbl);
        wrapper.add(Box.createVerticalStrut(2));
        wrapper.add(field);
        wrapper.add(Box.createVerticalStrut(6));
        return wrapper;
    }

    private StyledButton makeNavButton(String label, Runnable action) {
        StyledButton btn = UITheme.createOutlineButton(label, UITheme.TEXT_PRIMARY);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        btn.addActionListener(e -> {
            setActiveNavButton(btn);
            action.run();
        });
        navButtons.add(btn);
        return btn;
    }

    private void setActiveNavButton(StyledButton selected) {
        for (StyledButton b : navButtons) {
            if (b == selected) {
                b.setButtonColors(UITheme.NAV_ACTIVE_BG, UITheme.PRIMARY_BLUE, UITheme.PRIMARY_BLUE);
            } else {
                Color defaultFg = b.getText().contains("Admin") ? UITheme.DANGER_RED : UITheme.TEXT_PRIMARY;
                b.setButtonColors(Color.WHITE, defaultFg, UITheme.BORDER_COLOR);
            }
        }
    }

    private void highlightNavByPrefix(String prefix) {
        for (StyledButton b : navButtons) {
            if (b.getText().startsWith(prefix)) {
                setActiveNavButton(b);
                break;
            }
        }
    }

    private JPanel buildCenterContentDeck() {
        contentCardLayout = new CardLayout();
        contentDeck = new JPanel(contentCardLayout);
        contentDeck.setBackground(UITheme.CANVAS_BG);

        contentDeck.add(buildFeedScrollPanel(true), VIEW_FEED);
        contentDeck.add(buildFeedScrollPanel(false), VIEW_SAVED);
        contentDeck.add(buildRewardsPanel(), VIEW_REWARDS);
        contentDeck.add(buildNotificationsPanel(), VIEW_NOTIFS);
        contentDeck.add(buildSettingsPanel(), VIEW_SETTINGS);
        contentDeck.add(buildAdminPanel(), VIEW_ADMIN);

        if (currentAccount instanceof Administrator) {
            contentCardLayout.show(contentDeck, VIEW_ADMIN);
        } else {
            contentCardLayout.show(contentDeck, VIEW_FEED);
        }

        return contentDeck;
    }

    private JPanel buildFeedScrollPanel(boolean isMainFeed) {
        JPanel container = new JPanel(new BorderLayout());
        container.setBackground(UITheme.CANVAS_BG);

        JLabel heading = new JLabel(isMainFeed ? "Social Feed — Active Lost Items & Product Requests" : "Saved Posts");
        heading.setFont(UITheme.FONT_H1);
        heading.setBorder(new EmptyBorder(14, 18, 8, 18));
        container.add(heading, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBackground(UITheme.CANVAS_BG);
        listPanel.setBorder(new EmptyBorder(6, 18, 18, 18));

        if (isMainFeed) {
            feedListPanel = listPanel;
        } else {
            savedListPanel = listPanel;
        }

        JScrollPane scroll = new JScrollPane(listPanel);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        container.add(scroll, BorderLayout.CENTER);

        return container;
    }

    private JPanel buildRewardsPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBackground(UITheme.CANVAS_BG);
        panel.setBorder(new EmptyBorder(16, 18, 18, 18));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel title = new JLabel("Rewards Ledger & Bounty History");
        title.setFont(UITheme.FONT_H1);
        ledgerSummaryLbl = new JLabel();
        ledgerSummaryLbl.setFont(UITheme.FONT_BOLD);
        ledgerSummaryLbl.setForeground(UITheme.ACCENT_GREEN);
        top.add(title, BorderLayout.WEST);
        top.add(ledgerSummaryLbl, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);

        String[] cols = {"Reward ID", "Post Title", "Poster", "Finder", "Amount (\u20B1)", "Status", "Released At"};
        rewardsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        JTable table = new JTable(rewardsTableModel);
        table.setRowHeight(28);
        table.setFont(UITheme.FONT_BODY);
        table.getTableHeader().setFont(UITheme.FONT_BOLD);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        return panel;
    }

    private JPanel buildNotificationsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(UITheme.CANVAS_BG);
        panel.setBorder(new EmptyBorder(16, 18, 18, 18));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JLabel title = new JLabel("Notifications & Alerts");
        title.setFont(UITheme.FONT_H1);

        StyledButton markAllBtn = UITheme.createOutlineButton("Mark All as Read", UITheme.PRIMARY_BLUE);
        markAllBtn.addActionListener(e -> {
            if (currentAccount instanceof User) {
                User u = (User) currentAccount;
                for (Notification n : u.getNotifications()) {
                    n.markAsRead();
                }
                refreshHeaderStats();
                refreshNotificationsView();
            }
        });

        top.add(title, BorderLayout.WEST);
        top.add(markAllBtn, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);

        notificationsListPanel = new JPanel();
        notificationsListPanel.setLayout(new BoxLayout(notificationsListPanel, BoxLayout.Y_AXIS));
        notificationsListPanel.setBackground(UITheme.CANVAS_BG);

        JScrollPane scroll = new JScrollPane(notificationsListPanel);
        scroll.setBorder(null);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildSettingsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(UITheme.CANVAS_BG);
        panel.setBorder(new EmptyBorder(18, 22, 18, 22));

        JPanel card = new JPanel(new GridBagLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(UITheme.createCardBorder());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.gridx = 0;

        JTextField nameField = new JTextField(currentAccount.getName(), 24);
        JTextField contactField = new JTextField(
                (currentAccount instanceof User) ? ((User) currentAccount).getContactNumber() : "N/A", 24);
        JPasswordField oldPwdField = new JPasswordField(24);
        JPasswordField newPwdField = new JPasswordField(24);

        gbc.gridy = 0; card.add(new JLabel("Account Role: " + currentAccount.getRole() + " (" + currentAccount.getEmail() + ")"), gbc);
        gbc.gridy = 1; card.add(new JLabel("Display Name:"), gbc);
        gbc.gridy = 2; card.add(nameField, gbc);
        gbc.gridy = 3; card.add(new JLabel("Contact Number:"), gbc);
        gbc.gridy = 4; card.add(contactField, gbc);

        StyledButton updateProfileBtn = UITheme.createButton("Update Profile", UITheme.PRIMARY_BLUE, Color.WHITE);
        updateProfileBtn.addActionListener(e -> {
            if (currentAccount instanceof User) {
                ((User) currentAccount).updateProfile(nameField.getText(), contactField.getText());
            } else {
                currentAccount.setName(nameField.getText().trim());
            }
            refreshHeaderStats();
            JOptionPane.showMessageDialog(this, "Profile updated successfully.");
        });
        gbc.gridy = 5; card.add(updateProfileBtn, gbc);

        gbc.gridy = 6; card.add(new JSeparator(), gbc);
        gbc.gridy = 7; card.add(new JLabel("Current Password:"), gbc);
        gbc.gridy = 8; card.add(oldPwdField, gbc);
        gbc.gridy = 9; card.add(new JLabel("New Password:"), gbc);
        gbc.gridy = 10; card.add(newPwdField, gbc);

        StyledButton changePwdBtn = UITheme.createButton("Change Password", UITheme.ACCENT_GREEN, Color.WHITE);
        changePwdBtn.addActionListener(e -> {
            boolean ok = currentAccount.changePassword(
                    new String(oldPwdField.getPassword()),
                    new String(newPwdField.getPassword())
            );
            if (ok) {
                oldPwdField.setText("");
                newPwdField.setText("");
                JOptionPane.showMessageDialog(this, "Password changed successfully.");
            } else {
                JOptionPane.showMessageDialog(this, "Incorrect current password or new password too short.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        gbc.gridy = 11; card.add(changePwdBtn, gbc);

        JPanel wrapper = new JPanel(new FlowLayout(FlowLayout.LEFT));
        wrapper.setOpaque(false);
        wrapper.add(card);
        panel.add(wrapper, BorderLayout.NORTH);
        return panel;
    }

    private JPanel buildAdminPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBackground(UITheme.CANVAS_BG);
        panel.setBorder(new EmptyBorder(16, 18, 18, 18));

        String staffLabel = (currentAccount instanceof Administrator)
                ? " — Staff ID: " + ((Administrator) currentAccount).getStaffId()
                : "";
        JLabel heading = new JLabel("Administrator Moderation Panel" + staffLabel);
        heading.setFont(UITheme.FONT_H1);
        panel.add(heading, BorderLayout.NORTH);

        String[] cols = {"Report ID", "Target Content", "Reporter", "Reason", "Status", "Handled By"};
        adminReportsTableModel = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        JTable reportTable = new JTable(adminReportsTableModel);
        reportTable.setRowHeight(28);
        reportTable.setFont(UITheme.FONT_BODY);
        reportTable.getTableHeader().setFont(UITheme.FONT_BOLD);
        panel.add(new JScrollPane(reportTable), BorderLayout.CENTER);

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actionBar.setOpaque(false);

        StyledButton removeContentBtn = UITheme.createButton("Remove Violating Content", UITheme.DANGER_RED, Color.WHITE);
        removeContentBtn.addActionListener(e -> {
            int row = reportTable.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "Select a report row first.");
                return;
            }
            Report targetReport = service.getReports().get(row);
            if (currentAccount instanceof Administrator) {
                ((Administrator) currentAccount).reviewReport(targetReport);
                refreshAllViews();
                JOptionPane.showMessageDialog(this, "Content removed and Report #" + targetReport.getReportId() + " marked RESOLVED.");
            }
        });

        StyledButton dismissBtn = UITheme.createOutlineButton("Dismiss Report", UITheme.TEXT_SECONDARY);
        dismissBtn.addActionListener(e -> {
            int row = reportTable.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "Select a report row first.");
                return;
            }
            Report targetReport = service.getReports().get(row);
            if (currentAccount instanceof Administrator) {
                ((Administrator) currentAccount).dismissReport(targetReport);
                refreshAdminView();
            }
        });

        actionBar.add(removeContentBtn);
        actionBar.add(dismissBtn);
        panel.add(actionBar, BorderLayout.SOUTH);

        return panel;
    }

    private void refreshAllViews() {
        refreshHeaderStats();
        refreshFeedView();
        refreshSavedView();
        refreshRewardsView();
        refreshNotificationsView();
        refreshAdminView();
    }

    private void refreshHeaderStats() {
        if (currentAccount instanceof User) {
            User user = (User) currentAccount;
            welcomeBannerLbl.setText(String.format(
                    "Welcome, %s (User)  |  Total Earned: \u20B1%.2f  |  Total Given: \u20B1%.2f",
                    user.getName(), user.getTotalEarned(), user.getTotalGiven()
            ));
            if (notifHeaderBtn != null) {
                notifHeaderBtn.setText("Notifications (" + user.getUnreadCount() + ")");
            }
        } else if (currentAccount instanceof Administrator) {
            Administrator admin = (Administrator) currentAccount;
            welcomeBannerLbl.setText(String.format(
                    "Welcome, %s (Administrator | Staff ID: %s)",
                    admin.getName(), admin.getStaffId()
            ));
        }
    }

    private void refreshFeedView() {
        double minB = 0;
        double maxB = 1_000_000;
        try {
            minB = Double.parseDouble(minBountyField.getText().trim());
            maxB = Double.parseDouble(maxBountyField.getText().trim());
        } catch (NumberFormatException ignored) {
        }

        String selectedCat = (String) categoryFilterBox.getSelectedItem();
        Category cat = (selectedCat == null || selectedCat.equals("ALL CATEGORIES"))
                ? null
                : Category.valueOf(selectedCat);

        List<Post> filtered = service.searchPosts(
                keywordField.getText(),
                cat,
                locationFilterField.getText(),
                minB,
                maxB,
                missingChk.isSelected(),
                foundChk.isSelected(),
                closedChk.isSelected()
        );
        populatePostList(feedListPanel, filtered);
    }

    private void refreshSavedView() {
        if (currentAccount instanceof User) {
            User user = (User) currentAccount;
            List<Post> visibleSaved = user.getSavedPosts().stream()
                    .filter(p -> !p.isRemoved())
                    .collect(Collectors.toList());
            populatePostList(savedListPanel, visibleSaved);
        }
    }

    private void populatePostList(JPanel targetContainer, List<Post> posts) {
        targetContainer.removeAll();
        if (posts.isEmpty()) {
            JLabel empty = new JLabel("No matching posts found.");
            empty.setFont(UITheme.FONT_BODY);
            empty.setForeground(UITheme.TEXT_MUTED);
            targetContainer.add(empty);
        } else {
            PostCardPanel.PostActionListener listener = new PostCardPanel.PostActionListener() {
                @Override
                public void onOpenDetails(Post post) {
                    PostDetailsDialog dialog = new PostDetailsDialog(MainDashboardFrame.this, post, currentAccount);
                    dialog.setVisible(true);
                    if (dialog.isStateChanged()) {
                        refreshAllViews();
                    }
                }

                @Override
                public void onToggleSave(Post post) {
                    if (currentAccount instanceof User) {
                        User user = (User) currentAccount;
                        if (user.isPostSaved(post)) {
                            user.unsavePost(post);
                        } else {
                            user.savePost(post);
                        }
                        refreshFeedView();
                        refreshSavedView();
                    }
                }

                @Override
                public void onReportPost(Post post) {
                    if (currentAccount instanceof User) {
                        ReportDialog rd = new ReportDialog(MainDashboardFrame.this, (User) currentAccount, post);
                        rd.setVisible(true);
                        refreshAdminView();
                    }
                }

                @Override
                public void onClosePost(Post post) {
                    post.close();
                    refreshAllViews();
                }
            };

            for (Post p : posts) {
                targetContainer.add(new PostCardPanel(p, currentAccount, listener));
                targetContainer.add(Box.createVerticalStrut(12));
            }
        }
        targetContainer.revalidate();
        targetContainer.repaint();
    }

    private void refreshRewardsView() {
        if (rewardsTableModel == null) {
            return;
        }
        rewardsTableModel.setRowCount(0);
        for (Reward r : service.getRewards()) {
            rewardsTableModel.addRow(new Object[]{
                "#" + r.getRewardId(),
                r.getPost().getTitle(),
                r.getPost().getAuthor().getName(),
                r.getFinder().getName(),
                String.format("\u20B1%.2f", r.getAmount()),
                r.getStatus().name(),
                r.getReleasedAt() != null ? r.getReleasedAt().toLocalDate().toString() : "Pending"
            });
        }
        if (currentAccount instanceof User) {
            User u = (User) currentAccount;
            ledgerSummaryLbl.setText(String.format(
                    "Your Total Earned: \u20B1%.2f   |   Your Total Given: \u20B1%.2f",
                    u.getTotalEarned(), u.getTotalGiven()
            ));
        }
    }

    private void refreshNotificationsView() {
        if (notificationsListPanel == null || !(currentAccount instanceof User)) {
            return;
        }
        User user = (User) currentAccount;
        notificationsListPanel.removeAll();

        if (user.getNotifications().isEmpty()) {
            JLabel empty = new JLabel("No notifications yet.");
            empty.setFont(UITheme.FONT_BODY);
            empty.setForeground(UITheme.TEXT_MUTED);
            notificationsListPanel.add(empty);
        } else {
            for (Notification n : user.getNotifications()) {
                JPanel card = new JPanel(new BorderLayout(10, 0));
                card.setBackground(n.isRead() ? Color.WHITE : new Color(239, 246, 255));
                card.setBorder(UITheme.createCardBorder());
                card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));

                JLabel msg = new JLabel("[" + n.getType() + "]  " + n.getMessage());
                msg.setFont(n.isRead() ? UITheme.FONT_BODY : UITheme.FONT_BOLD);
                card.add(msg, BorderLayout.CENTER);

                if (!n.isRead()) {
                    StyledButton readBtn = UITheme.createOutlineButton("Mark Read", UITheme.PRIMARY_BLUE);
                    readBtn.addActionListener(e -> {
                        n.markAsRead();
                        refreshHeaderStats();
                        refreshNotificationsView();
                    });
                    card.add(readBtn, BorderLayout.EAST);
                }

                notificationsListPanel.add(card);
                notificationsListPanel.add(Box.createVerticalStrut(8));
            }
        }
        notificationsListPanel.revalidate();
        notificationsListPanel.repaint();
    }

    private void refreshAdminView() {
        if (adminReportsTableModel == null) {
            return;
        }
        adminReportsTableModel.setRowCount(0);
        for (Report rep : service.getReports()) {
            adminReportsTableModel.addRow(new Object[]{
                "#" + rep.getReportId(),
                rep.getTarget().getReportableSummary(),
                rep.getReporter().getName(),
                rep.getReason(),
                rep.getStatus().name(),
                rep.getHandledBy() != null ? rep.getHandledBy().getName() : "Unassigned"
            });
        }
    }
}