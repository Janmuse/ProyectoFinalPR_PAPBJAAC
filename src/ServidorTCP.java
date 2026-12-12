<<<<<<< HEAD
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class ServidorTCP implements Runnable {

    private final int puerto;
    private final DatabaseManager db;
    private final SessionManager sessionManager;
    private final EmisorMulticast emisorMulticast;
    private final ExecutorService pool;
    
    public ServidorTCP(String rutaConfig, DatabaseManager db, SessionManager sessionManager,
                       EmisorMulticast emisorMulticast, ExecutorService pool) throws IOException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        this.puerto = Integer.parseInt(props.getProperty("puerto.tcp", "7000"));
        this.db = db;
        this.sessionManager = sessionManager;
        this.emisorMulticast = emisorMulticast;
        this.pool = pool;
    }

    @Override
    public void run() {
        try (ServerSocket serverSocket = new ServerSocket(puerto)) {
            System.out.println("[TCP] Servidor escuchando en el puerto " + puerto);

            while (true) {
                Socket cliente = serverSocket.accept();
                pool.execute(() -> atenderCliente(cliente));
            }
        } catch (IOException e) {
            System.err.println("[TCP] Error al iniciar o escuchar en ServerSocket: " + e.getMessage());
        }
    }

    private void atenderCliente(Socket socket) {
        try (Socket s = socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {

            System.out.println("[TCP] Cliente conectado: " + s.getRemoteSocketAddress());
            String linea;
            while ((linea = in.readLine()) != null) {
                String comando = linea.trim();
                String respuesta = procesarComando(comando);
                out.println(respuesta);

                if ("SALIR".equalsIgnoreCase(comando)) {
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("[TCP] Conexión cerrada o error de E/S: " + e.getMessage());
        }
    }

    private String procesarComando(String comando) {
            if (comando.isEmpty()) return "ERROR|400|Comando vacío";
            String[] p = comando.split("\\ | ");
            String accion = p[0].toUpperCase();

            try {
                switch (accion) {
                    case "LISTAR_EVENTOS":
                        return listarEventos(p);
                    case "CREAR_EVENTO":
                        return crearEvento(p);
                    case "REGISTRAR_ASISTENCIA":
                        return registrarAsistencia(p);
                    case "SALIR":
                        return "OK|DESCONECTADO";
                    default:
                        return "ERROR|400|Comando TCP desconocido: " + accion;
                }
            } catch (NumberFormatException nfe) {
                return "ERROR|400|Formato numérico inválido";
            } catch (SQLException sqle) {
                return "ERROR|500|Error de base de datos: " + sqle.getMessage();
            }
        }

        private boolean tieneRol(String rolActual, String... permitidos) {
            return Arrays.asList(permitidos).contains(rolActual);
        }

        private String listarEventos(String[] p) throws SQLException {
            if (p.length < 2) return "ERROR|400|Uso: LISTAR_EVENTOS|token";
            SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
            if (sesion == null) return "ERROR|401|Sesión inválida";

            List<String> eventos = db.listarEventosActivos();
            if (eventos.isEmpty()) {
                return "OK|EVENTOS|VACIO";
            }
            return "OK|EVENTOS|" + String.join("#", eventos);
        }

        private String crearEvento(String[] p) throws SQLException {
        if (p.length < 6) return "ERROR|400|Uso: CREAR_EVENTO|token|AVISO/EVENTO|titulo|descripcion|fecha";
        SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
        if (sesion == null) return "ERROR|401|Sesión inválida";
        if (!tieneRol(sesion.rol, "SECRETARIO", "ADMIN", "SUPERUSUARIO")) {
            return "ERROR|403|Permisos insuficientes para rol " + sesion.rol;
        }

        String tipo = p[2].trim().toUpperCase();
        if (!tipo.equals("AVISO") && !tipo.equals("EVENTO")) {
            return "ERROR|400|El tipo debe ser AVISO o EVENTO";
        }

        Timestamp fecha = null;
        if (!p[5].trim().equalsIgnoreCase("N/A")) {
            try {
                fecha = Timestamp.valueOf(LocalDateTime.parse(p[5].trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            } catch (DateTimeParseException e) {
                return "ERROR|400|Formato de fecha inválido (use yyyy-MM-dd HH:mm o N/A)";
            }
        }

        int idGenerado = db.crearEventoOAviso(sesion.idUsuario, tipo, p[3].trim(), p[4].trim(), fecha);
        if (emisorMulticast != null) {
            emisorMulticast.difundir(tipo, p[3].trim(), p[4].trim());
        }
        return "OK|EVENTO_CREADO|" + idGenerado;
        }

        private String registrarAsistencia(String[] p) throws SQLException {
                if (p.length < 4) return "ERROR|400|Uso: REGISTRAR_ASISTENCIA|token|id_evento|CONFIRMADA/ASISTIO/CANCELADA";
                SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
                if (sesion == null) return "ERROR|401|Sesión inválida";

                int idEvento = Integer.parseInt(p[2].trim());
                String estado = p[3].trim().toUpperCase();
                if (!estado.equals("CONFIRMADA") && !estado.equals("ASISTIO") && !estado.equals("CANCELADA")) {
                    return "ERROR|400|Estado inválido. Use CONFIRMADA, ASISTIO o CANCELADA";
                }

                db.registrarAsistencia(idEvento, sesion.idUsuario, estado);
                return "OK|ASISTENCIA_REGISTRADA|" + idEvento + "|" + estado;
        }
=======
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class ServidorTCP implements Runnable {

    private final int puerto;
    private final DatabaseManager db;
    private final SessionManager sessionManager;
    private final EmisorMulticast emisorMulticast;
    private final ExecutorService pool;
    
    public ServidorTCP(String rutaConfig, DatabaseManager db, SessionManager sessionManager,
                       EmisorMulticast emisorMulticast, ExecutorService pool) throws IOException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        this.puerto = Integer.parseInt(props.getProperty("puerto.tcp", "7000"));
        this.db = db;
        this.sessionManager = sessionManager;
        this.emisorMulticast = emisorMulticast;
        this.pool = pool;
    }

    @Override
    public void run() {
        try (ServerSocket serverSocket = new ServerSocket(puerto)) {
            System.out.println("[TCP] Servidor escuchando en el puerto " + puerto);

            while (true) {
                Socket cliente = serverSocket.accept();
                pool.execute(() -> atenderCliente(cliente));
            }
        } catch (IOException e) {
            System.err.println("[TCP] Error al iniciar o escuchar en ServerSocket: " + e.getMessage());
        }
    }

    private void atenderCliente(Socket socket) {
        try (Socket s = socket;
             BufferedReader in = new BufferedReader(
                     new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter out = new PrintWriter(
                     new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {

            System.out.println("[TCP] Cliente conectado: " + s.getRemoteSocketAddress());
            String linea;
            while ((linea = in.readLine()) != null) {
                String comando = linea.trim();
                String respuesta = procesarComando(comando);
                out.println(respuesta);

                if ("SALIR".equalsIgnoreCase(comando)) {
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("[TCP] Conexión cerrada o error de E/S: " + e.getMessage());
        }
    }

    private String procesarComando(String comando) {
            if (comando.isEmpty()) return "ERROR|400|Comando vacío";
            String[] p = comando.split("\\|");
            String accion = p[0].toUpperCase();

            try {
                switch (accion) {
                    case "LISTAR_EVENTOS":
                        return listarEventos(p);
                    case "CREAR_EVENTO":
                        return crearEvento(p);
                    case "REGISTRAR_ASISTENCIA":
                        return registrarAsistencia(p);
                    case "SALIR":
                        return "OK|DESCONECTADO";
                    default:
                        return "ERROR|400|Comando TCP desconocido: " + accion;
                }
            } catch (NumberFormatException nfe) {
                return "ERROR|400|Formato numérico inválido";
            } catch (SQLException sqle) {
                return "ERROR|500|Error de base de datos: " + sqle.getMessage();
            }
        }

        private boolean tieneRol(String rolActual, String... permitidos) {
            return Arrays.asList(permitidos).contains(rolActual);
        }

        private String listarEventos(String[] p) throws SQLException {
            if (p.length < 2) return "ERROR|400|Uso: LISTAR_EVENTOS|token";
            SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
            if (sesion == null) return "ERROR|401|Sesión inválida";

            List<String> eventos = db.listarEventosActivos();
            if (eventos.isEmpty()) {
                return "OK|EVENTOS|VACIO";
            }
            return "OK|EVENTOS|" + String.join("#", eventos);
        }

        private String crearEvento(String[] p) throws SQLException {
        if (p.length < 6) return "ERROR|400|Uso: CREAR_EVENTO|token|AVISO/EVENTO|titulo|descripcion|fecha";
        SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
        if (sesion == null) return "ERROR|401|Sesión inválida";
        if (!tieneRol(sesion.rol, "SECRETARIO", "ADMIN", "SUPERUSUARIO")) {
            return "ERROR|403|Permisos insuficientes para rol " + sesion.rol;
        }

        String tipo = p[2].trim().toUpperCase();
        if (!tipo.equals("AVISO") && !tipo.equals("EVENTO")) {
            return "ERROR|400|El tipo debe ser AVISO o EVENTO";
        }

        Timestamp fecha = null;
        if (!p[5].trim().equalsIgnoreCase("N/A")) {
            try {
                fecha = Timestamp.valueOf(LocalDateTime.parse(p[5].trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
            } catch (DateTimeParseException e) {
                return "ERROR|400|Formato de fecha inválido (use yyyy-MM-dd HH:mm o N/A)";
            }
        }

        int idGenerado = db.crearEventoOAviso(sesion.idUsuario, tipo, p[3].trim(), p[4].trim(), fecha);
        if (emisorMulticast != null) {
            emisorMulticast.difundir(tipo, p[3].trim(), p[4].trim());
        }
        return "OK|EVENTO_CREADO|" + idGenerado;
        }

        private String registrarAsistencia(String[] p) throws SQLException {
                if (p.length < 4) return "ERROR|400|Uso: REGISTRAR_ASISTENCIA|token|id_evento|CONFIRMADA/ASISTIO/CANCELADA";
                SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
                if (sesion == null) return "ERROR|401|Sesión inválida";

                int idEvento = Integer.parseInt(p[2].trim());
                String estado = p[3].trim().toUpperCase();
                if (!estado.equals("CONFIRMADA") && !estado.equals("ASISTIO") && !estado.equals("CANCELADA")) {
                    return "ERROR|400|Estado inválido. Use CONFIRMADA, ASISTIO o CANCELADA";
                }

                db.registrarAsistencia(idEvento, sesion.idUsuario, estado);
                return "OK|ASISTENCIA_REGISTRADA|" + idEvento + "|" + estado;
        }
>>>>>>> 1d212e1d834ace89857f2f62691114f3063ad263
}