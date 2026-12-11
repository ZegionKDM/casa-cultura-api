# Documento de Arquitectura de Software y Stack Tecnológico
## Sistema de Gestión Escolar y Cultural (SIGEC Tlaxiaco)
### Casa de la Cultura de la Heroica Ciudad de Tlaxiaco, Oaxaca

---

> **Aviso de Alcance del Workspace:**
> La presente auditoría técnica documenta **exclusivamente las tecnologías, dependencias, configuraciones y módulos de código fuente reales y verificados** presentes en el repositorio, abarcando tanto el **Backend (API REST en Java / Spring Boot)** como el **Frontend (SPA en Vue 3 / Vite)**.

---

### 1. Stack Tecnológico Implementado

| Capa / Categoría | Tecnología / Herramienta | Versión Exacta | Rol en el Sistema |
| :--- | :--- | :--- | :--- |
| **Lenguaje Backend** | Java (OpenJDK LTS) | `21` (`<java.version>21`) | Lenguaje de programación principal del backend, con soporte para Virtual Threads, Records y Pattern Matching. |
| **Framework Backend** | Spring Boot | `4.1.0` (Starter Parent) | Framework de desarrollo empresarial, inyección de dependencias, autoconfiguración y microservicios modulares. |
| **Capa Web REST** | Spring Web MVC | `4.1.0` (Spring Boot Starter) | Exposición de endpoints RESTful, serialización JSON y despacho de peticiones HTTP. |
| **Seguridad Backend** | Spring Security | `4.1.0` (Spring Boot Starter) | Control de acceso basado en roles (RBAC), seguridad perimetral sin estado y filtros de autorización. |
| **Autenticación JWT** | JJWT (Java JSON Web Token) | `0.12.6` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) | Generación, firma criptográfica HMAC-SHA256 y validación de tokens de sesión sin estado (Stateless). |
| **Cifrado de Contraseñas** | BCrypt (`BCryptPasswordEncoder`) | Estándar Spring Security | Algoritmo de hash unidireccional con salt dinámico para la protección de credenciales en base de datos. |
| **Persistencia y ORM** | Spring Data JPA / Hibernate | `4.1.0` (Spring Boot Starter) | Mapeo Objeto-Relacional (ORM), gestión de transacciones declarativas (`@Transactional`) y repositorios de datos. |
| **Base de Datos Principal** | PostgreSQL (`org.postgresql:postgresql`) | `42.x` (Gestionada por Spring) | Sistema Gestor de Base de Datos Relacional (RDBMS) para el almacenamiento persistente y transaccional. |
| **Base de Datos de Pruebas** | H2 Database (`com.h2database:h2`) | `2.x` (Scope: `test`) | Base de datos en memoria utilizada para pruebas de integración y validación de esquemas en aislamiento. |
| **Migración de Esquema** | Liquibase (`spring-boot-starter-liquibase`) | `4.x` (`enabled: false` en runtime) | Control de versiones de base de datos declarativo (actualmente configurado con `ddl-auto: update` en desarrollo). |
| **Mapeo DTO-Entidad** | MapStruct + Lombok Binding | `1.6.3` (MapStruct) / `0.2.0` (Binding) | Generación en tiempo de compilación de código de mapeo de alto rendimiento entre Entidades JPA y DTOs. |
| **Boilerplate / Productividad** | Project Lombok | `1.18.48` | Reducción de código repetitivo en Java mediante anotaciones (`@Getter`, `@Setter`, `@RequiredArgsConstructor`, `@Slf4j`). |
| **Validación de Datos** | Jakarta Bean Validation / Hibernate Validator | `3.0.x` (`spring-boot-starter-validation`) | Validación de restricciones en DTOs y peticiones HTTP (`@NotNull`, `@NotBlank`, `@Size`, `@Email`). |
| **Servicio de Correo** | Spring Boot Starter Mail (JavaMailSender) | `4.1.0` (Spring Boot Starter) | Envío automatizado de avisos de cobro, recordatorios de vencimiento y credenciales mediante protocolo SMTP (Gmail / STARTTLS). |
| **Tareas Programadas** | Spring Task Scheduling (`@EnableScheduling`) | Integrado en Spring Core | Planificación de tareas en segundo plano (verificación de inasistencias y estados de corte de asistencias). |
| **Monitoreo y Salud** | Spring Boot Actuator | `4.1.0` (`spring-boot-starter-actuator`) | Endpoints operativos de métricas y chequeo de salud del servicio (`/actuator/health`). |
| **Almacenamiento Estático** | Spring WebMvcConfigurer (`ResourceHandler`) | Integrado en Spring Web | Servicio y entrega de archivos multimedia almacenados en disco local (`/uploads/**`). |
| **Gestor de Construcción Backend** | Apache Maven | Wrapper `mvnw` (Maven 3.9+) | Gestión de ciclo de vida, resolución de dependencias, compilación y empaquetado JAR ejecutable. |
| **Framework Frontend** | Vue.js | `3.5.40` (Composition API) | Framework reactivo y progresivo de interfaz de usuario con sintaxis moderna `<script setup>`. |
| **Herramienta de Build / Bundler** | Vite | `8.1.5` (`@vitejs/plugin-vue` `6.0.8`) | Servidor de desarrollo con Hot Module Replacement (HMR) y empaquetador para producción con motor Rolldown. |
| **Enrutamiento Frontend** | Vue Router | `5.2.0` | Enrutador oficial de Single Page Application (SPA), control de rutas protegidas y guardias de navegación por rol. |
| **Gestión de Estado** | Pinia + Composables Reactivos | `4.0.2` (Pinia) | Almacén central de estado global y composables desacoplados (`useAdminData`, `useTheme`, `useUnsavedChangesModal`). |
| **Iconografía** | Lucide Vue Next | `1.0.0` (`lucide-vue-next`) | Catálogo estandarizado de iconos vectoriales SVG para la interfaz administrativa y de usuario. |
| **Generación de QR** | QRCode.js | `1.5.4` (`qrcode`) | Renderizado de códigos QR criptográficos para credenciales estudiantiles y diplomas oficiales. |
| **Compresión Multimedia** | HTML5 Canvas API + WebP Encoder | Nativo del navegador | Conversión en tiempo de captura de imágenes a formato `image/webp` (calidad 0.85, 600×600 px) con reducción de peso del 85-90%. |
| **Cliente HTTP** | Native Fetch API con Interceptores | Nativo ES6+ / Fetch API | Cliente de comunicación asíncrono con inyección automática de cabeceras `Authorization: Bearer` y manejo de sesión 401. |
| **Pruebas Frontend** | Vitest + Vue Test Utils + JSDOM | `vitest` `4.1.10`, `@vue/test-utils` `2.4.11`, `jsdom` `29.1.1` | Suite de pruebas unitarias para composables, cálculo de cobros, inmutabilidad de identificadores y componentes. |
| **Pruebas Backend** | Spring Boot Test + JUnit 5 | `4.1.0` (Spring Boot Starter Test) | Pruebas de integración, verificación de choques de horarios, seguridad y servicios de negocio. |

