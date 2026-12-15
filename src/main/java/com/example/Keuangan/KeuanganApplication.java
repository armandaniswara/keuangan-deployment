package com.example.Keuangan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(exclude = org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class)
public class KeuanganApplication {

	public static void main(String[] args) {
		SpringApplication.run(KeuanganApplication.class, args);
	}

}
