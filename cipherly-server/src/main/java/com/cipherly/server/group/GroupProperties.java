package com.cipherly.server.group;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under {@code cipherly.groups} in application.yml. */
@ConfigurationProperties("cipherly.groups")
public record GroupProperties(@DefaultValue("256") int maxMembers) {
}
