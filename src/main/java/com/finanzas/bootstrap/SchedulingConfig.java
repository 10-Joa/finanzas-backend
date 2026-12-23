package com.finanzas.bootstrap;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas ({@code @Scheduled}) de los módulos. */
@Configuration
@EnableScheduling
class SchedulingConfig {
}
