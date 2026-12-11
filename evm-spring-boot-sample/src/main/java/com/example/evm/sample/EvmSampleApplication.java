package com.example.evm.sample;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({ DemoProperties.class, ChainProperties.class })
public class EvmSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(EvmSampleApplication.class, args);
    }
}
