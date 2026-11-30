package com.combinedstreaming;

import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication(scanBasePackages = {
        "com.livebroadcast",
        "com.example.multicaststreaming",
        "com.combinedstreaming",
        "com.streamhub"
})
@EnableCaching
@EntityScan(basePackages = {
        "com.example.multicaststreaming",
        "com.streamhub"
})
@EnableJpaRepositories(basePackages = {
        "com.example.multicaststreaming",
        "com.streamhub"
})
public class CombinedStreamingApplication {
    public static void main(String[] args) {
        SpringApplication.run(CombinedStreamingApplication.class, args);
    }
}