---

### 2. Estructura y Organización del Proyecto

#### 2.1. Árbol de Directorios Principal (Nivel 1 a 3)

```text
casa-cultura-api/
├── pom.xml                               # Configuración de Maven y dependencias del Backend
├── uploads/                              # Directorio de almacenamiento de fotografías y archivos
│   └── fotos/ {alumnos, docentes, usuarios}
├── src/
│   ├── main/
│   │   ├── java/CasaCulturaAPI/
│   │   │   ├── config/                   # Clases de configuración global (Seguridad, Mail, WebMvc, Scheduler)
│   │   │   ├── exception/                # Manejo global de excepciones (RFC 7807 ProblemDetail / ApiResponse)
│   │   │   ├── feature/                  # Módulos del dominio organizados por funcionalidad (Feature Packaging)
│   │   │   │   ├── alumnos/              # Controladores, servicios, DTOs y repositorios de Alumnos
│   │   │   │   ├── archivo/              # Subida y servicio de archivos multimedia
│   │   │   │   ├── asistencias/          # Registro y cómputo de asistencias y faltas
│   │   │   │   ├── auth/                 # Autenticación, usuarios y roles
│   │   │   │   ├── catalogo/             # Oferta de cursos, categorías y talleres
│   │   │   │   ├── configuracion/        # Parámetros institucionales del centro cultural
│   │   │   │   ├── docentes/             # Registro, asignación y perfiles docentes
│   │   │   │   ├── inscripciones/        # Asignaciones a grupos y validación de cruces de horario
│   │   │   │   ├── notificaciones/       # Plantillas y despacho de notificaciones
│   │   │   │   ├── pagos/                # Cuotas, cobros, adeudos y notificaciones automáticas
│   │   │   │   ├── portal/               # Servicios agregados para portales específicos (Docente/Alumno)
│   │   │   │   └── reportes/             # Indicadores, bitácora y analítica financiera
│   │   │   ├── notification/             # Adaptadores de notificación (Arquitectura Hexagonal / Puertos y Adaptadores)
│   │   │   ├── security/                 # Filtros JWT y servicios de tokenización
│   │   │   ├── shared/                   # Entidades JPA transversales, repositorios base y DTOs comunes
│   │   │   └── util/                     # Constantes y generadores criptográficos (SHA-256)
│   │   └── resources/
│   │       ├── application.yml           # Propiedades del entorno (PostgreSQL, SMTP, JWT, Uploads)
│   │       └── db/changelog/             # Esquemas declarativos de Liquibase
│   └── test/                             # Pruebas de integración del backend
└── Frontend/Frontend_CasaCultura/        # Proyecto cliente SPA en Vue 3
    ├── package.json                      # Dependencias y scripts de Node.js / Vite
    ├── vite.config.js                    # Configuración de compilación, alias (@) y proxy inverso
    ├── vitest.config.js                  # Configuración de suite de pruebas unitarias
    └── src/
        ├── assets/                       # Estilos CSS globales, temas visuales y logos institucionales
        ├── components/                   # Componentes reutilizables transversales y layout
        │   ├── admin/                    # Cabeceras, barras laterales y navegación administrativa
        │   └── common/                   # Modales comunes (Cámara WebP, diálogos de confirmación)
        ├── composables/                  # Lógica de estado reactiva extraída (useTheme, useUnsavedChangesModal)
        ├── features/                     # Módulos del frontend organizados por dominio
        │   ├── admin/                    # Composable central useAdminData y servicios maestros
        │   ├── alumnos/                  # Tablas, modales de registro, credenciales y portal estudiantil
        │   ├── asistencias/              # Matriz de asistencia por grupo y sesión
        │   ├── auth/                     # Vista de login y recuperación de contraseña
        │   ├── dashboard/                # Paneles analíticos y KPIs del Super Admin
        │   ├── docentes/                 # Padrón de instructores y portal docente
        │   ├── horarios/                 # Calendario semanal y asignación de aulas
        │   ├── inscripciones/            # Asignaciones individuales y por lote con detección de choque
        │   ├── pagos/                    # Panel de 3 apartados (Pendientes, Al corriente, Historial)
        │   ├── reportes/                 # Analítica, bitácora y configuración institucional
        │   ├── supervisor/               # Portal operativo unificado del Supervisor
        │   ├── talleres/                 # Árbol de categorías, cursos y grupos
        │   └── usuarios/                 # Cuentas, roles persistentes y módulo de no aprovisionados
        ├── layouts/                      # Plantillas estructurales (AdminLayout, DashboardLayout)
        ├── router/                       # Definición de rutas y Navigation Guards por rol
        ├── services/                     # Clientes de API (apiService, superAdminService, supervisorService)
        └── utils/                        # Utilidades cliente (imageCompressor.js)
```

