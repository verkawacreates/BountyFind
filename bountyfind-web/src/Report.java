package com.mycompany.bountyfinder;

import java.time.LocalDateTime;

public class Report {
    private int reportId;              // the database gives this a number when saved
    private final User reporter;
    private final Reportable target;
    private final String reason;
    private ReportStatus status;
    private Administrator handledBy;
    private final LocalDateTime createdAt;

    // New report (User.fileReport saves it)
    public Report(User reporter, Reportable target, String reason) {
        this.reporter = reporter;
        this.target = target;
        this.reason = reason;
        this.status = ReportStatus.PENDING;
        this.createdAt = LocalDateTime.now();
    }

    // Report loaded from the database
    public Report(int reportId, User reporter, Reportable target, String reason,
                  ReportStatus status, Administrator handledBy, LocalDateTime createdAt) {
        this.reportId = reportId;
        this.reporter = reporter;
        this.target = target;
        this.reason = reason;
        this.status = status;
        this.handledBy = handledBy;
        this.createdAt = createdAt;
    }

    public void resolve(Administrator admin) {
        close(admin, ReportStatus.RESOLVED);
    }

    public void dismiss(Administrator admin) {
        close(admin, ReportStatus.DISMISSED);
    }

    // resolve() and dismiss() do the same thing, only the new status is different
    private void close(Administrator admin, ReportStatus newStatus) {
        if (!isPending()) {
            throw new IllegalStateException("Report #" + reportId + " is already " + status);
        }
        this.handledBy = admin;
        this.status = newStatus;
        Database.updateReport(this);   // save to MySQL
    }

    public boolean isPending() {
        return status == ReportStatus.PENDING;
    }

    public int getReportId() { return reportId; }
    public void setReportId(int reportId) { this.reportId = reportId; }
    public User getReporter() { return reporter; }
    public Reportable getTarget() { return target; }
    public String getReason() { return reason; }
    public ReportStatus getStatus() { return status; }
    public Administrator getHandledBy() { return handledBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
