package com.cipherly.common.status;

public record ServerStatusResponse(String application, boolean databaseAvailable) {
}