#### 2.2. Patrones Arquitectónicos Aplicados

1. **Backend: Arquitectura en Capas y Orientada a Características (Feature-Driven Layered Architecture)**:
   - **Capa Controller (`controller`)**: Manejo exclusivo de la capa de transporte HTTP. Deserializa peticiones, aplica validación de esquemas (`@Valid`), impone seguridad a nivel de método (`@PreAuthorize`) y delega la ejecución al servicio correspondiente retornando un DTO estandarizado (`ApiResponse<T>`).
   - **Capa de Servicio (`service`)**: Orquestación de lógica de negocio, fronteras transaccionales (`@Transactional`), aplicación de invariantes del dominio (ej. control de cruce de horarios y cupos disponibles) y transformación de modelos mediante MapStruct.
   - **Capa de Persistencia (`repository`)**: Abstracción de acceso a datos que extiende `JpaRepository`. Encapsula sentencias JPQL personalizadas y consultas optimizadas para evitar problemas de N+1.
   - **Capa de Dominio (`entity` / `shared/entity`)**: Entidades JPA puras anotadas para mapeo relacional. Heredan de `BaseEntity` para trazabilidad de auditoría (`fechaCreacion`, `fechaModificacion`, `estado`).
   - **Capa de Transferencia (`dto`)**: Estructuras inmutables y clases de transporte desacopladas de las entidades de base de datos para prevenir fugas de información y fallos de lazy-loading.
   - **Puertos y Adaptadores (Arquitectura Hexagonal en Notificaciones)**: La interfaz `EmailNotificationPort` desacopla el dominio de la infraestructura de mensajería, implementada por `EmailNotificationAdapter` que consume `JavaMailSender`.

