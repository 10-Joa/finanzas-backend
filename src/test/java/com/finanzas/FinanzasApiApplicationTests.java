package com.finanzas;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/** El job queda apagado: esta prueba arranca contra la base de desarrollo y no debe registrar movimientos en ella. */
@SpringBootTest(properties = "app.recurring.job-enabled=false")
class FinanzasApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
