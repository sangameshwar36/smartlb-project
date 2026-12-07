package com.smartlb.smartlb_ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SmartlbAiApplication {

	public static void main(String[] args) {
		SpringApplication.run(SmartlbAiApplication.class, args);
	}

}