2. **Frontend: Single Page Application (SPA) Modular con Componentes Guiados por Dominio**:
   - **Gestión de Vistas y Layouts**: Separación estricta entre páginas contenedoras (`views`), plantillas de marco (`layouts`) y componentes de presentación interactiva (`components`).
   - **Separación de Lógica y UI (Composables)**: La lógica de sincronización masiva (`useAdminData`), detección de formularios modificados (`useUnsavedChangesModal`) y paletas de color dinámicas (`useTheme`) se encapsulan en composables testeables e independientes del ciclo de vida visual.
   - **Servicios de Red Centralizados**: Todas las peticiones HTTP se canalizan a través de `apiService.js`, garantizando la inyección uniforme de tokens JWT, manejo centralizado de respuestas HTTP 401 y transformación de payloads.

---

### 3. Implementación Detallada por Tecnología

#### 3.1. Seguridad y Autenticación
- **Control de Acceso Basado en Roles (RBAC)**:
  El sistema define e implementa 4 roles persistentes con jerarquías y atribuciones estrictas:
  - `ROLE_SUPER_ADMIN`: Acceso total de administración, parametrización, finanzas, bitácora y gestión de cuentas.
  - `ROLE_SUPERVISOR`: Operación y supervisión cultural, padrón de alumnos, asignación a talleres, control de pagos (sin modificación destructiva), credenciales QR, diplomas y configuración institucional.
  - `ROLE_DOCENTE`: Portal de instrucción, pase de lista de asistencias y consulta de grupos asignados.
  - `ROLE_ALUMNO`: Portal del estudiante, consulta de talleres inscritos, estado de cuenta y credencial digital.
- **Filtro de Autenticación JWT (`JwtAuthenticationFilter`)**:
  Interpreta la cabecera HTTP `Authorization: Bearer <token>`. Utiliza `JwtService` para descifrar y validar la firma criptográfica HMAC-SHA256 generada con una clave secreta (`security.jwt.secret`) y tiempo de expiración configurable (`86400000 ms = 24 horas`).
- **Configuración de Spring Security (`SecurityConfig`)**:
  - Sesiones sin estado (`SessionCreationPolicy.STATELESS`), deshabilitando CSRF, HTTP Basic y formulario de login por defecto.
  - Endpoints públicos autorizados explícitamente: `/api/v1/auth/login`, `/actuator/health`, `/uploads/**` y `/error`.
  - Anotación `@EnableMethodSecurity` para restringir métodos con `@PreAuthorize("hasRole(...)")` o `@PreAuthorize("hasAnyRole(...)")`.
  - Retorno de código HTTP 401 Unauthorized mediante `HttpStatusEntryPoint` y 403 Forbidden mediante `AccessDeniedHandlerImpl`.
- **Protección de Navegación en Frontend (`router.beforeEach`)**:
  Guardia global de navegación que valida la existencia del token y rol en almacenamiento de sesión (`localStorage` / `sessionStorage`). Si el usuario carece de token o intenta acceder a una sección ajena a su rol, es redirigido a su portal correspondiente o al login.
- **Mapeo y Encriptación de Contraseñas**:
  Implementación obligatoria de `BCryptPasswordEncoder` en `SecurityConfig` para almacenar y validar passwords mediante hash salteado.

#### 3.2. Persistencia y Base de Datos
- **Entidades y Relaciones Relacionales**:
  - `Usuario`: Cuenta de acceso asociada opcionalmente a una `Persona` mediante `@OneToOne(fetch = FetchType.LAZY)`.
  - `Persona`: Datos generales (nombre, apellidos, CURP, fecha de nacimiento, contacto).
  - `Alumno`: Especialización de entidad vinculada a `Persona` con matrícula escolar autogenerada e inmutable y código QR criptográfico.
  - `Docente`: Especialización vinculada a `Persona`, con especialidad artística y código de control.
  - `Curso` -> `OfertaCurso` -> `Grupo` -> `Horario`: Estructura jerárquica de 4 niveles que organiza la oferta académica, definiendo días de la semana, horarios de inicio/fin y aulas.
  - `Inscripcion`: Entidad asociativa entre `Alumno` y `Grupo`, con folio único, ciclo escolar y estado de inscripción.
  - `Pago`: Control financiero vinculado a una inscripción, con atributos de monto, período, concepto (`TipoPago`), fecha de vencimiento y estado (`EstadoPago`).
  - `Asistencia`: Registro de pase de lista por sesión, alumno y grupo (`PRESENTE`, `RETARDO`, `FALTA`, `JUSTIFICADA`).
