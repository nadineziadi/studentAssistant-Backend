package com.example.cvoptimiser;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class CVoptimiserApplication {

    public static void main(String[] args) {
        SpringApplication.run(CVoptimiserApplication.class, args);
    }

}
