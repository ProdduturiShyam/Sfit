package com.sfit;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class SfitApplication {

    public static void main(String[] args) {
        SpringApplication.run(SfitApplication.class, args);
    }
}
