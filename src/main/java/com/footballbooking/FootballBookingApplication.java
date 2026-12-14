package com.footballbooking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class FootballBookingApplication {

    public static void main(String[] args) {
        SpringApplication.run(FootballBookingApplication.class, args);
    }
}
