package com.mycompany.bountyfinder;

import java.time.LocalDateTime;

public abstract class Account {
    protected int accountId;           // the database gives this a number when the account is saved
    protected String name;
    protected String email;
    protected String passwordHash;
    protected LocalDateTime createdAt;

    // New account
    public Account(String name, String email, String password) {
        this.name = name;
        this.email = email;
        this.passwordHash = hash(password);
        this.createdAt = LocalDateTime.now();
    }

    // Account loaded from the database
    protected Account(int accountId, String name, String email, String passwordHash, LocalDateTime createdAt) {
        this.accountId = accountId;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.createdAt = createdAt;
    }

    public boolean login(String email, String password) {
        return this.email.equalsIgnoreCase(email.trim()) && passwordHash.equals(hash(password));
    }

    public void logout() {
        // Nothing to clean up in a desktop app
    }

    public boolean changePassword(String oldPwd, String newPwd) {
        if (newPwd == null || newPwd.trim().length() < 4) {
            return false;                          // new password too short
        }
        if (!passwordHash.equals(hash(oldPwd))) {
            return false;                          // old password was wrong
        }
        passwordHash = hash(newPwd);
        Database.updatePassword(this);             // save to MySQL
        return true;
    }

    public abstract String getRole();

    // Simple "hash" so the real password is never stored (fine for a prototype)
    public static String hash(String password) {
        return String.valueOf(password.hashCode());
    }

    // getters and setters
    public int getAccountId() { return accountId; }
    public void setAccountId(int accountId) { this.accountId = accountId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
