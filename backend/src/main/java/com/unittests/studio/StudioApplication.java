package com.unittests.studio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// There are no user accounts, so Spring must not create its default one
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class StudioApplication {

	public static void main(String[] args) {
		SpringApplication.run(StudioApplication.class, args);
	}

}
