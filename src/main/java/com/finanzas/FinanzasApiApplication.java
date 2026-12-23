package com.finanzas;

import com.finanzas.shared.application.RequestIdContext;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class FinanzasApiApplication {

	public static void main(String[] args) {
		// Debe ejecutarse antes de arrancar Spring: hace que el X-Request-Id llegue a los logs en WebFlux
		RequestIdContext.installMdcPropagation();
		SpringApplication.run(FinanzasApiApplication.class, args);
	}

}
