plugins {
	java
	id("org.springframework.boot") version "4.2.1"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.finanzas"
version = "0.1.0-SNAPSHOT"
description = "Finanzas Personales: API"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	// Web reactivo, validación y operación
	implementation("org.springframework.boot:spring-boot-starter-webflux")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-actuator")

	// Seguridad: JWT propio (RS256) validado con oauth2-resource-server
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")

	// Datos: R2DBC para la aplicación; el driver JDBC lo usa Flyway, que crea y actualiza las tablas al arrancar
	implementation("org.springframework.boot:spring-boot-starter-data-r2dbc")
	runtimeOnly("org.postgresql:r2dbc-postgresql")
	runtimeOnly("org.postgresql:postgresql")
	constraints {
		// CVE-2026-53712. Quitar cuando r2dbc-postgresql traiga ya la 3.3 o posterior
		runtimeOnly("com.ongres.scram:scram-client:3.4")
		runtimeOnly("com.ongres.scram:scram-common:3.4")
	}
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	runtimeOnly("org.flywaydb:flyway-database-postgresql")

	// Lectura de los CSV que se importan
	implementation("org.apache.commons:commons-csv:1.14.1")

	// Correo (invitaciones y recuperación de contraseña)
	implementation("org.springframework.boot:spring-boot-starter-mail")

	// Swagger UI (muestra src/main/resources/static/openapi.yaml) y trazabilidad (X-Request-Id en los logs)
	implementation("org.springdoc:springdoc-openapi-starter-webflux-ui:3.3.0")
	implementation("io.micrometer:context-propagation")
	runtimeOnly("io.micrometer:micrometer-registry-prometheus")

	// Pruebas
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-data-r2dbc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-mail-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webflux-test")
	testImplementation("io.projectreactor:reactor-test")
	testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
	// Repositorios contra PostgreSQL real (necesita Docker; sin Docker esas pruebas se omiten)
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.jar {
	enabled = false   // solo el jar ejecutable de Spring Boot (bootJar)
}

tasks.withType<Test> {
	useJUnitPlatform()
}