- **Consultas Personalizadas y Validación de Conflictos**:
  - `InscripcionRepository`: Consultas personalizadas JPQL para detectar empalmes de horarios entre los grupos a los que un alumno aspira inscribirse y sus cursos activos actuales.
  - `HorarioRepository`: Detección de solapamiento de aulas y horarios al aperturar nuevos grupos.
  - `PagoRepository`: Métodos de consulta de adeudos para filtrar cobros pendientes antes de la fecha límite y pagos por vencer en un lapso de 7 días.
- **Trazabilidad Base (`BaseEntity`)**:
  Superclase `@MappedSuperclass` que estandariza las columnas `fecha_creacion`, `fecha_modificacion` y `estado` (`EstadoRegistro.ACTIVO` / `INACTIVO`) en todas las entidades del dominio.

#### 3.3. Lógica de Negocio e Integraciones
- **Manejo Centralizado de Excepciones (`GlobalExceptionHandler`)**:
  Implementa `@RestControllerAdvice`. Transforma excepciones de negocio como `ResourceNotFoundException`, `IllegalArgumentException`, `MethodArgumentNotValidException` y fallos de autorización en estructuras uniformes `ApiResponse<T>`, garantizando contratos de API predecibles.
- **Notificaciones por Correo Electrónico (`EmailNotificationAdapter` y `PagoNotificationServiceImpl`)**:
  - Conexión SMTP autenticada hacia Gmail con cifrado STARTTLS (`spring.mail.properties.mail.smtp.starttls.enable=true`).
  - Generación de correos HTML estructurados para notificar automáticamente adeudos vencidos y avisos de cobro preventivos (anticipación de 7 días).
  - Capacidad de disparo masivo de notificaciones (`/api/v1/pagos/notificaciones/automaticas`) y notificaciones manuales individuales por inscripción o recibo de pago.
- **Generación de Credenciales QR y Sellos Digitales**:
  - Generación de un hash SHA-256 (`CredentialHash.java`) inmutable en el registro del alumno que consolida su matrícula, ID y ciclo escolar.
  - Renderizado dinámico en frontend mediante `qrcode` en un componente modal de credencial que permite visualización digital o exportación impresa (hasta 6 credenciales en hoja Carta u 8 en hoja Oficio).
