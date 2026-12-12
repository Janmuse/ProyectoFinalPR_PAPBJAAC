# Sistema Integrador Distribuido de Gestión Comunitaria (Proyecto Final PR)
Proyecto final de programacion de redes que usa los protocolos de red vistos en la clase programacion de redes
**Integrantes:** Andrade Cabrera Jorge Antonio | Portilla Amezcua Paola Betzabeth  
**Repositorio:** https://github.com/Janmuse/ProyectoFinalPR_PAPBJAAC

Aplicación cliente-servidor multiprotocolo en Java sobre IPv4 con persistencia transaccional en **PostgreSQL**.

---

## 1. Arquitectura y Canales de Red

| Canal / Protocolo | Puerto | Modo | Función |
| :--- | :--- | :--- | :--- |
| **SSL/TLS (JSSE)** | `8443` | TCP Cifrado | Autenticación (`LOGIN`/`LOGOUT`), gestión de usuarios/roles y finanzas. |
| **TCP Estándar** | `7000` | Flujo Confiable | Consulta de eventos/avisos, asistencias y publicación de eventos. |
| **UDP Unicast** | `7777` | Sin Conexión | Diagnóstico (`ESTADO`, `ECHO`) y *heartbeat* de sesión (`PING` cada 15 s). |
| **UDP Multicast** | `9877` | `228.5.6.7` | Difusión grupal en tiempo real de avisos y recordatorios periódicos. |

---

## 2. Estructura del Repositorio

```text
ProyectoFinalPR_PAPBJAAC/
├── src/                           # Código fuente (.java): servidor, clientes, hilos y protocolos
├── config/                        # red.properties y KeyStore/TrustStore (.jks de prueba)
├── doc/DoctoFinalPR_ACJA_PAPB.pdf # Documentación final, diagramas y evidencias
├── scripts/
│   ├── Creacion_Tablas.sql        # Script de inicialización de PostgreSQL
│   └── postgresql-42.7.8.jar      # Driver JDBC PostgreSQL
└── README.md
```

---

## 3. Requisitos y Configuración

* **Requisitos:** JDK 17+, PostgreSQL 14+ y driver `postgresql-42.7.8.jar`.
* **Clonación y Base de Datos:**
  ```bash
  git clone https://github.com/Janmuse/ProyectoFinalPR_PAPBJAAC.git
  cd ProyectoFinalPR_PAPBJAAC
  createdb -U postgres comunidad_db
  psql -U postgres -d comunidad_db -f scripts/Creacion_Tablas.sql
  ```
* **Configuración (`config/red.properties`):** Usa `server.host=127.0.0.1` en local o la IPv4 local del servidor en LAN (ej. `192.168.1.50`).

---

## 4. Compilación y Orden de Arranque

*(En Linux/Unix se requiere `-Djava.net.preferIPv4Stack=true` para el enrutamiento IPv4 Multicast).*

1. **Compilar:**
   ```bash
   javac -cp "src:scripts/postgresql-42.7.8.jar" src/*.java
   ```
   *(En Windows usa `;` en lugar de `:` en el classpath).*

2. **Iniciar Servidor (obligatorio ejecutar primero):**
   ```bash
   java -Djava.net.preferIPv4Stack=true -cp "src:scripts/postgresql-42.7.8.jar" ServidorPrincipal
   ```

3. **Iniciar Clientes Concurrentes (en otras terminales):**
   ```bash
   # Cliente Comunidad (oyente Multicast + consultas)
   java -Djava.net.preferIPv4Stack=true -cp "src:scripts/postgresql-42.7.8.jar" ClienteIntegrador comunidad

   # Cliente Administrador (gestión financiera, usuarios y diagnóstico)
   java -Djava.net.preferIPv4Stack=true -cp "src:scripts/postgresql-42.7.8.jar" ClienteIntegrador admin
   ```

---

## 5. Pruebas y Códigos de Protocolo

* **Credenciales iniciales:** Usuario `super1` | Contraseña `123456` (permite crear nuevos usuarios desde la **Opción 7**).
* **Flujo de verificación:**
  1. **SSL (`8443`):** Inicia sesión con `super1`, crea un usuario `COMUNIDAD` (`Opción 7`) y registra/consulta finanzas (`Opciones 5 y 6`). Inicia con el usuario estándar en modo `admin` e intenta una acción administrativa para validar **`ERROR|403`**.
  2. **TCP (`7000`):** Lista eventos (`Opción 1`) y confirma asistencia (`Opción 2`).
  3. **Multicast (`9877`):** Publica un aviso desde `admin` (`Opción 4`) y verifica su recepción instantánea en `comunidad`.
  4. **UDP (`7777`):** Ejecuta `ESTADO` y `ECHO` (`Opción 9`); deja un cliente inactivo >2 min para validar la supervivencia de sesión por *heartbeat*.
  5. **Cierre limpio (`Opción 0`):** Ejecuta `LOGOUT`, `leaveGroup` y cierra sockets.
* **Códigos de respuesta:** `OK|...` (éxito), `ERROR|400` (sintaxis/comando), `ERROR|401` (sesión inválida), `ERROR|403` (sin permisos), `ERROR|500` (error BD/servidor).
