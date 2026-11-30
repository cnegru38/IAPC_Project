package com.example.edupulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EdupulseApplication {

	public static void main(String[] args) {
		SpringApplication.run(EdupulseApplication.class, args);
	}

}
