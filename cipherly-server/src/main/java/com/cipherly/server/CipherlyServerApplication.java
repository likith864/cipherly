package com.cipherly.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class CipherlyServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CipherlyServerApplication.class, args);
    }
}
