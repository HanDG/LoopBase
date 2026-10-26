package com.loopbase.kernel.notification;

import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Production uses the database clock; isolated tests replace only the reminder scheduler's clock. */
@Service
public class ReminderClock {
    private final JdbcTemplate db;
    public ReminderClock(JdbcTemplate db){this.db=db;}
    public Instant now(){return db.queryForObject("SELECT clock_timestamp()",OffsetDateTime.class).toInstant();}
}
