import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;
import javax.net.ssl.SSLSocket; // Servidor TLS que atiende la autenticación, usuarios y finanzas

public class ServidorSSL implements Runnable {

    private final int puerto;
    private final DatabaseManager db;
    private final SessionManager sessionManager;
    private final ExecutorService pool;

    //Leemos el puerto y el keystore desde nuestro archivo de configuración
    public ServidorSSL(String rutaConfig, DatabaseManager db,
                       SessionManager sessionManager, ExecutorService pool) throws IOException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        this.puerto = Integer.parseInt(props.getProperty("puerto.ssl", "8443"));
        System.setProperty("javax.net.ssl.keyStore", props.getProperty("ssl.keystore"));
        System.setProperty("javax.net.ssl.keyStorePassword", props.getProperty("ssl.keystore.password"));

        this.db = db;
        this.sessionManager = sessionManager;
        this.pool = pool;
    }

    @Override
    public void run() {
        try {
            SSLServerSocketFactory ssf = (SSLServerSocketFactory) SSLServerSocketFactory.getDefault();
            try (SSLServerSocket serverSocket = (SSLServerSocket) ssf.createServerSocket(puerto)) {
                serverSocket.setEnabledProtocols(new String[]{"TLSv1.3", "TLSv1.2"});
                System.out.println("[SSL] Servidor seguro escuchando en el puerto " + puerto);

                while (true) {
                    SSLSocket cliente = (SSLSocket) serverSocket.accept();
                    pool.execute(new ManejadorClienteSSL(cliente));
                }
            }
        } catch (IOException e) {
            System.err.println("[SSL] Error al iniciar o escuchar en SSLServerSocket: " + e.getMessage());
        }
    }

    private class ManejadorClienteSSL implements Runnable {
        private final SSLSocket socket;

        ManejadorClienteSSL(SSLSocket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try (SSLSocket s = socket;
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter out = new PrintWriter(
                         new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8), true)) {
                //el handsahke negocia el cifrado antes de intercambiar los datos
                s.startHandshake();
                System.out.println("[SSL] Handshake exitoso con " + s.getRemoteSocketAddress()
                        + " | Cipher: " + s.getSession().getCipherSuite());

                String linea;
                while ((linea = in.readLine()) != null) {
                    String respuesta = procesarComando(linea.trim());
                    out.println(respuesta);

                    if (linea.trim().toUpperCase().startsWith("LOGOUT|") || "SALIR".equalsIgnoreCase(linea.trim())) {
                        break;
                    }
                }
            } catch (SSLException se) {
                System.err.println("[SSL] Error de seguridad TLS: " + se.getMessage());
            } catch (IOException ioe) {
                System.err.println("[SSL] Conexión cerrada o error de E/S: " + ioe.getMessage());
            }
        }
   
        //interpreta un comando con campos separados por "|", puede responder "OK|comando|..." o bien "ERROR|código|mensaje"
          private String procesarComando(String comando) {
            if (comando.isEmpty()) return "ERROR|400|Comando vacío";
            String[] p = comando.split("\\|");
            String accion = p[0].toUpperCase();

            try {
                switch (accion) {
                    //Valida las credenciales y entrega un token de sesión
                    case "LOGIN": {
                        if (p.length < 3) return "ERROR|400|Uso: LOGIN|usuario|password";
                        String[] datos = db.autenticarUsuario(p[1], p[2]);
                        if (datos == null) return "ERROR|401|Credenciales inválidas o usuario inactivo";
                        int idUsuario = Integer.parseInt(datos[0]);
                        String token = sessionManager.crearSesion(idUsuario, datos[1], datos[2]);
                        return "OK|LOGIN|" + idUsuario + "|" + datos[1] + "|" + token;
                    }
                    //Solamente el SUPERUSUARIO Y ADMIN pueden crear un usuario
                    case "CREAR_USUARIO": {
                        if (p.length < 6) return "ERROR|400|Uso: CREAR_USUARIO|token|user|pass|nombre|rol";
                        SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
                        if (sesion == null) return "ERROR|401|Sesión inválida";
                        if (!tieneRol(sesion.rol, "SUPERUSUARIO", "ADMIN")) {
                            return "ERROR|403|Permisos insuficientes para rol " + sesion.rol;
                        }
                        if (p[5].equalsIgnoreCase("SUPERUSUARIO") && !sesion.rol.equals("SUPERUSUARIO")){
                            return "ERROR|403|Solo SUPERUSUARIO puede crear otro";}

                        int nuevoId = db.crearUsuario(sesion.idUsuario, p[2], p[3], p[4], p[5].toUpperCase());
                        return "OK|USUARIO_CREADO|" + nuevoId;
                    }
                    // solamente un superusuario puede cambiar roles
                    case "CAMBIAR_ROL": {
                        if (p.length < 4) return "ERROR|400|Uso: CAMBIAR_ROL|token|id_usuario|nuevo_rol";
                        SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
                        if (sesion == null) return "ERROR|401|Sesión inválida";
                        if (!tieneRol(sesion.rol, "SUPERUSUARIO")) {
                            return "ERROR|403|Solo SUPERUSUARIO puede cambiar roles";
                        }
                        int idObjetivo = Integer.parseInt(p[2]);
                        boolean ok = db.cambiarRol(sesion.idUsuario, Integer.parseInt(p[2]), p[3].toUpperCase());
                        if (ok) sessionManager.invalidarUsuario(idObjetivo);
                        return ok ? "OK|ROL_ACTUALIZADO" : "ERROR|404|Usuario no encontrado";
                    }
                    // solamente los tesoreros  superusuarios pueden registrar movimientos
                    case "REGISTRAR_MOVIMIENTO": {
                        if (p.length < 6) return "ERROR|400|Uso: REGISTRAR_MOVIMIENTO|token|id_miembro|APORTACION/EGRESO|monto|concepto";
                        SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
                        if (sesion == null) return "ERROR|401|Sesión inválida";
                        if (!tieneRol(sesion.rol, "TESORERO", "SUPERUSUARIO")) {
                            return "ERROR|403|Permisos insuficientes para operar finanzas";
                        }
                        
                        String tipo = p[3].trim().toUpperCase();
                        if (!"APORTACION".equals(tipo) && !"EGRESO".equals(tipo)) {
                            return "ERROR|400|Tipo inválido. Usa APORTACION o EGRESO";
                            }
                        
                        BigDecimal monto = new BigDecimal(p[4].trim());
                        if (monto.compareTo(BigDecimal.ZERO) <= 0) {
                            return "ERROR|400|El monto debe ser mayor a cero";
                                 }

                        String concepto = p[5].trim();
                        if (concepto.isEmpty()) {
                                return "ERROR|400|El concepto no puede estar vacío";
                                }

                        String resultado = db.registrarMovimiento(
                                sesion.idUsuario,
                                Integer.parseInt(p[2]),
                                tipo,
                                monto,
                                p[5]
                        );
                        return "OK|MOVIMIENTO|" + resultado;
                    }
                    // solamente los tesoreros, administradores y superusuarios pueden consultar los balances
                    case "CONSULTAR_BALANCE": {
                        if (p.length < 2) return "ERROR|400|Uso: CONSULTAR_BALANCE|token";
                        SessionManager.Sesion sesion = sessionManager.validarToken(p[1]);
                        if (sesion == null) return "ERROR|401|Sesión inválida";
                        if (!tieneRol(sesion.rol, "TESORERO", "ADMIN", "SUPERUSUARIO")) {
                            return "ERROR|403|Permisos insuficientes para consultar balance";
                        }
                        return "OK|BALANCE|" + db.consultarBalance();
                    }
                    //invalida el token
                    case "LOGOUT": {
                        if (p.length < 2) return "ERROR|400|Uso: LOGOUT|token";
                        sessionManager.cerrarSesion(p[1]);
                        return "OK|SESION_CERRADA";
                    }
                    //Confirma la desconexión
                    case "SALIR":
                        return "OK|DESCONECTADO";

                    default:
                        return "ERROR|400|Comando SSL desconocido: " + accion;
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
    }

    // Main temporal para probar solo el módulo SSL
    public static void main(String[] args) {
        try {
            DatabaseManager db = new DatabaseManager("config/red.properties");
            SessionManager sm = new SessionManager();
            ExecutorService pool = Executors.newFixedThreadPool(
                    Runtime.getRuntime().availableProcessors() * 2);
            new ServidorSSL("config/red.properties", db, sm, pool).run();
        } catch (IOException e) {
            System.err.println("Error iniciando prueba SSL: " + e.getMessage());
        }
    }
}
