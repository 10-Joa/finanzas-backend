# Backend (Spring Boot WebFlux, monolito modular hexagonal)

> Documento de la capa **BACK** del proyecto Finanzas Personales · versión 1.0 · estado: cierre de la fase 0.
> Es autosuficiente: trae las reglas de negocio y la arquitectura que esta capa necesita, el estado actual y lo pendiente. Índice general: `00-INDICE.md`.

# PARTE I · Guía para empezar

## G1. Estado actual y cómo usar esta guía

**Decisión de esta etapa:** el cascarón del backend lo creas tú con Spring Initializr y le agregas la estructura de carpetas de la sección G4. Esta guía tiene tres partes: cómo montarlo (G2), el concepto de arquitectura hexagonal explicado desde cero (G3) y la estructura completa con un ejemplo guiado (G4 a G7). Después de la guía viene el material de referencia (arquitectura, seguridad, reglas de dominio, buenas prácticas, fases).

Lo que ya existe:

| Pieza | Archivo | Estado |
|---|---|---|
| Tablas de la base de datos | `finanzas-schema.sql` (consolidado, 27 tablas) y `finanzas-reset.sql` | Probado en PostgreSQL 16 desde cero, con pruebas de restricciones |
| Contrato del API | `openapi.yaml` (96 rutas, 135 operaciones) con descripción de cada campo, regla de negocio, error y cómo probarla, y un catálogo de 53 códigos de error | Validado como OpenAPI 3.0.3 |
| Scripts de estructura | `crear-estructura.sh` y `crear-estructura.ps1` | El de bash se probó; el de PowerShell no se pudo ejecutar donde se preparó |
| Repositorio | https://github.com/10-Joa/finanzas-backend | Cascarón subido y revisado: 109 paquetes, contrato, Boot 4.2.0, Java 25 |
| Referencia opcional | `finanzas-fase0.zip` (cascarón de ejemplo: `Money`, manejo de errores, `ArchitectureTest`, `application.yml`, `Dockerfile`; usa Java 21 y Boot 4.1.3, tu proyecto usará Boot 4.2.0 y Java 25) | Su build de Gradle nunca se ejecutó |

Los controladores, casos de uso y repositorios no existen todavía: se implementan por fases (sección 15).

## G2. Montar el proyecto, paso a paso

**1. Levantar PostgreSQL** (con Docker Desktop abierto):

```bash
docker run -d --name finanzas-postgres -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p 5432:5432 -v finanzas_pgdata:/var/lib/postgresql/data postgres:17
```

**2. Crear todas las tablas:** las crea el API al arrancar. Para hacerlo a mano, sin el backend, sigue `db/README.md`.

