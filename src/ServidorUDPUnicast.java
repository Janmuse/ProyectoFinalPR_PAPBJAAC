import java.io.FileInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Properties;

public class ServidorUDPUnicast implements Runnable {

    private final int puerto;
    private final DatabaseManager db;
    private final SessionManager sessionManager;
    private volatile boolean activo = true;

    public ServidorUDPUnicast(String rutaConfig, DatabaseManager db, SessionManager sessionManager) throws IOException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(rutaConfig)) {
            props.load(fis);
        }
        this.puerto = Integer.parseInt(props.getProperty("puerto.udp", "7777"));
        this.db = db;
        this.sessionManager = sessionManager;
    }

    @Override
    public void run() {
        try (DatagramSocket socket = new DatagramSocket(puerto)) {
            System.out.println("[UDP] Servidor UDP Unicast escuchando en puerto " + puerto);
            byte[] buffer = new byte[1024];
            DatagramPacket paqueteEntrada = new DatagramPacket(buffer, buffer.length);

            while (activo) {
                paqueteEntrada.setLength(buffer.length);
                socket.receive(paqueteEntrada);

                String mensaje = new String(
                    paqueteEntrada.getData(),
                    paqueteEntrada.getOffset(),
                    paqueteEntrada.getLength(),
                    StandardCharsets.UTF_8
                ).trim();

                String respuesta = procesarDatagrama(mensaje);
                byte[] datosSalida = respuesta.getBytes(StandardCharsets.UTF_8);

                DatagramPacket paqueteSalida = new DatagramPacket(
                    datosSalida,
                    datosSalida.length,
                    paqueteEntrada.getAddress(),
                    paqueteEntrada.getPort()
                );
                socket.send(paqueteSalida);
            }
        } catch (IOException e) {
            if (activo) {
                System.err.println("[UDP] Error en socket UDP: " + e.getMessage());
            }
        }
    }

    private String procesarDatagrama(String mensaje) {
            String[] p = mensaje.split("\\|", 3);
            if (p.length < 2) {
                return "ERROR|400|Formato esperado: COMANDO|token";
            }

            String comando = p[0].trim().toUpperCase();
            String token = p[1].trim();
            SessionManager.Sesion sesion = sessionManager.validarToken(token);
            if (sesion == null) {
                return "ERROR|401|Sesión inválida o expirada";
            }

            switch (comando) {
                case "PING":
                    return "PONG DESDE EL SERVIDOR|" + sesion.rol + "|" + Instant.now().toString();

                case "ECHO":
                    String eco = (p.length >= 3 && !p[2].trim().isEmpty()) ? p[2].trim() : "(vacío)";
                    return "OK|ECHO|" + sesion.rol + "|" + eco;

                case "ESTADO":
                    try {
                        String resumen = db.obtenerResumenRapido();
                        int sesionesActivas = sessionManager.contarActivos();
                        //Contadores de avisos y eventos separados por "|", si no hay datos, se asigna "0"
                        String[] contadores = resumen.split("\\|");
                        //Split sirve para separar los contadores de avisos y eventos, si no hay datos, se asigna "0"
                        String avisos = contadores.length > 0 ? contadores[0] : "0";
                        String eventos = contadores.length > 1 ? contadores[1] : "0";
                    
                        return "OK|ESTADO|usuario=" + sesion.nombre  
                                +"|rol=" + sesion.rol 
                                +"|sesiones=" + sesionesActivas 
                                + "|avisos=" + avisos
                                + "|eventos=" + eventos;                         
                                } 
                                catch (SQLException e) {
                            return "ERROR|500|Error al consultar estado en BD";
                        }
                        
                default:
                    return "ERROR|400|Comando UDP no reconocido: " + comando;
            }
        }
        public void detener() {
            this.activo = false;
        }
}
