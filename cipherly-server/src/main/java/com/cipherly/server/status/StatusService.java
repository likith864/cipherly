package com.cipherly.server.status;

import com.cipherly.common.status.ServerStatusResponse;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class StatusService {

    private static final Logger log = LoggerFactory.getLogger(StatusService.class);
    private static final String APPLICATION_NAME = "Cipherly";
    private static final int VALIDATION_TIMEOUT_SECONDS = 2;

    private final DataSource dataSource;

    public StatusService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public ServerStatusResponse getStatus() {
        return new ServerStatusResponse(APPLICATION_NAME, isDatabaseAvailable());
    }

    private boolean isDatabaseAvailable() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(VALIDATION_TIMEOUT_SECONDS);
        } catch (SQLException e) {
            log.warn("Database is not available", e);
            return false;
        }
    }
}