**3. Crear el proyecto en [start.spring.io](https://start.spring.io):**

| Campo | Valor |
|---|---|
| Project | Gradle - Kotlin (o Groovy, si lo prefieres) |
| Language | Java |
| Spring Boot | **4.2.0**, la última estable (no elijas SNAPSHOT, M ni RC) |
| Group | `com.finanzas` |
| Artifact / Name | `finanzas-api` |
| Package name | **`com.finanzas`** (Initializr lo cambia solo según el Artifact; edítalo para que quede exactamente así) |
| Packaging | Jar |
| Java | **25** (necesitas un JDK 25 instalado; ver la nota de versiones) |
| Dependencies | Spring Reactive Web · Validation · Spring Boot Actuator · Spring Data R2DBC · PostgreSQL Driver · Java Mail Sender |

No agregues todavía Lombok (usamos `record`), Spring Security (entra en la fase 1) ni Flyway (ver el paso 6). Si tu `build.gradle` no incluye `org.postgresql:r2dbc-postgresql` después de elegir R2DBC y el driver de PostgreSQL, agrégalo como `runtimeOnly`.

**Sobre las versiones (Spring Boot 4.2.0 y Java 25).** Sí puedes usar Java 25 con Spring Boot 4.2.0; es la combinación recomendada. Reglas para elegir:

- Elige la versión estable más nueva y evita las que digan SNAPSHOT, M o RC (en el selector aparecen SNAPSHOT como 4.0.10; no las uses).
- **Java 25 exige un JDK 25 instalado** (por ejemplo Temurin 25) y seleccionado como Project SDK en IntelliJ (usa una versión reciente, 2025.2 o posterior). Initializr configura en Gradle un `toolchain` con Java 25 y el build falla si no encuentra ese JDK.
- Gradle: el wrapper que trae Initializr sirve; Boot pide Gradle 8.14 o posterior, o 9.x.
- Librerías: springdoc **3.2.1** (la línea que acompaña a Boot 4.2) y ArchUnit **1.4.2** (soporta Java 25 y 26). Si cambias de versión de Boot, busca la versión de springdoc que declare compatibilidad con ella.
- Con Java 25 puedes ver líneas `WARNING:` en consola al arrancar: son restricciones nuevas de Java 25 y no son errores.
- Si más adelante dockerizas el API, usa imágenes `eclipse-temurin:25-jdk` (compilar) y `25-jre` (ejecutar).

**4. Completar `build.gradle.kts`.** Abre el archivo que generó Initializr, **no borres nada de lo que trae** y deja el bloque `dependencies` así (las líneas de "Agrega tú" son las únicas que debes sumar; los nombres de las generadas pueden variar un poco según la versión de Boot):

```kotlin
dependencies {
  // --- Las trae Spring Initializr (déjalas) ---
  implementation("org.springframework.boot:spring-boot-starter-webflux")
  implementation("org.springframework.boot:spring-boot-starter-validation")
  implementation("org.springframework.boot:spring-boot-starter-actuator")
  implementation("org.springframework.boot:spring-boot-starter-data-r2dbc")
  implementation("org.springframework.boot:spring-boot-starter-mail")
  runtimeOnly("org.postgresql:postgresql")
  runtimeOnly("org.postgresql:r2dbc-postgresql")   // si Initializr no la puso, agrégala
  testImplementation("org.springframework.boot:spring-boot-starter-test")
  testImplementation("io.projectreactor:reactor-test")

  // --- Agrega tú ---
  implementation("org.springdoc:springdoc-openapi-starter-webflux-ui:3.2.1")   // Swagger UI (línea para Boot 4.2)
  implementation("io.micrometer:context-propagation")                          // propaga X-Request-Id a los logs
  testImplementation("com.tngtech.archunit:archunit-junit5:1.4.2")             // reglas de arquitectura (soporta Java 25)
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")                // solo si Gradle lo pide
}
```

Si elegiste Groovy (`build.gradle`):

```groovy
dependencies {
  // --- Las trae Spring Initializr (déjalas) ---
  implementation 'org.springframework.boot:spring-boot-starter-webflux'
  implementation 'org.springframework.boot:spring-boot-starter-validation'
  implementation 'org.springframework.boot:spring-boot-starter-actuator'
  implementation 'org.springframework.boot:spring-boot-starter-data-r2dbc'
  implementation 'org.springframework.boot:spring-boot-starter-mail'
  runtimeOnly 'org.postgresql:postgresql'
  runtimeOnly 'org.postgresql:r2dbc-postgresql'
  testImplementation 'org.springframework.boot:spring-boot-starter-test'
  testImplementation 'io.projectreactor:reactor-test'

  // --- Agrega tú ---
  implementation 'org.springdoc:springdoc-openapi-starter-webflux-ui:3.2.1'
  implementation 'io.micrometer:context-propagation'
  testImplementation 'com.tngtech.archunit:archunit-junit5:1.4.2'
  testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}
```

Después de guardar, en IntelliJ pulsa "Load Gradle Changes" (el elefante) o ejecuta `./gradlew build`. El resto del archivo (plugins, `java`, `repositories`, `tasks`) déjalo como lo generó Initializr.

**5. Copiar el contrato:** pon `openapi.yaml` en `src/main/resources/static/openapi.yaml`.

**6. Configurar `src/main/resources/application.yml`** (renombra el `application.properties` que genera Initializr):

```yaml
spring:
  application:
    name: finanzas-api
  r2dbc:
    url: r2dbc:postgresql://localhost:5432/finanzas
    username: finanzas
    password: finanzas

springdoc:
  swagger-ui:
    url: /openapi.yaml        # muestra el contrato escrito a mano
    path: /swagger-ui.html
```

Sobre las migraciones: desde el paso 13 las gestiona **Flyway** al arrancar. Una base creada con el script se toma como V9 (`baseline-version: 9`) y recibe solo lo posterior; una vacía se crea entera. Las migraciones son **inmutables**: todo cambio va en una nueva.

**7. Crear la estructura de carpetas.** Ejecuta el script en la **raíz del proyecto**: la carpeta donde están `build.gradle.kts`, `gradlew` y `src` (no dentro de `src`). El script crea solo `src/main/java/...` por su cuenta y se detiene con un mensaje si no encuentra `build.gradle(.kts)`.

1. Copia `crear-estructura.sh` y `crear-estructura.ps1` a esa carpeta raíz.
2. Abre una terminal en esa carpeta (en IntelliJ: pestaña Terminal; en Windows: clic derecho en la carpeta y "Abrir en Terminal").
3. Ejecuta:

```bash
./crear-estructura.sh                       # Linux, macOS o Git Bash
./crear-estructura.sh com.otro.paquete      # si tu paquete base no es com.finanzas
```

```powershell
.\crear-estructura.ps1                      # Windows PowerShell
.\crear-estructura.ps1 -Pkg com.otro.paquete
# si PowerShell bloquea scripts:
powershell -ExecutionPolicy Bypass -File .\crear-estructura.ps1
```

El paquete debe ser **el mismo en el que Initializr puso tu clase `FinanzasApiApplication`** (míralo en `src/main/java`). Crea los 109 paquetes de la sección G4, cada uno con un `package-info.java` que explica qué va ahí (así queda documentado en el código y git conserva las carpetas vacías). Puedes ejecutarlo más de una vez sin problema.

**8. Arrancar:** `./gradlew bootRun` (Windows: `gradlew.bat bootRun`) y abre `http://localhost:8080/swagger-ui.html`. Verás los 108 endpoints. "Try it out" responderá 404 hasta que implementes cada uno.

## G3. Arquitectura hexagonal explicada desde cero

### G3.1 El problema que resuelve

En la arquitectura típica por capas (controlador, servicio, repositorio) el servicio suele terminar mezclado con detalles técnicos: entidades con anotaciones de base de datos, reglas dentro del controlador, consultas SQL dentro del servicio. Con el tiempo, cambiar la base de datos, el framework o la forma de entrada (HTTP, un job, un mensaje) obliga a tocar el negocio, y probar el negocio exige levantar Spring y una base de datos.

### G3.2 La idea en una frase

**El negocio vive en el centro y no sabe nada del mundo exterior. Todo lo de afuera (HTTP, base de datos, correo, archivos) se conecta a través de puertos, y cada tecnología concreta es un adaptador intercambiable.**

### G3.3 Una analogía

Piensa en una laptop. La laptop define **puertos** (USB, HDMI, audio): son agujeros con una forma estándar. El mouse, el teclado, el pendrive o el monitor son **adaptadores**: dispositivos que encajan en esos puertos. Puedes cambiar de mouse sin abrir la laptop, y la laptop funciona igual si nadie conectó nada. En nuestro sistema, la laptop es el negocio (cuentas, movimientos, proyectos, metas); el puerto es una interfaz Java; el adaptador es la clase que usa HTTP, R2DBC o SMTP.

### G3.4 Los cinco conceptos

| Concepto | Qué es | Ejemplo en este proyecto |
|---|---|---|
| **Dominio** | Las entidades, los valores y las reglas del negocio. Java puro | `Money`, `Account`, `Transaction`, el cálculo del estado de un trabajo |
| **Caso de uso** | Una cosa que la aplicación sabe hacer, de principio a fin | "Crear cuenta", "Registrar movimiento", "Pagar cuota" |
| **Puerto de entrada** (`port.in`) | La interfaz que describe un caso de uso. Quien quiera usarlo (un controlador, un job) llama a esa interfaz | `CreateAccountUseCase` |
| **Puerto de salida** (`port.out`) | La interfaz de lo que el negocio necesita del exterior, escrita con palabras del negocio | `AccountRepository`, `SendEmailPort` |
| **Adaptador** | La clase que conecta un puerto con una tecnología real | `AccountController` (HTTP), `R2dbcAccountRepository` (base de datos), `SmtpEmailAdapter` (correo) |

Los adaptadores de entrada **llaman** a la aplicación (los llaman desde fuera, por eso se llaman "driving"). Los adaptadores de salida son **llamados por** la aplicación (por eso "driven").

### G3.5 El hexágono

```
   Mundo exterior                                                     Mundo exterior
 ┌──────────────┐        ┌────────────────────────────┐          ┌──────────────────┐
 │ Navegador /  │  HTTP  │  ADAPTADOR DE ENTRADA      │          │  ADAPTADOR DE    │
 │ app / job    │ ─────► │  AccountController         │          │  SALIDA          │
 └──────────────┘        └─────────────┬──────────────┘          │  R2dbcAccount    │
                                       │ llama                    │  Repository      │
                         ┌─────────────▼──────────────┐          └────────▲─────────┘
                         │ PUERTO DE ENTRADA          │                   │ implementa
                         │ CreateAccountUseCase       │          ┌────────┴─────────┐
                         ├────────────────────────────┤          │ PUERTO DE SALIDA │
                         │ CASO DE USO (service)      │ ───────► │ AccountRepository│
                         │ CreateAccountService       │  usa     └──────────────────┘
                         ├────────────────────────────┤
                         │ DOMINIO                    │
                         │ Account, Money, reglas     │
                         └────────────────────────────┘
```

Los dos lados son simétricos: a la izquierda entra la petición; a la derecha el negocio pide lo que necesita (guardar, enviar un correo). El dominio y el caso de uso quedan en el medio sin saber quién los llama ni dónde guardan.

### G3.6 La regla de dependencia (la única regla que importa)

**Las dependencias de código apuntan siempre hacia adentro.** El dominio no importa nada de afuera; la aplicación solo importa dominio; los adaptadores importan aplicación y dominio, nunca al revés.

| Capa | Puede importar | No puede importar |
|---|---|---|
| `domain` | Solo Java estándar y `shared.domain` | Spring, Reactor, `application`, `adapter` |
| `application.port.in` y `port.out` | `domain`, `shared` | `adapter` |
| `application.service` | `domain`, ambos puertos, `shared`; Reactor sí (`Mono`, `Flux`) | `adapter` |
| `adapter.in.*` | `port.in`, `domain` (para tipos), `shared.web` | `adapter.out`, `application.service` |
| `adapter.out.*` | `port.out`, `domain`, Spring, R2DBC, JavaMail | `adapter.in`, `application.service` |
| `bootstrap` | Todo (es donde se cablea) | — |

Esta regla se verifica con pruebas automáticas (ArchUnit): si alguien la rompe, el build falla.

### G3.7 Por qué los puertos son interfaces: inversión de dependencias

El servicio necesita guardar una cuenta. Si llamara directo a `R2dbcAccountRepository`, el negocio dependería de R2DBC. En cambio el servicio depende de `AccountRepository` (una interfaz que vive del lado del negocio) y **Spring inyecta en tiempo de ejecución** la implementación `R2dbcAccountRepository`. La flecha de código apunta hacia el negocio aunque en tiempo de ejecución el negocio termine usando la base de datos. Ese giro es la "inversión de dependencias" (la D de SOLID).

Beneficio práctico: en las pruebas reemplazas `R2dbcAccountRepository` por una lista en memoria y pruebas todo el caso de uso en milisegundos, sin base de datos ni Spring.

### G3.8 Los cuatro modelos y por qué no es duplicación

Un mismo concepto aparece en cuatro formas, cada una pegada a su capa:

| Forma | Vive en | Para qué |
|---|---|---|
| `AccountRequest` / `AccountResponse` (DTO) | `adapter.in.web.dto` | Lo que viaja en el JSON; lleva validaciones y puede cambiar sin tocar el negocio |
| `CreateAccountCommand` | `port.in` | Lo que el caso de uso necesita para trabajar, sin detalles de HTTP |
| `Account` (dominio) | `domain` | El concepto con sus reglas |
| `AccountRow` | `adapter.out.persistence.row` | La forma de la fila en la tabla |

Se convierten entre sí con mappers. Parece repetitivo al inicio, pero aísla los cambios: cambiar una columna toca solo `Row` y el mapper; cambiar el JSON toca solo el DTO. Regla práctica: si dos formas son idénticas y simples, puedes reutilizar una (por ejemplo, un `record` de dominio sin anotaciones como respuesta), y separarlas cuando empiecen a diferir.

### G3.9 ¿Dónde va cada cosa?

| Pregunta | Respuesta |
|---|---|
| ¿Dónde valido que el campo no venga vacío? | En el DTO (Bean Validation) para el formato; en el **dominio** para las reglas de negocio ("el nombre no puede repetirse", "el monto debe ser mayor que cero") |
| ¿Dónde calculo el saldo o el estado de un trabajo? | En el dominio, como funciones puras |
| ¿Dónde va el SQL? | Solo en `adapter.out.persistence` |
| ¿Dónde abro la transacción de base de datos? | En la capa de aplicación (un caso de uso = una transacción), con `TransactionalOperator` |
| ¿Dónde compruebo el rol o el espacio del usuario? | En el borde (filtro que resuelve `X-Workspace-Id`) y de nuevo en el caso de uso si la regla es de negocio |
| ¿Dónde convierto fechas con la zona horaria del espacio? | En el dominio o el caso de uso, con el `Clock` inyectado |
| ¿Puede el dominio usar `@Entity` o anotaciones de Spring? | No. El dominio no tiene anotaciones de framework |
| ¿Puede la capa `application` usar `@Service`? | Sí, es un detalle ligero y práctico; lo que no hace es importar clases de `adapter` |

### G3.10 Errores comunes

1. **Lógica de negocio en el controlador.** El controlador solo traduce HTTP a un `Command`, llama al caso de uso y traduce la respuesta.
2. **Servicios anémicos:** el dominio solo tiene getters y toda la lógica está en el servicio. Mejor que las reglas vivan en el dominio (`Account.create` valida su propio nombre).
3. **Un puerto por cada método CRUD "por si acaso".** Crea un puerto cuando un caso de uso lo necesita.
4. **Adaptadores que se llaman entre sí** (un controlador usando un repositorio). Siempre pasan por el caso de uso.
5. **Importar el `domain` de otro módulo.** Los módulos se hablan por su paquete `api` o por eventos.
6. **Entidades con anotaciones de R2DBC en el dominio.** Para eso existe `Row`.

### G3.11 Cuándo relajar la regla

No todo necesita el ritual completo. El módulo `reports` es de solo lectura: no tiene dominio rico; su puerto de salida (`ReportQueryPort`) devuelve directamente los objetos de lectura armados con SQL. Los CRUD muy simples pueden tener un dominio mínimo. La disciplina que sí se mantiene siempre es la regla de dependencia y que el dominio no use Spring.

### G3.12 Monolito modular + hexagonal

Son dos ideas distintas que se combinan. El **monolito modular** divide el sistema en módulos (`identity`, `ledger`, `projects`...) que se despliegan juntos. La **hexagonal** organiza el interior de cada módulo. Cada módulo es su propio hexágono, y solo se tocan por su paquete `api` (o por eventos). Si un día un módulo crece, se puede extraer a un servicio porque ya tiene sus puertos definidos.

## G4. Estructura completa de carpetas

Todo cuelga de `src/main/java/com/finanzas/` (si tu paquete base es otro, el árbol es igual). El script `crear-estructura` crea los paquetes de las capas; las clases (`.java` del árbol) son los **nombres sugeridos**, que irás creando por fases.

### G4.1 Árbol completo

```
src/main/java/com/finanzas/
├── FinanzasApiApplication.java      clase main; vive en la raíz para que Spring encuentre todo
├── bootstrap/                                  Cableado y configuración transversal: la única zona que conoce todo el sistema.
│   ├── ClockConfig.java
│   ├── SpringDomainEventPublisher.java
│   ├── SecurityConfig.java
│   ├── WebConfig.java
│   └── OpenApiConfig.java
├── shared/                                   
│   ├── domain/                                 Dinero, ids y errores base (sin Spring)
│   │   ├── Money.java
│   │   ├── WorkspaceId.java
│   │   ├── UserId.java
│   │   ├── DateRange.java
│   │   ├── DomainException.java
│   │   ├── NotFoundException.java
│   │   └── BusinessRuleException.java
│   ├── application/                            Puertos compartidos
│   │   ├── DomainEventPublisher.java
│   │   └── CurrentUserPort.java
│   └── web/                                    Errores, X-Request-Id, X-Workspace-Id
│       ├── GlobalExceptionHandler.java
│       ├── RequestIdContext.java
│       ├── RequestIdFilter.java
│       ├── AccessLogFilter.java
│       ├── WorkspaceResolverFilter.java
│       └── IdempotencyKeyResolver.java
├── identity/                                   Usuarios, sesión, espacios (workspaces), roles, invitaciones y recuperación de contraseña
│   ├── api/                                    Puerta pública del módulo
│   │   ├── IdentityFacade.java
│   │   └── WorkspaceAccess.java
│   ├── domain/                                 Reglas de negocio (Java puro)
│   │   ├── User.java
│   │   ├── Workspace.java
│   │   ├── Membership.java
│   │   ├── Role.java
│   │   ├── Invitation.java
│   │   ├── PasswordResetToken.java
│   │   ├── CardAccountingMode.java
│   │   ├── WeekStart.java
│   │   └── ModuleName.java
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── RegisterUserUseCase.java
│   │   │   │   ├── LoginUseCase.java
│   │   │   │   ├── RefreshSessionUseCase.java
│   │   │   │   ├── ForgotPasswordUseCase.java
│   │   │   │   ├── ResetPasswordUseCase.java
│   │   │   │   ├── ChangePasswordUseCase.java
│   │   │   │   ├── CreateWorkspaceUseCase.java
│   │   │   │   ├── UpdateWorkspaceSettingsUseCase.java
│   │   │   │   ├── InviteMemberUseCase.java
│   │   │   │   ├── AcceptInvitationUseCase.java
│   │   │   │   └── ChangeMemberRoleUseCase.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       ├── UserRepository.java
│   │   │       ├── WorkspaceRepository.java
│   │   │       ├── MembershipRepository.java
│   │   │       ├── InvitationRepository.java
│   │   │       ├── RefreshTokenRepository.java
│   │   │       ├── PasswordHasher.java
│   │   │       ├── TokenIssuer.java
│   │   │       └── SendEmailPort.java
│   │   └── service/                            Implementa los casos de uso
│   │       ├── RegisterUserService.java
│   │       ├── LoginService.java
│   │       ├── CreateWorkspaceService.java
│   │       ├── InviteMemberService.java
│   │       └── AcceptInvitationService.java
│   └── adapter/                              
│       ├── in/                               
│       │   └── web/                            Controladores HTTP
│       │       ├── AuthController.java
│       │       ├── WorkspaceController.java
│       │       ├── InvitationController.java
│       │       ├── dto/                        Peticiones y respuestas JSON
│       │       │   ├── RegisterRequest.java
│       │       │   ├── LoginRequest.java
│       │       │   ├── TokenResponse.java
│       │       │   └── WorkspaceResponse.java
│       │       └── mapper/                     DTO a Command, dominio a respuesta
│       └── out/                              
│           ├── persistence/                    Repositorios R2DBC
│           │   ├── R2dbcUserRepository.java
│           │   ├── R2dbcWorkspaceRepository.java
│           │   ├── R2dbcMembershipRepository.java
│           │   ├── row/                        Filas de tablas
│           │   └── mapper/                     Fila a dominio y dominio a fila
│           ├── mail/                           Envío de correo
│           │   ├── SmtpEmailAdapter.java
│           │   └── LoggingEmailAdapter.java
│           └── security/                       Hash de contraseñas y JWT
│               ├── Argon2PasswordHasher.java
│               └── JwtTokenIssuer.java
├── ledger/                                     Núcleo del dinero: cuentas, categorías, movimientos, tipos de cambio y estados de cuenta de tarjeta
│   ├── api/                                    Puerta pública del módulo
│   │   ├── LedgerFacade.java
│   │   └── TransactionPostedEvent.java
│   ├── domain/                                 Reglas de negocio (Java puro)
│   │   ├── Account.java
│   │   ├── AccountType.java
│   │   ├── Category.java
│   │   ├── CategoryKind.java
│   │   ├── Transaction.java
│   │   ├── TransactionType.java
│   │   ├── TransactionStatus.java
│   │   ├── ExchangeRate.java
│   │   └── CardStatement.java
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── CreateAccountUseCase.java
│   │   │   │   ├── RegisterTransactionUseCase.java
│   │   │   │   ├── ConfirmTransactionUseCase.java
│   │   │   │   ├── UpdateTransactionUseCase.java
│   │   │   │   ├── DeleteTransactionUseCase.java
│   │   │   │   ├── ManageCategoriesUseCase.java
│   │   │   │   ├── UpsertCardStatementUseCase.java
│   │   │   │   └── GetAccountBalancesQuery.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       ├── AccountRepository.java
│   │   │       ├── CategoryRepository.java
│   │   │       ├── TransactionRepository.java
│   │   │       ├── ExchangeRateRepository.java
│   │   │       ├── CardStatementRepository.java
│   │   │       └── BalanceQueryPort.java
│   │   └── service/                            Implementa los casos de uso
│   │       ├── CreateAccountService.java
│   │       ├── RegisterTransactionService.java
│   │       ├── ConfirmTransactionService.java
│   │       └── GetAccountBalancesService.java
│   └── adapter/                              
│       ├── in/                               
│       │   └── web/                            Controladores HTTP
│       │       ├── AccountController.java
│       │       ├── CategoryController.java
│       │       ├── TransactionController.java
│       │       ├── ExchangeRateController.java
│       │       ├── dto/                        Peticiones y respuestas JSON
│       │       │   ├── AccountRequest.java
│       │       │   ├── AccountResponse.java
│       │       │   ├── TransactionRequest.java
│       │       │   ├── TransactionResponse.java
│       │       │   └── TransactionPageResponse.java
│       │       └── mapper/                     DTO a Command, dominio a respuesta
│       └── out/                              
│           └── persistence/                    Repositorios R2DBC
│               ├── R2dbcAccountRepository.java
│               ├── R2dbcTransactionRepository.java
│               ├── R2dbcBalanceQuery.java
│               ├── row/                        Filas de tablas
│               └── mapper/                     Fila a dominio y dominio a fila
├── recurring/                                  Gastos e ingresos recurrentes que se generan solos
│   ├── api/                                    Puerta pública del módulo
│   ├── domain/                                 Reglas de negocio (Java puro)
│   │   ├── RecurringRule.java
│   │   └── Schedule.java
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── ManageRecurringRulesUseCase.java
│   │   │   │   ├── ListRecurringRulesQuery.java
│   │   │   │   └── GenerateDueTransactionsUseCase.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       └── RecurringRuleRepository.java
│   │   └── service/                            Implementa los casos de uso
│   │       └── GenerateDueTransactionsService.java
│   └── adapter/                              
│       ├── in/                               
│       │   ├── web/                            Controladores HTTP
│       │   │   ├── RecurringRuleController.java
│       │   │   ├── dto/                        Peticiones y respuestas JSON
│       │   │   └── mapper/                     DTO a Command, dominio a respuesta
│       │   └── job/                            Tareas programadas
│       │       └── RecurringTransactionsJob.java
│       └── out/                              
│           └── persistence/                    Repositorios R2DBC
│               ├── R2dbcRecurringRuleRepository.java
│               ├── row/                        Filas de tablas
│               └── mapper/                     Fila a dominio y dominio a fila
├── installments/                               Compras en cuotas sobre tarjetas: cronograma estimado y pagos reales
│   ├── api/                                    Puerta pública del módulo
│   ├── domain/                                 Reglas de negocio (Java puro)
│   │   ├── InstallmentPlan.java
│   │   ├── Installment.java
│   │   ├── ScheduleGenerator.java
│   │   └── PlanDraft.java
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── ManageInstallmentPlansUseCase.java
│   │   │   │   ├── InstallmentPlansQuery.java
│   │   │   │   └── PayInstallmentUseCase.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       └── InstallmentPlanRepository.java
│   │   └── service/                            Implementa los casos de uso
│   │       ├── InstallmentPlansService.java
│   │       └── PayInstallmentService.java
│   └── adapter/                              
│       ├── in/                               
│       │   └── web/                            Controladores HTTP
│       │       ├── InstallmentPlanController.java
│       │       ├── dto/                        Peticiones y respuestas JSON
│       │       └── mapper/                     DTO a Command, dominio a respuesta
│       └── out/                              
│           └── persistence/                    Repositorios R2DBC
│               ├── R2dbcInstallmentPlanRepository.java
│               ├── row/                        Filas de tablas
│               └── mapper/                     Fila a dominio y dominio a fila
├── projects/                                   Proyectos con áreas, trabajos, fechas y pagos (todo opcional salvo el nombre)
│   ├── api/                                    Puerta pública del módulo
│   ├── domain/                                 Reglas de negocio (Java puro)
│   │   ├── Project.java
│   │   ├── ProjectArea.java
│   │   ├── ProjectItem.java
│   │   ├── ProjectStatus.java
│   │   ├── ItemStatus.java
│   │   ├── ProjectProgress.java
│   │   └── ProjectProgressCalculator.java
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── ManageProjectsUseCase.java
│   │   │   │   ├── ProjectsQuery.java
│   │   │   │   ├── ManageAreasAndItemsUseCase.java
│   │   │   │   └── ProjectPaymentsUseCase.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       ├── ProjectRepository.java
│   │   │       └── ProjectPaymentsQueryPort.java
│   │   └── service/                            Implementa los casos de uso
│   │       ├── ProjectsService.java
│   │       ├── AreasAndItemsService.java
│   │       └── ProjectPaymentsService.java
│   └── adapter/                              
│       ├── in/                               
│       │   └── web/                            Controladores HTTP
│       │       ├── ProjectController.java
│       │       ├── dto/                        Peticiones y respuestas JSON
│       │       └── mapper/                     DTO a Command, dominio a respuesta
│       └── out/                              
│           └── persistence/                    Repositorios R2DBC
│               ├── R2dbcProjectRepository.java
│               ├── R2dbcProjectPaymentsQuery.java
│               ├── R2dbcProjectLinkValidator.java
│               ├── row/                        Filas de tablas
│               └── mapper/                     Fila a dominio y dominio a fila
├── savings/                                    Metas de ahorro: ficha, lugares, rubros, aportes, proyecciones y opciones por plazo
│   ├── api/                                    Puerta pública del módulo
│   ├── domain/                                 Reglas de negocio (Java puro)
│   │   ├── SavingsGoal.java
│   │   ├── GoalPlace.java
│   │   ├── GoalItem.java
│   │   ├── Contribution.java
│   │   ├── GoalStatus.java
│   │   ├── DatePrecision.java
│   │   ├── GoalDraft.java
│   │   ├── GoalProfile.java
│   │   ├── ProjectionStrategy.java
│   │   ├── SimpleProjection.java
│   │   ├── CompoundProjection.java
│   │   ├── GoalForecast.java
│   │   ├── GoalProgress.java
│   │   ├── GoalProjection.java
│   │   ├── TermOption.java
│   │   ├── TermOptions.java
│   │   ├── CoverAsset.java
│   │   └── ImageType.java
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── ManageGoalsUseCase.java
│   │   │   │   ├── GoalsQuery.java
│   │   │   │   ├── ManageGoalDetailsUseCase.java
│   │   │   │   ├── ContributionsUseCase.java
│   │   │   │   ├── GoalForecastQuery.java
│   │   │   │   └── GoalCoverUseCase.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       ├── GoalRepository.java
│   │   │       ├── ContributionRepository.java
│   │   │       └── CoverAssetRepository.java
│   │   └── service/                            Implementa los casos de uso
│   │       ├── GoalsService.java
│   │       ├── GoalDetailsService.java
│   │       ├── ContributionsService.java
│   │       ├── SavingsLedgerHooks.java
│   │       ├── GoalForecastService.java
│   │       └── GoalCoverService.java
│   └── adapter/                              
│       ├── in/                               
│       │   └── web/                            Controladores HTTP
│       │       ├── SavingsController.java
│       │       ├── GoalForecastController.java
│       │       ├── dto/                        Peticiones y respuestas JSON
│       │       └── mapper/                     DTO a Command, dominio a respuesta
│       └── out/                              
│           ├── persistence/                    Repositorios R2DBC
│           │   ├── R2dbcGoalRepository.java
│           │   ├── R2dbcContributionRepository.java
│           │   ├── R2dbcCoverAssetRepository.java
│           │   ├── row/                        Filas de tablas
│           │   └── mapper/                     Fila a dominio y dominio a fila
│           └── storage/                        Archivos fuera de la base de datos (sin usar)
├── reports/                                    Reportes de solo lectura (CQRS ligero: SQL directo, sin dominio rico)
│   ├── api/                                    Puerta pública del módulo
│   ├── application/                          
│   │   ├── port/                             
│   │   │   ├── in/                             Casos de uso (interfaces)
│   │   │   │   ├── GetWeeklyReportQuery.java
│   │   │   │   ├── GetMonthlyReportQuery.java
│   │   │   │   ├── GetCategoryReportQuery.java
│   │   │   │   ├── GetNetSavingsQuery.java
│   │   │   │   ├── GetCommitmentsQuery.java
│   │   │   │   └── ExportTransactionsQuery.java
│   │   │   └── out/                            Lo que el negocio necesita del exterior (interfaces)
│   │   │       └── ReportQueryPort.java
│   │   └── service/                            Implementa los casos de uso
│   │       ├── WeeklyReportService.java
│   │       ├── MonthlyReportService.java
│   │       ├── CategoryReportService.java
│   │       ├── CommitmentsReportService.java
│   │       └── ExportTransactionsService.java
│   └── adapter/                              
│       ├── in/                               
│       │   └── web/                            Controladores HTTP
│       │       ├── ReportController.java
│       │       ├── dto/                        Peticiones y respuestas JSON
│       │       │   ├── WeeklyReportResponse.java
│       │       │   ├── MonthlyReportResponse.java
│       │       │   └── CategoryReportResponse.java
│       │       └── mapper/                     DTO a Command, dominio a respuesta
│       └── out/                              
│           └── persistence/                    Repositorios R2DBC
│               └── R2dbcReportQuery.java
├── imports/                                    Importación de movimientos desde CSV o Excel
│   ├── domain/                                 ImportBatch, ImportRow, ImportColumn, RowValues, SourceTable, Texts
│   ├── application/
│   │   ├── port/in/                            ImportsUseCase, CleanUpImportsUseCase
│   │   ├── port/out/                           ImportParser, ImportRepository
│   │   └── service/                            ImportsService, RowInterpreter, ImportedTransactions
│   └── adapter/
│       ├── in/web/                             ImportController y DTOs
│       ├── in/job/                             ImportsCleanUpJob
│       ├── out/parser/                         DetectingImportParser, CsvReader, XlsxReader
│       └── out/persistence/                    R2dbcImportRepository
├── budgets/                                    Presupuestos por categoría
│   ├── domain/                                 Budget
│   ├── application/                            ManageBudgetsUseCase, BudgetRepository, BudgetsService
│   └── adapter/                                BudgetController, R2dbcBudgetRepository
└── audit/                                      Historial de cambios (se alimenta de EntityChangedEvent)
    ├── domain/                                 AuditEntry, AuditCursor
    ├── application/                            ListAuditQuery, RecordAuditEntryUseCase, AuditRepository, AuditService
    └── adapter/                                EntityChangedListener, AuditController, R2dbcAuditRepository
```

### G4.2 Qué es cada carpeta

| Carpeta (dentro de cada módulo) | Para qué sirve |
|---|---|
| `api` | Puerta pública del módulo: interfaces y eventos que **otros módulos** pueden usar. Todo lo demás es privado |
| `domain` | El negocio: entidades, objetos de valor y reglas. Java puro, sin Spring, sin Reactor, sin base de datos |
| `application/port/in` | Puertos de entrada: un interface por caso de uso. Los llaman los adaptadores de entrada |
| `application/port/out` | Puertos de salida: lo que el negocio necesita del exterior (guardar, leer, enviar correo). Los implementan los adaptadores de salida |
| `application/service` | Implementa los casos de uso: orquesta dominio y puertos de salida. No conoce HTTP ni SQL |
| `adapter/in/web` | Controladores WebFlux que implementan el contrato `openapi.yaml` y llaman a un caso de uso |
| `adapter/in/web/dto` | Peticiones y respuestas JSON, con validaciones |
| `adapter/in/web/mapper` | DTO a `Command` y dominio a respuesta |
| `adapter/in/job` | Tareas programadas (por ejemplo, generar los gastos recurrentes de cada día) |
| `adapter/out/persistence` | Repositorios R2DBC que implementan los puertos de salida (aquí vive todo el SQL) |
| `adapter/out/persistence/row` | Clases que reflejan filas de tablas. No son el dominio |
| `adapter/out/persistence/mapper` | Fila a dominio y dominio a fila |
| `adapter/out/mail` | Envío de correo: SMTP, o solo log en desarrollo |
| `adapter/out/security` | Hash de contraseñas y emisión de JWT |
| `adapter/out/storage` | Archivos fuera de la base de datos. Sin usar: las fotos van en PostgreSQL (ADR 0016) |
| `adapter/out/parser` | Lectura de archivos de importación (CSV) |

| Carpeta global | Para qué sirve |
|---|---|
| `shared/domain` | Kernel mínimo y sin Spring: `Money`, `WorkspaceId`, `DateRange`, errores base |
| `shared/application` | Puertos que usan varios módulos (publicar eventos, conocer al usuario actual) |
| `shared/web` | Manejo de errores (`ProblemDetail`), filtro de `X-Workspace-Id`, resolución de `Idempotency-Key` |
| `bootstrap` | Cableado y configuración transversal: seguridad, CORS, reloj. Es la única zona que conoce todo el sistema |

Más allá de `java/`:

```
src/main/resources/
├── application.yml                 configuración (la base y el correo se leen de variables de entorno)
├── static/openapi.yaml             contrato de la API, lo que muestra Swagger UI
└── db/migration/                   migraciones Flyway V1..V19 (se aplican al arrancar)
src/test/java/com/finanzas/
├── architecture/ArchitectureTest.java   reglas hexagonales y límites entre módulos
├── shared/domain/                  pruebas de Money y del kernel
└── <módulo>/…                      pruebas espejo de cada módulo (domain, service, adapters)
```

### G4.3 Módulos y qué resuelve cada uno

| Módulo | Responsabilidad | Fase |
|---|---|---|
| `identity` | Usuarios, sesión, espacios, roles, invitaciones, contraseñas | 1 y 8 |
| `ledger` | Cuentas, categorías, movimientos, tipos de cambio, estados de tarjeta. **Núcleo: no depende de ningún otro módulo** | 1 |
| `recurring` | Gastos e ingresos recurrentes | 2 |
| `installments` | Compras en cuotas | 3 |
| `projects` | Proyectos, áreas, trabajos y pagos | 4 |
| `savings` | Metas, ficha, aportes, proyecciones | 5 |
| `reports` | Reportes de solo lectura | 1 y 6 |
| `imports` | Importación CSV | 7 |
| `budgets` | Presupuestos por categoría | 7 |
| `audit` | Historial de cambios | 8 |

Nota: `budgets` y `audit` son módulos nuevos respecto a la primera versión del diseño; cuando crees `ArchitectureTest`, inclúyelos en la lista de módulos.

### G4.4 Cómo se hablan los módulos

- **Llamada directa por el `api`:** el módulo A inyecta una interfaz del paquete `api` del módulo B (por ejemplo `projects` usa `LedgerFacade` para crear el movimiento de un pago). Es lo más simple.
- **Eventos:** `ledger.api` publica `TransactionPostedEvent` mediante `DomainEventPublisher`; `audit` y otros módulos reaccionan sin que `ledger` los conozca.
- **Nunca** se importa el `domain`, `application` ni `adapter` de otro módulo, y `ledger` no depende de ningún otro módulo.
- En la base de datos, `transactions` tiene `project_id` con clave foránea (integridad), pero en el código `ledger` solo conoce un identificador `ProjectRef`.

### G4.5 Nombres

| Pieza | Convención | Ejemplo |
|---|---|---|
| Caso de uso (interfaz) | verbo + `UseCase`; consultas `...Query` | `CreateAccountUseCase`, `GetAccountBalancesQuery` |
| Entrada del caso de uso | `...Command` (dentro de la interfaz) | `CreateAccountCommand` |
| Implementación | nombre + `Service` | `CreateAccountService` |
| Puerto de salida | sustantivo del negocio, `...Repository` o `...Port` | `AccountRepository`, `SendEmailPort` |
| Adaptador de salida | tecnología + puerto | `R2dbcAccountRepository`, `SmtpEmailAdapter` |
| Controlador | recurso + `Controller` | `AccountController` |
| DTO | `...Request` / `...Response` | `AccountRequest` |
| Fila | `...Row` | `AccountRow` |

### G4.6 Tags del API y módulos: por qué no coinciden uno a uno

El contrato tiene **14 tags** y el código tiene **10 módulos** de negocio (más `shared` y `bootstrap`, que son las 12 carpetas que ves). No coinciden uno a uno y está bien, porque responden a preguntas distintas:

| | Pregunta que responde | Quién lo usa |
|---|---|---|
| **Tag** (OpenAPI) | ¿Qué recurso busco en la documentación? | Quien consume la API (frontend) |
| **Módulo** (carpeta) | ¿Dónde viven las reglas de negocio de esto? | Quien mantiene el código |

La relación es de **muchos tags a un módulo, nunca al revés**:

| Módulo | Tags que reúne |
|---|---|
| `identity` | Auth, Workspaces (espacios, miembros e invitaciones) |
| `ledger` | Accounts, Categories, Transactions, ExchangeRates |
| `recurring` | Recurring |
| `installments` | Installments |
| `projects` | Projects |
| `savings` | Savings |
| `budgets` | Budgets |
| `reports` | Reports |
| `imports` | Imports |
| `audit` | Audit |

Reglas para mantenerlo ordenado:

1. **Un tag pertenece a un solo módulo.** Ningún tag reparte sus endpoints entre dos carpetas. Cada tag declara su módulo en el contrato (`x-module`) y lo muestra en su descripción dentro de Swagger.
2. **Varios tags pueden vivir en un módulo** cuando son recursos del mismo contexto: `Auth` y `Workspaces` son parte de identidad; cuentas, categorías, movimientos y tipos de cambio son el libro mayor (`ledger`).
3. **Un controlador por recurso** dentro de `adapter/in/web` de su módulo (por ejemplo `AccountController` y `TransactionController` conviven en `ledger`).
4. **Los endpoints que tocan dinero pertenecen al módulo dueño del recurso**, no a `ledger`: pagar un proyecto (`/projects/{id}/payments`), aportar a una meta (`/savings/goals/{id}/contributions`) o pagar una cuota viven en `projects`, `savings` e `installments`, y crean el movimiento llamando al `api` de `ledger`.
5. **Al agregar un endpoint nuevo:** elige el tag por el recurso (qué buscaría el frontend) y el módulo por la regla de negocio (quién la mantiene).
6. No conviene unir tags para igualar las carpetas (un tag "Ledger" tendría más de 30 operaciones y Swagger sería difícil de recorrer), ni partir módulos para igualar los tags (se perdería la cohesión del dominio).

## G5. Recorrido de una petición y ejemplo guiado: "Crear cuenta"

Es la forma más rápida de ver cómo encajan las piezas. Seguimos `POST /api/v1/accounts` de punta a punta. El código es **didáctico**: está pensado para entender el patrón, y puede necesitar ajustes menores al compilarlo.

**El camino:** HTTP → `AccountController` (adapter.in.web) → `CreateAccountUseCase` (port.in) → `CreateAccountService` (service) → `Account` (domain) → `AccountRepository` (port.out) → `R2dbcAccountRepository` (adapter.out.persistence) → tabla `accounts`.

**1. Dominio** (`ledger/domain/AccountType.java` y `Account.java`): las reglas del negocio, sin framework.

```java
public enum AccountType { CASH, SAVINGS, CREDIT_CARD, CUSTOM }

public record Account(UUID id, WorkspaceId workspaceId, String name, AccountType type, Money openingBalance) {

  public Account {
    if (name == null || name.isBlank())
      throw new BusinessRuleException("ACCOUNT_NAME_REQUIRED", "La cuenta necesita un nombre");
    name = name.strip();
    if (name.length() > 80)
      throw new BusinessRuleException("ACCOUNT_NAME_TOO_LONG", "El nombre admite hasta 80 caracteres");
  }

  public static Account create(WorkspaceId workspaceId, String name, AccountType type, Money openingBalance) {
    return new Account(UUID.randomUUID(), workspaceId, name, type, openingBalance);
  }
}
```

**2. Puerto de entrada** (`ledger/application/port/in/CreateAccountUseCase.java`): lo que la aplicación sabe hacer.

```java
public interface CreateAccountUseCase {
  Mono<Account> create(CreateAccountCommand command);

  record CreateAccountCommand(WorkspaceId workspaceId, String name, AccountType type,
                              String currency, BigDecimal openingBalance) {}
}
```

**3. Puerto de salida** (`ledger/application/port/out/AccountRepository.java`): lo que el negocio necesita, dicho con palabras del negocio.

```java
public interface AccountRepository {
  Mono<Boolean> existsByName(WorkspaceId workspaceId, String name);
  Mono<Account> save(Account account);
}
```

**4. Caso de uso** (`ledger/application/service/CreateAccountService.java`): orquesta, no tiene SQL ni HTTP.

```java
@Service
class CreateAccountService implements CreateAccountUseCase {

  private final AccountRepository accounts;

  CreateAccountService(AccountRepository accounts) { this.accounts = accounts; }

  @Override
  public Mono<Account> create(CreateAccountCommand c) {
    return Mono.fromSupplier(() -> Account.create(c.workspaceId(), c.name(), c.type(),
                    new Money(c.openingBalance() == null ? BigDecimal.ZERO : c.openingBalance(),
                            Currency.getInstance(c.currency()))))
            .flatMap(account -> accounts.existsByName(account.workspaceId(), account.name())
                    .flatMap(taken -> taken
                            ? Mono.<Account>error(new BusinessRuleException("ACCOUNT_NAME_TAKEN",
                            "Ya existe una cuenta con ese nombre"))
                            : accounts.save(account)));
  }
}
```

**5. Adaptador de entrada** (`ledger/adapter/in/web/AccountController.java` y `dto/`): traduce HTTP a `Command` y vuelta.

```java
@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

  private final CreateAccountUseCase createAccount;

  AccountController(CreateAccountUseCase createAccount) { this.createAccount = createAccount; }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  Mono<AccountResponse> create(@RequestHeader("X-Workspace-Id") UUID workspaceId,
                               @Valid @RequestBody AccountRequest body) {
    return createAccount.create(new CreateAccountCommand(new WorkspaceId(workspaceId),
                    body.name(), body.type(), body.currency(), body.openingBalance()))
            .map(AccountResponse::from);
  }
}

record AccountRequest(@NotBlank String name, @NotNull AccountType type,
                      @NotBlank String currency, BigDecimal openingBalance) {}

record AccountResponse(UUID id, String name, AccountType type, String currency, BigDecimal openingBalance) {
  static AccountResponse from(Account a) {
    return new AccountResponse(a.id(), a.name(), a.type(),
            a.openingBalance().currency().getCurrencyCode(), a.openingBalance().amount());
  }
}
```

**6. Adaptador de salida** (`ledger/adapter/out/persistence/R2dbcAccountRepository.java`): aquí, y solo aquí, vive el SQL.

```java
@Repository
class R2dbcAccountRepository implements AccountRepository {

  private final DatabaseClient db;

  R2dbcAccountRepository(DatabaseClient db) { this.db = db; }

  @Override
  public Mono<Boolean> existsByName(WorkspaceId ws, String name) {
    return db.sql("SELECT 1 FROM accounts WHERE workspace_id = :ws AND lower(name) = lower(:name) AND deleted_at IS NULL")
            .bind("ws", ws.value()).bind("name", name)
            .fetch().first().hasElement();
  }

  @Override
  public Mono<Account> save(Account a) {
    return db.sql("INSERT INTO accounts (id, workspace_id, name, type, currency, opening_balance) "
                    + "VALUES (:id, :ws, :name, :type, :cur, :ob)")
            .bind("id", a.id()).bind("ws", a.workspaceId().value()).bind("name", a.name())
            .bind("type", a.type().name()).bind("cur", a.openingBalance().currency().getCurrencyCode())
            .bind("ob", a.openingBalance().amount())
            .fetch().rowsUpdated().thenReturn(a);
  }
}
```

Fíjate en lo que **no** pasó: el dominio no importó Spring; el servicio no vio una sola línea de SQL; el controlador no tomó ninguna decisión de negocio. Si mañana la cuenta se crea también desde un job o desde una importación, reutilizas `CreateAccountUseCase` sin copiar nada.

**Ejercicio sugerido:** implementa el siguiente caso de uso por tu cuenta, `RegisterTransactionUseCase`, siguiendo el mismo recorrido: primero las reglas en `Transaction` (monto mayor que cero, transferencia a otra cuenta, categoría obligatoria en ingresos y egresos), luego `Command`, puertos, servicio, controlador y repositorio.

## G6. Cómo se prueba cada capa

| Capa | Cómo | Necesita Spring o BD |
|---|---|---|
| `domain` | Pruebas unitarias directas | No |
| `application.service` | El servicio con repositorios **en memoria** (fakes) y `StepVerifier` | No |
| `adapter.out.persistence` | Contra PostgreSQL real (Testcontainers) | Sí |
| `adapter.in.web` | `WebTestClient` con el caso de uso simulado | Parcial |
| Arquitectura | ArchUnit | No |

```java
// domain: sin Spring ni base de datos
class AccountTest {
  @Test
  void rechaza_nombre_vacio() {
    assertThatThrownBy(() -> Account.create(new WorkspaceId(UUID.randomUUID()), "  ",
            AccountType.CASH, Money.zero(Currency.getInstance("PEN"))))
            .isInstanceOf(BusinessRuleException.class);
  }
}

// servicio con un repositorio en memoria
class InMemoryAccountRepository implements AccountRepository {
  private final List<Account> saved = new ArrayList<>();
  public Mono<Boolean> existsByName(WorkspaceId ws, String name) {
    return Mono.just(saved.stream().anyMatch(a -> a.workspaceId().equals(ws) && a.name().equalsIgnoreCase(name)));
  }
  public Mono<Account> save(Account a) { saved.add(a); return Mono.just(a); }
}

class CreateAccountServiceTest {
  private final CreateAccountService service = new CreateAccountService(new InMemoryAccountRepository());
  private final WorkspaceId ws = new WorkspaceId(UUID.randomUUID());

  @Test
  void no_permite_dos_cuentas_con_el_mismo_nombre() {
    var cmd = new CreateAccountCommand(ws, "Mi efectivo", AccountType.CASH, "PEN", BigDecimal.ZERO);
    StepVerifier.create(service.create(cmd).then(service.create(cmd)))
            .expectError(BusinessRuleException.class).verify();
  }
}
```

Las reglas de arquitectura (el dominio no usa Spring, la aplicación no conoce adaptadores, un módulo solo usa el `api` de otro) están en la sección 11.8. Agrega `src/test/resources/archunit.properties` con `archRule.failOnEmptyShould=false` mientras haya módulos vacíos.

## G7. Preguntas frecuentes

**¿Es demasiado para una app personal?** Es más estructura de la necesaria al inicio, y es una decisión consciente: el objetivo incluye aprender y que el sistema crezca sin volverse inmanejable. Relaja donde sobra (módulo `reports`, CRUD triviales), pero conserva la regla de dependencia.

**¿Dónde pongo las anotaciones `@Transactional` o el `TransactionalOperator`?** En la capa de aplicación (el servicio): un caso de uso, una transacción.

**¿El caso de uso devuelve el dominio o un DTO?** Devuelve dominio (o un objeto de lectura para consultas). El controlador lo convierte a DTO. Así el mismo caso de uso sirve a HTTP, a un job o a otro módulo.

**¿Y las consultas de lectura complejas (reportes)?** Usan un puerto de consulta (`ReportQueryPort`) cuyo adaptador ejecuta SQL directo y devuelve objetos de lectura; no pasan por el dominio rico.

**¿Qué pasa con la seguridad (JWT, roles)?** El filtro y la configuración viven en `bootstrap` y `shared.web`; el hash de contraseñas y la emisión de tokens son adaptadores de salida de `identity`; la regla "solo el dueño puede invitar" es una regla de negocio del caso de uso.

**¿Cuándo agrego un puerto nuevo?** Cuando el caso de uso necesita algo del exterior que aún no tiene (otra tabla, un servicio externo). Primero escribe el puerto con el lenguaje del negocio; después el adaptador.

## G8. Trazabilidad: `X-Request-Id`, logs y auditoría

**Objetivo:** que cualquier error se pueda reconstruir de punta a punta. Cada petición lleva un identificador (UUID) que aparece en **todo** lo que ocurre por ella: la cabecera de la respuesta, el cuerpo de los errores, cada línea de log (trace, debug, info, warn o error) y el registro de auditoría. Con ese UUID buscas y ves la historia completa.

Ejemplo de identificador: `X-Request-Id: 7f3b2c10-1234-4567-8901-abcdef123456`.

### G8.1 Reglas

| Regla | Detalle |
|---|---|
| Entrada | El cliente envía `X-Request-Id` (UUID). El frontend genera uno por petición (`crypto.randomUUID()`) |
| Si falta o es inválido | El servidor genera uno. Solo se acepta un UUID válido: así nadie puede inyectar texto raro en los logs |
| Salida | **Siempre** se devuelve en la cabecera `X-Request-Id` de la respuesta, también en errores 401, 403, 404 y 500 |
| Errores | El `ProblemDetail` incluye `requestId`; el frontend lo muestra como "código de soporte" |
| Logs | Todas las líneas de esa petición llevan el id (vía MDC) |
| Auditoría | `audit_log.request_id` (columna agregada a la base) une cada cambio con sus logs |
| Contrato | `X-Request-Id` está declarado como parámetro opcional en los 118 endpoints y como cabecera en todas las respuestas |

### G8.2 Piezas (carpeta `shared/web` y `bootstrap`)

| Clase | Qué hace |
|---|---|
| `RequestIdFilter` (`WebFilter`, orden más alto) | Lee o genera el id, lo guarda en el `exchange`, lo pone en la cabecera de respuesta y lo escribe en el contexto de Reactor. Corre antes que la seguridad para que incluso un 401 lleve el id |
| `RequestIdContext` (`shared/web`) | Constantes del id y `installMdcPropagation()`: registra el id en el MDC y activa la propagación automática de contexto de Reactor (el MDC es por hilo y WebFlux cambia de hilo). Se llama desde `main` antes de arrancar Spring |
| `AccessLogFilter` | Una línea INFO por petición al terminar: método, ruta sin query, estado, duración, usuario y espacio |
| `GlobalExceptionHandler` | Agrega `requestId` a cada `ProblemDetail`; los errores inesperados responden 500 genérico (sin trazas) con el id |

```java
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter implements WebFilter {

  static final String HEADER = "X-Request-Id";
  static final String KEY = "requestId";

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String incoming = exchange.getRequest().getHeaders().getFirst(HEADER);
    String requestId = isUuid(incoming) ? incoming : UUID.randomUUID().toString();
    exchange.getAttributes().put(KEY, requestId);
    exchange.getResponse().getHeaders().set(HEADER, requestId);
    return chain.filter(exchange).contextWrite(ctx -> ctx.put(KEY, requestId));
  }

  private static boolean isUuid(String v) {
    if (v == null || v.length() != 36) return false;
    try { UUID.fromString(v); return true; } catch (IllegalArgumentException e) { return false; }
  }
}
```

```java
// En FinanzasApiApplication.main, antes de SpringApplication.run(...):
ContextRegistry.getInstance().registerThreadLocalAccessor("requestId",
                                                                  () -> MDC.get("requestId"), v -> MDC.put("requestId", v), () -> MDC.remove("requestId"));
        Hooks.enableAutomaticContextPropagation();
```

Requiere la dependencia `io.micrometer:context-propagation` (ya está en el bloque de Gradle de la sección G2). El código es didáctico: verifica en el primer arranque que el id aparece en los logs de los servicios y repositorios, no solo en el filtro.

### G8.3 Formato de log

En `application.yml`:

```yaml
logging:
  pattern:
    level: "%5p [%X{requestId:-sin-id}]"
```

Resultado:

```
2026-12-06T10:15:00.123Z  INFO [7f3b2c10-1234-4567-8901-abcdef123456] 4821 --- [ctor-http-nio-3] c.f.l.a.service.RegisterTransactionService : Movimiento registrado id=9a1c... tipo=EXPENSE workspace=5d02...
2026-12-06T10:15:00.131Z  INFO [7f3b2c10-1234-4567-8901-abcdef123456] 4821 --- [ctor-http-nio-3] c.f.shared.web.AccessLogFilter            : POST /api/v1/transactions -> 201 en 38 ms user=3e77... ws=5d02...
```

Depurar un error es: copiar el `requestId` del mensaje de error del frontend y buscarlo, por ejemplo `grep 7f3b2c10-1234-4567-8901-abcdef123456 app.log`. Más adelante, con logs en JSON y un agregador (Loki, ELK), el mismo campo es un filtro.

### G8.4 Qué registrar y qué nunca

| Nivel | Qué | Ejemplo |
|---|---|---|
| `ERROR` | Fallos inesperados (5xx) con la excepción completa y el `requestId` | Error al guardar en la base |
| `WARN` | Reglas de negocio incumplidas repetidas, intentos sospechosos, 401 y 403 | Login fallido, espacio ajeno |
| `INFO` | La línea de acceso y los hechos de negocio importantes | Movimiento registrado, invitación enviada, login correcto |
| `DEBUG` | Detalle para depurar: parámetros ya resumidos, decisiones del caso de uso, SQL | Apagado por defecto |
| `TRACE` | Muy detallado y puntual | Casi nunca |

Datos útiles en cada línea de negocio: `requestId`, `userId`, `workspaceId`, nombre del caso de uso, identificadores de lo creado y resultado.

**Nunca registrar:** contraseñas, tokens (JWT, refresh, invitación, recuperación), la cabecera `Authorization`, cuerpos completos de peticiones, ni correos completos (enmascararlos). El `requestId` es seguro de mostrar al usuario; los datos de arriba no.

**Más adelante:** si el sistema llegara a distribuirse, se puede sumar el estándar W3C `traceparent` (Micrometer Tracing y OpenTelemetry); `X-Request-Id` se mantiene como código de soporte para el usuario.

### G8.5 JWT global

La autenticación es **global por defecto**: la configuración de seguridad exige un JWT válido en todas las rutas y solo declara públicas las necesarias. Ese es el comportamiento seguro: si olvidas protegerlas, quedan protegidas.

```java
http.authorizeExchange(ex -> ex
        .pathMatchers(HttpMethod.POST,
                "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/refresh",
                        "/api/v1/auth/forgot-password", "/api/v1/auth/reset-password",
                        "/api/v1/invitations/preview", "/api/v1/invitations/decline").permitAll()
        .pathMatchers("/actuator/health/liveness", "/actuator/health/readiness", "/swagger-ui.html", "/swagger-ui/**",
                              "/openapi.yaml", "/v3/api-docs/**", "/webjars/**").permitAll()
        .anyExchange().authenticated());
```

Se agrega en la fase 1 junto con `spring-boot-starter-security` y la validación del JWT. Después del JWT, el filtro de espacio resuelve `X-Workspace-Id` contra las membresías y cada caso de uso valida el rol.

## G9. Tokens de invitación y de recuperación: siempre en el cuerpo

**Decisión:** los tokens nunca viajan en la ruta ni en la query. `POST /invitations/preview`, `/invitations/accept` y `/invitations/decline` reciben `{ "token": "..." }` en el cuerpo; `/auth/reset-password` ya lo hacía.

**Por qué:** las URL quedan en los logs de acceso, en proxies, en el historial del navegador y en la cabecera `Referer`; el cuerpo no. Es la misma razón por la que el `Authorization` va en cabecera.

**El enlace del correo (o de WhatsApp)** lleva el token en el **fragmento**: `https://app/invitations#token=XYZ`. El navegador no envía el fragmento al servidor, así que tampoco aparece en logs. El frontend lo lee, lo manda en el cuerpo de la petición y limpia la URL con `history.replaceState`. Además se sirve con `Referrer-Policy: no-referrer`.

**Qué más protege la invitación** (capas, ninguna depende de la ruta):

| Capa | Detalle |
|---|---|
| Token aleatorio y largo | Mínimo 256 bits de aleatoriedad |
| Guardado como hash | En la base solo se guarda el hash (`token_hash`) |
| Un solo uso y caducidad | Vence a los 7 días; se invalida al aceptarse o al revocarse |
| **Atado al correo invitado** | Aceptar exige sesión con el **mismo correo** de la invitación (si no, 403). Quien intercepte el token no puede usarlo sin ser dueño de esa cuenta |
| Respuestas genéricas | Token inexistente, vencido o revocado responden igual (404) |
| Límite de intentos | Rate limiting en `preview`, `accept` y recuperación de contraseña |

## G10. Plan de implementación por pasos

Cada paso es **una rama, varios commits pequeños y un merge a `main`** cuando el build y las pruebas pasan. Se implementa siguiendo el contrato `openapi.yaml`, de modo que al terminar cada paso los endpoints correspondientes funcionan con "Try it out" en Swagger. El orden respeta las dependencias: cada módulo solo necesita lo que ya existe.

| Paso | Módulo | Alcance | Endpoints | Se puede probar |
|---|---|---|---|---|
| **0** | `shared`, `bootstrap` | Fundación: kernel compartido (`Money`, ids, errores), `X-Request-Id`, log de acceso, `ProblemDetail`, ArchUnit, configuración completa | ninguno | Cabecera `X-Request-Id`, logs con el id, pruebas verdes |
| **1** | `identity` (Auth) | Registro, login, refresh con rotación, logout, recuperar y cambiar contraseña, `/me`. Seguridad **global** con JWT (`SecurityConfig`), hash de contraseñas, puerto `SendEmailPort` con adaptador de log | 8 | Registrarte, entrar, autorizar en Swagger y llamar a `/me` |
| **2** | `identity` (Workspaces) | Espacios, ajustes, miembros y roles, invitaciones (correo, WhatsApp, enlace), filtro de `X-Workspace-Id` y chequeo de rol, adaptador SMTP | 14 | Crear un segundo espacio, invitar y aceptar con otro usuario |
| **3** | `ledger` (A) | Cuentas, estados de cuenta de tarjeta, categorías (con las categorías iniciales al crear un espacio) | 8 + 4 | Crear cuentas y categorías propias |
| **4** | `ledger` (B) | Movimientos (alta, edición, borrado lógico, confirmar `PLANNED`), idempotencia, monedas y tipo de cambio, saldos por cuenta, eventos de dominio | 6 + 2 | Registrar un gasto, ver el saldo, reintentar con la misma `Idempotency-Key` |
| **5** | `reports` (A) | Reporte semanal y mensual respetando el criterio de tarjetas | 2 | Datos de las pantallas Resumen y Semana |
| **6** | `recurring` | Reglas recurrentes y el job diario idempotente | 4 | Una regla genera su movimiento del mes |
| **7** | `installments` | Planes de cuotas, cronograma (la última absorbe el resto), pago de cuota | 5 | Crear 3,400 en 6 cuotas y pagar una |
| **8** | `projects` | Proyectos, áreas, trabajos, pagos y pagos programados, resumen con estados derivados | 14 | Pago de proyecto que aparece también como movimiento |
| **9** | `savings` | Metas, ficha, lugares, rubros, aportes, progreso, proyección y opciones por plazo, foto | 23 | Simulador y opciones por plazo |
| **10** | `reports` (B) | Por categoría, ahorro neto, compromisos, compras con tarjeta por categoría, exportar CSV | 5 | Pantalla Reportes |
| **11** | `budgets`, `imports` | Presupuestos por categoría; importación CSV con previsualización y deshacer | 3 + 4 | Importar un CSV |
| **12** | `audit` | Historial de cambios alimentado por eventos, con `request_id` | 1 | Listar el historial y buscar un `requestId` |

**Estado:** paso 0 hecho y subido al repositorio; paso 1 entregado (ver G11), pendiente de tu verificación; siguiente: paso 2.

**Definición de terminado de cada paso:**

1. Reglas de negocio en el dominio con pruebas unitarias (sin Spring ni base de datos).
2. Casos de uso probados con repositorios en memoria y `StepVerifier`.
3. Adaptadores de persistencia probados contra PostgreSQL real (agregar Testcontainers cuando llegue el primer repositorio).
4. Controladores fieles al contrato (mismas rutas, campos, códigos de estado y errores); los errores de negocio usan los `code` del catálogo (sección 8 de `02-API.md`).
5. `./gradlew test` en verde, incluido `ArchitectureTest`.
6. Los logs de cada caso de uso llevan el `requestId`; nada sensible en los logs.
7. Documento `03-BACK.md` actualizado (estado y decisiones) y commit con mensaje convencional.

**Cómo trabajar cada paso:** crear la rama (`feat/paso-1-auth`), hacer commits pequeños (`feat(identity): registro de usuario`, `test(identity): ...`), abrir el merge a `main` al terminar. Al cerrar un paso, cuéntame el resultado (o pega el error) y entrego el siguiente listo para copiar al repo.

## G11. Paso 1 implementado: autenticación

**Estado:** entregado en el paquete `paso-1-autenticacion.zip`. Cubre los 8 endpoints del tag Auth del contrato (`register`, `login`, `refresh`, `logout`, `forgot-password`, `reset-password`, `change-password`, `me`) y la seguridad global con JWT. Lo que no existe todavía (pasos siguientes): espacios, miembros e invitaciones (paso 2), el filtro de `X-Workspace-Id` y las categorías iniciales del espacio (pasos 2 y 3).

### G11.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Token de acceso | JWT **RS256** (RSA 2048) de vida corta (15 min): `sub` = id del usuario, `sid` = id de la sesión, `email`, `iss` = `finanzas-api`, `iat`, `exp`, `jti`; el encabezado lleva el `kid` de la clave. Se firma con la clave privada (`NimbusJwtEncoder`) y se valida con la pública (`NimbusReactiveJwtDecoder`): firma, emisor, vencimiento **y que la sesión siga vigente** |
| Refresh token | Opaco, aleatorio de 256 bits (Base64 URL). En la base solo se guarda su **SHA-256** (un hash para buscarlo; no es cifrado ni firma). Dura 30 días. **Rota**: cada uso lo anula y entrega uno nuevo (`replaced_by`). Su id es la **sesión** del access token |
| Reutilización | Si un refresh token ya rotado vuelve a presentarse, se considera copiado y se **anulan todas las sesiones** del usuario. Excepción: repetir la última renovación en los 60 s siguientes, por si la respuesta se perdió (G29) |
| **Access token revocable** | Cada access token lleva `sid` (el refresh token con el que nació) y en cada petición se comprueba que esa sesión no esté anulada (`SELECT … FROM refresh_tokens WHERE id = :sid AND revoked_at IS NULL`, por clave primaria). Al **renovar**, **cerrar sesión**, **cambiar o restablecer la contraseña** o detectar **reutilización**, el access token anterior deja de servir **de inmediato**, sin esperar los 15 minutos. Cuesta una consulta indexada por petición autenticada |
| Contraseñas | `DelegatingPasswordEncoder` (hoy bcrypt; el hash guarda su prefijo y se puede migrar a otro algoritmo). De 8 caracteres a 72 bytes. El cálculo corre en `boundedElastic` para no frenar el hilo reactivo |
| Inicio de sesión | Respuesta idéntica si el correo no existe o la contraseña es incorrecta, y se compara contra un hash de relleno para que tarde lo mismo. Tras 5 fallos seguidos (por correo) bloquea 15 minutos (429). El contador es **en memoria**: sirve para una instancia |
| Recuperación | `forgot-password` responde siempre 202. El enlace (`{frontend}/reset-password#token=…`) vale 15 minutos y se usa una vez; el token va en el cuerpo de `reset-password`. Al restablecer o cambiar la contraseña se anulan todos los refresh tokens |
| Registro | En una sola transacción: usuario, espacio propio «Mis finanzas» (moneda y zona del body, o `PEN` y `America/Lima` por defecto) y membresía `OWNER`; abre sesión. Con `createWorkspace: false`, sin espacio (ADR 0036) |
| Correo | Puerto `SendEmailPort`. Con `app.mail.enabled=false` (por defecto) `LoggingEmailAdapter` escribe el correo en el log (`[CORREO SIMULADO]`, con el enlace); con `true`, `SmtpEmailAdapter` envía por SMTP. **Nunca dejar `false` en producción** |
| Seguridad global | `SecurityConfig`: todo exige JWT salvo 7 rutas públicas POST (`register`, `login`, `refresh`, `forgot-password`, `reset-password`, `invitations/preview`, `invitations/decline`) y las de salud y Swagger. Sin estado (sin sesión ni CSRF). Los 401 y 403 salen como `problem+json` con `requestId` |
| Transacciones | Puerto `TransactionRunner` (en `shared.application`) con adaptador `R2dbcTransactionRunner` en `bootstrap` |

### G11.2 Clases (módulo `identity`)

| Capa | Clases |
|---|---|
| `domain` | `User`, `Workspace`, `Membership`, `RefreshToken`, `PasswordResetToken`, `EmailAddress` (normaliza), `PasswordPolicy`, enums `Role`, `WeekStart`, `CardAccountingMode`, `ModuleName` |
| `application/port/in` | `RegisterUserUseCase`, `LoginUseCase`, `RefreshSessionUseCase`, `LogoutUseCase`, `ForgotPasswordUseCase`, `ResetPasswordUseCase`, `ChangePasswordUseCase`, `GetCurrentUserQuery`, `AuthSession`, `UserView` |
| `application/port/out` | `UserRepository`, `WorkspaceRepository`, `MembershipRepository`, `RefreshTokenRepository`, `PasswordResetTokenRepository`, `PasswordHasher`, `TokenIssuer`, `OpaqueTokens`, `SendEmailPort`, `LoginAttemptTracker` |
| `application/service` | Un servicio por caso de uso y `SessionIssuer` (abre sesión: access + refresh) |
| `adapter/in/web` | `AuthController`, DTOs y `AuthWebMapper` |
| `adapter/out/persistence` | `R2dbcUserRepository`, `R2dbcWorkspaceRepository`, `R2dbcMembershipRepository`, `R2dbcRefreshTokenRepository`, `R2dbcPasswordResetTokenRepository` |
| `adapter/out/security` | `DelegatingPasswordHasher`, `SecureRandomOpaqueTokens`, `JwtTokenIssuer`, `InMemoryLoginAttemptTracker` |
| `adapter/out/mail` | `LoggingEmailAdapter`, `SmtpEmailAdapter` |

En `shared` se agregaron `ValidationException` (400), `TooManyRequestsException` (429), `Masks` (enmascara correos en logs), `TransactionRunner` y `ProblemJsonWriter`; `GlobalExceptionHandler` maneja los dos errores nuevos.

### G11.3 Configuración (`application.yaml`, prefijo `app.identity`)

`jwt-private-key-location` y `jwt-public-key-location` (archivos PEM; variables `JWT_PRIVATE_KEY_LOCATION` y `JWT_PUBLIC_KEY_LOCATION`), `jwt-generate-keys-if-missing` (`JWT_GENERATE_KEYS_IF_MISSING`, solo desarrollo), `jwt-issuer`, `access-token-ttl` (15m), `refresh-token-ttl` (30d), `reset-token-ttl` (1h), `default-base-currency`, `default-timezone`, `max-login-attempts` (5), `lock-duration` (15m), `frontend-url`. Correo: `app.mail.enabled` (`MAIL_ENABLED`) y `app.mail.from`.

### G11.4 Pendiente de este módulo

Límite de pedidos en `forgot-password` y `reset-password`; contador de intentos compartido si hay más de una instancia; HTML en los correos; verificación de correo; caché corta de la comprobación de sesión si el volumen lo pide; rotación de claves JWT con un endpoint JWKS.

### G11.5 Paso 1b: RS256 y sesiones revocables

**Claves.** El JWT se firma con RS256: la clave **privada** firma y solo la conoce el backend; la **pública** verifica y se puede compartir. Formatos: privada PKCS#8 (`-----BEGIN PRIVATE KEY-----`) y pública X.509 (`-----BEGIN PUBLIC KEY-----`), de 2048 bits o más.

- **Desarrollo:** si los archivos (`keys/jwt-private.pem` y `keys/jwt-public.pem`) no existen y `jwt-generate-keys-if-missing` es `true`, el API los **genera solo** al arrancar y avisa en el log. `keys/` y `*.pem` están en `.gitignore`.
- **Manual (opcional):**
  ```bash
  openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/jwt-private.pem
  openssl rsa -pubout -in keys/jwt-private.pem -out keys/jwt-public.pem
  ```
- **Producción:** claves de tus secretos montadas como archivos, `JWT_PRIVATE_KEY_LOCATION`, `JWT_PUBLIC_KEY_LOCATION` y `JWT_GENERATE_KEYS_IF_MISSING=false`. Si faltan o no son un par válido, el API **no arranca**.
- **Rotación futura:** cada token lleva el `kid` (huella de la pública); se podrá publicar un endpoint JWKS y aceptar dos claves a la vez.

**Qué es SHA-256 aquí y qué no.** El refresh token y el token de recuperación se guardan como **hash SHA-256** solo para buscarlos sin guardar el token en claro; no es la firma del JWT. La firma del JWT es **RS256** (RSA con SHA-256).

**Por qué la revocación consulta la base.** Un JWT es sin estado: una vez emitido, solo su vencimiento lo invalida. Para anularlo antes hay que guardar algún estado; se eligió ligar cada access token a su sesión (el refresh token) y comprobarla por clave primaria en cada petición.

### G11.6 Cómo se comportan las sesiones

- **Registrarse e iniciar sesión crean una sesión nueva** (un refresh token nuevo). Cada sesión es independiente: una persona puede tener varias a la vez (celular, laptop), cada una con su access token y su refresh token. Renovar o cerrar una sesión solo afecta a esa; cambiar o restablecer la contraseña cierra **todas**.
- **Tras registrarse, la persona ya está dentro:** la respuesta trae los tokens y el `user`, así que el frontend entra a la app **sin pasar por el login**. `GET /me` se usa al **abrir la app** con tokens guardados (recargar el usuario) y cuando se necesita refrescar el perfil.
- **Iniciar sesión estando ya con una sesión abierta** en el mismo navegador abre una segunda sesión. El frontend debe llamar a `POST /auth/logout` con el refresh token anterior (anula esa sesión y su access token) y guardar los nuevos. Si no lo hace, la sesión anterior queda viva: su access token vence solo a los 15 minutos y su refresh token a los 30 días o al cerrarla.
- **Futuro (paso 13):** listar las sesiones activas, «cerrar sesión en otros dispositivos» y limitar su cantidad (por ejemplo 5, anulando la más antigua).

## G12. Paso 2 implementado: espacios, miembros e invitaciones

**Estado:** entregado en el paquete `paso-2-espacios-miembros-invitaciones.zip`. Cubre los 14 endpoints de los tags Workspaces, Members e Invitations del contrato y el filtro del espacio activo (`X-Workspace-Id`) que protegerá todos los endpoints de negocio de los pasos 3 en adelante. Verificación: ver el `PASO-2-LEEME.md` del paquete (lo ejecutado y lo que solo se valida en tu entorno).

### G12.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Permiso por espacio | Dos caminos. **Endpoints de negocio** (`/accounts`, `/transactions`…): el `WorkspaceResolverFilter` lee `X-Workspace-Id`, comprueba la membresía y deja un `WorkspaceAccess(workspaceId, userId, role)` en el exchange y en el contexto de Reactor; el controlador lo recibe con `@CurrentWorkspace`. **Endpoints `/workspaces/{id}/…`**: el espacio va en la ruta, no se aplica el filtro y cada caso de uso comprueba membresía y rol con `WorkspaceAccessService.require` |
| Filtro | `@Order(-50)` (Spring Security corre en `-100`, así que el usuario ya está autenticado). Sin cabecera o con una que no es UUID: 400 `WORKSPACE_HEADER_REQUIRED`; sin membresía: 403 `NOT_A_MEMBER`; sin sesión en una ruta de negocio: 401. Como un `WebFilter` queda fuera del `@RestControllerAdvice`, escribe él mismo el `problem+json`. No se aplica a `/workspaces/**`, `/me/**`, `/invitations/**`, `/auth/**` ni a lo que no esté bajo `/api/v1/`. Anota `userId` y `workspaceId` para el log de acceso |
| Guardia de roles | `RoleGuard.require(access, WorkspaceRole.EDITOR)` → 403 `ROLE_INSUFFICIENT`. Jerarquía `OWNER ≥ EDITOR ≥ VIEWER`. Vive en `identity.api` (ver G12.4) |
| Crear espacio | Una transacción: espacio + membresía `OWNER`. `WorkspaceCreatedEvent` se publica **después de confirmar** (si se publicara antes, un oyente que escriba con otra conexión —las categorías del paso 3— chocaría con las claves foráneas). El registro publica el mismo evento para el espacio propio. Un fallo del oyente se registra en el log y **no deshace** lo creado |
| Ajustes | `PUT …/settings` solo cambia lo enviado. Cambiar la moneda base no recalcula nada. Primero se comprueba el permiso y después se valida el cuerpo |
| Miembros | El dueño no se cambia ni se quita (422). Solo se asigna `EDITOR` o `VIEWER`. Quitar a alguien le cierra el acceso de inmediato (la membresía se consulta en cada petición). Un miembro de otro espacio responde `MEMBER_NOT_FOUND` |
| Invitar | Token opaco de 256 bits, guardado como SHA-256, vigencia de 7 días (`Invitation.VALIDITY`). El enlace `{frontend}/invitations#token=…` se devuelve **solo al crear**. El correo sale después de guardar; si el envío falla, la invitación queda creada y el dueño puede compartir el enlace. Si el correo ya es miembro: 409 `ALREADY_MEMBER`; si hay una pendiente (sin aceptar, sin revocar y sin vencer): 409 `INVITATION_PENDING`; una vencida o revocada no impide invitar de nuevo |
| Aceptar | Exige sesión **con el mismo correo** (403 `INVITATION_EMAIL_MISMATCH`, y la invitación sigue válida). En una transacción: se consume la invitación con `UPDATE … WHERE accepted_at IS NULL AND revoked_at IS NULL AND expires_at > now` (si afecta 0 filas, alguien la usó antes → 404) y se crea la membresía. Dos aceptaciones simultáneas no pueden ganar las dos. Si ya es miembro: 409 `ALREADY_MEMBER` y la invitación no se consume |
| Rechazar | Público, solo con el token. No existe columna de rechazo: se registra como **revocada** (`revoked_at`) |
| Revocar | Solo una invitación **pendiente** del espacio; si no existe, es de otro espacio o ya no está pendiente: 404 `NOT_FOUND` |
| Token inválido | Inexistente, vencido, usado, revocado o rechazado: siempre el mismo 404 `TOKEN_INVALID_OR_EXPIRED` |

### G12.2 Clases nuevas y cambiadas

| Capa | Clases |
|---|---|
| `identity.api` | `WorkspaceAccess`, `WorkspaceRole`, `RoleGuard`, `WorkspaceAccessResolver`, `WorkspaceCreatedEvent` |
| `domain` | Nuevas: `Invitation`, `Member`. Ampliadas: `Workspace` (`create`, `withSettings`), `Role` (`isAssignable`, `parseAssignable`) |
| `application/port/in` | `CreateWorkspaceUseCase`, `UpdateWorkspaceSettingsUseCase`, `ListWorkspacesQuery`, `GetWorkspaceQuery`, `ManageMembersUseCase`, `InviteMemberUseCase`, `ManageInvitationsUseCase`, `PreviewInvitationQuery`, `AcceptInvitationUseCase`, `DeclineInvitationUseCase`, `ListMyInvitationsQuery`, `WorkspaceView`, `InvitationView`, `InvitationPreviewView` |
| `application/port/out` | Nuevo: `InvitationRepository`. Ampliados: `WorkspaceRepository` (leer, actualizar, listar por miembro), `MembershipRepository` (buscar, listar miembros, cambiar rol, quitar, ¿miembro por correo?) |
| `application/service` | Un servicio por caso de uso, más `WorkspaceAccessService` (implementa `WorkspaceAccessResolver` y ofrece `require`), `InvitationLookup`, `WorkspaceInputs`, `WorkspaceEvents`. `RegisterUserService` ahora publica `WorkspaceCreatedEvent` |
| `adapter/in/web` | `WorkspaceController`, `InvitationController`, DTOs y `WorkspaceWebMapper` |
| `adapter/out/persistence` | Nuevo: `R2dbcInvitationRepository`. Ampliados: `R2dbcWorkspaceRepository`, `R2dbcMembershipRepository` |
| `shared.web` | `WorkspaceResolverFilter`, `@CurrentWorkspace`, `CurrentWorkspaceArgumentResolver`, `WorkspaceAccessContext` |
| `bootstrap` | `WebFluxConfig` (registra `@CurrentWorkspace`) |

### G12.3 Cómo usarlo desde un módulo de negocio (paso 3 en adelante)

```java
@GetMapping("/accounts")
Flux<AccountResponse> list(@CurrentWorkspace WorkspaceAccess access) {
    return listAccounts.list(access);            // el caso de uso usa access.workspaceId(); nunca un id del cliente
}

// en el caso de uso de escritura:
RoleGuard.require(access, WorkspaceRole.EDITOR);  // 403 ROLE_INSUFFICIENT si es VIEWER
```

### G12.4 Desviaciones respecto al plan y límites conocidos

- **`RoleGuard` y el rol viven en `identity.api`, no en `shared.domain`.** El plan lo ubicaba en `shared.domain` con `Role.EDITOR`, pero `Role` es del dominio de `identity` y otros módulos no pueden verlo (ArchUnit). `identity.api` expone `WorkspaceRole` (misma jerarquía) y `RoleGuard`. `shared.web` ya depende de `identity.api` por el filtro, así que no se añade ninguna dependencia nueva.
- **`GET /me/invitations` es informativo (decisión tomada).** No trae `id` ni token (en la base solo existe el hash), así que la invitación se acepta o rechaza **siempre con el enlace** (`/invitations/accept` y `/decline`). No se añadieron endpoints para aceptar por `id`: las pantallas solo contemplan el flujo por enlace («Te invitaron» y «Únete a Hogar»), un segundo camino duplicaría superficie y pruebas sin ninguna pantalla que lo use, y el flujo por enlace ya cubre a quien tiene cuenta (inicia sesión, abre el enlace y acepta) y a quien no (se registra con el correo de la invitación). El listado sirve para avisar «tienes una invitación pendiente». Se corrigió el texto del contrato que prometía aceptar desde la app.
- **`sendEmail` en `POST …/invitations` (opcional, por defecto `true`).** La pantalla «Invitar» ofrece correo, WhatsApp o copiar enlace; con `sendEmail: false` se crea la invitación y se devuelve el enlace sin enviar correo. Cambio aditivo y compatible: sin el campo todo se comporta como antes.
- **Carrera al invitar:** dos invitaciones simultáneas al mismo correo podrían crear dos pendientes (no hay índice único parcial porque «pendiente» depende de la hora). Resuelto en el paso 13 con un índice único (V10).
- **Rechazo = revocación:** no se distingue en la base quién anuló la invitación.
- **Tras el cambio de rol o la salida de un miembro** no hay que invalidar sesiones: el permiso se calcula en cada petición con la membresía.

## G13. Paso 3 implementado: cuentas, estados de tarjeta y categorías (ledger A)

**Estado:** entregado en el paquete `paso-3-cuentas-estados-categorias.zip`. Cubre los 11 endpoints de los tags Accounts y Categories (`/accounts`, `/accounts/{id}`, `/accounts/{id}/statements`, `/accounts/{id}/statements/{period}`, `/categories`, `/categories/{id}`) y abre el módulo `ledger`. `GET /accounts/balances` es del paso 4 (hoy responde 400 porque `balances` no es un UUID).

### G13.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Espacio y rol | Todos los endpoints son de negocio: el espacio sale de `@CurrentWorkspace WorkspaceAccess` (filtro de `X-Workspace-Id`), nunca de un dato del cliente. Listar y consultar: VIEWER; crear, editar y borrar: EDITOR (`RoleGuard`). Cada consulta SQL lleva `workspace_id`: lo de otro espacio responde 404 |
| Cuentas | Nombre libre, único por espacio sin distinguir mayúsculas (422 `ACCOUNT_NAME_TAKEN`, también si la carrera la rechaza el índice único). `closingDay`, `dueDay` y `creditLimit` solo en CREDIT_CARD (422 `CARD_FIELDS_NOT_ALLOWED`). Al crear, `openingBalance` vacío es 0; al editar (PUT), vacío conserva el saldo actual y los demás opcionales vacíos se borran. El orden de la lista es el de creación |
| Borrar cuenta | Con movimientos se archiva; sin ellos se borra (lógico); si otro módulo la usa, 409 `ACCOUNT_IN_USE`. Ver ADR 0009 |
| Moneda y tipo | No cambian si la cuenta tiene movimientos (422 `ACCOUNT_HAS_TRANSACTIONS`). Los códigos sin decimales ISO (como XXX) se rechazan |
| Estados de tarjeta | Solo tarjetas (422 `NOT_A_CREDIT_CARD`, al listar y al guardar). Upsert por mes que conserva `paidAt`. `dueDate` ≥ `closingDate`; montos opcionales, no negativos, en la moneda de la tarjeta. Periodo `YYYY-MM` entre 2000 y 2100 |
| Categorías | Nombre único por tipo y padre sin distinguir mayúsculas (422 `CATEGORY_NAME_TAKEN`). Un nivel de subcategorías, del mismo tipo que el padre (422 `CATEGORY_KIND_MISMATCH`; un tercer nivel es 400 en `parentId`). La lista incluye las archivadas (con su marca) y admite `?kind=` |
| Siembra inicial (eliminada en el paso 22, ADR 0029) | 16 categorías (12 de egresos, 4 de ingresos) por `WorkspaceCreatedEvent`, por un `ApplicationRunner` al arrancar y como red de seguridad al listar. Idempotente (ver ADR 0009) |
| Seguridad de entrada | `paymentUrl` solo `http`/`https`; montos con `@Digits(12, 2)` |

### G13.2 Clases nuevas

| Capa | Clases |
|---|---|
| `ledger.api` | `AccountUsageContributor` |
| `domain` | `Account`, `AccountType`, `CardStatement`, `StatementPeriod`, `Category`, `CategoryKind`, `DefaultCategories` |
| `application/port/in` | `ManageAccountsUseCase`, `ListAccountsQuery`, `ManageStatementsUseCase`, `ManageCategoriesUseCase`, `ListCategoriesQuery`, `SeedDefaultCategoriesUseCase`, `AccountCommand`, `StatementCommand`, `CategoryCommand` |
| `application/port/out` | `AccountRepository`, `CategoryRepository`, `CardStatementRepository`, `AccountUsagePort`, `CategoryUsagePort` |
| `application/service` | `ManageAccountsService`, `AccountQueryService`, `ManageStatementsService`, `ManageCategoriesService`, `ListCategoriesService`, `SeedDefaultCategoriesService`, `AccountUsageGuard`, `AccountInputs` |
| `adapter/in` | `web/AccountController`, `web/CategoryController`, DTOs, `web/mapper/LedgerWebMapper`, `event/WorkspaceCreatedListener`, `startup/DefaultCategoriesRunner` |
| `adapter/out/persistence` | `R2dbcAccountRepository`, `R2dbcCategoryRepository`, `R2dbcCardStatementRepository`, `R2dbcLedgerUsage`, `Sql` |

### G13.3 Cómo lo usa un módulo posterior

```java
// en recurring, installments o savings: decir que una cuenta les sirve (ledger la consulta antes de borrar o archivar)
@Component
class RecurringUsage implements AccountUsageContributor {
    public Mono<Boolean> isAccountInUse(WorkspaceId ws, UUID accountId) { return rules.existsRunningWithAccount(ws, accountId); }
}
```

### G13.4 Límites y decisiones abiertas

- **Sin forma de reactivar** una cuenta o categoría archivada: `AccountInput` y `CategoryInput` no llevan `archived`. Si hace falta, se añade un campo opcional (cambio de contrato aditivo).
- **Pruebas de repositorio con Testcontainers**: el plan las ubica en este paso, pero no se añadieron porque no pude resolver ni ejecutar las dependencias en mi entorno y un error de coordenadas rompería el `./gradlew test` de todo el proyecto. Propuesta: añadirlas al inicio del paso 4 (donde las consultas de saldos y el cursor son lo más delicado), tras confirmar en tu máquina qué artefactos gestiona el BOM de Spring Boot.
- **Siembra y tabla `workspaces`**: `findWorkspacesWithoutCategories` lee solo el `id` de `workspaces` (módulo identity) para rellenar los espacios anteriores a este módulo. Es una lectura mínima y deliberada.
- **Usos de una categoría**: cuentan los movimientos y las reglas recurrentes (desde el paso 6, con `CategoryUsageContributor`). Presupuestos y proyectos se suman en sus pasos.
- **Categorías por nombre**: «Proyectos» e «Intereses y comisiones» las usan los pasos 7 y 8, que las buscan por nombre y las crean si no existen. Desde el paso 22 ningún espacio nace con categorías (ADR 0029).

## G14. Paso 4 implementado: movimientos, tipos de cambio y saldos (ledger B)

**Estado:** hecho y probado con Postman. Cubre los 9 endpoints: `GET/POST /transactions`, `GET/PUT/DELETE /transactions/{id}`, `POST /transactions/{id}/confirm`, `GET/POST /exchange-rates` y `GET /accounts/balances`. **Contrato:** solo aclaraciones de texto en las reglas de estos endpoints (fecha futura, cuentas archivadas, tipo de cambio directo o invertido, clave de idempotencia consumida, orden total con `id`…); ningún endpoint ni campo nuevo. Decisiones y alternativas en `docs/adr/0010`.

### G14.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Espacio y rol | Como el paso 3: el espacio sale de `@CurrentWorkspace WorkspaceAccess`. Leer: VIEWER; registrar, editar, borrar y confirmar: EDITOR (`RoleGuard`). Toda consulta SQL lleva `workspace_id`; lo de otro espacio responde 404 (o `VALIDATION_ERROR` si es una referencia del cuerpo) |
| Reglas del movimiento | Viven en `Transaction.register`/`revise`/`confirm` (dominio). El monto > 0 (422 `AMOUNT_MUST_BE_POSITIVE`; el DTO no lleva `@Positive` a propósito). INCOME/EXPENSE exigen categoría del mismo tipo (422 `CATEGORY_KIND_MISMATCH`) y no llevan destino. TRANSFER exige destino distinto (422 `TRANSFER_SAME_ACCOUNT`), no lleva categoría y, entre monedas distintas, exige `toAmount` (422 `TO_AMOUNT_REQUIRED`); en la misma moneda el `toAmount` que llegue se ignora |
| Tipo de cambio | Cuenta en moneda base: se ignora el que llegue. Otra moneda: el indicado, o el último guardado con fecha ≤ la del movimiento (directo o invertido); si no hay, 422 `EXCHANGE_RATE_REQUIRED`. Se guardan `exchangeRate` y `amountBase` (foto). `ExchangeRates.effectiveRate` elige entre directo e invertido |
| Fechas | «Hoy» = reloj + zona horaria del espacio (`LedgerContext`). `POSTED` no puede ser futuro (400 en `date`); `PLANNED` sí. Confirmar un pendiente con fecha futura lo cuenta desde hoy |
| Referencias | Cuentas y categoría se cargan del espacio y no pueden estar archivadas (al editar se acepta la que ya tenía). Proyecto y trabajo: lo valida la clave foránea y `TransactionConstraints` lo traduce a 400 |
| Idempotencia | `Idempotency-Key` opcional (≤100). Reintento igual: original con 201, sin duplicar ni volver a publicar. Otro cuerpo: 409 `IDEMPOTENCY_KEY_REUSED`. Clave por espacio, consumida aunque se borre el movimiento. Carrera: se re-lee tras el rechazo del índice único |
| Lista y cursor | Orden `(date, created_at, id)` desc; `limit` 1–200 (50 por defecto); `nextCursor` opaco; filtros `from`/`to` (inclusivos, 422 `INVALID_RANGE`), `accountId` (origen o destino), `categoryId`, `projectId`, `type`, `status`. No incluye borrados |
| Editar / borrar / confirmar | PUT reemplaza y pasa de nuevo por todas las reglas (conserva id, autor, creación, idempotencia; `version` + 1). DELETE es lógico. Confirmar: solo PLANNED (422 `TRANSACTION_NOT_PLANNED`) |
| Saldos | Una consulta SQL para todas las cuentas activas (no archivadas ni borradas); solo POSTED no borrados; `balanceBase` con el último tipo de cambio hasta hoy (vacío si no hay); `debt` solo en tarjetas |
| Tipos de cambio | `POST` manual único por par, día y origen (409 `RATE_ALREADY_EXISTS`); `GET` del más reciente al más antiguo, con filtros `from`/`to`. Por espacio |
| Evento | `TransactionPostedEvent` tras confirmar la transacción de BD, solo cuando el movimiento pasa a contar. Un fallo del oyente se registra y no deshace lo guardado |
| Trazabilidad | El filtro del espacio escribe `userId` y `workspaceId` en el contexto de Reactor → MDC; `EventMetadata.current()` los entrega a los oyentes |

### G14.2 Clases nuevas

| Capa | Clases |
|---|---|
| `identity.api` | `WorkspaceSettings`, `WorkspaceSettingsProvider` (implementado por `WorkspaceSettingsService` en identity) |
| `ledger.api` | `LedgerFacade`, `NewTransaction`, `RegisteredTransaction`, `TransactionPostedEvent` |
| `shared` | `Money.convertTo`; `EventMetadata`; `RequestIdContext` registra `userId` y `workspaceId` en el MDC; `WorkspaceResolverFilter` los escribe en el contexto; `SpringDomainEventPublisher` los deja en el log |
| `domain` | `Transaction`, `TransactionDraft`, `TransactionType`, `TransactionStatus`, `Idempotency`, `ExchangeRate`, `ExchangeRates`, `TransactionCursor`, `TransactionFilter`, `AccountBalance` |
| `application/port/in` | `RegisterTransactionUseCase`, `UpdateTransactionUseCase`, `DeleteTransactionUseCase`, `ConfirmTransactionUseCase`, `ListTransactionsQuery`, `GetAccountBalancesQuery`, `ManageExchangeRatesUseCase`, `TransactionCommand`, `TransactionQuery`, `TransactionPage`, `AccountBalanceView`, `ExchangeRateCommand` |
| `application/port/out` | `TransactionRepository`, `ExchangeRateRepository`, `BalanceQueryPort` |
| `application/service` | `RegisterTransactionService`, `UpdateTransactionService`, `DeleteTransactionService`, `ConfirmTransactionService`, `TransactionQueryService`, `AccountBalancesService`, `ExchangeRatesService`, `LedgerFacadeService`; auxiliares `LedgerContext`, `ExchangeRateLookup`, `TransactionAssembler`, `RequestFingerprint`, `TransactionEvents`, `TransactionConstraints` |
| `adapter/in/web` | `TransactionController`, `ExchangeRateController`, `AccountController.balances`, DTOs de transacción, cambio y saldo |
| `adapter/out/persistence` | `R2dbcTransactionRepository`, `R2dbcExchangeRateRepository`, `R2dbcBalanceQuery` |

### G14.3 Cómo lo usa un módulo posterior

```java
// proyectos, ahorro, cuotas: registrar dinero SIEMPRE por ledger (mismo caso de uso, mismas reglas, misma idempotencia)
ledgerFacade.registerExpense(access, date, amount, accountId, categoryId, "Pago 3 de 4", projectId, projectItemId, "POSTED", "pago-" + paymentId);
ledgerFacade.registerTransfer(access, date, amount, fromAccountId, goalAccountId, null, "Aporte de diciembre", "POSTED", "aporte-" + id);

// auditoría o metas: reaccionar a un movimiento que pasó a contar
@EventListener void on(TransactionPostedEvent e) { EventMetadata meta = EventMetadata.current(); /* requestId, userId, workspaceId */ }
```

### G14.4 Verificación y límites conocidos

- **SQL validado contra PostgreSQL real** (con un script ya retirado; desde el paso 5 se usa Testcontainers): inserción, lectura con la moneda de la cuenta, huella en `metadata`, índice único de idempotencia por espacio, clave foránea de proyecto (nombre del constraint), actualización, borrado lógico, cursor sin repetir ni saltar (con empates de fecha y creación), filtros, saldos con transferencias entre monedas y tarjeta, y tipos de cambio (desempate manual/API). **No cubre** el binding de R2DBC ni el mapeo de filas: eso lo prueba el Postman (`finanzas-paso4`, 99 requests).
- **Testcontainers:** disponible desde el paso 5 (`PostgresDatabase`); los repositorios de este paso aún no tienen pruebas propias (ver `docs/06-CONTINUAR.md`).
- **`EventMetadata` y la propagación al MDC** no se pudieron ejecutar fuera de Spring (necesitan logback y `context-propagation`); las cubre la prueba `EventMetadataTest` en tu entorno.
- **Tipo de cambio escrito en un movimiento no se guarda** como el del día. Resuelto en el paso 22: lo guarda la web con `PUT /exchange-rates` (ADR 0028).
- **Proyecto/trabajo**: hasta el paso de proyectos solo los comprueba la clave foránea.
- **Auditoría de cambios:** el contrato dice que una edición «queda en el historial». Resuelto en el paso 12 con `EntityChangedEvent`.
- **Restaurar movimientos borrados:** el contrato lo menciona para después; el borrado es lógico y la clave de idempotencia sigue consumida.
- **`balanceBase`:** usa el último tipo de cambio hasta hoy; si cambias la moneda base del espacio, los `amountBase` ya guardados no se recalculan.
- **Cuentas archivadas:** no aparecen en `/accounts/balances` (su saldo no entra en ningún total).

## G15. Paso 5 implementado: reportes del Resumen y la Semana (reports A)

**Estado:** hecho; probado con Postman. Cubre `GET /reports/weekly` y `GET /reports/monthly`. **Contrato:** solo aclaraciones de texto; ningún endpoint ni campo nuevo. Decisiones en `docs/adr/0011`.

### G15.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Módulo | Solo lectura, sin dominio: controlador → caso de uso → `ReportQueryPort` → SQL. Rol mínimo VIEWER. Solo depende de `identity.api` |
| Qué suma | `POSTED` no borrados, en la moneda base (`amount_base`, o `amount` si la cuenta ya está en ella). Las cuentas archivadas o borradas siguen contando en el pasado |
| Al pagar (`ON_PAYMENT`) | Dinero que entra o sale de cuentas que no son tarjeta, más el pago de la tarjeta. No suman las compras, las devoluciones en la tarjeta ni los traspasos entre tarjetas |
| Al comprar (`ON_PURCHASE`) | Ingresos y egresos de todas las cuentas; ninguna transferencia |
| Detalle de casos | Tabla de compras, pagos, devoluciones, intereses y retiros en `05-PLAN.md`, paso 5 |
| Semanal | Semanas completas que tocan el mes, según `weekStartsOn`; todos los días, también vacíos; los `PLANNED` se ven pero no suman |
| Mensual | Una fila por mes del rango; `savingsRate` con 4 decimales, ausente sin ingresos; promedios redondeados a la moneda base. Sin fechas: 6 meses hasta hoy; máximo 120 meses |
| `accountId` | Origen o destino: con una tarjeta en `ON_PAYMENT` muestra lo pagado; en `ON_PURCHASE`, lo comprado |

### G15.2 Clases nuevas

| Capa | Clases |
|---|---|
| `identity.api` | `CardCriterion`; `WorkspaceSettings` gana `weekStartsOn` y `cardCriterion` |
| `reports/application/readmodel` | `PeriodTotals`, `WeeklyReport`, `MonthlyReport`, `ReportTransaction` |
| `reports/application/port` | `GetWeeklyReportQuery`, `GetMonthlyReportQuery` (entrada); `ReportQueryPort` (salida) |
| `reports/application/service` | `WeeklyReportService`, `MonthlyReportService`; auxiliar `ReportDates` (validación y rangos) |
| `reports/adapter` | `ReportController`, DTOs y `ReportWebMapper`; `R2dbcReportQuery` |
| Pruebas | `ReportServicesTest`, `R2dbcReportQueryTest`, y `support/PostgresDatabase` para los repositorios de los pasos siguientes |

### G15.3 Verificación

- `./gradlew test` completo, con `R2dbcReportQueryTest` contra PostgreSQL 17 (Testcontainers, necesita Docker).
- 12 mutaciones de las reglas (criterio, moneda base, estado, borrado, espacio, cuenta, límites de semana y mes, zona horaria): todas detectadas.
- `EXPLAIN` con 200 000 movimientos: usa los índices de `transactions`.
- Colección `finanzas-paso5` ejecutada con `postman/run-postman.sh`.
- **Corrección del paso 3:** `GET /categories` devolvía los ingresos primero; ahora salen los egresos y después los ingresos, en su orden de creación, como estaba documentado. Lo cubre `R2dbcCategoryRepositoryTest`.

## G16. Paso 6 implementado: gastos recurrentes y su job

**Estado:** hecho; probado con Postman. Cubre los 4 endpoints de `/recurring-rules` y la tarea que genera los movimientos. **Base de datos:** sin cambios. **Contrato:** solo aclaraciones de texto. Decisiones en `docs/adr/0012`.

### G16.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Fecha que toca | `Schedule`: el día de la semana, o el día del mes pedido o el último del mes si es más corto; después de febrero vuelve al 31 |
| Regla nueva | Empieza como pronto en el mes en curso; no genera meses pasados aunque `startDate` sea antigua. Si el día ya pasó este mes, genera el de este mes |
| Job | Cada minuto (`app.recurring.job-interval`, `RECURRING_JOB_INTERVAL`); se apaga con `RECURRING_JOB_ENABLED=false`. «Hoy» es el de cada espacio. Cada ejecución lleva su `requestId` |
| No duplicar | Clave `rule:{id}:{yyyy-MM}` en `Idempotency-Key` del movimiento; el avance de `next_run` se guarda solo si nadie lo movió |
| Atrasos | Si el servidor estuvo apagado, genera un movimiento por cada mes pendiente, con su fecha |
| Fallos | Una regla que falla (por ejemplo, falta el tipo de cambio) no detiene a las demás, queda pendiente y se reintenta; el aviso sale en el log una vez por motivo |
| Editar | Solo afecta a lo que falta generar. Al reactivar sigue desde el mes en curso, o desde el siguiente si este ya se generó |
| Autor | La persona dueña del espacio: la tabla no guarda quién creó la regla |
| Cuenta en uso | Con una regla que aún genera, borrar la cuenta responde 409 `ACCOUNT_IN_USE`. En pausa o terminada no lo impide |
| Categoría en uso | Con cualquier regla, borrarla la **archiva** y no se le puede cambiar el tipo; la regla sigue generando con ella |

### G16.2 Clases nuevas

| Capa | Clases |
|---|---|
| `recurring/domain` | `RecurringRule`, `RuleDraft`, `RuleType`, `Schedule` |
| `recurring/application` | `ManageRecurringRulesUseCase`, `ListRecurringRulesQuery`, `GenerateDueTransactionsUseCase`, `RecurringRuleRepository`; `RecurringRulesService`, `GenerateDueTransactionsService`, `RecurringUsage` |
| `recurring/adapter` | `RecurringRuleController` y DTOs, `RecurringTransactionsJob`, `R2dbcRecurringRuleRepository` |
| `ledger.api` | `LedgerFacade.registerScheduled` (acepta una categoría archivada después) y `checkReferences`; `CategoryUsageContributor` |
| `identity.api` | `WorkspaceOwnerAccess` (solo para tareas sin petición) |
| `shared`, `bootstrap` | `EventMetadata.write`, `SchedulingConfig` |

### G16.3 Cómo lo usa el paso 7 (cuotas)

Comprueba la cuenta y la categoría con `LedgerFacade.checkReferences` al crear el plan, registra con `registerScheduled` e implementa `AccountUsageContributor` y, si guarda categorías, `CategoryUsageContributor`.

### G16.4 Verificación

- `./gradlew test` completo: 403 pruebas, con `R2dbcRecurringRuleRepositoryTest` contra PostgreSQL 17.
- Colecciones 1 a 6 con `postman/run-postman.sh`; la 6 también con el intervalo por defecto del job (1 minuto).
- 21 mutaciones de las reglas (fin de mes, inicio, fin, zona horaria, estimada, idempotencia, avance, pausa, espacio, uso de cuentas y categorías): todas detectadas.
- **No verificado:** dos instancias del API a la vez contra la misma base. Se probó con repositorios en memoria y con el `UPDATE` condicionado en PostgreSQL.

## G17. Paso 7 implementado: compras en cuotas

**Estado:** hecho; probado con Postman. Cubre los 5 endpoints de `/installment-plans`. **Base de datos:** sin cambios. **Contrato:** campos opcionales nuevos `estimatedInstallment` al crear el plan y `exchangeRate` al pagar una cuota; lo demás son aclaraciones de texto. Decisiones en `docs/adr/0013`.

### G17.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Cronograma | `ScheduleGenerator`: sin interés, partes iguales y la última absorbe el resto; con interés, cuota fija con la tasa mensual equivalente. De 1 a 120 cuotas; si alguna quedara en cero o menos, 400 |
| Cuota aproximada | `estimatedInstallment`: lo que dijo el banco cuando no se conoce la tasa. Solo cambia el estimado; el capital se reparte igual y el interés sale al pagar |
| Compra | Con `registerPurchase`, un solo egreso en la tarjeta por el total, en la misma transacción que el plan |
| Pago | Hasta el capital de la cuota, transferencia a la tarjeta; el resto, egreso en «Intereses y comisiones». Los dos salen de la cuenta de origen |
| Pagar menos | La cuota queda `PAID` con el monto real y la diferencia sigue como deuda de la tarjeta |
| Dos pagos a la vez | El plan se bloquea (`FOR UPDATE`): el segundo espera y recibe 409 `INSTALLMENT_ALREADY_PAID` |
| Deshacer | Borrar el movimiento del pago reabre la cuota y borra su egreso de intereses, en la misma transacción |
| Otra moneda | `exchangeRate` de la petición o el último guardado |
| Estado del plan | Se deriva de las cuotas; la columna `status` se guarda para el índice |

### G17.2 Clases nuevas

| Capa | Clases |
|---|---|
| `installments/domain` | `InstallmentPlan`, `Installment`, `PlanDraft`, `ScheduleGenerator`, `InterestType`, `InstallmentStatus`, `PlanStatus` |
| `installments/application` | `ManageInstallmentPlansUseCase`, `InstallmentPlansQuery`, `PayInstallmentUseCase`, `InstallmentPlanRepository`; `InstallmentPlansService`, `PayInstallmentService`, `InstallmentsLedgerHooks`, `WorkspaceToday` |
| `installments/adapter` | `InstallmentPlanController` y DTOs, `R2dbcInstallmentPlanRepository` |
| `ledger.api` | `LedgerFacade.findAccount`, `findExchangeRate`, `expenseCategoryNamed`, `deleteByIdempotencyKey`; `AccountInfo`; `TransactionDeletionParticipant` |
| `shared`, `bootstrap` | `TransactionRunner.afterCommit` |

### G17.3 Cómo lo usan los pasos 8 y 9 (proyectos y ahorro)

- Para guardar algo propio y su movimiento juntos, envuélvelos en `TransactionRunner.inTransaction`: el evento `TransactionPostedEvent` sale solo al confirmar la transacción de fuera.
- Si tu módulo guarda el estado de algo pagado con un movimiento, implementa `TransactionDeletionParticipant` para corregirlo cuando se borre.

### G17.4 Verificación

- `./gradlew test` completo: 439 pruebas, con el repositorio, dos pagos simultáneos y `R2dbcTransactionRunner` contra PostgreSQL 17.
- Colecciones 1 a 7 con `postman/run-postman.sh`.
- 27 mutaciones de las reglas: todas detectadas.

## G18. Paso 8 implementado: proyectos, áreas, trabajos y pagos

**Estado:** hecho; probado con Postman. Cubre los 14 endpoints de `/projects`. **Base de datos:** sin cambios. **Contrato:** sin campos nuevos; solo aclaraciones de texto y códigos de error del catálogo. Decisiones en `docs/adr/0014`.

### G18.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Pagos | Son egresos de `ledger` con `projectId` y `projectItemId`; el módulo no guarda dinero |
| Resumen | `ProjectProgressCalculator` (dominio puro) sobre las áreas, los trabajos y lo pagado por trabajo |
| Presupuesto | El total manual; si no hay, la suma de los trabajos (paso 24, ADR 0031) |
| Trabajo sin presupuesto | Guardado como 0; con algo pagado es `PAID`, nunca `OVER_BUDGET` |
| Duración | Semanas empezadas, contando los dos extremos; la fecha que falte en el proyecto sale de sus trabajos |
| Plan de pagos | Entre 1 y 60 movimientos `PLANNED` en una sola transacción |
| Vínculos | `ledger` llama a `ProjectLinkValidator` al registrar y al editar: proyecto y trabajo sin borrar (400) y trabajo de ese proyecto (422) |
| Borrar y pagar a la vez | Borrar bloquea el proyecto (`FOR UPDATE`) y vincular lo comparte (`FOR KEY SHARE`): el segundo espera |

### G18.2 Clases nuevas

| Capa | Clases |
|---|---|
| `projects/domain` | `Project`, `ProjectArea`, `ProjectItem`, `ProjectDraft`, `ItemDraft`, `ProjectStatus`, `ItemStatus`, `ProjectProgress`, `ProjectProgressCalculator` |
| `projects/application` | `ManageProjectsUseCase`, `ProjectsQuery`, `ManageAreasAndItemsUseCase`, `ProjectPaymentsUseCase`; `ProjectRepository`, `ProjectPaymentsQueryPort`; `ProjectsService`, `AreasAndItemsService`, `ProjectPaymentsService` |
| `projects/adapter` | `ProjectController` y DTOs, `R2dbcProjectRepository`, `R2dbcProjectPaymentsQuery`, `R2dbcProjectLinkValidator` |
| `ledger` | `ProjectLinkValidator`, `ProjectLinks`; `LedgerFacade.plannedExpensesOfProject`; `RegisteredTransaction` con todos los datos del movimiento |

### G18.3 Verificación

- `./gradlew test` completo: 459 pruebas, con el repositorio y un borrado simultáneo a un pago contra PostgreSQL 17.
- Colecciones 1 a 8 con `postman/run-postman.sh`.
- 24 mutaciones de las reglas: todas detectadas.

## G19. Paso 9A implementado: metas de ahorro, ficha, rubros y aportes

**Estado:** hecho; probado con Postman. Cubre 17 de los 21 endpoints de `/savings`; `cover`, `progress`, `projection` y `term-options` van en el 9B. **Base de datos:** sin cambios. **Contrato:** dos campos opcionales nuevos (`exchangeRate` al aportar y `currenciesWithoutRate` en el resumen). Decisiones en `docs/adr/0015`.

### G19.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Ahorrado y objetivo | Se calculan al leer la meta: suma de aportes; el monto manual o, si no hay, la suma de rubros (paso 25, ADR 0032) |
| Aporte real | Aporte y transferencia de `ledger` en la misma transacción, con la meta bloqueada |
| Retiro | Monto negativo, nunca mayor que lo ahorrado; la transferencia sale de la cuenta de ahorro |
| Cuenta de ahorro | En la moneda de la meta y nunca una tarjeta; la otra cuenta puede estar en otra moneda |
| Corregir la transferencia | `TransactionUpdateParticipant`: el aporte toma su nueva fecha y monto, o se rechaza el cambio (400) si deja de ser una transferencia hecha |
| Borrar la transferencia | `TransactionDeletionParticipant`: el aporte se borra |
| Idempotencia | El id del aporte sale del espacio y la clave; no hace falta una columna |
| Borrar la meta | Sus aportes se borran; las transferencias se conservan |

### G19.2 Clases nuevas

| Capa | Clases |
|---|---|
| `savings/domain` | `SavingsGoal`, `GoalDraft`, `GoalProfile`, `GoalPlace`, `GoalItem`, `Contribution`, `GoalStatus`, `DatePrecision` |
| `savings/application` | `ManageGoalsUseCase`, `GoalsQuery`, `ManageGoalDetailsUseCase`, `ContributionsUseCase`; `GoalRepository`, `ContributionRepository`; `GoalsService`, `GoalDetailsService`, `ContributionsService`, `SavingsLedgerHooks` |
| `savings/adapter` | `SavingsController` y DTOs, `R2dbcGoalRepository`, `R2dbcContributionRepository` |
| `ledger` | `TransactionUpdateParticipant`; `RegisteredTransaction` con `toAccountId` y `toAmount`; tipo de cambio implícito en `TransactionAssembler` |

### G19.3 Correcciones a pasos anteriores

- **Transferencia de otra moneda a la moneda base** (paso 4): pedía el tipo de cambio a la moneda base aunque los dos montos ya lo dicen. Si no se indica ni hay uno guardado, ahora sale de ellos.
- **Pagar una cuota desde una cuenta en otra moneda** (paso 7): el egreso de intereses no recibía el tipo de cambio de la transferencia y podía responder 422 `EXCHANGE_RATE_REQUIRED` aunque se hubiera indicado.

### G19.4 Verificación

- `./gradlew test` completo: 488 pruebas, con los repositorios y dos retiros simultáneos contra PostgreSQL 17.
- Colecciones 1 a 8 y 9A con `postman/run-postman.sh`.
- 37 mutaciones de las reglas: todas detectadas.

## G20. Paso 9B implementado: avance, simulador, opciones por plazo y foto

**Estado:** hecho; probado con Postman. Completa `/savings`: 23 endpoints. **Base de datos:** tabla nueva `asset_contents` y `assets.storage_key` opcional (`db/V9__asset_contents.sql`). **Contrato:** dos operaciones nuevas, `GET …/cover` y `DELETE …/contributions/{contributionId}`. Decisiones en `docs/adr/0016`.

### G20.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Cálculos | `GoalForecast` (dominio puro) con la meta, lo aportado en la ventana del promedio y «hoy»; no se guarda nada |
| Rendimiento | `ProjectionStrategy`: `SimpleProjection` con `BigDecimal`, o `CompoundProjection` si la meta tiene rendimiento |
| Aporte necesario | Se redondea hacia arriba al céntimo: aportándolo se llega en el plazo |
| Fecha objetivo | Cuentan los meses de calendario; en el último mes, o con la fecha pasada, hace falta todo lo que queda |
| Foto: formato y tamaño | Se reconoce por sus primeros bytes; 5 MB, cortados ya al leer el formulario |
| Foto: contenido | En `asset_contents`, en la misma transacción que su referencia; la anterior se borra |
| Foto: descarga | Con sesión y rol, `ETag` por foto y `nosniff` |
| Borrar un aporte | Solo el de seguimiento, sin dejar la meta en negativo |

### G20.2 Clases nuevas

| Capa | Clases |
|---|---|
| `savings/domain` | `GoalForecast`, `ProjectionStrategy`, `SimpleProjection`, `CompoundProjection`, `GoalProgress`, `GoalProjection`, `TermOption`, `TermOptions`, `CoverAsset`, `ImageType` |
| `savings/application` | `GoalForecastQuery`, `GoalCoverUseCase`; `CoverAssetRepository`; `GoalForecastService`, `GoalCoverService` |
| `savings/adapter` | `GoalForecastController` y DTOs, `R2dbcCoverAssetRepository` |

### G20.3 Configuración

| Propiedad | Para qué |
|---|---|
| `spring.webflux.multipart.max-disk-usage-per-part: 5MB` | Tope por archivo. El valor por defecto de Spring Boot es 1 MB |

### G20.4 Verificación

- `./gradlew test` completo: 509 pruebas.
- Colecciones 1 a 8, 9A y 9B con `postman/run-postman.sh`.
- `V9__asset_contents.sql` sobre una base anterior con datos, dos veces: los conserva y el esquema queda igual que el de una base nueva.
- 33 mutaciones de las reglas: todas detectadas.

## G21. Paso 10 implementado: reportes completos y exportación (reports B)

**Estado:** hecho; probado con Postman. Completa `/reports` (7 endpoints) y `/savings` (24, con `DELETE …/cover`). **Base de datos:** sin cambios. **Contrato:** una operación nueva y aclaraciones de texto; el CSV añade la columna «cuenta destino». Decisiones en `docs/adr/0017`.

### G21.1 Cómo funciona

| Pieza | Decisión |
|---|---|
| Fechas | Por categoría, tarjetas y CSV: sin fechas, el mes en curso completo; máximo 120 meses |
| Por categoría | La misma condición de egreso que los totales (`EXPENSE_ON_PAYMENT`, `EXPENSE_ON_PURCHASE`): las filas suman lo mismo que el mensual. El pago de tarjetas es una fila sin categoría |
| `compare=avg6m` | Gasto de los 6 meses justo anteriores a `from`, entre 6. Sin variación si el promedio es 0 |
| Ahorro neto | Reutiliza `totalsByMonth`; meses completos, incluido el que está en curso |
| Compromisos | Una consulta con cuotas, `PLANNED` y reglas. La regla cuenta desde `next_run` y no en los meses en que ya existe el movimiento con su clave `rule:{id}:{mes}` |
| Otras monedas | Último tipo de cambio guardado, directo o invertido; si falta, 422 `EXCHANGE_RATE_REQUIRED` |
| CSV | Se lee de 500 en 500 filas y se envía de 200 en 200. `TransactionCsv` pone las comillas y neutraliza las fórmulas |

### G21.2 Clases nuevas

| Capa | Clases |
|---|---|
| `reports/application/readmodel` | `CategoryTotal`, `CategoryReport`, `NetSavingsReport`, `CommitmentTotal`, `CommitmentsReport`, `ExportedTransaction`, `TransactionExport` |
| `reports/application` | `GetCategoryReportQuery`, `GetNetSavingsQuery`, `GetCommitmentsQuery`, `ExportTransactionsQuery`; `CategoryReportService`, `CommitmentsReportService`, `ExportTransactionsService` (el ahorro neto está en `MonthlyReportService`) |
| `reports/adapter` | `TransactionCsv` y DTOs; se amplían `ReportController`, `ReportWebMapper` y `R2dbcReportQuery` |

### G21.3 Verificación

- `./gradlew test` completo: 535 pruebas.
- Colecciones 1 a 8, 9A, 9B y 10 con `postman/run-postman.sh`.
- 39 mutaciones de las reglas: todas detectadas.
- CSV de 300 000 movimientos (84 MB) con el API limitado a 160 MB de memoria: completo, y el primer byte llega en 0,1 s.

## G22. Paso 11 implementado: presupuestos e importación (budgets, imports)

**Estado:** hecho; probado con Postman. Cierra `/budgets` (3) e `/imports` (4). Decisiones en `docs/adr/0018`.

| Pieza | Decisión |
|---|---|
| Presupuesto | Uno por categoría de egresos y mes; `POST` crea o actualiza y siempre responde 201 |
| Formato | Se reconoce por el contenido, no por la extensión: `.xlsx` (primera hoja) o texto separado por `,` `;` tabulador o barra, en UTF-8 o Windows-1252 |
| Columnas | Por el nombre de la cabecera, en español o inglés y en cualquier orden. Obligatorias: fecha, monto y cuenta. Sirve el CSV de `/reports/export.csv` |
| Filas | Cada una por separado, con las reglas de `POST /transactions` (`TransactionImporter` en `ledger.api`). El error de una no afecta a las demás |
| Confirmar | Bloquea el lote, vuelve a comprobar las filas y crea todas las válidas o ninguna |
| Deshacer | Borra lógicamente lo creado; un lote sin confirmar solo se descarta. Los no confirmados se borran a los 30 días |
| Seguridad del Excel | Lector propio en streaming: sin DTD ni entidades externas y con tope de 50 MB descomprimidos en total (G26) |

## G23. Paso 12 implementado: historial de cambios (audit)

**Estado:** hecho; probado con Postman. Cierra `/audit-log`. Decisiones en `docs/adr/0019`.

- Los casos de uso llaman a `ChangeLog.created/updated/deleted` (`shared.application`) dentro de su transacción. El evento `EntityChangedEvent` sale **después de confirmarla**, con quién y con qué `requestId`.
- `ChangeSet.between(antes, después)` compara los dos `record` campo a campo. Omite los técnicos y cualquiera cuyo nombre contenga *password*, *token*, *hash*, *secret* o *key*.
- `EntityChangedListener` lo guarda aparte, con tres reintentos. Si aun así falla, queda en el log: la operación no se deshace.
- **Al añadir una escritura nueva**, llama a `ChangeLog`. El gasto que genera una regla recurrente aparece a nombre del dueño del espacio. Una importación deja una entrada por lote.

## G24. Paso 13 implementado: cierre del backend

**Estado:** hecho; probado con Postman. Decisiones en `docs/adr/0020`.

| Tema | Qué hay |
|---|---|
| Migraciones | Flyway al arrancar; `baseline-version: 9` para las bases creadas a mano |
| Sesiones | `GET/DELETE /me/sessions`, `DELETE /me/sessions/{id}`; máximo 5. Dos renovaciones simultáneas del mismo token: solo una lo consigue |
| Restaurar | `POST /transactions/{id}/restore`. `TransactionOwner` (`ledger.api`) deja a otros módulos impedirlo |
| Espacios | Un miembro puede salir con su propio `userId`; el dueño no |
| Límites | `RateLimitFilter`: 30 peticiones por IP y ruta cada 10 min en login, recuperación e invitaciones; 10 registros por hora (paso 17). Además, 5 correos de recuperación por hora a una misma dirección. En memoria: vale para **una** instancia |
| Navegador | CORS solo para `FRONTEND_URL`; `Referrer-Policy: no-referrer`, HSTS, `nosniff`, `X-Frame-Options: DENY` |
| Limpieza | Cada 24 h: sesiones y enlaces vencidos, importaciones sin confirmar. **Los movimientos borrados nunca se purgan** |
| Producción | El perfil `prod` se retiró junto con el despliegue: se rehace al publicar |
| Despliegue | Se probó una primera versión y se retiró: se rehace al publicar (`06-CONTINUAR.md`, sección 6) |
| CI | `.github/workflows/ci.yml`: pruebas y las 14 colecciones |

### G24.1 Verificación (pasos 11 a 13)

- `./gradlew test`: 652 pruebas. Los repositorios de `identity` y `ledger` tienen ya las suyas contra PostgreSQL.
- Las 14 colecciones de Postman con `postman/run-postman.sh`.
- 53 mutaciones de las reglas nuevas, todas detectadas.
- 105 000 movimientos y 200 000 entradas de historial: listados y reportes en menos de 60 ms; exportarlo todo, 0,9 s. Importar 5000 filas: 0,2 s al subir y 5 s al confirmar.
- La pila de producción completa, incluida una copia y su restauración, y la actualización de una base V9 con datos.

## G25. Paso 14 implementado: correo real

**Estado:** hecho; probado con Mailpit. Decisiones en `docs/adr/0021`.

- `SmtpEmailAdapter` envía texto y HTML, con tiempos máximos de espera y hasta 2 reintentos si el fallo es pasajero. `LoggingEmailAdapter` sigue siendo el modo por defecto (`MAIL_ENABLED=false`).
- `EmailTemplates` arma los dos correos (invitación y recuperación). Los nombres van escapados en el HTML.
- `POST /workspaces/{id}/invitations` devuelve `emailSent`. `POST /auth/forgot-password` responde sin esperar al correo.
- **Configuración:** copiar `.env.example` como `.env`. Las variables `MAIL_*` sirven para Gmail, Resend o cualquier SMTP.
- **Vigencia del enlace de recuperación:** `app.identity.reset-token-ttl`, 15 minutos. Se cambia con `RESET_TOKEN_TTL` (por ejemplo `10m`) y el texto del correo usa ese mismo valor.
- **Regresión:** `run-postman.sh` y las pruebas nunca leen `.env`.

## G26. Paso 15 implementado: correcciones de la revisión

**Estado:** hecho; probado con Postman. El informe es interno y no se publica. Decisiones en `docs/adr/0022`.

| Tema | Qué cambió |
|---|---|
| Inicio de sesión | `LoginAttemptTracker.tryAcquire` cuenta el intento antes de comprobar la contraseña |
| Límite por IP | `RequestPaths.decoded`: escribir la ruta codificada ya no lo evita. Todo filtro que compare rutas debe usarlo |
| Contraseña | Los enlaces se consumen una sola vez y se anulan al cambiarla. 10 intentos de cambio cada 15 minutos |
| Sesiones | Deshabilitar una cuenta corta también sus access tokens |
| Correos | Límite de invitaciones por correo; el log no guarda direcciones completas |
| Montos y fechas | `Money` rechaza exponentes enormes; año entre 1900 y 2200; lo que PostgreSQL no admite responde 400 y no 500 |
| Importación | Topes de memoria y de lecturas simultáneas (`XlsxReader`, `ImportsService`) |
| Simultaneidad | `findByIdForUpdate` y `findByIdForShare`: **todo caso de uso que lea un movimiento o una cuenta para cambiarlos debe usarlos dentro de la transacción** |
| Reintentos | Un pago de proyecto sin fecha conserva la del primer envío |
| Historial | El borrado del egreso de intereses de una cuota queda anotado |
| Cuotas | La compra de un plan no se puede borrar (desde el paso 17, tampoco terminado) (`InstallmentsLedgerHooks`) |
| Base de datos | V11: cuatro índices |
| CI | gitleaks, Trivy y Dependabot |

### G26.1 Verificación

- `./gradlew test`: 682 pruebas, con simultaneidad contra PostgreSQL. Las 15 colecciones de Postman.
- Los ataques del informe repetidos contra el API con 300 MB de memoria: ninguno funciona.
- 9 correcciones quitadas a propósito, todas detectadas por las pruebas.
- Una base V10 con datos se actualiza a V11.

## G27. Paso 16 implementado: confirmar el correo

**Estado:** hecho; probado con Postman y Mailpit. Decisiones en `docs/adr/0023`. **Base de datos:** V12.

- `RegisterUserService` crea la cuenta sin confirmar y `EmailVerificationSender` envía el enlace en segundo plano, después de guardar.
- `VerifyEmailService`: `POST /auth/verify-email` y `POST /auth/resend-verification`, los dos con sesión.
- `User.requireVerifiedEmail()` responde 403 `EMAIL_NOT_VERIFIED`. **Todo caso de uso nuevo que relacione a una persona con otras debe llamarlo.**
- `ResetPasswordService` también confirma el correo.
- `emailVerified` va en `User` (registro, login, `GET /me`).
- Con `EMAIL_VERIFICATION=false` las cuentas nacen confirmadas (solo pruebas). `run-postman.sh` lo usa en todas las colecciones menos la 16.

## G28. Paso 17 implementado: correcciones de la segunda revisión

**Estado:** hecho; probado con Postman. El informe es interno y no se publica. Decisiones en `docs/adr/0024`. Sin migraciones.

| Tema | Qué cambió |
|---|---|
| Importación | `CsvReader` cuenta las celdas antes de leer. `ImportsService.withTurn`: 4 archivos en memoria a la vez. `UploadedFile.content` es un `Mono`: no se carga hasta tener turno |
| Sesiones | `UserRepository.findByIdForUpdate` en login, renovación, reutilización y cierre de las demás. **Todo caso de uso que abra o cierre sesiones debe llamarlo antes de tocar los refresh tokens** |
| Correos | `EmailQuota`: cupo diario de confirmaciones e invitaciones. **Todo correo nuevo que cualquiera pueda provocar debe usarlo.** El de recuperación ya no lleva el nombre |
| Límites | `RateLimitFilter` cuenta los registros aparte. Restablecer la contraseña quita el bloqueo del login |
| Reglas, planes y metas | Comprueban la cuenta y guardan en la misma transacción, con la cuenta reservada. Dos ediciones de una regla van en fila |
| Cuotas | La compra no se borra mientras exista el plan |
| Configuración | `IdentityProperties` rechaza al arrancar duraciones de menos de un minuto y límites de 0 |
| Docker | Imágenes base fijadas por digest |

## G29. Paso 18 implementado: margen al renovar la sesión y contrato detallado

**Estado:** hecho; probado con Postman. Decisiones en `docs/adr/0025`. Sin migraciones ni endpoints nuevos.

| Tema | Qué cambió |
|---|---|
| Renovación | `RefreshSessionService` reserva al usuario y **vuelve a leer** el token antes de decidir. Con un token recién rotado (`RefreshToken.wasJustRotated`) anula a su sucesor y abre otra sesión, solo si ese sucesor seguía activo; si no, cierra todas |
| Repetir varias veces | `RefreshTokenRepository.replaceSuccessor` apunta al último sucesor sin mover `revoked_at`: los 60 s cuentan desde la primera renovación |
| Configuración | `app.identity.refresh-grace` (60 s; el mínimo es un minuto, como las demás duraciones) |
| Contrato | `required` en las respuestas, con los campos que vienen siempre. **Todo campo nuevo de una respuesta debe decidirlo:** si el DTO puede llevarlo a `null`, no es `required` |
| Contrato | Errores que el API ya devolvía y no estaban declarados: 401 en `login` y `refresh`, y 403, 404 o 422 en otras nueve operaciones |

## G30. Paso 19 implementado: cambiar la contraseña quita el bloqueo de inicio de sesión

**Estado:** hecho. Precisa la decisión 6 de `docs/adr/0024`. Sin migraciones ni cambios de contrato.

Tras 5 contraseñas falladas el inicio de sesión se bloquea 15 minutos. Cambiarla desde Ajustes cierra todas las sesiones y obliga a entrar otra vez, así que `ChangePasswordService` olvida esos intentos al terminar, como ya hacía `ResetPasswordService`. Fallar la contraseña actual no los borra.

## G31. Paso 20 implementado: reactivar y borrar del todo

**Estado:** hecho. Decisiones en `docs/adr/0026`. Sin migraciones. **Contrato:** tres operaciones nuevas y `withTransactions` en `DELETE /accounts/{accountId}`.

| Pieza | Qué hace |
|---|---|
| `POST /accounts/{id}/restore`, `POST /categories/{id}/restore` | Quitan la marca de archivada. Una subcategoría reactiva también a su categoría padre |
| `PurgeAccountService` | Borra una cuenta con todos sus movimientos en una sola transacción, y calcula antes qué cambiaría |
| `TransactionRemover` | Borrar un movimiento, anotarlo y avisar a los módulos. Lo comparten el borrado de uno y el de una cuenta |

**Trampa:** borrar el pago de una cuota reabre su plan. Por eso el uso de la cuenta se comprueba también **después** de borrar los movimientos; si ahora está en uso, se deshace todo.

## G32. Paso 21 implementado: tipos de cuenta propios y nombres repetidos

**Estado:** hecho. Decisiones en `docs/adr/0027`. **Base de datos:** V13. **Contrato:** `/account-types` (cuatro operaciones), `customTypeId` en las cuentas y sus saldos, y `BANK` desaparece de `AccountType`.

| Pieza | Qué hace |
|---|---|
| `CustomAccountType`, `ManageAccountTypesService` | Crear, renombrar y borrar tipos del espacio. No se borra uno que use una cuenta, también archivada |
| `Account.looksLike` | Dos cuentas chocan solo si coinciden en nombre, tipo y moneda. La base repite la regla en `ux_accounts_name` |
| `Account.changesCurrencyOrCard` | Con movimientos no cambia la moneda ni que sea tarjeta. Entre los demás tipos, sí |
| `AccountName.label` | «Interbank (Cuenta de ahorro PEN)» si el nombre se repite: así se distinguen en el CSV y al importar |

**Trampa:** Reportes no puede usar `ledger` (regla de arquitectura), así que arma la misma etiqueta en su SQL. `AccountLifecycleTest` y `AccountTypeServicesTest` comprueban los mismos textos.

## G33. Paso 22 implementado: corregir el tipo de cambio de un día y espacios sin categorías iniciales

**Estado:** hecho. Decisiones en `docs/adr/0028` y `0029`. **Base de datos:** sin cambios. **Contrato:** una operación nueva, `PUT /exchange-rates`, y un espacio nuevo no tiene categorías.

| Pieza | Qué hace |
|---|---|
| `ExchangeRatesService.set` | Guarda el manual de ese par y día o reemplaza su valor. En el historial queda como creado o corregido |
| `ExchangeRateRepository.upsert` | Una sola sentencia (`ON CONFLICT … DO UPDATE`): dos a la vez no chocan, y el `id` se conserva |
| `ListCategoriesService` | Solo lista. Se eliminaron `DefaultCategories`, su servicio, el oyente de `WorkspaceCreatedEvent` y la tarea de arranque |

## G34. Paso 23 implementado: registrar un recurrente antes de su día

**Estado:** hecho. Decisiones en `docs/adr/0030`. **Base de datos:** sin cambios. **Contrato:** una operación nueva, `POST /recurring-rules/{ruleId}/register`, y el código `OCCURRENCE_NOT_PENDING`.

| Pieza | Qué hace |
|---|---|
| `RegisterOccurrenceService` | Con la regla reservada, registra el movimiento con la clave del job y la pasa al mes siguiente. En el historial queda como `REGISTER` |

## G35. Paso 24 implementado: el presupuesto del proyecto es el que puso la persona

**Estado:** hecho. Decisiones en `docs/adr/0031`. **Base de datos:** sin cambios. **Contrato:** misma forma; cambia cómo se calculan `budget` y `remaining` del resumen de un proyecto.

| Pieza | Qué hace |
|---|---|
| `ProjectProgressCalculator` | El presupuesto es el total manual. Si no hay, la suma de los trabajos |

## G36. Paso 25 implementado: el monto de la meta es el que puso la persona

**Estado:** hecho. Decisiones en `docs/adr/0032`. **Base de datos:** sin cambios. **Contrato:** un campo nuevo en `Goal`, `targetFromItems`; cambia cómo se calculan `targetAmount`, `remaining` y `progressPct`.

| Pieza | Qué hace |
|---|---|
| `SavingsGoal.target()` | El monto manual. Si no hay, la suma de los rubros |
| `SavingsGoal.targetFromItems()` | Si el monto es esa suma. La web lo usa para no enviarlo al editar: quedaría fijo |
| `SavingsLedgerHooks` | Al editar el movimiento de un aporte, el aporte copia también su nota (antes, solo la fecha y el monto) |

## G37. Paso 26 implementado: cambiar mi nombre, y un historial que dice de cuál se trata

**Estado:** hecho. Decisiones en `docs/adr/0033`. **Base de datos:** sin cambios. **Contrato:** una operación nueva, `PUT /me`; en `AuditEntry`, `changes` trae más campos al editar.

| Pieza | Qué hace |
|---|---|
| `UpdateProfileService` | Cambia el nombre de quien hace la petición |
| `ChangeSet.identified()` | Al editar, añade a los cambios lo que identifica al objeto, con `before` y `after` iguales |
| `ChangeLog.updated()` | Lo usa para todas las entidades; `ConfirmTransactionService` también |
| `PayInstallmentService` | El pago de una cuota lleva la descripción de la compra |

## G38. Paso 27 implementado: eliminar mi cuenta o un espacio

**Estado:** hecho. Decisiones en `docs/adr/0034` a `0037`. **Base de datos:** V14, V15 y V16. **Contrato:** `POST` y `DELETE` en `/me/deletion` y en `/workspaces/{id}/deletion`; `POST /workspaces/{id}/transfer` y `/leave`; `deletionAt` en `User` y `Workspace`, `deletionReason` en `Workspace`, `userName` en `AuditEntry`, `createWorkspace` en `RegisterRequest`, `leaving` en `Member`; códigos `ACCOUNT_LEAVING`, `SPACE_DECISION_REQUIRED`, `NEW_OWNER_LEAVING`, `DELETION_SCHEDULED`, `INVITATION_NOT_SENT` y `LAST_WORKSPACE`; `INVITE` y `email` en `SpaceChoice`, rol `OWNER` y `password` al invitar, `handoverAt` y `otherWorkspaces` al ver una invitación.

| Pieza | Qué hace |
|---|---|
| `DeleteAccountService.request()` | Exige la contraseña (10 intentos en 15 minutos) y una decisión por cada espacio propio con más miembros. Programa la fecha, cierra sus sesiones y avisa por correo |
| `LeavingAccount` | Lo único que puede pedir quien está eliminando su cuenta. `JwtConfig` marca su token al leerlo y `SecurityConfig` le niega lo demás |
| `DeleteAccountService.eraseDue()` | Elimina las cuentas cuyo plazo pasó, cada una en su transacción. Vuelve a leer a la persona ya reservada, por si se arrepintió |
| `DeleteWorkspaceService` | Eliminar un espacio, conservarlo, pasarlo a otro miembro y salir de él. `eraseDue()` borra los que cumplieron su plazo |
| `PasswordConfirmation` | Pide la contraseña antes de lo irreversible, con un límite de intentos común |
| `SpaceHandover` | Cambia el dueño de un espacio y lo anota en el historial |
| `HeirInvitations`, `InvitationMail` | Invitar a alguien de fuera a quedarse con un espacio, y los límites de envío que comparte con las demás invitaciones |
| `LostHeirs` | Si la persona elegida se va, asegura al dueño 3 días para elegir a otra |
| `DeletionNotices` | Los correos: a quien elimina su cuenta, a la persona elegida y al dueño si esa persona ya no puede recibir el espacio |
| `AccountErasureJob` | Los ejecuta cada hora (`ACCOUNT_DELETION_JOB_INTERVAL`) |
| `User.erased()` | Los datos con los que se queda la fila: «Usuario eliminado» y un número que sale de su id |
| `AccountErasureParticipant` | Lo implementa un módulo que guarde el nombre de una persona. Hoy, el historial (`MemberNameEraser`) |

- Una tabla nueva con datos de un espacio cita `workspaces` con `ON DELETE CASCADE`. `AccountDeletionTest` mira el esquema y falla si queda alguna fila, o si no se le añaden datos.
- Un dato personal nuevo se borra en `R2dbcAccountDeletionRepository.erase()` o con un `AccountErasureParticipant`.
- Las invitaciones y las bajas reservan la fila del dueño (`findByIdForUpdate`): nadie entra mientras se decide.
- Una persona puede no tener ningún espacio: ningún caso de uso puede dar por hecho que exista uno.

## G39. Paso 28 implementado: copia de seguridad

**Estado:** hecho. Decisiones en `docs/adr/0038`. **Base de datos:** sin migración. **Contrato:** `GET /backups`, `POST /backups/restore` y el código `BACKUP_INVALID`.

| Pieza | Qué hace |
|---|---|
| `BackupTable`, `Column` | Qué tablas y columnas lleva una copia, en qué orden se cargan y qué valores se aceptan |
| `BackupService.download()` | Lee todo en una transacción, con los datos de un mismo instante, y escribe un archivo temporal que se borra al enviarse |
| `BackupService.restore()` | Crea el espacio, guarda las filas y, si sustituye a otro, lo deja por eliminarse. Todo en una transacción |
| `BackupLoad` | Una carga en curso: agrupa las filas y les da ids nuevos |
| `R2dbcBackupStore` | El SQL de leer y guardar cualquier tabla de la copia |
| `WorkspaceRestoration` | La puerta de `identity`: crear el espacio y retirar el anterior |

- Una tabla o columna nueva se añade a `BackupTable`, o a las que no se copian en `BackupTest`.
- Un cambio que las copias anteriores no cumplan sube `Backup.VERSION` y exige seguir leyendo las viejas.
- Hay dos copias a la vez como máximo, entre todas las personas: cada una ocupa una conexión a la base.

### Cuotas dentro del pago de la tarjeta (misma rama)

Decisiones en `docs/adr/0039`. **Base de datos:** V17 (`installments.interest_transaction_id`). **Contrato:** `PUT /installment-plans/{planId}/installments/{number}/paid`, el campo `paidSeparately` en cada cuota pagada, el código `INSTALLMENT_PAID_SEPARATELY` y la acción `REOPEN` en el historial.

| Pieza | Qué hace |
|---|---|
| `MarkInstallmentService` | Marca una cuota o la vuelve a pendiente, y anota o borra su interés en la tarjeta |
| `PaymentKeys` | Cómo empiezan las claves de los movimientos del módulo. Con ellas se sabe si una cuota se pagó por separado |
| `InstallmentsLedgerHooks` | Al borrar un pago, reabre todas sus cuotas y borra sus intereses |

## G40. Paso 29 implementado: color de la app y base a mano

**Estado:** hecho; probado con Postman (colección 19). Decisiones en `docs/adr/0040` y `0041`. **Base de datos:** V18 (`users.accent_color`). **Contrato:** `PUT /me/appearance` y el campo `accentColor` en `User`.

| Pieza | Qué hace |
|---|---|
| `AccentColor` | Los ocho colores. Uno nuevo se añade aquí, en el contrato y en una migración |
| `UpdateProfileService.updateAppearance()` | Lo cambia. No se anota en el historial |
| `db/generar.py` | Escribe `db/finanzas-schema.sql` y `db/cambios/` a partir de las migraciones |
| `ManualDatabaseTest` | Compara la base creada o actualizada a mano con la del backend |

- **Tras añadir una migración**, ejecuta `python db/generar.py`: si no, `ManualDatabaseTest` falla.

## G41. Paso 30 implementado: español e inglés

**Estado:** hecho; probado con Postman (colección 20). Decisiones en `docs/adr/0042`. **Base de datos:** sin cambios; usa `users.locale`, que ya existía. **Contrato:** `PUT /me/language`.

| Pieza | Qué hace |
|---|---|
| `RequestLanguage` | El idioma de la petición (`Accept-Language`), en el contexto de Reactor. Sin petición en curso, español |
| `resources/i18n/en.txt` | Los mensajes: `español => inglés`. `{}` es un dato; `{t}`, un trozo que también se traduce |
| `Translations` | Traduce al responder (`GlobalExceptionHandler`, `ProblemJsonWriter`, historial, reportes e importación) |
| `EmailTexts` | Los correos, en `SpanishEmails` y `EnglishEmails`; el diseño, en `EmailLayout` |
| `TranslationsTest` | Lee el código y falla si un mensaje no está en `en.txt` o si ahí sobra uno |

- **Un mensaje nuevo** se escribe en español donde siempre y se añade a `en.txt`.
- **El CSV** (`TransactionCsv`) sale en el idioma de la petición. Una columna o palabra nueva se añade también a `ImportColumn` o `RowValues`, o el archivo no se podría volver a cargar.
- **Un correo nuevo** se añade a `EmailTexts`: si falta en un idioma, no compila.
- **Correos:** en el idioma de quien los recibe. Si no tiene cuenta, en el de quien lo envía.
- **Lo que escribe el servidor** («Mis finanzas», «Intereses y comisiones», las notas de las cuotas) nace en el idioma de la petición y después no cambia. Las categorías se buscan por los dos nombres, para no crear una repetida.

## G42. Paso 31 implementado: límites de uso y producción

**Estado:** hecho; probado con Postman (colección 21). Decisiones en `docs/adr/0043`; cómo publicar, en `docs/07-DESPLIEGUE.md`. **Base de datos:** V19 (máximo de 120 cuotas y `users.deletion_reminded_at`). **Contrato:** `version` al editar un movimiento, `exchangeRate` en pagos de proyecto, pagos acordados y compras en cuotas, y los códigos `TRANSACTION_CHANGED`, `MEMBERS_CHANGED`, `TOO_MANY_WORKSPACES`, `TOO_MANY_RULES`, `TOO_MANY_PLANS` y `SERVICE_BUSY`.

| Pieza | Qué hace |
|---|---|
| `BodyLimits` | Cuánto puede ocupar el cuerpo de cada ruta. Una ruta nueva que reciba archivos se añade aquí |
| `Turns` | Cuántos trabajos pesados se hacen a la vez, entre todos y por persona |
| `Downloads` | Escribe una descarga en disco y después la envía |
| `BusyDatabase` | Responde 503 cuando no hay conexiones libres o una consulta tarda demasiado |
| `BackupTable.accept()`, `maxRows()` | Los topes de lo que se carga de una copia |
| `GenerateDueTransactionsService` | Genera los fijos por espacios y con topes |
| `SendingLimits`, `EmailQuota.tryUseReserved()` | Correos por persona y por destinatario, y la parte reservada del día |
| `MembershipRepository.lock()` | Reserva el espacio antes de cambiar sus miembros. Todo cambio de miembros empieza por ahí |
| `BrevoEmailAdapter` | Envía por la API web de Brevo |
| `application-prod.yaml`, `ProductionSettings` | El perfil de producción y lo que se comprueba antes de arrancar |
| `db/usuarios.sql`, `db/respaldo.sh`, `db/restaurar.sh` | El usuario del API y las copias de toda la base |

- **Una variable obligatoria nueva** se añade a `ProductionSettings`, a su prueba y a `07-DESPLIEGUE.md`.
- **El usuario del API no puede cambiar tablas:** todo `ALTER` va en una migración.

# PARTE II · Referencia

(Las referencias "sección N" de esta parte siguen la numeración de `finanzas-diseno.md`.)

## 3. Arquitectura

### 3.1 Monolito modular

Un solo backend desplegable, dividido en módulos con límites claros. Describe **cómo se despliega** (una unidad) y **cómo se separa el código** (módulos).

### 3.2 Arquitectura hexagonal (puertos y adaptadores) dentro de cada módulo

**Respuesta a la pregunta: sí.** Monolito modular y arquitectura hexagonal no compiten, se complementan: el monolito modular define los límites *entre* módulos; la hexagonal define la estructura *dentro* de cada uno. Si un módulo crece, se puede extraer a servicio porque ya tiene sus puertos definidos.

```
                 ┌───────────────────────────────────────────────┐
  HTTP / Jobs ──►│ adapter.in   (controllers, schedulers, listeners)│
                 └───────────────┬───────────────────────────────┘
                                 │ llama a
                 ┌───────────────▼───────────────────────────────┐
                 │ application                                    │
                 │  port.in  (casos de uso: interfaces)           │
                 │  service  (implementa los casos de uso)        │
                 │  port.out (repositorios, reloj, eventos...)    │
                 └───────────────┬───────────────────────────────┘
                                 │ usa
                 ┌───────────────▼───────────────────────────────┐
                 │ domain (entidades, value objects, reglas,      │
                 │         eventos de dominio) — Java puro        │
                 └───────────────────────────────────────────────┘
                                 ▲ implementan port.out
                 ┌───────────────┴───────────────────────────────┐
                 │ adapter.out (R2DBC, storage, reloj, email...)  │
                 └───────────────────────────────────────────────┘
```

**Regla de dependencia:** las flechas de código apuntan siempre hacia adentro. `domain` no importa nada de `application` ni de `adapter`. `application` no importa nada de `adapter`. Los adaptadores dependen de los puertos, nunca al revés.

### 3.3 Estructura de paquetes

```
com.tuapp
├── identity/      usuarios, login, workspaces, roles
├── ledger/        cuentas, categorías, transacciones (núcleo)
├── recurring/     gastos fijos automáticos
├── installments/  compras en cuotas y estados de cuenta de tarjeta
├── projects/      proyectos, áreas, trabajos
├── savings/       metas, aportes, proyecciones, ficha
├── reports/       lectura agregada (CQRS ligero)
├── imports/       CSV / Excel
├── shared/        kernel compartido mínimo: Money, WorkspaceId, errores base
└── bootstrap/     configuración Spring, seguridad, wiring

cada módulo:
ledger/
├── api/                    lo ÚNICO que otros módulos pueden usar (interfaces y eventos públicos)
├── domain/                 modelo y reglas (sin Spring, sin Reactor)
├── application/
│   ├── port/in/            RegisterTransactionUseCase, ...
│   ├── port/out/           TransactionRepository, AccountRepository, ...
│   └── service/            RegisterTransactionService, ...
└── adapter/
    ├── in/web/             controllers, DTOs, mappers
    └── out/persistence/    repositorios R2DBC, filas, mappers
```

### 3.4 Reglas entre módulos

- Un módulo solo usa el paquete `api` de otro. Nunca su `domain`, `application` ni `adapter`.
- Dependencias permitidas: `savings`, `projects`, `installments`, `recurring`, `reports`, `imports` → `ledger`. **`ledger` no depende de ninguno de ellos.**
- Para reaccionar a hechos se usan eventos (`TransactionPosted`, `InstallmentPaid`), no llamadas cruzadas.
- **Integridad vs acoplamiento:** `transactions` tiene columnas `project_id`, `project_item_id`. En BD llevan clave foránea (integridad), pero en el código `ledger` solo conoce un value object `ProjectRef(UUID)`. El monolito comparte BD por pragmatismo; el código sigue desacoplado.
- Estas reglas se **verifican con pruebas automáticas** (sección 11.8).

### 3.5 CQRS ligero para reportes

Las escrituras pasan por casos de uso con dominio rico. Las lecturas pesadas (reportes, calendario semanal, promedios) usan **puertos de consulta** con SQL directo y devuelven DTOs de lectura, sin reconstruir agregados. El módulo `reports` es de solo lectura y no necesita dominio rico.

### 3.6 Decisión sobre Reactor en la capa de aplicación

Los puertos y casos de uso devuelven `Mono`/`Flux` (WebFlux es el stack elegido). **`domain` permanece sin Reactor ni Spring**: las reglas son funciones y objetos síncronos y puros; la composición reactiva ocurre en `application`. Se documenta como ADR.

### 3.7 Stack

| Capa | Tecnología | Nota |
|---|---|---|
| Backend | Java 21, Spring Boot, WebFlux | Stack conocido |
| Datos | R2DBC + PostgreSQL | SQL explícito; `date_trunc`, JSONB, agregaciones |
| Migraciones | Flyway (con dependencia JDBC solo para migrar) | |
| Seguridad | Spring Security + JWT (access corto + refresh rotativo) | Login con Google más adelante |
| Archivos (fotos de metas) | En PostgreSQL (`asset_contents`) | Una sola copia de seguridad; si crecen mucho, otro adaptador de `CoverAssetRepository` |
| Correo | Puerto `SendEmailPort` con adaptadores SMTP y de log; Mailpit en desarrollo (ver sección 4) |
| Frontend | Angular + PWA | Ver sección 12 |
| Despliegue | Docker Compose, VPS o Railway/Fly.io | HTTPS y backups obligatorios |

> **Nota honesta sobre WebFlux:** para una app personal es más de lo necesario y R2DBC no tiene ORM. Es una decisión consciente (stack conocido). Si hubiera fricción, Spring MVC con virtual threads es la alternativa; gracias a la arquitectura hexagonal el cambio quedaría contenido en los adaptadores y en los puertos.

### 3.8 Repositorios

| Repo | Contenido |
|---|---|
| `finanzas-api` | Backend (monolito modular hexagonal) |
| `finanzas-web` | Frontend Angular PWA |
| `finanzas-deploy` | Solo despliegue: `docker-compose.yml`, Nginx, `.env.example`, scripts de backup. Mantiene limpios los repos de código. Cada app (api y web) trae su propio `Dockerfile`; deploy solo usa las imágenes |

El contrato es la API, documentada con **OpenAPI** (`springdoc-openapi`). Angular genera sus clientes desde ese contrato.

---

## 4. Identidad, workspaces y roles

```
users(id, email, password_hash, name, created_at)
workspaces(
  id, name, base_currency,                      -- cualquier moneda ISO (PEN, USD, EUR...)
  timezone,                                     -- IANA, detectada al crear (ej. America/Lima)
  week_starts_on,                               -- MONDAY | SUNDAY
  card_accounting_mode,                         -- ON_PAYMENT (por defecto) | ON_PURCHASE
  created_at
)
memberships(user_id, workspace_id, role)       -- OWNER | EDITOR | VIEWER
refresh_tokens(id, user_id, token_hash, expires_at, revoked_at, replaced_by)
```

| Rol | Permisos |
|---|---|
| `OWNER` | Todo, incluida la gestión de miembros y borrar el workspace |
| `EDITOR` | Crear y editar movimientos, proyectos, metas, cuotas |
| `VIEWER` | Solo ver reportes y saldos |

### Cuentas de usuario y espacios

- Cada persona crea su cuenta y **recibe su propio espacio**, del que es dueña. Puede crear más espacios (personal, hogar, negocio) y pertenecer a espacios de otras personas con otro rol. Cambia entre ellos con el selector de espacios.
- Roles: **Dueño**, **Editor** (por ejemplo un socio) y **Visualizador** (por ejemplo quien audita). Un espacio tiene un dueño; la transferencia de propiedad queda para después.
- **No existe administrador global que vea finanzas.** Cada espacio lo ven solo sus miembros. Si más adelante hace falta soporte, se puede agregar un rol de plataforma limitado a gestionar cuentas (bloquear o desbloquear), sin acceso a datos financieros y con auditoría.
- Quien aloja la base de datos puede leerla técnicamente; por eso no habrá pantallas ni endpoints que expongan datos de otros espacios.
- Cada espacio es independiente (datos, moneda y miembros). Todos usan la misma app y los mismos módulos; en Ajustes se activan o desactivan los módulos de cada espacio (Cuotas, Metas de ahorro, Proyectos, Reportes). Resumen, Semana y Cuentas siempre están.
- **Dónde va una meta o un proyecto:** en el espacio cuyo dinero se usa. Ahorrar para un local con dinero personal es una meta de "Mis finanzas"; comprarlo con dinero del negocio es un proyecto de "Negocio". No hay transferencias entre espacios: el aporte de uno a otro se anota de cada lado (egreso en uno, ingreso en el otro). Idea futura: una vista consolidada de solo lectura para quien es dueño de varios espacios.

```
invitations(id, workspace_id, email, role, token_hash, expires_at, accepted_at, revoked_at, invited_by)
password_reset_tokens(id, user_id, token_hash, expires_at, used_at)
```

**Flujo de invitación:** el dueño escribe el correo y el rol → el sistema envía un correo con un enlace de un solo uso (caduca en 7 días, guardado como hash) → quien lo recibe abre el enlace: si ya tiene cuenta, inicia sesión y acepta; si no, crea su cuenta (con el correo de la invitación fijo) y entra directo al espacio. Además conserva su propio espacio. Si ya tiene cuenta, también ve la invitación pendiente dentro de la app. El dueño también puede compartir ese mismo enlace por WhatsApp o copiarlo, sin pasar por correo. El enlace lleva el token en el fragmento (`#token=...`), que el navegador no envía al servidor; el frontend lo lee y lo manda en el cuerpo de `POST /invitations/...`. Aceptar exige sesión con el mismo correo de la invitación.

**Flujo de recuperar contraseña:** pedir enlace con el correo → respuesta siempre genérica ("si el correo existe, te llegará un enlace") para no revelar qué correos están registrados → enlace de un solo uso (caduca en 15 minutos) → nueva contraseña → se revocan todos los refresh tokens. Dentro de Ajustes también hay "Cambiar contraseña" (pide la actual).

**Alta de cuenta y primer uso:** crear cuenta → se crea el usuario y su espacio → configuración inicial única (nombre del espacio, moneda base, zona horaria detectada, criterio de tarjetas, primera cuenta).

**Zona horaria:** el navegador la detecta (`Intl.DateTimeFormat().resolvedOptions().timeZone`) y se propone al crear el espacio, editable. No cambia sola: si luego se abre desde otra zona, la app pregunta si se quiere cambiar la del espacio, para no alterar los límites de semana y mes de datos existentes.

### Envío de correos (invitaciones y recuperación de contraseña)

Enviar un correo siempre pasa por un servidor SMTP, propio o de un proveedor; el código solo le habla. En Spring Boot se usa `JavaMailSender` (`spring-boot-starter-mail`) ejecutado fuera del hilo reactivo, o la API HTTP del proveedor. En la arquitectura hexagonal es un puerto con varios adaptadores intercambiables:

- Puerto `SendEmailPort` en `application`.
- `SmtpEmailAdapter`: host, puerto, usuario y clave por variables de entorno.
- `LoggingEmailAdapter`: solo escribe el correo en el log; sirve sin servidor.
- Opcional: un adaptador de la API de un proveedor.

**Desarrollo:** Mailpit (SMTP falso de código abierto) como servicio en el `docker-compose`: SMTP en el puerto 1025 e interfaz web en el 8025 para ver los correos. No envía nada real.

**Producción** (cifras vistas en octubre y noviembre 2026; verificar antes de contratar):

| Opción | Costo para uso personal | Notas |
|---|---|---|
| Proveedor transaccional con plan gratis (Resend: 3,000 al mes con tope de 100 al día; Brevo: 300 al día) | 0 | Buena entrega; piden verificar un dominio. SendGrid ya no tiene plan gratis y Amazon SES quitó su capa gratuita a cuentas nuevas en julio 2026 (cobra por cada mil) |
| SMTP de Gmail u Outlook con contraseña de aplicación | 0 | Volumen muy bajo, sale desde una cuenta personal; aceptable para empezar |
| SMTP propio (por ejemplo Postfix) | Solo el servidor | Exige SPF, DKIM, DMARC y una IP con buena reputación; muchos VPS bloquean el puerto 25; suele caer en spam. No recomendado |

Se recomienda un dominio propio con SPF, DKIM y DMARC configurados. Con un volumen personal, el costo esperado es cero.

**Invitar por WhatsApp o enlace:** el diálogo de invitación ofrece tres canales con el mismo enlace de un solo uso: **correo**, **WhatsApp** y **copiar enlace**. El botón de WhatsApp abre `https://wa.me/?text=<mensaje con el enlace>`: WhatsApp se abre con el mensaje listo y el dueño solo elige el contacto y envía. No usa API de WhatsApp ni tiene costo. La recuperación de contraseña sí necesita correo (más adelante pueden sumarse códigos de recuperación).

**Plan para la demo:** Mailpit en desarrollo y, para probar con correos reales, el SMTP de Gmail u Outlook con contraseña de aplicación (requiere verificación en dos pasos y envía desde esa cuenta) o el plan gratis de un proveedor. El adaptador SMTP se configura solo con variables de entorno (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD`, `MAIL_FROM`), así que pasar de uno a otro no toca el código. Invitación por WhatsApp o enlace disponible desde el inicio. Para producción se recomienda un proveedor con dominio propio.

Aislamiento de datos:
- Toda tabla de negocio tiene `workspace_id`.
- **Todo puerto de repositorio exige `WorkspaceId` como parámetro**; no existe un método que consulte sin él. Es imposible olvidar el filtro.
- El `workspace_id` sale del token y la membresía, nunca de un parámetro sin validar.
- Prueba automática por módulo: un usuario del workspace A nunca ve datos del B.
- Defensa extra opcional más adelante: Row Level Security en PostgreSQL.

---

## 5. Reglas de dominio

1. Un movimiento = un registro; las vistas son consultas.
2. **Criterio de tarjetas** (opción del espacio, por defecto `ON_PAYMENT`): *al pagar* — las compras con tarjeta se ven en Semana pero no suman al balance del mes, y el pago de la tarjeta suma como egreso; *al comprar* — la compra suma el día que se hace y el pago de la tarjeta es transferencia (no suma). Se usa una sola de las dos formas para no contar doble. Una devolución en la tarjeta y un traspaso entre tarjetas no suman en "al pagar". La tabla caso por caso está en `05-PLAN.md`, paso 5. Los reportes excluyen siempre los demás movimientos entre cuentas propias (aportes a ahorro, pagos de cuotas en modo "al comprar"). En modo "al pagar" se agrega la vista "Compras con tarjeta por categoría" para no perder el detalle.
3. La semana empieza según el espacio (`week_starts_on`) y "hoy" se calcula con su zona horaria. Las consultas agrupan con esa zona y ese inicio de semana.
4. Estados de trabajos de proyecto y de cuotas se derivan; no se escriben a mano.
5. Proyectos y metas nacen con solo el nombre; cada detalle es opcional y se puede agregar o quitar después.
6. El total de un proyecto o de una meta es el que puso la persona; sus trabajos o rubros son partes de él. Sin total manual, vale la suma de ellos.
7. Pagar una tarjeta se **registra** en la app; la app no se conecta al banco ni ejecuta pagos. `payment_url` es solo un acceso directo opcional.
8. Fechas de corte y pago de tarjeta: valor por defecto en la cuenta, ajustable por mes en `card_statements`.
9. Nada se borra físicamente; todo cambio relevante queda en `audit_log`.
10. Una transferencia es mover dinero propio entre cuentas propias; pagarle a otra persona (Yape, transferencia) es un egreso.
11. Los montos se muestran con la moneda de su cuenta; los totales, con la moneda base del espacio.

---

### Reglas derivadas que viven en el dominio

Un proyecto es cualquier cosa con presupuesto, trabajos y pagos: una obra de construcción, una compra grande, un evento. En la interfaz se llama **Proyectos**.

```
projects(
  id, workspace_id, name,
  status,                       -- IDEA | PLANNED | IN_PROGRESS | DONE | CANCELLED
  budget_total NULL,            -- estimado global manual (opcional)
  location NULL, responsible NULL            -- responsable o proveedor (opcional, genérico), start_date NULL, end_date NULL, note NULL
)

project_areas(id, project_id, name, sort_order)                  -- opcional (cocina, sala)

project_items(                                                    -- opcional ("trabajos")
  id, project_id, area_id NULL, name, budget_amount,
  start_date NULL, end_date NULL, sort_order
)
```

Pagos y cronograma de pagos: **no hay tabla aparte**.
- Un pago real es una transacción `POSTED` con `project_id` y, si se quiere, `project_item_id`.
- Un pago acordado a futuro ("4 pagos de S/ 500") son transacciones `PLANNED` con su fecha esperada. "Pago 3 de 4" se deriva del orden por fecha.
- Un pago puede ir solo a el proyecto (sin trabajo) y también cuenta.

Reglas derivadas (se calculan):

| Dato | Regla |
|---|---|
| Pagado de un trabajo | suma de egresos `POSTED` con ese `project_item_id` |
| Estado de un trabajo | 0 → Pendiente · menor al presupuesto → Adelanto · igual → Pagado · mayor → Sobre presupuesto. Sin presupuesto (0), con algo pagado → Pagado |
| Presupuesto del proyecto | `budget_total` manual; si no hay: suma de los presupuestos de los trabajos; si no: sin presupuesto |
| Pagado del proyecto | suma de egresos `POSTED` con ese `project_id` (con o sin trabajo), en la moneda base |
| Falta pagar | presupuesto − pagado (solo si hay presupuesto) |
| Duración | de `start_date` a `end_date`, o del primer al último trabajo con fechas |

Sin duplicados: registrar desde Proyectos, desde Semana o desde el registro rápido crea el **mismo** tipo de movimiento. La interfaz avisa si ya existe uno con igual monto, fecha y cuenta.

```
savings_goals(
  id, workspace_id, name,
  status,                       -- IDEA | ACTIVE | PAUSED | ACHIEVED | CANCELLED
  target_amount NULL, currency,
  target_date NULL, date_precision NULL,       -- MONTH | DAY ("julio 2027")
  planned_monthly NULL, expected_return_rate NULL,
  linked_account_id NULL, priority,
  -- ficha (todo opcional)
  destination NULL, duration_label NULL, motivation_quote NULL,
  cover_asset_id NULL, notes NULL,
  achieved_at
)

goal_places(id, goal_id, name, note, estimated_cost NULL, visited, sort_order)   -- lugares por visitar
goal_items(id, goal_id, name, amount, sort_order)                                  -- presupuesto por rubros
assets(id, workspace_id, kind, storage_key NULL, mime, size_bytes, created_at)
asset_contents(asset_id, workspace_id, content)

savings_contributions(
  id, goal_id, workspace_id, date, amount,     -- positivo = aporte, negativo = retiro
  transaction_id NULL, note, created_by, created_at, deleted_at
)
```

Reglas:
- Si existen `goal_items`, `target_amount` **se calcula** como su suma. Si no, vale el monto manual. Sin ninguno, la meta es una "idea" sin proyección.
- Aporte **vinculado** (hay `TRANSFER` real a la cuenta de ahorro) o **solo seguimiento** (sin mover saldos). Ambos modos soportados. Un aporte nunca es un gasto.
- `goal_places.estimated_cost` puede alimentar el rubro "Paseos"; es informativo, no obliga a que cuadre.

Cálculos (siempre derivados):

| Dato | Fórmula |
|---|---|
| Ahorrado | suma de aportes |
| Falta | `target_amount − ahorrado` |
| Avance % | `ahorrado / target_amount` |
| Meses restantes (aporte `m`) | `ceil(falta / m)` |
| Fecha estimada | hoy + meses restantes |
| Aporte necesario (hay fecha) | `falta / meses_hasta_fecha` |
| Opciones por plazo | para 1, 2, 3, 5, 7, 10 y 15 años: `falta / (años × 12)`; marca "alcanzable" si es ≤ al promedio real de aporte |
| Plazo libre | el usuario escribe N años y se calcula `falta / (N × 12)` |
| Promedio real | promedio de aportes de los últimos N meses |
| Con rendimiento `r` | `i = (1+r)^(1/12) − 1` y fórmula de anualidad; si `r = 0`, fórmulas simples |

```
installment_plans(
  id, workspace_id, card_account_id, description,
  purchase_transaction_id NULL,
  principal_amount, installments_count,
  interest_type,                -- NONE | RATE
  annual_rate NULL, first_due_date, status   -- ACTIVE | DONE
)

installments(
  id, plan_id, number, due_date,
  estimated_amount, actual_amount NULL,
  payment_transaction_id NULL,
  status                        -- PENDING | PAID | SKIPPED
)
```

Reglas:
- La compra se registra **una vez** como egreso el día que se hace (con su categoría).
- Cada cuota es un pago planificado a la tarjeta (`TRANSFER`), no un gasto nuevo.
- Los montos son **estimados**: al pagar se anota el real. Si el real supera la parte de capital, la diferencia (interés, desgravamen, comisión) se registra como egreso en la categoría "Intereses y comisiones". A la tarjeta solo llega el capital: su deuda queda en cero al pagar la última cuota, también en un plan con interés.
- Generación del cronograma: `estimated = principal / n` redondeado a 2 decimales; **la última cuota absorbe el resto** (ej. 3,400 en 6: 566.67 × 5 + 566.65). Con interés, se usa la fórmula de cuota fija.
- Deuda de tarjeta = compras − pagos. "Dentro de cuotas" = capital pendiente de planes activos. "Consumo del ciclo" = deuda − dentro de cuotas.
- Las cuotas pendientes alimentan "compromisos próximos" en Reportes.

## 6. Casos de uso por pantalla (a implementar)

| Pantalla | Qué muestra o permite | Casos de uso principales |
|---|---|---|
| Resumen | KPIs del mes, categorías, saldos, últimos movimientos, pendientes | `GetMonthlySummary`, `GetAccountBalances` |
| Semana | Calendario lunes a domingo, totales, promedio diario | `GetWeeklyView` |
| Registro rápido (móvil) | Egreso/ingreso/transferencia; si es proyecto: proyecto → trabajo → pago programado, saldo u otro | `RegisterTransaction`, `ConfirmPlannedTransaction` |
| Cuentas | Saldos, tarjetas (deuda, límite, corte/pago), registrar pago, abrir banco | `ManageAccounts`, `RegisterCardPayment` |
| Cuotas | Deuda total, dentro de cuotas, cronograma estimado vs real | `CreateInstallmentPlan`, `PayInstallment` |
| Metas | Lista, progreso, aportes, simulador, opciones por plazo | `CreateGoal`, `AddContribution`, `ProjectGoal` |
| Ficha de meta | Foto, destino, fecha, frase, lugares, presupuesto por rubros | `UpdateGoalProfile`, `ManageGoalPlaces` |
| Proyectos | Proyectos, áreas y trabajos, fechas, pagos acordados, estado | `CreateProject`, `ManageProjectItems`, `SchedulePayments` |
| Crear proyecto o meta | Formulario mínimo con extras opcionales ("+ Agregar") | `CreateProject`, `CreateGoal` |
| Reportes | Filtros, KPIs, gráficos, categorías vs promedio, compromisos | `GetReports*` |

Patrón de interfaz para lo opcional: el formulario de creación pide lo mínimo (nombre; opcionalmente monto) y muestra una lista "Después, cuando quieras" con botones "+ Agregar" por cada detalle. Los estados vacíos de cada sección invitan a agregar detalle sin exigirlo.

---

El contrato HTTP de cada caso de uso está en `02-API.md`; las tablas, en `01-BD.md`.

## 11. Buenas prácticas de backend (nivel senior)

### 11.1 SOLID aplicado

| Principio | Cómo se aplica aquí |
|---|---|
| **S**: responsabilidad única | Un caso de uso por clase (`RegisterTransactionService`, `PayInstallmentService`). El job de recurrentes no valida movimientos: llama al caso de uso |
| **O**: abierto/cerrado | Nuevas estrategias sin modificar las existentes: `ProjectionStrategy` (simple, con rendimiento), `ImportParser` por formato, `InterestStrategy` de cuotas |
| **L**: sustitución de Liskov | Cualquier implementación de un puerto (R2DBC, en memoria para pruebas) es intercambiable sin que el caso de uso lo note |
| **I**: segregación de interfaces | Puertos pequeños y específicos: `LoadTransactionPort` y `SaveTransactionPort`; consultas de reportes en puertos aparte |
| **D**: inversión de dependencias | `application` depende de puertos (interfaces); los adaptadores los implementan; Spring cablea en `bootstrap` |

### 11.2 Patrones de diseño (usar cuando aporten)

| Patrón | Dónde |
|---|---|
| Hexagonal (puertos y adaptadores) | Estructura de cada módulo |
| Value Object | `Money`, `WorkspaceId`, `DateRange`, `Percentage`, `ProjectRef` |
| Fábricas con invariantes | `Transaction.expense(...)`, `Transaction.transfer(...)` validan reglas al construir |
| Repository (puerto) | Acceso a agregados, siempre con `WorkspaceId` |
| Strategy | Proyección de metas, cálculo de cuotas e interés, parsers de importación |
| Domain Events / Observer | `TransactionPosted`, `InstallmentPaid`, `GoalAchieved` |
| Specification / Query Object | Filtros de movimientos |
| Template Method | Pipeline de importación (leer → validar → mapear → deduplicar) |
| Adapter / ACL | Formatos CSV de bancos traducidos a un modelo interno |
| CQRS ligero | Escritura con dominio rico; lectura con SQL directo |
| Unit of Work | `TransactionalOperator` en la capa de aplicación |

Regla anti sobre-ingeniería: no crear una abstracción hasta tener dos casos reales que la justifiquen.

### 11.3 Dominio rico

La lógica vive en el dominio, no en servicios anémicos ni en controladores. Ejemplos de reglas puras y probadas aisladamente: estado de un trabajo según lo pagado, generación del cronograma de cuotas (la última absorbe el resto), proyecciones de metas, invariantes de transferencias, cálculo de saldo.

`Money` encapsula `BigDecimal` + moneda, rechaza operaciones entre monedas distintas y centraliza el redondeo (`HALF_UP`, 2 decimales). Nada de `BigDecimal` suelto en el dominio.

### 11.4 Esqueleto de referencia

```java
// application/port/in
public interface RegisterTransactionUseCase {
  Mono<TransactionId> register(RegisterTransactionCommand command);
}

// application/port/out
public interface SaveTransactionPort {
  Mono<Transaction> save(Transaction transaction);
}
public interface LoadAccountPort {
  Mono<Account> load(WorkspaceId workspaceId, AccountId accountId);
}

// application/service
// la transacción se aplica con TransactionalOperator al cablear el servicio (bootstrap)
class RegisterTransactionService implements RegisterTransactionUseCase {
  private final LoadAccountPort accounts;
  private final SaveTransactionPort transactions;
  private final DomainEventPublisher events;
  private final Clock clock;

  public Mono<TransactionId> register(RegisterTransactionCommand c) {
    return accounts.load(c.workspaceId(), c.accountId())
            .map(account -> Transaction.expense(c.workspaceId(), account, c.money(), c.date(), clock))
            .flatMap(transactions::save)
            .doOnNext(t -> events.publish(new TransactionPosted(t.id())))
            .map(Transaction::id);
  }
}
```

### 11.5 Programación reactiva (WebFlux/R2DBC)

- Nunca bloquear el hilo reactivo (`block()`, I/O bloqueante). Si hay trabajo bloqueante (Flyway, hashing pesado), aislarlo con `Schedulers.boundedElastic()`.
- Transacciones con `TransactionalOperator` en la capa de aplicación, no en controladores ni dominio.
- Propagar contexto (id de correlación, usuario, workspace) con el `Context` de Reactor.
- Manejar errores con un `@RestControllerAdvice` que traduzca excepciones de dominio a `ProblemDetail` (404, 409, 422).
- Paginación por cursor y `limit` máximo; nunca devolver colecciones sin tope.
- Reintentos solo en operaciones idempotentes.

### 11.6 Base de datos

Flyway con migraciones inmutables (`V1__...`, `V2__...`); restricciones `CHECK`/FK/`UNIQUE` como segunda línea de defensa del dominio; `NUMERIC(14,2)`; `timestamptz`; índices del 5.10 revisados con `EXPLAIN`; bloqueo optimista con `version`; borrado lógico con índices parciales.

### 11.7 Seguridad

- Contraseñas con Argon2id (o BCrypt con costo alto). Nunca en logs.
- Tokens de invitación y de recuperación: de un solo uso, con caducidad, guardados como hash; respuesta genérica al pedir recuperación (sin revelar qué correos existen); al cambiar la contraseña se revocan los refresh tokens. Los correos salen por un puerto con adaptador (Mailpit en desarrollo). Los tokens viajan siempre en el cuerpo (nunca en la ruta ni en la query) y los enlaces los llevan en el fragmento `#`.
- JWT de acceso corto (≈15 min) y refresh con rotación, guardado como hash y revocable.
- Limitar intentos de login (rate limiting) y bloqueo temporal.
- Autorización por rol y por workspace en cada caso de uso, no solo en el controlador.
- Validación de entrada con Bean Validation en el borde y reglas en el dominio.
- CORS restringido, cabeceras de seguridad, HTTPS siempre, secretos en variables de entorno.
- Subida de archivos: validar tipo y tamaño, nombres generados, almacenamiento fuera del webroot.
- Dependencias escaneadas (Dependabot/OWASP Dependency-Check). Referencia: OWASP ASVS.

### 11.8 Pruebas

| Nivel | Qué | Herramientas |
|---|---|---|
| Unitarias de dominio | Reglas puras, `Money`, cronograma de cuotas, proyecciones | JUnit 5, AssertJ; jqwik para propiedades (la suma de cuotas siempre iguala el principal) |
| Casos de uso | Con adaptadores en memoria (fakes) y `StepVerifier` | Reactor Test |
| Adaptadores | Repositorios contra PostgreSQL real | Testcontainers |
| Web | Contratos y seguridad por rol | `WebTestClient`, validación del OpenAPI |
| **Arquitectura** | Que nadie rompa las reglas hexagonales ni los límites de módulos | ArchUnit (y opcionalmente la verificación de Spring Modulith) |
| Aislamiento de workspace | Usuario A nunca ve datos de B | Prueba por módulo |
| E2E | Flujos críticos en móvil y escritorio | Playwright |

Reglas de arquitectura verificadas en CI, por ejemplo:

```java
@ArchTest
static final ArchRule domain_is_pure =
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..application..", "..adapter..", "org.springframework..", "reactor..");

@ArchTest
static final ArchRule application_does_not_know_adapters =
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..");
```

Y otra que impide que un módulo use el `domain` o `adapter` de otro. Meta de calidad: el dominio con cobertura alta y con pruebas que verifican comportamiento, no solo líneas.

### 11.9 Observabilidad y operación

Logs con el `requestId` (X-Request-Id) en cada línea mediante MDC y propagación de contexto de Reactor; una línea de acceso por petición; nunca registrar contraseñas, tokens ni cuerpos completos. Actuator (`/health`, `/info`); métricas con Micrometer; manejo centralizado de errores (con `requestId`); configuración 12-factor.

### 11.10 Convenciones

Java 21 (records para DTOs y value objects, `sealed` donde modele estados); sin `null` en APIs públicas (usar `Optional` o tipos del dominio); inmutabilidad por defecto; paquetes por módulo y capa; commits convencionales; decisiones importantes registradas como **ADR** en `docs/adr/` (monolito modular, hexagonal, Reactor en application, dinero como `Money`, transacciones de pago de tarjeta como `TRANSFER`).

---

## 13. Calidad, entrega y despliegue

- **Definition of Done** de cada historia: pruebas de dominio y de caso de uso, prueba de adaptador si toca BD, reglas ArchUnit en verde, OpenAPI actualizado, cliente regenerado, responsive y accesibilidad revisados, migración Flyway incluida.
- **CI** (GitHub Actions o similar): compilar, pruebas, ArchUnit, lint, escaneo de dependencias, construcción de imágenes Docker.
- **Docker:** imágenes multi-etapa, usuario no root, `healthcheck`; `docker-compose` con Postgres, API, web y MinIO.
- **Entornos:** local (compose), producción (VPS o Railway/Fly.io con HTTPS).
- **Backups:** `pg_dump` diario automático, copia fuera del servidor y **prueba periódica de restauración**. Son datos financieros.
- **Configuración y secretos** por variables de entorno; `.env.example` sin valores reales.
- **Migraciones** inmutables; los cambios destructivos se hacen en dos pasos (agregar, migrar datos, luego quitar).

---

## 14. Decisiones tomadas (registro)

| Tema | Decisión |
|---|---|
| Estilo arquitectónico | Monolito modular con arquitectura hexagonal por módulo |
| Repos | Tres repos separados (api, web, deploy) |
| Frontend | Angular PWA, mobile-first |
| Reactor en `application` | Sí; `domain` sin Reactor ni Spring |
| Tarjetas | Corte y pago por defecto en la cuenta, ajustables por mes (`card_statements`) |
| Pago de tarjeta | Se registra como transferencia; no hay integración con bancos; enlace opcional `payment_url` |
| Pagos pendientes | `status = PLANNED` en la transacción |
| Aportes a metas | Vinculados o solo seguimiento |
| Cuotas | Compra como egreso único; cuotas como transferencias planificadas; real vs estimado; diferencia como "Intereses y comisiones" |
| Proyectos | Proyecto → áreas → trabajos; pagos como transacciones; estado derivado; todo opcional |
| Metas | Ficha, lugares y rubros opcionales; plazos sugeridos y plazo libre |
| Detalle | Nunca obligatorio; estado `IDEA` para proyectos y metas |
| Líneas de transacción (dividir un gasto en varias categorías) | Fuera de v1; se agrega después si hace falta |
| Tipo de cambio por fecha | Fuera de v1; `to_amount` manual en transferencias entre monedas |
| WebFlux vs MVC con virtual threads | WebFlux; reevaluable gracias a la hexagonal |
| Base de datos | PostgreSQL (driver R2DBC más probado con Spring, `date_trunc`, índices parciales, JSONB) |
| Repositorios | Tres: `api`, `web`, `deploy` |
| Tarjetas en el balance | Configurable por espacio; por defecto "al pagar" |
| Zona horaria y semana | Configurables por espacio; zona detectada al crear, sin cambio automático |
| Monedas | Moneda base y moneda por cuenta; tipo de cambio editable por movimiento con equivalente guardado; símbolo según la moneda |
| Espacios y roles | Cada persona con los espacios que cree o a los que la inviten; Dueño, Editor, Visualizador; sin administrador global con acceso a finanzas |
| Invitaciones | Por correo, enlace de un solo uso; si no hay cuenta se crea al aceptar |
| Contraseñas | Recuperación por correo con respuesta genérica; cambio dentro de Ajustes |
| Correo | Puerto con adaptador (SMTP o proveedor); Mailpit en desarrollo; Gmail para probar; Resend con dominio propio al publicar (ADR 0021) |
| Nombres de cuentas | Libres; sin cuentas por defecto; el tipo es solo una etiqueta de comportamiento |
| Nombre del módulo | "Proyectos" (antes "Obras"), en toda la interfaz |
| Módulos por espacio | Mismos módulos en todos los espacios, activables o desactivables en Ajustes; datos independientes sin transferencias entre espacios |
| Invitaciones | Por correo, por WhatsApp (enlace `wa.me`) o con enlace copiable |

---

## 15. Fases de implementación

| Fase | Contenido |
|---|---|
| **0** | Repos, CI, Docker Compose, esqueleto hexagonal con reglas ArchUnit, Flyway V1 **Entregada:** cascarón Spring Boot WebFlux con Gradle, migraciones Flyway V1 a V8, contrato OpenAPI y Docker (ver `finanzas-fase0.zip`) |
| **1** | Identidad (registro, login, recuperar contraseña, configuración inicial), espacio, cuentas, categorías, transacciones con monedas, Resumen y Semana, saldos |
| **2** | Registro rápido móvil (PWA, sin conexión), recurrentes, pagos `PLANNED` |
| **3** | Tarjetas (estados de cuenta) y compras en cuotas |
| **4** | Proyectos: creación mínima, luego áreas, trabajos, fechas y pagos acordados |
| **5** | Metas: creación mínima, aportes, proyección, simulador, plazos; luego ficha, lugares y rubros |
| **6** | Reportes y exportación CSV |
| **7** | Presupuestos por categoría e importación CSV |
| **8** | Invitaciones por correo, cambio de espacio, roles, auditoría visible, endurecimiento y pulido |

El `workspace_id` y la estructura de roles existen desde la fase 1 aunque las invitaciones lleguen en la fase 8.

---

## 16. Próximos pasos (fase 1)

1. Seguridad: registro, login, JWT con refresh rotativo, recuperación y cambio de contraseña (puerto `SendEmailPort` con adaptadores SMTP y de log).
2. Espacios: crear, ajustes, cambio de espacio, resolución de `X-Workspace-Id` contra membresías, roles.
3. `ledger`: cuentas (ejemplo guiado G5), categorías (con categorías iniciales al crear un espacio), movimientos con monedas y tipo de cambio, idempotencia.
4. Reportes mínimos: Resumen mensual, Semana, saldos por cuenta.
5. Para cada endpoint: caso de uso en `port.in`, puertos en `port.out`, dominio con pruebas, adaptador web contra el contrato y repositorio R2DBC (siempre con `WorkspaceId`); pruebas de adaptadores con Testcontainers (agregar la dependencia entonces).
6. Primer build de Gradle: confirmar dependencias y corregir lo que haga falta.

## G43. Paso 32 implementado: prueba piloto en Docker

**Estado:** hecho. Decisiones en `docs/adr/0044`; cómo se usa, en `piloto/README.md`. No cambia el contrato, la base ni el código del API.

- **`piloto/compose.yaml`:** `db` → `usuarios` (ejecuta `db/usuarios.sql` y termina) → `api` (perfil `prod`) → `web`. Cada uno espera a que el anterior esté listo.
- **`piloto/piloto.sh`:** crea las contraseñas y las claves, toma el correo del `.env`, y levanta, actualiza, copia o detiene. Tras arrancar repite `usuarios`, para que el API no lea `flyway_schema_history`.
- **La web:** la imagen la crea `finanzas-web/Dockerfile`. Es el único proxy delante del API (`TRUSTED_PROXIES=1`).

## G44. Paso 34 implementado: fijos semanales y tarjeta en dos monedas

**Estado:** hecho; probado con Postman (colección 22). Decisiones en `docs/adr/0046`. **Base de datos:** V21 (`recurring_rules.day_of_week`) y V22 (`accounts.main_card_id`, `card_statements.extra_amount` y `total_amount`). **Contrato:** tres rutas nuevas y campos opcionales.

| Pieza | Qué hace |
|---|---|
| `Schedule` (recurring) | Cada mes o cada semana: la primera fecha, la siguiente y la clave de cada vez |
| `R2dbcReportQuery.COMMITMENTS` | Cuenta cada semana de un fijo semanal en su mes |
| `Account.mainCardId`, `Account.extraCurrency` | La segunda moneda de una tarjeta |
| `CardFinder` | Busca la tarjeta por su cuenta principal; la segunda da `NOT_A_CREDIT_CARD` |
| `ManageExtraCurrencyService` | Crea o reactiva la segunda moneda, con la tarjeta reservada |
| `ManageAccountsService`, `PurgeAccountService` | Archivan, reactivan, renombran y borran las dos juntas |
| `CardCycles`, `CardMonth` | Qué días cierra cada periodo, y a cuál pertenece cada compra y cada pago |
| `R2dbcCardActivity` | Lo gastado y lo pagado por día, en una consulta |
| `PayCardService` | El pago de las dos deudas y los intereses, en una transacción |

- **Movimientos de una tarjeta:** `GET /transactions?accountId=` con la principal trae los de las dos monedas; con la segunda, solo los suyos.
- **Copia de seguridad:** `ACCOUNTS` sale con las principales antes que las segundas, para que al cargar exista la tarjeta. Las copias anteriores se siguen cargando.

## G45. Paso 35 implementado: los pendientes siguen a su fijo

**Estado:** hecho. Decisiones en `docs/adr/0047`. Sin cambios en la base ni en la forma del contrato.

- **`PendingFollower` (ledger):** aplica el cambio a cada pendiente, ya reservado, y respeta lo corregido a mano. Se llama con `LedgerFacade.updateScheduled`.
- **`RecurringRule.keyPrefix()`:** con lo que empiezan las claves de todo lo que generó una regla. Así se encuentran sus pendientes.
- **`Column.SERVER_KEY` (backups):** reconoce también las claves semanales.
