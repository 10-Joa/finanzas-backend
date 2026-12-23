package com.finanzas.projects.application.port.in;

import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.projects.domain.Project;
import com.finanzas.projects.domain.ProjectProgress;
import java.util.List;

/** Vista completa de un proyecto; {@code plannedPayments} va del más próximo al más lejano. */
public record ProjectSummary(Project project, ProjectProgress progress, List<RegisteredTransaction> plannedPayments) {
}
