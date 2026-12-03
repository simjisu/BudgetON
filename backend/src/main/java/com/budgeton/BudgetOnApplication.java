package com.budgeton;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BudgetOnApplication {

	public static void main(String[] args) {
		SpringApplication.run(BudgetOnApplication.class, args);
	}

}
