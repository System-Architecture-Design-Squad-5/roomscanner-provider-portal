package com.roomscanner.pp.account.reset;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataAccessException;

/** Queues the account lookup so it can't change the public response. */
public final class PasswordResetRequests {

    private static final Logger LOG = LoggerFactory.getLogger(PasswordResetRequests.class);

    private final PasswordResetService service;
    private final TaskExecutor executor;

    PasswordResetRequests(PasswordResetService service, TaskExecutor executor) {
        this.service = service;
        this.executor = executor;
    }

    public void enqueue(String email) {
        try {
            executor.execute(() -> {
                try {
                    service.request(email);
                } catch (DataAccessException unavailable) {
                    LOG.warn("Password reset request could not be processed");
                }
            });
        } catch (TaskRejectedException full) {
            LOG.warn("Password reset request was not queued");
        }
    }
}