- **Procesamiento y Compresión Ligera de Imágenes a WebP**:
  - Módulo cliente [`imageCompressor.js`](file:///C:/Users/xenov/IdeaProjects/casa-cultura-api/Frontend/Frontend_CasaCultura/src/utils/imageCompressor.js): Toma cualquier fotografía (de cámara web o archivo JPG/PNG de alta resolución), la redimensiona de forma centrada a 600×600 px y la convierte a formato WebP (`image/webp`) con factor de compresión 0.85.
  - Reducción del tamaño de transferencia y almacenamiento de ~5 MB a menos de 45 KB por fotografía, optimizando drásticamente la carga de páginas y el consumo del disco del servidor.
- **Servicio de Archivos (`FileStorageServiceImpl`)**:
  - Almacena archivos en disco en subdirectorios higienizados (`uploads/fotos/{alumnos,docentes,usuarios}`).
  - Previene vulnerabilidades de Path Traversal mediante validación estricta de rutas con `Path.normalize()` y verificación `targetPath.startsWith(targetFolder)`.

#### 3.4. Frontend y Comunicación con API
- **Arquitectura Basada en Componentes y Composables**:
  - `useAdminData.js`: Centraliza las operaciones de lectura en paralelo (`Promise.allSettled`) para alumnos, docentes, cursos, grupos, pagos, inscripciones y usuarios, exponiendo un estado reactivo compartido y funciones de exportación a CSV.
  - `useTheme.js`: Control del motor de personalización visual con 4 temas seleccionables (Predeterminado, Modo Oscuro, Modo Claro y Modo Salmón), aplicando clases al elemento raíz del DOM con persistencia en almacenamiento local.
  - `useUnsavedChangesModal.js`: Mecanismo de prevención de pérdida de datos que intercepta el cierre involuntario de modales o navegación si existen formularios en estado sucio (`dirty`).
- **Enrutamiento y Portales Especializados**:
  - Rutas organizadas para vistas administrativas dentro de `AdminLayout.vue` con sub-rutas protegidas.
  - Portales dedicados e independientes para `SupervisorPortalView.vue`, `DocentePortalView.vue` y `StudentPortalView.vue`, ofreciendo interfaces adaptadas al contexto operativo de cada rol.
- **Cliente HTTP y Proxy de Desarrollo**:
  - `apiService.js`: Wrapper sobre la Fetch API nativa que inyecta automáticamente el token JWT en la cabecera `Authorization`, intercepta respuestas erróneas y maneja desautenticaciones automáticas (HTTP 401).
  - Proxy inverso configurado en `vite.config.js`: Redirecciona las rutas relativas `/api` y `/uploads` al servidor backend en `http://localhost:8080`, eliminando problemas de CORS en desarrollo.

---

### 4. Flujo de Funcionamiento Principal

#### Caso de Estudio: Ciclo de Vida de una Inscripción Estudiantil y Generación de Cobro

A continuación se detalla paso a paso el ciclo de vida completo de una petición típica en el sistema, tomando como referencia el proceso de inscripción a un taller cultural:

```
[Usuario / Interfaz] 
       │ 1. Selección de alumno y grupo en AdminInscripcionesView o SupervisorPortalView
       ▼
[Servicio Frontend] 
       │ 2. supervisorService.enrollStudent(alumnoId, grupoId)
       │ 3. apiRequest('/api/v1/inscripciones', { method: 'POST', body: ... })
       │ 4. Fetch API inyecta cabecera 'Authorization: Bearer <JWT>'
       ▼
[Vite Proxy / Red]
       │ 5. Redirección de http://localhost:5173/api/... hacia http://localhost:8080/api/...
       ▼
[Filtros de Seguridad Spring]
       │ 6. JwtAuthenticationFilter intercepta la petición
       │ 7. JwtService extrae y valida la firma criptográfica HMAC-SHA256 del token
       │ 8. UserDetailsService carga los roles del usuario autenticado
       │ 9. SecurityContextHolder establece la autenticación activa
       ▼
[Controlador REST]
       │ 10. EnrollmentController recibe la petición en @PostMapping
       │ 11. @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'SUPERVISOR')") valida el rol
       │ 12. Delegación a EnrollmentService.inscribirAlumno(dto)
       ▼
[Capa de Servicio de Negocio]
       │ 13. EnrollmentServiceImpl ejecuta validaciones dentro de transacción @Transactional:
       │     a) Valida existencia de Alumno y Grupo en sus repositorios
       │     b) Verifica cupo disponible en el grupo (alumnos inscritos vs cupo máximo)
       │     c) Consulta cruces de horario: valida que las horas y días del grupo no colisionen 
       │        con otros cursos activos del alumno
       │ 14. Genera el folio de inscripción y la entidad Inscripcion
       │ 15. Crea automáticamente el registro en la entidad Pago con concepto 'INSCRIPCION'
       │ 16. InscripcionRepository y PagoRepository persisten en PostgreSQL
       ▼
[Base de Datos PostgreSQL]
       │ 17. Ejecución de INSERT en tablas 'inscripcion' y 'pago' y COMMIT transaccional
       ▼
[Retorno de Respuesta]
       │ 18. MapStruct transforma la entidad Inscripcion a InscripcionResponse (DTO)
       │ 19. El controlador retorna ResponseEntity.ok(new ApiResponse<>(true, "Inscripción exitosa", response))
       ▼
[Cliente Web Frontend]
       │ 20. apiService recibe el JSON y valida response.ok
       │ 21. Se actualiza el estado reactivo data.inscripciones en el composable
       │ 22. Se dispara showToast con mensaje de éxito
       │ 23. La tabla de inscripciones se re-renderiza y se habilita la visualización del carnet QR
```

---
*Documento técnico elaborado y auditado conforme a los estándares de ingeniería de software del repositorio SIGEC Tlaxiaco.*
