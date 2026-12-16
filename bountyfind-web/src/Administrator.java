package com.mycompany.bountyfinder;

import java.time.LocalDateTime;

public class Administrator extends Account {
    private final String staffId;

    // New admin
    public Administrator(String name, String email, String password, String staffId) {
        super(name, email, password);
        this.staffId = staffId;
    }

    // Admin loaded from the database
    public Administrator(int id, String name, String email, String passwordHash,
                         LocalDateTime createdAt, String staffId) {
        super(id, name, email, passwordHash, createdAt);
        this.staffId = staffId;
    }

    // Review = take the content down, mark the report RESOLVED, tell the reporter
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
