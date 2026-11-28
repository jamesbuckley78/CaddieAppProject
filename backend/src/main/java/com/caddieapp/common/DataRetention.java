package com.caddieapp.common;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * GDPR: personal data is only kept as long as the club needs it (app.retention in application.yml).
 * Every night:
 *  - people who left more than `leaverMonths` ago are anonymised: their name becomes "Former caddie",
 *    their phone a placeholder, their login and the free text they wrote are removed. Their bags stay,
 *    so the totals don't change.
 *  - days, bags, absences, issue reports and audit entries older than `historyMonths` are deleted.
 * It also keeps users.left_at up to date, so nothing else in the app has to set it.
 */
@Component
public class DataRetention {

    private static final Logger log = LoggerFactory.getLogger(DataRetention.class);

    // A leaver whose turn has come: left before the cutoff and not anonymised yet
    private static final String DUE = "u.active = FALSE AND u.left_at < ? AND u.phone NOT LIKE 'left-%'";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final int leaverMonths;
    private final int historyMonths;

    public DataRetention(JdbcTemplate jdbc, TransactionTemplate transaction, Clock clock,
                         @Value("${app.retention.leaver-months}") int leaverMonths,
                         @Value("${app.retention.history-months}") int historyMonths) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
        this.leaverMonths = leaverMonths;
        this.historyMonths = historyMonths;
    }

    /** 3:30am club time, when nobody is using the app. */
    @Scheduled(cron = "0 30 3 * * *", zone = "${app.timezone}")
    public void nightly() {
        run(LocalDateTime.now(clock));
    }

    /**
     * Uses TransactionTemplate rather than @Transactional because nightly() calls it from inside the
     * class (see ClubListRecalculation). All or nothing: a failure part-way leaves the data as it was.
     */
    public void run(LocalDateTime now) {
        LocalDateTime leftBefore = now.minusMonths(leaverMonths);
        LocalDate keepFrom = now.toLocalDate().minusMonths(historyMonths);
        transaction.executeWithoutResult(status -> {
            // Brought back: no longer counting. Newly left: start counting from now.
            jdbc.update("UPDATE users SET left_at = NULL WHERE active = TRUE AND left_at IS NOT NULL");
            jdbc.update("UPDATE users SET left_at = ? WHERE active = FALSE AND left_at IS NULL", now);

            // Free text can name or describe them, so it goes before the name does
            jdbc.update("UPDATE absences a JOIN caddies c ON c.id = a.caddie_id JOIN users u ON u.id = c.user_id "
                + "SET a.reason = NULL WHERE " + DUE, leftBefore);
            jdbc.update("UPDATE issue_reports i JOIN caddies c ON c.id = i.caddie_id JOIN users u ON u.id = c.user_id "
                + "SET i.message = NULL WHERE " + DUE, leftBefore);
            int anonymised = jdbc.update("UPDATE users u SET "
                + "u.name = CASE u.role WHEN 'ADMIN' THEN 'Former admin' ELSE 'Former caddie' END, "
                + "u.phone = CONCAT('left-', u.id), u.password_hash = NULL, u.push_token = NULL, "
                + "u.push_provider = NULL, u.setup_code_expires_at = NULL WHERE " + DUE, leftBefore);

            int deleted = jdbc.update("DELETE FROM loops WHERE date < ?", keepFrom)
                + jdbc.update("DELETE FROM attendance WHERE date < ?", keepFrom)
                + jdbc.update("DELETE FROM queue_entries WHERE date < ?", keepFrom)
                + jdbc.update("DELETE FROM absences WHERE date < ?", keepFrom)
                + jdbc.update("DELETE FROM issue_reports WHERE created_at < ?", keepFrom.atStartOfDay())
                + jdbc.update("DELETE FROM audit_log WHERE created_at < ?", keepFrom.atStartOfDay());
            log.info("Data retention: {} leavers anonymised, {} old rows deleted", anonymised, deleted);
        });
    }
}
